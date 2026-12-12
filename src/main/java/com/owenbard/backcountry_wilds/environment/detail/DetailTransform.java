package com.owenbard.backcountry_wilds.environment.detail;

/** Cardinal world transform. Mirroring occurs in local space before rotation. */
public record DetailTransform(int rotation, boolean mirror, int burial) {
    public DetailTransform { if (rotation < 0 || rotation > 3 || burial < 0 || burial > 4) throw new IllegalArgumentException("Invalid transform"); }
    public record Point(int x, int z) {}
    public Point apply(int x, int z) {
        if (mirror) x = -x;
        return switch (rotation) {
            case 0 -> new Point(x,z); case 1 -> new Point(-z,x);
            case 2 -> new Point(-x,-z); default -> new Point(z,-x);
        };
    }
}
