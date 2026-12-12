package com.owenbard.backcountry_wilds.terrain.engine;

import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.core.noise.GradientNoise;
import com.owenbard.backcountry_wilds.core.noise.Hash64;
import com.owenbard.backcountry_wilds.province.engine.ProvinceEngine;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;

/**
 * Terrain 29 (layout 13): temperate and cold seas. Broad stretches of open sea, ten to thirty
 * thousand blocks across, lie over ordinary temperate and snowy country, so plains, forests and
 * mountain ranges all meet the ocean. Warm country keeps its own tropical sea; Red Canyon
 * Country, the High Plateau and the Ancient Rainforest (which has its own coast) are left alone.
 *
 * <p>The coast is a signed distance in blocks (positive out to sea): a broad field sets where
 * the seas lie, then bays, headlands and small points fray the shore. Low land falls to the sea
 * on a long gentle beach; high land falls over a shorter, steeper shore, so a range meets the
 * sea as cliffs and steep headlands.
 */
public final class TemperateSeas {
    /** distance: blocks from the shore, positive at sea; allowance: 0..1 how freely the sea may lie here; cold: in snowy or northern country. */
    public record Sample(double distance,double allowance,boolean cold) {
        public static final Sample NONE=new Sample(-1e9,0,false);
        public boolean sea(){return allowance>0&&distance>=0;}
        public boolean present(){return allowance>0&&distance>-COAST_REACH;}
    }
    static final double SCALE=26000,THRESHOLD=.03,COAST_REACH=900;
    private static final int LATTICE=64;
    private final ProvinceEngine provinces;
    private final GradientNoise broad,coast;
    private final BoundedCache<double[]> lattice=new BoundedCache<>(4096);

    public TemperateSeas(long seed,ProvinceEngine provinces) {
        this.provinces=provinces;
        broad=new GradientNoise(Hash64.mix(seed^0x5345415331L));
        coast=new GradientNoise(Hash64.mix(seed^0x5345415332L));
    }

    private double field(double x,double z) {
        double qx=x+2600*coast.sample(x/9000.0+5.1,z/9000.0-3.3),qz=z+2600*coast.sample(x/9000.0-8.7,z/9000.0+6.4);
        return broad.fbm(qx/SCALE+17.3,qz/SCALE-41.9,3,2.1,.5);
    }
    /** {broad signed distance, allowance} at one lattice point. */
    private double[] latticeAt(int lx,int lz) {
        return lattice.get(lx,lz,k->{
            int x=lx*LATTICE,z=lz*LATTICE;
            double f=field(x,z),gx=(field(x+240,z)-field(x-240,z))/480,gz=(field(x,z+240)-field(x,z-240))/480;
            double distance=(f-THRESHOLD)/Math.max(Math.hypot(gx,gz),1/(SCALE*.35));
            return new double[]{distance,allowance(x,z)};
        });
    }
    private double allowance(int x,int z) {
        double other=provinces.influenceAt(x,z,TerrainStyle.SANDSTONE_PLATEAUS)+provinces.influenceAt(x,z,TerrainStyle.TROPICAL_ARCHIPELAGO)
            +provinces.influenceAt(x,z,TerrainStyle.HIGH_PLATEAU)+provinces.influenceAt(x,z,TerrainStyle.ANCIENT_RAINFOREST);
        // Mountain country holds most of the sea back, so the shore runs along the foot of a range
        // (beaches and steep foothill shores) instead of cutting through the range itself.
        other+=.55*provinces.influenceAt(x,z,TerrainStyle.NORTHERN_DIVIDE);
        double warm=provinces.warmthAtBlock(x,z);
        double fromWarm=smooth((ProvinceEngine.WARM_THRESHOLD-.03-warm)/.10);
        return Math.clamp(1-other*1.6,0,1)*fromWarm;
    }

    public Sample at(int x,int z) {
        int lx=Math.floorDiv(x,LATTICE),lz=Math.floorDiv(z,LATTICE);
        double fx=(x-lx*LATTICE)/(double)LATTICE,fz=(z-lz*LATTICE)/(double)LATTICE;
        double[] a=latticeAt(lx,lz),b=latticeAt(lx+1,lz),c=latticeAt(lx,lz+1),d=latticeAt(lx+1,lz+1);
        double allowance=lerp(lerp(a[1],b[1],fx),lerp(c[1],d[1],fx),fz);
        if(allowance<=0)return Sample.NONE;
        double distance=lerp(lerp(a[0],b[0],fx),lerp(c[0],d[0],fx),fz);
        if(distance<-COAST_REACH*3)return new Sample(distance,allowance,false);
        double qx=x+coast.sample(x/700.0+3.7,z/700.0-9.2)*220,qz=z+coast.sample(x/700.0-12.4,z/700.0+5.5)*220;
        distance+=coast.fbm(qx/1900.0+41.2,qz/1900.0-7.7,2,2,.5)*320
            +coast.fbm(qx/430.0-5.3,qz/430.0+18.1,2,2,.5)*90
            +coast.sample(qx/90.0+9.9,qz/90.0-3.1)*14;
        // Where the sea must give way (warm country, the desert, the plateau, the rainforest coast) the
        // shore itself moves out to sea, so the coast keeps beaches and bays instead of a dry seabed.
        distance=distance*allowance-(1-allowance)*COAST_REACH*1.2;
        boolean cold=provinces.snowinessAt(x,z)>-.2;
        return new Sample(distance,allowance,cold);
    }

    /** The ground once the sea has shaped it: sea floor offshore, a beach or a steep shore inland. */
    public double shape(int x,int z,Sample s,double height) {
        if(s.allowance()<=0||s.distance()<-COAST_REACH)return height;
        double target;
        double d=s.distance();
        if(d>=0) {
            double depth=3+26*smooth(d/650)+16*smooth((d-650)/2600)+coast.sample(x/160.0-2.2,z/160.0+7.7)*2.5*smooth(d/120);
            target=Math.min(62.4-depth*smooth(d/26+.15),height);
        } else {
            double above=Math.max(0,height-65);
            double reach=110+Math.min(above,600)*.8;
            if(-d>reach)return height;
            double t=smooth(-d/reach);
            target=65+above*Math.pow(t,above>60?.8:1.25);
        }
        // Full strength wherever the sea reaches: a part-strength blend left half-lowered walls
        // where the allowance was weak (mountain country).
        return target;
    }

    private static double lerp(double a,double b,double t){return a+(b-a)*t;}
    private static double smooth(double v){v=Math.clamp(v,0,1);return v*v*(3-2*v);}
}
