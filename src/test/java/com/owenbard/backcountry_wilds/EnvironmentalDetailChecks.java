package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.environment.detail.*;
import java.util.*;

/** Standalone model checks, also invoked by the engine regression suite. */
public final class EnvironmentalDetailChecks {
    public static void main(String[] args) { run(); }
    private static void check(boolean value,String message) { if(!value)throw new AssertionError(message); }
    private static DetailPlacementContext context(int x,int z,boolean wet,boolean allowed,int height,double forest) {
        return new DetailPlacementContext(x,height,z,Map.of("great_northern_forest",1.0),.28,.03,12,.4,.3,.73,forest,32,.7,.6,.3,wet,true,allowed);
    }
    private static DetailPlacementContext habitat(double slope,double curvature,double erosion,double moisture,double forest,double bank) {
        return new DetailPlacementContext(0,250,0,Map.of("northern_divide",1.0),slope,curvature,erosion,.4,.3,moisture,forest,32,bank,.6,.3,false,true,true,1);
    }
    private static Set<DetailGeometry.Voxel> voxels(DetailCandidatePlanner planner,int minX,int minZ,int maxX,int maxZ,
                                                  boolean water,boolean vegetation) {
        var out=new HashSet<DetailGeometry.Voxel>();
        for(var candidate:planner.candidates(minX,minZ,maxX,maxZ))
            DetailGeometry.emit(candidate,minX,minZ,maxX,maxZ,(x,z)->new DetailGeometry.Column(150,water,vegetation),out::add);
        return out;
    }
    public static void run() {
        var registry=DetailPieceRegistry.load();
        check(registry.pieces().stream().anyMatch(p->p.scale()==DetailPiece.Scale.LARGE&&p.reach()>=38),"Missing bounded large natural rock fields");
        check(registry.pieces().size()>=64,"Proof library must retain initial 64 compositions");
        for(var category:DetailPiece.Category.values())
            check(registry.pieces().stream().filter(p->p.category()==category).count()>=8,"Expected at least eight authored "+category+" compositions");
        check(registry.profiles().keySet().equals(Set.of("granite_highlands","northern_divide","great_northern_forest","red_canyon_country","tropical_archipelago","meadow_plains","cascade_wilderness")),"Detail profiles must cover all seven registered provinces");
        check(new HashSet<>(registry.profiles().values().stream().map(DetailPieceRegistry.Profile::categories).toList()).size()==7,"Province pools lost distinct vocabulary");
        try { registry.pieces().clear(); throw new AssertionError("Mutable library"); } catch(UnsupportedOperationException expected) {}
        var footprints=new HashSet<List<DetailPiece.Component>>();
        for(var piece:registry.pieces()) {
            check(piece.reach()<=48&&piece.reach()>0,"Unbounded footprint "+piece.id());
            check(footprints.add(piece.components()),"Duplicate composition "+piece.id());
            check(context(0,0,true,true,150,.55).rejection(piece).equals("fluid column"),"Wet anchor admitted "+piece.id());
            if(piece.liveCover())check(context(0,0,false,false,280,.55).rejection(piece).equals("above vegetation limit"),"Alpine cover admitted "+piece.id());
            if(piece.rules().requiresWater()) {
                var dry=new DetailPlacementContext(0,150,0,Map.of("great_northern_forest",1.0),.28,.03,12,.4,.3,.73,.55,32,.7,.6,.3,false,false,true);
                check(dry.rejection(piece).equals("no actual water nearby"),"Fake drainage admitted riparian piece");
            }
        }
        for(int rotation=0;rotation<4;rotation++)for(boolean mirror:new boolean[]{false,true}) {
            var t=new DetailTransform(rotation,mirror,2);var transformed=new HashSet<DetailTransform.Point>();
            for(int x=-7;x<=7;x++)for(int z=-5;z<=5;z++) {
                var point=t.apply(x,z);check(point.x()*point.x()+point.z()*point.z()==x*x+z*z,"Transform changed distance");
                check(transformed.add(point),"Transform aliases local coordinates");
            }
        }
        var fern=registry.pieces().stream().filter(p->p.id().equals("fern_hollow")).findFirst().orElseThrow();
        check(habitat(.28,.03,12,.73,.55,.7).rejection(fern).isEmpty(),"Sheltered moist forest hollow rejects fern composition");
        check(habitat(.28,-.08,12,.73,.55,.7).rejection(fern).equals("curvature"),"Fern hollow ignores convex terrain");
        check(habitat(.28,.03,12,.15,.55,.7).rejection(fern).equals("moisture"),"Fern hollow ignores dry climate");
        check(habitat(.9,.03,12,.73,.55,.7).rejection(fern).equals("slope"),"Fern hollow ignores steep terrain");
        check(habitat(.28,.03,12,.73,0,.7).rejection(fern).equals("forest"),"Forest understory ignores canopy suitability");
        var talus=registry.pieces().stream().filter(p->p.id().equals("cliff_toe")).findFirst().orElseThrow();
        check(habitat(.4,.03,12,.73,.10,.7).rejection(talus).isEmpty(),"Eroded slope rejects talus");
        check(habitat(.4,.03,0,.73,.10,.7).rejection(talus).equals("erosion"),"Talus ignores erosion");
        var cliffAbsent=new DetailPlacementContext(0,250,0,Map.of("northern_divide",1.0),.4,.03,12,.4,.3,.73,.1,32,.7,.6,.3,false,true,true,0);
        check(cliffAbsent.rejection(talus).equals("no measured cliff upslope"),"Cliff debris uses erosion alone without an actual upslope cliff");
        check(registry.pieces().stream().filter(p->p.category()==DetailPiece.Category.FOREST_FLOOR).allMatch(p->registry.poolWeight(p,Map.of("red_canyon_country",1.0))==0),"Northern floor recipes leak into the canyon pool");
        var tropicalRock=registry.pieces().stream().filter(p->p.id().equals("tropical_lush_rock_pocket")).findFirst().orElseThrow();
        check(registry.poolWeight(tropicalRock,Map.of("tropical_archipelago",1.0))>0&&registry.poolWeight(tropicalRock,Map.of("great_northern_forest",1.0))==0,"Lush tropical composition has no distinct habitat pool");
        check(registry.pieces().stream().flatMap(p->p.components().stream()).filter(c->c.shape()==DetailPiece.Shape.PATCH&&(c.material()==DetailPiece.Material.SOIL||c.material()==DetailPiece.Material.MOSS))
            .allMatch(c->c.rx()<=2&&c.rz()<=2),"Large soil or moss disks returned");
        check(registry.pieces().stream().filter(p->p.scale()==DetailPiece.Scale.LARGE).count()==4,"Expected four bounded large natural fields");
        check(DetailCandidatePlanner.scaleBudget(DetailPiece.Scale.LARGE)<DetailCandidatePlanner.scaleBudget(DetailPiece.Scale.MEDIUM)*.35,"Large scale budget is not rare");
        largeFieldChecks(registry);
        var riparian=registry.pieces().stream().filter(p->p.id().equals("gravel_crescent")).findFirst().orElseThrow();
        check(habitat(.28,.03,12,.73,.55,0).rejection(riparian).equals("bank moisture"),"Riparian bank piece ignores accepted hydrology bank");
        var planner=new DetailCandidatePlanner(97531,registry,(x,z)->context(x,z,false,true,150,.55));
        var all=planner.candidates(-96,-96,95,95);
        check(all.size()>6,"No meaningful northern detail density: "+all.size());
        check(all.stream().map(c->c.piece().category()).distinct().count()>=4,"Detail candidates use fewer than four northern families");
        var whole=voxels(planner,-96,-96,95,95,false,true);check(whole.size()>300,"Library produces no substantial geometry");
        var partitioned=new HashSet<DetailGeometry.Voxel>();
        // Reverse order across negative coordinates exercises both cache eviction and border clipping.
        for(int cz=5;cz>=-6;cz--)for(int cx=5;cx>=-6;cx--)partitioned.addAll(voxels(planner,cx*16,cz*16,cx*16+15,cz*16+15,false,true));
        check(whole.equals(partitioned),"Chunk partition truncates/changes detail geometry");
        var cold=new DetailCandidatePlanner(97531,registry,(x,z)->context(x,z,false,true,150,.55));
        for(int z=65;z>=-65;z--)for(int x=-2;x<=2;x++)cold.inspectCell(x,z);
        check(all.equals(cold.candidates(-96,-96,95,95)),"Detail placements depend on request order or cache lifetime");
        int[] calls={0};var bounded=new DetailCandidatePlanner(97531,registry,(x,z)->{calls[0]++;return context(x,z,false,true,150,.55);});
        bounded.candidates(-16,-16,-1,-1);check(calls[0]<=160,"Cold chunk candidate pass exceeds bounded sampling budget: "+calls[0]);
        int before=calls[0];bounded.candidates(-16,-16,-1,-1);check(calls[0]==before,"Warm chunk repeats terrain context sampling");
        for(var a:all)for(var b:all)if(a!=b) {
            long dx=(long)a.x()-b.x(),dz=(long)a.z()-b.z();int spacing=Math.max(Math.max(a.piece().minimumSpacing(),b.piece().minimumSpacing()),a.piece().reach()+b.piece().reach()+2);
            check(dx*dx+dz*dz>=(long)spacing*spacing,"Accepted pieces violate spacing");
        }
        check(voxels(planner,-96,-96,95,95,true,true).isEmpty(),"Geometry replaces fluid columns");
        check(voxels(planner,-96,-96,95,95,false,false).stream().noneMatch(v->v.material()==DetailPiece.Material.FERN||v.material()==DetailPiece.Material.SHRUB||v.material()==DetailPiece.Material.MOSS||v.material()==DetailPiece.Material.LITTER),"Geometry emits live cover above alpine limit");
        check(registry.pieces().stream().filter(p->p.category()==DetailPiece.Category.FOREST_FLOOR).allMatch(p->p.components().stream().anyMatch(c->c.material()==DetailPiece.Material.LITTER)),"Temperate forest compositions have no leaf litter");
        var forward=new LinkedHashMap<String,Double>();forward.put("granite_highlands",.5);forward.put("red_canyon_country",.5);
        var reverse=new LinkedHashMap<String,Double>();reverse.put("red_canyon_country",.5);reverse.put("granite_highlands",.5);
        int granite=0;for(long salt=0;salt<4096;salt++) {
            String selected=DetailPiece.weightedProvince(forward,salt);if(selected.equals("granite_highlands"))granite++;
            check(selected.equals(DetailPiece.weightedProvince(reverse,salt)),"Palette selection depends on map iteration order");
        }
        check(granite>1800&&granite<2300,"Mixed province palettes collapse to a dominant-province switch");
        double min=1,max=0;for(int x=-1600;x<1600;x+=64){double density=planner.regionalDensityAt(x,91);min=Math.min(min,density);max=Math.max(max,density);}
        check(max-min>.25,"Detail density lacks regional clustering");
        var sample=registry.pieces().getFirst();double endpoint=registry.poolWeight(sample,Map.of("granite_highlands",1.0));
        check(Math.abs(registry.poolWeight(sample,Map.of("granite_highlands",.5,"red_canyon_country",.5))-(endpoint+registry.poolWeight(sample,Map.of("red_canyon_country",1.0)))*.5)<1e-9,"Province pool blending discontinuous");
        System.out.println("Environmental detail: "+registry.pieces().size()+" validated compositions, "+all.size()+" accepted candidates, "+whole.size()+" voxels; cold chunk "+calls[0]+" context calls; transforms, spacing, clustering, cache determinism, negative chunk partition, alpine and fluids passed");
    }
    private static void largeFieldChecks(DetailPieceRegistry registry) {
        for(var piece:registry.pieces())if(piece.scale()==DetailPiece.Scale.LARGE) {
            var c=new DetailPlacementContext(-3,300,5,Map.of("northern_divide",1.0),.3,.03,18,.4,.6,.6,0,32,.7,.6,.3,false,true,false,1);
            var candidate=new DetailCandidatePlanner.Candidate(-1,0,-3,5,98173,piece,new DetailTransform(1,true,1),c,"");
            java.util.function.BiFunction<Integer,Integer,DetailGeometry.Column> surface=(x,z)->new DetailGeometry.Column(300+Math.floorDiv(x,8),x>=0&&x<=2,false);
            var whole=new HashSet<DetailGeometry.Voxel>();DetailGeometry.emit(candidate,-64,-64,63,63,surface,whole::add);
            var chunks=new HashSet<DetailGeometry.Voxel>();
            for(int z=3;z>=-4;z--)for(int x=3;x>=-4;x--)DetailGeometry.emit(candidate,x*16,z*16,x*16+15,z*16+15,surface,chunks::add);
            check(whole.equals(chunks),"Large field changes with chunk partition: "+piece.id());
            check(whole.size()>150,"Large field has no substantial authored geometry: "+piece.id());
            check(whole.stream().noneMatch(v->v.x()>=0&&v.x()<=2),"Large field replaces actual water corridor");
            check(whole.stream().allMatch(v->v.material()==DetailPiece.Material.ROCK||v.material()==DetailPiece.Material.GRAVEL),"Large rock field emits alpine vegetation/soil");
        }
        int large=0,total=0;
        for(long seed=5;seed<9;seed++) {
            var planner=new DetailCandidatePlanner(seed,registry,(x,z)->new DetailPlacementContext(x,310,z,Map.of("northern_divide",1.0),.3,.03,18,.4,.6,.6,0,32,.7,.6,.3,false,true,false,1));
            for(var candidate:planner.candidates(-256,-256,255,255)){total++;if(candidate.piece().scale()==DetailPiece.Scale.LARGE)large++;}
        }
        check(large>0&&large*8<total,"Natural large candidates absent or no longer rare: "+large+" / "+total);
    }
}
