package com.owenbard.backcountry_wilds.core;

import com.owenbard.backcountry_wilds.core.noise.Hash64;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.function.LongFunction;

/**
 * Bounded memoization shared by every worker of one world, for expensive regional results
 * (whole lake basins, cavern layouts) that each chunk worker would otherwise rebuild for itself.
 *
 * <p>Only for pure factories: the value must depend on the key and the world seed alone, so a
 * hit, a miss, or another worker's result all give the same answer and generation stays
 * independent of order. The factory runs outside any lock, so a factory may itself use other
 * caches or wait on other work; two workers that miss together may both build the value, and
 * the first one stored is returned to both. Values must be immutable once returned.
 *
 * <p>The cache belongs to its owner, never to a thread, so a discarded world is released with
 * its owner. Past the capacity a quarter of the entries are dropped, which costs a rebuild later
 * but never changes a value.
 */
public final class SharedCache<T> {
    private final ConcurrentHashMap<Long,T> values;
    private final ConcurrentHashMap<Long,FutureTask<T>> pending = new ConcurrentHashMap<>();
    private final int capacity;

    public SharedCache(int capacity) {
        if(capacity<1)throw new IllegalArgumentException("Cache capacity must be positive");
        this.capacity=capacity;
        values=new ConcurrentHashMap<>(Math.min(capacity,256));
    }

    /** The stored value, or null; never builds one. */
    public T peek(int x,int z) {
        return values.get(Hash64.mix(((long)x<<32)^(z&0xffffffffL)));
    }

    public T get(int x,int z,LongFunction<T> factory) {
        long coordinates=((long)x<<32)^(z&0xffffffffL);
        long key=Hash64.mix(coordinates);
        T value=values.get(key);
        if(value!=null)return value;
        return store(key,factory.apply(coordinates));
    }

    /**
     * Share a cold build too. Use only for factories with acyclic dependencies between
     * flights. The winner builds synchronously, with no dependency on queued chunk tasks,
     * and other workers wait without re-entering generation on their own thread.
     */
    public T getOrBuildOnce(int x,int z,LongFunction<T> factory) {
        long coordinates=((long)x<<32)^(z&0xffffffffL);
        long key=Hash64.mix(coordinates);
        T value=values.get(key);
        if(value!=null)return value;
        var task=new FutureTask<>(()->{
            T ready=values.get(key);
            return ready!=null?ready:store(key,factory.apply(coordinates));
        });
        var running=pending.putIfAbsent(key,task);
        if(running==null) {
            try {
                task.run();
                return await(task);
            } finally {
                pending.remove(key,task);
            }
        }
        return await(running);
    }

    private static <T> T await(FutureTask<T> task) {
        boolean interrupted=false;
        try {
            for(;;) {
                try {
                    return task.get();
                } catch(InterruptedException ignored) {
                    interrupted=true;
                } catch(ExecutionException failure) {
                    if(failure.getCause() instanceof RuntimeException runtime)throw runtime;
                    if(failure.getCause() instanceof Error error)throw error;
                    throw new IllegalStateException(failure.getCause());
                }
            }
        } finally {
            if(interrupted)Thread.currentThread().interrupt();
        }
    }

    private T store(long key,T value) {
        if(value==null)return null;
        T earlier=values.putIfAbsent(key,value);
        if(earlier!=null)return earlier;
        if(values.size()>capacity)trim();
        return value;
    }

    private void trim() {
        int excess=values.size()-capacity*3/4;
        var iterator=values.keySet().iterator();
        while(excess-->0&&iterator.hasNext()){iterator.next();iterator.remove();}
    }
}
