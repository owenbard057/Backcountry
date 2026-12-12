package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.BackcountryChunkGenerator;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import java.util.*;

/** Actual normal-preset comparisons; discovers targets after layout changes, never reuses old atlases. */
final class TerrainUpgradeVisualTest {
    record Target(String province,int x,int z,int height,boolean wilderness) {}
    static void run(ClientGameTestContext context) {
        int revision=Integer.parseInt(System.getProperty("backcountry_wilds.visualTerrainRevision","1"));
        String[] seeds=System.getProperty("backcountry_wilds.visualSeeds","8675309,-271828,314159265").split(",");
        String selected=System.getProperty("backcountry_wilds.visualSites","");int completed=0;
        for(String seedText:seeds) {
            long seed=Long.parseLong(seedText.trim());
            try(var game=context.worldBuilder().adjustSettings(settings->{
                settings.setName("Backcountry terrain comparison "+seed);settings.setSeed(Long.toString(seed));settings.setAllowCommands(true);
                settings.setWorldType(settings.getNormalPresetList().stream().filter(p->p.preset().unwrapKey().orElseThrow().identifier().equals(Backcountry.id("backcountry_wilds"))).findFirst().orElseThrow());
            }).create()) {
                context.runOnClient(client->{client.options.renderDistance().set(20);if(!client.gui.hud.isHidden())client.gui.hud.toggle();client.options.broadcastOptions();});
                game.getServer().computeOnServer(server->{server.getPlayerList().setViewDistance(20);return true;});
                game.getServer().runCommand("gamemode spectator @a");game.getServer().runCommand("time set noon");game.getServer().runCommand("weather clear");
                game.getServer().runCommand("gamerule advance_time false");game.getServer().runCommand("gamerule advance_weather false");
                var targets=game.getServer().computeOnServer(server->{
                    var world=((BackcountryChunkGenerator)server.overworld().getChunkSource().getGenerator()).context();
                    if(world.layoutRevision!=2||world.terrainRevision!=revision)throw new AssertionError("Wrong terrain preset revisions: expected terrain"+revision);
                    var result=new ArrayList<Target>();
                    for(String name:List.of("granite_highlands","red_canyon_country","great_northern_forest","northern_divide")) {
                        if(!selected.isEmpty()&&Arrays.stream(selected.split(",")).noneMatch(s->s.startsWith(name+"-")))continue;
                        double best=-1;int bx=0,bz=0;
                        for(int cx=-2;cx<=2;cx++)for(int cz=-2;cz<=2;cz++) {
                            var site=world.provinces.regionalSiteAt(cx,cz);if(!site.province().id().getPath().equals(name))continue;
                            int reach=name.equals("red_canyon_country")?1400:512;
                            for(int dx=-reach;dx<=reach;dx+=64)for(int dz=-reach;dz<=reach;dz+=64) {
                                int x=(int)site.seedX()+dx,z=(int)site.seedZ()+dz;
                                var base=world.terrain.baseSampleAt(x,z);if(!base.primaryProvince().id().getPath().equals(name)||base.primaryInfluence()<.98)continue;
                                double h=base.preciseElevation(),slope=Math.abs(world.terrain.baseSampleAt(x+16,z).preciseElevation()-world.terrain.baseSampleAt(x-16,z).preciseElevation())/32;
                                if(name.equals("red_canyon_country")){
                                    var canyon=world.terrain.redCanyon().sampleAt(x,z);
                                    if(canyon.canyon()<.12||canyon.plateau()<.35||h<105)continue;
                                }
                                double score=name.equals("red_canyon_country")?slope*80+h*.3:h+slope*12;
                                if(score>best){best=score;bx=x;bz=z;}
                            }
                        }
                        if(best<0)throw new AssertionError("No visual target "+name);
                        result.add(new Target(name,bx,bz,world.terrain.baseSampleAt(bx,bz).elevation(),false));
                        if(Arrays.asList(selected.split(",")).contains(name+"-wilderness")) {
                            double wildernessBest=-Double.MAX_VALUE;int wx=0,wz=0;
                            int desired=name.equals("red_canyon_country")?110:180;
                            for(int cx=-2;cx<=2;cx++)for(int cz=-2;cz<=2;cz++) {
                                var site=world.provinces.regionalSiteAt(cx,cz);if(!site.province().id().getPath().equals(name))continue;
                                for(int dx=-1400;dx<=1400;dx+=100)for(int dz=-1400;dz<=1400;dz+=100) {
                                    int x=(int)site.seedX()+dx,z=(int)site.seedZ()+dz;var base=world.terrain.baseSampleAt(x,z);
                                    if(!base.primaryProvince().id().getPath().equals(name)||base.primaryInfluence()<.98)continue;
                                    double slope=Math.abs(world.terrain.baseSampleAt(x+16,z).preciseElevation()-world.terrain.baseSampleAt(x-16,z).preciseElevation())/32;
                                    double score=-Math.abs(base.preciseElevation()-desired)+Math.min(.4,slope)*20;
                                    if(score>wildernessBest){wildernessBest=score;wx=x;wz=z;}
                                }
                            }
                            if(wildernessBest==-Double.MAX_VALUE)throw new AssertionError("No wilderness target "+name);
                            result.add(new Target(name,wx,wz,world.terrain.baseSampleAt(wx,wz).elevation(),true));
                        }
                    }
                    // Show a forested province first in normal-material runs so bare summit
                    // cameras cannot be mistaken for globally missing vegetation.
                    if(!Boolean.getBoolean("backcountry_wilds.uniformTerrain"))result.sort(Comparator.comparingInt(t->t.province().equals("great_northern_forest")?0:1));
                    return List.copyOf(result);
                });
                for(var target:targets)for(String view:target.wilderness()?List.of("wilderness"):List.of("aerial","face","ground")) {
                    String name=target.province()+"-"+view;
                    if(!selected.isEmpty()&&!Arrays.asList(selected.split(",")).contains(name))continue;
                    int cx=target.x()-(view.equals("ground")?65:220),cz=target.z()-(view.equals("ground")?45:140);
                    int cy=game.getServer().computeOnServer(server->{
                        var world=((BackcountryChunkGenerator)server.overworld().getChunkSource().getGenerator()).context();
                        int local=world.terrain.baseSampleAt(cx,cz).elevation();
                        if(view.equals("ground")) {
                            // Clear nearby foreground as well as the camera column: a
                            // protruding face beside the player can otherwise fill the view.
                            int actual=0;
                            for(int dx=-12;dx<=12;dx+=4)for(int dz=-12;dz<=12;dz+=4) {
                                int px=cx+dx,pz=cz+dz;
                                server.overworld().getChunk(Math.floorDiv(px,16),Math.floorDiv(pz,16));
                                actual=Math.max(actual,server.overworld().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,px,pz));
                            }
                            return Math.max(actual,Math.max(local,world.terrain.elevationAt(cx,cz)))+6;
                        }
                        return view.equals("aerial")?Math.max(target.height()+150,local+100):view.equals("wilderness")?Math.max(local+26,target.height()+18):Math.max(local+40,target.height()+15);
                    });
                    double yaw=-Math.toDegrees(Math.atan2(target.x()-cx,target.z()-cz));
                    double pitch=Math.toDegrees(Math.atan2(cy-target.height()+12,Math.hypot(target.x()-cx,target.z()-cz)));
                    game.getServer().runCommand("tp @a "+cx+" "+cy+" "+cz+" "+yaw+" "+pitch);
                    context.waitTicks(80);
                    context.waitFor(client->{
                        if(client.level==null)return false;int px=Math.floorDiv(cx,16),pz=Math.floorDiv(cz,16),radius=18;
                        for(int dx=-radius;dx<=radius;dx++)for(int dz=-radius;dz<=radius;dz++)
                            if(net.minecraft.server.level.ChunkTrackingView.isInViewDistance(px,pz,radius,px+dx,pz+dz)
                                &&client.level.getChunk(px+dx,pz+dz,net.minecraft.world.level.chunk.status.ChunkStatus.FULL,false)==null)return false;
                        return client.levelRenderer.hasRenderedAllSections();
                    },2400);
                    context.waitTicks(30);
                    String layers=System.getProperty("backcountry_wilds.terrainLayers","FULL"),material=Boolean.getBoolean("backcountry_wilds.uniformTerrain")?"stone":"normal";
                    context.takeScreenshot("terrain"+revision+"-"+layers+"-"+material+"-"+seed+"-"+name);completed++;
                    System.out.println("TERRAIN_VISUAL_COMPLETE seed="+seed+" site="+name+" target="+target+" camera="+cx+","+cy+","+cz);
                }
            }
        }
        System.out.println("TERRAIN_VISUAL_RUN_COMPLETE cameras="+completed);
    }
}
