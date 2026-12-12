package com.owenbard.backcountry_wilds.surface.engine;
import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.core.noise.GradientNoise;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
/** Rain-darkened coherent host rock; subdued gray bands and broken joints share the mountain geometry. */
public final class CascadeGeology {
    private final GradientNoise host,joints;
    private final BoundedCache<Double> columns=new BoundedCache<>(4096);
    public CascadeGeology(long seed){host=new GradientNoise(seed^0x43415347454fL);joints=new GradientNoise(seed^0x4341534a4f494e54L);}
    public BlockState rockAt(int x,int y,int z){
        double tone=columns.get(x,z,k->host.fbm(x/480.0+13,z/520.0-7,2,2,.4));
        double seam=joints.sample(x/37.0+y/76.0+3,z/43.0-y/82.0-9);
        double weather=host.sample(x/96.0-y/170.0,z/104.0+y/160.0);
        double moss=host.sample(x/64.0+21,z/72.0-17),breaks=joints.sample(x/9.0+y/18.0,z/11.0-y/21.0);
        double mossCeiling=325+host.sample(x/290.0-7,z/340.0+3)*25;
        if(y<mossCeiling&&moss>.26&&breaks>.08)return Blocks.MOSSY_COBBLESTONE.defaultBlockState();
        if(Math.abs(seam)<.045&&weather>.08)return Blocks.COBBLED_DEEPSLATE.defaultBlockState();
        if(tone<.16)return Blocks.DEEPSLATE.defaultBlockState();
        return (tone>.30&&weather>-.15?Blocks.ANDESITE:Blocks.TUFF).defaultBlockState();
    }
}
