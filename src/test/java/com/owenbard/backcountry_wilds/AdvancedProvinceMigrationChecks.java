package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.terrain.density.AdvancedDensity;
import com.owenbard.backcountry_wilds.terrain.engine.TropicalIslandLandform;
import com.owenbard.backcountry_wilds.terrain.fields.FieldContext;
import com.owenbard.backcountry_wilds.vegetation.TreeSpecies;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/** Native H1/drainage/density migrations; Granite additionally receives a rounded lower crown. */
public final class AdvancedProvinceMigrationChecks {
    private static final List<String> FAMILIES=List.of("red_canyon_country","granite_highlands","great_northern_forest","tropical_archipelago");
    private static final long[] SEEDS={8675309,-271828,314159265};
    private record Point(int x,int z) {}
    private record Core(List<Point> points,Point minimum) {}
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    public static void main(String[] args) {
        if(args.length==2&&args[1].equals("--activation-only")){requireActivation(args[0]);System.out.println("PASS activation only; no world sampling: "+args[0]);return;}
        if(args.length>1)throw new IllegalArgumentException("Usage: AdvancedProvinceMigrationChecks [province|all] [--activation-only]");
        run(args.length==0?"all":args[0]);
    }
    public static void run(){run("all");}
    private static List<String> families(String family) {
        if(!family.equals("all")&&!FAMILIES.contains(family))throw new IllegalArgumentException("Unmigrated/unknown family: "+family);
        return family.equals("all")?FAMILIES:List.of(family);
    }
    /** Cheap RED activation gate; does not construct a WorldgenContext or regional page. */
    public static void requireActivation(String family) {
        check(!Boolean.getBoolean("backcountry_wilds.uniformTerrain")&&System.getProperty("backcountry_wilds.advancedLayers","FULL").equalsIgnoreCase("FULL")
            &&System.getProperty("backcountry_wilds.terrainLayers","FULL").equalsIgnoreCase("FULL"),"Migration acceptance requires normal FULL terrain");
        var selected=families(family);
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();
        for(String name:selected) {
            var definition=ProvinceRegistry.all().stream().filter(p->p.id().getPath().equals(name)).findFirst().orElseThrow();
            // Intentional first RED gate: declaring a future recipe does not activate this family.
            check(definition.terrain().advancedProfile().enabled(),"Advanced profile not activated: "+name);
        }
    }
    public static void run(String family) {
        requireActivation(family);for(String name:families(family))for(long seed:SEEDS)verify(name,seed);
    }
    private static void sameH0(WorldgenContext old,WorldgenContext next,Point p,String purpose) {
        if(old.provinces.registeredProvinces().size()==1&&old.provinces.registeredProvinces().getFirst().id().getPath().equals("tropical_archipelago")){
            check(Math.abs(next.terrain.baseSampleAt(p.x,p.z).preciseElevation()-next.terrain.tropical().geographyAt(p.x,p.z).height())<1e-9,
                "Tropical macro/context bypasses new island morphology "+p);return;
        }
        if(old.provinces.registeredProvinces().size()==1&&old.provinces.registeredProvinces().getFirst().id().getPath().equals("granite_highlands")){
            double before=old.terrain.baseSampleAt(p.x,p.z).preciseElevation(),after=next.terrain.baseSampleAt(p.x,p.z).preciseElevation();
            var profile=next.provinces.registeredProvinces().getFirst().terrain().advancedProfile();
            if(before<500){double expected=com.owenbard.backcountry_wilds.terrain.landforms.AdvancedGraniteLandform.shapeHeight(before,old.terrain.domeAt(p.x,p.z),profile);
                check(Math.abs(expected-after)<1e-8,"Granite crown response not shared by H0/context "+p);}
            else check(after>330&&after<375,"Granite old clipped plateau survived "+p);
            return;
        }
        check(old.terrain.baseSampleAt(p.x,p.z).equals(next.terrain.baseSampleAt(p.x,p.z)),"Native H0 changed "+purpose+" seed="+old.seed+" at="+p);
    }
    private static double rawSlope(WorldgenContext w,int x,int z) {
        double h=w.terrain.baseSampleAt(x,z).preciseElevation();
        return Math.max(Math.abs(w.terrain.baseSampleAt(x+8,z).preciseElevation()-h),Math.abs(w.terrain.baseSampleAt(x,z+8).preciseElevation()-h))/8;
    }
    private static Core core(WorldgenContext old,String family) {
        int pageX=0,pageZ=0;double best=-1;
        if(family.equals("tropical_archipelago")) {
            var island=ordinary(old.terrain.tropical());pageX=Math.floorDiv((int)Math.round(island.x()),1024);pageZ=Math.floorDiv((int)Math.round(island.z()),1024);
        }else {
            // Only raw/native geography is surveyed here: no regional pages or watershed searches.
            for(int cx=-4;cx<=4;cx++)for(int cz=-4;cz<=4;cz++) {
                int x=cx*1024+512,z=cz*1024+512;
                double protectedWater=old.terrain.waterProtectionAt(x,z),slope=rawSlope(old,x,z);
                double score=(1-protectedWater)*Math.min(1,slope*6);
                if(score>best){best=score;pageX=cx;pageZ=cz;}
            }
            check(best>.01,"No bounded native dry-relief page for "+family+" seed="+old.seed);
        }
        int sx=pageX*1024+320,sz=pageZ*1024+320;
        if(family.equals("tropical_archipelago")) {
            var island=ordinary(old.terrain.tropical());
            sx=(int)Math.clamp(Math.round(island.x())-192,pageX*1024+32,pageX*1024+608);
            sz=(int)Math.clamp(Math.round(island.z())-192,pageZ*1024+32,pageZ*1024+608);
        }
        var points=new ArrayList<Point>();Point minimum=null;double low=999;
        for(int ix=0;ix<7;ix++)for(int iz=0;iz<7;iz++) {
            var p=new Point(sx+ix*64,sz+iz*64);points.add(p);double h=old.terrain.baseSampleAt(p.x,p.z).preciseElevation();
            if(h<low){low=h;minimum=p;}
        }
        return new Core(List.copyOf(points),minimum);
    }
    private static void finite(FieldContext c,String where) {
        for(double value:new double[]{c.regionalElevation(),c.mountainEnvelope(),c.primaryRidge(),c.secondaryRidge(),c.valley(),c.cirque(),c.canyon(),
            c.slope(),c.curvature(),c.flowX(),c.flowZ(),c.accumulation(),c.erosion(),c.deposition(),c.resistance(),c.exposure(),c.moisture(),c.temperature(),c.meso(),c.micro()})
            check(Double.isFinite(value),"Non-finite advanced context "+where);
        for(double value:new double[]{c.mountainEnvelope(),c.primaryRidge(),c.secondaryRidge(),c.valley(),c.cirque(),c.canyon(),c.resistance(),c.exposure()})
            check(value>=0&&value<=1,"Advanced mask outside units "+where+" value="+value);
        check(c.slope()>=0&&c.accumulation()>=0&&c.erosion()>=0&&c.deposition()>=0,"Invalid geographic response "+where);
    }
    private static void verify(String family,long seed) {
        var old=new WorldgenContext(seed,family,null,2,2,1);var next=new WorldgenContext(seed,family,null,2,2,2);
        var profile=next.provinces.registeredProvinces().iterator().next().terrain().advancedProfile();var core=core(old,family);
        int changed=0,meso=0;double maxDelta=0,maxSkin=0;var density=new AdvancedDensity(seed);long start=System.nanoTime();
        for(var p:core.points) {
            sameH0(old,next,p,family);var before=old.terrain.detailFieldsAt(p.x,p.z);var after=next.terrain.detailFieldsAt(p.x,p.z);
            var context=next.terrain.advancedContextAt(p.x,p.z);finite(context,family+" "+p);
            check(context.seed()==seed,"Cached native context belongs to a different seed");
            double delta=next.terrain.sampleAt(p.x,p.z).preciseElevation()-old.terrain.sampleAt(p.x,p.z).preciseElevation();
            if(Math.abs(delta)>.05)changed++;
            if(Math.abs(context.meso()-(before.ridge()+before.ledges()))+Math.abs(context.micro()-before.weathering())>.05)meso++;
            maxDelta=Math.max(maxDelta,Math.abs(delta));
            double h=next.terrain.sampleAt(p.x,p.z).preciseElevation();
            check(Double.isFinite(h)&&h>=8&&h<=500,"Unsafe migrated H1 height "+family+" "+p+" height="+h);
            check(Math.abs(after.finalHeight()-after.baseHeight())<=2*profile.mesoRoughness()+profile.drainageIncision()+4+1e-8,"Advanced H1 excavation exceeds configured bound "+family+" "+p);
            check(context.erosion()<=profile.drainageIncision()+1e-8&&context.deposition()<=4+1e-8,"Unbounded drainage response "+family+" "+p);
            check(Math.abs(context.meso())<=2*profile.mesoRoughness()+1e-8&&Math.abs(context.micro())<=profile.microRoughness()+1e-8,"Micro/meso response exceeds profile "+family+" "+p);
            double strength=next.terrain.advancedCliffStrengthAt(p.x,p.z);check(strength>=0&&strength<=1,"Invalid advanced cliff response");
            for(int depth:new int[]{8,16,24}) {
                double skin=density.skinDepth(p.x,(int)Math.round(h)-depth,p.z,context.slope(),strength,context.erosion(),context.resistance());
                check(Double.isFinite(skin)&&skin>=0&&skin<=5.5,"Unsafe native-profile3D skin "+family+" "+p);maxSkin=Math.max(maxSkin,skin);
            }
        }
        check(changed>=12||meso>=12,"Enabled profile has no meaningful advanced H1/field response "+family+" seed="+seed+" heights="+changed+" fields="+meso);
        var coreStats=next.terrain.regionalStats();check(coreStats.builds()==1&&coreStats.cachedRegions()==1,"Compact core sample built more than one regional page: "+coreStats);
        double coreMs=(System.nanoTime()-start)/1e6;
        // These downstream checks are deliberately separate from the one-page H1 cost.
        hydrology(next,core.minimum,null);identity(old,next,core.points,family);
        int protectedPoints=family.equals("great_northern_forest")?northern(old,next):family.equals("tropical_archipelago")?tropical(old,next):0;
        transition(seed,family);
        System.out.println("PASS migrated native H0/H1 family="+family+" seed="+seed+" coreColumns=49 changedH1="+changed+" changedFields="+meso+
            " maxH1Delta="+maxDelta+" max3DSkin="+maxSkin+" protectedPoints="+protectedPoints+" coreMs="+coreMs+" coreStats="+coreStats+" afterProtectedStats="+next.terrain.regionalStats());
    }
    private static void hydrology(WorldgenContext w,Point p,Integer expectedPlane) {
        var water=w.hydrology.columnAt(p.x,p.z);
        check(water.bedY()>=8&&water.bedY()<=500&&Double.isFinite(water.flow())&&Double.isFinite(water.bankMoisture()),"Invalid accepted water column "+p+" "+water);
        if(water.wet())check(water.waterY()>water.bedY()&&water.waterY()<=500,"Invalid accepted water plane "+p+" "+water);
        else check(water.waterY()<water.bedY(),"Dry column has an inverted plane "+p);
        if(expectedPlane!=null)check(water.wet()&&water.waterY()==expectedPlane,"Native accepted reservoir changed plane "+p+" expected="+expectedPlane+" actual="+water);
    }
    private static void identity(WorldgenContext old,WorldgenContext next,List<Point> points,String family) {
        boolean forest=false;
        for(int index:new int[]{24,8,40}) {
            var p=points.get(index);var a=old.vegetation.sampleAt(p.x,p.z);var b=next.vegetation.sampleAt(p.x,p.z);
            check(a.dominantProvince().id().getPath().equals(family)&&b.dominantProvince().id().getPath().equals(family),"Host vegetation identity changed "+family);
            check(Double.isFinite(b.canopyDensity())&&b.canopyDensity()>=0&&b.canopyDensity()<=1,"Invalid native canopy response");
            var allowed=family.equals("tropical_archipelago")?Set.of(TreeSpecies.JUNGLE,TreeSpecies.NONE):
                Set.of(TreeSpecies.OAK,TreeSpecies.SPRUCE,TreeSpecies.BIRCH,TreeSpecies.DARK_OAK,TreeSpecies.NONE);
            check(allowed.contains(b.primarySpecies())&&allowed.contains(b.secondarySpecies()),"Migrated terrain replaced native forest species "+family+" "+b);
            if(a.isForested()&&b.isForested()){forest=true;break;}
        }
        if(family.equals("great_northern_forest"))check(forest,"Advanced low-relief Northern identity lost all sampled dry forest");
    }
    private static int northern(WorldgenContext old,WorldgenContext next) {
        for(int cx=-3;cx<=3;cx++)for(int cz=-3;cz<=3;cz++) {
            var descriptor=old.terrain.northern().smallLake(cx,cz);
            for(double fraction:new double[]{0,.3,-.3}) {
                var p=new Point((int)Math.round(descriptor.x()+descriptor.rx()*fraction),(int)Math.round(descriptor.z()));
                var nativeLake=old.terrain.northern().sampleAt(p.x,p.z);
                if(nativeLake.lakeLevel()<0||nativeLake.height()>=nativeLake.lakeLevel())continue;
                sameH0(old,next,p,"accepted Northern lake");
                check(nativeLake.equals(next.terrain.northern().sampleAt(p.x,p.z)),"Native Northern lake descriptor changed");
                check(next.terrain.northernLakeLevelAt(p.x,p.z)==nativeLake.lakeLevel(),"Accepted Northern plane authorization lost");
                check(old.terrain.sampleAt(p.x,p.z).preciseElevation()==next.terrain.sampleAt(p.x,p.z).preciseElevation(),"Advanced geology reshaped protected Northern lake bed");
                hydrology(old,p,nativeLake.lakeLevel());hydrology(next,p,nativeLake.lakeLevel());return 1;
            }
        }
        throw new AssertionError("No bounded accepted native Northern lake fixture seed="+old.seed);
    }
    private static TropicalIslandLandform.Island ordinary(TropicalIslandLandform land) {
        for(int gx=-2;gx<=2;gx++)for(int gz=-2;gz<=2;gz++){var a=land.islandAt(gx,gz);if(!a.volcano())return a;}
        throw new AssertionError("No bounded ordinary tropical island");
    }
    private static int tropical(WorldgenContext old,WorldgenContext next) {
        var land=next.terrain.tropical();int count=0;
        for(var p:List.of(new Point(-1,-1),new Point(-2401,-2401))) {
            sameH0(old,next,p,"tropical ocean");check(land.geographyAt(p.x,p.z).height()<64,"Frozen negative ocean fixture became dry");
            check(next.terrain.oceanPlaneAt(p.x,p.z)==64&&old.terrain.sampleAt(p.x,p.z).preciseElevation()==next.terrain.sampleAt(p.x,p.z).preciseElevation(),"Advanced fields changed native underwater ground/plane");
            hydrology(next,p,64);count++;
        }
        List<TropicalIslandLandform.Cay> cays=null;
        search:for(int gx=-4;gx<=-2;gx++)for(int gz=-4;gz<=-2;gz++){var found=land.smallCaysAt(gx,gz);if(found.size()>=3){cays=found;break search;}}
        check(cays!=null,"No bounded negative-coordinate cay fixture");
        for(var cay:cays.subList(0,2)) {
            var p=new Point((int)Math.round(cay.x()),(int)Math.round(cay.z()));sameH0(old,next,p,"tiny cay");
            check(next.terrain.tropical().geographyAt(p.x,p.z).smallCay()&&next.terrain.elevationAt(p.x,p.z)>64&&!next.hydrology.columnAt(p.x,p.z).wet(),"Advanced H1 submerged a native dry cay "+p);count++;
        }
        var gap=new Point((int)Math.round((cays.get(0).x()+cays.get(1).x())*.5),(int)Math.round((cays.get(0).z()+cays.get(1).z())*.5));
        sameH0(old,next,gap,"cay-chain water gap");hydrology(next,gap,64);count++;
        TropicalIslandLandform.Island volcano=null;
        search:for(int gx=-4;gx<=4;gx++)for(int gz=-4;gz<=4;gz++){var found=land.islandAt(gx,gz);if(found.volcano()){volcano=found;break search;}}
        check(volcano!=null,"No bounded native lava fixture");
        int x=(int)Math.round(volcano.x()),z=(int)Math.round(volcano.z());
        for(int offset:new int[]{0,8}) {
            var p=new Point(x+offset,z);sameH0(old,next,p,"caldera");int plane=old.terrain.lavaPlaneAt(p.x,p.z);
            check(plane>=0&&next.terrain.lavaPlaneAt(p.x,p.z)==plane,"Advanced H1 changed accepted lava plane "+p);
            check(next.terrain.sampleAt(p.x,p.z).preciseElevation()==land.geographyAt(p.x,p.z).height(),"Advanced geology reshaped protected lava floor "+p);
            check(!next.surface.cliffRecessAt(p.x,plane,p.z),"Protected caldera became a density void");count++;
        }
        int edge=1;while(edge<54&&next.terrain.lavaPlaneAt(x+edge,z)>=0)edge++;
        var wall=new Point(x+edge,z);sameH0(old,next,wall,"caldera wall");
        check(edge<54&&next.terrain.lavaPlaneAt(wall.x,wall.z)<0&&next.terrain.elevationAt(wall.x,wall.z)>=next.terrain.lavaPlaneAt(x,z),"Advanced H1 breached native reservoir wall");count++;
        return count;
    }
    private static void transition(long seed,String family) {
        // Excluding the already-remodeled Divide makes the preserved native H0 expectation precise.
        var old=new WorldgenContext(seed,"all",FAMILIES,2,2,1);var next=new WorldgenContext(seed,"all",FAMILIES,2,2,2);Point found=null;
        search:for(int dx=-8;dx<=8;dx++)for(int dz=-32;dz<=32;dz++) {
            int x=-1_048_576+dx*1024,z=-1_048_576+dz*256+173;
            var weights=next.provinces.weightedInfluencesAt(x,z);
            double weight=weights.stream().filter(p->p.province().id().getPath().equals(family)).mapToDouble(p->p.weight()).sum();
            if(weights.size()>1&&weight>.2&&weight<.8){found=new Point(x,z);break search;}
        }
        check(found!=null,"No bounded far-negative mixed transition for "+family+" seed="+seed);
        double[] added=new double[2];
        var graniteOld=new WorldgenContext(seed,"granite_highlands",null,2,2,1);
        var graniteNew=new WorldgenContext(seed,"granite_highlands",null,2,2,2);
        var tropicalOld=new WorldgenContext(seed,"tropical_archipelago",null,2,2,1);
        var tropicalNew=new WorldgenContext(seed,"tropical_archipelago",null,2,2,2);
        for(int i=0;i<2;i++) {
            var p=new Point(found.x-1+i,found.z);
            double graniteWeight=old.provinces.weightedInfluencesAt(p.x,p.z).stream().filter(w->w.province().id().getPath().equals("granite_highlands")).mapToDouble(w->w.weight()).sum();
            double expected=old.terrain.baseSampleAt(p.x,p.z).preciseElevation()+graniteWeight*
                (graniteNew.terrain.baseSampleAt(p.x,p.z).preciseElevation()-graniteOld.terrain.baseSampleAt(p.x,p.z).preciseElevation());
            double tropicalWeight=old.provinces.weightedInfluencesAt(p.x,p.z).stream().filter(w->w.province().id().getPath().equals("tropical_archipelago")).mapToDouble(w->w.weight()).sum();
            expected+=tropicalWeight*(tropicalNew.terrain.baseSampleAt(p.x,p.z).preciseElevation()-tropicalOld.terrain.baseSampleAt(p.x,p.z).preciseElevation());
            check(Math.abs(expected-next.terrain.baseSampleAt(p.x,p.z).preciseElevation())<1e-8,"Native/blended crown/island response differs "+p);
            check(old.provinces.weightedInfluencesAt(p.x,p.z).equals(next.provinces.weightedInfluencesAt(p.x,p.z)),"Migration changed saved placement weights");
            finite(next.terrain.advancedContextAt(p.x,p.z),"mixed regional boundary "+p);
            added[i]=next.terrain.sampleAt(p.x,p.z).preciseElevation()-old.terrain.sampleAt(p.x,p.z).preciseElevation();
        }
        check(Math.abs(added[1]-added[0])<4,"Additional migrated fields introduce far-negative page/province seam "+family+" at="+found+" step="+Math.abs(added[1]-added[0]));
    }
}
