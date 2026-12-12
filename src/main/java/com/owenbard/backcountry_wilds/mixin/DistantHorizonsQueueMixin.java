package com.owenbard.backcountry_wilds.mixin;

import com.owenbard.backcountry_wilds.integration.DistantHorizonsQueueGate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Distant Horizons picks a level's generator once, on its own thread, when it creates the level's
 * generation queue, without waiting for level-load listeners. If the queue is made before Backcountry
 * has registered its preview generator, DH keeps its own generator for the session and draws the
 * world as flat ocean. DH Turbo holds the same spot until it has made its own choice, which can
 * release DH just before our listener runs, so the race is likely with Turbo installed. This holds
 * the queue (for a Backcountry level only, at most a few seconds) until the previews are registered.
 * Optional: without Distant Horizons, or with a version that lacks this class, nothing is applied.
 */
@Pseudo
@Mixin(targets="com.seibel.distanthorizons.core.level.ServerLevelModule$LodRequestState",remap=false)
abstract class DistantHorizonsQueueMixin {
    @Inject(method="createRetrievalQueue",at=@At("HEAD"),require=0)
    private static void backcountry_wilds$awaitPreviews(@Coerce Object level,CallbackInfoReturnable<?> callback) {
        DistantHorizonsQueueGate.await(level);
    }
}
