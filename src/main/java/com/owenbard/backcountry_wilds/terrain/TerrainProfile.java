package com.owenbard.backcountry_wilds.terrain;

public record TerrainProfile(
	ElevationRange elevationRange,
	double roughness,
	double valleyScale,
	String prominenceGoal,
    TerrainStyle style,
    com.owenbard.backcountry_wilds.terrain.detail.TerrainDetailProfile detailProfile,
    com.owenbard.backcountry_wilds.terrain.detail.TerrainLandform.Factory landformFactory,
    com.owenbard.backcountry_wilds.terrain.profiles.AdvancedTerrainProfile advancedProfile
) {
    public TerrainProfile {
        java.util.Objects.requireNonNull(advancedProfile,"advancedProfile");
    }
    public TerrainProfile(ElevationRange range,double roughness,double valleyScale,String goal,TerrainStyle style,
        com.owenbard.backcountry_wilds.terrain.detail.TerrainDetailProfile detailProfile,
        com.owenbard.backcountry_wilds.terrain.detail.TerrainLandform.Factory factory) {
        this(range,roughness,valleyScale,goal,style,detailProfile,factory,
            com.owenbard.backcountry_wilds.terrain.profiles.AdvancedTerrainProfile.disabled());
    }
    public TerrainProfile(ElevationRange range,double roughness,double valleyScale,String goal,TerrainStyle style,
        com.owenbard.backcountry_wilds.terrain.detail.TerrainDetailProfile detailProfile) {
        this(range,roughness,valleyScale,goal,style,detailProfile,null);
    }
    public TerrainProfile(ElevationRange range,double roughness,double valleyScale,String goal,TerrainStyle style) {
        this(range,roughness,valleyScale,goal,style,com.owenbard.backcountry_wilds.terrain.detail.TerrainDetailProfile.quiet());
    }
    public TerrainProfile(ElevationRange elevationRange,double roughness,double valleyScale,String prominenceGoal) {
        this(elevationRange,roughness,valleyScale,prominenceGoal,TerrainStyle.GRANITE_MOUNTAINS);
    }
}
