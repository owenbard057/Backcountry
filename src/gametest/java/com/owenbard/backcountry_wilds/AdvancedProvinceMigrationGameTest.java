package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.*;
import java.util.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;

/** Per-family actual acceptance. Profiles must be activated explicitly; this test never activates them. */
public final class AdvancedProvinceMigrationGameTest {
    private record Site(int x,int z) {}
    private record Candidate(Site site,double slope) {}
    private record TerrainSite(Site site,List<BlockPos> voids) {}
    private record ProtectedSource(BlockPos pos,boolean lava) {}
    private record ProtectedChecks(Set<BlockPos> sources,Set<BlockPos> banks,Set<ChunkPos> forced) {}
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    private static BackcountryChunkGenerator generator(ServerLevel level){return (BackcountryChunkGenerator)level.getChunkSource().getGenerator();}
    private static void evidence(String value){
        System.out.println(value);Backcountry.LOGGER.info(value);
        try{java.nio.file.Files.writeString(java.nio.file.Path.of("advanced-migration-evidence.txt"),value+System.lineSeparator(),java.nio.file.StandardOpenOption.CREATE,java.nio.file.StandardOpenOption.APPEND);}
        catch(java.io.IOException failure){throw new java.io.UncheckedIOException(failure);}
    }
    private static ServerLevel level(GameTestHelper helper,String fixture,String family) {
        var level=helper.getLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION,Backcountry.id(fixture)));
        check(level!=null,"Missing disposable migration fixture "+fixture);var w=generator(level).context();
        check(w.layoutRevision==2&&w.environmentRevision==2&&w.terrainRevision==2&&!w.uniformTerrain,"Migration fixture has mismatched generator revisions");
        var provinces=w.provinces.registeredProvinces();check(provinces.size()==1&&provinces.iterator().next().id().getPath().equals(family),"Migration fixture is not pure "+family);
        check(provinces.iterator().next().terrain().advancedProfile().enabled(),"Actual migration profile not activated: "+family);return level;
    }
    private static DensityFunction density(WorldgenContext w) throws ReflectiveOperationException {
        var ctor=Class.forName("com.owenbard.backcountry_wilds.worldgen.TerrainDensity").getDeclaredConstructor(WorldgenContext.class,boolean.class);
        ctor.setAccessible(true);return (DensityFunction)ctor.newInstance(w,false);
    }
    private static double slope(WorldgenContext w,int x,int z) {
        double h=w.terrain.baseSampleAt(x,z).preciseElevation();return Math.max(Math.abs(w.terrain.baseSampleAt(x+6,z).preciseElevation()-h),Math.abs(w.terrain.baseSampleAt(x,z+6).preciseElevation()-h))/6;
    }
    private static void candidate(WorldgenContext w,List<Candidate> result,int x,int z) {
        double h=w.terrain.baseSampleAt(x,z).preciseElevation();if(h>80&&h<440)result.add(new Candidate(new Site(x,z),slope(w,x,z)));
    }
    private static TerrainSite site(WorldgenContext w,String family) {
        var candidates=new ArrayList<Candidate>();
        if(family.equals("tropical_archipelago")) {
            // Ordinary islands exercise their real dry rock; the protected volcano is tested separately.
            for(int gx=-1;gx<=0;gx++)for(int gz=-1;gz<=0;gz++) {
                var island=w.terrain.tropical().islandAt(gx,gz);if(island.volcano())continue;
                for(int u=-3;u<=3;u++)for(int v=-3;v<=3;v++) {
                    int x=(int)Math.round(island.x()+u*112),z=(int)Math.round(island.z()+v*112);
                    candidate(w,candidates,Math.floorDiv(x,16)*16,Math.floorDiv(z,16)*16);
                }
            }
        }else for(int x=-2048;x<=2048;x+=256)for(int z=-2048;z<=2048;z+=256)candidate(w,candidates,x,z);
        candidates.sort(Comparator.comparingDouble(Candidate::slope).reversed());TerrainSite best=null;
        for(var candidate:candidates.subList(0,Math.min(12,candidates.size()))) {
            var voids=new ArrayList<BlockPos>();int dry=0;var site=candidate.site;
            for(int x=site.x-6;x<=site.x+6;x+=3)for(int z=site.z-6;z<=site.z+6;z+=3) {
                var water=w.hydrology.columnAt(x,z);if(water.wet())continue;dry++;
                for(int y=Math.max(65,water.bedY()-48);y<=water.bedY()-3;y++)if(w.surface.cliffRecessAt(x,y,z))voids.add(new BlockPos(x,y,z));
            }
            if(dry<20)continue;
            if(best==null||voids.size()>best.voids.size())best=new TerrainSite(site,List.copyOf(voids));
            if(voids.size()>=8)break;
        }
        check(best!=null,"Bounded migration search found no dry terrain fixture "+family);
        // Low-relief Northern and Tropical may have no exposed cavity in this small window.
        // Report zero explicitly rather than manufacturing a cliff or claiming 3D coverage.
        if(family.equals("granite_highlands")||family.equals("red_canyon_country"))check(best.voids.size()>=4,"Bounded rocky migration fixture lacks actual recess coverage "+family);
        return best;
    }
    private static List<ChunkPos> window(Site site) {
        var result=new ArrayList<ChunkPos>();int cx=Math.floorDiv(site.x,16),cz=Math.floorDiv(site.z,16);
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)result.add(new ChunkPos(cx+dx,cz+dz));return result;
    }
    private static ChunkAccess chunk(ServerLevel level,int x,int z,ChunkStatus status) {
        var chunk=level.getChunkSource().getChunk(Math.floorDiv(x,16),Math.floorDiv(z,16),status,true);
        var stamp=WorldgenVersionStamp.version(chunk);
        check(stamp!=null&&stamp.layout()==2&&stamp.environment()==2&&stamp.terrain()==2,"Generated migration chunk missing terrain2 stamp "+chunk.getPos()+" status="+status);return chunk;
    }
    private static void agreement(ServerLevel level,TerrainSite site,DensityFunction density,ChunkStatus status,String family) {
        var requests=window(site.site);if(status==ChunkStatus.CARVERS)Collections.reverse(requests);
        for(var cp:requests)chunk(level,cp.getMinBlockX(),cp.getMinBlockZ(),status);
        var g=generator(level);var w=g.context();var columns=new HashMap<Long,NoiseColumn>();
        for(var p:site.voids) {
            long key=((long)p.getX()<<32)^(p.getZ()&0xffffffffL);
            var base=columns.computeIfAbsent(key,k->g.getBaseColumn(p.getX(),p.getZ(),level,level.getChunkSource().randomState()));
            check(density.compute(new DensityFunction.SinglePointContext(p.getX(),p.getY(),p.getZ()))<0,"Migration density refilled shared recess "+family+" "+status+" "+p);
            check(base.getBlock(p.getY()).isAir(),"Migration base-column refilled shared recess "+family+" "+p);
            // Direct ChunkAccess prevents an accidental FULL request while examining SURFACE/CARVERS.
            check(chunk(level,p.getX(),p.getZ(),status).getBlockState(p).isAir(),"Actual migration stage refilled shared recess "+family+" "+status+" "+p);
        }
        int caps=0;
        for(int x=site.site.x-6;x<=site.site.x+6;x+=3)for(int z=site.site.z-6;z<=site.site.z+6;z+=3) {
            var water=w.hydrology.columnAt(x,z);if(water.wet())continue;
            var p=new BlockPos(x,water.bedY(),z);int bx=x,bz=z;long key=((long)x<<32)^(z&0xffffffffL);
            var base=columns.computeIfAbsent(key,k->g.getBaseColumn(bx,bz,level,level.getChunkSource().randomState()));
            check(density.compute(new DensityFunction.SinglePointContext(x,p.getY(),z))>0&&!w.surface.cliffRecessAt(x,p.getY(),z),"Migrated surface cap became a modeled void "+family+" "+p);
            var actual=chunk(level,x,z,status);check(actual.getBlockState(p).isSolid()&&base.getBlock(p.getY()).isSolid(),"Migrated base/actual cap lacks support "+family+" "+status+" "+p);
            if(status==ChunkStatus.SURFACE) {
                int height=g.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,level,level.getChunkSource().randomState());
                check(height==water.bedY()+1&&actual.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,x&15,z&15)+1==height,"Migrated SURFACE height query disagrees with actual cap "+family+" "+p);
            }
            caps++;
        }
        check(caps>=20,"Insufficient real migrated cap coverage");evidence("MIGRATION ACTUAL family="+family+" seed="+w.seed+" stage="+status+" site="+site.site+" voids="+site.voids.size()+" supportedCaps="+caps+" windowRequests=9");
    }
    private static void underground(ServerLevel level,TerrainSite site,String family) {
        int coal=0,iron=0,caves=0,bedrock=0;
        for(var cp:window(site.site)) {
            var chunk=level.getChunk(cp.x(),cp.z());
            for(int dx=0;dx<16;dx+=4)for(int dz=0;dz<16;dz+=4) {
                int x=cp.getMinBlockX()+dx,z=cp.getMinBlockZ()+dz;
                if(chunk.getBlockState(new BlockPos(x,-64,z)).is(Blocks.BEDROCK))bedrock++;
                for(int y=-59;y<=96;y++) {
                    var b=chunk.getBlockState(new BlockPos(x,y,z));
                    if(b.is(Blocks.COAL_ORE)||b.is(Blocks.DEEPSLATE_COAL_ORE))coal++;
                    if(b.is(BlockTags.IRON_ORES))iron++;if(y<24&&b.isAir())caves++;
                }
            }
        }
        check(bedrock==144&&coal>0&&iron>0&&caves>0,"Migrated real underground resources missing "+family+" bedrock="+bedrock+" coal="+coal+" iron="+iron+" caves="+caves);
        // Deliberately no base-column equality below48: delegated carvers may change deep blocks.
        evidence("MIGRATION UNDERGROUND family="+family+" columns=144 bedrock="+bedrock+" coal="+coal+" iron="+iron+" caveAir="+caves);
    }
    private static Site northernLake(WorldgenContext w) {
        for(int cx=-3;cx<=3;cx++)for(int cz=-3;cz<=3;cz++) {
            var lake=w.terrain.northern().smallLake(cx,cz);
            for(double fraction:new double[]{0,.3,-.3}) {
                int x=(int)Math.round(lake.x()+lake.rx()*fraction),z=(int)Math.round(lake.z());var n=w.terrain.northern().sampleAt(x,z);
                if(n.lakeLevel()>=0&&n.height()<n.lakeLevel())return new Site(x,z);
            }
        }
        throw new AssertionError("Bounded native Northern reservoir fixture missing");
    }
    private static List<ProtectedSource> sources(WorldgenContext w,String family,List<Site> dryCays) {
        var result=new ArrayList<ProtectedSource>();
        if(family.equals("great_northern_forest")) {
            var p=northernLake(w);var water=w.hydrology.columnAt(p.x,p.z);check(water.wet(),"Accepted native Northern lake dried under migration");
            result.add(new ProtectedSource(new BlockPos(p.x,water.waterY(),p.z),false));
        }
        if(family.equals("tropical_archipelago")) {
            var ocean=new Site(-1,-1);check(w.terrain.oceanPlaneAt(ocean.x,ocean.z)==64,"Native tropical ocean plane changed");
            result.add(new ProtectedSource(new BlockPos(ocean.x,64,ocean.z),false));
            boolean found=false;
            search:for(int gx=-4;gx<=-2;gx++)for(int gz=-4;gz<=-2;gz++) {
                var cays=w.terrain.tropical().smallCaysAt(gx,gz);if(cays.size()<3)continue;
                for(var c:cays.subList(0,2))dryCays.add(new Site((int)Math.round(c.x()),(int)Math.round(c.z())));
                var gap=new Site((int)Math.round((cays.get(0).x()+cays.get(1).x())*.5),(int)Math.round((cays.get(0).z()+cays.get(1).z())*.5));
                check(w.terrain.oceanPlaneAt(gap.x,gap.z)==64,"Native cay-chain water separation disappeared");result.add(new ProtectedSource(new BlockPos(gap.x,64,gap.z),false));found=true;break search;
            }
            check(found,"Bounded native cay fixture missing");
            found=false;
            search:for(int gx=-4;gx<=4;gx++)for(int gz=-4;gz<=4;gz++) {
                var volcano=w.terrain.tropical().islandAt(gx,gz);if(!volcano.volcano())continue;
                int x=(int)Math.round(volcano.x()),z=(int)Math.round(volcano.z()),plane=w.terrain.lavaPlaneAt(x,z);if(plane<0)continue;
                result.add(new ProtectedSource(new BlockPos(x,plane,z),true));
                // One real lava-edge source tests the geographic authorization boundary.
                for(int offset=1;offset<=54;offset++) {
                    int here=w.terrain.lavaPlaneAt(x+offset,z);
                    if(here==plane&&w.terrain.lavaPlaneAt(x+offset+1,z)<0){result.add(new ProtectedSource(new BlockPos(x+offset,plane,z),true));break;}
                }
                check(result.stream().filter(ProtectedSource::lava).count()==2,"No bounded actual caldera edge source");found=true;break search;
            }
            check(found,"Bounded accepted native caldera fixture missing");
        }
        return result;
    }
    private static ProtectedChecks protect(ServerLevel level,List<ProtectedSource> sources,List<Site> cays,String family) {
        var g=generator(level);var w=g.context();var forced=new HashSet<ChunkPos>();var banks=new HashSet<BlockPos>();var wet=new HashSet<BlockPos>();
        for(var source:sources) {
            var p=source.pos;var water=w.hydrology.columnAt(p.getX(),p.getZ());int bed=water.bedY();
            for(var status:List.of(ChunkStatus.SURFACE,ChunkStatus.CARVERS,ChunkStatus.FULL)) {
                var actual=chunk(level,p.getX(),p.getZ(),status);var base=g.getBaseColumn(p.getX(),p.getZ(),level,level.getChunkSource().randomState());
                var fluid=source.lava?FluidTags.LAVA:FluidTags.WATER;
                check(actual.getFluidState(p).is(fluid)&&base.getBlock(p.getY()).getFluidState().is(fluid),"Migrated protected fluid/base-column changed "+family+" "+status+" "+p);
                var floor=new BlockPos(p.getX(),bed,p.getZ());
                check(actual.getBlockState(floor).isSolid()&&base.getBlock(bed).isSolid()&&!w.surface.cliffRecessAt(p.getX(),bed,p.getZ()),"Advanced geology opened protected reservoir floor "+family+" "+floor);
            }
            wet.add(p);level.scheduleTick(p,source.lava?Fluids.LAVA:Fluids.WATER,1);
            var cp=new ChunkPos(Math.floorDiv(p.getX(),16),Math.floorDiv(p.getZ(),16));forced.add(cp);
            for(var direction:Direction.Plane.HORIZONTAL) {
                var edge=p.relative(direction);var neighbor=w.hydrology.columnAt(edge.getX(),edge.getZ());
                boolean adjacentFluid=source.lava?w.terrain.lavaPlaneAt(edge.getX(),edge.getZ())>=p.getY():neighbor.wet();
                if(adjacentFluid)continue;
                check(neighbor.bedY()>=p.getY(),"Native reservoir has an unmodeled lower dry contact "+edge);
                var actual=chunk(level,edge.getX(),edge.getZ(),ChunkStatus.FULL);
                check(actual.getBlockState(edge).isSolid()&&actual.getFluidState(edge).isEmpty()&&!w.surface.cliffRecessAt(edge.getX(),edge.getY(),edge.getZ()),"Migrated reservoir side contact is unsealed "+edge);
                banks.add(edge);forced.add(new ChunkPos(Math.floorDiv(edge.getX(),16),Math.floorDiv(edge.getZ(),16)));
            }
        }
        for(var cay:cays) {
            var geography=w.terrain.tropical().geographyAt(cay.x,cay.z);var water=w.hydrology.columnAt(cay.x,cay.z);
            check(geography.smallCay()&&!water.wet()&&water.bedY()>64,"Migrated tiny cay lost dry identity "+cay);
            for(var status:List.of(ChunkStatus.SURFACE,ChunkStatus.CARVERS,ChunkStatus.FULL)) {
                var actual=chunk(level,cay.x,cay.z,status);var p=new BlockPos(cay.x,water.bedY(),cay.z);
                check(actual.getBlockState(p).isSolid()&&actual.getFluidState(p).isEmpty(),"Migrated cay cap/root terrain unsupported "+status+" "+p);
            }
        }
        for(var cp:forced)level.setChunkForced(cp.x(),cp.z(),true);
        evidence("MIGRATION PROTECTED family="+family+" sourceChecks="+wet.size()+" dryContacts="+banks.size()+" dryCayCaps="+cays.size()+" additionalChunks="+forced.size());
        return new ProtectedChecks(Set.copyOf(wet),Set.copyOf(banks),Set.copyOf(forced));
    }
    private static void verify(GameTestHelper helper,String fixture,String family) throws ReflectiveOperationException {
        var level=level(helper,fixture,family);var w=generator(level).context();var site=site(w,family);var density=density(w);
        for(var status:List.of(ChunkStatus.SURFACE,ChunkStatus.CARVERS,ChunkStatus.FULL))agreement(level,site,density,status,family);
        underground(level,site,family);var cays=new ArrayList<Site>();var sources=sources(w,family,cays);var protectedChecks=protect(level,sources,cays,family);
        if(sources.isEmpty()){helper.succeed();return;}
        helper.runAtTickTime(120,()->{
            try {
                for(var source:sources)check(level.getFluidState(source.pos).is(source.lava?FluidTags.LAVA:FluidTags.WATER)&&level.getFluidState(source.pos).isSource(),"Migrated protected reservoir drained after ticks "+family+" "+source.pos);
                for(var bank:protectedChecks.banks)check(level.getFluidState(bank).isEmpty()&&level.getBlockState(bank).isSolid(),"Migrated protected source breached dry contact after ticks "+family+" "+bank);
                evidence("MIGRATION PROTECTED AFTER family="+family+" ticks=120 sources="+protectedChecks.sources.size()+" dryContacts="+protectedChecks.banks.size());helper.succeed();
            }finally{for(var cp:protectedChecks.forced)level.setChunkForced(cp.x(),cp.z(),false);}
        });
    }
    @GameTest(maxTicks=2400) public void redMigrationActualColumns(GameTestHelper helper) throws ReflectiveOperationException {verify(helper,"advanced_red","red_canyon_country");}
    @GameTest(maxTicks=2400) public void graniteMigrationActualColumns(GameTestHelper helper) throws ReflectiveOperationException {verify(helper,"advanced_granite","granite_highlands");}
    @GameTest(maxTicks=2400) public void northernMigrationActualColumns(GameTestHelper helper) throws ReflectiveOperationException {verify(helper,"advanced_northern","great_northern_forest");}
    @GameTest(maxTicks=2400) public void tropicalMigrationActualColumns(GameTestHelper helper) throws ReflectiveOperationException {verify(helper,"advanced_tropical","tropical_archipelago");}
}
