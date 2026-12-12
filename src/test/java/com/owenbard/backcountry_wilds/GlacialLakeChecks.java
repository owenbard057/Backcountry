package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.hydrology.engine.WaterColumn;
import com.owenbard.backcountry_wilds.surface.engine.SurfaceEngine;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;

/** Only accepted, very high alpine reservoirs get ice, with irregular partial snow. */
public final class GlacialLakeChecks {
    public static void main(String[] args)throws Exception{run();}
    public static void run()throws Exception{
        SurfaceEngine.class.getMethod("waterBlockAt",int.class,int.class,int.class,WaterColumn.class);
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();
        int totalIce=0,totalSnow=0;
        for(long seed:new long[]{8675309,-271828,314159265}){
            var w=new WorldgenContext(seed,"northern_divide",null,2,2,2);int ice=0,snow=0;double highest=0;
            search:for(int cx=-6;cx<=6;cx++)for(int cz=-6;cz<=6;cz++)for(var basin:w.terrain.divide().chainAt(cx,cz).basins()){
                highest=Math.max(highest,basin.level());if(basin.level()<315)continue;
                for(int dx=-24;dx<=24;dx+=4)for(int dz=-24;dz<=24;dz+=4){
                    int x=(int)Math.round(basin.x())+dx,z=(int)Math.round(basin.z())+dz;var water=w.hydrology.columnAt(x,z);
                    if(!water.wet())continue;var top=w.surface.waterBlockAt(x,water.waterY(),z,water);
                    if(top.is(Blocks.PACKED_ICE))ice++;else if(top.is(Blocks.SNOW_BLOCK))snow++;
                    if(water.waterY()-water.bedY()>3&&!w.surface.waterBlockAt(x,water.waterY()-2,z,water).is(Blocks.WATER))throw new AssertionError("Frozen cover filled entire lake");
                    if(!top.is(Blocks.WATER)&&water.waterY()-water.bedY()>=2&&!w.surface.waterBlockAt(x,water.waterY()-1,z,water).is(Blocks.PACKED_ICE))throw new AssertionError("Snow/ice has no supporting ice layer");
                }
                if(ice>30&&snow>30)break search;
            }
            totalIce+=ice;totalSnow+=snow;
            var warm=new WorldgenContext(seed,"northern_divide",null,2,2,1);
            var fixture=new WaterColumn(320,335,com.owenbard.backcountry_wilds.hydrology.engine.WaterFeatureType.ALPINE_LAKE,false,0,0);
            if(!warm.surface.waterBlockAt(0,335,0,fixture).is(Blocks.WATER))throw new AssertionError("Legacy lake froze");
            System.out.println("PASS glacial cover seed="+seed+" highestAcceptedBasin="+highest+" ice="+ice+" snow="+snow);
        }
        if(totalIce<30||totalSnow<30)throw new AssertionError("No actual high glacial lake cover found; ice="+totalIce+" snow="+totalSnow);
    }
}
