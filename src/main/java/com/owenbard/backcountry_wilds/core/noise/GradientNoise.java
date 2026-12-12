package com.owenbard.backcountry_wilds.core.noise;

/**
 * Deterministic 2D gradient (Perlin-style) noise, plus the fractal Brownian motion (fBm) and
 * ridged-fBm combinations built from it. Every generation layer in Backcountry that needs
 * natural-looking variation -- terrain shape today, climate/vegetation/hydrology later -- should
 * sample through here rather than each rolling its own noise function.
 *
 * <p>This uses hash-selected gradients (via {@link Hash64}) instead of a classic Perlin
 * permutation table, so it needs no precomputed lookup data and stays fully deterministic from
 * just a seed.
 */
public final class GradientNoise {
	private final long seed;
	private static final double[] GX = new double[256], GZ = new double[256];
	static {
		for (int i = 0; i < 256; i++) { GX[i] = Math.cos(i * Math.PI / 128); GZ[i] = Math.sin(i * Math.PI / 128); }
	}

	public GradientNoise(long seed) {
		this.seed = seed;
	}

	/** Single-octave gradient noise, roughly in [-1, 1]. */
	public double sample(double x, double z) {
		int x0 = (int) Math.floor(x);
		int z0 = (int) Math.floor(z);
		int x1 = x0 + 1;
		int z1 = z0 + 1;

		double n00 = dotGridGradient(x0, z0, x, z);
		double n10 = dotGridGradient(x1, z0, x, z);
		double n01 = dotGridGradient(x0, z1, x, z);
		double n11 = dotGridGradient(x1, z1, x, z);

		double u = fade(x - x0);
		double v = fade(z - z0);

		double nx0 = lerp(n00, n10, u);
		double nx1 = lerp(n01, n11, u);
		return lerp(nx0, nx1, v);
	}

	/**
	 * Several octaves of {@link #sample} summed at increasing frequency and decreasing
	 * amplitude -- the standard way to combine broad shape with finer variation. Roughly in
	 * [-1, 1].
	 */
	public double fbm(double x, double z, int octaves, double lacunarity, double persistence) {
		double sum = 0.0;
		double amplitude = 1.0;
		double frequency = 1.0;
		double maxAmplitude = 0.0;

		for (int i = 0; i < octaves; i++) {
			sum += sample(x * frequency, z * frequency) * amplitude;
			maxAmplitude += amplitude;
			amplitude *= persistence;
			frequency *= lacunarity;
		}

		return sum / maxAmplitude;
	}

	/**
	 * Ridged fBm: folds each octave into a thin, sharp crest instead of a smooth rolling hill.
	 * Useful for anything that should read as a coherent line rather than a blob -- mountain
	 * ridgelines, or (taking the troughs instead of the crests) valley/river corridors. In
	 * [0, 1].
	 */
	public double ridged(double x, double z, int octaves, double lacunarity, double persistence) {
		double sum = 0.0;
		double amplitude = 1.0;
		double frequency = 1.0;
		double maxAmplitude = 0.0;

		for (int i = 0; i < octaves; i++) {
			double crest = 1.0 - Math.abs(sample(x * frequency, z * frequency));
			sum += crest * crest * amplitude; // squared to sharpen the crest further
			maxAmplitude += amplitude;
			amplitude *= persistence;
			frequency *= lacunarity;
		}

		return sum / maxAmplitude;
	}

	private double dotGridGradient(int ix, int iz, double x, double z) {
		long h = Hash64.mix(seed ^ Hash64.mix(((long) ix * 0x9E3779B97F4A7C15L) ^ ((long) iz * 0xC2B2AE3D27D4EB4FL)));
		int gradient = (int)(h >>> 56);
		double dx = x - ix;
		double dz = z - iz;
		return dx * GX[gradient] + dz * GZ[gradient];
	}

	private static double fade(double t) {
		// Perlin's improved "smootherstep" curve: 6t^5 - 15t^4 + 10t^3
		return t * t * t * (t * (t * 6.0 - 15.0) + 10.0);
	}

	private static double lerp(double a, double b, double t) {
		return a + t * (b - a);
	}
}
