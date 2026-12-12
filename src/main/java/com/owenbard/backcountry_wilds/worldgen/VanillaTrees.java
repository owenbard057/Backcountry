package com.owenbard.backcountry_wilds.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;

/**
 * "Vanilla trees" world option: Backcountry still decides where every tree stands, which species it
 * is and roughly how tall, but grows Minecraft's own tree in place of its custom model. Bushes,
 * shrubs and krummholz keep their Backcountry shapes.
 *
 * <p>A vanilla tree is placed once, from the chunk that holds its root, the way vanilla features are:
 * the decoration region lets it reach into the neighbouring chunks.
 */
public final class VanillaTrees {
    private VanillaTrees() {}

    public enum Kind { OAK, FANCY_OAK, BIRCH, TALL_BIRCH, SPRUCE, PINE, MEGA_SPRUCE, DARK_OAK, JUNGLE, MEGA_JUNGLE, CHERRY }

    /** Shortest tree a vanilla model can stand for; smaller Backcountry trees stay custom (krummholz). */
    public static final int MIN_HEIGHT=5;

    public static boolean ownsRoot(ChunkAccess chunk,int x,int z) {
        return (x>>4)==chunk.getPos().x()&&(z>>4)==chunk.getPos().z();
    }

    private static ResourceKey<ConfiguredFeature<?,?>> key(Kind kind) {
        return switch(kind) {
            case OAK -> TreeFeatures.OAK;
            case FANCY_OAK -> TreeFeatures.FANCY_OAK;
            case BIRCH -> TreeFeatures.BIRCH;
            case TALL_BIRCH -> TreeFeatures.SUPER_BIRCH_BEES_0002;
            case SPRUCE -> TreeFeatures.SPRUCE;
            case PINE -> TreeFeatures.PINE;
            case MEGA_SPRUCE -> TreeFeatures.MEGA_SPRUCE;
            case DARK_OAK -> TreeFeatures.DARK_OAK;
            case JUNGLE -> TreeFeatures.JUNGLE_TREE_NO_VINE;
            case MEGA_JUNGLE -> TreeFeatures.MEGA_JUNGLE_TREE;
            case CHERRY -> TreeFeatures.CHERRY;
        };
    }

    /** Grows the vanilla tree with its root block at {@code (x,y,z)}; {@code salt} makes it repeatable. */
    public static void place(WorldGenLevel level,Kind kind,int x,int y,int z,long salt) {
        if(y<=level.getMinY()||y>=level.getMaxY())return;
        var features=level.registryAccess().lookupOrThrow(Registries.CONFIGURED_FEATURE);
        var feature=features.get(key(kind));
        if(feature.isEmpty())return;
        var generator=level.getLevel().getChunkSource().getGenerator();
        feature.get().value().place(level,generator,RandomSource.create(salt),new BlockPos(x,y,z));
    }
}
