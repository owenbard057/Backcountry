package com.owenbard.backcountry_wilds.hydrology.engine;

import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.core.SharedCache;
import com.owenbard.backcountry_wilds.core.WorldgenRevisions;
import com.owenbard.backcountry_wilds.core.noise.Hash64;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
import com.owenbard.backcountry_wilds.terrain.engine.TerrainEngine;
import java.util.*;
import java.util.function.IntBinaryOperator;

/** Cached perennial courses feeding the existing watershed's water-column pipeline.
 * Sources are sparse; entire accepted courses persist to a lake or a real drainage
 * sink. A minimax search can cross small sills, never a mountain ridge. */
public final class ConnectedDrainage {
    public record Point(double x,double z,int level,double width,boolean rocky) {
        public Point(double x,double z,int level,double width){this(x,z,level,width,false);}
    }
    public record Course(List<Point> points,double length,boolean lakeOutlet,int sourceLakeLevel) {
        public Course(List<Point> points,double length,boolean lakeOutlet){this(points,length,lakeOutlet,-1);}
        public boolean lakeFed(){return sourceLakeLevel>=0;}
    }
    private record Node(int gx,int gz,int x,int z,double height) {}
    private record Visit(int gx,int gz,double saddle,long previous) {}
    private record Segment(Point a,Point b,boolean waterfall,boolean head) {
        Segment(Point a,Point b,boolean waterfall){this(a,b,waterfall,false);}
    }
    /** A candidate's trace result, or LAKE for a source already under water (never traced). */
    private record Traced(Course course) {static final Traced LAKE=new Traced(null);}
    private static final int CELL=2048,ENVELOPE=1800;
    /** Terrain 23 reach: the most that still keeps every course of a 128-block tile within the 3x3 cells around it (2944 less padding). */
    private static final int LONG_ENVELOPE=2880;
    private final int GRID;
    /** Terrain 23: courses may run this far from their cell centre, and the tracing limits that go with it. */
    private final int envelope,maxSteps,ring;
    private final boolean longRivers;
    private final TerrainEngine terrain;
    private final IntBinaryOperator lakePlane;
    private final java.util.function.BiFunction<Integer,Integer,Double> moisture;
    private final boolean islandStreams;
    private final RockyStreamMorphology rockyStreams;
    private final boolean richDrainage,lushCascade;
    private final SharedCache<Node> nodes=new SharedCache<>(32768);
    private final SharedCache<List<Node>> downstream=new SharedCache<>(16384);
    // Courses may use the watershed's lake tiles; lake tile builds never request courses.
    private final SharedCache<List<Course>> courses=new SharedCache<>(512);
    private final BoundedCache<List<Segment>> segments=new BoundedCache<>(2048);
    private final BoundedCache<WaterColumn> columns=new BoundedCache<>(4096);
    private final ThreadLocal<Boolean> highTrace=ThreadLocal.withInitial(()->false);
    private final ThreadLocal<Map<String,Integer>> failures=ThreadLocal.withInitial(HashMap::new);
    public String diagnostics(){return failures.get().toString();}
    private Course reject(String reason){failures.get().merge((highTrace.get()?"high-":"")+reason,1,Integer::sum);return null;}
    public ConnectedDrainage(TerrainEngine terrain,IntBinaryOperator lakePlane){this(terrain,lakePlane,(x,z)->{var sum=new com.owenbard.backcountry_wilds.core.StreamSum();for(var p:terrain.provinceEngine().weightedInfluencesAt(x,z))sum.add(p.weight()*p.province().climate().moisture());return sum.sum();});}
    public ConnectedDrainage(TerrainEngine terrain,IntBinaryOperator lakePlane,java.util.function.BiFunction<Integer,Integer,Double> moisture){this(terrain,lakePlane,moisture,false);}
    public ConnectedDrainage(TerrainEngine terrain,IntBinaryOperator lakePlane,java.util.function.BiFunction<Integer,Integer,Double> moisture,boolean islandStreams){this(terrain,lakePlane,moisture,islandStreams,false);}
    public ConnectedDrainage(TerrainEngine terrain,IntBinaryOperator lakePlane,java.util.function.BiFunction<Integer,Integer,Double> moisture,boolean islandStreams,boolean rockyStreams){this(terrain,lakePlane,moisture,islandStreams,rockyStreams,false);}
    public ConnectedDrainage(TerrainEngine terrain,IntBinaryOperator lakePlane,java.util.function.BiFunction<Integer,Integer,Double> moisture,boolean islandStreams,boolean rockyStreams,boolean richDrainage){this(terrain,lakePlane,moisture,islandStreams,rockyStreams,richDrainage,false);}
    public ConnectedDrainage(TerrainEngine terrain,IntBinaryOperator lakePlane,java.util.function.BiFunction<Integer,Integer,Double> moisture,boolean islandStreams,boolean rockyStreams,boolean richDrainage,boolean lushCascade){this.lushCascade=lushCascade;this.richDrainage=richDrainage;this.rockyStreams=rockyStreams?new RockyStreamMorphology(terrain):null;this.terrain=terrain;this.lakePlane=lakePlane;this.moisture=moisture;this.islandStreams=islandStreams;GRID=terrain.terrainRevision()>=1?64:128;
        longRivers=terrain.terrainRevision()>=WorldgenRevisions.LONG_RIVERS;envelope=longRivers?LONG_ENVELOPE:ENVELOPE;maxSteps=longRivers?320:128;ring=1;}
    public double perennialPotentialAt(int x,int z) {
        var fields=terrain.detailFieldsAt(x,z);
        return fields.accumulation()*fields.profile().runoff()*Math.clamp(moisture.apply(x,z)*1.4,0,1);
    }
    private static long key(int x,int z){return ((long)x<<32)^(z&0xffffffffL);}
    private Node node(int gx,int gz) {
        return nodes.get(gx,gz,k->{
            if(terrain.terrainRevision()>=1) {
                var shared=terrain.topography().nodeAt(gx,gz);
                if(terrain.terrainRevision()<5)return new Node(gx,gz,shared.x(),shared.z(),terrain.drainageHeightAt(shared.x(),shared.z()));
                // Water is placed after erosion: route its channels through actual local hollows.
                // Keep one H1 ranking for the entire new network, never switch graphs at a sink.
                int bx=shared.x(),bz=shared.z();double low=terrain.drainageHeightAt(bx,bz);
                for(int dx=-16;dx<=16;dx+=16)for(int dz=-16;dz<=16;dz+=16){double h=terrain.drainageHeightAt(shared.x()+dx,shared.z()+dz);if(h<low){low=h;bx=shared.x()+dx;bz=shared.z()+dz;}}
                return new Node(gx,gz,bx,bz,low);
            }
            long hash=Hash64.mix(terrain.seed()^key(gx,gz)^0x52495645524e4f44L);
            int x=gx*GRID+(int)(hash&31)-15,z=gz*GRID+(int)((hash>>>8)&31)-15;
            double lowest=Double.POSITIVE_INFINITY;int bx=x,bz=z;
            // Routing samples low ground within the cell, rather than balancing
            // a stream on the slope nearest an arbitrary grid centre.
            for(int dx=-32;dx<=32;dx+=32)for(int dz=-32;dz<=32;dz+=32) {
                double h=terrain.drainageHeightAt(x+dx,z+dz);
                if(h<lowest){lowest=h;bx=x+dx;bz=z+dz;}
            }
            return new Node(gx,gz,bx,bz,lowest);
        });
    }
    private List<Node> next(Node start) {
        return downstream.get(start.gx,start.gz,k->{
            if(terrain.terrainRevision()>=1&&terrain.terrainRevision()<5) {
                var link=terrain.topography().linkAt(start.gx,start.gz);
                // Switching to an H1 route at a shared H0 sink can return to an already
                // visited H0 node. New courses keep one graph and terminate at measured water.
                return link.sink()?List.of():List.of(node(link.end().gx(),link.end().gz()));
            }
            Node best=null;double fall=0;
            for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++) {
                if(dx==0&&dz==0)continue;var n=node(start.gx+dx,start.gz+dz);
                double drop=(start.height-n.height)/Math.hypot(dx,dz);
                if(drop>fall){fall=drop;best=n;}
            }
            if(best!=null)return List.of(best);
            // Cross a bounded local depression by its lowest spill route.
            // The destination is strictly lower, so the macro graph cannot cycle.
            var queue=new PriorityQueue<Visit>(Comparator.comparingDouble(Visit::saddle)
                .thenComparingInt(Visit::gx).thenComparingInt(Visit::gz));
            var visited=new HashMap<Long,Visit>();
            queue.add(new Visit(start.gx,start.gz,start.height,Long.MIN_VALUE));
            while(!queue.isEmpty()) {
                var v=queue.remove();long id=key(v.gx,v.gz);if(visited.containsKey(id))continue;visited.put(id,v);
                var n=node(v.gx,v.gz);
                if(n.height<start.height-.05) {
                    var route=new ArrayList<Node>();long current=id;
                    while(current!=key(start.gx,start.gz)) {
                        var p=visited.get(current);route.add(node(p.gx,p.gz));current=p.previous;
                    }
                    Collections.reverse(route);return List.copyOf(route);
                }
                for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++) {
                    if(dx==0&&dz==0)continue;int nx=v.gx+dx,nz=v.gz+dz;
                    if(Math.max(Math.abs(nx-start.gx),Math.abs(nz-start.gz))>(longRivers?8:4)||visited.containsKey(key(nx,nz)))continue;
                    var neighbor=node(nx,nz);double saddle=Math.max(v.saddle,neighbor.height);
                    if(saddle<=start.height+(longRivers?18:12))queue.add(new Visit(nx,nz,saddle,id));
                }
            }
            return List.of();
        });
    }
    public List<Course> coursesAt(int cx,int cz) {
        return courses.getOrBuildOnce(cx,cz,k->{
            int mx=cx*CELL+CELL/2,mz=cz*CELL+CELL/2;
            if(terrain.nativeInfluenceAt(mx,mz,TerrainStyle.SANDSTONE_PLATEAUS)>.75)return List.of();
            long salt=Hash64.mix(terrain.seed()^key(cx,cz)^0x4845414457415445L);
            if((salt&7)==0)return List.of();
            boolean rainforest=terrain.provinceEngine().influenceAt(mx,mz,TerrainStyle.ANCIENT_RAINFOREST)>.65;
            boolean high=(salt&63)==1;
            if(terrain.terrainRevision()>=5){double glacial=0;for(var w:terrain.provinceEngine().weightedInfluencesAt(mx,mz))glacial+=w.weight()*w.province().terrain().detailProfile().glacialInfluence();high|=glacial>.4;}
            var candidates=new ArrayList<Node>();
            for(int x=mx-768;x<=mx+768;x+=256)for(int z=mz-768;z<=mz+768;z+=256) {
                var n=node(Math.floorDiv(x,GRID),Math.floorDiv(z,GRID));
                if(n.height<85||n.height>(high?(longRivers?760:380):longRivers?320:270))continue;
                if(terrain.terrainRevision()>=5&&high&&n.height>=235){
                    var f=terrain.detailFieldsAt(n.x,n.z);
                    if(f.accumulation()<4||f.slope()>.85)continue;
                }else if(terrain.sampleAt(n.x,n.z).valleyFactor()<(rainforest?.18:.45))continue;
                if(terrain.terrainRevision()>=1&&perennialPotentialAt(n.x,n.z)<terrain.detailFieldsAt(n.x,n.z).profile().channelThreshold()*(terrain.terrainRevision()>=5&&high?.08:.2))continue;
                if(terrain.terrainRevision()==0&&knownLake(n.x,n.z)>=0)continue;candidates.add(n);
            }
            candidates.sort(Comparator.comparingDouble((Node n)->n.height).reversed()
                .thenComparingInt(Node::gx).thenComparingInt(Node::gz));
            Course best=null;var accepted=new ArrayList<Course>();
            int attempts=0,limit=richDrainage?12:8;
            // Each candidate's lake check and trace are pure, so helpers run the ones this loop may
            // still reach while it reads them strictly in order; the loop decides exactly as before.
            var traces=new ArrayList<com.owenbard.backcountry_wilds.core.RegionalWork.Task<Traced>>();
            for(int index=0;index<candidates.size();index++) {
                var candidate=candidates.get(index);
                if(attempts>=limit)break;
                while(traces.size()<candidates.size()&&traces.size()<index+limit-attempts) {
                    var ahead=candidates.get(traces.size());
                    traces.add(com.owenbard.backcountry_wilds.core.RegionalWork.fork(()->
                        terrain.terrainRevision()>=1&&knownLake(ahead.x,ahead.z)>=0?Traced.LAKE:new Traced(trace(ahead,mx,mz))));
                }
                var traced=traces.get(index).join();
                // Only dry sources count toward the same eight eligible attempts. Basin
                // construction for lower-ranked unused candidates cannot affect the result.
                if(traced==Traced.LAKE)continue;
                attempts++;failures.get().merge(candidate.height>=270?"high-attempt":"low-attempt",1,Integer::sum);var course=traced.course();
                if(course!=null&&(best==null||course.length>best.length))best=course;
                if(richDrainage&&course!=null) {
                    var head=course.points().getFirst();boolean crowded=false;
                    for(var prior:accepted){var other=prior.points().getFirst();if(Math.hypot(head.x()-other.x(),head.z()-other.z())<220){crowded=true;if(terrain.terrainRevision()>=5&&course.length()>prior.length())accepted.set(accepted.indexOf(prior),course);break;}}
                    if(!crowded)accepted.add(course);
                    if(terrain.terrainRevision()<5&&accepted.size()>=3)break;
                }else if(!richDrainage&&best!=null&&best.length>2600)break;
            }
            if(terrain.terrainRevision()>=5&&richDrainage){accepted.sort(Comparator.comparingDouble(Course::length).reversed());int maximum=rainforest?5:3;if(accepted.size()>maximum)accepted.subList(maximum,accepted.size()).clear();}
            // Lake outlets augment ordinary rainfall/snowmelt courses, never replace them.
            if(lushCascade&&terrain.provinceEngine().influenceAt(mx,mz,TerrainStyle.CASCADE_MOUNTAINS)>.75){
                int added=0;
                for(int bx=cx*2;bx<cx*2+2;bx++)for(int bz=cz*2;bz<cz*2+2;bz++){
                    var basin=terrain.alpineBasins().descriptorAt(bx,bz);
                    if(basin.isEmpty()||added>=2)continue;var b=basin.get();
                    if(b.level()<220||terrain.provinceEngine().influenceAt(b.x(),b.z(),TerrainStyle.CASCADE_MOUNTAINS)<.985)continue;
                    var source=new Node(Math.floorDiv(b.x(),GRID),Math.floorDiv(b.z(),GRID),b.x(),b.z(),b.level()+2);
                    var outlet=trace(source,mx,mz,b.level());
                    if(outlet!=null){accepted.add(outlet);added++;}
                }
            }
            return richDrainage?List.copyOf(accepted):best==null?List.of():List.of(best);
        });
    }
    private Course trace(Node source,int mx,int mz) {return trace(source,mx,mz,-1);}
    private Course trace(Node source,int mx,int mz,int sourceLakeLevel) {
        boolean lakeSource=sourceLakeLevel>=0;
        double glacialSource=0;
        if(terrain.terrainRevision()>=5&&source.height>=270)
            for(var w:terrain.provinceEngine().weightedInfluencesAt(source.x,source.z))glacialSource+=w.weight()*w.province().terrain().detailProfile().glacialInfluence();
        boolean snowmelt=lakeSource||glacialSource>=.45;highTrace.set(snowmelt);
        boolean island=islandStreams&&terrain.tropicalInfluenceAt(source.x,source.z)>=.999;
        boolean rockyCourse=rockyStreams!=null&&!island&&!lakeSource&&(Hash64.mix(terrain.seed()^key(source.x,source.z)^0x524f434bL)&1)==0;
        var path=new ArrayList<Node>();var seen=new HashSet<Long>();path.add(source);seen.add(key(source.gx,source.gz));
        boolean ended=false,lake=false;double length=0;Node current=source;
        route:for(int step=0;step<maxSteps;step++) {
            int currentPlane=knownLake(current.x,current.z);boolean inLake=currentPlane>=0&&terrain.elevationAt(current.x,current.z)<currentPlane;
            List<Node> continuation;
            if(inLake){
                continuation=lakeSource&&path.size()==1?spillContinuation(current,currentPlane,seen,8):terrain.terrainRevision()>=5&&!nativeReservoir(current.x,current.z)?spillContinuation(current,currentPlane,seen):List.of();
                if(continuation.isEmpty()){failures.get().merge(nativeReservoir(current.x,current.z)?"end-native":"end-nospill",1,Integer::sum);ended=true;lake=true;break;}
            }else continuation=next(current);if(continuation.isEmpty()){
                if(terrain.terrainRevision()>=1) {
                    int terminal=lakePlane.applyAsInt(current.x,current.z);
                    if(terminal<0||terrain.elevationAt(current.x,current.z)>=terminal)return reject(source.height>=270?"high-unmeasured-terminal":"unmeasured-terminal");
                    lake=true;
                }
                ended=true;break;
            }
            for(var n:continuation) {
                if(Math.abs(n.x-mx)>envelope||Math.abs(n.z-mz)>envelope)return reject("envelope");
                if(terrain.terrainRevision()>=1&&!inLake) {
                    // A contained tarn can lie between 64-block graph nodes. Clip at the
                    // first verified wet entry rather than jumping across its entire basin.
                    double span=Math.hypot(n.x-current.x,n.z-current.z);int samples=Math.max(1,(int)Math.ceil(span/8));
                    for(int i=1;i<=samples;i++) {
                        int tx=(int)Math.round(current.x+(n.x-current.x)*i/(double)samples),tz=(int)Math.round(current.z+(n.z-current.z)*i/(double)samples);
                        int plane=knownLake(tx,tz);
                        if(plane>=0&&terrain.elevationAt(tx,tz)<plane) {
                            length+=Math.hypot(tx-current.x,tz-current.z);
                            var entry=new Node(n.gx,n.gz,tx,tz,terrain.drainageHeightAt(tx,tz));path.add(entry);
                            if(terrain.terrainRevision()>=5&&!nativeReservoir(tx,tz)&&seen.add(key(n.gx,n.gz))){current=entry;continue route;}
                            failures.get().merge("end-wet-entry",1,Integer::sum);ended=true;lake=true;break route;
                        }
                    }
                }
                if(!seen.add(key(n.gx,n.gz)))return reject("loop");
                length+=Math.hypot(n.x-current.x,n.z-current.z);path.add(n);current=n;
            }
        }
        // Complete shorter basin feeders are creeks; long courses still grow into rivers.
        if(!ended||length<(snowmelt?(longRivers?256:128):island?200:longRivers?512:terrain.terrainRevision()>=1?384:1200))return reject(!ended?"step-cap":"short");
        if(longRivers) {
            // Meandering can push a reach into a bank it cannot cut; such a course keeps its plain line.
            var shaped=points(smoothed(path),mx,mz,lakeSource,sourceLakeLevel,island,rockyCourse,snowmelt,length,lake,true);
            return shaped!=null?shaped:points(smoothed(path),mx,mz,lakeSource,sourceLakeLevel,island,rockyCourse,snowmelt,length,lake,false);
        }
        return points(path,mx,mz,lakeSource,sourceLakeLevel,island,rockyCourse,snowmelt,length,lake,false);
    }
    private Course points(List<Node> path,int mx,int mz,boolean lakeSource,int sourceLakeLevel,boolean island,boolean rockyCourse,boolean snowmelt,double length,boolean lake,boolean meander) {
        double[] offsets=meander?meanders(path,island):null;int sample=0;
        var points=new ArrayList<Point>();var allowed=new ArrayList<Double>();var reservoirs=new ArrayList<Integer>();
        double distance=0;int previous=lakeSource?sourceLakeLevel:999;
        for(int i=1;i<path.size();i++) {
            var a=path.get(i-1);var b=path.get(i);double span=Math.hypot(b.x-a.x,b.z-a.z);
            int count=Math.max(1,(int)Math.ceil(span/8));
            var before=path.get(Math.max(0,i-2));var after=path.get(Math.min(path.size()-1,i+1));
            for(int j=0;j<count;j++) {
                double t=j/(double)count;
                double x=curve(before.x,a.x,b.x,after.x,t),z=curve(before.z,a.z,b.z,after.z,t);
                double vx=curve(before.x,a.x,b.x,after.x,Math.min(1,t+.01))-x,
                    vz=curve(before.z,a.z,b.z,after.z,Math.min(1,t+.01))-z,norm=Math.max(.001,Math.hypot(vx,vz));
                if(offsets!=null){double o=offsets[sample];x-=vz/norm*o;z+=vx/norm*o;}
                sample++;
                if(Math.abs(x-mx)>envelope||Math.abs(z-mz)>envelope)return reject("curve-envelope");
                double width=3+7.5*Math.min(1,(distance+span*t)/(island?800:2400));
                if(terrain.terrainRevision()>=1) {
                    var fields=terrain.detailFieldsAt((int)Math.round(x),(int)Math.round(z));
                    // Travel length retains a coherent growing channel; catchment/runoff modulates it.
                    width*=.45+.55*Math.min(1,perennialPotentialAt((int)Math.round(x),(int)Math.round(z))/fields.profile().channelThreshold());
                }
                if(lakeSource)width=Math.min(3,Math.max(1.5,width*.55));
                // Narrow real tributaries can cross the headland lip without a wide river
                // sampling the low ocean-side bank and rejecting the entire drainage path.
                if(terrain.rainforest()!=null&&terrain.provinceEngine().influenceAt((int)Math.round(x),(int)Math.round(z),TerrainStyle.ANCIENT_RAINFOREST)>.7
                    &&terrain.rainforest().coastAt((int)Math.round(x),(int)Math.round(z)).distance()<240
                    &&terrain.rainforest().coastAt((int)Math.round(x),(int)Math.round(z)).beach()<.55)width=Math.min(width,2.2);
                boolean rocky=false;
                if(rockyCourse) {
                    int rx=(int)Math.round(x),rz=(int)Math.round(z);
                    rocky=lakePlane.applyAsInt(rx,rz)<0&&rockyStreams.suitableAt(rx,rz,moisture.apply(rx,rz),Math.max(0,(a.height-b.height)/Math.max(1,span)),terrain.detailFieldsAt(rx,rz).accumulation());
                    if(rocky)width=rockyStreams.halfWidthAt(rx,rz,width);
                }
                if(terrain.rainforest()!=null&&terrain.provinceEngine().influenceAt((int)Math.round(x),(int)Math.round(z),TerrainStyle.ANCIENT_RAINFOREST)>.7
                    &&terrain.rainforest().coastAt((int)Math.round(x),(int)Math.round(z)).distance()<300){
                    var shore=terrain.rainforest().coastAt((int)Math.round(x),(int)Math.round(z));
                    if(shore.beach()>.55&&terrain.elevationAt((int)Math.round(x),(int)Math.round(z))<72){
                        // The existing downhill course fans across protected tidal sand,
                        // while tributaries over exposed cliff lips remain narrow.
                        width=Math.min(8,width*(1+shore.beach()*.65));rocky=false;
                    }else if(shore.distance()<150){width=Math.min(width,2.2);rocky=false;}
                }
                double bank=Double.POSITIVE_INFINITY,highest=-999;
                for(double offset:new double[]{-width-2,-width,0,width,width+2}) {
                    int bx=(int)Math.round(x-vz/norm*offset),bz=(int)Math.round(z+vx/norm*offset);
                    int reservoir=lakePlane.applyAsInt(bx,bz);
                    double h=reservoir>=0?Math.max(terrain.elevationAt(bx,bz),reservoir+2):terrain.elevationAt(bx,bz);
                    bank=Math.min(bank,h);highest=Math.max(highest,h);
                }
                int px=(int)Math.round(x),pz=(int)Math.round(z),reservoir=lakePlane.applyAsInt(px,pz);
                if(reservoir>=0)bank=Math.max(bank,reservoir+2);
                int level=(int)Math.floor(bank-2);level=Math.min(previous,level);previous=level;
                if(highest-level>(lakeSource?18:26)&&reservoir<0)return reject(meander?"m-deep-cut":"deep-cut");
                points.add(new Point(x,z,level,width,rocky));allowed.add(bank);reservoirs.add(reservoir);
            }
            distance+=span;
        }
        var end=path.getLast();int reservoir=lakePlane.applyAsInt(end.x,end.z);
        int level=reservoir>=0?reservoir:Math.min(previous,(int)Math.floor(end.height)-2);
        points.add(new Point(end.x,end.z,level,points.getLast().width));allowed.add(end.height);reservoirs.add(reservoir);
        // Measured lake backwater is propagated upstream instead of introducing
        // an upward water step where the channel meets the reservoir.
        for(int i=points.size()-1;i>=0;i--) {
            var p=points.get(i);int target=Math.max(p.level,reservoirs.get(i));
            if(i<points.size()-1)target=Math.max(target,points.get(i+1).level);
            if(reservoirs.get(i)<0&&target>allowed.get(i))return reject(meander?"m-lake-bank":"lake-bank");
            points.set(i,new Point(p.x,p.z,target,p.width,p.rocky));
        }
        if(snowmelt)failures.get().merge("accepted-high",1,Integer::sum);
        if(lakeSource&&points.getFirst().level()!=sourceLakeLevel)return reject("outlet-backwater-"+sourceLakeLevel+"-"+points.getFirst().level());
        return new Course(List.copyOf(points),length,lake,sourceLakeLevel);
    }
    /**
     * Terrain 23: the 64-block routing grid leaves a course zig-zagging between diagonal and straight
     * steps. Two light smoothing passes pull each interior node toward its neighbours, kept only
     * where the new spot is no higher than the node it replaces (the course stays on the valley floor).
     */
    private List<Node> smoothed(List<Node> path) {
        if(path.size()<4)return path;
        var nodes=new ArrayList<>(path);
        for(int pass=0;pass<2;pass++) {
            var next=new ArrayList<>(nodes);
            for(int i=1;i<nodes.size()-1;i++) {
                var a=nodes.get(i-1);var n=nodes.get(i);var b=nodes.get(i+1);
                int x=(int)Math.round(n.x*.5+(a.x+b.x)*.25),z=(int)Math.round(n.z*.5+(a.z+b.z)*.25);
                if(knownLake(x,z)>=0||knownLake(n.x,n.z)>=0)continue;
                double h=terrain.drainageHeightAt(x,z);
                if(h<=n.height+1)next.set(i,new Node(n.gx,n.gz,x,z,Math.min(n.height,h)));
            }
            nodes=next;
        }
        return nodes;
    }
    /**
     * Terrain 23: sideways offsets (one per 8-block sample, in the order {@link #points} walks them)
     * that make a course meander where its valley floor is nearly flat. Loops grow with the channel,
     * never climb a bank, and fade in and out at both ends so a course still meets its lake or source.
     */
    private double[] meanders(List<Node> path,boolean island) {
        var xs=new ArrayList<double[]>();double total=0;
        for(int i=1;i<path.size();i++)total+=Math.hypot(path.get(i).x-path.get(i-1).x,path.get(i).z-path.get(i-1).z);
        double distance=0;
        for(int i=1;i<path.size();i++) {
            var a=path.get(i-1);var b=path.get(i);double span=Math.hypot(b.x-a.x,b.z-a.z);
            int count=Math.max(1,(int)Math.ceil(span/8));
            var before=path.get(Math.max(0,i-2));var after=path.get(Math.min(path.size()-1,i+1));
            double grade=Math.max(0,a.height-b.height)/Math.max(1,span);
            for(int j=0;j<count;j++) {
                double t=j/(double)count;
                double x=curve(before.x,a.x,b.x,after.x,t),z=curve(before.z,a.z,b.z,after.z,t);
                double vx=curve(before.x,a.x,b.x,after.x,Math.min(1,t+.01))-x,vz=curve(before.z,a.z,b.z,after.z,Math.min(1,t+.01))-z,norm=Math.max(.001,Math.hypot(vx,vz));
                xs.add(new double[]{x,z,-vz/norm,vx/norm,distance+span*t,grade});
            }
            distance+=span;
        }
        int n=xs.size();double[] amp=new double[n],offsets=new double[n];
        for(int k=0;k<n;k++) {
            var s=xs.get(k);double along=s[4];
            double width=3+7.5*Math.min(1,along/(island?800:2400));
            double flat=1-smooth(Math.clamp((s[5]-.012)/.035,0,1));
            double ends=smooth(Math.clamp(along/240,0,1))*smooth(Math.clamp((total-along)/240,0,1));
            double a=flat*ends*Math.min(5*width,40);
            if(a<1){amp[k]=0;continue;}
            int px=(int)Math.round(s[0]),pz=(int)Math.round(s[1]);
            double floor=terrain.drainageHeightAt(px,pz);
            for(int tries=0;tries<3&&a>=1;tries++) {
                boolean fits=true;
                for(int side=-1;side<=1;side+=2) {
                    int qx=(int)Math.round(s[0]+s[2]*a*side),qz=(int)Math.round(s[1]+s[3]*a*side);
                    if(terrain.drainageHeightAt(qx,qz)>floor+3||knownLake(qx,qz)>=0){fits=false;break;}
                }
                if(fits)break;a*=tries==1?0:.5;
            }
            amp[k]=a;
        }
        // Spread the allowed swing so loops grow and shrink smoothly instead of snapping between samples.
        double[] smooth=new double[n];
        for(int k=0;k<n;k++){double sum=0,low=Double.MAX_VALUE;int c=0;for(int d=-8;d<=8;d++){int q=Math.clamp(k+d,0,n-1);sum+=amp[q];c++;if(Math.abs(d)<=3)low=Math.min(low,amp[q]);}smooth[k]=Math.min(sum/c,low*1.5+2);}
        long salt=Hash64.mix(terrain.seed()^key(path.getFirst().x,path.getFirst().z)^0x4d45414e444552L);
        double travelled=0,last=0;
        for(int k=0;k<n;k++) {
            double along=xs.get(k)[4],width=3+7.5*Math.min(1,along/(island?800:2400));
            // Bends about 26 channel widths apart (width is the half-width), traced by smooth random
            // noise rather than a sine, so loops differ in size and spacing like a real floodplain.
            travelled+=(along-last)/Math.max(40,26*width);last=along;
            offsets[k]=smooth[k]*Math.clamp(.8*wave(salt,travelled)+.35*wave(salt^0x5bd1e995L,travelled*2.3+7),-1,1);
        }
        return offsets;
    }
    private static double smooth(double t){return t*t*(3-2*t);}
    /** Smooth 1D value noise in -1..1, one random value per unit. */
    private static double wave(long salt,double t) {
        long i=(long)Math.floor(t);double f=t-i,u=f*f*f*(f*(f*6-15)+10);
        double a=(Hash64.mix(salt^i*0x9E3779B97F4A7C15L)>>>11)/(double)(1L<<53)*2-1,b=(Hash64.mix(salt^(i+1)*0x9E3779B97F4A7C15L)>>>11)/(double)(1L<<53)*2-1;
        return a+(b-a)*u;
    }
    private boolean nativeReservoir(int x,int z){
        if(terrain.oceanPlaneAt(x,z)>=0||terrain.alpineLakePlaneAt(x,z)>=0||terrain.northernLakeLevelAt(x,z)>=0)return true;
        return terrain.nativeInfluenceAt(x,z,TerrainStyle.NORTHERN_DIVIDE)>=.999&&terrain.divide().sampleAt(x,z).lakeLevel()>=0;
    }
    /** Only breach the low measured spill of a local analyzed pool, never an alpine rim. */
    private List<Node> spillContinuation(Node start,int level,Set<Long> used){return spillContinuation(start,level,used,longRivers?SPILL_SILL:3);}
    /** Terrain 23: a pond on a long course overflows through a sill up to this many blocks above its level, as a short cut
     * outlet. Pond levels are capped at the lake depth limit (often eight blocks), so most ponds sit about nine blocks under
     * their sill and every river that met one used to end there. */
    private static final int SPILL_SILL=18;
    private static final boolean DEBUG=Boolean.getBoolean("wilds.riverDebug");
    /** A high lake may release through its lowest modest sill, with a small bounded creek cut. */
    private List<Node> spillContinuation(Node start,int level,Set<Long> used,int maxSill){
        var queue=new PriorityQueue<Visit>(Comparator.comparingDouble(Visit::saddle).thenComparingInt(Visit::gx).thenComparingInt(Visit::gz));
        var visited=new HashMap<Long,Visit>();queue.add(new Visit(start.gx,start.gz,level,Long.MIN_VALUE));double[] lowestBlocked={1e9};
        while(!queue.isEmpty()){
            var v=queue.remove();long id=key(v.gx,v.gz);if(visited.containsKey(id))continue;visited.put(id,v);var n=node(v.gx,v.gz);
            if(id!=key(start.gx,start.gz)&&n.height<level-3){
                var route=new ArrayList<Node>();for(long k=id;k!=key(start.gx,start.gz);){var p=visited.get(k);route.add(node(p.gx,p.gz));k=p.previous;}
                Collections.reverse(route);return List.copyOf(route);
            }
            for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++){
                if(dx==0&&dz==0)continue;int nx=v.gx+dx,nz=v.gz+dz;long k=key(nx,nz);
                if(Math.max(Math.abs(nx-start.gx),Math.abs(nz-start.gz))>(longRivers?12:4)||used.contains(k)||visited.containsKey(k))continue;
                double saddle=Math.max(v.saddle,node(nx,nz).height);if(saddle<=level+maxSill)queue.add(new Visit(nx,nz,saddle,id));else if(DEBUG)lowestBlocked[0]=Math.min(lowestBlocked[0],saddle);
            }
        }
        if(DEBUG)System.err.println("NOSPILL at "+start.x+","+start.z+" level="+level+" startH="+start.height+" visited="+visited.size()+" lowestBlocked="+lowestBlocked[0]+" used="+used.size());
        return List.of();
    }
    private int knownLake(int x,int z) {
        if(terrain.terrainRevision()>=1)return lakePlane.applyAsInt(x,z);
        int north=terrain.northernLakeLevelAt(x,z);if(north>=0)return north;
        if(terrain.nativeInfluenceAt(x,z,TerrainStyle.NORTHERN_DIVIDE)>=.999) {
            var d=terrain.divide().sampleAt(x,z);return d.lakeLevel();
        }
        return -1;
    }
    private static double curve(double a,double b,double c,double d,double t) {
        return .5*(2*b+(-a+c)*t+(2*a-5*b+4*c-d)*t*t+(-a+3*b-3*c+d)*t*t*t);
    }
    private List<Segment> nearby(int tx,int tz) {
        return segments.get(tx,tz,k->{
            var result=new ArrayList<Segment>();int x=tx*128,z=tz*128,cx=Math.floorDiv(x,CELL),cz=Math.floorDiv(z,CELL);
            // Cells are independent (each traces its own courses), so helpers build the missing
            // ones side by side while this thread starts on the first; reads below are unchanged.
            boolean first=true;
            for(int dx=-ring;dx<=ring;dx++)for(int dz=-ring;dz<=ring;dz++) {
                int centerX=(cx+dx)*CELL+CELL/2,centerZ=(cz+dz)*CELL+CELL/2,padding=(rockyStreams==null?16:32)+(terrain.terrainRevision()>=WorldgenRevisions.STREAM_SOURCES?24:0);
                if(terrain.terrainRevision()>=1&&(centerX+envelope+padding<x||centerX-envelope-padding>x+128
                    ||centerZ+envelope+padding<z||centerZ-envelope-padding>z+128))continue;
                int gx=cx+dx,gz=cz+dz;
                if(courses.peek(gx,gz)!=null)continue;
                if(first){first=false;continue;}
                com.owenbard.backcountry_wilds.core.RegionalWork.prefetch(()->coursesAt(gx,gz));
            }
            for(int dx=-ring;dx<=ring;dx++)for(int dz=-ring;dz<=ring;dz++) {
                int centerX=(cx+dx)*CELL+CELL/2,centerZ=(cz+dz)*CELL+CELL/2;
                // Accepted point coordinates stay within ENVELOPE of this center. Width
                // is capped at 10.5 and segment padding at 5, so 16 is conservative.
                int padding=(rockyStreams==null?16:32)+(terrain.terrainRevision()>=WorldgenRevisions.STREAM_SOURCES?24:0);
                if(terrain.terrainRevision()>=1&&(centerX+envelope+padding<x||centerX-envelope-padding>x+128
                    ||centerZ+envelope+padding<z||centerZ-envelope-padding>z+128))continue;
                for(var course:coursesAt(cx+dx,cz+dz)) {
                var head=course.points.getFirst();
                boolean island=islandStreams&&terrain.tropicalInfluenceAt((int)Math.round(head.x),(int)Math.round(head.z))>=.999;
                for(int i=1;i<course.points.size();i++) {
                    var a=course.points.get(i-1);var b=course.points.get(i);double margin=Math.max(a.width,b.width)+5+(i==1&&terrain.terrainRevision()>=WorldgenRevisions.STREAM_SOURCES?22:0);
                    if(Math.max(a.x,b.x)+margin<x||Math.min(a.x,b.x)-margin>x+128||Math.max(a.z,b.z)+margin<z||Math.min(a.z,b.z)-margin>z+128)continue;
                    // A four-block plunge within this roughly eight-block
                    // reach is a real cascade on a compact mountain island.
                    int mx=(int)Math.round((a.x+b.x)/2),mz=(int)Math.round((a.z+b.z)/2);
                    boolean coastal=terrain.rainforest()!=null&&terrain.provinceEngine().influenceAt(mx,mz,TerrainStyle.ANCIENT_RAINFOREST)>.7
                        &&terrain.rainforest().coastAt(mx,mz).distance()<200;
                    result.add(new Segment(a,b,a.level-b.level>(island||coastal?3:9),
                        i==1&&!course.lakeFed()&&terrain.terrainRevision()>=WorldgenRevisions.STREAM_SOURCES));
                }
                }
            }
            return List.copyOf(result);
        });
    }
    private record Spring(double score,WaterColumn column) {}
    /**
     * Terrain 26: a creek begins at a spring. A small pool sits at the head of the course and a
     * damp swale runs uphill from it for ten to twenty blocks, narrowing as it climbs, so water
     * no longer appears from bare hillside.
     */
    private Spring springHead(Segment segment,int x,int z,int ground) {
        var a=segment.a;var b=segment.b;double vx=b.x-a.x,vz=b.z-a.z,len=Math.hypot(vx,vz);
        if(len<1e-6)return null;vx/=len;vz/=len;
        double rx=x-a.x,rz=z-a.z,along=rx*vx+rz*vz,across=Math.abs(-rx*vz+rz*vx),d=Math.hypot(rx,rz);
        long salt=Hash64.mix(terrain.seed()^key((int)Math.round(a.x),(int)Math.round(a.z))^0x535052494e47L);
        double radius=2.4+1.8*((salt>>>11)*0x1.0p-53);
        int level=a.level;
        if(d<=radius) {
            if(ground<level||ground-level>4)return null;
            int bed=Math.max(ground-6,Math.min(ground-1,level-(d<radius*.55?2:1)));
            return new Spring(d/radius*.4,new WaterColumn(bed,level,WaterFeatureType.CREEK,false,Math.atan2(vz,vx),.8));
        }
        double up=10+10*((Hash64.mix(salt+1)>>>11)*0x1.0p-53);
        if(along>=0||-along>up)return null;
        double fraction=-along/up,half=.6+1.6*(1-fraction);
        // The hollow wanders a little, as a seep line follows the slope.
        double sway=Math.sin(-along/6.0+(salt&255))*.8*fraction;
        double off=Math.abs((-rx*vz+rz*vx)-sway);
        if(off>half+2)return null;
        // Just above the pool the seep gathers into a one-block trickle.
        if(off<=.75&&fraction<.7&&ground-level<=6)return new Spring(1.2+off,new WaterColumn(ground-2,ground-1,WaterFeatureType.CREEK,false,Math.atan2(vz,vx),.7));
        int bed=off<=half&&fraction<.85?ground-1:ground;
        double moisture=(.4+.35*(1-fraction))*(1-Math.clamp((off-half)/2,0,1));
        return new Spring(2.2+off*.3,new WaterColumn(bed,bed-1,WaterFeatureType.NONE,false,0,moisture));
    }
    public WaterColumn sampleAt(int x,int z) {
        return columns.get(x,z,k->{
            int ground=terrain.elevationAt(x,z);WaterColumn result=WaterColumn.dry(ground);double best=Double.POSITIVE_INFINITY;
            for(var segment:nearby(Math.floorDiv(x,128),Math.floorDiv(z,128))) {
                var a=segment.a;var b=segment.b;double vx=b.x-a.x,vz=b.z-a.z;
                double t=Math.clamp(((x-a.x)*vx+(z-a.z)*vz)/Math.max(.001,vx*vx+vz*vz),0,1);
                double distance=Math.hypot(x-a.x-vx*t,z-a.z-vz*t),width=a.width+(b.width-a.width)*t;
                if(segment.head) {
                    var spring=springHead(segment,x,z,ground);
                    if(spring!=null&&spring.score()<best&&!(result.wet()&&!spring.column().wet())){best=spring.score();result=spring.column();continue;}
                }
                if(distance>width+4)continue;
                int level=(int)Math.floor(a.level+(b.level-a.level)*t);boolean wet=distance<=width;
                double score=wet?distance/width:2+(distance-width)/4;
                if(result.wet()&&wet&&level>result.waterY()||score>=best)continue;best=score;
                if(wet) {
                    boolean rocky=a.rocky&&b.rocky;
                    result=new WaterColumn(rocky?level-rockyStreams.depthAt(x,z):Math.min(ground,level-(width>=7?4:2)),level,
                        rocky?WaterFeatureType.ROCKY_STREAM:width>=7?WaterFeatureType.RIVER:WaterFeatureType.CREEK,
                        segment.waterfall,Math.atan2(vz,vx),rocky?.5+.5*distance/width:.65);
                }
                else {
                    double bank=Math.clamp((distance-width)/4,0,1);bank=bank*bank*(3-2*bank);
                    int bed=Math.min(ground,(int)Math.round(level+1+(ground-level-1)*bank));
                    result=new WaterColumn(bed,bed-1,WaterFeatureType.NONE,false,0,.65*(1-bank));
                }
            }
            return result;
        });
    }
}
