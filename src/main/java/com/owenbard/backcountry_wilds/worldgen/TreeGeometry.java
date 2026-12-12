package com.owenbard.backcountry_wilds.worldgen;

import com.owenbard.backcountry_wilds.core.noise.Hash64;
import static com.owenbard.backcountry_wilds.worldgen.PalmGeometry.*;

/** Seed-pure botanical architecture. All limbs are face-connected, and foliage distances
 * are solved once on the immutable skeleton. Family recipes share growth rules, not crowns. */
public final class TreeGeometry {
    private TreeGeometry(){}
    public enum Family { SPRUCE, ANCIENT, OAK, BIRCH, DARK_OAK, JUNGLE, CHERRY }
    private static double u(long salt){return(Hash64.mix(salt)>>>11)*0x1.0p-53;}
    public static Shape tree(int x,int y,int z,int height,String family,boolean giant,long salt){
        return tree(x,y,z,height,family,giant,salt,false);
    }
    public static Shape tree(int x,int y,int z,int height,String family,boolean giant,long salt,boolean lighterCrown){
        return buildTree(x,y,z,height,Family.valueOf(family),giant,salt,lighterCrown,false);
    }
    /**
     * Environment 16: a mountain spruce as a narrow spire. Whorls of drooping boughs stack into
     * a cone about a third as wide as the tree is tall, with gaps between tiers and a single
     * pointed leader, so a stand reads as spruce from across a valley instead of as round bushes.
     */
    public static Shape spire(int x,int y,int z,int height,boolean giant,long salt){return spire(x,y,z,height,giant,salt,false);}
    /**  full environment 18: a leafy collar wraps the trunk between every tier and the top, so small spruces show no bare wood. */
    public static Shape spire(int x,int y,int z,int height,boolean giant,long salt,boolean full){
        if(height<3||height>64)throw new IllegalArgumentException("Tree height outside bounded model");
        var b=new Builder();int h=height,width=h>=18&&giant?2:1;
        int leanX=(int)Math.round((u(salt+1)-.5)*(h>=20?2:1)),leanZ=(int)Math.round((u(salt+2)-.5)*(h>=20?2:1));
        int[] tx=new int[h+1],tz=new int[h+1];int px=x,pz=z;
        for(int i=-1;i<=h;i++){
            double t=Math.max(0,i)/(double)h;int nx=x+(int)Math.round(leanX*t*t),nz=z+(int)Math.round(leanZ*t*t);
            int bole=i<h*.55?width:1;
            for(int dx=0;dx<bole;dx++)for(int dz=0;dz<bole;dz++){if(i>=0)b.logLine(px+dx,y+i-1,pz+dz,nx+dx,y+i-1,nz+dz);b.log(nx+dx,y+i,nz+dz,Axis.Y);}
            if(i>=0){tx[i]=nx;tz[i]=nz;}px=nx;pz=nz;
        }
        int start=Math.max(1,(int)Math.round(h*(.14+u(salt+10)*.16)));
        double base=Math.min(4.6,.9+h*.165)*(.88+u(salt+11)*.24);
        double phase=u(salt+12)*Math.PI*2;
        int level=start;int gap=0;
        while(level<h-1){
            double up=(level-start)/(double)Math.max(1,h-1-start);
            double r=.7+(base-.7)*Math.pow(1-up,.8);
            long tier=Hash64.mix(salt+level*977L);
            int cx=tx[level],cz=tz[level],cy=y+level;
            // Main limbs carry the wider tiers, so their outer foliage stays within leaf range.
            if(r>3.2)for(int arm=0;arm<4;arm++){double ang=phase+level*.7+arm*Math.PI/2;int len=(int)Math.floor(r-2.2);
                b.logLine(cx,cy,cz,cx+(int)Math.round(Math.cos(ang)*len),cy,cz+(int)Math.round(Math.sin(ang)*len));}
            int reach=(int)Math.ceil(r);
            for(int dx=-reach;dx<=reach;dx++)for(int dz=-reach;dz<=reach;dz++){
                double d=Math.hypot(dx,dz);if(d>r+.35||d<.5)continue;
                double edge=u(tier+dx*31L+dz*1013L);
                // A ragged rim: some outer twigs are missing, so tiers never read as discs.
                if(d>r-.8&&edge<.32)continue;
                // Bough tips droop a block; the band just inside keeps both levels so the tips stay attached.
                boolean droop=d>r-1.1&&r>1.6;
                if(!droop||d<=r-.5)b.leaf(cx+dx,cy,cz+dz);
                if(droop)b.leaf(cx+dx,cy-1,cz+dz);
                // The upper face of each tier, a block narrower, gives the bough its thickness.
                if(d<=r-1.2)b.leaf(cx+dx,cy+1,cz+dz);
            }
            // Between tiers only a short collar of foliage hugs the trunk.
            int step=up>.6?1:r>2.6?(u(tier+7)<.5?3:2):2;
            for(int k=full?1:2;k<step;k++)for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)if(full?(dx!=0||dz!=0)&&(Math.abs(dx)+Math.abs(dz)==1||u(tier+k*7L+dx*3L+dz*5L)<.6):Math.abs(dx)+Math.abs(dz)==1)b.leaf(tx[Math.min(h,level+k)]+dx,cy+k,tz[Math.min(h,level+k)]+dz);
            level+=step;gap++;
        }
        // The leader: a narrow point above the last whorl.
        int top=y+h;
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)if(Math.abs(dx)+Math.abs(dz)==1){b.leaf(tx[h-1]+dx,top-1,tz[h-1]+dz);if(h>=10||full)b.leaf(tx[h]+dx,top,tz[h]+dz);}
        b.leaf(tx[h],top+1,tz[h]);b.leaf(tx[h],top+2,tz[h]);if(h>=16)b.leaf(tx[h],top+3,tz[h]);
        return b.supported();
    }
    /**
     * Environment 17: a birch as a slender, often leaning stem under a narrow upright oval
     * crown, built from small lobes on short side twigs so its edge stays light and broken.
     */
    public static Shape slenderBirch(int x,int y,int z,int height,long salt){
        if(height<3||height>64)throw new IllegalArgumentException("Tree height outside bounded model");
        var b=new Builder();int h=height;
        double lean=u(salt+1)*Math.PI*2,amount=u(salt+2)<.45?1+u(salt+3)*(h>=14?2:1):0;
        int[] tx=new int[h+1],tz=new int[h+1];int px=x,pz=z;
        for(int i=-1;i<=h;i++){
            double t=Math.max(0,i)/(double)h;
            int nx=x+(int)Math.round(Math.cos(lean)*amount*t),nz=z+(int)Math.round(Math.sin(lean)*amount*t);
            if(i>=0)b.logLine(px,y+i-1,pz,nx,y+i-1,nz);b.log(nx,y+i,nz,Axis.Y);
            if(i>=0){tx[i]=nx;tz[i]=nz;}px=nx;pz=nz;
        }
        int start=Math.max(2,(int)Math.round(h*(.38+u(salt+4)*.12)));
        double crown=h+1.5-start,rmax=Math.min(3.0,1.0+h*.13)*(.88+u(salt+5)*.24);
        int mid=start+(int)Math.round(crown*.42);
        // An open core keeps the crown from reading as one solid ball.
        b.crown(tx[Math.min(h,mid)],y+mid,tz[Math.min(h,mid)],rmax*.62,crown*.46,rmax*.62,salt+6);
        double phase=u(salt+7)*Math.PI*2;
        int lobes=3+h/4;
        for(int i=0;i<lobes;i++){
            long l=Hash64.mix(salt+i*613L+8);
            double f=(i+.5)/lobes,level=start+f*(crown-1.5);
            int at=Math.min(h,(int)Math.round(level));
            double profile=Math.sin(Math.PI*Math.pow(Math.clamp(f*.92+.04,0,1),.85));
            double r=Math.max(.9,rmax*profile);
            double ang=phase+i*2.39996+(u(l)-.5)*.6;
            int ex=tx[at]+(int)Math.round(Math.cos(ang)*(r-.8)),ez=tz[at]+(int)Math.round(Math.sin(ang)*(r-.8));
            int ey=y+at+(u(l+1)<.5?1:0);
            if(Math.abs(ex-tx[at])+Math.abs(ez-tz[at])>=2)b.logLine(tx[at],y+at,tz[at],ex,ey,ez);
            // Lobes hang a little below their twig, like birch's drooping fine branches.
            b.crown(ex,ey-1,ez,1.25+u(l+2)*.5,1.5,1.25+u(l+3)*.5,l+4);
        }
        b.leaf(tx[h],y+h+1,tz[h]);
        if(h>=12)b.crown(tx[h],y+h+1,tz[h],.9,1.4,.9,salt+9);
        return b.supported();
    }
    public static Shape jungle(int x,int y,int z,int height,boolean emergent,long salt) {
        return buildTree(x,y,z,height,Family.JUNGLE,emergent,salt,true,true);
    }
    private static Shape buildTree(int x,int y,int z,int height,Family f,boolean giant,long salt,boolean lighterCrown,boolean jungle){
        if(height<3||height>64)throw new IllegalArgumentException("Tree height outside bounded model");
        var b=new Builder();
        boolean conifer=f==Family.SPRUCE||f==Family.ANCIENT;
        int width=height>=18&&giant?2:1;
        int leanX=(int)Math.round((u(salt+1)-.5)*(height>=20?5:2));
        int leanZ=(int)Math.round((u(salt+2)-.5)*(height>=20?4:2));
        int[] tx=new int[height+1],tz=new int[height+1];
        int px=x,pz=z;
        for(int i=-1;i<=height;i++){
            double t=Math.max(0,i)/(double)height;
            int nx=x+(int)Math.round(leanX*t*t),nz=z+(int)Math.round(leanZ*t*t);
            int bole=i<height*(jungle?.51:.68)?width:1;
            for(int dx=0;dx<bole;dx++)for(int dz=0;dz<bole;dz++){
                if(i>=0)b.logLine(px+dx,y+i-1,pz+dz,nx+dx,y+i-1,nz+dz);
                b.log(nx+dx,y+i,nz+dz,Axis.Y);
            }
            if(i>=0){tx[i]=nx;tz[i]=nz;}px=nx;pz=nz;
        }
        if(jungle) {
            if(width>1)jungleButtresses(b,x,y,z,salt);
            jungleCrown(b,tx,tz,y,height,giant,salt);
        } else if(conifer)conifer(b,tx,tz,y,height,f==Family.ANCIENT,salt,lighterCrown);
        else broadleaf(b,tx,tz,y,height,f,giant,salt,lighterCrown&&f!=Family.BIRCH);
        return b.supported();
    }
    private static void jungleButtresses(Builder b,int x,int y,int z,long salt) {
        int start=(int)(Hash64.mix(salt+63)&3);
        for(int root=0;root<3;root++) {
            int side=(start+root)&3;
            int dx=side==0?1:side==2?-1:0,dz=side==1?1:side==3?-1:0;
            int innerX=x+(dx>0?1:0),innerZ=z+(dz>0?1:0);
            Axis axis=dx!=0?Axis.X:Axis.Z;
            b.log(innerX+dx,y-1,innerZ+dz,axis);
            b.log(innerX+dx,y,innerZ+dz,Axis.Y);
            if(root==0||u(salt+root+62)>.55)b.log(innerX+dx*2,y-1,innerZ+dz*2,axis);
            if(root==0)b.log(innerX+dx,y+1,innerZ+dz,Axis.Y);
        }
    }
    private static void jungleCrown(Builder b,int[] tx,int[] tz,int y,int height,boolean emergent,long salt) {
        double spread=emergent?5.8+u(salt+72)*.7:2.1+Math.min(height,18)*.16;
        int arms=emergent?5:4;
        double phase=u(salt+71)*Math.PI*2;
        double core=emergent?3.5:2.1;
        b.crown(tx[height],y+height,tz[height],core,emergent?2.15:2.6,core*.93,salt+73);
        for(int arm=0;arm<arms;arm++) {
            long branch=Hash64.mix(salt+arm*421L+74);
            int fork=Math.max(1,(int)(height*(.63+u(branch)*.15)));
            int shoulder=y+height+(int)Math.round((u(branch+1)-.5)*(emergent?5:3));
            double angle=phase+arm*Math.PI*2/arms+(u(branch+2)-.5)*.55;
            double reach=spread*(.69+u(branch+3)*.31);
            int dx=(int)Math.round(Math.cos(angle)*reach),dz=(int)Math.round(Math.sin(angle)*reach);
            int tipX=tx[fork]+dx,tipZ=tz[fork]+dz;
            int woodX=tx[fork]+(int)Math.round(dx*.72),woodZ=tz[fork]+(int)Math.round(dz*.72);
            int woodY=shoulder-1;
            b.logLine(tx[fork],y+fork,tz[fork],woodX,woodY,woodZ);
            b.leafLine(woodX,woodY,woodZ,tipX,shoulder,tipZ);
            double lobe=(emergent?2.65:1.75)+u(branch+4)*.66;
            b.crown(tipX,shoulder+1,tipZ,lobe,emergent?1.85:2.20,lobe*(.83+u(branch+5)*.23),branch+6);
            b.crown(woodX,shoulder,woodZ,lobe*.80,1.65,lobe*.75,branch+7);
        }
    }
    private static void conifer(Builder b,int[] tx,int[] tz,int y,int h,boolean ancient,long salt,boolean lighter){
        int start=Math.max(1,(int)(h*(ancient?.43+u(salt+10)*.16:.18+u(salt+10)*.16)));
        double spread=Math.min(8.0,1.6+h*(ancient?.145:.12))*(.83+u(salt+11)*.3);
        double phase=u(salt+12)*Math.PI*2;
        for(int level=start;level<h;level+=h<9?2:3){
            double crown=(h-level)/(double)(h-start),radius=.9+spread*Math.pow(crown,.72);
            int arms=(lighter?4:3)+(int)(u(salt+level+13)*3);
            b.crown(tx[level],y+level+1,tz[level],lighter?1.7:1.25,1.8,lighter?1.6:1.15,salt+level);
            for(int arm=0;arm<arms;arm++){
                long branch=Hash64.mix(salt+level*331L+arm*73L);
                double angle=phase+arm*Math.PI*2/arms+level*.41+(u(branch)-.5)*.42;
                double length=radius*(.68+u(branch+1)*.36);
                int ex=tx[level]+(int)Math.round(Math.cos(angle)*length),ez=tz[level]+(int)Math.round(Math.sin(angle)*length);
                int end=y+level+(ancient&&level<h*.7?-1:0)+(u(branch+2)>.6?1:0);
                if(lighter) {
                    // The thick primary limb carries finer foliage-covered twigs.
                    // Short whorls grow straight from the leader.
                    double wood = length>3.8 ? ancient?.46:.34 : 0;
                    int rootX=tx[level],rootZ=tz[level],rootY=y+level;
                    int woodX=rootX+(int)Math.round((ex-rootX)*wood),woodZ=rootZ+(int)Math.round((ez-rootZ)*wood);
                    if(woodX!=rootX||woodZ!=rootZ)b.logLine(rootX,rootY,rootZ,woodX,rootY,woodZ);
                    if(length>1.8)end=rootY-1+(u(branch+2)>.68?1:0);
                    b.leafLine(woodX,rootY,woodZ,ex,end,ez);
                } else b.logLine(tx[level],y+level,tz[level],ex,end,ez);
                // Separate drooping boughs retain visible gaps and avoid a repeated solid cone.
                if(u(branch+3)>.08){
                    b.crown(ex,end+1,ez,1.3+length*.15,.9+u(branch+4)*.6,1.3+length*.13,branch);
                    int mx=(tx[level]+ex)/2,mz=(tz[level]+ez)/2;
                    b.crown(mx,end,mz,lighter?2.0:1.7,lighter?1.45:1.1,lighter?1.9:1.6,branch+5);
                    if(ancient&&length>4){
                        int sx=ex+(int)Math.round(Math.cos(angle+1.0)*2),sz=ez+(int)Math.round(Math.sin(angle+1.0)*2);
                        if(lighter)b.leafLine(ex,end,ez,sx,end-1,sz);else b.logLine(ex,end,ez,sx,end-1,sz);
                        b.crown(sx,end,sz,1.5,1.1,1.6,branch+6);
                    }
                }
            }
        }
        boolean broken=ancient&&h>30&&u(salt+19)<.13;
        b.crown(tx[h],y+h-(broken?2:0),tz[h],broken?1.8:1.2,broken?1.1:1.8,1.3,salt+20);
        // Sparse dead lower limbs establish age without filling the understory with foliage.
        if(ancient&&h>20)for(int arm=0;arm<2;arm++){int level=Math.max(2,start-3-arm*2);double a=phase+arm*2.7;b.logLine(tx[level],y+level,tz[level],tx[level]+(int)(Math.cos(a)*2),y+level,tz[level]+(int)(Math.sin(a)*2));}
    }
    private static void broadleaf(Builder b,int[] tx,int[] tz,int y,int h,Family f,boolean giant,long salt,boolean lighter){
        double width=Math.min(8,1.6+h*(f==Family.BIRCH?.10:f==Family.JUNGLE?.18:.19))*(.82+u(salt+30)*.26);
        int start=Math.max(1,(int)(h*(f==Family.JUNGLE?.63:f==Family.BIRCH?.52:.42)));
        int arms=f==Family.BIRCH?3:f==Family.CHERRY?5:4+(int)(u(salt+31)*3);
        double phase=u(salt+32)*6.28;
        b.crown(tx[h],y+h,tz[h],width*.52,f==Family.BIRCH?2.8:1.8,width*.50,salt+33);
        if(lighter&&(f==Family.OAK||f==Family.DARK_OAK)) {
            int shoulder=h-Math.max(1,h/8);
            b.crown(tx[shoulder],y+shoulder,tz[shoulder],width*.73,Math.max(1.8,width*.44),width*.68,salt+38);
        }
        for(int arm=0;arm<arms;arm++){
            long branch=Hash64.mix(salt+arm*419L+34);int level=start+(int)(u(branch)*(h-start)*.5);
            double angle=phase+arm*6.28/arms+(u(branch+1)-.5)*.5;
            double length=width*(.62+u(branch+2)*.34);
            int ex=tx[level]+(int)Math.round(Math.cos(angle)*length),ez=tz[level]+(int)Math.round(Math.sin(angle)*length);
            int end=y+level+Math.max(1,(int)(h*.16+u(branch+3)*h*.12));
            if(lighter) {
                double support = length>5 ? .83 : .65;
                int wx=tx[level]+(int)Math.round((ex-tx[level])*support),wz=tz[level]+(int)Math.round((ez-tz[level])*support);
                int wy=y+level+(int)Math.round((end-y-level)*support);
                b.logLine(tx[level],y+level,tz[level],wx,wy,wz);
                b.leafLine(wx,wy,wz,ex,end,ez);
                b.crown(wx,wy+1,wz,Math.max(1.35,width*.35),1.7,Math.max(1.35,width*.35),branch+7);
            } else b.logLine(tx[level],y+level,tz[level],ex,end,ez);
            double lobe=Math.max(1.4,width*.50),vertical=f==Family.CHERRY?1.5:f==Family.BIRCH?2.5:1.8;
            b.crown(ex,end+1,ez,lobe,vertical,lobe*(.8+u(branch+4)*.3),branch);
            if(h>10){
                double a=angle+(u(branch+5)>.5?.9:-.9);
                int sx=ex+(int)Math.round(Math.cos(a)*2),sz=ez+(int)Math.round(Math.sin(a)*2);
                if(lighter)b.leafLine(ex,end,ez,sx,end+1,sz);else b.logLine(ex,end,ez,sx,end+1,sz);
                b.crown(sx,end+2,sz,lobe*.75,vertical*.85,lobe*.8,branch+6);
            }
        }
    }
    /** Palms preserve curved connected trunks while varying frond spread and crown rotation. */
    public static Shape palm(int x,int y,int z,int height,long salt){return PalmGeometry.palm(x,y,z,height,Hash64.mix(salt),true);}
}
