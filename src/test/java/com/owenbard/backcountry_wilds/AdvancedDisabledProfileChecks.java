package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.province.ProvinceDefinition;
import com.owenbard.backcountry_wilds.province.builtin.*;
import com.owenbard.backcountry_wilds.province.engine.ProvinceEngine;
import com.owenbard.backcountry_wilds.province.engine.ProvinceEngineSettings;
import com.owenbard.backcountry_wilds.terrain.TerrainProfile;
import com.owenbard.backcountry_wilds.terrain.detail.DetailBand;
import com.owenbard.backcountry_wilds.terrain.detail.TerrainDetailEngine;
import com.owenbard.backcountry_wilds.terrain.detail.TerrainDetailProfile;
import com.owenbard.backcountry_wilds.terrain.engine.TerrainEngine;
import com.owenbard.backcountry_wilds.terrain.engine.TerrainEngineSettings;
import com.owenbard.backcountry_wilds.terrain.engine.TerrainSample;
import com.owenbard.backcountry_wilds.terrain.profiles.AdvancedTerrainProfile;
import net.minecraft.resources.Identifier;
import java.util.List;
import java.util.Map;

/** Disabled recipes preserve revision 1 without bootstrap, registry mutation or regional pages. */
public final class AdvancedDisabledProfileChecks {
    private static final long SEED = 8675309;
    // Nearby points cap legacy hydrology work while crossing negative-coordinate boundaries.
    private static final int[][] POINTS = {{-65, -33}, {0, 0}, {65, 33}};

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static ProvinceDefinition disabled(ProvinceDefinition original) {
        var p = original.terrain();
        var terrain = new TerrainProfile(p.elevationRange(), p.roughness(), p.valleyScale(),
            p.prominenceGoal(), p.style(), p.detailProfile(), p.landformFactory(), AdvancedTerrainProfile.disabled());
        return new ProvinceDefinition(Identifier.parse("backcountry_wilds:disabled_profile_" + original.id().getPath()),
            original.name(), original.identity(), terrain, original.climate(), original.hydrology(),
            original.vegetation(), original.surfacePalette(), original.features(), original.placement());
    }

    private static void same(double[] expected, double[] actual, String label) {
        check(expected.length == actual.length, label + " field count differs");
        for (int i = 0; i < expected.length; i++) {
            check(Double.isFinite(expected[i]) && Double.isFinite(actual[i]), label + " nonfinite field " + i);
            check(Double.doubleToLongBits(expected[i]) == Double.doubleToLongBits(actual[i]),
                label + " field " + i + " changed: " + expected[i] + " -> " + actual[i]);
        }
    }

    private static double[] values(TerrainSample s) {
        return new double[]{s.preciseElevation(), s.continental(), s.mountainFactor(),
            s.valleyFactor(), s.detail(), s.primaryInfluence()};
    }

    private static void same(TerrainSample expected, TerrainSample actual, String label) {
        check(expected.elevation() == actual.elevation(), label + " integer elevation differs");
        check(expected.primaryProvince().id().equals(actual.primaryProvince().id()), label + " primary ID differs");
        check(expected.secondaryProvince().id().equals(actual.secondaryProvince().id()), label + " secondary ID differs");
        same(values(expected), values(actual), label);
    }

    private static double[] values(TerrainDetailEngine.Sample s) {
        return new double[]{s.baseHeight(), s.finalHeight(), s.slope(), s.curvature(), s.ridgeMask(),
            s.valleyMask(), s.flowX(), s.flowZ(), s.accumulation(), s.erosion(), s.deposition(),
            s.ridge(), s.weathering(), s.ledges(), s.warpX(), s.warpZ(), s.dissection()};
    }

    private static double[] values(TerrainDetailProfile p) {
        return new double[]{p.ruggedness(), p.erosionDepth(), p.gullyDepth(), p.ridgeStrength(),
            p.ridgeSharpness(), p.cliffStrength(), p.talusStrength(), p.warpStrength(),
            p.glacialInfluence(), p.rockResistance(), p.runoff(), p.channelThreshold(), p.deposition()};
    }

    private static void same(TerrainDetailEngine.Sample expected, TerrainDetailEngine.Sample actual, String label) {
        same(values(expected), values(actual), label);
        same(values(expected.profile()), values(actual.profile()), label + " profile");
        for (var purpose : DetailBand.Purpose.values()) {
            var a = expected.profile().band(purpose);
            var b = actual.profile().band(purpose);
            same(new double[]{a.wavelength(), a.amplitude()}, new double[]{b.wavelength(), b.amplitude()},
                label + " " + purpose.name());
        }
    }

    public static void run() {
        var originals = List.of(GraniteHighlandsProvince.create(), GreatNorthernForestProvince.create(),
            NorthernDivideProvince.create(), RedCanyonCountryProvince.create(), TropicalArchipelagoProvince.create());
        int columns = 0;
        for (var original : originals) {
            var definition = disabled(original);
            check(!definition.terrain().advancedProfile().enabled(), "Fixture must disable advanced geometry");
            // Single-province private engines avoid placement landmark surveys and preserve native factories.
            var provinces = new ProvinceEngine(SEED, List.of(definition), ProvinceEngineSettings.alphaDefaults(), 0);
            var old = new TerrainEngine(SEED, provinces, TerrainEngineSettings.alphaDefaults(), 1, Map.of());
            var next = new TerrainEngine(SEED, provinces, TerrainEngineSettings.alphaDefaults(), 2, Map.of());
            for (var point : POINTS) {
                int x = point[0], z = point[1];
                String label = definition.terrain().style().name() + " (" + x + "," + z + ")";
                same(old.baseSampleAt(x, z), next.baseSampleAt(x, z), label + " H0");
                same(old.detailFieldsAt(x, z), next.detailFieldsAt(x, z), label + " H1");
                same(old.sampleAt(x, z), next.sampleAt(x, z), label + " final");
                columns++;
            }
            var stats = next.regionalStats();
            check(stats.builds() == 0 && stats.cachedRegions() == 0 && stats.misses() == 0,
                definition.terrain().style().name() + " disabled recipe requested regional pages: " + stats);
        }
        System.out.println("AdvancedDisabledProfileChecks passed: " + originals.size() + " families, " + columns
            + " columns, exact H0/H1/final primitives, zero advanced regional pages");
    }

    public static void main(String[] args) { run(); }
}
