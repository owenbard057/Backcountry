package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
/** Developer-only: monuments (landmark mesas/buttes) in Red Canyon with a slot canyon near their foot. Args: seed cx cz radius */
public final class SlotMonument{private SlotMonument(){}public static void main(String[] a){
 net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();com.owenbard.backcountry_wilds.province.ProvinceRegistry.bootstrap();
 var w=new WorldgenContext(Long.parseLong(a[0]),"all",null,12,18,Integer.getInteger("terrain",28));var red=w.terrain.redCanyon();
 int cx=Integer.parseInt(a[1]),cz=Integer.parseInt(a[2]),r=Integer.parseInt(a[3]);int cell=2048;int found=0;
 for(int gx=Math.floorDiv(cx-r,cell);gx<=Math.floorDiv(cx+r,cell)&&found<12;gx++)for(int gz=Math.floorDiv(cz-r,cell);gz<=Math.floorDiv(cz+r,cell)&&found<12;gz++){
  var f=red.landmarkAt(gx,gz);if(f.kind()==0)continue;if(w.provinces.influenceAt(f.x(),f.z(),com.owenbard.backcountry_wilds.terrain.TerrainStyle.SANDSTONE_PLATEAUS)<.5)continue;
  double best=0;int bx=0,bz=0;
  for(int i=0;i<64;i++){double ang=i*Math.PI/32;for(double k=1.0;k<=1.6;k+=.15){int x=(int)(f.x()+Math.cos(ang)*f.rx()*k),z=(int)(f.z()+Math.sin(ang)*f.rx()*k);double s=red.sampleAt(x,z).slot();if(s>best){best=s;bx=x;bz=z;}}}
  System.out.println("MON kind="+f.kind()+" at "+f.x()+" "+f.z()+" rx="+(int)f.rx()+" rise="+(int)f.rise()+" slot="+String.format("%.2f",best)+" at "+bx+" "+bz);found++;}}}
