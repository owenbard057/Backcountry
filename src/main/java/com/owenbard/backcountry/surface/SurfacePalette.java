package com.owenbard.backcountry.surface;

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