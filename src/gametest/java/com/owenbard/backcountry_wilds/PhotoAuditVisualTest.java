package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.command.ProvinceLocator;
import com.owenbard.backcountry_wilds.worldgen.BackcountryChunkGenerator;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Normal-preset screenshots from deterministic cameras in disposable client worlds. */
final class PhotoAuditVisualTest {
    private static final long SEED=8675309;
    private static final int VIEW=20;
    private record Camera(int x,int y,int z,int targetX,int targetY,int targetZ) {}
    private record Pair(int dx,int dz) {}
    private static final Pair[] DIRECTIONS={new Pair(1,0),new Pair(-1,0),new Pair(0,1),new Pair(0,-1),
        new Pair(1,1),new Pair(-1,1),new Pair(1,-1),new Pair(-1,-1)};

    static void run(ClientGameTestContext context) {
        try(var game=context.worldBuilder().adjustSettings(settings->{
            settings.setName("Backcountry photo audit "+SEED);
            settings.setSeed(Long.toString(SEED));
            settings.setAllowCommands(true);
            settings.setWorldType(settings.getNormalPresetList().stream()
                .filter(entry->entry.preset().unwrapKey().orElseThrow().identifier().equals(Backcountry.id("backcountry_wilds")))
                .findFirst().orElseThrow());
        }).create()) {
            context.runOnClient(client->{
                client.options.renderDistance().set(VIEW);
                if(!client.gui.hud.isHidden())client.gui.hud.toggle();
                client.options.broadcastOptions();
            });
            game.getServer().computeOnServer(server->{server.getPlayerList().setViewDistance(VIEW);return true;});
            game.getServer().runCommand("gamemode spectator @a");
            game.getServer().runCommand("time set noon");
            game.getServer().runCommand("weather clear");
            game.getServer().runCommand("gamerule advance_time false");
            game.getServer().runCommand("gamerule advance_weather false");
            context.waitTicks(100);
            for(String name:System.getProperty("backcountry_wilds.visualSites","high_plateau,appalachian_highlands,cascade_wilderness").split(",")) {
                Camera camera=game.getServer().computeOnServer(server->{
                    var generator=(BackcountryChunkGenerator)server.overworld().getChunkSource().getGenerator();
                    var world=generator.context();
                    var anchor=ProvinceLocator.find(world,0,0,name).orElseThrow(()->new AssertionError("Missing "+name));
                    var result=name.equals("cascade_wilderness")?forestCamera(world,anchor):landscapeCamera(world,anchor,name);
                    System.out.println("PHOTO CAMERA "+name+" "+result+" anchor="+anchor+" layout="+world.layoutRevision
                        +" environment="+world.environmentRevision+" terrain="+world.terrainRevision);
                    // Load the exact destination synchronously before moving the
                    // player so the tracking tickets do not race initial generation.
                    server.overworld().getChunk(Math.floorDiv(result.x,16),Math.floorDiv(result.z,16));
                    return result;
                });
                double yaw=-Math.toDegrees(Math.atan2(camera.targetX-camera.x,camera.targetZ-camera.z));
                double pitch=Math.toDegrees(Math.atan2(camera.y-camera.targetY,
                    Math.hypot(camera.targetX-camera.x,camera.targetZ-camera.z)));
                game.getServer().runCommand("tp @a "+(camera.x+.5)+" "+camera.y+" "+(camera.z+.5)+" "+yaw+" "+pitch);
                context.waitTicks(35);
                context.waitFor(client->{
                    if(client.level==null)return false;
                    int cx=Math.floorDiv(camera.x,16),cz=Math.floorDiv(camera.z,16);
                    int tx=Math.floorDiv(camera.targetX,16),tz=Math.floorDiv(camera.targetZ,16);
                    if(client.level.getChunk(tx,tz,ChunkStatus.FULL,false)==null)return false;
                    int visibleCore=12;
                    for(int dx=-visibleCore;dx<=visibleCore;dx++)for(int dz=-visibleCore;dz<=visibleCore;dz++)
                        if(ChunkTrackingView.isInViewDistance(cx,cz,visibleCore,cx+dx,cz+dz)
                            &&client.level.getChunk(cx+dx,cz+dz,ChunkStatus.FULL,false)==null)return false;
                    return client.levelRenderer.hasRenderedAllSections();
                },4800);
                context.waitTicks(25);
                var screenshot=context.takeScreenshot("photo-audit-"+name);
                System.out.println("PHOTO CAPTURE "+name+" "+screenshot.toAbsolutePath());
            }
        }
    }

    private static Camera landscapeCamera(WorldgenContext world,ProvinceLocator.Location anchor,String province) {
        Camera chosen=null;
        double best=Double.NEGATIVE_INFINITY;
        boolean plateau=province.equals("high_plateau"),meadow=province.equals("meadow_plains");
        boolean appalachian=province.equals("appalachian_highlands");
        for(int x=anchor.x()-328;x<=anchor.x()+328;x+=41)for(int z=anchor.z()-328;z<=anchor.z()+328;z+=41) {
            if(!world.provinces.provinceAt(x,z).id().getPath().equals(province))continue;
            int target=world.terrain.baseSampleAt(x,z).elevation();
            for(var direction:DIRECTIONS) {
                int range=plateau?136:appalachian?160:84;
                int dx=direction.dx*range,dz=direction.dz*range,cx=x+dx,cz=z+dz;
                int near=world.terrain.baseSampleAt(cx,cz).elevation();
                int valley=world.terrain.baseSampleAt(x+dx/2,z+dz/2).elevation();
                if(meadow&&(target<104||near<104||valley<100))continue;
                if(plateau) {
                    valley=Math.min(valley,world.terrain.baseSampleAt(x+dx/4,z+dz/4).elevation());
                    valley=Math.min(valley,world.terrain.baseSampleAt(x+dx*3/4,z+dz*3/4).elevation());
                }
                double score=meadow?-Math.abs(target-near)-Math.abs(target-116)*.15:
                    (Math.min(near,target)-valley)*1.3+Math.min(near,target)*.26-Math.abs(near-target)*.20;
                if(score>best) {
                    best=score;
                    chosen=new Camera(cx,Math.max(near,64)+(plateau?36:appalachian?55:meadow?12:30),cz,x,
                        Math.max(64,target-(plateau?23:appalachian?0:10)),z);
                }
            }
        }
        if(chosen==null)throw new AssertionError("No camera for "+province);
        return chosen;
    }

    private static Camera forestCamera(WorldgenContext world,ProvinceLocator.Location anchor) {
        double best=Double.NEGATIVE_INFINITY;
        Camera result=null;
        for(int x=anchor.x()-180;x<=anchor.x()+180;x+=24)for(int z=anchor.z()-180;z<=anchor.z()+180;z+=24) {
            int h=world.terrain.elevationAt(x,z);
            if(h<66||h>253||world.terrain.slopeAt(x,z)>.40)continue;
            var sample=world.surface.sampleAt(x,z);
            if(sample.water().wet()||sample.soilDepth()==0)continue;
            double score=sample.vegetation().canopyDensity()-.25*sample.slope();
            if(score>best) {
                best=score;
                result=new Camera(x,h+46,z,x+64,world.terrain.elevationAt(x+64,z+32)+10,z+32);
            }
        }
        if(result==null)throw new AssertionError("No Cascade forest camera");
        return result;
    }
}
