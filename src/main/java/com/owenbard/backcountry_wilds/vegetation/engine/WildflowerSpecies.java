package com.owenbard.backcountry_wilds.vegetation.engine;

/**
 * A vanilla Minecraft flower species, used by {@link VegetationEngine} to assign a coherent
 * "wildflower community" (a dominant species plus a secondary one) to a meadow patch, per the
 * design philosophy's "Wildflower Communities" section: flower fields should be dominated by a
 * single species in large, naturally-occurring patches rather than scattered individually.
 *
 * <p>{@link #values()} minus {@link #NONE} is the full selectable pool
 * {@link VegetationEngine#selectWildflowerCommunity} draws from. Kept to long-established
 * vanilla flowers only; per the "Extensibility" design pillar, later provinces (tropical,
 * wetland) should extend this list rather than forcing changes to the selection logic.
 */
public enum WildflowerSpecies {
	DANDELION,
	POPPY,
	BLUE_ORCHID,
	ALLIUM,
	AZURE_BLUET,
	TULIP_RED,
	TULIP_ORANGE,
	TULIP_WHITE,
	TULIP_PINK,
	OXEYE_DAISY,
	CORNFLOWER,
	LILY_OF_THE_VALLEY,
	/** No wildflower community here -- not a {@code WILDFLOWER_MEADOW}. */
	NONE
}
