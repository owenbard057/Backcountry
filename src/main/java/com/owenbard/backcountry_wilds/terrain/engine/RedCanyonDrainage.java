package com.owenbard.backcountry_wilds.terrain.engine;
import com.owenbard.backcountry_wilds.core.RegionalCache;
import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.core.noise.*;
import java.util.*;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;

/** Cached dendritic dry tributaries anchored to the major canyon's zero contour. */
public final class RedCanyonDrainage {
    public record Branch(double ax,double az,double bx,double bz,double cx,double cz,double dx,double dz,
        double width,double floor,double rise,int order,double[] grade,double[] pathX,double[] pathZ,double minX,double maxX,double minZ,double maxZ) {
        public double x(double t){if(pathX!=null)return curve(pathX,t);double u=1-t;return u*u*u*ax+3*u*u*t*bx+3*u*t*t*cx+t*t*t*dx;}
        public double z(double t){if(pathZ!=null)return curve(pathZ,t);double u=1-t;return u*u*u*az+3*u*u*t*bz+3*u*t*t*cz+t*t*t*dz;}
        public double floorAt(double t){if(grade==null)return floor+rise*Math.pow(t,1.12);int last=grade.length-1;double p=Math.clamp(t,0,1)*last;int i=Math.min(last-1,(int)p);return grade[i]+(grade[i+1]-grade[i])*(p-i);}
        private static double curve(double[] v,double t){double p=Math.clamp(t,0,1)*16;int i=Math.min(15,(int)p);double u=p-i,a=v[Math.max(0,i-1)],b=v[i],c=v[i+1],d=v[Math.min(16,i+2)];return .5*(2*b+(-a+c)*u+(2*a-5*b+4*c-d)*u*u+(-a+3*b-3*c+d)*u*u*u);}
    }
    public record Cut(double height,double strength,int order) {}
    private final long seed;private final GradientNoise field,warp,regional,joints;
    private final BiFunction<Integer,Integer,Double> floor;
    private final BiPredicate<Integer,Integer> parentCanyon;
    private final RegionalCache<List<Branch>> networks=new RegionalCache<>(512);
    private final RegionalCache<List<Branch>> rawNetworks=new RegionalCache<>(512);
    private final RegionalCache<List<Branch>> nearby=new RegionalCache<>(512);
    private static final int CELL=1000;
    public static int cellSize(){return CELL;}
    public RedCanyonDrainage(long seed,BiFunction<Integer,Integer,Double> floor,BiPredicate<Integer,Integer> parentCanyon) {
        this.seed=seed;this.floor=floor;this.parentCanyon=parentCanyon;field=new GradientNoise(Hash64.mix(seed^0x52454403));
        warp=new GradientNoise(Hash64.mix(seed^0x52454404));regional=new GradientNoise(Hash64.mix(seed^0x52454402));
        joints=new GradientNoise(seed^0x45524f53494f4eL);
    }
    public double majorFieldAt(double x,double z) {
        double wx=x+180*warp.sample(x/1700.0+3.4,z/1700.0-9.1),wz=z+180*regional.sample(x/1700.0-4.7,z/1700.0+6.2);
        return field.sample(wx/2900.0+19.1,wz/2900.0-3.8);
    }
    public List<Branch> branchesAt(int cellX,int cellZ) {
        return networks.get(cellX,cellZ,key->{
            List<Branch> raw=rawBranchesAt(cellX,cellZ), candidates=new ArrayList<>(),accepted=new ArrayList<>();
            for(int ix=-3;ix<=3;ix++)for(int iz=-3;iz<=3;iz++)candidates.addAll(rawBranchesAt(cellX+ix,cellZ+iz));
            boolean main=false,ravine=false;
            for(Branch b:raw) {
                boolean parent=b.order==1||(b.order==2?main:main&&ravine);
                boolean valid=parent&&compatible(b,candidates);
                if(b.order==1){main=valid;ravine=false;}else if(b.order==2)ravine=valid;
                if(valid)accepted.add(b);
            }
            return List.copyOf(accepted);
        });
    }
    private boolean compatible(Branch branch,List<Branch> candidates) {
        // Competing catchments must not punch a lower channel through an upstream bed.
        // Reject the incompatible route and its dependent tributaries before any terrain
        // sampling. Raw candidates make this decision independent of cache/query order.
        for(int i=4;i<=104;i++) {
            double t=i/128.0;int x=(int)Math.round(branch.x(t)),z=(int)Math.round(branch.z(t));
            double level=branch.floorAt(t);
            for(Branch other:candidates) {
                if(other==branch||other.floor>=level-2||x<other.minX||x>other.maxX||z<other.minZ||z>other.maxZ)continue;
                if(cutFor(other,x,z,level).height()<level-2)return false;
            }
        }
        return true;
    }
    private List<Branch> rawBranchesAt(int cellX,int cellZ) {
        return rawNetworks.get(cellX,cellZ,key->{
            long h=Hash64.mix(seed^cellX*0x9e3779b97f4a7c15L^cellZ*0xc2b2ae3d27d4eb4fL^0x5452494253L);
            double centerX=(cellX+.5)*CELL,centerZ=(cellZ+.5)*CELL,x=centerX,z=centerZ;
            // Bounded projection to a true parent canyon, never arbitrary crossing noise lines.
            for(int i=0;i<14;i++) {
                double v=majorFieldAt(x,z),gx=(majorFieldAt(x+48,z)-majorFieldAt(x-48,z))/96,
                    gz=(majorFieldAt(x,z+48)-majorFieldAt(x,z-48))/96,len=gx*gx+gz*gz;
                if(len<1e-10)break;
                double step=Math.min(1,450/Math.max(1,Math.abs(v)/Math.sqrt(len)));
                x=Math.clamp(x-v*gx/len*step,centerX-400,centerX+400);
                z=Math.clamp(z-v*gz/len*step,centerZ-400,centerZ+400);
            }
            if(Math.abs(majorFieldAt(x,z))>.012||!parentCanyon.test((int)Math.round(x),(int)Math.round(z)))return List.of();
            double gx=majorFieldAt(x+48,z)-majorFieldAt(x-48,z),gz=majorFieldAt(x,z+48)-majorFieldAt(x,z-48);
            double normal=Math.atan2(gz,gx);List<Branch> result=new ArrayList<>();
            int count=2+(int)(h&1);
            for(int i=0;i<count;i++) {
                long salt=Hash64.mix(h+i*71);double side=(i&1)==0?1:-1;
                double angle=normal+(side<0?Math.PI:0)+(unit(salt)-.5)*1.15;
                double length=650+unit(Hash64.mix(salt+1))*500;
                double tx=x+Math.cos(angle)*length,tz=z+Math.sin(angle)*length;
                double parent=floor.apply((int)Math.round(x),(int)Math.round(z));
                double head=floor.apply((int)Math.round(tx),(int)Math.round(tz));
                if(head-parent<12)continue;
                Branch main=branch(x,z,tx,tz,angle,55+unit(Hash64.mix(salt+2))*95,parent,Math.min(50,(head-parent)*.32),1,salt);
                main=graded(main);if(main==null)continue;
                result.add(main);
                // Unequal subordinate ravines enter a tributary at different positions/angles.
                for(int child=0;child<2;child++) {
                    long sub=Hash64.mix(salt+11+child);double t=.28+unit(sub)*.43;
                    double px=main.x(t),pz=main.z(t),a=angle+((sub&1)==0?1:-1)*(1.05+unit(Hash64.mix(sub+1))*.5);
                    double reach=200+unit(Hash64.mix(sub+2))*200;
                    Branch ravine=graded(branch(px,pz,px+Math.cos(a)*reach,pz+Math.sin(a)*reach,a,22+unit(Hash64.mix(sub+3))*32,
                        main.floorAt(t),8+unit(Hash64.mix(sub+4))*25,2,sub));
                    if(ravine==null)continue;result.add(ravine);
                    double junction=.45+unit(Hash64.mix(sub+5))*.25,ga=a+((sub&2)==0?1:-1)*1.1,gl=110+unit(Hash64.mix(sub+6))*90;
                    Branch gully=graded(branch(ravine.x(junction),ravine.z(junction),ravine.x(junction)+Math.cos(ga)*gl,ravine.z(junction)+Math.sin(ga)*gl,
                        ga,12+unit(Hash64.mix(sub+7))*12,ravine.floorAt(junction),5+unit(Hash64.mix(sub+8))*15,3,sub+9));
                    if(gully!=null)result.add(gully);
                }
            }
            return List.copyOf(result);
        });
    }
    private Branch branch(double x,double z,double tx,double tz,double angle,double width,double floor,double rise,int order,long salt) {
        double dx=tx-x,dz=tz-z,bend=(unit(Hash64.mix(salt+17))-.5)*.4;
        Branch basic=new Branch(x,z,x+dx*.28-dz*bend,z+dz*.28+dx*bend,x+dx*.72+dz*bend*.4,z+dz*.72-dx*bend*.4,tx,tz,width,floor,rise,order,null,null,null,0,0,0,0);
        double[] px=new double[17],pz=new double[17];double length=Math.hypot(dx,dz),amplitude=Math.min(length*.20,200),minX=Double.MAX_VALUE,maxX=-Double.MAX_VALUE,minZ=Double.MAX_VALUE,maxZ=-Double.MAX_VALUE;
        for(int i=0;i<=16;i++) {
            double t=i/16.0,bx=basic.x(t),bz=basic.z(t);
            double shift=joints.fbm(bx/210.0+unit(salt)*31,bz/210.0-9.1,2,2,.4)*amplitude*Math.sin(Math.PI*t);
            px[i]=bx-dz/length*shift;pz[i]=bz+dx/length*shift;
            minX=Math.min(minX,px[i]);maxX=Math.max(maxX,px[i]);minZ=Math.min(minZ,pz[i]);maxZ=Math.max(maxZ,pz[i]);
        }
        double margin=width*1.5+32;
        return new Branch(basic.ax,basic.az,basic.bx,basic.bz,basic.cx,basic.cz,basic.dx,basic.dz,width,floor,rise,order,null,px,pz,minX-margin,maxX+margin,minZ-margin,maxZ+margin);
    }
    private Branch graded(Branch b) {
        double[] grade=new double[129];grade[0]=b.floor;
        for(int i=1;i<=128;i++) {
            double t=i/128.0;int x=(int)Math.round(b.x(t)),z=(int)Math.round(b.z(t));
            double ground=floor.apply(x,z);
            ground=Math.min(ground,Math.min(Math.min(floor.apply(x-3,z),floor.apply(x+3,z)),Math.min(floor.apply(x,z-3),floor.apply(x,z+3))));
            // A branch crossing a lower unrelated canyon cannot drain to this parent.
            // Reject that path rather than leave a reversed channel or raise the terrain.
            if(t>.10&&ground<b.floor-3)return null;
            grade[i]=Math.max(b.floor,Math.min(b.floorAt(t),ground-2));
        }
        for(int i=127;i>0;i--)grade[i]=Math.min(grade[i],grade[i+1]);
        return new Branch(b.ax,b.az,b.bx,b.bz,b.cx,b.cz,b.dx,b.dz,b.width,b.floor,b.rise,b.order,grade,b.pathX,b.pathZ,b.minX,b.maxX,b.minZ,b.maxZ);
    }
    private List<Branch> nearbyAt(int cx,int cz) {
        return nearby.get(cx,cz,key->{List<Branch> result=new ArrayList<>();
            // Full support, including meanders and subordinate gullies, fits within3.5 cells.
            for(int ix=-3;ix<=3;ix++)for(int iz=-3;iz<=3;iz++)for(var b:branchesAt(cx+ix,cz+iz))
                if(b.maxX>=cx*CELL&&b.minX<=(cx+1)*CELL&&b.maxZ>=cz*CELL&&b.minZ<=(cz+1)*CELL)result.add(b);
            return List.copyOf(result);
        });
    }
    public Cut cutAt(int x,int z,double original) {
        int cx=Math.floorDiv(x,CELL),cz=Math.floorDiv(z,CELL);double height=original,strength=0;int order=0;
        for(var b:nearbyAt(cx,cz)) {
            if(x<b.minX||x>b.maxX||z<b.minZ||z>b.maxZ)continue;
            Cut candidate=cutFor(b,x,z,original);
            if(candidate.height()<height){height=candidate.height();strength=candidate.strength();order=b.order;}
        }
        return new Cut(height,Math.clamp(strength,0,1),order);
    }
    private Cut cutFor(Branch b,int x,int z,double original) {
            double best=Double.POSITIVE_INFINITY,t=0,ax=b.ax,az=b.az;
            for(int i=1;i<=32;i++) {
                double bx=b.x(i/32.0),bz=b.z(i/32.0),vx=bx-ax,vz=bz-az;
                double along=Math.clamp(((x-ax)*vx+(z-az)*vz)/Math.max(1e-9,vx*vx+vz*vz),0,1);
                double distance=Math.hypot(x-ax-vx*along,z-az-vz*along);
                if(distance<best){best=distance;t=(i-1+along)/32.0;}ax=bx;az=bz;
            }
            double width=b.width*(1-.58*t)*(1+joints.sample(x/145.0+7.8,z/145.0-2.1)*.22);
            double r=best/width;if(r>=1.12)return new Cut(original,0,0);
            double end=1-smooth((t-.82)/.18),floor=b.floorAt(t),depth=Math.max(0,original-floor);
            double profile=.14*(1-smooth((r-.18)/.88))+.30*(1-smooth((r-.76)/.075))
                +.18*(1-smooth((r-.43)/.32))+.38*(1-smooth((r-.30)/.07));
            return new Cut(original-depth*profile*end,profile*end,b.order);
    }
    private static double unit(long h){return (h>>>11)*0x1.0p-53;}
    private static double smooth(double t){t=Math.clamp(t,0,1);return t*t*(3-2*t);}
}
