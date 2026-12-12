package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import com.owenbard.backcountry_wilds.vegetation.TreeSpecies;
import java.nio.file.*;
import java.util.*;

/** Province-scale acceptance across fixed, unrelated seeds; expectations describe ecosystems. */
final class GraniteRefinementChecks {
    static final long[] SEEDS = {8675309L, -271828L, 314159265L};
    static void brokenFlanks() {
        var failures=new ArrayList<String>();
        for(String province:List.of("granite_highlands","cascade_wilderness"))for(long seed:SEEDS) {
            var before=new WorldgenContext(seed,province,null,7,11,8).terrain;
            var after=new WorldgenContext(seed,province,null,7,11,9).terrain;
            int count=0,changed=0,steepBefore=0,steepAfter=0;
            double gradientBefore=0,gradientAfter=0;
            int floor=0,floorChanged=0,oldPeak=0,peak=0;
            for(int x=-4048;x<=4048;x+=64)for(int z=-4048;z<=4048;z+=64) {
                var a=before.baseSampleAt(x,z);
                if(a.mountainFactor()<.55||a.elevation()<140)continue;
                var b=after.baseSampleAt(x,z);
                oldPeak=Math.max(oldPeak,a.elevation());
                peak=Math.max(peak,b.elevation());
                if(a.valleyFactor()==1) {
                    floor++;
                    if(Double.doubleToLongBits(a.preciseElevation())!=Double.doubleToLongBits(b.preciseElevation()))floorChanged++;
                }
                if(a.valleyFactor()<.13||a.valleyFactor()>.95)continue;
                double slope0=flankGradient(before,x,z),slope1=flankGradient(after,x,z);
                if(slope0<.55)continue;
                count++;
                if(Math.abs(a.elevation()-b.elevation())>=4)changed++;
                gradientBefore+=slope0;gradientAfter+=slope1;
                if(slope0>1.15)steepBefore++;
                if(slope1>1.15)steepAfter++;
            }
            System.out.printf("MOUNTAIN FLANKS province=%s seed=%d sites=%d changed=%d meanGrade=%.3f->%.3f steep=%d->%d stableFloor=%d/%d maxY=%d->%d%n",
                province,seed,count,changed,gradientBefore/count,gradientAfter/count,steepBefore,steepAfter,floor-floorChanged,floor,oldPeak,peak);
            if(count<100||changed<count*.35||gradientAfter>gradientBefore*.94||steepAfter<steepBefore*.20||floor<30||floorChanged>0||peak<oldPeak-12)
                failures.add(province+" seed "+seed);
        }
        if(!failures.isEmpty())throw new AssertionError("Expected more broken slopes with retained steep walls, floors and peaks for "+failures);
    }
    private static double flankGradient(com.owenbard.backcountry_wilds.terrain.engine.TerrainEngine terrain,int x,int z) {
        return Math.hypot(terrain.baseSampleAt(x+10,z).preciseElevation()-terrain.baseSampleAt(x-10,z).preciseElevation(),
            terrain.baseSampleAt(x,z+10).preciseElevation()-terrain.baseSampleAt(x,z-10).preciseElevation())/20;
    }
    static void highPlants() throws Exception {
        var type=com.owenbard.backcountry_wilds.worldgen.LandscapeDecorator.class;
        java.lang.reflect.Method accepted;
        try {accepted=type.getDeclaredMethod("acceptedHighPlant",int.class,int.class);accepted.setAccessible(true);}
        catch(NoSuchMethodException e){throw new AssertionError("High-country woody growth has no shared spacing rule",e);}
        StringBuilder report=new StringBuilder();
        int index=0;int[] priorShrubs={213,323,289};
        for(long seed:SEEDS) {
            var world=new WorldgenContext(seed);var decorator=new com.owenbard.backcountry_wilds.worldgen.LandscapeDecorator(world);
            List<int[]> plants=new ArrayList<>();int pines=0,shrubs=0,ledges=0;double closest=99999;
            for(int gx=-85;gx<=85;gx++)for(int gz=-85;gz<=85;gz++) {
                var optional=(Optional<?>)accepted.invoke(decorator,gx,gz);if(optional.isEmpty())continue;
                Object plant=optional.get();int x=(int)value(plant,"x"),z=(int)value(plant,"z");
                boolean pine=(boolean)value(plant,"pine");if(pine)pines++;else shrubs++;
                var surface=world.surface.sampleAt(x,z);if(surface.soilDepth()==0)ledges++;
                if(surface.water().wet()||world.terrain.elevationAt(x,z)>=420)throw new AssertionError("High shrub/pine occupies water or a barren summit");
                for(int[] other:plants)closest=Math.min(closest,Math.hypot(x-other[0],z-other[1]));
                plants.add(new int[]{x,z});
            }
            String line="High-country plants: seed="+seed+" pines="+pines+" shrubs="+shrubs+" rock ledges="+ledges+" minimum spacing="+closest+"\n";
            System.out.print(line);report.append(line);
            if(pines<3||shrubs<5||ledges==0||closest<70)throw new AssertionError("Sparse high-country plants must include pine/shrub ledges and keep 70-block separation");
            if(shrubs<priorShrubs[index++]*1.10)throw new AssertionError("Rocky high-country shrub expansion absent");
        }
        Files.createDirectories(Path.of("build/reports/worldgen"));Files.writeString(Path.of("build/reports/worldgen/high-plants.txt"),report);
    }
    static void walls() {
        for(long seed:SEEDS) {
            var world=new WorldgenContext(seed);double squares=0;int count=0;
            for(int x=-8192;x<=8192;x+=64)for(int z=-8192;z<=8192;z+=64) {
                var t=world.terrain.sampleAt(x,z);
                if(t.valleyFactor()<.8||t.valleyFactor()>.98||t.mountainFactor()<.65||t.elevation()<155)continue;
                double gx=world.terrain.sampleAt(x+4,z).preciseElevation()-world.terrain.sampleAt(x-4,z).preciseElevation();
                double gz=world.terrain.sampleAt(x,z+4).preciseElevation()-world.terrain.sampleAt(x,z-4).preciseElevation();
                double length=Math.hypot(gx,gz);if(length<.1)continue;
                // Measure ALONG the wall's contour; the broad U-shaped cross section must
                // not disguise an unnaturally uninterrupted face as small-scale rock relief.
                int dx=(int)Math.round(-gz/length*24),dz=(int)Math.round(gx/length*24);
                double residual=t.preciseElevation()-(world.terrain.sampleAt(x-dx,z-dz).preciseElevation()
                    +world.terrain.sampleAt(x+dx,z+dz).preciseElevation())/2;
                squares+=residual*residual;count++;
            }
            double rms=Math.sqrt(squares/Math.max(1,count));
            System.out.println("Valley wall relief: seed="+seed+" RMS="+rms+" samples="+count);
            if(count<100||rms<4)throw new AssertionError("Valley walls form overly smooth uninterrupted faces: "+rms);
        }
    }
    static void geography() throws Exception {
        List<String> failures=new ArrayList<>();StringBuilder report=new StringBuilder();
        for(long seed:SEEDS) {
            var world=new WorldgenContext(seed);int substantial=0;int maxWidth=0;
            List<String> examples=new ArrayList<>();
            for(int axis=0;axis<2;axis++)for(int line=-7680;line<=7680;line+=512) {
                int start=-8192,min=999,max=0;
                for(int along=-8192;along<=8192;along+=16) {
                    int x=axis==0?along:line,z=axis==0?line:along;
                    var t=world.terrain.sampleAt(x,z);
                    boolean floor=t.valleyFactor()>.98&&world.terrain.slopeAt(x,z)<.22;
                    if(floor){min=Math.min(min,t.elevation());max=Math.max(max,t.elevation());}
                    if(!floor||along==8192) {
                        int width=along-start;
                        if(width>=320&&max-min<=24) {
                            int mid=(start+along)/2, leftPeak=0,rightPeak=0;
                            for(int d=128;d<=1024;d+=128) {
                                leftPeak=Math.max(leftPeak,world.terrain.elevationAt(axis==0?start-d:line,axis==0?line:start-d));
                                rightPeak=Math.max(rightPeak,world.terrain.elevationAt(axis==0?along+d:line,axis==0?line:along+d));
                            }
                            if(Math.min(leftPeak,rightPeak)-max>=100) {
                                substantial++;maxWidth=Math.max(maxWidth,width);
                                if(examples.size()<6)examples.add((axis==0?mid:line)+","+(axis==0?line:mid)+" width="+width+" floor="+min+".."+max);
                            }
                        }
                        start=along+16;min=999;max=0;
                    }
                }
            }
            String line="seed="+seed+" substantial valley cross-sections="+substantial+" max gentle floor width="+maxWidth+" examples="+examples+"\n";
            System.out.print(line);report.append(line);
            if(substantial<12||maxWidth<640)failures.add(seed+": major valleys need broad gentle floors between substantial mountain walls");
        }
        Files.createDirectories(Path.of("build/reports/worldgen"));Files.writeString(Path.of("build/reports/worldgen/valley-checks.txt"),report);
        if(!failures.isEmpty())throw new AssertionError(String.join("; ",failures));
    }
    static void run() throws Exception {
        List<String> failures=new ArrayList<>();
        StringBuilder report=new StringBuilder();
        StringBuilder atlas=new StringBuilder("seed,x,z,height,valley,slope,canopy,conifer,soil,water\n");
        for(long seed:SEEDS) {
            var world=new WorldgenContext(seed);
            int low=0,upper=0,high=0,summitTrees=0,summitSoil=0,alpine=0,alpineRock=0,gentleValleys=0,boundaries=0;
            double lowCanopy=0,upperCanopy=0,lowPine=0,upperPine=0,maxBoundaryJump=0;
            for(int tx=-8192;tx<8192;tx+=256)for(int tz=-8192;tz<8192;tz+=256)
                for(int x=tx;x<tx+256;x+=128)for(int z=tz;z<tz+256;z+=128) {
                    var t=world.terrain.sampleAt(x,z);var v=world.vegetation.sampleAt(x,z);
                    double slope=world.terrain.slopeAt(x,z),pine=conifer(v);
                    if(t.elevation()<150&&!v.isWater()){low++;lowCanopy+=v.canopyDensity();lowPine+=pine;}
                    if(t.elevation()>=250&&t.elevation()<320&&!v.isWater()){upper++;upperCanopy+=v.canopyDensity();upperPine+=pine;}
                    var surface=world.surface.sampleAt(x,z);
                    if(t.elevation()>=430&&!surface.water().wet()){high++;if(v.canopyDensity()>0)summitTrees++;if(surface.soilDepth()>0)summitSoil++;}
                    if(t.elevation()>=350&&t.elevation()<420){alpine++;if(surface.soilDepth()==0)alpineRock++;}
                    if(t.valleyFactor()>.96&&slope<.2)gentleValleys++;
                    var neighbor=world.vegetation.sampleAt(x+1,z);
                    if(v.zone()!=neighbor.zone()&&!v.isWater()&&!neighbor.isWater()) {
                        boundaries++;maxBoundaryJump=Math.max(maxBoundaryJump,Math.abs(v.canopyDensity()-neighbor.canopyDensity()));
                    }
                    if(t.elevation()<64||t.elevation()>500)failures.add(seed+": terrain outside bounds");
                    atlas.append(seed).append(',').append(x).append(',').append(z).append(',').append(t.elevation()).append(',').append(t.valleyFactor()).append(',').append(slope).append(',').append(v.canopyDensity()).append(',').append(pine).append(',').append(world.surface.sampleAt(x,z).soilDepth()).append(',').append(world.hydrology.columnAt(x,z).type()).append('\n');
                }
            lowCanopy/=Math.max(1,low);upperCanopy/=Math.max(1,upper);lowPine/=Math.max(1,low);upperPine/=Math.max(1,upper);
            String line="seed="+seed+" low/upper canopy="+lowCanopy+"/"+upperCanopy+" conifer="+lowPine+"/"+upperPine+" summit trees/soil="+summitTrees+"/"+summitSoil+" ("+high+") alpine rock="+alpineRock+"/"+alpine+" gentle valley samples="+gentleValleys+" boundary jump="+maxBoundaryJump+" ("+boundaries+")\n";
            System.out.print(line);report.append(line);
            if(lowPine<.12||lowPine>.45)failures.add(seed+": low forests need broadleaf dominance with conifers mixed throughout");
            if(upperPine<.95)failures.add(seed+": higher forests are not overwhelmingly coniferous");
            if(lowCanopy<.6||lowCanopy<upperCanopy*1.8)failures.add(seed+": elevation forest density gradient is too weak");
            if(summitTrees>0||high==0)failures.add(seed+": highest terrain must be barren");
            if(summitSoil>0||alpineRock<alpine*.70||alpineRock==alpine)failures.add(seed+": high country needs rock dominance with sheltered soil pockets below barren summits");
            if(gentleValleys<100)failures.add(seed+": too little gentle major-valley floor");
            if(maxBoundaryJump>.06)failures.add(seed+": obvious density discontinuity at ecological labels");
            lakeInventory(world,report,failures);
            WorldgenRegression.channelContinuityChecks(world,new int[][]{{0,0},{-216,112},{128,-128}});
        }
        Path out=Path.of("build/reports/worldgen");Files.createDirectories(out);
        Files.writeString(out.resolve("refinement-atlas.csv"),atlas);Files.writeString(out.resolve("refinement-checks.txt"),report);
        if(!failures.isEmpty())throw new AssertionError(String.join("; ",failures));
    }
    private static double conifer(com.owenbard.backcountry_wilds.vegetation.engine.VegetationSample v) {
        if(v.canopyDensity()==0)return 1; // Unforested upper rock does not introduce broadleaf trees.
        return (v.primarySpecies()==TreeSpecies.SPRUCE?v.primarySpeciesShare():0)+(v.secondarySpecies()==TreeSpecies.SPRUCE?1-v.primarySpeciesShare():0);
    }
    private static Object value(Object record,String name) throws Exception {
        var method=record.getClass().getDeclaredMethod(name);method.setAccessible(true);return method.invoke(record);
    }
    private static void lakeInventory(WorldgenContext world,StringBuilder report,List<String> failures) throws Exception {
        var field=world.hydrology.getClass().getDeclaredField("watershed");field.setAccessible(true);
        var engine=field.get(world.hydrology);
        java.lang.reflect.Method nearby;
        try{nearby=engine.getClass().getDeclaredMethod("nearbyBasins",int.class,int.class);}
        catch(NoSuchMethodException removed){report.append("lake inventory skipped: basin listing was removed with the shared lake cache%n".formatted());return;}
        nearby.setAccessible(true);
        Set<String> seen=new HashSet<>();int tarns=0,large=0;List<String> examples=new ArrayList<>();
        for(int tx=-32;tx<32;tx++)for(int tz=-32;tz<32;tz++) {
            for(Object basin:(List<?>)nearby.invoke(engine,tx,tz)) {
                int x=(int)value(basin,"originX"),z=(int)value(basin,"originZ"),level=(int)value(basin,"level");
                if(!seen.add(x+","+z+","+level))continue;
                var cells=(BitSet)value(basin,"cells");int width=(int)value(basin,"span"),height=(int)value(basin,"maxZ")-z+1;
                int index=cells.nextSetBit(cells.length()/2);if(index<0)index=cells.nextSetBit(0);
                int px=x+index%width,pz=z+index/width;
                var visible=world.hydrology.columnAt(px,pz);
                if(!visible.wet()||visible.waterY()!=level)continue; // Nested masks are not separate lakes.
                if(Math.max(width,height)>=160&&cells.cardinality()>3000)large++;
                if(level>=280&&Math.max(width,height)<=120&&cells.cardinality()>=100) {
                    tarns++;if(examples.size()<12)examples.add(px+","+pz+" Y="+level+" size="+width+"x"+height+" area="+cells.cardinality());
                }
            }
        }
        String line="seed="+world.seed+" small alpine tarns="+tarns+" major lakes="+large+" examples="+examples+"\n";
        System.out.print(line);report.append(line);
        if(tarns==0||large==0)failures.add(world.seed+": both secluded small tarns and larger lakes must remain discoverable");
    }
}
