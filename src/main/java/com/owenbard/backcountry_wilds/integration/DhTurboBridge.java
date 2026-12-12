package com.owenbard.backcountry_wilds.integration;

import com.owenbard.backcountry_wilds.Backcountry;
import java.lang.reflect.Method;
import net.minecraft.server.level.ServerLevel;

/**
 * Uses Turbo's horizon scheduler while Wilds supplies the terrain. The hooks are optional and
 * resolved together, so an absent or incompatible Turbo can still use detailed Backcountry previews.
 */
final class DhTurboBridge {
    private DhTurboBridge() {}

    static void drawnByBackcountry(ServerLevel level, Horizon horizon) {
        Thread.ofVirtual().name("backcountry-dhturbo-bridge").start(()->{
            try {
                // Turbo clears its horizon registration while deciding who generates the level.
                Class.forName("com.pockyl.dhturbo.dh.DhIntegration").getMethod("awaitGenerator",Object.class).invoke(null,level);
                Class.forName("com.pockyl.dhturbo.world.TerrainSupport")
                    .getMethod("drawnByUs",net.minecraft.resources.ResourceKey.class).invoke(null,level.dimension());
                if (horizon != null && horizon.start()) {
                    Backcountry.LOGGER.info("Enabled DH Turbo horizon scheduling with Backcountry terrain in {}", level.dimension().identifier());
                } else {
                    Backcountry.LOGGER.info("DH Turbo found; using detailed Backcountry previews in {}", level.dimension().identifier());
                }
            } catch(ReflectiveOperationException|LinkageError|RuntimeException e) {
                Backcountry.LOGGER.warn("Could not enable the DH Turbo bridge for {}; using Backcountry previews",
                    level.dimension().identifier(), e);
            }
        });
    }

    static Horizon horizon(String dimension) {
        try {
            return new Horizon(dimension);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            Backcountry.LOGGER.warn("DH Turbo horizon hooks unavailable for {}; using detailed Backcountry previews", dimension);
            return null;
        }
    }

    static final class Horizon {
        enum Tile { DETAILED, COARSE, PROVISIONAL }

        private final String dimension;
        private final Method register;
        private final Method unregister;
        private final Method applies;
        private final Method takePreview;
        private final Method encodeSection;
        private final Method isolate;
        private final Class<?> supportedSource;
        private volatile boolean active;
        private boolean closed;

        private Horizon(String dimension) throws ReflectiveOperationException {
            this.dimension = dimension;
            var scheduler = Class.forName("com.pockyl.dhturbo.dh.HorizonFill");
            register = scheduler.getMethod("generates", String.class);
            unregister = scheduler.getMethod("leftToDh", String.class);
            applies = scheduler.getMethod("applies", String.class);
            takePreview = scheduler.getMethod("takePreview", long.class);
            encodeSection = Class.forName("com.seibel.distanthorizons.core.pos.DhSectionPos")
                .getMethod("encode", byte.class, int.class, int.class);
            isolate = Class.forName("com.pockyl.dhturbo.dh.TurboWorldGenerator")
                .getDeclaredMethod("keepToItself", com.seibel.distanthorizons.api.objects.data.IDhApiFullDataSource.class);
            if (!isolate.trySetAccessible()) throw new IllegalAccessException("Turbo's tile isolation hook");
            supportedSource = Class.forName("com.seibel.distanthorizons.core.dataObjects.fullData.sources.FullDataSourceV2");
        }

        synchronized boolean start() throws ReflectiveOperationException {
            if (closed) return false;
            register.invoke(null, dimension);
            try {
                active = (boolean) applies.invoke(null, dimension);
                return active;
            } finally {
                if (!active) unregister.invoke(null, dimension);
            }
        }

        boolean active() { return active; }

        Tile prepareTile(byte detail, int tileX, int tileZ, Object source) {
            if (!active) return Tile.DETAILED;
            try {
                if (!supportedSource.isInstance(source)) throw new IllegalArgumentException("Unknown DH data source");
                long section = (long) encodeSection.invoke(null, (byte) (detail + 6), tileX, tileZ);
                boolean provisional = (boolean) takePreview.invoke(null, section);
                boolean coarse = detail > com.seibel.distanthorizons.api.enums.EDhApiDetailLevel.CHUNK.detailLevel;
                if (!provisional && !coarse) return Tile.DETAILED;
                isolate.invoke(null, source);
                return provisional ? Tile.PROVISIONAL : Tile.COARSE;
            } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                synchronized (this) {
                    if (active) {
                        Backcountry.LOGGER.warn("DH Turbo horizon hooks failed; using detailed Backcountry previews in {}", dimension, e);
                        close();
                    }
                }
                return Tile.DETAILED;
            }
        }

        synchronized void close() {
            closed = true;
            if (!active) return;
            active = false;
            try {
                unregister.invoke(null, dimension);
            } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                Backcountry.LOGGER.warn("Could not release DH Turbo's horizon registration for {}", dimension, e);
            }
        }
    }
}
