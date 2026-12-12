package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import com.owenbard.backcountry_wilds.hydrology.engine.*;
import com.owenbard.backcountry_wilds.vegetation.engine.VegetationZone;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import java.nio.file.*;
import java.util.*;

/** Reproducible engine checks and a numerical atlas; no external test dependency. */
public final class WorldgenRegression {
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); ProvinceRegistry.bootstrap();
        if(args.length>0&&args[0].equals("dhhorizon")){WildsHorizonChecks.run();return;}
        if(args.length>0&&args[0].equals("wilds")){WildsChecks.run();return;}
        if(args.length>0&&args[0].equals("wilds20")){WildsChecks.runTrueScale(12,20);return;}
        if(args.length>0&&args[0].startsWith("wilds-historical-")){WildsChecks.runHistorical(Integer.parseInt(args[0].substring(17)));return;}
        if(args.length>0&&args[0].equals("realcanyons")){com.owenbard.backcountry_wilds.terrain.engine.RealCanyonChecks.main(new String[0]);return;}
        if(args.length>0&&args[0].equals("regionaldem")){RegionalTopographyIntegrationChecks.run();return;}
        if(args.length>0&&args[0].equals("regionalrelease")){
            RegionalTopographyIntegrationChecks.run();
            com.owenbard.backcountry_wilds.terrain.engine.RealCanyonChecks.main(new String[0]);
            MountainBiomeLocateChecks.run();
            WildsChecks.runTrueScale(12,20);
            WildsChecks.run();
            return;
        }
        if(args.length>0&&args[0].equals("mountainbiomelocate")){MountainBiomeLocateChecks.run();return;}
        if(args.length>0&&args[0].equals("lakespill")){LakeSpillChecks.run();return;}
        if(args.length>0&&args[0].equals("slopeshares")){WildsChecks.slopeShares();return;}
        if(args.length>0&&args[0].startsWith("chunkbench")){com.owenbard.backcountry_wilds.worldgen.ChunkGenBench.run(args[0].length()>10?args[0].substring(11):"run");return;}
        if(args.length>0&&args[0].equals("ancient")){AncientRainforestChecks.run();return;}
        if(args.length>0&&args[0].equals("trees")){TreeArchitectureChecks.run();return;}
        if(args.length>0&&args[0].equals("lightertrees")){TreeArchitectureChecks.lighterCrowns();TreeArchitectureChecks.run();return;}
        if(args.length>0&&args[0].equals("junglecrowns")){TreeArchitectureChecks.jungleStructure();return;}
        if(args.length>0&&args[0].equals("graniteflanks")){GraniteRefinementChecks.brokenFlanks();return;}
        if(args.length>0&&args[0].equals("uplandprovinces")){UplandProvinceChecks.run();return;}
        if(args.length>0&&args[0].equals("adjacency")){ProvinceAdjacencyChecks.run();return;}
        if(args.length>0&&args[0].equals("013optimization")){CacheLifetimeChecks.run();AdvancedRegionalChecks.run();OptimizationProbe.run("after");MultiProvinceChecks.preservation();FrozenNorthernChecks.run(false);return;}
        if(args.length>0&&args[0].equals("013core")){CacheLifetimeChecks.run();CascadeLushChecks.run();LakeFedCascadeChecks.run();OptimizationProbe.run("after");return;}
        if(args.length>0&&args[0].equals("cascadeoutlets")){LakeFedCascadeChecks.run();return;}
        if(args.length>0&&args[0].equals("cascadelush")){CascadeLushChecks.run();return;}
        if(args.length>0&&args[0].startsWith("optimization-")){OptimizationProbe.run(args[0].substring(13));return;}
        if(args.length>0&&args[0].equals("cascaderelease")){
            CascadeChecks.run();CascadeChecks.flows();CascadeChecks.atlas();BorderWaterChecks.run();PlainsRockChecks.run();
            EnvironmentRestorationChecks.run();MountainFaceRestorationChecks.run();EnvironmentalDetailChecks.run();RestoredDrainageChecks.run();OrganicFlowerChecks.run();SmallUpdateChecks.run();return;
        }
        if(args.length>0&&args[0].equals("cascadeflows")){CascadeChecks.flows();return;}
        if(args.length>0&&args[0].equals("cascadeatlas")){CascadeChecks.atlas();return;}
        if(args.length>0&&args[0].equals("cascade")){CascadeChecks.run();return;}
        if(args.length>0&&args[0].equals("borderwater")){BorderWaterChecks.run();return;}
        if(args.length>0&&args[0].equals("mountainwatercourses")){BorderWaterChecks.flows();return;}
        if(args.length>0&&args[0].equals("plainsrocks")){PlainsRockChecks.run();return;}
        if(args.length>0&&args[0].equals("restorationrelease")) {
            EnvironmentRestorationChecks.run();MountainFaceRestorationChecks.run();EnvironmentalDetailChecks.run();
            RestoredDrainageChecks.run();OrganicFlowerChecks.run();SmallUpdateChecks.run();return;
        }
        if(args.length>0&&args[0].equals("restoreddrainage")){RestoredDrainageChecks.run();return;}
        if(args.length>0&&args[0].equals("detailpieces")){EnvironmentalDetailChecks.main(new String[0]);return;}
        if(args.length>0&&args[0].equals("mountainfaces")){MountainFaceRestorationChecks.run();return;}
        if(args.length>0&&args[0].equals("restoration")){EnvironmentRestorationChecks.audit();EnvironmentRestorationChecks.run();return;}
        if(args.length>0&&args[0].equals("smallupdate")){OrganicFlowerChecks.run();SmallUpdateChecks.run();return;}
        if(args.length>0&&args[0].equals("alpineecology")){AlpineEcologyChecks.run();GraniteCrownChecks.run();return;}
        if(args.length>0&&args[0].equals("canyonwalls")){AdvancedCanyonWallChecks.run();return;}
        if(args.length>0&&args[0].equals("advancedtropical")){AdvancedTropicalShapeChecks.run();TinyCayEcologyChecks.runAdvanced();return;}
        if(args.length>0&&args[0].equals("glacialcover")){GlacialLakeChecks.run();return;}
        if(args.length>0&&args[0].equals("advancedmigration")){AdvancedProvinceMigrationChecks.run();return;}
        if(args.length>0&&args[0].equals("advanced")) {
            AdvancedFieldChecks.run();AdvancedLandformChecks.run();AdvancedGeologicalChecks.run();AdvancedRegionalChecks.run();
            AdvancedProfileBehaviorChecks.run();AdvancedDensityChecks.run();AdvancedCliffSurvey.main(new String[]{"0"});AdvancedExtensionChecks.run();AdvancedDisabledProfileChecks.run();EnvironmentalResponseChecks.run();AdvancedDivideChecks.run();AdvancedRegionalPerformance.run();return;
        }
        if(args.length>0&&args[0].equals("cachelifetime")){CacheLifetimeChecks.run();return;}
        if(args.length>0&&args[0].equals("tropicalcraters")){TropicalRuntimeCraterChecks.run();return;}
        if(args.length>0&&args[0].equals("deepoceanbase")){DeepOceanBaseColumnChecks.run();return;}
        if(args.length>0&&args[0].equals("smallcays")){TinyIslandChainChecks.run();TinyCayEcologyChecks.run();return;}
        if(args.length>0&&args[0].equals("tropical")){TropicalChecks.run();DeepOceanBaseColumnChecks.run();TropicalTreeChecks.run();TropicalWaterChecks.run();TropicalMountainChecks.run();TropicalRuntimeCraterChecks.run();PalmSpacingChecks.run();TinyIslandChainChecks.run();TinyCayEcologyChecks.run();return;}
        if(args.length>0 && args[0].equals("gradedredpalette")){RedPaletteChecks.run();return;}
        if(args.length>0 && args[0].equals("legacyfixtures")){MultiProvinceChecks.preservation();MultiProvinceChecks.redPreservation(false);FrozenNorthernChecks.run(false);return;}
        if(args.length>0 && args[0].equals("terrainperformance")){TerrainPerformanceChecks.run();return;}
        if(args.length>0 && args[0].equals("fracturedridges")){TerrainUpgradeChecks.fracturedRidges();return;}
        if(args.length>0 && args[0].equals("terrainupgrade")){TerrainUpgradeChecks.foundation();TerrainUpgradeChecks.fracturedRidges();RegionalTopographyChecks.run();TerrainProfileChecks.run();TerrainUpgradeChecks.morphology();TerrainUpgradeChecks.seams();SurfaceGeometryChecks.run();RedPaletteChecks.run();return;}
        if(args.length>0 && args[0].equals("compactlayout")){TerrainUpgradeChecks.placement();return;}
        if(args.length>0 && args[0].equals("terrainfoundation")){TerrainUpgradeChecks.foundation();return;}
        if(args.length>0 && args[0].equals("regionaltopography")){RegionalTopographyChecks.run();return;}
        if(args.length>0 && args[0].equals("upgradedmorphology")){TerrainUpgradeChecks.morphology();return;}
        if(args.length>0 && args[0].equals("terrainseams")){TerrainUpgradeChecks.seams();return;}
        if(args.length>0 && args[0].equals("terrainprofiles")){TerrainProfileChecks.run();return;}
        if(args.length>0 && args[0].equals("sharedwater")){SharedWaterChecks.run();return;}
        if(args.length>0 && args[0].equals("surfacegeometry")){SurfaceGeometryChecks.run();return;}
        if(args.length>0 && args[0].equals("terrainfields")){TerrainFieldSurvey.run();return;}
        if(args.length>0 && args[0].equals("waterroutingsurvey")){WaterRoutingSurvey.run();return;}
        if(args.length>0 && args[0].equals("environmentrevision")){ConnectedWaterChecks.revision();return;}
        if(args.length>0 && args[0].equals("terracottapalette")){ConnectedWaterChecks.palette();return;}
        if(args.length>0 && args[0].equals("connectedwater")){ConnectedWaterChecks.network();return;}
        if(args.length>0 && args[0].equals("redmainrivers")){ConnectedWaterChecks.redRivers();return;}
        if(args.length>0 && args[0].equals("capturenorthern")){FrozenNorthernChecks.run(true);return;}
        if(args.length>0 && args[0].equals("preservenorthern")){FrozenNorthernChecks.run(false);return;}
        if(args.length>0 && args[0].equals("divideplacement")){DivideChecks.placement();return;}
        if(args.length>0 && args[0].equals("dividemap")){DivideChecks.map();return;}
        if(args.length>0 && args[0].equals("dividegeography")){DivideChecks.geography();return;}
        if(args.length>0 && args[0].equals("dividebasins")){DivideChecks.basins();return;}
        if(args.length>0 && args[0].equals("divideecology")){DivideChecks.ecology();return;}
        if(args.length>0 && args[0].equals("divideconnections")){DivideChecks.connections();return;}
        if(args.length>0 && args[0].equals("divideshape")){DivideChecks.outlines();DivideChecks.ecology();return;}
        if(args.length>0 && args[0].equals("dividepeakprofiles")){DivideChecks.peakProfiles();return;}
        if(args.length>0 && args[0].equals("dividerocksnow")){DivideChecks.roughRockAndSnow();return;}
        if(args.length>0 && args[0].equals("footprints")){DivideChecks.footprints();return;}
        if(args.length>0 && args[0].equals("provincecommands")){ProvinceCommandChecks.run();return;}
        if(args.length>0 && args[0].equals("dividesurvey")){DivideSurvey.run();return;}
        if(args.length>0 && args[0].equals("divide")){DivideChecks.geography();DivideChecks.peakProfiles();DivideChecks.basins();DivideChecks.connections();DivideChecks.outlines();DivideChecks.ecology();DivideChecks.footprints();ProvinceCommandChecks.run();return;}
        if(args.length>0 && args[0].equals("graystone")){GrayStoneChecks.run();return;}
        if(args.length>0 && args[0].equals("northernplacement")){NorthernChecks.placement();return;}
        if(args.length>0 && args[0].equals("northerngeography")){NorthernChecks.geography();return;}
        if(args.length>0 && args[0].equals("northernecology")){NorthernChecks.ecology();return;}
        if(args.length>0 && args[0].equals("structures")){StructureSuitabilityChecks.run();return;}
        if(args.length>0 && args[0].equals("northernorder")){NorthernChecks.order();return;}
        if(args.length>0 && args[0].equals("northerncoasts")){NorthernChecks.coasts();return;}
        if(args.length>0 && args[0].equals("northernrocksupport")){NorthernChecks.rockSupport();return;}
        if(args.length>0 && args[0].equals("northernrockislands")){NorthernChecks.rockIslands();return;}
        if(args.length>0 && args[0].equals("northernwater")){NorthernChecks.waterContinuity();return;}
        if(args.length>0 && args[0].equals("northernshores")){NorthernChecks.shores();return;}
        if(args.length>0 && args[0].equals("northernsurvey")){NorthernSurvey.run();return;}
        if(args.length>0 && args[0].equals("northernatlas")){NorthernChecks.placement();NorthernChecks.geography();NorthernChecks.shores();NorthernChecks.ecology();NorthernChecks.coasts();NorthernSurvey.run();NorthernChecks.rockSupport();NorthernChecks.rockIslands();return;}
        if(args.length>0 && args[0].equals("noarches")){RedCorrectionChecks.noArches();return;}
        if(args.length>0 && args[0].equals("correctionsurvey")){RedCorrectionSurvey.run();return;}
        if(args.length>0 && args[0].equals("redmorphology")){RedCorrectionChecks.morphology();return;}
        if(args.length>0 && args[0].equals("redtributaries")){RedCorrectionChecks.tributaries();return;}
        if(args.length>0 && args[0].equals("redremnants")){RedCorrectionChecks.remnants();return;}
        if(args.length>0 && args[0].equals("redaridity")){RedCorrectionChecks.aridity();return;}
        if(args.length>0 && args[0].equals("redtransitions")){RedCorrectionChecks.transitions();return;}
        if(args.length>0 && args[0].equals("redsurfaceedges")){RedCorrectionChecks.surfaceEndpoints();return;}
        if(args.length>0 && args[0].equals("redcorrwater")){RedCorrectionChecks.waterContinuity();return;}
        if(args.length>0 && args[0].equals("redeffectiveerosion")){RedCorrectionChecks.effectiveErosion();return;}
        if(args.length>0 && args[0].equals("redpalette")){RedCorrectionChecks.groundPalette();return;}
        if(args.length>0 && args[0].equals("redrockyfaces")){RedCorrectionChecks.rockyFaces();return;}
        if(args.length>0 && args[0].equals("redrocksupport")){RedCorrectionChecks.rockSupport();return;}
        if(args.length>0 && args[0].equals("redcorrection")){MultiProvinceChecks.preservation();MultiProvinceChecks.map();RedCorrectionChecks.noArches();RedCorrectionChecks.morphology();RedCorrectionChecks.tributaries();RedCorrectionChecks.remnants();RedCorrectionChecks.effectiveErosion();RedCorrectionChecks.aridity();RedCorrectionChecks.transitions();RedCorrectionChecks.surfaceEndpoints();RedCorrectionChecks.waterContinuity();RedCorrectionChecks.groundPalette();RedCorrectionChecks.rockyFaces();RedCorrectionChecks.rockSupport();return;}
        if(args.length>0 && args[0].equals("redcorrectiongeometry")){MultiProvinceChecks.preservation();RedCorrectionChecks.noArches();RedCorrectionChecks.morphology();RedCorrectionChecks.tributaries();RedCorrectionChecks.remnants();return;}
        if(args.length>0 && args[0].equals("northern")){MultiProvinceChecks.preservation();MultiProvinceChecks.redPreservation(false);MultiProvinceChecks.map();NorthernChecks.placement();NorthernChecks.geography();NorthernChecks.shores();NorthernChecks.ecology();NorthernChecks.waterContinuity();StructureSuitabilityChecks.run();return;}
        if(args.length>0 && args[0].equals("capture")){MultiProvinceChecks.capture();return;}
        if(args.length>0 && args[0].equals("capturered")){MultiProvinceChecks.redPreservation(true);return;}
        if(args.length>0 && args[0].equals("preservered")){MultiProvinceChecks.redPreservation(false);return;}
        if(args.length>0 && args[0].equals("preservation")){MultiProvinceChecks.preservation();return;}
        if(args.length>0 && args[0].equals("provinces")){MultiProvinceChecks.map();return;}
        if(args.length>0 && args[0].equals("redgeography")){MultiProvinceChecks.preservation();MultiProvinceChecks.geography();return;}
        if(args.length>0 && args[0].equals("redecology")){MultiProvinceChecks.ecology();MultiProvinceChecks.preservation();return;}
        if(args.length>0 && args[0].equals("survey")){ProvinceSurvey.run();return;}
        if(args.length>0 && args[0].equals("redwater")){redWaterChecks();return;}
        if(args.length>0 && args[0].equals("redsoil")){MultiProvinceChecks.woodlandSoil();return;}
        if(args.length>0 && args[0].equals("redtaper")){redTaperCheck();return;}
        if(args.length>0 && args[0].equals("groveblend")){groveBlendCheck();return;}
        if(args.length>0 && args[0].equals("refinement")){GraniteRefinementChecks.run();return;}
        if(args.length>0 && args[0].equals("geography")){GraniteRefinementChecks.geography();return;}
        if(args.length>0 && args[0].equals("walls")){GraniteRefinementChecks.walls();return;}
        if(args.length>0 && args[0].equals("highplants")){GraniteRefinementChecks.highPlants();return;}
        CacheLifetimeChecks.run();
        long start = System.nanoTime();
        var a = new WorldgenContext(8675309); var b = new WorldgenContext(8675309); var c = new WorldgenContext(-271828);
        landscapeChecks(a);
        if(args.length>0 && args[0].equals("landscape"))return;
        int min = 999, max = -999, different = 0;
        int[] zones = new int[5];
        StringBuilder atlas = new StringBuilder("x,z,elevation,zone,dome,slope\n");
        List<int[]> points = new ArrayList<>();
        for (int x = -8192; x <= 8192; x += 128) for (int z = -8192; z <= 8192; z += 128) {
            int h = a.terrain.elevationAt(x, z);
            min = Math.min(min, h); max = Math.max(max, h);
            check(h >= 64 && h <= 500, "Terrain outside design range");
            check(h == b.terrain.elevationAt(x, z), "Seed repeatability");
            if (h != c.terrain.elevationAt(x, z)) different++;
            var band = a.climate.sampleAt(x, z).band();
            int zone = band.name().equals("ALPINE") ? 4 : band.name().equals("SUBALPINE") ? 3 : h < 64 + 436*.17 ? 0 : h < 64+436*.36 ? 1 : 2;
            zones[zone]++;
            atlas.append(x).append(',').append(z).append(',').append(h).append(',').append(zone).append(',').append(a.terrain.domeAt(x,z)).append(',').append(a.terrain.slopeAt(x,z)).append('\n');
            if (points.size() < 5 && zone == points.size()) points.add(new int[]{x,z});
        }
        check(different > 15000, "Different seeds must differ");
        check(max > 360, "Major summits missing: " + max);
        for (int count : zones) check(count > 0, "An elevation zone is unreachable: " + Arrays.toString(zones));
        System.out.println("Terrain range=" + min + ".." + max + " zones=" + Arrays.toString(zones));
        System.out.println("Representative zones=" + points.stream().map(Arrays::toString).toList());
        int regionalLakes=0, alpineLakes=0, waterfalls=0;
        StringBuilder waterAtlas = new StringBuilder("x,z,bed,water,type,waterfall\n");
        List<int[]> lakeExamples = new ArrayList<>();
        // Survey each watershed tile together. Scanning one long column at a time repeatedly
        // evicted its neighbors and flooded the same lakes four times for this sparse atlas.
        for(int tileX=-8192;tileX<=8192;tileX+=256)for(int tileZ=-8192;tileZ<=8192;tileZ+=256)
            for(int x=tileX;x<tileX+256&&x<=8192;x+=64)for(int z=tileZ;z<tileZ+256&&z<=8192;z+=64) {
            var w=a.hydrology.columnAt(x,z);
            if(w.type()==WaterFeatureType.LAKE||w.type()==WaterFeatureType.ALPINE_LAKE) {
                regionalLakes++;if(w.type()==WaterFeatureType.ALPINE_LAKE)alpineLakes++;
                if(lakeExamples.size()<12)lakeExamples.add(new int[]{x,z,w.waterY()});
            }
            if(w.waterfall())waterfalls++;
            waterAtlas.append(x).append(',').append(z).append(',').append(w.bedY()).append(',').append(w.waterY()).append(',').append(w.type()).append(',').append(w.waterfall()).append('\n');
        }
        System.out.println("Regional lakes="+regionalLakes+" alpine="+alpineLakes+" waterfalls="+waterfalls+" examples="+lakeExamples.stream().map(Arrays::toString).toList());
        check(regionalLakes>0 && alpineLakes>0, "Missing mountain lakes");
        int wet = 0, lakes = 0, channels = 0;
        List<int[]> waterPoints = new ArrayList<>();
        for (int x = -256; x < 256; x += 4) for (int z = -256; z < 256; z += 4) {
            var w = a.hydrology.columnAt(x,z);
            check(w.bedY() >= 48 && w.bedY() <= 500, "Invalid channel bed");
            check(!w.wet() || w.waterY() > w.bedY(), "Water without depth");
            if (w.wet()) {
                wet++;
                if(w.type() == WaterFeatureType.LAKE || w.type() == WaterFeatureType.ALPINE_LAKE) lakes++; else channels++;
                if(waterPoints.size()<10) waterPoints.add(new int[]{x,z});
            }
        }
        check(wet > 0 && channels > 0, "No flowing water generated");
        // Negative coordinates, chunk boundaries, and hydrology cache tile boundaries.
        for (int x : new int[]{-257,-256,-255,-17,-16,-15,-1,0,1,15,16,17,255,256,257}) for(int z : new int[]{-257,-1,0,255,256}) {
            check(a.hydrology.columnAt(x,z).equals(b.hydrology.columnAt(x,z)), "Water changed across cache/generation order at " + x + "," + z);
            var s=a.surface.sampleAt(x,z);
            check(!s.water().wet() || s.vegetation().canopyDensity()==0, "Trees under water");
        }
        // Recreate a world on a different worker to catch shared caches and nondeterministic state.
        var expected=a.hydrology.columnAt(-256,255);
        var future=java.util.concurrent.CompletableFuture.supplyAsync(()->new WorldgenContext(8675309).hydrology.columnAt(-256,255));
        check(expected.equals(future.join()), "Thread-dependent generation");
        Path output=Path.of("build", "reports", "worldgen");Files.createDirectories(output);
        Files.writeString(output.resolve("atlas.csv"),atlas);
        Files.writeString(output.resolve("water-atlas.csv"),waterAtlas);
        String report="Seed: 8675309\nTerrain: "+min+".."+max+"\nZones: "+Arrays.toString(zones)+"\nWet samples: "+wet+" (lake="+lakes+", channel="+channels+")\nWater examples: "+waterPoints.stream().map(Arrays::toString).toList()+"\nSeconds: "+((System.nanoTime()-start)/1e9)+"\n";
        Files.writeString(output.resolve("engine-checks.txt"),report);System.out.println(report);
        GraniteRefinementChecks.walls();GraniteRefinementChecks.geography();GraniteRefinementChecks.run();GraniteRefinementChecks.highPlants();
        MultiProvinceChecks.map();MultiProvinceChecks.preservation();MultiProvinceChecks.geography();groveBlendCheck();
        RedCorrectionChecks.noArches();RedCorrectionChecks.morphology();RedCorrectionChecks.tributaries();RedCorrectionChecks.remnants();RedCorrectionChecks.effectiveErosion();RedCorrectionChecks.aridity();RedCorrectionChecks.transitions();RedCorrectionChecks.surfaceEndpoints();RedCorrectionChecks.waterContinuity();RedCorrectionChecks.groundPalette();RedCorrectionChecks.rockyFaces();RedCorrectionChecks.rockSupport();
        MultiProvinceChecks.redPreservation(false);NorthernChecks.placement();NorthernChecks.geography();NorthernChecks.shores();NorthernChecks.ecology();NorthernChecks.coasts();NorthernChecks.rockSupport();NorthernChecks.rockIslands();NorthernChecks.waterContinuity();GrayStoneChecks.run();StructureSuitabilityChecks.run();
        FrozenNorthernChecks.run(false);DivideChecks.map();DivideChecks.geography();DivideChecks.peakProfiles();DivideChecks.roughRockAndSnow();DivideChecks.basins();DivideChecks.connections();DivideChecks.outlines();DivideChecks.ecology();DivideChecks.footprints();ProvinceCommandChecks.run();
        ConnectedWaterChecks.revision();ConnectedWaterChecks.network();ConnectedWaterChecks.redRivers();ConnectedWaterChecks.palette();
        TerrainUpgradeChecks.foundation();TerrainUpgradeChecks.placement();TerrainUpgradeChecks.fracturedRidges();
        RegionalTopographyChecks.run();TerrainProfileChecks.run();TerrainUpgradeChecks.morphology();TerrainUpgradeChecks.seams();
        SurfaceGeometryChecks.run();RedPaletteChecks.run();SharedWaterChecks.run();
        TropicalChecks.run();DeepOceanBaseColumnChecks.run();TropicalTreeChecks.run();TropicalWaterChecks.run();TropicalMountainChecks.run();TropicalRuntimeCraterChecks.run();PalmSpacingChecks.run();TinyIslandChainChecks.run();TinyCayEcologyChecks.run();
        System.out.println("PASS: bounds, zone coverage, seeds, water depth, borders, parallel sampling");
    }

    private static void landscapeChecks(WorldgenContext world) {
        // The dome in the rejected forest screenshot. Curvature removes its broad incline,
        // measuring small landforms rather than rewarding a taller or steeper smooth ellipse.
        double curvature = 0;
        int samples = 0, sheltered = 0, soilPockets = 0, trenches = 0, flowing = 0, uphill = 0, lakeSteps=0;
        String uphillExample="";
        Set<Long> headings=new HashSet<>();
        for (int x=-8320;x<=-8064;x+=8) for(int z=-7296;z<=-7040;z+=8) {
            double center=world.terrain.sampleAt(x,z).preciseElevation();
            double residual=center-(world.terrain.sampleAt(x-16,z).preciseElevation()+world.terrain.sampleAt(x+16,z).preciseElevation()
                +world.terrain.sampleAt(x,z-16).preciseElevation()+world.terrain.sampleAt(x,z+16).preciseElevation())/4;
            // A wider valley legitimately lowers roughness here. Measure surviving mountain
            // shoulders, rather than requiring the new valley floor to become rocky noise.
            if(world.terrain.sampleAt(x,z).valleyFactor()<.2){curvature+=residual*residual;samples++;}
            var s=world.surface.sampleAt(x,z);
            if(world.terrain.domeAt(x,z)>.5 && s.slope()<.8 && !s.water().wet()) {
                sheltered++; if(s.soilDepth()>0 && !s.talus())soilPockets++;
            }
        }
        for(int x=-256;x<=256;x+=4) for(int z=-256;z<=256;z+=4) {
            var w=world.hydrology.columnAt(x,z);
            if(w.wet() && (w.type()==WaterFeatureType.CREEK||w.type()==WaterFeatureType.RIVER)) {
                flowing++; headings.add(Math.round(w.flow()*10000));
            }
            if(w.wet() && (w.type()==WaterFeatureType.CREEK||w.type()==WaterFeatureType.RIVER)
                && world.terrain.elevationAt(x,z)-w.bedY()>8)trenches++;
        }
        double rms=Math.sqrt(curvature/samples), soilShare=soilPockets/(double)Math.max(1,sheltered);
        // Walk forward through the generated channel field. Similar headings exclude
        // unrelated nearby branches; a downward grade cannot rise along its own tangent.
        for(int x=-256;x<=256;x+=2)for(int z=-256;z<=256;z+=2) {
            var w=world.hydrology.columnAt(x,z);
            if(w.type()==WaterFeatureType.LAKE||w.type()==WaterFeatureType.ALPINE_LAKE) {
                for(int[] offset:new int[][]{{1,0},{0,1}}) {
                    var neighbor=world.hydrology.columnAt(x+offset[0],z+offset[1]);
                    if((neighbor.type()==WaterFeatureType.LAKE||neighbor.type()==WaterFeatureType.ALPINE_LAKE)&&neighbor.waterY()!=w.waterY())lakeSteps++;
                }
            }
            if(!w.wet()||(w.type()!=WaterFeatureType.CREEK&&w.type()!=WaterFeatureType.RIVER))continue;
            int nx=x+(int)Math.round(Math.cos(w.flow())*2),nz=z+(int)Math.round(Math.sin(w.flow())*2);
            var next=world.hydrology.columnAt(nx,nz);
            double angle=Math.abs(Math.atan2(Math.sin(next.flow()-w.flow()),Math.cos(next.flow()-w.flow())));
            if(next.wet()&&next.type()==w.type()&&angle<.2&&next.waterY()>w.waterY()+1) {
                uphill++;uphillExample=x+","+z+" -> "+nx+","+nz+" ("+w.waterY()+" -> "+next.waterY()+")";
            }
        }
        System.out.println("Landscape: curvature RMS="+rms+", dome soil pockets="+soilPockets+"/"+sheltered+", deep channel cuts="+trenches+", stream headings="+headings.size()+"/"+flowing);
        System.out.println("Uphill stream reaches="+uphill+" example="+uphillExample);
        for(int x=-8256;x<=-8000;x+=2)for(int z=-6400;z<=-6144;z+=2) {
            var w=world.hydrology.columnAt(x,z);
            if(w.type()!=WaterFeatureType.LAKE&&w.type()!=WaterFeatureType.ALPINE_LAKE)continue;
            for(int[] offset:new int[][]{{1,0},{0,1}}) {
                var neighbor=world.hydrology.columnAt(x+offset[0],z+offset[1]);
                if((neighbor.type()==WaterFeatureType.LAKE||neighbor.type()==WaterFeatureType.ALPINE_LAKE)&&neighbor.waterY()!=w.waterY())lakeSteps++;
            }
        }
        System.out.println("Adjacent lake level steps="+lakeSteps);
        List<String> failures=new ArrayList<>();
        if(rms<=2)failures.add("Dome lacks small-scale relief (RMS="+rms+")");
        if(sheltered==0||soilShare<=.05)failures.add("Dome has an abrupt entirely barren mask (soil share="+soilShare+")");
        if(trenches>0)failures.add("Streams excavate artificial deep trenches ("+trenches+")");
        if(headings.size()<flowing*.7)failures.add("Streams consist of long fixed-heading routing-grid segments");
        if(uphill>0)failures.add("Stream water rises downstream: "+uphillExample);
        if(lakeSteps>0)failures.add("Overlapping lakes form artificial water-level steps ("+lakeSteps+")");
        check(failures.isEmpty(),String.join("; ",failures));
        channelContinuityChecks(world);
    }

    private static void channelContinuityChecks(WorldgenContext world) {
        channelContinuityChecks(world,new int[][]{{0,0},{-254,114},{-256,-224},{-256,76}});
    }
    static void channelContinuityChecks(WorldgenContext world,int[][] regions) {
        // Inspect the actual routed centerlines, then assert on the public water field. This
        // test-side reflection avoids adding a production API solely for accessing internals.
        try {
            var engine=new WatershedEngine(world.terrain,world.hydrology.settings());
            var node=WatershedEngine.class.getDeclaredMethod("node",int.class,int.class);node.setAccessible(true);
            var runoff=WatershedEngine.class.getDeclaredMethod("runoff",int.class,int.class,int.class);runoff.setAccessible(true);
            var sink=node.getReturnType().getDeclaredMethod("sink");sink.setAccessible(true);
            var parentX=node.getReturnType().getDeclaredMethod("parentX");parentX.setAccessible(true);
            var parentZ=node.getReturnType().getDeclaredMethod("parentZ");parentZ.setAccessible(true);
            var channel=WatershedEngine.class.getDeclaredMethod("channel",node.getReturnType());channel.setAccessible(true);
            var xAt=channel.getReturnType().getDeclaredMethod("x",double.class);xAt.setAccessible(true);
            var zAt=channel.getReturnType().getDeclaredMethod("z",double.class);zAt.setAccessible(true);
            var levelAt=channel.getReturnType().getDeclaredMethod("level",double.class);levelAt.setAccessible(true);
            int dry=0,checked=0;String example="";
            for(int[] region:regions)
                for(int gx=region[0]-8;gx<=region[0]+8;gx++)for(int gz=region[1]-8;gz<=region[1]+8;gz++) {
                var n=node.invoke(engine,gx,gz);
                int threshold=world.provinces.registeredProvinces().getFirst().id().getPath().equals("red_canyon_country")?24:world.hydrology.settings().creekCatchment();
                if((boolean)sink.invoke(n)||(int)runoff.invoke(engine,gx,gz,10)<threshold)continue;
                // Intentional losing reaches are checked separately for a gradual width taper.
                if(threshold==24&&(int)runoff.invoke(engine,(int)parentX.invoke(n),(int)parentZ.invoke(n),10)<threshold)continue;
                var path=channel.invoke(engine,n);
                for(int i=4;i<=28;i++) {
                    int x=(int)Math.round((double)xAt.invoke(path,i/32.0)),z=(int)Math.round((double)zAt.invoke(path,i/32.0));
                    checked++;
                    if(!engine.sampleAt(x,z).wet()) {
                        dry++;example=x+","+z;
                        if(dry<=5)System.out.println("Dry route: node="+gx+","+gz+" at="+example+", ground="+world.terrain.elevationAt(x,z)+", grade="+levelAt.invoke(path,i/32.0));
                    }
                }
            }
            System.out.println("Routed stream continuity: dry centerline samples="+dry+"/"+checked+" example="+example);
            check(checked>0&&dry==0,"Routing crosses a dry ridge inside a flowing stream: "+example);
        } catch(ReflectiveOperationException e){throw new AssertionError("Cannot inspect routed water paths",e);}
    }
    static void redWaterChecks() {
        for(long seed:MultiProvinceChecks.SEEDS) {
            var world=new WorldgenContext(seed,"red_canyon_country");
            channelContinuityChecks(world,new int[][]{{0,0},{-64,64},{64,-64},{128,128}});
        }
    }
    static void redTaperCheck() {
        try {
            var world=new WorldgenContext(8675309,"red_canyon_country");
            var engine=new WatershedEngine(world.terrain,world.hydrology.settings());
            var node=WatershedEngine.class.getDeclaredMethod("node",int.class,int.class);node.setAccessible(true);
            var channel=WatershedEngine.class.getDeclaredMethod("channel",node.getReturnType());channel.setAccessible(true);
            var path=channel.invoke(engine,node.invoke(engine,0,-8));var type=path.getClass();
            var xm=type.getDeclaredMethod("x",double.class);xm.setAccessible(true);
            var zm=type.getDeclaredMethod("z",double.class);zm.setAccessible(true);
            var vx=type.getDeclaredMethod("vx",double.class);vx.setAccessible(true);
            var vz=type.getDeclaredMethod("vz",double.class);vz.setAccessible(true);
            int[] widths=new int[2];
            for(int sample=0;sample<2;sample++) {
                double t=sample==0?.125:.875,x=(double)xm.invoke(path,t),z=(double)zm.invoke(path,t);
                double dx=(double)vx.invoke(path,t),dz=(double)vz.invoke(path,t),len=Math.hypot(dx,dz);
                for(int step=-8;step<=8;step++)if(engine.sampleAt((int)Math.round(x-dz/len*step),(int)Math.round(z+dx/len*step)).wet())widths[sample]++;
            }
            System.out.println("Losing desert stream early/late widths="+java.util.Arrays.toString(widths));
            check(widths[0]>=4&&widths[1]<=2,"Permanent stream ends at full width against a dry continuing reach");
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    static void groveBlendCheck() {
        try {
            var world=new WorldgenContext(8675309,"all",java.util.List.of("granite_highlands","red_canyon_country"));
            var decorator=new com.owenbard.backcountry_wilds.worldgen.LandscapeDecorator(world);
            var weight=decorator.getClass().getDeclaredMethod("groveWeightAt",int.class,int.class);weight.setAccessible(true);
            int samples=0;
            for(int x=-48000;x<=48000;x+=512)for(int z=-48000;z<=48000;z+=512) {
                double red=world.surface.redInfluence(x,z),value=(double)weight.invoke(decorator,x,z);
                if(red==0)check(value==1,"Pure granite grove eligibility changed");
                if(red==1)check(value==0,"Pure desert permits giant groves");
                if(red>.015&&red<.025) {
                    check(value>.5,"Giant groves abruptly disappear at 2% red influence");
                    check(Math.abs(value-(double)weight.invoke(decorator,x+1,z))<.01,"Grove blend has a hard border");samples++;
                }
            }
            check(samples>20,"No grove transition samples checked");
            System.out.println("Continuous giant grove suitability samples="+samples);
        }catch(ReflectiveOperationException e){throw new AssertionError("Missing continuous grove suitability",e);}
    }
}
