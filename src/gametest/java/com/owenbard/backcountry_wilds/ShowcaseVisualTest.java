package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.command.ProvinceLocator;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
import com.owenbard.backcountry_wilds.worldgen.BackcountryChunkGenerator;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import com.seibel.distanthorizons.api.DhApi;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.impl.client.gametest.context.TestSingleplayerContextImpl;
import net.fabricmc.fabric.impl.client.gametest.world.TestWorldSaveImpl;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.BackupConfirmScreen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Cinematic, lossless framebuffer screenshots from the playable mixed preset. */
final class ShowcaseVisualTest {
    private static final int WIDTH=Integer.getInteger("backcountry_wilds.showcaseWidth",3840);
    private static final int HEIGHT=Integer.getInteger("backcountry_wilds.showcaseHeight",2160);
    private static final int FOV=54;
    private static final int VIEW=Integer.getInteger("backcountry_wilds.showcaseViewDistance",10);
    private static final long SEED=Long.getLong("backcountry_wilds.showcaseSeed",8675309L);
    private static final String WORLD_NAME="Backcountry Wilds showcase "+SEED;
    private record Shot(String name,int timeOffset) {}
    private record Camera(int x,int y,int z,int aimX,int aimY,int aimZ) {}
    private static final Shot[] SHOTS={
        new Shot("high-divide",2_100),
        new Shot("green-coastal-ribs",2_200),
        new Shot("coastal-groves",2_200),
        new Shot("divide-pass",0),
        new Shot("divide-panorama",0),
        new Shot("divide-broadside",0),
        new Shot("range-overview",0),
        new Shot("super-peak",0),
        new Shot("matterhorn",1500),
        new Shot("dome-foothills",1800),
        new Shot("everest-khumbu",1650),
        new Shot("everest-high-ridges",800),
        new Shot("north-cascades",2010),
        new Shot("crystal-cavern",0)
    };

    static void run(ClientGameTestContext context) {
        var loader=FabricLoader.getInstance();
        System.out.printf("SHOWCASE MODS DH=%s Sodium=%s Iris=%s Turbo=%s SeedGen=%s%n",
            loader.isModLoaded("distanthorizons"),loader.isModLoaded("sodium"),loader.isModLoaded("iris"),
            loader.isModLoaded("dhturbo"),loader.isModLoaded("seedrenderer"));
        String selection=System.getProperty("backcountry_wilds.visualSites","");
        var selected=java.util.Arrays.asList(selection.split(","));
        if(!loader.isModLoaded("distanthorizons"))throw new IllegalStateException("The 4K showcase requires Distant Horizons");
        int warmTicks=Integer.getInteger("backcountry_wilds.showcaseWarmTicks",120);
        try(var game=openWorld(context)) {
            context.runOnClient(client->{
                client.getWindow().setWindowed(WIDTH,HEIGHT);
                client.options.fov().set(FOV);
                client.options.fovEffectScale().set(0.0);
                client.options.bobView().set(false);
                client.options.renderDistance().set(VIEW);
                if(!client.gui.hud.isHidden())client.gui.hud.toggle();
                client.options.broadcastOptions();
            });
            game.getServer().computeOnServer(server->{server.getPlayerList().setViewDistance(VIEW);return true;});
            game.getServer().runCommand("gamemode spectator @a");
            game.getServer().runCommand("weather clear");
            game.getServer().runCommand("gamerule advance_time false");
            game.getServer().runCommand("gamerule advance_weather false");
            context.waitTicks(80);
            String springFailure=null;
            for(var shot:SHOTS) {
                if(!selection.isEmpty()&&!selected.contains(shot.name))continue;
                var camera=game.getServer().computeOnServer(server->{
                    var level=server.overworld();
                    var world=((BackcountryChunkGenerator)level.getChunkSource().getGenerator()).context();
                    var chosen=chooseCamera(world,shot);
                    System.out.printf("SHOWCASE CAMERA %s %s seed=%d layout=%d environment=%d terrain=%d%n",
                        shot.name,chosen,world.seed,world.layoutRevision,world.environmentRevision,world.terrainRevision);
                    return chosen;
                });
                game.getServer().runCommand("time set noon");
                if(shot.timeOffset>0)game.getServer().runCommand("time add "+shot.timeOffset);
                double yaw=-Math.toDegrees(Math.atan2(camera.aimX-camera.x,camera.aimZ-camera.z));
                double pitch=Math.toDegrees(Math.atan2(camera.y-camera.aimY,
                    Math.hypot(camera.aimX-camera.x,camera.aimZ-camera.z)));
                game.getServer().runCommand(shot.name.equals("crystal-cavern")?"effect give @a night_vision infinite 0 true":"effect clear @a");
                game.getServer().runCommand("tp @a "+(camera.x+.5)+" "+camera.y+" "+(camera.z+.5)+" "+yaw+" "+pitch);
                context.waitTicks(70);
                context.waitFor(client->{
                    if(client.level==null)return false;
                    int cx=camera.x>>4,cz=camera.z>>4,near=6;
                    for(int dx=-near;dx<=near;dx++)for(int dz=-near;dz<=near;dz++)
                        if(ChunkTrackingView.isInViewDistance(cx,cz,near,cx+dx,cz+dz)
                            &&client.level.getChunk(cx+dx,cz+dz,ChunkStatus.FULL,false)==null)return false;
                    return client.levelRenderer.hasRenderedAllSections();
                },4800);
                if(!shot.name.equals("crystal-cavern"))awaitDistantTerrain(context,shot,camera);
                context.waitTicks(warmTicks);
                var file=context.takeScreenshot(shot.name);
                try {
                    var screenshot=ImageIO.read(file.toFile());
                    if(screenshot.getWidth()!=WIDTH||screenshot.getHeight()!=HEIGHT)
                        throw new AssertionError("Framebuffer "+screenshot.getWidth()+"x"+screenshot.getHeight()+" at "+file);
                } catch(java.io.IOException e) {
                    throw new AssertionError("Could not read screenshot "+file,e);
                }
                System.out.printf("SHOWCASE CAPTURE %s %dx%d fov=%d noonOffset=%d %s%n",
                    shot.name,WIDTH,HEIGHT,FOV,shot.timeOffset,file.toAbsolutePath());
                if(Boolean.getBoolean("backcountry_wilds.showcaseLodHandoff"))
                    captureLodHandoff(context,game,shot,camera,yaw,pitch);
                if(shot.name.equals("spring-ledge"))springFailure=game.getServer().computeOnServer(server->{
                    var level=server.overworld();
                    var world=((BackcountryChunkGenerator)level.getChunkSource().getGenerator()).context();
                    try {
                        verifySpring(level,findSpring(world));
                        return null;
                    } catch (AssertionError failure) {
                        System.err.println("SHOWCASE SPRING FAILURE "+failure.getMessage());
                        return failure.getMessage();
                    }
                });
            }
            if(springFailure!=null)throw new AssertionError(springFailure);
        }
    }

    private static void captureLodHandoff(ClientGameTestContext context,TestSingleplayerContext game,
                                          Shot shot,Camera camera,double yaw,double pitch) {
        double dx=camera.aimX-camera.x,dz=camera.aimZ-camera.z;
        double distance=Math.hypot(dx,dz);
        // Move toward existing LODs, beyond the already-loaded client's view.
        double x=camera.x+.5+dx/distance*224,z=camera.z+.5+dz/distance*224;
        game.getServer().runCommand("tp @a "+x+" "+camera.y+" "+z+" "+yaw+" "+pitch);
        int elapsed=0;
        for(int tick:new int[]{5,20,60}) {
            context.waitTicks(tick-elapsed);
            elapsed=tick;
            var file=context.takeScreenshot(shot.name+"-handoff-"+tick);
            System.out.printf("SHOWCASE HANDOFF %s tick=%d %s%n",shot.name,tick,file.toAbsolutePath());
        }
    }

    private static TestSingleplayerContext openWorld(ClientGameTestContext context) {
        if(Boolean.getBoolean("backcountry_wilds.showcaseResume")) {
            var save=new TestWorldSaveImpl(context,Path.of("saves",WORLD_NAME));
            context.runOnClient(client->client.createWorldOpenFlows().openWorld(WORLD_NAME,()->{
                throw new AssertionError("Could not reopen the disposable showcase world");
            }));
            for(int tick=0;tick<14_400;tick+=10) {
                String button=context.computeOnClient(client->{
                    var screen=client.gui.screen();
                    if(screen instanceof BackupConfirmScreen)return "selectWorld.backupJoinSkipButton";
                    if(screen instanceof ConfirmScreen&&screen.getTitle().getContents() instanceof TranslatableContents title
                        &&title.getKey().equals("selectWorld.warning.experimental.title"))return "gui.yes";
                    return null;
                });
                if(button!=null)context.clickScreenButton(button);
                var server=context.computeOnClient(client->client.level!=null&&client.player!=null
                    &&!(client.gui.screen() instanceof LevelLoadingScreen)?client.getSingleplayerServer():null);
                if(server!=null)return new TestSingleplayerContextImpl(context,save,server);
                context.waitTicks(10);
            }
            throw new AssertionError("Timed out reopening the disposable showcase world");
        }
        return context.worldBuilder().adjustSettings(settings->{
            settings.setName(WORLD_NAME);
            settings.setSeed(Long.toString(SEED));
            settings.setAllowCommands(true);
            settings.setWorldType(settings.getNormalPresetList().stream()
                .filter(entry->entry.preset().unwrapKey().orElseThrow().identifier().equals(Backcountry.id("backcountry_wilds")))
                .findFirst().orElseThrow());
        }).create();
    }

    private static void awaitDistantTerrain(ClientGameTestContext context,Shot shot,Camera camera) {
        var repo=DhApi.Delayed.terrainRepo;
        var level=DhApi.Delayed.worldProxy.getSinglePlayerLevel();
        double vx=camera.aimX-camera.x,vz=camera.aimZ-camera.z;
        double norm=Math.hypot(vx,vz);
        vx/=norm;vz/=norm;
        int far=Integer.getInteger("backcountry_wilds.showcaseFarDistance",760);
        int[] distances={far/2,far*3/4,far};
        double[] angles=shot.name.equals("divide-broadside")?new double[]{-.57,-.28,0,.28,.57}:new double[]{-.40,0,.40};
        var probes=new java.util.ArrayList<BlockPos>(distances.length*angles.length);
        for(int distance:distances) for(double angle:angles) {
            int x=camera.x+(int)Math.round(distance*(vx*Math.cos(angle)-vz*Math.sin(angle)));
            int z=camera.z+(int)Math.round(distance*(vz*Math.cos(angle)+vx*Math.sin(angle)));
            probes.add(new BlockPos(x,0,z));
        }
        var missing=new java.util.ArrayList<>(probes);
        CompletableFuture<java.util.List<BlockPos>> pending=null;
        for(int attempt=0;attempt<240;attempt++) {
            if(pending==null) {
                var requested=java.util.List.copyOf(missing);
                // A repository read can wait for a DH task that depends on an advancing client.
                pending=CompletableFuture.supplyAsync(()->{
                    try(var cache=repo.createSoftCache()) {
                        return requested.stream().filter(pos->{
                            var result=repo.getColumnDataAtBlockPos(level,pos.getX(),pos.getZ(),cache);
                            return !result.success||Arrays.stream(result.payload).noneMatch(point->
                                !point.blockStateWrapper.isAir()&&point.bottomYBlockPos<point.topYBlockPos
                                    &&point.bottomYBlockPos>=level.getMinHeight()&&point.topYBlockPos<=level.getMaxHeight()+1);
                        }).toList();
                    }
                });
            }
            context.waitTicks(40);
            if(!pending.isDone())continue;
            var stillMissing=pending.join();
            pending=null;
            if(attempt%15==0||stillMissing.size()!=missing.size())
                System.out.printf("SHOWCASE HORIZON %s %d/%d ready through %d blocks; missing %s%n",
                    shot.name,probes.size()-stillMissing.size(),probes.size(),far,stillMissing);
            missing=new java.util.ArrayList<>(stillMissing);
            if(missing.isEmpty())return;
        }
        throw new AssertionError("Incomplete distant terrain at "+shot.name+": missing "+missing);
    }

    private static Camera chooseCamera(WorldgenContext world,Shot shot) {
        if(shot.name.equals("everest-khumbu")||shot.name.equals("everest-high-ridges")||shot.name.equals("north-cascades"))
            return trueScaleCamera(world,shot.name);
        if(shot.name.equals("crystal-cavern"))return cavernCamera(world);
        if(shot.name.equals("range-overview")||shot.name.equals("super-peak")||shot.name.equals("matterhorn")||shot.name.equals("dome-foothills"))
            return rangeCamera(world,shot.name);
        if(shot.name.equals("coastal-groves"))return new Camera(-6309,329,-5804,-6135,192,-6204);
        if(shot.name.equals("green-coastal-ribs"))return coastCamera(world);
        if(shot.name.equals("spring-ledge")) {
            var spring=findSpring(world);
            int x=spring.x+spring.dx*45-spring.dz*24,z=spring.z+spring.dz*45+spring.dx*24;
            int y=Math.max(spring.y+20,world.terrain.elevationAt(x,z)+18);
            return new Camera(x,y,z,spring.x-spring.dx*7,spring.y-8,spring.z-spring.dz*7);
        }
        int[] peak=findPeak(world);
        if(shot.name.equals("divide-panorama"))
            return new Camera(peak[0]-1010,Math.max(535,world.terrain.elevationAt(peak[0]-1010,peak[1]+1030)+80),peak[1]+1030,peak[0],peak[2]-435,peak[1]);
        if(shot.name.equals("divide-broadside"))
            return new Camera(peak[0]+315,Math.max(428,world.terrain.elevationAt(peak[0]+315,peak[1]+1390)+80),peak[1]+1390,peak[0]-160,peak[2]-460,peak[1]);
        boolean pass=shot.name.equals("divide-pass");
        int cx=peak[0]-(pass?670:950),cz=peak[1]+(pass?725:170);
        int foreground=world.terrain.elevationAt(cx,cz);
        int y=Math.max(foreground+72,peak[2]-(pass?341:431));
        return new Camera(cx,y,cz,peak[0],peak[2]-(pass?290:366),peak[1]);
    }

    private static Camera trueScaleCamera(WorldgenContext world,String name) {
        if(world.seed!=1||world.layoutRevision!=9||world.terrainRevision!=20)
            throw new IllegalArgumentException("True-scale showcase cameras require seed 1, layout 9 and terrain 20");
        return switch(name) {
            case "everest-khumbu" -> aboveGround(world,3800,250,-8040,3830,480,-9910);
            case "everest-high-ridges" -> aboveGround(world,5090,530,-9370,3830,564,-9910);
            case "north-cascades" -> aboveGround(world,2180,285,2380,3193,320,3614);
            default -> throw new IllegalArgumentException("Unknown true-scale showcase camera: "+name);
        };
    }

    private static Camera aboveGround(WorldgenContext world,int x,int y,int z,int aimX,int aimY,int aimZ) {
        return new Camera(x,Math.max(y,world.terrain.elevationAt(x,z)+45),z,aimX,aimY,aimZ);
    }

    private record Spring(int x,int z,int y,int dx,int dz) {}

    private static Spring findSpring(WorldgenContext world) {
        Spring best=null;
        double distance=Double.MAX_VALUE;
        for(int x=4560;x<=5410;x++)for(int z=3580;z<=4330;z++) {
            var column=world.terrain.springShelfAt(x,z);
            if(!column.falling())continue;
            double score=Math.hypot(x-4966,z-3973);
            if(score>=distance)continue;
            for(var direction:net.minecraft.core.Direction.Plane.HORIZONTAL) {
                int dx=direction.getStepX(),dz=direction.getStepZ();
                var upper=world.terrain.springShelfAt(x-dx,z-dz);
                if(upper.waterY()!=column.waterY())continue;
                best=new Spring(x,z,column.waterY(),dx,dz);distance=score;
            }
        }
        if(best==null)throw new AssertionError("No spring in the showcased foothills");
        return best;
    }

    private static void verifySpring(net.minecraft.server.level.ServerLevel level,Spring spring) {
        var world=((BackcountryChunkGenerator)level.getChunkSource().getGenerator()).context();
        int x=spring.x,z=spring.z;
        var fall=world.hydrology.columnAt(x,z);
        var lower=world.hydrology.columnAt(x+4*spring.dx,z+4*spring.dz);
        var upper=world.hydrology.columnAt(x-spring.dx,z-spring.dz);
        var water=net.minecraft.tags.FluidTags.WATER;
        var falling=new BlockPos(x,(fall.waterY()+lower.waterY())/2,z);
        var upperSite=new BlockPos(x-spring.dx,upper.waterY(),z-spring.dz);
        var lowerSite=new BlockPos(x+4*spring.dx,lower.waterY(),z+4*spring.dz);
        var flow=level.getFluidState(falling);
        var upperFluid=level.getFluidState(upperSite);
        var lowerFluid=level.getFluidState(lowerSite);
        if(!fall.waterfall()||!flow.is(water)||flow.isSource()||!upperFluid.isSource()||!lowerFluid.isSource())
            throw new AssertionError("Spring did not settle at "+falling+" falling="+flow+" upper="+upperFluid+" lower="+lowerFluid);
        int flowers=0,banks=0;
        for(int bx=x-26;bx<=x+26;bx++)for(int bz=z-26;bz<=z+26;bz++) {
            var column=world.hydrology.columnAt(bx,bz);
            if(world.terrain.springShelfAt(bx,bz).meadow()>.14
                &&level.getBlockState(new BlockPos(bx,column.bedY()+1,bz)).is(net.minecraft.tags.BlockTags.SMALL_FLOWERS))
                flowers++;
            if(!column.wet()||column.waterfall()||column.waterY()!=lower.waterY())continue;
            for(var direction:net.minecraft.core.Direction.Plane.HORIZONTAL) {
                var bank=new BlockPos(bx,column.waterY(),bz).relative(direction);
                if(world.hydrology.columnAt(bank.getX(),bank.getZ()).wet())continue;
                if(!level.getBlockState(bank).isSolid()||!level.getFluidState(bank).isEmpty()
                    ||!level.getFluidState(bank.above()).isEmpty())
                    throw new AssertionError("Plunge pool leaked at "+bank);
                banks++;
            }
        }
        if(flowers==0||banks==0)throw new AssertionError("Spring lacks generated flowers or sealed banks");
        System.out.printf("SHOWCASE SPRING BLOCKS lip=%d plunge=%d flowers=%d sealedBanks=%d%n",fall.waterY(),lower.waterY(),flowers,banks);
    }

    /** Nearest terrain 15 range of the requested kind, framed for its shot. */
    private static Camera rangeCamera(WorldgenContext world,String name) {
        var ranges=world.terrain.majorRanges().orElseThrow(()->new AssertionError("No branching ranges in this world"));
        com.owenbard.backcountry_wilds.terrain.landforms.MajorRangeLandform.Range best=null;double bestDistance=Double.MAX_VALUE;
        for(int gx=-8;gx<=8;gx++)for(int gz=-8;gz<=8;gz++) {
            var found=ranges.rangeForCell(gx,gz);
            if(found.isEmpty())continue;
            var range=found.get();
            if(world.provinces.influenceAt((int)range.summitX(),(int)range.summitZ(),TerrainStyle.NORTHERN_DIVIDE)<.97)continue;
            boolean fits=switch(name) {
                case "super-peak" -> range.superRange();
                case "matterhorn" -> range.horn()&&!range.superRange();
                default -> !range.superRange()&&!range.horn();
            };
            double distance=Math.hypot(range.summitX(),range.summitZ());
            if(fits&&distance<bestDistance){best=range;bestDistance=distance;}
        }
        if(best==null)throw new AssertionError("No "+name+" range near the origin");
        int sx=(int)best.summitX(),sz=(int)best.summitZ(),summit=0;
        for(int dx=-200;dx<=200;dx+=10)for(int dz=-200;dz<=200;dz+=10)summit=Math.max(summit,world.terrain.elevationAt(sx+dx,sz+dz));
        System.out.printf("SHOWCASE RANGE %s summit=%d,%d,%d super=%s horn=%s segments=%d%n",name,sx,summit,sz,best.superRange(),best.horn(),best.segments().size());
        switch(name) {
            case "range-overview" -> {
                int x=sx-1500,z=sz+1500,y=Math.max(summit+260,world.terrain.elevationAt(x,z)+120);
                return new Camera(x,y,z,sx,summit-420,sz);
            }
            case "super-peak" -> {
                int x=sx-2300,z=sz+1700,y=Math.max(760,world.terrain.elevationAt(x,z)+90);
                return new Camera(x,y,z,sx,summit-520,sz);
            }
            case "matterhorn" -> {
                int x=sx+1150,z=sz+900,y=Math.max(summit-330,world.terrain.elevationAt(x,z)+60);
                return new Camera(x,y,z,sx,summit-180,sz);
            }
            default -> {
                // Walk out from the summit until the dome belt, then look back past a dome at the peaks.
                for(int a=0;a<16;a++) {
                    double c=Math.cos(a*Math.PI/8),s=Math.sin(a*Math.PI/8);
                    for(int r=500;r<=2400;r+=20) {
                        int x=sx+(int)(c*r),z=sz+(int)(s*r);
                        if(ranges.domeAt(x,z)<35)continue;
                        int cx=sx+(int)(c*(r+170)),cz=sz+(int)(s*(r+170));
                        return new Camera(cx,world.terrain.elevationAt(cx,cz)+28,cz,sx,summit-560,sz);
                    }
                }
                throw new AssertionError("No foothill dome around the range at "+sx+","+sz);
            }
        }
    }

    private static Camera cavernCamera(WorldgenContext world) {
        var caverns=new com.owenbard.backcountry_wilds.worldgen.CrystalCaverns(world);
        for(int ring=0;ring<=6;ring++)for(int cx=-ring;cx<=ring;cx++)for(int cz=-ring;cz<=ring;cz++) {
            if(Math.max(Math.abs(cx),Math.abs(cz))!=ring)continue;
            var found=caverns.cavernInCell(cx,cz);
            if(found.isEmpty())continue;
            var hall=found.get().chambers().getFirst();
            int x=(int)(hall.x()+hall.rx()*.55),y=(int)(hall.y()+hall.ry()*.25),z=(int)hall.z();
            System.out.printf("SHOWCASE CAVERN hall=%d,%d,%d radii=%.0f/%.0f/%.0f%n",(int)hall.x(),(int)hall.y(),(int)hall.z(),hall.rx(),hall.ry(),hall.rz());
            return new Camera(x,y,z,(int)hall.x()-(int)(hall.rx()*.4),(int)(hall.y()-hall.ry()*.3),(int)hall.z());
        }
        throw new AssertionError("No crystal cavern near the origin");
    }

    private static int[] findPeak(WorldgenContext world) {
        int[] best={0,0,0};
        double rank=0;
        for(int gx=-5;gx<=5;gx++)for(int gz=-5;gz<=5;gz++) {
            var site=world.provinces.regionalSiteAt(gx,gz);
            if(site.province().terrain().style()!=TerrainStyle.NORTHERN_DIVIDE)continue;
            int sx=(int)Math.round(site.seedX()),sz=(int)Math.round(site.seedZ());
            for(int dx=-768;dx<=768;dx+=32)for(int dz=-768;dz<=768;dz+=32) {
                int x=sx+dx,z=sz+dz,height=world.terrain.baseSampleAt(x,z).elevation();
                double score=height-Math.hypot(x,z)*.014;
                if(height>815&&score>rank){best=new int[]{x,z,height};rank=score;}
            }
        }
        if(best[2]==0)throw new AssertionError("No high summit in the Wilds capture region");
        best[2]=world.terrain.elevationAt(best[0],best[1]);
        return best;
    }

    private static Camera coastCamera(WorldgenContext world) {
        var shore=ProvinceLocator.find(world,0,0,"tropical_archipelago","island").orElseThrow();
        int px=shore.x(),pz=shore.z(),peak=0;
        for(int x=px-760;x<=shore.x()+760;x+=40)for(int z=shore.z()-760;z<=shore.z()+760;z+=40) {
            if(world.terrain.tropicalInfluenceAt(x,z)<.97)continue;
            int height=world.terrain.baseSampleAt(x,z).elevation();
            if(height>peak){px=x;pz=z;peak=height;}
        }
        if(peak<180)throw new AssertionError("No deep green island ridges at the showcase coast");
        Camera best=null;
        double bestScore=Double.NEGATIVE_INFINITY;
        for(int index=0;index<15;index++) {
            double angle=Math.PI*(.57+index*.061);
            int x=px+(int)Math.round(Math.cos(angle)*436),z=pz+(int)Math.round(Math.sin(angle)*436);
            int ground=world.terrain.elevationAt(x,z);
            int front=world.terrain.elevationAt((2*x+px)/3,(2*z+pz)/3);
            int mid=world.terrain.elevationAt((x+px)/2,(z+pz)/2);
            double score=peak-ground+Math.max(0,mid-front)*.54-Math.abs(front-116)*.88;
            if(score>bestScore) {
                bestScore=score;
                best=new Camera(x,Math.max(ground+65,peak-78),z,px,Math.max(115,peak-145),pz);
            }
        }
        return best;
    }
}
