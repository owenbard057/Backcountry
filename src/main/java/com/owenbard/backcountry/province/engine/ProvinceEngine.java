package com.owenbard.backcountry.province.engine;

import com.owenbard.backcountry.core.noise.Hash64;
import com.owenbard.backcountry.province.ProvinceDefinition;
import com.owenbard.backcountry.province.ProvinceRegistry;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Places provinces across an effectively infinite world and answers, for any world position,
 * which province governs it and how strongly -- so a nearby boundary can be blended instead
 * of cut sharply.
 *
 * <p>Placement uses a jittered grid, a standard and cheap approximation of a Voronoi diagram:
 * the world is divided into square cells of {@link ProvinceEngineSettings#cellSize()} blocks,
 * every cell deterministically owns exactly one seed point and one governing province, and the
 * province at any position is whichever seed point is closest. Because a seed point never
 * wanders outside its own cell, the true nearest seed point is always found within the
 * surrounding 3x3 block of cells, which keeps sampling cheap regardless of how far a query is
 * from the world origin.
 *
 * <p>This is the placement layer only. It does not touch chunk generation, biome data, or block
 * placement -- those belong to the Terrain, Climate, and Surface engines described in the
 * project architecture, and they should query this engine rather than duplicate its placement
 * logic.
 */
public final class ProvinceEngine {
	private static final long MIX_CELL_X = 0x9E3779B97F4A7C15L;
	private static final long MIX_CELL_Z = 0xC2B2AE3D27D4EB4FL;
	private static final long MIX_PURPOSE = 0x165667B19E3779F9L;

	private static final long PURPOSE_JITTER_X = 1L;
	private static final long PURPOSE_JITTER_Z = 2L;
	private static final long PURPOSE_PROVINCE = 3L;

	private final long seed;
	private final List<ProvinceDefinition> provinces;
	private final ProvinceEngineSettings settings;

	public ProvinceEngine(long seed, List<ProvinceDefinition> provinces, ProvinceEngineSettings settings) {
		Objects.requireNonNull(provinces, "provinces");
		Objects.requireNonNull(settings, "settings");
		if (provinces.isEmpty()) {
			throw new IllegalStateException("Cannot start the province engine with zero registered provinces.");
		}

		this.seed = seed;
		this.provinces = List.copyOf(provinces);
		this.settings = settings;
	}

	/** Convenience factory that snapshots every province currently registered in {@link ProvinceRegistry}. */
	public static ProvinceEngine fromRegistry(long seed) {
		return fromRegistry(seed, ProvinceEngineSettings.alphaDefaults());
	}

	public static ProvinceEngine fromRegistry(long seed, ProvinceEngineSettings settings) {
		return new ProvinceEngine(seed, List.copyOf(ProvinceRegistry.all()), settings);
	}

	public long seed() {
		return seed;
	}

	public ProvinceEngineSettings settings() {
		return settings;
	}

	public List<ProvinceDefinition> registeredProvinces() {
		return provinces;
	}

	/** The province governing a given block position. Shorthand for {@code sampleAt(x, z).primary()}. */
	public ProvinceDefinition provinceAt(int blockX, int blockZ) {
		return sampleAt(blockX, blockZ).primary();
	}

	/** A short human-readable summary of a position, handy for logging and manual testing. */
	public String describeAt(int blockX, int blockZ) {
		ProvinceSample sample = sampleAt(blockX, blockZ);
		if (!sample.inTransitionZone()) {
			return sample.primary().name();
		}

		long primaryPercent = Math.round(sample.primaryInfluence() * 100.0);
		return "%s (%d%%) blending into %s (%d%%)".formatted(
			sample.primary().name(), primaryPercent,
			sample.secondary().name(), 100L - primaryPercent
		);
	}

	/**
	 * Samples the placement grid at a world position, returning the governing province plus
	 * enough information for downstream systems to blend smoothly across a nearby boundary.
	 *
	 * <p><b>Known limitation:</b> this only ever looks at the two closest seed points. That's
	 * enough to answer "who governs this block" and works cleanly for a simple two-province
	 * boundary, but near a Voronoi "triple junction" -- where a third seed point is nearly as
	 * close as the second -- the blend weight stays continuous while <i>which</i> province it's
	 * paired with can flip abruptly as that third point overtakes the second-closest one. For
	 * picking a single governing province ({@link #provinceAt}) that's harmless. For blending a
	 * continuous quantity like elevation, it can produce a small, real discontinuity right at
	 * that flip. Use {@link #weightedInfluencesAt} instead for that case -- it weighs every
	 * nearby seed point smoothly rather than hard-selecting the top two, which is immune to this.
	 */
	public ProvinceSample sampleAt(int blockX, int blockZ) {
		double cellSize = settings.cellSize();
		long cellX = (long) Math.floor(blockX / cellSize);
		long cellZ = (long) Math.floor(blockZ / cellSize);

		ProvinceCell nearest = null;
		ProvinceCell secondNearest = null;
		double nearestDistSq = Double.MAX_VALUE;
		double secondNearestDistSq = Double.MAX_VALUE;

		for (long dz = -1; dz <= 1; dz++) {
			for (long dx = -1; dx <= 1; dx++) {
				ProvinceCell candidate = cellAt(cellX + dx, cellZ + dz);
				double distSq = candidate.distanceSq(blockX, blockZ);

				if (distSq < nearestDistSq) {
					secondNearest = nearest;
					secondNearestDistSq = nearestDistSq;
					nearest = candidate;
					nearestDistSq = distSq;
				} else if (distSq < secondNearestDistSq) {
					secondNearest = candidate;
					secondNearestDistSq = distSq;
				}
			}
		}

		return blend(nearest, secondNearest, Math.sqrt(nearestDistSq), Math.sqrt(secondNearestDistSq));
	}

	/**
	 * A smooth, multi-neighbor alternative to {@link #sampleAt}, meant for blending continuous
	 * quantities (elevation, and later climate/vegetation/surface values) rather than picking a
	 * single governing province.
	 *
	 * <p>Every seed point in the surrounding 3x3 cell neighborhood contributes a weight that
	 * falls off smoothly with distance past the single nearest point, instead of only the
	 * top two being considered. A seed point's contribution fades in and out continuously as it
	 * moves in and out of relevance, which is what avoids the discontinuity described on
	 * {@link #sampleAt}: a third seed point overtaking the second-closest one no longer causes an
	 * abrupt swap, because both already had smoothly-changing, comparably small weights right
	 * at the point where they cross.
	 *
	 * @return provinces with non-negligible weight, sorted by weight descending, weights summing
	 *         to (approximately) {@code 1.0}
	 */
	public List<ProvinceInfluence> weightedInfluencesAt(int blockX, int blockZ) {
		double cellSize = settings.cellSize();
		long cellX = (long) Math.floor(blockX / cellSize);
		long cellZ = (long) Math.floor(blockZ / cellSize);

		ProvinceCell[] candidates = new ProvinceCell[9];
		double[] distances = new double[9];
		double nearestDistance = Double.MAX_VALUE;

		int i = 0;
		for (long dz = -1; dz <= 1; dz++) {
			for (long dx = -1; dx <= 1; dx++) {
				ProvinceCell candidate = cellAt(cellX + dx, cellZ + dz);
				double distance = Math.sqrt(candidate.distanceSq(blockX, blockZ));
				candidates[i] = candidate;
				distances[i] = distance;
				nearestDistance = Math.min(nearestDistance, distance);
				i++;
			}
		}

		// How quickly a seed point's weight decays as it falls farther behind the nearest one.
		// Tied to the transition width (already validated to be smaller than cellSize) so this
		// stays a purely local effect: distant, irrelevant cells decay to a negligible weight
		// long before the fixed 3x3 window would need to grow to include even more candidates.
		double falloff = Math.max(1.0, settings.transitionWidth() / 2.0);

		double[] rawWeights = new double[9];
		double totalRawWeight = 0.0;
		for (int j = 0; j < 9; j++) {
			double excess = distances[j] - nearestDistance;
			rawWeights[j] = Math.exp(-excess / falloff);
			totalRawWeight += rawWeights[j];
		}

		Map<ProvinceDefinition, Double> weightByProvince = new LinkedHashMap<>();
		for (int j = 0; j < 9; j++) {
			weightByProvince.merge(candidates[j].province(), rawWeights[j] / totalRawWeight, Double::sum);
		}

		return weightByProvince.entrySet().stream()
			.map(entry -> new ProvinceInfluence(entry.getKey(), entry.getValue()))
			.sorted(Comparator.comparingDouble(ProvinceInfluence::weight).reversed())
			.toList();
	}

	private ProvinceSample blend(ProvinceCell nearest, ProvinceCell secondNearest, double distanceToNearest, double distanceToSecondNearest) {
		if (nearest.province() == secondNearest.province()) {
			// Only one province exists near here (today, this is the only case possible at all,
			// since the alpha only registers Granite Highlands) -- nothing to blend.
			return new ProvinceSample(nearest.province(), secondNearest.province(), 1.0, Double.POSITIVE_INFINITY);
		}

		double seedSpacing = Math.hypot(nearest.seedX() - secondNearest.seedX(), nearest.seedZ() - secondNearest.seedZ());

		// Exact perpendicular distance from the query point to the Voronoi boundary line that
		// bisects these two seed points (a plain "(d2 - d1) / 2" is only an approximation off
		// that line; this factors in seedSpacing so it stays correct near the ends of the edge).
		double distanceToBoundary = seedSpacing <= 0.0
			? 0.0
			: (distanceToSecondNearest - distanceToNearest) * (distanceToNearest + distanceToSecondNearest) / (2.0 * seedSpacing);

		double halfTransition = settings.transitionWidth() / 2.0;
		double t = halfTransition <= 0.0 ? 1.0 : clamp(distanceToBoundary / halfTransition, 0.0, 1.0);
		double smoothed = t * t * (3.0 - 2.0 * t);
		double primaryInfluence = 0.5 + 0.5 * smoothed;

		return new ProvinceSample(nearest.province(), secondNearest.province(), primaryInfluence, distanceToBoundary);
	}

	private ProvinceCell cellAt(long cellX, long cellZ) {
		double cellSize = settings.cellSize();
		double originX = cellX * cellSize;
		double originZ = cellZ * cellSize;

		double jitterRange = cellSize * settings.jitter();
		double margin = (cellSize - jitterRange) / 2.0;

		double seedX = originX + margin + unitInterval(cellX, cellZ, PURPOSE_JITTER_X) * jitterRange;
		double seedZ = originZ + margin + unitInterval(cellX, cellZ, PURPOSE_JITTER_Z) * jitterRange;

		return new ProvinceCell(cellX, cellZ, seedX, seedZ, selectProvince(cellX, cellZ));
	}

	/**
	 * Picks the governing province for a cell using rendezvous (highest-random-weight) hashing:
	 * every candidate province gets its own deterministic score for this cell, and whichever
	 * scores highest wins. Unlike a plain "hash % provinces.size()", this keeps most existing
	 * cells stable when a new province is registered later -- a cell only ever switches away
	 * from its current province if the newcomer happens to outscore it, and every other cell's
	 * assignment is untouched. That stability matters once Backcountry ships more than one
	 * province and players have already explored worlds generated with fewer of them.
	 */
	private ProvinceDefinition selectProvince(long cellX, long cellZ) {
		ProvinceDefinition winner = null;
		long winnerScore = Long.MIN_VALUE;

		for (ProvinceDefinition candidate : provinces) {
			long purpose = PURPOSE_PROVINCE ^ Hash64.mix(candidate.id().toString().hashCode());
			long score = hash(cellX, cellZ, purpose);
			if (winner == null || score > winnerScore) {
				winner = candidate;
				winnerScore = score;
			}
		}

		return winner;
	}

	/** A deterministic pseudo-random value in [0, 1) for a given cell and purpose. */
	private double unitInterval(long cellX, long cellZ, long purpose) {
		long bits = hash(cellX, cellZ, purpose) >>> 11; // top 53 bits, matching a double's mantissa
		return bits / (double) (1L << 53);
	}

	private long hash(long cellX, long cellZ, long purpose) {
		long h = seed;
		h = Hash64.mix(h ^ (cellX * MIX_CELL_X));
		h = Hash64.mix(h ^ (cellZ * MIX_CELL_Z));
		h = Hash64.mix(h ^ (purpose * MIX_PURPOSE));
		return h;
	}

	private static double clamp(double value, double min, double max) {
		return Math.max(min, Math.min(max, value));
	}
}
