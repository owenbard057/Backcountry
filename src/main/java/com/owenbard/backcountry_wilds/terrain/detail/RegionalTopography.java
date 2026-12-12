package com.owenbard.backcountry_wilds.terrain.detail;

import com.owenbard.backcountry_wilds.core.RegionalCache;
import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.core.noise.Hash64;
import java.util.*;

/** Global drainage graph. Cache pages never own or truncate the contributing catchment. */
public final class RegionalTopography {
    public static final int STEP=64,HORIZON=16;
    public record Node(int gx,int gz,int x,int z,double height) {}
    public record Link(Node start,Node end,boolean sink) {}
    public record Metrics(double slope,double gradientX,double gradientZ,double curvature,double ridge,double valley) {}
    public record Drainage(double distance,double width,double accumulation,double grade,double flowX,double flowZ,
        double channel,double valley,boolean sink,double erosionPotential,double gullyPotential,double receivingFlow) {}
    private record Reach(Link link,int accumulation,double width,double valleyWidth,double contribution) {}
    private final long seed;
    private final BaseTopography base;
    private final boolean breachTiny;
    private final RegionalCache<Node> rawNodes;
    private final RegionalCache<Node> nodes=new RegionalCache<>(32768);
    private final RegionalCache<Link> links=new RegionalCache<>(32768);
    private final List<RegionalCache<Integer>> runoff=new ArrayList<>();
    private final RegionalCache<List<Reach>> reaches=new RegionalCache<>(4096);
    private final RegionalCache<Metrics> metrics=new RegionalCache<>(8192);
    public RegionalTopography(long seed,BaseTopography base) {
        this(seed,base,false);
    }
    /** Opt-in correction of shallow, one-cell sampling pits; flat reservoir planes remain intact. */
    public RegionalTopography(long seed,BaseTopography base,boolean breachTiny) {
        this.seed=seed;this.base=Objects.requireNonNull(base);
        this.breachTiny=breachTiny;
        this.rawNodes=breachTiny?new RegionalCache<>(32768):null;
        for(int i=0;i<=HORIZON;i++)runoff.add(new RegionalCache<>(8192));
    }
    public Node nodeAt(int gx,int gz) {
        return nodes.get(gx,gz,k->breachTiny?breachTinyPit(rawNodeAt(gx,gz)):rawNode(gx,gz));
    }
    private Node rawNodeAt(int gx,int gz) {
        return rawNodes.get(gx,gz,k->rawNode(gx,gz));
    }
    private Node rawNode(int gx,int gz) {
            long h=Hash64.mix(seed^((long)gx<<32)^(gz&0xffffffffL)^0x544f504fL);
            // Wider, independent jitter prevents repeated 64-block combs along long valleys.
            // Sites remain inside their own cell's central 40-block footprint.
            int x=gx*STEP+(int)(h&255)*41/256-20,z=gz*STEP+(int)((h>>>8)&255)*41/256-20;
            // Low-resolution drainage must see regional slopes rather than every existing
            // fracture. A fixed world-space stencil smooths H0 without page-edge simulation.
            // A separable binomial stencil reads the regional slope beneath old face noise.
            // It is fixed in world coordinates, so no tile border or neighbor build is needed.
            int[] weights={1,4,6,4,1};double height=0;
            for(int iz=-2;iz<=2;iz++)for(int ix=-2;ix<=2;ix++)
                height+=base.heightAt(x+ix*96,z+iz*96)*weights[ix+2]*weights[iz+2]/256.0;
            if(!Double.isFinite(height))throw new IllegalArgumentException("Non-finite base topography");
            return new Node(gx,gz,x,z,height);
    }
    private Node breachTinyPit(Node center) {
        Node spill=null;double closest=Double.MAX_VALUE;
        for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++) {
            if(dx==0&&dz==0)continue;
            var n=rawNodeAt(center.gx()+dx,center.gz()+dz);
            // Equal neighbors also preserve flat lakes and ocean reservoir planes.
            if(n.height()<=center.height())return center;
            double distance=Math.hypot(n.x()-center.x(),n.z()-center.z());
            if(spill==null||n.height()<spill.height()||(n.height()==spill.height()&&distance<closest)) {
                spill=n;closest=distance;
            }
        }
        if(spill.height()-center.height()>3)return center;
        // A bounded two-step raw outlet distinguishes a sampling pit from a real basin.
        // Read only raw potentials: corrected nodes must never recursively depend on each other.
        boolean escapes=false;
        for(int dz=-1;dz<=1&&!escapes;dz++)for(int dx=-1;dx<=1;dx++) {
            if(dx==0&&dz==0)continue;
            int gx=spill.gx()+dx,gz=spill.gz()+dz;
            if(gx==center.gx()&&gz==center.gz())continue;
            var outlet=rawNodeAt(gx,gz);
            if(outlet.height()<center.height()&&hasLowerRawNeighbor(outlet)){escapes=true;break;}
        }
        if(!escapes)return center;
        // Every immediate neighbor has the original center as a lower raw neighbor, so
        // none can itself be corrected. This creates a strict, globally stable downhill edge.
        return new Node(center.gx(),center.gz(),center.x(),center.z(),Math.nextUp(spill.height()));
    }
    private boolean hasLowerRawNeighbor(Node node) {
        for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++) {
            if(dx==0&&dz==0)continue;
            if(rawNodeAt(node.gx()+dx,node.gz()+dz).height()<node.height())return true;
        }
        return false;
    }
    public Link linkAt(int gx,int gz) {
        return links.get(gx,gz,k->{
            var start=nodeAt(gx,gz);Node best=start;double drop=0;
            for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++) {
                if(dx==0&&dz==0)continue;var n=nodeAt(gx+dx,gz+dz);
                double fall=(start.height()-n.height())/Math.hypot(n.x()-start.x(),n.z()-start.z());
                if(fall>drop){drop=fall;best=n;}
            }
            return new Link(start,best,best==start);
        });
    }
    public int accumulationAt(int gx,int gz){return accumulation(gx,gz,HORIZON);}
    /** Continuous regional rock reference, avoiding inherited one-block ledge jumps. */
    public double regionalHeightAt(int x,int z) {
        int gx=Math.floorDiv(x,STEP),gz=Math.floorDiv(z,STEP);
        double tx=Math.floorMod(x,STEP)/(double)STEP,tz=Math.floorMod(z,STEP)/(double)STEP;
        return bilinear(nodeAt(gx,gz).height(),nodeAt(gx+1,gz).height(),nodeAt(gx,gz+1).height(),nodeAt(gx+1,gz+1).height(),tx,tz);
    }
    private int accumulation(int gx,int gz,int depth) {
        if(depth==0)return 1;
        return runoff.get(depth).get(gx,gz,k->{
            int sum=1;
            for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++) {
                if(dx==0&&dz==0)continue;var link=linkAt(gx+dx,gz+dz);
                if(!link.sink()&&link.end().gx()==gx&&link.end().gz()==gz)sum+=accumulation(gx+dx,gz+dz,depth-1);
                if(sum>=256)return 256;
            }
            return sum;
        });
    }
    public Metrics metricsAt(int x,int z) {
        int gx=Math.floorDiv(x,STEP),gz=Math.floorDiv(z,STEP);
        double tx=Math.floorMod(x,STEP)/(double)STEP,tz=Math.floorMod(z,STEP)/(double)STEP;
        var a=metricsNode(gx,gz);var b=metricsNode(gx+1,gz);var c=metricsNode(gx,gz+1);var d=metricsNode(gx+1,gz+1);
        double dx=bilinear(a.gradientX,b.gradientX,c.gradientX,d.gradientX,tx,tz),dz=bilinear(a.gradientZ,b.gradientZ,c.gradientZ,d.gradientZ,tx,tz);
        double curvature=bilinear(a.curvature,b.curvature,c.curvature,d.curvature,tx,tz);
        return new Metrics(Math.hypot(dx,dz),dx,dz,curvature,smooth(-curvature*20),smooth(curvature*20));
    }
    private Metrics metricsNode(int gx,int gz) {
        return metrics.get(gx,gz,k->{
            int x=gx*STEP,z=gz*STEP;double h=base.heightAt(x,z),left=base.heightAt(x-STEP,z),right=base.heightAt(x+STEP,z),
                north=base.heightAt(x,z-STEP),south=base.heightAt(x,z+STEP);
            double dx=(right-left)/(2*STEP),dz=(south-north)/(2*STEP),curve=(left+right+north+south-4*h)/(STEP*(double)STEP);
            return new Metrics(Math.hypot(dx,dz),dx,dz,curve,smooth(-curve*20),smooth(curve*20));
        });
    }
    public Drainage sampleAt(int x,int z) {
        int gx=Math.floorDiv(x,STEP),gz=Math.floorDiv(z,STEP);
        var nearby=reaches.get(gx,gz,k->{
            var list=new ArrayList<Reach>();
            for(int dz=-2;dz<=3;dz++)for(int dx=-2;dx<=3;dx++) {
                var link=linkAt(gx+dx,gz+dz);if(!link.sink()) {
                    int accumulation=accumulationAt(gx+dx,gz+dz);
                    list.add(new Reach(link,accumulation,8+Math.sqrt(accumulation)*.9,12+Math.sqrt(accumulation)*3,
                        smooth((Math.log1p(accumulation)-Math.log(5))/(Math.log(65)-Math.log(5)))));
                }
            }
            return List.copyOf(list);
        });
        Drainage best=new Drainage(Double.MAX_VALUE,0,0,base.heightAt(x,z),0,0,0,0,true,0,0,0);double score=Double.MAX_VALUE;
        double channels=0,valleys=0,erosion=0,gully=0,receiving=0;
        for(var reach:nearby) {
            var a=reach.link.start();var b=reach.link.end();double vx=b.x()-a.x(),vz=b.z()-a.z(),length=Math.hypot(vx,vz);
            double t=Math.clamp(((x-a.x())*vx+(z-a.z())*vz)/(length*length),0,1);
            double distance=Math.hypot(x-a.x()-vx*t,z-a.z()-vz*t);
            // Deep gullies need shoulders wide enough to descend naturally rather than
            // cutting near-vertical one-block slots through every converging slope.
            double width=reach.width;
            double grade=a.height()+(b.height()-a.height())*t;
            double valleyWidth=reach.valleyWidth;
            double contribution=reach.contribution;
            // Outside a reach's support, or without convergence, all combined shaping
            // potentials are exactly zero. Closest-reach diagnostics still evaluate below.
            double channel=contribution>0&&distance<valleyWidth?1-smooth(distance/width):0;
            double valley=contribution>0&&distance<valleyWidth?1-smooth(distance/valleyWidth):0;
            // Single-cell runoff does not carve noise-sized pits. Organize visible relief
            // around converging tributaries before opening the strongest valley envelopes.
            // Unconverged headwaters are not broad valley floors. Let resistant spurs
            // survive between real tributaries instead of masking the entire mountain.
            channels=Math.max(channels,channel*contribution);valleys=Math.max(valleys,valley*contribution);
            erosion=Math.max(erosion,contribution*contribution*valley);gully=Math.max(gully,contribution*channel);
            receiving=Math.max(receiving,contribution*valley);
            double candidate=distance/Math.max(4,valleyWidth);
            if(candidate<score){score=candidate;best=new Drainage(distance,width,reach.accumulation,grade,vx/length,vz/length,channel,valley,false,0,0,0);}
        }
        // Continuous envelopes survive a change of closest reach. Its discrete accumulation
        // and direction remain diagnostics; they must never select a discontinuous terrain cut.
        return new Drainage(best.distance,best.width,best.accumulation,best.grade,best.flowX,best.flowZ,
            channels,valleys,best.sink,erosion,gully,receiving);
    }
    private static double bilinear(double a,double b,double c,double d,double tx,double tz){return (a+(b-a)*tx)*(1-tz)+(c+(d-c)*tx)*tz;}
    private static double smooth(double t){t=Math.clamp(t,0,1);return t*t*(3-2*t);}
}
