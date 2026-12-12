package com.owenbard.backcountry_wilds.mixin;

import com.owenbard.backcountry_wilds.Backcountry;
import com.owenbard.backcountry_wilds.worldgen.BackcountryChunkGenerator;
import com.owenbard.backcountry_wilds.worldgen.LandSpawnFinder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.MiscOverworldFeatures;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.progress.LevelLoadListener;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.storage.LevelData.RespawnData;
import net.minecraft.world.level.storage.ServerLevelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** New Wilds worlds start on dry land found from the terrain fields, without the vanilla chunk search. */
@Mixin(MinecraftServer.class)
public abstract class InitialSpawnMixin {
    @Inject(method="setInitialSpawn",at=@At("HEAD"),cancellable=true)
    private static void backcountry_wilds$landSpawn(ServerLevel level,ServerLevelData levelData,boolean bonusChest,boolean debug,
            LevelLoadListener listener,CallbackInfo ci) {
        if(debug||!(level.getChunkSource().getGenerator() instanceof BackcountryChunkGenerator generator))return;
        long start=System.nanoTime();
        int[] spot;
        try{spot=LandSpawnFinder.find(generator.context());}
        catch(RuntimeException e){Backcountry.LOGGER.warn("Backcountry spawn search failed; using the vanilla search",e);return;}
        if(spot==null)return;
        var pos=new BlockPos(spot[0],spot[1],spot[2]);
        listener.start(LevelLoadListener.Stage.PREPARE_GLOBAL_SPAWN,0);
        listener.updateFocus(level.dimension(),ChunkPos.containing(pos));
        levelData.setSpawn(RespawnData.of(level.dimension(),pos,0,0));
        if(bonusChest)
            level.registryAccess().lookup(Registries.CONFIGURED_FEATURE)
                .flatMap(registry->registry.get(MiscOverworldFeatures.BONUS_CHEST))
                .ifPresent(feature->((ConfiguredFeature<?,?>)feature.value()).place(level,level.getChunkSource().getGenerator(),level.getRandom(),pos));
        listener.finish(LevelLoadListener.Stage.PREPARE_GLOBAL_SPAWN);
        Backcountry.LOGGER.info("Backcountry spawn on dry land at {} (found in {} ms)",pos.toShortString(),(System.nanoTime()-start)/1_000_000);
        ci.cancel();
    }
}
