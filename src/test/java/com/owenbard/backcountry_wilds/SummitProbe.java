package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.io.PrintWriter;
import java.nio.file.*;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/** Developer-only: dumps final, base and Divide-weight columns around a summit as CSV. Args: seed terrain cx cz span step out.csv */
public final class SummitProbe {
    private SummitProbe(){}
    public static void main(String[] a) throws Exception {
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();
        long seed=Long.parseLong(a[0]);int rev=Integer.parseInt(a[1]),cx=Integer.parseInt(a[2]),cz=Integer.parseInt(a[3]),span=Integer.parseInt(a[4]),step=Integer.parseInt(a[5]);
        var world=new WorldgenContext(seed,"all",null,8,12,rev);
        Path out=Path.of(a[6]);Files.createDirectories(out.toAbsolutePath().getParent());
        try(var w=new PrintWriter(Files.newBufferedWriter(out))) {
            w.println("x,z,final,base,divide");
            for(int z=cz-span/2;z<=cz+span/2;z+=step)for(int x=cx-span/2;x<=cx+span/2;x+=step)
                w.printf("%d,%d,%.1f,%.1f,%.3f%n",x,z,world.terrain.sampleAt(x,z).preciseElevation(),
                    world.terrain.baseSampleAt(x,z).preciseElevation(),world.provinces.influenceAt(x,z,TerrainStyle.NORTHERN_DIVIDE));
        }
        System.out.println("SUMMIT PROBE wrote "+out.toAbsolutePath());
    }
}
