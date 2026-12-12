package com.owenbard.backcountry_wilds.terrain.engine;

import com.owenbard.backcountry_wilds.core.RegionalCache;
import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.core.noise.GradientNoise;
import com.owenbard.backcountry_wilds.core.noise.Hash64;
import com.owenbard.backcountry_wilds.terrain.landforms.TopoTemplates;
import java.util.List;
import java.util.function.ToDoubleBiFunction;

/**
 * Terrain 17: real places of the Colorado Plateau and the Basin and Range laid into Red Canyon
 * Country. Each feature takes its layout from a template built from real elevation data
 * ({@link TopoTemplates#canyons()}): canyons (Grand Canyon, Zion, Canyonlands and others) replace
 * the procedural ground, butte fields (Monument Valley and others) rise from a levelled plain, and
 * desert ranges (Spring Mountains, Henry Mountains and others) are added on top, well below the
 * height of real mountain ranges.
 */
final class RedCanyonTopography {
    enum Kind { CANYON,BUTTE,DESERT }

    record Feature(TopoTemplates.Template template,Kind kind,double cx,double cz,double cos,double sin,
                   double scale,boolean mirror,double floor,double depth,double plain) {
        boolean present(){return template!=null;}
    }
    private static final Feature NONE=new Feature(null,null,0,0,1,0,1,false,0,0,0);

    /** What the features at one column contribute. Weights are 0..1. */
    record Effect(double canyonWeight,double canyonHeight,double canyonField,double wall,double floor,
                  double flatten,double plain,double add,double butte,double desert,String id) {
        boolean present(){return canyonWeight>0||flatten>0||add>0;}
    }
    static final Effect NO_EFFECT=new Effect(0,0,0,0,0,0,0,0,0,0,null);

    static final int CELL=2600;
    static final double OCCUPANCY=.62,PROVINCE_GATE=.8;
    /** The three places asked for by name come up twice as often as the rest. */
    private static final List<String> FEATURED=List.of("canyon_grand_canyon","canyon_zion","butte_monument_valley");

    private final long seed;
    private final boolean stableTemplates;
    private final ToDoubleBiFunction<Integer,Integer> gate,regional;
    private final GradientNoise edge;
    private final RegionalCache<Feature> features=new RegionalCache<>(1024);

    private static final class Selection {
        private static final List<TopoTemplates.Template> TEMPLATES = TopoTemplates.canyons();
        private static final double[] CUMULATIVE = weights();
        /** Terrain 22 rotation order: every place once, the featured three twice. */
        static final List<TopoTemplates.Template> ROTATION_LIST = rotationList();
        private static List<TopoTemplates.Template> rotationList() {
            var list = new java.util.ArrayList<>(TEMPLATES);
            for (var t : TEMPLATES) if (FEATURED.contains(t.id())) list.add(t);
            return List.copyOf(list);
        }

        private static double[] weights() {
            double[] cumulative = new double[TEMPLATES.size()];
            double sum = 0;
            for (int i = 0; i < cumulative.length; i++) {
                sum += FEATURED.contains(TEMPLATES.get(i).id()) ? 2 : 1;
                cumulative[i] = sum;
            }
            for (int i = 0; i < cumulative.length; i++) cumulative[i] /= sum;
            return cumulative;
        }

        private static TopoTemplates.Template at(double pick) {
            int index = 0;
            while (index < CUMULATIVE.length - 1 && CUMULATIVE[index] < pick) index++;
            return TEMPLATES.get(index);
        }
    }

    /**
     * @param gate     Red Canyon Country province influence; a feature is placed only where its
     *                 centre is well inside the province.
     * @param regional the procedural regional surface (without canyons), which sets the rim and
     *                 plain heights of a feature.
     */
    private com.owenbard.backcountry_wilds.core.TemplateRotation rotation;
    /** Terrain 22: neighbouring cells never show the same real place. */
    void rotate(boolean on){rotation=on?new com.owenbard.backcountry_wilds.core.TemplateRotation(seed,0x5245444341L,Selection.ROTATION_LIST.size()):null;}
    RedCanyonTopography(long seed,ToDoubleBiFunction<Integer,Integer> gate,ToDoubleBiFunction<Integer,Integer> regional,boolean stableTemplates) {
        this.seed=seed;this.gate=gate;this.regional=regional;
        this.stableTemplates=stableTemplates;
        edge=new GradientNoise(Hash64.mix(seed^0x52454B01));
    }

    static Kind kindOf(String id) {
        return id.startsWith("butte_")?Kind.BUTTE:id.startsWith("desert_")?Kind.DESERT:Kind.CANYON;
    }

    Feature featureAt(int cellX,int cellZ) {
        return features.get(cellX,cellZ,unused->{
            long salt=hash(cellX,cellZ,71);
            if(unit(salt)>OCCUPANCY)return NONE;
            double cx=cellX*(double)CELL+CELL*.3+unit(Hash64.mix(salt+1))*CELL*.4;
            double cz=cellZ*(double)CELL+CELL*.3+unit(Hash64.mix(salt+2))*CELL*.4;
            if(gate.applyAsDouble((int)cx,(int)cz)<PROVINCE_GATE)return NONE;
            var t=rotation!=null?Selection.ROTATION_LIST.get(rotation.index(cellX,cellZ)):Selection.at(unit(Hash64.mix(salt+3)));
            Kind kind=kindOf(t.id());
            double angle=unit(Hash64.mix(salt+4))*Math.PI*2;
            boolean mirror=unit(Hash64.mix(salt+5))<.5;
            double jitter=unit(Hash64.mix(salt+6));
            // Blocks per cell: about 2,000-2,300 blocks along the long axis.
            double scale=kind==Kind.DESERT?10+jitter*1.2:9.4+jitter*1.4;
            double ground=regional.applyAsDouble((int)cx,(int)cz);
            double depth,floor,plain;
            switch(kind) {
                case CANYON -> {
                    // The rim sits at the regional surface where it can; low country gets a raised plateau.
                    depth=Math.clamp(70+t.reliefMeters()*.075,110,210);
                    plain=Math.max(ground,74+t.canyonRim()*depth);
                    floor=plain-t.canyonRim()*depth;
                }
                case BUTTE -> {
                    depth=Math.clamp(t.reliefMeters()*.3,110,165);
                    plain=Math.clamp(ground-10,88,190);
                    floor=plain;
                }
                default -> {
                    depth=Math.clamp(t.reliefMeters()*.11,150,260);
                    plain=ground;floor=ground;
                }
            }
            return new Feature(t,kind,cx,cz,Math.cos(angle),Math.sin(angle),scale,mirror,floor,depth,plain);
        });
    }

    private boolean softBase;
    void softBase(boolean on){softBase=on;}

    Effect at(int x,int z) {
        int cellX=Math.floorDiv(x,CELL),cellZ=Math.floorDiv(z,CELL);
        double canyonWeight=0,canyonHeight=0,canyonField=0,wall=0,floor=0,flatten=0,plain=0,add=0,butte=0,desert=0;
        String id=null;double strongest=0;
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++) {
            var f=featureAt(cellX+dx,cellZ+dz);
            if(!f.present())continue;
            var t=f.template();
            double ox=x-f.cx(),oz=z-f.cz();
            double half=Math.max(t.width(),t.height())*f.scale()*.75;
            if(Math.abs(ox)>half||Math.abs(oz)>half)continue;
            double hu=(t.width()-1)/2.0,hv=(t.height()-1)/2.0;
            double du=(ox*f.cos()+oz*f.sin())/f.scale(),dv=(-ox*f.sin()+oz*f.cos())/f.scale()*(f.mirror()?-1:1);
            double nu=Math.abs(du)/hu,nv=Math.abs(dv)/hv;
            if(nu>1.02||nv>1.02)continue;
            double u=du+hu,v=dv+hv;
            double d=edgeDistance(x,z,nu,nv,stableTemplates?cellX+dx:cellX,stableTemplates?cellZ+dz:cellZ);
            double r=t.relief(u,v);
            switch(f.kind()) {
                case CANYON -> {
                    double window=1-smooth((d-.66)/.30);
                    if(window<=0)continue;
                    if(window>canyonWeight) {
                        double grade=Math.hypot(t.relief(u+1,v)-t.relief(u-1,v),t.relief(u,v+1)-t.relief(u,v-1))/2*f.depth()/f.scale();
                        canyonWeight=window;
                        // Above the rim level the template's plateau tilt is kept, at half strength.
                        double rim=(f.plain()-f.floor())/f.depth();
                        canyonHeight=r<=rim?f.floor()+r*f.depth():f.plain()+(r-rim)*f.depth()*.5;
                        canyonField=.8*(1-smooth((r-.08)/.5));
                        wall=smooth((grade-.35)/.9);
                        floor=1-smooth((r-.015)/.05);
                    }
                }
                case BUTTE -> {
                    double window=1-smooth((d-.62)/.36);
                    if(window<=0)continue;
                    if(window>flatten){flatten=window;plain=f.plain();}
                    // Buttes and mesas: a curve that stands their sides up as cliffs.
                    double rr=stableTemplates?Math.max(0,r):r;
                    // Terrain 28: the curve eases in from the plain, so small dips in the real ground
                    // round a butte's foot are not stood up into narrow trenches.
                    add+=(softBase&&rr>0?Math.pow(rr,.6)*smooth(rr/.09):Math.pow(rr,.6))*f.depth();
                    butte=Math.max(butte,smooth((r-.05)/.15)*window);
                }
                case DESERT -> {
                    if(r<=0)continue;
                    add+=r*f.depth();
                    desert=Math.max(desert,smooth(r/.2));
                }
            }
            double weight=f.kind()==Kind.DESERT?r:1-d;
            if(weight>strongest){strongest=weight;id=t.id();}
        }
        if(canyonWeight<=0&&flatten<=0&&add<=0)return NO_EFFECT;
        return new Effect(canyonWeight,canyonHeight,canyonField,wall,floor,flatten,plain,add,butte,desert,id);
    }

    /** Canyons whose real floor carries a river or creek. */
    static final java.util.Set<String> RIVERS=java.util.Set.of("canyon_grand_canyon","canyon_zion","canyon_canyonlands","canyon_glen_canyon",
        "canyon_goosenecks","canyon_paria","canyon_capitol_reef","canyon_escalante","canyon_marble","canyon_dead_horse","canyon_havasu");
    private static final double[][] RIVER_RING = riverRing();

    private static double[][] riverRing() {
        double[][] offsets = new double[8][2];
        for (int k = 0; k < offsets.length; k++) {
            double angle = k * Math.PI / 4;
            offsets[k][0] = Math.cos(angle) * 1.5;
            offsets[k][1] = Math.sin(angle) * 1.5;
        }
        return offsets;
    }
    /**
     * Terrain 18: 0..1, how surely a column lies in the river channel of a real canyon that has
     * one. The channel is the template's lowest ground and any inner gorge cut well below the
     * ground about a cell and a half around it.
     */
    double riverAt(int x,int z) {
        int cellX=Math.floorDiv(x,CELL),cellZ=Math.floorDiv(z,CELL);
        double best=0;
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++) {
            var f=featureAt(cellX+dx,cellZ+dz);
            if(!f.present()||f.kind()!=Kind.CANYON||!RIVERS.contains(f.template().id()))continue;
            var t=f.template();
            double ox=x-f.cx(),oz=z-f.cz();
            double hu=(t.width()-1)/2.0,hv=(t.height()-1)/2.0;
            double du=(ox*f.cos()+oz*f.sin())/f.scale(),dv=(-ox*f.sin()+oz*f.cos())/f.scale()*(f.mirror()?-1:1);
            double nu=Math.abs(du)/hu,nv=Math.abs(dv)/hv;
            if(nu>1||nv>1)continue;
            double d=edgeDistance(x,z,nu,nv,cellX+dx,cellZ+dz);
            // Stay inside the part of the window that keeps the real floor.
            double window=1-smooth((d-.55)/.2);
            if(window<=0)continue;
            double u=du+hu,v=dv+hv,r=t.relief(u,v);
            if(r>.3)continue;
            double around=0;
            for (double[] offset : RIVER_RING) around += t.relief(u + offset[0], v + offset[1]);
            double incision=(around/8-r)*f.depth();
            double channel=Math.max(1-smooth((r-.01)/.03),smooth((incision-5)/8));
            best=Math.max(best,channel*window);
        }
        return best;
    }

    private double edgeDistance(int x,int z,double nu,double nv,int cellX,int cellZ) {
        return Math.sqrt(Math.sqrt(nu*nu*nu*nu+nv*nv*nv*nv))
            + edge.fbm(x/520.0+cellX*.31,z/520.0-cellZ*.27,2,2,.5)*.07;
    }

    private long hash(int x,int z,long purpose){return Hash64.mix(seed^x*0x9e3779b97f4a7c15L^z*0xc2b2ae3d27d4eb4fL^purpose);}
    private static double unit(long salt){return (salt>>>11)*0x1.0p-53;}
    private static double smooth(double t){t=Math.clamp(t,0,1);return t*t*(3-2*t);}
}
