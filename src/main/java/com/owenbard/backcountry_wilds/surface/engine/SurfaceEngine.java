package com.owenbard.backcountry_wilds.surface.engine;

import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.core.noise.GradientNoise;
import com.owenbard.backcountry_wilds.hydrology.engine.WaterColumn;
import com.owenbard.backcountry_wilds.vegetation.engine.*;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Geological palette and soil decisions, independent of block placement. */
public final class SurfaceEngine {
    public record Column(WaterColumn water, VegetationSample vegetation, BlockState top, int soilDepth,
                         double slope, boolean snow, boolean talus) {}
    private final WorldgenContext world;
    private final GradientNoise stone;
    private final RedCanyonGeology redGeology;
    private final GrayStoneGeology grayGeology;
    private final CascadeGeology cascadeGeology;
    private final BoundedCache<Column> cache = new BoundedCache<>(8192);
    private final BoundedCache<Integer> snowDrifts=new BoundedCache<>(2048);
    private final BoundedCache<BlockState> glacialCovers=new BoundedCache<>(8192);
    private final GradientNoise glacialSnow;
    private final GradientNoise streamRocks;
    private record Cliff(int top,int[] edgeHeights,boolean spine,double joint,double offset,double layerSize,double influence) {}
    private static final Cliff NO_CLIFF=new Cliff(Integer.MAX_VALUE,new int[7],true,0,0,1,0);
    private final BoundedCache<Cliff> cliffs=new BoundedCache<>(4096);
    private final BoundedCache<Cliff> originalCliffs=new BoundedCache<>(4096);
    private record MountainFlank(double mask,double rockProbability) {}
    private static final MountainFlank NO_FLANK=new MountainFlank(0,0);
    private final BoundedCache<MountainFlank> mountainFlanks=new BoundedCache<>(4096);
    private final com.owenbard.backcountry_wilds.terrain.density.AdvancedDensity advancedDensity;
    private final boolean advancedRockLayers;
    public SurfaceEngine(WorldgenContext world) { this.world = world; stone = new GradientNoise(world.seed ^ 0x53555246L);redGeology=new RedCanyonGeology(world.seed,world.environmentRevision>=1,world.terrainRevision>=1,world.environmentRevision>=10,world.environmentRevision>=11).softRamp(world.terrainRevision>=18);grayGeology=new GrayStoneGeology(world.seed).natural(world.terrainRevision>=18).textured(world.terrainRevision>=19);cascadeGeology=new CascadeGeology(world.seed);
        streamRocks=new GradientNoise(world.seed^0x53545245414d524fL);
        glacialSnow=new GradientNoise(world.seed^0x474c414349414c53L);
        advancedDensity=new com.owenbard.backcountry_wilds.terrain.density.AdvancedDensity(world.seed);
        var stage=com.owenbard.backcountry_wilds.terrain.landforms.AdvancedDivideLandform.Stage.valueOf(System.getProperty("backcountry_wilds.advancedLayers","FULL").toUpperCase(java.util.Locale.ROOT));
        advancedRockLayers=stage.ordinal()>=com.owenbard.backcountry_wilds.terrain.landforms.AdvancedDivideLandform.Stage.FINAL.ordinal();
    }
    /** Fluid interval only: preserve the accepted plane, with two supported cover layers
     * on very high glacial reservoirs. This never searches for or creates a new basin. */
    public BlockState waterBlockAt(int x,int y,int z,WaterColumn water){
        if(water.type()==com.owenbard.backcountry_wilds.hydrology.engine.WaterFeatureType.LEDGE_SPRING&&water.waterfall())
            return Blocks.WATER.defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL,8);
        if(world.environmentRevision>=3&&!world.uniformTerrain&&water.type()==com.owenbard.backcountry_wilds.hydrology.engine.WaterFeatureType.ROCKY_STREAM) {
            // The central flow spine stays open. Supported outer-channel clusters can break
            // the surface; quieter clusters remain underwater on two-block-deep runs.
            double cluster=streamRocks.sample(x/27.0,z/27.0),shape=streamRocks.sample(x/6.0+8,z/6.0-3);
            if(water.bankMoisture()>.68&&cluster>.12&&shape>.05&&(y<water.waterY()||shape>.28))return rockAt(x,y,z);
            return Blocks.WATER.defaultBlockState();
        }
        if(world.terrainRevision<2||world.uniformTerrain||!water.wet()||water.waterY()<315||y<water.waterY()-1
            ||water.type()!=com.owenbard.backcountry_wilds.hydrology.engine.WaterFeatureType.ALPINE_LAKE)return Blocks.WATER.defaultBlockState();
        var cover=glacialCovers.get(x,z,k->{
            double limit=world.vegetation.alpineEcology().upperLimitAt(x,z);
            if(!Double.isFinite(limit)||water.waterY()<limit+20)return Blocks.WATER.defaultBlockState();
            double patch=glacialSnow.fbm(x/53.0+6.7,z/53.0-12.1,2,2,.4)+glacialSnow.sample(x/160.0,z/160.0)*.25;
            return (water.waterY()-water.bedY()>=2&&patch>.04?Blocks.SNOW_BLOCK:Blocks.PACKED_ICE).defaultBlockState();
        });
        return cover.is(Blocks.WATER)||y==water.waterY()?cover:Blocks.PACKED_ICE.defaultBlockState();
    }
    /** Full snow blocks accumulate on sheltered ledges/couloirs, not an altitude ring. */
    public int snowDepthAt(int x,int z) {
        if(world.uniformTerrain)return 0;
        if(world.terrain.springShelfAt(x,z).meadow()>.14)return 0;
        boolean cascade=world.vegetation.ecology().influenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.CASCADE_MOUNTAINS)>.8;
        if(!cascade&&divideInfluence(x,z)<.8)return 0;
        return snowDrifts.get(x,z,k->{
            double h=world.terrain.sampleAt(x,z).preciseElevation();if(h<(cascade&&world.environmentRevision>=7?370:325))return 0;
            if(!cascade){var land=world.terrain.divide().sampleAt(x,z);if(h<Math.max(land.lakeLevel(),land.streamLevel()))return 0;}
            double slope=world.terrain.slopeAt(x,z);if(slope>=(cascade?2.2:1.6))return 0;
            if(cascade){
                var context=world.terrain.advancedContextAt(x,z);
                double aspect=(world.terrain.sampleAt(x,z-8).preciseElevation()-world.terrain.sampleAt(x,z+8).preciseElevation())/16;
                double field=glacialSnow.fbm(x/170.0+9,z/220.0-5,2,2,.4);
                double cold=h+Math.clamp(aspect*28,-25,25)+context.cirque()*32+field*46;
                double cover=field+context.cirque()*.35+(h-365)/190;
                if(cold<(world.environmentRevision>=7?385:340)||cover<-.20||slope>2.1)return 0;
                return 1+(int)Math.floor(2*smooth((cover+.1)/.6)*(1-smooth((slope-.75)/.65)));
            }
            double shelter=0;
            for(int radius:new int[]{8,24}) {
                double rim=(world.terrain.sampleAt(x-radius,z).preciseElevation()+world.terrain.sampleAt(x+radius,z).preciseElevation()+
                    world.terrain.sampleAt(x,z-radius).preciseElevation()+world.terrain.sampleAt(x,z+radius).preciseElevation())/4;
                shelter=Math.max(shelter,rim-h);
            }
            double aspect=(world.terrain.sampleAt(x,z-8).preciseElevation()-world.terrain.sampleAt(x,z+8).preciseElevation())/16;
            double patch=stone.fbm(x/220.0+4.7,z/280.0-8.3,2,2,.4);
            double cold=h+Math.clamp(aspect*32,-30,30)+Math.min(25,shelter*3)+patch*55;
            if(cold<(cascade?365:355)||shelter<.8&&!(slope<.4&&aspect>.08&&patch>.12))return 0;
            double deposit=smooth((shelter-.5)/7)*.7+smooth((patch+.05)/.4)*.3;
            return 1+(int)Math.floor(Math.min(2,deposit*2.8));
        });
    }

    public double rainforestInfluence(int x,int z){return world.vegetation.ecology().influenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.ANCIENT_RAINFOREST);}
    public boolean rainforestAt(int x,int z){double w=rainforestInfluence(x,z);return w>=1-1e-12||w>0&&ecotoneThreshold(x,z,stone.sample(x/115.0+11,z/115.0-7),.48)<w;}
    public double cascadeInfluence(int x,int z){return world.vegetation.ecology().influenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.CASCADE_MOUNTAINS);}
    public boolean cascadeAt(int x,int z){double w=cascadeInfluence(x,z);return w>=1-1e-12||w>0&&ecotoneThreshold(x,z,stone.sample(x/(world.environmentRevision>=9?115.0:52.0)-9,z/(world.environmentRevision>=9?115.0:52.0)+4),1.45)<w;}

    /**
     * Threshold for an ecotone switch against a province weight. Legacy revisions keep their exact
     * one-scale rule. Environment 9 uses broad interfingered lobes plus 4-block dithering, so the
     * mix of the two sides, and with it the client-blended grass colour, ramps across the whole
     * border instead of flipping along a noise contour.
     */
    public double ecotoneThreshold(int x,int z,double coarse,double legacyAmplitude){
        if(world.environmentRevision<9)return Math.clamp(.5+coarse*legacyAmplitude,0,1);
        if(world.environmentRevision>=14) {
            // Environment 14: the 4x4 dither printed grid-aligned squares of grass in sand and
            // stair-stepped edges. Small organic patches (two noise scales a few blocks to a few
            // tens of blocks across) plus a light per-block jitter give the same gradual mix of
            // the two sides without any grid.
            double patches=stone.sample(x/9.0+31.7,z/9.0-12.9)*.22+stone.sample(x/23.0-4.1,z/23.0+17.3)*.14;
            return .5+coarse*.34+patches+(hash01(x,z,0x45434f544f4e45L)-.5)*.06;
        }
        return .5+coarse*.34+(hash01(x>>2,z>>2,0x45434f544f4e45L)-.5)*.34;
    }
    public BlockState rockAt(int x, int y, int z) {
        if(world.uniformTerrain)return Blocks.STONE.defaultBlockState();
        if(world.terrainRevision>=18) {
            // Red rock meets its neighbour along one wandering contact, not in scattered grey pockets.
            double red=redInfluence(x,z);
            if(world.terrainRevision>=com.owenbard.backcountry_wilds.core.WorldgenRevisions.LAKE_PLACES&&red>.5) {
                var salt=world.terrain.redCanyon().saltAt(x,z);
                if(salt.weight()>.5) {
                    if(salt.peak()>.05)return saltRockAt(x,y,z);
                    int ground=world.terrain.elevationAt(x,z);
                    if(y>ground-3)return (salt.salt()>.4?Blocks.CALCITE:Blocks.PACKED_MUD).defaultBlockState();
                    if(y>ground-7)return Blocks.DYED_TERRACOTTA.white().defaultBlockState();
                    return saltRockAt(x,y,z);
                }
            }
            if(world.terrainRevision>=com.owenbard.backcountry_wilds.core.WorldgenRevisions.ABRUPT_RANGES&&red>0&&red<1) {
                // Terrain 28: toward the province edge the red beds thin over the grey basement, so a
                // canyon wall shows red above grey along a wavy, dipping contact instead of a straight
                // vertical seam where one column is red and the next grey.
                double t=red-(.5+stone.sample(x/310.0-4.4,z/310.0+6.6)*.25);
                double thick=smoothStep((t+.16)/.5)*170;
                double ground=(world.terrain.elevationAt(x-48,z)+world.terrain.elevationAt(x+48,z)+world.terrain.elevationAt(x,z-48)+world.terrain.elevationAt(x,z+48)+2.0*world.terrain.elevationAt(x,z))/6;
                double contact=ground-thick+stone.sample(x/64.0+13.1,z/64.0-2.2)*9+stone.sample(x/520.0-3.7,z/520.0+9.2)*22
                    +stone.sample(x/19.0-8.8,z/19.0+4.4)*3+(hash01(x,z,0x434f4e54L)-.5)*2;
                if(thick>2&&y>=contact)return redGeology.rockAt(x,y,z);
            }
            else if(red>0&&red>=.5+stone.sample(x/310.0-4.4,z/310.0+6.6)*.25)return redGeology.rockAt(x,y,z);
            if(red>0&&red<1&&!uplandAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.HIGH_PLATEAU)
                &&world.provinces.influenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.GRANITE_MOUNTAINS)<=0
                &&!rainforestAt(x,z)&&!cascadeAt(x,z)&&!tropicalAt(x,z)&&!divideAt(x,z)&&!northernAt(x,z))return grayGeology.rockAt(x,y,z,false);
        }
        if(world.terrainRevision>=18&&uplandAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.HIGH_PLATEAU)) {
            double v=naturalBed(x,y,z,26,3);
            if(v>.42&&v<.6&&stone.sample(x/380.0-5,z/380.0+8)>.05)return Blocks.SMOOTH_SANDSTONE.defaultBlockState();
            if(v>=.6)return (v>.86?Blocks.CALCITE:Blocks.DIORITE).defaultBlockState();
            return (v<-.72?Blocks.ANDESITE:Blocks.STONE).defaultBlockState();
        }
        if(uplandAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.HIGH_PLATEAU)) {
            double beds=y+stone.sample(x/240.0+7,z/240.0-9)*9;
            int band=Math.floorMod((int)Math.floor(beds),26);
            if(world.environmentRevision>=11&&band>=18&&band<23&&stone.sample(x/380.0-5,z/380.0+8)>.05)
                return Blocks.SMOOTH_SANDSTONE.defaultBlockState();
            if(band>=19)return (band>=24?Blocks.CALCITE:Blocks.DIORITE).defaultBlockState();
            return (band<4?Blocks.ANDESITE:Blocks.STONE).defaultBlockState();
        }
        if(world.terrainRevision>=4) {
            double granite=world.provinces.influenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.GRANITE_MOUNTAINS);
            // Fade lithology across the existing province field in irregular pockets.
            if(granite>=1||granite>0&&ecotoneThreshold(x,z,stone.sample(x/175.0+11.7,z/175.0-5.2),.48)<granite)
                return grayGeology.graniteRockAt(x,y,z,world.environmentRevision>=11);
        }
        if(rainforestAt(x,z)){double host=stone.sample(x/220.0,z/220.0);return (host>-.08?Blocks.DEEPSLATE:host<-.22?Blocks.TUFF:Blocks.ANDESITE).defaultBlockState();}
        if(cascadeAt(x,z))return cascadeGeology.rockAt(x,y,z);
        if(tropicalAt(x,z)) {
            var g=world.terrain.tropical().geographyAt(x,z);
            if(g.volcanic()>.25||g.crater()>.02)return (stone.sample(x/42.0+y/33.0,z/42.0)>.35?Blocks.BASALT:Blocks.BLACKSTONE).defaultBlockState();
            if(!world.terrain.tropical().rockyCayAt(x,z)&&y<68&&world.terrain.elevationAt(x,z)<76)return Blocks.SANDSTONE.defaultBlockState();
            return grayGeology.rockAt(x,y,z,false);
        }
        if(divideAt(x,z)) {
            if(world.terrainRevision>=18&&y>440) {
                // Beds fade in with height and pinch out sideways instead of ruled stripes.
                double v=naturalBed(x,y,z,61,11)-smoothStep((470-y)/40.0)*.5;
                if(v>.76)return Blocks.TUFF.defaultBlockState();
                if(naturalBed(x,y,z,47,23)>.8&&stone.sample(x/155.0+17,z/155.0-4)>.1)return Blocks.DEEPSLATE.defaultBlockState();
            }
            else if(world.terrainRevision>=11&&y>452) {
                double beds=y+21*stone.sample(x/195.0+3,z/195.0-9)+x*.037-z*.026;
                int layer=Math.floorMod((int)Math.floor(beds),61);
                if(layer<9)return Blocks.TUFF.defaultBlockState();
                if(layer<16&&stone.sample(x/155.0+17,z/155.0-4)>.02)return Blocks.COBBLED_DEEPSLATE.defaultBlockState();
                if(layer>49)return Blocks.ANDESITE.defaultBlockState();
            }
            double region=stone.sample(x/2600.0+24.1,z/2600.0-19.3);
            double layer=stone.sample(x/370.0+y/90.0+8.7,z/410.0-y/95.0-11.4);
            if(region>.34&&layer>.20)return Blocks.DIORITE.defaultBlockState();
            if(region<(world.environmentRevision>=11?-.40:-.34)&&layer>(world.environmentRevision>=11?.29:.22))
                return Blocks.GRANITE.defaultBlockState();
            return grayGeology.rockAt(x,y,z,false);
        }
        if(northernAt(x,z)) {
            var land=world.terrain.northern().sampleAt(x,z);
            if(world.terrainRevision>=18&&world.environmentRevision>=11&&land.paleCoast()) {
                double v=naturalBed(x,y,z,19,7);
                if(v>.42&&stone.sample(x/190.0+2,z/190.0-11)>-.14)return (v>.78?Blocks.DIORITE:Blocks.SMOOTH_SANDSTONE).defaultBlockState();
            }
            else if(world.environmentRevision>=11&&land.paleCoast()) {
                double bed=y+stone.sample(x/330.0-9,z/330.0+8)*9;
                int layer=Math.floorMod((int)Math.floor(bed),19);
                if(layer>=13&&stone.sample(x/190.0+2,z/190.0-11)>-.14)
                    return (layer>=17?Blocks.DIORITE:Blocks.SMOOTH_SANDSTONE).defaultBlockState();
            }
            return grayGeology.rockAt(x,y,z,land.paleCoast());
        }
        if(redGeology.sandstoneAt(x,z,redInfluence(x,z)))return redGeology.rockAt(x,y,z);
        return grayGeology.rockAt(x,y,z,false);
    }
    /**
     * Terrain 18 strata, about -1..1. Beds dip and swell with the region, two incommensurate
     * cycles give uneven thickness, beds thin and pinch out sideways, and a one-block dither
     * softens every contact. No two hillsides share the same spacing or tilt.
     */
    private double naturalBed(int x,int y,int z,double period,int salt) {
        double b=y+stone.sample(x/1500.0+salt*3.1,z/1500.0-salt*1.7)*period*2.2
            +stone.sample(x/420.0-salt*2.3,z/420.0+salt*4.1)*period*.55
            +stone.sample(x/95.0+salt,z/95.0-salt)*period*.12;
        if(world.terrainRevision>=19) {
            // Terrain 19: beds also bend over tens of blocks and wobble in 3D, so a hillside
            // cut through them shows wavy, thickening and thinning layers, not ruled lines.
            b+=stone.sample(x/150.0-salt*1.9,z/150.0+salt*3.7)*period*.45
                +stone.sample(x/41.0+y/37.0+salt,z/43.0-y/33.0-salt)*period*.16
                +(hash01(x+y*31,z-y*17,salt)-.5)*1.6;
        }
        double t=b/period*Math.PI*2;
        double v=Math.sin(t)*.62+Math.sin(t*1.618+1.3+stone.sample(x/800.0,z/800.0+salt)*2)*.38;
        double pinch=.75+stone.sample(x/240.0+salt*5.3,z/240.0-salt*2.9)*.45;
        // Lenses: a bed swells and pinches out within a few dozen blocks.
        if(world.terrainRevision>=19)pinch+=stone.sample(x/55.0+y/60.0-salt*4.4,z/55.0-salt*.7)*.5;
        return v*Math.clamp(pinch,0,1.1);
    }
    private static double smoothStep(double value){double t=Math.clamp(value,0,1);return t*t*(3-2*t);}
    public BlockState grayRockAt(int x,int y,int z){return grayGeology.rockAt(x,y,z,false);}
    public double redInfluence(int x,int z){return world.provinces.influenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.SANDSTONE_PLATEAUS);}
    public double northernInfluence(int x,int z){return world.provinces.influenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_FOREST);}
    public double divideInfluence(int x,int z){return world.provinces.influenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_DIVIDE);}
    public boolean uplandAt(int x,int z,com.owenbard.backcountry_wilds.terrain.TerrainStyle style) {
        if(world.environmentRevision<10)return false;
        double weight=world.provinces.influenceAt(x,z,style);
        return weight>=1||weight>0&&weight>ecotoneThreshold(x,z,stone.sample(x/180.0-9,z/180.0+8),.48);
    }
    public boolean tropicalAt(int x,int z) {
        double t=world.environmentRevision>=6?world.vegetation.ecology().influenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.TROPICAL_ARCHIPELAGO):world.terrain.tropicalInfluenceAt(x,z);
        double rank=world.environmentRevision>=6?Math.clamp(.5+stone.sample(x/48.0-8.7,z/48.0+12.1)*1.45,0,1):.5+stone.sample(x/210.0-8.7,z/210.0+12.1)*.48;
        return t>=1||t>0&&rank<t;
    }
    public boolean divideAt(int x,int z) {
        double d=world.environmentRevision>=6?world.vegetation.ecology().influenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_DIVIDE):divideInfluence(x,z);
        return d>=1||d>0&&(world.environmentRevision>=6?Math.clamp(.5+stone.sample(x/52.0+9.7,z/52.0-14.1)*1.45,0,1):.5+stone.sample(x/230.0+9.7,z/230.0-14.1)*.48)<d;
    }
    public boolean northernAt(int x,int z) {
        double n=northernInfluence(x,z);return n>=1||n>0&&.5+stone.sample(x/190.0-7.7,z/190.0+13.1)*.48<n;
    }
    public boolean sandstoneAt(int x,int z){return redGeology.sandstoneAt(x,z,redInfluence(x,z));}
    public boolean paleNorthernAt(int x,int z){return northernAt(x,z)&&world.terrain.northern().sampleAt(x,z).paleCoast();}
    public boolean weatheredFaceAt(int x,int z){return redInfluence(x,z)>0||paleNorthernAt(x,z)
        ||world.terrainRevision>=1&&world.terrain.detailFieldsAt(x,z).profile().cliffStrength()>0;}
    /**
     * The only Ys, up to ceiling, at which {@link #cliffRecessAt} can be true for this column,
     * packed as (low&lt;&lt;32)|high; low&gt;high when there are none. Mirrors the column-wide
     * rejections of cliffRecessAt so per-block callers can skip it outside the span.
     */
    public long cliffRecessSpan(int x,int z,int ceiling) {
        final long none=((long)1<<32)|(0&0xffffffffL);
        if(ceiling<65)return none;
        if(world.terrain.tropicalInfluenceAt(x,z)>.5&&world.terrain.tropical().geographyAt(x,z).crater()>.01)return none;
        var face=cliffAt(x,z);
        if(face.spine())return none;
        int low=Math.max(65,face.edgeHeights()[face.edgeHeights().length-1]+1);
        if(low>ceiling)return none;
        int high=Math.min(ceiling,sampleAt(x,z).water().bedY());
        if(world.terrainRevision>=3)high=Math.min(high,face.top()-1);
        return ((long)low<<32)|(high&0xffffffffL);
    }
    /** Supported exposed-skin erosion; groundwater remains protected. */
    public boolean cliffRecessAt(int x,int y,int z) {
        if(world.terrain.tropicalInfluenceAt(x,z)>.5&&world.terrain.tropical().geographyAt(x,z).crater()>.01)return false;
        var face=cliffAt(x,z);
        if(face.spine()||y<65||y<=face.edgeHeights()[face.edgeHeights().length-1]||y>sampleAt(x,z).water().bedY())return false;
        if(world.terrainRevision>=3&&y>=face.top())return false;
        if(world.hydrology.dryBankSealAt(x,z).contains(y))return false;
        if(rawRecessAt(face,x,y,z))return true;
        // Keep only ribs with an uninterrupted rock path into a protected core.
        // Every intermediate block has the same shorter path, so evaluating
        // columns in a different order cannot strand a fragment of the skin.
        return !supportedAt(x,y,z,false);
    }
    private boolean supportedAt(int x,int y,int z,boolean original) {
        int horizon=world.terrainRevision>=3?24:12;
        for(int direction=0;direction<4;direction++)for(int distance=1;distance<=horizon;distance++) {
            int nx=x+(direction==0?-distance:direction==1?distance:0);
            int nz=z+(direction==2?-distance:direction==3?distance:0);
            if(sampleAt(nx,nz).water().bedY()<y)break;
            var neighbor=original?originalCliffAt(nx,nz):cliffAt(nx,nz);
            if(rawRecessAt(neighbor,nx,y,nz))break;
            if(neighbor.spine()||y<=neighbor.edgeHeights()[neighbor.edgeHeights().length-1])return true;
        }
        return false;
    }
    private boolean rawRecessAt(Cliff face,int x,int y,int z) {
        int radius=face.edgeHeights().length-1;
        if(face.spine()||y<65||y>=face.top()||y<=face.edgeHeights()[radius])return false;
        int distance=1;while(distance<=radius&&y<=face.edgeHeights()[distance])distance++;
        if(distance>radius)return false;
        if(world.terrainRevision>=3) {
            if(!advancedRockLayers)return false;
            var c=world.terrain.advancedContextAt(x,z);
            double slope=Math.max(sampleAt(x,z).slope(),(face.edgeHeights()[0]-face.edgeHeights()[radius])/(double)radius);
            double depth=0;
            for(var w:world.provinces.weightedInfluencesAt(x,z)) {
                var p=w.province().terrain();
                double strength=p.advancedProfile().enabled()?p.advancedProfile().cliffStrength():p.detailProfile().cliffStrength();
                depth+=w.weight()*advancedDensity.mountainSkinDepth(x,y,z,slope,strength,c.erosion(),c.resistance(),p.style());
            }
            // Terrain 18: shallower joint recesses, which read as sharp blades through faces.
            return distance<=depth*(world.terrainRevision>=18?.6:1);
        }
        double level=(y+face.offset())/face.layerSize(),phase=level-Math.floor(level);
        double weak=Math.sin(phase*Math.PI);weak*=weak;
        double grain=Math.clamp(.5+stone.sample(x/8.0+y/13.0,z/8.0-y/17.0),0,1);
        double depth=(.25+weak*2+face.joint()*2.6+grain*1.5)*face.influence()*face.influence();
        if(world.terrainRevision==2) {
            double active=0;
            for(var w:world.provinces.weightedInfluencesAt(x,z))if(w.province().terrain().advancedProfile().enabled())active+=w.weight();
            if(active>0) {
                var c=world.terrain.advancedContextAt(x,z);
                double slope=Math.max(c.slope(),(face.top()-face.edgeHeights()[6])/6.0);
                double advancedDepth=advancedRockLayers?advancedDensity.skinDepth(x,y,z,slope,face.influence(),c.erosion(),c.resistance()):0;
                depth=depth*(1-active)+advancedDepth*active;
            }
        }
        return distance<=depth;
    }
    public int cliffBottomY(int x,int z){var face=cliffAt(x,z);return face.spine()?face.top():Math.max(65,face.edgeHeights()[face.edgeHeights().length-1]+1);}
    private Cliff cliffAt(int x,int z) {
        return cliffs.get(x,z,key->{
            var face=originalCliffAt(x,z);
            if(face.spine()||supportedAt(x,sampleAt(x,z).water().bedY(),z,true))return face;
            // A top with no lateral footing keeps a rooted vertical rock rib.
            // Surface height and tree/soil anchors therefore remain unchanged.
            return new Cliff(face.top(),face.edgeHeights(),true,face.joint(),face.offset(),face.layerSize(),face.influence());
        });
    }
    private Cliff originalCliffAt(int x,int z) {
        return originalCliffs.get(x,z,key->{
            if(world.terrainRevision>=3)return mountainCliffAt(x,z);
            double red=redInfluence(x,z);boolean northern=paleNorthernAt(x,z);
            double profileStrength=world.terrainRevision>=1?world.terrain.detailFieldsAt(x,z).profile().cliffStrength():0;
            if(world.terrainRevision==2)profileStrength=world.terrain.advancedCliffStrengthAt(x,z);
            if(red<=0&&!northern&&profileStrength<=0)return NO_CLIFF;
            var surface=sampleAt(x,z);if(surface.water().wet()||!northern&&surface.water().bankMoisture()>.2)return NO_CLIFF;
            int height=world.terrain.elevationAt(x,z),highest=0;boolean narrowRidge=false;int[] edge=new int[7];edge[0]=height;
            for(int r=1;r<=6;r++) {
                int a=world.terrain.elevationAt(x-r,z),b=world.terrain.elevationAt(x+r,z),c=world.terrain.elevationAt(x,z-r),d=world.terrain.elevationAt(x,z+r);
                edge[r]=Math.min(edge[r-1],Math.min(Math.min(a,b),Math.min(c,d)));
                if(r==1)highest=Math.max(Math.max(a,b),Math.max(c,d));
                if(r==6)narrowRidge=height-a>2&&height-b>2||height-c>2&&height-d>2;
            }
            if(height-edge[6]<8)return NO_CLIFF;
            // Every local summit retains a full supporting rock spine. Thin fins/towers
            // cannot be severed into floating caps by erosion from opposing faces.
            boolean spine=height>highest||edge[6]>=height-1||height>=highest&&narrowRidge;
            if(northern) {
                double joint=1-smooth(Math.abs(stone.sample(x/21.0-13.1,z/29.0+8.7))/.12);
                return new Cliff(surface.water().bedY()-surface.soilDepth()-3,edge,spine,joint,
                    stone.sample(x/180.0+7.2,z/180.0-12.6)*8,7,northernInfluence(x,z));
            }
            if(red<=0) {
                double joint=1-smooth(Math.abs(stone.sample(x/35.0-13.1,z/49.0+8.7))/.14);
                return new Cliff(surface.water().bedY()-surface.soilDepth()-4,edge,spine,joint,
                    stone.sample(x/420.0+7.2,z/420.0-12.6)*16,11,profileStrength);
            }
            var layer=world.terrain.redCanyon().strata().at(x,z);
            double joint=1-smooth(Math.abs(stone.sample(x/21.0-13.1,z/29.0+8.7))/.12);
            return new Cliff(surface.water().bedY()-surface.soilDepth()-3,edge,spine,joint,
                layer.offset()+stone.sample(x/37.0+2.7,z/37.0-9.8)*5,layer.thickness()*.22,red);
        });
    }
    private Cliff mountainCliffAt(int x,int z) {
        if(world.uniformTerrain)return NO_CLIFF;
        var surface=sampleAt(x,z);
        if(surface.water().wet()||surface.water().bankMoisture()>.2||surface.slope()<.3)return NO_CLIFF;
        double strength=0;
        for(var w:world.provinces.weightedInfluencesAt(x,z)) {
            var p=w.province().terrain();
            strength+=w.weight()*(p.advancedProfile().enabled()?p.advancedProfile().cliffStrength():p.detailProfile().cliffStrength());
        }
        if(strength<=0)return NO_CLIFF;
        int height=world.terrain.elevationAt(x,z),highest=0;boolean narrowRidge=false;int[] edge=new int[13];edge[0]=height;
        for(int r=1;r<edge.length;r++) {
            int a=world.terrain.elevationAt(x-r,z),b=world.terrain.elevationAt(x+r,z),c=world.terrain.elevationAt(x,z-r),d=world.terrain.elevationAt(x,z+r);
            edge[r]=Math.min(edge[r-1],Math.min(Math.min(a,b),Math.min(c,d)));
            if(r==1)highest=Math.max(Math.max(a,b),Math.max(c,d));
            if(r==12)narrowRidge=height-a>2&&height-b>2||height-c>2&&height-d>2;
        }
        // Broad sidewalls expose rock at much smaller grades than a local cliff.
        // A twelve-block shell remains shallower than its protected interior.
        if(height-edge[12]<4||surface.slope()<.3)return NO_CLIFF;
        // Both opposing sides descending within the shell identifies a narrow
        // rooted fin even when a small surface joint makes its neighbor higher.
        // Protect its whole width rather than only the local highest column.
        boolean spine=narrowRidge||height>highest||edge[12]>=height-1;
        // Keep the top anchor and its soil. A second blanket cap would consume
        // the entire exposed shell of ordinary .4-.9 grade mountain sides.
        return new Cliff(surface.water().bedY()-surface.soilDepth(),edge,spine,0,0,1,strength);
    }
    private static double smooth(double value){double t=Math.clamp(value,0,1);return t*t*(3-2*t);}

    /** Broad mountain soil/rock ecotone only. Small outcrops and local cliff
     * edges never enter this mask, even when their immediate slope is steep. */
    public double mountainFlankMaskAt(int x,int z){return mountainFlankAt(x,z).mask();}
    public double mountainRockProbabilityAt(int x,int z){return mountainFlankAt(x,z).rockProbability();}
    private MountainFlank mountainFlankAt(int x,int z) {
        if(world.terrainRevision<3||world.environmentRevision<4||world.uniformTerrain)return NO_FLANK;
        return mountainFlanks.get(x,z,k->{
            var water=world.hydrology.columnAt(x,z);double h=world.terrain.sampleAt(x,z).preciseElevation();
            double local=world.terrain.slopeAt(x,z);
            if(water.wet()||water.bankMoisture()>.2||h<145||local>=1.25
                ||!world.vegetation.alpineEcology().allowsVegetationAt(x,water.bedY(),z)
                ||geologicalTalusAt(x,z,local))return NO_FLANK;
            // Measure the inherited mountain over ninety-six blocks. A twelve-block
            // cliff/boulder cannot masquerade as a broad sidewall in this stencil.
            double a=world.terrain.baseSampleAt(x-48,z).preciseElevation(),b=world.terrain.baseSampleAt(x+48,z).preciseElevation();
            double c=world.terrain.baseSampleAt(x,z-48).preciseElevation(),d=world.terrain.baseSampleAt(x,z+48).preciseElevation();
            double broad=Math.hypot((b-a)/96,(d-c)/96),relief=Math.max(Math.max(a,b),Math.max(c,d))-Math.min(Math.min(a,b),Math.min(c,d));
            if(relief<=16||broad<=.14||local>broad*2.6+.25)return NO_FLANK;
            double mask=smooth((broad-.14)/.22)*smooth((1.12-broad)/.3)*smooth((relief-16)/20)
                *smooth((h-145)/55)*smooth((1.25-local)/.35)
                *smooth((world.terrain.baseSampleAt(x,z).mountainFactor()-.18)/.32);
            if(mask<=0)return NO_FLANK;
            double patch=stone.fbm(x/38.0+3.8,z/38.0-6.4,3,2,.45),pockets=stone.sample(x/13.0-14.3,z/13.0+9.2);
            double altitude=smooth((h-255)/145),probability=0,eligible=0;
            for(var w:world.provinces.weightedInfluencesAt(x,z)) {
                double margin;
                switch(w.province().terrain().style()) {
                    case GRANITE_MOUNTAINS -> margin=local*.68+world.terrain.domeAt(x,z)*.42+altitude*.85
                        +Math.max(0,stone.sample(x/160.0+8.3,z/160.0-5.7)-.22)*.65-(.52+patch*.58+pockets*.32);
                    case CASCADE_MOUNTAINS -> margin=smooth((h-315)/100)+local*.45-(.52+patch*.55+pockets*.30);
                    case NORTHERN_DIVIDE -> margin=smooth((h-285)/115)+local*.32-(.35+patch*.55+pockets*.30);
                    case NORTHERN_FOREST -> margin=local*.68-.48+patch*.30;
                    case TROPICAL_ARCHIPELAGO -> {
                        var g=world.terrain.tropical().geographyAt(x,z);
                        if(g.crater()>.01||g.volcanic()>.3&&h>g.peak()*.72)continue;
                        margin=local*.70-.52+patch*.25;
                        if(g.volcanic()>.3)margin+=(h/g.peak()-.5)*.75;
                    }
                    default -> {continue;}
                }
                double p=smooth((margin+.24)/.48);
                // Rock reaches certainty at the shared upper cutoff, which remains
                // irregular in world space and is enforced again after blending.
                double upper=world.vegetation.alpineEcology().upperLimitAt(x,z);
                if(Double.isFinite(upper))p=1-(1-p)*smooth((upper-h)/32);
                probability+=w.weight()*p;eligible+=w.weight();
            }
            return eligible>0?new MountainFlank(mask*eligible,probability/eligible):NO_FLANK;
        });
    }
    private Column blendMountainFlankAt(int x,int z,Column column) {
        if(column.water().wet()||column.talus())return column;
        // Sand, scree, forest litter and small detail rocks retain their own rules.
        boolean grass=column.top().is(Blocks.GRASS_BLOCK)||column.top().is(Blocks.MOSS_BLOCK);
        if(!grass&&column.soilDepth()>0)return column;
        var flank=mountainFlankAt(x,z);if(flank.mask()<=0)return column;
        double baseline=column.soilDepth()==0?1:0;
        double probability=baseline+(flank.rockProbability()-baseline)*flank.mask();
        // Coherent handful-of-block speckles interleave both sides of the broad
        // transition; no biome cells, chunk-local random state or altitude rings.
        double speckle=Math.clamp(.5+stone.sample(x/3.7+31.8,z/3.7-24.6)*1.65,0,1);
        boolean exposed=speckle<probability;
        return new Column(column.water(),column.vegetation(),exposed?rockAt(x,column.water().bedY(),z):Blocks.GRASS_BLOCK.defaultBlockState(),
            exposed?0:column.slope()>.4?1:2,column.slope(),column.snow(),false);
    }

    // ---- Environment 15: alpine cover ---------------------------------------------------
    /** Height above the local treeline, ridge convexity and shade of one column; NaN outside mountains. */
    private record AlpineForm(double aboveTreeline,double convexity,double shade,double slope) {}
    private static final AlpineForm NO_ALPINE=new AlpineForm(Double.NaN,0,0,0);
    private final BoundedCache<AlpineForm> alpineForms=new BoundedCache<>(4096);
    private AlpineForm alpineFormAt(int x,int z) {
        if(world.environmentRevision<15||world.uniformTerrain)return NO_ALPINE;
        return alpineForms.get(x,z,k->{
            double limit=world.vegetation.alpineEcology().upperLimitAt(x,z);
            if(!Double.isFinite(limit))return NO_ALPINE;
            double h=world.terrain.sampleAt(x,z).preciseElevation(),above=h-limit;
            if(above<-150)return NO_ALPINE;
            // Ridge crests and spurs stand above the ring around them; hollows, couloirs and
            // valley floors sit below it. Two radii so narrow aretes and broad shoulders both read.
            double conv=0;
            for(int radius:new int[]{10,26}) {
                double ring=0;
                for(int a=0;a<8;a++) {
                    double t=a*Math.PI/4+radius*.37;
                    ring+=world.terrain.sampleAt(x+(int)Math.round(Math.cos(t)*radius),z+(int)Math.round(Math.sin(t)*radius)).preciseElevation();
                }
                conv+=(h-ring/8)*(radius==10?1.6:.6);
            }
            // Positive when the slope faces north (higher ground to the south), so it is shaded.
            double shade=Math.clamp((world.terrain.sampleAt(x,z+8).preciseElevation()-world.terrain.sampleAt(x,z-8).preciseElevation())/16,-1,1);
            return new AlpineForm(above,conv,shade,world.terrain.slopeAt(x,z));
        });
    }
    /**
     * Environment 15 snow: lies mostly near the tops and thins going down, until the lowest
     * alpine ground has only rare small patches in hollows, couloirs and shaded spots. Steep faces
     * shed snow low down but hold it near the summits.
     */
    /** Environment 19: no snow on the lowest alpine ground, this many blocks above the treeline (give or take 25). */
    private static final double LOW_ALPINE=35;
    public boolean alpineSnowAt(int x,int z) {
        var form=alpineFormAt(x,z);
        // Environment 19: Owen preferred the environment 15 to 17 snow, which gathers in hollows,
        // couloirs and shade on the mountainsides, so it comes back, kept off the lowest alpine ground.
        boolean crevasse=world.environmentRevision>=com.owenbard.backcountry_wilds.core.WorldgenRevisions.DEEP_SNOW;
        if(Double.isNaN(form.aboveTreeline())||form.aboveTreeline()<0)return false;
        // Environment 18: true-scale summits stand only about 120 blocks above the treeline, so the
        // snow ramp spans that height (it spanned 300 blocks, which left the true-scale peaks bare).
        double high=world.environmentRevision>=com.owenbard.backcountry_wilds.core.WorldgenRevisions.SUMMIT_SNOW&&!crevasse
            ?smooth((form.aboveTreeline()+20)/95)
            :smooth((form.aboveTreeline()-20)/300);
        double shelter=smooth((-form.convexity()-.5)/5);
        double steep=smooth((form.slope()-1.0)/.9)*(1-high*.85);
        double field=stone.fbm(x/96.0-12.4,z/96.0+7.9,2,2,.45)*.62+stone.sample(x/17.0+4.6,z/17.0-9.3)*.3
            +(hash01(x,z,0x534e4f5753L)-.5)*.2;
        double score=high*1.05+shelter*.42*(1-high*.6)+form.shade()*.16+field-steep*.8;
        // The old 300-block ramp was sized for peaks twice as tall; over true-scale summits the same
        // hollow-and-shade pattern fills in over about 200 blocks instead.
        if(crevasse)score+=(smooth((form.aboveTreeline()-10)/200)-high)*1.05;
        if(crevasse&&form.aboveTreeline()<LOW_ALPINE+field*25)return false;
        return score>.62;
    }
    /**
     * Environment 15 grass: ridge crests and the sides of ridges go bare toward the treeline, while
     * hollows and the floors of high valleys keep their meadows and sparse trees.
     */
    private Column alpineCover(int x,int z,Column c) {
        if(world.environmentRevision<15||c.water().wet())return c;
        var form=alpineFormAt(x,z);
        if(Double.isNaN(form.aboveTreeline()))return c;
        boolean snow=alpineSnowAt(x,z);
        var top=c.top();
        boolean vegetated=top.is(Blocks.GRASS_BLOCK)||top.is(Blocks.MOSS_BLOCK)||top.is(Blocks.PODZOL)||top.is(Blocks.COARSE_DIRT)||top.is(Blocks.ROOTED_DIRT);
        if(vegetated) {
            double near=smooth((form.aboveTreeline()+160)/110);
            double ridge=smooth((form.convexity()-.3)/3.5);
            double side=smooth((form.slope()-.38)/.4);
            double valley=smooth((-form.convexity()+.4)/4)*smooth((.55-form.slope())/.3);
            double exposure=Math.max(ridge,side*.92)*(1-valley)*near;
            if(form.aboveTreeline()>0)exposure=Math.max(exposure,(1-valley*.85)*smooth(form.aboveTreeline()/40));
            double speckle=Math.clamp(.5+stone.sample(x/4.3+19.1,z/4.3-27.6)*1.2+(hash01(x,z,0x52494447L)-.5)*.3,0,1);
            if(speckle<exposure*.985) {
                boolean scree=form.slope()<.95&&stone.sample(x/11.0-3.3,z/11.0+15.2)<-.28;
                return new Column(c.water(),c.vegetation(),scree?Blocks.GRAVEL.defaultBlockState():rockAt(x,c.water().bedY(),z),
                    scree?1:0,c.slope(),snow,scree);
            }
        }
        return snow==c.snow()?c:new Column(c.water(),c.vegetation(),c.top(),c.soilDepth(),c.slope(),snow,c.talus());
    }
    /**
     * Environment 15: how many snow layers (1 to 7) a snowy column carries, so a thin blanket
     * fills the lower edge of each one-block step and the slope reads as a smooth surface.
     */
    public int snowLayersAt(int x,int z) {
        if(world.environmentRevision<15)return 1;
        int own=sampleAt(x,z).water().bedY();
        double sum=0;int n=0;
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++) {
            if(dx==0&&dz==0)continue;
            int other=world.hydrology.columnAt(x+dx,z+dz).bedY();
            // Only the neighbouring step up counts; a cliff edge above or a drop below does not fill.
            double rise=Math.clamp(other-own,0,1);
            double weight=dx==0||dz==0?1:.7;
            sum+=rise*weight;n++;
        }
        double fill=sum/4.8;
        double precise=world.terrain.sampleAt(x,z).preciseElevation()-own;
        double target=Math.max(fill,Math.clamp(precise,0,1));
        return Math.clamp(1+(int)Math.round(target*6),1,7);
    }

    // ---- Environment 9: multi-block slope gradients --------------------------------------
    private enum RockFamily {GRAY,DARK,VOLCANIC,OTHER}
    private static RockFamily family(BlockState rock){
        if(rock.is(Blocks.STONE)||rock.is(Blocks.ANDESITE)||rock.is(Blocks.TUFF)||rock.is(Blocks.COBBLESTONE)
            ||rock.is(Blocks.DIORITE)||rock.is(Blocks.GRANITE)||rock.is(Blocks.CALCITE))return RockFamily.GRAY;
        if(rock.is(Blocks.DEEPSLATE)||rock.is(Blocks.COBBLED_DEEPSLATE)||rock.is(Blocks.MOSSY_COBBLESTONE))return RockFamily.DARK;
        if(rock.is(Blocks.BASALT)||rock.is(Blocks.BLACKSTONE)||rock.is(Blocks.SMOOTH_BASALT))return RockFamily.VOLCANIC;
        return RockFamily.OTHER;
    }
    private static boolean soilTop(BlockState top){
        return top.is(Blocks.GRASS_BLOCK)||top.is(Blocks.PODZOL)||top.is(Blocks.COARSE_DIRT)||top.is(Blocks.MOSS_BLOCK);
    }
    private static double hash01(int x,int z,long salt){
        return (com.owenbard.backcountry_wilds.core.noise.Hash64.mix(salt^x*0x9E3779B97F4A7C15L^z*0xC2B2AE3D27D4EB4FL)>>>11)*0x1.0p-53;
    }
    /**
     * Soil gives way to rock through a ladder of materials instead of a two-block speckle:
     * grass, coarse dirt, gravel (rooted dirt under forest), cobble or moss-cobble, then the host
     * rock with sparse accents. Gully floors on rock carry gravel scree chutes. Clumped noise mixed
     * with per-column dither makes the ladder read as a gradient at walking distance.
     */
    private Column enrichSlopeGradient(int x,int z,Column c){
        if(world.uniformTerrain||c.water().wet()||c.snow())return c;
        int y=c.water().bedY();BlockState top=c.top();
        // Terrain 29: salt crust, dusty salt and packed mud keep their own pattern.
        if(world.terrainRevision>=com.owenbard.backcountry_wilds.core.WorldgenRevisions.LAKE_PLACES
            &&(top.is(Blocks.CALCITE)||top.is(Blocks.PACKED_MUD)||top.is(Blocks.DYED_TERRACOTTA.white()))
            &&world.terrain.redCanyon().saltAt(x,z).present())return c;
        BlockState rock=rockAt(x,y,z);var family=family(rock);
        if(family==RockFamily.OTHER)return c;
        boolean soil=soilTop(top),bare=family(top)==family&&!soil;
        if(!soil&&!bare)return c;
        double slope=c.slope(),gully=world.terrain.gullinessAt(x,z);
        boolean broadPatches=world.environmentRevision>=10;
        boolean calm=world.terrainRevision>=18;
        double scale=calm?26:broadPatches?11.5:5.3;
        double clump=Math.clamp(.5+stone.sample(x/scale+71.2,z/scale-13.4)*1.4,0,1);
        double dither=calm?.06*hash01(x,z,0x4752414449454e54L)+.94*clump:broadPatches?.22*hash01(x,z,0x4752414449454e54L)+.78*clump:
            .5*hash01(x,z,0x4752414449454e54L)+.5*clump;
        boolean moist=c.vegetation().canopyDensity()>.55||family==RockFamily.DARK;
        double canopy=c.vegetation().canopyDensity();
        if(soil){
            // How rocky this soil column "wants" to be: steeper ground thins the soil.
            double exposure=(smooth((slope-.55)/1.0)*.64+gully*.10)*(1-.35*canopy);
            double rank=exposure+(.5-dither)*.36;
            if(rank<.22)return c;
            BlockState block;int depth;
            if(rank<.33){block=family==RockFamily.VOLCANIC?Blocks.TUFF.defaultBlockState():Blocks.COARSE_DIRT.defaultBlockState();depth=1;}
            else if(rank<.44){block=canopy>.45&&dither>.55?Blocks.ROOTED_DIRT.defaultBlockState():Blocks.GRAVEL.defaultBlockState();depth=1;}
            else if(rank<.53&&!calm){block=(family==RockFamily.DARK?Blocks.COBBLED_DEEPSLATE:family==RockFamily.VOLCANIC?Blocks.BLACKSTONE
                :moist?Blocks.MOSSY_COBBLESTONE:Blocks.COBBLESTONE).defaultBlockState();depth=0;}
            else {block=rock;depth=0;}
            return new Column(c.water(),c.vegetation(),block,depth,slope,c.snow(),c.talus());
        }
        // Bare rock: scree in gully floors, debris pockets on gentler rock, sparse lithic accents.
        if(gully>.45&&slope<1.35&&dither<gully*.9)
            return new Column(c.water(),c.vegetation(),Blocks.GRAVEL.defaultBlockState(),1,slope,c.snow(),true);
        if(slope<.75&&dither<(.75-slope)*(calm?.25:.55))
            return new Column(c.water(),c.vegetation(),(dither<(.75-slope)*.22?Blocks.COARSE_DIRT:Blocks.GRAVEL).defaultBlockState(),1,slope,c.snow(),false);
        double accent=calm?Math.clamp(.5+stone.sample(x/7.0-13.3,z/7.0+9.6)*1.3,0,1):hash01(x,z,0x414343454e54L);
        if(clump>(calm?.9:.80)&&accent<.55){
            BlockState block=switch(family){
                case GRAY -> (y>330&&accent<.18?Blocks.CALCITE:accent<.30?Blocks.TUFF:Blocks.ANDESITE).defaultBlockState();
                case DARK -> (accent<.22?Blocks.TUFF:moist&&y<160&&accent<.32?Blocks.MOSSY_COBBLESTONE:Blocks.COBBLED_DEEPSLATE).defaultBlockState();
                case VOLCANIC -> (accent<.25?Blocks.SMOOTH_BASALT:accent<.40?Blocks.TUFF:Blocks.BLACKSTONE).defaultBlockState();
                default -> top;
            };
            return new Column(c.water(),c.vegetation(),block,0,slope,c.snow(),c.talus());
        }
        return c;
    }

    /** Debris requires a steeper source upslope and a receiving slope below it. */
    private boolean geologicalTalusAt(int x,int z,double slope) {
        if(slope<.18||slope>1.4)return false;
        var fields=world.terrain.detailFieldsAt(x,z);var local=world.terrain.topography().metricsAt(x,z);
        double length=Math.max(.001,Math.hypot(local.gradientX(),local.gradientZ()));
        int ux=x+(int)Math.round(local.gradientX()/length*48),uz=z+(int)Math.round(local.gradientZ()/length*48);
        var above=world.terrain.topography().metricsAt(ux,uz);
        double source=smooth((above.slope()-local.slope()-.08)/.45);
        return source*fields.profile().talusStrength()*smooth((local.curvature()+.001)/.007)>.3;
    }

    /** Layout 11: dry ground in snowy country is under snow (thin layers that smooth the steps), except steep faces. */
    private Column snowyCountry(int x,int z,Column c) {
        if(c.snow()||c.water().wet()||world.layoutRevision<11||!world.provinces.snowyAt(x,z))return c;
        // Snow slides off cliffs and steep rock faces, which stay bare and break up the white.
        if(c.slope()>1.05+.25*stone.sample(x/23.0+3.3,z/23.0-6.1))return c;
        return new Column(c.water(),c.vegetation(),c.top(),c.soilDepth(),c.slope(),true,c.talus());
    }
    /**
     * Terrain 29: temperate and cold seas. Sand floors and long sand beaches in temperate water;
     * gravel and sand with stony shingle in cold water. Steep shores keep their own rock.
     */
    private Column seaShore(int x,int z,Column c) {
        if(world.terrainRevision<com.owenbard.backcountry_wilds.core.WorldgenRevisions.LAKE_PLACES)return c;
        var sea=world.terrain.seaAt(x,z);
        if(!sea.present()||sea.distance()<-200)return c;
        double grain=stone.sample(x/11.0+3.1,z/11.0-7.4)*.5+stone.sample(x/37.0-5.5,z/37.0+2.2)*.4+(hash01(x,z,0x5345414cL)-.5)*.25;
        int y=c.water().bedY();
        if(c.water().wet()) {
            if(!sea.sea())return c;
            var bed=sea.cold()?(grain>.15?Blocks.SAND:Blocks.GRAVEL):(grain<-.32?Blocks.GRAVEL:grain>.3&&y<52?Blocks.CLAY:Blocks.SAND);
            return new Column(c.water(),c.vegetation(),bed.defaultBlockState(),3,c.slope(),false,false);
        }
        if(y>67+grain*2||c.slope()>.55+grain*.2)return c;
        double width=(sea.cold()?45:85)*(1+grain*.5);
        if(sea.distance()<-width)return c;
        var top=sea.cold()?(grain>.12?Blocks.GRAVEL:grain<-.3?Blocks.STONE:Blocks.SAND):(grain<-.42?Blocks.GRAVEL:Blocks.SAND);
        return new Column(c.water(),c.vegetation(),top.defaultBlockState(),top==Blocks.STONE?0:3,c.slope(),c.snow(),false);
    }
    public Column sampleAt(int x, int z) {
        return cache.get(x, z, unused -> world.environmentRevision>=15?snowyCountry(x,z,seaShore(x,z,alpineCover(x,z,soilMosaic(x,z,softRedGuard(x,z,sampleRawAt(x,z))))))
            :world.terrainRevision>=19?soilMosaic(x,z,softRedGuard(x,z,sampleRawAt(x,z)))
            :world.terrainRevision>=18?softRedGuard(x,z,sampleRawAt(x,z)):sampleRawAt(x,z));
    }
    private Column sampleRawAt(int x,int z) {
        {
            var shelf=world.terrain.springShelfAt(x,z);
            if(shelf.meadow()>.14||shelf.waterY()>=0) {
                var water=world.hydrology.columnAt(x,z);
                boolean grass=!water.wet();
                var top=grass?Blocks.GRASS_BLOCK.defaultBlockState():rockAt(x,water.bedY(),z);
                return new Column(water,world.vegetation.sampleAt(x,z),top,grass?2:0,world.terrain.slopeAt(x,z),false,false);
            }
            return world.environmentRevision>=9?enrichSlopeGradient(x,z,sampleColumnAt(x,z)):sampleColumnAt(x,z);
        }
    }
    /**
     * Terrain 18: green grass inside Red Canyon Country only where sheltered upland woodland can
     * hold it. Elsewhere grass from springs, flanks and soil ladders becomes desert soil, fading in
     * over the province edge.
     */
    /**
     * Terrain 19: forest-floor soil as a mosaic instead of big blotches. The broad patch field
     * still says where litter gathers, but its edges fray into small satellite patches and holes
     * a few blocks across, and grass, podzol, coarse dirt and rooted dirt grade into each other.
     */
    private Column soilMosaic(int x,int z,Column c) {
        if(c.water().wet()||c.snow()||c.soilDepth()==0)return c;
        var top=c.top();
        boolean grass=top.is(Blocks.GRASS_BLOCK),podzol=top.is(Blocks.PODZOL),coarse=top.is(Blocks.COARSE_DIRT);
        if(!grass&&!podzol&&!coarse)return c;
        if(redInfluence(x,z)>.3)return c;
        double fine=stone.sample(x/9.0+41.3,z/9.0-17.6)*.55+stone.sample(x/3.4-8.8,z/3.4+27.1)*.3+(hash01(x,z,0x4d4f534149434bL)-.5)*.3;
        double broad=stone.fbm(x/38.0+3.8,z/38.0-6.4,3,2,.45);
        boolean forest=c.vegetation().groundCover()==GroundCoverType.FOREST_FLOOR;
        BlockState chosen;
        if(forest) {
            // How much litter this stretch of woods holds drifts slowly; the patches themselves
            // are small (2 to 10 blocks) with speckled edges, never one big brown field.
            double density=Math.clamp(.16-broad*.9,0,.55);
            double small=stone.sample(x/6.0+12.7,z/6.0-31.2)*.6+stone.sample(x/2.6-4.1,z/2.6+9.9)*.25+(hash01(x,z,0x4c49545445524cL)-.5)*.2;
            double scuff=stone.sample(x/7.5-22.4,z/7.5+5.3)*.6+(hash01(x,z,0x53435546464cL)-.5)*.4;
            chosen=scuff>.36-density*.3?(fine>.15?Blocks.ROOTED_DIRT:Blocks.COARSE_DIRT).defaultBlockState()
                :small+(density-.32)*1.1>0?Blocks.PODZOL.defaultBlockState():Blocks.GRASS_BLOCK.defaultBlockState();
        } else {
            // Open ground: bare soil in small scuffs, thicker where the broad field is dry, so a
            // hillside reads as grass with worn patches instead of a few big brown circles.
            double density=Math.clamp(-.05-broad*.8,0,.5);
            double small=stone.sample(x/5.5-17.3,z/5.5+8.8)*.6+stone.sample(x/2.4+6.2,z/2.4-3.3)*.25+(hash01(x,z,0x4241524553L)-.5)*.22;
            chosen=(small+(density-.42)*1.1>0?Blocks.COARSE_DIRT:Blocks.GRASS_BLOCK).defaultBlockState();
        }
        if(chosen.is(top.getBlock()))return c;
        return new Column(c.water(),c.vegetation(),chosen,Math.max(1,c.soilDepth()),c.slope(),c.snow(),c.talus());
    }
    private Column softRedGuard(int x,int z,Column c) {
        if(c.water().wet()||!c.top().is(Blocks.GRASS_BLOCK)&&!c.top().is(Blocks.MOSS_BLOCK))return c;
        double red=redInfluence(x,z);if(red<.5)return c;
        var land=world.terrain.redCanyon().sampleAt(x,z);
        if(land.woodland()>.55&&c.vegetation().canopyDensity()>.2)return c;
        double n=Math.clamp(.5+stone.sample(x/23.0+5.1,z/23.0-8.7)*1.2,0,1);
        if(world.terrainRevision>=19)n=Math.clamp(.5+stone.sample(x/23.0+5.1,z/23.0-8.7)*.8+stone.sample(x/6.0-3.3,z/6.0+1.4)*.4+(hash01(x,z,0x47554152L)-.5)*.25,0,1);
        if(n>smooth((red-.5)/.3))return c;
        var top=n<.3||c.slope()>.3?Blocks.COARSE_DIRT:Blocks.RED_SAND;
        return new Column(c.water(),c.vegetation(),top.defaultBlockState(),2,c.slope(),false,c.talus());
    }
    /**
     * Terrain 24: bedrock patches on gentle ground fray into ledges, joints and soil pockets
     * instead of smooth round discs of bare stone; steep exposures keep the plain threshold.
     */
    private double exposureThreshold(int x,int z) {
        if(world.terrainRevision<24)return .50;
        double gentle=smooth((.95-world.terrain.slopeAt(x,z))/.5);
        double fray=stone.sample(x/11.0-23.7,z/11.0+5.2)*.6+stone.sample(x/4.0+8.1,z/4.0-19.9)*.3+(hash01(x,z,0x4652415931L)-.5)*.2;
        return .50+gentle*(.14+.36*fray);
    }
    private Column sampleColumnAt(int x,int z) {
        {
            var column=sampleUncachedAt(x,z);
            if(world.terrainRevision>=4&&!world.uniformTerrain&&!column.water().wet()&&world.terrain.bedrockExposureAt(x,z)>exposureThreshold(x,z))
                column=new Column(column.water(),column.vegetation(),world.terrainRevision>=24&&column.slope()<.65&&redGeology.sandstoneAt(x,z,redInfluence(x,z))?benchRock(x,z,column.water().bedY()):rockAt(x,column.water().bedY(),z),0,column.slope(),column.snow(),false);
            if(world.terrainRevision>=24&&column.soilDepth()==0&&!column.water().wet()&&column.slope()<1.1&&rainforestAt(x,z)) {
                // Terrain 24: rainforest bedrock is wet and mossed over in sheets and cushions, with
                // rock showing between them, never a bare smooth slab under the canopy.
                double cushion=stone.sample(x/8.0+31.7,z/8.0-12.4)*.6+stone.sample(x/3.0-5.5,z/3.0+7.1)*.25+(hash01(x,z,0x43555348L)-.5)*.3;
                if(cushion>-.12+column.slope()*.35)column=new Column(column.water(),column.vegetation(),Blocks.MOSS_BLOCK.defaultBlockState(),1,column.slope(),column.snow(),false);
                else if(cushion<-.42)column=new Column(column.water(),column.vegetation(),Blocks.COBBLED_DEEPSLATE.defaultBlockState(),0,column.slope(),column.snow(),false);
            }
            if(world.terrainRevision>=3&&world.environmentRevision>=4)column=blendMountainFlankAt(x,z,column);
            if(!world.uniformTerrain&&!column.water().wet()
                &&!world.vegetation.alpineEcology().allowsVegetationAt(x,column.water().bedY(),z))
                return new Column(column.water(),column.vegetation(),column.talus()?Blocks.GRAVEL.defaultBlockState():rockAt(x,column.water().bedY(),z),0,column.slope(),column.snow(),column.talus());
            if(world.terrainRevision<2||world.uniformTerrain||column.water().wet()||column.soilDepth()==0)return column;
            var context=world.terrain.advancedContextAt(x,z);double additional=0;
            for(var w:world.provinces.weightedInfluencesAt(x,z))additional+=w.weight()*
                com.owenbard.backcountry_wilds.terrain.fields.EnvironmentalResponse.soilDepthAddition(context,w.province().terrain().advancedProfile(),column.slope());
            return additional>.5?new Column(column.water(),column.vegetation(),column.top(),column.soilDepth()+1,column.slope(),column.snow(),column.talus()):column;
        }
    }
    private Column sampleUncachedAt(int x,int z) {
            var water = world.hydrology.columnAt(x, z);
            var vegetation = world.vegetation.sampleAt(x, z);
            double slope = world.terrain.slopeAt(x, z);
            if(world.uniformTerrain)return new Column(water,vegetation,Blocks.STONE.defaultBlockState(),0,slope,false,false);
            if(world.environmentRevision>=3&&water.type()==com.owenbard.backcountry_wilds.hydrology.engine.WaterFeatureType.ROCKY_STREAM) {
                var bed=streamRocks.sample(x/19.0,z/19.0)>.1?Blocks.GRAVEL.defaultBlockState():rockAt(x,water.bedY(),z);
                return new Column(water,vegetation,bed,0,slope,false,false);
            }
            double meadow=world.provinces.influenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.MEADOW_PLAINS);
            if(meadow>0&&ecotoneThreshold(x,z,stone.sample(x/115.0+5,z/115.0-8),.48)<meadow) {
                boolean bench=world.environmentRevision>=10&&slope>.47&&stone.sample(x/55.0+9.7,z/55.0-4.3)>.24;
                return new Column(water,vegetation,water.wet()?Blocks.GRAVEL.defaultBlockState():
                    bench?rockAt(x,water.bedY(),z):Blocks.GRASS_BLOCK.defaultBlockState(),water.wet()?1:bench?0:3,slope,false,false);
            }
            double patch = stone.fbm(x / 38.0 + 3.8, z / 38.0 - 6.4, 3, 2, .45);
            double pockets = stone.sample(x / 13.0 - 14.3, z / 13.0 + 9.2);
            double temperature = world.climate.sampleAt(x, z).temperature();
            if(uplandAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.HIGH_PLATEAU)) {
                boolean cliff=slope>.78+patch*.22;
                // Terrain 19: an outcrop breaks into ledges and grassy gaps along its run instead
                // of one unbroken band following the contour.
                if(world.terrainRevision>=19)cliff=slope>.74+patch*.2+stone.sample(x/14.0+7.7,z/14.0-2.9)*.32+(hash01(x,z,0x4c45444745L)-.5)*.12;
                BlockState top=water.wet()?Blocks.GRAVEL.defaultBlockState():cliff?rockAt(x,water.bedY(),z):
                    (patch<-.29?Blocks.COARSE_DIRT:vegetation.canopyDensity()>.3&&pockets<-.08?Blocks.PODZOL:Blocks.GRASS_BLOCK).defaultBlockState();
                return new Column(water,vegetation,top,cliff?0:water.wet()?1:3,slope,false,false);
            }
            if(uplandAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.APPALACHIAN_HIGHLANDS)) {
                boolean ledge=slope>1.2&&patch<.05;
                BlockState top=water.wet()?(pockets>.0?Blocks.TUFF:Blocks.GRAVEL).defaultBlockState():ledge?rockAt(x,water.bedY(),z):
                    (vegetation.canopyDensity()>.55&&patch<-.20?Blocks.PODZOL:Blocks.GRASS_BLOCK).defaultBlockState();
                return new Column(water,vegetation,top,ledge?0:water.wet()?1:3,slope,false,false);
            }
            if(tropicalAt(x,z)) {
                var g=world.terrain.tropical().geographyAt(x,z);int h=water.bedY();
                boolean volcano=g.volcanic()>.30||g.crater()>.02;
                BlockState top;int soil;
                if(volcano&&h>g.peak()*.63){top=rockAt(x,h,z);soil=0;}
                else if(g.smallCay()&&world.terrain.tropical().advanced()){
                    boolean grass=world.terrain.tropical().cayGrassAt(x,z)&&slope<.55;
                    top=grass?Blocks.GRASS_BLOCK.defaultBlockState():world.terrain.tropical().rockyCayAt(x,z)?rockAt(x,h,z):Blocks.SAND.defaultBlockState();
                    soil=grass?2:world.terrain.tropical().rockyCayAt(x,z)?0:3;
                }
                else if(g.volcanicCoast()>.4&&h>=52&&h<79){top=(patch>.1?Blocks.BLACKSTONE:Blocks.BASALT).defaultBlockState();soil=0;}
                else if(water.wet()&&water.waterY()==64){
                    boolean reefRubble=world.environmentRevision>=10&&h>=43&&h<=58&&g.reef()>.25&&pockets>.20;
                    top=(slope>.9||reefRubble?Blocks.GRAVEL:Blocks.SAND).defaultBlockState();soil=3;
                }
                else if(h<(world.terrain.tropical().advanced()?world.terrain.tropical().beachLimitAt(x,z):73+stone.sample(x/140.0,z/140.0)*5)&&slope<.55){top=Blocks.SAND.defaultBlockState();soil=3;}
                else if(slope>(world.environmentRevision>=12&&g.volcanic()<.08?1+(world.groveTreeMultiplier(x,z)-1)*.90:
                    world.terrainRevision>=11&&g.volcanic()<.08?1.56+stone.sample(x/137.0+8,z/137.0-11)*.49:1.0)){
                    top=rockAt(x,h,z);soil=0;
                }
                else {top=(patch>.02&&h>75?Blocks.MOSS_BLOCK:Blocks.GRASS_BLOCK).defaultBlockState();soil=slope>.6?1:3;}
                return new Column(water,vegetation,top,soil,slope,false,false);
            }
            if(rainforestAt(x,z)){
                var coast=world.terrain.rainforest().coastAt(x,z);int h=water.bedY();
                boolean shore=(Math.abs(coast.distance())<150||coast.beach()>.3)&&h<76&&slope<.65;
                boolean exposed=slope>1.15||coast.stack()>.3&&slope>.45;
                double moss=world.environmentRevision>=10?stone.sample(x/25.0+3.8,z/25.0-6.4):patch;
                // Terrain 24: moss and ferns hold on all but the steepest rainforest bluffs, so a hillside
                // scarp reads as mossy ledges with rock between, not a smooth grey shield.
                if(world.terrainRevision>=24&&exposed&&!(coast.stack()>.3)&&slope<1.9
                    &&stone.sample(x/9.0-2.6,z/9.0+11.3)*.7+(hash01(x,z,0x4d4f5353L)-.5)*.5>(slope-1.15)*.9-.25)exposed=false;
                BlockState top=water.wet()?(coast.beach()>.35&&h<70&&slope<.65?(patch>-.18?Blocks.SAND:Blocks.GRAVEL).defaultBlockState():slope<.5&&patch>.1?Blocks.GRAVEL.defaultBlockState():rockAt(x,h,z)):
                    shore?(coast.cove()>.55&&patch>-.18?Blocks.SAND:Blocks.GRAVEL).defaultBlockState():
                    exposed?rockAt(x,h,z):(moss>(world.environmentRevision>=10?-.07:-.22)?Blocks.MOSS_BLOCK:
                        moss<(world.environmentRevision>=10?-.22:-.38)?Blocks.PODZOL:Blocks.GRASS_BLOCK).defaultBlockState();
                return new Column(water,vegetation,top,exposed||water.wet()?0:shore?2:3,slope,false,false);
            }
            if(water.type()==com.owenbard.backcountry_wilds.hydrology.engine.WaterFeatureType.OCEAN)
                return new Column(water,vegetation,(slope>.9?Blocks.GRAVEL:Blocks.SAND).defaultBlockState(),3,slope,false,false);
            double cascade=world.vegetation.ecology().influenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.CASCADE_MOUNTAINS);
            if(cascadeAt(x,z)){
                double h=world.terrain.sampleAt(x,z).preciseElevation(),limit=world.vegetation.alpineEcology().upperLimitAt(x,z);
                boolean talus=geologicalTalusAt(x,z,slope);
                boolean exposed=slope>(world.environmentRevision>=7?1.15:.9)||h>limit-20&&patch<.12||h>=limit;
                BlockState top=water.wet()?(patch>.12?Blocks.GRAVEL.defaultBlockState():rockAt(x,water.bedY(),z)):
                    talus?Blocks.GRAVEL.defaultBlockState():exposed?rockAt(x,water.bedY(),z):
                    (patch>(world.environmentRevision>=7?-.15:.05)&&h<limit-(world.environmentRevision>=7?30:45)?Blocks.MOSS_BLOCK:patch<-.22&&vegetation.canopyDensity()>.5?Blocks.PODZOL:Blocks.GRASS_BLOCK).defaultBlockState();
                double aspect=(world.terrain.sampleAt(x,z-8).preciseElevation()-world.terrain.sampleAt(x,z+8).preciseElevation())/16;
                boolean snow=!water.wet()&&snowDepthAt(x,z)>0;
                return new Column(water,vegetation,top,water.wet()||talus?1:exposed?0:slope>.55?1:3,slope,snow,talus);
            }
            if(divideAt(x,z)) {
                double h=world.terrain.sampleAt(x,z).preciseElevation();var land=world.terrain.divide().sampleAt(x,z);
                double aspect=(world.terrain.sampleAt(x,z-4).preciseElevation()-world.terrain.sampleAt(x,z+4).preciseElevation())/8;
                double alpine=smooth((h-285)/115);
                boolean talus=slope>.45&&slope<1.35&&patch<-.13&&h>200;
                if(world.terrainRevision>=1)talus=geologicalTalusAt(x,z,slope);
                boolean pocket=h<440&&slope<.35&&patch<-.13&&pockets>.02;
                boolean exposed=h>=440||slope>.65||alpine>.35+patch*.55+pockets*.30;
                if(world.terrainRevision>=20) {
                    // Terrain 20: grass and forest soil hold on steep slopes up to a ragged
                    // treeline; rock shows as ledges and bands where the slope steepens past
                    // about 45 degrees or the ground breaks, not as one bare stone mass.
                    double ledge=stone.sample(x/17.0-3.3,z/17.0+8.1)*.6+stone.sample(x/6.0+2.2,z/6.0-5.5)*.25+(hash01(x,z,0x4c45444745L)-.5)*.2;
                    alpine=smooth((h-380)/140);
                    // Below the alpine band grass holds on steeper ground, so mid-slopes stay green.
                    double limit=1.05+.3*(1-alpine)+patch*.25+ledge*.35;
                    exposed=h>=530+patch*40||slope>limit||alpine>.45+patch*.5+pockets*.25;
                }
                BlockState top;int soil;
                if(water.wet()){top=(patch>.3?Blocks.CLAY:Blocks.GRAVEL).defaultBlockState();soil=1;}
                else if(talus){top=Blocks.GRAVEL.defaultBlockState();soil=1;}
                else if(exposed&&!pocket){top=rockAt(x,water.bedY(),z);soil=0;}
                else {soil=slope>.35?1:2;top=(vegetation.canopyDensity()>.35&&patch<-.09?Blocks.PODZOL:
                    patch<-.25?Blocks.COARSE_DIRT:Blocks.GRASS_BLOCK).defaultBlockState();}
                double snowHeight=h+Math.clamp(aspect*40,-32,32)+land.basin()*18
                    +stone.sample(x/430.0+5.3,z/430.0-9.1)*45;
                double snowPocket=stone.fbm(x/340.0+16.7,z/420.0-8.2,2,2,.4)+aspect*.10+land.basin()*.12;
                // Terrain 20: true-scale ranges stand taller, so the snow line rises to keep a
                // snowy top over green and rocky mid-slopes.
                double snowLine=world.terrainRevision>=20?480:365;
                boolean snow=!water.wet()&&slope<.85&&snowHeight>snowLine+patch*24&&snowPocket>-.025+slope*.10;
                if(world.terrainRevision>=19&&!water.wet()&&snowHeight>snowLine+patch*24) {
                    // Terrain 19: higher up, snow clings to steeper rock and covers more of it, so
                    // tall summits wear snow on their faces instead of on their few flat ledges.
                    // The edge of each field is frayed into small patches.
                    double high=smooth((snowHeight-snowLine-15)/380);
                    double fray=stone.sample(x/11.0-6.6,z/11.0+3.9)*.12+(hash01(x,z,0x534e4f57L)-.5)*.14;
                    snow=slope<.85+high*1.35+fray*2&&snowPocket>-.025+slope*.10-high*.55+fray;
                }
                return new Column(water,vegetation,top,soil,slope,snow,talus);
            }
            if(northernAt(x,z)) {
                var land=world.terrain.northern().sampleAt(x,z);BlockState top;int soil;
                boolean talus=!land.paleCoast()&&slope>.65&&patch<-.18;
                if(world.terrainRevision>=1)talus=geologicalTalusAt(x,z,slope);
                if(water.wet()) {top=(patch>.25?Blocks.CLAY:patch<-.24?Blocks.SAND:Blocks.GRAVEL).defaultBlockState();soil=1;}
                else if(land.rockIsland()>.05) {top=rockAt(x,water.bedY(),z);soil=0;talus=false;}
                else if(slope>.8||land.paleCoast()&&slope>.45||patch>.34&&slope>.18) {top=talus?Blocks.GRAVEL.defaultBlockState():rockAt(x,water.bedY(),z);soil=talus?1:0;}
                else if(land.shore()>.6&&land.shoreLevel()>=0&&Math.abs(water.bedY()-land.shoreLevel())<=5&&patch>-.08) {top=(patch>.36?Blocks.SAND:Blocks.GRAVEL).defaultBlockState();soil=1;}
                else {soil=slope>.45?1:3;top=(water.bankMoisture()>.24&&patch>.23?Blocks.MOSS_BLOCK:
                    patch<-.23?Blocks.COARSE_DIRT:vegetation.canopyDensity()>.45&&patch<-.045?Blocks.PODZOL:Blocks.GRASS_BLOCK).defaultBlockState();}
                return new Column(water,vegetation,top,soil,slope,false,talus);
            }
            double red=redInfluence(x,z);
            if(red>0&&red<1) {
                // Intermediate soil patches fade into the exact interior rules at both ends.
                // Their mask is independent of bedrock, vegetation and province placement.
                double endpoint=stone.sample(x/83.0+21.6,z/83.0-17.9);
                endpoint=Math.clamp((endpoint+.5),0,1);
                if(endpoint>=4*red*(1-red)) {
                    if(red<.5)return graniteColumn(x,z,water,vegetation,slope,patch,pockets,temperature);
                    return redColumn(x,z,water,vegetation,slope,patch,pockets,temperature);
                }
                // Soil has its own overlapping mask; it never switches with bedrock geology.
                double altitude=Math.clamp((world.terrain.sampleAt(x,z).preciseElevation()-255)/145,0,1);
                altitude=altitude*altitude*(3-2*altitude);
                double graniteExposure=slope*.68+world.terrain.domeAt(x,z)*.42+altitude*.85
                    +Math.max(0,stone.sample(x/160.0+8.3,z/160.0-5.7)-.22)*.65;
                double redExposure=slope*.95+Math.max(0,patch-.20)*1.2;
                // Terrain 19: outcrops in the edge country are small and ragged, not big smooth discs.
                double grain=world.terrainRevision>=19?stone.sample(x/8.0-14.1,z/8.0+5.5)*.5+(hash01(x,z,0x4f555443L)-.5)*.3:0;
                if(world.terrainRevision>=19)redExposure=slope*.95+Math.max(0,patch*.55+grain-.12)*1.1;
                double exposure=graniteExposure*(1-red)+redExposure*red;
                boolean talus=slope>.48&&slope<1.4&&patch<-.16;
                if(world.terrainRevision>=1)talus=geologicalTalusAt(x,z,slope);
                BlockState top;int soil;
                if(water.wet()){top=(patch>.15?Blocks.CLAY:Blocks.GRAVEL).defaultBlockState();soil=1;}
                else if(slope>1.25||exposure>.52+patch*.58+pockets*.32+grain*.4){top=talus?Blocks.GRAVEL.defaultBlockState():rockAt(x,water.bedY(),z);soil=talus?1:0;}
                else {
                    soil=slope>.4?1:3;
                    double n=stone.fbm(x/52.0-8.4,z/52.0+13.7,2,2,.4)*.72+stone.sample(x/16.0+7.4,z/16.0-3.9)*.28;
                    // Terrain 19: the dry soil comes in small interlocking patches, not big fields.
                    if(world.terrainRevision>=19)n=stone.fbm(x/52.0-8.4,z/52.0+13.7,2,2,.4)*.42+stone.sample(x/16.0+7.4,z/16.0-3.9)*.28
                        +stone.sample(x/5.5-2.2,z/5.5+6.1)*.2+(hash01(x,z,0x44525953L)-.5)*.22;
                    double roll=Math.clamp((n+.46)/.92,0,1);roll=roll*roll*(3-2*roll);
                    double dryness=red*(1-water.bankMoisture()*.75);
                    if(roll<dryness) {
                        double sandiness=world.terrainRevision>=18?smooth((red-.6)/.4)*.38:red*red*.38;
                        if(world.terrainRevision>=19) {
                            // Coarse dirt, red sand and a little rooted dirt and gravel mixed in small patches.
                            double mix=stone.sample(x/4.5+13.3,z/4.5-9.4)*.7+(hash01(x,z,0x4d4958L)-.5)*.4;
                            top=(mix>.38-red*.35?Blocks.RED_SAND:mix<-.42?(patch>.2?Blocks.GRAVEL:Blocks.ROOTED_DIRT):Blocks.COARSE_DIRT).defaultBlockState();
                        }
                        else if(world.terrainRevision>=18)top=(pockets<-.05&&roll<sandiness?Blocks.RED_SAND:patch>.28?Blocks.GRAVEL:Blocks.COARSE_DIRT).defaultBlockState();
                        else top=(pockets<-.20&&roll<sandiness?Blocks.RED_SAND:patch>.18&&roll<sandiness?Blocks.SAND:
                            patch>.28?Blocks.GRAVEL:Blocks.COARSE_DIRT).defaultBlockState();
                    } else if(water.bankMoisture()>.2&&patch>-.05&&red<.5)top=Blocks.MOSS_BLOCK.defaultBlockState();
                    else if(vegetation.groundCover()==GroundCoverType.FOREST_FLOOR&&patch<-.08)
                        top=(patch<-.25?Blocks.COARSE_DIRT:Blocks.PODZOL).defaultBlockState();
                    else top=Blocks.GRASS_BLOCK.defaultBlockState();
                }
                return new Column(water,vegetation,top,soil,slope,!water.wet()&&temperature<.16&&slope<.65&&patch>-.24&&red<.3,talus);
            }
            if(red>=1)return redColumn(x,z,water,vegetation,slope,patch,pockets,temperature);
            return graniteColumn(x,z,water,vegetation,slope,patch,pockets,temperature);
    }
    private Column redColumn(int x,int z,WaterColumn water,VegetationSample vegetation,double slope,double patch,double pockets,double temperature) {
                var land=world.terrain.redCanyon().sampleAt(x,z);
                BlockState top;int soil;
                boolean talus=slope>.5&&slope<1.5&&patch<-.10;
                if(world.terrainRevision>=1)talus=geologicalTalusAt(x,z,slope);
                double soilPatch=Math.clamp(.5+stone.sample(x/67.0-8.4,z/67.0+13.7)*1.35,0,1);
                double desert=(1-smooth((land.plateau()-.2)/.3))*(1-smooth((land.canyon()-.2)/.25))
                    *(1-smooth((Math.max(land.mesa(),land.butte())-.1)/.3))*(1-smooth((land.hoodoo()-.1)/.3));
                double palePatch=Math.clamp(.5+stone.sample(x/110.0+17.6,z/110.0-21.8)*1.35,0,1);
                var sand=palePatch<.13+desert*.81?Blocks.SAND:Blocks.RED_SAND;
                if(world.terrainRevision>=18)return softRedColumn(x,z,land,water,vegetation,slope,patch,talus,desert,palePatch,soilPatch);
                if(water.wet()){top=(patch>.38?Blocks.CLAY:Blocks.GRAVEL).defaultBlockState();soil=1;}
                else if(world.environmentRevision>=1&&water.type()==com.owenbard.backcountry_wilds.hydrology.engine.WaterFeatureType.DRY_WASH) {
                    top=Blocks.GRAVEL.defaultBlockState();soil=1;
                }
                else if(slope>.70||slope>.4&&(land.hoodoo()>.35||land.badlands()>.6)) {
                    top=talus?Blocks.GRAVEL.defaultBlockState():redGeology.rockAt(x,water.bedY(),z);soil=talus?1:0;
                } else if(water.bankMoisture()>.15) {
                    top=(soilPatch<water.bankMoisture()*.40?Blocks.GRASS_BLOCK:soilPatch<.88?Blocks.GRAVEL:sand).defaultBlockState();soil=2;
                } else {
                    double shelter=land.woodland()*.06;
                    if(soilPatch<.01+shelter*.5&&vegetation.canopyDensity()>.05)top=Blocks.GRASS_BLOCK.defaultBlockState();
                    else if(soilPatch<.025+shelter)top=Blocks.COARSE_DIRT.defaultBlockState();
                    // Broad soil noise marks suitable patches; a smaller independent
                    // mask keeps ordinary gravel scarce without speckling every block.
                    else if(soilPatch>.98&&stone.sample(x/19.0+31.4,z/19.0-27.8)<-.18)top=Blocks.GRAVEL.defaultBlockState();
                    else if(world.environmentRevision>=1&&desert<.65&&soilPatch>.18&&soilPatch<.87) {
                        top=rockAt(x,water.bedY(),z);soil=0;
                        return new Column(water,vegetation,top,soil,slope,false,false);
                    }
                    else top=sand.defaultBlockState();
                    soil=2;
                }
                return new Column(water,vegetation,top,soil,slope,false,talus);
    }
    /**
     * Terrain 18: walls and steep steps are always rock, sand lies only on gentle ground, and
     * green grass grows only in sheltered upland woodland. Yellow sand is kept to open desert.
     */
    /**
     * Terrain 24: rock on low ground, bumps and gentle benches shows one bed per step of the land.
     * Colouring it by each column's own height drew a bullseye of bed colours round every low
     * swell; the bed here follows the land's mean level in eight-block steps, so beds still band
     * real walls and ledges (which use the column height) but a floor reads as one rock.
     */
    /**
     * Terrain 24: where sand lies over slickrock, from its own field. Taking sand, rock and grit
     * from bands of one field nested them into rings (grit inside sand inside rock) round every
     * low and high of that field, a bullseye pattern across the canyon floors.
     */
    private double sheets(int x,int z){return Math.clamp(.5+stone.sample(x/83.0+21.4,z/83.0-30.1)*1.2,0,1);}
    private BlockState benchRock(int x,int z,int y) {
        double mean=(world.terrain.elevationAt(x-12,z)+world.terrain.elevationAt(x+12,z)+world.terrain.elevationAt(x,z-12)+world.terrain.elevationAt(x,z+12)+2.0*y)/6;
        double offset=stone.sample(x/160.0+4.4,z/160.0-7.7)*4;
        int level=(int)(Math.floor((mean+offset)/8)*8+4-offset);
        return redGeology.rockAt(x,Math.abs(level-y)<=8?level:y,z);
    }
    private Column softRedColumn(int x,int z,com.owenbard.backcountry_wilds.terrain.engine.RedCanyonTerrain.Sample land,WaterColumn water,VegetationSample vegetation,
                                 double slope,double patch,boolean talus,double desert,double palePatch,double soilPatch) {
        var base=softRedColumnBase(x,z,land,water,vegetation,slope,patch,talus,desert,palePatch,soilPatch);
        if(world.terrainRevision>=com.owenbard.backcountry_wilds.core.WorldgenRevisions.LAKE_PLACES) {
            var salt=world.terrain.redCanyon().saltAt(x,z);
            if(salt.present()&&!water.wet())return saltColumn(x,z,salt,base,slope);
        }
        return world.environmentRevision>=com.owenbard.backcountry_wilds.core.WorldgenRevisions.SUMMIT_SNOW?redCountryPalette(x,z,base):base;
    }
    /**
     * Environment 18: Red Canyon ground is not bright red everywhere. A broad field, a few thousand
     * blocks across, turns the loose ground of some stretches into sagebrush steppe (dry grass,
     * dirt and grit), others into buff sand and pale sandstone, and keeps the rest red. Cliffs,
     * benches, washes and streams keep their own rock and colours.
     */
    /**
     * Terrain 29: a salt flat. Calcite crust with drifts of white terracotta dust, a margin of
     * packed mud and pale sand where it meets the desert, and peaks of stone, andesite and tuff.
     */
    private Column saltColumn(int x,int z,com.owenbard.backcountry_wilds.terrain.engine.SaltFlats.Sample s,Column base,double slope) {
        double grain=stone.sample(x/7.0+12.3,z/7.0-5.1)*.3+(hash01(x,z,0x53414c54L)-.5)*.2;
        if(s.peak()>.3+grain*.3||slope>.75) {
            boolean scree=slope>.45&&slope<1.2&&grain>.12;
            return new Column(base.water(),base.vegetation(),scree?Blocks.GRAVEL.defaultBlockState():saltRockAt(x,base.water().bedY(),z),scree?1:0,slope,false,scree);
        }
        double dust=stone.fbm(x/46.0-7.7,z/46.0+2.9,2,2,.5)+grain*.5;
        double crust=s.salt()+grain*.35+stone.sample(x/130.0+4.1,z/130.0-8.8)*.12;
        BlockState top;int soil=0;
        if(crust>.55)top=(dust>.3?Blocks.DYED_TERRACOTTA.white():Blocks.CALCITE).defaultBlockState();
        else if(s.weight()>.3+grain*.4) {
            if(crust>.3+dust*.1)top=(dust>.1?Blocks.PACKED_MUD:Blocks.DYED_TERRACOTTA.white()).defaultBlockState();
            else {top=(dust>.25?Blocks.PACKED_MUD:Blocks.SAND).defaultBlockState();soil=top.is(Blocks.SAND)?2:0;}
        } else return base;
        return new Column(base.water(),base.vegetation(),top,soil,slope,false,false);
    }
    /** Salt-flat peaks: grey stone with bands of andesite and tuff. */
    public BlockState saltRockAt(int x,int y,int z) {
        double b=stone.sample(x/80.0+3.3+y/30.0,z/80.0-1.1)+stone.sample(x/23.0-6.1,z/23.0+y/12.0)*.35;
        return (b>.3?Blocks.ANDESITE:b<-.32?Blocks.TUFF:Blocks.STONE).defaultBlockState();
    }
    private Column redCountryPalette(int x,int z,Column c) {
        var top=c.top();
        boolean loose=top.is(Blocks.RED_SAND)||top.is(Blocks.SAND)||top.is(Blocks.COARSE_DIRT);
        if(!loose||c.water().wet()||c.water().type()==com.owenbard.backcountry_wilds.hydrology.engine.WaterFeatureType.DRY_WASH||c.slope()>.5)return c;
        double zone=stone.fbm(x/2600.0+71.3,z/2600.0-44.8,3,2,.5)*1.1+stone.sample(x/380.0-8.2,z/380.0+5.1)*.18;
        double grain=stone.sample(x/6.5+31.1,z/6.5-2.7)*.35+stone.sample(x/19.0-4.4,z/19.0+9.9)*.3+(hash01(x,z,0x50414c4554L)-.5)*.3;
        BlockState next;
        if(zone+grain*.7<-.2) {
            // Sagebrush steppe: dry grass among bare dirt and grit, steeper ground barer.
            double cover=grain-c.slope()*.9;
            next=(cover>.05?Blocks.GRASS_BLOCK:cover>-.22?Blocks.COARSE_DIRT:cover>-.38?Blocks.DIRT:Blocks.RED_SAND).defaultBlockState();
        } else if(zone+grain*.7<.1) {
            // Buff country: pale sand, tan terracotta crusts and a little grit.
            next=(grain>.25?Blocks.COARSE_DIRT:grain>-.12?Blocks.TERRACOTTA:grain>-.3?Blocks.RED_SAND:Blocks.SAND).defaultBlockState();
        } else return c;
        int soil=next.is(Blocks.TERRACOTTA)?0:next.is(Blocks.SAND)||next.is(Blocks.RED_SAND)?(c.slope()<.25?3:1):2;
        return new Column(c.water(),c.vegetation(),next,soil,c.slope(),c.snow(),c.talus());
    }
    private Column softRedColumnBase(int x,int z,com.owenbard.backcountry_wilds.terrain.engine.RedCanyonTerrain.Sample land,WaterColumn water,VegetationSample vegetation,
                                 double slope,double patch,boolean talus,double desert,double palePatch,double soilPatch) {
        double dither=stone.sample(x/3.1+17.2,z/3.1-4.9)*.08;
        // Terrain 19: sand sheets and slickrock interfinger in small lobes instead of smooth outlines.
        if(world.terrainRevision>=19)dither=stone.sample(x/3.1+17.2,z/3.1-4.9)*.06+stone.sample(x/9.0-6.3,z/9.0+2.8)*.12+(hash01(x,z,0x534c49434bL)-.5)*.08;
        var sand=palePatch+dither<(desert-.55)*.9?Blocks.SAND:Blocks.RED_SAND;
        BlockState top;int soil;
        // Grey gravel stands out on red rock, so it stays a sparse streak in wash and stream beds.
        if(water.wet()){top=(patch>.42?Blocks.GRAVEL:patch>.25?Blocks.CLAY:Blocks.RED_SAND).defaultBlockState();soil=1;}
        else if(water.type()==com.owenbard.backcountry_wilds.hydrology.engine.WaterFeatureType.DRY_WASH){top=(patch>.45?Blocks.GRAVEL:Blocks.RED_SAND).defaultBlockState();soil=1;}
        else if(slope>.45||slope>.3&&(land.hoodoo()>.3||land.badlands()>.5||land.canyon()>.3)) {
            // Scree below red walls is broken red rock, not grey gravel.
            top=talus&&slope<.9?Blocks.RED_SAND.defaultBlockState()
                :world.terrainRevision>=24&&slope<.65?benchRock(x,z,water.bedY()):redGeology.rockAt(x,water.bedY(),z);soil=talus&&slope<.9?1:0;
        } else if(land.woodland()>.55&&vegetation.canopyDensity()>.2&&slope<.35&&soilPatch+dither<land.woodland()*.8-.2) {
            top=(soilPatch+dither<land.woodland()*.8-.32?Blocks.GRASS_BLOCK:Blocks.COARSE_DIRT).defaultBlockState();soil=2;
        } else if(water.bankMoisture()>.15) {
            top=(soilPatch+dither<water.bankMoisture()*.5?Blocks.COARSE_DIRT:sand).defaultBlockState();soil=2;
        } else if(desert<.65&&soilPatch>.22&&(world.terrainRevision>=24?sheets(x,z)+dither<.42:soilPatch<.80)) {
            // Bare slickrock between sand sheets.
            var rock=redGeology.rockAt(x,water.bedY(),z);
            if(world.terrainRevision>=24&&slope<.3)rock=benchRock(x,z,water.bedY());
            if(world.terrainRevision>=19&&slope<.3) {
                // Terrain 19: flat slickrock carries small drifts of red sand and coarse grit, more
                // on pale beds, so a level rock bench is not one smooth colour disc.
                boolean pale=rock.is(Blocks.SMOOTH_SANDSTONE)||rock.is(Blocks.DYED_TERRACOTTA.white());
                double drift=stone.sample(x/7.0+3.1,z/7.0-12.2)*.6+stone.sample(x/2.8-9.4,z/2.8+1.1)*.25+(hash01(x,z,0x445249465454L)-.5)*.3;
                if(drift>(pale?.02:.3)+slope)return new Column(water,vegetation,(drift>.55?Blocks.COARSE_DIRT:Blocks.RED_SAND).defaultBlockState(),1,slope,false,false);
            }
            return new Column(water,vegetation,rock,0,slope,false,false);
        } else if(world.terrainRevision>=24?stone.sample(x/29.0+9.9,z/29.0-3.3)+dither+stone.sample(x/6.0+1.9,z/6.0-4.2)*.07>.42
            :soilPatch+dither+(world.terrainRevision>=19?stone.sample(x/6.0+1.9,z/6.0-4.2)*.07:0)<.06)top=Blocks.COARSE_DIRT.defaultBlockState();
        else if(world.terrainRevision>=19) {
            // Terrain 19: a sand sheet is mottled: grit patches, and the other sand colour mixed
            // in near pale pockets, instead of one flat colour.
            double tex=stone.sample(x/5.0-7.9,z/5.0+15.2)*.6+stone.sample(x/2.2+3.4,z/2.2-8.8)*.2+(hash01(x,z,0x534845455454L)-.5)*.3;
            boolean yellow=sand==Blocks.SAND;
            double nearPale=Math.abs(palePatch+dither-(desert-.55)*.9);
            top=(tex>.44?Blocks.COARSE_DIRT:tex<-.3&&nearPale<.12?(yellow?Blocks.RED_SAND:Blocks.SAND):sand).defaultBlockState();
        }
        else top=sand.defaultBlockState();
        if(soil(top))soil=slope<.25?3:1;else soil=0;
        if(top.is(Blocks.GRASS_BLOCK)||top.is(Blocks.COARSE_DIRT))soil=2;
        return new Column(water,vegetation,top,soil,slope,false,talus);
    }
    private static boolean soil(BlockState top){return top.is(Blocks.SAND)||top.is(Blocks.RED_SAND)||top.is(Blocks.GRAVEL)||top.is(Blocks.CLAY);}
    public BlockState fillerAt(Column column) {
        if(column.top().is(Blocks.RED_SAND))return Blocks.RED_SAND.defaultBlockState();
        if(column.top().is(Blocks.SAND))return Blocks.SAND.defaultBlockState();
        if(column.top().is(Blocks.GRAVEL))return Blocks.GRAVEL.defaultBlockState();
        return Blocks.DIRT.defaultBlockState();
    }
    private Column graniteColumn(int x,int z,WaterColumn water,VegetationSample vegetation,double slope,double patch,double pockets,double temperature) {
            double altitude = Math.clamp((world.terrain.sampleAt(x,z).preciseElevation()-255)/145,0,1);
            altitude=altitude*altitude*(3-2*altitude);
            boolean talus = slope > .48 && slope < 1.4 && patch < -.16 && water.bedY() > 190;
            if(world.terrainRevision>=1)talus=geologicalTalusAt(x,z,slope);
            // Rock exposure varies with fractures and sheltered pockets rather than a crisp
            // dome outline or elevation contour. Steep walls remain predominantly granite.
            double exposure = slope * .68 + world.terrain.domeAt(x, z) * .42 + altitude*.85;
            // Broad fracture patches reveal occasional shelves/outcrops below treeline.
            double shelf=stone.sample(x/160.0+8.3,z/160.0-5.7);
            exposure += Math.max(0,shelf-.22)*.65;
            double weathering = .52 + patch * .58 + pockets * .32;
            boolean summit=world.terrain.elevationAt(x,z)>=420;
            boolean exposed = summit || slope > 1.25 || exposure > weathering;
            BlockState top;
            int soil;
            if (water.wet()) { top = (patch > .15 ? Blocks.CLAY : Blocks.GRAVEL).defaultBlockState(); soil = 1; }
            else if (talus && !summit) { top = Blocks.GRAVEL.defaultBlockState(); soil = 1; }
            else if (exposed) { top = rockAt(x, water.bedY(), z); soil = 0; }
            else {
                soil = slope > .4 ? 1 : 3;
                if (water.bankMoisture() > .2 && patch > -.05) top = Blocks.MOSS_BLOCK.defaultBlockState();
                else if (vegetation.groundCover() == GroundCoverType.FOREST_FLOOR && patch < -.08)
                    top = (patch < -.25 ? Blocks.COARSE_DIRT : Blocks.PODZOL).defaultBlockState();
                else top = Blocks.GRASS_BLOCK.defaultBlockState();
            }
            return new Column(water, vegetation, top, soil, slope, !water.wet() && temperature < .16 && slope < .65 && patch > -.24, talus);
    }

}
