package com.owenbard.backcountry_wilds.terrain.erosion;

import com.owenbard.backcountry_wilds.terrain.profiles.AdvancedTerrainProfile;
import com.owenbard.backcountry_wilds.terrain.regional.RegionalTerrainCache;

/** Field erosion using the analyzed watershed, never a new per-column drainage search. */
public final class AdvancedErosion {
    public record Result(double incision,double deposition) {}
    private AdvancedErosion() {}
    public static Result evaluate(double height,RegionalTerrainCache.Sample r,AdvancedTerrainProfile p,double valley,double protection) {
        double dry=1-Math.clamp(protection,0,1);
        double slope=smooth((r.slope()-.015)/.4);
        double erodibility=1-p.geologicalResistance()*.65;
        double flow=Math.clamp(Math.log1p(r.accumulation())/Math.log(65),0,1);
        double glacialFloor=1-p.glacialInfluence()*smooth((valley-.7)/.28)*(1-slope);
        double tributaries=Math.max(p.weight(com.owenbard.backcountry_wilds.terrain.landforms.LandformFields.LandformType.RAVINE),
            p.weight(com.owenbard.backcountry_wilds.terrain.landforms.LandformFields.LandformType.GULLY));
        double channel=r.erosionPotential()*flow+p.drainageDensity()*.3*tributaries*r.gullyPotential();
        double incision=p.erosionStrength()*p.drainageIncision()*channel*(.12+.88*slope)
            *erodibility*glacialFloor*dry;
        incision=Math.min(Math.max(0,height-2),Math.max(0,incision));
        double deposition=Math.min(4,3*p.basinStrength()*r.depositionPotential())*dry;
        return new Result(incision,deposition);
    }
    private static double smooth(double t){t=Math.clamp(t,0,1);return t*t*(3-2*t);}
}
