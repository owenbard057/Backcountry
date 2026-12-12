package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;

/**
 * The lake basin search uses one priority flood to find the block-resolution spill height.
 * It must pick exactly the level (and therefore exactly the cells) that the original binary
 * search over fillLake picks, for every sink.
 */
final class LakeSpillChecks {
    static void run() throws Exception {
        int sinks=0,lakes=0;
        for(long seed:new long[]{8675309,42}) {
            var world=new WorldgenContext(seed,"all",null,8,12,com.owenbard.backcountry_wilds.core.WorldgenRevisions.TERRAIN);
            Field field=world.hydrology.getClass().getDeclaredField("watershed");field.setAccessible(true);
            Object watershed=field.get(world.hydrology);
            Class<?> type=watershed.getClass();
            Method node=type.getDeclaredMethod("node",int.class,int.class);node.setAccessible(true);
            Class<?> nodeType=node.getReturnType();
            Method basin=type.getDeclaredMethod("basin",nodeType);basin.setAccessible(true);
            Method fill=type.getDeclaredMethod("fillLake",nodeType,int.class,short[].class);fill.setAccessible(true);
            Method sink=nodeType.getDeclaredMethod("sink");sink.setAccessible(true);
            Method height=nodeType.getDeclaredMethod("height");height.setAccessible(true);
            Field settingsField=type.getDeclaredField("settings");settingsField.setAccessible(true);
            var settings=(com.owenbard.backcountry_wilds.hydrology.engine.HydrologyEngineSettings)settingsField.get(watershed);
            Field radiusField=type.getDeclaredField("LAKE_RADIUS");radiusField.setAccessible(true);
            Field stepField=type.getDeclaredField("STEP");stepField.setAccessible(true);
            int span=radiusField.getInt(watershed)*stepField.getInt(watershed)*2+1;
            // Routing nodes are 32 blocks apart: this covers about 5 km by 5 km per seed.
            for(int gx=-80;gx<=80;gx++)for(int gz=-80;gz<=80;gz++) {
                Object n=node.invoke(watershed,gx,gz);
                if(!(boolean)sink.invoke(n))continue;
                sinks++;
                Object found=basin.invoke(watershed,n);
                // The original search, verbatim apart from reflection.
                int sinkHeight=(int)height.invoke(n);
                Object expected=reference(watershed,type,n,sinkHeight,settings.maxLakeDepth(),span,fill);
                if(expected==null?found!=null:!expected.equals(found))
                    throw new AssertionError("Lake basin differs from the binary search at node "+gx+","+gz+" seed "+seed);
                if(found!=null)lakes++;
            }
        }
        if(lakes<20)throw new AssertionError("Too few lakes to compare: "+lakes);
        System.out.printf("LAKE SPILL PASS sinks=%d lakes=%d identical to the binary search%n",sinks,lakes);
    }

    private static Object reference(Object watershed,Class<?> type,Object n,int sinkHeight,int maxDepth,int span,Method fill) throws Exception {
        // The routing-grid level that bounds the search comes from the engine's own coarseLevel.
        Method coarse=null;
        for(var m:type.getDeclaredMethods())if(m.getName().equals("coarseLevel"))coarse=m;
        coarse.setAccessible(true);
        int level=(int)coarse.invoke(watershed,n);
        int low=sinkHeight+2,high=level;
        short[] heights=new short[span*span];Arrays.fill(heights,Short.MIN_VALUE);
        Object best=null;
        while(low<=high) {
            int middle=(low+high)>>>1;
            Object exact=fill.invoke(watershed,n,middle,heights);
            if(exact==null)high=middle-1;
            else {best=exact;low=middle+1;}
        }
        return best;
    }
}
