package com.owenbard.backcountry_wilds.terrain.landforms;
import com.owenbard.backcountry_wilds.core.RegionalCache;
import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.core.noise.*;
import com.owenbard.backcountry_wilds.province.engine.ProvinceEngine;
import com.owenbard.backcountry_wilds.terrain.engine.TerrainSample;
import java.util.*;
import java.util.function.*;

/** Small scoured basins precede density, drainage and surfaces. H0 callbacks cannot read H1.
 * A measured outer rim and cell-local collar keep the lake plane contained and order-independent. */
public final class AlpineBasins {
    public record Basin(int x,int z,double rx,double rz,double angle,int level,int depth){}
    public record Sample(double height,int plane,double protection,double hollow){}
    public static final int CELL=1024;
    private final long seed;
    private final ProvinceEngine provinces;
    private final BiFunction<Integer,Integer,TerrainSample> base;
    private final IntBinaryOperator reservation;
    private final GradientNoise warp;
    private final RegionalCache<Optional<Basin>> basins=new RegionalCache<>(512);
    public AlpineBasins(long seed,ProvinceEngine provinces,BiFunction<Integer,Integer,TerrainSample> base,IntBinaryOperator reservation){
        this.seed=seed;this.provinces=provinces;this.base=base;this.reservation=reservation;warp=new GradientNoise(seed^0x5441524e57415250L);
    }
    private static double unit(long h){return(h>>>11)*0x1.0p-53;}
    private static double smooth(double t){t=Math.clamp(t,0,1);return t*t*(3-2*t);}
    public Optional<Basin> descriptorAt(int cx,int cz){return basins.get(cx,cz,k->{
        long h=Hash64.mix(seed^cx*0x9e3779b97f4a7c15L^cz*0xc2b2ae3d27d4eb4fL^0x414c50494e454c4bL);
        if(unit(h)>.62)return Optional.empty();int mx=cx*CELL+CELL/2,mz=cz*CELL+CELL/2;
        Basin best=null;double bestScore=-999;
        for(int dx=-288;dx<=288;dx+=96)for(int dz=-288;dz<=288;dz+=96){
            int x=mx+dx,z=mz+dz;double suitability=0;
            for(var w:provinces.weightedInfluencesAt(x,z))if(w.province().terrain().detailProfile().glacialInfluence()>=.45)suitability+=w.weight();
            if(suitability<.985||reservation.applyAsInt(x,z)>=0)continue;
            var center=base.apply(x,z);double height=center.preciseElevation();if(height<235||height>375||center.mountainFactor()<.15)continue;
            long local=Hash64.mix(h^x*0x517cc1b727220a95L^z*0x6eed0e9da4d94a4fL);
            double rx=38+unit(local)*31,rz=rx*(.62+unit(Hash64.mix(local+1))*.32),angle=unit(Hash64.mix(local+2))*Math.PI;
            double rim=height+12;boolean valid=true;
            for(int i=0;i<32;i++){
                double t=i*Math.PI/16,u=rx*1.45*Math.cos(t),v=rz*1.45*Math.sin(t);
                int px=x+(int)Math.round(u*Math.cos(angle)-v*Math.sin(angle)),pz=z+(int)Math.round(u*Math.sin(angle)+v*Math.cos(angle));
                double own=0;for(var w:provinces.weightedInfluencesAt(px,pz))if(w.province().terrain().detailProfile().glacialInfluence()>=.45)own+=w.weight();
                if(own<.985||reservation.applyAsInt(px,pz)>=0){valid=false;break;}
                rim=Math.min(rim,base.apply(px,pz).preciseElevation());
            }
            int plane=(int)Math.floor(Math.min(height-2,rim-4));if(!valid||plane<220||height-plane>22)continue;
            double score=1-Math.abs(height-300)/100+center.valleyFactor()*.6-unit(Hash64.mix(local+3))*.15;
            if(score>bestScore){bestScore=score;best=new Basin(x,z,rx,rz,angle,plane,5+(int)((local>>>32)%5));}
        }
        return Optional.ofNullable(best);
    });}
    private double radius(Basin b,int x,int z){
        double dx=x+warp.sample(x/130.0+7,z/130.0-3)*7-b.x(),dz=z+warp.sample(x/115.0-9,z/115.0+5)*7-b.z();
        double u=(dx*Math.cos(b.angle())+dz*Math.sin(b.angle()))/b.rx(),v=(-dx*Math.sin(b.angle())+dz*Math.cos(b.angle()))/b.rz();
        return Math.sqrt(u*u+v*v);
    }
    public Sample sampleAt(int x,int z,double height){
        var candidate=descriptorAt(Math.floorDiv(x,CELL),Math.floorDiv(z,CELL));if(candidate.isEmpty())return new Sample(height,-1,0,0);
        var b=candidate.get();
        // Gradient interpolation is bounded by sqrt(2); fourteen blocks conservatively
        // covers both seven-block warp components. Remote columns need no warp/trig.
        double reach=Math.max(b.rx(),b.rz())*1.8+14;
        if(Math.abs((double)x-b.x())>reach||Math.abs((double)z-b.z())>reach)return new Sample(height,-1,0,0);
        double r=radius(b,x,z);if(r>=1.8)return new Sample(height,-1,0,0);
        double hollow=1-smooth(r/1.12),floor=b.level()-b.depth()*(1-Math.min(1,r*r));
        double carved=Math.min(height,floor+(height-floor)*smooth(r/1.12));
        return new Sample(carved,r<1?b.level():-1,1-smooth((r-1.25)/.55),hollow);
    }
}
