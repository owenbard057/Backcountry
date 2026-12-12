package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import javax.imageio.ImageIO;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Developer-only: renders real surface blocks by their map colour, one pixel per block.
 * Writes a top view (top block, hillshaded) and a vertical section along X at the centre Z
 * (rock below the ground, as a canyon wall would show it).
 * Args: seed terrain centerX centerZ span out.png [environment]
 */
public final class BlockLook {
    private BlockLook(){}
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();
        long seed=Long.parseLong(args[0]);int terrain=Integer.parseInt(args[1]);
        int cx=Integer.parseInt(args[2]),cz=Integer.parseInt(args[3]),span=Integer.parseInt(args[4]);
        int environment=args.length>6?Integer.parseInt(args[6]):12;
        var world=new WorldgenContext(seed,"all",null,terrain>=20?9:8,environment,terrain);
        int[][] h=new int[span][span];
        var top=new BufferedImage(span,span,BufferedImage.TYPE_INT_RGB);
        for(int r=0;r<span;r++)for(int c=0;c<span;c++)h[r][c]=world.terrain.elevationAt(cx-span/2+c,cz-span/2+r);
        for(int r=0;r<span;r++)for(int c=0;c<span;c++) {
            int x=cx-span/2+c,z=cz-span/2+r;
            var col=world.surface.sampleAt(x,z);
            int rgb=col.water().wet()?0x3060c0:colour(col.top());
            double dx=h[r][Math.min(span-1,c+1)]-h[r][Math.max(0,c-1)],dz=h[Math.min(span-1,r+1)][c]-h[Math.max(0,r-1)][c];
            double shade=Math.clamp(.85+(-dx-dz)*.06,.45,1.25);
            top.setRGB(c,r,scale(rgb,shade));
        }
        Path out=Path.of(args[5]);
        ImageIO.write(top,"png",out.toFile());
        int lo=Integer.MAX_VALUE,hi=0;for(int c=0;c<span;c++){lo=Math.min(lo,h[span/2][c]);hi=Math.max(hi,h[span/2][c]);}
        lo=Math.max(0,lo-20);int height=Math.max(1,hi-lo+10);
        var section=new BufferedImage(span,height,BufferedImage.TYPE_INT_RGB);
        for(int c=0;c<span;c++)for(int k=0;k<height;k++) {
            int y=hi+10-k,x=cx-span/2+c;
            int ground=h[span/2][c];
            section.setRGB(c,k,y>ground?0xa8c8e8:colour(world.surface.rockAt(x,y,cz)));
        }
        ImageIO.write(section,"png",Path.of(args[5].replace(".png","-section.png")).toFile());
        System.out.println("wrote "+out);
    }
    private static int colour(BlockState state){return state.getBlock().defaultMapColor().col;}
    private static int scale(int rgb,double f){
        int r=(int)Math.clamp(((rgb>>16)&255)*f,0,255),g=(int)Math.clamp(((rgb>>8)&255)*f,0,255),b=(int)Math.clamp((rgb&255)*f,0,255);
        return r<<16|g<<8|b;
    }
}
