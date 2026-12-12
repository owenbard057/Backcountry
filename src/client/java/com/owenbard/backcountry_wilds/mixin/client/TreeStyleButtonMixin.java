package com.owenbard.backcountry_wilds.mixin.client;

import com.llamalad7.mixinextras.sugar.Local;
import com.owenbard.backcountry_wilds.worldgen.BackcountryChunkGenerator;
import com.owenbard.backcountry_wilds.worldgen.BackcountryChunkGenerator.TreeStyle;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Create World, World tab: a "Trees" button under World Type. With a Backcountry world type it picks
 * Backcountry's own tree models or Minecraft's; any other world type greys it out. The choice is
 * stored in the world's generator settings, so it lasts for the life of the world.
 */
@Mixin(targets="net.minecraft.client.gui.screens.worldselection.CreateWorldScreen$WorldTab")
public abstract class TreeStyleButtonMixin {
    @Unique private TreeStyle backcountry_wilds$wanted=TreeStyle.CUSTOM;
    @Unique private boolean backcountry_wilds$syncing;

    @Inject(method="<init>",at=@At(value="FIELD",opcode=org.objectweb.asm.Opcodes.PUTFIELD,
        target="Lnet/minecraft/client/gui/screens/worldselection/CreateWorldScreen$WorldTab;customizeTypeButton:Lnet/minecraft/client/gui/components/Button;",
        shift=At.Shift.AFTER))
    private void backcountry_wilds$addTreeButton(CreateWorldScreen screen,CallbackInfo ci,@Local GridLayout.RowHelper helper) {
        var state=screen.getUiState();
        if(state.getSettings().selectedDimensions().overworld() instanceof BackcountryChunkGenerator generator)
            backcountry_wilds$wanted=generator.trees();
        CycleButton<TreeStyle> button=CycleButton.<TreeStyle>builder(style->Component.translatable(
                "selectWorld.backcountry_wilds.trees."+style.getSerializedName()),backcountry_wilds$wanted)
            .withValues(TreeStyle.values())
            .withTooltip(style->Tooltip.create(Component.translatable("selectWorld.backcountry_wilds.trees."+style.getSerializedName()+".info")))
            .create(0,0,150,20,Component.translatable("selectWorld.backcountry_wilds.trees"),(cycle,style)->{
                backcountry_wilds$wanted=style;
                backcountry_wilds$apply(state);
            });
        helper.addChild(button);
        state.addListener(changed->{
            boolean backcountry=changed.getSettings().selectedDimensions().overworld() instanceof BackcountryChunkGenerator;
            button.active=backcountry;
            button.setValue(backcountry_wilds$wanted);
            // A new world type arrives with its preset's default: keep the player's choice.
            if(backcountry)backcountry_wilds$apply(changed);
        });
        button.active=state.getSettings().selectedDimensions().overworld() instanceof BackcountryChunkGenerator;
        backcountry_wilds$apply(state);
    }

    @Unique
    private void backcountry_wilds$apply(WorldCreationUiState state) {
        if(backcountry_wilds$syncing)return;
        if(!(state.getSettings().selectedDimensions().overworld() instanceof BackcountryChunkGenerator generator)
            ||generator.trees()==backcountry_wilds$wanted)return;
        var wanted=backcountry_wilds$wanted;
        backcountry_wilds$syncing=true;
        try {
            state.updateDimensions((registries,dimensions)->dimensions.overworld() instanceof BackcountryChunkGenerator current
                ?dimensions.replaceOverworldGenerator(registries,current.withTrees(wanted)):dimensions);
        } finally {
            backcountry_wilds$syncing=false;
        }
    }
}
