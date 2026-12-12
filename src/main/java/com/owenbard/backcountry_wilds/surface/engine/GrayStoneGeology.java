package com.owenbard.backcountry_wilds.surface.engine;

import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.core.noise.GradientNoise;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Cached regional gray-rock gradients with restrained fractured-rock accents. */
public final class GrayStoneGeology {
    private record Column(double tone,double offset) {}
    private final GradientNoise regional,fracture;
    private final BoundedCache<Column> columns=new BoundedCache<>(4096);
    private final BoundedCache<Double> graniteHosts=new BoundedCache<>(4096);
    public GrayStoneGeology(long seed) {
        regional=new GradientNoise(seed^0x47524159524f434bL);
        fracture=new GradientNoise(seed^0x4652414354555245L);
    }
    private boolean natural;
    /** Terrain 18: tone contacts wander in 3D and are dithered; fewer cobblestone speckles. */
    public GrayStoneGeology natural(boolean on){natural=on;return this;}
    private boolean textured;
    /**
     * Terrain 19: a grey mountainside is not one colour. Tone wanders at hillside scale (tens of
     * blocks), and small lenses of pale diorite and dark tuff a few blocks across break it up,
     * each with a speckled rim instead of a clean outline.
     */
    public GrayStoneGeology textured(boolean on){textured=on;return this;}
    private static double speck(int x,int y,int z,long salt){
        long h=salt^x*0x9E3779B97F4A7C15L^y*0xC2B2AE3D27D4EB4FL^z*0x165667B19E3779F9L;
        h^=h>>>31;h*=0xBF58476D1CE4E5B9L;h^=h>>>29;
        return (h>>>11)*0x1.0p-53-.5;
    }
    public BlockState rockAt(int x,int y,int z,boolean coast) {
        if(textured) {
            double lens=fracture.sample(x/11.0+y/13.0-21.7,z/12.0-y/9.0+4.4)*.8+fracture.sample(x/4.5-y/5.0,z/4.5+y/6.0+9.1)*.2+speck(x,y,z,0x4c454e53L)*.16;
            double kind=regional.sample(x/60.0-y/70.0+31.3,z/60.0+y/80.0-2.2);
            if(lens>.3)return (kind>.15?Blocks.DIORITE:kind<-.25?Blocks.TUFF:Blocks.ANDESITE).defaultBlockState();
            if(lens<-.33)return (kind>.2?Blocks.ANDESITE:Blocks.TUFF).defaultBlockState();
        }
        var column=columns.get(x,z,k->new Column(
            .37+regional.fbm(x/360.0+7.3,z/360.0-11.8,2,2,.4)*.85
                +regional.sample(x/90.0-8.4,z/90.0+17.6)*.18,
            regional.sample(x/650.0+19.2,z/650.0-3.7)*70));
        double tone=column.tone()+Math.clamp((y+column.offset()-80)/400.0,0,1)*.22-(coast?.055:0);
        if(natural) {
            tone+=regional.sample(x/150.0+y/90.0+3.3,z/170.0-y/110.0-8.1)*.09;
        }
        if(textured)tone+=regional.sample(x/34.0+y/27.0-6.1,z/31.0-y/36.0+14.8)*.1+speck(x,y,z,0x544f4e45L)*.05;
        double broken=fracture.sample(x/19.0+y/31.0+5.4,z/23.0-y/29.0-14.2);
        if(natural&&broken<.42)broken=0;
        if(tone<.27)return (broken>.27?Blocks.COBBLED_DEEPSLATE:Blocks.DEEPSLATE).defaultBlockState();
        if(broken>.34)return Blocks.COBBLESTONE.defaultBlockState();
        if(textured&&tone>=.34) {
            // Stone and andesite interleave in patches tens of blocks wide at every height, so a
            // high face is not all one block; their contact is speckled.
            double field=regional.sample(x/38.0+y/29.0+12.6,z/35.0-y/41.0-3.3)*.75+regional.sample(x/10.0-y/12.0,z/10.0+y/9.0+5.5)*.25
                +speck(x,y,z,0x4649454c44L)*.22+(tone-.52)*.6;
            return (field>.05?Blocks.ANDESITE:Blocks.STONE).defaultBlockState();
        }
        return (tone<.34?Blocks.TUFF:tone<.52?Blocks.STONE:Blocks.ANDESITE).defaultBlockState();
    }
    /** Granite host stays pale; thin interrupted mineral seams provide darker accents.
     * This is a separate revision-four palette, leaving retained geology unchanged. */
    public BlockState graniteRockAt(int x,int y,int z) {
        return graniteRockAt(x,y,z,false);
    }
    public BlockState graniteRockAt(int x,int y,int z,boolean jointStains) {
        double host=graniteHosts.get(x,z,k->regional.sample(x/260.0+7.3,z/260.0-11.8));
        if(jointStains) {
            double stain=fracture.sample(x/23.0+y/235.0+11,z/29.0-y/240.0+6.4);
            if(Math.abs(stain)<.035&&host<-.17)return Blocks.TUFF.defaultBlockState();
        }
        double seam=fracture.sample(x/41.0+y/67.0+5.4,z/47.0-y/59.0-14.2);
        double interruption=regional.sample(x/85.0-y/120.0-8.4,z/95.0+y/110.0+17.6);
        if(Math.abs(seam)<.018&&interruption>.14)return Blocks.DEEPSLATE.defaultBlockState();
        double broken=fracture.sample(x/19.0+y/31.0+5.4,z/23.0-y/29.0-14.2);
        if(broken>.37)return Blocks.COBBLESTONE.defaultBlockState();
        if(broken<-.38&&host<-.12)return Blocks.TUFF.defaultBlockState();
        return (host>.04?Blocks.ANDESITE:Blocks.STONE).defaultBlockState();
    }
}
