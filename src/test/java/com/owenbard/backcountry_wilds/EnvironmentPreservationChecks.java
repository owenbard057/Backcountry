package com.owenbard.backcountry_wilds;

import com.google.gson.*;
import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.terrain.engine.TropicalIslandLandform;
import com.owenbard.backcountry_wilds.worldgen.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.state.BlockState;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;

/** Frozen alpha.9 output primitives; intentionally independent of expanding profile records. */
public final class EnvironmentPreservationChecks {
    private static final Path FILE=Path.of("src/test/resources/alpha9-environment-baseline.jsonl");
    private static final String RESOURCE="alpha9-environment-baseline.jsonl";
    private static final int FORMAT=1;
    private static final long[] SEEDS={8675309,-271828,314159265};
    private static final List<String> CONTINENTAL=List.of("granite_highlands","red_canyon_country","great_northern_forest","northern_divide");
    private static final List<String> FIVE=List.of("granite_highlands","red_canyon_country","great_northern_forest","northern_divide","tropical_archipelago");
    private record Spec(long seed,String mode,List<String> saved,int layout,int environment,int terrain) {
        String key(){return seed+":"+mode+":"+layout+":"+environment+":"+terrain+":"+(saved==null?"implicit":String.join(",",saved));}
        WorldgenContext world(){return new WorldgenContext(seed,mode,saved,layout,environment,terrain);}
    }
    private record Point(String tag,int x,int z) {}
    private record Cell(int x,int z,boolean lower) {}
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception {
        if(args.length==0)run();
        else if(args.length==1&&args[0].equals("--capture"))capture();
        else throw new IllegalArgumentException("Usage: EnvironmentPreservationChecks [--capture]");
    }
    private static void bootstrap() {
        check(!Boolean.getBoolean("backcountry_wilds.uniformTerrain"),"Cannot preserve a debug uniform-terrain world");
        check(System.getProperty("backcountry_wilds.terrainLayers","FULL").equalsIgnoreCase("FULL"),"Cannot preserve a terrain-layer debug world");
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();
    }
    private static List<Spec> specs() {
        List<Spec> result=new ArrayList<>();
        // Preserve both pre-alpha.8 environment-1 worlds and the alpha.8 terrain upgrade.
        for(long seed:SEEDS)for(int[] revision:List.of(new int[]{0,0,0},new int[]{1,1,0},new int[]{2,1,1},new int[]{2,2,1}))
            for(boolean explicit:new boolean[]{false,true})result.add(new Spec(seed,"all",explicit?(revision[1]<2?CONTINENTAL:FIVE):null,revision[0],revision[1],revision[2]));
        for(long seed:SEEDS)for(String mode:List.of("tropical_archipelago","northern_divide"))result.add(new Spec(seed,mode,null,2,2,1));
        return List.copyOf(result);
    }
    /** Invoke only after the final alpha.9 freeze. Never overwrites an accepted fixture. */
    public static void capture()throws Exception {
        check(!Files.exists(FILE),"Never overwrite the frozen alpha.9 fixture: "+FILE);
        bootstrap();StringBuilder output=new StringBuilder();int columns=0,features=0;
        for(var spec:specs()) {
            var world=spec.world();var points=points(spec,world);var cells=cells(spec,world);
            var actual=snapshot(spec,world,points,cells,false);
            check(actual.equals(snapshot(spec,spec.world(),points,cells,true)),"Capture depends on cache/query order: "+spec.key());
            columns+=points.size();features+=cells.size();
            actual.addProperty("sha256",sha(actual.toString()));output.append(actual).append('\n');
        }
        check(columns>=200&&columns<=400,"Preservation sampling budget changed: "+columns);
        Files.writeString(FILE,output,StandardCharsets.UTF_8,StandardOpenOption.CREATE_NEW);
        System.out.println("Captured immutable alpha.9 worlds="+specs().size()+" columns="+columns+" featureCells="+features+" at "+FILE);
    }
    /** Fails before engine work if capture has not yet been explicitly performed. */
    public static void run()throws Exception {
        List<String> lines;
        if(Files.exists(FILE))lines=Files.readAllLines(FILE,StandardCharsets.UTF_8);
        else try(var input=EnvironmentPreservationChecks.class.getClassLoader().getResourceAsStream(RESOURCE)) {
            check(input!=null,"Missing frozen alpha.9 fixture: "+FILE+"; capture only after the final alpha.9 freeze with --capture");
            lines=new String(input.readAllBytes(),StandardCharsets.UTF_8).lines().toList();
        }
        Map<String,JsonObject> expected=new LinkedHashMap<>();
        for(String line:lines)if(!line.isBlank()) {
            var row=JsonParser.parseString(line).getAsJsonObject();check(row.get("format").getAsInt()==FORMAT,"Unsupported preservation fixture format");
            String digest=row.remove("sha256").getAsString();check(digest.equals(sha(row.toString())),"Corrupt preservation fixture: "+row.get("key"));
            check(expected.put(row.get("key").getAsString(),row)==null,"Duplicate preservation world fixture");
        }
        check(expected.size()==specs().size(),"Missing/extra preservation worlds: "+expected.size()+" expected "+specs().size());
        bootstrap();int columns=0,features=0;
        for(var spec:specs()) {
            var frozen=expected.get(spec.key());check(frozen!=null,"Missing preservation world: "+spec.key());
            var points=readPoints(frozen.getAsJsonArray("columns"));var cells=readCells(frozen.getAsJsonArray("features"));
            check(points.size()==(spec.mode.equals("all")?12:spec.mode.equals("tropical_archipelago")?21:9),"Missing/extra frozen columns: "+spec.key());
            for(boolean reverse:new boolean[]{false,true}) {
                var actual=snapshot(spec,spec.world(),points,cells,reverse);
                if(!frozen.equals(actual))throw new AssertionError("Frozen alpha.9 changed: "+spec.key()+" order="+(reverse?"reverse":"forward")+"; "+difference(frozen,actual));
            }
            columns+=points.size();features+=cells.size();
        }
        System.out.println("PASS exact alpha.9 environments 0/1/2: worlds="+expected.size()+" columns="+columns+" featureCells="+features+", implicit/explicit sets, forward/reverse fresh caches");
    }
    private static String difference(JsonObject expected,JsonObject actual) {
        for(var field:expected.entrySet())if(!Objects.equals(field.getValue(),actual.get(field.getKey()))) {
            if(field.getValue().isJsonArray()&&actual.get(field.getKey()).isJsonArray()) {
                var a=field.getValue().getAsJsonArray();var b=actual.getAsJsonArray(field.getKey());
                for(int i=0;i<Math.min(a.size(),b.size());i++)if(!a.get(i).equals(b.get(i)))return field.getKey()+"["+i+"] expected="+a.get(i)+" actual="+b.get(i);
            }
            return "field="+field.getKey()+" expected="+field.getValue()+" actual="+actual.get(field.getKey());
        }
        return "unexpected fields";
    }
    private static List<Point> points(Spec spec,WorldgenContext world) {
        List<Point> result=new ArrayList<>();
        if(spec.mode.equals("all")) {
            int step=spec.layout==0?16384:spec.layout==1?8192:2048;
            // Local border samples reuse three cold regions instead of surveying twelve.
            int[][] centers={{-2*step-1,-step-1},{-17,-1},{2*step-1,step-1}},offsets={{-17,-1},{0,0},{1,1},{17,33}};
            for(int i=0;i<centers.length;i++)for(int j=0;j<offsets.length;j++)result.add(new Point("mixed-grid-"+i+"-"+j,centers[i][0]+offsets[j][0],centers[i][1]+offsets[j][1]));
        }else if(spec.mode.equals("northern_divide")) {
            for(int x:new int[]{-1281,-1,1279})for(int z:new int[]{-1281,-1,1279})result.add(new Point("divide-core",x,z));
        }else {
            var land=world.terrain.tropical();var cays=negativeChain(land);
            for(int i=0;i<3;i++) {
                var cay=cays.get(i);var neighbor=cays.get(i==2?1:i+1);
                result.add(new Point("cay-center-"+i,(int)Math.round(cay.x()),(int)Math.round(cay.z())));
                result.add(new Point("cay-shore-"+i,(int)Math.round(cay.x()+cay.radius()*.55),(int)Math.round(cay.z())));
                result.add(new Point("cay-water-gap-"+i,(int)Math.round((cay.x()+neighbor.x())/2),(int)Math.round((cay.z()+neighbor.z())/2)));
            }
            var ordinary=island(land,false);var volcano=island(land,true);
            for(int offset:new int[]{0,64,256,512,-256,-512})result.add(new Point("ordinary-"+offset,(int)Math.round(ordinary.x()+Math.cos(ordinary.angle())*offset),(int)Math.round(ordinary.z()+Math.sin(ordinary.angle())*offset)));
            for(int offset:new int[]{0,33,54,94})result.add(new Point("volcano-"+offset,(int)Math.round(volcano.x())+offset,(int)Math.round(volcano.z())));
            result.add(new Point("ocean-negative-edge",-2401,-2401));result.add(new Point("ocean-origin-edge",-1,-1));
        }
        return List.copyOf(result);
    }
    private static List<TropicalIslandLandform.Cay> negativeChain(TropicalIslandLandform land) {
        for(int gx=-4;gx<=-2;gx++)for(int gz=-4;gz<=-2;gz++){var cays=land.smallCaysAt(gx,gz);if(cays.size()>=3)return cays;}
        throw new AssertionError("No bounded negative-coordinate cay fixture");
    }
    private static TropicalIslandLandform.Island island(TropicalIslandLandform land,boolean volcano) {
        for(int gx=-4;gx<=4;gx++)for(int gz=-4;gz<=4;gz++){var island=land.islandAt(gx,gz);if(island.volcano()==volcano)return island;}
        throw new AssertionError("No bounded tropical island fixture volcano="+volcano);
    }
    private static List<Cell> cells(Spec spec,WorldgenContext world)throws Exception {
        if(!spec.mode.equals("tropical_archipelago"))return List.of();
        Set<Cell> result=new LinkedHashSet<>();var decorator=new TropicalDecorator(world);
        Method palms=TropicalDecorator.class.getDeclaredMethod("cayPalmsAt",TropicalIslandLandform.Cay.class);palms.setAccessible(true);
        int accepted=0;
        for(var cay:negativeChain(world.terrain.tropical()).subList(0,3)) {
            var anchors=(Map<?,?>)palms.invoke(decorator,cay);
            List<Long> keys=anchors.keySet().stream().map(k->(Long)k).sorted().toList();accepted+=keys.size();
            for(long key:keys)result.add(new Cell((int)(key>>32),(int)key,false));
            int gx=Math.floorDiv((int)Math.round(cay.x()),8),gz=Math.floorDiv((int)Math.round(cay.z()),8);
            result.add(new Cell(gx,gz,false));result.add(new Cell(gx+1,gz,false));result.add(new Cell(gx*2,gz*2,true));
        }
        check(accepted>0,"No production cay palm fingerprint anchors for seed "+spec.seed);
        var ordinary=island(world.terrain.tropical(),false);
        int x=(int)Math.round(ordinary.x()+Math.cos(ordinary.angle())*ordinary.radius()*.4),z=(int)Math.round(ordinary.z()+Math.sin(ordinary.angle())*ordinary.radius()*.4);
        int jungle=0;
        for(int dx=-1;dx<=2;dx++)for(int dz=-1;dz<=2;dz++) {
            var cell=new Cell(Math.floorDiv(x,8)+dx,Math.floorDiv(z,8)+dz,false);result.add(cell);
            var fingerprint=feature(decorator,cell);if(fingerprint.get("present").getAsBoolean()&&!fingerprint.get("palm").getAsBoolean())jungle++;
        }
        check(jungle>0,"No bounded ordinary-island canopy fingerprint for seed "+spec.seed);
        result.add(new Cell(Math.floorDiv(x,4),Math.floorDiv(z,4),true));
        return List.copyOf(result);
    }
    private static List<Point> readPoints(JsonArray rows) {
        List<Point> result=new ArrayList<>();for(var element:rows){var row=element.getAsJsonObject();result.add(new Point(row.get("tag").getAsString(),row.get("x").getAsInt(),row.get("z").getAsInt()));}return List.copyOf(result);
    }
    private static List<Cell> readCells(JsonArray rows) {
        List<Cell> result=new ArrayList<>();for(var element:rows){var row=element.getAsJsonObject();result.add(new Cell(row.get("cellX").getAsInt(),row.get("cellZ").getAsInt(),row.get("lower").getAsBoolean()));}return List.copyOf(result);
    }
    private static JsonObject snapshot(Spec spec,WorldgenContext world,List<Point> points,List<Cell> cells,boolean reverse)throws Exception {
        var result=new JsonObject();result.addProperty("format",FORMAT);result.addProperty("key",spec.key());result.addProperty("seed",spec.seed);result.addProperty("mode",spec.mode);
        result.addProperty("layout",spec.layout);result.addProperty("environment",spec.environment);result.addProperty("terrain",spec.terrain);
        result.addProperty("savedSet",spec.saved==null?"implicit":String.join(",",spec.saved));var ids=new JsonArray();for(var p:world.provinces.registeredProvinces())ids.add(p.id().toString());result.add("registeredProvinceIds",ids);
        JsonObject[] columns=new JsonObject[points.size()],features=new JsonObject[cells.size()];var decorator=new TropicalDecorator(world);
        // Reverse also swaps subsystem order, so feature prewarming cannot hide a column discrepancy.
        if(reverse)for(int i=cells.size()-1;i>=0;i--)features[i]=feature(decorator,cells.get(i));
        for(int n=0;n<points.size();n++){int i=reverse?points.size()-1-n:n;columns[i]=column(world,points.get(i));}
        if(!reverse)for(int i=0;i<cells.size();i++)features[i]=feature(decorator,cells.get(i));
        var columnArray=new JsonArray();for(var row:columns)columnArray.add(row);result.add("columns",columnArray);
        var featureArray=new JsonArray();for(var row:features)featureArray.add(row);result.add("features",featureArray);return result;
    }
    private static void exact(JsonObject object,String key,double value){object.addProperty(key,Double.toHexString(value));}
    private static JsonObject column(WorldgenContext world,Point p) {
        int x=p.x,z=p.z;var t=world.terrain.sampleAt(x,z);var c=world.climate.sampleAt(x,z);var h=world.hydrology.sampleAt(x,z);var s=world.surface.sampleAt(x,z);var v=s.vegetation();var water=s.water();var province=world.provinces.sampleAt(x,z);
        var row=new JsonObject();row.addProperty("tag",p.tag);row.addProperty("x",x);row.addProperty("z",z);
        var placement=new JsonObject();placement.addProperty("primary",province.primary().id().toString());placement.addProperty("secondary",province.secondary().id().toString());exact(placement,"primaryInfluence",province.primaryInfluence());exact(placement,"distanceToBoundary",province.distanceToBoundary());
        var weights=new JsonArray();for(var influence:world.provinces.weightedInfluencesAt(x,z)){var weight=new JsonObject();weight.addProperty("id",influence.province().id().toString());exact(weight,"weight",influence.weight());weights.add(weight);}placement.add("weights",weights);row.add("province",placement);
        var terrain=new JsonObject();terrain.addProperty("elevation",t.elevation());exact(terrain,"preciseElevation",t.preciseElevation());exact(terrain,"continental",t.continental());exact(terrain,"mountainFactor",t.mountainFactor());exact(terrain,"valleyFactor",t.valleyFactor());exact(terrain,"detail",t.detail());terrain.addProperty("primary",t.primaryProvince().id().toString());terrain.addProperty("secondary",t.secondaryProvince().id().toString());exact(terrain,"primaryInfluence",t.primaryInfluence());row.add("terrain",terrain);
        var climate=new JsonObject();exact(climate,"temperature",c.temperature());exact(climate,"moisture",c.moisture());climate.addProperty("band",c.band().name());climate.addProperty("province",c.dominantProvince().id().toString());row.add("climate",climate);
        var hydro=new JsonObject();hydro.addProperty("type",h.type().name());exact(hydro,"surfaceElevation",h.surfaceElevation());hydro.addProperty("waterfall",h.waterfall());exact(hydro,"channelStrength",h.channelStrength());exact(hydro,"flowDirectionRadians",h.flowDirectionRadians());hydro.addProperty("province",h.dominantProvince().id().toString());hydro.addProperty("bedY",water.bedY());hydro.addProperty("waterY",water.waterY());hydro.addProperty("columnType",water.type().name());hydro.addProperty("columnWaterfall",water.waterfall());exact(hydro,"flow",water.flow());exact(hydro,"bankMoisture",water.bankMoisture());row.add("hydrology",hydro);
        var vegetation=new JsonObject();vegetation.addProperty("zone",v.zone().name());exact(vegetation,"canopyDensity",v.canopyDensity());vegetation.addProperty("primarySpecies",v.primarySpecies().name());vegetation.addProperty("secondarySpecies",v.secondarySpecies().name());exact(vegetation,"primarySpeciesShare",v.primarySpeciesShare());exact(vegetation,"understoryDensity",v.understoryDensity());vegetation.addProperty("groundCover",v.groundCover().name());vegetation.addProperty("dominantWildflower",v.dominantWildflower().name());vegetation.addProperty("secondaryWildflower",v.secondaryWildflower().name());vegetation.addProperty("province",v.dominantProvince().id().toString());row.add("vegetation",vegetation);
        var surface=new JsonObject();surface.add("top",block(s.top()));surface.addProperty("soilDepth",s.soilDepth());exact(surface,"slope",s.slope());surface.addProperty("snow",s.snow());surface.addProperty("talus",s.talus());surface.add("rockBelow",block(world.surface.rockAt(x,water.bedY()-1,z)));surface.add("rockDeep",block(world.surface.rockAt(x,water.bedY()-20,z)));row.add("surface",surface);return row;
    }
    private static JsonObject block(BlockState state) {
        var result=new JsonObject();result.addProperty("id",BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());var properties=new JsonObject();
        state.getValues().sorted(Comparator.comparing(e->e.property().getName())).forEach(e->properties.addProperty(e.property().getName(),e.valueName()));result.add("properties",properties);return result;
    }
    private static JsonObject feature(TropicalDecorator decorator,Cell cell)throws Exception {
        Method method=TropicalDecorator.class.getDeclaredMethod("feature",int.class,int.class,boolean.class);method.setAccessible(true);
        var result=new JsonObject();result.addProperty("cellX",cell.x);result.addProperty("cellZ",cell.z);result.addProperty("lower",cell.lower);
        var value=(Optional<?>)method.invoke(decorator,cell.x,cell.z,cell.lower);result.addProperty("present",value.isPresent());if(value.isEmpty())return result;
        Object tree=value.get();result.addProperty("rootY",(Integer)access(tree,"rootY"));result.addProperty("palm",(Boolean)access(tree,"palm"));var shape=(PalmGeometry.Shape)access(tree,"shape");
        var voxels=new ArrayList<>(shape.voxels());voxels.sort(Comparator.comparingInt(PalmGeometry.Voxel::x).thenComparingInt(PalmGeometry.Voxel::y).thenComparingInt(PalmGeometry.Voxel::z).thenComparing(v->v.kind().name()));
        var geometry=new JsonArray();for(var v:voxels){var voxel=new JsonArray();voxel.add(v.x());voxel.add(v.y());voxel.add(v.z());voxel.add(v.kind().name());voxel.add(v.axis().name());voxel.add(v.distance());geometry.add(voxel);}
        result.addProperty("voxelCount",voxels.size());result.addProperty("geometrySha256",sha(geometry.toString()));return result;
    }
    private static Object access(Object object,String name)throws Exception {var method=object.getClass().getDeclaredMethod(name);method.setAccessible(true);return method.invoke(object);}
    private static String sha(String value)throws Exception {return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}
}
