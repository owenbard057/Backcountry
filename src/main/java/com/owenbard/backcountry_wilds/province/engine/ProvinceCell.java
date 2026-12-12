package com.owenbard.backcountry_wilds.province.engine;

import com.owenbard.backcountry_wilds.province.ProvinceDefinition;

/**
 * A single deterministically-placed province seed point. Every {@code (cellX, cellZ)} grid
 * cell owns exactly one seed point and exactly one governing province, so the same
 * {@code (seed, cellX, cellZ)} always produces the same cell wherever it is requested.
 */
public record ProvinceCell(long cellX, long cellZ, double seedX, double seedZ, ProvinceDefinition province) {
	double distanceSq(double x, double z) {
		double dx = x - seedX;
		double dz = z - seedZ;
		return dx * dx + dz * dz;
	}
}
