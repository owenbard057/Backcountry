package com.owenbard.backcountry_wilds.client;

import com.owenbard.backcountry_wilds.Backcountry;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.ColorResolverRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.FoliageColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import java.util.List;
import java.util.Set;

public final class BackcountryClient implements ClientModInitializer {
	private static final Set<String> MOUNTAIN_BIOMES = Set.of("montane_forest", "subalpine", "alpine", "mountain_lake");
	@Override
	public void onInitializeClient() {
        // Spruce normally ignores foliage color. The tint cache blends mountain and forest edges.
        ColorResolver pineColor=(biome,x,z)->{
            var level=Minecraft.getInstance().level;
            if(level==null)return FoliageColor.FOLIAGE_EVERGREEN;
            var key=level.registryAccess().lookupOrThrow(Registries.BIOME).getResourceKey(biome);
            return key.filter(k->k.identifier().getNamespace().equals("backcountry_wilds")
                &&(MOUNTAIN_BIOMES.contains(k.identifier().getPath())||k.identifier().getPath().startsWith("ancient_"))).isPresent()
                ?biome.getFoliageColor():FoliageColor.FOLIAGE_EVERGREEN;
        };
        ColorResolverRegistry.register(pineColor);
        BlockColorRegistry.register(List.of(new BlockTintSource(){
            @Override public int color(BlockState state){return FoliageColor.FOLIAGE_EVERGREEN;}
            @Override public int colorInWorld(BlockState state,BlockAndTintGetter level,BlockPos pos){return level.getBlockTint(pos,pineColor);}
        }),Blocks.SPRUCE_LEAVES);
		Backcountry.LOGGER.debug("Backcountry client entrypoint initialized.");
	}
}
