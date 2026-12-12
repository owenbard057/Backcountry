package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.BackcountryChunkGenerator;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/** Natural-terrain overhaul views from the real player-facing preset (layout 7 / env 9 / terrain 6). */
final class NaturalTerrainVisualTest {
    private NaturalTerrainVisualTest(){}
    /** target x/z, camera offset from target, camera height above the higher of the two grounds. */
    record Site(String name,int x,int z,int dx,int dz,int lift) {}
    private static final long SEED=8675309L;
    private static final Site[] SITES={
        new Site("mountain-gullies",560,940,-260,-200,70),
        new Site("granite-plains-border",-2650,-1792,-520,40,55),
        new Site("plains-interior",1200,-2300,-300,-260,30),
        new Site("divide-ridges",5900,-6300,-320,260,90),
        new Site("tropical-cays",2720,-3840,-300,260,60),
        new Site("slope-materials",620,1010,-90,-70,22),
    };
    static void run(ClientGameTestContext context){
        try(var game=context.worldBuilder().adjustSettings(settings -> {
            settings.setName("Backcountry natural terrain "+SEED);
            settings.setSeed(Long.toString(SEED));settings.setAllowCommands(true);
            settings.setWorldType(settings.getNormalPresetList().stream()
                .filter(p->p.preset().unwrapKey().orElseThrow().identifier().equals(Backcountry.id("backcountry_wilds")))
                .findFirst().orElseThrow());
        }).create()) {
            context.runOnClient(client -> {client.options.renderDistance().set(20);client.options.broadcastOptions();});
            game.getServer().computeOnServer(server -> {server.getPlayerList().setViewDistance(20);return true;});
            game.getServer().runCommand("gamemode spectator @a");
            game.getServer().runCommand("time set noon");game.getServer().runCommand("weather clear");
            game.getServer().runCommand("gamerule advance_time false");
            game.getServer().runCommand("gamerule advance_weather false");
            for(var site:SITES){
                String requested=System.getProperty("backcountry_wilds.visualSites","");
                if(!requested.isEmpty()&&!java.util.Arrays.asList(requested.split(",")).contains(site.name()))continue;
                int cx=site.x()+site.dx(),cz=site.z()+site.dz();
                int[] heights=game.getServer().computeOnServer(server->{
                    var gen=(BackcountryChunkGenerator)server.overworld().getChunkSource().getGenerator();
                    var w=gen.context();
                    System.out.println("NATURAL revisions layout="+w.layoutRevision+" env="+w.environmentRevision+" terrain="+w.terrainRevision
                        +" site="+site.name()+" provinces="+w.provinces.describeAt(site.x(),site.z()));
                    return new int[]{w.terrain.elevationAt(cx,cz),w.terrain.elevationAt(site.x(),site.z())};
                });
                int cy=Math.max(heights[0],Math.max(64,heights[1]))+site.lift();
                double yaw=-Math.toDegrees(Math.atan2(site.x()-cx,site.z()-cz));
                double pitch=Math.toDegrees(Math.atan2(cy-heights[1],Math.hypot(site.x()-cx,site.z()-cz)));
                game.getServer().runCommand("tp @a "+cx+" "+cy+" "+cz+" "+yaw+" "+pitch);
                context.waitTicks(160);
                context.waitFor(client->{if(client.level==null)return false;int ccx=Math.floorDiv(cx,16),ccz=Math.floorDiv(cz,16);for(int ox=-12;ox<=12;ox++)for(int oz=-12;oz<=12;oz++)if(net.minecraft.server.level.ChunkTrackingView.isInViewDistance(ccx,ccz,12,ccx+ox,ccz+oz)&&client.level.getChunk(ccx+ox,ccz+oz,net.minecraft.world.level.chunk.status.ChunkStatus.FULL,false)==null)return false;return client.levelRenderer.hasRenderedAllSections();},4800);
                context.waitTicks(60);
                context.takeScreenshot("natural-"+site.name());
                System.out.println("NATURAL VISUAL: "+site.name());
            }
        }
    }
}
