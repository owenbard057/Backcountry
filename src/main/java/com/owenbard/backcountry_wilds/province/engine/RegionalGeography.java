package com.owenbard.backcountry_wilds.province.engine;
import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.core.noise.*;
import com.owenbard.backcountry_wilds.province.ProvincePlacement;

/** Shared seeded inland-water geography; placement and terrain consult the same descriptors. */
public final class RegionalGeography {
    public record Region(int cellX,int cellZ,double x,double z,boolean majorWater,double selection,double radiusScale,double angle,boolean paleCoast) {}
    private final long seed;private final double size;private final GradientNoise warp;
    private final BoundedCache<Region> regions=new BoundedCache<>(1024);
    public RegionalGeography(long seed,double size){this.seed=seed;this.size=size;warp=new GradientNoise(seed^0x4e4f525448L);}
    public double cellSize(){return size;}
    public Region regionAt(int cx,int cz) {
        return regions.get(cx,cz,u->{
            long h=Hash64.mix(seed^0x4c414b45434fL^cx*0x9e3779b97f4a7c15L^cz*0xc2b2ae3d27d4eb4fL);
            return new Region(cx,cz,(cx+.35+unit(h)*.3)*size,(cz+.35+unit(Hash64.mix(h+1))*.3)*size,
                unit(Hash64.mix(h+2))<.60,unit(Hash64.mix(h+3)),.9+unit(Hash64.mix(h+4))*.2,
                unit(Hash64.mix(h+5))*Math.PI*2,unit(Hash64.mix(h+6))<.18);
        });
    }
    public double distance(Region region,int x,int z) {
        double wx=x+350*warp.sample(x/2600.0+3.7,z/2600.0-8.9);
        double wz=z+350*warp.sample(x/2600.0-11.3,z/2600.0+14.2);
        return Math.hypot(wx-region.x(),wz-region.z());
    }
    /** Layout 13: three octaves of gentle warp, each with a small stretch gradient so space never folds. */
    private double lobedDistance(Region region,int x,int z) {
        double wx=x+1900*warp.sample(x/6000.0+3.7,z/6000.0-8.9)+330*warp.sample(x/2000.0-6.2,z/2000.0+1.4)+90*warp.sample(x/640.0+9.9,z/640.0-4.1);
        double wz=z+1900*warp.sample(x/6000.0-11.3,z/6000.0+14.2)+330*warp.sample(x/2000.0+4.8,z/2000.0-12.6)+90*warp.sample(x/640.0-2.3,z/640.0+7.7);
        return Math.hypot(wx-region.x(),wz-region.z());
    }
    public boolean hosts(Region region,ProvincePlacement p){return region.selection()<(region.majorWater()?p.waterChance():p.inlandChance());}
    public double weightAt(int x,int z,ProvincePlacement p) {
        return weightAt(x,z,p,0);
    }
    public double weightAt(int x,int z,ProvincePlacement p,int layoutRevision) {return weightAt(x,z,p,layoutRevision,null);}
    /**
     * Layout 13: a compact province's footprint is a lobed, frayed outline instead of a warped
     * circle. Its reach swells along the angle in broad lobes and inlets, and {@code reach}
     * (0..1 per column, from the surrounding layout) pulls the edge back where it meets high
     * country and lets it run out along the lowlands.
     */
    public double weightAt(int x,int z,ProvincePlacement p,int layoutRevision,java.util.function.ToDoubleBiFunction<Integer,Integer> reach) {
        int cx=(int)Math.floor(x/size),cz=(int)Math.floor(z/size);double best=0;
        double scale=size/24000;
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++) {
            var r=regionAt(cx+dx,cz+dz);if(!hosts(r,p))continue;
            // Rare landmark exceptions. Ordinary compact provinces now also own normal 3-5km sites.
            if(layoutRevision>=2&&(!r.majorWater()||r.selection()>.10))continue;
            double core=layoutRevision==1?(r.majorWater()?5000:4200):p.coreRadius()*scale;
            double width=layoutRevision==1?p.transitionWidth():p.transitionWidth()*scale;
            if(layoutRevision>=2){core=4500;width=650;}
            if(layoutRevision>=13) {
                double d=lobedDistance(r,x,z);
                double angle=Math.atan2(z-r.z(),x-r.x());
                // Stretched along the region axis: a long forest, not a disc.
                double along=Math.cos(angle-r.angle()),across=Math.sin(angle-r.angle());
                double factor=Math.sqrt(along*along/1.9+across*across*1.35);d*=factor;
                // Never inside the shore envelope of the province's own big lake (NorthernTerrain: 3350 x 2350, out to 1.32).
                double lake=1/Math.hypot(along/(3350*1.5*r.radiusScale()),across/(2350*1.5*r.radiusScale()));
                long h=Hash64.mix(seed^r.cellX()*0x9e3779b97f4a7c15L^r.cellZ()*0xc2b2ae3d27d4eb4fL^0x4c4f4245L);
                double ox=(h>>>40)*.001,oz=((h>>>20)&0xfffff)*.00001;
                double lobes=warp.fbm(Math.cos(angle)*1.15+ox,Math.sin(angle)*1.15+oz,3,2.2,.55);
                double inlets=warp.sample(Math.cos(angle)*4.5-ox,Math.sin(angle)*4.5+oz*2);
                double radius=core*r.radiusScale()*(1+.55*lobes+.08*inlets);
                if(reach!=null)radius*=.9+.14*reach.applyAsDouble(x+(int)(1800*warp.sample(x/3000.0+2.2,z/3000.0-7.1)),z+(int)(1800*warp.sample(x/3000.0-5.5,z/3000.0+3.9)));
                radius=Math.max(radius,(lake+1300)*factor); // 1300: room for the footprint warp
                // Long arms of forest run out along the lowlands beyond the core.
                double arms=warp.fbm(Math.cos(angle)*2.3+oz*3,Math.sin(angle)*2.3-ox,2,2,.5);
                radius+=core*r.radiusScale()*.5*Math.max(0,arms-.05)*(reach==null?1:reach.applyAsDouble(x,z));
                double t=Math.clamp((d-radius)/width,0,1);
                best=Math.max(best,1-t*t*(3-2*t));
                continue;
            }
            double t=Math.clamp((distance(r,x,z)-core*r.radiusScale())/width,0,1);
            best=Math.max(best,1-t*t*(3-2*t));
        }
        return best;
    }
    private static double unit(long h){return (h>>>11)*0x1.0p-53;}
}
