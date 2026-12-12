package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/** Developer-only: water columns lying under ground in Red Canyon places. Args: seed */
public final class RedWaterProbe {
    private RedWaterProbe(){}
    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();
        long seed=Long.parseLong(args[0]);
        for(int terrain:new int[]{16,17}) {
            var world=new WorldgenContext(seed,"all",null,8,12,terrain);
            var red=new WorldgenContext(seed,"all",null,8,12,17).terrain.redCanyon();
            int buried=0;
            for(int gx=-8;gx<=8;gx++)for(int gz=-8;gz<=8;gz++) {
                var place=red.placeInCell(gx,gz);if(place==null)continue;
                for(int dx=-720;dx<=720;dx+=48)for(int dz=-720;dz<=720;dz+=48) {
                    int x=place.x()+dx,z=place.z()+dz;
                    if(!place.id().equals(red.topographyAt(x,z)))continue;
                    int y=world.terrain.elevationAt(x,z);var water=world.hydrology.columnAt(x,z);
                    var land=world.terrain.redCanyon().sampleAt(x,z);if(water.wet()&&land.canyon()<.85&&y>water.waterY()+1){buried++;
                        System.out.printf("BURIED %s %d,%d ground=%d water=%d..%d type=%s canyon=%.2f red=%.0f%n",place.id(),x,z,y,water.bedY(),water.waterY(),water.type(),
                            world.terrain.redCanyon().sampleAt(x,z).canyon(),world.terrain.redCanyon().sampleAt(x,z).height());}
                }
            }
            System.out.printf("TERRAIN %d buried=%d%n",terrain,buried);
        }
    }
}
