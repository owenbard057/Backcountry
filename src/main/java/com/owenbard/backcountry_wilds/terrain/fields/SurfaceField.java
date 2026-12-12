package com.owenbard.backcountry_wilds.terrain.fields;

/** Immutable recipe node. Build compositions once; sample without per-block allocations. */
@FunctionalInterface
public interface SurfaceField {
    double sample(double x,double z,FieldContext context);
}
