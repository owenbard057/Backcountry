package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.hydrology.engine.*;
import com.owenbard.backcountry_wilds.worldgen.*;
import java.util.*;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;

/** Normal-material same-coordinate comparisons; never opens a player save. */
public final class EnvironmentRestorationVisualTest {
    private record Site(int x,int z,double flowX,double flowZ){
        Site(int x,int z){this(x,z,1,0);}
    }
    private record Camera(int x,int y,int z,int aimX,int aimY,int aimZ){}
    private static Site detail(WorldgenContext model,Site nearby) {
        if(model.environmentalDetails==null)return nearby;
        return model.environmentalDetails.candidates(nearby.x()-256,nearby.z()-256,nearby.x()+256,nearby.z()+256).stream()
            .filter(c->c.piece().category()==com.owenbard.backcountry_wilds.environment.detail.DetailPiece.Category.DEADWOOD
                ||c.piece().category()==com.owenbard.backcountry_wilds.environment.detail.DetailPiece.Category.FOREST_FLOOR)
            .min(Comparator.comparingDouble(c->Math.hypot(c.x()-nearby.x(),c.z()-nearby.z())))
            .map(c->{System.out.println("RESTORATION_NATURAL_DETAIL id="+c.piece().id()+" x="+c.x()+" z="+c.z());return new Site(c.x(),c.z());}).orElse(nearby);
    }
    private static WorldgenContext world(ServerLevel level){return ((BackcountryChunkGenerator)level.getChunkSource().getGenerator()).context();}
    private static Site transition(WorldgenContext model) {
        for(int x=-6000;x<=6000;x+=64)for(int z=-3000;z<=3000;z+=64) {
            var weights=model.provinces.weightedInfluencesAt(x,z);
            if(weights.size()<2||weights.stream().mapToDouble(p->p.weight()).max().orElse(1)>.65
                ||model.terrain.tropicalInfluenceAt(x,z)>.05)continue;
            var s=model.surface.sampleAt(x,z);
            if(!s.water().wet()&&s.water().bedY()>110&&s.water().bedY()<245&&s.slope()<.55&&s.vegetation().canopyDensity()>.30) {
                System.out.println("RESTORATION_TRANSITION weights="+weights+" x="+x+" z="+z);return new Site(x,z);
            }
        }
        throw new AssertionError("No bounded dry temperate transition site");
    }
    private static Site forest(WorldgenContext model)throws ReflectiveOperationException {
        var field=HydrologyEngine.class.getDeclaredField("watershed");field.setAccessible(true);var routes=(WatershedEngine)field.get(model.hydrology);
        Site best=null;double score=-1;
        for(int cx=-1;cx<=1;cx++)for(int cz=-1;cz<=1;cz++)for(var course:routes.coursesAt(cx,cz)) {
            for(int i=1;i<course.points().size()-1;i++) {
                var p=course.points().get(i);
                int x=(int)Math.round(p.x()),z=(int)Math.round(p.z());var w=model.hydrology.columnAt(x,z);
                if(w.wet()&&w.waterY()>90&&w.waterY()<220&&model.vegetation.sampleAt(x+18,z+18).canopyDensity()>.4) {
                    double suitability=p.width()+(w.type()==WaterFeatureType.ROCKY_STREAM?8:0)-Math.abs(i/(double)course.points().size()-.6)*4;
                    if(suitability>score){var next=course.points().get(i+1);double vx=next.x()-p.x(),vz=next.z()-p.z(),length=Math.hypot(vx,vz);if(length<1)continue;score=suitability;best=new Site(x,z,vx/length,vz/length);}
                }
            }
        }
        if(best!=null)return best;
        for(int x=-1024;x<=1024;x+=96)for(int z=-1024;z<=1024;z+=96) {
            var s=model.surface.sampleAt(x,z);
            if(!s.water().wet()&&s.water().bedY()>100&&s.water().bedY()<220&&s.slope()<.3&&s.vegetation().canopyDensity()>.5)return new Site(x,z);
        }
        throw new AssertionError("No bounded forest comparison site");
    }
    private static Site aridSite(WorldgenContext model,boolean wall) {
        Site best=null;double bestScore=-Double.MAX_VALUE;
        for(int x=-1536;x<=1536;x+=64)for(int z=-1536;z<=1536;z+=64) {
            var s=model.surface.sampleAt(x,z);if(s.water().wet())continue;int h=s.water().bedY();
            if(wall) {
                if(h<170||h>380||s.slope()<.65)continue;
                double score=Math.min(s.slope(),2)*30+h*.08;
                if(score>bestScore){bestScore=score;best=new Site(x,z);}
            }else {
                if(h<80||h>200||s.slope()>.35)continue;
                double score=s.vegetation().canopyDensity()*6+s.slope()*.5-Math.hypot(x,z)/10000;
                if(score>bestScore){bestScore=score;best=new Site(x,z);}
            }
        }
        if(best==null)throw new AssertionError("No bounded arid "+(wall?"wall":"lowland")+" site");
        System.out.println("RESTORATION_ARID site="+(wall?"wall":"lowland")+" x="+best.x()+" z="+best.z());return best;
    }
    public static void run(ClientGameTestContext context) {
        int revision=Integer.getInteger("backcountry_wilds.visualTerrainRevision",3);
        int environment=revision>=4?5:revision==3?4:revision==2?3:2;
        String[] families=System.getProperty("backcountry_wilds.visualSites","great_northern_forest,northern_divide,granite_highlands").split(",");
        for(String text:System.getProperty("backcountry_wilds.visualSeeds","42").split(","))for(String family:families) {
            long seed=Long.parseLong(text.trim());var model=new WorldgenContext(seed,family,null,revision>=4?3:2,environment,revision);
            Site forest;
            try{forest=family.equals("all")?transition(model):family.equals("red_canyon_country")||family.equals("meadow_plains")?aridSite(model,false):forest(model);}catch(ReflectiveOperationException e){throw new AssertionError(e);}
            // Lock the inspected seed-42 coordinates across refinement passes.
            // The other seeds still discover their own bounded natural sites.
            if(seed==42)forest=switch(family) {
                case "great_northern_forest" -> new Site(1095,3635,-26/Math.hypot(26,32),32/Math.hypot(26,32));
                case "northern_divide" -> new Site(-720,3204,40/Math.hypot(40,10),-10/Math.hypot(40,10));
                case "granite_highlands" -> new Site(2148,-885,40/Math.hypot(40,11),11/Math.hypot(40,11));
                default -> forest;
            };
            Site face=family.equals("red_canyon_country")?aridSite(model,true):family.equals("northern_divide")?new Site(-771,-768):new Site(3,-768);
            String preset="restoration_"+family+"_"+revision;
            try(var game=context.worldBuilder().adjustSettings(settings->{
                settings.setName("Backcountry restoration "+family+" "+seed+" terrain"+revision);
                settings.setSeed(Long.toString(seed));settings.setAllowCommands(true);
                settings.setWorldType(settings.getNormalPresetList().stream().filter(p->p.preset().unwrapKey().orElseThrow().identifier().equals(Backcountry.id(preset))).findFirst().orElseThrow());
            }).create()) {
                int distance=10;
                context.runOnClient(client->{client.options.renderDistance().set(distance);if(!client.gui.hud.isHidden())client.gui.hud.toggle();client.options.broadcastOptions();});
                game.getServer().computeOnServer(server->{server.getPlayerList().setViewDistance(distance);var w=world(server.overworld());if(w.terrainRevision!=revision||w.environmentRevision!=environment)throw new AssertionError("Wrong visual revision");return true;});
                game.getServer().runCommand("gamemode spectator @a");game.getServer().runCommand("time set noon");game.getServer().runCommand("weather clear");
                game.getServer().runCommand("gamerule advance_time false");game.getServer().runCommand("gamerule advance_weather false");
                for(String view:family.equals("all")||family.equals("meadow_plains")?List.of("forest","player"):family.equals("red_canyon_country")?List.of("lowland","face","player"):family.equals("great_northern_forest")?List.of("forest","player","detail"):List.of("forest","face","player")) {
                    Site target=view.equals("face")?face:view.equals("detail")?detail(model,forest):forest;
                    Camera camera=game.getServer().computeOnServer(server->{
                        var level=server.overworld();var w=world(level);int tx=target.x(),tz=target.z();
                        level.getChunk(Math.floorDiv(tx,16),Math.floorDiv(tz,16));
                        int cx=tx-64,cz=tz-48;
                        if(view.equals("face")) {
                            double lowest=Double.POSITIVE_INFINITY;
                            for(int i=0;i<8;i++){double angle=i*Math.PI/4;int x=tx+(int)(Math.cos(angle)*56),z=tz+(int)(Math.sin(angle)*56);double h=w.terrain.elevationAt(x,z);if(h<lowest){lowest=h;cx=x;cz=z;}}
                        }else if(view.equals("detail")) {
                            int best=Integer.MAX_VALUE;
                            for(int r:new int[]{18,24,30})for(int i=0;i<16;i++) {
                                double angle=i*Math.PI/8;int x=tx+(int)(Math.cos(angle)*r),z=tz+(int)(Math.sin(angle)*r);
                                var water=w.hydrology.columnAt(x,z);if(water.wet())continue;
                                level.getChunk(Math.floorDiv(x,16),Math.floorDiv(z,16));int y=water.bedY()+2;
                                if(!level.getBlockState(new BlockPos(x,y,z)).isAir()||!level.getBlockState(new BlockPos(x,y+1,z)).isAir())continue;
                                int blocked=0,aim=w.hydrology.columnAt(tx,tz).bedY()+1;
                                for(int step=1;step<12;step++){double t=step/14.0;var state=level.getBlockState(new BlockPos((int)(x+(tx-x)*t),(int)(y+1.62+(aim-y-1.62)*t),(int)(z+(tz-z)*t)));if(!state.isAir())blocked+=state.isSolid()||state.is(net.minecraft.tags.BlockTags.LEAVES)?4:1;}
                                if(blocked<best){best=blocked;cx=x;cz=z;}
                            }
                            if(best==Integer.MAX_VALUE)throw new AssertionError("No open natural-detail camera");
                        }else if(view.equals("player")) {
                            boolean found=false;
                            for(int r=10;r<=40&&!found;r+=5)for(int i=0;i<16;i++) {
                                double angle=i*Math.PI/8;int x=tx+(int)(Math.cos(angle)*r),z=tz+(int)(Math.sin(angle)*r);var water=w.hydrology.columnAt(x,z);if(water.wet())continue;
                                level.getChunk(Math.floorDiv(x,16),Math.floorDiv(z,16));int y=water.bedY()+1;
                                if(level.getBlockState(new BlockPos(x,y,z)).isAir()&&level.getBlockState(new BlockPos(x,y+1,z)).isAir()){cx=x;cz=z;found=true;break;}
                            }
                            if(!found)throw new AssertionError("No unobstructed player-height bank");
                        }
                        level.getChunk(Math.floorDiv(cx,16),Math.floorDiv(cz,16));
                        int cy=view.equals("detail")?w.hydrology.columnAt(cx,cz).bedY()+2:view.equals("player")?w.hydrology.columnAt(cx,cz).bedY()+1:level.getHeight(Heightmap.Types.WORLD_SURFACE,cx,cz)+(view.equals("face")?5:42);
                        int aim=w.hydrology.columnAt(tx,tz).waterY();if(aim<w.hydrology.columnAt(tx,tz).bedY())aim=w.hydrology.columnAt(tx,tz).bedY();
                        if(view.equals("player")){tx+=(int)(target.flowX()*42);tz+=(int)(target.flowZ()*42);aim=cy;}
                        return new Camera(cx,cy,cz,tx,aim+(view.equals("face")?-3:view.equals("detail")?1:2),tz);
                    });
                    double yaw=-Math.toDegrees(Math.atan2(camera.aimX-camera.x,camera.aimZ-camera.z));
                    double pitch=Math.toDegrees(Math.atan2(camera.y+1.62-camera.aimY,Math.hypot(camera.aimX-camera.x,camera.aimZ-camera.z)));
                    game.getServer().runCommand("tp @a "+(camera.x+.5)+" "+camera.y+" "+(camera.z+.5)+" "+yaw+" "+pitch);
                    context.waitTicks(50);
                    context.waitFor(client->{
                        if(client.level==null)return false;int cx=Math.floorDiv(camera.x,16),cz=Math.floorDiv(camera.z,16);
                        for(int dx=-distance;dx<=distance;dx++)for(int dz=-distance;dz<=distance;dz++)
                            if(net.minecraft.server.level.ChunkTrackingView.isInViewDistance(cx,cz,distance,cx+dx,cz+dz)&&client.level.getChunk(cx+dx,cz+dz,net.minecraft.world.level.chunk.status.ChunkStatus.FULL,false)==null)return false;
                        return client.levelRenderer.hasRenderedAllSections();
                    },3600);
                    context.waitTicks(20);var shot=context.takeScreenshot("restoration-"+family+"-terrain"+revision+"-"+seed+"-"+view);
                    System.out.println("RESTORATION_VISUAL_COMPLETE family="+family+" seed="+seed+" revision="+revision+" view="+view+" camera="+camera+" screenshot="+shot.toAbsolutePath());
                }
            }
        }
    }
}
