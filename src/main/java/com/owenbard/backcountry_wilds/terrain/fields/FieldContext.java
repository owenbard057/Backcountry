package com.owenbard.backcountry_wilds.terrain.fields;

/** Cached geographic column inputs; pre-terrain moisture/climate are declared profile values.
 * Actual downstream ecology can enrich a separate view, never feed back into macro terrain. */
public record FieldContext(long seed,double regionalElevation,double mountainEnvelope,
    double primaryRidge,double secondaryRidge,double valley,double cirque,double canyon,
    double slope,double curvature,double flowX,double flowZ,double accumulation,
    double erosion,double deposition,double resistance,double exposure,double moisture,double temperature,
    double meso,double micro) {
    public FieldContext(long seed,double regionalElevation,double mountainEnvelope,double primaryRidge,double secondaryRidge,
        double valley,double cirque,double canyon,double slope,double curvature,double flowX,double flowZ,double accumulation,
        double erosion,double deposition,double resistance,double exposure,double moisture,double temperature) {
        this(seed,regionalElevation,mountainEnvelope,primaryRidge,secondaryRidge,valley,cirque,canyon,slope,curvature,flowX,flowZ,
            accumulation,erosion,deposition,resistance,exposure,moisture,temperature,0,0);
    }
    public static final FieldContext BASE=new FieldContext(0,0,0,0,0,0,0,0,0,0,0,0,1,0,0,.5,0,.5,.5);
}
