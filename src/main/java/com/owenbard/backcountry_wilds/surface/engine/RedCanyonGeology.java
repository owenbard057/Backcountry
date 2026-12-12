package com.owenbard.backcountry_wilds.surface.engine;

import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.core.noise.GradientNoise;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

/** Broad regional vanilla-rock palettes and slowly deformed strata, cached per column. */
public final class RedCanyonGeology {
    private final GradientNoise regional,weather;
    private final com.owenbard.backcountry_wilds.terrain.engine.SandstoneStrata strata;
    private final boolean terracotta,gradedTerracotta,paleBeds,subduedBeds;
    public RedCanyonGeology(long seed){this(seed,false);}
    public RedCanyonGeology(long seed,boolean terracotta){this(seed,terracotta,false);}
    public RedCanyonGeology(long seed,boolean terracotta,boolean gradedTerracotta){this(seed,terracotta,gradedTerracotta,false);}
    public RedCanyonGeology(long seed,boolean terracotta,boolean gradedTerracotta,boolean paleBeds){this(seed,terracotta,gradedTerracotta,paleBeds,false);}
    public RedCanyonGeology(long seed,boolean terracotta,boolean gradedTerracotta,boolean paleBeds,boolean subduedBeds){
        this.terracotta=terracotta;this.gradedTerracotta=gradedTerracotta;this.paleBeds=paleBeds;this.subduedBeds=subduedBeds;
        regional=new GradientNoise(seed^0x47454f4c);weather=new GradientNoise(seed^0x535452415441L);strata=new com.owenbard.backcountry_wilds.terrain.engine.SandstoneStrata(seed);
    }
    private boolean softRamp;
    /** Terrain 18: one ordered colour ramp with warped, irregular beds and dithered edges. */
    public RedCanyonGeology softRamp(boolean on){softRamp=on;return this;}
    public boolean softRamp(){return softRamp;}
    /** Darkest to lightest; a bed only ever meets its neighbours on this list. */
    private static final Block[] RAMP={Blocks.DYED_TERRACOTTA.brown(),Blocks.DYED_TERRACOTTA.red(),Blocks.DYED_TERRACOTTA.orange(),
        Blocks.RED_SANDSTONE,Blocks.TERRACOTTA,Blocks.DYED_TERRACOTTA.white(),Blocks.SMOOTH_SANDSTONE};
    private BlockState rampAt(int x,int y,int z) {
        var s=strata.at(x,z);
        // Beds dip and swell over hundreds of blocks rather than lying perfectly level.
        double warp=weather.sample(x/420.0-2.6,z/420.0+11.3)*7+weather.sample(x/130.0+4.4,z/130.0-6.1)*2.2;
        double level=(y+warp+s.offset())/s.thickness();
        double facies=regional.sample(x/5200.0+7.5,z/5200.0-18.3);
        // Incommensurate cycles give beds of uneven thickness; colour drifts slowly with height.
        double tone=.37+facies*.12
            +Math.sin(level*Math.PI*2/2.9+facies*2)*.13
            +Math.sin(level*Math.PI*2/1.13+1.7)*.06
            +Math.sin(level*Math.PI*2/.47+weather.sample(x/600.0,z/600.0)*3)*.025
            +Math.clamp((y-150)/500.0,0,.12);
        // Pale caps are rare: only the top of a cycle in pale facies reaches cream.
        if(tone>.62)tone=.62+(tone-.62)*(facies>.05?1:.35);
        // Dither so each boundary is a speckled fade a block or two wide, not a ruled line.
        long h=(x*0x9E3779B97F4A7C15L)^(y*0xC2B2AE3D27D4EB4FL)^(z*0x165667B19E3779F9L);
        h^=h>>>31;h*=0xBF58476D1CE4E5B9L;h^=h>>>29;
        tone+=((h>>>11)*0x1.0p-53-.5)*.07;
        int index=(int)Math.floor(Math.clamp(tone,0,.999)*RAMP.length);
        return RAMP[index].defaultBlockState();
    }
    public boolean sandstoneAt(int x,int z,double influence) {
        if(influence<=0)return false;if(influence>=1)return true;
        if(softRamp) {
            // Broad coherent outcrops at the province edge, no speckled patches.
            double n=weather.fbm(x/260.0+8.4,z/260.0-12.6,3,2,.45);
            return Math.clamp((n+.46)/.92,0,1)<influence;
        }
        double n=weather.fbm(x/150.0+8.4,z/150.0-12.6,2,2,.4)*.75
            +weather.sample(x/31.0-5.8,z/31.0+17.3)*.25;
        double patch=Math.clamp((n+.46)/.92,0,1);patch=patch*patch*(3-2*patch);
        return patch<influence;
    }
    public BlockState rockAt(int x,int y,int z) {
        if(softRamp)return rampAt(x,y,z);
        var s=strata.at(x,z);
        if(terracotta&&gradedTerracotta) {
            // A continuous geological tone traverses adjacent warm shades. Regional
            // facies shift that tone gently instead of swapping unrelated palette tables.
            // Resistant shelves keep their geometry without a bright cream stripe at every cap.
            double level=(y+s.offset())/s.thickness();
            double facies=regional.sample(x/5200.0+7.5,z/5200.0-18.3);
            if(paleBeds&&y>=88) {
                // A partly weathered light bed follows the strata instead of
                // assigning a white stripe to each terrain terrace.
                double cycle=level/2.4;
                double seam=Math.abs(cycle-Math.floor(cycle)-.47);
                double width=.055+weather.sample(x/210.0+5.4,z/210.0-8.2)*.06;
                if(seam<width&&facies>-.22) {
                    if(seam<width*.42)return Blocks.DYED_TERRACOTTA.white().defaultBlockState();
                    return (subduedBeds?Blocks.SMOOTH_SANDSTONE:Blocks.DYED_TERRACOTTA.yellow()).defaultBlockState();
                }
            }
            double tone=.45+facies*.16
                +Math.sin(level*Math.PI*2/1.7)*.27;
            Block block=tone<.38?Blocks.TERRACOTTA:tone<.64?Blocks.DYED_TERRACOTTA.orange():Blocks.DYED_TERRACOTTA.red();
            return block.defaultBlockState();
        }
        if(terracotta) {
            double geologicalY=(y+s.offset())/s.thickness();
            double fraction=geologicalY-Math.floor(geologicalY);
            // Resistant sandstone caps agree with the existing erosion layers.
            // No orange sandstone is introduced at an environmental transition.
            if(fraction>.88||fraction>.37&&fraction<.44)return Blocks.SANDSTONE.defaultBlockState();
            int band=Math.floorMod((int)Math.floor(geologicalY/.45),7);
            Block natural=Blocks.TERRACOTTA,orange=Blocks.DYED_TERRACOTTA.orange(),red=Blocks.DYED_TERRACOTTA.red(),
                brown=Blocks.DYED_TERRACOTTA.brown(),white=Blocks.DYED_TERRACOTTA.white(),gray=Blocks.DYED_TERRACOTTA.lightGray();
            Block block=switch(s.palette()) {
                case 0 -> switch(band){case 2->orange;case 4->brown;case 6->white;default->natural;};
                case 1 -> switch(band){case 1->brown;case 2,4->orange;case 5->gray;default->natural;};
                case 2 -> switch(band){case 2,6->natural;case 3->red;case 4->brown;default->orange;};
                case 3 -> switch(band){case 1,6->brown;case 2->red;case 3->natural;case 5->white;default->orange;};
                default -> switch(band){case 1->red;case 3->brown;case 4->orange;case 6->gray;default->natural;};
            };
            return block.defaultBlockState();
        }
        int layer=strata.layerAt(x,y,z);
        Block block=switch(s.palette()) {
            case 0 -> layer==1||layer==5?Blocks.TERRACOTTA:Blocks.SANDSTONE;
            case 1 -> layer==2?Blocks.SMOOTH_SANDSTONE:layer==5?Blocks.TERRACOTTA:layer==6?Blocks.RED_SANDSTONE:Blocks.SANDSTONE;
            case 2 -> layer==1?Blocks.SANDSTONE:layer==4?Blocks.TERRACOTTA:Blocks.RED_SANDSTONE;
            case 3 -> layer==2?Blocks.TERRACOTTA:layer==5?Blocks.DYED_TERRACOTTA.orange():layer==6?Blocks.SANDSTONE:Blocks.RED_SANDSTONE;
            default -> layer==1||layer==3?Blocks.TERRACOTTA:layer==5?Blocks.SANDSTONE:Blocks.RED_SANDSTONE;
        };
        return block.defaultBlockState();
    }
}
