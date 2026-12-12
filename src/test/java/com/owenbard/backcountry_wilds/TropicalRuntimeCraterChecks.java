package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;

/** Accepted lava geometry must remain contained after the shared final terrain pass. */
public final class TropicalRuntimeCraterChecks {
    public static void main(String[] args){net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();com.owenbard.backcountry_wilds.province.ProvinceRegistry.bootstrap();run();}
    public static void run() {
        int edges=0,volcanoes=0;
        for(long seed:new long[]{8675309,-271828,314159265}) {
            var world=new WorldgenContext(seed,"tropical_archipelago",null,2,2,1);var provider=world.terrain.tropical();
            for(int gx=-2;gx<=2;gx++)for(int gz=-2;gz<=2;gz++) {
                var island=provider.islandAt(gx,gz);if(!island.volcano())continue;volcanoes++;
                int cx=(int)Math.round(island.x()),cz=(int)Math.round(island.z());
                for(int x=cx-54;x<=cx+54;x++)for(int z=cz-54;z<=cz+54;z++) {
                    int plane=provider.lavaPlaneAt(x,z);if(plane<0)continue;
                    boolean edge=false;
                    for(int[] d:new int[][]{{1,0},{-1,0},{0,1},{0,-1}})if(provider.lavaPlaneAt(x+d[0],z+d[1])<0) {
                        int nx=x+d[0],nz=z+d[1];edges++;edge=true;
                        if(world.terrain.lavaPlaneAt(nx,nz)<0&&world.terrain.elevationAt(nx,nz)<plane)
                            throw new AssertionError("Final terrain opens lava wall seed="+seed+" at "+nx+","+nz);
                    }
                    if(edge&&Math.abs(world.terrain.sampleAt(x,z).preciseElevation()-provider.geographyAt(x,z).height())>1e-9)
                        throw new AssertionError("Shared detail changes accepted crater reservoir seed="+seed+" at "+x+","+z);
                }
            }
        }
        if(volcanoes<5||edges<100)throw new AssertionError("Final crater boundary coverage missing");
        System.out.println("PASS final crater terrain: volcanoes="+volcanoes+" sealed edges="+edges);
    }
}
