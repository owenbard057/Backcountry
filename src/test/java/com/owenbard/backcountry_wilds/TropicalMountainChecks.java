package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.terrain.engine.TropicalIslandLandform;

/** Geographic checks independent of Minecraft placement and decoration. */
public final class TropicalMountainChecks {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args){if(args.length>0&&args[0].equals("lava"))lavaEnclosure();else run();}
    public static void run(){volcanoScale();mountainSpines();lavaEnclosure();}
    private static void volcanoScale(){
        for(long seed:new long[]{8675309,-271828,314159265}){
            var land=new TropicalIslandLandform(seed,null);
            double ordinaryRadius=0,ordinaryRelief=0,ordinaryArea=0,volcanoRadius=0,volcanoRelief=0,volcanoArea=0;
            int ordinary=0,volcanoes=0;
            for(int gx=-2;gx<=2;gx++)for(int gz=-2;gz<=2;gz++){
                var a=land.islandAt(gx,gz);int dry=0;
                for(int dx=-850;dx<=850;dx+=32)for(int dz=-850;dz<=850;dz+=32){
                    if(Math.hypot(dx,dz)>a.radius())continue;
                    if(land.geographyAt((int)Math.round(a.x())+dx,(int)Math.round(a.z())+dz).height()>64)dry++;
                }
                if(a.volcano()){
                    volcanoes++;volcanoRadius+=a.radius();volcanoRelief+=a.peak()-64;volcanoArea+=dry;
                    check(a.radius()<560&&a.peak()<250,"Volcano still has mountain-range scale: radius="+a.radius()+" peak="+a.peak());
                }else{ordinary++;ordinaryRadius+=a.radius();ordinaryRelief+=a.peak()-64;ordinaryArea+=dry;}
            }
            check(volcanoes>0&&ordinary>10,"Volcano size comparison fixture missing");
            double radiusRatio=(volcanoRadius/volcanoes)/(ordinaryRadius/ordinary);
            double reliefRatio=(volcanoRelief/volcanoes)/(ordinaryRelief/ordinary);
            double areaRatio=(volcanoArea/volcanoes)/(ordinaryArea/ordinary);
            check(radiusRatio<.8&&reliefRatio<1&&areaRatio<.65,"Volcano overwhelms ordinary island mountains: radius="+radiusRatio+" relief="+reliefRatio+" dry footprint="+areaRatio);
            System.out.println("PASS compact volcano scale seed="+seed+" radius ratio="+radiusRatio+" relief ratio="+reliefRatio+" dry footprint ratio="+areaRatio);
        }
    }
    private static double height(TropicalIslandLandform land,TropicalIslandLandform.Island a,double u,double v){
        int x=(int)Math.round(a.x()+a.radius()*(u*Math.cos(a.angle())-v*a.aspect()*Math.sin(a.angle())));
        int z=(int)Math.round(a.z()+a.radius()*(u*Math.sin(a.angle())+v*a.aspect()*Math.cos(a.angle())));
        return land.geographyAt(x,z).height();
    }
    private static void mountainSpines(){
        int elongated=0,remote=0,multiple=0,total=0;
        for(long seed:new long[]{8675309,-271828,314159265}){
            var land=new TropicalIslandLandform(seed,null);
            for(int gx=-1;gx<=1;gx++)for(int gz=-1;gz<=1;gz++){
                var a=land.islandAt(gx,gz);if(a.volcano())continue;total++;
                double longitudinal=(height(land,a,-.45,0)+height(land,a,.45,0))/2;
                double transverse=(height(land,a,0,-.45)+height(land,a,0,.45))/2;
                if(longitudinal-transverse>25)elongated++;
                double left=-999,right=-999;
                for(double u=.4;u<=.601;u+=.02)for(double v=-.07;v<=.071;v+=.035){
                    left=Math.max(left,height(land,a,-u,v));right=Math.max(right,height(land,a,u,v));
                }
                if(Math.min(left,right)>53+(a.peak()-53)*.60)remote++;
                // Two substantial summits separated by a saddle must occur along the actual ridge.
                double[] crest=new double[71];
                for(int i=0;i<crest.length;i++){
                    double u=-.7+i*.02;crest[i]=-999;
                    for(double v=-.14;v<=.141;v+=.035)crest[i]=Math.max(crest[i],height(land,a,u,v));
                }
                boolean found=false;
                for(int i=1;i<crest.length-1;i++)if(crest[i]>=crest[i-1]&&crest[i]>=crest[i+1]&&crest[i]>155)
                    for(int j=i+10;j<crest.length-1;j++)if(crest[j]>=crest[j-1]&&crest[j]>=crest[j+1]&&crest[j]>155){
                        double saddle=999;for(int k=i;k<=j;k++)saddle=Math.min(saddle,crest[k]);
                        if(Math.min(crest[i],crest[j])-saddle>8)found=true;
                    }
                if(found)multiple++;
                // One-block surface continuity, including the interior blend and coastal boundary.
                for(double u=.65;u<=1.1;u+=.003){
                    int x=(int)Math.round(a.x()+a.radius()*u*Math.cos(a.angle())),z=(int)Math.round(a.z()+a.radius()*u*Math.sin(a.angle()));
                    double h=land.geographyAt(x,z).height();
                    check(Math.abs(h-land.geographyAt(x+1,z).height())<4&&Math.abs(h-land.geographyAt(x,z+1).height())<4,"Island height discontinuity");
                }
            }
        }
        System.out.println("Tropical mountain shapes: elongated="+elongated+" remote="+remote+" multi-summit="+multiple+" total="+total);
        check(elongated>=total*.8,"Ordinary islands lack elongated mountain spines: "+elongated+"/"+total);
        check(remote>=total*.7,"High relief collapses into a single central mound: "+remote+"/"+total);
        check(multiple>=total*.6,"Ordinary mountain spines lack separate summits and saddles: "+multiple+"/"+total);
    }
    public static void lavaEnclosure(){
        int volcanoes=0,pool=0,boundaries=0;
        for(long seed:new long[]{8675309,-271828,314159265}){
            var land=new TropicalIslandLandform(seed,null);
            for(int gx=-2;gx<=2;gx++)for(int gz=-2;gz<=2;gz++){
                var a=land.islandAt(gx,gz);if(!a.volcano())continue;volcanoes++;
                int cx=(int)Math.round(a.x()),cz=(int)Math.round(a.z());
                double depth=land.lavaPlaneAt(cx,cz)-land.geographyAt(cx,cz).height();
                check(depth>=4&&depth<=7,"Scaled volcano has an oversized or shallow lava reservoir: "+depth);
                int reach=(int)Math.ceil(a.radius()*.2);
                for(int x=cx-reach;x<=cx+reach;x++)for(int z=cz-reach;z<=cz+reach;z++){
                    int plane=land.lavaPlaneAt(x,z);if(plane<0)continue;pool++;
                    check(land.geographyAt(x,z).height()<plane,"Lava authorized above solid crater floor");
                    for(int[] d:new int[][]{{1,0},{-1,0},{0,1},{0,-1}}){
                        int nx=x+d[0],nz=z+d[1];if(land.lavaPlaneAt(nx,nz)==plane)continue;boundaries++;
                        check(land.geographyAt(nx,nz).height()>=plane,"Unsealed lava boundary seed="+seed+" at "+x+","+z+" -> "+nx+","+nz+" plane="+plane+" neighbor="+land.geographyAt(nx,nz).height());
                    }
                }
            }
        }
        check(volcanoes>=5&&pool>1000&&boundaries>100,"Crater enclosure fixture not exercised");
        System.out.println("PASS tropical lava enclosure: volcanoes="+volcanoes+" pool columns="+pool+" solid edges="+boundaries);
    }
}
