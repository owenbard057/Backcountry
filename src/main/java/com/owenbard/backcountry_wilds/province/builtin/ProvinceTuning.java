package com.owenbard.backcountry_wilds.province.builtin;

import com.google.gson.JsonParser;
import com.owenbard.backcountry_wilds.terrain.ElevationRange;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/** Bundled, versioned province tuning. Biomes/presets remain normal reloadable Minecraft data. */
record ProvinceTuning(ElevationRange elevations, double roughness, double valleyScale,
                      double temperature, double moisture, double canopy,
                      com.owenbard.backcountry_wilds.terrain.detail.TerrainDetailProfile detailProfile,
                      com.owenbard.backcountry_wilds.terrain.profiles.AdvancedTerrainProfile advancedProfile) {
    static ProvinceTuning load() {
        return load("granite_highlands");
    }
    static ProvinceTuning load(String province) {
        String path = "/data/backcountry_wilds/backcountry_wilds/provinces/"+province+".json";
        try (var reader = new InputStreamReader(Objects.requireNonNull(ProvinceTuning.class.getResourceAsStream(path), path), StandardCharsets.UTF_8)) {
            var json = JsonParser.parseReader(reader).getAsJsonObject();
            var terrain = json.getAsJsonObject("terrain_targets");
            var peaks = terrain.getAsJsonArray("typical_major_peaks");
            var exceptional = terrain.getAsJsonArray("exceptional_peaks");
            var range = new ElevationRange(terrain.get("sea_level").getAsInt(), peaks.get(0).getAsInt(), peaks.get(1).getAsInt(),
                exceptional.get(0).getAsInt(), exceptional.get(1).getAsInt(), terrain.get("absolute_terrain_max").getAsInt());
            if (range.seaLevel() != 64 || range.typicalMajorPeakMin() < 64 || range.typicalMajorPeakMax() > range.exceptionalPeakMax() ||
                range.exceptionalPeakMax() > range.absoluteTerrainMax() || range.absoluteTerrainMax() > 1040)
                throw new IllegalArgumentException("Invalid province elevation range: "+province);
            var climate = json.getAsJsonObject("climate");
            return new ProvinceTuning(range, unit(terrain.get("roughness").getAsDouble()), unit(terrain.get("valley_scale").getAsDouble()),
                unit(climate.get("temperature").getAsDouble()), unit(climate.get("moisture").getAsDouble()), unit(json.get("canopy_density").getAsDouble()),
                json.has("terrain_detail")?com.owenbard.backcountry_wilds.terrain.detail.TerrainDetailProfile.fromJson(json.getAsJsonObject("terrain_detail")):
                    com.owenbard.backcountry_wilds.terrain.detail.TerrainDetailProfile.quiet(),
                json.has("advanced_terrain")?com.owenbard.backcountry_wilds.terrain.profiles.AdvancedTerrainProfile.fromJson(json.getAsJsonObject("advanced_terrain")):
                    com.owenbard.backcountry_wilds.terrain.profiles.AdvancedTerrainProfile.disabled());
        } catch (Exception e) { throw new IllegalStateException("Cannot load province tuning: " + path, e); }
    }
    private static double unit(double v) {
        if (!Double.isFinite(v) || v < 0 || v > 1) throw new IllegalArgumentException("Expected a finite value in [0,1]");
        return v;
    }
}
