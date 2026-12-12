package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.util.*;

/** New environment revision must not silently change old saved worlds. */
final class ConnectedWaterChecks {
    static WorldgenContext fresh(long seed,String mode) throws Exception {
        try {
            return WorldgenContext.class.getConstructor(long.class,String.class,List.class,int.class,int.class)
                .newInstance(seed,mode,null,1,1);
        }catch(NoSuchMethodException e){throw new AssertionError("Connected water and geology need an independent saved environment revision",e);}
    }
    static void revision() throws Exception {
        var fresh=fresh(8675309,"granite_highlands");
        var old=new WorldgenContext(8675309,"granite_highlands");
        check(WorldgenContext.class.getField("environmentRevision").getInt(fresh)==1,"Fresh environment revision lost");
        check(WorldgenContext.class.getField("environmentRevision").getInt(old)==0,"Legacy environment default changed");
        for(int x=-4096;x<=4096;x+=256)for(int z=-4096;z<=4096;z+=256)
            check(old.terrain.sampleAt(x,z).equals(fresh.terrain.sampleAt(x,z)),"Hydrology/palette revision resized Granite mountains");
        System.out.println("Independent environment revision and unchanged Granite terrain: PASS");
    }
    static boolean terracotta(net.minecraft.world.level.block.state.BlockState state) {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().contains("terracotta");
    }
    static void network() throws Exception {
        for(long seed:MultiProvinceChecks.SEEDS)for(String mode:List.of("granite_highlands","great_northern_forest")) {
            var w=fresh(seed,mode);
            var field=w.hydrology.getClass().getDeclaredField("watershed");field.setAccessible(true);var watershed=field.get(w.hydrology);
            java.lang.reflect.Method courses;
            try {courses=watershed.getClass().getMethod("coursesAt",int.class,int.class);}
            catch(NoSuchMethodException e){throw new AssertionError("Need cached persistent source-to-outlet courses, not short sliding-catchment fragments",e);}
            int found=0,wet=0,leaks=0,checked=0;double longest=0;
            for(int cx=-2;cx<=2;cx++)for(int cz=-2;cz<=2;cz++) {
                for(Object course:(List<?>)courses.invoke(watershed,cx,cz)) {
                    double length=(double)course.getClass().getMethod("length").invoke(course);longest=Math.max(longest,length);found++;
                    check(length>=1200,"Short fragment accepted as a perennial course");
                    var points=(List<?>)course.getClass().getMethod("points").invoke(course);double previous=999;int actualPrevious=999;
                    for(int i=0;i<points.size();i+=4) {
                        Object p=points.get(i);int x=(int)Math.round((double)p.getClass().getMethod("x").invoke(p)),z=(int)Math.round((double)p.getClass().getMethod("z").invoke(p));
                        int level=(int)p.getClass().getMethod("level").invoke(p);check(level<=previous,"Perennial course climbs downstream");previous=level;
                        var water=w.hydrology.columnAt(x,z);checked++;if(water.wet())wet++;
                        if(water.wet()){check(water.waterY()<=actualPrevious+1,"Actual water climbs at a river/lake join");actualPrevious=water.waterY();}
                        if(!water.wet()||water.waterfall())continue;
                        for(int[] d:new int[][]{{1,0},{-1,0},{0,1},{0,-1}}) {
                            var bank=w.hydrology.columnAt(x+d[0],z+d[1]);
                            if(!bank.wet()&&bank.bedY()<water.waterY())leaks++;
                        }
                        if(i%16==0&&i+1<points.size()) {
                            Object q=points.get(i+1);double dx=(double)q.getClass().getMethod("x").invoke(q)-x,dz=(double)q.getClass().getMethod("z").invoke(q)-z;
                            double norm=Math.max(.001,Math.hypot(dx,dz)),width=(double)p.getClass().getMethod("width").invoke(p);
                            for(int side:new int[]{-1,1})for(double offset=width-2;offset<=width+3;offset++) {
                                int bx=(int)Math.round(x-dz/norm*offset*side),bz=(int)Math.round(z+dx/norm*offset*side);
                                var edge=w.hydrology.columnAt(bx,bz);if(!edge.wet()||edge.waterfall())continue;
                                for(int[] d:new int[][]{{1,0},{-1,0},{0,1},{0,-1}}) {
                                    var bank=w.hydrology.columnAt(bx+d[0],bz+d[1]);
                                    if(!bank.wet()&&bank.bedY()<edge.waterY())leaks++;
                                    if(!bank.wet())check(bank.bedY()<=w.terrain.elevationAt(bx+d[0],bz+d[1])+2,"Containment built a raised water rail");
                                }
                            }
                        }
                    }
                }
            }
            System.out.println("Connected courses seed="+seed+" province="+mode+" courses="+found+" longest="+longest+" wet="+wet+"/"+checked+" dry bank leaks="+leaks+" route failures="+watershed.getClass().getMethod("routeDiagnostics").invoke(watershed));
            check(found>0&&longest>=1600&&wet==checked&&leaks==0,"Missing long connected river, dry gaps, or overflowing banks");
        }
    }
    static void palette() throws Exception {
        for(long seed:MultiProvinceChecks.SEEDS) {
            var w=fresh(seed,"red_canyon_country");int count=0,clay=0,sandstone=0;var colors=new HashSet<String>();
            for(int x=-8192;x<=8192;x+=256)for(int z=-8192;z<=8192;z+=256)for(int y=75;y<=230;y+=11) {
                var state=w.surface.rockAt(x,y,z);count++;
                if(terracotta(state)){clay++;colors.add(state.toString());}
                if(state.is(net.minecraft.world.level.block.Blocks.SANDSTONE)||state.is(net.minecraft.world.level.block.Blocks.RED_SANDSTONE))sandstone++;
            }
            System.out.println("New Red geology seed="+seed+" terracotta="+clay+" sandstone="+sandstone+" total="+count+" colors="+colors.size());
            check(clay>count*.60&&sandstone>count*.08&&sandstone<count*.40&&colors.size()>=4,"Red formations need varied terracotta-dominant strata with restrained sandstone");
            var all=fresh(seed,"all");int mixed=0;
            for(int x=-32000;x<=32000;x+=256)for(int z=-32000;z<=32000;z+=512) {
                double influence=all.surface.redInfluence(x,z);if(influence<.04||influence>.96)continue;mixed++;
                for(int y:new int[]{85,120,180,240})check(!all.surface.rockAt(x,y,z).is(net.minecraft.world.level.block.Blocks.RED_SANDSTONE),"Orange sandstone used in province transition");
            }
            check(mixed>100,"No transitions tested");
        }
    }
    static void redRivers() throws Exception {
        for(long seed:MultiProvinceChecks.SEEDS) {
            var w=fresh(seed,"red_canyon_country");int checked=0,wet=0,washes=0;
            var drainage=w.terrain.redCanyon().tributaries();
            for(int x=-8192;x<=8192;x+=256)for(int z=-8192;z<=8192;z+=256) {
                double px=x,pz=z;
                for(int i=0;i<8;i++) {
                    double v=drainage.majorFieldAt(px,pz),gx=(drainage.majorFieldAt(px+16,pz)-drainage.majorFieldAt(px-16,pz))/32,
                        gz=(drainage.majorFieldAt(px,pz+16)-drainage.majorFieldAt(px,pz-16))/32,n=gx*gx+gz*gz;
                    if(n<1e-10)break;double scale=Math.min(1,128/Math.max(1,Math.abs(v)/Math.sqrt(n)));
                    px-=v*gx/n*scale;pz-=v*gz/n*scale;
                }
                int bx=(int)Math.round(px),bz=(int)Math.round(pz);
                if(Math.abs(drainage.majorFieldAt(bx,bz))<.001&&w.terrain.redCanyon().sampleAt(bx,bz).canyon()>.95) {
                    checked++;var water=w.hydrology.columnAt(bx,bz);if(water.wet()&&water.type()==com.owenbard.backcountry_wilds.hydrology.engine.WaterFeatureType.RIVER)wet++;
                    for(int dx=-18;dx<=18;dx+=3)for(int dz=-18;dz<=18;dz+=3) {
                        var p=w.hydrology.columnAt(bx+dx,bz+dz);if(!p.wet())continue;
                        for(int[] d:new int[][]{{1,0},{-1,0},{0,1},{0,-1}}) {
                            var bank=w.hydrology.columnAt(bx+dx+d[0],bz+dz+d[1]);
                            check(bank.wet()||bank.bedY()>=p.waterY(),"Major canyon river leaks across bank");
                            if(!bank.wet())check(bank.bedY()<=w.terrain.elevationAt(bx+dx+d[0],bz+dz+d[1])+2,"Raised canyon water rail");
                        }
                    }
                }
                var water=w.hydrology.columnAt(x,z);
                if(water.type()==com.owenbard.backcountry_wilds.hydrology.engine.WaterFeatureType.DRY_WASH) {
                    washes++;check(w.terrain.elevationAt(x,z)-water.bedY()<=2,"Deep dry wash");
                    check(w.surface.sampleAt(x,z).top().is(net.minecraft.world.level.block.Blocks.GRAVEL),"Dry wash lacks gravel");
                }
            }
            System.out.println("Red main canyon rivers seed="+seed+" wet="+wet+"/"+checked+" gravel washes="+washes);
            check(checked>30&&wet==checked&&washes>0,"Large Red canyons still dry");
        }
    }
    static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
}
