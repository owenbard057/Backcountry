package com.owenbard.backcountry_wilds.province.engine;

import com.owenbard.backcountry_wilds.province.ProvinceDefinition;

/**
 * One province's share of a {@link ProvinceEngine#weightedInfluencesAt} result. Weights across
 * the full result list sum to (approximately) {@code 1.0}.
 */
public record ProvinceInfluence(ProvinceDefinition province, double weight) {
}
