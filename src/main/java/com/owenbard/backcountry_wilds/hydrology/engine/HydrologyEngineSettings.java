package com.owenbard.backcountry_wilds.hydrology.engine;

/** Bounded watershed geometry and runoff thresholds, in blocks and contributing routing nodes. */
public record HydrologyEngineSettings(int routingStep, int runoffSteps, int lakeRadius,
        int maxLakeDepth, int creekCatchment, int riverCatchment, int waterfallDrop,
        double channelBaseWidth, double channelWidthScale) {
    public HydrologyEngineSettings {
        // Tile indexing is a power-of-two world grid; keep its span explicit and stable per save.
        if (routingStep != 32 || runoffSteps < 1 || runoffSteps > 16 || lakeRadius < 1 || lakeRadius > 8 ||
            maxLakeDepth < 2 || maxLakeDepth > 24 || creekCatchment < 2 || riverCatchment < creekCatchment ||
            waterfallDrop < 1 || !Double.isFinite(channelBaseWidth) || !Double.isFinite(channelWidthScale) ||
            channelBaseWidth <= 0 || channelBaseWidth > 3 || channelWidthScale <= 0 || channelWidthScale > .5)
            throw new IllegalArgumentException("Invalid watershed settings");
    }
    public static HydrologyEngineSettings alphaDefaults() {
        return new HydrologyEngineSettings(32, 10, 6, 12, 7, 20, 9, 1.3, .38);
    }
}
