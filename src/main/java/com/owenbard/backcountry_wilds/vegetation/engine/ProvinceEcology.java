package com.owenbard.backcountry_wilds.vegetation.engine;

import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.province.engine.*;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
import java.util.*;

/** Forest collars share province geography; their coarse vertices are continuous across chunks.
 * A mountain's native forest extends into its approach before a foreign ecosystem takes over. */
public final class ProvinceEcology {
    private final ProvinceEngine provinces;
    private final boolean enabled;
    private final BoundedCache<double[]> vertices=new BoundedCache<>(2048);
    private final BoundedCache<List<ProvinceInfluence>> columns=new BoundedCache<>(4096);
    public ProvinceEcology(ProvinceEngine provinces,boolean enabled){this.provinces=provinces;this.enabled=enabled;}
    private static boolean mountain(ProvinceInfluence w){return w.province().terrain().style()==TerrainStyle.NORTHERN_DIVIDE||w.province().terrain().style()==TerrainStyle.GRANITE_MOUNTAINS||w.province().terrain().style()==TerrainStyle.CASCADE_MOUNTAINS;}
    public List<ProvinceInfluence> influencesAt(int x,int z){
        if(!enabled||provinces.registeredProvinces().size()==1)return provinces.weightedInfluencesAt(x,z);
        return columns.get(x,z,k->{
            int gx=Math.floorDiv(x,64),gz=Math.floorDiv(z,64);double u=Math.floorMod(x,64)/64.0,v=Math.floorMod(z,64)/64.0;
            var a=vertex(gx,gz);var b=vertex(gx+1,gz);var c=vertex(gx,gz+1);var d=vertex(gx+1,gz+1);
            var out=new ArrayList<ProvinceInfluence>();var definitions=provinces.registeredProvinces();
            for(int i=0;i<a.length;i++){
                double weight=(a[i]*(1-u)+b[i]*u)*(1-v)+(c[i]*(1-u)+d[i]*u)*v;
                if(weight>1e-12)out.add(new ProvinceInfluence(definitions.get(i),weight));
            }
            if(provinces.layoutRevision()>=5){
                var plain=definitions.stream().filter(p->p.terrain().style()==TerrainStyle.MEADOW_PLAINS).findFirst().orElse(null);
                if(plain!=null){double original=provinces.influenceAt(x,z,TerrainStyle.MEADOW_PLAINS),interpolated=0;
                    for(var w:out)if(w.province()==plain)interpolated+=w.weight();
                    if(original>interpolated){
                        // Coarse forest-collar interpolation must respect an exact open
                        // corridor, including its narrow organic edges and junctions.
                        double scale=(1-original)/Math.max(1e-12,1-interpolated);
                        var open=new ArrayList<ProvinceInfluence>();for(var w:out)if(w.province()!=plain&&w.weight()*scale>1e-12)open.add(new ProvinceInfluence(w.province(),w.weight()*scale));
                        open.add(new ProvinceInfluence(plain,original));out=open;
                    }
                }
            }
            out.sort(Comparator.comparingDouble(ProvinceInfluence::weight).reversed());return List.copyOf(out);
        });
    }
    private double[] vertex(int gx,int gz){return vertices.get(gx,gz,k->{
        int x=gx*64,z=gz*64;var definitions=provinces.registeredProvinces();var raw=provinces.weightedInfluencesAt(x,z);
        double[] original=new double[definitions.size()],result=new double[definitions.size()];double oldMountain=0,newMountain=0;
        for(var w:raw){int i=definitions.indexOf(w.province());original[i]=w.weight();if(mountain(w))oldMountain+=w.weight();}
        if(oldMountain>=1-1e-12)return original;
        for(int i=0;i<definitions.size();i++) {
            var p=definitions.get(i);if(!mountain(new ProvinceInfluence(p,1)))continue;
            double nearby=original[i];
            for(int[] o:new int[][]{{640,0},{-640,0},{0,640},{0,-640},{452,452},{452,-452},{-452,452},{-452,-452}})
                for(var w:provinces.weightedInfluencesAt(x+o[0],z+o[1]))if(w.province()==p)nearby=Math.max(nearby,w.weight());
            double expansion=.86;
            if(provinces.layoutRevision()>=5){double grass=0;for(var w:raw)if(w.province().terrain().style()==TerrainStyle.MEADOW_PLAINS)grass+=w.weight();double t=Math.clamp((grass-.15)/.65,0,1);expansion*=1-t*t*(3-2*t);}
            result[i]=original[i]+expansion*(nearby-original[i]);newMountain+=result[i];
        }
        double normalizer=newMountain>1?1/newMountain:1,otherScale=newMountain>=1?0:(1-newMountain)/(1-oldMountain);
        for(int i=0;i<result.length;i++)result[i]=mountain(new ProvinceInfluence(definitions.get(i),1))?result[i]*normalizer:original[i]*otherScale;
        return result;
    });}
    public double influenceAt(int x,int z,TerrainStyle style){double sum=0;for(var w:influencesAt(x,z))if(w.province().terrain().style()==style)sum+=w.weight();return sum;}
}
