package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.vegetation.engine.*;
import java.util.*;

/** Checks actual per-species placement probabilities, including thin edges and rare outliers. */
public final class OrganicFlowerChecks {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args){run();}
    public static void run() {
        for(long seed:new long[]{42,8675309,-271828}) {
            var field=new WildflowerCommunityField(seed);double edge=0,other=0;int edges=0,others=0,cores=0,gaps=0;double maximum=0;String maxAt="";
            Map<String,WildflowerCommunityField.Sample> samples=new LinkedHashMap<>();
            for(int z=-224;z<=224;z+=14)for(int x=-448;x<448;x++) {
                var a=field.sampleAt(x,z);var b=field.sampleAt(x+1,z);double delta=delta(a,b);if(delta>maximum){maximum=delta;maxAt=x+","+z+" cluster="+a.clusterStrength()+"/"+b.clusterStrength();}
                if(Math.floorMod(x+1,64)==0||Math.floorMod(x+1,56)==0||Math.floorMod(x+1,16)==0){edge+=delta;edges++;}else{other+=delta;others++;}
                if(a.clusterStrength()>.8&&a.speciesWeights().stream().mapToDouble(WildflowerCommunityField.SpeciesWeight::weight).max().orElse(0)>.70)cores++;
                if(a.clusterStrength()<.15)gaps++;
                check(a.outlierStrength()>0&&a.outlierStrength()<.03,"Flower outliers disappeared or dominate communities");
                if(x%64==0&&z%28==0)samples.put(x+":"+z,a);
            }
            check(maximum<.06,"Abrupt flower probability boundary, including negative cells: "+maximum+" at="+maxAt);
            check(edge/edges<other/others*2+.002,"Flower boundaries still expose 16/56-block grids");
            check(cores>200&&gaps>1000,"Missing coherent dominant cores or irregular open gaps: "+cores+"/"+gaps);
            var reverse=new ArrayList<>(samples.keySet());Collections.reverse(reverse);
            for(int i=0;i<4000;i++)field.sampleAt(i*61,-i*97);
            for(var key:reverse){var xy=key.split(":");check(samples.get(key).equals(field.sampleAt(Integer.parseInt(xy[0]),Integer.parseInt(xy[1]))),"Flower weights depend on query/cache order");}
            System.out.println("ORGANIC FLOWERS seed="+seed+" maxPlacementDelta="+maximum+" cores="+cores+" gaps="+gaps);
        }
    }
    private static double delta(WildflowerCommunityField.Sample a,WildflowerCommunityField.Sample b) {
        double[] weights=new double[WildflowerSpecies.values().length];for(var v:a.speciesWeights())weights[v.species().ordinal()]+=v.weight()*(.28*a.clusterStrength()+a.outlierStrength());for(var v:b.speciesWeights())weights[v.species().ordinal()]-=v.weight()*(.28*b.clusterStrength()+b.outlierStrength());
        return Arrays.stream(weights).map(Math::abs).sum();
    }
}
