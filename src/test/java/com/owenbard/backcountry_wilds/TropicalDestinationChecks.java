package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.command.ProvinceLocator;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;

/** Playable destinations must use actual dry shoreline and actual lava-free volcano rims. */
public final class TropicalDestinationChecks {
    public static void main(String[] args) {
        net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();com.owenbard.backcountry_wilds.province.ProvinceRegistry.bootstrap();run();
    }
    public static void run() {
        for(long seed:MultiProvinceChecks.SEEDS) {
            var world=new WorldgenContext(seed,"all",null,2,2,1);
            for(String landmark:java.util.List.of("island","volcano")) {
                var p=ProvinceLocator.find(world,-17,257,"tropical_archipelago",landmark)
                    .orElseThrow(()->new AssertionError("Missing tropical "+landmark+" destination seed="+seed));
                var g=world.terrain.tropical().geographyAt(p.x(),p.z());var water=world.hydrology.columnAt(p.x(),p.z());int height=world.terrain.elevationAt(p.x(),p.z());
                DivideChecks.check(p.influence()>=.999&&!water.wet()&&p.y()>=height+2,"Tropical teleport is underwater or in a transition");
                if(landmark.equals("island"))DivideChecks.check(height>=65&&height<=90&&g.volcanic()==0,"Island destination is a seabed, volcano or mountain summit");
                else DivideChecks.check(g.volcanic()>.5&&g.crater()<.05&&height>150&&world.terrain.tropical().lavaPlaneAt(p.x(),p.z())<0,"Volcano destination is in lava or lacks a crater rim");
                System.out.println("Tropical "+landmark+" destination seed="+seed+" /tp @s "+p.x()+" "+p.y()+" "+p.z());
            }
        }
        var old=new WorldgenContext(0,"granite_highlands");
        DivideChecks.check(ProvinceLocator.find(old,0,0,"tropical_archipelago","island").isEmpty(),"Tropical locator invented a disabled province");
    }
}
