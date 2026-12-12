package com.owenbard.backcountry_wilds.worldgen;

import com.owenbard.backcountry_wilds.core.noise.GradientNoise;
import com.owenbard.backcountry_wilds.core.noise.Hash64;
import com.owenbard.backcountry_wilds.vegetation.TreeSpecies;
import com.owenbard.backcountry_wilds.vegetation.engine.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkAccess;

/**
 * World-anchored features, clipped to the chunk being decorated. Neighboring chunks independently
 * reproduce the same tree/crown, so borders neither truncate trees nor depend on load order.
 */
public final class LandscapeDecorator {
    private final WorldgenContext world;
    private final GradientNoise grove;
    private final TropicalDecorator tropical;
    private final com.owenbard.backcountry_wilds.core.BoundedCache<java.util.Optional<PalmGeometry.Shape>> treeModels=new com.owenbard.backcountry_wilds.core.BoundedCache<>(256);
    private static final int HIGH_PLANT_CELL=96, HIGH_PLANT_SPACING=70;
    private record HighPlant(int x,int z,boolean pine,long salt) {}
    private final com.owenbard.backcountry_wilds.core.BoundedCache<java.util.Optional<HighPlant>> highPlants
        =new com.owenbard.backcountry_wilds.core.BoundedCache<>(1024);
    public LandscapeDecorator(WorldgenContext world) { this.world = world; grove = new GradientNoise(world.seed ^ 0x47524f5645L);tropical=new TropicalDecorator(world); }
    private long hash(int x, int z, long salt) { return Hash64.mix(world.seed ^ ((long)x * 0x9e3779b97f4a7c15L) ^ ((long)z * 0xc2b2ae3d27d4eb4fL) ^ salt); }
    private double unit(long h) { return (h >>> 11) * 0x1.0p-53; }
    private boolean soil(BlockState state) { return state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.PODZOL) || state.is(Blocks.COARSE_DIRT) || state.is(Blocks.MOSS_BLOCK) || state.is(Blocks.DIRT); }

    public void decorate(WorldGenLevel level, ChunkAccess chunk) {
        int sx = chunk.getPos().getMinBlockX(), sz = chunk.getPos().getMinBlockZ();
        // Sequoia-inspired groves use only vanilla spruce logs/leaves, with wide trunks and high crowns.
        for (int gx = Math.floorDiv(sx - (world.environmentRevision>=8?16:8), 24); gx <= Math.floorDiv(sx + (world.environmentRevision>=8?31:23), 24); gx++)
            for (int gz = Math.floorDiv(sz - (world.environmentRevision>=8?16:8), 24); gz <= Math.floorDiv(sz + (world.environmentRevision>=8?31:23), 24); gz++) {
                long h = hash(gx, gz, 910);
                if(unit(h)>=.65)continue;
                int x = gx * 24 + (int)((h >>> 8) % 24), z = gz * 24 + (int)((h >>> 16) % 24);
                if(!ordinaryAt(x,z,912))continue;
                var s = world.surface.sampleAt(x, z);
                if (groveAt(x, z) && s.slope() < .3 && soil(s.top()) && !s.water().wet() && unit(h) < .65*groveWeightAt(x,z))
                    tree(level, chunk, x, s.water().bedY() + 1, z, 25 + (int)((h >>> 24) & 15), TreeSpecies.SPRUCE, true, h);
            }
        for (int gx = Math.floorDiv(sx - (world.environmentRevision>=8?16:6), 4); gx <= Math.floorDiv(sx + (world.environmentRevision>=8?31:21), 4); gx++)
            for (int gz = Math.floorDiv(sz - (world.environmentRevision>=8?16:6), 4); gz <= Math.floorDiv(sz + (world.environmentRevision>=8?31:21), 4); gz++) {
                long h = hash(gx, gz, 911);
                // Include the optional 20% grove boost in the early rejection bound.
                if(unit(h)>.48*1.35*(world.environmentRevision>=12?1.20:1))continue;
                int x = gx * 4 + (int)((h >>> 8) & 3), z = gz * 4 + (int)((h >>> 16) & 3);
                if(!spacedTree(gx,gz,x,z,h))continue;
                if(!ordinaryAt(x,z,912))continue;
                var s = world.surface.sampleAt(x, z);
                var v = s.vegetation();
                double aspect = (world.terrain.elevationAt(x, z - 4) - world.terrain.elevationAt(x, z + 4)) / 8.0;
                double cluster = Math.clamp(.65 + grove.fbm(x/85.0+13.4,z/85.0-5.1,3,2,.5)*1.8, .08, 1.35);
                double density = v.canopyDensity() * .48 * cluster * (aspect > .15 ? .75 : 1);
                if(world.environmentRevision>=12&&v.canopyDensity()>=.22&&s.slope()<.75
                    &&v.zone().ordinal()<VegetationZone.SUBALPINE.ordinal())density*=world.groveTreeMultiplier(x,z);
                if (s.water().wet() || !soil(s.top()) || s.slope() > (world.environmentRevision>=7?.6+.45*world.surface.cascadeInfluence(x,z):.6) || unit(h) > density
                    || groveAt(x, z)&&unit(hash(gx,gz,919))<groveWeightAt(x,z) || highCountryAt(x,z)) continue;
                TreeSpecies species = unit(Hash64.mix(h)) < v.primarySpeciesShare() ? v.primarySpecies() : v.secondarySpecies();
                if (species == TreeSpecies.NONE) continue;
                double red=world.surface.redInfluence(x,z);
                double birch=.27*(1-red)+s.water().bankMoisture()*.07*red;
                birch+=(world.vegetation.northernBirchShare(x,z)-.27)*world.surface.northernInfluence(x,z);
                if(world.environmentRevision>=10) {
                    double hardwood=world.provinces.influenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.APPALACHIAN_HIGHLANDS);
                    birch=birch*(1-hardwood)+.07*hardwood;
                }
                if (species == TreeSpecies.OAK && unit(Hash64.mix(h + 1)) < birch) species = TreeSpecies.BIRCH;
                double cascade=world.vegetation.ecology().influenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.CASCADE_MOUNTAINS);
                int height = species == TreeSpecies.SPRUCE ? 8 + (int)((h >>> 30) % 12) : 5 + (int)((h >>> 30) % 6);
                if(world.environmentRevision>=8){
                    double age=unit(Hash64.mix(h+0x434f484f5254L));
                    if(species==TreeSpecies.SPRUCE)height=age<.18?5+(int)((h>>>30)%5):age>.84?20+(int)((h>>>30)%9):height;
                    else height=age<.23?4+(int)((h>>>30)%3):age>.82?(species==TreeSpecies.BIRCH?13:12)+(int)((h>>>30)%7):7+(int)((h>>>30)%6);
                }
                if(species==TreeSpecies.SPRUCE)height+=(int)Math.round(cascade*(5+(int)((h>>>38)%6)));
                double north=world.surface.northernInfluence(x,z);
                height=Math.max(4,(int)Math.round(height*(1-north*.16)));
                double rainforest=world.surface.rainforestInfluence(x,z);
                if(rainforest>0&&species==TreeSpecies.SPRUCE){double age=unit(Hash64.mix(h+0x414745L));int mature=age<.20?6+(int)((h>>>24)%7):age<.72?24+(int)((h>>>24)%16):38+(int)((h>>>24)%15);var coast=world.terrain.rainforest().coastAt(x,z);double exposed=coast.exposure();if(coast.stack()>.1)mature=Math.min(mature,7+(int)((h>>>24)%11));height=(int)Math.round(height*(1-rainforest)+mature*(1-exposed*.45)*rainforest);}
                height=Math.max(3,(int)Math.round(height*(1-red*.30*(1-s.water().bankMoisture()))));
                double stunting=Math.clamp((s.water().bedY()-275-cascade*25)/95.0,0,1);
                height=Math.max(3,(int)Math.round(height*(1-.65*stunting)));
                if(species==TreeSpecies.SPRUCE&&unit(Hash64.mix(h+86))<red) {
                    if(!spacedDryTree(gx,gz,x,z,h))continue;
                    dryConifer(level,chunk,x,s.water().bedY()+1,z,3+(int)((h>>>36)%4),h);
                }else tree(level, chunk, x, s.water().bedY() + 1, z, height, species, false, h);
            }
        shrubs(level,chunk);
        details(level,chunk);
        highCountryPlants(level,chunk);
        for (int x = sx; x < sx + 16; x++) for (int z = sz; z < sz + 16; z++) {
            double shelfMeadow=world.terrain.springShelfAt(x,z).meadow();
            if(shelfMeadow<=.14&&!ordinaryAt(x,z,912))continue;
            var s = world.surface.sampleAt(x, z);
            int y = s.water().bedY() + 1;
            BlockPos p = new BlockPos(x, y, z);
            if (!level.getBlockState(p).isAir()) continue;
            long h = hash(x, z, 912);
            double chance = unit(h);
            if(shelfMeadow>.14&&!s.water().wet()&&soil(level.getBlockState(p.below()))) {
                double clump=.5+grove.sample(x/7.0-13,z/7.0+4);
                BlockState meadowPlant=null;
                if(chance<shelfMeadow*(.11+clump*.33)) {
                    var plant=clump>.63?Blocks.AZURE_BLUET:clump>.38?Blocks.OXEYE_DAISY:Blocks.ALLIUM;
                    meadowPlant=plant.defaultBlockState();
                } else if(chance<.40) {
                    meadowPlant=(clump>.53?Blocks.FERN:Blocks.SHORT_GRASS).defaultBlockState();
                }
                // A planted spring bench is a local exception to the exposed alpine vegetation limit.
                if(meadowPlant!=null&&meadowPlant.canSurvive(level,p))level.setBlock(p,meadowPlant,2);
                continue;
            }
            int drift=world.surface.snowDepthAt(x,z);
            // Environment 15: deep drifts only where the alpine snow line already holds snow.
            if(drift>0&&world.environmentRevision>=15&&!world.surface.alpineSnowAt(x,z))drift=0;
            if(drift>0&&level.getBlockState(p.below()).isSolid()) {
                for(int dy=0;dy<drift;dy++) {
                    var snow=p.above(dy);if(!level.getBlockState(snow).isAir())break;
                    level.setBlock(snow,Blocks.SNOW_BLOCK.defaultBlockState(),2);
                }
                continue;
            }
            if (s.snow()) {
                var layer=Blocks.SNOW.defaultBlockState();
                if(world.environmentRevision>=15)layer=layer.setValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS,world.surface.snowLayersAt(x,z));
                placePlant(level, p, layer); continue;
            }
            double red=world.surface.redInfluence(x,z);
            if(red>0&&unit(Hash64.mix(h+81))<red&&s.water().bankMoisture()<.2&&s.vegetation().canopyDensity()<.22) {
                desertPlant(level,p,s,h,chance);continue;
            }
            if (s.water().wet() || !soil(level.getBlockState(p.below()))) continue;
            var v = s.vegetation();
            BlockState plant = null;
            var community=world.environmentRevision>=3&&v.groundCover()==GroundCoverType.WILDFLOWER_MEADOW?world.vegetation.wildflowersAt(x,z):null;
            double flowers=community==null?.28:.28*community.clusterStrength()+community.outlierStrength();
            if (v.groundCover() == GroundCoverType.WILDFLOWER_MEADOW && chance < flowers*world.vegetation.alpineEcology().densityFactorAt(x,y,z)) {
                if(community==null)plant=flower(unit(Hash64.mix(h))<.85?v.dominantWildflower():v.secondaryWildflower());
                else {
                    double choice=unit(Hash64.mix(h+0x464c4f57L));
                    for(var species:community.speciesWeights()) {
                        choice-=species.weight();if(choice<=0){plant=flower(species.species());break;}
                    }
                }
            } else if (chance < v.understoryDensity() * (.65 + s.water().bankMoisture()*.3)) {
                double variety=unit(Hash64.mix(h+71));
                boolean forest=v.canopyDensity()>.4 && v.zone().ordinal()<3;
                if(world.surface.rainforestAt(x,z)&&variety<.43){placeTallPlant(level,p,Blocks.LARGE_FERN.defaultBlockState());continue;}
                if(variety<(world.environmentRevision>=5?.18+.50*world.provinces.influenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.MEADOW_PLAINS):.18)+.06*world.surface.northernInfluence(x,z) && v.zone().ordinal()<4) {
                    placeTallPlant(level,p,(forest && variety<.10-.035*world.surface.northernInfluence(x,z) ? Blocks.LARGE_FERN : Blocks.TALL_GRASS).defaultBlockState());
                    continue;
                }
                plant = (forest && variety<.55-.18*world.surface.northernInfluence(x,z)+.35*world.surface.rainforestInfluence(x,z) ? Blocks.FERN : Blocks.SHORT_GRASS).defaultBlockState();
            } else if (chance > .994 && v.zone().ordinal() < 3) plant = Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, 3);
            if (plant != null) placePlant(level, p, plant);
            if (chance > .992 && s.water().bankMoisture() > .1) placePlant(level, p, Blocks.SUGAR_CANE.defaultBlockState());
        }
        tropical.decorate(level,chunk);
        if(world.environmentalDetails!=null)world.environmentalDetails.decorate(level,chunk);
    }
    private boolean spacedTree(int gx,int gz,int x,int z,long h) {
        // Minimum separation, with a stable priority, removes near-coincident trunks while
        // retaining gaps and clusters. Full-cell jitter avoids the earlier visible rows.
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++) {
            if(dx==0&&dz==0)continue;
            long other=hash(gx+dx,gz+dz,911);
            int ox=(gx+dx)*4+(int)((other>>>8)&3),oz=(gz+dz)*4+(int)((other>>>16)&3);
            if((x-ox)*(x-ox)+(z-oz)*(z-oz)<9 && unit(other)<unit(h))return false;
        }
        return true;
    }
    private boolean spacedDryTree(int gx,int gz,int x,int z,long salt) {
        for(int dx=-3;dx<=3;dx++)for(int dz=-3;dz<=3;dz++) {
            if(dx==0&&dz==0)continue;long other=hash(gx+dx,gz+dz,911);
            int ox=(gx+dx)*4+(int)((other>>>8)&3),oz=(gz+dz)*4+(int)((other>>>16)&3);
            if((x-ox)*(x-ox)+(z-oz)*(z-oz)<144&&unit(other)<unit(salt))return false;
        }
        return true;
    }
    /** Small crooked dry-country conifer with separated irregular foliage lobes. */
    private void dryConifer(WorldGenLevel level,ChunkAccess chunk,int x,int y,int z,int height,long salt) {
        int leanX=(salt&1)==0?1:-1,leanZ=(salt&2)==0?0:1;
        for(int i=0;i<height;i++) {
            int bx=x+(i>height/2?leanX:0),bz=z+(i>height/2?leanZ:0);
            put(level,chunk,bx,y+i,bz,Blocks.SPRUCE_LOG.defaultBlockState(),false);
            if(i==height/2)put(level,chunk,x+leanX,y+i,z+leanZ,Blocks.SPRUCE_LOG.defaultBlockState(),false);
        }
        crown(level,chunk,x+leanX,y+height,z+leanZ,1.6,1.3,1.7,Blocks.SPRUCE_LEAVES,salt);
        for(int branch=0;branch<2;branch++) {
            long b=Hash64.mix(salt+branch+33);int dy=height/2+branch;
            int dx=(b&1)==0?2:-2,dz=(b&2)==0?1:-1;
            put(level,chunk,x+Integer.signum(dx),y+dy,z,Blocks.SPRUCE_LOG.defaultBlockState(),false);
            crown(level,chunk,x+dx,y+dy+1,z+dz,1.7+unit(b)*.5,1.4,1.8,Blocks.SPRUCE_LEAVES,b);
        }
    }
    private void shrubs(WorldGenLevel level,ChunkAccess chunk) {
        int sx=chunk.getPos().getMinBlockX(),sz=chunk.getPos().getMinBlockZ();
        for(int gx=Math.floorDiv(sx-2,6);gx<=Math.floorDiv(sx+17,6);gx++)
            for(int gz=Math.floorDiv(sz-2,6);gz<=Math.floorDiv(sz+17,6);gz++) {
                long h=hash(gx,gz,917);
                int x=gx*6+(int)((h>>>8)%6),z=gz*6+(int)((h>>>16)%6);
                if(world.environmentRevision>=6&&!ordinaryAt(x,z,914))continue;
                var s=world.surface.sampleAt(x,z);
                if(s.water().wet()||s.snow()||!soil(s.top())||s.slope()>(world.environmentRevision>=7?.65+.2*world.surface.cascadeInfluence(x,z):.65)||unit(h)>s.vegetation().understoryDensity()*(.22+.06*world.surface.northernInfluence(x,z)+(world.environmentRevision>=7?.16*world.surface.cascadeInfluence(x,z):0))||highCountryAt(x,z))continue;
                int y=s.water().bedY()+1;
                Block leaves=s.vegetation().zone().ordinal()>1?Blocks.SPRUCE_LEAVES:Blocks.OAK_LEAVES;
                put(level,chunk,x,y,z,(leaves==Blocks.SPRUCE_LEAVES?Blocks.SPRUCE_LOG:Blocks.OAK_LOG).defaultBlockState(),false);
                crown(level,chunk,x,y+1,z,1.4+(h&1)*.5,1.2,1.5,leaves,h);
            }
    }
    private boolean groveAt(int x, int z) {
        int height = world.terrain.elevationAt(x, z);
        return height > 120 && height < 235 && grove.sample(x / 500.0 + 8.3, z / 500.0 - 3.1) > .32;
    }
    private double groveWeightAt(int x,int z) {
        double cascade=world.vegetation.ecology().influenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.CASCADE_MOUNTAINS);
        double granite=world.provinces.influenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.GRANITE_MOUNTAINS);
        if(world.environmentRevision<10&&world.surface.northernInfluence(x,z)==0&&world.surface.divideInfluence(x,z)==0)
            granite=1-world.surface.redInfluence(x,z);
        double base=granite*granite*granite*granite;
        return base*(1-cascade)+cascade*.42;
    }
    private boolean ordinaryAt(int x,int z,long salt){
        if(world.environmentRevision<6)return !world.surface.tropicalAt(x,z);
        return unit(hash(x,z,salt))>=world.vegetation.ecology().influenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.TROPICAL_ARCHIPELAGO);
    }
    private int highPlantCell(){return world.environmentRevision>=5?32:HIGH_PLANT_CELL;}
    private int highPlantSpacing(){return world.environmentRevision>=5?24:HIGH_PLANT_SPACING;}
    private boolean highCountryAt(int x,int z) {
        var terrain=world.terrain.sampleAt(x,z);
        double limit=world.vegetation.alpineEcology().upperLimitAt(x,z);
        if(Double.isFinite(limit))return terrain.preciseElevation()>=limit-(world.environmentRevision>=5?16:60);
        if(world.surface.divideInfluence(x,z)>.5)return terrain.preciseElevation()>=320+grove.sample(x/240.0+3.7,z/240.0-12.1)*20-terrain.valleyFactor()*8;
        return world.provinces.influenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.GRANITE_MOUNTAINS)>.5&&terrain.preciseElevation()>=330+grove.sample(x/240.0+3.7,z/240.0-12.1)*20-terrain.valleyFactor()*8;
    }
    private java.util.Optional<HighPlant> highPlantAt(int gx,int gz) {
        return highPlants.get(gx,gz,unused->{
            long salt=hash(gx,gz,921);
            if(unit(salt)>.74)return java.util.Optional.empty();
            int x=gx*highPlantCell()+(int)((salt>>>8)%highPlantCell());
            int z=gz*highPlantCell()+(int)((salt>>>24)%highPlantCell());
            int height=world.terrain.elevationAt(x,z);
            double limit=world.vegetation.alpineEcology().upperLimitAt(x,z);
            if(Double.isFinite(limit)&&(height>=limit-3||unit(salt)>.74*world.vegetation.alpineEcology().densityFactorAt(x,height,z)))return java.util.Optional.empty();
            if(height>=420||!highCountryAt(x,z))return java.util.Optional.empty();
            var surface=world.surface.sampleAt(x,z);
            if(surface.water().wet()||surface.slope()>1.25)return java.util.Optional.empty();
            // Rock-rooted outliers need an actual sheltered ledge/crack. They are ordinary
            // small features using the shared terrain/surface model, not a second ecosystem.
            if(!soil(surface.top())) {
                int high=height,low=height;
                for(int[] offset:new int[][]{{3,0},{-3,0},{0,3},{0,-3}}) {
                    int neighbor=world.terrain.elevationAt(x+offset[0],z+offset[1]);
                    high=Math.max(high,neighbor);low=Math.min(low,neighbor);
                }
                if(low<height-3||high<height+1&&unit(salt)<=.55)return java.util.Optional.empty();
            }
            boolean pine=unit(salt)<=.55&&unit(Hash64.mix(salt+1))<(height<385?.38:.10)
                &&world.climate.sampleAt(x,z).temperature()>.18;
            return java.util.Optional.of(new HighPlant(x,z,pine,salt));
        });
    }
    private java.util.Optional<HighPlant> acceptedHighPlant(int gx,int gz) {
        var candidate=highPlantAt(gx,gz);if(candidate.isEmpty())return candidate;
        var plant=candidate.get();
        // Compare all eligible neighbors, not chunk-local results. Stable priority guarantees
        // separation even when features straddle chunk/cell boundaries or generate out of order.
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++) {
            if(dx==0&&dz==0)continue;
            var other=highPlantAt(gx+dx,gz+dz);if(other.isEmpty())continue;
            var neighbor=other.get();long ox=(long)plant.x-neighbor.x,oz=(long)plant.z-neighbor.z;
            if(ox*ox+oz*oz<highPlantSpacing()*highPlantSpacing()
                &&Long.compareUnsigned(neighbor.salt,plant.salt)<0)return java.util.Optional.empty();
        }
        return candidate;
    }
    private void highCountryPlants(WorldGenLevel level,ChunkAccess chunk) {
        int sx=chunk.getPos().getMinBlockX(),sz=chunk.getPos().getMinBlockZ();
        for(int gx=Math.floorDiv(sx-6,highPlantCell());gx<=Math.floorDiv(sx+21,highPlantCell());gx++)
            for(int gz=Math.floorDiv(sz-6,highPlantCell());gz<=Math.floorDiv(sz+21,highPlantCell());gz++) {
                var candidate=acceptedHighPlant(gx,gz);if(candidate.isEmpty())continue;
                var plant=candidate.get();int y=world.hydrology.columnAt(plant.x,plant.z).bedY()+1;
                if(plant.pine)tree(level,chunk,plant.x,y,plant.z,3+(int)((plant.salt>>>40)%3),TreeSpecies.SPRUCE,false,plant.salt);
                else {
                    put(level,chunk,plant.x,y,plant.z,Blocks.SPRUCE_LOG.defaultBlockState(),false);
                    crown(level,chunk,plant.x,y+1,plant.z,1.2,.65,1.1,Blocks.SPRUCE_LEAVES,plant.salt);
                }
            }
    }
    private void tree(WorldGenLevel level, ChunkAccess chunk, int x, int y, int z, int height, TreeSpecies species, boolean giant, long h) {
        int allowedHeight=world.vegetation.alpineEcology().treeHeightAt(x,y,z,height);
        if(allowedHeight<3)return;
        if(allowedHeight<height){height=allowedHeight;giant=false;species=TreeSpecies.SPRUCE;}
        Block log = species == TreeSpecies.SPRUCE ? Blocks.SPRUCE_LOG : species == TreeSpecies.BIRCH ? Blocks.BIRCH_LOG : Blocks.OAK_LOG;
        Block leaves = species == TreeSpecies.SPRUCE ? Blocks.SPRUCE_LEAVES : species == TreeSpecies.BIRCH ? Blocks.BIRCH_LEAVES : Blocks.OAK_LEAVES;
        int trunk = world.environmentRevision>=8&&height>=30&&world.surface.rainforestInfluence(x,z)>.5?2:giant?2:1;
        // Reject unsupported roots consistently in all chunks, using the generated surface model.
        for (int dx = 0; dx < trunk; dx++) for (int dz = 0; dz < trunk; dz++) {
            var root = world.surface.sampleAt(x + dx, z + dz);
            boolean rockRoot=species==TreeSpecies.SPRUCE&&!giant&&height<=5&&highCountryAt(x,z)
                &&world.terrain.elevationAt(x,z)<420&&root.slope()<=1.25;
            if (root.water().wet() || Math.abs(root.water().bedY() + 1 - y) > 1 || (!soil(root.top())&&!rockRoot)) return;
        }
        if(world.vanillaTrees&&height>=VanillaTrees.MIN_HEIGHT) {
            if(!VanillaTrees.ownsRoot(chunk,x,z)||!ordinaryAt(x,z,913))return;
            boolean ancient=world.surface.rainforestInfluence(x,z)>.5;
            double pick=unit(Hash64.mix(h+0x56414e4cL));
            var kind=switch(species) {
                case SPRUCE -> giant||trunk==2?VanillaTrees.Kind.MEGA_SPRUCE:height>=15&&pick<.5?VanillaTrees.Kind.PINE:VanillaTrees.Kind.SPRUCE;
                case BIRCH -> height>=12&&pick<.4?VanillaTrees.Kind.TALL_BIRCH:VanillaTrees.Kind.BIRCH;
                case DARK_OAK -> VanillaTrees.Kind.DARK_OAK;
                case JUNGLE -> trunk==2?VanillaTrees.Kind.MEGA_JUNGLE:VanillaTrees.Kind.JUNGLE;
                default -> height>=11&&pick<.35?VanillaTrees.Kind.FANCY_OAK:VanillaTrees.Kind.OAK;
            };
            if(ancient&&species==TreeSpecies.SPRUCE&&height>=20)kind=VanillaTrees.Kind.MEGA_SPRUCE;
            VanillaTrees.place(level,kind,x,y,z,h);
            return;
        }
        if(world.environmentRevision>=8){
            String family=world.surface.rainforestInfluence(x,z)>.5&&species==TreeSpecies.SPRUCE?"ANCIENT":species.name();
            final int modelHeight=height;final boolean mature=giant||trunk==2;
            var candidate=treeModels.get((int)h,(int)(h>>>32),k->{
                var geometry=world.environmentRevision>=com.owenbard.backcountry_wilds.core.WorldgenRevisions.SPIRE_SPRUCE&&family.equals("SPRUCE")?TreeGeometry.spire(x,y,z,modelHeight,mature,h,world.environmentRevision>=com.owenbard.backcountry_wilds.core.WorldgenRevisions.SUMMIT_SNOW)
                    :world.environmentRevision>=com.owenbard.backcountry_wilds.core.WorldgenRevisions.SLENDER_BIRCH&&family.equals("BIRCH")?TreeGeometry.slenderBirch(x,y,z,modelHeight,h)
                    :TreeGeometry.tree(x,y,z,modelHeight,family,mature,h,world.environmentRevision>=10);
                java.util.Map<Long,int[]> columnBounds=new java.util.HashMap<>();
                for(var voxel:geometry.voxels()){
                    long key=((long)voxel.x()<<32)^(voxel.z()&0xffffffffL);
                    int[] bounds=columnBounds.computeIfAbsent(key,unused->new int[]{Integer.MAX_VALUE,Integer.MIN_VALUE});
                    if(voxel.y()>y)bounds[0]=Math.min(voxel.y(),bounds[0]);
                    bounds[1]=Math.max(voxel.y(),bounds[1]);
                }
                // Validate the complete crown against analytical terrain, independently of which
                // neighboring chunks exist. Reject a ridge-intersecting skeleton rather than clipping it.
                for(var entry:columnBounds.entrySet()){
                    int bx=(int)(entry.getKey()>>32),bz=(int)(long)entry.getKey();
                    var bounds=entry.getValue();
                    if(!ordinaryAt(bx,bz,913)||!world.vegetation.alpineEcology().allowsVegetationAt(bx,bounds[1],bz)
                        ||bounds[0]!=Integer.MAX_VALUE&&world.terrain.elevationAt(bx,bz)>=bounds[0])return java.util.Optional.empty();
                }
                return java.util.Optional.of(geometry);
            });
            if(candidate.isEmpty())return;
            var shape=candidate.get();
            Block modelLog=switch(species){case BIRCH->Blocks.BIRCH_LOG;case SPRUCE->Blocks.SPRUCE_LOG;case DARK_OAK->Blocks.DARK_OAK_LOG;case JUNGLE->Blocks.JUNGLE_LOG;default->Blocks.OAK_LOG;};
            Block modelLeaves=switch(species){case BIRCH->Blocks.BIRCH_LEAVES;case SPRUCE->Blocks.SPRUCE_LEAVES;case DARK_OAK->Blocks.DARK_OAK_LEAVES;case JUNGLE->Blocks.JUNGLE_LEAVES;default->Blocks.OAK_LEAVES;};
            for(var v:shape.voxels()){
                var state=v.kind()==PalmGeometry.Kind.LOG?modelLog.defaultBlockState().setValue(RotatedPillarBlock.AXIS,switch(v.axis()){case X->Direction.Axis.X;case Y->Direction.Axis.Y;case Z->Direction.Axis.Z;}):modelLeaves.defaultBlockState().setValue(LeavesBlock.DISTANCE,v.distance()).setValue(LeavesBlock.PERSISTENT,false);
                put(level,chunk,v.x(),v.y(),v.z(),state,v.kind()==PalmGeometry.Kind.LOG&&v.y()<y);
            }
            return;
        }
        for (int dy = -1; dy < height; dy++) {
            // A giant's wide bole tapers to a single leader inside its upper crown.
            int width=giant&&dy>=height*3/4?1:trunk;
            for (int dx = 0; dx < width; dx++) for (int dz = 0; dz < width; dz++)
                put(level, chunk, x + dx, y + dy, z + dz, log.defaultBlockState(), dy < 0);
        }
        if(species==TreeSpecies.SPRUCE) {
            int crownStart=giant?height/2:Math.min(Math.max(1,height/3),2+(int)((h>>>40)&3));
            double spread=giant?5.5:2.3+unit(Hash64.mix(h+3))*1.8;
            if(!giant)spread*=1+.10*world.surface.northernInfluence(x,z);
            if(!giant)spread*=Math.min(1,height/9.0);
            int leanX=(int)((h>>>42)%3)-1,leanZ=(int)((h>>>46)%3)-1;
            for(int dy=crownStart;dy<=height;dy++) {
                double fraction=(height-dy)/(double)Math.max(1,height-crownStart);
                double radius=.5+spread*fraction;
                if(((dy+(h&3))%3)==0)radius*=.65;
                if(!giant&&dy<height)radius=Math.max(1.3,radius);
                if(giant&&dy<height)radius=Math.max(1.5,radius);
                // Crown asymmetry belongs on wide boughs. At the narrow tip the trunk and
                // foliage must meet; shifting that last layer used to expose the top log.
                int ox=!giant&&height>7&&dy>height*2/3&&radius>1.6?leanX:0;
                int oz=!giant&&height>7&&dy>height*2/3&&radius>1.6?leanZ:0;
                int branchLength=Math.min(4,Math.max(0,(int)Math.floor(radius)-1));
                if(giant && dy<height && dy%4==0)for(int d=-branchLength;d<=branchLength;d++) {
                    put(level,chunk,x+d,y+dy,z,log.defaultBlockState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.X),false);
                    put(level,chunk,x,y+dy,z+d,log.defaultBlockState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.Z),false);
                }
                crown(level,chunk,x+ox,y+dy,z+oz,radius,.65,radius*.85,leaves,h+dy);
            }
            put(level,chunk,x,y+height,z,leaves.defaultBlockState().setValue(LeavesBlock.DISTANCE,1),false);
        } else {
            double spread=species==TreeSpecies.BIRCH?2.1:2.5+unit(Hash64.mix(h+4))*1.2;
            if(species==TreeSpecies.BIRCH)spread*=1+.10*world.surface.northernInfluence(x,z);
            crown(level,chunk,x,y+height-1,z,spread,2.2,spread*.9,leaves,h);
            int branches=species==TreeSpecies.BIRCH?2:3;
            for(int i=0;i<branches;i++) {
                long branch=Hash64.mix(h+i+11);
                double angle=unit(branch)*Math.PI*2;
                int bx=(int)Math.round(Math.cos(angle)*2),bz=(int)Math.round(Math.sin(angle)*2);
                int by=y+height-3+(int)((branch>>>20)&1);
                for(int step=1;step<=2;step++)
                    put(level,chunk,x+(int)Math.round(bx*step/2.0),by+step/2,z+(int)Math.round(bz*step/2.0),log.defaultBlockState(),false);
                crown(level,chunk,x+bx,by+1,z+bz,spread*.75,1.8,spread*.7,leaves,branch);
            }
        }
    }
    private void crown(WorldGenLevel level,ChunkAccess chunk,int x,int y,int z,double rx,double ry,double rz,Block leaves,long salt) {
        for(int dx=-(int)Math.ceil(rx);dx<=rx;dx++)for(int dy=-(int)Math.floor(ry);dy<=ry;dy++)for(int dz=-(int)Math.ceil(rz);dz<=rz;dz++) {
            double r=dx*dx/(rx*rx)+dy*dy/(ry*ry)+dz*dz/(rz*rz);
            if(r>1.12 || (r>.72 && unit(hash(x+dx,z+dz,salt+dy))<.12))continue;
            put(level,chunk,x+dx,y+dy,z+dz,leaves.defaultBlockState().setValue(LeavesBlock.DISTANCE,Math.min(6,Math.max(1,Math.abs(dx)+Math.abs(dz)+Math.abs(dy)))),false);
        }
    }
    private void details(WorldGenLevel level, ChunkAccess chunk) {
        int sx = chunk.getPos().getMinBlockX(), sz = chunk.getPos().getMinBlockZ();
        for (int gx = Math.floorDiv(sx - 9, 12); gx <= Math.floorDiv(sx + 24, 12); gx++)
            for (int gz = Math.floorDiv(sz - 9, 12); gz <= Math.floorDiv(sz + 24, 12); gz++) {
                long h = hash(gx, gz, 914);
                int x = gx * 12 + (int)((h >>> 8) % 12), z = gz * 12 + (int)((h >>> 16) % 12);
                var s = world.surface.sampleAt(x, z);
                if (s.water().wet() || s.slope() > 1) continue;
                int y = s.water().bedY();
                double rockChance=s.talus()?.55:.10+Math.min(.12,s.slope()*.12)
                    +Math.max(0,s.water().bedY()-230)*.0004+s.water().bankMoisture()*.04;
                rockChance*=1+.30*world.surface.northernInfluence(x,z);
                rockChance*=1-world.surface.redInfluence(x,z)*.70*(s.talus()?.4:1);
                if(world.terrainRevision>=2) {
                    var c=world.terrain.advancedContextAt(x,z);double bias=0;
                    for(var w:world.provinces.weightedInfluencesAt(x,z))bias+=w.weight()*
                        com.owenbard.backcountry_wilds.terrain.fields.EnvironmentalResponse.rockClusterBias(c,w.province().terrain().advancedProfile());
                    rockChance+=bias;
                }
                if(world.environmentRevision>=5) {
                    double mountain=mountainRockContextAt(x,z,s.water().bedY());
                    rockChance*=com.owenbard.backcountry_wilds.environment.detail.SmallStone.densityFactor(s.slope(),mountain,s.water().bankMoisture());
                    if(mountain>.3)rockChance=Math.max(rockChance,.16+mountain*.22);
                }
                if (unit(h) < rockChance) {
                    if(world.environmentRevision>=5) {smallStone(level,chunk,x,z,h);continue;}
                    double rx=1.3+unit(Hash64.mix(h+21))*2.6,rz=1.2+unit(Hash64.mix(h+22))*2.4,ry=.9+unit(Hash64.mix(h+23))*2.4;
                    // Uncommon larger slabs and outcrops extend the existing boulder model.
                    if(unit(Hash64.mix(h+25))>.965){rx+=3.5;rz+=2.5;ry=unit(Hash64.mix(h+26))<.5?1.2:ry+2;}
                    double angle=unit(Hash64.mix(h+24))*Math.PI,cos=Math.cos(angle),sin=Math.sin(angle);
                    boolean grayAccent=unit(Hash64.mix(h+28))<world.surface.redInfluence(x,z)*.08;
                    for (int dx=-8;dx<=8;dx++)for(int dz=-8;dz<=8;dz++) {
                        double u=dx*cos+dz*sin,v=-dx*sin+dz*cos;
                        double r=u*u/(rx*rx)+v*v/(rz*rz);
                        double edge=1+grove.sample((x+dx)/7.0,(z+dz)/7.0)*.18;
                        if(r>edge)continue;
                        var ground=world.hydrology.columnAt(x+dx,z+dz);
                        if(ground.wet()||Math.abs(ground.bedY()-y)>4)continue;
                        int top=y+(int)Math.floor(ry*Math.sqrt(Math.max(0,edge-r)));
                        // Each rock column meets local ground, including the thin outer rim.
                        // This avoids suspended edges on sloping terrain, without lake intrusion.
                        for(int py=ground.bedY()-1;py<=top;py++) {
                            put(level,chunk,x+dx,py,z+dz,grayAccent?world.surface.grayRockAt(x+dx,py,z+dz):world.surface.rockAt(x+dx,py,z+dz),true);
                        }
                    }
                } else if (unit(h) > .92 && s.vegetation().canopyDensity() > .35) {
                    boolean alongX = (h & 1) == 0;
                    for (int i = -2; i <= 2; i++) {
                        int px = x + (alongX ? i : 0), pz = z + (alongX ? 0 : i);
                        if (world.hydrology.columnAt(px,pz).wet() || world.hydrology.columnAt(px, pz).bedY()!=y) continue;
                        put(level, chunk, px, y + 1, pz, Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, alongX ? Direction.Axis.X : Direction.Axis.Z), false);
                    }
                }
            }
    }
    private double mountainRockContextAt(int x,int z,int height){
        double weight=world.surface.divideInfluence(x,z)+world.provinces.influenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.GRANITE_MOUNTAINS);
        return weight*Math.clamp((height-110)/185.0,0,1)*(.25+.75*world.terrain.advancedContextAt(x,z).mountainEnvelope());
    }
    private void smallStone(WorldGenLevel level,ChunkAccess chunk,int x,int z,long salt){
        var transform=new com.owenbard.backcountry_wilds.environment.detail.DetailTransform((int)((salt>>>24)&3),(salt&1)!=0,0);
        for(var offset:com.owenbard.backcountry_wilds.environment.detail.SmallStone.shape(salt)){
            var p=transform.apply(offset.x(),offset.z());int px=x+p.x(),pz=z+p.z();
            if((px>>4)!=chunk.getPos().x()||(pz>>4)!=chunk.getPos().z())continue;
            var ground=world.hydrology.columnAt(px,pz);
            if(ground.wet())continue;int y=ground.bedY()+1+offset.y();
            var pos=new BlockPos(px,y,pz);var state=level.getBlockState(pos);
            if(state.is(BlockTags.LOGS)||state.is(BlockTags.LEAVES)||!level.getBlockState(pos.below()).isSolid())continue;
            put(level,chunk,px,y,pz,world.surface.rockAt(px,y,pz),false);
        }
    }
    private void put(WorldGenLevel level, ChunkAccess chunk, int x, int y, int z, BlockState block, boolean allowSoil) {
        if ((x >> 4) != chunk.getPos().x() || (z >> 4) != chunk.getPos().z() || y > level.getMaxY()) return;
        if(!ordinaryAt(x,z,913))return;
        if((block.is(BlockTags.LOGS)||block.is(BlockTags.LEAVES))&&!world.vegetation.alpineEcology().allowsVegetationAt(x,y,z))return;
        BlockPos p = new BlockPos(x, y, z);
        BlockState old = level.getBlockState(p);
        if (old.isAir() || old.is(BlockTags.REPLACEABLE_BY_TREES) || old.is(BlockTags.LEAVES) || (allowSoil && soil(old)))
            level.setBlock(p, block, 2);
    }
    private void placePlant(WorldGenLevel level, BlockPos pos, BlockState plant) {
        if(!plant.is(Blocks.SNOW)&&!world.vegetation.alpineEcology().allowsVegetationAt(pos.getX(),pos.getY(),pos.getZ()))return;
        if (level.getBlockState(pos).isAir() && plant.canSurvive(level, pos)) {
            level.setBlock(pos, plant, 2);
            // Environment 15: grass and podzol under snow show their snowy sides.
            if (world.environmentRevision >= 15 && plant.is(Blocks.SNOW)) {
                var below = level.getBlockState(pos.below());
                if (below.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.SNOWY))
                    level.setBlock(pos.below(), below.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.SNOWY, true), 2);
            }
        }
    }
    private void desertPlant(WorldGenLevel level,BlockPos pos,com.owenbard.backcountry_wilds.surface.engine.SurfaceEngine.Column surface,long salt,double chance) {
        if(surface.water().wet()||surface.slope()>.6)return;
        var ground=level.getBlockState(pos.below());
        if(chance<surface.vegetation().understoryDensity()*.8) {
            Block plant=unit(Hash64.mix(salt+83))<.28?Blocks.DEAD_BUSH:Blocks.SHORT_DRY_GRASS;
            placePlant(level,pos,plant.defaultBlockState());
        } else if(chance>.9994&&(ground.is(Blocks.SAND)||ground.is(Blocks.RED_SAND))) {
            // Extremely occasional cactus; every column respects vanilla placement rules.
            for(int dy=0;dy<2+(int)((salt>>>32)&1);dy++) {
                BlockPos p=pos.above(dy);if(!level.getBlockState(p).isAir()||!Blocks.CACTUS.defaultBlockState().canSurvive(level,p))break;
                level.setBlock(p,Blocks.CACTUS.defaultBlockState(),2);
            }
        }
    }
    private void placeTallPlant(WorldGenLevel level,BlockPos pos,BlockState plant) {
        if(!world.vegetation.alpineEcology().allowsVegetationAt(pos.getX(),pos.getY()+1,pos.getZ()))return;
        if(level.getBlockState(pos).isAir()&&level.getBlockState(pos.above()).isAir()&&plant.canSurvive(level,pos)) {
            level.setBlock(pos,plant.setValue(DoublePlantBlock.HALF,DoubleBlockHalf.LOWER),2);
            level.setBlock(pos.above(),plant.setValue(DoublePlantBlock.HALF,DoubleBlockHalf.UPPER),2);
        }
    }
    private BlockState flower(WildflowerSpecies species) {
        return (switch (species) {
            case DANDELION -> Blocks.DANDELION; case POPPY -> Blocks.POPPY; case BLUE_ORCHID -> Blocks.BLUE_ORCHID;
            case ALLIUM -> Blocks.ALLIUM; case AZURE_BLUET -> Blocks.AZURE_BLUET; case TULIP_RED -> Blocks.RED_TULIP;
            case TULIP_ORANGE -> Blocks.ORANGE_TULIP; case TULIP_WHITE -> Blocks.WHITE_TULIP; case TULIP_PINK -> Blocks.PINK_TULIP;
            case OXEYE_DAISY -> Blocks.OXEYE_DAISY; case CORNFLOWER -> Blocks.CORNFLOWER; case LILY_OF_THE_VALLEY -> Blocks.LILY_OF_THE_VALLEY;
            case NONE -> Blocks.SHORT_GRASS;
        }).defaultBlockState();
    }
}
