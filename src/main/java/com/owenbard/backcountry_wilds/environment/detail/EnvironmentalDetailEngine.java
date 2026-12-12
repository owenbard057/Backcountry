package com.owenbard.backcountry_wilds.environment.detail;

import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.core.noise.Hash64;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import java.util.*;
import static com.owenbard.backcountry_wilds.environment.detail.DetailPiece.*;

/** Downstream environment revision 4 detail compositions. Older worlds do no sampling or writes. */
public final class EnvironmentalDetailEngine {
    private final WorldgenContext world;
    private final DetailPieceRegistry library;
    private final DetailCandidatePlanner planner;
    private final BoundedCache<DetailPlacementContext> contexts=new BoundedCache<>(2048);
    private final BoundedCache<DetailGeometry.Column> columns=new BoundedCache<>(4096);
    public EnvironmentalDetailEngine(WorldgenContext world) {
        this.world=world;library=DetailPieceRegistry.load();planner=new DetailCandidatePlanner(world.seed,library,this::contextAt,world.environmentRevision>=5);
    }
    public DetailPieceRegistry library() { return library; }
    public DetailPlacementContext contextAt(int x,int z) { return contexts.get(x,z,k->{
        var s=world.surface.sampleAt(x,z);var c=world.terrain.advancedContextAt(x,z);var climate=world.climate.sampleAt(x,z);
        var weights=new LinkedHashMap<String,Double>();world.vegetation.ecology().influencesAt(x,z).forEach(p->weights.put(p.province().id().getPath(),p.weight()));
        boolean near=s.water().wet();
        if(!near&&s.water().bankMoisture()>.02) {
            for(int distance:new int[]{4,8,16,24}) {
                for(int[] direction:new int[][]{{1,0},{-1,0},{0,1},{0,-1},{1,1},{-1,1},{1,-1},{-1,-1}})
                    if(world.hydrology.columnAt(x+direction[0]*distance,z+direction[1]*distance).wet()){near=true;break;}
                if(near)break;
            }
        }
        if(!near&&world.terrain.rainforest()!=null&&world.surface.rainforestInfluence(x,z)>.3){
            var coast=world.terrain.rainforest().coastAt(x,z);
            if(coast.distance()>-20&&coast.distance()<160)for(int distance:new int[]{12,32,64,96,160}){
                var sea=world.hydrology.columnAt(x-(int)Math.round(coast.normalX()*distance),z-(int)Math.round(coast.normalZ()*distance));
                if(sea.wet()&&sea.waterY()==64){near=true;break;}
            }
        }
        int y=s.water().bedY();
        double cliff=measuredCliffUpslope(x,z,c.flowX(),c.flowZ());
        return new DetailPlacementContext(x,y,z,weights,s.slope(),c.curvature(),c.erosion(),c.deposition(),c.exposure(),climate.moisture(),
            s.vegetation().canopyDensity(),c.accumulation(),s.water().bankMoisture(),c.flowX(),c.flowZ(),s.water().wet(),near,
            !s.snow()&&world.vegetation.alpineEcology().allowsVegetationAt(x,y+1,z),cliff);
    }); }
    private double measuredCliffUpslope(int x,int z,double flowX,double flowZ) {
        double length=Math.hypot(flowX,flowZ);if(length<.01)return 0;
        double ux=-flowX/length,uz=-flowZ/length;
        int anchor=world.terrain.elevationAt(x,z),previous=anchor;double steepest=0;
        for(int distance=8;distance<=32;distance+=8) {
            int next=world.terrain.elevationAt(x+(int)Math.round(ux*distance),z+(int)Math.round(uz*distance));
            steepest=Math.max(steepest,(next-previous)/8.0);previous=next;
        }
        return Math.clamp((steepest-.85)/1.2,0,1)*Math.clamp((previous-anchor-8)/16.0,0,1);
    }
    public List<DetailCandidatePlanner.Candidate> candidates(int minX,int minZ,int maxX,int maxZ) {
        if(world.environmentRevision<4||world.terrainRevision<2)return List.of();
        return planner.candidates(minX,minZ,maxX,maxZ);
    }
    /** Includes nearby rejected cells with their immutable environmental context and reason. */
    public List<DetailCandidatePlanner.Candidate> inspectAt(int x,int z) {
        if(world.environmentRevision<4||world.terrainRevision<2)return List.of();
        var out=new ArrayList<DetailCandidatePlanner.Candidate>();int gx=Math.floorDiv(x,DetailCandidatePlanner.CELL),gz=Math.floorDiv(z,DetailCandidatePlanner.CELL);
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)out.add(planner.inspectCell(gx+dx,gz+dz));return List.copyOf(out);
    }
    private DetailGeometry.Column columnAt(int x,int z) { return columns.get(x,z,k->{
        var s=world.surface.sampleAt(x,z);return new DetailGeometry.Column(s.water().bedY(),s.water().wet(),
            !s.snow()&&world.vegetation.alpineEcology().allowsVegetationAt(x,s.water().bedY()+1,z));
    }); }
    public void decorate(WorldGenLevel level,ChunkAccess chunk) {
        if(world.environmentRevision<4||world.terrainRevision<2)return;
        // Vanilla structures have already run. Their stone/soil cannot be distinguished by
        // block material, so conservatively leave every referenced structure chunk intact.
        if(chunk.hasAnyStructureReferences()||chunk.getAllStarts().values().stream().anyMatch(start->start.isValid()))return;
        int minX=chunk.getPos().getMinBlockX(),minZ=chunk.getPos().getMinBlockZ();
        for(var candidate:candidates(minX,minZ,minX+15,minZ+15)) {
            // Preserve a log's entire column and a one-block collar before rocks/soil can bury it.
            var blocked=new HashSet<Long>();
            var inspected=new HashSet<Long>();
            DetailGeometry.emit(candidate,minX,minZ,minX+15,minZ+15,this::columnAt,v->{
                long key=((long)v.x()<<32)^(v.z()&0xffffffffL);
                boolean geological=v.material()!=Material.LOG&&v.material()!=Material.FERN&&v.material()!=Material.SHRUB&&v.material()!=Material.LITTER;
                if(geological&&blocked.contains(key))return;
                int ground=columnAt(v.x(),v.z()).y();
                if(geological&&inspected.add(key))for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)for(int y=ground-3;y<=ground+10;y++) {
                    // Cross-chunk writes and reads of vegetation do not decide the piece itself.
                    // Restrict safety reads to the current chunk, whose vegetation has run already.
                    int px=v.x()+dx,pz=v.z()+dz;
                    if(px<minX||px>minX+15||pz<minZ||pz>minZ+15)continue;
                    if(level.getBlockState(new BlockPos(px,y,pz)).is(BlockTags.LOGS)){blocked.add(key);return;}
                }
                var pos=new BlockPos(v.x(),v.y(),v.z());var old=level.getBlockState(pos);
                if(!old.getFluidState().isEmpty()||old.is(BlockTags.LOGS)||old.is(BlockTags.LEAVES)||old.hasBlockEntity())return;
                var state=materialAt(v,candidate);boolean plant=v.material()==Material.FERN||v.material()==Material.SHRUB||v.material()==Material.LITTER;
                if(plant) {
                    if(old.isAir()&&state.canSurvive(level,pos))level.setBlock(pos,state,2);return;
                }
                if(!replaceable(old)||v.y()<level.getMinY()||v.y()>level.getMaxY())return;
                if(old.isAir()&&!level.getBlockState(pos.below()).isSolid())return;
                level.setBlock(pos,state,2);
                if(world.environmentRevision>=8&&v.material()==Material.LOG&&candidate.piece().id().equals("ancient_nurse_log")){
                    var above=pos.above();long wet=com.owenbard.backcountry_wilds.core.noise.Hash64.mix(candidate.salt()^v.x()*733L^v.z()*1729L);
                    if(level.getBlockState(above).isAir()&&(wet&3)!=0)level.setBlock(above,Blocks.MOSS_CARPET.defaultBlockState(),2);
                    if((wet&31)==1&&level.getBlockState(above.above()).isAir()&&level.getBlockState(above).is(Blocks.MOSS_CARPET)){
                        level.setBlock(above,Blocks.MOSS_BLOCK.defaultBlockState(),2);
                        var seedling=Blocks.SPRUCE_SAPLING.defaultBlockState();if(seedling.canSurvive(level,above.above()))level.setBlock(above.above(),seedling,2);
                    }
                }
            },world.environmentRevision>=5,world.environmentRevision>=6);
        }
    }
    private BlockState materialAt(DetailGeometry.Voxel v,DetailCandidatePlanner.Candidate candidate) {
        // Wood stays one species per composition. Soil/understory palettes mix spatially through
        // province weights, with stable sorted keys across JVMs and no dominant-province switch.
        long salt=candidate.salt();if(v.material()!=Material.LOG)salt=Hash64.mix(salt^v.x()*0x9e3779b97f4a7c15L^v.z()*0xc2b2ae3d27d4eb4fL);
        String province=DetailPiece.weightedProvince(candidate.context().provinceWeights(),salt);
        return switch(v.material()) {
            case ROCK -> world.surface.rockAt(v.x(),v.y(),v.z());
            case MOSS_ROCK -> province.equals("ancient_rainforest")?Blocks.MOSSY_COBBLESTONE.defaultBlockState():world.surface.rockAt(v.x(),v.y(),v.z());
            case GRAVEL -> Blocks.GRAVEL.defaultBlockState();
            case SOIL -> (province.equals("red_canyon_country")?Blocks.COARSE_DIRT:Blocks.PODZOL).defaultBlockState();
            case MOSS -> (province.equals("red_canyon_country")?Blocks.COARSE_DIRT:Blocks.MOSS_BLOCK).defaultBlockState();
            case LOG -> (province.equals("tropical_archipelago")?Blocks.JUNGLE_LOG:province.equals("red_canyon_country")?Blocks.OAK_LOG:Blocks.SPRUCE_LOG).defaultBlockState()
                .setValue(RotatedPillarBlock.AXIS,(v.rotation()&1)==0?Direction.Axis.X:Direction.Axis.Z);
            case FERN -> Blocks.FERN.defaultBlockState();
            case SHRUB -> (province.equals("red_canyon_country")?Blocks.DEAD_BUSH:province.equals("tropical_archipelago")?Blocks.FERN:Blocks.SWEET_BERRY_BUSH).defaultBlockState();
            case LITTER -> Blocks.LEAF_LITTER.defaultBlockState();
        };
    }
    private boolean replaceable(BlockState state) {
        return state.isAir()||state.is(Blocks.SHORT_GRASS)||state.is(Blocks.FERN)||state.is(Blocks.DEAD_BUSH)
            ||state.is(Blocks.GRASS_BLOCK)||state.is(Blocks.DIRT)||state.is(Blocks.COARSE_DIRT)||state.is(Blocks.PODZOL)||state.is(Blocks.MOSS_BLOCK)
            ||world.environmentRevision>=8&&(state.is(Blocks.DEEPSLATE)||state.is(Blocks.TUFF)||state.is(Blocks.MOSSY_COBBLESTONE))||state.is(Blocks.STONE)||state.is(Blocks.GRANITE)||state.is(Blocks.DIORITE)||state.is(Blocks.ANDESITE)
            ||state.is(Blocks.SANDSTONE)||state.is(Blocks.RED_SANDSTONE)||state.is(Blocks.SAND)||state.is(Blocks.RED_SAND)
            ||state.is(Blocks.GRAVEL)||state.is(Blocks.BASALT)||state.is(Blocks.BLACKSTONE)||state.is(Blocks.TERRACOTTA)
            ||state.is(BlockTags.TERRACOTTA)&&!state.is(BlockTags.GLAZED_TERRACOTTA);
    }
}
