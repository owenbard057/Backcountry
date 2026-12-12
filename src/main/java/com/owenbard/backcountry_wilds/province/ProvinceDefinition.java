package com.owenbard.backcountry_wilds.province;

import com.owenbard.backcountry_wilds.climate.ClimateProfile;
import com.owenbard.backcountry_wilds.feature.FeatureGenerationPlan;
import com.owenbard.backcountry_wilds.hydrology.HydrologyProfile;
import com.owenbard.backcountry_wilds.surface.SurfacePalette;
import com.owenbard.backcountry_wilds.terrain.TerrainProfile;
import com.owenbard.backcountry_wilds.vegetation.VegetationProfile;
import net.minecraft.resources.Identifier;

public record ProvinceDefinition(
	Identifier id,
	String name,
	ProvinceIdentity identity,
	TerrainProfile terrain,
	ClimateProfile climate,
	HydrologyProfile hydrology,
	VegetationProfile vegetation,
	SurfacePalette surfacePalette,
	FeatureGenerationPlan features,
    ProvincePlacement placement
) {
    public ProvinceDefinition(Identifier id,String name,ProvinceIdentity identity,TerrainProfile terrain,
        ClimateProfile climate,HydrologyProfile hydrology,VegetationProfile vegetation,SurfacePalette surfacePalette,FeatureGenerationPlan features) {
        this(id,name,identity,terrain,climate,hydrology,vegetation,surfacePalette,features,ProvincePlacement.BROAD);
    }

    /** Remembered (id, id.toString()) pairs; there are only a dozen provinces. Copy-on-write. */
    private static volatile Object[] keys=new Object[0];
    /**
     * id().toString(), remembered. Engines look providers up by this string for every column;
     * Identifier.toString() builds and hashes a new string on each call, this returns the same
     * string (with its hash already cached) every time.
     */
    public String key() {
        Object[] known=keys;
        for(int i=0;i<known.length;i+=2)if(known[i]==id)return (String)known[i+1];
        synchronized(ProvinceDefinition.class) {
            known=keys;
            for(int i=0;i<known.length;i+=2)if(known[i]==id)return (String)known[i+1];
            // Registries hold a handful of identifiers; never let a stream of new ones grow this without bound.
            if(known.length>=256)return id.toString();
            Object[] grown=java.util.Arrays.copyOf(known,known.length+2);
            grown[known.length]=id;grown[known.length+1]=id.toString();
            keys=grown;
            return (String)grown[known.length+1];
        }
    }
}