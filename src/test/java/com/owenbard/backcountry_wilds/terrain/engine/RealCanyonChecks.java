package com.owenbard.backcountry_wilds.terrain.engine;

public final class RealCanyonChecks {
    private RealCanyonChecks() {}

    public static void main(String[] args) {
        var legacy = new RedCanyonTopography(8675309L, (x, z) -> 1, (x, z) -> 120, false);
        var revised = new RedCanyonTopography(8675309L, (x, z) -> 1, (x, z) -> 120, true);
        int x = -8731, z = -4148;
        if (!Double.isNaN(legacy.at(x, z).add())) throw new AssertionError("Legacy butte witness changed");
        if (!Double.isFinite(revised.at(x, z).add())) throw new AssertionError("Butte interpolation poisoned uplift");
        System.out.println("Real canyon uplift is finite at the bundled butte witness");
    }
}
