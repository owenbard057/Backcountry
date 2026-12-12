package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.util.*;

/** Province-four acceptance: preserve saved sets before testing new morphology. */
final class DivideChecks {
    static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    static double weight(WorldgenContext w,int x,int z,String name) {
        return w.provinces.weightedInfluencesAt(x,z).stream()
            .filter(p->p.province().id().getPath().equals(name)).mapToDouble(p->p.weight()).sum();
    }
    static void placement() throws Exception {
        check(ProvinceRegistry.all().size()==4,"Northern Divide must be fourth province");
        check(ProvinceRegistry.all().stream().anyMatch(p->p.id().getPath().equals("northern_divide")&&!p.placement().compact()),"Divide lacks broad placement");
        FrozenNorthernChecks.run(false);MultiProvinceChecks.preservation();MultiProvinceChecks.redPreservation(false);
        map();
    }
    static void map() {
        var oldSet=List.of("granite_highlands","red_canyon_country","great_northern_forest");
        for(long seed:MultiProvinceChecks.SEEDS) {
            var w=new WorldgenContext(seed,"all");var old=new WorldgenContext(seed,"all",oldSet);
            int interiors=0,preserved=0,blended=0,longest=0;Set<String> neighbors=new HashSet<>();double jump=0;String example="";
            for(int z=-96000;z<=96000;z+=2048) {
                int run=0;
                for(int x=-96000;x<=96000;x+=128) {
                    var influences=w.provinces.weightedInfluencesAt(x,z);double d=weight(w,x,z,"northern_divide");
                    check(Math.abs(influences.stream().mapToDouble(p->p.weight()).sum()-1)<1e-12,"Four-way weights not normalized");
                    if(d==1){interiors++;run++;longest=Math.max(longest,run);}else run=0;
                    if(d==0) {
                        check(influences.equals(old.provinces.weightedInfluencesAt(x,z)),"Earlier selection changed outside Divide support");preserved++;
                    }
                    if(d>0&&d<1) {
                        blended++;for(var p:influences)if(!p.province().id().getPath().equals("northern_divide"))neighbors.add(p.province().id().getPath());
                        double delta=Math.abs(d-weight(w,x+1,z,"northern_divide"));
                        if(delta>jump){jump=delta;example=x+","+z+" "+w.provinces.describeAt(x,z)+" -> "+w.provinces.describeAt(x+1,z);}
                    }
                }
            }
            System.out.println("Divide placement seed="+seed+" pure="+interiors+" earlier="+preserved+" transitions="+blended+" longest="+longest*128+" neighbors="+neighbors+" one-block delta="+jump+" at "+example);
            check(interiors>5000&&preserved>10000&&blended>1000&&longest*128>16000,"Missing huge Divide interiors or earlier wilderness");
            check(neighbors.containsAll(oldSet)&&jump<.005,"Divide neighbor blending abrupt or missing");
        }
    }
    static void geography() throws Exception {
        try { com.owenbard.backcountry_wilds.terrain.engine.TerrainEngine.class.getMethod("divide"); }
        catch(NoSuchMethodException e){throw new AssertionError("Divide needs its own connected jagged shaping family",e);}
        for(long seed:MultiProvinceChecks.SEEDS) {
            var w=new WorldgenContext(seed,"northern_divide");int min=999,max=0,count=0,high=0,valleys=0,ordinary=0,steep=0,caps=0;
            double sum=0,curvature=0;int sharp=0;
            for(int x=-12000;x<=12000;x+=128)for(int z=-12000;z<=12000;z+=128) {
                var t=w.terrain.sampleAt(x,z);double h=t.preciseElevation(),slope=w.terrain.slopeAt(x,z);
                check(h>=65&&h<=500,"Divide exceeds safe mountain bounds");min=Math.min(min,t.elevation());max=Math.max(max,t.elevation());sum+=h;count++;
                if(h>350)high++;if(h<190&&slope<.25)ordinary++;if(h>498)caps++;if(slope>.75)steep++;
                if(t.valleyFactor()>.8&&h<260&&slope<.2)valleys++;
                if(h>300) {
                    double residual=h-(w.terrain.sampleAt(x-16,z).preciseElevation()+w.terrain.sampleAt(x+16,z).preciseElevation()
                        +w.terrain.sampleAt(x,z-16).preciseElevation()+w.terrain.sampleAt(x,z+16).preciseElevation())/4;
                    curvature+=residual*residual;sharp++;
                }
            }
            double rms=Math.sqrt(curvature/Math.max(1,sharp));
            System.out.println("Divide geography seed="+seed+" elevation="+min+".."+max+" mean="+sum/count+" high="+high+" gentle valleys="+valleys+" ordinary="+ordinary+" steep="+steep+" caps="+caps+" crest relief="+rms);
            check(min<180&&max>440&&sum/count>165&&sum/count<320,"Missing deep valleys or major Divide peaks");
            check(high>count*.02&&valleys>100&&ordinary>300&&steep>200,"Missing range/valley/foothill variety");
            check(caps<count*.015&&rms>2.6,"Clamped summit carpets or insufficient angular peak relief");
        }
    }
    static void roughRockAndSnow() throws Exception {
        java.lang.reflect.Method drift;
        try {drift=com.owenbard.backcountry_wilds.surface.engine.SurfaceEngine.class.getMethod("snowDepthAt",int.class,int.class);}
        catch(NoSuchMethodException e){throw new AssertionError("Need real snow-block deposits in sheltered high rock pockets",e);}
        for(long seed:MultiProvinceChecks.SEEDS) {
            var w=new WorldgenContext(seed,"northern_divide");int high=0,drifts=0,deep=0,cliffs=0;double residual=0;
            for(int x=-6000;x<=6000;x+=32)for(int z=-6000;z<=6000;z+=32) {
                double h=w.terrain.sampleAt(x,z).preciseElevation();if(h<330)continue;high++;
                double slope=w.terrain.slopeAt(x,z);if(slope>2)cliffs++;
                double surrounding=(w.terrain.sampleAt(x-16,z).preciseElevation()+w.terrain.sampleAt(x+16,z).preciseElevation()+
                    w.terrain.sampleAt(x,z-16).preciseElevation()+w.terrain.sampleAt(x,z+16).preciseElevation())/4;
                residual+=(h-surrounding)*(h-surrounding);
                int depth=(int)drift.invoke(w.surface,x,z);check(depth>=0&&depth<=3,"Excessive snow pile");
                if(depth>0){drifts++;if(depth>1)deep++;check(slope<1.6,"Snow block deposited on sheer rock face");}
            }
            double rms=Math.sqrt(residual/high);
            System.out.println("Divide rough rock/snow seed="+seed+" high="+high+" sheer faces="+cliffs+" relief="+rms+" drift columns="+drifts+" deep="+deep);
            check(cliffs>50&&rms>5,"Rock still consists of smooth continuous slopes");
            check(drifts>30&&deep>10&&drifts<high*.65,"Missing sheltered snow blocks or uniform elevation snow ring");
        }
    }
    static void basins() throws Exception {
        try { com.owenbard.backcountry_wilds.terrain.engine.TerrainEngine.class.getMethod("divideLakeLevelAt",int.class,int.class); }
        catch(NoSuchMethodException e){throw new AssertionError("Divide needs contained glacial lakes and descending connections",e);}
        for(long seed:MultiProvinceChecks.SEEDS) {
            var w=new WorldgenContext(seed,"northern_divide");int lakes=0,high=0,streams=0;
            for(int tx=-12000;tx<=12000;tx+=480)for(int tz=-12000;tz<=12000;tz+=480)
                for(int x=tx;x<tx+480;x+=48)for(int z=tz;z<tz+480;z+=48) {
                    var d=w.terrain.divide().sampleAt(x,z);
                    if(d.lakeLevel()>=0&&Math.round(d.height())<d.lakeLevel()) {
                        var water=w.hydrology.columnAt(x,z);check(water.wet()&&water.waterY()==d.lakeLevel(),"Glacial lake plane differs from filled blocks at "+x+","+z+" "+d+" "+water);
                        lakes++;if(d.lakeLevel()>250)high++;
                    }
                }
            System.out.println("Divide basins seed="+seed+" wet lake samples="+lakes+" high="+high);
            check(lakes>100&&high>5,"Missing varied high tarns and major mountain lakes");
        }
    }
    static void ecology() throws Exception {
        var grove=com.owenbard.backcountry_wilds.worldgen.LandscapeDecorator.class.getDeclaredMethod("groveWeightAt",int.class,int.class);grove.setAccessible(true);
        for(long seed:MultiProvinceChecks.SEEDS) {
            var w=new WorldgenContext(seed,"northern_divide");var decorator=new com.owenbard.backcountry_wilds.worldgen.LandscapeDecorator(w);
            double[] canopy=new double[4],conifer=new double[4];int[] count=new int[4],snow=new int[4],soil=new int[4];int summitTrees=0;
            for(int x=-6000;x<=6000;x+=96)for(int z=-6000;z<=6000;z+=96) {
                var s=w.surface.sampleAt(x,z);if(s.water().wet())continue;double h=w.terrain.sampleAt(x,z).preciseElevation();
                int band=h<200?0:h<280?1:h<365?2:3;var v=s.vegetation();count[band]++;canopy[band]+=v.canopyDensity();
                conifer[band]+=v.canopyDensity()*(v.primarySpecies()==com.owenbard.backcountry_wilds.vegetation.TreeSpecies.SPRUCE?v.primarySpeciesShare():1-v.primarySpeciesShare());
                if(s.snow())snow[band]++;if(s.soilDepth()>0)soil[band]++;
                if(h>=420&&v.canopyDensity()>0)summitTrees++;
                check((double)grove.invoke(decorator,x,z)==0,"Giant Granite grove eligible in pure Divide");
            }
            for(int i=0;i<4;i++){conifer[i]/=Math.max(1e-9,canopy[i]);canopy[i]/=count[i];}
            System.out.println("Divide ecology seed="+seed+" count="+Arrays.toString(count)+" canopy="+Arrays.toString(canopy)+" conifer="+Arrays.toString(conifer)+" snow="+Arrays.toString(snow)+" soil="+Arrays.toString(soil));
            check(canopy[0]>.32&&canopy[0]>canopy[1]&&canopy[1]>canopy[2]&&canopy[2]>canopy[3]&&canopy[3]<.03,"Missing gradual cold-mountain forest transition");
            check(conifer[0]>.65&&conifer[2]>.9&&summitTrees==0,"Divide needs conifer forests and bare summits");
            check(snow[3]>count[3]*.12&&snow[3]<count[3]*.75&&snow[0]<count[0]*.01,"Missing irregular high snowfields or uniform summit snow carpet");
            check(soil[3]>5&&soil[3]<count[3]*.30,"Alpine soil pockets missing or overgreened");
        }
    }
    static void connections() {
        for(long seed:MultiProvinceChecks.SEEDS) {
            var w=new WorldgenContext(seed,"northern_divide");int chains=0,dry=0,samples=0;double maxEdge=0;
            for(int cx=-3;cx<=3;cx++)for(int cz=-3;cz<=3;cz++) {
                var chain=w.terrain.divide().chainAt(cx,cz);if(chain.basins().isEmpty())continue;chains++;int previous=999;
                for(int i=1;i<chain.route().size();i++) {
                    var a=chain.route().get(i-1);var b=chain.route().get(i);check(b.level()<=a.level(),"Chain grade climbs");
                    for(int j=0;j<16;j++) {
                        double t=j/16.0;int x=(int)Math.round(a.x()+(b.x()-a.x())*t),z=(int)Math.round(a.z()+(b.z()-a.z())*t);
                        var water=w.hydrology.columnAt(x,z);samples++;if(!water.wet())dry++;
                        if(water.wet()){check(water.waterY()<=previous+1,"Chain water climbs after basin junction seed="+seed+" cell="+cx+","+cz+" point="+x+","+z+" previous="+previous+" current="+water+" route="+chain);previous=water.waterY();}
                    }
                }
                int edgeX=cx*4800,edgeZ=cz*4800;
                for(int offset=0;offset<=4800;offset+=16) {
                    var east=w.terrain.divide().sampleAt(edgeX,edgeZ+offset);var north=w.terrain.divide().sampleAt(edgeX+offset,edgeZ);
                    check(east.basin()==0&&east.lakeLevel()<0&&east.streamLevel()<0&&north.basin()==0&&north.lakeLevel()<0&&north.streamLevel()<0,"Basin descriptor touches a cell seam");
                    maxEdge=Math.max(maxEdge,Math.abs(w.terrain.sampleAt(edgeX-1,edgeZ+offset).preciseElevation()-w.terrain.sampleAt(edgeX,edgeZ+offset).preciseElevation()));
                    maxEdge=Math.max(maxEdge,Math.abs(w.terrain.sampleAt(edgeX+offset,edgeZ-1).preciseElevation()-w.terrain.sampleAt(edgeX+offset,edgeZ).preciseElevation()));
                }
            }
            System.out.println("Divide chain continuity seed="+seed+" chains="+chains+" dry="+dry+"/"+samples+" candidate edge step="+maxEdge);
            check(chains>3&&dry==0&&maxEdge<8,"Lake-chain dry gaps or cell-edge seams");
        }
    }
    static void outlines() {
        for(long seed:MultiProvinceChecks.SEEDS) {
            var w=new WorldgenContext(seed,"northern_divide");int tested=0;
            for(int cx=-3;cx<=3;cx++)for(int cz=-3;cz<=3;cz++) {
                var chain=w.terrain.divide().chainAt(cx,cz);if(chain.basins().isEmpty())continue;
                var b=chain.basins().getFirst();double min=9,max=0;
                for(int i=0;i<24;i++) {
                    double a=i*Math.PI/12,c=Math.cos(b.angle()),s=Math.sin(b.angle()),extent=0;
                    for(double r=.4;r<1.4;r+=.015) {
                        double u=r*b.radius()*Math.cos(a),v=r*b.radius()*b.aspect()*Math.sin(a);
                        int x=(int)Math.round(b.x()+u*c-v*s),z=(int)Math.round(b.z()+u*s+v*c);
                        if(w.terrain.divide().sampleAt(x,z).lakeLevel()==b.level())extent=r;
                    }
                    min=Math.min(min,extent);max=Math.max(max,extent);
                }
                check(max-min>.17,"Tarn is a near-perfect ellipse: seed="+seed+" basin="+b+" radial spread="+(max-min));tested++;
            }
            check(tested>3,"Insufficient tarn outlines tested");System.out.println("Irregular Divide tarns seed="+seed+" basins="+tested);
        }
    }
    static void peakProfiles() {
        for(long seed:MultiProvinceChecks.SEEDS) {
            var w=new WorldgenContext(seed,"northern_divide");int peaks=0,sharp=0;var seen=new HashSet<String>();double sum=0;
            for(int x=-6000;x<=6000;x+=256)for(int z=-6000;z<=6000;z+=256) {
                if(w.terrain.elevationAt(x,z)<350)continue;
                int px=x,pz=z;double height=0;
                for(int dx=-192;dx<=192;dx+=24)for(int dz=-192;dz<=192;dz+=24) {
                    double h=w.terrain.sampleAt(x+dx,z+dz).preciseElevation();
                    if(h>height){height=h;px=x+dx;pz=z+dz;}
                }
                for(int round=0;round<3;round++) {
                    int ox=px,oz=pz;
                    for(int dx=-48;dx<=48;dx+=8)for(int dz=-48;dz<=48;dz+=8) {
                        double h=w.terrain.sampleAt(ox+dx,oz+dz).preciseElevation();
                        if(h>height){height=h;px=ox+dx;pz=oz+dz;}
                    }
                }
                boolean maximum=true;
                for(int dx=-16;dx<=16;dx+=16)for(int dz=-16;dz<=16;dz+=16)
                    if(w.terrain.sampleAt(px+dx,pz+dz).preciseElevation()>height+1)maximum=false;
                if(!maximum||!seen.add(Math.floorDiv(px,96)+","+Math.floorDiv(pz,96)))continue;
                double[] drop=new double[16];
                for(int i=0;i<16;i++) {
                    double a=i*Math.PI/8;
                    drop[i]=height-w.terrain.sampleAt(px+(int)(128*Math.cos(a)),pz+(int)(128*Math.sin(a))).preciseElevation();
                }
                Arrays.sort(drop);double prominence=(drop[7]+drop[8])*.5;peaks++;sum+=prominence;if(prominence>60)sharp++;
            }
            System.out.println("Divide summit profiles seed="+seed+" distinct="+peaks+" sharp="+sharp+" average128m prominence="+sum/peaks);
            check(peaks>20&&sharp>peaks*.60&&sum/peaks>70,"Upper peaks need a steeper rise above sparse treeline");
        }
    }
    static void footprints() throws Exception {
        java.lang.reflect.Constructor<WorldgenContext> ctor;
        try {ctor=WorldgenContext.class.getConstructor(long.class,String.class,List.class,int.class);}
        catch(NoSuchMethodException e){throw new AssertionError("New province footprint must be serialized separately from old maps",e);}
        for(long seed:MultiProvinceChecks.SEEDS) {
            var old=new WorldgenContext(seed,"all");var fresh=ctor.newInstance(seed,"all",null,1);
            check(fresh.provinces.settings().cellSize()<old.provinces.settings().cellSize(),"Forest approaches not reduced");
            int peakCenters=0,centers=0;double largest=0;
            var siteMethod=fresh.provinces.getClass().getMethod("regionalSiteAt",int.class,int.class);
            for(int cx=-3;cx<=3;cx++)for(int cz=-3;cz<=3;cz++) {
                var site=(com.owenbard.backcountry_wilds.province.engine.ProvinceCell)siteMethod.invoke(fresh.provinces,cx,cz);
                var style=site.province().terrain().style();
                if(style==com.owenbard.backcountry_wilds.terrain.TerrainStyle.GRANITE_MOUNTAINS||style==com.owenbard.backcountry_wilds.terrain.TerrainStyle.NORTHERN_DIVIDE) {
                    var forced=new WorldgenContext(seed,site.province().id().getPath());
                    int h=forced.terrain.elevationAt((int)site.seedX(),(int)site.seedZ());centers++;if(h>350)peakCenters++;
                }
            }
            for(int z=-48000;z<=48000;z+=2048) {
                int run=0;String previous="";
                for(int x=-48000;x<=48000;x+=128) {
                    var weights=fresh.provinces.weightedInfluencesAt(x,z);check(Math.abs(weights.stream().mapToDouble(p->p.weight()).sum()-1)<1e-12,"New-layout weights not normalized");
                    String current=weights.size()==1?weights.getFirst().province().id().getPath():"";
                    run=!current.isEmpty()&&current.equals(previous)?run+1:0;previous=current;largest=Math.max(largest,run*128);
                }
            }
            System.out.println("Smaller footprint seed="+seed+" high centers="+peakCenters+"/"+centers+" longest pure transect="+largest);
            check(peakCenters>centers*.70&&largest<32000,"Landmarks not central or ordinary province approaches too long");
            var oldG=new WorldgenContext(seed,"granite_highlands");var newG=ctor.newInstance(seed,"granite_highlands",null,1);
            var oldD=new WorldgenContext(seed,"northern_divide");var newD=ctor.newInstance(seed,"northern_divide",null,1);
            for(int x=-8192;x<=8192;x+=1024)for(int z=-8192;z<=8192;z+=1024) {
                check(oldG.terrain.sampleAt(x,z).equals(newG.terrain.sampleAt(x,z)),"Granite mountain features resized");
                check(oldD.terrain.sampleAt(x,z).equals(newD.terrain.sampleAt(x,z)),"Divide mountain features resized");
            }
        }
    }
}
