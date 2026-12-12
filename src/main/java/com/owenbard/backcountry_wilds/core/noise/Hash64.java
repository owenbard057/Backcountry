package com.owenbard.backcountry_wilds.core.noise;

/**
 * SplitMix64's finalizer: a small, fast, well-distributed (non-cryptographic) avalanche mix.
 * Shared everywhere Backcountry needs a deterministic pseudo-random value from a seed plus a
 * handful of integer coordinates -- grid placement, noise lattices, and similar sampling.
 */
public final class Hash64 {
	private Hash64() {
	}

	public static long mix(long z) {
		z = (z ^ (z >>> 30)) * 0xbf58476d1ce4e5b9L;
		z = (z ^ (z >>> 27)) * 0x94d049bb133111ebL;
		return z ^ (z >>> 31);
	}
}
