package com.owenbard.backcountry_wilds.mixin.client;

import com.owenbard.backcountry_wilds.Backcountry;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A fresh Create World screen starts on the Backcountry world type instead of Default. Only the
 * fresh screen's starting choice changes: the player can still pick any type, and re-creating an
 * existing world (which passes its own seed and preset) keeps that world's type.
 */
@Mixin(WorldCreationUiState.class)
public abstract class DefaultWorldTypeMixin {
    private static final ResourceKey<WorldPreset> BACKCOUNTRY=ResourceKey.create(Registries.WORLD_PRESET,Backcountry.id("backcountry_wilds"));
    @Shadow @Final private List<WorldCreationUiState.WorldTypeEntry> normalPresetList;
    @Shadow public abstract void setWorldType(WorldCreationUiState.WorldTypeEntry worldType);

    @Inject(method="<init>",at=@At("TAIL"))
    private void backcountry_wilds$defaultToBackcountry(Path savesFolder,WorldCreationContext settings,
            Optional<ResourceKey<WorldPreset>> preset,OptionalLong seed,CallbackInfo ci) {
        if(seed.isPresent()||!preset.equals(Optional.of(WorldPresets.NORMAL)))return;
        for(var entry:normalPresetList)
            if(entry.preset()!=null&&entry.preset().is(BACKCOUNTRY)){setWorldType(entry);return;}
    }
}
