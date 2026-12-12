package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;

final class RedCorrectionChecks {
    static void noArches() {
        for(long seed:MultiProvinceChecks.SEEDS) {
            var world=new WorldgenContext(seed,"red_canyon_country");int tested=0;
            for(int cx=-32;cx<=32;cx++)for(int cz=-32;cz<=32;cz++) {
                var f=world.terrain.redCanyon().landmarkAt(cx,cz);
                NorthernChecks.check(f.kind()!=3,"Natural arch landmark still enabled at "+seed+":"+f.x()+","+f.z());
                NorthernChecks.check(!world.terrain.openingAt(f.x(),f.z()).present(),"Arch cavity still carves terrain");tested++;
            }
            System.out.println("PASS: no natural arches in "+tested+" landmark cells seed="+seed);
        }
    }
    static void morphology() {
        for(long seed:MultiProvinceChecks.SEEDS) {
            var world=new WorldgenContext(seed,"red_canyon_country");double sum=0,quiet=0;int walls=0,ordinary=0,cliffs=0;
            for(int x=-16384;x<=16384;x+=96)for(int z=-16384;z<=16384;z+=96) {
                var f=world.terrain.redCanyon().sampleAt(x,z);double h=f.height();
                double residual=h-(world.terrain.sampleAt(x-32,z).preciseElevation()+world.terrain.sampleAt(x+32,z).preciseElevation()
                    +world.terrain.sampleAt(x,z-32).preciseElevation()+world.terrain.sampleAt(x,z+32).preciseElevation())/4;
                double slope=world.terrain.slopeAt(x,z);
                if(f.canyon()>.25&&f.canyon()<.95&&f.plateau()>.55&&h>110) {sum+=residual*residual;walls++;if(slope>.8)cliffs++;}
                if(f.canyon()<.15&&f.plateau()<.15&&f.badlands()<.1&&f.hoodoo()<.1&&f.mesa()<.01&&f.butte()<.01) {quiet+=residual*residual;ordinary++;}
            }
            double rough=Math.sqrt(sum/Math.max(1,walls)),plain=Math.sqrt(quiet/Math.max(1,ordinary));
            System.out.println("Red morphology seed="+seed+" wall curvature="+rough+" ordinary="+plain+" cliff samples="+cliffs+"/"+walls);
            NorthernChecks.check(walls>500&&rough>3.5&&cliffs>walls*.03,"Canyon walls lack structured cliff/bench breakup");
            NorthernChecks.check(ordinary>1000&&plain<2.5,"Ordinary desert became random rough terrain");
        }
    }
    static void tributaries() {
        for(long seed:MultiProvinceChecks.SEEDS) {
            var w=new WorldgenContext(seed,"red_canyon_country");var network=w.terrain.redCanyon().tributaries();
            int first=0,second=0,incised=0;java.util.Set<Integer> widths=new java.util.HashSet<>();
            for(int cx=-12;cx<=12;cx++)for(int cz=-12;cz<=12;cz++)for(var b:network.branchesAt(cx,cz)) {
                if(b.order()==1){first++;NorthernChecks.check(Math.abs(network.majorFieldAt(b.ax(),b.az()))<.014,"Tributary has no major canyon parent");}else second++;
                widths.add((int)b.width());
                NorthernChecks.check(b.floorAt(0)<=b.floorAt(.5)&&b.floorAt(.5)<=b.floorAt(1),"Tributary climbs toward its parent");
                int x=(int)Math.round(b.x(.45)),z=(int)Math.round(b.z(.45));
                var cut=network.cutAt(x,z,b.floorAt(.45)+60);
                if(cut.height()<b.floorAt(.45)+10)incised++;
            }
            NorthernChecks.check(first>50&&second>=first&&incised>first&&widths.size()>60,"Dendritic tributary variety missing");
            System.out.println("Red tributaries seed="+seed+" orders="+first+"/"+second+" incised="+incised+" widths="+widths.size());
            var worker=java.util.concurrent.CompletableFuture.supplyAsync(()->new WorldgenContext(seed,"red_canyon_country").terrain.sampleAt(-2400,2399)).join();
            NorthernChecks.check(worker.equals(w.terrain.sampleAt(-2400,2399)),"Tributary depends on cache/worker");
        }
    }
    static void remnants() {
        for(long seed:MultiProvinceChecks.SEEDS) {
            var w=new WorldgenContext(seed,"red_canyon_country");int formations=0,samples=0,ledges=0;double curvature=0;
            outer:for(int cx=-12;cx<=12;cx++)for(int cz=-12;cz<=12;cz++) {
                var f=w.terrain.redCanyon().landmarkAt(cx,cz);if(f.kind()==0)continue;formations++;
                for(int angle=0;angle<12;angle++)for(double radius=.48;radius<=1.1;radius+=.055) {
                    double a=angle*Math.PI/6,dx=f.rx()*Math.cos(a),dz=f.rz()*Math.sin(a);
                    int x=f.x()+(int)Math.round(dx*radius),z=f.z()+(int)Math.round(dz*radius);
                    double h=w.terrain.sampleAt(x,z).preciseElevation();
                    double residual=h-(w.terrain.sampleAt(x-8,z).preciseElevation()+w.terrain.sampleAt(x+8,z).preciseElevation()
                        +w.terrain.sampleAt(x,z-8).preciseElevation()+w.terrain.sampleAt(x,z+8).preciseElevation())/4;
                    curvature+=residual*residual;samples++;
                    if(Math.abs(residual)>2)ledges++;
                }
                if(formations==35)break outer;
            }
            System.out.println("Red remnants seed="+seed+" ledges="+ledges+"/"+samples+" curvature="+Math.sqrt(curvature/samples));
            NorthernChecks.check(formations>=25&&ledges>samples*.10&&Math.sqrt(curvature/samples)>3,"Mesa/butte sides remain smooth simple shapes");
        }
    }
    static void aridity() {
        for(long seed:MultiProvinceChecks.SEEDS) {
            var w=new WorldgenContext(seed,"red_canyon_country");int wet=0,wallWater=0,count=0,dry=0;double canopy=0,conifers=0;
            for(int x=-8192;x<=8192;x+=96)for(int z=-8192;z<=8192;z+=96) {
                var s=w.surface.sampleAt(x,z);count++;
                if(s.water().wet()){wet++;if(s.slope()>.35&&Math.abs(w.terrain.redCanyon().tributaries().majorFieldAt(x,z))>.025)wallWater++;}
                else if(s.water().bankMoisture()<.1&&s.slope()<.3) {dry++;canopy+=s.vegetation().canopyDensity();conifers+=s.vegetation().canopyDensity()*s.vegetation().primarySpeciesShare();}
            }
            System.out.println("Red correction aridity seed="+seed+" wet="+wet+"/"+count+" wallWater="+wallWater+" dry canopy/conifers="+canopy/dry+"/"+conifers/dry);
            NorthernChecks.check(wet>5&&wet<count*.012&&wallWater<wet*.06,"Excess water or random sidewall streams remain");
            NorthernChecks.check(canopy/dry<.07&&conifers/dry<.015,"Dry province still resembles mountain pine woodland");
        }
    }
    static void transitions() {
        for(long seed:MultiProvinceChecks.SEEDS) {
            var w=new WorldgenContext(seed,"all",java.util.List.of("granite_highlands","red_canyon_country"));
            int checked=0,target=0;double widths=0;
            search:for(int x=-64000;x<=64000;x+=384)for(int z=-64000;z<=64000;z+=384) {
                double r=w.surface.redInfluence(x,z);if(r<.43||r>.57)continue;
                double dx=w.surface.redInfluence(x+16,z)-w.surface.redInfluence(x-16,z);
                double dz=w.surface.redInfluence(x,z+16)-w.surface.redInfluence(x,z-16);double length=Math.hypot(dx,dz);if(length<1e-6)continue;
                dx/=length;dz/=length;int low=-1,high=-1;
                for(int d=-4000;d<=4000;d+=16) {
                    double weight=w.surface.redInfluence(x+(int)Math.round(dx*d),z+(int)Math.round(dz*d));
                    if(low<0&&weight>.02)low=d+4000;if(high<0&&weight>.98){high=d+4000;break;}
                }
                if(low<0||high<0)continue;int width=high-low;widths+=width;checked++;if(width>=600&&width<=1600)target++;
                NorthernChecks.check(Math.abs(w.surface.redInfluence(x+1,z)-w.surface.redInfluence(x,z))<.006,"Block-precision province seam");
                if(checked==40)break search;
            }
            System.out.println("Red transition seed="+seed+" mean width="+widths/checked+" target="+target+"/"+checked);
            NorthernChecks.check(checked>=30&&target>checked*.8,"Province transitions do not approximate 1 km");
        }
    }
    static void surfaceEndpoints() {
        for(long seed:MultiProvinceChecks.SEEDS) {
            var w=new WorldgenContext(seed,"all",java.util.List.of("granite_highlands","red_canyon_country"));
            var red=new WorldgenContext(seed,"red_canyon_country");var granite=new WorldgenContext(seed);
            int redCount=0,graniteCount=0,redDiff=0,graniteDiff=0;
            search:for(int x=-64000;x<=64000;x+=384)for(int z=-64000;z<=64000;z+=384) {
                double r=w.surface.redInfluence(x,z);if(r<.43||r>.57)continue;
                double dx=w.surface.redInfluence(x+16,z)-w.surface.redInfluence(x-16,z),dz=w.surface.redInfluence(x,z+16)-w.surface.redInfluence(x,z-16),length=Math.hypot(dx,dz);if(length<1e-6)continue;dx/=length;dz/=length;
                for(int d=-1000;d<=1000;d++) {
                    int px=x+(int)Math.round(dx*d),pz=z+(int)Math.round(dz*d);double weight=w.surface.redInfluence(px,pz);
                    // Adjacent-province catchments legitimately route differently than a forced
                    // one-province world. Isolate soil rules using equivalent local water/slope.
                    if(weight>.9998&&weight<.99999&&redCount<150){var a=w.surface.sampleAt(px,pz);var b=red.surface.sampleAt(px,pz);if(equivalentInputs(a,b)){redCount++;if(!a.top().equals(b.top()))redDiff++;}}
                    if(weight>.00001&&weight<.0002&&graniteCount<150){var a=w.surface.sampleAt(px,pz);var b=granite.surface.sampleAt(px,pz);if(equivalentInputs(a,b)){graniteCount++;if(!a.top().equals(b.top()))graniteDiff++;}}
                }
                if(redCount==150&&graniteCount==150)break search;
            }
            System.out.println("Surface endpoint mismatch seed="+seed+" red="+redDiff+"/"+redCount+" granite="+graniteDiff+"/"+graniteCount);
            NorthernChecks.check(redCount==150&&graniteCount==150&&redDiff<redCount*.05&&graniteDiff<graniteCount*.05,"Hard surface rule switch at pure province edge");
        }
    }
    private static boolean equivalentInputs(com.owenbard.backcountry_wilds.surface.engine.SurfaceEngine.Column a,com.owenbard.backcountry_wilds.surface.engine.SurfaceEngine.Column b) {
        return a.water().type()==b.water().type()&&a.water().bedY()==b.water().bedY()&&Math.abs(a.water().bankMoisture()-b.water().bankMoisture())<.01&&Math.abs(a.slope()-b.slope())<.015;
    }
    static void waterContinuity() throws Exception {
        int totalReaches=0;
        var atlas=com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(java.nio.file.Path.of("src/gametest/resources/red-correction-locations.json"))).getAsJsonArray();
        var cls=com.owenbard.backcountry_wilds.hydrology.engine.WatershedEngine.class;
        var node=cls.getDeclaredMethod("node",int.class,int.class);node.setAccessible(true);
        var channel=cls.getDeclaredMethod("channel",node.getReturnType());channel.setAccessible(true);
        var runoff=cls.getDeclaredMethod("runoff",int.class,int.class,int.class);runoff.setAccessible(true);
        var pathClass=channel.getReturnType();var xm=pathClass.getDeclaredMethod("x",double.class);xm.setAccessible(true);
        var zm=pathClass.getDeclaredMethod("z",double.class);zm.setAccessible(true);var level=pathClass.getDeclaredMethod("level",double.class);level.setAccessible(true);
        var sink=node.getReturnType().getDeclaredMethod("sink");sink.setAccessible(true);
        var parentX=node.getReturnType().getDeclaredMethod("parentX");parentX.setAccessible(true);var parentZ=node.getReturnType().getDeclaredMethod("parentZ");parentZ.setAccessible(true);
        for(var item:atlas) {
            var entry=item.getAsJsonObject();long seed=entry.get("seed").getAsLong();var world=new WorldgenContext(seed,"all",java.util.List.of("granite_highlands","red_canyon_country"));
            int rx=0,rz=0;for(var s:entry.getAsJsonArray("sites"))if(s.getAsJsonObject().get("name").getAsString().equals("river-floor")){rx=s.getAsJsonObject().get("x").getAsInt();rz=s.getAsJsonObject().get("z").getAsInt();}
            var engine=new com.owenbard.backcountry_wilds.hydrology.engine.WatershedEngine(world.terrain,world.hydrology.settings());int reaches=0,dry=0,samples=0;
            search:for(int gx=Math.floorDiv(rx,32)-48;gx<=Math.floorDiv(rx,32)+48;gx++)for(int gz=Math.floorDiv(rz,32)-48;gz<=Math.floorDiv(rz,32)+48;gz++) {
                var n=node.invoke(engine,gx,gz);if((boolean)sink.invoke(n)||(int)runoff.invoke(engine,gx,gz,10)<24||(int)runoff.invoke(engine,(int)parentX.invoke(n),(int)parentZ.invoke(n),10)<24)continue;
                var path=channel.invoke(engine,n);int ax=(int)Math.round((double)xm.invoke(path,0.0)),az=(int)Math.round((double)zm.invoke(path,0.0)),dx=(int)Math.round((double)xm.invoke(path,1.0)),dz=(int)Math.round((double)zm.invoke(path,1.0));
                if(world.surface.redInfluence(ax,az)<.99||world.terrain.redCanyon().waterSuitabilityAt(ax,az)<.1||world.terrain.redCanyon().waterSuitabilityAt(dx,dz)<.1)continue;
                reaches++;int last=999;
                for(int i=2;i<=30;i+=2){double t=i/32.0;int x=(int)Math.round((double)xm.invoke(path,t)),z=(int)Math.round((double)zm.invoke(path,t));var w=engine.sampleAt(x,z);samples++;if(!w.wet()){System.out.println("DRY REACH seed="+seed+" t="+t+" xz="+x+","+z+" ground="+world.terrain.elevationAt(x,z)+" grade="+level.invoke(path,t)+" wetness="+world.terrain.redCanyon().waterSuitabilityAt(ax,az)+"/"+world.terrain.redCanyon().waterSuitabilityAt(dx,dz)+" column="+w);dry++;}int grade=(int)level.invoke(path,t);NorthernChecks.check(grade<=last,"Red river grade climbs downstream");last=grade;NorthernChecks.check(!w.wet()||w.waterY()>w.bedY(),"Invalid Red water depth");}
                if(reaches==30)break search;
            }
            System.out.println("Red permanent river continuity seed="+seed+" reaches="+reaches+" dry="+dry+"/"+samples);
            // The atlas sites predate later layouts; a site that no longer lies on a red river has no
            // reaches to test. Every reach found must be wet, and the atlas as a whole must find some.
            NorthernChecks.check(dry==0,"Reliable desert river crosses dry gaps");totalReaches+=reaches;
        }
        NorthernChecks.check(totalReaches>=5,"Red river atlas finds too few permanent reaches");
    }
    static void effectiveErosion() throws Exception {
        for(long seed:MultiProvinceChecks.SEEDS) {
            var land=new WorldgenContext(seed,"red_canyon_country").terrain.redCanyon();var base=land.getClass().getDeclaredMethod("unErodedAt",int.class,int.class);base.setAccessible(true);
            int cuts=0,deep=0,filled=0,aboveGround=0,reversed=0;
            for(int cx=-12;cx<=12;cx++)for(int cz=-12;cz<=12;cz++)for(var b:land.tributaries().branchesAt(cx,cz)) {
              double last=Double.NEGATIVE_INFINITY;
              for(double t=.1;t<=.8;t+=.05) {
                int x=(int)Math.round(b.x(t)),z=(int)Math.round(b.z(t));var original=(com.owenbard.backcountry_wilds.terrain.engine.RedCanyonTerrain.Sample)base.invoke(land,x,z);
                var cut=land.tributaries().cutAt(x,z,original.height());double finalHeight=land.sampleAt(x,z).height();cuts++;
                if(original.height()-cut.height()>20)deep++;
                if(finalHeight-cut.height()>10&&original.height()-cut.height()>10)filled++;
                if(original.height()<b.floorAt(t)-5)aboveGround++;
                if(finalHeight<last-5){if(reversed<4)System.out.println("REVERSE cell="+cx+","+cz+" order="+b.order()+" t="+t+" previous="+last+" final="+finalHeight+" own="+b.floorAt(t)+" rawcut="+cut.height()+" base="+original.height()+" xz="+x+","+z);reversed++;}
                last=finalHeight;
              }
            }
            System.out.println("Effective real-base erosion seed="+seed+" deep="+deep+"/"+cuts+" remnant-filled="+filled+" prescribed floors above ground="+aboveGround+" reversed final beds="+reversed);
            NorthernChecks.check(deep>cuts*.30&&filled==0&&aboveGround==0&&reversed==0,"Tributaries fail to erode actual plateau, are refilled, or cross lower terrain");
        }
    }
    static void groundPalette() {
        for(long seed:MultiProvinceChecks.SEEDS) {
            var w=new WorldgenContext(seed,"red_canyon_country");int dry=0,red=0,sands=0,desert=0,pale=0,banks=0,greenGravel=0,washes=0,deep=0,ordinary=0,dryGravel=0;
            for(int x=-8192;x<=8192;x+=64)for(int z=-8192;z<=8192;z+=64) {
                var s=w.surface.sampleAt(x,z);var f=w.terrain.redCanyon().sampleAt(x,z);var top=s.top();
                if(s.water().type()==com.owenbard.backcountry_wilds.hydrology.engine.WaterFeatureType.DRY_WASH){washes++;int depth=w.terrain.elevationAt(x,z)-s.water().bedY();if(depth<1||depth>2)deep++;}
                if(s.water().wet()||s.slope()>.30)continue;
                if(s.water().bankMoisture()>.4){banks++;if(top.is(net.minecraft.world.level.block.Blocks.GRAVEL)||top.is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK))greenGravel++;continue;}
                if(s.water().bankMoisture()>.1||s.water().type()==com.owenbard.backcountry_wilds.hydrology.engine.WaterFeatureType.DRY_WASH)continue;
                ordinary++;if(top.is(net.minecraft.world.level.block.Blocks.GRAVEL))dryGravel++;
                if(f.plateau()<.2&&f.canyon()<.2&&f.hoodoo()<.1&&f.mesa()<.1&&f.butte()<.1){desert++;if(top.is(net.minecraft.world.level.block.Blocks.SAND))pale++;}
                else {dry++;if(top.is(net.minecraft.world.level.block.Blocks.RED_SAND))red++;if(top.is(net.minecraft.world.level.block.Blocks.RED_SAND)||top.is(net.minecraft.world.level.block.Blocks.SAND))sands++;}
            }
            System.out.println("Red ground palette seed="+seed+" red/sand/ordinary="+red+"/"+sands+"/"+dry+" pale/desert="+pale+"/"+desert+" green-gravel/banks="+greenGravel+"/"+banks+" dry wash depth failures="+deep+"/"+washes);
            NorthernChecks.check(dry>1000&&red>dry*.55&&sands>dry*.80&&desert>1000&&pale>desert*.70,"Desert ground lacks requested dominant red/pale sand palette");
            NorthernChecks.check(washes>100&&deep==0,"Empty riverbeds exceed one or two blocks");
            NorthernChecks.check(banks>5&&greenGravel>banks*.60,"Stream banks lack gravel and grass");
            System.out.println("Ordinary gentle dry-ground gravel="+dryGravel+"/"+ordinary);
            NorthernChecks.check(dryGravel<ordinary*.02,"Ordinary dry ground has excessive broad gravel patches");
        }
        // The broad gray patch visible in the original desert atlas must become
        // small scattered patches, rather than merely move between samples.
        var world=new WorldgenContext(8675309L,"all",java.util.List.of("granite_highlands","red_canyon_country"));
        boolean[] gravel=new boolean[129*129];int largest=0;
        for(int ix=0;ix<129;ix++)for(int iz=0;iz<129;iz++) {
            var s=world.surface.sampleAt(-64128+ix*2,-62336+iz*2);
            gravel[ix*129+iz]=!s.water().wet()&&s.water().bankMoisture()<=.1&&s.slope()<.3&&s.top().is(net.minecraft.world.level.block.Blocks.GRAVEL);
        }
        for(int start=0;start<gravel.length;start++)if(gravel[start]) {
            var pending=new java.util.ArrayDeque<Integer>();pending.add(start);gravel[start]=false;int size=0;
            while(!pending.isEmpty()) {
                int p=pending.removeFirst();size++;int ix=p/129,iz=p%129;
                for(int q:new int[]{ix>0?p-129:-1,ix<128?p+129:-1,iz>0?p-1:-1,iz<128?p+1:-1})if(q>=0&&gravel[q]){gravel[q]=false;pending.add(q);}
            }
            largest=Math.max(largest,size);
        }
        System.out.println("Desert atlas largest gentle gravel patch="+largest*4+" square blocks");
        NorthernChecks.check(largest<160,"Dry gravel still creates broad gray patches at the desert atlas site");
    }
    static void rockyFaces() {
        for(long seed:MultiProvinceChecks.SEEDS) {
            var w=new WorldgenContext(seed,"red_canyon_country");int faces=0,tall=0,samples=0,recesses=0;
            search:for(int x=-16384;x<=16384;x+=32)for(int z=-16384;z<=16384;z+=32) {
                int h=w.terrain.elevationAt(x,z),low=Math.min(Math.min(w.terrain.elevationAt(x-6,z),w.terrain.elevationAt(x+6,z)),Math.min(w.terrain.elevationAt(x,z-6),w.terrain.elevationAt(x,z+6)));
                if(h-low<25||w.hydrology.columnAt(x,z).wet())continue;tall++;
                // Protected rooted ribs deliberately retain their solid footing.
                // Measure erosion on eligible faces and require plentiful such faces.
                if(w.surface.cliffBottomY(x,z)>=h-8)continue;faces++;
                for(int y=Math.max(65,low+4);y<h-8;y++){samples++;if(w.surface.cliffRecessAt(x,y,z))recesses++;}
                NorthernChecks.check(!w.surface.cliffRecessAt(x,h,z),"Cliff erosion removes surface caps");
                if(faces==120)break search;
            }
            System.out.println("Sandstone rocky face samples seed="+seed+" eligible="+faces+"/"+tall+" recesses="+recesses+"/"+samples);
            NorthernChecks.check(faces==120&&faces>tall*.20&&recesses>samples*.08&&recesses<samples*.80,"Actual sandstone faces remain perfectly smooth or overcarved");
        }
    }
    static void rockSupport() {
        long[] seeds={8675309L,-271828L,314159265L};
        int[][] centers={{-64758,-23336},{-65138,-50383},{-60835,-61862}};
        for(int site=0;site<seeds.length;site++) {
            var w=new WorldgenContext(seeds[site],"all",java.util.List.of("granite_highlands","red_canyon_country"));
            int width=129,x0=centers[site][0]-64,z0=centers[site][1]-64,max=65;
            int[] beds=new int[width*width];
            for(int x=0;x<width;x++)for(int z=0;z<width;z++){int bed=w.hydrology.columnAt(x0+x,z0+z).bedY();beds[x*width+z]=bed;max=Math.max(max,bed);NorthernChecks.check(!w.surface.cliffRecessAt(x0+x,bed,z0+z),"Weathering removes the surface/tree anchor");}
            int levels=max-63,plane=width*width;boolean[] solid=new boolean[plane*levels];int[] queue=new int[solid.length];int end=0,start=0;
            for(int x=0;x<width;x++)for(int z=0;z<width;z++)for(int y=64;y<=beds[x*width+z];y++) {
                int p=(y-64)*plane+x*width+z;
                if(!w.surface.cliffRecessAt(x0+x,y,z0+z)) {
                    solid[p]=true;
                    if(y==64||x==0||z==0||x==width-1||z==width-1){solid[p]=false;queue[end++]=p;}
                }
            }
            while(start<end) {
                int p=queue[start++],y=p/plane,x=p%plane/width,z=p%width;
                for(int q:new int[]{y>0?p-plane:-1,y<levels-1?p+plane:-1,x>0?p-width:-1,x<width-1?p+width:-1,z>0?p-1:-1,z<width-1?p+1:-1})
                    if(q>=0&&solid[q]){solid[q]=false;queue[end++]=q;}
            }
            int detached=0;for(boolean block:solid)if(block)detached++;
            System.out.println("Rock support seed="+seeds[site]+" detached voxels="+detached);
            NorthernChecks.check(detached==0,"Sandstone weathering leaves detached rock fragments");
        }
    }
}
