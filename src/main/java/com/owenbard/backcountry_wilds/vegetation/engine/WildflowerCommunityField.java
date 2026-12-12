package com.owenbard.backcountry_wilds.vegetation.engine;

import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.core.noise.*;
import java.util.*;

/** Smooth globally anchored communities. Index cells never define a footprint boundary. */
public final class WildflowerCommunityField {
    private static final int CELL=64;
    private record Anchor(double x,double z,double rx,double rz,double angle,WildflowerSpecies primary,WildflowerSpecies secondary,long salt) {}
    public record SpeciesWeight(WildflowerSpecies species,double weight) {}
    public record Sample(List<SpeciesWeight> speciesWeights,double clusterStrength,double outlierStrength) {
        public Sample {speciesWeights=List.copyOf(speciesWeights);}
    }
    private final long seed;
    private final GradientNoise warp,edge;
    private final BoundedCache<Anchor> anchors=new BoundedCache<>(1024);
    public WildflowerCommunityField(long seed){this.seed=seed;warp=new GradientNoise(seed^0x464c4f57455257L);edge=new GradientNoise(seed^0x464c4f57455245L);}
    private long hash(int x,int z,long purpose){return Hash64.mix(seed^x*0x9e3779b97f4a7c15L^z*0xc2b2ae3d27d4eb4fL^purpose);}
    private static double unit(long h){return(h>>>11)*0x1.0p-53;}
    private static double smooth(double t){t=Math.clamp(t,0,1);return t*t*(3-2*t);}
    private Anchor anchor(int gx,int gz) {
        return anchors.get(gx,gz,k->{
            long h=hash(gx,gz,406);double rx=21+unit(Hash64.mix(h+1))*22,rz=rx*(.65+unit(Hash64.mix(h+2))*.45);
            var pool=WildflowerSpecies.values();WildflowerSpecies first=null,second=null;long best=Long.MIN_VALUE,next=Long.MIN_VALUE;
            for(var species:pool)if(species!=WildflowerSpecies.NONE) {
                long score=Hash64.mix(h^Hash64.mix(species.ordinal()*0x2545f4914f6cdd1dL));
                if(score>best){second=first;next=best;first=species;best=score;}else if(score>next){second=species;next=score;}
            }
            return new Anchor(gx*CELL+unit(Hash64.mix(h+3))*CELL,gz*CELL+unit(Hash64.mix(h+4))*CELL,rx,rz,unit(Hash64.mix(h+5))*Math.PI,first,second,h);
        });
    }
    public Sample sampleAt(int x,int z) {
        double wx=x+warp.fbm(x/180.0+3.1,z/180.0-8.7,2,2,.4)*9;
        double wz=z+warp.fbm(x/180.0-12.3,z/180.0+6.4,2,2,.4)*9;
        int gx=Math.floorDiv(x,CELL),gz=Math.floorDiv(z,CELL);double[] weights=new double[WildflowerSpecies.values().length];
        // A tiny continuous background avoids singular species changes as a community thins
        // to zero; its placement strength is independently kept rare.
        for(int i=0;i<weights.length-1;i++)weights[i]=.001;
        double cluster=0;
        // Two index cells cover the full warped reach even across negative cell edges.
        for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++) {
            var a=anchor(gx+dx,gz+dz);double px=wx-a.x,pz=wz-a.z,cos=Math.cos(a.angle),sin=Math.sin(a.angle);
            double u=(px*cos+pz*sin)/a.rx,v=(-px*sin+pz*cos)/a.rz;
            double radius=Math.hypot(u,v)*(1+edge.sample(wx/19.0+unit(a.salt)*5,wz/19.0-7)*.18);
            double influence=smooth((1-radius)/.58);if(influence<=0)continue;
            cluster=Math.max(cluster,influence);weights[a.primary.ordinal()]+=influence*.85;weights[a.secondary.ordinal()]+=influence*.15;
        }
        double sum=Arrays.stream(weights).sum();List<SpeciesWeight> result=new ArrayList<>();
        for(var species:WildflowerSpecies.values())if(species!=WildflowerSpecies.NONE)result.add(new SpeciesWeight(species,weights[species.ordinal()]/sum));
        return new Sample(result,cluster,.004+.006*smooth(.5+edge.sample(x/31.0+8,z/31.0-3)));
    }
}
