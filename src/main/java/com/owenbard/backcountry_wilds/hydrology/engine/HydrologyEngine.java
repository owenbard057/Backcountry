package com.owenbard.backcountry_wilds.hydrology.engine;

import com.owenbard.backcountry_wilds.climate.engine.ClimateEngine;
import com.owenbard.backcountry_wilds.climate.engine.ClimateSample;
import com.owenbard.backcountry_wilds.province.ProvinceDefinition;
import com.owenbard.backcountry_wilds.province.engine.ProvinceEngine;
import com.owenbard.backcountry_wilds.terrain.ElevationRange;
import com.owenbard.backcountry_wilds.terrain.engine.TerrainEngine;
import com.owenbard.backcountry_wilds.terrain.engine.TerrainSample;
import java.util.Objects;

/** Terrain-driven, world-seeded drainage. See WatershedEngine for the bounded catchment model. */
public final class HydrologyEngine {

	private final long seed;
    private final WatershedEngine watershed;
	private final ClimateEngine climateEngine;
	private final TerrainEngine terrainEngine;
	private final ProvinceEngine provinceEngine;
	private final HydrologyEngineSettings settings;
    private final boolean connected;
    private final int environmentRevision;
    public int environmentRevision(){return environmentRevision;}
    private final com.owenbard.backcountry_wilds.core.BoundedCache<WaterColumn> rawColumns=new com.owenbard.backcountry_wilds.core.BoundedCache<>(4096);
    private final com.owenbard.backcountry_wilds.core.BoundedCache<WaterColumn> guardedColumns=new com.owenbard.backcountry_wilds.core.BoundedCache<>(4096);
    private final com.owenbard.backcountry_wilds.core.BoundedCache<BankSeal> bankSeals=new com.owenbard.backcountry_wilds.core.BoundedCache<>(4096);
    public record BankSeal(int bottomY,int topY) {
        private static final BankSeal NONE=new BankSeal(1,0);
        public boolean contains(int y){return y>=bottomY&&y<=topY;}
        public boolean present(){return bottomY<=topY;}
    }

	public HydrologyEngine(long seed, ClimateEngine climateEngine, TerrainEngine terrainEngine, ProvinceEngine provinceEngine, HydrologyEngineSettings settings) {
		this(seed,climateEngine,terrainEngine,provinceEngine,settings,0);
	}
	public HydrologyEngine(long seed, ClimateEngine climateEngine, TerrainEngine terrainEngine, ProvinceEngine provinceEngine, HydrologyEngineSettings settings,int environmentRevision) {
        connected=environmentRevision>=1;
        this.environmentRevision=environmentRevision;
		this.seed = seed;
        this.watershed = new WatershedEngine(terrainEngine, settings,environmentRevision>=1,(x,z)->climateEngine.sampleAt(x,z).moisture(),environmentRevision>=2,environmentRevision>=3,environmentRevision>=4,environmentRevision>=7);
		this.climateEngine = Objects.requireNonNull(climateEngine, "climateEngine");
		this.terrainEngine = Objects.requireNonNull(terrainEngine, "terrainEngine");
		this.provinceEngine = Objects.requireNonNull(provinceEngine, "provinceEngine");
		this.settings = Objects.requireNonNull(settings, "settings");
	}

	/**
	 * Convenience factory that shares its seed, terrain engine, and province engine with an
	 * existing {@link ClimateEngine}, so all four engines agree on the same world.
	 */
	public static HydrologyEngine fromClimateEngine(ClimateEngine climateEngine) {
		TerrainEngine terrainEngine = climateEngine.terrainEngine();
		return new HydrologyEngine(climateEngine.seed(), climateEngine, terrainEngine, terrainEngine.provinceEngine(), HydrologyEngineSettings.alphaDefaults());
	}

	public static HydrologyEngine fromClimateEngine(ClimateEngine climateEngine, HydrologyEngineSettings settings) {
		TerrainEngine terrainEngine = climateEngine.terrainEngine();
		return new HydrologyEngine(climateEngine.seed(), climateEngine, terrainEngine, terrainEngine.provinceEngine(), settings);
	}
    public static HydrologyEngine fromClimateEngine(ClimateEngine climateEngine,HydrologyEngineSettings settings,int environmentRevision) {
        var terrain=climateEngine.terrainEngine();
        return new HydrologyEngine(climateEngine.seed(),climateEngine,terrain,terrain.provinceEngine(),settings,environmentRevision);
    }

	public long seed() {
		return seed;
	}

	public ClimateEngine climateEngine() {
		return climateEngine;
	}

	public TerrainEngine terrainEngine() {
		return terrainEngine;
	}

	public ProvinceEngine provinceEngine() {
		return provinceEngine;
	}

	public HydrologyEngineSettings settings() {
		return settings;
	}

	public WaterFeatureType typeAt(int blockX, int blockZ) {
		return sampleAt(blockX, blockZ).type();
	}

    public WaterColumn columnAt(int x, int z) {
        if(!connected)return rawColumnAt(x,z);
        return guardedColumns.get(x,z,k->{
            var water=rawAt(x,z);if(water.wet())return water;
            int bank=water.bedY();
            for(int direction=0;direction<4;direction++) {
                int nx=x+(direction==0?1:direction==1?-1:0),nz=z+(direction==2?1:direction==3?-1:0);
                var neighbor=rawAt(nx,nz);
                if(neighbor.wet()&&!neighbor.waterfall())bank=Math.max(bank,neighbor.waterY());
            }
            return bank==water.bedY()?water:new WaterColumn(bank,bank-1,water.type(),false,water.flow(),water.bankMoisture());
        });
    }
    private WaterColumn rawAt(int x,int z){return rawColumns.get(x,z,k->rawColumnAt(x,z));}
    /** Shallow cardinal side walls of contained water; deeper caves remain delegated. */
    public BankSeal dryBankSealAt(int x,int z) {
        if(!connected)return BankSeal.NONE;
        return bankSeals.get(x,z,k->{
            var bank=columnAt(x,z);if(bank.wet())return BankSeal.NONE;
            int bottom=Integer.MAX_VALUE,top=Integer.MIN_VALUE;boolean ocean=false;
            for(int direction=0;direction<4;direction++) {
                int nx=x+(direction==0?1:direction==1?-1:0),nz=z+(direction==2?1:direction==3?-1:0);
                var neighbor=columnAt(nx,nz);
                if(neighbor.wet()&&!neighbor.waterfall()) {
                    bottom=Math.min(bottom,neighbor.bedY()-1);top=Math.max(top,neighbor.waterY());
                    ocean|=neighbor.type()==WaterFeatureType.OCEAN;
                }
            }
            if(!ocean&&top<48)return BankSeal.NONE;
            if(!ocean)bottom=Math.max(48,bottom);
            top=Math.min(bank.bedY(),top);
            return bottom<=top?new BankSeal(bottom,top):BankSeal.NONE;
        });
    }
    private WaterColumn rawColumnAt(int x,int z) {
        var shelf=terrainEngine.springShelfAt(x,z);
        if(shelf.blend()>0) {
            int bed=terrainEngine.elevationAt(x,z);
            if(shelf.waterY()>bed)return new WaterColumn(bed,shelf.waterY(),WaterFeatureType.LEDGE_SPRING,
                shelf.falling(),shelf.falling()?1:0,.62);
            return new WaterColumn(bed,bed-1,WaterFeatureType.NONE,false,0,shelf.meadow()*.55);
        }
        int sea=terrainEngine.oceanPlaneAt(x,z);
        if(sea>=0)return new WaterColumn(terrainEngine.elevationAt(x,z),sea,WaterFeatureType.OCEAN,false,0,.5);
        int alpine=terrainEngine.alpineLakePlaneAt(x,z);
        if(alpine>=0){int ground=terrainEngine.elevationAt(x,z);if(ground<alpine)return new WaterColumn(ground,alpine,WaterFeatureType.ALPINE_LAKE,false,0,.7);}
        // A crater is a solid-rock lava basin, never a freshwater lake candidate.
        if(terrainEngine.tropicalInfluenceAt(x,z)>.5&&terrainEngine.tropical().geographyAt(x,z).crater()>.05)
            return WaterColumn.dry(terrainEngine.elevationAt(x,z));
        if(terrainEngine.nativeInfluenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_DIVIDE)>=.999) {
            var d=terrainEngine.divide().sampleAt(x,z);int ground=terrainEngine.elevationAt(x,z);
            int plane=Math.max(d.lakeLevel(),d.streamLevel());
            if(plane>=0) {
                if(ground<plane)return new WaterColumn(ground,plane,d.lakeLevel()>=0?
                    (plane>=250?WaterFeatureType.ALPINE_LAKE:WaterFeatureType.LAKE):WaterFeatureType.CREEK,d.waterfall(),d.streamLevel()>=0?.5:0,.6);
                return WaterColumn.dry(ground);
            }
        }
        int plane=terrainEngine.northernLakeLevelAt(x,z);
        if(plane>=0) {
            int ground=terrainEngine.elevationAt(x,z);
            if(ground<plane)return new WaterColumn(ground,plane,WaterFeatureType.LAKE,false,0,.6);
            // An accepted inlet may cut the dry shoreline collar before reaching
            // the lake. Keeping that collar unconditionally dry breaks its mouth.
            if(connected) {
                var inlet=watershed.sampleAt(x,z);
                if(inlet.wet())return inlet;
            }
            // Forested islands remain dry, including their enclosed depressions.
            return new WaterColumn(ground,ground-1,WaterFeatureType.NONE,false,0,.12);
        }
        var column=watershed.sampleAt(x,z);
        double north=terrainEngine.nativeInfluenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_FOREST);
        if(north>0) {
            double shore=terrainEngine.northern().sampleAt(x,z).shore();
            if(shore>0)return new WaterColumn(column.bedY(),column.waterY(),column.type(),column.waterfall(),column.flow(),Math.max(column.bankMoisture(),shore*.32*north));
        }
        return column;
    }

    public HydrologySample sampleAt(int x, int z) {
        WaterColumn water = columnAt(x, z);
        return new HydrologySample(water.type(), water.wet() ? water.waterY() : water.bedY(), water.waterfall(),
            water.bankMoisture(), water.flow(), terrainEngine.sampleAt(x, z).primaryProvince());
    }
}
