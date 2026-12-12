package com.owenbard.backcountry_wilds.province.engine;

import com.owenbard.backcountry_wilds.core.noise.*;
import com.owenbard.backcountry_wilds.province.ProvinceDefinition;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
import java.util.*;

/** Climate-aware lowland corridors reuse the ordinary plains terrain/ecology recipe.
 * Pair signals are symmetric and continuous even where three provinces meet.
 * Profiles supply climate traits, so future provinces participate without ID-specific rules. */
public final class ProvinceTransitionField {
    private final ProvinceDefinition plains;
    private final GradientNoise openings;
    private final boolean gentle;
    public ProvinceTransitionField(long seed,Collection<ProvinceDefinition> provinces){this(seed,provinces,false);}
    /** gentle (layout 7+): a slightly earlier buffer ramp and softer optional openings; ProvinceEngine also low-pass filters the result. */
    public ProvinceTransitionField(long seed,Collection<ProvinceDefinition> provinces,boolean gentle){
        this.gentle=gentle;
        plains=provinces.stream().filter(p->p.terrain().style()==TerrainStyle.MEADOW_PLAINS).findFirst().orElse(null);
        openings=new GradientNoise(seed^0x41444a4143454e54L);
    }
    private static double smooth(double t){t=Math.clamp(t,0,1);return t*t*(3-2*t);}
    /** Both hot expressions may meet despite different rainfall (e.g. coast to dry canyon).
     * Cooler neighbors must have similar temperature and broadly compatible moisture. */
    public static boolean compatible(ProvinceDefinition a,ProvinceDefinition b){
        if(a.terrain().style()==TerrainStyle.ANCIENT_RAINFOREST&&b.terrain().style()==TerrainStyle.CASCADE_MOUNTAINS||b.terrain().style()==TerrainStyle.ANCIENT_RAINFOREST&&a.terrain().style()==TerrainStyle.CASCADE_MOUNTAINS)return true;
        if(a==b||a.terrain().style()==TerrainStyle.MEADOW_PLAINS||b.terrain().style()==TerrainStyle.MEADOW_PLAINS)return true;
        boolean hotA=a.climate().temperature()>=.85,hotB=b.climate().temperature()>=.85;
        if(hotA||hotB)return hotA&&hotB;
        return Math.abs(a.climate().temperature()-b.climate().temperature())<=.22
            &&Math.abs(a.climate().moisture()-b.climate().moisture())<=.50;
    }
    private double optionalAt(int x,int z,ProvinceDefinition a,ProvinceDefinition b){
        if(a.terrain().style()==TerrainStyle.ANCIENT_RAINFOREST&&b.terrain().style()==TerrainStyle.CASCADE_MOUNTAINS||b.terrain().style()==TerrainStyle.ANCIENT_RAINFOREST&&a.terrain().style()==TerrainStyle.CASCADE_MOUNTAINS)return 0;
        String first=a.key(),second=b.key();if(first.compareTo(second)>0){var swap=first;first=second;second=swap;}
        long salt=Hash64.mix(first.hashCode()*0x9e3779b97f4a7c15L^second.hashCode()*0xc2b2ae3d27d4eb4fL);
        double dx=(salt>>>11)*0x1.0p-53*100,dz=(Hash64.mix(salt)>>>11)*0x1.0p-53*100;
        return .92*smooth((openings.fbm(x/2400.0+dx,z/2400.0+dz,2,2,.4)-(gentle?.0:.02))/(gentle?.38:.22));
    }
    public List<ProvinceInfluence> apply(int x,int z,List<ProvinceInfluence> raw){return apply(x,z,raw,raw);}
    /** The corridor signal may come from a different blend than the weights it opens. */
    public List<ProvinceInfluence> apply(int x,int z,List<ProvinceInfluence> raw,List<ProvinceInfluence> signal){
        if(plains==null||signal.size()<2)return raw;
        double nonPlains=0,oldPlains=0,signalNonPlains=0;
        for(var w:raw)if(w.province()==plains)oldPlains+=w.weight();else nonPlains+=w.weight();
        for(var w:signal)if(w.province()!=plains)signalNonPlains+=w.weight();
        if(nonPlains<1e-12||signalNonPlains<1e-12)return raw;
        double contrast=0,optional=0;
        for(int i=0;i<signal.size();i++)for(int j=i+1;j<signal.size();j++){
            var a=signal.get(i);var b=signal.get(j);if(a.province()==plains||b.province()==plains)continue;
            double mix=4*a.weight()*b.weight()/(signalNonPlains*signalNonPlains);
            if(compatible(a.province(),b.province()))optional+=mix*optionalAt(x,z,a.province(),b.province());else contrast+=mix;
        }
        double buffer=gentle?Math.max(smooth((contrast-.25)/.65),smooth(optional)):Math.max(smooth((contrast-.30)/.60),smooth(optional));
        if(buffer<=0)return raw;
        var result=new ArrayList<ProvinceInfluence>(raw.size()+1);
        // Merged neighbor weights can sum a fraction above one. Normalize here:
        // a fully open core must never pass a >1 weight to downstream profiles.
        double total=oldPlains+nonPlains;
        for(var w:raw)if(w.province()!=plains&&w.weight()*(1-buffer)>1e-14)result.add(new ProvinceInfluence(w.province(),Math.clamp(w.weight()*(1-buffer)/total,0,1)));
        result.add(new ProvinceInfluence(plains,Math.clamp((oldPlains+nonPlains*buffer)/total,0,1)));
        result.sort(Comparator.comparingDouble(ProvinceInfluence::weight).reversed());return List.copyOf(result);
    }
}
