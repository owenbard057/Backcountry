package com.owenbard.backcountry_wilds.terrain.engine;

import com.owenbard.backcountry_wilds.core.RegionalCache;
import com.owenbard.backcountry_wilds.core.noise.GradientNoise;
import com.owenbard.backcountry_wilds.core.noise.Hash64;
import com.owenbard.backcountry_wilds.terrain.landforms.TopoTemplates;
import java.util.function.ToDoubleBiFunction;

/**
 * Terrain 29: salt flats in Red Canyon Country. A level playa about 1,000 blocks across completely
 * surrounds a few rugged peaks taken from real elevation data (Grayback Hills by Aragonite, Utah;
 * Crater Island in the Great Salt Lake Desert; Cono de Arita in the Salar de Arizaro). The flat sits
 * a little below the desert round it and blends out over a pale margin.
 */
public final class SaltFlats {
    /** weight: how much the flat owns the column; salt: 0..1 crust; peak: 0..1 rock of a peak; margin: 0..1 muddy edge. */
    public record Sample(double weight,double salt,double peak,double margin,double height,String id) {
        public static final Sample NONE=new Sample(0,0,0,0,0,null);
        public boolean present(){return weight>0;}
    }
    private record Site(TopoTemplates.Template template,double x,double z,double cos,double sin,double scale,double floor,double peakBlocks) {}
    private static final Site EMPTY=new Site(null,0,0,1,0,1,0,0);

    static final int CELL=5200;
    /** The peaks fill about 640 blocks; the flat round them is about 1,150 by 900. */
    static final double PEAKS=640,FLAT_X=580,FLAT_Z=450;
    /** Most the open ground round a flat may rise or fall. */
    static final double RELIEF=80;
    private static final double CHANCE=.7;
    private final long seed;
    private final ToDoubleBiFunction<Integer,Integer> gate,regional;
    private final java.util.function.BiPredicate<Integer,Integer> occupied;
    private final GradientNoise noise;
    private final RegionalCache<Site> sites=new RegionalCache<>(256);

    SaltFlats(long seed,ToDoubleBiFunction<Integer,Integer> gate,ToDoubleBiFunction<Integer,Integer> regional,java.util.function.BiPredicate<Integer,Integer> occupied) {
        this.seed=seed;this.gate=gate;this.regional=regional;this.occupied=occupied;
        noise=new GradientNoise(Hash64.mix(seed^0x53414c54464cL));
    }

    private Site siteAt(int gx,int gz) {
        return sites.get(gx,gz,k->{
            long h=Hash64.mix(seed^0x53414c54L^gx*0x9E3779B97F4A7C15L^gz*0xC2B2AE3D27D4EB4FL);
            if(unit(h)>CHANCE)return EMPTY;
            double x=(gx+.3+.4*unit(Hash64.mix(h+1)))*CELL,z=(gz+.3+.4*unit(Hash64.mix(h+2)))*CELL;
            int bx=(int)x,bz=(int)z;
            var all=TopoTemplates.salts();
            var t=all.get((int)Math.floorMod(Hash64.mix(h+3),all.size()));
            double scale=PEAKS/Math.max(t.width(),t.height());
            double reach=FLAT_X*1.2;
            // Well inside the province, and clear of the real canyon and butte places.
            for(int i=-1;i<=1;i++)for(int j=-1;j<=1;j++) {
                int px=(int)(x+i*reach),pz=(int)(z+j*reach);
                if(gate.applyAsDouble(px,pz)<.85||occupied.test(px,pz))return EMPTY;
            }
            // Only open desert basins: no flat is sunk among hoodoos, mesas or canyon walls.
            double[] ring=new double[25];int n=0;
            for(int i=-2;i<=2;i++)for(int j=-2;j<=2;j++)ring[n++]=regional.applyAsDouble((int)(x+i*reach*.6),(int)(z+j*reach*.6));
            java.util.Arrays.sort(ring);
            double floor=ring[5],high=ring[22];
            if(high-floor>RELIEF)return EMPTY;
            floor=Math.max(72,floor-3);
            // Real heights at the mountains' scale (5 m a block) are low for these islands; they
            // are raised to stand at least about 70 blocks over the flat, the way they read in the desert.
            double peak=Math.max(t.reliefMeters()/5,70+unit(Hash64.mix(h+5))*30);
            double angle=unit(Hash64.mix(h+4))*Math.PI*2;
            return new Site(t,x,z,Math.cos(angle),Math.sin(angle),scale,floor,peak);
        });
    }

    public Sample at(int x,int z) {
        int gx=Math.floorDiv(x,CELL),gz=Math.floorDiv(z,CELL);
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++) {
            var s=siteAt(gx+dx,gz+dz);if(s.template()==null)continue;
            var t=s.template();
            double ox=x-s.x(),oz=z-s.z();
            double half=FLAT_X*1.45;
            if(Math.abs(ox)>half||Math.abs(oz)>half)continue;
            double a=ox*s.cos()+oz*s.sin(),b=-ox*s.sin()+oz*s.cos();
            double u=a/s.scale()+(t.width()-1)/2.0,v=b/s.scale()+(t.height()-1)/2.0;
            double nu=Math.abs(a)/FLAT_X,nv=Math.abs(b)/FLAT_Z;
            // A lobed oval playa: the shore wanders in bays and points.
                        double radius=Math.pow(Math.pow(nu,2.6)+Math.pow(nv,2.6),1/2.6)
                +noise.fbm(x/300.0+3.1,z/300.0-7.7,3,2,.5)*.2+noise.sample(x/750.0-6.6,z/750.0+2.2)*.2+noise.sample(x/70.0-1.3,z/70.0+5.2)*.03;
            double weight=1-smooth((radius-.88)/.32);
            if(weight<=0)continue;
            double r=u<0||v<0||u>t.width()-1||v>t.height()-1?0:Math.max(0,t.relief(Math.clamp(u,0,t.width()-1),Math.clamp(v,0,t.height()-1)));
            // Noise on the real playa (the salar data) is flattened away; only the islands rise.
            double rock=Math.max(0,r-.12)/.88;
            double peak=smooth(rock/.08);
            double rugged=rock>0?(noise.fbm(x/38.0+9.1,z/38.0-2.4,3,2.1,.5)*7+Math.abs(noise.sample(x/14.0,z/14.0))*3)*peak:0;
            double height=s.floor()+Math.pow(rock,t.id().contains("cono")?1.1:.8)*s.peakBlocks()+rugged;
            double margin=smooth((radius-.72)/.2)*(1-peak);
            double salt=(1-peak)*(1-smooth((radius-.78)/.14));
            return new Sample(weight,salt,peak,margin,height,t.id());
        }
        return Sample.NONE;
    }

    private static double smooth(double v){v=Math.clamp(v,0,1);return v*v*(3-2*v);}
    private static double unit(long h){return (h>>>11)*0x1.0p-53;}
}
