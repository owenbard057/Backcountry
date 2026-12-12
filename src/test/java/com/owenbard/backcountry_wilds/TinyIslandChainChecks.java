package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.terrain.engine.TropicalIslandLandform;
import java.lang.reflect.Method;
import java.util.List;

/** Tests visible small-island geography rather than descriptor counts alone. */
public final class TinyIslandChainChecks {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static Method cays,marker,at;
    public static void main(String[] args){run();}
    public static void run(){
        try{
            cays=TropicalIslandLandform.class.getMethod("smallCaysAt",int.class,int.class);
            marker=TropicalIslandLandform.Geography.class.getMethod("smallCay");
            at=TropicalIslandLandform.class.getMethod("smallCayAt",int.class,int.class);
        }catch(ReflectiveOperationException e){throw new AssertionError("Tropical terrain lacks the small-cay chain geography API",e);}
        overlapOwnership();
        int groups=0,chains=0,dryCays=0,measured=0;double shortest=999,longest=0;
        for(long seed:new long[]{8675309,-271828,314159265}){
            var land=new TropicalIslandLandform(seed,null);var reverse=new TropicalIslandLandform(seed,null);
            var entries=new java.util.ArrayList<List<?>>();int seedChains=0,details=0;
            for(int gx=-4;gx<=4;gx++)for(int gz=-4;gz<=4;gz++){
                var list=list(land,gx,gz);entries.add(list);groups++;if(list.isEmpty())continue;
                chains++;seedChains++;check(list.size()>=3&&list.size()<=7,"Tiny chain must contain three to seven cays");
                for(var cay:list)for(int dx=-40;dx<=40;dx+=20)for(int dz=-40;dz<=40;dz+=20){
                    int sx=(int)Math.round(value(cay,"x"))+dx,sz=(int)Math.round(value(cay,"z"))+dz;var g=land.geographyAt(sx,sz);
                    if(!marked(g))continue;var owner=find(land,sx,sz);
                    check(owner!=null&&value(owner,"peak")==g.peak(),"Small-cay query chooses a different island from terrain at seed="+seed+" "+sx+","+sz);
                }
                for(int i=1;i<list.size();i++){
                    var a=list.get(i-1);var b=list.get(i);double distance=Math.hypot(value(a,"x")-value(b,"x"),value(a,"z")-value(b,"z"));
                    shortest=Math.min(shortest,distance);longest=Math.max(longest,distance);
                    check(distance>=85&&distance<=150,"Small islands are not close together: "+distance);
                }
                if(details++>=4)continue;
                for(var cay:list){
                    int x=(int)Math.round(value(cay,"x")),z=(int)Math.round(value(cay,"z"));var g=land.geographyAt(x,z);
                    check(g.height()>64&&g.height()<90&&marked(g),"Tiny cay center is submerged, oversized or absorbed by a major island");
                    check(cay.equals(find(land,x,z)),"Small cay lookup does not identify its winning dry descriptor");dryCays++;
                    for(int axis=0;axis<2;axis++){
                        int low=0,high=0;
                        for(int offset=-110;offset<=110;offset++){
                            int sx=x+(axis==0?offset:0),sz=z+(axis==1?offset:0);var s=land.geographyAt(sx,sz);
                            if(s.height()>64&&marked(s)&&cay.equals(find(land,sx,sz))){low=Math.min(low,offset);high=Math.max(high,offset);}
                        }
                        int diameter=high-low+1;check(diameter>=30&&diameter<=95,"Tiny cay actual dry diameter="+diameter);measured++;
                    }
                    var edge=land.geographyAt(x+110,z);
                    check(edge.height()>64||!marked(edge),"Small-cay marker spreads into submerged shelf or surrounding ocean");
                    check(!cay.equals(find(land,x+110,z)),"Tiny dry footprint spreads beyond its island");
                }
                for(int i=1;i<list.size();i++){
                    var a=list.get(i-1);var b=list.get(i);int x=(int)Math.round((value(a,"x")+value(b,"x"))/2),z=(int)Math.round((value(a,"z")+value(b,"z"))/2);
                    double h=land.geographyAt(x,z).height();check(h>=39&&h<64,"Cay pair lacks a shared submerged shallow shelf: "+h);
                    check(!marked(land.geographyAt(x,z)),"Water gap is classified as tiny dry land");
                }
            }
            int index=entries.size()-1;
            for(int gx=4;gx>=-4;gx--)for(int gz=4;gz>=-4;gz--)check(entries.get(index--).equals(list(reverse,gx,gz)),"Cay chains depend on sampling order / negative coordinates");
            check(seedChains>=40&&seedChains<=70,"Tiny chains are not fairly common: "+seedChains+"/81");
            System.out.println("PASS tiny chains seed="+seed+" groups="+seedChains+"/81 detailed="+Math.min(details,4));
        }
        check(chains>=groups*.6&&chains<=groups*.8,"Tiny chain distribution="+chains+"/"+groups);
        check(longest-shortest>20&&dryCays>40,"Tiny island chains lack natural spacing variation / dry examples");
        System.out.println("PASS tiny chains total="+chains+"/"+groups+" dry cays="+dryCays+" dry diameters="+measured+" spacing="+shortest+".."+longest);
    }
    @SuppressWarnings("unchecked")private static void overlapOwnership(){
        try{
            var land=new TropicalIslandLandform(8675309,null);
            var constructor=Class.forName("com.owenbard.backcountry_wilds.terrain.engine.TropicalIslandLandform$Cay").getConstructor(double.class,double.class,double.class,double.class,long.class);
            var near=constructor.newInstance(0d,0d,60d,75d,1L);var high=constructor.newInstance(12d,0d,78d,85d,2L);
            var field=TropicalIslandLandform.class.getDeclaredField("cayChains");field.setAccessible(true);
            var cache=(com.owenbard.backcountry_wilds.core.BoundedCache<List<Object>>)field.get(land);
            cache.get(0,0,k->List.of(near,high));
            var g=land.geographyAt(0,0);check(marked(g)&&g.peak()==85,"Overlapping-cay fixture did not produce taller dry land");
            check(high.equals(find(land,0,0)),"Cay ownership follows nearest center instead of the actual highest dry surface");
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    @SuppressWarnings("unchecked")private static List<?> list(TropicalIslandLandform l,int gx,int gz){try{return (List<?>)cays.invoke(l,gx,gz);}catch(ReflectiveOperationException e){throw new AssertionError(e);}}
    private static double value(Object a,String field){try{return ((Number)a.getClass().getMethod(field).invoke(a)).doubleValue();}catch(ReflectiveOperationException e){throw new AssertionError(e);}}
    private static boolean marked(TropicalIslandLandform.Geography g){try{return (boolean)marker.invoke(g);}catch(ReflectiveOperationException e){throw new AssertionError(e);}}
    private static Object find(TropicalIslandLandform l,int x,int z){try{return at.invoke(l,x,z);}catch(ReflectiveOperationException e){throw new AssertionError(e);}}
}
