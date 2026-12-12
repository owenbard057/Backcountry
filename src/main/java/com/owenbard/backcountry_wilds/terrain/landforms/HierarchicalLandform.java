package com.owenbard.backcountry_wilds.terrain.landforms;
import com.owenbard.backcountry_wilds.terrain.detail.TerrainLandform;
/** Native recipes expose cached shape metadata to the shared analysis without resampling neighbours. */
public interface HierarchicalLandform extends TerrainLandform {
    record Shape(double regional,double mountain,double primary,double secondary,double valley,double cirque,double meso,double micro) {}
    Shape shapeAt(int x,int z);
}
