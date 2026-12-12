package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.core.BoundedCache;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/** A worker must release caches belonging to discarded worlds while retaining live ones. */
public final class CacheLifetimeChecks {
    private static List<WeakReference<BoundedCache<byte[]>>> discarded() {
        var references = new ArrayList<WeakReference<BoundedCache<byte[]>>>();
        for (int world = 0; world < 32; world++) {
            var cache = new BoundedCache<byte[]>(8);
            for (int column = 0; column < 16; column++) cache.get(-column, world, key -> new byte[4096]);
            references.add(new WeakReference<>(cache));
        }
        return references;
    }
    public static void run() throws Exception {
        var keys=new BoundedCache<Long>(32);
        for(int x=-8;x<=8;x++)for(int z=-8;z<=8;z++){
            long expected=((long)x<<32)^(z&0xffffffffL);
            if(keys.get(x,z,k->k)!=expected)throw new AssertionError("Coordinate key lost signed bits");
            if(keys.get(x,z,k->{throw new AssertionError("Factory ran on a cache hit");})!=expected)throw new AssertionError("Cache hit changed value");
        }
        var nulls=new BoundedCache<Object>(2);
        if(nulls.get(0,0,k->null)!=null||nulls.get(0,0,k->"retry")==null)throw new AssertionError("Null result became a retained cache entry");
        var live = new BoundedCache<Object>(4);
        Object retained = live.get(-1, -16, key -> new Object());
        var references = discarded();
        for (int attempt = 0; attempt < 20 && references.stream().anyMatch(r -> r.get() != null); attempt++) {
            System.gc();
            Thread.sleep(10);
        }
        long retainedDiscarded = references.stream().filter(r -> r.get() != null).count();
        if (retainedDiscarded != 0) throw new AssertionError("Worker retains discarded world caches: " + retainedDiscarded + "/" + references.size());
        if (live.get(-1, -16, key -> new Object()) != retained) throw new AssertionError("Live cache lost its retained column");
        for (int x = 0; x < 64; x++) live.get(x, 1, key -> new Object());
        if (live.get(-1, -16, key -> new Object()) == retained) throw new AssertionError("Capacity bound did not evict oldest column");
        System.out.println("PASS cache lifetime: 32 discarded world caches released, live negative-coordinate value retained, capacity bound enforced");
    }
    public static void main(String[] args) throws Exception { run(); }
}
