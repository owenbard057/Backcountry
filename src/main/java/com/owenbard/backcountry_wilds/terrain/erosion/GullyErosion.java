package com.owenbard.backcountry_wilds.terrain.erosion;

import com.owenbard.backcountry_wilds.core.noise.Hash64;

/**
 * Terrain-6 slope-aligned gully filter.
 *
 * Real mountainsides are carved by water into gullies that run straight downhill, converge and
 * branch, with sharp spurs between them. Isotropic noise cannot do this: its bumps have no
 * preferred direction, which is why noise mountains read as "math". This filter follows the
 * approach popularised as an "erosion filter" (stripes oriented by the local slope, blended
 * over a jittered cell grid): for every octave it lays cosine stripes whose crests run along the
 * current downhill direction. Each octave adds its own analytic slope to the direction used by
 * the next, finer octave, so small gullies bend toward the larger ones and the pattern branches.
 *
 * It is a pure column function of world position, the local gradient of the terrain it refines,
 * and the seed: deterministic and safe across chunk borders.
 */
public final class GullyErosion {
    public record Result(double offset,double gullyness) {}
    private static final double[] CELL={150,72,34};
    private static final double[] AMPLITUDE={1,.48,.22};
    private final long seed;
    private final boolean calm;
    public GullyErosion(long seed){this(seed,false);}
    /**
     * @param calm terrain 19: gullies only on real slopes, no fine 34-block octave, and spurs
     *             barely raised. The fine stripes stood up as rows of spikes and cut grooves
     *             into gentle hillsides.
     */
    public GullyErosion(long seed,boolean calm){this.seed=Hash64.mix(seed^0x47554c4c59L);this.calm=calm;}

    /**
     * @param gx,gz  downhill-agnostic gradient of the terrain being refined (blocks per block)
     * @param depth  maximum carving depth in blocks for the coarsest octave on a fully steep slope
     */
    public Result sample(double x,double z,double gx,double gz,double depth) {
        if(depth<=0)return new Result(0,0);
        double offset=0,gully=0,dx=gx,dz=gz;
        for(int o=0;o<(calm?2:CELL.length);o++) {
            double slope=Math.hypot(dx,dz);
            // Gullies need a fall line. On near-flat ground the direction is undefined, so the
            // octave fades out instead of drawing arbitrary stripes.
            double fade=calm?smooth((slope-.18)/.5):smooth((slope-.035)/.22);
            if(fade<=0)continue;
            double ux=dx/slope,uz=dz/slope; // uphill direction
            double px=-uz,pz=ux;               // across-slope direction
            double cell=CELL[o],frequency=2*Math.PI/cell*1.15;
            int cx=(int)Math.floor(x/cell),cz=(int)Math.floor(z/cell);
            double value=0,derivative=0,weights=0;
            for(int j=-1;j<=1;j++)for(int i=-1;i<=1;i++) {
                long h=Hash64.mix(seed^(cx+i)*0x9E3779B97F4A7C15L^(cz+j)*0xC2B2AE3D27D4EB4FL^o*0x165667B19E3779F9L);
                double qx=(cx+i+.5+.8*(unit(h)-.5))*cell,qz=(cz+j+.5+.8*(unit(Hash64.mix(h))-.5))*cell;
                double ox=x-qx,oz=z-qz,r2=(ox*ox+oz*oz)/(cell*cell);
                double w=Math.exp(-2.2*r2);if(w<1e-4)continue;
                double phase=(ox*px+oz*pz)*frequency+unit(Hash64.mix(h+7))*Math.PI*2;
                value+=w*Math.cos(phase);derivative+=w*-Math.sin(phase)*frequency;weights+=w;
            }
            if(weights<=0)continue;
            value/=weights;derivative/=weights;
            // Sharpen crests into spurs and round the gully floors slightly.
            double shaped=calm?(value>0?value*.3:value*.9):value>0?value*(1.25-.25*value):value*.85;
            double amplitude=depth*AMPLITUDE[o]*fade;
            offset+=shaped*amplitude;gully+=Math.max(0,-value)*AMPLITUDE[o]*fade;
            // The stripe's own slope steers the next octave toward the gully axes.
            dx+=derivative*amplitude*px*.55;dz+=derivative*amplitude*pz*.55;
        }
        return new Result(offset,Math.clamp(gully/1.7,0,1));
    }
    private static double unit(long h){return (h>>>11)*0x1.0p-53;}
    private static double smooth(double t){t=Math.clamp(t,0,1);return t*t*(3-2*t);}
}
