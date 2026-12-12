package com.owenbard.backcountry_wilds.province.engine;

import com.owenbard.backcountry_wilds.core.RegionalCache;
import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.core.noise.*;
import com.owenbard.backcountry_wilds.province.*;
import java.util.*;

/** Seeded geographic regions, independent of local biomes and terrain shaping. */
public final class ProvinceEngine {
    private final long seed;
    private final List<ProvinceDefinition> provinces;
    private final ProvinceEngineSettings settings;
    private final GradientNoise warp;
    private final GradientNoise organic;
    private final GradientNoise fingers;
    private final RegionalGeography geography;
    private final List<ProvinceInfluence> single;
    private final ProvinceDefinition divideOverlay;
    private final int layoutRevision;
    private final ProvinceTransitionField transitions;
    private final Map<ProvinceDefinition,com.owenbard.backcountry_wilds.terrain.engine.TerrainEngine> landmarkTerrain=new HashMap<>();
    private final List<ProvinceDefinition> broad;
    private final List<ProvinceDefinition> wildsFamilies;
    private final List<List<ProvinceDefinition>> neighborPairs;
    private final RegionalCache<ProvinceCell> cells=new RegionalCache<>(1024);
    private final BoundedCache<List<ProvinceInfluence>> influences=new BoundedCache<>(8192);
    private final BoundedCache<List<ProvinceInfluence>> underlying=new BoundedCache<>(8192);
    public ProvinceEngine(long seed,List<ProvinceDefinition> provinces,ProvinceEngineSettings settings) {
        this(seed,provinces,settings,0);
    }
    public ProvinceEngine(long seed,List<ProvinceDefinition> provinces,ProvinceEngineSettings settings,int layoutRevision) {
        if(provinces.isEmpty())throw new IllegalStateException("Cannot start province engine without provinces");
        this.seed=seed;this.provinces=List.copyOf(provinces);this.settings=Objects.requireNonNull(settings);
        this.layoutRevision=layoutRevision;
        transitions=layoutRevision>=5&&provinces.size()>1?new ProvinceTransitionField(seed,provinces,layoutRevision>=7):null;
        broad=provinces.stream().filter(p->layoutRevision>=2||!p.placement().compact()).sorted(Comparator.comparingLong(p->Hash64.mix(seed^p.key().hashCode()))).toList();
        var pacific=broad.stream().filter(p->p.terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.CASCADE_MOUNTAINS
            ||p.terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.ANCIENT_RAINFOREST).toList();
        var uplands=broad.stream().filter(p->p.terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_FOREST
            ||p.terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.APPALACHIAN_HIGHLANDS).toList();
        neighborPairs=List.of(pacific,uplands).stream().filter(pair->pair.size()==2).toList();
        wildsFamilies=broad.stream().filter(p->neighborPairs.stream().noneMatch(pair->pair.contains(p))).toList();
        // Preserve the accepted older broad map underneath the new mountain
        // regions. A stable distance field adds Divide without changing saved
        // three-province selection, or creating jumps at a three-site junction.
        var divide=provinces.stream().filter(p->p.terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_DIVIDE).findFirst().orElse(null);
        divideOverlay=layoutRevision==0&&divide!=null&&provinces.stream().anyMatch(p->!p.placement().compact()&&p!=divide)?divide:null;
        // Lake geography has its own scale: a smaller province must not shrink a signature inland sea.
        geography=new RegionalGeography(seed,layoutRevision>=8?9_600:layoutRevision>=2?12_000:settings.cellSize());
        warp=new GradientNoise(Hash64.mix(seed^0x50524f56494e4345L));
        organic=new GradientNoise(Hash64.mix(seed^0x4f5247414e4943L));
        fingers=new GradientNoise(Hash64.mix(seed^0x46494e47455253L));
        single=provinces.size()==1?List.of(new ProvinceInfluence(provinces.getFirst(),1)):null;
        mergedMountains=layoutRevision>=9?mergedMountains():null;
        if(mergedMountains!=null)lowlands=wildsFamilies.stream().filter(p->!isMountain(p)).toList();
        if(mergedMountains!=null&&layoutRevision>=10) {
            warmProvinces=broad.stream().filter(ProvinceEngine::warmStyle).toList();
            temperateLowlands=broad.stream().filter(p->!warmStyle(p)&&!isMountain(p)).toList();
            plains=temperateLowlands.stream().filter(p->p.terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.MEADOW_PLAINS).findFirst().orElse(null);
        }
        if(layoutRevision>=1&&single==null)for(var p:broad) {
            if(p.terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.GRANITE_MOUNTAINS
                ||layoutRevision<8&&p.terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_DIVIDE)
                landmarkTerrain.put(p,com.owenbard.backcountry_wilds.terrain.engine.TerrainEngine.fromProvinceEngine(new ProvinceEngine(seed,List.of(p),ProvinceEngineSettings.alphaDefaults())));
        }
    }
    public static ProvinceEngine fromRegistry(long seed){return fromRegistry(seed,ProvinceEngineSettings.alphaDefaults());}
    public static ProvinceEngine fromRegistry(long seed,ProvinceEngineSettings settings){return new ProvinceEngine(seed,List.copyOf(ProvinceRegistry.all()),settings);}
    public long seed(){return seed;}
    public RegionalGeography geography(){return geography;}
    public ProvinceEngineSettings settings(){return settings;}
    public int layoutRevision(){return layoutRevision;}
    public List<ProvinceDefinition> registeredProvinces(){return provinces;}
    public ProvinceDefinition provinceAt(int x,int z){return weightedInfluencesAt(x,z).getFirst().province();}
    public ProvinceSample sampleAt(int x,int z) {
        var weights=weightedInfluencesAt(x,z);var first=weights.getFirst();
        return new ProvinceSample(first.province(),weights.size()>1?weights.get(1).province():first.province(),first.weight(),
            weights.size()>1?settings.transitionWidth()*(first.weight()-.5):Double.POSITIVE_INFINITY);
    }
    public String describeAt(int x,int z) {
        var weights=weightedInfluencesAt(x,z);
        return String.join(" / ",weights.stream().map(v->v.province().name()+" "+Math.round(v.weight()*100)+"%").toList());
    }
    public double influenceAt(int x,int z,com.owenbard.backcountry_wilds.terrain.TerrainStyle style) {
        double weight=0;for(var v:weightedInfluencesAt(x,z))if(v.province().terrain().style()==style)weight+=v.weight();return weight;
    }
    public List<ProvinceInfluence> weightedInfluencesAt(int x,int z) {
        if(single!=null)return single;
        if(layoutRevision>=7)return influences.get(x,z,unused->smoothedAt(x,z,true));
        return influences.get(x,z,unused->transitions==null?sampleInfluences(x,z,1):transitions.apply(x,z,underlyingInfluencesAt(x,z)));
    }
    /** Neighbor context before a lowland buffer is inserted; only new layouts read this. */
    public List<ProvinceInfluence> underlyingInfluencesAt(int x,int z){
        if(single!=null)return single;
        if(layoutRevision>=7)return underlying.get(x,z,k->smoothedAt(x,z,false));
        return transitions==null?weightedInfluencesAt(x,z):underlying.get(x,z,k->sampleInfluences(x,z,1));
    }

    // ---- Layout 7 smoothing -------------------------------------------------------------
    // The border recipe (warped sites, interfingering, lowland corridors) is evaluated on a
    // 64-block lattice, low-pass filtered with a Gaussian, and read back with a C2 cubic
    // B-spline. However sharply any ingredient changes (a corridor shoulder, a compact lake
    // province, a nearest-site switch), the weights every engine consumes then change over
    // several hundred blocks, with no kinks that could print creases into blended heights.
    private static final int NODE=64,BLUR_RADIUS=6;
    private static final double BLUR_SIGMA=2.6; // in nodes: ~170 blocks
    private static final double[] KERNEL=gaussianKernel();
    private static final double[][] SPLINE_WEIGHTS=splineWeights();
    private record InterpolationCell(double[][] nodes, List<ProvinceInfluence> pure) {}
    private final RegionalCache<double[]> rawNodes=new RegionalCache<>(16384);
    private final RegionalCache<double[]> rawUnderlyingNodes=new RegionalCache<>(16384);
    private final RegionalCache<double[]> blurredNodes=new RegionalCache<>(4096);
    private final RegionalCache<double[]> blurredUnderlyingNodes=new RegionalCache<>(4096);
    private final BoundedCache<InterpolationCell> interpolationCells=new BoundedCache<>(256);
    private final BoundedCache<InterpolationCell> underlyingCells=new BoundedCache<>(256);
    private static double[] gaussianKernel(){
        double[] k=new double[2*BLUR_RADIUS+1];double s=0;
        for(int i=-BLUR_RADIUS;i<=BLUR_RADIUS;i++){k[i+BLUR_RADIUS]=Math.exp(-i*i/(2*BLUR_SIGMA*BLUR_SIGMA));s+=k[i+BLUR_RADIUS];}
        for(int i=0;i<k.length;i++)k[i]/=s;return k;
    }
    private double[] toArray(List<ProvinceInfluence> list){
        double[] w=new double[provinces.size()];
        for(var p:list)w[provinces.indexOf(p.province())]+=p.weight();
        return w;
    }
    private double[] rawUnderlyingNode(int i,int j){return rawUnderlyingNodes.get(i,j,k->toArray(sampleInfluences(i*NODE,j*NODE,1)));}
    private double[] rawNode(int i,int j){
        return rawNodes.get(i,j,k->transitions==null?rawUnderlyingNode(i,j)
            :toArray(transitions.apply(i*NODE,j*NODE,sampleInfluences(i*NODE,j*NODE,1))));
    }
    private double[] blurredNode(int i,int j,boolean withCorridors){
        return (withCorridors?blurredNodes:blurredUnderlyingNodes).get(i,j,k->{
            // Keep tap order stable so existing saved layouts retain their exact weights.
            double[] out=new double[provinces.size()];
            for(int dj=-BLUR_RADIUS;dj<=BLUR_RADIUS;dj++){
                double kz=KERNEL[dj+BLUR_RADIUS];
                for(int di=-BLUR_RADIUS;di<=BLUR_RADIUS;di++){
                    double kk=kz*KERNEL[di+BLUR_RADIUS];
                    double[] v=withCorridors?rawNode(i+di,j+dj):rawUnderlyingNode(i+di,j+dj);
                    for(int p=0;p<out.length;p++)out[p]+=v[p]*kk;
                }
            }
            return out;
        });
    }
    private static double bspline(int index,double t){
        double u=1-t;
        return switch(index){
            case 0->u*u*u/6;
            case 1->(3*t*t*t-6*t*t+4)/6;
            case 2->(-3*t*t*t+3*t*t+3*t+1)/6;
            default->t*t*t/6;
        };
    }
    private static double[][] splineWeights() {
        double[][] result=new double[NODE][4];
        for(int offset=0;offset<NODE;offset++)
            for(int tap=0;tap<4;tap++)result[offset][tap]=bspline(tap,offset/(double)NODE);
        return result;
    }
    private InterpolationCell interpolationCell(int i,int j,boolean withCorridors) {
        return (withCorridors?interpolationCells:underlyingCells).get(i,j,key->{
            double[][] nodes=new double[16][];
            int onlyProvince=-1;
            boolean mixed=false;
            for(int b=0;b<4;b++)for(int a=0;a<4;a++) {
                double[] node=blurredNode(i-1+a,j-1+b,withCorridors);
                nodes[4*b+a]=node;
                for(int p=0;p<node.length;p++)if(node[p]>0) {
                    if(onlyProvince<0)onlyProvince=p;
                    else if(onlyProvince!=p)mixed=true;
                }
            }
            return new InterpolationCell(nodes,mixed||onlyProvince<0?null:
                List.of(new ProvinceInfluence(provinces.get(onlyProvince),1)));
        });
    }
    private List<ProvinceInfluence> smoothedAt(int x,int z,boolean withCorridors){
        int i0=Math.floorDiv(x,NODE),j0=Math.floorDiv(z,NODE);
        var cell=interpolationCell(i0,j0,withCorridors);
        if(cell.pure()!=null)return cell.pure();
        double[] wx=SPLINE_WEIGHTS[x-i0*NODE],wz=SPLINE_WEIGHTS[z-j0*NODE];
        double[] w=new double[provinces.size()];
        for(int b=0;b<4;b++){
            for(int a=0;a<4;a++){
                double k=wz[b]*wx[a];double[] v=cell.nodes()[4*b+a];
                for(int p=0;p<w.length;p++)w[p]+=v[p]*k;
            }
        }
        double total=0;for(double v:w)total+=Math.max(0,v);
        var result=new ArrayList<ProvinceInfluence>();
        // Pure interiors stay exactly pure: drop rounding residue from distant contributors.
        for(int p=0;p<w.length;p++)if(w[p]/total>1e-6)result.add(new ProvinceInfluence(provinces.get(p),w[p]/total));
        var keptSum=new com.owenbard.backcountry_wilds.core.StreamSum();for(var r:result)keptSum.add(r.weight());double kept=keptSum.sum();
        var normalized=new ArrayList<ProvinceInfluence>(result.size());
        for(var r:result)normalized.add(new ProvinceInfluence(r.province(),r.weight()/kept));
        normalized.sort(Comparator.comparingDouble(ProvinceInfluence::weight).reversed());
        return List.copyOf(normalized);
    }
    private List<ProvinceInfluence> sampleInfluences(int x,int z,double widthScale) {
        double compactTotal=0;double[] compact=new double[provinces.size()];
        for(int p=0;p<provinces.size();p++)if(provinces.get(p).placement().compact()) {
            compact[p]=geography.weightAt(x,z,provinces.get(p).placement(),layoutRevision,layoutRevision>=13?this::lowlandReach:null);compactTotal+=compact[p];
        }
        if(compactTotal>=1) {
            var result=new ArrayList<ProvinceInfluence>();
            for(int p=0;p<provinces.size();p++)if(compact[p]>0)result.add(new ProvinceInfluence(provinces.get(p),compact[p]/compactTotal));
            return interfinger(x,z,result);
        }
        double wx=x+1400*warp.sample(x/18000.0+7.3,z/18000.0-12.1);
        double wz=z+1400*warp.sample(x/18000.0-19.4,z/18000.0+4.7);
        if(layoutRevision>=7) {
            // Cell-scaled two-octave warp: borders meander like ecoregion boundaries instead of
            // following the straight bisectors of a square grid. Gradient noise rarely exceeds half its nominal range,
            // and the 5x5 search is centred on the warped point, so it stays complete. Each octave keeps
            // its stretch gradient small: a steep warp folds space and squeezes a border into a scarp.
            double s=settings.cellSize()/3700.0;
            wx+=s*(2300*organic.sample(x/(8000.0*s)+3.1,z/(8000.0*s)-8.4)+900*organic.sample(x/(3000.0*s)-12.6,z/(3000.0*s)+5.9)+260*organic.sample(x/(1000.0*s)+1.7,z/(1000.0*s)-3.3));
            wz+=s*(2300*organic.sample(x/(8000.0*s)-17.2,z/(8000.0*s)+2.3)+900*organic.sample(x/(3000.0*s)+9.8,z/(3000.0*s)+14.4)+260*organic.sample(x/(1000.0*s)-6.1,z/(1000.0*s)+8.8));
        }
        // Border width varies along a boundary: some approaches are long ramps, others tighter.
        double transitionWidth=layoutRevision>=7?settings.transitionWidth()*widthScale*(1+.32*organic.sample(x/4100.0+21.7,z/4100.0-4.4)):settings.transitionWidth();
        int cx=(int)Math.floor(wx/settings.cellSize()),cz=(int)Math.floor(wz/settings.cellSize());
        ProvinceCell[] neighbors=new ProvinceCell[25];double[] distances=new double[25];double nearest=Double.MAX_VALUE;
        int i=0,nearestIndex=0,nearestDivide=-1,nearestOther=-1;
        // The extra ring covers near-corner jitter and every compact blend contributor.
        // Beyond it the distance gap exceeds transitionWidth, so dropped sites have zero weight.
        for(int dz=-2;dz<=2;dz++)for(int dx=-2;dx<=2;dx++) {
            var cell=cellAt(cx+dx,cz+dz);neighbors[i]=cell;
            distances[i]=Math.sqrt(cell.distanceSq(wx,wz));if(distances[i]<nearest){nearest=distances[i];nearestIndex=i;}i++;
            if(divideOverlay!=null) {
                int index=i-1;
                boolean isDivide=hash((int)cell.cellX(),(int)cell.cellZ(),3^Hash64.mix(divideOverlay.key().hashCode()))
                    >hash((int)cell.cellX(),(int)cell.cellZ(),3^Hash64.mix(cell.province().key().hashCode()));
                if(isDivide&&(nearestDivide<0||distances[index]<distances[nearestDivide]))nearestDivide=index;
                if(!isDivide&&(nearestOther<0||distances[index]<distances[nearestOther]))nearestOther=index;
            }
        }
        double[] weights=new double[provinces.size()];double total=0;
        for(i=0;i<neighbors.length;i++) {
            // Squared-distance bisectors express the gap in physical blocks. Raw distance
            // differences made far-end region boundaries many kilometers too wide.
            var closest=neighbors[nearestIndex];double separation=layoutRevision>=1?0:
                Math.hypot(neighbors[i].seedX()-closest.seedX(),neighbors[i].seedZ()-closest.seedZ());
            double gap=layoutRevision>=1?(distances[i]*distances[i]-nearest*nearest)/settings.cellSize():
                separation==0?0:(distances[i]*distances[i]-nearest*nearest)/separation;
            double t=transitionWidth==0?(distances[i]==nearest?0:1):Math.clamp(gap/transitionWidth,0,1);
            double w=1-t*t*(3-2*t);if(w<=0)continue;
            for(int p=0;p<provinces.size();p++)if(provinces.get(p)==neighbors[i].province()){weights[p]+=w;break;}
            total+=w;
        }
        var result=new ArrayList<ProvinceInfluence>();
        double divideWeight=0;
        if(divideOverlay!=null&&nearestDivide>=0) {
            if(nearestOther<0)divideWeight=1;
            else {
                // Min squared distances are continuous when the winning site
                // changes. A fixed regional metric avoids changing the divisor
                // at junctions, while keeping margins near a kilometer.
                double gap=(distances[nearestOther]*distances[nearestOther]-distances[nearestDivide]*distances[nearestDivide])/settings.cellSize();
                double t=settings.transitionWidth()==0?(gap>0?1:0):Math.clamp(.5+gap/(2*settings.transitionWidth()),0,1);
                divideWeight=t*t*(3-2*t);
            }
        }
        for(i=0;i<weights.length;i++)if(weights[i]>0) {
            double weight=weights[i]/total*(1-compactTotal)*(1-divideWeight);
            if(weight>0)result.add(new ProvinceInfluence(provinces.get(i),weight));
        }
        if(divideWeight>0)result.add(new ProvinceInfluence(divideOverlay,divideWeight*(1-compactTotal)));
        for(i=0;i<compact.length;i++)if(compact[i]>0)result.add(new ProvinceInfluence(provinces.get(i),compact[i]));
        if(layoutRevision>=2) {
            var merged=new LinkedHashMap<ProvinceDefinition,Double>();
            for(var influence:result)merged.merge(influence.province(),influence.weight(),Double::sum);
            result.clear();merged.forEach((province,weight)->result.add(new ProvinceInfluence(province,weight)));
        }
        return interfinger(x,z,result);
    }
    /**
     * Layout 7 interfingering. Each contributing province's weight is scaled by exp(beta*n_p*4w(1-w)),
     * where n_p is that province's own low-frequency field, then renormalised. Pure interiors
     * (a single contributor) are untouched and the result stays continuous, but inside a border
     * band one province's spurs reach into its neighbour while the neighbour's embayments reach
     * back, as real ecotones do. Every downstream engine consumes these same weights, so terrain,
     * ecology, rock and biomes follow one shared set of fingers.
     */
    private List<ProvinceInfluence> interfinger(int x,int z,List<ProvinceInfluence> result) {
        if(layoutRevision>=7&&result.size()>1) {
            double[] scaled=new double[result.size()];double total=0;
            for(int i=0;i<scaled.length;i++) {
                var p=result.get(i);long salt=Hash64.mix(seed^p.province().key().hashCode()*0x9E3779B97F4A7C15L);
                double ox=((salt>>>11)&1023)*.37,oz=((salt>>>32)&1023)*.41;
                // Mostly 600-1,300 block lobes, plus a smaller octave that frays their edges.
                double n=fingers.fbm(x/820.0+ox,z/820.0+oz,3,2.1,.48);
                // The shift fades toward 0 and 1. Compact-support weights have steep log-odds near
                // their band edges; an unfaded shift would push the border there and make a scarp.
                scaled[i]=p.weight()*Math.exp(2.2*n*4*p.weight()*(1-p.weight()));total+=scaled[i];
            }
            var fingered=new ArrayList<ProvinceInfluence>(result.size());
            for(int i=0;i<scaled.length;i++)if(scaled[i]/total>1e-9)fingered.add(new ProvinceInfluence(result.get(i).province(),scaled[i]/total));
            result=fingered;
        }
        result.sort(Comparator.comparingDouble(ProvinceInfluence::weight).reversed());return List.copyOf(result);
    }
    private ProvinceCell cellAt(int x,int z) {
        return cells.get(x,z,unused->{
            double size=settings.cellSize(),range=size*settings.jitter(),margin=(size-range)/2;
            var province=selectProvince(x,z);
            double px=x*size+margin+unit(x,z,1)*range,pz=z*size+margin+unit(x,z,2)*range;
            var terrain=landmarkTerrain.get(province);
            if(terrain!=null) {
                double best=-1,bx=px,bz=pz;
                int search=layoutRevision>=7?900:layoutRevision>=2?450:3600,increment=layoutRevision>=7?225:layoutRevision>=2?150:600;
                double cellMargin=layoutRevision>=7?size*.14:layoutRevision>=2?size*.32:1000;
                for(int dx=-search;dx<=search;dx+=increment)for(int dz=-search;dz<=search;dz+=increment) {
                    double tx=Math.clamp(px+dx,x*size+cellMargin,(x+1)*size-cellMargin),tz=Math.clamp(pz+dz,z*size+cellMargin,(z+1)*size-cellMargin);
                    double h=terrain.sampleAt((int)tx,(int)tz).preciseElevation();
                    if(h>best){best=h;bx=tx;bz=tz;}
                }
                double ax=bx,az=bz;
                for(int dx=-300;dx<=300;dx+=150)for(int dz=-300;dz<=300;dz+=150) {
                    double tx=Math.clamp(ax+dx,x*size+cellMargin,(x+1)*size-cellMargin),tz=Math.clamp(az+dz,z*size+cellMargin,(z+1)*size-cellMargin);
                    double h=terrain.sampleAt((int)tx,(int)tz).preciseElevation();if(h>best){best=h;bx=tx;bz=tz;}
                }
                px=bx;pz=bz;
            }
            return new ProvinceCell(x,z,px,pz,province);
        });
    }
    public ProvinceCell regionalSiteAt(int x,int z){return cellAt(x,z);}
    // Future adjacency preferences can replace assignment without altering the sampling contract.
    private ProvinceDefinition selectProvince(int x,int z) {
        var chosen=selectProvinceBeforeMerge(x,z);
        if(layoutRevision>=10&&mergedMountains!=null)return selectFrequentMountains(x,z,chosen);
        // Layout 9: Granite Highlands and Cascade Wilderness are merged into the one mountain
        // province. Mountains come in blocks of 3x3 cells (about 6,700 blocks across), so a
        // real range at 1/6 scale fits inside its region; other cells keep the older pattern
        // with any mountain pick swapped for a lowland province.
        if(layoutRevision>=9&&mergedMountains!=null) {
            if(mountainCell(x,z))return mergedMountains;
            if(!lowlands.isEmpty()&&isMountain(chosen))
                return lowlands.get((int)Math.floorMod(hash(x,z,0x4c4f574cL),(long)lowlands.size()));
        }
        return chosen;
    }
    // ---- Layout 10: frequent mountains and warm regions --------------------------------------
    /**
     * Layout 10 groups cells into 4x4 "super cells" (about 9,000 blocks). In temperate country most
     * super cells hold one 3x3 mountain block at a seeded corner, so ranges sit roughly 3,000 to
     * 7,000 blocks apart with lowland corridors between them. A broad warm-zone field instead makes
     * whole clusters of super cells into warm country: tropical islands and red desert, whose only
     * mountains are Red Canyon's own desert ranges.
     */
    public static final int SUPER_CELL=4;
    public static final double TEMPERATE_MOUNTAIN_CHANCE=.72,WARM_THRESHOLD=.17;
    private List<ProvinceDefinition> warmProvinces=List.of(),temperateLowlands=List.of();
    private ProvinceDefinition plains;
    private final BoundedCache<int[]> superCells=new BoundedCache<>(1024);
    private static boolean warmStyle(ProvinceDefinition p) {
        var style=p.terrain().style();
        return style==com.owenbard.backcountry_wilds.terrain.TerrainStyle.TROPICAL_ARCHIPELAGO
            ||style==com.owenbard.backcountry_wilds.terrain.TerrainStyle.SANDSTONE_PLATEAUS;
    }
    /** The broad warm-zone field, in super-cell units; above the threshold is warm country. */
    public double warmthAt(double sx,double sz) {
        return organic.sample(sx/2.6+41.3,sz/2.6-27.9)+.35*organic.sample(sx/1.1-3.7,sz/1.1+12.2);
    }
    /**
     * Whether one province cell is warm country. The broad field is read at the cell's own
     * position plus a cell-scale ripple, so warm regions have ragged, organic outlines instead
     * of following the square super-cell grid.
     */
    public boolean warmCell(int gx,int gz) {
        if(layoutRevision<10||warmProvinces.isEmpty())return false;
        double sx=(gx+.5)/SUPER_CELL,sz=(gz+.5)/SUPER_CELL;
        return warmthAt(sx,sz)+.10*organic.sample(gx/1.3+57.1,gz/1.3-33.8)>WARM_THRESHOLD;
    }
    /**
     * Layout 11: snowy country. The coldest part of the same broad warmth field becomes snowy
     * versions of the temperate provinces (forest, plains, rainforest, uplands and mountains),
     * in regions thousands of blocks across. Warm country needs the field above WARM_THRESHOLD
     * and snow needs it below COLD_THRESHOLD, so at least a few thousand blocks of ordinary
     * temperate land always lie between a snowfield and a desert or island.
     */
    public static final double COLD_THRESHOLD=-.28;
    /** How far below the cold threshold a column is, in field units; above zero is snowy country. */
    public double snowinessAt(int x,int z) {
        if(layoutRevision<11||warmProvinces.isEmpty())return -1;
        double cell=settings.cellSize()*SUPER_CELL;
        double sx=x/cell,sz=z/cell;
        // The same ripple scale as warmCell, continuous in blocks, plus a finer fray for the edge.
        double ripple=.10*organic.sample(x/(settings.cellSize()*1.3)+57.1,z/(settings.cellSize()*1.3)-33.8)
            +.035*organic.sample(x/420.0-14.2,z/420.0+3.9);
        return COLD_THRESHOLD-(warmthAt(sx,sz)+ripple);
    }
    public boolean snowyAt(int x,int z){return snowinessAt(x,z)>0;}
    /** The broad warm-zone field read at a block (layout 10 and later). */
    public double warmthAtBlock(int x,int z){double cell=settings.cellSize()*SUPER_CELL;return warmthAt(x/cell,z/cell);}
    /** {warm 0/1, mountain block 0/1, block offset x, block offset z} for one super cell. */
    private int[] superCell(int sx,int sz) {
        return superCells.get(sx,sz,key->{
            boolean warm=!warmProvinces.isEmpty()&&warmthAt(sx+.5,sz+.5)>WARM_THRESHOLD;
            boolean mountains=!warm&&unit(sx,sz,0x4d4f554e3130L)<TEMPERATE_MOUNTAIN_CHANCE;
            long h=hash(sx,sz,0x4f4646534554L);
            return new int[]{warm?1:0,mountains?1:0,(int)(h&1),(int)((h>>>1)&1)};
        });
    }
    /** Whether a super cell is warm country (layout 10). */
    public boolean warmSuperCell(int sx,int sz){return layoutRevision>=10&&superCell(sx,sz)[0]==1;}
    private ProvinceDefinition selectFrequentMountains(int x,int z,ProvinceDefinition chosen) {
        int sx=Math.floorDiv(x,SUPER_CELL),sz=Math.floorDiv(z,SUPER_CELL);
        var cell=superCell(sx,sz);
        if(warmCell(x,z)) {
            // Warm country: a second broad field splits it into islands and desert, each in
            // irregular stretches several thousand blocks across.
            double mix=organic.sample(x/2.1+11.1,z/2.1-5.5)+.3*organic.sample(x/.9-8.2,z/.9+2.6);
            int index=(int)Math.clamp((mix*.85+.5)*warmProvinces.size(),0,warmProvinces.size()-1);
            return warmProvinces.get(index);
        }
        if(cell[1]==1) {
            int lx=x-sx*SUPER_CELL-cell[2],lz=z-sz*SUPER_CELL-cell[3];
            if(lx>=0&&lx<MOUNTAIN_BLOCK&&lz>=0&&lz<MOUNTAIN_BLOCK)return mergedMountains;
        }
        if(temperateLowlands.isEmpty())return chosen;
        if(layoutRevision>=12&&plains!=null) {
            // Layout 12: open basins. Lowland cells between mountain blocks often become plains, so
            // a common view is a broad low plain with ranges standing round it.
            int near=0;
            for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)if((dx!=0||dz!=0)&&mountainCell(x+dx,z+dz))near++;
            double chance=near>=3?.72:near>=1?.42:.22;
            if(unit(x,z,0x504c41494e53L)<chance)return plains;
        }
        if(!isMountain(chosen)&&!warmStyle(chosen))return chosen;
        return temperateLowlands.get((int)Math.floorMod(hash(x,z,0x4c4f574cL),(long)temperateLowlands.size()));
    }
    /**
     * The cell a true-scale range is anchored on: the middle cell of a mountain block. Layout 9
     * blocks tile the grid in threes; layout 10 blocks sit at a seeded corner of each super cell.
     */
    public boolean rangeAnchorCell(int gx,int gz) {
        if(layoutRevision>=10) {
            int sx=Math.floorDiv(gx,SUPER_CELL),sz=Math.floorDiv(gz,SUPER_CELL);
            var cell=superCell(sx,sz);
            return cell[1]==1&&gx==sx*SUPER_CELL+cell[2]+1&&gz==sz*SUPER_CELL+cell[3]+1&&!warmCell(gx,gz);
        }
        return Math.floorMod(gx,MOUNTAIN_BLOCK)==MOUNTAIN_BLOCK/2&&Math.floorMod(gz,MOUNTAIN_BLOCK)==MOUNTAIN_BLOCK/2;
    }
    /** Lattice coordinates of the mountain block holding an anchor, for template rotation. */
    public int[] mountainBlockKey(int gx,int gz) {
        int b=layoutRevision>=10?SUPER_CELL:MOUNTAIN_BLOCK;
        return new int[]{Math.floorDiv(gx,b),Math.floorDiv(gz,b)};
    }

    /** Layout 9: about a quarter of the 3x3 cell blocks are mountains. */
    public static final double MOUNTAIN_SHARE=.25;
    public static final int MOUNTAIN_BLOCK=3;
    public boolean mountainBlock(int bx,int bz){return unit(bx,bz,0x4d4f554e54L)<MOUNTAIN_SHARE;}
    /** Whether a cell lies in a layout 9 mountain block. */
    /** Layout 13: 1 in open lowland, falling to 0 toward mountain cells, bilinear across the cell grid. */
    private double lowlandReach(int x,int z) {
        double fx=x/(double)settings.cellSize()-.5,fz=z/(double)settings.cellSize()-.5;
        int gx=(int)Math.floor(fx),gz=(int)Math.floor(fz);double u=fx-gx,v=fz-gz;
        double a=mountainCell(gx,gz)?0:1,b=mountainCell(gx+1,gz)?0:1,c=mountainCell(gx,gz+1)?0:1,d=mountainCell(gx+1,gz+1)?0:1;
        u=u*u*(3-2*u);v=v*v*(3-2*v);
        return (a*(1-u)+b*u)*(1-v)+(c*(1-u)+d*u)*v;
    }
    public boolean mountainCell(int gx,int gz){
        if(layoutRevision>=10){int sx=Math.floorDiv(gx,SUPER_CELL),sz=Math.floorDiv(gz,SUPER_CELL);var c=superCell(sx,sz);
            int lx=gx-sx*SUPER_CELL-c[2],lz=gz-sz*SUPER_CELL-c[3];return c[1]==1&&lx>=0&&lx<MOUNTAIN_BLOCK&&lz>=0&&lz<MOUNTAIN_BLOCK&&!warmCell(gx,gz);}
        return mountainBlock(Math.floorDiv(gx,MOUNTAIN_BLOCK),Math.floorDiv(gz,MOUNTAIN_BLOCK));}
    private static boolean isMountain(ProvinceDefinition p) {
        var style=p.terrain().style();
        return style==com.owenbard.backcountry_wilds.terrain.TerrainStyle.GRANITE_MOUNTAINS
            ||style==com.owenbard.backcountry_wilds.terrain.TerrainStyle.CASCADE_MOUNTAINS
            ||style==com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_DIVIDE;
    }
    private List<ProvinceDefinition> lowlands=List.of();
    /** The province that absorbs the other mountain provinces from layout 9, or null. */
    private ProvinceDefinition mergedMountains() {
        return provinces.stream().filter(p->p.terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_DIVIDE).findFirst().orElse(null);
    }
    private ProvinceDefinition mergedMountains;
    /** Whether a province can appear at all in this layout (merged provinces never do). */
    public boolean inUse(ProvinceDefinition province) {
        if(layoutRevision<9||mergedMountains==null)return true;
        var style=province.terrain().style();
        return style!=com.owenbard.backcountry_wilds.terrain.TerrainStyle.GRANITE_MOUNTAINS&&style!=com.owenbard.backcountry_wilds.terrain.TerrainStyle.CASCADE_MOUNTAINS;
    }
    private ProvinceDefinition selectProvinceBeforeMerge(int x,int z) {
        if(layoutRevision>=8) {
            int local=Math.floorMod(x,2);
            int slot=Math.floorMod(Math.floorDiv(x,2)+3*z+(int)(Hash64.mix(seed)&15),neighborPairs.size()+wildsFamilies.size());
            if(slot<neighborPairs.size())return neighborPairs.get(slot).get(local);
            return wildsFamilies.get(Math.floorMod(slot-neighborPairs.size()+local*3,wildsFamilies.size()));
        }
        if(layoutRevision>=6&&broad.stream().anyMatch(p->p.terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.ANCIENT_RAINFOREST)) {
            var rain=broad.stream().filter(p->p.terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.ANCIENT_RAINFOREST).findFirst().orElseThrow();
            var cascade=broad.stream().filter(p->p.terrain().style()==com.owenbard.backcountry_wilds.terrain.TerrainStyle.CASCADE_MOUNTAINS).findFirst().orElse(null);
            var families=broad.stream().filter(p->p!=rain&&p!=cascade).toList();
            int slot=Math.floorMod(Math.floorDiv(x,2)+z*3,families.size()+1);
            if(slot==families.size())return Math.floorMod(x,2)==0||cascade==null?rain:cascade;
            return families.get(Math.floorMod(slot+Math.floorMod(x,2),families.size()));
        }
        if(layoutRevision>=2&&!broad.isEmpty()) {
            // A seeded identity permutation with distinct cardinal/diagonal neighbors for 4+ families.
            // Site jitter and global warping supply irregular geography; assignment never consults chunks.
            return broad.get(Math.floorMod(x+z*Math.max(1,broad.size()/2),broad.size()));
        }
        if(layoutRevision==1&&!broad.isEmpty()) {
            // Adjacent rows/columns use different broad provinces, preventing
            // repeated ordinary forest regions from merging into a huge approach.
            return broad.get(Math.floorMod(x+Math.floorDiv(x,5)+z+Math.floorDiv(z,3),broad.size()));
        }
        ProvinceDefinition winner=null;long best=Long.MIN_VALUE;
        for(var p:provinces) {
            if(p.placement().compact()||p==divideOverlay)continue;
            long score=hash(x,z,3^Hash64.mix(p.key().hashCode()));
            if(winner==null||score>best){winner=p;best=score;}
        }
        return winner;
    }
    private double unit(int x,int z,long purpose){return (hash(x,z,purpose)>>>11)*0x1.0p-53;}
    private long hash(int x,int z,long purpose) {
        long h=Hash64.mix(seed^x*0x9E3779B97F4A7C15L);h=Hash64.mix(h^z*0xC2B2AE3D27D4EB4FL);
        return Hash64.mix(h^purpose*0x165667B19E3779F9L);
    }
}
