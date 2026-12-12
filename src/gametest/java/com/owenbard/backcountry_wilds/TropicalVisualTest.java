package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.*;
import com.owenbard.backcountry_wilds.terrain.engine.TropicalIslandLandform;
import com.owenbard.backcountry_wilds.command.ProvinceLocator;
import com.owenbard.backcountry_wilds.core.noise.Hash64;
import com.owenbard.backcountry_wilds.hydrology.engine.WaterFeatureType;
import com.owenbard.backcountry_wilds.hydrology.engine.WatershedEngine;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import java.util.*;

/** Normal ecology acceptance in disposable actual mixed-preset worlds. */
public final class TropicalVisualTest {
    record Target(String name,int x,int z,int y){}
    record Camera(int x,int y,int z,int aimX,int aimY,int aimZ){}
    public static void run(ClientGameTestContext context) {
        int complete=0;
        String filter=System.getProperty("backcountry_wilds.visualSites","");
        for(String value:System.getProperty("backcountry_wilds.visualSeeds","8675309,-271828").split(",")) {
            long seed=Long.parseLong(value);
            try(var game=context.worldBuilder().adjustSettings(s->{
                s.setName("Backcountry tropical acceptance "+seed);s.setSeed(Long.toString(seed));s.setAllowCommands(true);
                s.setWorldType(s.getNormalPresetList().stream().filter(p->p.preset().unwrapKey().orElseThrow().identifier().equals(Backcountry.id("backcountry_wilds"))).findFirst().orElseThrow());
            }).create()) {
                context.runOnClient(c->{c.options.renderDistance().set(18);c.options.broadcastOptions();if(!c.gui.hud.isHidden())c.gui.hud.toggle();});
                game.getServer().computeOnServer(s->{s.getPlayerList().setViewDistance(18);return true;});
                game.getServer().runCommand("gamemode spectator @a");game.getServer().runCommand("time set noon");game.getServer().runCommand("weather clear");
                game.getServer().runCommand("gamerule advance_time false");game.getServer().runCommand("gamerule advance_weather false");
                List<Target> targets=game.getServer().computeOnServer(server->{
                    var w=((BackcountryChunkGenerator)server.overworld().getChunkSource().getGenerator()).context();
                    if(!w.terrain.hasTropicalProvider())throw new AssertionError("The selected preset has no Tropical Archipelago");
                    System.out.printf("TROPICAL RUNTIME layout=%d environment=%d terrain=%d%n",w.layoutRevision,w.environmentRevision,w.terrainRevision);
                    TropicalIslandLandform.Island major=null,volcano=null;
                    boolean needsVolcano=wanted(filter,"volcano")||wanted(filter,"volcano_context")||wanted(filter,"cay");
                    for(int radius=0;radius<=24&&(major==null||needsVolcano&&volcano==null);radius++)for(int gx=-radius;gx<=radius;gx++)for(int gz=-radius;gz<=radius;gz++) {
                        if(Math.max(Math.abs(gx),Math.abs(gz))!=radius)continue;
                        var i=w.terrain.tropical().islandAt(gx,gz);int x=(int)Math.round(i.x()),z=(int)Math.round(i.z());
                        if(w.terrain.tropicalInfluenceAt(x,z)<.999)continue;
                        if(i.volcano()){if(volcano==null)volcano=i;}else if(major==null)major=i;
                    }
                    if(major==null||needsVolcano&&volcano==null)throw new AssertionError("Missing mixed-preset island targets");
                    var out=new ArrayList<Target>();int mx=(int)Math.round(major.x()),mz=(int)Math.round(major.z());
                    out.add(new Target("island",mx,mz,w.terrain.elevationAt(mx,mz)));
                    int shoreX=0,shoreZ=0,reefX=0,reefZ=0,jungleX=0,jungleZ=0;double shore=1e9,reef=-1,jungle=1e9;
                    for(int dx=-950;dx<=950;dx+=16)for(int dz=-950;dz<=950;dz+=16) {
                        int x=mx+dx,z=mz+dz;if(w.terrain.tropicalInfluenceAt(x,z)<.98)continue;
                        int h=w.terrain.elevationAt(x,z);double slope=w.terrain.slopeAt(x,z);var g=w.terrain.tropical().geographyAt(x,z);
                        if(!g.smallCay()&&h>=65&&h<=71&&slope<.20){double score=Math.abs(h-67)+Math.hypot(dx,dz)*.001;if(score<shore){shore=score;shoreX=x;shoreZ=z;}}
                        if(h>=46&&h<=57&&g.reef()>reef&&slope<.3){reef=g.reef();reefX=x;reefZ=z;}
                        if(h>100&&h<150&&slope<.22){double score=Math.abs(h-120);if(score<jungle){jungle=score;jungleX=x;jungleZ=z;}}
                    }
                    if(shore==1e9||reef<.2||jungle==1e9)throw new AssertionError("Missing coast/reef/jungle targets");
                    out.add(new Target("shore",shoreX,shoreZ,w.terrain.elevationAt(shoreX,shoreZ)));
                    out.add(new Target("reef",reefX,reefZ,w.terrain.elevationAt(reefX,reefZ)+3));
                    out.add(new Target("jungle",jungleX,jungleZ,w.terrain.elevationAt(jungleX,jungleZ)+10));
                    out.add(new Target("palm",shoreX,shoreZ,w.terrain.elevationAt(shoreX,shoreZ)));
                    out.add(new Target("jungle_interior",jungleX,jungleZ,w.terrain.elevationAt(jungleX,jungleZ)));
                    if(volcano!=null){
                        int vx=(int)Math.round(volcano.x()),vz=(int)Math.round(volcano.z());
                        out.add(new Target("volcano",vx,vz,w.terrain.lavaPlaneAt(vx,vz)));
                        out.add(new Target("volcano_context",vx,vz,(int)Math.round(volcano.peak()*.65)));
                    }
                    if(wanted(filter,"cay"))out.add(cay(w,major,volcano));
                    if(wanted(filter,"small_chain")||wanted(filter,"small_cay_ground")) {
                        var chain=smallChain(w,mx,mz,false);
                        if(wanted(filter,"small_chain"))out.add(chain);
                        if(wanted(filter,"small_cay_ground"))out.add(new Target("small_cay_ground",chain.x(),chain.z(),chain.y()));
                    }
                    if(wanted(filter,"rock_chain")){var rocks=smallChain(w,mx,mz,true);out.add(new Target("rock_chain",rocks.x(),rocks.z(),rocks.y()));}
                    if(wanted(filter,"ocean"))out.add(ocean(w,mx,mz));
                    if(wanted(filter,"transition"))out.add(transition(w,mx,mz));
                    if(wanted(filter,"stream"))out.add(stream(w,mx,mz));
                    if(wanted(filter,"divide_mountains")||wanted(filter,"divide_cirque")) {
                        var mountains=ProvinceLocator.find(w,0,0,"northern_divide","mountains").orElseThrow(()->new AssertionError("Missing validated Divide mountain destination"));
                        out.add(new Target("divide_mountains",mountains.x(),mountains.z(),mountains.y()-3));
                        if(wanted(filter,"divide_cirque")) {
                            var cirque=ProvinceLocator.find(w,mountains.x(),mountains.z(),"northern_divide","cirque");
                            if(cirque.isPresent())out.add(new Target("divide_cirque",cirque.get().x(),cirque.get().z(),cirque.get().y()-3));
                            else System.out.println("TROPICAL_VISUAL_LANDMARK_ABSENT seed="+seed+" landmark=divide_cirque origin="+mountains.x()+","+mountains.z());
                        }
                    }
                    return List.copyOf(out);
                });
                for(var t:targets) {
                    if(!filter.isEmpty()&&!Arrays.asList(filter.split(",")).contains(t.name()))continue;
                    int view=t.name().equals("volcano_context")||t.name().equals("small_chain")||t.name().equals("rock_chain")?24:18;
                    context.runOnClient(client->{client.options.renderDistance().set(view);client.options.broadcastOptions();});
                    game.getServer().computeOnServer(server->{server.getPlayerList().setViewDistance(view);return true;});
                    var camera=game.getServer().computeOnServer(server->{
                        var w=((BackcountryChunkGenerator)server.overworld().getChunkSource().getGenerator()).context();
                        return camera(server.overworld(),w,t);
                    });
                    int cx=camera.x(),cy=camera.y(),cz=camera.z();
                    double horizontal=Math.hypot(camera.aimX()-cx,camera.aimZ()-cz);
                    double yaw=-Math.toDegrees(Math.atan2(camera.aimX()-cx,camera.aimZ()-cz));double pitch=Math.toDegrees(Math.atan2(cy+1.62-camera.aimY(),horizontal));
                    game.getServer().runCommand("tp @a "+(cx+.5)+" "+cy+" "+(cz+.5)+" "+yaw+" "+pitch);context.waitTicks(80);
                    context.waitFor(client->{
                        if(client.level==null)return false;int px=cx>>4,pz=cz>>4;
                        for(int x=-view;x<=view;x++)for(int z=-view;z<=view;z++)if(net.minecraft.server.level.ChunkTrackingView.isInViewDistance(px,pz,view,px+x,pz+z)&&client.level.getChunk(px+x,pz+z,net.minecraft.world.level.chunk.status.ChunkStatus.FULL,false)==null)return false;
                        return client.levelRenderer.hasRenderedAllSections();
                    },2400);
                    context.waitTicks(25);context.takeScreenshot("tropical-normal-"+seed+"-"+t.name());complete++;
                    System.out.println("TROPICAL_VISUAL_COMPLETE seed="+seed+" site="+t+" camera="+camera+" viewDistance="+view);
                }
            }
        }
        System.out.println("TROPICAL_VISUAL_RUN_COMPLETE cameras="+complete);
    }
    private static boolean wanted(String filter,String name){return filter.isEmpty()||Arrays.asList(filter.split(",")).contains(name);}
    private static double unit(long h){return(h>>>11)*0x1.0p-53;}
    private static Target smallChain(WorldgenContext world,int mx,int mz,boolean rocky) {
        int gx=Math.floorDiv(mx,TropicalIslandLandform.GROUP),gz=Math.floorDiv(mz,TropicalIslandLandform.GROUP);
        for(int radius=0;radius<=8;radius++)for(int dx=-radius;dx<=radius;dx++)for(int dz=-radius;dz<=radius;dz++) {
            if(Math.max(Math.abs(dx),Math.abs(dz))!=radius)continue;
            var cays=world.terrain.tropical().smallCaysAt(gx+dx,gz+dz);
            var dry=cays.stream().filter(c->{int x=(int)Math.round(c.x()),z=(int)Math.round(c.z());return world.terrain.tropicalInfluenceAt(x,z)>=.999&&world.terrain.tropical().geographyAt(x,z).smallCay()&&world.terrain.elevationAt(x,z)>=65;}).toList();
            if(dry.size()<3||dry.stream().allMatch(c->c.peak()>90)!=rocky)continue;
            var choices=rocky?dry:dry.stream().filter(c->c.peak()<90).toList();
            var middle=choices.get(choices.size()/2);int x=(int)Math.round(middle.x()),z=(int)Math.round(middle.z());
            System.out.println("TROPICAL_VISUAL_SMALL_CHAIN seed="+world.seed+" dryCays="+dry.size()+" descriptors="+cays);
            return new Target("small_chain",x,z,world.terrain.elevationAt(x,z));
        }
        throw new AssertionError("Missing actual close small-island chain in the mixed tropical province");
    }
    private static boolean naturalLeaf(BlockState state){return state.is(Blocks.JUNGLE_LEAVES)&&!state.getValue(LeavesBlock.PERSISTENT)&&state.getValue(LeavesBlock.DISTANCE)<=6;}
    private static Target cay(WorldgenContext w,TropicalIslandLandform.Island... groups) {
        for(var island:groups)for(int i=0;i<3;i++) {
            long salt=Hash64.mix(island.salt()+100+i);double distance=850+i*220,angle=island.angle()+.25+unit(salt)*.65;
            int x=(int)Math.round(island.x()+Math.cos(angle)*distance),z=(int)Math.round(island.z()+Math.sin(angle)*distance);
            int h=w.terrain.elevationAt(x,z);
            if(w.terrain.tropicalInfluenceAt(x,z)<.98||h<65||h>118||w.terrain.tropical().geographyAt(x,z).peak()!=110)continue;
            int water=0;
            for(int direction=0;direction<8;direction++){double a=direction*Math.PI/4;if(w.terrain.elevationAt(x+(int)(280*Math.cos(a)),z+(int)(280*Math.sin(a)))<64)water++;}
            if(water>=6)return new Target("cay",x,z,h);
        }
        throw new AssertionError("Missing small, sea-surrounded satellite/cay visual target");
    }
    private static Target ocean(WorldgenContext w,int mx,int mz) {
        for(int radius=1200;radius<=2400;radius+=160)for(int direction=0;direction<24;direction++) {
            double angle=direction*Math.PI/12;int x=mx+(int)(radius*Math.cos(angle)),z=mz+(int)(radius*Math.sin(angle));
            if(w.terrain.tropicalInfluenceAt(x,z)<.98||w.terrain.elevationAt(x,z)>32)continue;
            boolean open=true;
            for(int d=0;d<8;d++){double a=d*Math.PI/4;if(w.terrain.elevationAt(x+(int)(240*Math.cos(a)),z+(int)(240*Math.sin(a)))>=45)open=false;}
            if(open)return new Target("ocean",x,z,64);
        }
        throw new AssertionError("Missing open ocean crossing visual target");
    }
    private static Target transition(WorldgenContext w,int mx,int mz) {
        Target best=null;double score=Double.MAX_VALUE;
        for(int dx=-4200;dx<=4200;dx+=96)for(int dz=-4200;dz<=4200;dz+=96) {
            int x=mx+dx,z=mz+dz;double influence=w.terrain.tropicalInfluenceAt(x,z);
            if(influence<.25||influence>.75)continue;int h=w.terrain.elevationAt(x,z);
            if(h<66||h>170||w.terrain.slopeAt(x,z)>.45||w.hydrology.columnAt(x,z).wet())continue;
            // A measured mixed coast with a continental neighbor, rather than another pure island.
            boolean mainland=false;
            for(int d=0;d<8;d++){double a=d*Math.PI/4;int px=x+(int)(320*Math.cos(a)),pz=z+(int)(320*Math.sin(a));if(w.terrain.tropicalInfluenceAt(px,pz)<.12&&w.terrain.elevationAt(px,pz)>64)mainland=true;}
            double candidate=Math.abs(h-90)+Math.abs(influence-.5)*40+Math.hypot(dx,dz)*.002;
            if(mainland&&candidate<score){score=candidate;best=new Target("transition",x,z,h);}
        }
        if(best==null)throw new AssertionError("Missing measured mainland/tropical transition visual target");return best;
    }
    private static Target stream(WorldgenContext world,int mx,int mz) {
        try {
            var field=world.hydrology.getClass().getDeclaredField("watershed");field.setAccessible(true);
            var watershed=(WatershedEngine)field.get(world.hydrology);Target best=null;boolean fall=false;double distance=Double.MAX_VALUE;
            int cellX=Math.floorDiv(mx,2048),cellZ=Math.floorDiv(mz,2048);
            // Not every major island has a perennial course. Search progressively farther
            // through the actual mixed province, rather than requiring one beside its first peak.
            for(int radius:new int[]{3,6,9}) {
            for(int cx=cellX-radius;cx<=cellX+radius;cx++)for(int cz=cellZ-radius;cz<=cellZ+radius;cz++) {
            if(radius>3&&Math.max(Math.abs(cx-cellX),Math.abs(cz-cellZ))<=radius-3)continue;
            for(var course:watershed.coursesAt(cx,cz))for(int i=1;i<course.points().size();i++) {
                var a=course.points().get(i-1);var b=course.points().get(i);
                int x=(int)Math.round((a.x()+b.x())/2),z=(int)Math.round((a.z()+b.z())/2);double d=Math.hypot(x-mx,z-mz);
                if(world.terrain.tropicalInfluenceAt(x,z)<.999)continue;
                var water=world.hydrology.columnAt(x,z);
                if(!water.wet()||water.type()!=WaterFeatureType.CREEK||water.waterY()<=75)continue;
                boolean waterfall=water.waterfall()&&a.level()-b.level()>=4;
                if(best==null||waterfall&&!fall||waterfall==fall&&d<distance){best=new Target("stream",x,z,water.waterY());fall=waterfall;distance=d;}
            }
            }
            if(best!=null)break;
            }
            if(best==null)throw new AssertionError("No accepted pure-tropical creek above Y75 within the bounded mixed-world search");
            System.out.println("TROPICAL_VISUAL_STREAM seed="+world.seed+" target="+best+" waterfall="+fall+" distanceFromMajor="+distance);
            return best;
        }catch(ReflectiveOperationException e){throw new AssertionError("Cannot inspect the actual shared tropical watershed",e);}
    }
    private static void loadPatch(ServerLevel level,int x,int z,int radius) {
        for(int dx=-radius;dx<=radius;dx++)for(int dz=-radius;dz<=radius;dz++)level.getChunk((x>>4)+dx,(z>>4)+dz);
    }
    private static boolean cameraAir(ServerLevel level,int x,int y,int z) {
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)for(int dy=0;dy<=2;dy++)if(!level.getBlockState(new BlockPos(x+dx,y+dy,z+dz)).isAir())return false;
        return true;
    }
    private static boolean clearRay(ServerLevel level,int x,int y,int z,int tx,int ty,int tz) {
        int steps=(int)Math.ceil(Math.sqrt((tx-x)*(tx-x)+(ty-y)*(ty-y)+(tz-z)*(tz-z))*2);
        for(int i=1;i<steps-2;i++){double t=i/(double)steps;var p=new BlockPos((int)Math.floor(x+.5+(tx-x)*t),(int)Math.floor(y+1.62+(ty-y-1.62)*t),(int)Math.floor(z+.5+(tz-z)*t));if(!level.getBlockState(p).isAir())return false;}
        return true;
    }
    private static boolean visibleCrown(ServerLevel level,int x,int y,int z,int tx,int ty,int tz) {
        int steps=(int)Math.ceil(Math.sqrt((tx-x)*(tx-x)+(ty-y)*(ty-y)+(tz-z)*(tz-z))*2);
        for(int i=1;i<=steps;i++) {
            double t=i/(double)steps;var p=new BlockPos((int)Math.floor(x+.5+(tx-x)*t),(int)Math.floor(y+1.62+(ty-y-1.62)*t),(int)Math.floor(z+.5+(tz-z)*t));
            var state=level.getBlockState(p);if(state.isAir())continue;
            // The near face of this crown is visible; rays need not penetrate its leaves.
            return Math.abs(p.getY()-ty)<=4&&(p.getX()-tx)*(p.getX()-tx)+(p.getZ()-tz)*(p.getZ()-tz)<=49&&(naturalLeaf(state)||state.is(Blocks.JUNGLE_LOG));
        }
        return true;
    }
    private static boolean visibleWater(ServerLevel level,int x,int y,int z,Target t) {
        int steps=(int)Math.ceil(Math.sqrt((t.x()-x)*(t.x()-x)+(t.y()-y)*(t.y()-y)+(t.z()-z)*(t.z()-z))*2);
        for(int i=1;i<=steps;i++) {
            double q=i/(double)steps;var p=new BlockPos((int)Math.floor(x+.5+(t.x()-x)*q),(int)Math.floor(y+1.62+(t.y()-y-1.62)*q),(int)Math.floor(z+.5+(t.z()-z)*q));
            if(level.getBlockState(p).isAir())continue;
            return level.getFluidState(p).is(FluidTags.WATER)&&Math.abs(p.getY()-t.y())<=4&&(p.getX()-t.x())*(p.getX()-t.x())+(p.getZ()-t.z())*(p.getZ()-t.z())<=36;
        }
        return false;
    }
    private static Camera palmCamera(ServerLevel level,WorldgenContext w,Target t) {
        loadPatch(level,t.x(),t.z(),4);
        for(int radius=0;radius<=48;radius+=4)for(int dx=-radius;dx<=radius;dx+=2)for(int dz=-radius;dz<=radius;dz+=2) {
            if(Math.max(Math.abs(dx),Math.abs(dz))!=radius)continue;int x=t.x()+dx,z=t.z()+dz;
            var s=w.surface.sampleAt(x,z);int root=s.water().bedY()+1;
            if(!s.top().is(Blocks.SAND)||s.water().wet()||!level.getBlockState(new BlockPos(x,root+3,z)).is(Blocks.JUNGLE_LOG))continue;
            int crown=0,leaves=0,crownX=0,crownZ=0,crownLogs=0,highestLeaf=0;
            // Follow this rooted palm's connected upper skeleton; a nearby taller tree
            // must not move the framing point away from the actual palm crown.
            Set<BlockPos> logs=new HashSet<>();ArrayDeque<BlockPos> pending=new ArrayDeque<>();pending.add(new BlockPos(x,root+3,z));
            while(!pending.isEmpty()) {
                var p=pending.remove();if(!logs.add(p))continue;
                if(p.getY()>crown){crown=p.getY();crownX=0;crownZ=0;crownLogs=0;}
                if(p.getY()==crown){crownX+=p.getX();crownZ+=p.getZ();crownLogs++;}
                for(var direction:Direction.values()) {
                    var n=p.relative(direction);
                    if(Math.abs(n.getX()-x)<=6&&Math.abs(n.getZ()-z)<=6&&n.getY()>=root+3&&n.getY()<=root+19&&!logs.contains(n)&&level.getBlockState(n).is(Blocks.JUNGLE_LOG))pending.add(n);
                }
            }
            int aimX=(int)Math.round(crownX/(double)crownLogs),aimZ=(int)Math.round(crownZ/(double)crownLogs);
            for(int ox=-7;ox<=7;ox++)for(int oz=-7;oz<=7;oz++)for(int y=crown-4;y<=crown+3;y++)if(naturalLeaf(level.getBlockState(new BlockPos(aimX+ox,y,aimZ+oz)))){leaves++;highestLeaf=Math.max(highestLeaf,y);}
            if(crown<root+9||leaves<45)continue;
            BlockPos trunk=null;int closest=Integer.MAX_VALUE;
            for(var p:logs)if(p.getY()==root+6){int d=(p.getX()-x)*(p.getX()-x)+(p.getZ()-z)*(p.getZ()-z);if(d<closest){trunk=p;closest=d;}}
            if(trunk==null)continue;
            for(int distance:new int[]{18,22,26,30})for(int direction=0;direction<16;direction++) {
                double a=direction*Math.PI/8;int cx=x+(int)Math.round(distance*Math.cos(a)),cz=z+(int)Math.round(distance*Math.sin(a));
                level.getChunk(cx>>4,cz>>4);
                int ground=w.hydrology.columnAt(cx,cz).bedY();
                for(int rise=4;rise<=7;rise++) {
                    int cy=Math.max(ground+rise,66);
                    double horizontal=Math.hypot(aimX-cx,aimZ-cz),eye=cy+1.62;
                    double aimAngle=Math.toDegrees(Math.atan2(crown-eye,horizontal));
                    double baseAngle=Math.toDegrees(Math.atan2(root-1-eye,horizontal)),topAngle=Math.toDegrees(Math.atan2(highestLeaf-eye,horizontal));
                    // Aim at the measured crown center, stepping back if the whole rooted
                    // silhouette would exceed the default 70-degree vertical field of view.
                    if(aimAngle-baseAngle>33||topAngle-aimAngle>33)continue;
                    if(cameraAir(level,cx,cy,cz)&&clearRay(level,cx,cy,cz,trunk.getX(),trunk.getY(),trunk.getZ())&&visibleCrown(level,cx,cy,cz,aimX,crown,aimZ))return new Camera(cx,cy,cz,aimX,crown,aimZ);
                }
            }
        }
        throw new AssertionError("No actual coastal palm with an air camera and visible trunk/crown");
    }
    private static Camera interiorCamera(ServerLevel level,WorldgenContext w,Target t) {
        loadPatch(level,t.x(),t.z(),3);
        for(int radius=0;radius<=24;radius+=2)for(int dx=-radius;dx<=radius;dx+=2)for(int dz=-radius;dz<=radius;dz+=2) {
            if(Math.max(Math.abs(dx),Math.abs(dz))!=radius)continue;int x=t.x()+dx,z=t.z()+dz;var water=w.hydrology.columnAt(x,z);
            int y=water.bedY()+3;if(water.wet()||!cameraAir(level,x,y,z))continue;
            int leaves=0;
            for(int ox=-6;ox<=6;ox+=2)for(int oz=-6;oz<=6;oz+=2)for(int cy=y+3;cy<=y+24;cy+=2)if(naturalLeaf(level.getBlockState(new BlockPos(x+ox,cy,z+oz))))leaves++;
            if(leaves<55)continue;
            for(int distance=4;distance<=12;distance+=2)for(int direction=0;direction<16;direction++) {
                double a=direction*Math.PI/8;int tx=x+(int)Math.round(distance*Math.cos(a)),tz=z+(int)Math.round(distance*Math.sin(a));
                if(level.getBlockState(new BlockPos(tx,y+2,tz)).is(Blocks.JUNGLE_LOG)&&clearRay(level,x,y,z,tx,y+2,tz))return new Camera(x,y,z,tx,y+2,tz);
            }
        }
        throw new AssertionError("No actual jungle interior air camera at ground+3 among dense leaves and logs");
    }
    private static Camera streamCamera(ServerLevel level,WorldgenContext world,Target t) {
        loadPatch(level,t.x(),t.z(),3);
        if(!level.getFluidState(new BlockPos(t.x(),t.y(),t.z())).is(FluidTags.WATER))throw new AssertionError("Accepted creek target has no actual water: "+t);
        List<int[]> candidates=new ArrayList<>();candidates.add(new int[]{t.x()-25,t.z()-18});
        for(int distance:new int[]{26,20,14,10,6})for(int direction=0;direction<16;direction++) {
            double a=direction*Math.PI/8;candidates.add(new int[]{t.x()+(int)Math.round(distance*Math.cos(a)),t.z()+(int)Math.round(distance*Math.sin(a))});
        }
        for(var point:candidates) {
            var water=world.hydrology.columnAt(point[0],point[1]);if(water.wet())continue;
            for(int rise=4;rise<=8;rise++) {
                int y=water.bedY()+rise;
                if(cameraAir(level,point[0],y,point[1])&&visibleWater(level,point[0],y,point[1],t))return new Camera(point[0],y,point[1],t.x(),t.y(),t.z());
            }
        }
        // A natural opening immediately above the real water corridor also works for a
        // cascade whose dry banks are too wooded. No trees, banks or water are altered.
        for(var point:candidates) {
            if(Math.hypot(point[0]-t.x(),point[1]-t.z())>14)continue;
            var water=world.hydrology.columnAt(point[0],point[1]);if(!water.wet()||water.type()!=WaterFeatureType.CREEK)continue;
            for(int rise=6;rise<=12;rise+=3) {
                int y=Math.max(water.waterY(),t.y())+rise;
                if(cameraAir(level,point[0],y,point[1])&&visibleWater(level,point[0],y,point[1],t))return new Camera(point[0],y,point[1],t.x(),t.y(),t.z());
            }
        }
        throw new AssertionError("No natural air camera with a visible actual creek/cascade target: "+t);
    }
    private static Camera camera(ServerLevel level,WorldgenContext w,Target t) {
        if(t.name().equals("palm"))return palmCamera(level,w,t);
        if(t.name().equals("jungle_interior"))return interiorCamera(level,w,t);
        if(t.name().equals("stream"))return streamCamera(level,w,t);
        if(t.name().equals("small_cay_ground")) {
            var owner=w.terrain.tropical().smallCayAt(t.x(),t.z());
            if(owner==null)throw new AssertionError("Small-cay ground camera lost its owner");
            for(int radius=8;radius<=64;radius+=2)for(int direction=0;direction<16;direction++) {
                double angle=direction*Math.PI/8;int x=t.x()+(int)Math.round(radius*Math.cos(angle)),z=t.z()+(int)Math.round(radius*Math.sin(angle));
                var water=w.hydrology.columnAt(x,z);var cay=w.terrain.tropical().smallCayAt(x,z);
                if(cay==null||cay.salt()!=owner.salt()||water.wet()||water.bedY()<65||water.bedY()>69)continue;
                loadPatch(level,x,z,1);int y=water.bedY()+2;
                if(cameraAir(level,x,y,z))return new Camera(x,y,z,t.x(),t.y()+1,t.z());
            }
            throw new AssertionError("No dry player-height beach camera on the selected small cay");
        }
        if(t.name().equals("small_chain")||t.name().equals("rock_chain")) {
            var cays=w.terrain.tropical().smallCaysAt(Math.floorDiv(t.x(),TropicalIslandLandform.GROUP),Math.floorDiv(t.z(),TropicalIslandLandform.GROUP));
            // Descriptor jitter can cross a group boundary; locate the owning chain globally.
            if(cays.stream().noneMatch(c->Math.hypot(c.x()-t.x(),c.z()-t.z())<2)) {
                search:for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++) {
                    var candidate=w.terrain.tropical().smallCaysAt(Math.floorDiv(t.x(),TropicalIslandLandform.GROUP)+dx,Math.floorDiv(t.z(),TropicalIslandLandform.GROUP)+dz);
                    if(candidate.stream().anyMatch(c->Math.hypot(c.x()-t.x(),c.z()-t.z())<2)){cays=candidate;break search;}
                }
            }
            if(cays.size()<3)throw new AssertionError("Small chain camera lost its descriptors");
            var first=cays.getFirst();var last=cays.getLast();double angle=Math.atan2(last.z()-first.z(),last.x()-first.x())+Math.PI/2;
            int x=t.x()+(int)Math.round(130*Math.cos(angle)),z=t.z()+(int)Math.round(130*Math.sin(angle));
            level.getChunk(x>>4,z>>4);int height=level.getHeight(Heightmap.Types.WORLD_SURFACE,x,z);
            return new Camera(x,Math.max(height+10,t.y()+60),z,t.x(),t.name().equals("rock_chain")?t.y()-15:68,t.z());
        }
        if(t.name().equals("volcano_context")) {
            var island=w.terrain.tropical().islandAt(Math.floorDiv(t.x(),TropicalIslandLandform.GROUP),Math.floorDiv(t.z(),TropicalIslandLandform.GROUP));
            // Look across the short flank from its low coast, retaining ocean foreground
            // and the summit silhouette rather than enlarging a crater-only close-up.
            double angle=island.angle()+Math.PI/2;int x=t.x()+(int)Math.round(300*Math.cos(angle)),z=t.z()+(int)Math.round(300*Math.sin(angle));
            level.getChunk(x>>4,z>>4);int height=level.getHeight(Heightmap.Types.WORLD_SURFACE,x,z);
            return new Camera(x,Math.max(height+20,Math.clamp((int)Math.round(island.peak()*.56),110,160)),z,t.x(),t.y(),t.z());
        }
        if(t.name().equals("ocean"))return new Camera(t.x(),70,t.z(),t.x()+250,64,t.z()+160);
        int dx=switch(t.name()){case "reef"->12;case "volcano"->100;case "jungle"->20;case "shore"->80;case "cay"->160;case "transition"->95;case "divide_mountains"->140;case "divide_cirque"->95;default->260;};
        int dz=switch(t.name()){case "reef"->8;case "volcano"->75;case "jungle"->12;case "shore"->50;case "cay"->110;case "transition"->65;case "divide_mountains"->110;case "divide_cirque"->70;default->190;};
        int x=t.x()-dx,z=t.z()-dz;level.getChunk(x>>4,z>>4);
        int height=level.getHeight(Heightmap.Types.WORLD_SURFACE,x,z);
        int y=switch(t.name()){case "reef"->60;case "volcano"->t.y()+95;case "island"->Math.min(520,t.y()+180);case "divide_mountains"->Math.max(height+15,t.y()+25);case "divide_cirque"->Math.max(height+12,t.y()+70);case "cay"->Math.max(height+6,t.y()+45);default->Math.max(height+6,t.name().equals("jungle")?t.y()+15:t.y()+35);};
        return new Camera(x,y,z,t.x(),t.y(),t.z());
    }
}
