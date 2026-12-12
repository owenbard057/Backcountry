package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.util.ArrayList;
import java.util.Locale;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;

/**
 * Developer-only: grass and snow cover on real ranges, by height above the local treeline and by
 * landform (ridge crest and sides against hollows and valley floors), for Owen's alpine feedback.
 *
 * Args: seed terrain [ranges] [step]
 */
public final class AlpineCoverProbe {
    private AlpineCoverProbe(){}
    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();
        long seed=Long.parseLong(args[0]);int terrain=Integer.parseInt(args[1]);
        int wanted=args.length>2?Integer.parseInt(args[2]):4,step=args.length>3?Integer.parseInt(args[3]):6;
        var world=new WorldgenContext(seed,"all",null,terrain>=24?11:10,terrain>=24?15:14,terrain);
        var ranges=world.terrain.majorRanges().orElseThrow();
        var found=new ArrayList<double[]>();
        outer:
        for(int r=0;r<12;r++)for(int gx=-r;gx<=r;gx++)for(int gz=-r;gz<=r;gz++) {
            if(Math.max(Math.abs(gx),Math.abs(gz))!=r)continue;
            var range=ranges.rangeForCell(gx,gz);
            if(range.isEmpty()||range.get().template().isEmpty())continue;
            var g=range.get();
            boolean dup=false;for(var f:found)if(Math.hypot(f[0]-g.summitX(),f[1]-g.summitZ())<2000)dup=true;
            if(dup)continue;
            found.add(new double[]{g.summitX(),g.summitZ()});
            System.out.printf(Locale.ROOT,"ALPINE range %s summit=%.0f,%.0f peak=%.0f%n",g.template().get(),g.summitX(),g.summitZ(),g.peak());
            if(found.size()>=wanted)break outer;
        }
        // bands: metres above the local treeline, in 30-block steps from -90 to +300
        int bands=14;
        long[][] n=new long[2][bands],grass=new long[2][bands],snow=new long[2][bands],rock=new long[2][bands];
        for(var f:found) {
            int sx=(int)f[0],sz=(int)f[1];
            for(int x=sx-1400;x<=sx+1400;x+=step)for(int z=sz-1400;z<=sz+1400;z+=step) {
                var c=world.surface.sampleAt(x,z);
                if(c.water().wet())continue;
                double limit=world.vegetation.alpineEcology().upperLimitAt(x,z);
                if(!Double.isFinite(limit))continue;
                double h=world.terrain.sampleAt(x,z).preciseElevation();
                int band=(int)Math.floor((h-limit+90)/30);
                if(band<0||band>=bands)continue;
                // Ridge: higher than the mean of a 24-block ring; hollow/valley: lower.
                double ring=0;for(int a=0;a<8;a++){double t=a*Math.PI/4;ring+=world.terrain.sampleAt(x+(int)Math.round(Math.cos(t)*24),z+(int)Math.round(Math.sin(t)*24)).preciseElevation();}
                ring/=8;int form=h-ring>1.5?0:1;
                n[form][band]++;
                if(c.snow())snow[form][band]++;
                else if(c.top().is(Blocks.GRASS_BLOCK)||c.top().is(Blocks.PODZOL)||c.top().is(Blocks.MOSS_BLOCK)||c.top().is(Blocks.COARSE_DIRT))grass[form][band]++;
                else rock[form][band]++;
            }
        }
        for(int form=0;form<2;form++) {
            System.out.println("ALPINE "+(form==0?"ridges/sides(convex)":"hollows/valleys")+"  aboveTreeline  n  grass%  snow%  rock%");
            for(int b=0;b<bands;b++)if(n[form][b]>0)System.out.printf(Locale.ROOT,"ALPINE  %4d..%4d %6d %5.1f %5.1f %5.1f%n",b*30-90,b*30-60,n[form][b],
                100.0*grass[form][b]/n[form][b],100.0*snow[form][b]/n[form][b],100.0*rock[form][b]/n[form][b]);
        }
    }
}
