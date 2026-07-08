package com.owenbard.backcountry.province;

import com.owenbard.backcountry.province.builtin.GraniteHighlandsProvince;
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