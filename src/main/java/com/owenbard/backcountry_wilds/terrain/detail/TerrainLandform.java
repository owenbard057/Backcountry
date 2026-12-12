package com.owenbard.backcountry_wilds.terrain.detail;

/** Optional province-specific H0 provider. Shared detail/drainage needs no province-name branch. */
@FunctionalInterface
public interface TerrainLandform {
    @FunctionalInterface
    interface Factory {
        TerrainLandform create(long seed,com.owenbard.backcountry_wilds.province.engine.ProvinceEngine provinces);
    }
    record Sample(double height,double continental,double relief,double valley,double detail) {
        public Sample {
            if(!Double.isFinite(height)||!Double.isFinite(continental)||!Double.isFinite(relief)||!Double.isFinite(valley)||!Double.isFinite(detail))
                throw new IllegalArgumentException("Non-finite custom landform");
        }
    }
    Sample sampleAt(int x,int z);
    /** Native providers retain their land floor; ocean providers can expose submerged terrain. */
    default double minimumHeight(int seaLevel){return seaLevel+2;}
    /** An accepted reservoir plane, independent of final terrain or hydrology. */
    default int waterPlaneAt(int x,int z){return -1;}
}
