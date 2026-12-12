package com.owenbard.backcountry_wilds.terrain.detail;

import com.owenbard.backcountry_wilds.core.noise.GradientNoise;
import com.owenbard.backcountry_wilds.province.engine.ProvinceInfluence;
import java.util.List;

/** Local rolling relief underneath the macro ranges; no hydrology or downstream sampling. */
public final class LowlandRelief {
    private final GradientNoise shoulders,hollows,breakup;
    public LowlandRelief(long seed){shoulders=new GradientNoise(seed^0x464f52455354484cL);hollows=new GradientNoise(seed^0x464f52455354484fL);breakup=new GradientNoise(seed^0x464f524553544252L);}
    private static double smooth(double t){t=Math.clamp(t,0,1);return t*t*(3-2*t);}
    public double mask(double height,double slope,double protection) {
        return (1-smooth((slope-.18)/.48))*(1-smooth((height-235)/90))*(1-Math.clamp(protection,0,1));
    }
    public double sampleAt(int x,int z,List<ProvinceInfluence> influences,double accumulation,double valley) {
        double total=0;
        for(var w:influences) {
            var p=w.province().terrain().detailProfile();
            double scale=Math.max(90,p.band(DetailBand.Purpose.RIDGE).wavelength()*.52);
            double warp=hollows.sample(x/320.0+7,z/320.0-12)*18;
            double amplitude=Math.min(16,p.band(DetailBand.Purpose.WEATHERING).amplitude()*1.1
                +p.band(DetailBand.Purpose.RIDGE).amplitude()*.18+7*p.ruggedness()+6*p.runoff());
            double shoulder=shoulders.fbm((x+warp)/scale,(z-warp)/scale,2,2,.4);
            double hollow=hollows.sample((x-warp)/(scale*.72)+11,(z+warp)/(scale*.72)-8);
            double fine=breakup.sample(x/38.0,z/38.0);
            total+=(shoulder*.85-hollow*.32+fine*.10)*amplitude*w.weight();
        }
        // Preserve an open drainage corridor; rougher little shoulders belong beside it.
        double flow=smooth(Math.log1p(Math.max(0,accumulation))/Math.log(80));
        return Math.clamp(total,-12,12)*(1-.72*flow*Math.clamp(valley,0,1));
    }
}
