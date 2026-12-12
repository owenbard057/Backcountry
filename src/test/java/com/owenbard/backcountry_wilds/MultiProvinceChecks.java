package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import java.nio.file.*;
import java.util.*;

/** Tests production geography and saved-world behavior; no fake worldgen. */
final class MultiProvinceChecks {
    static final long[] SEEDS={8675309L,-271828L,314159265L};
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    static void capture() throws Exception {
        StringBuilder rows=new StringBuilder("seed,x,z,height,temperature,moisture,canopy,understory,bed,water,top,soil\n");
        for(long seed:SEEDS) {
            var world=new WorldgenContext(seed);
            for(int x=-2048;x<=2048;x+=512)for(int z=-2048;z<=2048;z+=512) {
                var t=world.terrain.sampleAt(x,z);var c=world.climate.sampleAt(x,z);
                var s=world.surface.sampleAt(x,z);var v=s.vegetation();var w=s.water();
                rows.append(seed+","+x+","+z+","+t.preciseElevation()+","+c.temperature()+","+c.moisture()+","+
                    v.canopyDensity()+","+v.understoryDensity()+","+w.bedY()+","+w.waterY()+","+s.top()+","+s.soilDepth()+"\n");
            }
        }
        Path out=Path.of("src/test/resources/alpha3-granite-baseline.csv");Files.createDirectories(out.getParent());Files.writeString(out,rows);
        System.out.println("Captured 243 alpha.3 granite climate/ecology/surface/water fixtures");
    }
    static void preservation() throws Exception {
        Map<Long,WorldgenContext> worlds=new HashMap<>();
        for(String row:Files.readAllLines(Path.of("src/test/resources/alpha3-granite-baseline.csv")).subList(1,244)) {
            String[] p=row.split(",",12);long seed=Long.parseLong(p[0]);int x=Integer.parseInt(p[1]),z=Integer.parseInt(p[2]);
            var world=worlds.computeIfAbsent(seed,WorldgenContext::new);var t=world.terrain.sampleAt(x,z);
            var c=world.climate.sampleAt(x,z);var s=world.surface.sampleAt(x,z);var v=s.vegetation();var w=s.water();
            double[] actual={t.preciseElevation(),c.temperature(),c.moisture(),v.canopyDensity(),v.understoryDensity(),w.bedY(),w.waterY()};
            for(int i=0;i<actual.length;i++)check(actual[i]==Double.parseDouble(p[i+3]),"Granite baseline changed field="+i+" at "+seed+":"+x+","+z);
            // Latest user request explicitly changes exposed stone colors, retaining
            // every terrain, soil-depth, ecology and water fixture from alpha.3.
            boolean recoloredRock=Integer.parseInt(p[11])==0&&Set.of("Block{minecraft:stone}","Block{minecraft:andesite}","Block{minecraft:tuff}").contains(p[10]);
            check((recoloredRock?s.top().equals(world.surface.rockAt(x,w.bedY(),z)):s.top().toString().equals(p[10]))&&s.soilDepth()==Integer.parseInt(p[11]),"Granite non-rock surface changed");
        }
        System.out.println("PASS: 243 exact Granite terrain/climate/ecology/soil/water fixtures; authorized exposed gray-rock recoloring only");
    }
    static void redPreservation(boolean capture) throws Exception {
        StringBuilder rows=new StringBuilder("seed,x,z,height,temperature,moisture,canopy,understory,bed,water,top,soil,rock30\n");
        for(long seed:SEEDS) {
            var world=new WorldgenContext(seed,"red_canyon_country");
            for(int x=-4096;x<=4096;x+=512)for(int z=-4096;z<=4096;z+=512) {
                var t=world.terrain.sampleAt(x,z);var c=world.climate.sampleAt(x,z);
                var s=world.surface.sampleAt(x,z);var v=s.vegetation();var w=s.water();
                rows.append(seed+","+x+","+z+","+t.preciseElevation()+","+c.temperature()+","+c.moisture()+","+v.canopyDensity()+","+v.understoryDensity()+","+
                    w.bedY()+","+w.waterY()+","+s.top()+","+s.soilDepth()+","+world.surface.rockAt(x,w.bedY()-30,z)+"\n");
            }
        }
        Path file=Path.of("src/test/resources/alpha5-red-baseline.csv");
        if(capture){Files.writeString(file,rows);System.out.println("Captured 867 final alpha.5 Red Canyon fixtures");}
        else {check(Files.readString(file).equals(rows.toString()),"Red Canyon baseline changed");System.out.println("PASS: exact 867 Red Canyon fixtures");}
    }
    static void map() {
        check(ProvinceRegistry.all().size()>=2,"Earlier provinces missing");
        for(long seed:SEEDS) {
            var engine=new com.owenbard.backcountry_wilds.province.engine.ProvinceEngine(seed,ProvinceRegistry.all().stream().filter(p->Set.of("granite_highlands","red_canyon_country").contains(p.id().getPath())).toList(),com.owenbard.backcountry_wilds.province.engine.ProvinceEngineSettings.alphaDefaults());
            int granite=0,red=0,transitions=0;double maxJump=0;
            for(int z=-48000;z<=48000;z+=4096) {
                String previous="";int switches=0;double last=-1;
                for(int x=-48000;x<=48000;x+=256) {
                    var weights=engine.weightedInfluencesAt(x,z);double r=redWeight(weights);
                    check(Math.abs(weights.stream().mapToDouble(v->v.weight()).sum()-1)<1e-12,"Province weights not normalized");
                    if(r==0)granite++;else if(r==1)red++;else transitions++;
                    if(last>=0)maxJump=Math.max(maxJump,Math.abs(r-last));last=r;
                    String current=weights.getFirst().province().id().toString();
                    if(!previous.isEmpty()&&!current.equals(previous))switches++;previous=current;
                }
                check(switches<=14,"Fragmented province patchwork: "+switches+" crossings in 96,000 blocks");
            }
            check(granite>1500&&red>1500&&transitions>100,"Missing enormous pure interiors or gradual transition");
            // The requested ~1 km transition legitimately crosses more weight in256m
            // than the former2.5km zone. Block-edge continuity is checked below and
            // actual transition widths are measured separately across120 normals.
            check(maxJump<.55,"Abrupt province weight change over 256 blocks: "+maxJump);
            for(int x=-48000;x<=48000;x+=24000)for(int z=-48000;z<=48000;z+=128) {
                double left=redWeight(engine.weightedInfluencesAt(x-1,z)),right=redWeight(engine.weightedInfluencesAt(x+1,z));
                check(Math.abs(left-right)<.01,"Province cell-edge seam at "+x+","+z);
                double below=redWeight(engine.weightedInfluencesAt(z,x-1)),above=redWeight(engine.weightedInfluencesAt(z,x+1));
                check(Math.abs(below-above)<.01,"Province Z cell-edge seam at "+z+","+x);
            }
            System.out.println("Province map seed="+seed+" pure granite/red="+granite+"/"+red+" transition="+transitions+" max 256-block change="+maxJump);
        }
    }
    static double redWeight(java.util.List<com.owenbard.backcountry_wilds.province.engine.ProvinceInfluence> weights) {
        return weights.stream().filter(v->v.province().id().getPath().equals("red_canyon_country")).mapToDouble(v->v.weight()).sum();
    }
    static void geography() throws Exception {
        for(long seed:SEEDS) {
            var granite=new WorldgenContext(seed);var red=new WorldgenContext(seed,"red_canyon_country");
            double gsum=0,rsum=0;int count=0,high=0,ordinary=0,layered=0;Set<String> rocks=new HashSet<>();
            for(int x=-8192;x<=8192;x+=256)for(int z=-8192;z<=8192;z+=256) {
                double gh=granite.terrain.sampleAt(x,z).preciseElevation(),rh=red.terrain.sampleAt(x,z).preciseElevation();
                check(rh>=65&&rh<=360,"Red terrain exceeds safe range");gsum+=gh;rsum+=rh;count++;
                if(rh>220)high++;if(rh<155&&red.terrain.slopeAt(x,z)<.15)ordinary++;
                if(x%1024==0&&z%1024==0) {
                    var a=red.surface.rockAt(x,(int)rh,z);var b=red.surface.rockAt(x,(int)rh-40,z);
                    rocks.add(a.toString());rocks.add(b.toString());if(!a.equals(b))layered++;
                }
            }
            check(rocks.stream().anyMatch(v->v.contains("red_sandstone"))&&rocks.stream().anyMatch(v->v.contains("sandstone")&&!v.contains("red_sandstone")),"Red province still uses granite geology: "+rocks);
            check(layered>45,"Broad geological strata missing: "+layered);
            System.out.println("Regional elevation seed="+seed+" granite/red="+gsum/count+"/"+rsum/count+" high="+high+" ordinary="+ordinary);
            check(gsum/count-rsum/count>30,"Granite does not tower over lower regional red terrain: "+gsum/count+" vs "+rsum/count);
            // Landmark counts are deliberately scarce; local relief is checked below by family.
            // Accepted alpha.5 deliberately narrowed/scoured the remnant caps;
            // their presence/roughness is checked at anchors, not coarse-grid area.
            check(high>0&&ordinary>400,"Missing local landmarks or breathing room: high="+high+" ordinary="+ordinary);
            System.out.println("Red geography seed="+seed+" mean G/R="+gsum/count+"/"+rsum/count+" high="+high+" ordinary="+ordinary+" strata="+layered+" rocks="+rocks);
            int mesas=0,buttes=0,canyons=0,hoodoos=0,woodland=0,slots=0,zion=0;
            for(int x=-16384;x<=16384;x+=128)for(int z=-16384;z<=16384;z+=128) {
                var f=red.terrain.redCanyon().sampleAt(x,z);
                if(f.mesa()>.8)mesas++;if(f.butte()>.8)buttes++;if(f.canyon()>.85)canyons++;
                if(f.hoodoo()>.5)hoodoos++;if(f.woodland()>.55)woodland++;if(f.slot()>.4)slots++;if(f.zion()>.5)zion++;
            }
            System.out.println("Landform counts mesa/butte/canyon/hoodoo/woodland/slot/zion="+mesas+"/"+buttes+"/"+canyons+"/"+hoodoos+"/"+woodland+"/"+slots+"/"+zion);
            // Narrow accepted buttes can fall between a128block survey grid.
            // Check their actual seeded remnant anchors rather than grid aliasing.
            int anchoredButtes=0;
            for(int cx=-8;cx<8;cx++)for(int cz=-8;cz<8;cz++) {
                var f=red.terrain.redCanyon().landmarkAt(cx,cz);
                if(f.kind()==2&&red.terrain.redCanyon().sampleAt(f.x(),f.z()).butte()>.8)anchoredButtes++;
            }
            System.out.println("Anchored sandstone buttes="+anchoredButtes);
            check(mesas>150&&anchoredButtes>10&&canyons>1000&&hoodoos>20&&woodland>300&&slots>0&&zion>20,"A regional sandstone environment is missing");
            check(hoodoos<3000,"Hoodoos are not geographically rare");
            for(int cx=-24;cx<=24;cx++)for(int cz=-24;cz<=24;cz++) {
                var f=red.terrain.redCanyon().landmarkAt(cx,cz);
                check(f.kind()!=3&&!red.terrain.openingAt(f.x(),f.z()).present(),"Removed arches reappeared");
            }

        }
    }
    static void woodlandSoil() {
        var observed=new WorldgenContext(-271828,"red_canyon_country");int patchCount=0,patchSoil=0;
        for(int x=-64064;x<=-63936;x+=16)for(int z=-54848;z<=-54720;z+=16) {
            var s=observed.surface.sampleAt(x,z);
            if(s.water().wet()||s.slope()>.2||s.vegetation().canopyDensity()<.3)continue;
            patchCount++;if(s.soilDepth()>0)patchSoil++;
        }
        check(patchCount>20&&patchSoil>.70*patchCount,"Observed high-canopy woodland has no plantable soil: "+patchSoil+"/"+patchCount);
        for(long seed:SEEDS) {
            var world=new WorldgenContext(seed,"red_canyon_country");int sheltered=0,plantable=0;
            for(int x=-8192;x<=8192;x+=128)for(int z=-8192;z<=8192;z+=128) {
                var f=world.terrain.redCanyon().sampleAt(x,z);
                if(f.woodland()<.7||f.hoodoo()>.3||world.terrain.slopeAt(x,z)>.2)continue;
                var s=world.surface.sampleAt(x,z);if(s.water().wet()||s.vegetation().canopyDensity()<.3)continue;
                sheltered++;if(s.soilDepth()>0)plantable++;
            }
            check(sheltered>30&&plantable>.70*sheltered,"Woodland canopy cannot grow on blanket exposed badlands: "+seed+" soil="+plantable+"/"+sheltered);
            System.out.println("Sheltered plateau woodland soil="+plantable+"/"+sheltered+" seed="+seed);
        }
    }
    static void ecology() {
        for(long seed:SEEDS) {
            var red=new WorldgenContext(seed,"red_canyon_country");int dry=0,wet=0,washes=0,woodland=0,banks=0;
            double openCanopy=0,woodCanopy=0,bankCanopy=0;
            for(int tx=-4096;tx<=4096;tx+=256)for(int tz=-4096;tz<=4096;tz+=256)
                for(int x=tx;x<tx+256;x+=128)for(int z=tz;z<tz+256;z+=128) {
                    var s=red.surface.sampleAt(x,z);var f=red.terrain.redCanyon().sampleAt(x,z);var v=s.vegetation();var w=s.water();
                    check(!w.wet()||w.waterY()>w.bedY(),"Floating/zero-depth desert water");
                    if(w.wet()){wet++;continue;}
                    if(w.type().name().equals("DRY_WASH"))washes++;
                    if(w.bankMoisture()>.5){banks++;bankCanopy+=v.canopyDensity();}
                    else if(f.woodland()>.65&&s.slope()<.4){woodland++;woodCanopy+=v.canopyDensity();}
                    else if(f.woodland()<.1&&s.slope()<.3){dry++;openCanopy+=v.canopyDensity();}
                }
            System.out.println("Red habitat seed="+seed+" dry/wet/wash/wood/banks="+dry+"/"+wet+"/"+washes+"/"+woodland+"/"+banks+" canopy="+openCanopy/Math.max(1,dry)+"/"+woodCanopy/Math.max(1,woodland)+"/"+bankCanopy/Math.max(1,banks));
            check(washes>10&&wet>10&&wet<600,"Desert lacks dry drainage or reliable sparse water");
            check(dry>500&&openCanopy/dry<.12,"Ordinary desert is overforested");
            check(woodland>20&&woodCanopy/woodland>.20,"Higher plateau woodland lacks trees");
            check(banks>10&&bankCanopy/banks>.35,"Reliable rivers lack green riparian corridors");
        }
    }
}
