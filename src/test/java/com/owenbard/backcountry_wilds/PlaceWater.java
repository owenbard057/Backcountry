package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
/** Developer-only: regional DEM places of one id and how much of each is water. Args: seed id radius [terrain] */
public final class PlaceWater{private PlaceWater(){}public static void main(String[] a){
 net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();com.owenbard.backcountry_wilds.province.ProvinceRegistry.bootstrap();
 int t=a.length>3?Integer.parseInt(a[3]):28;
 var w=new WorldgenContext(Long.parseLong(a[0]),"all",null,t>=28?12:11,18,t);var dem=w.terrain.regionalPlaces().orElseThrow();
 int r=Integer.parseInt(a[2]),cell=dem.cellSize();
 for(int gx=-r/cell;gx<=r/cell;gx++)for(int gz=-r/cell;gz<=r/cell;gz++){var p=dem.placeInCell(gx,gz);if(p==null||!p.id().contains(a[1]))continue;
  int wet=0,n=0,half=Math.min(p.lengthBlocks(),p.widthBlocks())/3;
  for(int x=p.x()-half;x<=p.x()+half;x+=8)for(int z=p.z()-half;z<=p.z()+half;z+=8){n++;if(w.surface.sampleAt(x,z).water().wet())wet++;}
  int leaks=0;if(Boolean.getBoolean("leaks"))for(int x=p.x()-p.lengthBlocks()/2;x<=p.x()+p.lengthBlocks()/2;x+=2)for(int z=p.z()-p.lengthBlocks()/2;z<=p.z()+p.lengthBlocks()/2;z+=2){var c=w.surface.sampleAt(x,z).water();if(!c.wet()||c.type()!=com.owenbard.backcountry_wilds.hydrology.engine.WaterFeatureType.LAKE)continue;if(Boolean.getBoolean("demOnly")&&w.terrain.regionalDemAt(x,z).lakeWeight()<.3)continue;int lv=c.waterY();for(int[] d:new int[][]{{1,0},{-1,0},{0,1},{0,-1}}){var nb=w.surface.sampleAt(x+d[0],z+d[1]).water();if(!nb.wet()&&w.terrain.elevationAt(x+d[0],z+d[1])<lv){if(leaks++<5)System.out.println("LEAK "+(x+d[0])+" "+(z+d[1])+" ground="+w.terrain.elevationAt(x+d[0],z+d[1])+" level="+lv);}}}
  System.out.println("PLACE leaks="+leaks+" "+p.id()+" at "+p.x()+" "+p.z()+" size="+p.lengthBlocks()+"x"+p.widthBlocks()+" water="+(100*wet/Math.max(1,n))+"% of "+n);}}}
