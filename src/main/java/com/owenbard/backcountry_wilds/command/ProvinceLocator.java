package com.owenbard.backcountry_wilds.command;

import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.util.Optional;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
import java.util.Arrays;

/** Bounded map-only search: never loads or generates Minecraft chunks. */
public final class ProvinceLocator {
    public record Location(int x,int y,int z,double influence) {}
    private static final int STEP=512,MAX_RING=128;
    private ProvinceLocator() {}
    public static Optional<Location> find(WorldgenContext world,int originX,int originZ,String name) {
        var province=world.provinces.registeredProvinces().stream().filter(p->p.id().getPath().equals(name)).findFirst();
        if(province.isEmpty())return Optional.empty();
        int sx=Math.floorDiv(originX,STEP)*STEP,sz=Math.floorDiv(originZ,STEP)*STEP;
        for(int ring=0;ring<=MAX_RING;ring++) {
            int bx=0,bz=0;double best=Double.MAX_VALUE,weight=0;
            for(int dx=-ring;dx<=ring;dx++)for(int dz=-ring;dz<=ring;dz++) {
                if(Math.max(Math.abs(dx),Math.abs(dz))!=ring)continue;
                int x=sx+dx*STEP,z=sz+dz*STEP;
                if(Math.abs((long)x)>29_999_000||Math.abs((long)z)>29_999_000)continue;
                double w=world.provinces.weightedInfluencesAt(x,z).stream().filter(p->p.province()==province.get()).mapToDouble(p->p.weight()).sum();
                double distance=Math.hypot((double)x-originX,(double)z-originZ);
                if(w>=.95&&distance<best){best=distance;bx=x;bz=z;weight=w;}
            }
            if(weight>0) {
                var water=world.hydrology.columnAt(bx,bz);
                return Optional.of(new Location(bx,Math.max(water.bedY(),water.waterY())+3,bz,weight));
            }
        }
        return Optional.empty();
    }

    /** Explicit landform destinations; the province-only overload retains its old contract. */
    public static Optional<Location> find(WorldgenContext world,int originX,int originZ,String name,String landmark) {
        if(world.provinces.registeredProvinces().stream().noneMatch(p->p.id().getPath().equals(name)))return Optional.empty();
        if(name.equals("tropical_archipelago"))return switch(landmark) {
            case "island" -> tropical(world,originX,originZ,false);
            case "volcano" -> tropical(world,originX,originZ,true);
            default -> Optional.empty();
        };
        if(name.equals("cascade_wilderness"))return cascade(world,originX,originZ,landmark);
        if(!name.equals("northern_divide"))return Optional.empty();
        return switch(landmark) {
            case "mountains" -> mountains(world,originX,originZ);
            case "cirque" -> world.terrainRevision>=10 ? alpineTarn(world,originX,originZ,TerrainStyle.NORTHERN_DIVIDE) : cirque(world,originX,originZ);
            default -> Optional.empty();
        };
    }

    private static Optional<Location> cascade(WorldgenContext world,int ox,int oz,String landmark){
        if(landmark.equals("cirque"))return alpineTarn(world,ox,oz,TerrainStyle.CASCADE_MOUNTAINS);
        if(!landmark.equals("mountains"))return Optional.empty();
        int step=256,sx=Math.floorDiv(ox,step)*step,sz=Math.floorDiv(oz,step)*step;
        for(int ring=0;ring<=256;ring++)for(int dx=-ring;dx<=ring;dx++)for(int dz=-ring;dz<=ring;dz++){
            if(Math.max(Math.abs(dx),Math.abs(dz))!=ring)continue;int x=sx+dx*step,z=sz+dz*step;
            if(!insideSearch(x,z,ox,oz))continue;
            double weight=world.provinces.influenceAt(x,z,com.owenbard.backcountry_wilds.terrain.TerrainStyle.CASCADE_MOUNTAINS);
            if(weight<.95||world.terrain.elevationAt(x,z)<365)continue;
            var water=world.hydrology.columnAt(x,z);if(water.wet())continue;
            return Optional.of(new Location(x,water.bedY()+world.surface.snowDepthAt(x,z)+3,z,weight));
        }return Optional.empty();
    }

    private static Optional<Location> alpineTarn(WorldgenContext world,int ox,int oz,TerrainStyle style) {
        var basins=world.terrain.alpineBasins();
        if(basins==null)return Optional.empty();
        int cell=com.owenbard.backcountry_wilds.terrain.landforms.AlpineBasins.CELL,cx=Math.floorDiv(ox,cell),cz=Math.floorDiv(oz,cell);
        for(int ring=0;ring<=64;ring++) {
            Location best=null;
            double distance=Double.MAX_VALUE;
            for(int dx=-ring;dx<=ring;dx++)for(int dz=-ring;dz<=ring;dz++) {
                if(Math.max(Math.abs(dx),Math.abs(dz))!=ring)continue;
                var b=basins.descriptorAt(cx+dx,cz+dz);
                if(b.isEmpty())continue;
                var lake=b.get();
                double d=Math.hypot(lake.x()-ox,lake.z()-oz),weight=world.provinces.influenceAt(lake.x(),lake.z(),style);
                if(weight<.985||d>=distance||!insideSearch(lake.x(),lake.z(),ox,oz))continue;
                var water=world.hydrology.columnAt(lake.x(),lake.z());
                if(!water.wet())continue;
                distance=d;
                best=new Location(lake.x(),water.waterY()+3,lake.z(),weight);
            }
            if(best!=null)return Optional.of(best);
        }
        return Optional.empty();
    }

    private static Optional<Location> tropical(WorldgenContext world,int originX,int originZ,boolean volcano) {
        if(!world.terrain.hasTropicalProvider())return Optional.empty();
        var provider=world.terrain.tropical();int cell=com.owenbard.backcountry_wilds.terrain.engine.TropicalIslandLandform.GROUP;
        int gx=Math.floorDiv(originX,cell),gz=Math.floorDiv(originZ,cell),rings=(int)Math.ceil(65_536.0/cell)+1;
        for(int ring=0;ring<=rings;ring++) {
            Location best=null;double distance=Double.MAX_VALUE;
            for(int dx=-ring;dx<=ring;dx++)for(int dz=-ring;dz<=ring;dz++) {
                if(Math.max(Math.abs(dx),Math.abs(dz))!=ring)continue;
                var island=provider.islandAt(gx+dx,gz+dz);if(island.volcano()!=volcano)continue;
                for(int radial=0;radial<(volcano?3:5);radial++)for(int direction=0;direction<16;direction++) {
                    double angle=direction*Math.PI/8;
                    // Ordinary islands enter at the shoreline. Volcanoes enter
                    // on the solid rim outside the central lava reservoir.
                    double u=volcano?100+radial*15:island.radius()*(.84+radial*.04);
                    double v=volcano?u:u*island.aspect();
                    int x=(int)Math.round(island.x()+u*Math.cos(angle)*Math.cos(island.angle())-v*Math.sin(angle)*Math.sin(island.angle()));
                    int z=(int)Math.round(island.z()+u*Math.cos(angle)*Math.sin(island.angle())+v*Math.sin(angle)*Math.cos(island.angle()));
                    double d=Math.hypot((double)x-originX,(double)z-originZ);
                    if(d>=distance||!insideSearch(x,z,originX,originZ))continue;
                    double weight=world.provinces.weightedInfluencesAt(x,z).stream().filter(p->p.province().id().getPath().equals("tropical_archipelago")).mapToDouble(p->p.weight()).sum();
                    if(weight<.999)continue;
                    int height=world.terrain.elevationAt(x,z);var g=provider.geographyAt(x,z);
                    if(volcano) {
                        if(height<=150||g.volcanic()<=.5||g.crater()>=.05||provider.lavaPlaneAt(x,z)>=0)continue;
                    } else if(height<65||height>90||g.volcanic()!=0||g.island()<.15)continue;
                    var water=world.hydrology.columnAt(x,z);if(water.wet())continue;
                    best=new Location(x,Math.max(height,water.bedY())+3,z,weight);distance=d;
                }
            }
            if(best!=null)return Optional.of(best);
        }
        return Optional.empty();
    }

    private static Optional<Location> mountains(WorldgenContext world,int originX,int originZ) {
        int step=256,sx=Math.floorDiv(originX,step)*step,sz=Math.floorDiv(originZ,step)*step;
        int shoulder=world.terrainRevision>=10?585:345,summit=world.terrainRevision>=10?780:365;
        for(int ring=0;ring<=256;ring++) {
            Location best=null;double distance=Double.MAX_VALUE;
            for(int dx=-ring;dx<=ring;dx++)for(int dz=-ring;dz<=ring;dz++) {
                if(Math.max(Math.abs(dx),Math.abs(dz))!=ring)continue;
                int x=sx+dx*step,z=sz+dz*step;
                if(!insideSearch(x,z,originX,originZ)||divideWeight(world,x,z)<.95||world.terrain.elevationAt(x,z)<shoulder)continue;
                int px=x,pz=z;double peak=world.terrain.sampleAt(x,z).preciseElevation();
                // A coarse sample may be on a shoulder. Walk to its nearby rock crown.
                for(int ox=-96;ox<=96;ox+=16)for(int oz=-96;oz<=96;oz+=16) {
                    double h=world.terrain.sampleAt(x+ox,z+oz).preciseElevation();
                    if(h>peak){peak=h;px=x+ox;pz=z+oz;}
                }
                double weight=divideWeight(world,px,pz),d=Math.hypot((double)px-originX,(double)pz-originZ);
                if(peak<summit||weight<.95||d>=distance||!insideSearch(px,pz,originX,originZ)||world.vegetation.sampleAt(px,pz).canopyDensity()>=.01)continue;
                double[] drops=new double[8];
                for(int i=0;i<8;i++){double a=i*Math.PI/4;drops[i]=peak-world.terrain.sampleAt(px+(int)(128*Math.cos(a)),pz+(int)(128*Math.sin(a))).preciseElevation();}
                Arrays.sort(drops);if((drops[3]+drops[4])/2<40)continue;
                var water=world.hydrology.columnAt(px,pz);if(water.wet())continue;
                best=new Location(px,water.bedY()+world.surface.snowDepthAt(px,pz)+3,pz,weight);distance=d;
            }
            if(best!=null)return Optional.of(best);
        }
        return Optional.empty();
    }

    private static Optional<Location> cirque(WorldgenContext world,int originX,int originZ) {
        int cell=world.terrain.divide().basinCellSize(),cx=Math.floorDiv(originX,cell),cz=Math.floorDiv(originZ,cell);
        int rings=(int)Math.ceil(65_536.0/cell)+1;Location best=null;double distance=Double.MAX_VALUE;
        // Visit descriptors directly: a tarn is far narrower than a province-search grid.
        for(int dx=-rings;dx<=rings;dx++)for(int dz=-rings;dz<=rings;dz++) {
            for(var basin:world.terrain.divide().chainAt(cx+dx,cz+dz).basins()) {
                if(basin.level()<250)continue;
                int x=(int)Math.round(basin.x()),z=(int)Math.round(basin.z());double d=Math.hypot((double)x-originX,(double)z-originZ),weight=divideWeight(world,x,z);
                if(d>=distance||weight<.95||!insideSearch(x,z,originX,originZ))continue;
                var water=world.hydrology.columnAt(x,z);
                if(!water.wet()||water.waterY()!=basin.level())continue;
                best=new Location(x,water.waterY()+3,z,weight);distance=d;
            }
        }
        return Optional.ofNullable(best);
    }

    private static boolean insideSearch(int x,int z,int originX,int originZ) {
        return Math.abs((long)x)<=29_999_000&&Math.abs((long)z)<=29_999_000&&Math.hypot((double)x-originX,(double)z-originZ)<=65_536;
    }
    private static double divideWeight(WorldgenContext world,int x,int z) {
        return world.provinces.weightedInfluencesAt(x,z).stream().filter(p->p.province().id().getPath().equals("northern_divide")).mapToDouble(p->p.weight()).sum();
    }
}
