package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
/** Developer-only: deepest slot-canyon cuts next to high relief (mesas, buttes, Zion faces). Args: seed cx cz radius */
public final class SlotFind{private SlotFind(){}public static void main(String[] a){
 net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();com.owenbard.backcountry_wilds.province.ProvinceRegistry.bootstrap();
 var w=new WorldgenContext(Long.parseLong(a[0]),"all",null,12,18,Integer.getInteger("terrain",28));var red=w.terrain.redCanyon();
 int cx=Integer.parseInt(a[1]),cz=Integer.parseInt(a[2]),r=Integer.parseInt(a[3]);int hits=0;double sum=0;int n=0;
 for(int x=cx-r;x<=cx+r;x+=Integer.getInteger("step",8))for(int z=cz-r;z<=cz+r;z+=Integer.getInteger("step",8)){if(w.provinces.influenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.SANDSTONE_PLATEAUS)<.5)continue;var s=red.sampleAt(x,z);if(s.slot()<.3)continue;n++;
  double hi=0;for(int k=0;k<8;k++){double ang=k*Math.PI/4;hi=Math.max(hi,w.terrain.elevationAt(x+(int)(Math.cos(ang)*40),z+(int)(Math.sin(ang)*40)));}
  double drop=hi-w.terrain.elevationAt(x,z);sum+=drop;if(drop>30&&hits++<6)System.out.println("SLOT "+x+" "+z+" slot="+String.format("%.2f",s.slot())+" y="+w.terrain.elevationAt(x,z)+" rim40="+(int)hi+" butte="+String.format("%.2f",s.butte())+" mesa="+String.format("%.2f",s.mesa())+" zion="+String.format("%.2f",s.zion()));}
 System.out.println("SLOT cols="+n+" deep="+hits+" meanDrop="+(n>0?(int)(sum/n):0));}}
