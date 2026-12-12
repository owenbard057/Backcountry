package com.owenbard.backcountry_wilds;

import com.google.gson.Gson;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.nio.file.*;
import java.util.*;

/** Immutable alpha.6 columns and saved three-province selection for later expansion. */
final class FrozenNorthernChecks {
    private static final Path FILE=Path.of("src/test/resources/alpha6-northern-baseline.jsonl");
    private static final List<String> SAVED=List.of("granite_highlands","red_canyon_country","great_northern_forest");
    private record Row(long seed,String mode,int x,int z,List<Object> fields) {}
    private static Row row(WorldgenContext w,String mode,int x,int z) {
        var t=w.terrain.sampleAt(x,z);var c=w.climate.sampleAt(x,z);var s=w.surface.sampleAt(x,z);var v=s.vegetation();var h=s.water();
        return new Row(w.seed,mode,x,z,List.of(t.preciseElevation(),c.temperature(),c.moisture(),
            v.canopyDensity(),v.understoryDensity(),v.primarySpecies().toString(),v.primarySpeciesShare(),
            h.bedY(),h.waterY(),s.top().toString(),s.soilDepth(),s.snow(),s.talus(),
            w.surface.rockAt(x,h.bedY()-20,z).toString(),w.provinces.describeAt(x,z)));
    }
    static void run(boolean capture) throws Exception {
        var gson=new Gson();StringBuilder output=new StringBuilder();
        if(capture) {
            if(Files.exists(FILE))throw new AssertionError("Never overwrite the frozen alpha.6 fixture");
            for(long seed:MultiProvinceChecks.SEEDS)for(String mode:List.of("great_northern_forest","granite_highlands","all")) {
                var w=new WorldgenContext(seed,mode,SAVED);int extent=mode.equals("all")?65536:8192,step=mode.equals("all")?16384:2048;
                for(int x=-extent;x<=extent;x+=step)for(int z=-extent;z<=extent;z+=step)
                    output.append(gson.toJson(row(w,mode,x,z))).append('\n');
            }
            // Pin the exact atlas feature columns, including narrow coast fronts
            // and rock islands that a broad grid can legitimately miss.
            var atlas=com.google.gson.JsonParser.parseString(Files.readString(Path.of("src/gametest/resources/northern-locations.json"))).getAsJsonArray();
            for(var item:atlas) {
                var entry=item.getAsJsonObject();long seed=entry.get("seed").getAsLong();var w=new WorldgenContext(seed,"all",SAVED);
                for(var site:entry.getAsJsonArray("sites")) {
                    var p=site.getAsJsonObject();int x=p.get("x").getAsInt(),z=p.get("z").getAsInt();
                    for(int dx=-8;dx<=8;dx+=8)for(int dz=-8;dz<=8;dz+=8)
                        output.append(gson.toJson(row(w,"all",x+dx,z+dz))).append('\n');
                }
            }
            Files.writeString(FILE,output);System.out.println("Captured immutable alpha.6 rows="+output.toString().lines().count());
        } else {
            Map<String,WorldgenContext> worlds=new HashMap<>();int checked=0;
            for(String line:Files.readAllLines(FILE)) {
                var expected=gson.fromJson(line,Row.class);
                var w=worlds.computeIfAbsent(expected.seed()+":"+expected.mode(),k->new WorldgenContext(expected.seed(),expected.mode(),SAVED));
                String actual=gson.toJson(row(w,expected.mode(),expected.x(),expected.z()));
                if(!line.equals(actual))
                    throw new AssertionError("Frozen alpha.6 changed at "+expected.seed()+":"+expected.mode()+":"+expected.x()+","+expected.z()+" expected "+line+" actual "+actual);
                checked++;
            }
            System.out.println("PASS exact alpha.6 terrain/ecology/water/surface/saved-set rows="+checked);
        }
    }
}
