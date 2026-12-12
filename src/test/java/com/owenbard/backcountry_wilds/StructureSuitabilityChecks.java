package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.structure.TerrainSuitability;
import com.owenbard.backcountry_wilds.structure.TerrainSuitability.*;

final class StructureSuitabilityChecks {
    static void run() {
        var flat=new Profile(18,36,.65,.08,2,18,256);
        var rugged=new Profile(42,180,1.6,.3,3,30,256);
        var high=TerrainSuitability.evaluate(-80,-80,80,80,flat,(x,z)->new Point(310,.02,0,false,true));
        NorthernChecks.check(high.accepted(),"Broad high plateau rejected");
        var gentleSteps=TerrainSuitability.evaluate(0,0,3,3,flat,(x,z)->new Point(100+(x>=2?1:0),.08,0,false,true));
        NorthernChecks.check(gentleSteps.accepted(),"Integer block-height step falsely classified as steep footprint");
        NorthernChecks.check(!TerrainSuitability.evaluate(0,0,1,1,flat,(x,z)->new Point(x==0?100:105,0,0,false,true)).accepted(),"Quantization allowance masked an abrupt five-block cut");
        var cliff=TerrainSuitability.evaluate(-80,-80,80,80,flat,(x,z)->new Point(x<0?110:215,2,0,false,true));
        NorthernChecks.check(!cliff.accepted(),"Village cliff placement accepted");
        NorthernChecks.check(!TerrainSuitability.evaluate(0,0,32,32,flat,(x,z)->new Point(90,0,12,false,true)).accepted(),"Deep water accepted");
        NorthernChecks.check(!TerrainSuitability.evaluate(0,0,32,32,flat,(x,z)->new Point(90,0,0,true,true)).accepted(),"Lava accepted");
        NorthernChecks.check(!TerrainSuitability.evaluate(0,0,32,32,flat,(x,z)->new Point(90,0,0,false,false)).accepted(),"Unsupported arch footprint accepted");
        var terrain=(Sampler)(x,z)->new Point(100+x*.3,.3,0,false,true);
        NorthernChecks.check(!TerrainSuitability.evaluate(0,0,100,100,flat,terrain).accepted(),"Flat complex tolerated hillside");
        NorthernChecks.check(TerrainSuitability.evaluate(0,0,100,100,rugged,terrain).accepted(),"Rugged ruin too restricted");
        var huge=TerrainSuitability.evaluate(-100000,-100000,100000,100000,flat,(x,z)->new Point(180,0,0,false,true));
        NorthernChecks.check(huge.samples()>=9&&huge.samples()<=256,"Unbounded or single-point footprint sampling "+huge.samples());
        System.out.println("PASS: elevated plateau, cliff, deep water, lava, unsupported footprint, category tolerances, bounded statistics");
    }
}
