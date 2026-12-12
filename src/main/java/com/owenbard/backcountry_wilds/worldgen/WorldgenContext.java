package com.owenbard.backcountry_wilds.worldgen;

import com.owenbard.backcountry_wilds.core.WorldgenRevisions;
import com.owenbard.backcountry_wilds.province.engine.ProvinceEngine;
import com.owenbard.backcountry_wilds.terrain.engine.TerrainEngine;
import com.owenbard.backcountry_wilds.climate.engine.ClimateEngine;
import com.owenbard.backcountry_wilds.hydrology.engine.HydrologyEngine;
import com.owenbard.backcountry_wilds.vegetation.engine.VegetationEngine;
import com.owenbard.backcountry_wilds.surface.engine.SurfaceEngine;

/** One immutable engine graph per world seed, owned by the serialized chunk generator. */
public final class WorldgenContext {
    public final long seed;
    private final com.owenbard.backcountry_wilds.core.noise.GradientNoise shelteredGroves;
    public final int layoutRevision;
    public final int environmentRevision;
    public final int terrainRevision;
    /** Fixed per disposable development run; never enabled by the production preset. */
    public final boolean uniformTerrain;
    /** World option: grow vanilla tree models in place of Backcountry's (bushes stay custom). Set before generation. */
    public volatile boolean vanillaTrees;
    public final ProvinceEngine provinces;
    public final TerrainEngine terrain;
    public final ClimateEngine climate;
    public final HydrologyEngine hydrology;
    public final VegetationEngine vegetation;
    public final SurfaceEngine surface;
    public final com.owenbard.backcountry_wilds.environment.detail.EnvironmentalDetailEngine environmentalDetails;
    public final com.owenbard.backcountry_wilds.terrain.debug.TerrainDebugMetrics debugMetrics=new com.owenbard.backcountry_wilds.terrain.debug.TerrainDebugMetrics();
    public WorldgenContext(long seed) {
        this(seed,"granite_highlands");
    }
    public WorldgenContext(long seed,String mode) {
        this(seed,mode,null);
    }
    public WorldgenContext(long seed,String mode,java.util.List<String> provinceSet) {
        this(seed,mode,provinceSet,0);
    }
    public WorldgenContext(long seed,String mode,java.util.List<String> provinceSet,int layoutRevision) {
        this(seed,mode,provinceSet,layoutRevision,0);
    }
    public WorldgenContext(long seed,String mode,java.util.List<String> provinceSet,int layoutRevision,int environmentRevision) {
        this(seed,mode,provinceSet,layoutRevision,environmentRevision,0);
    }
    public WorldgenContext(long seed,String mode,java.util.List<String> provinceSet,int layoutRevision,int environmentRevision,int terrainRevision) {
        this(seed,mode,provinceSet,layoutRevision,environmentRevision,terrainRevision,java.util.Map.of());
    }
    public WorldgenContext(long seed,String mode,java.util.List<String> provinceSet,int layoutRevision,int environmentRevision,int terrainRevision,
        java.util.Map<String,com.owenbard.backcountry_wilds.terrain.detail.TerrainLandform> landforms) {
        if(layoutRevision<0||layoutRevision>WorldgenRevisions.LAYOUT)throw new IllegalArgumentException("Unsupported Backcountry layout revision: "+layoutRevision);
        if(environmentRevision<0||environmentRevision>WorldgenRevisions.ENVIRONMENT)throw new IllegalArgumentException("Unsupported Backcountry environment revision: "+environmentRevision);
        this.layoutRevision=layoutRevision;
        this.environmentRevision=environmentRevision;
        if(terrainRevision<0||terrainRevision>WorldgenRevisions.TERRAIN)throw new IllegalArgumentException("Unsupported Backcountry terrain revision: "+terrainRevision);
        this.terrainRevision=terrainRevision;
        this.uniformTerrain=Boolean.getBoolean("backcountry_wilds.uniformTerrain");
        this.seed = seed;
        shelteredGroves=new com.owenbard.backcountry_wilds.core.noise.GradientNoise(seed^0x47524f564553L);
        var definitions=java.util.List.copyOf(com.owenbard.backcountry_wilds.province.ProvinceRegistry.all());
        if(mode.equals("all")&&provinceSet==null&&environmentRevision<10)
            definitions=definitions.stream().filter(p->!p.id().getPath().equals("high_plateau")&&!p.id().getPath().equals("appalachian_highlands")).toList();
        if(mode.equals("all")&&provinceSet==null&&layoutRevision<6)
            definitions=definitions.stream().filter(p->p.terrain().style()!=com.owenbard.backcountry_wilds.terrain.TerrainStyle.ANCIENT_RAINFOREST).toList();
        if(mode.equals("all")&&provinceSet==null&&layoutRevision<4)
            definitions=definitions.stream().filter(p->p.terrain().style()!=com.owenbard.backcountry_wilds.terrain.TerrainStyle.CASCADE_MOUNTAINS).toList();
        if(mode.equals("all")&&provinceSet==null&&layoutRevision<3)
            definitions=definitions.stream().filter(p->p.terrain().style()!=com.owenbard.backcountry_wilds.terrain.TerrainStyle.MEADOW_PLAINS).toList();
        // Before alpha.9, implicit mixed constructors meant the four continental families.
        if(mode.equals("all")&&provinceSet==null&&environmentRevision<2)
            definitions=definitions.stream().filter(p->p.terrain().style()!=com.owenbard.backcountry_wilds.terrain.TerrainStyle.TROPICAL_ARCHIPELAGO).toList();
        if(mode.equals("all")&&provinceSet!=null) {
            definitions=definitions.stream().filter(p->provinceSet.contains(p.id().getPath())).toList();
            if(definitions.size()!=provinceSet.size())throw new IllegalArgumentException("Unknown/duplicate saved province set: "+provinceSet);
        }
        if(!mode.equals("all")) {
            definitions=definitions.stream().filter(p->p.id().getPath().equals(mode)).toList();
            if(definitions.isEmpty())throw new IllegalArgumentException("Unknown Backcountry province mode: "+mode);
        }
        var placement=layoutRevision>=8?new com.owenbard.backcountry_wilds.province.engine.ProvinceEngineSettings(2_240,.68,650):
            mode.equals("all")&&layoutRevision>=2?new com.owenbard.backcountry_wilds.province.engine.ProvinceEngineSettings(3_700,layoutRevision>=7?.75:.25,layoutRevision>=7?1300:environmentRevision>=4?1050:650):
            layoutRevision==1&&mode.equals("all")?new com.owenbard.backcountry_wilds.province.engine.ProvinceEngineSettings(12_000,.65,1150):com.owenbard.backcountry_wilds.province.engine.ProvinceEngineSettings.alphaDefaults();
        provinces = new ProvinceEngine(seed,definitions,placement,layoutRevision);
        terrain = new TerrainEngine(seed,provinces,com.owenbard.backcountry_wilds.terrain.engine.TerrainEngineSettings.alphaDefaults(),terrainRevision,landforms,environmentRevision>=2&&layoutRevision>=2);
        climate = ClimateEngine.fromTerrainEngine(terrain);
        hydrology = HydrologyEngine.fromClimateEngine(climate,com.owenbard.backcountry_wilds.hydrology.engine.HydrologyEngineSettings.alphaDefaults(),environmentRevision);
        vegetation = VegetationEngine.fromHydrologyEngine(hydrology);
        surface = new SurfaceEngine(this);
        environmentalDetails = environmentRevision>=4&&terrainRevision>=2
            ?new com.owenbard.backcountry_wilds.environment.detail.EnvironmentalDetailEngine(this):null;
    }

    public double groveTreeMultiplier(int x,int z) {
        if(environmentRevision<12)return 1;
        double shade=shelteredGroves.fbm(x/162.0+6,z/162.0-9,2,2,.4);
        double edge=Math.clamp((shade-.015)/.24,0,1);
        return 1+.20*edge*edge*(3-2*edge);
    }
}
