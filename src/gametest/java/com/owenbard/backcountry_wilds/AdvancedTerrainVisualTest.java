package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.terrain.landforms.AdvancedDivideLandform;
import com.owenbard.backcountry_wilds.worldgen.BackcountryChunkGenerator;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.levelgen.Heightmap;
import java.util.*;

/**
 * Disposable actual advanced Divide worlds. The scorecard is the advanced terrain design's
 * Debug/acceptance section: macro connected crowns/broad bases/U valleys; meso supported rock
 * faces/spurs/irregular snow; player grounded forest/floor/rock and no water or chunk seams.
 * Macro distance24 supplies a nominal384-block radius, not a500–1500-block panorama.
 * Run normal FULL first; uniformTerrain and advancedLayers are optional diagnostics.
 */
public final class AdvancedTerrainVisualTest {
    private record Site(String name,int x,int z,int h,double score) {}
    private record Targets(Site summit,Site shoulder,List<Site> valleys) {}
    private record Camera(int x,int y,int z,int aimX,int aimY,int aimZ,int logs) {}
    private AdvancedTerrainVisualTest() {}

    public static void run(ClientGameTestContext context) {
        Set<String> selected=new HashSet<>();
        for(String site:System.getProperty("backcountry_wilds.visualSites","macro,meso,player").split(","))selected.add(site.trim());
        if(!Set.of("macro","meso","player").containsAll(selected))throw new IllegalArgumentException("Advanced sites must be macro,meso,player");
        int macroDistance=Integer.getInteger("backcountry_wilds.advancedVisualDistance",24);
        if(macroDistance<12||macroDistance>32)throw new IllegalArgumentException("advancedVisualDistance must be12..32");
        String layer=System.getProperty("backcountry_wilds.advancedLayers","FULL");
        String material=Boolean.getBoolean("backcountry_wilds.uniformTerrain")?"stone":"normal";
        int completed=0;
        for(String value:System.getProperty("backcountry_wilds.visualSeeds","8675309,-271828,314159265").split(",")) {
            long seed=Long.parseLong(value.trim());
            try(var game=context.worldBuilder().adjustSettings(settings->{
                settings.setName("Backcountry advanced Divide acceptance "+seed);
                settings.setSeed(Long.toString(seed));settings.setAllowCommands(true);
                settings.setWorldType(settings.getNormalPresetList().stream()
                    .filter(p->p.preset().unwrapKey().orElseThrow().identifier().equals(Backcountry.id("advanced_divide")))
                    .findFirst().orElseThrow(()->new AssertionError("Missing development preset backcountry_wilds:advanced_divide")));
            }).create()) {
                context.runOnClient(client->{if(!client.gui.hud.isHidden())client.gui.hud.toggle();});
                game.getServer().runCommand("gamemode spectator @a");
                game.getServer().runCommand("time set noon");game.getServer().runCommand("weather clear");
                game.getServer().runCommand("gamerule advance_time false");game.getServer().runCommand("gamerule advance_weather false");
                Targets targets=game.getServer().computeOnServer(server->{
                    var world=world(server.overworld());
                    if(server.overworld().getSeed()!=seed||world.terrainRevision!=2||world.environmentRevision!=2
                        ||world.provinces.registeredProvinces().size()!=1
                        ||!world.provinces.registeredProvinces().getFirst().id().getPath().equals("northern_divide"))
                        throw new AssertionError("Advanced visual acceptance requires a pure terrain2/environment2 Divide world");
                    System.out.println("ADVANCED_VISUAL_WORLD seed="+server.overworld().getSeed()+" layout="+world.layoutRevision
                        +" terrain="+world.terrainRevision+" environment="+world.environmentRevision+" families="+world.provinces.registeredProvinces().size());
                    return discover(world);
                });
                for(String site:List.of("macro","meso","player")) {
                    if(!selected.contains(site))continue;
                    int distance=site.equals("macro")?macroDistance:12;
                    context.runOnClient(client->{client.options.renderDistance().set(distance);client.options.broadcastOptions();});
                    game.getServer().computeOnServer(server->{server.getPlayerList().setViewDistance(distance);return true;});
                    Camera camera=game.getServer().computeOnServer(server->camera(server.overworld(),world(server.overworld()),targets,site));
                    double yaw=-Math.toDegrees(Math.atan2(camera.aimX()-camera.x(),camera.aimZ()-camera.z()));
                    double pitch=Math.toDegrees(Math.atan2(camera.y()+1.62-camera.aimY(),Math.hypot(camera.aimX()-camera.x(),camera.aimZ()-camera.z())));
                    game.getServer().runCommand("tp @a "+(camera.x()+.5)+" "+camera.y()+" "+(camera.z()+.5)+" "+yaw+" "+pitch);
                    context.waitTicks(80);
                    context.waitFor(client->{
                        if(client.level==null)return false;
                        int cx=Math.floorDiv(camera.x(),16),cz=Math.floorDiv(camera.z(),16);
                        // Minecraft tracks a rounded footprint; requiring a square waits for chunks never sent.
                        for(int dx=-distance;dx<=distance;dx++)for(int dz=-distance;dz<=distance;dz++)
                            if(net.minecraft.server.level.ChunkTrackingView.isInViewDistance(cx,cz,distance,cx+dx,cz+dz)
                                &&client.level.getChunk(cx+dx,cz+dz,net.minecraft.world.level.chunk.status.ChunkStatus.FULL,false)==null)return false;
                        if(client.level.getChunk(Math.floorDiv(camera.aimX(),16),Math.floorDiv(camera.aimZ(),16),net.minecraft.world.level.chunk.status.ChunkStatus.FULL,false)==null)return false;
                        return client.levelRenderer.hasRenderedAllSections();
                    },3600);
                    context.waitTicks(30);
                    int effective=context.computeOnClient(client->client.options.getEffectiveRenderDistance());
                    var screenshot=context.takeScreenshot("advanced-divide-"+layer+"-"+material+"-"+seed+"-"+site);completed++;
                    System.out.println("ADVANCED_VISUAL_COMPLETE seed="+seed+" site="+site+" layer="+layer+" material="+material
                        +" camera="+camera+" yaw="+yaw+" pitch="+pitch+" requestedDistance="+distance+" effectiveDistance="+effective
                        +" nominalVisibleRadius="+(effective*16)+" targetHorizontalDistance="+Math.hypot(camera.aimX()-camera.x(),camera.aimZ()-camera.z())
                        +" screenshot="+screenshot.toAbsolutePath()
                        +" macroLimit=local-range-context-not-500-to-1500-block-panorama");
                }
            }
        }
        System.out.println("ADVANCED_VISUAL_RUN_COMPLETE cameras="+completed+" scorecard=advanced-terrain-design-Debug-acceptance");
    }
    private static WorldgenContext world(ServerLevel level) {
        return ((BackcountryChunkGenerator)level.getChunkSource().getGenerator()).context();
    }
    private static Targets discover(WorldgenContext world) {
        var profile=world.provinces.registeredProvinces().getFirst().terrain().advancedProfile();
        // FULL raw H0 selects identical prototype locations even when the rendered diagnostic layer changes.
        var raw=new AdvancedDivideLandform(world.seed,profile,AdvancedDivideLandform.Stage.FULL);
        Site summit=null;
        for(int x=-3072;x<=3072;x+=128)for(int z=-3072;z<=3072;z+=128) {
            var f=raw.fieldsAt(x,z);if(f.mountainEnvelope()<.48||f.primaryRidge()<.30||f.valley()>.4)continue;
            int connected=0;
            for(int direction=0;direction<8;direction++){double angle=direction*Math.PI/4;var n=raw.fieldsAt(x+(int)(96*Math.cos(angle)),z+(int)(96*Math.sin(angle)));if(n.mountainEnvelope()>.4&&n.height()>f.height()-95)connected++;}
            if(connected<4)continue;
            double score=f.height()+f.primaryRidge()*25+connected*5-f.valley()*30;
            if(summit==null||score>summit.score())summit=new Site("summit",x,z,(int)Math.round(f.height()),score);
        }
        if(summit==null)throw new AssertionError("No connected advanced Divide H0 mountain prototype in bounded raw survey");
        Site coarse=summit;
        for(int dx=-96;dx<=96;dx+=16)for(int dz=-96;dz<=96;dz+=16) {
            int x=coarse.x()+dx,z=coarse.z()+dz;var f=raw.fieldsAt(x,z);
            if(f.valley()>.4||f.mountainEnvelope()<.48)continue;
            double score=f.height()+f.primaryRidge()*25+20-f.valley()*30;
            if(score>summit.score())summit=new Site("summit",x,z,(int)Math.round(f.height()),score);
        }
        var valleys=new ArrayList<Site>();Site shoulder=null;
        for(int radius=64;radius<=1024;radius+=64)for(int direction=0;direction<24;direction++) {
            double angle=direction*Math.PI/12;int x=summit.x()+(int)Math.round(radius*Math.cos(angle)),z=summit.z()+(int)Math.round(radius*Math.sin(angle));
            var f=raw.fieldsAt(x,z);double slope=rawSlope(raw,x,z);
            if(radius<=256&&f.height()<summit.h()-20&&f.height()>summit.h()-140&&slope>.25&&slope<1.5) {
                double score=-Math.abs(f.height()-(summit.h()-75))-Math.abs(radius-160)*.1+slope*10;
                if(shoulder==null||score>shoulder.score())shoulder=new Site("shoulder",x,z,(int)Math.round(f.height()),score);
            }
            if(f.height()>=105&&f.height()<=275&&f.valley()>.35&&slope<.45)
                valleys.add(new Site("valley",x,z,(int)Math.round(f.height()),f.valley()*30-Math.abs(f.height()-195)-radius*.01));
        }
        valleys.sort(Comparator.comparingDouble(Site::score).reversed());
        if(shoulder==null||valleys.isEmpty())throw new AssertionError("Prototype lacks a mountain shoulder or forest-height U valley");
        var chosen=List.copyOf(valleys.subList(0,Math.min(16,valleys.size())));
        System.out.println("ADVANCED_VISUAL_TARGETS seed="+world.seed+" rawStage=FULL summit="+summit+" shoulder="+shoulder+" valleyCandidates="+chosen);
        return new Targets(summit,shoulder,chosen);
    }
    private static double rawSlope(AdvancedDivideLandform raw,int x,int z) {
        return Math.hypot(raw.fieldsAt(x+8,z).height()-raw.fieldsAt(x-8,z).height(),raw.fieldsAt(x,z+8).height()-raw.fieldsAt(x,z-8).height())/16;
    }
    private static void loadPatch(ServerLevel level,int x,int z,int radius) {
        for(int dx=-radius;dx<=radius;dx++)for(int dz=-radius;dz<=radius;dz++)level.getChunk(Math.floorDiv(x,16)+dx,Math.floorDiv(z,16)+dz);
    }
    private static boolean air(ServerLevel level,int x,int y,int z) {
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)for(int dy=0;dy<=2;dy++)
            if(!level.getBlockState(new BlockPos(x+dx,y+dy,z+dz)).isAir())return false;
        return true;
    }
    private static Camera camera(ServerLevel level,WorldgenContext world,Targets targets,String site) {
        if(site.equals("player"))return playerCamera(level,world,targets);
        Site aim=site.equals("macro")?targets.summit():targets.shoulder();
        Site valley=targets.valleys().getFirst();double angle=Math.atan2(valley.z()-aim.z(),valley.x()-aim.x());
        int offset=site.equals("macro")?280:100;
        int x=aim.x()+(int)Math.round(offset*Math.cos(angle)),z=aim.z()+(int)Math.round(offset*Math.sin(angle));
        loadPatch(level,x,z,1);loadPatch(level,aim.x(),aim.z(),1);
        int height=level.getHeight(Heightmap.Types.WORLD_SURFACE,x,z);
        int actualAim=level.getHeight(Heightmap.Types.OCEAN_FLOOR,aim.x(),aim.z());
        int y=site.equals("macro")?Math.max(height+25,actualAim+70):Math.max(height+10,actualAim+18);
        // Normal and layer runs use actual generated height, rather than an obsolete FULL target altitude.
        int aimY=site.equals("macro")?actualAim-35:actualAim+4;
        if(!air(level,x,y,z))throw new AssertionError("Advanced panorama camera is obstructed");
        return new Camera(x,y,z,aim.x(),aimY,aim.z(),0);
    }
    private static Camera playerCamera(ServerLevel level,WorldgenContext world,Targets targets) {
        boolean normal=!world.uniformTerrain;
        int attempted=0;
        for(var candidate:targets.valleys()) {
            if(attempted>=10)break;
            var surface=world.surface.sampleAt(candidate.x(),candidate.z());
            if(surface.water().wet()||normal&&surface.vegetation().canopyDensity()<.20)continue;
            attempted++;loadPatch(level,candidate.x(),candidate.z(),3);
            for(int radius=0;radius<=32;radius+=4)for(int dx=-radius;dx<=radius;dx+=4)for(int dz=-radius;dz<=radius;dz+=4) {
                if(Math.max(Math.abs(dx),Math.abs(dz))!=radius)continue;
                int x=candidate.x()+dx,z=candidate.z()+dz;var water=world.hydrology.columnAt(x,z);int y=water.bedY()+1;
                if(water.wet()||!air(level,x,y,z))continue;
                if(normal&&!level.getBlockState(new BlockPos(x,y-1,z)).is(BlockTags.DIRT))continue;
                int logs=0;
                for(int ox=-16;ox<=16;ox+=2)for(int oz=-16;oz<=16;oz+=2)for(int dy=2;dy<=20;dy+=3)
                    if(level.getBlockState(new BlockPos(x+ox,y+dy,z+oz)).is(BlockTags.LOGS))logs++;
                if(normal&&logs<2)continue;
                double angle=Math.atan2(targets.shoulder().z()-z,targets.shoulder().x()-x);
                // The mountain-facing direction can put a nearby valley wall in
                // the entire frame despite an unobstructed camera block. Choose
                // a real player-height sightline before evaluating forest detail.
                double best=-1,heading=angle;
                for(int direction=0;direction<16;direction++) {
                    double a=angle+direction*Math.PI/8;int visible=0;
                    for(int distance=2;distance<=20;distance+=2) {
                        int vx=x+(int)Math.round(distance*Math.cos(a)),vz=z+(int)Math.round(distance*Math.sin(a));
                        if(level.getBlockState(new BlockPos(vx,y+1,vz)).isSolid())break;
                        visible=distance;
                    }
                    double score=visible-Math.abs(Math.atan2(Math.sin(a-angle),Math.cos(a-angle)))*.1;
                    if(score>best){best=score;heading=a;}
                }
                if(best<10)continue;
                angle=heading;
                int tx=x+(int)Math.round(30*Math.cos(angle)),tz=z+(int)Math.round(30*Math.sin(angle));
                return new Camera(x,y,z,tx,y+3,tz,logs);
            }
        }
        throw new AssertionError("No actual dry player-height air camera among forested advanced valley logs; attempted="+attempted);
    }
}
