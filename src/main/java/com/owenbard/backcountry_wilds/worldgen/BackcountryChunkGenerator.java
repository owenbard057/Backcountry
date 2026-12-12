package com.owenbard.backcountry_wilds.worldgen;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.owenbard.backcountry_wilds.core.noise.Hash64;
import com.owenbard.backcountry_wilds.core.WorldgenRevisions;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Opt-in Overworld generator. Vanilla handles underground noise, aquifers, ores and structures. */
public final class BackcountryChunkGenerator extends ChunkGenerator {
    public static final int MIN_Y = -64, HEIGHT = 1152;
    /** Terrain 15 worlds use the taller Wilds Overworld so super peaks and their snow fit. */
    public static final int TALL_HEIGHT = 2048;
    public static int heightFor(int terrainRevision) { return terrainRevision>=15?TALL_HEIGHT:HEIGHT; }
    public static final MapCodec<BackcountryChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
        RegistryOps.<Biome, BackcountryChunkGenerator>retrieveGetter(Registries.BIOME),
        RegistryOps.<NormalNoise.NoiseParameters, BackcountryChunkGenerator>retrieveGetter(Registries.NOISE),
        NoiseGeneratorSettings.CODEC.fieldOf("settings").forGetter(g -> g.settings),
        com.mojang.serialization.Codec.STRING.optionalFieldOf("province","granite_highlands").forGetter(g->g.provinceMode),
        com.mojang.serialization.Codec.STRING.listOf().optionalFieldOf("province_set",List.of("granite_highlands","red_canyon_country")).forGetter(g->g.provinceSet),
        com.mojang.serialization.Codec.intRange(0,WorldgenRevisions.LAYOUT).optionalFieldOf("layout_revision",0).forGetter(g->g.layoutRevision),
        com.mojang.serialization.Codec.intRange(0,WorldgenRevisions.ENVIRONMENT).optionalFieldOf("environment_revision",0).forGetter(g->g.environmentRevision),
        com.mojang.serialization.Codec.intRange(0,WorldgenRevisions.TERRAIN).optionalFieldOf("terrain_revision",0).forGetter(g->g.terrainRevision),
        TreeStyle.CODEC.optionalFieldOf("trees",TreeStyle.CUSTOM).forGetter(g->g.trees)
    ).apply(i, BackcountryChunkGenerator::new));
    /** Tree models a world grows: Backcountry's own, or Minecraft's (a world creation option). */
    public enum TreeStyle implements net.minecraft.util.StringRepresentable {
        CUSTOM,VANILLA;
        public static final com.mojang.serialization.Codec<TreeStyle> CODEC=net.minecraft.util.StringRepresentable.fromEnum(TreeStyle::values);
        @Override public String getSerializedName(){return name().toLowerCase(java.util.Locale.ROOT);}
    }
    private final HolderGetter<Biome> biomes;
    private final TreeStyle trees;
    public TreeStyle trees(){return trees;}
    /** The same generator with another tree style, for the world creation screen. */
    public BackcountryChunkGenerator withTrees(TreeStyle style) {
        return new BackcountryChunkGenerator(biomes,noises,settings,provinceMode,provinceSet,layoutRevision,environmentRevision,terrainRevision,style);
    }
    private final HolderGetter<NormalNoise.NoiseParameters> noises;
    private final Holder<NoiseGeneratorSettings> settings;
    private final String provinceMode;
    private final List<String> provinceSet;
    private final int layoutRevision;
    private final int environmentRevision;
    private final int terrainRevision;
    private volatile Runtime runtime;
    public CrystalCaverns caverns() { return active().caverns; }
    LandscapeDecorator decorator() { return active().decorator; }
    private record Runtime(WorldgenContext world, RandomState noise, NoiseBasedChunkGenerator delegate, LandscapeDecorator decorator, CrystalCaverns caverns) {}

    public BackcountryChunkGenerator(HolderGetter<Biome> biomes, HolderGetter<NormalNoise.NoiseParameters> noises, Holder<NoiseGeneratorSettings> settings) {
        this(biomes,noises,settings,"granite_highlands");
    }
    public BackcountryChunkGenerator(HolderGetter<Biome> biomes, HolderGetter<NormalNoise.NoiseParameters> noises, Holder<NoiseGeneratorSettings> settings,String provinceMode) {
        this(biomes,noises,settings,provinceMode,List.of("granite_highlands","red_canyon_country"));
    }
    public BackcountryChunkGenerator(HolderGetter<Biome> biomes, HolderGetter<NormalNoise.NoiseParameters> noises, Holder<NoiseGeneratorSettings> settings,String provinceMode,List<String> provinceSet) {
        this(biomes,noises,settings,provinceMode,provinceSet,0);
    }
    public BackcountryChunkGenerator(HolderGetter<Biome> biomes, HolderGetter<NormalNoise.NoiseParameters> noises, Holder<NoiseGeneratorSettings> settings,String provinceMode,List<String> provinceSet,int layoutRevision) {
        this(biomes,noises,settings,provinceMode,provinceSet,layoutRevision,0);
    }
    public BackcountryChunkGenerator(HolderGetter<Biome> biomes, HolderGetter<NormalNoise.NoiseParameters> noises, Holder<NoiseGeneratorSettings> settings,String provinceMode,List<String> provinceSet,int layoutRevision,int environmentRevision) {
        this(biomes,noises,settings,provinceMode,provinceSet,layoutRevision,environmentRevision,0);
    }
    public BackcountryChunkGenerator(HolderGetter<Biome> biomes,HolderGetter<NormalNoise.NoiseParameters> noises,Holder<NoiseGeneratorSettings> settings,String provinceMode,List<String> provinceSet,int layoutRevision,int environmentRevision,int terrainRevision) {
        this(biomes,noises,settings,provinceMode,provinceSet,layoutRevision,environmentRevision,terrainRevision,TreeStyle.CUSTOM);
    }
    public BackcountryChunkGenerator(HolderGetter<Biome> biomes,HolderGetter<NormalNoise.NoiseParameters> noises,Holder<NoiseGeneratorSettings> settings,String provinceMode,List<String> provinceSet,int layoutRevision,int environmentRevision,int terrainRevision,TreeStyle trees) {
        super(new BackcountryBiomeSource(biomes,
            includesProvince(provinceMode,provinceSet,"high_plateau"),includesProvince(provinceMode,provinceSet,"appalachian_highlands")));
        this.layoutRevision=layoutRevision;
        this.biomes=biomes;
        this.trees=trees;
        this.environmentRevision=environmentRevision;
        this.terrainRevision=terrainRevision;
        this.provinceSet=List.copyOf(provinceSet);
        this.noises = noises;
        this.settings = settings;
        if(!provinceMode.equals("all")&&com.owenbard.backcountry_wilds.province.ProvinceRegistry.all().stream().noneMatch(p->p.id().getPath().equals(provinceMode)))
            throw new IllegalArgumentException("Unknown province mode: "+provinceMode);
        this.provinceMode=provinceMode;
    }
    private static boolean includesProvince(String mode,List<String> provinces,String name) {
        return mode.equals(name)||mode.equals("all")&&provinces.contains(name);
    }
    @Override protected MapCodec<? extends ChunkGenerator> codec() { return CODEC; }

    @Override public synchronized ChunkGeneratorStructureState createState(HolderLookup<StructureSet> structures, RandomState unused, long seed) {
        WorldgenContext world = new WorldgenContext(seed,provinceMode,provinceSet,layoutRevision,environmentRevision,terrainRevision);
        world.vanillaTrees=trees==TreeStyle.VANILLA;
        ((BackcountryBiomeSource)biomeSource).bind(world);
        var original = settings.value();
        var r = original.noiseRouter();
        // Keep vanilla caves, aquifers and ore veins below Y=24; blend into mountain mass by Y=48.
        DensityFunction blend = DensityFunctions.yClampedGradient(24, 48, 0, 1);
        DensityFunction density = DensityFunctions.add(
            DensityFunctions.mul(new TerrainDensity(world, false), blend),
            DensityFunctions.mul(r.finalDensity(), DensityFunctions.add(DensityFunctions.constant(1), DensityFunctions.mul(blend, DensityFunctions.constant(-1)))));
        // Terrain 15 carves very large crystal caverns through both the vanilla underground and the mountain mass.
        var caverns = terrainRevision>=15 ? new CrystalCaverns(world) : null;
        if(caverns!=null)density = DensityFunctions.min(density, new CavernDensity(caverns));
        // Terrain 18: aquifers around a cavern stay dry. A hall spans many aquifer cells, and their
        // different water and lava levels stood as flat walls of fluid across the open hall.
        DensityFunction flooded = caverns!=null&&terrainRevision>=18 ? new CavernDryness(caverns, r.fluidLevelFloodednessNoise()) : r.fluidLevelFloodednessNoise();
        var router = new NoiseRouter(r.barrierNoise(), flooded, r.fluidLevelSpreadNoise(), r.lavaNoise(),
            // Continentalness from the real land, so the first spawn search finds dry ground.
            r.temperature(), r.vegetation(), DensityFunctions.cache2d(new SpawnLandDensity(world)), r.erosion(), r.depth(), r.ridges(),
            DensityFunctions.cache2d(new TerrainDensity(world, true)), density, r.veinToggle(), r.veinRidged(), r.veinGap());
        var boundSettings = new NoiseGeneratorSettings(NoiseSettings.create(MIN_Y, heightFor(terrainRevision), 1, 2),
            original.defaultBlock(), original.defaultFluid(), router, original.surfaceRule(), original.spawnTarget(),
            64, original.disableMobGeneration(), original.aquifersEnabled(), original.oreVeinsEnabled(), original.useLegacyRandomSource());
        var noise = RandomState.create(boundSettings, noises, seed);
        var delegate = new NoiseBasedChunkGenerator(biomeSource, Holder.direct(boundSettings));
        runtime = new Runtime(world, noise, delegate, new LandscapeDecorator(world), caverns);
        return super.createState(structures, noise, seed);
    }
    private Runtime active() {
        if (runtime == null) throw new IllegalStateException("Backcountry generator used before world seed initialization");
        return runtime;
    }
    public WorldgenContext context() { return active().world; }
    @Override public CompletableFuture<ChunkAccess> createBiomes(RandomState ignored, Blender blender, StructureManager structures, ChunkAccess chunk) {
        var r = active(); return r.delegate.createBiomes(r.noise, blender, structures, chunk);
    }
    @Override public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState ignored, StructureManager structures, ChunkAccess chunk) {
        var r = active(); return r.delegate.fillFromNoise(blender, r.noise, structures, chunk);
    }
    @Override public void applyCarvers(WorldGenRegion region, long seed, RandomState ignored, BiomeManager biomes, StructureManager structures, ChunkAccess chunk) {
        var r = active(); r.delegate.applyCarvers(region, seed, r.noise, biomes, structures, chunk);
        if(r.world.environmentRevision>=1) {
            // Vanilla carving follows surface construction. Keep the shallow
            // river/lake seal intact so a later cave cannot drain its sources.
            var p=new BlockPos.MutableBlockPos();int sx=chunk.getPos().getMinBlockX(),sz=chunk.getPos().getMinBlockZ();
            for(int x=sx;x<sx+16;x++)for(int z=sz;z<sz+16;z++) {
                var water=r.world.hydrology.columnAt(x,z);
                int lava=r.world.terrain.lavaPlaneAt(x,z);
                if(lava>=0) {
                    for(int y=water.bedY()-3;y<=lava;y++) {
                        chunk.setBlockState(p.set(x,y,z),y>water.bedY()?Blocks.LAVA.defaultBlockState():r.world.surface.rockAt(x,y,z));
                        if(y>water.bedY())chunk.markPosForPostProcessing(p);
                    }
                    continue;
                }
                if(r.world.terrain.tropicalInfluenceAt(x,z)>.999) {
                    var geo=r.world.terrain.tropical().geographyAt(x,z);
                    if(geo.crater()>.001) {
                        for(int y=Math.min(water.bedY()-4,(int)geo.peak()-50);y<=water.bedY();y++)
                            chunk.setBlockState(p.set(x,y,z),r.world.surface.rockAt(x,y,z));
                        continue;
                    }
                }
                if(!water.wet()) {
                    var seal=r.world.hydrology.dryBankSealAt(x,z);if(!seal.present())continue;
                    for(int y=seal.bottomY();y<=seal.topY();y++)
                        chunk.setBlockState(p.set(x,y,z),y==water.bedY()?r.world.surface.sampleAt(x,z).top():r.world.surface.rockAt(x,y,z));
                    continue;
                }
                for(int y=water.bedY()-(water.type()==com.owenbard.backcountry_wilds.hydrology.engine.WaterFeatureType.OCEAN?5:1);y<=water.waterY();y++) {
                    chunk.setBlockState(p.set(x,y,z),y>water.bedY()?r.world.surface.waterBlockAt(x,y,z,water):
                        y==water.bedY()?r.world.surface.sampleAt(x,z).top():r.world.surface.rockAt(x,y,z));
                    if(y>water.bedY())chunk.markPosForPostProcessing(p);
                }
            }
        }
    }
    @Override public void spawnOriginalMobs(WorldGenRegion region) {
        active().delegate.spawnOriginalMobs(region);
        // SPAWN follows LIGHT, whose neighbor dependencies finish all radius-one
        // FEATURES writers. Earlier repainting could block a neighbor's ore target
        // or miss host rock subsequently exposed by its lake feature.
        var center=region.getCenter();
        paintExposedHostRock(region,region.getChunk(center.x(),center.z()));
    }
    @Override public int getMinY() { return MIN_Y; }
    @Override public int getGenDepth() { return heightFor(terrainRevision); }
    @Override public int getSeaLevel() { return 64; }
    @Override public int getSpawnHeight(LevelHeightAccessor accessor) { return 100; }

    @Override public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor accessor, RandomState ignored) {
        var water = active().world.hydrology.columnAt(x, z);
        int y = water.bedY();
        int lava=active().world.terrain.lavaPlaneAt(x,z);
        if(lava>=0&&type.isOpaque().test(Blocks.LAVA.defaultBlockState()))y=lava;
        if (water.wet() && type.isOpaque().test(active().world.surface.waterBlockAt(x,water.waterY(),z,water))) y = water.waterY();
        return Math.clamp(y + 1, accessor.getMinY(), accessor.getMaxY() + 1);
    }
    @Override public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor accessor, RandomState ignored) {
        var r = active();
        var base = r.delegate.getBaseColumn(x, z, accessor, r.noise);
        var water = r.world.hydrology.columnAt(x, z);
        int lava=r.world.terrain.lavaPlaneAt(x,z);
        // Custom ocean shores may meet a seabed below the delegated cave boundary.
        // Their base query must agree with the solid interval restored after carving.
        var deepBank=r.world.environmentRevision>=2&&!water.wet()?r.world.hydrology.dryBankSealAt(x,z):null;
        // cliffRecessAt is false outside this span (always within Y65 to the bed).
        long recess=r.world.surface.cliffRecessSpan(x,z,water.bedY());int recessLow=(int)(recess>>32),recessHigh=(int)recess;
        BlockState[] blocks = new BlockState[accessor.getHeight()];
        for (int i = 0; i < blocks.length; i++) {
            int y = accessor.getMinY() + i;
            boolean ocean=water.type()==com.owenbard.backcountry_wilds.hydrology.engine.WaterFeatureType.OCEAN;
            blocks[i] = y < (ocean?water.bedY()-8:48) ? base.getBlock(y) : y <= water.bedY() ? Blocks.STONE.defaultBlockState() :
                y <= water.waterY() ? r.world.surface.waterBlockAt(x,y,z,water) : Blocks.AIR.defaultBlockState();
            if(y<48&&deepBank!=null&&deepBank.contains(y))blocks[i]=r.world.surface.rockAt(x,y,z);
            if(lava>=0&&y>water.bedY()&&y<=lava)blocks[i]=Blocks.LAVA.defaultBlockState();
            if(y>=recessLow&&y<=recessHigh&&r.world.surface.cliffRecessAt(x,y,z))blocks[i]=Blocks.AIR.defaultBlockState();
        }
        return new NoiseColumn(accessor.getMinY(), blocks);
    }

    @Override public void buildSurface(WorldGenRegion region, StructureManager structures, RandomState ignored, ChunkAccess chunk) {
        WorldgenVersionStamp.stamp(chunk,active().world);
        paintSurface(chunk);
    }
    /** Surface construction without the version stamp; the chunk benchmark calls this directly. */
    void paintSurface(ChunkAccess chunk) {
        var world = active().world;
        var pos = new BlockPos.MutableBlockPos();
        int startX = chunk.getPos().getMinBlockX(), startZ = chunk.getPos().getMinBlockZ();
        for (int x = startX; x < startX + 16; x++) for (int z = startZ; z < startZ + 16; z++) {
            var surface = world.surface.sampleAt(x, z);
            var water = surface.water();
            int natural = world.terrain.elevationAt(x, z);
            int lava=world.terrain.lavaPlaneAt(x,z);
            // cliffRecessAt is false outside this span (always within Y65 to the bed).
            long recess=world.surface.cliffRecessSpan(x,z,water.bedY());int recessLow=(int)(recess>>32),recessHigh=(int)recess;
            // Reconcile the exact column with noise interpolation before applying soils and water.
            int top = Math.max(natural + 8, chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x & 15, z & 15));
            for (int y = top; y >= Math.min(water.bedY() - 8, natural - 8); y--) {
                BlockState block;
                if (y > water.bedY()) block = lava>=0&&y<=lava?Blocks.LAVA.defaultBlockState():y <= water.waterY() ? world.surface.waterBlockAt(x,y,z,water) : Blocks.AIR.defaultBlockState();
                else if (y == water.bedY()) block = surface.top();
                else if (y > water.bedY() - surface.soilDepth()) block = world.surface.redInfluence(x,z)>0||world.surface.tropicalAt(x,z)||world.surface.rainforestAt(x,z)
                    ||world.terrainRevision>=com.owenbard.backcountry_wilds.core.WorldgenRevisions.LAKE_PLACES&&(surface.top().is(Blocks.SAND)||surface.top().is(Blocks.GRAVEL))?world.surface.fillerAt(surface):Blocks.DIRT.defaultBlockState();
                else block = world.surface.rockAt(x, y, z);
                if(y>=recessLow&&y<=recessHigh&&world.surface.cliffRecessAt(x,y,z))block=Blocks.AIR.defaultBlockState();
                chunk.setBlockState(pos.set(x, y, z), block);
                if (!block.getFluidState().isEmpty()) chunk.markPosForPostProcessing(pos);
            }
            // A lake can rise above its natural ground; fill its entire column to the shared level.
            for (int y = Math.max(top + 1, water.bedY() + 1); y <= water.waterY(); y++) {
                chunk.setBlockState(pos.set(x, y, z), world.surface.waterBlockAt(x,y,z,water));
            }
            // Pale rock on exposed cliff faces, including walls much taller than the soil band.
            int lowNeighbor = Math.min(Math.min(world.terrain.elevationAt(x - 1, z), world.terrain.elevationAt(x + 1, z)),
                Math.min(world.terrain.elevationAt(x, z - 1), world.terrain.elevationAt(x, z + 1)));
            boolean redFace=world.surface.weatheredFaceAt(x,z);
            if(redFace)lowNeighbor=Math.min(lowNeighbor,world.surface.cliffBottomY(x,z));
            for (int y = Math.max(48, lowNeighbor - 2); y < water.bedY() - (redFace?3:8); y++) {
                pos.set(x,y,z);
                if(redFace&&y>=recessLow&&y<=recessHigh&&world.surface.cliffRecessAt(x,y,z))chunk.setBlockState(pos,Blocks.AIR.defaultBlockState());
                else if (chunk.getBlockState(pos).is(Blocks.STONE)) chunk.setBlockState(pos, world.surface.rockAt(x, y, z));
            }
            for (int y = MIN_Y; y < MIN_Y + 5; y++) {
                if (y == MIN_Y || Math.floorMod(Hash64.mix(world.seed ^ ((long)x << 32) ^ z ^ y), 5) > y - MIN_Y)
                    chunk.setBlockState(pos.set(x, y, z), Blocks.BEDROCK.defaultBlockState());
            }
        }
        Heightmap.primeHeightmaps(chunk, java.util.EnumSet.of(Heightmap.Types.WORLD_SURFACE_WG, Heightmap.Types.OCEAN_FLOOR_WG));

    }
    @Override public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {
        super.applyBiomeDecoration(level, chunk, structures);
        if(!active().world.uniformTerrain)active().decorator.decorate(level, chunk);
        if(active().caverns!=null)active().caverns.decorate(level, chunk);
        if(active().world.layoutRevision>=11)freezeSnowyCountry(level,chunk);
    }
    /**
     * Layout 11: after trees and plants, snowy country gets a snow layer on the highest solid or
     * leafy block of each column and ice on still surface water, as the game does in its own
     * snowy biomes. It runs last so tree crowns carry snow too.
     */
    private void freezeSnowyCountry(WorldGenLevel level,ChunkAccess chunk) {
        var world=active().world;
        int sx=chunk.getPos().getMinBlockX(),sz=chunk.getPos().getMinBlockZ();
        if(world.provinces.snowinessAt(sx+8,sz+8)<-.08)return;
        var pos=new BlockPos.MutableBlockPos();var below=new BlockPos.MutableBlockPos();
        var snow=Blocks.SNOW.defaultBlockState();
        for(int x=sx;x<sx+16;x++)for(int z=sz;z<sz+16;z++) {
            if(!world.provinces.snowyAt(x,z))continue;
            int top=level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,x,z);
            pos.set(x,top,z);below.set(x,top-1,z);
            var ground=level.getBlockState(below);
            if(ground.is(Blocks.WATER)&&level.getFluidState(below).isSource()) {
                level.setBlock(below,Blocks.ICE.defaultBlockState(),2);continue;
            }
            // Ground snow is the surface pass's (it leaves steep faces bare); this adds snow on crowns, logs and boulders.
            if(top-1<=world.hydrology.columnAt(x,z).bedY())continue;
            if(!level.getBlockState(pos).isAir()||!snow.canSurvive(level,pos))continue;
            level.setBlock(pos,snow,2);
            if(ground.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.SNOWY))
                level.setBlock(below,ground.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.SNOWY,true),2);
        }
    }
    private void paintExposedHostRock(WorldGenRegion level,ChunkAccess chunk) {
        var world=active().world;
        int sx=chunk.getPos().getMinBlockX(),sz=chunk.getPos().getMinBlockZ();
        var position=new BlockPos.MutableBlockPos();var neighbor=new BlockPos.MutableBlockPos();
        Direction[] directions=Direction.values();
        ChunkAccess[] cardinal=new ChunkAccess[directions.length];
        for(int x=sx;x<sx+16;x++)for(int z=sz;z<sz+16;z++) {
            boolean rainforest=world.environmentRevision>=8&&world.surface.rainforestAt(x,z);
            if(!rainforest&&!world.surface.sandstoneAt(x,z)&&!world.surface.paleNorthernAt(x,z))continue;
            int top=world.hydrology.columnAt(x,z).bedY()-2;
            for(int y=48;y<top;y++) {
                position.set(x,y,z);var block=chunk.getBlockState(position);
                if(!block.is(Blocks.STONE)&&!block.is(Blocks.ANDESITE)&&!block.is(Blocks.DIORITE)
                    &&!block.is(Blocks.GRANITE)&&!block.is(Blocks.TUFF)&&!(rainforest&&(block.is(Blocks.DEEPSLATE)||block.is(Blocks.DIRT))))continue;
                // Carvers and recesses can expose rock behind the original surface skin.
                // Repaint only exposed host rock after ores; retain caves, ores and soils.
                for(Direction direction:directions) {
                    neighbor.set(x+direction.getStepX(),y+direction.getStepY(),z+direction.getStepZ());
                    ChunkAccess adjacentChunk=chunk;
                    if(neighbor.getX()<sx||neighbor.getX()>=sx+16||neighbor.getZ()<sz||neighbor.getZ()>=sz+16) {
                        int index=direction.ordinal();adjacentChunk=cardinal[index];
                        if(adjacentChunk==null) {
                            // Read the dependency cache directly; SPAWN has no block-write
                            // zone. BIOMES is the permitted radius-one request, while LIGHT's
                            // accumulated prerequisites have already finished FEATURES.
                            adjacentChunk=level.getChunk(neighbor.getX()>>4,neighbor.getZ()>>4,
                                net.minecraft.world.level.chunk.status.ChunkStatus.BIOMES,false);
                            if(adjacentChunk==null||!adjacentChunk.getPersistedStatus().isOrAfter(net.minecraft.world.level.chunk.status.ChunkStatus.FEATURES))
                                throw new IllegalStateException("Sandstone repaint before neighboring features completed");
                            cardinal[index]=adjacentChunk;
                        }
                    }
                    var adjacent=adjacentChunk.getBlockState(neighbor);
                    if(adjacent.isAir()||!adjacent.getFluidState().isEmpty()) {
                        chunk.setBlockState(position,world.surface.rockAt(x,y,z));break;
                    }
                }
            }
        }
    }
    @Override public void addDebugScreenInfo(List<String> info, RandomState ignored, BlockPos pos) {
        if (runtime == null) return;
        var s = active().world.surface.sampleAt(pos.getX(), pos.getZ());
        info.add("Backcountry: " + active().world.provinces.describeAt(pos.getX(),pos.getZ()) + " / " + s.vegetation().zone() + " / " + s.water().type());
        info.add("Terrain Y=" + s.water().bedY() + " slope=" + String.format(java.util.Locale.ROOT, "%.2f", s.slope()));
    }
}
