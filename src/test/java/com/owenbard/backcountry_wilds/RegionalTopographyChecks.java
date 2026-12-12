package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.terrain.detail.*;
import java.util.*;

final class RegionalTopographyChecks {
    static void run() {
        // A hand-defined plane: the only downhill cardinal direction is west.
        var plane=new RegionalTopography(42,(x,z)->200+x*.1);
        var link=plane.linkAt(0,0);
        TerrainUpgradeChecks.check(link.end().height()<link.start().height(),"Drainage climbs an analytic plane");
        TerrainUpgradeChecks.check(link.end().gx()<link.start().gx(),"Plane drainage travels sideways");
        TerrainUpgradeChecks.check(plane.accumulationAt(0,0)>1,"Upstream terrain contributes no runoff");
        // A V valley has convergence from both sides, unlike a plane with parallel drainage.
        var valley=new RegionalTopography(42,(x,z)->200+x*.04+Math.abs(z)*.3);
        double valleyFlow=valley.accumulationAt(0,0),hillFlow=valley.accumulationAt(0,8);
        TerrainUpgradeChecks.check(valleyFlow>hillFlow,"Tributary convergence has no accumulation hierarchy");
        var flat=new RegionalTopography(42,(x,z)->100);
        TerrainUpgradeChecks.check(flat.linkAt(0,0).sink(),"Flat terrain invents flowing channels");
        for(int x:new int[]{-1025,-1024,-65,-64,-1,0,1,63,64,1023,1024}) {
            var expected=valley.sampleAt(x,-65);
            var reverse=new RegionalTopography(42,(a,b)->200+a*.04+Math.abs(b)*.3);
            reverse.sampleAt(x+5000,5000);
            TerrainUpgradeChecks.check(expected.equals(reverse.sampleAt(x,-65)),"Cache/page/generation-order changed fields");
            TerrainUpgradeChecks.check(expected.equals(java.util.concurrent.CompletableFuture.supplyAsync(()->valley.sampleAt(x,-65)).join()),"Thread-dependent fields");
        }
        var quiet=TerrainDetailProfile.quiet();
        // Force node, link and runoff eviction; a distant warm cache is not an eviction test.
        var beforeEviction=plane.sampleAt(-65,63);
        var nodeBefore=plane.nodeAt(-2,0);var linkBefore=plane.linkAt(-2,0);int runoffBefore=plane.accumulationAt(-2,0);
        for(int i=0;i<40000;i++)plane.nodeAt(i*2,700);
        for(int i=0;i<9000;i++)plane.accumulationAt(i*3,900);
        TerrainUpgradeChecks.check(nodeBefore.equals(plane.nodeAt(-2,0))&&linkBefore.equals(plane.linkAt(-2,0))
            &&runoffBefore==plane.accumulationAt(-2,0),"Recomputed graph changed after node/link/runoff eviction");
        TerrainUpgradeChecks.check(beforeEviction.equals(plane.sampleAt(-65,63)),"Fields changed after cache eviction");
        var executor=java.util.concurrent.Executors.newFixedThreadPool(4);
        try {
            var cold=new RegionalTopography(42,(x,z)->200+x*.04+Math.abs(z)*.3);
            var jobs=new ArrayList<java.util.concurrent.Future<RegionalTopography.Drainage>>();
            for(int i=0;i<4;i++)jobs.add(executor.submit(()->cold.sampleAt(-1025,63)));
            var target=valley.sampleAt(-1025,63);
            for(var job:jobs)TerrainUpgradeChecks.check(target.equals(job.get()),"Concurrent cold workers disagree");
        }catch(Exception failure){throw new AssertionError("Cold-worker verification failed",failure);}finally{executor.shutdown();}
        try{new DetailBand(DetailBand.Purpose.RIDGE,Double.NaN,1);throw new AssertionError("NaN wavelength accepted");}catch(IllegalArgumentException expected){}
        try{TerrainDetailProfile.blend(List.of(new TerrainDetailProfile.Weighted(quiet,Double.NaN)));throw new AssertionError("NaN weight accepted");}catch(IllegalArgumentException expected){}
        System.out.println("PASS regional downhill, confluence, flats, negative borders and parallel determinism; valley accumulation="+valleyFlow+" hillside="+hillFlow);
    }
}
