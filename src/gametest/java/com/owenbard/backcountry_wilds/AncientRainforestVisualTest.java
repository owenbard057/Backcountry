package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.*;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;

/** Actual Pacific coast and forest views, using the same provider and decoration as production. */
public final class AncientRainforestVisualTest {
    public static void run(ClientGameTestContext context){
        long seed=Long.parseLong(System.getProperty("backcountry_wilds.visualSeeds","42").split(",")[0]);
        var model=new WorldgenContext(seed,"ancient_rainforest",null,6,8,5);int[] forest=null,coast=null,stack=null,beach=null;double beachScore=-1;
        for(int x=-2400;x<=2400;x+=32)for(int z=-2400;z<=2400;z+=32){var g=model.terrain.rainforest().coastAt(x,z);double h=model.terrain.rainforest().sampleAt(x,z).height();
            if(stack==null&&g.stack()>.8&&h>84)stack=new int[]{x,z};
            if(coast==null&&g.distance()>12&&g.distance()<40&&g.headland()>.7)coast=new int[]{x,z};
            if(g.beach()>.9&&g.distance()>45&&g.distance()<130&&g.stack()<.1&&h<63.5){
                double score=g.tidePool();for(int dx=-64;dx<=64;dx+=32)for(int dz=-64;dz<=64;dz+=32){var b=model.terrain.rainforest().coastAt(x+dx,z+dz);if(b.stack()>.7)score+=1;if(b.tidePool()>.4)score+=.2;}
                if(score>beachScore){beachScore=score;beach=new int[]{x,z};}
            }
            if(forest==null&&g.distance()>300&&g.distance()<900&&h>80&&h<180&&model.terrain.slopeAt(x,z)<.2){var s=model.surface.sampleAt(x,z);if(!s.water().wet()&&s.soilDepth()>0&&s.vegetation().canopyDensity()>.7)forest=new int[]{x,z};}}
        if(forest==null||coast==null||stack==null||beach==null)throw new AssertionError("No reference comparison sites");
        final int[] f=forest,c=coast,s=stack,b=beach;
        try(var game=context.worldBuilder().adjustSettings(settings->{settings.setName("Ancient Rainforest reference "+seed);settings.setSeed(Long.toString(seed));settings.setAllowCommands(true);settings.setWorldType(settings.getNormalPresetList().stream().filter(p->p.preset().unwrapKey().orElseThrow().identifier().equals(Backcountry.id("ancient_test"))).findFirst().orElseThrow());}).create()){
            game.getServer().runCommand("gamemode spectator @a");game.getServer().runCommand("time set noon");game.getServer().runCommand("weather clear");game.getServer().runCommand("gamerule advance_time false");game.getServer().runCommand("gamerule advance_weather false");
            context.runOnClient(client->{if(!client.gui.hud.isHidden())client.gui.hud.toggle();client.options.renderDistance().set(12);client.options.broadcastOptions();});
            game.getServer().computeOnServer(server->{server.getPlayerList().setViewDistance(12);return true;});
            for(String view:System.getProperty("backcountry_wilds.visualSites","coast,offshore,forest,player").split(",")){
                int[] camera=game.getServer().computeOnServer(server->{var level=server.overworld();var w=((BackcountryChunkGenerator)level.getChunkSource().getGenerator()).context();int[] p=view.equals("coast")?c:view.equals("offshore")?s:view.equals("beach")?b:f;
                    int x=p[0],z=p[1],y=w.terrain.elevationAt(x,z),cx=x-78,cz=z-65,cy=y+67,aim=y+32;
                    if(view.equals("coast")||view.equals("offshore")){var g=w.terrain.rainforest().coastAt(x,z);cx=x-(int)Math.round(g.normalX()*145);cz=z-(int)Math.round(g.normalZ()*145);cy=view.equals("coast")?78:86;aim=view.equals("coast")?y-12:y-10;}
                    if(view.equals("beach")){var g=w.terrain.rainforest().coastAt(x,z);cx=x-(int)Math.round(g.normalX()*110+g.normalZ()*45);cz=z-(int)Math.round(g.normalZ()*110-g.normalX()*45);cy=Math.max(96,w.terrain.elevationAt(cx,cz)+18);aim=65;}
                    if(view.equals("player")){boolean open=false;for(int r=0;r<=40&&!open;r+=4)for(int i=0;i<16;i++){double a=i*Math.PI/8;int bx=x+(int)(Math.cos(a)*r),bz=z+(int)(Math.sin(a)*r);var water=w.hydrology.columnAt(bx,bz);if(water.wet())continue;level.getChunk(Math.floorDiv(bx,16),Math.floorDiv(bz,16));int by=water.bedY()+1;if(level.getBlockState(new BlockPos(bx,by,bz)).isAir()&&level.getBlockState(new BlockPos(bx,by+1,bz)).isAir()){cx=bx;cz=bz;cy=by;aim=cy+5;open=true;break;}}if(!open)throw new AssertionError("No ground camera in rainforest");}
                    return view.equals("player")?new int[]{cx,cy,cz,cx+12,cy+2,cz+18}:new int[]{cx,cy,cz,x,aim,z};});
                double yaw=-Math.toDegrees(Math.atan2(camera[3]-camera[0],camera[5]-camera[2])),pitch=Math.toDegrees(Math.atan2(camera[1]+1.62-camera[4],Math.hypot(camera[3]-camera[0],camera[5]-camera[2])));
                game.getServer().runCommand("tp @a "+(camera[0]+.5)+" "+camera[1]+" "+(camera[2]+.5)+" "+yaw+" "+pitch);
                context.waitTicks(60);context.waitFor(client->{if(client.level==null)return false;int cx=Math.floorDiv(camera[0],16),cz=Math.floorDiv(camera[2],16);for(int dx=-12;dx<=12;dx++)for(int dz=-12;dz<=12;dz++)if(net.minecraft.server.level.ChunkTrackingView.isInViewDistance(cx,cz,12,cx+dx,cz+dz)&&client.level.getChunk(cx+dx,cz+dz,net.minecraft.world.level.chunk.status.ChunkStatus.FULL,false)==null)return false;return client.levelRenderer.hasRenderedAllSections();},4800);
                context.waitTicks(20);var image=context.takeScreenshot("ancient-"+seed+"-"+view);System.out.println("RAINFOREST VISUAL "+view+" camera="+java.util.Arrays.toString(camera)+" image="+image.toAbsolutePath());
            }
        }
    }
}
