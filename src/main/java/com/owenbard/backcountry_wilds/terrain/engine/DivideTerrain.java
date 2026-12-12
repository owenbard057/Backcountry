package com.owenbard.backcountry_wilds.terrain.engine;

import com.owenbard.backcountry_wilds.core.RegionalCache;
import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.core.noise.*;
import com.owenbard.backcountry_wilds.province.engine.ProvinceEngine;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
import java.util.*;

/** Connected, glacially incised ranges. All relief is rooted in the column height. */
public final class DivideTerrain {
    public record Sample(double height,double relief,double valley,double basin,double pass,int lakeLevel,boolean majorLake,int streamLevel,boolean waterfall) {}
    public record Basin(double x,double z,double radius,double aspect,double angle,int level,boolean major) {}
    public record Reach(double x,double z,double level) {}
    public record Chain(List<Basin> basins,List<Reach> route) {}
    private static final Chain EMPTY=new Chain(List.of(),List.of());
    private final long seed;
    private final ProvinceEngine provinces;
    private final boolean compactBasins;
    private final com.owenbard.backcountry_wilds.terrain.detail.TerrainLandform macroOverride;
    private final GradientNoise regional,warp,fracture;
    private final double cos,sin;
    private final BoundedCache<Sample> samples=new BoundedCache<>(8192);
    private final RegionalCache<Chain> chains=new RegionalCache<>(512);
    public DivideTerrain(ProvinceEngine provinces) {
        this(provinces,false);
    }
    public DivideTerrain(ProvinceEngine provinces,boolean compactBasins) {
        this(provinces,compactBasins,null);
    }
    public DivideTerrain(ProvinceEngine provinces,boolean compactBasins,com.owenbard.backcountry_wilds.terrain.detail.TerrainLandform macroOverride) {
        this.macroOverride=macroOverride;
        this.compactBasins=compactBasins;
        this.provinces=provinces;seed=provinces.seed();regional=new GradientNoise(seed^0x44495601);warp=new GradientNoise(seed^0x44495602);
        fracture=new GradientNoise(seed^0x44495603);
        double angle=unit(Hash64.mix(seed^0x444956414e474cL))*Math.PI;
        cos=Math.cos(angle);sin=Math.sin(angle);
    }
    public Sample sampleAt(int x,int z){return samples.get(x,z,k->sample(x,z));}
    /** H0-only provider for mixed enabled/disabled recipes; never includes reservoir cuts. */
    public Sample macroSampleAt(int x,int z){return baseAt(x,z);}
    public int basinCellSize(){return compactBasins?2400:4800;}
    /** Descriptors and their complete collars fit their revision-specific cells. */
    public Chain chainAt(int cx,int cz) {
        if(compactBasins)return chains.get(cx,cz,k->compactChainAt(cx,cz));
        return chains.get(cx,cz,k->{
            int mx=cx*4800+2400,mz=cz*4800+2400;
            for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++)
                if(provinces.influenceAt(mx+dx*1100,mz+dz*1100,TerrainStyle.NORTHERN_DIVIDE)<.999)return EMPTY;
            long hash=Hash64.mix(seed^cx*0x9e3779b97f4a7c15L^cz*0xc2b2ae3d27d4eb4fL^0x4449564c414b45L);
            if(unit(hash)>.72)return EMPTY;
            var candidates=new ArrayList<double[]>();
            for(int dx=-400;dx<=400;dx+=100)for(int dz=-400;dz<=400;dz+=100) {
                var b=baseAt(mx+dx,mz+dz);
                double score=1-Math.abs(b.height()-335)/85;
                if(b.height()>285&&b.height()<375)candidates.add(new double[]{score,mx+dx,mz+dz});
            }
            candidates.sort(Comparator.comparingDouble((double[] a)->a[0]).reversed());
            // Angular rock blades can block the first plausible headwater. Try a
            // bounded set of alternatives instead of abandoning the entire basin.
            for(int i=0;i<Math.min(8,candidates.size());i++) {
                var candidate=candidates.get(i);
                var chain=buildChain(mx,mz,hash,(int)candidate[1],(int)candidate[2]);
                if(!chain.basins().isEmpty())return chain;
            }
            return EMPTY;
        });
    }
    private Chain compactChainAt(int cx,int cz) {
        int mx=cx*2400+1200,mz=cz*2400+1200;
        for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++)
            if(provinces.influenceAt(mx+dx*450,mz+dz*450,TerrainStyle.NORTHERN_DIVIDE)<.999)return EMPTY;
        long hash=Hash64.mix(seed^cx*0x9e3779b97f4a7c15L^cz*0xc2b2ae3d27d4eb4fL^0x4449564c414b45L);
        if(unit(hash)>.72)return EMPTY;
        var candidates=new ArrayList<double[]>();
        for(int dx=-400;dx<=400;dx+=100)for(int dz=-400;dz<=400;dz+=100) {
            var b=baseAt(mx+dx,mz+dz);
            if(b.height()>285&&b.height()<375)candidates.add(new double[]{1-Math.abs(b.height()-335)/85,mx+dx,mz+dz});
        }
        candidates.sort(Comparator.comparingDouble((double[] a)->a[0]).reversed());
        for(int i=0;i<Math.min(16,candidates.size());i++) {
            var candidate=candidates.get(i);
            var chain=buildCompactChain(mx,mz,hash,(int)candidate[1],(int)candidate[2]);
            if(!chain.basins().isEmpty()&&compactContained(chain,mx,mz))return chain;
        }
        return EMPTY;
    }

    /** Conservative envelopes cover the warped banks, the full bowl collar and channel cuts. */
    private boolean compactContained(Chain chain,int mx,int mz) {
        for(var b:chain.basins()) {
            int extent=(int)Math.ceil(b.radius()*1.9)+64;
            if(!pureEnvelope((int)Math.round(b.x()),(int)Math.round(b.z()),extent,mx,mz))return false;
        }
        for(int i=1;i<chain.route().size();i++) {
            var a=chain.route().get(i-1);var b=chain.route().get(i);
            int steps=Math.max(1,(int)Math.ceil(Math.hypot(b.x()-a.x(),b.z()-a.z())/24));
            for(int j=0;j<=steps;j++) {
                int x=(int)Math.round(lerp(a.x(),b.x(),j/(double)steps)),z=(int)Math.round(lerp(a.z(),b.z(),j/(double)steps));
                if(!pureEnvelope(x,z,64,mx,mz))return false;
            }
        }
        return true;
    }

    private boolean pureEnvelope(int x,int z,int extent,int mx,int mz) {
        if(Math.abs(x-mx)+extent>=1200||Math.abs(z-mz)+extent>=1200)return false;
        for(int dx=-extent;dx<=extent;dx+=32)for(int dz=-extent;dz<=extent;dz+=32)
            if(provinces.influenceAt(x+dx,z+dz,TerrainStyle.NORTHERN_DIVIDE)<.999)return false;
        // The inclusive endpoint is not generally a multiple of the sampling stride.
        for(int offset=-extent;offset<=extent;offset+=32)
            if(provinces.influenceAt(x+extent,z+offset,TerrainStyle.NORTHERN_DIVIDE)<.999||provinces.influenceAt(x+offset,z+extent,TerrainStyle.NORTHERN_DIVIDE)<.999)return false;
        return provinces.influenceAt(x+extent,z+extent,TerrainStyle.NORTHERN_DIVIDE)>=.999;
    }

    private Chain buildChain(int mx,int mz,long hash,int sx,int sz) {
            double[] px=new double[16],pz=new double[16],ground=new double[16];px[0]=sx;pz[0]=sz;ground[0]=baseAt(sx,sz).height();
            double heading=0;
            for(int i=1;i<16;i++) {
                double drop=-1e9,ax=0,az=0,chosen=0;
                for(int direction=0;direction<16;direction++) {
                    double angle=direction*Math.PI/8;
                    if(i>1&&Math.cos(angle-heading)<.38)continue;
                    double nx=px[i-1]+80*Math.cos(angle),nz=pz[i-1]+80*Math.sin(angle);
                    if(Math.abs(nx-mx)>1600||Math.abs(nz-mz)>1600)continue;
                    double h=baseAt((int)Math.round(nx),(int)Math.round(nz)).height();
                    double score=ground[i-1]-h+(i>1?Math.cos(angle-heading)*2:0);
                    if(score>drop){drop=score;ax=nx;az=nz;chosen=angle;}
                }
                px[i]=ax;pz[i]=az;heading=chosen;ground[i]=baseAt((int)Math.round(ax),(int)Math.round(az)).height();
                if(ground[i]>ground[i-1]+12)return EMPTY;
            }
            double angle=Math.atan2(pz[15]-pz[0],px[15]-px[0]);
            double lowerRadius=190+unit(Hash64.mix(hash+1))*90;
            if(Math.hypot(px[6]-px[0],pz[6]-pz[0])<250||Math.hypot(px[15]-px[6],pz[15]-pz[6])<lowerRadius*1.5+160)return EMPTY;
            int[] stages={0,6,15};double[] radii={65+unit(Hash64.mix(hash+2))*25,100,lowerRadius};
            var basins=new ArrayList<Basin>();
            int previous=999;
            for(int b=0;b<3;b++) {
                int index=stages[b];double rim=ground[index];
                for(int r=0;r<20;r++) {
                    double a=r*Math.PI/10;
                    rim=Math.min(rim,baseAt((int)Math.round(px[index]+radii[b]*1.4*Math.cos(a)),(int)Math.round(pz[index]+radii[b]*1.4*Math.sin(a))).height());
                }
                int level=(int)Math.floor(Math.min(rim-5,previous-16));
                if(level<85||b==0&&level<250)return EMPTY;
                basins.add(new Basin(px[index],pz[index],radii[b],b==2?.62:.82,angle,level,b==2));previous=level;
            }
            double[] exits=new double[2],entries=new double[2];
            var knots=new TreeSet<Double>();for(int i=0;i<16;i++)knots.add((double)i);
            for(int segment=0;segment<2;segment++) {
                int start=stages[segment],end=stages[segment+1];exits[segment]=start;entries[segment]=end;
                for(double p=start;p<=end;p+=.0625) {
                    int x=(int)Math.round(point(px,p)),z=(int)Math.round(point(pz,p));
                    if(radius(basins.get(segment),x,z)<1)exits[segment]=p;
                    if(radius(basins.get(segment+1),x,z)<1)entries[segment]=Math.min(entries[segment],p);
                }
                if(exits[segment]>=entries[segment])return EMPTY;
                knots.add(exits[segment]);knots.add(entries[segment]);
            }
            var route=new ArrayList<Reach>();
            for(double p:knots) {
                int segment=p<=6?0:1,start=stages[segment];
                double t=(p-exits[segment])/(entries[segment]-exits[segment]);
                double level=lerp(basins.get(segment).level(),basins.get(segment+1).level(),smooth(t));
                // Every grade is below the original ground. A basin may cut a deep
                // cirque, but its connection can never build a raised water rail.
                double minimum=Double.MAX_VALUE;for(int j=start;j<=p;j++)minimum=Math.min(minimum,ground[j]-5);
                if(p>exits[segment]&&p<entries[segment])level=Math.max(basins.get(segment+1).level(),Math.min(level,minimum));
                if(!route.isEmpty())level=Math.min(level,route.getLast().level());
                route.add(new Reach(point(px,p),point(pz,p),level));
            }
            // Shared basin/connection levels at every junction.
            for(int i=0;i<3;i++) {
                var b=basins.get(i);var junction=route.stream().filter(r->Math.hypot(r.x()-b.x(),r.z()-b.z())<.01).findFirst();
                if(junction.isEmpty()||Math.abs(junction.get().level()-b.level())>.01)return EMPTY;
            }
            return new Chain(List.copyOf(basins),List.copyOf(route));
    }
    private Chain buildCompactChain(int mx,int mz,long hash,int sx,int sz) {
            double[] px=new double[16],pz=new double[16],ground=new double[16];px[0]=sx;pz[0]=sz;ground[0]=baseAt(sx,sz).height();
            double heading=0;
            for(int i=1;i<16;i++) {
                double drop=-1e9,ax=0,az=0,chosen=0;boolean found=false;
                for(int direction=0;direction<16;direction++) {
                    double angle=direction*Math.PI/8;
                    if(i>1&&Math.cos(angle-heading)<.38)continue;
                    double nx=px[i-1]+60*Math.cos(angle),nz=pz[i-1]+60*Math.sin(angle);
                    if(Math.abs(nx-mx)>650||Math.abs(nz-mz)>650)continue;
                    double h=baseAt((int)Math.round(nx),(int)Math.round(nz)).height();
                    double score=ground[i-1]-h+(i>1?Math.cos(angle-heading)*2:0);
                    if(score>drop){drop=score;ax=nx;az=nz;chosen=angle;found=true;}
                }
                if(!found)return EMPTY;
                px[i]=ax;pz[i]=az;heading=chosen;ground[i]=baseAt((int)Math.round(ax),(int)Math.round(az)).height();
                if(ground[i]>ground[i-1]+12)return EMPTY;
            }
            double angle=Math.atan2(pz[15]-pz[0],px[15]-px[0]);
            double lowerRadius=170+unit(Hash64.mix(hash+1))*70;
            if(Math.hypot(px[6]-px[0],pz[6]-pz[0])<250||Math.hypot(px[15]-px[6],pz[15]-pz[6])<lowerRadius*1.5+160)return EMPTY;
            int[] stages={0,6,15};double[] radii={65+unit(Hash64.mix(hash+2))*25,100,lowerRadius};
            var basins=new ArrayList<Basin>();
            int previous=999;
            for(int b=0;b<3;b++) {
                int index=stages[b];double rim=ground[index];
                for(int r=0;r<20;r++) {
                    double a=r*Math.PI/10;
                    rim=Math.min(rim,baseAt((int)Math.round(px[index]+radii[b]*1.4*Math.cos(a)),(int)Math.round(pz[index]+radii[b]*1.4*Math.sin(a))).height());
                }
                int level=(int)Math.floor(Math.min(rim-5,previous-16));
                if(level<85||b==0&&level<250)return EMPTY;
                basins.add(new Basin(px[index],pz[index],radii[b],b==2?.62:.82,angle,level,b==2));previous=level;
            }
            double[] exits=new double[2],entries=new double[2];
            var knots=new TreeSet<Double>();for(int i=0;i<16;i++)knots.add((double)i);
            for(int segment=0;segment<2;segment++) {
                int start=stages[segment],end=stages[segment+1];exits[segment]=start;entries[segment]=end;
                for(double p=start;p<=end;p+=.0625) {
                    int x=(int)Math.round(point(px,p)),z=(int)Math.round(point(pz,p));
                    if(radius(basins.get(segment),x,z)<1)exits[segment]=p;
                    if(radius(basins.get(segment+1),x,z)<1)entries[segment]=Math.min(entries[segment],p);
                }
                if(exits[segment]>=entries[segment])return EMPTY;
                knots.add(exits[segment]);knots.add(entries[segment]);
            }
            var route=new ArrayList<Reach>();
            for(double p:knots) {
                int segment=p<=6?0:1,start=stages[segment];
                double t=(p-exits[segment])/(entries[segment]-exits[segment]);
                double level=lerp(basins.get(segment).level(),basins.get(segment+1).level(),smooth(t));
                // Every grade is below the original ground. A basin may cut a deep
                // cirque, but its connection can never build a raised water rail.
                double minimum=Double.MAX_VALUE;for(int j=start;j<=p;j++)minimum=Math.min(minimum,ground[j]-5);
                if(p>exits[segment]&&p<entries[segment])level=Math.max(basins.get(segment+1).level(),Math.min(level,minimum));
                if(!route.isEmpty())level=Math.min(level,route.getLast().level());
                route.add(new Reach(point(px,p),point(pz,p),level));
            }
            // Shared basin/connection levels at every junction.
            for(int i=0;i<3;i++) {
                var b=basins.get(i);var junction=route.stream().filter(r->Math.hypot(r.x()-b.x(),r.z()-b.z())<.01).findFirst();
                if(junction.isEmpty()||Math.abs(junction.get().level()-b.level())>.01)return EMPTY;
            }
            return new Chain(List.copyOf(basins),List.copyOf(route));
    }
    private static double point(double[] values,double p) {
        int i=Math.min(values.length-2,(int)p);return lerp(values[i],values[i+1],p-i);
    }
    private double radius(Basin b,int x,int z) {
        double wx=x+warp.sample(x/95.0+7.3,z/110.0-8.1)*b.radius()*.19;
        double wz=z+fracture.sample(x/115.0-4.8,z/85.0+11.9)*b.radius()*.19;
        double dx=wx-b.x(),dz=wz-b.z(),c=Math.cos(b.angle()),s=Math.sin(b.angle());
        double u=(dx*c+dz*s)/b.radius(),v=(-dx*s+dz*c)/(b.radius()*b.aspect());
        double a=Math.atan2(v,u),phase=warp.sample(b.x()/370.0,b.z()/370.0)*6;
        // Unequal granite promontories and coves, rather than a warped circle.
        // The largest envelope remains inside the original measured rim.
        double shore=.92+.12*Math.sin(a*3+phase)+.075*Math.sin(a*5-phase*1.7);
        return Math.hypot(u,v)/shore;
    }
    private Sample sample(int x,int z) {
        var original=baseAt(x,z);int cell=basinCellSize();var chain=chainAt(Math.floorDiv(x,cell),Math.floorDiv(z,cell));
        double height=original.height(),basin=0;int lake=-1,stream=-1;boolean major=false,fall=false;
        for(var b:chain.basins()) {
            double r=radius(b,x,z);if(r>=1.35)continue;
            double depth=(b.major()?27:14)*Math.pow(Math.max(0,1-r),.7);
            double bowl=b.level()+1-depth;
            double shaped=r<=1?bowl:lerp(b.level()+1,original.height(),smooth((r-1)/.35));
            height=Math.min(height,shaped);basin=Math.max(basin,1-smooth((r-.65)/.7));
            if(r<1){lake=b.level();major=b.major();}
        }
        for(int i=1;i<chain.route().size();i++) {
            var a=chain.route().get(i-1);var b=chain.route().get(i);
            double dx=b.x()-a.x(),dz=b.z()-a.z();
            double t=Math.clamp(((x-a.x())*dx+(z-a.z())*dz)/(dx*dx+dz*dz),0,1);
            double distance=Math.hypot(x-lerp(a.x(),b.x(),t),z-lerp(a.z(),b.z(),t));
            if(distance>24)continue;
            // Hold the reservoir plane through its outlet notch. Skipping the
            // route inside a basin left a narrow dry dam at the bowl's rim.
            double level=lake>=0?lake:lerp(a.level(),b.level(),t),bed=level-2;
            height=Math.min(height,lerp(bed,original.height(),smooth((distance-4)/20)));
            if(lake<0&&distance<4&&level>=height+1){stream=(int)Math.floor(level);fall=a.level()-b.level()>12;}
        }
        return new Sample(Math.clamp(height,70,500),original.relief(),Math.max(original.valley(),basin*.6),basin,original.pass(),lake,major,stream,fall);
    }
    private Sample baseAt(int x,int z) {
        if(macroOverride!=null) {
            var s=macroOverride.sampleAt(x,z);
            return new Sample(s.height(),s.relief(),s.valley(),0,0,-1,false,-1,false);
        }
        double wx=x+510*warp.sample(x/2900.0+3.7,z/2900.0-11.3);
        double wz=z+510*warp.sample(x/2900.0-7.1,z/2900.0+19.2);
        double along=wx*cos+wz*sin,cross=-wx*sin+wz*cos;
        double phase=cross/1100+regional.sample(along/4100+17.1,cross/3700-9.3)*.7;
        double distance=Math.abs(Math.sin(phase));
        double reg=regional.sample(wx/4800+8.3,wz/4800-16.1);
        double mountain=.25+.75*smooth((reg+.22)/.48);
        double width=.055+.13*smooth((warp.sample(along/2200+9.1,cross/2700-4.7)+.3)/.6);
        double side=smooth((distance-width)/(.15+width*.3));
        double valley=1-smooth((distance-width)/.13);
        // Absolute cosine makes a cusp at the crest, rather than a rounded dome.
        // Seeded angular teeth share a continuous ridge; low teeth provide passes.
        double crest=Math.pow(1-Math.abs(Math.cos(phase)),3.0);
        // Above the forested shoulder, resistant upper rock rises in a narrow
        // arête. Keep an angular crown and the existing range spacing/height;
        // the steep face starts where the high forest already thins.
        double wallRibs=fracture.fbm(along/115+7.4,cross/190-11.2,2,2,.4);
        double rockDistance=Math.max(0,Math.abs(Math.cos(phase))+wallRibs*.045);
        double spike=Math.max(0,1-rockDistance/.24);
        // Unequal resistant bands break the upper rise into steep fractured
        // headwalls and small shelves, rather than one continuous stair slope.
        double resistance=.32*smooth((spike-.08)/.14)+.33*smooth((spike-.39)/.13)+.35*smooth((spike-.74)/.14);
        double upper=.20*crest+.80*(.25*spike+.75*resistance);
        double tooth=teeth((along+warp.sample(along/1400+4.7,cross/2200-6.3)*95)/280,cross/3500);
        double floor=115+42*smooth((reg+.42)/.84)+warp.sample(along/3100-6.8,cross/4300+2.9)*10;
        double h=floor+mountain*(135*side+(85+140*tooth)*upper);
        double wall=side*(1-valley)*mountain;
        // Fractures follow the range and are restricted to its exposed walls.
        double ribs=fracture.fbm(along/165+8.7,cross/90-14.6,3,2,.4);
        double joints=fracture.sample(along/31-11.2,cross/55+4.1);
        double detail=wall*(ribs*42+joints*18);
        // Deep, range-aligned joints separate neighboring summit teeth into
        // rock blades and narrow notches. Their influence ends above the valley.
        double summitJoint=1-smooth(Math.abs(fracture.sample(along/230+12.4,cross/600-7.6))/.16);
        h-=mountain*upper*summitJoint*65;
        double couloir=1-smooth(Math.abs(fracture.sample(along/125-7.1,cross/310+4.2))/.10);
        h-=mountain*upper*couloir*24;
        h+=detail+fracture.sample(x/130+7.9,z/130-18.1)*2*(1-wall);
        double ledge=Math.sin((h+warp.sample(x/450+4.3,z/450-9.6)*12)/9)*4.3;
        h+=ledge*wall*smooth((h-235)/80);
        return new Sample(Math.clamp(h,70,500),mountain*side,valley,0,(1-tooth)*crest,-1,false,-1,false);
    }
    private double teeth(double along,double cross) {
        int a=(int)Math.floor(along),b=(int)Math.floor(cross);
        double t=along-a,u=smooth(cross-b);
        double height=lerp(lerp(tooth(a,b),tooth(a+1,b),t),lerp(tooth(a,b+1),tooth(a+1,b+1),t),u);
        // Neighboring high crowns still need a saddle between them. Without
        // this erosional divide, interpolated high teeth form one broad dome.
        double saddleStrength=lerp(unit(Hash64.mix(seed^a*371L^b*619L)),unit(Hash64.mix(seed^a*371L^(b+1)*619L)),u);
        double saddle=(1-Math.abs(2*t-1))*(.32+.10*saddleStrength);
        return Math.max(0,height-saddle);
    }
    private double tooth(int a,int b){return Math.pow(unit(Hash64.mix(seed^a*0x9e3779b97f4a7c15L^b*0xc2b2ae3d27d4eb4fL)),.65);}
    private static double unit(long h){return (h>>>11)*0x1.0p-53;}
    private static double smooth(double v){double t=Math.clamp(v,0,1);return t*t*(3-2*t);}
    private static double lerp(double a,double b,double t){return a+(b-a)*t;}
}
