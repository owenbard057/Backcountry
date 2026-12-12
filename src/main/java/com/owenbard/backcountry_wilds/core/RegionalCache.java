package com.owenbard.backcountry_wilds.core;

import java.util.function.LongFunction;

/**
 * Memoization for regional results (drainage lattices, province sites, landmark layouts) that
 * many chunks read. A per-worker {@link BoundedCache} answers repeat reads without contention,
 * and its misses go to one {@link SharedCache} for the whole world, so eight chunk workers build
 * each regional value once instead of eight times.
 *
 * <p>Only for pure factories whose values are immutable once returned, as for SharedCache.
 */
public final class RegionalCache<T> {
    private final BoundedCache<T> local;
    private final SharedCache<T> shared;
    private static final int LOCAL=Integer.getInteger("backcountry.regionalLocal",256);

    public RegionalCache(int capacity) {
        // The per-worker layer is only a fast front for repeat reads: values live in the shared
        // layer. A full-size front per thread kept its own copies of values the shared layer had
        // dropped, once for every generating thread (0.13 memory fix).
        local=new BoundedCache<>(Math.min(capacity,LOCAL));
        shared=new SharedCache<>(capacity*2);
    }

    public T get(int x,int z,LongFunction<T> factory) {
        return local.get(x,z,key->shared.get(x,z,factory));
    }
}
