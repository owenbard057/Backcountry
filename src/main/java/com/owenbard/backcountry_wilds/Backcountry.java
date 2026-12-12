package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.core.BackcountryCore;
import java.util.Objects;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Backcountry implements ModInitializer {
	public static final String MOD_ID = "backcountry_wilds";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		BackcountryCore.initialize();
        com.owenbard.backcountry_wilds.worldgen.WorldgenVersionStamp.initialize();
        com.owenbard.backcountry_wilds.command.ProvinceCommands.register();
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.CHUNK_GENERATOR, id("granite_highlands"), com.owenbard.backcountry_wilds.worldgen.BackcountryChunkGenerator.CODEC);
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.BIOME_SOURCE, id("province"), com.owenbard.backcountry_wilds.worldgen.BackcountryBiomeSource.CODEC);
        if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("distanthorizons")) {
            try {
                com.owenbard.backcountry_wilds.integration.DistantHorizonsIntegration.initialize();
            } catch (LinkageError error) {
                LOGGER.warn("Distant Horizons API unavailable for Backcountry terrain previews", error);
            }
        }
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, Objects.requireNonNull(path, "path"));
	}
}
