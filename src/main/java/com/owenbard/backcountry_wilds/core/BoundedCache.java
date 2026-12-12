package com.owenbard.backcountry_wilds.core;

import com.owenbard.backcountry_wilds.core.noise.Hash64;
import java.lang.ref.WeakReference;
import java.util.function.LongFunction;

/**
 * Per-worker bounded memoization. No world-global state or generation-order dependence: every
 * factory is a pure function of its key, so which entries a worker keeps changes speed only.
 *
 * <p>Each worker holds a two-way set-associative table. A lookup reads at most two slots and a
 * miss replaces the older entry of its set, so there is no linked LRU list to maintain and no
 * key shifting on eviction (those were a sixth of chunk generation time). Tables start small
 * and double with real use up to the nominal capacity.
 *
 * <p>Memory (0.13): a world holds about a hundred of these and every generating thread (chunk
 * workers, Distant Horizons' LOD workers, the regional helpers) has its own table in each, so the
 * table size is multiplied many times over. Tables stop at the nominal capacity, not twice it, and
 * a table only grows while it is actually being re-read: a worker that streams through columns it
 * never revisits, as Distant Horizons' LOD sampling does, keeps a small table instead of churning
 * a large one whose entries live just long enough to be promoted and then die in the old
 * generation. Threads that exit release their tables.
 */
public final class BoundedCache<T> {
    private static final int INITIAL_SETS=32;
    /** Developer knob for memory experiments; 1 in play. */
    private static final double SCALE=Double.parseDouble(System.getProperty("backcountry.cacheScale","1"));

    private static final class Worker {
        long[] keys;
        Object[] values;
        int mask,filled;
        final int maxSets;
        long lastKey;
        Object lastValue;
        /** Table lookups since the last resize that found their entry, and that did not. */
        int hits,misses;
        final long owner=Thread.currentThread().threadId();
        final WeakReference<Worker> self=new WeakReference<>(this);
        Worker(int maxSets) {
            this.maxSets=maxSets;
            int sets=Math.min(maxSets,INITIAL_SETS);
            keys=new long[sets*2];values=new Object[sets*2];mask=sets-1;
        }
    }
    private final ThreadLocal<Worker> values;
    /**
     * Each worker's table, also kept by thread id in front of the ThreadLocal: a world holds about a
     * hundred of these caches, and ThreadLocal lookups probing past one another were an eighth of
     * the time spent in caches. A slot shared by two threads just falls back to the ThreadLocal.
     * Slots hold their table weakly, so a thread that exits (pooled threads time out and are
     * replaced all the time) does not leave its full table behind here.
     */
    @SuppressWarnings("unchecked")
    private final WeakReference<Worker>[] slots=new WeakReference[64];

    public BoundedCache(int capacity) {
        if(capacity<1)throw new IllegalArgumentException("Cache capacity must be positive");
        capacity=Math.max(16,(int)Math.min(Integer.MAX_VALUE/4,capacity*SCALE));
        // Two ways per set: enough sets to hold the nominal capacity.
        int maxSets=Math.max(1,Integer.highestOneBit(Math.max(1,capacity-1)));
        int sets=maxSets;
        // The initializer captures a primitive argument, never the owner. Discarded worlds
        // can still be released while worker threads remain alive.
        values=ThreadLocal.withInitial(()->new Worker(sets));
    }

    private Worker worker() {
        Thread thread=Thread.currentThread();
        long id=thread.threadId();
        int index=(int)id&63;
        var ref=slots[index];
        Worker worker=ref==null?null:ref.get();
        if(worker==null||worker.owner!=id){worker=values.get();slots[index]=worker.self;}
        return worker;
    }

    @SuppressWarnings("unchecked")
    public T get(int x,int z,LongFunction<T> factory) {
        long key=((long)x<<32)^(z&0xffffffffL);
        var worker=worker();
        if(worker.lastValue!=null&&worker.lastKey==key)return (T)worker.lastValue;
        // Packed coordinates hash badly on their own; Hash64 spreads dense grids across sets.
        int slot=((int)Hash64.mix(key)&worker.mask)<<1;
        Object[] vals=worker.values;long[] keys=worker.keys;
        Object found=vals[slot];
        if(found!=null&&keys[slot]==key){worker.hits++;worker.lastKey=key;worker.lastValue=found;return (T)found;}
        found=vals[slot+1];
        if(found!=null&&keys[slot+1]==key) {
            // Promote to the newer way so the set evicts its older entry next.
            vals[slot+1]=vals[slot];keys[slot+1]=keys[slot];vals[slot]=found;keys[slot]=key;
            worker.hits++;worker.lastKey=key;worker.lastValue=found;return (T)found;
        }
        worker.misses++;
        T value=factory.apply(key);
        if(value==null)return null;
        // The factory may have re-entered this cache and grown the table: recompute the slot.
        // Grow only while lookups keep finding entries; a table that is mostly missed on a
        // stream of new keys would gain nothing from more room.
        if(worker.mask+1<worker.maxSets&&worker.filled>=(worker.mask+1)*3/2&&worker.hits*GROW_HIT_RATIO>=worker.misses)grow(worker);
        slot=((int)Hash64.mix(key)&worker.mask)<<1;
        vals=worker.values;keys=worker.keys;
        if(vals[slot+1]==null)worker.filled++;
        vals[slot+1]=vals[slot];keys[slot+1]=keys[slot];
        vals[slot]=value;keys[slot]=key;
        worker.lastKey=key;worker.lastValue=value;
        // Halve both counts now and then, so the decision follows the current access pattern.
        if(worker.misses>=1<<16){worker.misses>>=1;worker.hits>>=1;}
        return value;
    }

    /** Grow when at least one lookup in this many (hits:misses 1:GROW_HIT_RATIO) finds its entry. */
    private static final int GROW_HIT_RATIO=Integer.getInteger("backcountry.cacheGrowRatio",16);

    private static void grow(Worker worker) {
        long[] oldKeys=worker.keys;Object[] oldValues=worker.values;
        int sets=(worker.mask+1)*2;
        worker.keys=new long[sets*2];worker.values=new Object[sets*2];worker.mask=sets-1;worker.filled=0;
        worker.hits=0;worker.misses=0;
        // Older ways first, so each set keeps its newer entry in front.
        for(int way=1;way>=0;way--)for(int i=way;i<oldValues.length;i+=2) {
            Object v=oldValues[i];if(v==null)continue;
            long key=oldKeys[i];
            int slot=((int)Hash64.mix(key)&worker.mask)<<1;
            if(worker.values[slot+1]==null)worker.filled++;
            worker.values[slot+1]=worker.values[slot];worker.keys[slot+1]=worker.keys[slot];
            worker.values[slot]=v;worker.keys[slot]=key;
        }
    }
}
