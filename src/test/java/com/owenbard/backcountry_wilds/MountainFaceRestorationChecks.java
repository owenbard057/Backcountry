package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import com.owenbard.backcountry_wilds.terrain.detail.TerrainLandform;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
import com.owenbard.backcountry_wilds.terrain.density.AdvancedDensity;
import java.util.Map;
import net.minecraft.world.level.block.Blocks;

/** Exercises the surface consumer, not merely a continuous density-noise amplitude. */
public final class MountainFaceRestorationChecks {
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    private static WorldgenContext ramp(long seed,int revision,int environment,double grade,boolean small) {
        TerrainLandform field=(x,z)->new TerrainLandform.Sample(small?210+(x>=0?12:0):
            Math.clamp(250+x*grade,100,420),.6,.85,0,0);
        return new WorldgenContext(seed,"granite_highlands",null,2,environment,revision,
            Map.of("backcountry_wilds:granite_highlands",field));
    }
    public static void run()throws Exception {
        String layers=System.getProperty("backcountry_wilds.terrainLayers");
        System.setProperty("backcountry_wilds.terrainLayers","BASE");
        try {voxelCoverage();broadFaces();flankTransition();rootedFins();geologySpectra();} finally {
            if(layers==null)System.clearProperty("backcountry_wilds.terrainLayers");else System.setProperty("backcountry_wilds.terrainLayers",layers);
        }
        naturalFaceSurvey();
        graniteHostRock();
    }
    private static void graniteHostRock() {
        for(long seed:new long[]{42,8675309,-271828}) {
            var current=new WorldgenContext(seed,"granite_highlands",null,3,5,4);
            var retained=new WorldgenContext(seed,"granite_highlands",null,2,3,2);
            int dark=0,total=0,changed=0;var palette=new java.util.HashSet<net.minecraft.world.level.block.Block>();
            for(int x=-2048;x<=2048;x+=83)for(int z=-2048;z<=2048;z+=97)for(int y:new int[]{140,220,300}) {
                var state=current.surface.rockAt(x,y,z);palette.add(state.getBlock());total++;
                if(state.is(Blocks.DEEPSLATE)||state.is(Blocks.COBBLED_DEEPSLATE))dark++;
                if(!state.equals(retained.surface.rockAt(x,y,z)))changed++;
            }
            System.out.println("GRANITE HOST seed="+seed+" dark="+dark+" total="+total+" changed="+changed+" palette="+palette.size());
            check(dark<total*.04,"Granite faces still contain broad deepslate host-rock regions");
            check(palette.size()>=4&&changed>total*.025,"Granite host lost geological variation or retained the unrefined palette");
            // Pale granite must not globally recolor the other gray-rock families or old revisions.
            var oldGeology=new com.owenbard.backcountry_wilds.surface.engine.GrayStoneGeology(seed);
            for(String family:new String[]{"great_northern_forest","northern_divide"}) {
                var previous=new WorldgenContext(seed,family,null,2,3,2);var next=new WorldgenContext(seed,family,null,2,4,3);
                for(int x=-700;x<=700;x+=137)check(previous.surface.rockAt(x,220,87).equals(next.surface.rockAt(x,220,87)),"Pale granite leaked into another province");
            }
            for(int x=-700;x<=700;x+=137)check(retained.surface.rockAt(x,220,87).equals(oldGeology.rockAt(x,220,87,false)),"Saved Granite geology changed");
        }
    }
    private static void broadFaces() {
        int oldVoids=0,newVoids=0,changedVertical=0,protectedBlocks=0;
        for(long seed:new long[]{42,99})for(double grade:new double[]{.65,.9}) {
            var old=ramp(seed,2,3,grade,false);var current=ramp(seed,3,4,grade,false);
            for(int x=-24;x<=24;x+=2)for(int z=-24;z<=24;z+=3) {
                var c=current.surface.sampleAt(x,z);int h=c.water().bedY();
                boolean previous=false;
                for(int y=h-16;y<=h;y++) {
                    boolean cut=current.surface.cliffRecessAt(x,y,z);
                    if(old.surface.cliffRecessAt(x,y,z))oldVoids++;
                    if(cut)newVoids++;
                    if(y>h-16&&cut!=previous)changedVertical++;previous=cut;
                    if(y==h||y<=current.terrain.elevationAt(x-12,z)) {
                        check(!cut,"Erosion cut surface anchor or protected mountain core");protectedBlocks++;
                    }
                    if(c.water().wet()||current.hydrology.dryBankSealAt(x,z).contains(y))check(!cut,"Erosion perforated a fluid envelope");
                }
            }
        }
        System.out.println("MOUNTAIN FACE actual moderate slopes: old cavities="+oldVoids+" new="+newVoids+" vertical boundaries="+changedVertical+" protected="+protectedBlocks);
        check(oldVoids==0,"Legacy broad slope fixture changed");
        check(newVoids>40,"Broad mountain faces still reject actual three-dimensional fractures before density");
        check(changedVertical>40,"Mountain detail extrudes a flat two-dimensional skin");
    }
    private static void flankTransition()throws Exception {
        var mask=com.owenbard.backcountry_wilds.surface.engine.SurfaceEngine.class.getMethod("mountainFlankMaskAt",int.class,int.class);
        var chance=com.owenbard.backcountry_wilds.surface.engine.SurfaceEngine.class.getMethod("mountainRockProbabilityAt",int.class,int.class);
        var current=ramp(42,3,4,.65,false);var noEnvironment=ramp(42,3,3,.65,false);var old=ramp(42,2,3,.65,false);
        var localCliff=ramp(42,3,4,0,true);
        int grassInRock=0,rockInGrass=0,blendSamples=0;
        for(int x=-110;x<=85;x+=3)for(int z=-36;z<=36;z+=3) {
            double m=(double)mask.invoke(current.surface,x,z),p=(double)chance.invoke(current.surface,x,z);
            check(Double.isFinite(m)&&m>=0&&m<=1&&Double.isFinite(p)&&p>=0&&p<=1,"Nonfinite/unbounded flank masks");
            check((double)mask.invoke(old.surface,x,z)==0&&(double)mask.invoke(noEnvironment.surface,x,z)==0,"Flank speckles escaped saved revision gates");
            var c=current.surface.sampleAt(x,z);var baseline=noEnvironment.surface.sampleAt(x,z);
            if(!c.water().wet()&&!c.talus()&&m>.1&&p>.08&&p<.92) {
                blendSamples++;
                if(baseline.soilDepth()==0&&c.top().is(Blocks.GRASS_BLOCK))grassInRock++;
                if(baseline.soilDepth()>0&&c.soilDepth()==0)rockInGrass++;
            }
            if(!current.vegetation.alpineEcology().allowsVegetationAt(x,c.water().bedY(),z))check(c.soilDepth()==0&&!c.top().is(Blocks.GRASS_BLOCK),"Flank blending put grass beyond alpine cutoff");
        }
        for(int x=-8;x<=8;x++)check((double)mask.invoke(localCliff.surface,x,0)==0,"Small isolated cliff edge was dithered");
        TerrainLandform embedded=(x,z)->new TerrainLandform.Sample(Math.clamp(235+x*.65,100,420)
            +(x>=0&&x<20&&Math.abs(z)<12?12:0),.6,.85,0,0);
        var embeddedOld=new WorldgenContext(42,"granite_highlands",null,2,3,3,Map.of("backcountry_wilds:granite_highlands",embedded));
        var embeddedNew=new WorldgenContext(42,"granite_highlands",null,2,4,3,Map.of("backcountry_wilds:granite_highlands",embedded));
        for(int x=-3;x<=3;x++)for(int z=-3;z<=3;z+=3) {
            check((double)mask.invoke(embeddedNew.surface,x,z)==0,"Narrow cliff embedded in a mountain flank was dithered");
            var before=embeddedOld.surface.sampleAt(x,z);var after=embeddedNew.surface.sampleAt(x,z);
            check(before.top().equals(after.top())&&before.soilDepth()==after.soilDepth(),"Embedded small cliff lost its crisp material edge");
        }
        System.out.println("MOUNTAIN FLANK blend columns="+blendSamples+" grass-in-rock="+grassInRock+" rock-in-grass="+rockInGrass);
        check(blendSamples>50&&grassInRock>5&&rockInGrass>5,"Broad flanks need both stone into grass and grass into stone");
    }
    private static void rootedFins() {
        TerrainLandform fin=(x,z)->new TerrainLandform.Sample(Math.abs(x)<=2?275:210,.6,.85,0,0);
        var current=new WorldgenContext(42,"granite_highlands",null,2,4,3,Map.of("backcountry_wilds:granite_highlands",fin));
        for(int x=-2;x<=2;x++)for(int z=-8;z<=8;z+=2)for(int y=215;y<=275;y++)
            check(!current.surface.cliffRecessAt(x,y,z),"Opposing face erosion severed a narrow rock fin");
    }
    private static void geologySpectra()throws Exception {
        var density=new AdvancedDensity(42);double granite=0,divide=0,northern=0;
        for(int x=-90;x<=90;x+=3)for(int y=100;y<=380;y+=7) {
            double g=density.mountainSkinDepth(x,y,-x,.85,.85,12,.8,TerrainStyle.GRANITE_MOUNTAINS);
            double d=density.mountainSkinDepth(x,y,-x,.85,.85,12,.8,TerrainStyle.NORTHERN_DIVIDE);
            double n=density.mountainSkinDepth(x,y,-x,.85,.85,12,.8,TerrainStyle.NORTHERN_FOREST);
            check(g>=0&&g<=3.4&&d>=0&&d<=5.5&&n>=0&&n<=1.8,"Province skin exceeded its shell budget");
            check(density.mountainSkinDepth(x,y,-x,0,.85,12,.8,TerrainStyle.NORTHERN_DIVIDE)==0,"Flat country acquired mountain joints");
            granite+=g;divide+=d;northern+=n;
        }
        check(divide>granite*1.4&&northern<granite*.75,"Province geology lost quieter granite/ancient northern and stronger Divide faces");
        AdvancedDensityChecks.run();
        System.out.println("MOUNTAIN GEOLOGY shell totals granite="+granite+" divide="+divide+" ancient northern="+northern);
    }
    private static void voxelCoverage() {
        var density=new AdvancedDensity(42);int graniteTwo=0,graniteThree=0,divideThree=0,northernOne=0,total=0;
        for(int x=-90;x<=90;x+=3)for(int y=100;y<=380;y+=7) {
            double g=density.mountainSkinDepth(x,y,-x,.85,.85,12,.92,TerrainStyle.GRANITE_MOUNTAINS);
            double d=density.mountainSkinDepth(x,y,-x,.85,.9,12,.82,TerrainStyle.NORTHERN_DIVIDE);
            double n=density.mountainSkinDepth(x,y,-x,.85,.2,12,.65,TerrainStyle.NORTHERN_FOREST);
            if(g>=2)graniteTwo++;if(g>=3)graniteThree++;if(d>=3)divideThree++;if(n>=1)northernOne++;total++;
        }
        System.out.println("MOUNTAIN VOXEL COVERAGE samples="+total+" graniteDepth2="+graniteTwo+" graniteDepth3="+graniteThree+
            " divideDepth3="+divideThree+" northernDepth1="+northernOne);
        check(graniteTwo>=250&&graniteThree>=100,"Clean granite joints are numerically varying but rarely cross actual voxel skin depths");
        check(divideThree>=500,"Divide geology rarely reaches a visible three-block rock recess");
        check(northernOne>=15,"Ancient northern profile suppresses every one-block joint before voxelization");
    }
    private record Site(int x,int z,double slope) {}
    /** Bounded natural census reports sparse samples honestly; controlled fixtures
     * above enforce visibility without requiring a seed to manufacture a cliff. */
    private static void naturalFaceSurvey()throws Exception {
        var surfaceType=com.owenbard.backcountry_wilds.surface.engine.SurfaceEngine.class;
        var originalAt=surfaceType.getDeclaredMethod("originalCliffAt",int.class,int.class);
        var currentAt=surfaceType.getDeclaredMethod("cliffAt",int.class,int.class);
        var cliffType=originalAt.getReturnType();
        var rawAt=surfaceType.getDeclaredMethod("rawRecessAt",cliffType,int.class,int.class,int.class);
        var spine=cliffType.getDeclaredMethod("spine");var top=cliffType.getDeclaredMethod("top");
        var edges=cliffType.getDeclaredMethod("edgeHeights");
        for(var method:new java.lang.reflect.Method[]{originalAt,currentAt,rawAt,spine,top,edges})method.setAccessible(true);
        for(long seed:new long[]{0,42})for(String mode:new String[]{"granite_highlands","northern_divide"}) {
            var world=new WorldgenContext(seed,mode,null,2,4,3);
            var sites=new java.util.ArrayList<Site>();
            int wetColumns=0,fluidChecks=0;
            for(int x=-1024;x<=1024;x+=256)for(int z=-1024;z<=1024;z+=256) {
                var c=world.surface.sampleAt(x,z);double h=c.water().bedY();
                if(c.water().wet()) {
                    wetColumns++;
                    for(int y=Math.max(65,c.water().bedY()-12);y<=c.water().bedY();y++) {
                        check(!world.surface.cliffRecessAt(x,y,z),"Natural mountain reservoir skin perforated");fluidChecks++;
                    }
                }
                if(h>=150&&h<460&&c.slope()>=.35&&c.slope()<=1.3)sites.add(new Site(x,z,c.slope()));
            }
            sites.sort(java.util.Comparator.comparingDouble(Site::slope).reversed());
            int inspected=0,dry=0,exposed=0,cavities=0,flanks=0,ineligible=0,originalSpines=0,promotedSpines=0,rawCuts=0,banks=0,workBands=0;
            String firstCavity="none";
            for(var site:sites.subList(0,Math.min(5,sites.size())))for(int dx=-3;dx<=3;dx+=3)for(int dz=-3;dz<=3;dz+=3) {
                int x=site.x()+dx,z=site.z()+dz;var c=world.surface.sampleAt(x,z);int h=c.water().bedY();inspected++;
                if(!c.water().wet())dry++;
                if(c.soilDepth()==0)exposed++;
                if(world.surface.mountainFlankMaskAt(x,z)>.1)flanks++;
                var original=originalAt.invoke(world.surface,x,z);var face=currentAt.invoke(world.surface,x,z);
                boolean originalSpine=(boolean)spine.invoke(original);
                int cap=(int)top.invoke(original);int[] edge=(int[])edges.invoke(original);
                if(cap==Integer.MAX_VALUE)ineligible++;
                else if(originalSpine)originalSpines++;
                else if((boolean)spine.invoke(face))promotedSpines++;
                if(!originalSpine&&cap>edge[edge.length-1])workBands++;
                if(c.water().bankMoisture()>.2)banks++;
                for(int y=Math.max(65,h-24);y<=h;y++) {
                    if((boolean)rawAt.invoke(world.surface,original,x,y,z))rawCuts++;
                    boolean cut=world.surface.cliffRecessAt(x,y,z);if(cut){cavities++;if(firstCavity.equals("none"))firstCavity=x+","+y+","+z;}
                    if(y==h)check(!cut,"Natural mountain anchor removed");
                    if(c.water().wet()||world.hydrology.dryBankSealAt(x,z).contains(y)) {
                        check(!cut,"Natural mountain fluid/bank envelope perforated");fluidChecks++;
                    }
                }
            }
            System.out.println("NATURAL MOUNTAIN "+mode+" seed="+seed+" moderateSites="+sites.size()+" columns="+inspected+
                " dry="+dry+" bare="+exposed+" broadFlanks="+flanks+" actualCavities="+cavities+" rawCuts="+rawCuts+
                " ineligible="+ineligible+" originalSpines="+originalSpines+" promotedSpines="+promotedSpines+" workBands="+workBands+" banks="+banks+
                " firstCavity="+firstCavity+" wetGridColumns="+wetColumns+" fluidGuards="+fluidChecks);
        }
    }
}
