package com.owenbard.backcountry_wilds.terrain.engine;

import com.owenbard.backcountry_wilds.core.RegionalCache;
import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.core.noise.*;

/** Lower regional country, coherent uplifts/drainage, and rare eroded sandstone remnants. */
public final class RedCanyonTerrain {
    public record Sample(double height,double continental,double relief,double valley,double detail,
        double plateau,double canyon,double mesa,double butte,double badlands,double hoodoo,double wash,
        double woodland,double zion,double slot) {}
    public record Opening(int bottom,int top) { public boolean present(){return top>=bottom;} }
    public static final Opening NO_OPENING=new Opening(1,0);
    public record Landmark(int x,int z,double rx,double rz,double angle,double rise,int kind,double base) {}
    private static final int LANDMARK_CELL=2048;
    private final long seed;
    private final GradientNoise continental,regional,drainage,detail;
    private final RedCanyonDrainage tributaries;
    private final SandstoneStrata strata;
    private final BoundedCache<Sample> samples=new BoundedCache<>(8192);
    private final RegionalCache<Landmark> landmarks=new RegionalCache<>(1024);
    /** Terrain 17 real places (null before terrain 17). */
    private final RedCanyonTopography topography;
    public RedCanyonTerrain(long seed) { this(seed,null); }
    /** @param provinceGate Red Canyon Country influence; non-null turns on the terrain 17 real-topography places. */
    public RedCanyonTerrain(long seed,java.util.function.ToDoubleBiFunction<Integer,Integer> provinceGate) {
        this(seed,provinceGate,false);
    }
    public RedCanyonTerrain(long seed,java.util.function.ToDoubleBiFunction<Integer,Integer> provinceGate,boolean stableTemplates) {
        this.seed=seed;continental=new GradientNoise(Hash64.mix(seed^0x52454401));
        regional=new GradientNoise(Hash64.mix(seed^0x52454402));
        drainage=new GradientNoise(Hash64.mix(seed^0x52454403));detail=new GradientNoise(Hash64.mix(seed^0x52454404));
        strata=new SandstoneStrata(seed);
        tributaries=new RedCanyonDrainage(seed,(x,z)->unErodedAt(x,z).height(),(x,z)->baseAt(x,z).canyon()>.25);
        topography=provinceGate==null?null:new RedCanyonTopography(seed,provinceGate,this::regionalAt,stableTemplates);
        this.provinceGate=provinceGate;
    }
    private final java.util.function.ToDoubleBiFunction<Integer,Integer> provinceGate;
    private boolean calmCuts;
    /**
     * Terrain 19: slot canyons only cut the high interior of the province, and joint notches in
     * canyon walls are shallower, so no narrow trenches score the edge country.
     */
    public RedCanyonTerrain calmCuts(boolean on){calmCuts=on;return this;}
    private boolean quietSlots;
    /**
     * Terrain 28: slot canyons are shallower and fill in round the feet of mesas and buttes, and
     * the clefts cut into monument sides are gentler, so no ragged trench rings a monument.
     */
    public RedCanyonTerrain quietSlots(boolean on){quietSlots=on;if(topography!=null)topography.softBase(on);return this;}
    private SaltFlats salt;
    /** Terrain 29: salt flats round rugged desert peaks (needs the province gate). */
    public RedCanyonTerrain saltFlats(boolean on){if(on&&provinceGate!=null)salt=new SaltFlats(seed,provinceGate,(x,z)->unErodedAt(x,z).height(),(x,z)->topography!=null&&topography.at(x,z).canyonWeight()>.1);return this;}
    public SaltFlats.Sample saltAt(int x,int z){return salt==null?SaltFlats.Sample.NONE:salt.at(x,z);}
    /** Terrain 22: real places rotate so neighbouring cells differ. */
    public RedCanyonTerrain rotatePlaces(boolean on){if(topography!=null)topography.rotate(on);return this;}
    /** Regional surface before canyons: the low country plus its broad uplifts. */
    private double regionalAt(int x,int z) {
        double wx=x+180*detail.sample(x/1700.0+3.4,z/1700.0-9.1);
        double wz=z+180*regional.sample(x/1700.0-4.7,z/1700.0+6.2);
        double c=continental.fbm(wx/6500.0+13.7,wz/6500.0-5.4,2,2,.4);
        return 90+c*36+smooth((regional.sample(wx/2300.0+8.3,wz/2300.0-17.2)+.18)/.50)*115;
    }
    /** A real place (terrain 17) laid out in one placement cell. */
    public record Place(String id,String name,int x,int z) {}
    public static final int PLACE_CELL=RedCanyonTopography.CELL;
    /** The real place in a placement cell ({@link #PLACE_CELL} blocks), or null. */
    public Place placeInCell(int cellX,int cellZ) {
        if(topography==null)return null;
        var f=topography.featureAt(cellX,cellZ);
        return f.present()?new Place(f.template().id(),f.template().name(),(int)f.cx(),(int)f.cz()):null;
    }
    /** Id of the real place (terrain 17) at a column, or null. */
    public String topographyAt(int x,int z) {
        if(topography==null)return null;
        var e=topography.at(x,z);
        return e.present()&&(e.canyonWeight()>.5||e.flatten()>.5||e.add()>20)?e.id():null;
    }
    /** Terrain 18: 0..1, the river channel of a real canyon that has a river (Colorado, Virgin and others). */
    public double placeRiverAt(int x,int z){return topography==null?0:topography.riverAt(x,z);}
    public Sample sampleAt(int x,int z){return samples.get(x,z,unused->sampleUncached(x,z));}
    private Sample baseAt(int x,int z) {
        double wx=x+180*detail.sample(x/1700.0+3.4,z/1700.0-9.1);
        double wz=z+180*regional.sample(x/1700.0-4.7,z/1700.0+6.2);
        double c=continental.fbm(wx/6500.0+13.7,wz/6500.0-5.4,2,2,.4);
        double base=90+c*36;
        double uplift=smooth((regional.sample(wx/2300.0+8.3,wz/2300.0-17.2)+.18)/.50);
        double h=base+uplift*115;
        double gate=smooth((continental.sample(wx/5100.0-11.8,wz/5100.0+7.1)+.10)/.36);
        double distance=Math.abs(tributaries.majorFieldAt(x,z));
        // Vertical joints move each cliff band differently while keeping the parent low point.
        double ribs=detail.fbm(wx/210.0+5.8,wz/210.0-15.2,2,2,.4);
        double joints=regional.sample(wx/120.0-9.3,wz/120.0+4.1);
        double section=distance*(1+ribs*.24+joints*.11);
        double outer=1-smooth((distance-.035)/.29);
        double inner=1-smooth((distance-.006)/.032);
        double canyon=outer*gate;
        double apron=1-smooth((section-.045)/.34);
        double upperSection=distance*(1+ribs*.90+joints*.38);
        double middleSection=distance*(1+detail.fbm(wx/155.0-12.8,wz/155.0+8.1,2,2,.4)*.45+joints*.18);
        double upperCliff=1-smooth((upperSection-.215)/.014);
        double middleCliff=1-smooth((middleSection-.096)/.012);
        double lowerTalus=1-smooth((section-.025)/.078);
        double lowerCliff=1-smooth((section-.016)/.006);
        // Terrain 19: canyons shallow out toward the province edge instead of ending as a
        // half-depth stepped trench in the neighbouring country.
        double edgeFade=calmCuts&&provinceGate!=null?.15+.85*smooth((provinceGate.applyAsDouble(x,z)-.55)/.4):1;
        h-=gate*(apron*19+upperCliff*35+middleCliff*37+lowerTalus*24+lowerCliff*23)*(.30+.70*uplift)*edgeFade;
        double walls=gate*uplift*(1-inner)*(1-smooth((distance-.30)/.11));
        h+=walls*(ribs*28+joints*16);
        double fractureCut=1-smooth(Math.abs(detail.sample(wx/85.0-6.7,wz/135.0+10.9))/.11);
        h-=walls*fractureCut*(12+Math.max(0,joints)*18)*(calmCuts?.4:1);
        h=strata.ledgesAt(x,z,h,walls*.55);
        double zion=smooth((regional.sample(wx/6200.0-8.2,wz/6200.0+22.4)-.22)/.25)*gate;
        double zionCut=1-smooth((section-.012)/.026);
        double zionFace=base+uplift*135-zionCut*(45+uplift*108)
            -(1-smooth((section-.080)/.017))*32*uplift+(ribs*15+joints*9)*uplift*(1-zionCut);
        h=h*(1-zion)+zionFace*zion;
        double slot=(1-smooth(Math.abs(drainage.sample(wx/690.0+3.2,wz/690.0-9.5))/.018))
            *smooth((regional.sample(wx/3400.0+4.6,wz/3400.0+1.7)-.28)/.25)*uplift*(1-inner);
        if(calmCuts) {
            slot*=smooth((uplift-.45)/.35);
            if(provinceGate!=null&&slot>0)slot*=smooth((provinceGate.applyAsDouble(x,z)-.7)/.25);
        }
        h-=slot*(quietSlots?26:42);
        double badlands=1-smooth((continental.sample(wx/4200.0+4.2,wz/4200.0-13.5)+.42)/.23);
        double weather=detail.fbm(wx/140.0+9.3,wz/140.0-7.4,3,2,.4);
        double wash=(1-smooth(Math.abs(drainage.sample(wx/550.0+2.6,wz/550.0-4.1))/.020))*(1-uplift*.5);
        h+=weather*(2.5+badlands*23)*(1-inner*.7);
        if(calmCuts) {
            // A wash is a broad shallow swale, not a narrow trench.
            double swale=1-smooth(Math.abs(drainage.sample(wx/550.0+2.6,wz/550.0-4.1))/.06);
            h-=swale*swale*(3-2*swale)*5*(1-uplift*.5);
        } else h-=wash*6;
        h=Math.max(75+c*10,h);
        double woodland=smooth((h-140)/60)*smooth((regional.sample(wx/1400.0-2.1,wz/1400.0+5.6)+.20)/.40);
        return new Sample(h,(c+1)/2,uplift,Math.max(canyon,wash*.3),weather,
            uplift,canyon,0,0,badlands,0,Math.max(wash,inner*gate),woodland,zion,slot);
    }
    private Sample unErodedAt(int x,int z) {
        Sample b=baseAt(x,z);
        double h=b.height(),mesa=0,butte=0;
        int cx=Math.floorDiv(x,LANDMARK_CELL),cz=Math.floorDiv(z,LANDMARK_CELL);
        double ground=b.height();
        if(quietSlots&&b.slot()>0) {
            // Terrain 28: a slot fills in toward a monument's foot, so the monument stands on whole ground.
            double near=0;
            for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++) {
                Landmark f=landmarkAt(cx+dx,cz+dz);if(f.kind==0)continue;
                double cos=Math.cos(f.angle),sin=Math.sin(f.angle);
                double u=((x-f.x)*cos+(z-f.z)*sin)/f.rx,v=(-(x-f.x)*sin+(z-f.z)*cos)/f.rz;
                near=Math.max(near,1-smooth((Math.hypot(u,v)-1.1)/.7));
            }
            ground+=b.slot()*26*near;h=ground;
        }
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++) {
            Landmark f=landmarkAt(cx+dx,cz+dz);if(f.kind==0)continue;
            double cos=Math.cos(f.angle),sin=Math.sin(f.angle);
            double u=((x-f.x)*cos+(z-f.z)*sin)/f.rx,v=(-(x-f.x)*sin+(z-f.z)*cos)/f.rz;
            double radius=Math.hypot(u,v);
            if(radius>1.60)continue;
            double jointScale=Math.max(22,Math.min(95,Math.min(f.rx,f.rz)*.4));
            double fracture=detail.fbm(x/jointScale+7.7,z/jointScale-12.3,2,2,.4)*.25;
            double footprint=regional.sample(x/330.0-8.1,z/330.0+4.2)*.13;
            double angle=Math.atan2(v,u);
            double edge=radius+fracture+footprint+Math.sin(angle*3+f.angle)*.06+Math.sin(angle*5-f.angle)*.035;
            double core=f.kind==1?.65:.43;
            double upper=1-smooth((edge-core)/.09);
            double lower=1-smooth((edge-core-.25)/.12);
            double talus=1-smooth((edge-core-.22)/.53);
            double shape=upper*.63+lower*.20+talus*.17;
            if(shape<=0)continue;
            double summit=detail.fbm(x/70.0-4.5,z/70.0+18.3,2,2,.35)*7*upper;
            double mass=ground+f.rise*shape*(1-b.canyon*(f.kind==1?.7:.5))+summit;
            double face=4*shape*(1-shape);
            double fissure=1-smooth(Math.abs(detail.sample(x/41.0+17.3,z/41.0-8.9))/.06);
            double recess=1-smooth(Math.abs(regional.sample(x/105.0-4.3,z/75.0+11.9))/.13);
            mass-=f.rise*(quietSlots?fissure*.16+recess*.10:fissure*.35+recess*.14)*face;
            mass=strata.ledgesAt(x,z,mass,face*.78);
            h=Math.max(h,mass);
            if(f.kind==1)mesa=Math.max(mesa,shape);else butte=Math.max(butte,shape);

        }
        double hoodoo=hoodooAt(x,z);
        if(hoodoo>0) {
            h-=hoodoo*14;
            double fin=1-smooth(Math.abs(detail.sample(x/85.0+4.2,z/85.0-11.6))/.10);
            double brokenRidge=1-smooth(Math.abs(regional.sample(x/150.0-8.1,z/230.0+6.7))/.095);
            h+=hoodoo*(fin*19+brokenRidge*12+spireAt(x,z));
            h=strata.ledgesAt(x,z,h,hoodoo*.62);
        }
        return new Sample(Math.clamp(h,65,350),b.continental,Math.max(b.relief,Math.max(mesa,butte)),b.valley,b.detail,b.plateau,b.canyon,
            mesa,butte,b.badlands,hoodoo,b.wash,Math.max(b.woodland,mesa*.35),b.zion,b.slot);
    }
    private Sample sampleUncached(int x,int z) {
        Sample b=unErodedAt(x,z);double h=b.height();
        // Grade against the same finished rock terrain that erosion actually cuts.
        // Hoodoo amphitheaters can be lower than the broad regional base.
        var cut=tributaries.cutAt(x,z,h);
        double ledges=cut.strength()*(1-cut.strength())*1.8*smooth((h-cut.height()-8)/16);
        h=Math.clamp(Math.min(h,strata.ledgesAt(x,z,cut.height(),ledges)),65,350);
        double relief=b.relief,valley=Math.max(b.valley,cut.strength()),canyon=Math.max(b.canyon,cut.strength()*.8),
            butte=b.butte,wash=Math.max(b.wash,cut.strength()),woodland=b.woodland;
        var e=topography==null?RedCanyonTopography.NO_EFFECT:topography.at(x,z);
        if(e.present()) {
            // The procedural main canyon keeps its course (and river) through a real place.
            double open=1-smooth((b.canyon-.45)/.35);
            double cw=e.canyonWeight()*open,fw=e.flatten()*open*(quietSlots?.97:.85);
            if(cw>0) {
                double real=strata.ledgesAt(x,z,e.canyonHeight(),e.wall()*.75);
                h=h*(1-cw)+real*cw;
                canyon=canyon*(1-cw)+e.canyonField()*cw;
                valley=Math.max(valley,e.canyonField()*cw);
                wash=Math.max(wash,e.floor()*cw);
            }
            if(fw>0)h=h*(1-fw)+e.plain()*fw;
            if(e.add()>0) {
                h+=e.add()*open;
                if(e.butte()>0)h=strata.ledgesAt(x,z,h,e.butte()*open*.7);
            }
            butte=Math.max(butte,e.butte()*open);
            relief=Math.max(relief,e.desert()*open);
            woodland=Math.max(woodland,smooth((h-215)/70)*e.desert()*open);
            h=Math.clamp(h,65,640);
        }
        if(salt!=null) {
            var s=salt.at(x,z);
            if(s.present()) {
                double w=s.weight(),keep=1-w;
                h=Math.clamp(h*keep+s.height()*w,65,640);
                return new Sample(h,b.continental,Math.max(relief*keep,s.peak()),valley*keep,b.detail,b.plateau*keep,canyon*keep,
                    b.mesa*keep,butte*keep,b.badlands*keep,b.hoodoo*keep,wash*keep,woodland*keep,b.zion*keep,b.slot*keep);
            }
        }
        return new Sample(h,b.continental,relief,valley,b.detail,b.plateau,canyon,
            b.mesa,butte,b.badlands,b.hoodoo,wash,woodland,b.zion,b.slot);
    }
    public RedCanyonDrainage tributaries(){return tributaries;}
    public SandstoneStrata strata(){return strata;}
    /** Broad floor grade shared by the main canyon and its river, below the rock sills. */
    public double mainRiverGradeAt(double x,double z) {
        double wx=x+180*detail.sample(x/1700.0+3.4,z/1700.0-9.1),
            wz=z+180*regional.sample(x/1700.0-4.7,z/1700.0+6.2);
        return 73+continental.fbm(wx/6500.0+13.7,wz/6500.0-5.4,2,2,.4)*10;
    }
    /** Only selected macro canyon low corridors support reliable surface water. */
    public double waterSuitabilityAt(int x,int z) {
        var land=sampleAt(x,z);
        double floor=1-smooth((Math.abs(tributaries.majorFieldAt(x,z))-.007)/.035);
        double region=smooth((regional.sample(x/14000.0-7.3,z/14000.0+16.8)+.12)/.30);
        return floor*region*smooth((land.canyon()-.45)/.45);
    }
    public Landmark landmarkAt(int cellX,int cellZ) {
        return landmarks.get(cellX,cellZ,unused->{
            long salt=hash(cellX,cellZ,51);double chance=unit(salt);
            int kind=chance<.18?1:chance<.31?2:0;
            int x=cellX*LANDMARK_CELL+384+(int)((salt>>>8)%1280);
            int z=cellZ*LANDMARK_CELL+384+(int)((salt>>>25)%1280);
            double rx=kind==1?240+unit(Hash64.mix(salt+1))*460:kind==2?60+unit(Hash64.mix(salt+1))*100:85+unit(Hash64.mix(salt+1))*75;
            double rz=kind==1?180+unit(Hash64.mix(salt+2))*400:kind==2?50+unit(Hash64.mix(salt+2))*75:20+unit(Hash64.mix(salt+2))*16;
            double angle=unit(Hash64.mix(salt+3))*Math.PI;
            double rise=kind==1?70+unit(Hash64.mix(salt+4))*65:85+unit(Hash64.mix(salt+4))*55;
            Sample base=baseAt(x,z);
            return new Landmark(x,z,rx,rz,angle,rise,kind,base.height);
        });
    }
    private double hoodooAt(int x,int z) {
        int cx=Math.floorDiv(x,3072),cz=Math.floorDiv(z,3072);double best=0;
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++) {
            long salt=hash(cx+dx,cz+dz,61);if(unit(salt)>.095)continue;
            double px=(cx+dx)*3072.0+750+((salt>>>8)%1500),pz=(cz+dz)*3072.0+750+((salt>>>28)%1500);
            double rx=650+((salt>>>40)&255),rz=750+((salt>>>48)&255);
            double u=(x-px)/rx,v=(z-pz)/rz;
            best=Math.max(best,1-smooth((u*u+v*v-.15)/.85));
        }
        return best;
    }
    private double spireAt(int x,int z) {
        int cx=Math.floorDiv(x,64),cz=Math.floorDiv(z,64);double best=0;
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++) {
            long salt=hash(cx+dx,cz+dz,62);if(unit(salt)>.65)continue;
            double px=(cx+dx)*64.0+unit(Hash64.mix(salt+1))*64,pz=(cz+dz)*64.0+unit(Hash64.mix(salt+2))*64;
            double rx=5+unit(Hash64.mix(salt+3))*13,rz=6+unit(Hash64.mix(salt+4))*22;
            double angle=unit(Hash64.mix(salt+5))*Math.PI,cos=Math.cos(angle),sin=Math.sin(angle);
            double u=((x-px)*cos+(z-pz)*sin)/rx,v=(-(x-px)*sin+(z-pz)*cos)/rz;
            double r=Math.hypot(u,v)+detail.sample(x/21.0+5.7,z/21.0-9.8)*.15;
            double cap=1-smooth((r-.38)/.12),neck=1-smooth((r-.23)/.43),base=1-smooth((r-.7)/.65);
            double form=(cap*.34+neck*.47+base*.19)*(14+unit(Hash64.mix(salt+6))*44);
            best=Math.max(best,form);

        }
        return best;
    }
    /** Compatibility query: procedural natural arches are completely disabled. */
    public Opening openingAt(int x,int z) { return NO_OPENING; }
    private long hash(int x,int z,long purpose){return Hash64.mix(seed^x*0x9e3779b97f4a7c15L^z*0xc2b2ae3d27d4eb4fL^purpose);}
    private static double unit(long salt){return (salt>>>11)*0x1.0p-53;}
    private static double smooth(double t){t=Math.clamp(t,0,1);return t*t*(3-2*t);}
}
