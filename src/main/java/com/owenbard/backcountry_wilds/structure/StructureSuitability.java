package com.owenbard.backcountry_wilds.structure;
import com.google.gson.*;
import com.owenbard.backcountry_wilds.Backcountry;
import com.owenbard.backcountry_wilds.structure.TerrainSuitability.*;
import com.owenbard.backcountry_wilds.worldgen.*;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.structure.*;

/** Validates complete proposed starts before registration, using shared authoritative terrain. */
public final class StructureSuitability {
    private static final Map<String,Profile> PROFILES=new HashMap<>();
    private static final Map<String,String> OVERRIDES=new HashMap<>();
    public static final int TOTAL_SAMPLE_LIMIT=4096;
    private static final TagKey<Structure> EXEMPT=tag("terrain_validation_exempt"),AQUATIC=tag("aquatic_structures"),
        COMPLEX=tag("flat_surface_complexes"),RUGGED=tag("rugged_surface_structures");
    static {
        try(var reader=new InputStreamReader(Objects.requireNonNull(StructureSuitability.class.getResourceAsStream("/data/backcountry_wilds/backcountry_wilds/structure_suitability.json")),StandardCharsets.UTF_8)) {
            var json=JsonParser.parseReader(reader).getAsJsonObject();
            for(var entry:json.getAsJsonObject("profiles").entrySet()) {
                var p=entry.getValue().getAsJsonObject();PROFILES.put(entry.getKey(),new Profile(
                    p.get("max_range").getAsDouble(),p.get("max_variance").getAsDouble(),p.get("max_slope").getAsDouble(),
                    p.get("max_wet_fraction").getAsDouble(),p.get("max_water_depth").getAsInt(),p.get("max_support_gap").getAsInt(),p.get("max_samples").getAsInt()));
            }
            for(var entry:json.getAsJsonObject("structure_overrides").entrySet())OVERRIDES.put(entry.getKey(),entry.getValue().getAsString());
        }catch(Exception e){throw new IllegalStateException("Structure suitability tuning",e);}
    }
    private StructureSuitability() {}
    private static TagKey<Structure> tag(String path){return TagKey.create(Registries.STRUCTURE,Backcountry.id(path));}
    public static Profile profile(String category){return Objects.requireNonNull(PROFILES.get(category),category);}
    public static boolean exempt(Holder<Structure> holder) {
        var structure=holder.value();var step=structure.step();
        return holder.is(EXEMPT)||holder.is(AQUATIC)||step==GenerationStep.Decoration.UNDERGROUND_STRUCTURES
            ||step==GenerationStep.Decoration.STRONGHOLDS||step==GenerationStep.Decoration.UNDERGROUND_DECORATION
            ||structure.terrainAdaptation()==TerrainAdjustment.BURY||structure.terrainAdaptation()==TerrainAdjustment.ENCAPSULATE;
    }
    public static String category(Holder<Structure> holder) {
        String override=OVERRIDES.get(holder.getRegisteredName());if(override!=null)return override;
        return holder.is(COMPLEX)?"flat_complex":holder.is(RUGGED)?"rugged":"surface_building";
    }
    public static Result validate(Holder<Structure> holder,StructureStart start,WorldgenContext world) {
        if(!start.isValid()||exempt(holder))return new Result(true,"exempt",0,0,0,0,0,0);
        var box=start.getBoundingBox();var center=box.getCenter();
        // Modded underground starts may use the surface step: infer wholly buried geometry.
        // Vanilla scattered features use provisional Y64 and project to the surface
        // during postProcess. Their low initial boxes do not imply underground placement.
        boolean modded=!holder.unwrapKey().orElseThrow().identifier().getNamespace().equals("minecraft");
        boolean projectsToGround=start.getPieces().stream().anyMatch(piece->piece instanceof ScatteredFeaturePiece);
        if(modded&&!projectsToGround&&box.maxY()<world.hydrology.columnAt(center.getX(),center.getZ()).bedY()-12) {
            boolean buried=true;
            for(int x:new int[]{box.minX(),center.getX(),box.maxX()})
                for(int z:new int[]{box.minZ(),center.getZ(),box.maxZ()})
                    if(box.maxY()>=world.hydrology.columnAt(x,z).bedY()-12)buried=false;
            if(buried)return new Result(true,"buried structure",9,0,0,0,0,0);
        }
        String category=category(holder);Profile p=profile(category);int samples=0;
        Result result=new Result(true,"accepted",0,0,0,0,0,0);
        if(category.equals("flat_complex")) {
            result=sample(world,box,p,false,false);samples+=result.samples();if(!result.accepted())return result;
        }
        for(var piece:start.getPieces()) {
            if(samples+49>TOTAL_SAMPLE_LIMIT)return new Result(false,"footprint sampling budget",samples,0,0,0,0,0);
            var b=piece.getBoundingBox();
            var small=new Profile(p.maxRange(),p.maxVariance(),p.maxSlope(),p.maxWetFraction(),p.maxWaterDepth(),p.maxSupportGap(),49);
            result=sample(world,b,small,true,piece instanceof ScatteredFeaturePiece);samples+=result.samples();
            if(!result.accepted())return new Result(false,result.reason(),samples,result.min(),result.max(),result.mean(),result.variance(),result.slope());
        }
        return new Result(true,"accepted",samples,result.min(),result.max(),result.mean(),result.variance(),result.slope());
    }
    private static Result sample(WorldgenContext world,BoundingBox b,Profile p,boolean supports,boolean projected) {
        return TerrainSuitability.evaluate(b.minX(),b.minZ(),b.maxX(),b.maxZ(),p,(x,z)->{
            var water=world.hydrology.columnAt(x,z);var opening=world.terrain.openingAt(x,z);
            int footing=world.terrainRevision>=2&&projected?water.bedY()+1:b.minY();
            boolean supported=!supports||footing-water.bedY()<=p.maxSupportGap();
            if(supports&&opening.present()&&opening.bottom()<=footing&&opening.top()>=footing-1)supported=false;
            if(supports&&world.terrainRevision>=2)for(int y=footing-1;y>=footing-3;y--)
                if(y>=65&&y<=water.bedY()&&world.surface.cliffRecessAt(x,y,z))supported=false;
            return new Point(water.bedY(),world.terrain.slopeAt(x,z),Math.max(0,water.waterY()-water.bedY()),world.terrain.lavaPlaneAt(x,z)>=0,supported);
        });
    }
    public static void debug(Holder<Structure> holder,StructureStart start,WorldgenContext world,Result result) {
        if(FabricLoader.getInstance().isDevelopmentEnvironment()&&Boolean.getBoolean("backcountry_wilds.structureDebug")) {
            var pos=start.getChunkPos();Backcountry.LOGGER.info("STRUCTURE {} at {}: {} reason={} samples={} range={} variance={} slope={} province={}",
                holder.getRegisteredName(),pos,result.accepted(),result.reason(),result.samples(),result.max()-result.min(),result.variance(),result.slope(),world.provinces.describeAt(pos.getMiddleBlockX(),pos.getMiddleBlockZ()));
        }
    }
}
