package com.owenbard.backcountry_wilds.province;

import java.util.List;

public record ProvinceIdentity(
	String summary,
	List<String> inspirations,
	List<String> signatureFeatures,
	List<String> designNotes
) {
	public ProvinceIdentity {
		inspirations = List.copyOf(inspirations);
		signatureFeatures = List.copyOf(signatureFeatures);
		designNotes = List.copyOf(designNotes);
	}
}