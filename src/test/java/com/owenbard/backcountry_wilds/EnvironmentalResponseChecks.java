package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.terrain.fields.EnvironmentalResponse;
import com.owenbard.backcountry_wilds.terrain.fields.FieldContext;
import com.owenbard.backcountry_wilds.terrain.profiles.AdvancedTerrainProfile;
import java.util.List;

/** Analytical habitat responses at fixed climate; no registry, chunks, drainage graph or bootstrap. */
public final class EnvironmentalResponseChecks {
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    private static FieldContext terrain(double valley,double slope,double curvature,double erosion,double deposition,double exposure) {
        return new FieldContext(42,150,.6,.5,.25,valley,.2,.2,slope,curvature,.6,.8,24,erosion,deposition,.8,exposure,.65,.5);
    }
    public static void main(String[] args){run();}
    public static void run() {
        var divide=AdvancedTerrainProfile.divide();var red=AdvancedTerrainProfile.red();var granite=AdvancedTerrainProfile.granite();
        double moisture=.65,bank=.7;
        var exposed=terrain(.05,.7,-.02,20,.05,.95);
        var sheltered=terrain(.85,.12,.04,0,.8,.1);
        check(EnvironmentalResponse.canopyFactor(sheltered,divide,moisture,bank)>EnvironmentalResponse.canopyFactor(exposed,divide,moisture,bank)+.10,
            "Same climate does not favor sheltered valley canopy over eroded exposed slopes");
        check(EnvironmentalResponse.understoryAddition(sheltered,divide,moisture,bank)>EnvironmentalResponse.understoryAddition(exposed,divide,moisture,bank)+.03,
            "Same climate does not favor sheltered depositional valley understory");

        var concave=terrain(.8,.1,.05,0,.1,.2);var convex=terrain(.8,.1,-.05,0,.1,.2);
        check(EnvironmentalResponse.understoryAddition(concave,red,moisture,bank)>EnvironmentalResponse.understoryAddition(convex,red,moisture,bank)+.02,
            "Concave shelter does not deepen understory independently of moisture");
        check(EnvironmentalResponse.understoryAddition(concave,red,moisture,.9)>EnvironmentalResponse.understoryAddition(concave,red,moisture,0)+.02,
            "Accepted bank moisture does not strengthen riparian understory");
        check(EnvironmentalResponse.canopyFactor(concave,red,moisture,.9)>EnvironmentalResponse.canopyFactor(concave,red,moisture,0),
            "Riparian bank input does not support low-gradient sheltered canopy");

        var deposited=terrain(.8,.15,.04,0,2,.2);var undeveloped=terrain(.8,.15,.04,0,.1,.2);
        check(EnvironmentalResponse.soilDepthAddition(deposited,divide,.15)==1&&EnvironmentalResponse.soilDepthAddition(undeveloped,divide,.15)==0,
            "Soil depth ignores shallow depositional terrain");
        check(EnvironmentalResponse.soilDepthAddition(deposited,divide,.35)==0,
            "Deposited soils thicken steep exposed surfaces");
        check(EnvironmentalResponse.understoryAddition(deposited,red,moisture,bank)>EnvironmentalResponse.understoryAddition(undeveloped,red,moisture,bank),
            "Deposited material does not improve low-slope understory");
        check(EnvironmentalResponse.rockClusterBias(deposited,red)>EnvironmentalResponse.rockClusterBias(undeveloped,red),
            "Fluvial deposition does not favor transported rock clusters");

        var eroded=terrain(.05,.7,-.02,45,0,.95);var intact=terrain(.05,.7,-.02,0,0,.95);
        check(EnvironmentalResponse.canopyFactor(eroded,divide,moisture,bank)<EnvironmentalResponse.canopyFactor(intact,divide,moisture,bank),
            "Erosion does not reduce canopy at fixed exposure and climate");
        check(EnvironmentalResponse.understoryAddition(eroded,red,moisture,bank)<EnvironmentalResponse.understoryAddition(intact,red,moisture,bank),
            "Erosion does not reduce established understory");
        check(EnvironmentalResponse.rockClusterBias(eroded,granite)>EnvironmentalResponse.rockClusterBias(intact,granite),
            "Eroded resistant geology does not expose more rocks");

        check(EnvironmentalResponse.canopyFactor(intact,divide,.25,bank)<EnvironmentalResponse.canopyFactor(intact,red,.25,bank),
            "Glacial exposed Divide and dry Red profiles have identical canopy responses");
        check(EnvironmentalResponse.understoryAddition(concave,red,moisture,bank)>EnvironmentalResponse.understoryAddition(concave,divide,moisture,bank),
            "Fluvial profile controls do not distinguish riparian understory");
        check(EnvironmentalResponse.rockClusterBias(eroded,granite)>EnvironmentalResponse.rockClusterBias(eroded,red),
            "Geological resistance does not distinguish exposed Granite and Red rock fields");

        var profiles=List.of(divide,red,granite,AdvancedTerrainProfile.northern(),AdvancedTerrainProfile.tropical(),AdvancedTerrainProfile.cascade(),AdvancedTerrainProfile.meadow(),AdvancedTerrainProfile.disabled());
        int samples=0;
        for(var profile:profiles)for(double valley:new double[]{0,.5,1})for(double slope:new double[]{0,.2,.8,1.5})
            for(double erosion:new double[]{0,15,45})for(double deposition:new double[]{0,.1,4})for(double wetness:new double[]{0,.5,1}) {
                var context=terrain(valley,slope,.03,erosion,deposition,.8);
                double canopy=EnvironmentalResponse.canopyFactor(context,profile,wetness,.8);
                double understory=EnvironmentalResponse.understoryAddition(context,profile,wetness,.8);
                double rocks=EnvironmentalResponse.rockClusterBias(context,profile);
                int soils=EnvironmentalResponse.soilDepthAddition(context,profile,slope);
                check(Double.isFinite(canopy)&&canopy>=.55&&canopy<=1.08,"Canopy response exceeds restrained ecological envelope");
                check(Double.isFinite(understory)&&understory>=-.06000001&&understory<=.15800001,"Understory response exceeds supported habitat envelope");
                check(Double.isFinite(rocks)&&rocks>=0&&rocks<=.17000001,"Rock response exceeds bounded probability bias");
                check(soils==0||soils==1,"Soil response adds unsupported depth");
                check(Double.doubleToLongBits(canopy)==Double.doubleToLongBits(EnvironmentalResponse.canopyFactor(context,profile,wetness,.8)),"Environmental response depends on mutable sampling order");
                if(!profile.enabled())check(canopy==1&&understory==0&&rocks==0&&soils==0,"Disabled advanced profile changes legacy ecology");
                samples++;
            }
        System.out.println("PASS environmental responses: "+samples+" analytical habitats; fixed-climate exposure/shelter/deposition/riparian and province contrasts");
    }
}
