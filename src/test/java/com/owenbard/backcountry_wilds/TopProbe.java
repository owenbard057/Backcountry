package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import net.minecraft.SharedConstants;import net.minecraft.server.Bootstrap;
/** Developer-only: top block tally in a box, with one example of each. Args: seed x0 z0 x1 z1 */
public final class TopProbe{private TopProbe(){}
 public static void main(String[] a){SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();
  var w=new WorldgenContext(Long.parseLong(a[0]),"all",null,12,18,28);
  var tally=new java.util.TreeMap<String,Integer>();var ex=new java.util.HashMap<String,String>();
  for(int x=Integer.parseInt(a[1]);x<=Integer.parseInt(a[3]);x+=2)for(int z=Integer.parseInt(a[2]);z<=Integer.parseInt(a[4]);z+=2){var c=w.surface.sampleAt(x,z);
   String t=c.top().getBlock().getDescriptionId().replace("block.minecraft.","")+(c.water().wet()?"(wet)":"");tally.merge(t,1,Integer::sum);
   ex.put(t,String.format("%d %d slope=%.2f exp=%.2f soil=%d",x,z,c.slope(),w.terrain.bedrockExposureAt(x,z),c.soilDepth()));}
  tally.forEach((k,v)->System.out.println("TOP "+k+" "+v+" e.g. "+ex.get(k)));}}
