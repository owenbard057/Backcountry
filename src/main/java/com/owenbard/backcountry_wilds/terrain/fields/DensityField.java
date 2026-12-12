package com.owenbard.backcountry_wilds.terrain.fields;

/** Original three-dimensional terrain operation independent of Minecraft structures. */
@FunctionalInterface
public interface DensityField {
    double sample(double x,double y,double z,FieldContext context);
}
