package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
/** Developer-only: lists terrain 29 salt flats near the origin. Args: seed radius */
public final class SaltFind{private SaltFind(){}public static void main(String[] a){
 net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();com.owenbard.backcountry_wilds.province.ProvinceRegistry.bootstrap();
 var w=new WorldgenContext(Long.parseLong(a[0]),"all",null,13,18,29);int r=Integer.parseInt(a[1]);var seen=new java.util.HashSet<String>();
 for(int x=-r;x<=r;x+=400)for(int z=-r;z<=r;z+=400){var s=w.terrain.redCanyon().saltAt(x,z);if(s.weight()>.9&&s.peak()==0){String k=s.id()+"@"+Math.floorDiv(x,5200)+","+Math.floorDiv(z,5200);if(seen.add(k))System.out.println("SALT "+k+" at "+x+" "+z+" h="+w.terrain.elevationAt(x,z));}}
 System.out.println("SALT total "+seen.size());}}
