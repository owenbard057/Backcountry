package com.owenbard.backcountry_wilds.integration;

import com.owenbard.backcountry_wilds.core.noise.Hash64;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
import com.owenbard.backcountry_wilds.vegetation.TreeSpecies;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Terrain and regional colors for the provisional horizon, independent of either DH mod. */
public final class WildsHorizonSampler {
    private WildsHorizonSampler() {}

    public record Column(int groundY, int liquidY, boolean lava, BlockState surface,
                         BlockState leaves, ResourceKey<Biome> biome) {}

    public static Column sample(WorldgenContext world, int x, int z) {
        var terrain = world.terrain;
        var sample = terrain.sampleAt(x, z);
        int y = sample.elevation();
        var province = sample.primaryProvince();
        var style = province.terrain().style();

        int lava = terrain.lavaPlaneAt(x, z);
        int ocean = terrain.oceanPlaneAt(x, z);
        int lake = Math.max(terrain.alpineLakePlaneAt(x, z),
            Math.max(terrain.northernLakeLevelAt(x, z), terrain.divideLakeLevelAt(x, z)));
        int liquid = lava > y ? lava : Math.max(ocean, lake);
        if (liquid > y) {
            return new Column(y, liquid, lava > y,
                (ocean > y ? Blocks.GRAVEL : Blocks.STONE).defaultBlockState(), null,
                ocean > y ? Biomes.OCEAN : Biomes.RIVER);
        }

        if (y >= 500 && style != TerrainStyle.SANDSTONE_PLATEAUS) return new Column(y, y, false,
            (y >= 630 ? Blocks.SNOW_BLOCK : Blocks.STONE).defaultBlockState(), null, Biomes.SNOWY_SLOPES);

        // Mountains read grey from afar: ground above the treeline, and steep faces below it, are
        // rock, and the highest ground is snow. (Grass ran up to Y500, so true-scale ranges, whose
        // summits rarely pass Y500, showed green on the far horizon.)
        if (style != TerrainStyle.SANDSTONE_PLATEAUS && style != TerrainStyle.TROPICAL_ARCHIPELAGO) {
            double limit = world.vegetation.alpineEcology().upperLimitAt(x, z);
            double slope = terrain.slopeAt(x, z);
            double above = Double.isFinite(limit) ? y - limit : -1e9;
            double jitter = ((Hash64.mix(world.seed ^ (long) Math.floorDiv(x, 16) * 0x9e3779b97f4a7c15L
                ^ (long) Math.floorDiv(z, 16) * 0xc2b2ae3d27d4eb4fL) >>> 11) * 0x1.0p-53 - .5) * 40;
            if (above + jitter > 45 && slope < 1.7) return new Column(y, y, false,
                Blocks.SNOW_BLOCK.defaultBlockState(), null, Biomes.SNOWY_SLOPES);
            if (above + jitter > -25 || slope > 1.15) return new Column(y, y, false,
                Blocks.STONE.defaultBlockState(), null, Biomes.STONY_PEAKS);
        }
        var vegetation = province.vegetation();
        double density = vegetation.baselineCanopyDensity() * Math.clamp((470.0 - y) / 145, 0, 1);
        long patch = Hash64.mix(world.seed ^ (long) Math.floorDiv(x, 32) * 0x9e3779b97f4a7c15L
            ^ (long) Math.floorDiv(z, 32) * 0xc2b2ae3d27d4eb4fL);
        boolean forest = (patch >>> 11) * 0x1.0p-53 < density;
        TreeSpecies species = y >= 220 ? vegetation.signatureConifer() : vegetation.lowlandSpecies();
        BlockState leaves = forest ? switch (species) {
            case SPRUCE -> Blocks.SPRUCE_LEAVES.defaultBlockState();
            case JUNGLE -> Blocks.JUNGLE_LEAVES.defaultBlockState();
            case BIRCH -> Blocks.BIRCH_LEAVES.defaultBlockState();
            case DARK_OAK -> Blocks.DARK_OAK_LEAVES.defaultBlockState();
            default -> Blocks.OAK_LEAVES.defaultBlockState();
        } : null;
        return switch (style) {
            case SANDSTONE_PLATEAUS -> new Column(y, y, false, Blocks.RED_SANDSTONE.defaultBlockState(),
                leaves, Biomes.BADLANDS);
            case TROPICAL_ARCHIPELAGO -> new Column(y, y, false, Blocks.GRASS_BLOCK.defaultBlockState(),
                leaves, Biomes.JUNGLE);
            default -> new Column(y, y, false, (world.layoutRevision >= 11 && world.provinces.snowyAt(x, z)
                ? Blocks.SNOW_BLOCK : Blocks.GRASS_BLOCK).defaultBlockState(), leaves,
                species == TreeSpecies.SPRUCE ? Biomes.TAIGA : Biomes.PLAINS);
        };
    }
}
