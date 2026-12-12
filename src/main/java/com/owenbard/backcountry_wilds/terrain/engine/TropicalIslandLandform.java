package com.owenbard.backcountry_wilds.terrain.engine;

import com.owenbard.backcountry_wilds.core.RegionalCache;
import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.core.noise.*;
import com.owenbard.backcountry_wilds.province.engine.ProvinceEngine;
import com.owenbard.backcountry_wilds.terrain.detail.TerrainLandform;

/** Global island groups: elongated mountain spines, irregular bays, shelf cays and deep crossings. */
public final class TropicalIslandLandform implements TerrainLandform {
    public record Geography(double height,double volcanic,double crater,double reef,double island,double peak,double volcanicCoast,boolean smallCay) {
        public Geography(double height,double volcanic,double crater,double reef,double island,double peak,double volcanicCoast){
            this(height,volcanic,crater,reef,island,peak,volcanicCoast,false);
        }
    }
    public record Island(double x,double z,double radius,double aspect,double angle,double peak,boolean volcano,long salt) {}
    public record Cay(double x,double z,double radius,double peak,long salt) {}
    public static final int GROUP=2400;
    private final long seed;
    private final GradientNoise coast,weather,depth;
    private final boolean ragged;
    private final boolean foldedRidges;
    private final boolean broaderFlutes;
    private final com.owenbard.backcountry_wilds.terrain.landforms.AdvancedTropicalLandform advanced;
    private final BoundedCache<Geography> samples=new BoundedCache<>(8192);
    private final RegionalCache<Island> islands=new RegionalCache<>(256);
    private final RegionalCache<java.util.List<Cay>> cayChains=new RegionalCache<>(256);
    public TropicalIslandLandform(long seed,ProvinceEngine provinces) {
        this(seed,provinces,com.owenbard.backcountry_wilds.terrain.profiles.AdvancedTerrainProfile.disabled());
    }
    public TropicalIslandLandform(long seed,ProvinceEngine provinces,com.owenbard.backcountry_wilds.terrain.profiles.AdvancedTerrainProfile profile) {this(seed,provinces,profile,false);}
    /** ragged (terrain 6): multi-octave coastline warp, so islands and cays get headlands, bays and spits instead of ellipses and circles. */
    public TropicalIslandLandform(long seed,ProvinceEngine provinces,com.owenbard.backcountry_wilds.terrain.profiles.AdvancedTerrainProfile profile,boolean ragged) {
        this(seed,provinces,profile,ragged,false);
    }
    public TropicalIslandLandform(long seed,ProvinceEngine provinces,com.owenbard.backcountry_wilds.terrain.profiles.AdvancedTerrainProfile profile,boolean ragged,boolean foldedRidges) {
        this(seed,provinces,profile,ragged,foldedRidges,false);
    }
    public TropicalIslandLandform(long seed,ProvinceEngine provinces,com.owenbard.backcountry_wilds.terrain.profiles.AdvancedTerrainProfile profile,boolean ragged,boolean foldedRidges,boolean broaderFlutes) {
        this.ragged=ragged;
        this.foldedRidges=foldedRidges;
        this.broaderFlutes=broaderFlutes;
        this.seed=seed;coast=new GradientNoise(seed^0x54524f50494301L);weather=new GradientNoise(seed^0x54524f50494302L);depth=new GradientNoise(seed^0x54524f50494303L);
        advanced=profile.enabled()?new com.owenbard.backcountry_wilds.terrain.landforms.AdvancedTropicalLandform(seed,profile):null;
    }
    /** Terrain 24: smooth concave cones cut by erosion gullies, without raised radial ribs or rim horns. */
    public TropicalIslandLandform naturalVolcanoes(boolean on){if(advanced!=null)advanced.natural(on);return this;}
    public boolean advanced(){return advanced!=null;}
    public boolean rockyCayAt(int x,int z){var cay=advanced==null?null:smallCayAt(x,z);return cay!=null&&com.owenbard.backcountry_wilds.terrain.landforms.AdvancedTropicalLandform.rocky(cay);}
    public boolean cayGrassAt(int x,int z){var cay=advanced==null?null:smallCayAt(x,z);return cay!=null&&advanced.cayGrass(cay,shapeX(x,z),shapeZ(x,z));}
    // Coastline warp for ragged shapes. Integer results keep every shape query on the block grid.
    private int shapeX(int x,int z){return ragged?x+(int)Math.round(coast.sample(x/720.0+31.1,z/720.0-5.3)*170+coast.sample(x/230.0-8.8,z/230.0+14.6)*62+coast.sample(x/75.0+2.2,z/75.0+6.4)*20):x;}
    private int shapeZ(int x,int z){return ragged?z+(int)Math.round(coast.sample(x/720.0-12.4,z/720.0+22.9)*170+coast.sample(x/230.0+17.5,z/230.0-3.1)*62+coast.sample(x/75.0-9.6,z/75.0+1.7)*20):z;}
    public double beachLimitAt(int x,int z){return advanced==null?73:advanced.beachLimit(x,z);}
    private static double unit(long h){return (h>>>11)*0x1.0p-53;}
    private static double smooth(double v){double t=Math.clamp(v,0,1);return t*t*(3-2*t);}
    public Island islandAt(int gx,int gz) {
        return islands.get(gx,gz,k->{
            long h=Hash64.mix(seed^gx*0x9e3779b97f4a7c15L^gz*0xc2b2ae3d27d4eb4fL^0x49534c414e44L);
            boolean volcano=unit(Hash64.mix(h+7))<.14;
            return new Island((gx+.34+unit(h)*.32)*GROUP,(gz+.34+unit(Hash64.mix(h+1))*.32)*GROUP,
                volcano?430+unit(Hash64.mix(h+2))*120:660+unit(Hash64.mix(h+2))*160,
                .58+unit(Hash64.mix(h+3))*.19,unit(Hash64.mix(h+4))*Math.PI*2,
                volcano?215+unit(Hash64.mix(h+5))*30:205+unit(Hash64.mix(h+5))*80,volcano,h);
        });
    }
    public Geography geographyAt(int x,int z){return samples.get(x,z,k->calculate(x,z));}
    /** Small independent dry cays on one shared, curved shallow-water platform. */
    public java.util.List<Cay> smallCaysAt(int gx,int gz){return cayChains.get(gx,gz,k->buildCays(gx,gz));}
    private java.util.List<Cay> buildCays(int gx,int gz){
        var host=islandAt(gx,gz);long chain=Hash64.mix(host.salt()^0x54494e5943415953L);
        if(unit(chain)>.72)return java.util.List.of();
        int count=3+(int)(unit(Hash64.mix(chain+1))*5);double cos=Math.cos(host.angle()),sin=Math.sin(host.angle());
        double off=host.radius()*host.aspect()+290+unit(Hash64.mix(chain+2))*60;
        java.util.List<Cay> best=java.util.List.of();double clearance=-999;
        for(int side:new int[]{-1,1})for(double shift:new double[]{-250,-80,80,250}){
            var candidate=new java.util.ArrayList<Cay>();double along=-(count-1)*57.5+shift;
            for(int i=0;i<count;i++){
                long salt=Hash64.mix(chain+100+i);if(i>0)along+=(advanced!=null?105:90)+unit(Hash64.mix(salt+1))*(advanced!=null?38:42);
                double bend=35*Math.sin(i/(double)(count-1)*Math.PI)+unit(Hash64.mix(salt+2))*12;
                double across=side*(off+bend);
                boolean rocky=advanced!=null&&(unit(Hash64.mix(chain+500))<.30||unit(Hash64.mix(salt+500))<.12);
                double peak=advanced==null?75+unit(Hash64.mix(salt+4))*10:rocky?95+unit(Hash64.mix(salt+4))*28:66.5+unit(Hash64.mix(salt+4))*.9;
                candidate.add(new Cay(host.x()+cos*along-sin*across,host.z()+sin*along+cos*across,
                    (advanced!=null?42:50)+unit(Hash64.mix(salt+3))*(advanced!=null?20:28),peak,salt));
            }
            if(advanced!=null)for(int i=1;i<candidate.size();i++){
                // Flatter cays have wider dry shoulders. Retain a real water crossing
                // between adjacent lobes rather than allowing their skirts to merge.
                for(int attempt=0;attempt<8;attempt++){
                    var a=candidate.get(i-1);var b=candidate.get(i);
                    int mx=(int)Math.round((a.x()+b.x())*.5),mz=(int)Math.round((a.z()+b.z())*.5);
                    double h=Math.max(cayLandHeight(a,cayRadiusAt(a,mx,mz),mx,mz),cayLandHeight(b,cayRadiusAt(b,mx,mz),mx,mz));
                    if(h<=61.5)break;
                    candidate.set(i-1,new Cay(a.x(),a.z(),a.radius()*.92,a.peak(),a.salt()));
                    candidate.set(i,new Cay(b.x(),b.z(),b.radius()*.92,b.peak(),b.salt()));
                }
            }
            double gap=9999;
            for(var cay:candidate)gap=Math.min(gap,majorClearance(cay.x(),cay.z(),gx,gz)-cay.radius());
            if(gap>clearance){clearance=gap;best=java.util.List.copyOf(candidate);}
        }
        return clearance>=45?best:java.util.List.of();
    }
    private double majorClearance(double x,double z,int gx,int gz){
        double gap=9999;
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++){
            var a=islandAt(gx+dx,gz+dz);double wx=x-a.x(),wz=z-a.z(),cos=Math.cos(a.angle()),sin=Math.sin(a.angle());
            double r=Math.hypot((wx*cos+wz*sin)/a.radius(),(-wx*sin+wz*cos)/(a.radius()*a.aspect()));
            gap=Math.min(gap,(r-1.2)*a.radius()*a.aspect());
            for(int i=0;i<3;i++){
                long salt=Hash64.mix(a.salt()+100+i);double theta=a.angle()+.25+unit(salt)*.65,distance=850+i*220;
                double cx=a.x()+Math.cos(theta)*distance,cz=a.z()+Math.sin(theta)*distance,small=95+unit(Hash64.mix(salt+1))*95;
                double sr=Math.hypot((x-cx)/small,(z-cz)/(small*.65));gap=Math.min(gap,(sr-1.15)*small*.65);
            }
        }
        return gap;
    }
    /** Winning tiny dry-land descriptor, or null on shelves and other islands. */
    public Cay smallCayAt(int x,int z){
        if(!geographyAt(x,z).smallCay())return null;Cay best=null;double height=64;
        int gx=Math.floorDiv(x,GROUP),gz=Math.floorDiv(z,GROUP);
        int sx=shapeX(x,z),sz=shapeZ(x,z);
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)for(var cay:smallCaysAt(gx+dx,gz+dz)){
            if(!inCayEnvelope(cay,sx,sz))continue;
            double h=cayLandHeight(cay,cayRadiusAt(cay,sx,sz),sx,sz);if(h>height){height=h;best=cay;}
        }
        return best;
    }
    private static boolean inCayEnvelope(Cay cay,int x,int z) {
        // Shelf support ends at r=1.65. Rotation cannot enlarge the major axis,
        // the lobes scale it by at most 1.29, and unit-gradient noise is bounded
        // by sqrt(2). (1.65 + .15*sqrt(2))*1.29 < 2.5.
        double reach=cay.radius()*2.5;
        return Math.abs(x-cay.x())<=reach&&Math.abs(z-cay.z())<=reach;
    }
    private double cayRadiusAt(Cay cay,int x,int z){
        if(advanced!=null)return advanced.cayRadius(cay,x,z);
        return Math.hypot((x-cay.x())/cay.radius(),(z-cay.z())/(cay.radius()*.8))
            +coast.sample(x/120.0+19.7,z/120.0-21.3)*.10;
    }
    private double cayLandHeight(Cay cay,double r,int x,int z){return advanced!=null?advanced.cayHeight(cay,r,x,z):r<1?53+(cay.peak()-53)*Math.pow(1-r,1.35):53;}
    @Override public Sample sampleAt(int x,int z) {
        var g=geographyAt(x,z);
        double valley=smooth((.15-Math.abs(weather.sample(x/230.0+7.1,z/230.0-3.9)))/.15)*g.island();
        return new Sample(g.height(),g.island(),smooth((g.height()-85)/180),valley,weather.sample(x/90.0,z/90.0));
    }
    @Override public double minimumHeight(int seaLevel){return 8;}
    @Override public int waterPlaneAt(int x,int z){return 64;}
    private Geography calculate(int x,int z) {
        double seabed=18+depth.fbm(x/1700.0+13.7,z/1700.0-8.2,3,2,.5)*14;
        double height=seabed,volcanic=0,crater=0,island=0,peak=0,shelf=0,volcanicCoast=0;
        boolean smallCay=false;int gx=Math.floorDiv(x,GROUP),gz=Math.floorDiv(z,GROUP);
        int warpX=shapeX(x,z)-x,warpZ=shapeZ(x,z)-z;
        int shapedX=x+warpX,shapedZ=z+warpZ;
        double coastX=coast.sample(x/360.0+9.2,z/360.0-13.7)*55;
        double coastZ=coast.sample(x/360.0-4.8,z/360.0+7.2)*55;
        double satelliteWarp=coast.sample(x/120.0+2.7,z/120.0-9.1)*.12;
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++) {
            var a=islandAt(gx+dx,gz+dz);
            // The coastline warp fades out toward a volcano so the crater stays centred on its cone.
            double fade=a.volcano()?smooth((Math.hypot(x-a.x(),z-a.z())-260)/420):1;
            double wx=x+warpX*fade-a.x()+coastX;
            double wz=z+warpZ*fade-a.z()+coastZ;
            double cos=Math.cos(a.angle()),sin=Math.sin(a.angle());
            double u=(wx*cos+wz*sin)/a.radius();
            double v=(-wx*sin+wz*cos)/(a.radius()*a.aspect());
            double angle=Math.atan2(v,u),radius=Math.hypot(u,v);
            double bays=1+.10*Math.sin(angle*3+unit(a.salt())*6)+.07*Math.sin(angle*5+unit(Hash64.mix(a.salt()+1))*6);
            double r=radius/bays;
            double localShelf=1-smooth((r-1.0)/.65);
            double h=seabed+(53-seabed)*localShelf;
            if(r<1) {
                double body=Math.pow(1-r,1.15);
                double spine=body;
                double spineBlend=a.volcano()?0:smooth((.82-r)/.18);
                if(spineBlend>0) {
                    double phase=unit(Hash64.mix(a.salt()+11))*Math.PI*2;
                    double bend=.04*Math.sin(u*5+phase);
                    double cross=Math.pow(Math.max(0,1-Math.abs(v-bend)/.60),1.3);
                    double along=Math.pow(Math.max(0,1-Math.abs(u)),.35);
                    double crest=.86+.14*Math.cos(u*22+phase);
                    spine=cross*along*crest;
                }
                double rib=(1-Math.abs(weather.sample(x/230.0+7.1,z/230.0-3.9)))*.13;
                h=53+(a.peak()-53)*body;
                if(!a.volcano())h+=(rib-.07)*100*smooth((1-r)/.4);
                // Aligned radial valleys reach coastal coves; body remains rooted beneath them.
                double valley=Math.pow(Math.max(0,Math.cos(angle*4+weather.sample(x/600.0,z/600.0)*1.5)),8);
                double valleyCut=valley*24*smooth((r-.08)/.3)*(1-smooth((r-.85)/.15));
                h-=valleyCut;
                h+=weather.fbm(x/75.0-8.1,z/75.0+4.3,2,2,.4)*5*smooth((1-r)/.2);
                // Preserve even low coastal valleys exactly; raise only the mountain interior.
                if(spineBlend>0)h+=((a.peak()-53)*(.30*body+.70*spine-body)+valleyCut*.65)
                    *spineBlend*smooth((h-74)/40);
                if(foldedRidges&&!a.volcano()) {
                    double foot=smooth((h-74)/45)*(1-smooth((r-.70)/.24));
                    double spur=u+v*.35+.08*weather.sample(u*4+8,v*4-6)+.075*Math.sin(v*8);
                    double channel=Math.pow(.5+.5*Math.cos(spur*32),broaderFlutes?2.55:3.2);
                    double flank=smooth(Math.abs(v)/.32)*(1-smooth((Math.abs(v)-.52)/.39));
                    h+=foot*(112*spine+38*flank-(broaderFlutes?119:132)*channel*flank);
                }
                if(advanced!=null&&a.volcano())h=advanced.volcanoHeight(a,r,u,v,x,z);
            }
            double center=Math.hypot(x-a.x(),z-a.z());
            double caldera=a.volcano()?(advanced!=null?advanced.crater(a,x,z):1-smooth((center-33)/36)):0;
            if(caldera>0) {
                // A flat, enclosed floor with a broad rock rim, not a hollow mountain.
                h=h*(1-caldera)+(a.peak()-32)*caldera;
            }
            if(advanced!=null&&a.volcano()&&center<=94){
                double ring=advanced.rimWeight(a,x,z);h=Math.max(h,h*(1-ring)+advanced.summitRim(a,x,z));
            }else if(a.volcano()&&center>33&&center<94) {
                double ring=smooth((center-33)/21)*(1-smooth((center-70.5)/23.5));
                h=Math.max(h,h*(1-ring)+(a.peak()-7.5+weather.sample(x/80.0,z/80.0)*3)*ring);
            }
            if(h>height) {
                height=h;island=1-smooth((r-.65)/.5);peak=a.peak();
                volcanic=a.volcano()?(1-smooth((r-.27)/.40)):0;crater=caldera;
                volcanicCoast=a.volcano()?smooth((r-.76)/.10)*(1-smooth((r-1.18)/.25))
                    *smooth((coast.sample(x/330.0+17.3,z/330.0-4.7)+.1)/.3):0;
            }
            shelf=Math.max(shelf,localShelf);
            // A bent chain of satellites grows from the same geographic spine.
            for(int i=0;i<3;i++) {
                long salt=Hash64.mix(a.salt()+100+i);
                double distance=850+i*220,theta=a.angle()+.25+unit(salt)*.65;
                double cx=a.x()+Math.cos(theta)*distance,cz=a.z()+Math.sin(theta)*distance;
                double small=95+unit(Hash64.mix(salt+1))*95;
                // The satellite shelf ends at r=1.60 after the common distortion.
                double reach=small*(1.61+Math.abs(satelliteWarp));
                if(Math.abs(shapedX-cx)>reach||Math.abs(shapedZ-cz)>reach*.65)continue;
                double sr=Math.hypot((shapedX-cx)/small,(shapedZ-cz)/(small*.65));
                sr+=satelliteWarp;
                double ss=1-smooth((sr-.85)/.75);shelf=Math.max(shelf,ss);
                double sh=seabed+(52-seabed)*ss;
                if(sr<1)sh=52+(20+unit(Hash64.mix(salt+2))*42)*Math.pow(1-sr,1.2);
                if(sh>height){height=sh;island=1-smooth((sr-.5)/.55);volcanic=0;crater=0;peak=110;volcanicCoast=0;}
            }
        }
        // These low cays and their reef platform cannot overwrite taller major-island ground.
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++){
            var chain=smallCaysAt(gx+dx,gz+dz);
            for(int i=1;i<chain.size();i++){
                var a=chain.get(i-1);var b=chain.get(i);double vx=b.x()-a.x(),vz=b.z()-a.z();
                if(shapedX<Math.min(a.x(),b.x())-191||shapedX>Math.max(a.x(),b.x())+191
                    ||shapedZ<Math.min(a.z(),b.z())-191||shapedZ>Math.max(a.z(),b.z())+191)continue;
                double t=Math.clamp(((shapedX-a.x())*vx+(shapedZ-a.z())*vz)/(vx*vx+vz*vz),0,1);
                double distance=Math.hypot(shapedX-a.x()-vx*t,shapedZ-a.z()-vz*t);
                double platform=1-smooth((distance-55)/135);shelf=Math.max(shelf,platform);
                double sh=seabed+(50-seabed)*platform;
                if(sh>height){height=sh;volcanic=crater=island=peak=volcanicCoast=0;smallCay=false;}
            }
            for(var cay:chain){
                if(!inCayEnvelope(cay,shapedX,shapedZ))continue;
                double r=cayRadiusAt(cay,shapedX,shapedZ),ss=1-smooth((r-1)/.65);shelf=Math.max(shelf,ss);
                double h=r<1?cayLandHeight(cay,r,shapedX,shapedZ):seabed+(53-seabed)*ss;
                if(h>height){height=h;island=1-smooth((r-.65)/.5);peak=cay.peak();volcanic=crater=volcanicCoast=0;smallCay=h>64;}
            }
        }
        double patches=smooth((depth.fbm(x/210.0-4.1,z/210.0+9.7,2,2,.45)+.15)/.4);
        double reef=shelf*patches*smooth((height-39)/9)*(1-smooth((height-59)/5));
        return new Geography(Math.clamp(height,8,foldedRidges?405:335),volcanic,crater,reef,island,peak,volcanicCoast,smallCay);
    }
    /** Fill the enclosed sub-plane caldera floor up to its actual rock walls. */
    public int lavaPlaneAt(int x,int z) {
        int gx=Math.floorDiv(x,GROUP),gz=Math.floorDiv(z,GROUP);
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++) {
            var a=islandAt(gx+dx,gz+dz);
            if(a.volcano()&&Math.hypot(x-a.x(),z-a.z())<54) {
                int plane=(int)Math.floor(a.peak()-26);
                var geography=geographyAt(x,z);
                if(geography.crater()>0&&geography.height()<plane)return plane;
            }
        }
        return -1;
    }
}
