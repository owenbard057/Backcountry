package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import net.minecraft.SharedConstants;import net.minecraft.server.Bootstrap;
/** Developer-only: red canyon land fields along a line. Args: seed x z0 z1 step */
public final class RedProbe{private RedProbe(){}
 public static void main(String[] a){SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();
  var w=new WorldgenContext(Long.parseLong(a[0]),"all",null,11,15,24);int x=Integer.parseInt(a[1]);
  var tally=new java.util.TreeMap<String,Integer>();
  for(int z=Integer.parseInt(a[2]);z<=Integer.parseInt(a[3]);z+=Integer.parseInt(a[4])){var l=w.terrain.redCanyon().sampleAt(x,z);var c=w.surface.sampleAt(x,z);
   if(z%40==0)System.out.printf("RED z=%d h=%d slope=%.2f bad=%.2f hoo=%.2f can=%.2f mesa=%.2f plat=%.2f wood=%.2f top=%s%n",z,w.terrain.elevationAt(x,z),c.slope(),l.badlands(),l.hoodoo(),l.canyon(),l.mesa(),l.plateau(),l.woodland(),c.top().getBlock().getDescriptionId());
   if(z%40==0)System.out.printf("RED2 exp=%.2f wet=%s type=%s talus=%s rock=%s red=%s%n",w.terrain.bedrockExposureAt(x,z),c.water().wet(),c.water().type(),c.talus(),w.surface.rockAt(x,c.water().bedY(),z).getBlock().getDescriptionId(),w.terrain.redCanyon()!=null);
   tally.merge(c.top().getBlock().getDescriptionId(),1,Integer::sum);}
  System.out.println("RED tally "+tally);}}
