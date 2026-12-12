package com.owenbard.backcountry_wilds.integration;

import com.owenbard.backcountry_wilds.Backcountry;
import com.owenbard.backcountry_wilds.worldgen.BackcountryChunkGenerator;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import net.minecraft.server.level.ServerLevel;

/**
 * Lets Distant Horizons' queue thread wait until Backcountry's preview generator is registered for
 * a level (see {@code DistantHorizonsQueueMixin}). No Distant Horizons classes: the mixin passes DH's
 * level object in and it is unwrapped by reflection, so this class loads on any DH version.
 */
public final class DistantHorizonsQueueGate {
    /** Far longer than registering takes; only there so a failure cannot hold Distant Horizons up for good. */
    private static final long WAIT_SECONDS = 10;
    private static final Map<ServerLevel,CountDownLatch> REGISTERED=Collections.synchronizedMap(new WeakHashMap<>());
    private static volatile boolean broken;

    private DistantHorizonsQueueGate() {}

    private static CountDownLatch latch(ServerLevel level) {
        return REGISTERED.computeIfAbsent(level,key->new CountDownLatch(1));
    }

    /** Called once the level-load listener has registered (or declined) Backcountry's previews. */
    public static void released(ServerLevel level) {
        latch(level).countDown();
    }

    private static Object call(Object target,String name) throws ReflectiveOperationException {
        var method=target.getClass().getMethod(name);
        // DH's implementation classes need not be public; the interface method is.
        method.setAccessible(true);
        return method.invoke(target);
    }

    /** From DH's queue thread, before it takes the level's generator. */
    public static void await(Object dhLevel) {
        if(broken)return;
        try {
            Object minecraft=call(call(dhLevel,"getLevelWrapper"),"getWrappedMcObject");
            if(!(minecraft instanceof ServerLevel level)||!(level.getChunkSource().getGenerator() instanceof BackcountryChunkGenerator))return;
            if(!latch(level).await(WAIT_SECONDS,TimeUnit.SECONDS))
                Backcountry.LOGGER.warn("Distant Horizons started on {} before Backcountry's terrain previews were registered",level.dimension().identifier());
        } catch(InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch(ReflectiveOperationException|RuntimeException|LinkageError e) {
            broken=true;
            Backcountry.LOGGER.warn("Could not hold Distant Horizons until Backcountry's terrain previews were registered; continuing without the wait",e);
        }
    }
}
