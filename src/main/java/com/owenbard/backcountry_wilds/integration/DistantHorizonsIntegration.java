package com.owenbard.backcountry_wilds.integration;

import com.owenbard.backcountry_wilds.Backcountry;
import com.owenbard.backcountry_wilds.core.noise.Hash64;
import com.owenbard.backcountry_wilds.surface.engine.SurfaceEngine;
import com.owenbard.backcountry_wilds.worldgen.BackcountryChunkGenerator;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.EDhApiDetailLevel;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiDistantGeneratorMode;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiGeneratorPlan;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiWorldGenerationStep;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiWorldGeneratorReturnType;
import com.seibel.distanthorizons.api.interfaces.block.IDhApiBiomeWrapper;
import com.seibel.distanthorizons.api.interfaces.block.IDhApiBlockStateWrapper;
import com.seibel.distanthorizons.api.interfaces.override.worldGenerator.IDhApiWorldGenerator;
import com.seibel.distanthorizons.api.interfaces.world.IDhApiLevelWrapper;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiLevelLoadEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiLevelUnloadEvent;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiEventParam;
import com.seibel.distanthorizons.api.objects.data.DhApiTerrainDataPoint;
import com.seibel.distanthorizons.api.objects.data.IDhApiFullDataSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Produces preview columns directly from Backcountry's seed and saved revisions. */
public final class DistantHorizonsIntegration {
    private static final String NEAR_OVERLAP_PROPERTY = "backcountry_wilds.dhNearLodOverlap";
    private static final float NEAR_OVERLAP_RADIUS = .25f;
    /**
     * Previews are the finished surface, trees and light included. Distant Horizons requires the
     * FEATURES step for its finest (detail 6) sections under SURFACE_THEN_CHUNKS and only treats a
     * section as done when every column is past that step. Labelled SURFACE, the ring of sections
     * just outside the loaded chunks never counted as generated: it was requeued forever ahead of
     * everything farther out and showed as an empty band between live chunks and the LODs.
     */
    private static final EDhApiWorldGenerationStep COMPLETE_STEP = EDhApiWorldGenerationStep.LIGHT;
    private static ServerLevel nearOverlapLevel;

    private static final int SAMPLE_BLOCKS = Math.max(1, Integer.getInteger("backcountry.dhSampleBlocks", 1));
    private DistantHorizonsIntegration() {}

    public static void initialize() {
        if (DhApi.getApiMajorVersion() != 7 || DhApi.getApiMinorVersion() < 2) {
            Backcountry.LOGGER.warn("Distant Horizons API {}.{} is not supported for Backcountry terrain previews", DhApi.getApiMajorVersion(), DhApi.getApiMinorVersion());
            return;
        }
        DhApi.events.bind(DhApiLevelLoadEvent.class, new DhApiLevelLoadEvent() {
            @Override public void onLevelLoad(DhApiEventParam<EventParam> event) {
                var wrapper = event.value.levelWrapper;
                if (!(wrapper.getWrappedMcObject() instanceof ServerLevel level)) return;
                try { register(wrapper, level); }
                finally { DistantHorizonsQueueGate.released(level); }
            }
        });
        DhApi.events.bind(DhApiLevelUnloadEvent.class, new DhApiLevelUnloadEvent() {
            @Override public void onLevelUnload(DhApiEventParam<DhApiLevelUnloadEvent.EventParam> event) {
                if (event.value.levelWrapper.getWrappedMcObject() instanceof ServerLevel level) disableNearOverlap(level);
            }
        });
    }

    private static void register(IDhApiLevelWrapper wrapper, ServerLevel level) {
        if (!(level.getChunkSource().getGenerator() instanceof BackcountryChunkGenerator generator)) return;
        // Every generator plan gets the previews. Distant Horizons cannot run this generator
        // itself and drew flat ocean (the default plan is SURFACE_THEN_CHUNKS).
        EDhApiGeneratorPlan plan = DhApi.Delayed.configs.worldGenerator().GeneratorPlan().getValue();
        boolean turboInstalled = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("dhturbo");
        var horizon = turboInstalled && plan.surfaceGenEnabled && !level.getServer().isDedicatedServer()
            ? DhTurboBridge.horizon(wrapper.getDimensionName()) : null;
        var result = DhApi.worldGenOverrides.registerWorldGeneratorOverride(wrapper,
            new PreviewGenerator(wrapper, level, generator, horizon));
        if (result.success) {
            Backcountry.LOGGER.info("Registered Backcountry terrain previews for Distant Horizons in {} (plan {})", level.dimension().identifier(), plan);
            if (!level.getServer().isDedicatedServer()
                && Boolean.parseBoolean(System.getProperty(NEAR_OVERLAP_PROPERTY, "false"))) enableNearOverlap(level);
            if (turboInstalled) DhTurboBridge.drawnByBackcountry(level, horizon);
        } else Backcountry.LOGGER.warn("Distant Horizons declined Backcountry terrain previews: {}", result.message);
    }

    private static synchronized void enableNearOverlap(ServerLevel level) {
        if (nearOverlapLevel != null) return;
        var radius = DhApi.Delayed.configs.graphics().overdrawPreventionRadius();
        // Preserve an explicit menu setting or an override owned by another mod.
        if (radius.getApiValue() != null || radius.getTrueValue() >= 0) return;
        if (radius.setValue(NEAR_OVERLAP_RADIUS, "Backcountry")) {
            nearOverlapLevel = level;
            Backcountry.LOGGER.info("Enabled Backcountry's session-only Distant Horizons near LOD overlap");
        }
    }

    private static synchronized void disableNearOverlap(ServerLevel level) {
        if (nearOverlapLevel != level) return;
        nearOverlapLevel = null;
        var radius = DhApi.Delayed.configs.graphics().overdrawPreventionRadius();
        if (Float.valueOf(NEAR_OVERLAP_RADIUS).equals(radius.getApiValue())) radius.clearValue();
    }

    private static final class PreviewGenerator implements IDhApiWorldGenerator {
        private final IDhApiLevelWrapper level;
        private final WorldgenContext world;
        private final BiomeSource biomes;
        private final HolderGetter<Biome> previewBiomes;
        private final Climate.Sampler sampler;
        private final DhTurboBridge.Horizon horizon;
        private final int minY;
        private final int topY;
        private final Map<BlockState, IDhApiBlockStateWrapper> blocks = new ConcurrentHashMap<>();
        private final Map<Holder<Biome>, IDhApiBiomeWrapper> biomeWrappers = new ConcurrentHashMap<>();
        private final AtomicInteger reportedDetails = new AtomicInteger();

        PreviewGenerator(IDhApiLevelWrapper level, ServerLevel server, BackcountryChunkGenerator generator,
                         DhTurboBridge.Horizon horizon) {
            this.level = level;
            this.horizon = horizon;
            world = generator.context();
            biomes = generator.getBiomeSource();
            previewBiomes = server.registryAccess().lookupOrThrow(Registries.BIOME);
            sampler = server.getChunkSource().randomState().sampler();
            minY = server.getMinY();
            topY = server.getMaxY() + 1;
        }

        @Override public EDhApiWorldGeneratorReturnType getReturnType() {
            return EDhApiWorldGeneratorReturnType.API_DATA_SOURCES;
        }
        @Override public byte getSmallestDataDetailLevel() { return 0; }
        // Accept the same coarse request range as Turbo's generator when its scheduler is active.
        @Override public byte getLargestDataDetailLevel() {
            return horizon != null && horizon.active() ? (byte) 12 : EDhApiDetailLevel.CHUNK.detailLevel;
        }
        @Override public void preGeneratorTaskStart() {}
        @Override public void close() {
            if (horizon != null) horizon.close();
        }

        @Override public CompletableFuture<Void> generateLod(int minChunkX, int minChunkZ, int lodX, int lodZ,
                byte detail, IDhApiFullDataSource source, EDhApiDistantGeneratorMode mode, ExecutorService executor,
                Consumer<IDhApiFullDataSource> complete) {
            return CompletableFuture.runAsync(() -> {
                var tile = horizon == null ? DhTurboBridge.Horizon.Tile.DETAILED
                    : horizon.prepareTile(detail, lodX, lodZ, source);
                boolean provisional = tile == DhTurboBridge.Horizon.Tile.PROVISIONAL;
                boolean coarse = tile != DhTurboBridge.Horizon.Tile.DETAILED;
                var step = provisional ? EDhApiWorldGenerationStep.NOISE : COMPLETE_STEP;
                int stride = 1 << detail;
                int width = source.getWidthInDataColumns();
                // One sample per data column, so the nearest LODs carry block detail. Sampling only every fourth
                // block here capped every LOD at four-block steps, whatever DH quality was chosen. A larger
                // value (-Dbackcountry.dhSampleBlocks=4) trades that detail for generation speed.
                int cells = Math.max(1, SAMPLE_BLOCKS / stride);
                int sampleStride = stride * cells;
                int startX = minChunkX * 16 + sampleStride / 2, startZ = minChunkZ * 16 + sampleStride / 2;
                var points = new ArrayList<DhApiTerrainDataPoint>(6);
                for (int x = 0; x < width; x += cells) for (int z = 0; z < width; z += cells) {
                    int blockX = startX + x * stride, blockZ = startZ + z * stride;
                    if (coarse) sampleHorizon(blockX, blockZ, points);
                    else sample(blockX, blockZ, points);
                    for (int dx = 0; dx < cells && x + dx < width; dx++) for (int dz = 0; dz < cells && z + dz < width; dz++)
                        source.setApiDataPointColumn(x + dx, z + dz, step, points);
                    points.clear();
                }
                complete.accept(source);
                int detailBit = 1 << (detail + (provisional ? 16 : 0));
                if ((reportedDetails.getAndAccumulate(detailBit, (seen, next) -> seen | next) & detailBit) == 0)
                    Backcountry.LOGGER.info("Generated Backcountry {} tile {},{} with {}-block columns and {}-block sampling",
                        provisional ? "Turbo horizon preview" : coarse ? "coarse horizon" : "detailed LOD",
                        lodX, lodZ, stride, sampleStride);
            }, executor);
        }

        private void sampleHorizon(int x, int z, List<DhApiTerrainDataPoint> points) {
            var column = WildsHorizonSampler.sample(world, x, z);
            int bed = Math.clamp(column.groundY(), minY, topY - 1);
            int liquid = Math.clamp(column.liquidY(), bed, topY - 1);
            int surfaceTop = liquid + 1;
            var biome = wrappedBiome(previewBiomes.getOrThrow(column.biome()));
            int treetop = column.leaves() == null ? surfaceTop : Math.min(topY, surfaceTop + 9);
            add(points, treetop, topY, 0, 15, Blocks.AIR.defaultBlockState(), biome);
            if (treetop > surfaceTop) add(points, surfaceTop, treetop, 0, 15, column.leaves(), biome);
            if (liquid > bed) add(points, bed + 1, liquid + 1, column.lava() ? 15 : 0, 15,
                (column.lava() ? Blocks.LAVA : Blocks.WATER).defaultBlockState(), biome);
            add(points, minY, bed + 1, 0, 15, column.surface(), biome);
        }

        private IDhApiBiomeWrapper wrappedBiome(Holder<Biome> biome) {
            return biomeWrappers.computeIfAbsent(biome,
                key -> DhApi.Delayed.wrapperFactory.getBiomeWrapper(new Object[]{key}, level));
        }

        private void sample(int x, int z, List<DhApiTerrainDataPoint> points) {
            var surface = world.surface.sampleAt(x, z);
            var water = surface.water();
            int bed = Math.clamp(water.bedY(), minY, topY - 1);
            int lava = world.terrain.lavaPlaneAt(x, z);
            int liquid = Math.min(topY - 1, lava >= 0 ? lava : water.waterY());
            var biome = biomes.getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(Math.max(bed, liquid)),
                QuartPos.fromBlock(z), sampler);
            var wrappedBiome = wrappedBiome(biome);
            var canopy=canopyAt(x,z,surface,bed);
            int surfaceTop=Math.max(bed,liquid)+1;
            if(canopy==null) {
                add(points,surfaceTop,topY,0,15,Blocks.AIR.defaultBlockState(),wrappedBiome);
            } else {
                add(points,canopy.top,topY,0,15,Blocks.AIR.defaultBlockState(),wrappedBiome);
                add(points,canopy.bottom,canopy.top,0,15,canopy.leaves,wrappedBiome);
                add(points,surfaceTop,canopy.bottom,0,15,canopy.trunk,wrappedBiome);
            }
            if (liquid > bed) {
                var liquidTop = lava >= 0 ? Blocks.LAVA.defaultBlockState() : world.surface.waterBlockAt(x, liquid, z, water);
                int emission = lava >= 0 ? 15 : 0;
                add(points, liquid, liquid + 1, emission, 15, liquidTop, wrappedBiome);
                add(points, bed + 1, liquid, emission, 15,
                    lava >= 0 ? liquidTop : Blocks.WATER.defaultBlockState(), wrappedBiome);
            }
            add(points, bed, bed + 1, 0, 15, surface.top(), wrappedBiome);
            int rockTop = Math.max(minY, bed - Math.max(0, surface.soilDepth() - 1));
            add(points, rockTop, bed, 0, 12, world.surface.fillerAt(surface), wrappedBiome);
            if(world.terrainRevision>=11&&bed>465) {
                for(int band=0;band<4;band++) {
                    int below=rockTop-10;
                    add(points,below,rockTop,0,10,world.surface.rockAt(x,rockTop-5,z),wrappedBiome);
                    rockTop=below;
                }
            }
            add(points, minY, rockTop, 0, 9, world.surface.rockAt(x, Math.max(minY, rockTop - 1), z), wrappedBiome);
        }

        private record Crown(int bottom,int top,BlockState leaves,BlockState trunk) {}
        private record TreeBase(int ground,int height,BlockState leaves,BlockState bark) {
            private static final TreeBase ABSENT=new TreeBase(0,0,null,null);
        }
        private final com.owenbard.backcountry_wilds.core.BoundedCache<TreeBase> trees=
            new com.owenbard.backcountry_wilds.core.BoundedCache<>(512);

        private Crown canopyAt(int x,int z,SurfaceEngine.Column surface,int bed) {
            if(surface.water().wet()||bed>440||bed+30>=topY)return null;
            int gx=Math.floorDiv(x,12),gz=Math.floorDiv(z,12);
            long hash=Hash64.mix(world.seed^gx*0x9e3779b97f4a7c15L^gz*0xc2b2ae3d27d4eb4fL);
            if((hash>>>11)*0x1.0p-53>.92)return null;
            int rootX=gx*12+5+(int)((hash>>>3)%3),rootZ=gz*12+5+(int)((hash>>>7)%3);
            double xLocal=x-rootX,zLocal=z-rootZ;
            double radius=3.5+((hash>>>11)&3)*.64;
            double distance=Math.hypot(xLocal,zLocal*.90);
            if(distance>radius)return null;
            var tree=trees.get(gx,gz,key->treeBase(rootX,rootZ,hash));
            if(tree==TreeBase.ABSENT||bed<tree.ground-5)return null;
            int crest=tree.ground+tree.height-(int)(distance*.74);
            int bottom=Math.max(bed+1,tree.ground+tree.height-5);
            if(crest<=bottom)return null;
            return new Crown(bottom,crest,tree.leaves,distance<2.2?tree.bark:Blocks.AIR.defaultBlockState());
        }

        private TreeBase treeBase(int x,int z,long hash) {
            var root=world.surface.sampleAt(x,z);
            int bed=root.water().bedY();
            if(root.water().wet()||bed>436||root.slope()>.84||root.soilDepth()==0
                ||world.terrain.springShelfAt(x,z).meadow()>.14)return TreeBase.ABSENT;
            var ecology=root.vegetation();
            double density=ecology.canopyDensity();
            if(density<.15)return TreeBase.ABSENT;
            if(density>=.22)density*=world.groveTreeMultiplier(x,z);
            if((hash>>>11)*0x1.0p-53>density*.95)return TreeBase.ABSENT;
            BlockState leaves=switch(ecology.primarySpecies()) {
                case SPRUCE -> Blocks.SPRUCE_LEAVES.defaultBlockState();
                case JUNGLE -> Blocks.JUNGLE_LEAVES.defaultBlockState();
                case BIRCH -> Blocks.BIRCH_LEAVES.defaultBlockState();
                case DARK_OAK -> Blocks.DARK_OAK_LEAVES.defaultBlockState();
                default -> Blocks.OAK_LEAVES.defaultBlockState();
            };
            BlockState bark=switch(ecology.primarySpecies()) {
                case SPRUCE -> Blocks.SPRUCE_LOG.defaultBlockState();
                case JUNGLE -> Blocks.JUNGLE_LOG.defaultBlockState();
                case BIRCH -> Blocks.BIRCH_LOG.defaultBlockState();
                case DARK_OAK -> Blocks.DARK_OAK_LOG.defaultBlockState();
                default -> Blocks.OAK_LOG.defaultBlockState();
            };
            return new TreeBase(bed,8+(int)((hash>>>17)&7),leaves,bark);
        }

        private void add(List<DhApiTerrainDataPoint> points, int bottom, int top, int blockLight, int skyLight,
                         BlockState state, IDhApiBiomeWrapper biome) {
            if (bottom >= top) return;
            var block = blocks.computeIfAbsent(state,
                key -> DhApi.Delayed.wrapperFactory.getBlockStateWrapper(new Object[]{key}, level));
            // Full data sources store column heights relative to the level floor.
            points.add(DhApiTerrainDataPoint.create((byte) 0, blockLight, skyLight, bottom - minY, top - minY, block, biome));
        }
    }
}
