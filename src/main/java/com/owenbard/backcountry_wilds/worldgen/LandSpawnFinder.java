package com.owenbard.backcountry_wilds.worldgen;

import com.owenbard.backcountry_wilds.hydrology.engine.WaterFeatureType;

/**
 * Picks the first world spawn from the Wilds height and water fields instead of loading chunks.
 *
 * <p>Vanilla chooses the spawn chunk from the server's climate sampler, which knows nothing about
 * this generator, then fully generates up to 121 chunks looking for a dry block. Over a Wilds sea
 * it found none, left the player in the ocean, and froze world creation for over a minute. This
 * search reads only the analytic fields, so it costs a few hundred column samples.
 */
public final class LandSpawnFinder {
    private static final int STEP=48,MAX_RADIUS=12_000,CHECK=12;

    private LandSpawnFinder() {}

    /** Dry, gentle ground nearest the origin, as {x, surfaceY, z}, or null when none is in range. */
    public static int[] find(WorldgenContext world) {
        int[] relaxed=null;
        for(int ring=0;ring*STEP<=MAX_RADIUS;ring++) {
            for(int i=-ring;i<=ring;i++)for(int side=0;side<4;side++) {
                // Walk each ring's perimeter once; ring 0 is the origin.
                if(ring==0&&(side>0||i!=0))continue;
                int gx,gz;
                switch(side){
                    case 0->{gx=i;gz=-ring;}
                    case 1->{if(i==-ring||i==ring)continue;gx=ring;gz=i;}
                    case 2->{gx=-i;gz=ring;}
                    default->{if(i==-ring||i==ring)continue;gx=-ring;gz=-i;}
                }
                int x=gx*STEP,z=gz*STEP;
                int quality=quality(world,x,z);
                if(quality==2)return new int[]{x,world.hydrology.columnAt(x,z).bedY()+1,z};
                if(quality==1&&relaxed==null)relaxed=new int[]{x,world.hydrology.columnAt(x,z).bedY()+1,z};
            }
            // A merely dry spot is accepted once the search has gone a long way without a meadow.
            if(relaxed!=null&&ring*STEP>3_000)return relaxed;
        }
        return relaxed;
    }

    /** 2 for good ground, 1 for dry but rough ground, 0 for water or unusable ground. */
    static int quality(WorldgenContext world,int x,int z) {
        var water=world.hydrology.columnAt(x,z);
        if(water.wet()||water.type()==WaterFeatureType.OCEAN)return 0;
        int bed=water.bedY();
        if(bed<66||bed>420)return 0;
        for(int dx=-CHECK;dx<=CHECK;dx+=CHECK)for(int dz=-CHECK;dz<=CHECK;dz+=CHECK) {
            if(dx==0&&dz==0)continue;
            var near=world.hydrology.columnAt(x+dx,z+dz);
            if(near.wet()||near.type()==WaterFeatureType.OCEAN||near.bedY()<65)return 0;
        }
        if(world.terrain.lavaPlaneAt(x,z)>=0)return 0;
        double slope=world.terrain.slopeAt(x,z);
        if(bed>230||slope>.45)return 1;
        for(int dx=-CHECK;dx<=CHECK;dx+=CHECK)for(int dz=-CHECK;dz<=CHECK;dz+=CHECK)
            if(Math.abs(world.hydrology.columnAt(x+dx,z+dz).bedY()-bed)>5)return 1;
        return 2;
    }
}
