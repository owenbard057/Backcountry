package com.owenbard.backcountry_wilds.structure;

/** Bounded terrain statistics; independent of Minecraft structure registration. */
public final class TerrainSuitability {
    public record Point(double height,double slope,int waterDepth,boolean lava,boolean supported) {}
    public interface Sampler { Point at(int x,int z); }
    public record Profile(double maxRange,double maxVariance,double maxSlope,double maxWetFraction,int maxWaterDepth,int maxSupportGap,int maxSamples) {
        public Profile {
            if(!Double.isFinite(maxRange)||!Double.isFinite(maxVariance)||!Double.isFinite(maxSlope)||!Double.isFinite(maxWetFraction)
                ||maxRange<0||maxVariance<0||maxSlope<0||maxWetFraction<0||maxWetFraction>1||maxWaterDepth<0||maxSupportGap<0||maxSamples<9||maxSamples>4096)
                throw new IllegalArgumentException("Invalid structure terrain tolerances");
        }
    }
    public record Result(boolean accepted,String reason,int samples,double min,double max,double mean,double variance,double slope) {}
    public static Result evaluate(int minX,int minZ,int maxX,int maxZ,Profile p,Sampler sampler) {
        if(minX>maxX||minZ>maxZ)throw new IllegalArgumentException("Inverted footprint");
        int limit=(int)Math.sqrt(p.maxSamples());
        int nx=Math.clamp((int)Math.ceil(((long)maxX-minX)/12.0)+1,3,limit);
        int nz=Math.clamp((int)Math.ceil(((long)maxZ-minZ)/12.0)+1,3,limit);
        double min=Double.POSITIVE_INFINITY,max=Double.NEGATIVE_INFINITY,mean=0,m2=0,slope=0;int count=0,wet=0;
        String dangerous="";double[] previous=new double[nx];int previousZ=minZ;
        for(int iz=0;iz<nz;iz++) {
            int z=(int)Math.round(minZ+((long)maxZ-minZ)*iz/(double)(nz-1));double left=0;int previousX=minX;
            for(int ix=0;ix<nx;ix++) {
                int x=(int)Math.round(minX+((long)maxX-minX)*ix/(double)(nx-1));var point=sampler.at(x,z);
                if(!Double.isFinite(point.height())||!Double.isFinite(point.slope()))dangerous="invalid terrain";
                else if(point.lava())dangerous="lava";
                else if(!point.supported())dangerous="unsupported footprint";
                if(point.waterDepth()>p.maxWaterDepth())wet++;
                count++;double delta=point.height()-mean;mean+=delta/count;m2+=delta*(point.height()-mean);
                min=Math.min(min,point.height());max=Math.max(max,point.height());slope=Math.max(slope,point.slope());
                // Rounded block heights differ by up to one block on a gentle grade.
                // Retain the independent terrain slope and subtract that quantization
                // uncertainty from grid-derived slopes, especially on narrow paths.
                if(ix>0)slope=Math.max(slope,Math.max(0,Math.abs(point.height()-left)-1)/Math.max(1,(long)x-previousX));
                if(iz>0)slope=Math.max(slope,Math.max(0,Math.abs(point.height()-previous[ix])-1)/Math.max(1,(long)z-previousZ));
                previous[ix]=point.height();left=point.height();previousX=x;
            }
            previousZ=z;
        }
        double variance=m2/count;
        String reason=!dangerous.isEmpty()?dangerous:wet/(double)count>p.maxWetFraction()?"deep water":
            max-min>p.maxRange()?"elevation range":variance>p.maxVariance()?"terrain variance":slope>p.maxSlope()?"local slope":"accepted";
        return new Result(reason.equals("accepted"),reason,count,min,max,mean,variance,slope);
    }
}
