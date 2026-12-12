package com.owenbard.backcountry_wilds.worldgen;

import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.core.noise.GradientNoise;
import com.owenbard.backcountry_wilds.core.noise.Hash64;
import com.owenbard.backcountry_wilds.terrain.engine.TropicalIslandLandform;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BambooLeaves;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkAccess;
import java.util.*;

/** Dense island ecology. Globally anchored immutable features are reproduced in each touched chunk. */
public final class TropicalDecorator {
    private static final int REACH=12;
    private record Feature(int rootY,boolean palm,boolean cherry,PalmGeometry.Shape shape) {}
    private final WorldgenContext world;
    private final GradientNoise groves;
    private final com.owenbard.backcountry_wilds.vegetation.engine.TropicalCherryAccent cherries;
    // Bounded shape caches amortize neighbor reconstruction without keeping an explored world in RAM.
    private final BoundedCache<Optional<Feature>> canopy=new BoundedCache<>(384);
    private final BoundedCache<Optional<Feature>> understorey=new BoundedCache<>(384);
    private final BoundedCache<Integer> palmSetbacks=new BoundedCache<>(1024);
    private final BoundedCache<Map<Long,Feature>> cayPalms=new BoundedCache<>(256);
    private record CayAnchor(int gx,int gz,int x,int z,long salt) {}
    public TropicalDecorator(WorldgenContext world) {this.world=world;cherries=new com.owenbard.backcountry_wilds.vegetation.engine.TropicalCherryAccent(world.seed);groves=new GradientNoise(world.seed^0x54524f504943414cL);}
    private long hash(int x,int z,long salt) {return Hash64.mix(world.seed^x*0x9e3779b97f4a7c15L^z*0xc2b2ae3d27d4eb4fL^salt);}
    private static double unit(long h) {return(h>>>11)*0x1.0p-53;}
    private static boolean soil(BlockState s) {return s.is(Blocks.GRASS_BLOCK)||s.is(Blocks.DIRT)||s.is(Blocks.MOSS_BLOCK)||s.is(Blocks.PODZOL)||s.is(Blocks.COARSE_DIRT);}
    private boolean safe(int x,int z) {
        if(world.environmentRevision<6){if(!world.surface.tropicalAt(x,z))return false;}
        else if(populationAt(x,z)<=0||!world.vegetation.alpineEcology().allowsVegetationAt(x,world.terrain.elevationAt(x,z)+1,z))return false;
        var geo=world.terrain.tropical().geographyAt(x,z);
        return geo.crater()<=0&&!(geo.volcanic()>.72&&world.terrain.elevationAt(x,z)>190);
    }
    public double populationAt(int x,int z){
        if(world.environmentRevision<6)return world.surface.tropicalAt(x,z)?1:0;
        double influence=world.vegetation.ecology().influenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.TROPICAL_ARCHIPELAGO);
        if(influence<=0)return 0;
        return influence*world.vegetation.alpineEcology().densityFactorAt(x,world.terrain.elevationAt(x,z),z);
    }
    private int oceanSetbackAt(int x,int z) {
        return palmSetbacks.get(x,z,unused->{
            // The accepted sea plane identifies saltwater coast; fresh streams are irrelevant.
            // Eight global rays, sampled every four blocks, keep the bounded query inexpensive.
            for(int distance=4;distance<=48;distance+=4)for(int direction=0;direction<8;direction++) {
                double angle=direction*Math.PI/4;
                int px=x+(int)Math.round(Math.cos(angle)*distance),pz=z+(int)Math.round(Math.sin(angle)*distance);
                if(world.terrain.oceanPlaneAt(px,pz)==64)return distance;
            }
            return 52;
        });
    }
    private Optional<Feature> feature(int gx,int gz,boolean lower) {
        return(lower?understorey:canopy).get(gx,gz,unused->{
            int cell=lower?4:8;long h=hash(gx,gz,lower?0x74726f70L:0x70616c6dL);
            int x=gx*cell+(int)((h>>>8)%cell),z=gz*cell+(int)((h>>>20)%cell);
            if(!safe(x,z))return Optional.empty();
            if(world.terrain.tropical().geographyAt(x,z).smallCay()) {
                if(lower)return Optional.empty();
                var cay=world.terrain.tropical().smallCayAt(x,z);
                return cay==null?Optional.empty():Optional.ofNullable(cayPalmsAt(cay).get(cellKey(gx,gz)));
            }
            var surface=world.surface.sampleAt(x,z);
            int y=surface.water().bedY()+1;
            boolean sand=surface.top().is(Blocks.SAND);
            double grove=world.groveTreeMultiplier(x,z);
            double slopeLimit=world.environmentRevision>=12?.88+(grove-1)*.75:world.terrainRevision>=11?1.12:.88;
            if(surface.water().wet()||surface.slope()>slopeLimit||(!soil(surface.top())&&!sand))return Optional.empty();
            double cluster=Math.clamp(.92+groves.sample(x/95.0,z/95.0)*.32,.74,.99);
            boolean layeredCanopy=world.environmentRevision>=11;
            double opening=layeredCanopy?Math.clamp((groves.sample(x/168.0+8.2,z/168.0-6.4)-.08)/.43,0,1):0;
            boolean palm=!lower&&(sand||y<82?unit(Hash64.mix(h+18))<(sand?.86:.38):unit(Hash64.mix(h+18))<.095);
            double palmDensity=.68;
            if(palm) {
                int setback=oceanSetbackAt(x,z);
                // A few palms can meet the water; most belong behind the open beach.
                palmDensity=setback<=16?.025:setback<=24?.08:sand?.24:.68;
            }
            double density=lower?.36+opening*.13:palm?palmDensity:cluster*(1-opening*.52);
            if(!palm&&y>83&&opening<.65)density*=grove;
            if(sand&&!palm||unit(h)>density*(world.environmentRevision>=6?populationAt(x,z):1))return Optional.empty();
            // Stable cell priority removes near-coincident trunks without regular rows.
            for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++) {
                if(dx==0&&dz==0)continue;long other=hash(gx+dx,gz+dz,lower?0x74726f70L:0x70616c6dL);
                int ox=(gx+dx)*cell+(int)((other>>>8)%cell),oz=(gz+dz)*cell+(int)((other>>>20)%cell);
                int minimum=lower?3:4;
                if((x-ox)*(x-ox)+(z-oz)*(z-oz)<minimum*minimum&&Long.compareUnsigned(other,h)<0)return Optional.empty();
            }
            var geography=world.terrain.tropical().geographyAt(x,z);
            boolean cherry=world.environmentRevision>=3&&!lower&&!palm&&!sand&&unit(Hash64.mix(h+0x43484552L))<
                cherries.probabilityAt(x,z,y,geography.peak(),geography.volcanic(),geography.smallCay(),surface.slope(),world.climate.sampleAt(x,z).moisture(),geography.crater());
            boolean large=!lower&&!palm&&!cherry&&unit(Hash64.mix(h+51))<(layeredCanopy?.22:.72);
            int height=lower?4+(int)((h>>>32)%4):palm?10+(int)((h>>>32)%7):large?18+(int)((h>>>32)%9):11+(int)((h>>>32)%7);
            if(cherry)height=6+(int)((h>>>32)%4);
            if(world.environmentRevision>=8){double age=unit(Hash64.mix(h+0x414745L));if(palm)height=age<.18?7+(int)((h>>>32)%4):age>.85?17+(int)((h>>>32)%4):height;else if(!lower&&!cherry&&age<.20){height=7+(int)((h>>>32)%5);large=false;}else if(cherry)height=age<.22?4+(int)((h>>>32)%3):age>.80?10+(int)((h>>>32)%3):height;}
            if(layeredCanopy&&!palm&&!cherry&&large)height=23+(int)((h>>>32)%9);
            var shape=layeredCanopy&&!palm&&!cherry?TreeGeometry.jungle(x,y,z,height,large,h):
                world.environmentRevision>=8?(palm?TreeGeometry.palm(x,y,z,height,h):TreeGeometry.tree(x,y,z,height,cherry?"CHERRY":"JUNGLE",large,h,world.environmentRevision>=10)):
                palm?PalmGeometry.palm(x,y,z,height,h):PalmGeometry.jungle(x,y,z,height,large,h);
            var placed=supportedFeature(x,y,z,palm,cherry,shape);
            // A sloping forest floor can fit a smaller tree where a buttressed giant cannot root.
            if(placed.isEmpty()&&layeredCanopy&&large)
                return supportedFeature(x,y,z,false,false,TreeGeometry.jungle(x,y,z,14+(int)((h>>>32)%5),false,h));
            return placed;
        });
    }
    private static long cellKey(int x,int z){return((long)x<<32)^(z&0xffffffffL);}
    private Map<Long,Feature> cayPalmsAt(TropicalIslandLandform.Cay cay) {
        return cayPalms.get((int)Math.round(cay.x()),(int)Math.round(cay.z()),unused->{
            // These low islets have their own small population, rather than the mainland's
            // beach setback rule. Their immutable anchors are shared by every touched chunk.
            if(unit(Hash64.mix(cay.salt()+301))<.12)return Map.of();
            int target=1+(int)((Hash64.mix(cay.salt()+302)>>>32)%3);
            int reach=(int)Math.ceil(cay.radius()*.55);List<CayAnchor> candidates=new ArrayList<>();
            for(int gx=Math.floorDiv((int)cay.x()-reach,8);gx<=Math.floorDiv((int)cay.x()+reach,8);gx++)
                for(int gz=Math.floorDiv((int)cay.z()-reach,8);gz<=Math.floorDiv((int)cay.z()+reach,8);gz++) {
                    long h=hash(gx,gz,0x70616c6dL);int x=gx*8+(int)((h>>>8)%8),z=gz*8+(int)((h>>>20)%8);
                    if(Math.hypot(x-cay.x(),z-cay.z())>reach)continue;
                    var owner=world.terrain.tropical().smallCayAt(x,z);
                    if(owner!=null&&owner.salt()==cay.salt())candidates.add(new CayAnchor(gx,gz,x,z,h));
                }
            candidates.sort((a,b)->Long.compareUnsigned(Hash64.mix(a.salt^cay.salt()),Hash64.mix(b.salt^cay.salt())));
            Map<Long,Feature> accepted=new LinkedHashMap<>();List<CayAnchor> roots=new ArrayList<>();
            for(var anchor:candidates) {
                boolean crowded=false;for(var root:roots)if(Math.hypot(anchor.x-root.x,anchor.z-root.z)<14){crowded=true;break;}
                if(crowded||!safe(anchor.x,anchor.z))continue;
                var surface=world.surface.sampleAt(anchor.x,anchor.z);
                if(surface.water().wet()||surface.slope()>.88||(!soil(surface.top())&&!surface.top().is(Blocks.SAND)))continue;
                int y=surface.water().bedY()+1,height=10+(int)((anchor.salt>>>32)%5);
                var shape=world.environmentRevision>=8?TreeGeometry.palm(anchor.x,y,anchor.z,height,anchor.salt):PalmGeometry.palm(anchor.x,y,anchor.z,height,anchor.salt);
                var supported=supportedFeature(anchor.x,y,anchor.z,true,shape);if(supported.isEmpty())continue;
                accepted.put(cellKey(anchor.gx,anchor.gz),supported.get());roots.add(anchor);
                if(accepted.size()==target)break;
            }
            return Map.copyOf(accepted);
        });
    }
    private Optional<Feature> supportedFeature(int x,int y,int z,boolean palm,PalmGeometry.Shape shape) {
        return supportedFeature(x,y,z,palm,false,shape);
    }
    private Optional<Feature> supportedFeature(int x,int y,int z,boolean palm,boolean cherry,PalmGeometry.Shape shape) {
            if(world.environmentRevision>=6&&shape.voxels().stream().anyMatch(v->!world.vegetation.alpineEcology().allowsVegetationAt(v.x(),v.y(),v.z())))return Optional.empty();
            // Root validation uses the shared surface model, never a neighboring chunk's load state.
            Set<Long> roots=new HashSet<>();
            for(var voxel:shape.voxels())if(voxel.kind()==PalmGeometry.Kind.LOG&&voxel.y()<=y) {
                long key=((long)voxel.x()<<32)^(voxel.z()&0xffffffffL);if(!roots.add(key))continue;
                var root=world.surface.sampleAt(voxel.x(),voxel.z());
                if(!safe(voxel.x(),voxel.z())||root.water().wet()||Math.abs(root.water().bedY()+1-y)>1||(!soil(root.top())&&!(palm&&root.top().is(Blocks.SAND))))return Optional.empty();
            }
            // Reject a tree if a neighboring ridge would cut its connected crown/log skeleton.
            // One terrain read per occupied column, rather than a full hydrology read per leaf.
            Map<Long,Integer> low=new HashMap<>();
            for(var v:shape.voxels())if(v.y()>y+2)low.merge(((long)v.x()<<32)^(v.z()&0xffffffffL),v.y(),Math::min);
            for(var entry:low.entrySet()) {
                int px=(int)(entry.getKey()>>32),pz=(int)(long)entry.getKey();
                if(world.terrain.elevationAt(px,pz)>=entry.getValue()-1||world.terrain.tropical().geographyAt(px,pz).crater()>0)return Optional.empty();
            }
            return Optional.of(new Feature(y,palm,cherry,shape));
    }
    public void decorate(WorldGenLevel level,ChunkAccess chunk) {
        if(world.environmentRevision<2||!world.terrain.hasTropicalProvider())return;
        int sx=chunk.getPos().getMinBlockX(),sz=chunk.getPos().getMinBlockZ();
        for(boolean lower:new boolean[]{false,true}) {
            int cell=lower?4:8;
            for(int gx=Math.floorDiv(sx-REACH,cell);gx<=Math.floorDiv(sx+15+REACH,cell);gx++)for(int gz=Math.floorDiv(sz-REACH,cell);gz<=Math.floorDiv(sz+15+REACH,cell);gz++) {
                var feature=feature(gx,gz,lower);if(feature.isEmpty())continue;
                write(level,chunk,feature.get());
            }
        }
        for(int x=sx;x<sx+16;x++)for(int z=sz;z<sz+16;z++)ground(level,x,z);
    }
    private static Direction.Axis axis(PalmGeometry.Axis a) {return switch(a){case X->Direction.Axis.X;case Y->Direction.Axis.Y;case Z->Direction.Axis.Z;};}
    private static boolean inside(ChunkAccess chunk,int x,int z) {return(x>>4)==chunk.getPos().x()&&(z>>4)==chunk.getPos().z();}
    private void write(WorldGenLevel level,ChunkAccess chunk,Feature feature) {
        if(world.vanillaTrees) {
            // The root columns of the model's trunk: one for an ordinary tree, a 2x2 for a giant.
            int minX=Integer.MAX_VALUE,minZ=Integer.MAX_VALUE,roots=0;long salt=0;
            for(var v:feature.shape.voxels())if(v.kind()==PalmGeometry.Kind.LOG&&v.y()==feature.rootY) {
                roots++;if(v.x()<minX||v.x()==minX&&v.z()<minZ){minX=v.x();minZ=v.z();}
                salt=salt*31+((long)v.x()<<32^v.z());
            }
            if(roots==0||!VanillaTrees.ownsRoot(chunk,minX,minZ))return;
            // Vanilla has no palm: palms and the understorey become ordinary jungle trees.
            var kind=feature.cherry?VanillaTrees.Kind.CHERRY:roots>=4?VanillaTrees.Kind.MEGA_JUNGLE:VanillaTrees.Kind.JUNGLE;
            VanillaTrees.place(level,kind,minX,feature.rootY,minZ,Hash64.mix(world.seed^salt));
            return;
        }
        // Logs first; leaves carry exact face-path distances and are naturally decaying.
        for(var kind:PalmGeometry.Kind.values())for(var v:feature.shape.voxels()) {
            if(v.kind()!=kind||!inside(chunk,v.x(),v.z())||v.y()<level.getMinY()||v.y()>level.getMaxY())continue;
            var p=new BlockPos(v.x(),v.y(),v.z());var old=level.getBlockState(p);
            if(!(old.isAir()||old.is(BlockTags.REPLACEABLE_BY_TREES)||old.is(BlockTags.LEAVES)||kind==PalmGeometry.Kind.LOG&&v.y()<=feature.rootY&&(soil(old)||old.is(Blocks.SAND))))continue;
            // A crown never consumes another tree's log. Overlapping crowns still share support.
            var state=kind==PalmGeometry.Kind.LOG?(feature.cherry?Blocks.CHERRY_LOG:Blocks.JUNGLE_LOG).defaultBlockState().setValue(RotatedPillarBlock.AXIS,axis(v.axis())):
                (feature.cherry?Blocks.CHERRY_LEAVES:Blocks.JUNGLE_LEAVES).defaultBlockState().setValue(LeavesBlock.PERSISTENT,false).setValue(LeavesBlock.DISTANCE,v.distance());
            level.setBlock(p,state,2);
        }
        if(feature.palm||feature.cherry)return;
        for(var v:feature.shape.voxels()) {
            if(v.kind()!=PalmGeometry.Kind.LOG||v.y()<feature.rootY+4||unit(hash(v.x(),v.z(),v.y()+731L))>.055)continue;
            long h=hash(v.x(),v.z(),v.y()+919L);Direction direction=Direction.from2DDataValue((int)(h&3));
            int x=v.x()+direction.getStepX(),z=v.z()+direction.getStepZ();if(!inside(chunk,x,z))continue;
            BlockState vine=Blocks.VINE.defaultBlockState().setValue(switch(direction.getOpposite()){case NORTH->VineBlock.NORTH;case SOUTH->VineBlock.SOUTH;case EAST->VineBlock.EAST;default->VineBlock.WEST;},true);
            // Attached to this shape's connected log even when the support is in the next chunk.
            for(int dy=0;dy<3+(int)((h>>>16)&3);dy++) {
                int y=v.y()-dy;var p=new BlockPos(x,y,z);
                if(y<=world.terrain.elevationAt(x,z)||!level.getBlockState(p).isAir())break;
                level.setBlock(p,vine,2);
            }
        }
    }
    private void ground(WorldGenLevel level,int x,int z) {
        if(!safe(x,z))return;var surface=world.surface.sampleAt(x,z);
        if(surface.water().wet()||surface.slope()>.9)return;
        int y=surface.water().bedY()+1;var p=new BlockPos(x,y,z);var below=level.getBlockState(p.below());
        if(!soil(below)||!level.getBlockState(p).isAir())return;
        long h=hash(x,z,0x6665726eL);double chance=unit(h),variety=unit(Hash64.mix(h+9));
        if(world.environmentRevision>=6&&unit(Hash64.mix(h+73))>populationAt(x,z))return;
        if(world.terrain.tropical().geographyAt(x,z).smallCay()) {
            // Sparse low grass/ferns on the new cays; legacy caps keep their original cover.
            if(below.is(Blocks.MOSS_BLOCK))level.setBlock(p.below(),Blocks.GRASS_BLOCK.defaultBlockState(),2);
            boolean refined=world.terrain.tropical().advanced();
            var grass=(refined&&variety<.23?Blocks.FERN:Blocks.SHORT_GRASS).defaultBlockState();
            if(chance<(refined?.38:.14)&&grass.canSurvive(level,p))level.setBlock(p,grass,2);
            return;
        }
        if(chance<.32&&groves.sample(x/34.0+3,z/34.0-8)>.06)level.setBlock(p.below(),Blocks.MOSS_BLOCK.defaultBlockState(),2);
        // Spatially localized bamboo, leaving most rainforest floor and canopy as jungle.
        if(chance<.14&&groves.sample(x/70.0-19,z/70.0+7)>.57) {
            int height=5+(int)((h>>>28)%6);
            for(int dy=0;dy<height;dy++) {
                var at=p.above(dy);if(!level.getBlockState(at).isAir())break;
                var bamboo=Blocks.BAMBOO.defaultBlockState().setValue(BambooStalkBlock.AGE,1).setValue(BambooStalkBlock.LEAVES,dy>=height-2?BambooLeaves.LARGE:dy>=height-3?BambooLeaves.SMALL:BambooLeaves.NONE);
                if(bamboo.canSurvive(level,at))level.setBlock(at,bamboo,2);else break;
            }
            return;
        }
        if(chance>.76)return;
        if(variety<.25&&level.getBlockState(p.above()).isAir()) {
            var fern=Blocks.LARGE_FERN.defaultBlockState();
            if(fern.canSurvive(level,p)){level.setBlock(p,fern.setValue(DoublePlantBlock.HALF,DoubleBlockHalf.LOWER),2);level.setBlock(p.above(),fern.setValue(DoublePlantBlock.HALF,DoubleBlockHalf.UPPER),2);}
        }else {
            var plant=(variety<.64?Blocks.FERN:variety<.76?Blocks.AZALEA:variety<.80?Blocks.FLOWERING_AZALEA:Blocks.SHORT_GRASS).defaultBlockState();
            if(plant.canSurvive(level,p))level.setBlock(p,plant,2);
        }
    }
}
