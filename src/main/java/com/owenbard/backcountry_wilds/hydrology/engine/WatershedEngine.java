package com.owenbard.backcountry_wilds.hydrology.engine;

import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.core.SharedCache;
import com.owenbard.backcountry_wilds.core.noise.Hash64;
import com.owenbard.backcountry_wilds.core.noise.GradientNoise;
import com.owenbard.backcountry_wilds.terrain.engine.TerrainEngine;
import java.util.*;

/**
 * Bounded headwater drainage on a world-aligned 32-block grid. Routes follow downhill terrain;
 * runoff counts contributing neighbors, and depressions fill to a measured spill elevation.
 * Every node/basin is evaluated in global coordinates, never clipped at chunk boundaries.
 * The bounded catchment is intentional: this models province headwaters, not continental rivers.
 */
public final class WatershedEngine {
    private final int STEP, RUNOFF_STEPS, LAKE_RADIUS;
    private final HydrologyEngineSettings settings;
    private final TerrainEngine terrain;
    private final boolean connected;
    private final boolean lushCascade;
    private final ConnectedDrainage network;
    private final GradientNoise banks;
    private final BoundedCache<Channel> channels = new BoundedCache<>(16384);
    private final SharedCache<Node> nodes = new SharedCache<>(32768);
    private final SharedCache<Double> routingHeights = new SharedCache<>(32768);
    // A basin tile can wait for a sink flood. Floods only read the routing grid and terrain.
    // Terrain 23 courses run several kilometres and read the lake tiles along the way; a larger
    // cache keeps those tiles built instead of flooding the same basins again.
    private final SharedCache<List<Sink>> basins;
    private final SharedCache<Integer> coarseLevels=new SharedCache<>(32768);
    private final SharedCache<Optional<Basin>> lakeCache;
    private final BoundedCache<WaterColumn> columns = new BoundedCache<>(2048);
    private final ThreadLocal<Map<FlowKey, Integer>> flow = ThreadLocal.withInitial(HashMap::new);
    private record Node(int x, int z, int height, int parentX, int parentZ, boolean sink) {}
    private record FlowKey(int x, int z, int depth) {}
    private record Basin(int level, BitSet cells, int originX, int originZ, int span, int minX, int minZ, int maxX, int maxZ) {
        boolean contains(int x,int z) { return cells.get((z-originZ)*span+x-originX); }
    }
    private record Visit(int x, int z, int saddle) {}
    private record Channel(double ax, double az, double bx, double bz, double cx, double cz,
                           double dx, double dz, int startY, int endY, int amount, int endAmount, boolean source, double[] grade) {
        double x(double t) { double u=1-t; return u*u*u*ax+3*u*u*t*bx+3*u*t*t*cx+t*t*t*dx; }
        double z(double t) { double u=1-t; return u*u*u*az+3*u*u*t*bz+3*u*t*t*cz+t*t*t*dz; }
        double vx(double t) { double u=1-t; return 3*u*u*(bx-ax)+6*u*t*(cx-bx)+3*t*t*(dx-cx); }
        double vz(double t) { double u=1-t; return 3*u*u*(bz-az)+6*u*t*(cz-bz)+3*t*t*(dz-cz); }
        int level(double t) { double index=t*32;int i=Math.min(31,(int)index);return (int)Math.floor(grade[i]+(grade[i+1]-grade[i])*(index-i)); }
    }

    public WatershedEngine(TerrainEngine terrain, HydrologyEngineSettings settings) {
        this(terrain,settings,false);
    }
    public WatershedEngine(TerrainEngine terrain, HydrologyEngineSettings settings,boolean connected) {
        this(terrain,settings,connected,null);
    }
    public WatershedEngine(TerrainEngine terrain, HydrologyEngineSettings settings,boolean connected,java.util.function.BiFunction<Integer,Integer,Double> moisture) {
        this(terrain,settings,connected,moisture,false);
    }
    public WatershedEngine(TerrainEngine terrain, HydrologyEngineSettings settings,boolean connected,java.util.function.BiFunction<Integer,Integer,Double> moisture,boolean islandStreams) {
        this(terrain,settings,connected,moisture,islandStreams,false);
    }
    public WatershedEngine(TerrainEngine terrain,HydrologyEngineSettings settings,boolean connected,java.util.function.BiFunction<Integer,Integer,Double> moisture,boolean islandStreams,boolean rockyStreams) {
        this(terrain,settings,connected,moisture,islandStreams,rockyStreams,false);
    }
    public WatershedEngine(TerrainEngine terrain,HydrologyEngineSettings settings,boolean connected,java.util.function.BiFunction<Integer,Integer,Double> moisture,boolean islandStreams,boolean rockyStreams,boolean richDrainage) {this(terrain,settings,connected,moisture,islandStreams,rockyStreams,richDrainage,false);}
    public WatershedEngine(TerrainEngine terrain,HydrologyEngineSettings settings,boolean connected,java.util.function.BiFunction<Integer,Integer,Double> moisture,boolean islandStreams,boolean rockyStreams,boolean richDrainage,boolean lushCascade) {
        this.connected=connected;this.lushCascade=lushCascade;
        this.terrain = terrain; this.settings = settings;
        boolean longRivers=terrain.terrainRevision()>=com.owenbard.backcountry_wilds.core.WorldgenRevisions.LONG_RIVERS;
        basins=new SharedCache<>(longRivers?2048:512);lakeCache=new SharedCache<>(longRivers?8192:4096);
        banks=new GradientNoise(terrain.seed() ^ 0x42414e4bL);
        STEP = settings.routingStep(); RUNOFF_STEPS = settings.runoffSteps(); LAKE_RADIUS = settings.lakeRadius();
        network=connected?(moisture==null?new ConnectedDrainage(terrain,this::lakeLevelAt,(x,z)->{var sum=new com.owenbard.backcountry_wilds.core.StreamSum();for(var p:terrain.provinceEngine().weightedInfluencesAt(x,z))sum.add(p.weight()*p.province().climate().moisture());return sum.sum();},islandStreams,rockyStreams,richDrainage,lushCascade):new ConnectedDrainage(terrain,this::lakeLevelAt,moisture,islandStreams,rockyStreams,richDrainage,lushCascade)):null;
    }
    public List<ConnectedDrainage.Course> coursesAt(int cellX,int cellZ) {
        return network==null?List.of():network.coursesAt(cellX,cellZ);
    }
    public String routeDiagnostics(){return network==null?"legacy":network.diagnostics();}
    private int lakeLevelAt(int x,int z) {
        int sea=terrain.oceanPlaneAt(x,z);if(sea>=0)return sea;
        if(flow.get().size()>50000)flow.get().clear();
        int alpine=terrain.alpineLakePlaneAt(x,z);if(alpine>=0&&terrain.elevationAt(x,z)<alpine)return alpine;
        boolean upgraded=terrain.terrainRevision()>=1;
        int ground=upgraded?0:terrain.elevationAt(x,z),plane=terrain.northernLakeLevelAt(x,z);
        if(plane>=0&&(upgraded?terrain.elevationAt(x,z):ground)<plane)return plane;
        if(terrain.nativeInfluenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_DIVIDE)>=.999) {
            plane=terrain.divide().sampleAt(x,z).lakeLevel();if(plane>=0&&(upgraded?terrain.elevationAt(x,z):ground)<plane)return plane;
        }
        var lake=lakeAt(x,z,terrain.elevationAt(x,z));
        return lake==null?-1:lake.level;
    }
    private static long key(int x, int z) { return ((long)x << 32) ^ (z & 0xffffffffL); }
    private int nodeX(int x, int z) { return x * STEP + (int)(Hash64.mix(terrain.seed() ^ key(x,z)) & 15) - 7; }
    private int nodeZ(int x, int z) { return z * STEP + (int)((Hash64.mix(terrain.seed() ^ key(x,z)) >>> 8) & 15) - 7; }
    private double rankedHeight(int x, int z) {
        if(terrain.terrainRevision()>=1)return routingHeights.get(x,z,k->uncachedRankedHeight(x,z));
        return uncachedRankedHeight(x,z);
    }
    private double uncachedRankedHeight(int x,int z) {
        return terrain.drainageHeightAt(nodeX(x,z), nodeZ(x,z)) + (Hash64.mix(terrain.seed() ^ key(x, z)) >>> 11) * 0x1.0p-53 * .00001;
    }
    private Node node(int x, int z) {
        return nodes.get(x, z, unused -> {
            double center = rankedHeight(x, z), best = 0;
            int px = x, pz = z;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                double fall = (center - rankedHeight(x + dx, z + dz)) / Math.hypot(dx, dz);
                if (fall > best) { best = fall; px = x + dx; pz = z + dz; }
            }
            return new Node(x, z, (int)center, px, pz, px == x && pz == z);
        });
    }
    private int runoff(int x, int z, int depth) {
        if (depth == 0) return 1;
        var cache = flow.get();
        var k = new FlowKey(x, z, depth);
        Integer cached = cache.get(k);
        if (cached != null) return cached;
        int sum = 1;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (dx == 0 && dz == 0) continue;
            Node n = node(x + dx, z + dz);
            if (!n.sink && n.parentX == x && n.parentZ == z) sum += runoff(n.x, n.z, depth - 1);
        }
        sum = Math.min(96, sum);
        cache.put(k, sum);
        return sum;
    }

    private Channel channel(Node n) {
        return channels.get(n.x,n.z,unused -> {
            Node end=node(n.parentX,n.parentZ), incoming=null;
            int largest=0, amount=runoff(n.x,n.z,RUNOFF_STEPS);
            for(int ix=-1;ix<=1;ix++)for(int iz=-1;iz<=1;iz++) {
                if(ix==0&&iz==0)continue;
                Node candidate=node(n.x+ix,n.z+iz);
                if(candidate.sink||candidate.parentX!=n.x||candidate.parentZ!=n.z)continue;
                int contribution=runoff(candidate.x,candidate.z,RUNOFF_STEPS);
                if(contribution>largest){largest=contribution;incoming=candidate;}
            }
            double ax=nodeX(n.x,n.z),az=nodeZ(n.x,n.z),dx=nodeX(end.x,end.z),dz=nodeZ(end.x,end.z);
            double vx=dx-ax,vz=dz-az;
            double startX=incoming==null?vx:(dx-nodeX(incoming.x,incoming.z))*.5;
            double startZ=incoming==null?vz:(dz-nodeZ(incoming.x,incoming.z))*.5;
            // At a confluence the main tributary and outgoing reach share a tangent.
            double endX=end.sink?vx:(nodeX(end.parentX,end.parentZ)-ax)*.5;
            double endZ=end.sink?vz:(nodeZ(end.parentX,end.parentZ)-az)*.5;
            // Slight asymmetric bends remain inside the local drainage corridor.
            double bend=banks.sample((ax+dx)/95.0+7.2,(az+dz)/95.0-3.8)*.18;
            Channel result=new Channel(ax,az,ax+startX/3-vz*bend,az+startZ/3+vx*bend,
                dx-endX/3-vz*bend,dz-endZ/3+vx*bend,dx,dz,n.height,end.height,
                amount,Math.max(amount,runoff(end.x,end.z,RUNOFF_STEPS)),largest<settings.creekCatchment(),new double[33]);
            double best=gradeChannel(result,n.x,n.z);
            if(best<=0)return result;
            // Curving a downhill chord can stray across a local rib. Only those reaches need
            // a bounded search: shorten tangents and move the bend sideways until the shared
            // grade fits the terrain. This changes the route, never its downstream direction.
            for(double strength:new double[]{1,.5,0})for(double offset:new double[]{0,-.12,.12,-.24,.24,-.4,.4,-.65,.65,-.85,.85,-1,1}) {
                double b=bend+offset;
                Channel candidate=new Channel(ax,az,ax+startX*strength/3-vz*b,az+startZ*strength/3+vx*b,
                    dx-endX*strength/3-vz*b,dz-endZ*strength/3+vx*b,dx,dz,n.height,end.height,
                    result.amount,result.endAmount,result.source,new double[33]);
                double score=gradeChannel(candidate,n.x,n.z);
                if(score<best){result=candidate;best=score;}
                if(best<=0)return result;
            }
            return result;
        });
    }

    private double gradeChannel(Channel result,int gridX,int gridZ) {
            double[] ground=new double[33];
            double score=0;
            // A reach has one grade shared by all columns. Sample its actual bedrock profile,
            // then propagate downstream spill constraints upstream. This fills small hollows
            // behind rock sills and never raises the grade while moving downstream.
            for(int i=0;i<=32;i++) {
                double t=i/32.0;
                int x=(int)Math.round(result.x(t)),z=(int)Math.round(result.z(t));
                int cellX=Math.floorDiv(x,STEP),cellZ=Math.floorDiv(z,STEP);
                if(gridX<cellX-1||gridX>cellX+2||gridZ<cellZ-1||gridZ>cellZ+2)score+=10000;
                ground[i]=terrain.drainageHeightAt(x,z);
                result.grade[i]=Math.clamp(ground[i]-1,result.endY-1,result.startY-1);
            }
            result.grade[0]=result.startY-1;result.grade[32]=result.endY-1;
            for(int i=31;i>=0;i--)result.grade[i]=Math.max(result.grade[i],result.grade[i+1]);
            for(int i=1;i<32;i++) {
                double cut=Math.max(0,ground[i]-Math.floor(result.grade[i])-5);
                score+=cut*cut;
            }
            return score;
    }

    private Basin basin(Node sink) {
        int level=coarseLevels.get(sink.x,sink.z,k->coarseLevel(sink));
        if (level - sink.height < 2) return null;
        return exactBasin(sink,level);
    }

    /** The highest lake level the routing grid allows: one block below its spill saddle, within the depth limit. */
    private int coarseLevel(Node sink) {
        // Minimax search: the first lower ground reached identifies the lowest spill saddle.
        PriorityQueue<Visit> queue = new PriorityQueue<>(Comparator.comparingInt(Visit::saddle)
            .thenComparingInt(Visit::x).thenComparingInt(Visit::z));
        Set<Long> seen = new HashSet<>();
        queue.add(new Visit(sink.x, sink.z, sink.height));
        int spill = sink.height;
        while (!queue.isEmpty()) {
            Visit p = queue.remove();
            if (!seen.add(key(p.x, p.z))) continue;
            int h = (int)rankedHeight(p.x, p.z);
            if (h < sink.height || Math.max(Math.abs(p.x - sink.x), Math.abs(p.z - sink.z)) == LAKE_RADIUS) {
                spill = p.saddle; break;
            }
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                if (Math.abs(dx) + Math.abs(dz) != 1) continue;
                int nx = p.x + dx, nz = p.z + dz;
                if(terrain.terrainRevision()>=1&&seen.contains(key(nx,nz)))continue;
                queue.add(new Visit(nx, nz, Math.max(p.saddle, (int)rankedHeight(nx,nz))));
            }
        }
        // One block below the spill keeps the lake contained without artificial rims.
        return Math.min(spill - 1, sink.height + settings.maxLakeDepth());
    }

    private Basin exactBasin(Node sink,int level) {
        // Verify containment at block resolution, not just on the routing grid. The coarse ring
        // alone can miss a narrow outlet and produce leaking or abruptly clipped lakes.
        // Containment is monotonic with elevation. Binary search avoids flooding the same
        // leaking basin at every candidate level; it does not change the chosen water level.
        int low=sink.height+2,high=level;
        int span=LAKE_RADIUS*STEP*2+1;
        short[] heights=new short[span*span];Arrays.fill(heights,Short.MIN_VALUE);
        if(low>high)return null;
        // The binary search below picks the highest contained level in [low,high]. A level is
        // contained exactly when it does not exceed the block-resolution spill height (the
        // lowest possible "highest block" on a path from the sink to the flood's edge). One
        // priority flood finds that height while only visiting ground below it, instead of
        // flooding past the outlet at every leaking candidate; it never changes the level.
        // Most sinks sit in open ground that drains past even the lowest candidate. Prove that
        // first with a search that heads for the window edge, which touches a narrow strip of
        // columns instead of every column below the outlet.
        if(leaksBelow(sink,low,heights))return null;
        int contained=Math.min(high,spillHeight(sink,high,heights));
        if(contained<low)return null;
        Basin exact=fillLake(sink,contained,heights);
        if(exact!=null)return exact;
        // Unreachable when containment is monotonic; kept so the original search still decides.
        Basin best=null;
        while(low<=high) {
            int middle=(low+high)>>>1;
            exact=fillLake(sink,middle,heights);
            if(exact==null)high=middle-1;
            else {best=exact;low=middle+1;}
        }
        return best;
    }

    /**
     * Minimax flood from the sink over the same window as fillLake: the smallest, over all
     * 4-connected paths from the sink to the window edge, of the highest column on the path.
     * fillLake(level) is contained exactly when level is at most this value. Stops early,
     * returning cap, once every remaining path is at least cap high.
     */
    private int spillHeight(Node sink,int cap,short[] heights) {
        int sx=nodeX(sink.x,sink.z),sz=nodeZ(sink.x,sink.z);
        int radius=LAKE_RADIUS*STEP,span=radius*2+1;
        int originX=sx-radius,originZ=sz-radius;
        BitSet queued=new BitSet(span*span);
        long[] heap=new long[256];int size=0;
        int start=radius*span+radius;queued.set(start);
        heap[size++]=((long)height(heights,start,span,originX,originZ)<<32)|start;
        while(size>0) {
            long top=heap[0];
            heap[0]=heap[--size];
            for(int i=0;;) {
                int l=2*i+1,r=l+1,m=i;
                if(l<size&&heap[l]<heap[m])m=l;
                if(r<size&&heap[r]<heap[m])m=r;
                if(m==i)break;
                long swap=heap[i];heap[i]=heap[m];heap[m]=swap;i=m;
            }
            int value=(int)(top>>32),index=(int)top,lx=index%span,lz=index/span;
            if(value>=cap)return cap;
            if(lx==0||lz==0||lx==span-1||lz==span-1)return value;
            for(int k=0;k<4;k++) {
                int next=k==0?index+1:k==1?index-1:k==2?index+span:index-span;
                if(queued.get(next))continue;
                queued.set(next);
                if(size==heap.length)heap=Arrays.copyOf(heap,size*2);
                // Heights are at least -64 and below 2048, so the packed order is the height order.
                heap[size]=((long)Math.max(value,height(heights,next,span,originX,originZ))<<32)|next;
                for(int i=size++;i>0;) {
                    int parent=(i-1)/2;
                    if(heap[parent]<=heap[i])break;
                    long swap=heap[i];heap[i]=heap[parent];heap[parent]=swap;i=parent;
                }
            }
        }
        return cap;
    }

    /**
     * Whether fillLake(level) leaks: some 4-connected path of columns all below level runs from
     * the sink to the window edge. Depth-first, trying the outward neighbours first, so open
     * ground is crossed in a nearly straight line. Same graph and test as fillLake.
     */
    private boolean leaksBelow(Node sink,int level,short[] heights) {
        int sx=nodeX(sink.x,sink.z),sz=nodeZ(sink.x,sink.z);
        int radius=LAKE_RADIUS*STEP,span=radius*2+1;
        int originX=sx-radius,originZ=sz-radius;
        int start=radius*span+radius;
        if(height(heights,start,span,originX,originZ)>=level)return false;
        BitSet visited=new BitSet(span*span);visited.set(start);
        int[] stack=new int[1024];int size=0;stack[size++]=start;
        while(size>0) {
            int index=stack[--size],lx=index%span,lz=index/span;
            if(lx==0||lz==0||lx==span-1||lz==span-1)return true;
            int ox=lx>=radius?1:-1,oz=lz>=radius?1:-1;
            boolean xFirst=Math.abs(lx-radius)>=Math.abs(lz-radius);
            // Pushed least preferred first: inward ones, then the minor outward axis, then the major.
            int outX=index+ox,outZ=index+oz*span,inX=index-ox,inZ=index-oz*span;
            int a=xFirst?inZ:inX,b=xFirst?inX:inZ,c=xFirst?outZ:outX,d=xFirst?outX:outZ;
            for(int k=0;k<4;k++) {
                int next=k==0?a:k==1?b:k==2?c:d;
                if(visited.get(next))continue;
                visited.set(next);
                if(height(heights,next,span,originX,originZ)>=level)continue;
                if(size==stack.length)stack=Arrays.copyOf(stack,size*2);
                stack[size++]=next;
            }
        }
        return false;
    }

    private int height(short[] heights,int index,int span,int originX,int originZ) {
        if(heights[index]==Short.MIN_VALUE)heights[index]=(short)terrain.elevationAt(originX+index%span,originZ+index/span);
        return heights[index];
    }

    private Basin fillLake(Node sink, int level,short[] heights) {
        int sx = nodeX(sink.x,sink.z), sz = nodeZ(sink.x,sink.z);
        int radius=LAKE_RADIUS*STEP,span=radius*2+1,size=span*span;
        int originX=sx-radius,originZ=sz-radius;
        // Dense local indices avoid the diagonal hash collisions of packed Long coordinates,
        // and keep even the largest bounded lake under 1 MB of working storage.
        BitSet cells=new BitSet(size),visited=new BitSet(size);
        int[] pending=new int[size];int head=0,tail=0;
        int start=radius*span+radius;pending[tail++]=start;visited.set(start);
        int minX = sx, maxX = sx, minZ = sz, maxZ = sz;
        while(head<tail) {
            int index=pending[head++],lx=index%span,lz=index/span;
            int x=originX+lx,z=originZ+lz;
            if(heights[index]==Short.MIN_VALUE)heights[index]=(short)terrain.elevationAt(x,z);
            if (heights[index] >= level) continue;
            if(lx==0||lz==0||lx==span-1||lz==span-1)return null;
            cells.set(index);
            minX = Math.min(minX,x); maxX = Math.max(maxX,x);
            minZ = Math.min(minZ,z); maxZ = Math.max(maxZ,z);
            int next=index+1;if(!visited.get(next)){visited.set(next);pending[tail++]=next;}
            next=index-1;if(!visited.get(next)){visited.set(next);pending[tail++]=next;}
            next=index+span;if(!visited.get(next)){visited.set(next);pending[tail++]=next;}
            next=index-span;if(!visited.get(next)){visited.set(next);pending[tail++]=next;}
        }
        int width=maxX-minX+1,height=maxZ-minZ+1;
        BitSet compact=new BitSet(width*height);
        for(int i=cells.nextSetBit(0);i>=0;i=cells.nextSetBit(i+1))
            compact.set((originZ+i/span-minZ)*width+originX+i%span-minX);
        return new Basin(level,compact,minX,minZ,width,minX,minZ,maxX,maxZ);
    }

    /** A routing sink that may hold a lake, with the highest level its lake could reach (coarseLevel). */
    private record Sink(Node node,int x,int z,int coarse) {}
    /**
     * The sinks whose lakes can reach a 256-block tile, in the order the tile used to list its basins.
     * Only cheap routing-grid work: the exact block-resolution flood of each lake runs later, and only
     * for a lake that could hold the column asked about (see {@link #lakeAt}).
     */
    private List<Sink> nearbySinks(int tileX, int tileZ) {
        return basins.getOrBuildOnce(tileX, tileZ, unused -> {
            List<Sink> result = new ArrayList<>();
            for (int x = tileX * 8 - LAKE_RADIUS - 1; x <= tileX * 8 + 9 + LAKE_RADIUS; x++)
                for (int z = tileZ * 8 - LAKE_RADIUS - 1; z <= tileZ * 8 + 9 + LAKE_RADIUS; z++) {
                    Node n = node(x, z);
                    if (n.sink) {
                        // A carved tarn already owns its measured plane. Refilling the same
                        // hollow to the coarse watershed sill creates a second, higher lake
                        // on its rim and prevents a real descending outlet.
                        if(lushCascade&&terrain.provinceEngine().influenceAt(nodeX(n.x,n.z),nodeZ(n.x,n.z),com.owenbard.backcountry_wilds.terrain.TerrainStyle.CASCADE_MOUNTAINS)>.75
                            &&terrain.alpineLakePlaneAt(nodeX(n.x,n.z),nodeZ(n.x,n.z))>=0)continue;
                        double aridity=redInfluence(nodeX(n.x,n.z),nodeZ(n.x,n.z));
                        if(aridity>0) {
                            double chance=(Hash64.mix(terrain.seed()^key(n.x,n.z)^0x504f4f4cL)>>>11)*0x1.0p-53;
                            if(runoff(n.x,n.z,RUNOFF_STEPS)<Math.round(aridity*70)||chance>1-aridity*.96
                                ||terrain.redCanyon().waterSuitabilityAt(nodeX(n.x,n.z),nodeZ(n.x,n.z))<aridity*.7)continue;
                        }
                        int coarse=coarseLevels.get(n.x,n.z,k->coarseLevel(n));
                        // basin() returns no lake below two blocks deep.
                        if(coarse-n.height<2)continue;
                        result.add(new Sink(n,nodeX(n.x,n.z),nodeZ(n.x,n.z),coarse));
                    }
                }
            return List.copyOf(result);
        });
    }

    /**
     * The lake holding this column, if any: the highest-level basin of the tile's sinks that contains it,
     * as the full sorted basin list used to give. A basin holds only columns below its level, and its
     * level never exceeds its sink's coarse level, and it lies within the flood window around its sink;
     * sinks that fail those tests cannot hold the column and are never flooded for it. Floods are pure
     * and shared, so the answer is unchanged; long river courses no longer flood every lake they pass.
     */
    private Basin lakeAt(int x,int z,int ground) {
        int radius=LAKE_RADIUS*STEP;
        Basin best=null;
        for(var sink:nearbySinks(Math.floorDiv(x,256),Math.floorDiv(z,256))) {
            if(ground>=sink.coarse||Math.abs(x-sink.x)>radius||Math.abs(z-sink.z)>radius)continue;
            if(best!=null&&sink.coarse<=best.level)continue;
            Node n=sink.node;
            Basin b=lakeCache.getOrBuildOnce(n.x, n.z, ignored -> Optional.ofNullable(basin(n))).orElse(null);
            if(b==null||ground>=b.level||x<b.minX||x>b.maxX||z<b.minZ||z>b.maxZ||!b.contains(x,z))continue;
            if(best==null||b.level>best.level)best=b;
        }
        return best;
    }

    public WaterColumn sampleAt(int x, int z) {
        return columns.get(x, z, unused -> sampleUncached(x, z));
    }

    private WaterColumn sampleUncached(int x, int z) {
        if (flow.get().size() > 50000) flow.get().clear();
        int ground = terrain.elevationAt(x, z);
        int gx = Math.floorDiv(x, STEP), gz = Math.floorDiv(z, STEP);
        if(connected&&redInfluence(x,z)>.25) {
            var main=majorCanyonRiver(x,z,ground);
            if(main!=null)return main;
            if(terrain.terrainRevision()>=18) {
                var place=placeRiver(x,z,ground);
                if(place!=null)return place;
            }
        }
        var lake=lakeAt(x,z,ground);
        if(lake!=null&&terrain.terrainRevision()>=com.owenbard.backcountry_wilds.core.WorldgenRevisions.RAGGED_SHORES&&raggedShore(x,z,ground,lake.level))
            return new WaterColumn(lake.level,lake.level-1,WaterFeatureType.NONE,false,0,.9);
        if(lake!=null)return new WaterColumn(ground, lake.level, lake.level >= 280 ? WaterFeatureType.ALPINE_LAKE : WaterFeatureType.LAKE, false, 0, 1);
        if(connected) {
            var course=network.sampleAt(x,z);
            if(course.wet()||course.bankMoisture()>0)return course;
            // Ordinary small catchments no longer create isolated wet fragments.
            // Desert seasonal washes retain their shallow drainage scars.
            if(redInfluence(x,z)<.25)return WaterColumn.dry(ground);
        }
        WaterColumn result = WaterColumn.dry(ground);
        double closest = Double.POSITIVE_INFINITY;
        for (int dx = -1; dx <= 2; dx++) for (int dz = -1; dz <= 2; dz++) {
            Node n = node(gx + dx, gz + dz);
            if (n.sink) continue;
            int amount = runoff(n.x, n.z, RUNOFF_STEPS);
            if (amount < (connected?14:settings.creekCatchment())) continue;
            Channel reach=channel(n);
            double aridity=redInfluence((int)Math.round(reach.ax),(int)Math.round(reach.az));
            double upstreamWetness=1-aridity+aridity*(aridity>0?terrain.redCanyon().waterSuitabilityAt((int)Math.round(reach.ax),(int)Math.round(reach.az)):1);
            double downstreamAridity=redInfluence(nodeX(n.parentX,n.parentZ),nodeZ(n.parentX,n.parentZ));
            double downstreamWetness=1-downstreamAridity+downstreamAridity*(downstreamAridity>0?terrain.redCanyon().waterSuitabilityAt(nodeX(n.parentX,n.parentZ),nodeZ(n.parentX,n.parentZ)):1);
            boolean permanent=amount>=Math.round(settings.creekCatchment()+(24-settings.creekCatchment())*aridity)&&upstreamWetness>0;
            if(connected)permanent=false;
            double t=0, dist=Double.POSITIVE_INFINITY;
            // Project onto small curve intervals, then use the continuous tangent at that t.
            double ax=reach.ax,az=reach.az;
            for(int part=1;part<=8;part++) {
                double bx=reach.x(part/8.0),bz=reach.z(part/8.0),vx=bx-ax,vz=bz-az;
                double along=Math.clamp(((x-ax)*vx+(z-az)*vz)/(vx*vx+vz*vz),0,1);
                double d=Math.hypot(x-ax-vx*along,z-az-vz*along);
                if(d<dist){dist=d;t=(part-1+along)/8.0;}
                ax=bx;az=bz;
            }
            double width=(settings.channelBaseWidth()+Math.sqrt(amount+(reach.endAmount-amount)*t)*settings.channelWidthScale())
                *(1+banks.sample(x/18.0+4.6,z/18.0-8.1)*.35);
            if(reach.source)width*=.22+.78*Math.min(1,t*2.5);
            double bankWidth=2.5+Math.max(0,banks.sample(x/27.0,z/27.0))*3+aridity*24;
            int level=reach.level(t);
            // High rock beside a steep reach is its bank, not part of the wetted bed. Widening
            // a river must not turn an adjacent cliff into a deep straight excavation.
            boolean wetted=dist<=width && ground-level<=7;
            double persistence=upstreamWetness+(downstreamWetness-upstreamWetness)*t;
            if(permanent&&aridity>0) {
                long downstreamThreshold=Math.round(settings.creekCatchment()+(24-settings.creekCatchment())*downstreamAridity);
                if(runoff(n.parentX,n.parentZ,RUNOFF_STEPS)<downstreamThreshold)persistence*=1-t*t*(3-2*t);
            }
            // Perennial desert reaches need a connected voxel-width thread of water.
            // Retain the continuous fade to zero for genuinely losing headwaters.
            double fade=Math.clamp(persistence/.1,0,1);fade=fade*fade*(3-2*fade);
            double wetWidth=Math.min(width,Math.max(width*persistence,.85*aridity*fade));
            boolean carriesWater=wetted&&permanent&&persistence>0&&dist<=wetWidth;
            // Wet main channels take precedence at confluences. A seasonal tributary cannot
            // remove their water. Losing headwater reaches narrow into the continuing wash.
            double proximity=carriesWater?dist/wetWidth:wetted?2+dist/width:
                (permanent?1:3)+Math.max(0,dist-width)/bankWidth;
            if(reach.source&&permanent&&terrain.terrainRevision()>=com.owenbard.backcountry_wilds.core.WorldgenRevisions.STREAM_SOURCES) {
                // Terrain 26: a creek begins at a spring. A small pool sits at its head, and a damp
                // swale runs a little way uphill, so water no longer appears from bare hillside.
                var head=springHead(reach,x,z,ground);
                if(head!=null&&head.proximity()<closest&&head.proximity()<proximity) {closest=head.proximity();result=head.column();continue;}
            }
            if (dist > width + bankWidth || proximity >= closest) continue;
            closest = proximity;
            int target = node(n.parentX, n.parentZ).height;
            boolean waterfall = carriesWater&&n.height - target > settings.waterfallDrop();
            int depth = amount >= settings.riverCatchment() ? 3 : 2;
            if (wetted) {
                int bed=Math.max(ground-8,Math.min(ground - 1, level - depth));
                if(!carriesWater&&aridity>0)bed=Math.max(bed,ground-(int)Math.round(8-6*aridity));
                if(connected)bed=Math.max(bed,ground-2);
                result = new WaterColumn(bed, carriesWater?level:bed-1,
                    !carriesWater?WaterFeatureType.DRY_WASH:
                    amount >= settings.riverCatchment() ? WaterFeatureType.RIVER : WaterFeatureType.CREEK, waterfall,
                    Math.atan2(reach.vz(t), reach.vx(t)), permanent?persistence:.05);
            } else {
                double bank = Math.clamp((dist - width) / bankWidth,0,1);
                bank=bank*bank*(3-2*bank);
                int bed=Math.min(ground,Math.max(ground-8,(int)Math.round(level + 1 + (ground - level - 1) * bank)));
                if(aridity>0)bed=Math.max(bed,ground-(int)Math.round(8-6*aridity));
                result = new WaterColumn(bed,bed-1,
                    WaterFeatureType.NONE, false, 0, (1-bank)*(permanent?persistence:.05));
            }
        }
        return result;
    }
    private record SpringHead(double proximity,WaterColumn column) {}
    private SpringHead springHead(Channel reach,int x,int z,int ground) {
        double vx=reach.x(1/8.0)-reach.ax,vz=reach.z(1/8.0)-reach.az,len=Math.hypot(vx,vz);
        if(len<1e-6)return null;
        vx/=len;vz/=len;
        double rx=x-reach.ax,rz=z-reach.az,along=rx*vx+rz*vz,across=Math.abs(-rx*vz+rz*vx);
        int level=reach.level(0);
        double radius=2.3+Math.max(0,banks.sample(reach.ax/9.0+1.7,reach.az/9.0-3.3))*1.6;
        double d=Math.hypot(rx,rz);
        if(d<=radius&&ground>=level&&ground-level<=4) {
            int bed=Math.max(ground-3,Math.min(ground-1,level-1-(d<radius*.5?1:0)));
            return new SpringHead(d/radius*.5,new WaterColumn(bed,level,WaterFeatureType.CREEK,false,Math.atan2(vz,vx),1));
        }
        // The swale: up to about sixteen blocks above the spring, a shallow damp hollow.
        double reachUp=10+6*Math.max(0,banks.sample(reach.ax/13.0-4.4,reach.az/13.0+2.2));
        if(along<0&&-along<=reachUp) {
            double half=1.6*(1+along/reachUp)+.6;
            if(across<=half+2) {
                double inner=Math.clamp(1-across/(half+2),0,1);
                int bed=across<=half&&-along<reachUp*.8?ground-1:ground;
                return new SpringHead(3.5+across,new WaterColumn(bed,bed-1,WaterFeatureType.NONE,false,0,.35+.4*inner*(1+along/reachUp)));
            }
        }
        return null;
    }
    /**
     * Terrain 27: a basin lake filled to a smooth contour has a smooth oval shore. Its shallow
     * margin (one or two blocks deep) becomes low points, coves and islets from noise, built up
     * flush with the water, so the shoreline is broken like a real lake's.
     */
    private boolean raggedShore(int x,int z,int ground,int level) {
        int depth=level-ground;
        if(depth>4||level>=280)return false;
        double n=banks.sample(x/70.0+31.7,z/70.0-12.9)*.7+banks.sample(x/24.0-5.3,z/24.0+8.1)*.35+banks.sample(x/8.0+2.2,z/8.0-6.6)*.12;
        if(n<=-.05+depth*.17)return false;
        return network==null||!network.sampleAt(x,z).wet();
    }
    private double redInfluence(int x,int z) {
        return terrain.nativeInfluenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.SANDSTONE_PLATEAUS);
    }
    /**
     * Terrain 18: the river on the floor of a real canyon. The surface sits a block below the
     * lowest ground eight blocks around, so the channel always holds it.
     */
    private WaterColumn placeRiver(int x,int z,int ground) {
        double river=terrain.redCanyon().placeRiverAt(x,z);
        if(river<.35)return null;
        int level=ground;
        for(int dx=-8;dx<=8;dx+=8)for(int dz=-8;dz<=8;dz+=8)if(dx!=0||dz!=0)level=Math.min(level,terrain.elevationAt(x+dx,z+dz));
        level-=1;
        if(ground-level>6)return null;
        int bed=Math.min(ground-1,level-(river>.8?3:2));
        return new WaterColumn(bed,level,WaterFeatureType.RIVER,false,0,.8);
    }
    private WaterColumn majorCanyonRiver(int x,int z,int ground) {
        var red=terrain.redCanyon();var drainage=red.tributaries();
        if(red.sampleAt(x,z).canyon()<.85)return null;
        double v=drainage.majorFieldAt(x,z),
            gx=(drainage.majorFieldAt(x+16,z)-drainage.majorFieldAt(x-16,z))/32,
            gz=(drainage.majorFieldAt(x,z+16)-drainage.majorFieldAt(x,z-16))/32,norm=Math.hypot(gx,gz);
        if(norm<.000001)return null;
        double distance=Math.abs(v)/norm;
        double width=14+4*(banks.sample(x/420.0+3,z/420.0-7)+1);
        if(distance>width+8)return null;
        double px=x-v*gx/(norm*norm),pz=z-v*gz/(norm*norm);
        int level=(int)Math.floor(red.mainRiverGradeAt(px,pz));
        // Hoodoo erosion and tributary junctions can cut below the regional
        // floor. Lower the shared river grade there rather than building banks
        // above the surrounding terrain to retain its water.
        for(double offset:new double[]{-width-10,0,width+10}) {
            int bx=(int)Math.round(px+gx/norm*offset),bz=(int)Math.round(pz+gz/norm*offset);
            level=Math.min(level,terrain.elevationAt(bx,bz)-2);
        }
        if(distance<=width)return new WaterColumn(Math.min(ground,level-4),level,WaterFeatureType.RIVER,false,Math.atan2(gx,-gz),.8);
        double t=(distance-width)/8;t=t*t*(3-2*t);
        int bed=Math.min(ground,(int)Math.round(level+1+(ground-level-1)*t));
        return new WaterColumn(bed,bed-1,WaterFeatureType.NONE,false,0,.8*(1-t));
    }
}
