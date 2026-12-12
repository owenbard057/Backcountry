package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.terrain.engine.DivideTerrain;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import java.util.List;

/** Compact placement must retain real, contained high tarns and descending lake chains. */
public final class CompactDivideBasinChecks {
    private static final List<String> ORIGINAL=List.of("granite_highlands","red_canyon_country","great_northern_forest","northern_divide");
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();run();integration();
    }
    static void run() throws Exception {
        for(long seed:MultiProvinceChecks.SEEDS) {
            var world=new WorldgenContext(seed,"all",ORIGINAL,2,1,1);
            var divide=new DivideTerrain(world.provinces,true);int cell=divide.basinCellSize();
            int chains=0,high=0;var closest=new double[]{Double.MAX_VALUE,0,0,0};
            int limit=(int)Math.ceil(65_536.0/cell);
            for(int cx=-limit;cx<=limit;cx++)for(int cz=-limit;cz<=limit;cz++) {
                var chain=divide.chainAt(cx,cz);if(chain.basins().isEmpty())continue;chains++;
                int previous=999;
                for(var basin:chain.basins()) {
                    DivideChecks.check(basin.level()<previous,"Compact lake stages do not descend");previous=basin.level();
                    int x=(int)Math.round(basin.x()),z=(int)Math.round(basin.z());var sample=divide.sampleAt(x,z);
                    DivideChecks.check(sample.lakeLevel()==basin.level()&&sample.height()<basin.level(),"Compact basin lacks a fillable bowl");
                    if(basin.level()>=250){high++;double distance=Math.hypot(x,z);if(distance<closest[0]){closest[0]=distance;closest[1]=x;closest[2]=z;closest[3]=basin.level();}}
                    // Include the warped bank/collar rather than only the center.
                    int extent=(int)Math.ceil(basin.radius()*1.9);
                    for(int ox=-extent;ox<=extent;ox+=32)for(int oz=-extent;oz<=extent;oz+=32) {
                        int bx=x+ox,bz=z+oz;var s=divide.sampleAt(bx,bz);
                        if(s.basin()>0||s.lakeLevel()>=0) {
                            DivideChecks.check(Math.floorDiv(bx,cell)==cx&&Math.floorDiv(bz,cell)==cz,"Compact basin crosses descriptor-cell seam");
                            DivideChecks.check(DivideChecks.weight(world,bx,bz,"northern_divide")>=.999,"Compact basin reaches a province transition");
                        }
                    }
                }
                double previousGrade=Double.MAX_VALUE;
                for(int i=0;i<chain.route().size();i++) {
                    var r=chain.route().get(i);DivideChecks.check(Double.isFinite(r.x())&&Double.isFinite(r.z())&&r.level()<=previousGrade,"Broken compact channel direction/grade");previousGrade=r.level();
                    if(i==0)continue;var a=chain.route().get(i-1);
                    for(int j=0;j<=16;j++) {
                        int x=(int)Math.round(a.x()+(r.x()-a.x())*j/16.0),z=(int)Math.round(a.z()+(r.z()-a.z())*j/16.0);
                        for(int ox=-24;ox<=24;ox+=24)for(int oz=-24;oz<=24;oz+=24) {
                            DivideChecks.check(Math.floorDiv(x+ox,cell)==cx&&Math.floorDiv(z+oz,cell)==cz,"Compact route crosses descriptor-cell seam");
                            DivideChecks.check(DivideChecks.weight(world,x+ox,z+oz,"northern_divide")>=.999,"Compact channel escapes Divide interior");
                        }
                    }
                }
            }
            System.out.println("Compact Divide seed="+seed+" contained chains="+chains+" high tarns="+high+" closest="+java.util.Arrays.toString(closest));
            DivideChecks.check(chains>0&&high>0&&closest[0]<=65_536,"Compact province placement excludes all high Divide cirques seed="+seed);
        }
    }

    static void integration() {
        for(long seed:MultiProvinceChecks.SEEDS) {
            var world=new WorldgenContext(seed,"all",null,2,2,1);
            DivideChecks.check(world.terrain.divide().basinCellSize()==2400,"New environment did not enable compact basin descriptors");
            var mountain=com.owenbard.backcountry_wilds.command.ProvinceLocator.find(world,-17,257,"northern_divide","mountains").orElseThrow(()->new AssertionError("Production preset lacks a Divide mountain destination"));
            int height=world.terrain.elevationAt(mountain.x(),mountain.z());
            DivideChecks.check(height>=365&&world.vegetation.sampleAt(mountain.x(),mountain.z()).canopyDensity()<.01&&!world.hydrology.columnAt(mountain.x(),mountain.z()).wet(),"New preset mountain destination is forested, low or wet");
            DivideChecks.check(mountain.y()>=height+world.surface.snowDepthAt(mountain.x(),mountain.z())+2,"New preset mountain teleport intersects snow");
            var found=com.owenbard.backcountry_wilds.command.ProvinceLocator.find(world,-17,257,"northern_divide","cirque");
            DivideChecks.check(found.isPresent(),"Compact Divide cirque cannot be located in the real engine graph");
            var p=found.get();var water=world.hydrology.columnAt(p.x(),p.z());var land=world.terrain.divide().sampleAt(p.x(),p.z());
            DivideChecks.check(water.wet()&&water.waterY()>=250&&water.waterY()==land.lakeLevel(),"Compact cirque does not have the advertised water plane");
            DivideChecks.check(p.y()>water.waterY()+1&&DivideChecks.weight(world,p.x(),p.z(),"northern_divide")>=.999,"Compact cirque teleport is unsafe or in a transition");
            var chain=world.terrain.divide().chainAt(Math.floorDiv(p.x(),2400),Math.floorDiv(p.z(),2400));int wet=0;
            for(int i=1;i<chain.route().size();i++) {
                var a=chain.route().get(i-1);var b=chain.route().get(i);
                for(int j=0;j<16;j++) {
                    int x=(int)Math.round(a.x()+(b.x()-a.x())*j/16.0),z=(int)Math.round(a.z()+(b.z()-a.z())*j/16.0);
                    DivideChecks.check(world.hydrology.columnAt(x,z).wet(),"Compact lake chain has a dry connection");wet++;
                }
            }
            var legacy=new WorldgenContext(seed,"all",ORIGINAL,2,1,1);
            DivideChecks.check(legacy.terrain.divide().basinCellSize()==4800,"Saved alpha8 environment changed its basin lattice");
            System.out.println("Compact Divide integrated seed="+seed+" wet channel samples="+wet+" mountain="+mountain+" cirque /tp @s "+p.x()+" "+p.y()+" "+p.z());
        }
    }
}
