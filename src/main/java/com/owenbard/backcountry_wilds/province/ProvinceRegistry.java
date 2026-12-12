package com.owenbard.backcountry_wilds.province;

import com.owenbard.backcountry_wilds.province.builtin.GraniteHighlandsProvince;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.resources.Identifier;

public final class ProvinceRegistry {
	private static final Map<Identifier, ProvinceDefinition> DEFINITIONS = new LinkedHashMap<>();
	private static boolean bootstrapped;

	private ProvinceRegistry() {
	}

	public static void bootstrap() {
		if (bootstrapped) {
			return;
		}

		register(GraniteHighlandsProvince.create());
        register(com.owenbard.backcountry_wilds.province.builtin.RedCanyonCountryProvince.create());
        register(com.owenbard.backcountry_wilds.province.builtin.GreatNorthernForestProvince.create());
        register(com.owenbard.backcountry_wilds.province.builtin.NorthernDivideProvince.create());
        register(com.owenbard.backcountry_wilds.province.builtin.TropicalArchipelagoProvince.create());
        register(com.owenbard.backcountry_wilds.province.builtin.MeadowPlainsProvince.create());
        register(com.owenbard.backcountry_wilds.province.builtin.CascadeWildernessProvince.create());
        register(com.owenbard.backcountry_wilds.province.builtin.AncientRainforestProvince.create());
        register(com.owenbard.backcountry_wilds.province.builtin.HighPlateauProvince.create());
        register(com.owenbard.backcountry_wilds.province.builtin.AppalachianHighlandsProvince.create());
		bootstrapped = true;
	}

	public static Collection<ProvinceDefinition> all() {
		return Collections.unmodifiableCollection(DEFINITIONS.values());
	}

	private static void register(ProvinceDefinition definition) {
		ProvinceDefinition existing = DEFINITIONS.putIfAbsent(definition.id(), definition);
		if (existing != null) {
			throw new IllegalStateException("Duplicate Backcountry province id: " + definition.id());
		}
	}
}
