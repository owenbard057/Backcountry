package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.*;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;
/** Bounded actual geometry and player-level forest comparisons to Cascade reference photographs. */
public final class CascadeVisualTest {
    public static void run(ClientGameTestContext context){
        int environment=Integer.getInteger("backcountry_wilds.visualEnvironmentRevision",6);
        for(String seedText:System.getProperty("backcountry_wilds.visualSeeds","42").split(",")){
            long seed=Long.parseLong(seedText.trim());var model=new WorldgenContext(seed,"cascade_wilderness",null,4,environment,5);
            int px=0,pz=0,fx=0,fz=0;double peak=0;boolean found=false;
            for(int x=-1400;x<=1400;x+=64)for(int z=-1400;z<=1400;z+=64){double h=model.terrain.baseSampleAt(x,z).preciseElevation();if(h>peak){peak=h;px=x;pz=z;}
                if(!found&&h<225&&model.terrain.slopeAt(x,z)<.3){var s=model.surface.sampleAt(x,z);if(!s.water().wet()&&s.soilDepth()>0&&s.vegetation().canopyDensity()>.75){fx=x;fz=z;found=true;}}}
            if(!found)throw new AssertionError("No Cascade forest camera");
            final int summitX=px,summitZ=pz,forestX=fx,forestZ=fz;
            try(var game=context.worldBuilder().adjustSettings(settings->{settings.setName("Cascade reference "+seed);settings.setSeed(Long.toString(seed));settings.setAllowCommands(true);settings.setWorldType(settings.getNormalPresetList().stream().filter(p->p.preset().unwrapKey().orElseThrow().identifier().equals(Backcountry.id(environment>=7?"cascade_lush_test":"cascade_test"))).findFirst().orElseThrow());}).create()){
                game.getServer().runCommand("gamemode spectator @a");game.getServer().runCommand("time set noon");game.getServer().runCommand("weather clear");game.getServer().runCommand("gamerule advance_time false");game.getServer().runCommand("gamerule advance_weather false");
                context.runOnClient(client->{if(!client.gui.hud.isHidden())client.gui.hud.toggle();});
                for(String view:System.getProperty("backcountry_wilds.visualSites","macro,forest,player").split(",")){
                    int distance=view.equals("macro")?24:10;context.runOnClient(client->{client.options.renderDistance().set(distance);client.options.broadcastOptions();});
                    int[] camera=game.getServer().computeOnServer(server->{server.getPlayerList().setViewDistance(distance);var level=server.overworld();var w=((BackcountryChunkGenerator)level.getChunkSource().getGenerator()).context();
                        int tx=view.equals("macro")?summitX:forestX,tz=view.equals("macro")?summitZ:forestZ,cx=tx-45,cz=tz-35;
                        if(view.equals("macro")){double low=999;for(int i=0;i<16;i++){double a=i*Math.PI/8;int x=tx+(int)(Math.cos(a)*230),z=tz+(int)(Math.sin(a)*230);double h=w.terrain.elevationAt(x,z);if(h<low){low=h;cx=x;cz=z;}}}
                        if(view.equals("player")){boolean open=false;for(int radius=8;radius<=40&&!open;radius+=4)for(int i=0;i<16;i++){double a=i*Math.PI/8;int x=tx+(int)(Math.cos(a)*radius),z=tz+(int)(Math.sin(a)*radius);var water=w.hydrology.columnAt(x,z);if(water.wet())continue;level.getChunk(Math.floorDiv(x,16),Math.floorDiv(z,16));int y=water.bedY()+1;if(level.getBlockState(new BlockPos(x,y,z)).isAir()&&level.getBlockState(new BlockPos(x,y+1,z)).isAir()){cx=x;cz=z;open=true;break;}}if(!open)throw new AssertionError("No forest floor camera");}
                        level.getChunk(Math.floorDiv(cx,16),Math.floorDiv(cz,16));int y=view.equals("player")?w.hydrology.columnAt(cx,cz).bedY()+1:level.getHeight(Heightmap.Types.WORLD_SURFACE,cx,cz)+(view.equals("macro")?80:28);
                        int aim=view.equals("player")?y+2:w.hydrology.columnAt(tx,tz).bedY()+(view.equals("macro")?-35:12);return new int[]{cx,y,cz,tx,aim,tz};});
                    // Include the crown and adjoining valleys, rather than looking almost vertically up one face.
                    if(view.equals("macro"))camera[1]=Math.max(camera[1],camera[4]+65);
                    double yaw=-Math.toDegrees(Math.atan2(camera[3]-camera[0],camera[5]-camera[2])),pitch=Math.toDegrees(Math.atan2(camera[1]+1.62-camera[4],Math.hypot(camera[3]-camera[0],camera[5]-camera[2])));
                    game.getServer().runCommand("tp @a "+(camera[0]+.5)+" "+camera[1]+" "+(camera[2]+.5)+" "+yaw+" "+pitch);
                    context.waitTicks(60);context.waitFor(client->{if(client.level==null)return false;int cx=Math.floorDiv(camera[0],16),cz=Math.floorDiv(camera[2],16);for(int dx=-distance;dx<=distance;dx++)for(int dz=-distance;dz<=distance;dz++)if(net.minecraft.server.level.ChunkTrackingView.isInViewDistance(cx,cz,distance,cx+dx,cz+dz)&&client.level.getChunk(cx+dx,cz+dz,net.minecraft.world.level.chunk.status.ChunkStatus.FULL,false)==null)return false;return client.levelRenderer.hasRenderedAllSections();},4800);
                    context.waitTicks(20);var screenshot=context.takeScreenshot("cascade-"+seed+"-"+view);System.out.println("CASCADE VISUAL view="+view+" camera="+java.util.Arrays.toString(camera)+" nominalRadius="+(distance*16)+" screenshot="+screenshot.toAbsolutePath());
                }
            }
        }
    }
}
