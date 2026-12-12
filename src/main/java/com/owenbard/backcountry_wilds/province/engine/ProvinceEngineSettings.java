package com.owenbard.backcountry_wilds.province.engine;

/**
 * Tunable placement parameters for the {@link ProvinceEngine}, kept in one configuration
 * record instead of scattered through the grid math -- matching the project's data-driven
 * design philosophy of defining scale in one place rather than hardcoding it into the engine.
 *
 * @param cellSize        average spacing, in blocks, between neighboring province seed points.
 *                        This roughly controls how large a single province reads as in the world.
 * @param jitter          how far a seed point may wander from the corner of its grid cell, as a
 *                        fraction of the cell (0.0 = a perfectly regular grid, 1.0 = the point may
 *                        land anywhere inside the cell). Values within [0, 1] guarantee the
 *                        nearest-seed search only ever needs to check the surrounding 5x5 cells.
 * @param transitionWidth the approximate full physical width, in blocks, of the blended zone that straddles a province
 *                        boundary. Wider values produce the long, gradual transitions the design
 *                        philosophy calls for; narrower values read as a harder edge.
 */
public record ProvinceEngineSettings(double cellSize, double jitter, double transitionWidth) {
	public ProvinceEngineSettings {
		if (cellSize <= 0.0) {
			throw new IllegalArgumentException("cellSize must be positive: " + cellSize);
		}
		if (jitter < 0.0 || jitter > 1.0) {
			throw new IllegalArgumentException("jitter must be within [0.0, 1.0]: " + jitter);
		}
		if (transitionWidth < 0.0) {
			throw new IllegalArgumentException("transitionWidth must not be negative: " + transitionWidth);
		}
		if (transitionWidth >= cellSize) {
			throw new IllegalArgumentException(
				"transitionWidth (" + transitionWidth + ") must be smaller than cellSize (" + cellSize + ")"
			);
		}
	}

	/** Alpha-era defaults: large provinces with a broad, gradual transition zone between them. */
	public static ProvinceEngineSettings alphaDefaults() {
		return new ProvinceEngineSettings(24_000.0, 0.65, 1_150.0);
	}
}
