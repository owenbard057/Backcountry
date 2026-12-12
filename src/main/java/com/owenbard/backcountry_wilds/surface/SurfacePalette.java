package com.owenbard.backcountry_wilds.surface;

import java.util.List;

public record SurfacePalette(
	String geology,
	List<BlockPaletteEntry> blocks,
	String designNote
) {
	public SurfacePalette {
		blocks = List.copyOf(blocks);
	}
}