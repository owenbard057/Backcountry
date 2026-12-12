package com.owenbard.backcountry_wilds.terrain.landforms;
import com.owenbard.backcountry_wilds.core.noise.GradientNoise;
import com.owenbard.backcountry_wilds.core.noise.Hash64;
import com.owenbard.backcountry_wilds.terrain.detail.TerrainLandform;

/** Broad lowland shoulders and shallow valleys; no isolated grassland mountains.
 * Terrain 6 adds a regional character field, so a plain changes every few kilometres between
 * open prairie, rolling hills, ice-aligned drumlin fields and low dissected escarpments, with
 * occasional isolated knobs. */
public final class MeadowPlainsLandform implements TerrainLandform {
    private final GradientNoise broad,rolling,valleys,character,ice,steps,knobs;
    private final boolean varied;
    private volatile boolean lakes;
    /** Terrain 24: large glacial lakes with ragged shores, bays, points and islands. */
    public MeadowPlainsLandform lakes(boolean on,com.owenbard.backcountry_wilds.province.engine.ProvinceEngine provinces){lakes=on;this.provinces=provinces;return this;}
    private volatile com.owenbard.backcountry_wilds.province.engine.ProvinceEngine provinces;
    private final GradientNoise shoreNoise;
    private final long seed;
    public MeadowPlainsLandform(long seed){this(seed,false);}
    public MeadowPlainsLandform(long seed,boolean varied){
        this.seed=seed;this.varied=varied;
        broad=new GradientNoise(seed^0x4d4541444f57424cL);rolling=new GradientNoise(seed^0x4d4541444f57484cL);valleys=new GradientNoise(seed^0x4d4541444f575641L);
        character=new GradientNoise(seed^0x504c41494e434841L);ice=new GradientNoise(seed^0x504c41494e494345L);
        steps=new GradientNoise(seed^0x504c41494e535445L);knobs=new GradientNoise(seed^0x504c41494e4b4e4fL);
        shoreNoise=new GradientNoise(seed^0x4c414b4553484f52L);
    }
    private static double smooth(double v){v=Math.clamp(v,0,1);return v*v*(3-2*v);}
    public Sample sampleAt(int x,int z){
        double wx=x+valleys.sample(x/1700.0+7,z/1700.0-11)*95,wz=z+broad.sample(x/1700.0-8,z/1700.0+13)*95;
        double upland=smooth((broad.sample(wx/1850,wz/1850)+.5)/1.0);
        double valley=1-smooth((Math.abs(valleys.sample(wx/1250+5,wz/1250-9))-.04)/.19);
        double hills=rolling.fbm(wx/470,wz/630,2,2,.38)*14;
        double height=86+upland*34+hills*(1-valley*.6)-valley*(8+upland*10);
        if(varied)height+=character(x,z,wx,wz,valley);
        if(lakes){var l=lakeAt(x,z);if(l!=null)height=lakeHeight(l,x,z,height);}
        return new Sample(Math.clamp(height,lakes?58:70,varied?158:150),.5,.08+upland*.14,valley,0);
    }
    private double plainHeight(int x,int z) {
        double wx=x+valleys.sample(x/1700.0+7,z/1700.0-11)*95,wz=z+broad.sample(x/1700.0-8,z/1700.0+13)*95;
        double upland=smooth((broad.sample(wx/1850,wz/1850)+.5)/1.0);
        double valley=1-smooth((Math.abs(valleys.sample(wx/1250+5,wz/1250-9))-.04)/.19);
        double hills=rolling.fbm(wx/470,wz/630,2,2,.38)*14;
        return 86+upland*34+hills*(1-valley*.6)-valley*(8+upland*10)+(varied?character(x,z,wx,wz,valley):0);
    }
    /**
     * A glacial lake: one per 1,900-block cell in about 70% of the cells, 300 to 900 blocks long,
     * stretched along the region's ice direction like the scoured lakes of Minnesota or Ontario.
     * Its level is set from the plain round it, and a low moraine closes any side that falls away.
     */
    private record Lake(double x,double z,double rx,double rz,double angle,int level,long salt) {}
    private final com.owenbard.backcountry_wilds.core.RegionalCache<Lake> lakeCells=new com.owenbard.backcountry_wilds.core.RegionalCache<>(512);
    private static final Lake NO_LAKE=new Lake(0,0,0,0,0,-1,0);
    private static final int LAKE_CELL=1900;
    private Lake lakeCell(int cx,int cz) {
        return lakeCells.get(cx,cz,u->{
            long h=Hash64.mix(seed^0x474c414349414cL^cx*0x9E3779B97F4A7C15L^cz*0xC2B2AE3D27D4EB4FL);
            if(unit(h)>.7)return NO_LAKE;
            double x=(cx+.25+.5*unit(Hash64.mix(h+1)))*LAKE_CELL,z=(cz+.25+.5*unit(Hash64.mix(h+2)))*LAKE_CELL;
            double length=300+600*Math.pow(unit(Hash64.mix(h+3)),1.3);
            double width=length*(.32+.4*unit(Hash64.mix(h+4)));
            double angle=ice.sample(x/9000.0,z/9000.0)*Math.PI*1.4+(unit(Hash64.mix(h+5))-.5)*.7;
            // Level: a little under the lower part of the plain across the basin.
            double[] around=new double[9];int k=0;
            for(int i=-1;i<=1;i++)for(int j=-1;j<=1;j++)around[k++]=plainHeight((int)(x+i*length*.5),(int)(z+j*length*.5));
            java.util.Arrays.sort(around);
            int level=(int)Math.floor(around[2])-2;
            // Only wholly inside the plains, so no shore falls on a province edge.
            for(int i=0;i<12;i++){double t=i*Math.PI/6;
                if(provinces.influenceAt((int)(x+Math.cos(t)*length*.75),(int)(z+Math.sin(t)*length*.75),com.owenbard.backcountry_wilds.terrain.TerrainStyle.MEADOW_PLAINS)<.97)return NO_LAKE;}
            if(provinces.influenceAt((int)x,(int)z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.MEADOW_PLAINS)<.97)return NO_LAKE;
            return new Lake(x,z,length/2,width/2,angle,Math.max(level,64),h);
        });
    }
    /** Normalised distance from the lake centre: under one is water. */
    private double lakeRadius(Lake l,int x,int z) {
        double c=Math.cos(l.angle()),s=Math.sin(l.angle()),dx=x-l.x(),dz=z-l.z();
        double u=(dx*c+dz*s)/l.rx(),v=(-dx*s+dz*c)/l.rz();
        double theta=Math.atan2(v,u),phase=unit(l.salt())*20;
        // Bays and points at several sizes, plus fine shore noise, so no two lakes share an outline.
        double outline=1+.30*shoreNoise.sample(Math.cos(theta)*1.3+phase,Math.sin(theta)*1.3-phase)
            +.17*shoreNoise.sample(Math.cos(theta)*3.4-phase,Math.sin(theta)*3.4+phase*.7)
            +.07*shoreNoise.sample(x/70.0+phase,z/70.0-phase)+.03*shoreNoise.sample(x/19.0-phase,z/19.0+phase);
        return Math.sqrt(u*u+v*v)/outline;
    }
    private Lake lakeAt(int x,int z) {
        int cx=Math.floorDiv(x,LAKE_CELL),cz=Math.floorDiv(z,LAKE_CELL);Lake best=null;double r=1.45;
        for(int i=-1;i<=1;i++)for(int j=-1;j<=1;j++) {
            var l=lakeCell(cx+i,cz+j);if(l.level()<0)continue;
            double d=lakeRadius(l,x,z);if(d<r){r=d;best=l;}
        }
        return best;
    }
    private double lakeHeight(Lake l,int x,int z,double plain) {
        double r=lakeRadius(l,x,z);
        if(r<1) {
            double depth=(5+l.rz()/28)*Math.pow(smooth((1-r)/.75),.8)+2;
            double bed=l.level()-depth+shoreNoise.fbm(x/55.0+3.1,z/55.0-8.4,2,2,.5)*2.5;
            // Islands: a few knolls rise through the water, most often near the shore.
            double isle=shoreNoise.fbm(x/170.0+71.3,z/170.0-12.9,2,2,.45);
            double rise=smooth((isle-.24)/.14)*(l.level()+3+isle*20-bed)*smooth((r-.08)/.3);
            return Math.min(plain,bed+Math.max(0,rise));
        }
        // Shore: ground is at least a block above the water up to the moraine, then the plain.
        double t=smooth((r-1)/.45);
        double rim=l.level()+1.5+3*smooth((r-1)/.12)*(1-t);
        // Higher plain slopes down to the shore; lower plain meets a moraine at the rim.
        return plain>rim?rim+(plain-rim)*t:Math.max(plain,rim*(1-t)+plain*t);
    }
    @Override public int waterPlaneAt(int x,int z) {
        if(!lakes)return -1;
        var l=lakeAt(x,z);return l!=null&&lakeRadius(l,x,z)<1?l.level():-1;
    }
    private double character(int x,int z,double wx,double wz,double valley){
        // Four overlapping regional moods; soft weights so neighbouring moods grade into each other.
        double a=character.sample(x/3100.0+3.3,z/3100.0-9.1),b=character.sample(x/2700.0-14.2,z/2700.0+5.6);
        double rollingW=smooth((a+.05)/.30),prairieW=1-rollingW;
        double drumlinW=smooth((b-.04)/.22)*(.4+.6*prairieW);
        double escarpW=smooth((-b-.06)/.22);
        double knobW=smooth((character.sample(x/2200.0+21.4,z/2200.0+17.8)+.02)/.3);
        double quiet=1-.75*valley; // floodplains stay open
        double h=0;
        // Rolling hills: several wavelengths, so no single bump size repeats.
        h+=rollingW*quiet*(rolling.fbm(wx/290.0+5.1,wz/260.0-2.2,3,2.05,.5)*26+rolling.sample(wx/820.0-7.7,wz/760.0+1.9)*13);
        // Prairie: long low swells and shallow swales.
        h+=prairieW*quiet*rolling.fbm(wx/900.0-3.4,wz/1100.0+6.6,2,2,.45)*7;
        // Drumlins: elongated mounds aligned to a regional ice-flow direction.
        if(drumlinW>0){
            double angle=ice.sample(x/9000.0,z/9000.0)*Math.PI*1.4,c=Math.cos(angle),s=Math.sin(angle);
            double u=(wx*c+wz*s)/330.0,v=(-wx*s+wz*c)/105.0;
            double mound=Math.max(0,ice.fbm(u+40.3,v-12.8,2,2.2,.4)+.08);
            h+=drumlinW*quiet*Math.pow(mound,1.35)*32;
        }
        // Low escarpments: a broad upland steps down to a lower plain along a winding edge.
        // Its steep face is exactly where the slope-aligned gully filter dissects it.
        if(escarpW>0){
            double edge=steps.fbm(wx/1500.0+2.8,wz/1500.0-6.1,3,2,.45);
            double warp=steps.sample(wx/260.0,wz/260.0)*.05;
            h+=escarpW*(smooth((edge+warp-.02)/.07)*22-8);
        }
        // Isolated knobs: varied sizes and squash, partly buried into the plain.
        if(knobW>0){
            int cx=Math.floorDiv(x,640),cz=Math.floorDiv(z,640);double best=0;
            for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++){
                long hash=Hash64.mix(seed^0x4b4e4f42L^(cx+dx)*0x9E3779B97F4A7C15L^(cz+dz)*0xC2B2AE3D27D4EB4FL);
                if(unit(hash)>.45)continue;
                double px=(cx+dx+.15+.7*unit(Hash64.mix(hash+1)))*640,pz=(cz+dz+.15+.7*unit(Hash64.mix(hash+2)))*640;
                double size=55+150*Math.pow(unit(Hash64.mix(hash+3)),1.6),angle=unit(Hash64.mix(hash+4))*Math.PI;
                double squash=.45+.55*unit(Hash64.mix(hash+5)),c=Math.cos(angle),s=Math.sin(angle);
                double ox=wx-px+knobs.sample(x/90.0,z/90.0)*size*.35,oz=wz-pz+knobs.sample(x/90.0+9,z/90.0-4)*size*.35;
                double u=(ox*c+oz*s)/size,v=(-ox*s+oz*c)/(size*squash),r2=u*u+v*v;
                if(r2>=1)continue;
                double profile=Math.pow(1-r2,2)*(12+30*unit(Hash64.mix(hash+6)))*(size/205);
                double k=4,hh=Math.max(k-Math.abs(best-profile),0)/k;best=Math.max(best,profile)+hh*hh*k*.25;
            }
            h+=knobW*quiet*best;
        }
        return h;
    }
    private static double unit(long h){return (h>>>11)*0x1.0p-53;}
}
