package com.owenbard.backcountry_wilds;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/** Optional visual acceptance run. Creates its own disposable world, never opens a player's save. */
public class GraniteVisualTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        context.runOnClient(client -> client.options.renderDistance().set(16));
        long[] seeds={8675309L,-271828L,314159265L};
        int[][][] locations={
            {{-6792,3584},{-8057,3655},{-8192,-8192},{6144,-6144}},
            {{448,-2560},{-7699,-5967},{-6280,-6144}},
            {{-1032,-6656},{-7362,6264},{6096,-7680}}
        };
        for(int seedIndex=0;seedIndex<seeds.length;seedIndex++) {
        final long seed=seeds[seedIndex];
        try (var game = context.worldBuilder().adjustSettings(settings -> {
            settings.setName("Backcountry refinement "+seed);
            settings.setSeed(Long.toString(seed));
            settings.setAllowCommands(true);
            settings.setWorldType(settings.getNormalPresetList().stream()
                .filter(p -> p.preset().unwrapKey().orElseThrow().identifier().equals(Backcountry.id("granite_highlands")))
                .findFirst().orElseThrow());
        }).create()) {
            game.getServer().runCommand("gamemode spectator @a");
            game.getServer().runCommand("time set noon");
            game.getServer().runCommand("weather clear");
            int[][] targets = java.util.Arrays.copyOf(locations[seedIndex],locations[seedIndex].length+1);
            targets[targets.length-1]=game.getServer().computeOnServer(server -> {
                var generator=(com.owenbard.backcountry_wilds.worldgen.BackcountryChunkGenerator)server.overworld().getChunkSource().getGenerator();
                var world=generator.context();var decorator=new com.owenbard.backcountry_wilds.worldgen.LandscapeDecorator(world);
                try {
                    var accepted=decorator.getClass().getDeclaredMethod("acceptedHighPlant",int.class,int.class);accepted.setAccessible(true);
                    for(int gx=-85;gx<=85;gx++)for(int gz=-85;gz<=85;gz++) {
                        var candidate=(java.util.Optional<?>)accepted.invoke(decorator,gx,gz);if(candidate.isEmpty())continue;
                        var plant=candidate.get();var type=plant.getClass();
                        var pine=type.getDeclaredMethod("pine");pine.setAccessible(true);if(!(boolean)pine.invoke(plant))continue;
                        var xm=type.getDeclaredMethod("x");xm.setAccessible(true);var zm=type.getDeclaredMethod("z");zm.setAccessible(true);
                        int x=(int)xm.invoke(plant),z=(int)zm.invoke(plant),height=world.terrain.elevationAt(x,z);
                        if(height>=345&&height<385)return new int[]{x,z};
                    }
                }catch(ReflectiveOperationException e){throw new AssertionError("Cannot locate high-country pine",e);}
                throw new AssertionError("No high-country pine for visual review");
            });
            String[] names = {"major-valley", "alpine-tarn", "mixed-forest", "dominant-summit"};
            for (int i=0; i<targets.length; i++) {
                boolean growth=i==targets.length-1;
                int tx=targets[i][0], tz=targets[i][1], cx=tx-(i==0?120:growth?18:36), cz=tz-(i==0?120:growth?30:88);
                int[] heights = game.getServer().computeOnServer(server -> {
                    var generator=(com.owenbard.backcountry_wilds.worldgen.BackcountryChunkGenerator)server.overworld().getChunkSource().getGenerator();
                    if(server.overworld().getSeed()!=seed)throw new AssertionError("Unexpected visual test seed");
                    return new int[]{generator.context().terrain.elevationAt(cx,cz),generator.context().terrain.elevationAt(tx,tz)};
                });
                int cy=Math.max(heights[0],heights[1])+(i==0?135:growth?12:45);
                double yaw=-Math.toDegrees(Math.atan2(tx-cx,tz-cz));
                double pitch=Math.toDegrees(Math.atan2(cy-heights[1],Math.hypot(tx-cx,tz-cz)));
                game.getServer().runCommand("tp @a " + cx+" "+cy+" "+cz+" "+yaw+" "+pitch);
                context.waitTicks(400);
                context.takeScreenshot("granite-"+seed+"-" + (growth?"high-country-growth":names[i]));
            }
        }
        }
    }
}
