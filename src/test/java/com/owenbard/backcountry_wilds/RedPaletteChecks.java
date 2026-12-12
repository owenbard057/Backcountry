package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import java.util.*;

/** Adjacent exposed strata should step through related warm shades, not alternate pale/dark rock. */
final class RedPaletteChecks {
    static int tone(BlockState state) {
        if(state.is(Blocks.TERRACOTTA))return 0;
        if(state.is(Blocks.DYED_TERRACOTTA.orange()))return 1;
        if(state.is(Blocks.DYED_TERRACOTTA.red()))return 2;
        return -1;
    }
    static void run() {
        for(long seed:MultiProvinceChecks.SEEDS) {
            var world=new WorldgenContext(seed,"red_canyon_country",null,0,1,1);
            int samples=0,changes=0;var colors=new HashSet<Integer>();
            for(int x=-4096;x<=4096;x+=512)for(int z=-4096;z<=4096;z+=512) {
                int previous=-1;
                for(int y=65;y<=500;y++) {
                    int current=tone(world.surface.rockAt(x,y,z));
                    TerrainUpgradeChecks.check(current>=0,"New Red strata retain contrasting pale/gray/dark bands");
                    if(previous>=0) {
                        TerrainUpgradeChecks.check(Math.abs(current-previous)<=1,"Neighboring Red strata skip their intermediate warm shade");
                        if(current!=previous)changes++;
                    }
                    colors.add(current);previous=current;samples++;
                }
            }
            TerrainUpgradeChecks.check(colors.size()==3&&changes>1000,"Red formations lost meaningful stratification");
            System.out.println("PASS graded Red strata seed="+seed+" samples="+samples+" warm shades="+colors.size()+" adjacent changes="+changes);
        }
    }
}
