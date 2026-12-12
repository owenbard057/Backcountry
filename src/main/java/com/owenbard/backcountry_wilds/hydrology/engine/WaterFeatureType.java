package com.owenbard.backcountry_wilds.hydrology.engine;

/** What, if any, water feature the {@link HydrologyEngine} places at a given position. */
public enum WaterFeatureType {
	/** Dry land -- no water feature here. */
	NONE,
	/** Broad, low-lying water connected to a province's continental-scale lowland trend. */
	OCEAN,
	/** Still water sitting in an enclosed local basin, at an unremarkable elevation. */
	LAKE,
	/** Still water sitting in an enclosed local basin, high enough in its province to read as earned by a climb. */
	ALPINE_LAKE,
	/** A significant flowing watercourse, following a well-developed valley corridor. */
	RIVER,
	/** A minor flowing watercourse -- the "gully between two hills" case. */
	CREEK,
    /** Routed drainage without permanent surface water; terrestrial vegetation remains possible. */
    DRY_WASH,
    /** Wide shallow temperate drainage with a rocky bed and clustered channel rocks. */
    ROCKY_STREAM,
    /** Spring pool, ledge overflow or contained plunge pool on a mountain slope. */
    LEDGE_SPRING
}
