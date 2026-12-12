package com.owenbard.backcountry_wilds;

import com.google.gson.Gson;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import com.owenbard.backcountry_wilds.worldgen.BackcountryChunkGenerator;

/** Multi-seed acceptance views from the real player-facing preset; disposable worlds only. */
public final class BackcountryVisualTest implements FabricClientGameTest {
    record Site(String name,int x,int z,double angle,int aimY,int cameraX,int cameraZ,int cameraY) {}
    record Survey(long seed,Site[] sites) {}
    @Override public void runTest(ClientGameTestContext context) {
        if(System.getProperty("backcountry_wilds.visualProvince","").equals("photo-audit")){PhotoAuditVisualTest.run(context);return;}
        if(System.getProperty("backcountry_wilds.visualProvince","").equals("tree-audit")){TreeAuditVisualTest.run(context);return;}
        if(System.getProperty("backcountry_wilds.visualProvince","").equals("showcase")){ShowcaseVisualTest.run(context);return;}
        if(System.getProperty("backcountry_wilds.visualProvince","").equals("natural")){NaturalTerrainVisualTest.run(context);return;}
        if(System.getProperty("backcountry_wilds.visualProvince","").equals("ancient")){AncientRainforestVisualTest.run(context);return;}
        if(System.getProperty("backcountry_wilds.visualProvince","").equals("cascade")){CascadeVisualTest.run(context);return;}
        if(System.getProperty("backcountry_wilds.visualProvince","").equals("restoration")){EnvironmentRestorationVisualTest.run(context);return;}
        if(System.getProperty("backcountry_wilds.visualProvince","").equals("advanced")){AdvancedTerrainVisualTest.run(context);return;}
        if(System.getProperty("backcountry_wilds.visualProvince","").equals("tropical")){TropicalVisualTest.run(context);return;}
        if(System.getProperty("backcountry_wilds.visualProvince","").equals("terrain")){TerrainUpgradeVisualTest.run(context);return;}
        boolean northern=System.getProperty("backcountry_wilds.visualProvince","").equals("northern");
        boolean divide=System.getProperty("backcountry_wilds.visualProvince","").equals("divide");
        context.runOnClient(client -> client.options.renderDistance().set(northern?20:24));
        String atlas=divide?"divide-locations.json":northern?"northern-locations.json":"red-correction-locations.json";
        Survey[] surveys;
        try(var stream=BackcountryVisualTest.class.getResourceAsStream("/"+atlas)) {
            if(stream==null)throw new AssertionError("Missing visual atlas");
            surveys=new Gson().fromJson(new InputStreamReader(stream,StandardCharsets.UTF_8),Survey[].class);
        }catch(java.io.IOException e){throw new AssertionError(e);}
        for(var survey:surveys)try(var game=context.worldBuilder().adjustSettings(settings -> {
            settings.setName("Backcountry province acceptance "+survey.seed());
            settings.setSeed(Long.toString(survey.seed()));settings.setAllowCommands(true);
            settings.setWorldType(settings.getNormalPresetList().stream()
                .filter(p->p.preset().unwrapKey().orElseThrow().identifier().equals(Backcountry.id("backcountry_wilds")))
                .findFirst().orElseThrow());
        }).create()) {
            context.runOnClient(client -> {
                client.options.renderDistance().set(northern?20:24);
                client.options.broadcastOptions();
                System.out.println("VISUAL effective render distance="+client.options.getEffectiveRenderDistance());
            });
            game.getServer().computeOnServer(server -> {
                server.getPlayerList().setViewDistance(northern?20:24);
                System.out.println("VISUAL server view="+server.getPlayerList().getViewDistance()+" player requested="+server.getPlayerList().getPlayers().getFirst().requestedViewDistance());
                return true;
            });
            game.getServer().runCommand("gamemode spectator @a");
            game.getServer().runCommand("time set noon");game.getServer().runCommand("weather clear");
            game.getServer().runCommand("gamerule advance_time false");
            game.getServer().runCommand("gamerule advance_weather false");
            for(var site:survey.sites()) {
                String requested=System.getProperty("backcountry_wilds.visualSites","");
                if(!requested.isEmpty()&&!java.util.Arrays.asList(requested.split(",")).contains(site.name()))continue;
                int cx=site.cameraX(),cz=site.cameraZ();
                final int cameraX=cx,cameraZ=cz;
                int[] heights=game.getServer().computeOnServer(server->{
                    if(server.overworld().getSeed()!=survey.seed())throw new AssertionError("Wrong visual seed");
                    var gen=(BackcountryChunkGenerator)server.overworld().getChunkSource().getGenerator();
                    int targetHeight=gen.context().terrain.elevationAt(site.x(),site.z());
                    System.out.println("VISUAL terrain "+site.name()+" model="+targetHeight+" actual="+server.overworld().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR,site.x(),site.z())+" provinces="+gen.context().provinces.registeredProvinces().size());
                    return new int[]{gen.context().terrain.elevationAt(cameraX,cameraZ),targetHeight};
                });
                int cy=site.cameraY();
                double yaw=-Math.toDegrees(Math.atan2(site.x()-cx,site.z()-cz));
                double pitch=Math.toDegrees(Math.atan2(cy-site.aimY(),Math.hypot(site.x()-cx,site.z()-cz)));
                game.getServer().runCommand("tp @a "+cx+" "+cy+" "+cz+" "+yaw+" "+pitch);
                context.waitTicks(160);
                // Minecraft sends a rounded tracking footprint, not Fabric's full
                // square. Require its complete interior plus the target chunk.
                context.waitFor(client -> {
                    if(client.level==null||!client.level.hasChunk(Math.floorDiv(site.x(),16),Math.floorDiv(site.z(),16)))return false;
                    int px=Math.floorDiv(cameraX,16),pz=Math.floorDiv(cameraZ,16),radius=(northern?20:24)-2;
                    for(int dx=-radius;dx<=radius;dx++)for(int dz=-radius;dz<=radius;dz++)
                        if(net.minecraft.server.level.ChunkTrackingView.isInViewDistance(px,pz,radius,px+dx,pz+dz)
                            &&client.level.getChunk(px+dx,pz+dz,net.minecraft.world.level.chunk.status.ChunkStatus.FULL,false)==null)return false;
                    return client.levelRenderer.hasRenderedAllSections();
                },2400);
                context.waitTicks(40);
                context.takeScreenshot((divide?"divide-":northern?"northern-":"red-correction-")+survey.seed()+"-"+site.name());
                System.out.println("VISUAL: "+survey.seed()+" "+site.name());
            }
        }
    }
}
