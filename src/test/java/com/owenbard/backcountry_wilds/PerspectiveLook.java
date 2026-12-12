package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Developer-only: a rough in-game-like view without the game. Draws the terrain heightfield in
 * perspective (front to back, one ray per screen column), colouring every pixel by the real block
 * at that spot: the top block on the ground, and the rock at that height on faces. Colours are
 * average texture colours, with sun shading and haze, so palettes and rock bands read as in game.
 *
 * Args: seed terrain camX camZ camY yawDeg pitchDeg out.png [width height distance]
 *  (camY is absolute; yaw 0 looks toward +Z, 90 toward -X; pitch negative looks down)
 */
public final class PerspectiveLook {
    private PerspectiveLook(){}
    private static final Map<Block,Integer> COLOURS=new HashMap<>();
    private static void colours() {
        put(Blocks.STONE,0x7e7e7e);put(Blocks.ANDESITE,0x888888);put(Blocks.DIORITE,0xbcbcbc);put(Blocks.GRANITE,0x956755);
        put(Blocks.TUFF,0x6c6d66);put(Blocks.DEEPSLATE,0x505052);put(Blocks.COBBLED_DEEPSLATE,0x4d4d50);put(Blocks.CALCITE,0xdfe0dc);
        put(Blocks.COBBLESTONE,0x7a7a7a);put(Blocks.MOSSY_COBBLESTONE,0x6e775f);put(Blocks.GRAVEL,0x837f7e);put(Blocks.SMOOTH_BASALT,0x494949);
        put(Blocks.BASALT,0x515156);put(Blocks.BLACKSTONE,0x2b2429);put(Blocks.SNOW_BLOCK,0xf0fbfb);put(Blocks.POWDER_SNOW,0xf7fefe);
        put(Blocks.GRASS_BLOCK,0x7a9a48);put(Blocks.DIRT,0x866043);put(Blocks.COARSE_DIRT,0x77553b);put(Blocks.PODZOL,0x5b3f18);
        put(Blocks.ROOTED_DIRT,0x90684c);put(Blocks.MOSS_BLOCK,0x596e2d);put(Blocks.SAND,0xdbcfa3);put(Blocks.RED_SAND,0xbe6621);
        put(Blocks.SANDSTONE,0xd8cb9b);put(Blocks.SMOOTH_SANDSTONE,0xe0d6aa);put(Blocks.RED_SANDSTONE,0xba6621);put(Blocks.SMOOTH_RED_SANDSTONE,0xb5621f);
        put(Blocks.TERRACOTTA,0x985e43);put(Blocks.CLAY,0xa0a6b3);put(Blocks.WATER,0x3f76e4);put(Blocks.ICE,0x91b7fd);put(Blocks.PACKED_ICE,0x8db4fa);
        put(Blocks.DYED_TERRACOTTA.white(),0xd1b2a1);put(Blocks.DYED_TERRACOTTA.orange(),0xa15325);put(Blocks.DYED_TERRACOTTA.red(),0x8f3d2e);
        put(Blocks.DYED_TERRACOTTA.brown(),0x4d3323);put(Blocks.DYED_TERRACOTTA.yellow(),0xba8523);put(Blocks.DYED_TERRACOTTA.lightGray(),0x876a61);
        put(Blocks.DYED_TERRACOTTA.gray(),0x392a23);put(Blocks.MUD,0x3c393d);put(Blocks.PACKED_MUD,0x8e6b50);
    }
    private static void put(Block b,int c){COLOURS.put(b,c);}

    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();colours();
        long seed=Long.parseLong(args[0]);int terrain=Integer.parseInt(args[1]);
        double cx=Double.parseDouble(args[2]),cz=Double.parseDouble(args[3]),cy=Double.parseDouble(args[4]);
        double yaw=Math.toRadians(Double.parseDouble(args[5])),pitch=Math.toRadians(Double.parseDouble(args[6]));
        int width=args.length>8?Integer.parseInt(args[8]):1280,height=args.length>9?Integer.parseInt(args[9]):640;
        double far=args.length>10?Double.parseDouble(args[10]):2400;
        var world=new WorldgenContext(seed,"all",null,terrain>=29?13:terrain>=28?12:terrain>=24?11:terrain>=22?10:terrain>=20?9:8,Integer.getInteger("env",terrain>=27?18:terrain>=24?15:14)>0&&terrain>=24?Integer.getInteger("env",terrain>=27?18:15):terrain>=22?14:12,terrain);
        var image=new BufferedImage(width,height,BufferedImage.TYPE_INT_RGB);
        double focal=width/2.0/Math.tan(Math.toRadians(35));
        double horizon=height/2.0+Math.tan(pitch)*focal;
        double fx=-Math.sin(yaw),fz=Math.cos(yaw),rx=Math.cos(yaw),rz=Math.sin(yaw);
        // Sky.
        for(int y=0;y<height;y++)for(int x=0;x<width;x++)image.setRGB(x,y,mix(0x9cc2ec,0xdbe8f3,Math.clamp((y-horizon+200)/400.0,0,1)));
        var cache=new HashMap<Long,int[]>();
        double sunX=-.45,sunY=.75,sunZ=.48;
        for(int column=0;column<width;column++) {
            double off=(column-width/2.0)/focal;
            double dx=fx+rx*off,dz=fz+rz*off,len=Math.hypot(dx,dz);dx/=len;dz/=len;
            double cosine=1/Math.sqrt(1+off*off);
            int lowest=height;
            for(double t=2;t<far;t+=Math.max(.5,t/220)) {
                int x=(int)Math.floor(cx+dx*t),z=(int)Math.floor(cz+dz*t);
                int[] col=cache.computeIfAbsent(((long)x<<32)^(z&0xffffffffL),k->column(world,x,z));
                int ground=col[0];
                double depth=t*cosine;
                int top=(int)Math.floor(horizon-(ground+1-cy)/depth*focal);
                if(top>=lowest)continue;
                // Normal for shading from the neighbouring heights.
                int hx=height(cache,world,x+1,z),hz=height(cache,world,x,z+1),hx0=height(cache,world,x-1,z),hz0=height(cache,world,x,z-1);
                double nx=(hx0-hx)/2.0,nz=(hz0-hz)/2.0,ny=1,nl=Math.sqrt(nx*nx+ny*ny+nz*nz);
                double light=.55+.55*Math.max(0,(nx*sunX+ny*sunY+nz*sunZ)/nl);
                double haze=Math.clamp(t/far,0,1)*.75;
                for(int y=Math.max(0,top);y<lowest;y++) {
                    double worldY=cy+(horizon-y)/focal*depth;
                    int colour;
                    if(col[1]>ground&&worldY>=ground)colour=0x3f76e4;
                    else if(worldY>=ground-.5)colour=col[2];
                    else colour=rock(world,x,(int)Math.floor(worldY),z,col);
                    double grain=1+((hash(x,(int)Math.floor(worldY),z)&15)-7.5)*.012;
                    image.setRGB(column,y,mix(scale(colour,light*grain),0xc9d9e8,haze));
                }
                lowest=Math.max(0,top);
                if(lowest<=0)break;
            }
        }
        ImageIO.write(image,"png",Path.of(args[7]).toFile());
        System.out.println("PERSPECTIVE "+args[7]);
    }

    private static int height(Map<Long,int[]> cache,WorldgenContext world,int x,int z) {
        return cache.computeIfAbsent(((long)x<<32)^(z&0xffffffffL),k->column(world,x,z))[0];
    }
    /** ground, water level, top colour, filler colour, soil depth */
    private static int[] column(WorldgenContext world,int x,int z) {
        var c=world.surface.sampleAt(x,z);
        int top=c.snow()?0xf0fbfb:colour(c.top());
        if(c.top().is(Blocks.GRASS_BLOCK)||c.top().is(Blocks.MOSS_BLOCK))top=scale(top,.95);
        return new int[]{c.water().bedY(),c.water().wet()?c.water().waterY():-999,top,colour(world.surface.fillerAt(c)),c.soilDepth()};
    }
    private static int rock(WorldgenContext world,int x,int y,int z,int[] col) {
        if(y>=col[0]-col[4])return col[3];
        return colour(world.surface.rockAt(x,y,z));
    }
    private static int colour(BlockState state) {
        Integer c=COLOURS.get(state.getBlock());
        return c!=null?c:state.getBlock().defaultMapColor().col;
    }
    private static int hash(int x,int y,int z){long h=x*0x9E3779B97F4A7C15L^y*0xC2B2AE3D27D4EB4FL^z*0x165667B19E3779F9L;h^=h>>>29;return (int)h;}
    private static int scale(int rgb,double f){
        int r=(int)Math.clamp(((rgb>>16)&255)*f,0,255),g=(int)Math.clamp(((rgb>>8)&255)*f,0,255),b=(int)Math.clamp((rgb&255)*f,0,255);
        return r<<16|g<<8|b;
    }
    private static int mix(int a,int b,double t){
        int r=(int)(((a>>16)&255)*(1-t)+((b>>16)&255)*t),g=(int)(((a>>8)&255)*(1-t)+((b>>8)&255)*t),bl=(int)((a&255)*(1-t)+(b&255)*t);
        return r<<16|g<<8|bl;
    }
}
