package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import net.minecraft.world.level.block.Blocks;
import java.util.*;

final class GrayStoneChecks {
    static void run() {
        for(long seed:MultiProvinceChecks.SEEDS)for(String province:List.of("granite_highlands","great_northern_forest")) {
            var w=new WorldgenContext(seed,province);Set<String> palette=new HashSet<>();int dark=0,broken=0,pale=0,count=0;
            for(int x=-6000;x<=6000;x+=144)for(int z=-6000;z<=6000;z+=144)for(int y=80;y<=400;y+=40) {
                var rock=w.surface.rockAt(x,y,z);palette.add(rock.toString());count++;
                if(rock.is(Blocks.DEEPSLATE)||rock.is(Blocks.COBBLED_DEEPSLATE))dark++;
                if(rock.is(Blocks.COBBLESTONE))broken++;
                if(rock.is(Blocks.SANDSTONE)||rock.is(Blocks.SMOOTH_SANDSTONE)||rock.is(Blocks.CUT_SANDSTONE))pale++;
                NorthernChecks.check(rock.equals(w.surface.rockAt(x,y,z)),"Gray geology is generation-order dependent");
            }
            System.out.println("Gray geology "+province+" seed="+seed+" palette="+palette+" dark="+dark+" cobble="+broken+" pale="+pale+" samples="+count);
            NorthernChecks.check(dark>count*.015&&dark<count*.30&&broken>count*.003&&broken<count*.12,"Missing or excessive dark/weathered gray stone");
            NorthernChecks.check(pale==0&&palette.size()>=5,"Northern/Granite rock still uses white coastal sandstone or a uniform gray palette");
        }
    }
}
