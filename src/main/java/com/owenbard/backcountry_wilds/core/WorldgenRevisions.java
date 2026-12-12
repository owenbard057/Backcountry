package com.owenbard.backcountry_wilds.core;

/** Shared upper bounds for generator settings, runtime validation and chunk stamps. */
public final class WorldgenRevisions {
    /** Layout 10: frequent mountain blocks in temperate country, warm regions with desert ranges only. */
    public static final int FREQUENT_MOUNTAINS=10;
    /** Layout 11: cold regions of snowy country, kept apart from warm regions by temperate borders. */
    public static final int SNOWY_REGIONS=11;
    /** Layout 12: lowland cells between mountain blocks are often plains (open basins ringed by ranges). */
    public static final int OPEN_BASINS=12;
    /** Layout 13: lobed compact provinces (Great Northern Forest), temperate and cold coasts. */
    public static final int LOBED_FORESTS=13;
    public static final int LAYOUT=LOBED_FORESTS;
    public static final int MERGED_SURFACE_BIOMES=13;
    /** Environment 14: organic ecotone patches instead of the 4x4 dither squares. */
    public static final int ORGANIC_ECOTONES=14;
    /** Environment 15: bare ridges near treeline, snow that thins downhill, thin snow layers that smooth steps. */
    public static final int ALPINE_SNOW=15;
    /** Environment 16: mountain spruces grow as narrow tiered spires (TreeGeometry.spire). */
    public static final int SPIRE_SPRUCE=16;
    /** Environment 17: birches grow slender with a narrow upright oval crown (TreeGeometry.slenderBirch). */
    public static final int SLENDER_BIRCH=17;
    /** Environment 18: alpine snow ramps over true-scale summit heights; fuller small spruces. */
    public static final int SUMMIT_SNOW=18;
    /** Environment 19: the environment 15 snow (hollows, couloirs, shade) returns, kept off the lowest alpine ground. */
    public static final int DEEP_SNOW=19;
    public static final int ENVIRONMENT=DEEP_SNOW;
    public static final int REGIONAL_TOPOGRAPHY=21;
    /** Terrain 22: regional places at true 1/6 scale with valley tails, and no repeated template next door. */
    public static final int TRUE_SCALE_PLACES=22;
    /** Terrain 23: real ranges keep their real ridges, spurs and summits (bigger crops, no doming), and longer, more natural rivers. */
    public static final int NATURAL_RANGES=23;
    /** Terrain 23 also lets rivers run much farther, smooths their grid kinks and meanders them on flats. */
    public static final int LONG_RIVERS=23;
    /** Terrain 24: Wind River crop reaches Squaretop; more large lakes, natural coastlines, Red Canyon refinements. */
    public static final int ALPINE_COVER=24;
    /** Terrain 25: sea shores against the archipelago break into bays, headlands and points. */
    public static final int COASTLINES=25;
    /** Terrain 26: creeks begin at springs, with a head pool and a damp swale above it. */
    public static final int STREAM_SOURCES=26;
    /** Terrain 27: basin lakes get ragged shores (points, coves, islets in the shallow margin). */
    public static final int RAGGED_SHORES=27;
    /** Terrain 28: about 45% of ranges rise abruptly from the plain, with short foothill skirts. */
    public static final int ABRUPT_RANGES=28;
    /** Terrain 29: lake district places (Boundary Waters and others) carry their own lakes. */
    public static final int LAKE_PLACES=29;
    public static final int TERRAIN=LAKE_PLACES;

    private WorldgenRevisions() {}
}
