package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.terrain.landforms.MajorRangeLandform;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.io.DataOutputStream;
import java.io.BufferedOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/**
 * Developer-only: finds the first world range for each real-range template and dumps its final
 * terrain heights on a grid laid along the template's own axes, so the shape can be compared with
 * the real elevation data the template came from.
 *
 * <p>Args: seed terrain layout environment outDir [searchCells] [stepBlocks] [onlyIds,comma]
 * <p>Writes outDir/&lt;id&gt;.bin (big-endian): magic, nu, nv, stepCells, scale, cellMeters, peak,
 * mirror, cx, cz, cos, sin, templateW, templateH, then nu*nv final heights and nu*nv landform heights
 * (row-major, v outer), and outDir/ranges.tsv.
 */
public final class RangeAudit {
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();
        long seed=Long.parseLong(args[0]);int terrain=Integer.parseInt(args[1]),layout=Integer.parseInt(args[2]),env=Integer.parseInt(args[3]);
        Path out=Path.of(args[4]);Files.createDirectories(out);
        int search=args.length>5?Integer.parseInt(args[5]):40;
        double stepBlocks=args.length>6?Double.parseDouble(args[6]):8;
        var only=args.length>7?java.util.Set.of(args[7].split(",")):null;
        var world=new WorldgenContext(seed,"all",null,layout,env,terrain);
        var ranges=world.terrain.majorRanges().orElseThrow();
        Map<String,MajorRangeLandform.Range> first=new LinkedHashMap<>();
        Map<String,Double> dist=new LinkedHashMap<>();
        for(int r=0;r<=search;r++)for(int gx=-r;gx<=r;gx++)for(int gz=-r;gz<=r;gz++) {
            if(Math.max(Math.abs(gx),Math.abs(gz))!=r)continue;
            var found=ranges.rangeForCell(gx,gz);
            if(found.isEmpty()||found.get().topo()==null)continue;
            var range=found.get();String id=range.template().orElseThrow();
            if(only!=null&&!only.contains(id))continue;
            double d=Math.hypot(range.summitX(),range.summitZ());
            if(!first.containsKey(id)||d<dist.get(id)){first.put(id,range);dist.put(id,d);}
        }
        var tsv=new StringBuilder("id\tsummitX\tsummitZ\tpeak\tscale\tcx\tcz\theadingDeg\tmirror\n");
        for(var e:first.entrySet()) {
            var range=e.getValue();var p=range.topo();var t=p.template();
            double hu=(t.width()-1)/2.0,hv=(t.height()-1)/2.0;
            double margin=1300/p.scale()+hu*.15;
            double step=stepBlocks/p.scale();
            int nu=(int)Math.ceil((2*(hu+margin))/step)+1,nv=(int)Math.ceil((2*(hv+margin))/step)+1;
            float[] fin=new float[nu*nv],land=new float[nu*nv];
            var landform=world.terrain.majorRanges().get();
            AtomicInteger next=new AtomicInteger();
            long start=System.nanoTime();
            Thread[] workers=new Thread[Runtime.getRuntime().availableProcessors()];
            for(int w=0;w<workers.length;w++) {
                workers[w]=new Thread(()->{
                    int row;
                    while((row=next.getAndIncrement())<nv) {
                        double vt=-(hv+margin)+row*step,v=p.mirror()?-vt:vt;
                        for(int col=0;col<nu;col++) {
                            double u=-(hu+margin)+col*step;
                            double dx=(u*p.cos()-v*p.sin())*p.scale(),dz=(u*p.sin()+v*p.cos())*p.scale();
                            int x=(int)Math.floor(p.cx()+dx),z=(int)Math.floor(p.cz()+dz);
                            fin[row*nu+col]=(float)world.terrain.sampleAt(x,z).preciseElevation();
                            land[row*nu+col]=(float)landform.sampleAt(x,z).height();
                        }
                    }
                });
                workers[w].start();
            }
            for(var w:workers)w.join();
            try(var o=new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(out.resolve(e.getKey()+".bin"))))) {
                o.writeInt(0x52415544);o.writeInt(nu);o.writeInt(nv);o.writeDouble(step);o.writeDouble(p.scale());
                o.writeDouble(t.cellMeters());o.writeDouble(range.peak());o.writeInt(p.mirror()?1:0);
                o.writeDouble(p.cx());o.writeDouble(p.cz());o.writeDouble(p.cos());o.writeDouble(p.sin());
                o.writeInt(t.width());o.writeInt(t.height());o.writeDouble(margin);
                for(float f:fin)o.writeFloat(f);
                for(float f:land)o.writeFloat(f);
            }
            tsv.append(String.format(java.util.Locale.ROOT,"%s\t%.0f\t%.0f\t%.0f\t%.3f\t%.0f\t%.0f\t%.1f\t%b%n",e.getKey(),range.summitX(),range.summitZ(),
                range.peak(),p.scale(),p.cx(),p.cz(),Math.toDegrees(Math.atan2(p.sin(),p.cos())),p.mirror()));
            System.out.printf(java.util.Locale.ROOT,"AUDIT %-18s %dx%d in %.1fs summit=(%.0f,%.0f)%n",e.getKey(),nu,nv,(System.nanoTime()-start)/1e9,range.summitX(),range.summitZ());
        }
        Files.writeString(out.resolve("ranges.tsv"),tsv);
    }
}
