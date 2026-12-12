package com.owenbard.backcountry_wilds.terrain.landforms;

import com.owenbard.backcountry_wilds.core.RegionalCache;
import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.core.noise.GradientNoise;
import com.owenbard.backcountry_wilds.core.noise.Hash64;
import com.owenbard.backcountry_wilds.province.engine.ProvinceEngine;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
import com.owenbard.backcountry_wilds.terrain.detail.TerrainLandform.Sample;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Terrain 15 Northern Divide: branching mountain ranges.
 *
 * <p>Each Divide site carries one range: a crooked spine 2-3 km long with three to seven
 * side ridges, some of which branch again. Every ridge segment owns a crest height that
 * rises to peaks and dips to saddles, and the ground falls away from the nearest crest with a
 * concave profile whose width grows with the crest. About one range in 6.5 is a super range
 * whose main summit stands 500-700 blocks above an ordinary one. About a third of the others
 * carry a faceted horn on the main summit, the only place where near-vertical faces are
 * common. Rounded granite domes rise from the foothill belt around every range.
 *
 * <p>Terrain 16 keeps the super-range, horn and dome rules but takes each range's ridge and
 * valley layout from real elevation data of a famous range ({@link TopoTemplates}), turned to
 * the long axis of its Divide core and sized to fill it, on a broad foothill pedestal. Spur
 * gullies give way to the real valley bottoms; rock breaks and fins stay procedural.
 */
public final class MajorRangeLandform implements HierarchicalLandform {
    /** One straight piece of a ridge. Crest heights are above the foothill floor. */
    public record Segment(double ax,double az,double bx,double bz,double crestA,double crestB,double along0,double along1) {}
    /**
     * Terrain 16: where a real-topography template sits. World offsets from the centre turn by
     * the heading into template cells of {@code scale} blocks; {@code mirror} flips the short axis.
     */
    public record Placement(TopoTemplates.Template template,double cx,double cz,double cos,double sin,double scale,boolean mirror,
                            double upliftLong,double upliftShort,double apronReachX,double apronReachZ) {}
    public record Range(List<Segment> segments,double summitX,double summitZ,double peak,boolean superRange,boolean horn,
                        double hornAngle,double minX,double minZ,double maxX,double maxZ,Placement topo) {
        public static final Range NONE=new Range(List.of(),0,0,0,false,false,0,0,0,0,0,null);
        public boolean present() { return topo!=null||!segments.isEmpty(); }
        /** Real range this one was shaped from, or empty for a procedural terrain 15 range. */
        public Optional<String> template() { return topo==null?Optional.empty():Optional.of(topo.template().id()); }
    }
    private record Column(Sample sample,Shape shape,double dome,double outsideLift) {}
    private record Ridge(double height,double second,double across,double along,double crest,double drainage) {
        Ridge(double height,double second,double across,double along,double crest) { this(height,second,across,along,crest,-1); }
    }

    public static final double SUPER_CHANCE=.155,HORN_CHANCE=.30;
    private static final double CEILING=1830;
    private final long seed;
    private final ProvinceEngine province;
    private final GradientNoise broad,joints,warp;
    private final RegionalCache<Range> ranges=new RegionalCache<>(256);
    private final BoundedCache<Column> columns=new BoundedCache<>(8192);
    /** One worker's last 5x5 range neighbourhood. Holds only range geometry, never this object. */
    private static final class Around { int gx=Integer.MIN_VALUE,gz=Integer.MIN_VALUE;Range[] ranges=new Range[0]; }
    private final ThreadLocal<Around> around=ThreadLocal.withInitial(Around::new);

    private final boolean topographic,edgeBudget,detailed;
    /** Terrain 18: distance from each range's summit to its province edge, by direction. */
    private final RegionalCache<float[]> edges=new RegionalCache<>(256);

    public MajorRangeLandform(long seed,ProvinceEngine province) { this(seed,province,false); }
    public MajorRangeLandform(long seed,ProvinceEngine province,boolean topographic) { this(seed,province,topographic,false); }

    /**
     * @param topographic terrain 16: ridge and valley layout from real elevation templates
     * @param edgeBudget  terrain 18: a range may rise only as fast as its distance from the province
     *                    edge allows, so no range stands as a walled tower at the edge of its core
     */
    public MajorRangeLandform(long seed,ProvinceEngine province,boolean topographic,boolean edgeBudget) { this(seed,province,topographic,edgeBudget,false); }

    /**
     * @param detailed terrain 19: templates that keep the real ridge and valley network, a super
     *                 uplift that lifts ridges more than valleys, and an edge limit that lowers
     *                 the whole relief near the province edge instead of planing it into a cone
     */
    public MajorRangeLandform(long seed,ProvinceEngine province,boolean topographic,boolean edgeBudget,boolean detailed) {
        this.detailed=detailed;
        this.seed=seed;
        this.topographic=topographic;
        this.edgeBudget=edgeBudget;
        this.province=province;
        broad=new GradientNoise(seed^0x4d414a4f5242L);
        joints=new GradientNoise(seed^0x4d414a4f524aL);
        warp=new GradientNoise(seed^0x4d414a4f5257L);
    }

    private boolean wide;
    /**
     * Terrain 20: ranges are laid out about half again as wide, lean less on the province blend,
     * and stand on a broad rolling pedestal, so they build up from long foothills instead of
     * erupting from the plain. {@link #apronAt} carries that build-up into neighbouring provinces.
     */
    public MajorRangeLandform wide(boolean on){wide=on;return this;}
    private boolean natural;
    /**
     * Terrain 23: real ranges keep their real shape. Templates come from {@link TopoTemplates#natural()}
     * (bigger crops around each range's key summits, real linear heights, finer cells), summits are
     * no longer compressed, and the foothill pedestal is a level plinth under the whole template that
     * eases out beyond its rim instead of a rounded mound that domed every range.
     */
    private boolean abrupt;
    public MajorRangeLandform abrupt(boolean on){abrupt=on;return this;}
    /** Terrain 28: whether this range rises abruptly, its foothill skirt cut to about a third. */
    private boolean abruptRange(Range range){
        if(!abrupt)return false;
        long h=com.owenbard.backcountry_wilds.core.noise.Hash64.mix(seed^Math.round(range.summitX())*0x9E3779B97F4A7C15L^Math.round(range.summitZ())*0xC2B2AE3D27D4EB4FL^0x4142525550L);
        return (h>>>11)*0x1.0p-53<.45;
    }
    public MajorRangeLandform natural(boolean on){natural=on;if(rotation!=null)rotation(true);return this;}
    private boolean squaretop;
    /** Terrain 24: the overlay set with the longer Wind River crop. */
    public MajorRangeLandform squaretop(boolean on){squaretop=on;return this;}
    private java.util.List<TopoTemplates.Template> templates(){return natural&&squaretop?TopoTemplates.natural24():natural?TopoTemplates.natural():detailed?TopoTemplates.detailed():TopoTemplates.all();}
    private com.owenbard.backcountry_wilds.core.TemplateRotation rotation;
    /** Terrain 22: neighbouring mountain blocks never share a real range (see {@link com.owenbard.backcountry_wilds.core.TemplateRotation}). */
    public MajorRangeLandform rotation(boolean on){
        rotation=on?new com.owenbard.backcountry_wilds.core.TemplateRotation(seed,0x52414e474553L,templates().size()):null;
        return this;
    }
    private static final double H_METRES_PER_BLOCK=6,V_METRES_PER_BLOCK=5,WIDE_PEDESTAL=.3,WIDE_SKIRT=1300,WIDE_ROOM_POWER=.3,WIDE_EDGE_SOFT=300,WIDE_EDGE_GRADE=.42,APRON=.2,APRON_SKIRT=2300;

    /**
     * Terrain 20: the foothill rise a range lends the ground around it, in blocks, out to about
     * 3.4 template half-widths. Neighbouring provinces add it (weighted by how little Divide they
     * hold), so the land climbs gradually into a range across the province border.
     */
    public double apronAt(int x,int z) {
        if(!wide)return 0;
        if(natural)return naturalApronAt(x,z);
        double spacing=province.settings().cellSize();
        int gx=(int)Math.floor(x/spacing),gz=(int)Math.floor(z/spacing);
        double best=0;
        for(var range:rangesAround(gx,gz)) {
            var p=range.topo();if(p==null)continue;var t=p.template();
            double dx=x-p.cx(),dz=z-p.cz();
            if(Math.abs(dx)>p.apronReachX()||Math.abs(dz)>p.apronReachZ())continue;
            double u=(dx*p.cos()+dz*p.sin())/p.scale(),v=(-dx*p.sin()+dz*p.cos())/p.scale();
            double hu=(t.width()-1)/2.0,hv=(t.height()-1)/2.0;
            double nu=Math.abs(u)/(hu+APRON_SKIRT/p.scale()),nv=Math.abs(v)/(hv+APRON_SKIRT/p.scale());
            double d=Math.sqrt(Math.sqrt(nu*nu*nu*nu+nv*nv*nv*nv));
            if(d>=1)continue;
            double base=range.superRange()?range.peak()*SUPER_BASE:range.peak();
            best=Math.max(best,base*APRON*Math.pow(1-smooth(d),1.4));
        }
        if(best<=0)return 0;
        // Rolling: the apron rises in broad swells and benches rather than one smooth ramp.
        double roll=.75+.5*broad.fbm(x/520.0-13.1,z/520.0+7.7,3,2,.5);
        return best*Math.max(.3,roll);
    }

    /**
     * Terrain 23: a real range does not stop at its province edge. Past the edge the neighbouring
     * province carries the range's own relief, fading out over {@link #NATURAL_OUTSIDE} blocks, so a
     * range wider than its mountain block keeps its real ridges instead of being planed into a cone.
     */
    private double naturalApronAt(int x,int z) {
        double spacing=province.settings().cellSize();
        int gx=(int)Math.floor(x/spacing),gz=(int)Math.floor(z/spacing);
        boolean near=false;
        for(var range:rangesAround(gx,gz))
            if(x>=range.minX()&&x<=range.maxX()&&z>=range.minZ()&&z<=range.maxZ()){near=true;break;}
        return near?column(x,z).outsideLift():0;
    }

    @Override public Sample sampleAt(int x,int z) { return column(x,z).sample(); }
    @Override public Shape shapeAt(int x,int z) { return column(x,z).shape(); }
    /** Height a foothill dome adds at this column, for surface painting and tests. */
    public double domeAt(int x,int z) { return column(x,z).dome(); }

    /** The range anchored on a Divide site, if that site belongs to the Divide. */
    public Optional<Range> rangeForCell(int gx,int gz) {
        var range=rangeAt(gx,gz);
        return range.present()?Optional.of(range):Optional.empty();
    }

    private Column column(int x,int z) { return columns.get(x,z,key->build(x,z)); }

    // ---- Range layout ---------------------------------------------------------------------

    private Range rangeAt(int gx,int gz) {
        return ranges.get(gx,gz,key->{
            boolean blockLayout=wide&&province.layoutRevision()>=9;
            if(blockLayout&&!province.rangeAnchorCell(gx,gz))return Range.NONE;
            var site=province.regionalSiteAt(gx,gz);
            if(site.province().terrain().style()!=TerrainStyle.NORTHERN_DIVIDE)return Range.NONE;
            if(blockLayout) {
                // Terrain 20 on layout 9: one true-scale range per 3x3 mountain block, centred on
                // the block (with a little jitter) and anchored on its middle cell.
                double size=province.settings().cellSize();
                double jx=(unit(Hash64.mix(seed^gx*0x632BE59BD9B4E019L^gz*0x85157AF5L))-.5)*size*.4;
                double jz=(unit(Hash64.mix(seed^gz*0x632BE59BD9B4E019L^gx*0x7A646E4DL))-.5)*size*.4;
                return layout(gx,gz,(gx+.5)*size+jx,(gz+.5)*size+jz);
            }
            return layout(gx,gz,site.seedX(),site.seedZ());
        });
    }

    private Range layout(int gx,int gz,double siteX,double siteZ) {
        // Centre the range on the province core so the blend does not cut its flank.
        double cx=siteX,cz=siteZ,sx=0,sz=0,sw=0;
        for(int ox=-1120;ox<=1120;ox+=160)for(int oz=-1120;oz<=1120;oz+=160) {
            double w=Math.pow(province.influenceAt((int)(siteX+ox),(int)(siteZ+oz),TerrainStyle.NORTHERN_DIVIDE),8);
            sx+=ox*w;sz+=oz*w;sw+=w;
        }
        if(sw>0) {
            double mx=sx/sw,mz=sz/sw,shift=Math.hypot(mx,mz),limit=Math.min(1,700/Math.max(1,shift));
            cx+=mx*limit;cz+=mz*limit;
        }
        var random=new Stream(Hash64.mix(seed^gx*0x9e3779b97f4a7c15L^gz*0xc2b2ae3d27d4eb4fL^0x52414e4745L));
        boolean superRange=random.next()<SUPER_CHANCE;
        boolean horn=superRange?random.next()<.5:random.next()<HORN_CHANCE;
        double peak=superRange?1500+random.next()*150:820+random.next()*110;
        double length=superRange?2400+random.next()*600:2000+random.next()*600;
        double heading=random.next()*Math.PI;
        if(topographic)return topoLayout(gx,gz,cx,cz,random,superRange,horn,peak,heading);
        double split=.4+random.next()*.2;
        double summitAlong=(random.next()-.5)*300;
        double wavelength=380+random.next()*160,phase=random.next()*Math.PI*2;

        // Spine: four crooked steps each way from the centre.
        List<double[]> spine=new ArrayList<>();
        spine.add(new double[]{cx,cz,0});
        for(int direction:new int[]{1,-1}) {
            double x=cx,z=cz,angle=heading+(direction>0?0:Math.PI),reach=length*(direction>0?split:1-split),step=reach/4,along=0;
            for(int i=0;i<4;i++) {
                angle+=(random.next()-.5)*.7;
                x+=Math.cos(angle)*step;z+=Math.sin(angle)*step;along+=step*direction;
                spine.add(new double[]{x,z,along});
            }
        }
        spine.sort((a,b)->Double.compare(a[2],b[2]));
        double first=spine.getFirst()[2],last=spine.getLast()[2];
        java.util.function.DoubleUnaryOperator crest=s->{
            double half=s>summitAlong?last-summitAlong:summitAlong-first;
            double envelope=1-.55*Math.pow(Math.min(1,Math.abs(s-summitAlong)/Math.max(1,half)),1.5);
            double rhythm=.80+.20*Math.cos((s-summitAlong)/wavelength*Math.PI+phase*0);
            return peak*envelope*rhythm+peak*.06*Math.exp(-Math.pow((s-summitAlong)/140,2));
        };
        List<Segment> segments=new ArrayList<>();
        for(int i=0;i+1<spine.size();i++) {
            var a=spine.get(i);var b=spine.get(i+1);
            segments.add(new Segment(a[0],a[1],b[0],b[1],crest.applyAsDouble(a[2]),crest.applyAsDouble(b[2]),a[2],b[2]));
        }
        double summitX=cx,summitZ=cz;
        for(int i=0;i+1<spine.size();i++) {
            var a=spine.get(i);var b=spine.get(i+1);
            if(a[2]<=summitAlong&&summitAlong<=b[2]) {
                double t=(summitAlong-a[2])/(b[2]-a[2]);
                summitX=a[0]+(b[0]-a[0])*t;summitZ=a[1]+(b[1]-a[1])*t;
            }
        }

        // Side ridges leave the spine at steep angles; nearly half fork again.
        int branches=superRange?5+(int)(random.next()*3):3+(int)(random.next()*4);
        for(int k=0;k<branches;k++) {
            int i=1+(int)(random.next()*(spine.size()-2));
            if(Math.abs(spine.get(i)[2]-summitAlong)<120)i=Math.min(spine.size()-2,i+1);
            var at=spine.get(i);
            double spineHeading=Math.atan2(spine.get(i+1)[1]-spine.get(i-1)[1],spine.get(i+1)[0]-spine.get(i-1)[0]);
            int side=((k%2==0)^(random.next()<.3))?1:-1;
            double angle=spineHeading+side*(.7+random.next()*.7);
            double branchLength=superRange?500+random.next()*800:400+random.next()*600;
            double start=crest.applyAsDouble(at[2])*.93,end=peak*(.28+random.next()*.08);
            double bump=.35+random.next()*.25,bumpHeight=.10+random.next()*.08;
            double offset=5000*(k+1);
            java.util.function.DoubleUnaryOperator branchCrest=s->{
                double t=s/branchLength;
                return start+(end-start)*Math.pow(t,.85)+peak*bumpHeight*Math.exp(-Math.pow((t-bump)/.13,2));
            };
            double x=at[0],z=at[1],step=branchLength/4;
            double[][] points=new double[5][];
            points[0]=new double[]{x,z,0};
            for(int j=0;j<4;j++) {
                angle+=(random.next()-.5)*.6;
                x+=Math.cos(angle)*step;z+=Math.sin(angle)*step;
                points[j+1]=new double[]{x,z,(j+1)*step};
            }
            for(int j=0;j<4;j++)segments.add(new Segment(points[j][0],points[j][1],points[j+1][0],points[j+1][1],
                branchCrest.applyAsDouble(points[j][2]),branchCrest.applyAsDouble(points[j+1][2]),points[j][2]+offset,points[j+1][2]+offset));
            if(random.next()<.45) {
                var fork=points[2];
                double forkAngle=angle+(random.next()<.5?1:-1)*(.8+random.next()*.5),forkLength=250+random.next()*300;
                double forkStart=branchCrest.applyAsDouble(fork[2])*.9,forkEnd=peak*.24;
                double fx=fork[0],fz=fork[1];
                for(int j=0;j<3;j++) {
                    forkAngle+=(random.next()-.5)*.5;
                    double nx=fx+Math.cos(forkAngle)*forkLength/3,nz=fz+Math.sin(forkAngle)*forkLength/3;
                    double c0=forkStart+(forkEnd-forkStart)*j/3.0,c1=forkStart+(forkEnd-forkStart)*(j+1)/3.0;
                    double forkOffset=90000+k*999;
                    segments.add(new Segment(fx,fz,nx,nz,c0,c1,j*forkLength/3+forkOffset,(j+1)*forkLength/3+forkOffset));
                    fx=nx;fz=nz;
                }
            }
        }
        double hornAngle=random.next()*Math.PI/2;
        double minX=Double.MAX_VALUE,minZ=Double.MAX_VALUE,maxX=-Double.MAX_VALUE,maxZ=-Double.MAX_VALUE;
        for(var s:segments) {
            double margin=width(Math.max(s.crestA(),s.crestB()))*1.8+120;
            minX=Math.min(minX,Math.min(s.ax(),s.bx())-margin);maxX=Math.max(maxX,Math.max(s.ax(),s.bx())+margin);
            minZ=Math.min(minZ,Math.min(s.az(),s.bz())-margin);maxZ=Math.max(maxZ,Math.max(s.az(),s.bz())+margin);
        }
        return new Range(List.copyOf(segments),summitX,summitZ,peak,superRange,horn,hornAngle,minX,minZ,maxX,maxZ,null);
    }

    /**
     * Terrain 16: lays a real range's relief template over the site, turned to a random heading
     * and sometimes mirrored. Super ranges use a larger footprint so their extra height keeps a
     * similar flank grade.
     */
    private Range topoLayout(int gx,int gz,double cx,double cz,Stream random,boolean superRange,boolean horn,double peak,double heading) {
        var templates=templates();
        int pick=(int)(random.next()*templates.size());
        if(rotation!=null){var key=province.mountainBlockKey(gx,gz);pick=rotation.index(key[0],key[1]);}
        var template=templates.get(pick);
        boolean mirror=random.next()<.5;
        // Fit the template to the Divide core around it: long axis along the core's long axis,
        // sized so the real relief fades out about where the province does.
        double[] core=coreFootprint(cx,cz);
        cx=core[0];cz=core[1];
        heading=core[2]+(random.next()-.5)*.5;
        double fit=Math.min(core[3]*1.12/((template.width()-1)/2.0),core[4]*1.3/((template.height()-1)/2.0));
        // Taller ranges need a wider footprint to keep the same flank grade.
        double minimum=15.5*(superRange?peak*SUPER_BASE:peak)/900;
        double spread=random.next();
        double scale=Math.clamp(fit*(.95+spread*.1),minimum,minimum*1.25);
        if(wide) {
            // Terrain 20: true scale. One block is about six metres across and five metres up
            // (1/6 of real size, heights exaggerated only 1.2 times), so every range keeps its real
            // length and proportions instead of being squeezed into its province core.
            scale=template.cellMeters()/H_METRES_PER_BLOCK*(.95+spread*.1);
            peak=template.reliefMeters()/V_METRES_PER_BLOCK;
            superRange=false;
            heading=core[2]+(heading-core[2])*2;
        }
        double cos=Math.cos(heading),sin=Math.sin(heading);
        if(wide) {
            // The highest ground sits near the middle of the mountain region, not at its edge,
            // so the climb from every side has room.
            double ou=(template.summitI()-(template.width()-1)/2.0)*scale,ov=(template.summitJ()-(template.height()-1)/2.0)*scale*(mirror?-1:1);
            cx-=(ou*cos-ov*sin)*.75;cz-=(ou*sin+ov*cos)*.75;
        }
        // A super range's central uplift follows the shape of its core, so a narrow core does not
        // wall the uplift in.
        double apronLong=(template.width()-1)/2.0*scale+APRON_SKIRT;
        double apronShort=(template.height()-1)/2.0*scale+APRON_SKIRT;
        // The rotated rectangle encloses the rounded apron. A small pad absorbs round-off.
        double apronReachX=Math.abs(apronLong*cos)+Math.abs(apronShort*sin)+1;
        double apronReachZ=Math.abs(apronLong*sin)+Math.abs(apronShort*cos)+1;
        var placement=new Placement(template,cx,cz,cos,sin,scale,mirror,Math.max(850,core[3]*SUPER_SPREAD),Math.max(650,core[4]*SUPER_SPREAD),apronReachX,apronReachZ);
        double su=(template.summitI()-(template.width()-1)/2.0)*scale,sv=(template.summitJ()-(template.height()-1)/2.0)*scale*(mirror?-1:1);
        double summitX=cx+su*cos-sv*sin,summitZ=cz+su*sin+sv*cos;
        // A super range lifts the middle of its Divide core, where the province blend cannot cut it;
        // the main summit moves halfway there from the template's own highest point.
        if(superRange){summitX=(summitX+cx)/2;summitZ=(summitZ+cz)/2;}
        // Terrain 18: a super range needs room around its summit; in a narrow core it stays ordinary.
        if(edgeBudget&&superRange&&edgeQuartile(summitX,summitZ)<SUPER_ROOM) {
            superRange=false;
            peak=820+(peak-1500)/150*110;
        }
        double hornAngle=random.next()*Math.PI/2;
        double hu=(template.width()-1)/2.0*scale,hv=(template.height()-1)/2.0*scale;
        double reach=PEDESTAL_REACH*1.02;
        if(wide){reach=1.02;double skirt=natural?NATURAL_SKIRT*1.3:WIDE_SKIRT;hu+=skirt;hv+=skirt;}
        double ex=(Math.abs(hu*cos)+Math.abs(hv*sin))*reach+80,ez=(Math.abs(hu*sin)+Math.abs(hv*cos))*reach+80;
        return new Range(List.of(),summitX,summitZ,peak,superRange,horn,hornAngle,cx-ex,cz-ez,cx+ex,cz+ez,placement);
    }

    /**
     * The full-strength Divide ground around a point, as {centreX, centreZ, long-axis angle,
     * long semi-axis, short semi-axis} of the ellipse with the same second moments.
     */
    private double[] coreFootprint(double cx,double cz) {
        // Only the core patch connected to this site, within one site spacing of it: a nearby
        // Divide patch or a neighbouring Divide site must not pull the range into the gap.
        final int reach=1440,step=120,size=2*reach/step+1;
        boolean[] core=new boolean[size*size],seen=new boolean[size*size];
        int start=-1;double nearest=Double.MAX_VALUE;
        for(int i=0;i<size;i++)for(int j=0;j<size;j++) {
            int ox=i*step-reach,oz=j*step-reach;
            if(Math.hypot(ox,oz)>reach)continue;
            if(province.influenceAt((int)(cx+ox),(int)(cz+oz),TerrainStyle.NORTHERN_DIVIDE)<.9)continue;
            core[i*size+j]=true;
            if(Math.hypot(ox,oz)<nearest){nearest=Math.hypot(ox,oz);start=i*size+j;}
        }
        double n=0,mx=0,mz=0,xx=0,zz=0,xz=0;
        if(start>=0) {
            var queue=new java.util.ArrayDeque<Integer>();
            queue.add(start);seen[start]=true;
            while(!queue.isEmpty()) {
                int k=queue.poll(),i=k/size,j=k%size;
                double ox=i*step-reach,oz=j*step-reach;
                n++;mx+=ox;mz+=oz;xx+=ox*ox;zz+=oz*oz;xz+=ox*oz;
                for(int[] d:new int[][]{{1,0},{-1,0},{0,1},{0,-1}}) {
                    int a=i+d[0],b=j+d[1];
                    if(a<0||b<0||a>=size||b>=size)continue;
                    int next=a*size+b;
                    if(core[next]&&!seen[next]){seen[next]=true;queue.add(next);}
                }
            }
        }
        if(n<4)return new double[]{cx,cz,0,1100,700};
        mx/=n;mz/=n;
        double a=xx/n-mx*mx,b=zz/n-mz*mz,c=xz/n-mx*mz;
        double root=Math.sqrt((a-b)*(a-b)/4+c*c);
        double major=2*Math.sqrt(Math.max(0,(a+b)/2+root)),minor=2*Math.sqrt(Math.max(0,(a+b)/2-root));
        double shift=Math.hypot(mx,mz),limit=Math.min(1,900/Math.max(1,shift));
        return new double[]{cx+mx*limit,cz+mz*limit,.5*Math.atan2(2*c,a-b),Math.max(major,600),Math.max(minor,400)};
    }

    /** Height above the foothill floor that a template range gives this (warped) column. */
    private Ridge topoRidge(Range range,double x,double z) {
        var p=range.topo();var t=p.template();
        double dx=x-p.cx(),dz=z-p.cz();
        double u=(dx*p.cos()+dz*p.sin())/p.scale(),v=(-dx*p.sin()+dz*p.cos())/p.scale();
        if(p.mirror())v=-v;
        double hu=(t.width()-1)/2.0,hv=(t.height()-1)/2.0;
        // Foothill pedestal: a broad low skirt reaching past the template so the real relief rises
        // from rolling foothills rather than straight from the plain.
        double pedestal;
        if(natural) {
            // A level plinth under the template, easing out over the skirt beyond its rim.
            double ou=Math.max(0,Math.abs(u)-hu)*p.scale(),ov=Math.max(0,Math.abs(v)-hv)*p.scale();
            double beyond=Math.sqrt(Math.sqrt(ou*ou*ou*ou+ov*ov*ov*ov))/WIDE_SKIRT;
            pedestal=beyond>=1||abruptRange(range)?0:Math.pow(1-smooth(beyond),1.25)*NATURAL_PEDESTAL;
        } else {
            double nu=wide?Math.abs(u)/(hu+WIDE_SKIRT/p.scale()):Math.abs(u)/(hu*PEDESTAL_REACH),nv=wide?Math.abs(v)/(hv+WIDE_SKIRT/p.scale()):Math.abs(v)/(hv*PEDESTAL_REACH);
            double d=Math.sqrt(Math.sqrt(nu*nu*nu*nu+nv*nv*nv*nv));
            pedestal=d>=1?0:wide?Math.pow(1-smooth(d),1.25)*WIDE_PEDESTAL:Math.pow(1-smooth(d),1.6)*PEDESTAL;
        }
        double relief,rimShare=0,mirrorI=u+hu,mirrorJ=v+hv;
        if(natural) {
            // Terrain 23 templates are not faded at their rim. Past the rim the range's own ground
            // carries on: a blurred copy of its surroundings plus its real ridges and valleys mirrored
            // across the rim, both easing out over a skirt of varying width. The land meets the rim
            // at its real height, so the range rises through broad foothills instead of a plinth.
            double ou=Math.max(0,Math.abs(u)-hu)*p.scale(),ov=Math.max(0,Math.abs(v)-hv)*p.scale();
            if(ou>0||ov>0) {
                double reach=NATURAL_SKIRT*(abruptRange(range)?.32:1)*(.7+.6*(.5+.5*broad.sample(x/1400.0+3.3,z/1400.0-9.1)));
                double out=Math.sqrt(Math.sqrt(ou*ou*ou*ou+ov*ov*ov*ov))/reach;
                rimShare=out>=1?1:smooth(out);
                mirrorI=mirror(u+hu,t.width()-1);mirrorJ=mirror(v+hv,t.height()-1);
                double base=t.skirt(u+hu,v+hv,NATURAL_BLUR_METRES);
                double detail=t.relief(mirrorI,mirrorJ)-t.skirt(mirrorI,mirrorJ,NATURAL_BLUR_METRES);
                relief=out>=1?0:Math.clamp(base+detail,0,1)*Math.pow(1-smooth(out),1.6);
            }
            else relief=Math.clamp(t.relief(u+hu,v+hv),0,1);
        }
        // Older templates already ease to zero at their rim (see TopoTemplateBuilder).
        else relief=Math.abs(u)>=hu||Math.abs(v)>=hv?0:Math.clamp(t.relief(u+hu,v+hv),0,1);
        double shape=relief+pedestal*(1-relief);
        if(shape<=0)return new Ridge(0,0,1,0,0,0);
        double base=range.superRange()?range.peak()*SUPER_BASE:range.peak();
        double height=base*shape;
        if(range.superRange()) {
            // A super range is an ordinary real range with a broad central uplift under its main
            // summit, so the extra height does not steepen every flank or widen the footprint.
            double sx=x-range.summitX(),sz=z-range.summitZ();
            double a=(sx*p.cos()+sz*p.sin())/p.upliftLong(),b=(-sx*p.sin()+sz*p.cos())/p.upliftShort();
            height+=(range.peak()-base)*Math.exp(-(a*a+b*b)/2)*(detailed?.25+.75*relief:.55+.45*relief);
        }
        return new Ridge(height,0,1-relief,0,height,relief>0&&rimShare<1?t.drainage(mirrorI,mirrorJ)*(1-rimShare):0);
    }
    /** Terrain 23: plinth share, province-edge fade, skirt reach (blocks), skirt blur (real metres). */
    private static final double NATURAL_PEDESTAL=.08,NATURAL_OUTSIDE=2500,NATURAL_SKIRT=2200,NATURAL_BLUR_METRES=2500;
    /** Reflects a grid coordinate back into 0..last, as a triangle wave (mirror across each edge). */
    private static double mirror(double i,double last) {
        double period=2*last,m=((i%period)+period)%period;
        return m>last?period-m:m;
    }
    private static final double PEDESTAL=.2,PEDESTAL_REACH=1.6,SUPER_BASE=.5,SUPER_SPREAD=.8,ROOM_POWER=.6;
    /** Terrain 18 edge budget: average grade allowed from the province edge, the head start at the edge, the room a super range needs. */
    private static final double EDGE_GRADE=1.15,EDGE_SOFT=250,SUPER_ROOM=1050;
    private static final int EDGE_DIRECTIONS=32;

    /** Distance from the summit to the Divide edge (influence below one half), in each of 32 directions. */
    private float[] edgesAround(double sx,double sz) {
        return edges.get((int)Math.floor(sx),(int)Math.floor(sz),key->{
            float[] out=new float[EDGE_DIRECTIONS];
            for(int k=0;k<EDGE_DIRECTIONS;k++) {
                double angle=k*2*Math.PI/EDGE_DIRECTIONS,c=Math.cos(angle),s=Math.sin(angle);
                double r=0;
                while(r<(wide?4200:3000)&&province.influenceAt((int)(sx+c*r),(int)(sz+s*r),TerrainStyle.NORTHERN_DIVIDE)>=.5)r+=40;
                out[k]=(float)r;
            }
            // A ray that slips through a gap must not leave a crease: neighbouring directions differ
            // by at most 120 blocks, then a light circular smoothing.
            for(int pass=0;pass<EDGE_DIRECTIONS;pass++)for(int k=0;k<EDGE_DIRECTIONS;k++)
                out[k]=Math.min(out[k],Math.min(out[(k+1)%EDGE_DIRECTIONS],out[(k+EDGE_DIRECTIONS-1)%EDGE_DIRECTIONS])+120);
            float[] smooth=new float[EDGE_DIRECTIONS];
            for(int k=0;k<EDGE_DIRECTIONS;k++)smooth[k]=(out[(k+EDGE_DIRECTIONS-1)%EDGE_DIRECTIONS]+2*out[k]+out[(k+1)%EDGE_DIRECTIONS])/4;
            return smooth;
        });
    }
    private double edgeQuartile(double sx,double sz) {
        float[] sorted=edgesAround(sx,sz).clone();java.util.Arrays.sort(sorted);
        return sorted[EDGE_DIRECTIONS/4];
    }
    /** How far a column lies inside the Divide edge, measured along the ray from its range's summit. */
    private double edgeDistance(Range range,int x,int z) {
        float[] e=edgesAround(range.summitX(),range.summitZ());
        double dx=x-range.summitX(),dz=z-range.summitZ();
        double t=(Math.atan2(dz,dx)/(2*Math.PI)+1)%1*EDGE_DIRECTIONS;
        int k0=(int)Math.floor(t)%EDGE_DIRECTIONS,k1=(k0+1)%EDGE_DIRECTIONS;double f=t-Math.floor(t);
        // Catmull-Rom around the circle: no crease along the sampled directions.
        double p0=e[(k0+EDGE_DIRECTIONS-1)%EDGE_DIRECTIONS],p1=e[k0],p2=e[k1],p3=e[(k1+1)%EDGE_DIRECTIONS];
        double edge=p1+.5*f*(p2-p0+f*(2*p0-5*p1+4*p2-p3+f*(3*(p1-p2)+p3-p0)));
        return edge-Math.hypot(dx,dz);
    }
    private static double softMin(double a,double b,double k) {
        double lo=Math.min(a,b);
        return lo-k*Math.log(Math.exp((lo-a)/k)+Math.exp((lo-b)/k));
    }

    // ---- Column evaluation ----------------------------------------------------------------

    // Giant crests get an extra-broad pedestal so their raised summits keep the same flank grade.
    private static double width(double crest) { return 150+.85*crest+.3*Math.max(0,crest-1100); }

    private Column build(int x,int z) {
        double foothill=100+broad.fbm(x/750.0,z/750.0,3,2,.43)*49;
        // Gentle warp bends the straight segments into curving crests.
        double wx=x+70*warp.fbm(x/420.0+3,z/420.0-7,3,2,.45),wz=z+70*warp.fbm(x/420.0-11,z/420.0+5,3,2,.45);
        double stretch=1+.12*joints.sample(wx/230.0,wz/230.0);
        double spacing=province.settings().cellSize();
        int gx=(int)Math.floor(x/spacing),gz=(int)Math.floor(z/spacing);
        double massif=0,across=1,along=0,crest=0,second=0;Range owner=null;double realDrainage=-1;
        for(var range:rangesAround(gx,gz)) {
            if(wx<range.minX()||wx>range.maxX()||wz<range.minZ()||wz>range.maxZ())continue;
            var ridge=range.topo()!=null?topoRidge(range,wx,wz):ridge(range,wx,wz,stretch);
            if(ridge.height()>massif) {
                second=Math.max(second,Math.max(massif,ridge.second()));
                massif=ridge.height();across=ridge.across();along=ridge.along();crest=ridge.crest();owner=range;realDrainage=ridge.drainage();
            } else second=Math.max(second,ridge.height());
        }
        // Smooth union of the two highest crests rounds valley junctions, faded out on the plains.
        double tau=18;
        if(massif>0)massif+=tau*Math.log1p(Math.exp((second-massif)/tau))*Math.clamp(massif/60,0,1);
        // Terrain 19: the real relief carries the peaks; a horn only sharpens one a little.
        if(owner!=null&&owner.horn()&&!detailed)massif+=horn(owner,x,z);
        if(detailed&&!natural&&owner!=null) {
            // Summits ease over instead of rising into needles: the top of the relief is
            // compressed, so peaks stay sharp-edged but broad-shouldered.
            double knee=owner.peak()*.5,room=owner.peak()*.3;
            if(massif>knee)massif=knee+room*Math.tanh((massif-knee)/room);
        }

        // Spur-and-gully: shallow chutes run down from every crest.
        double drainage=realDrainage;
        if(realDrainage<0) {
            double gullyPhase=along/110.0+joints.sample(x/160.0,z/160.0)*1.2;
            double gully=Math.pow(.5+.5*Math.sin(gullyPhase*Math.PI),3);
            drainage=gully*Math.sin(Math.PI*across)*Math.clamp(across*3,0,1);
            massif-=gully*crest*.06*Math.sin(Math.PI*across)*Math.clamp(across*3,0,1);
        }
        double alpine=Math.clamp((1-across)*massif/600,0,1);
        double broken=joints.fbm(x/73.0+6,z/73.0-8,3,2,.47)*(18*Math.clamp(massif/400,0,1)+30*alpine);
        double fins=(.5+.5*joints.sample(x/33.0-7,z/37.0+4))*joints.sample(x/94.0+5,z/94.0)*14*alpine;
        // Terrain 18: thin fins read as random blades; keep the broken rock but calm both.
        if(edgeBudget){broken*=.6;fins*=.3;}
        double dome=dome(x,z,massif);
        double lift=Math.max(0,massif+broken+fins)+dome;

        double room=province.influenceAt(x,z,TerrainStyle.NORTHERN_DIVIDE);
        double outsideLift=0;
        if(natural&&owner!=null) {
            // The province blend weights this column by its Divide share and the neighbours add
            // outsideLift for the rest, so the range keeps its full relief across the edge.
            double edge=edgeDistance(owner,x,z);
            outsideLift=lift*(edge>=0?1:1-smooth(-edge/(NATURAL_OUTSIDE*(abruptRange(owner)?.35:1))));
        }
        // Template ranges fade on their own envelope and pedestal, so they lean less on the province
        // blend, which would otherwise wall a tall range in along a narrow core.
        double blended=natural?lift:lift*Math.pow(Math.clamp(room,0,1),wide?WIDE_ROOM_POWER:topographic?ROOM_POWER:2);
        if(natural){}
        else if(wide&&owner!=null) {
            // Terrain 20: a true-scale range is wider than its province, so the land climbs to it
            // at a gentle average grade from the edge (where the apron leaves off). The whole relief
            // is scaled down, so ridges and valleys keep their shape on the way up.
            double allowed=Math.max(0,WIDE_EDGE_GRADE*(edgeDistance(owner,x,z)+WIDE_EDGE_SOFT));
            double r=allowed/Math.max(1,owner.peak()*.8);
            blended*=r<.8?r:.8+.2*Math.tanh((r-.8)/.2);
        }
        else if(detailed&&owner!=null) {
            // Lower the whole relief near the edge: ridges and valleys keep their shape.
            double allowed=Math.max(0,EDGE_GRADE*(edgeDistance(owner,x,z)+(wide?WIDE_EDGE_SOFT:EDGE_SOFT)));
            blended*=smooth(allowed/Math.max(1,owner.peak()*.6));
        }
        else if(edgeBudget&&owner!=null)blended=softMin(blended,Math.max(0,EDGE_GRADE*(edgeDistance(owner,x,z)+EDGE_SOFT)),60);
        double raw=foothill+blended;
        if(raw>CEILING-70)raw=CEILING-70+70*Math.tanh((raw-(CEILING-70))/70);
        double height=Math.clamp(raw,70,CEILING);
        double envelope=Math.clamp(lift/440,0,1);
        double primary=Math.clamp(1-across,0,1)*Math.clamp(massif/500,0,1);
        return new Column(new Sample(height,.57,envelope,drainage,broken+fins),
            new Shape(foothill,envelope,primary,primary*.52,drainage,drainage*.45,broken+fins,0),dome,outsideLift);
    }

    /**
     * The ranges of the 5x5 cells around a cell, in the same row-major order as a direct scan
     * and without empty cells, memoised per worker: neighbouring columns share a cell.
     */
    private Range[] rangesAround(int gx,int gz) {
        var memo=around.get();
        if(memo.gx!=gx||memo.gz!=gz) {
            List<Range> found=new ArrayList<>();
            int ring=natural?4:wide?3:2;
            for(int ix=gx-ring;ix<=gx+ring;ix++)for(int iz=gz-ring;iz<=gz+ring;iz++) {
                var range=rangeAt(ix,iz);
                if(range.present())found.add(range);
            }
            var ranges=found.toArray(new Range[0]);
            memo.ranges=ranges;memo.gx=gx;memo.gz=gz;
            return ranges;
        }
        return memo.ranges;
    }

    private Ridge ridge(Range range,double x,double z,double stretch) {
        double best=0,second=0,bestAcross=1,bestAlong=0,bestCrest=0;
        for(var s:range.segments()) {
            // Cheap reject before the exact distance: a segment cannot reach this column when the
            // column lies farther than 1.75 crest widths (the widest along it, divided by the
            // stretch) outside the segment's box. The extra block keeps rounding on the safe side.
            double reach=1.75*width(Math.max(s.crestA(),s.crestB()))/stretch+1;
            if(x<Math.min(s.ax(),s.bx())-reach||x>Math.max(s.ax(),s.bx())+reach
                ||z<Math.min(s.az(),s.bz())-reach||z>Math.max(s.az(),s.bz())+reach)continue;
            double dx=s.bx()-s.ax(),dz=s.bz()-s.az(),lengthSq=dx*dx+dz*dz;
            double t=lengthSq==0?0:Math.clamp(((x-s.ax())*dx+(z-s.az())*dz)/lengthSq,0,1);
            double crest=s.crestA()+(s.crestB()-s.crestA())*t;
            double w=width(crest);
            double distance=Math.hypot(x-(s.ax()+dx*t),z-(s.az()+dz*t))*stretch;
            if(distance>w*1.75)continue;
            double across=Math.min(1,distance/w);
            double skirt=.16*Math.pow(Math.max(0,1-distance/(1.75*w)),2);
            double height=crest*(.86*Math.pow(1-across,1.35)+skirt);
            if(height>best) {
                second=best;best=height;bestAcross=across;bestAlong=s.along0()+(s.along1()-s.along0())*t;bestCrest=crest;
            } else second=Math.max(second,height);
        }
        return new Ridge(best,second,bestAcross,bestAlong,bestCrest);
    }

    /** Faceted pyramid on the main summit: four faces, sharp arÃªtes on the diagonals. */
    private static double horn(Range range,int x,int z) {
        double dx=x-range.summitX(),dz=z-range.summitZ();
        double cos=Math.cos(range.hornAngle()),sin=Math.sin(range.hornAngle());
        double u=dx*cos+dz*sin,v=-dx*sin+dz*cos;
        double radius=.62*Math.max(Math.abs(u),Math.abs(v))+.38*Math.hypot(u,v);
        // Template ranges already carry real summits: their horn only sharpens the top into facets.
        double reach=(range.topo()!=null?.24:range.superRange()?.32:.45)*range.peak(),height=(range.topo()!=null?.12:range.superRange()?.16:.30)*range.peak();
        return height*Math.pow(Math.max(0,1-radius/reach),.95);
    }

    /**
     * Wind River-style exfoliation domes scattered through the foothill belt. A dome has a
     * level rim, steep shoulders and a rounded crown. They thin out above the belt so the
     * peaks rise straight from the dome country.
     */
    private double dome(int x,int z,double massif) {
        // Terrain 20: real foothills come from the template and apron; no round rock domes.
        if(wide)return 0;
        double zone=smooth((massif-35)/45)*(1-smooth((massif-200)/70));
        if(zone<=0)return 0;
        final double spacing=170;
        int gx=(int)Math.floor(x/spacing),gz=(int)Math.floor(z/spacing);
        double best=0;
        for(int ix=gx-1;ix<=gx+1;ix++)for(int iz=gz-1;iz<=gz+1;iz++) {
            long h=Hash64.mix(seed^ix*0x9e3779b97f4a7c15L^iz*0xc2b2ae3d27d4eb4fL^0x444f4d45L);
            if(unit(h)>.32)continue;
            double cx=(ix+.2+.6*unit(Hash64.mix(h+1)))*spacing,cz=(iz+.2+.6*unit(Hash64.mix(h+2)))*spacing;
            double radius=45+60*unit(Hash64.mix(h+3)),height=radius*(.55+.5*unit(Hash64.mix(h+4)));
            double elongation=.65+.35*unit(Hash64.mix(h+5)),angle=unit(Hash64.mix(h+6))*Math.PI;
            double dx=x-cx,dz=z-cz;
            double u=(dx*Math.cos(angle)+dz*Math.sin(angle))/radius,v=(-dx*Math.sin(angle)+dz*Math.cos(angle))/(radius*elongation);
            double r=Math.sqrt(u*u+v*v);
            if(r>=1)continue;
            best=Math.max(best,height*Math.pow(1-Math.pow(r,2.4),1.3));
        }
        return best*zone;
    }

    private static double smooth(double t) { t=Math.clamp(t,0,1);return t*t*(3-2*t); }
    private static double unit(long hash) { return (hash>>>11)*0x1.0p-53; }

    /** Deterministic stream of unit values for one range layout. */
    private static final class Stream {
        private long state;
        Stream(long state) { this.state=state; }
        double next() { state=Hash64.mix(state+0x9e3779b97f4a7c15L);return unit(state); }
    }
}
