package com.owenbard.backcountry_wilds.worldgen;

import java.util.*;

/** Block geometry shared by all chunk writers; no world or generation-order input. */
public final class PalmGeometry {
    public enum Kind { LOG, LEAF }
    public enum Axis { X, Y, Z }
    public record Voxel(int x, int y, int z, Kind kind, Axis axis, int distance) {}
    public record Shape(List<Voxel> voxels) { public Shape { voxels=List.copyOf(voxels); } }
    private PalmGeometry() {}
    public static Shape palm(int x, int y, int z, int height, long salt) {
        return palm(x,y,z,height,salt,false);
    }
    static Shape palm(int x,int y,int z,int height,long salt,boolean varied) {
        Builder b=new Builder();
        int leanX=(salt&1)==0?2:-2,leanZ=(salt&2)==0?1:-1;
        if((salt&4)!=0)leanX+=Integer.signum(leanX);
        b.log(x,y-1,z,Axis.Y);b.log(x,y,z,Axis.Y);
        b.log(x+Integer.signum(leanX),y-1,z,Axis.Y);b.log(x+Integer.signum(leanX),y,z,Axis.Y);
        b.log(x,y-1,z+leanZ,Axis.Y);b.log(x,y,z+leanZ,Axis.Y);
        int px=x,pz=z;
        for(int i=1;i<=height;i++) {
            double curve=Math.pow(i/(double)height,1.55);
            int nx=x+(int)Math.round(leanX*curve),nz=z+(int)Math.round(leanZ*curve);
            // A horizontal connector precedes every vertical step: no diagonal-only logs.
            b.logLine(px,y+i-1,pz,nx,y+i-1,nz);
            b.log(nx,y+i,nz,Axis.Y);px=nx;pz=nz;
        }
        int top=y+height;
        b.crown(px,top+1,pz,1.7,1.2,1.7,salt);
        double phase=unit(mix(salt+41))*.5;
        int arms=varied?7+(int)(unit(mix(salt+43))*4):8;
        for(int arm=0;arm<arms;arm++) {
            long variant=mix(salt+arm*73+87);
            double angle=phase+arm*Math.PI*2/arms+(unit(variant)-.5)*(varied?.3:.13);
            double vx=Math.cos(angle),vz=Math.sin(angle);
            int length=varied?Math.clamp((int)(height*.32)+2+(int)((variant>>>9)&1),4,9):6+(int)((variant>>>9)&1);
            int rx=px+(int)Math.round(vx*3),rz=pz+(int)Math.round(vz*3);
            b.logLine(px,top,pz,rx,top,rz);
            int lastX=px,lastY=top+1,lastZ=pz;
            for(int step=1;step<=length;step++) {
                double t=step/(double)length;
                int nx=px+(int)Math.round(vx*step),nz=pz+(int)Math.round(vz*step);
                int ny=top+1+(int)Math.round(1.1*Math.sin(t*Math.PI)-3.2*t*t);
                b.leafLine(lastX,lastY,lastZ,nx,ny,nz);
                // Long tapered blades, rather than a spherical crown or solid horizontal disk.
                if(step>=2&&step<length)for(int side:new int[]{-1,1}) {
                    int width=step<=4?2:1;
                    int tx=nx+(int)Math.round(-vz*width*side),tz=nz+(int)Math.round(vx*width*side);
                    b.leafLine(nx,ny,nz,tx,ny-1,tz);
                }
                lastX=nx;lastY=ny;lastZ=nz;
            }
        }
        return b.supported();
    }
    public static Shape jungle(int x, int y, int z, int height, boolean large, long salt) {
        Builder b=new Builder();int width=large?2:1;
        for(int dx=0;dx<width;dx++)for(int dz=0;dz<width;dz++)for(int i=-1;i<=height;i++)b.log(x+dx,y+i,z+dz,Axis.Y);
        double radius=large?5.6+unit(mix(salt+11))*1.2:3.5;
        b.crown(x,y+height,z,radius,large?3.4:2.5,radius*.92,salt);
        int arms=large?5:3;
        for(int arm=0;arm<arms;arm++) {
            double angle=arm*Math.PI*2/arms+unit(mix(salt+31));
            int dx=(int)Math.round(Math.cos(angle)*(large?4:2)),dz=(int)Math.round(Math.sin(angle)*(large?4:2));
            int branchY=y+height-(large?4:2);
            b.logLine(x,branchY,z,x+dx,branchY+2,z+dz);
            b.crown(x+dx,branchY+3,z+dz,large?3.4:2.4,2.2,large?3.1:2.2,mix(salt+arm+58));
        }
        return b.supported();
    }
    private record Point(int x,int y,int z) {}
    private static final int[][] STEPS={{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};
    private static long mix(long x) {x=(x^(x>>>30))*0xbf58476d1ce4e5b9L;x=(x^(x>>>27))*0x94d049bb133111ebL;return x^(x>>>31);}
    private static double unit(long x) { return (x>>>11)*0x1.0p-53; }
    static final class Builder {
        final Map<Point,Voxel> blocks=new LinkedHashMap<>();
        void log(int x,int y,int z,Axis axis) {blocks.put(new Point(x,y,z),new Voxel(x,y,z,Kind.LOG,axis,0));}
        void leaf(int x,int y,int z) {blocks.putIfAbsent(new Point(x,y,z),new Voxel(x,y,z,Kind.LEAF,Axis.Y,7));}
        void logLine(int x,int y,int z,int tx,int ty,int tz) {line(x,y,z,tx,ty,tz,true);}
        void leafLine(int x,int y,int z,int tx,int ty,int tz) {line(x,y,z,tx,ty,tz,false);}
        void line(int x,int y,int z,int tx,int ty,int tz,boolean logs) {
            if(logs)log(x,y,z,Axis.Y);else leaf(x,y,z);
            while(x!=tx||y!=ty||z!=tz) {
                // Interleave the largest remaining delta, preserving face connectivity.
                int dx=Math.abs(tx-x),dy=Math.abs(ty-y),dz=Math.abs(tz-z);Axis axis;
                if(dx>=dy&&dx>=dz&&dx>0){x+=Integer.signum(tx-x);axis=Axis.X;}
                else if(dz>=dy&&dz>0){z+=Integer.signum(tz-z);axis=Axis.Z;}
                else{y+=Integer.signum(ty-y);axis=Axis.Y;}
                if(logs)log(x,y,z,axis);else leaf(x,y,z);
            }
        }
        void crown(int x,int y,int z,double rx,double ry,double rz,long salt) {
            for(int dx=-(int)Math.ceil(rx);dx<=rx;dx++)for(int dy=-(int)Math.ceil(ry);dy<=ry;dy++)for(int dz=-(int)Math.ceil(rz);dz<=rz;dz++) {
                double distance=dx*dx/(rx*rx)+dy*dy/(ry*ry)+dz*dz/(rz*rz);
                // Edge notches break the silhouette while the interior stays dense and connected.
                if(distance<=1&&(distance<.80||unit(mix(salt+dx*1729L+dy*733L+dz*3571L))>.12))leaf(x+dx,y+dy,z+dz);
            }
        }
        Shape supported() {
            Map<Point,Integer> distances=new HashMap<>();ArrayDeque<Point> queue=new ArrayDeque<>();
            for(var e:blocks.entrySet())if(e.getValue().kind()==Kind.LOG){distances.put(e.getKey(),0);queue.add(e.getKey());}
            while(!queue.isEmpty()) {
                var p=queue.remove();int next=distances.get(p)+1;if(next>6)continue;
                for(var d:STEPS){var n=new Point(p.x+d[0],p.y+d[1],p.z+d[2]);if(blocks.containsKey(n)&&!distances.containsKey(n)){distances.put(n,next);queue.add(n);}}
            }
            List<Voxel> result=new ArrayList<>(blocks.size());
            for(var e:blocks.entrySet()) {
                var v=e.getValue();Integer distance=distances.get(e.getKey());
                if(distance!=null)result.add(new Voxel(v.x,v.y,v.z,v.kind,v.axis,distance));
            }
            return new Shape(result);
        }
    }
}
