package com.owenbard.backcountry_wilds;

import com.google.gson.JsonObject;
import com.owenbard.backcountry_wilds.terrain.landforms.AdvancedDivideLandform;
import com.owenbard.backcountry_wilds.terrain.landforms.AdvancedDivideLandform.Stage;
import com.owenbard.backcountry_wilds.terrain.landforms.LandformFields.LandformType;
import com.owenbard.backcountry_wilds.terrain.profiles.AdvancedTerrainProfile;
import java.util.*;

/** Pure H0 provider gates: no bootstrap, native reservoir cuts, regional pages or Minecraft runtime. */
public final class AdvancedProfileBehaviorChecks {
    private static final long[] SEEDS={8675309,-271828,314159265};
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    private static AdvancedTerrainProfile profile(String key,double value) {
        var json=new JsonObject();json.addProperty("recipe","divide");json.addProperty(key,value);
        if(key.equals("meso_roughness")&&value<AdvancedTerrainProfile.divide().microRoughness())json.addProperty("micro_roughness",0);
        return AdvancedTerrainProfile.fromJson(json);
    }
    private static AdvancedTerrainProfile weights(LandformType... disabled) {
        var json=new JsonObject();json.addProperty("recipe","divide");var weights=new JsonObject();
        AdvancedTerrainProfile.divide().weights().forEach((type,value)->weights.addProperty(type.name().toLowerCase(Locale.ROOT),value));
        for(var type:disabled)weights.addProperty(type.name().toLowerCase(Locale.ROOT),0);
        json.add("landform_weights",weights);return AdvancedTerrainProfile.fromJson(json);
    }
    private static AdvancedDivideLandform provider(long seed,AdvancedTerrainProfile profile,Stage stage){return new AdvancedDivideLandform(seed,profile,stage);}
    private static void removed(LandformType type,Stage active,Stage preceding) {
        var recipe=weights(type);check(recipe.weight(type)==0,"JSON weight override was ignored: "+type);
        var off=provider(SEEDS[0],recipe,active);var earlier=provider(SEEDS[0],recipe,preceding);
        var on=provider(SEEDS[0],AdvancedTerrainProfile.divide(),active);int changed=0;
        for(int x=-2304;x<=2304;x+=96)for(int z=-2304;z<=2304;z+=96) {
            double h=off.fieldsAt(x,z).height();
            check(Double.doubleToLongBits(h)==Double.doubleToLongBits(earlier.fieldsAt(x,z).height()),"Zero "+type+" weight leaves its stage active at "+x+","+z);
            if(Math.abs(h-on.fieldsAt(x,z).height())>1e-8)changed++;
        }
        check(changed>50,"Zero "+type+" weight fixture never removed meaningful geometry");
    }
    private static void secondaryWeights() {
        var off=provider(SEEDS[0],weights(LandformType.SECONDARY_RIDGE,LandformType.CIRQUE,LandformType.BASIN),Stage.MESO);
        var earlier=provider(SEEDS[0],weights(LandformType.SECONDARY_RIDGE,LandformType.CIRQUE,LandformType.BASIN),Stage.VALLEYS);
        var normal=provider(SEEDS[0],AdvancedTerrainProfile.divide(),Stage.MESO);int changed=0;
        for(int x=-2304;x<=2304;x+=96)for(int z=-2304;z<=2304;z+=96) {
            double h=off.fieldsAt(x,z).height();check(Double.doubleToLongBits(h)==Double.doubleToLongBits(earlier.fieldsAt(x,z).height()),"Zero secondary/cirque weights leave meso geometry active");
            if(Math.abs(h-normal.fieldsAt(x,z).height())>1e-8)changed++;
        }
        check(changed>50,"Secondary/cirque stage fixture is vacuous");
    }
    private static void width() {
        var narrow=provider(SEEDS[0],profile("valley_width",80),Stage.VALLEYS);
        var wide=provider(SEEDS[0],profile("valley_width",380),Stage.VALLEYS);int changed=0,narrowFloors=0,wideFloors=0;
        for(int x=-2304;x<=2304;x+=96)for(int z=-2304;z<=2304;z+=96) {
            var a=narrow.fieldsAt(x,z);var b=wide.fieldsAt(x,z);
            if(a.valley()>.7)narrowFloors++;if(b.valley()>.7)wideFloors++;
            check(b.valley()+1e-12>=a.valley(),"Wider valley has a smaller raw footprint");
            if(Math.abs(a.height()-b.height())>1)changed++;
        }
        check(changed>100&&wideFloors>narrowFloors+100,"Valley-width JSON changes no meaningful geometry: changed="+changed+" floors="+narrowFloors+"/"+wideFloors);
    }
    private static void depth() {
        // Isolate the major valley stage; a depth control acting only on later cirques is insufficient.
        var shallow=provider(SEEDS[0],profile("valley_depth",0),Stage.VALLEYS);
        var deep=provider(SEEDS[0],profile("valley_depth",150),Stage.VALLEYS);int changed=0;double incision=0;
        for(int x=-2304;x<=2304;x+=96)for(int z=-2304;z<=2304;z+=96) {
            double a=shallow.fieldsAt(x,z).height(),b=deep.fieldsAt(x,z).height();
            check(b<=a+1e-10,"Greater valley depth raises raw terrain");
            if(a-b>2){changed++;incision+=a-b;}
        }
        check(changed>100&&incision>1000,"Valley-depth JSON does not control major valley incision: changed="+changed+" total="+incision);
    }
    private static void roughness(String key,Stage stage) {
        var off=provider(SEEDS[0],profile(key,0),stage);
        var on=provider(SEEDS[0],AdvancedTerrainProfile.divide(),stage);int changed=0;double maximum=0;
        for(int x=-2304;x<=2304;x+=96)for(int z=-2304;z<=2304;z+=96) {
            double difference=Math.abs(off.fieldsAt(x,z).height()-on.fieldsAt(x,z).height());
            maximum=Math.max(maximum,difference);if(difference>1e-8)changed++;
        }
        check(changed>100&&maximum>(key.equals("meso_roughness")?.1:.01),key+" JSON is decorative: changed="+changed+" max="+maximum);
    }
    private static void morphology() {
        final int size=65,step=96,origin=-3072;
        for(long seed:SEEDS) {
            var full=provider(seed,AdvancedTerrainProfile.divide(),Stage.FULL);
            var primary=provider(seed,AdvancedTerrainProfile.divide(),Stage.PRIMARY);
            var valleys=provider(seed,AdvancedTerrainProfile.divide(),Stage.VALLEYS);
            boolean[] bodies=new boolean[size*size],floors=new boolean[size*size];
            var snapshots=new AdvancedDivideLandform.Fields[size*size];int body=0,high=0,incised=0,spurs=0,heads=0;
            for(int z=0;z<size;z++)for(int x=0;x<size;x++) {
                int px=origin+x*step,pz=origin+z*step,index=z*size+x;var f=full.fieldsAt(px,pz);snapshots[index]=f;
                check(Double.isFinite(f.height())&&f.height()>=70&&f.height()<=495,"Raw provider has invalid height");
                bodies[index]=f.height()>=230;if(bodies[index])body++;
                floors[index]=f.valley()>=.55;if(f.height()>310)high++;
                if(f.valley()>.8&&primary.fieldsAt(px,pz).height()-valleys.fieldsAt(px,pz).height()>35)incised++;
                if(f.valley()<.4&&f.mountainEnvelope()>.45&&f.secondaryRidge()>.1)spurs++;
                if(f.cirque()>.05&&f.valley()>.15&&f.primaryRidge()>.2)heads++;
            }
            var massif=largest(bodies,size);var valley=largest(floors,size);
            check(body>=100&&high>=25&&massif[0]>=60&&massif[1]*step>=1200,"Raw mountain has no broad connected high footprint seed="+seed+" bodies="+body+" high="+high+" component="+Arrays.toString(massif));
            check(incised>=25&&valley[0]>=12&&valley[1]*step>=1000&&spurs>=50&&heads>=5,"Raw valley hierarchy is vacuous seed="+seed+" incised="+incised+" valley="+Arrays.toString(valley)+" spurs="+spurs+" heads="+heads);
            // Exceed the provider cache before reversed reconstruction, independently of native H1 work.
            for(int i=0;i<8300;i++)full.fieldsAt(100_000+i*64,-100_000);
            for(int z=size-1;z>=0;z--)for(int x=size-1;x>=0;x--)check(snapshots[z*size+x].equals(full.fieldsAt(origin+x*step,origin+z*step)),"Provider cache eviction changes H0 fields");
            var reverse=provider(seed,AdvancedTerrainProfile.divide(),Stage.FULL);
            for(int z=size-1;z>=0;z--)for(int x=size-1;x>=0;x--)check(snapshots[z*size+x].equals(reverse.fieldsAt(origin+x*step,origin+z*step)),"Provider construction/order changes H0 fields");
            System.out.println("PROFILE H0 seed="+seed+" bodies="+body+" high="+high+" massifCells/span="+Arrays.toString(massif)+" valleyCells/span="+Arrays.toString(valley)+" incised="+incised+" spurs="+spurs+" heads="+heads);
        }
    }
    private record Summit(int x,int z,double height) {}
    private static final int[][] DIRECTIONS={{1,0},{1,1},{0,1},{-1,1},{-1,0},{-1,-1},{0,-1},{1,-1}};
    /** Refine coarse high maxima without relying on provider peak diagnostics. */
    private static Summit summit(AdvancedDivideLandform provider,int x,int z) {
        double height=provider.fieldsAt(x,z).height();
        for(int iteration=0;iteration<32;iteration++) {
            int nextX=x,nextZ=z;double nextHeight=height;
            for(var direction:DIRECTIONS) {
                int nx=x+direction[0]*16,nz=z+direction[1]*16;
                double h=provider.fieldsAt(nx,nz).height();
                if(h>nextHeight){nextX=nx;nextZ=nz;nextHeight=h;}
            }
            if(nextX==x&&nextZ==z)break;
            x=nextX;z=nextZ;height=nextHeight;
        }
        return new Summit(x,z,height);
    }
    /** Both sides must fall: a steep one-sided valley wall is not a rugged summit. */
    private static double opposingRelief(AdvancedDivideLandform provider,Summit peak,int radius) {
        double best=0;
        for(int i=0;i<4;i++) {
            var a=DIRECTIONS[i];
            double normalization=Math.hypot(a[0],a[1]);
            int dx=(int)Math.round(a[0]*radius/normalization),dz=(int)Math.round(a[1]*radius/normalization);
            double dropA=peak.height-provider.fieldsAt(peak.x+dx,peak.z+dz).height();
            double dropB=peak.height-provider.fieldsAt(peak.x-dx,peak.z-dz).height();
            best=Math.max(best,Math.min(dropA,dropB));
        }
        return best;
    }
    @FunctionalInterface private interface Height { double at(int x,int z); }
    /** Minimum fall around the whole ring measures the gentlest crest, not just steep flanks. */
    private static double crestRelief(Height height,Summit peak,int radius) {
        double minimum=Double.POSITIVE_INFINITY;
        for(int i=0;i<16;i++) {
            double angle=i*Math.PI/8;
            int dx=(int)Math.round(Math.cos(angle)*radius),dz=(int)Math.round(Math.sin(angle)*radius);
            minimum=Math.min(minimum,peak.height-height.at(peak.x+dx,peak.z+dz));
        }
        return minimum;
    }
    private static boolean rugged(double flank64,double flank128,double crest64,double crest128) {
        return flank64>=20&&flank128>=35&&crest64>=6&&crest128>=12;
    }
    private static void ruggedSummits() {
        // A tall smooth dome is a nonvacuous negative control, even with substantial 128-block relief.
        Height dome=(x,z)->250+200*Math.exp(-(x*(double)x+z*(double)z)/(2*180.0*180));
        var domePeak=new Summit(0,0,450);
        double dome64=crestRelief(dome,domePeak,64),dome128=crestRelief(dome,domePeak,128);
        check(!rugged(dome64,dome128,dome64,dome128),"Summit gate accepts a smooth 400-block-wide dome");
        for(long seed:SEEDS) {
            var raw=provider(seed,AdvancedTerrainProfile.divide(),Stage.FULL);
            List<Summit> peaks=new ArrayList<>();
            for(int z=-2976;z<=2976;z+=96)for(int x=-2976;x<=2976;x+=96) {
                var field=raw.fieldsAt(x,z);
                if(field.height()<310||field.mountainEnvelope()<.5||field.primaryRidge()<.45||field.valley()>.4)continue;
                boolean maximum=true;
                for(var d:DIRECTIONS)if(raw.fieldsAt(x+d[0]*96,z+d[1]*96).height()>field.height()){maximum=false;break;}
                if(!maximum)continue;
                var refined=summit(raw,x,z);var f=raw.fieldsAt(refined.x,refined.z);
                if(f.mountainEnvelope()<.5||f.primaryRidge()<.45||f.valley()>.4)continue;
                if(peaks.stream().noneMatch(p->Math.hypot(p.x-refined.x,p.z-refined.z)<128))peaks.add(refined);
            }
            // Rank before evaluating: rough low foothills cannot compensate for rounded dominant summits.
            peaks.sort(Comparator.comparingDouble(Summit::height).reversed());
            var dominant=peaks.subList(0,Math.min(12,peaks.size()));
            int rugged=0,saddles=0;double max64=0,max128=0,maxCrest64=0,maxCrest128=0;
            for(var peak:dominant) {
                double relief64=opposingRelief(raw,peak,64),relief128=opposingRelief(raw,peak,128);
                double crest64=crestRelief((x,z)->raw.fieldsAt(x,z).height(),peak,64);
                double crest128=crestRelief((x,z)->raw.fieldsAt(x,z).height(),peak,128);
                max64=Math.max(max64,relief64);max128=Math.max(max128,relief128);
                maxCrest64=Math.max(maxCrest64,crest64);maxCrest128=Math.max(maxCrest128,crest128);
                if(rugged(relief64,relief128,crest64,crest128))rugged++;
            }
            for(int i=0;i<peaks.size();i++)for(int j=i+1;j<peaks.size();j++) {
                var a=peaks.get(i);var b=peaks.get(j);double distance=Math.hypot(a.x-b.x,a.z-b.z);
                if(distance<256||distance>1024)continue;
                int steps=(int)Math.ceil(distance/64);double lowest=Math.min(a.height,b.height);boolean connected=true;
                for(int k=1;k<steps;k++) {
                    int x=(int)Math.round(a.x+(b.x-a.x)*(double)k/steps),z=(int)Math.round(a.z+(b.z-a.z)*(double)k/steps);
                    var f=raw.fieldsAt(x,z);lowest=Math.min(lowest,f.height());
                    if(f.height()<230||f.mountainEnvelope()<.45||f.primaryRidge()<.2){connected=false;break;}
                }
                if(connected&&Math.min(a.height,b.height)-lowest>=25)saddles++;
            }
            System.out.println("PROFILE SUMMITS seed="+seed+" peaks="+peaks.size()+" dominant="+dominant.size()+" rugged="+rugged+" connectedSaddles="+saddles+" maxOpposingRelief64/128="+max64+"/"+max128+" maxCrestRelief64/128="+maxCrest64+"/"+maxCrest128);
            check(dominant.size()>=5&&rugged>=3&&rugged*2>=dominant.size(),
                "Dominant raw summits retain smooth crowns seed="+seed+" count="+dominant.size()+" rugged="+rugged+" relief64/128="+max64+"/"+max128);
            check(saddles>=1,"High raw peaks lack a connected ridge saddle hierarchy seed="+seed);
        }
    }
    /** Eight-neighbor components; return largest cell count and that component's longest grid span. */
    private static int[] largest(boolean[] mask,int size) {
        boolean[] seen=new boolean[mask.length];int[] queue=new int[mask.length],best={0,0};
        for(int start=0;start<mask.length;start++)if(mask[start]&&!seen[start]) {
            int read=0,write=0,minX=size,maxX=0,minZ=size,maxZ=0;queue[write++]=start;seen[start]=true;
            while(read<write){int index=queue[read++],x=index%size,z=index/size;minX=Math.min(minX,x);maxX=Math.max(maxX,x);minZ=Math.min(minZ,z);maxZ=Math.max(maxZ,z);
                for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++)if(dx!=0||dz!=0){int nx=x+dx,nz=z+dz;if(nx>=0&&nx<size&&nz>=0&&nz<size){int next=nz*size+nx;if(mask[next]&&!seen[next]){seen[next]=true;queue[write++]=next;}}}
            }
            if(write>best[0])best=new int[]{write,Math.max(maxX-minX,maxZ-minZ)};
        }
        return best;
    }
    private static void gate(List<String> failures,String name,Runnable test) {
        try{test.run();System.out.println("PASS profile behavior "+name);}catch(AssertionError failure){failures.add(name+": "+failure.getMessage());System.out.println("RED profile behavior "+name+": "+failure.getMessage());}
    }
    public static void run() {
        List<String> failures=new ArrayList<>();
        gate(failures,"mountain weight",()->removed(LandformType.MOUNTAIN_MASS,Stage.MACRO,Stage.BASE));
        gate(failures,"primary weight",()->removed(LandformType.PRIMARY_RIDGE,Stage.PRIMARY,Stage.MACRO));
        gate(failures,"glacial valley weight",()->removed(LandformType.GLACIAL_VALLEY,Stage.VALLEYS,Stage.PRIMARY));
        gate(failures,"secondary/cirque weights",AdvancedProfileBehaviorChecks::secondaryWeights);
        gate(failures,"valley width",AdvancedProfileBehaviorChecks::width);
        gate(failures,"major valley depth",AdvancedProfileBehaviorChecks::depth);
        gate(failures,"meso amplitude",()->roughness("meso_roughness",Stage.MESO));
        gate(failures,"micro amplitude",()->roughness("micro_roughness",Stage.FULL));
        gate(failures,"raw connected hierarchy and determinism",AdvancedProfileBehaviorChecks::morphology);
        gate(failures,"rugged dominant summits and connected saddles",AdvancedProfileBehaviorChecks::ruggedSummits);
        if(!failures.isEmpty())throw new AssertionError("Advanced profile behavior failures: "+String.join("; ",failures));
    }
    public static void main(String[] args){if(args.length>0&&args[0].equals("summits"))ruggedSummits();else run();}
}
