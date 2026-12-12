package com.owenbard.backcountry_wilds.environment.detail;

import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.core.noise.GradientNoise;
import com.owenbard.backcountry_wilds.core.noise.Hash64;
import java.util.*;
import java.util.function.BiFunction;

/** Globally anchored jitter + stable local priority. No neighbor chunks or mutable random source. */
public final class DetailCandidatePlanner {
    public static final int CELL = 32, MAX_REACH = 48;
    public record Candidate(int cellX, int cellZ, int x, int z, long salt, DetailPiece piece,
                            DetailTransform transform, DetailPlacementContext context, String rejection) {
        public boolean accepted() { return piece != null && rejection.isEmpty(); }
        public boolean intersects(int minX,int minZ,int maxX,int maxZ) {
            int r = piece == null ? 0 : piece.reach();
            return x+r>=minX && x-r<=maxX && z+r>=minZ && z-r<=maxZ;
        }
    }
    private final boolean smallStones;
    private final long seed;
    private final DetailPieceRegistry library;
    private final BiFunction<Integer,Integer,DetailPlacementContext> sampler;
    private final GradientNoise clusters;
    private final int maximumReach,maximumSpacing;
    private final BoundedCache<Candidate> raw = new BoundedCache<>(2048), spaced = new BoundedCache<>(2048);
    public DetailCandidatePlanner(long seed, DetailPieceRegistry library, BiFunction<Integer,Integer,DetailPlacementContext> sampler) {
        this(seed,library,sampler,false);
    }
    public DetailCandidatePlanner(long seed, DetailPieceRegistry library, BiFunction<Integer,Integer,DetailPlacementContext> sampler,boolean smallStones) {
        this.smallStones=smallStones;
        this.seed=seed; this.library=library; this.sampler=sampler; clusters=new GradientNoise(seed^0x444554434c5553L);
        maximumReach=library.pieces().stream().mapToInt(DetailPiece::reach).max().orElse(0);
        maximumSpacing=library.pieces().stream().mapToInt(DetailPiece::minimumSpacing).max().orElse(0);
    }
    public static double unit(long hash) { return (hash >>> 11) * 0x1.0p-53; }
    private long hash(int x,int z) { return Hash64.mix(seed ^ x*0x9e3779b97f4a7c15L ^ z*0xc2b2ae3d27d4eb4fL ^ 0x44455441494cL); }
    public double regionalDensityAt(int x,int z) {
        return Math.clamp(.58+clusters.fbm(x/220.0+17.3,z/220.0-5.9,3,2,.45)*1.15,.12,1.1);
    }
    private Candidate rawAt(int gx,int gz) { return raw.get(gx,gz,k->create(gx,gz)); }
    private Candidate create(int gx,int gz) {
        long h=hash(gx,gz); int x=gx*CELL+(int)((h>>>8)%CELL), z=gz*CELL+(int)((h>>>18)%CELL);
        var c=sampler.apply(x,z);
        double density=c.provinceWeights().entrySet().stream().mapToDouble(e->{var p=library.profiles().get(e.getKey());return p==null?0:e.getValue()*p.density();}).sum();
        var eligible=library.pieces().stream().filter(p->c.rejection(p).isEmpty()&&library.poolWeight(p,c.provinceWeights())>0).toList();
        if (eligible.isEmpty()) return new Candidate(gx,gz,x,z,h,null,null,c,c.wet()?"fluid column":"no suitable pool");
        double total=eligible.stream().mapToDouble(p->p.weight()*library.poolWeight(p,c.provinceWeights())*c.affinity(p)).sum();
        double choice=unit(Hash64.mix(h+13))*total; DetailPiece selected=eligible.getLast();
        for(var p:eligible) { choice-=p.weight()*library.poolWeight(p,c.provinceWeights())*c.affinity(p); if(choice<=0){selected=p;break;} }
        int rotation=(int)((h>>>34)&3);
        if(selected.anchor()==DetailPiece.Anchor.SLOPE || selected.anchor()==DetailPiece.Anchor.CLIFF_BASE || selected.anchor()==DetailPiece.Anchor.ALPINE_SLOPE || selected.anchor()==DetailPiece.Anchor.STREAM_BANK) {
            if(Math.abs(c.flowX())+Math.abs(c.flowZ())>.01)
                rotation=Math.abs(c.flowX())>=Math.abs(c.flowZ())?(c.flowX()>=0?0:2):(c.flowZ()>=0?1:3);
        }
        int burial=selected.minBurial()+(int)((h>>>40)%(selected.maxBurial()-selected.minBurial()+1));
        var transform=new DetailTransform(rotation,selected.mirror()&&(h&1)!=0,burial);
        double budget=scaleBudget(selected.scale());
        if(smallStones&&(selected.category()==DetailPiece.Category.BOULDER||selected.category()==DetailPiece.Category.TALUS||selected.category()==DetailPiece.Category.ALPINE)) {
            double mountain=c.provinceWeights().getOrDefault("granite_highlands",0.0)+c.provinceWeights().getOrDefault("northern_divide",0.0)+c.provinceWeights().getOrDefault("tropical_archipelago",0.0);
            mountain*=Math.clamp((c.y()-110)/185.0,0,1)*(.25+.75*c.exposure());
            budget*=SmallStone.densityFactor(c.slope(),mountain,c.bank());
        }
        String reason=unit(Hash64.mix(h+31))>density*regionalDensityAt(x,z)*selected.rarity()*budget?"regional density / scale budget":"";
        return new Candidate(gx,gz,x,z,h,selected,transform,c,reason);
    }
    public Candidate inspectCell(int gx,int gz) { return spaced.get(gx,gz,k->{
        var candidate=rawAt(gx,gz); if(!candidate.accepted()) return candidate;
        // Broad rare fields still use only bounded local priorities, with no recursive acceptance.
        int maximum=Math.max(maximumSpacing,candidate.piece().reach()+maximumReach+2);
        int radius=(maximum-1)/CELL+1;
        for(int dx=-radius;dx<=radius;dx++) for(int dz=-radius;dz<=radius;dz++) {
            if(dx==0&&dz==0)continue;
            long salt=hash(gx+dx,gz+dz);
            if(Long.compareUnsigned(salt,candidate.salt())>=0)continue;
            int ox=(gx+dx)*CELL+(int)((salt>>>8)%CELL),oz=(gz+dz)*CELL+(int)((salt>>>18)%CELL);
            long ax=(long)candidate.x()-ox,az=(long)candidate.z()-oz;
            if(ax*ax+az*az>=(long)maximum*maximum)continue;
            var other=rawAt(gx+dx,gz+dz); if(!other.accepted())continue;
            int distance=Math.max(Math.max(candidate.piece().minimumSpacing(),other.piece().minimumSpacing()),candidate.piece().reach()+other.piece().reach()+2);
            long x=(long)candidate.x()-other.x(),z=(long)candidate.z()-other.z();
            if(x*x+z*z<(long)distance*distance && Long.compareUnsigned(other.salt(),candidate.salt())<0)
                return new Candidate(gx,gz,candidate.x(),candidate.z(),candidate.salt(),candidate.piece(),candidate.transform(),candidate.context(),"spacing priority");
        }
        return candidate;
    }); }
    public static double scaleBudget(DetailPiece.Scale scale) {
        return switch(scale){case MICRO->1;case SMALL->.9;case MEDIUM->.65;case LARGE->.18;};
    }
    public List<Candidate> candidates(int minX,int minZ,int maxX,int maxZ) {
        if(maxX<minX||maxZ<minZ||(long)maxX-minX>512||(long)maxZ-minZ>512)throw new IllegalArgumentException("Detail inspection bounds must be <=513 blocks");
        var out=new ArrayList<Candidate>();
        for(int gx=Math.floorDiv(minX-maximumReach,CELL);gx<=Math.floorDiv(maxX+maximumReach,CELL);gx++)
            for(int gz=Math.floorDiv(minZ-maximumReach,CELL);gz<=Math.floorDiv(maxZ+maximumReach,CELL);gz++) {
                var c=inspectCell(gx,gz);if(c.accepted()&&c.intersects(minX,minZ,maxX,maxZ))out.add(c);
            }
        return List.copyOf(out);
    }
}
