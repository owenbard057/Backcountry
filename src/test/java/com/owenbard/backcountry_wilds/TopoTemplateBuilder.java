package com.owenbard.backcountry_wilds;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPOutputStream;
import javax.imageio.ImageIO;

/**
 * Developer-only: turns real elevation data of famous mountain ranges into the compact relief
 * templates that {@code TopographicRanges} bundles in the jar.
 *
 * <p>Source: the AWS Open Data "Terrain Tiles" (Mapzen/Tilezen terrarium PNG tiles), which merge
 * USGS 3DEP and SRTM (public domain), EU-DEM (Copernicus), ArcticDEM and other open sources. See
 * {@code backcountry_wilds_topography/DATA_ATTRIBUTION.md} for the attribution these require. Each range is cropped around its
 * main crest, turned so its long axis runs along x, resampled to ~250 m cells, normalised to a
 * 0..1 relief above its low country and written as gzip'd 16-bit samples.
 *
 * <p>Args: outResourceDir previewDir [cacheDir [canyonDir]], or
 * {@code --regional catalog.tsv outputDir previewDir cacheDir}.
 */
public final class TopoTemplateBuilder {
    private TopoTemplateBuilder() {}

    /** A crop around a real range. Centre in degrees, extents in kilometres. */
    /** RANGE: mountain range (terrain 16). DESERT: lower desert range, same pipeline uncropped. CANYON: dissected plateau, heights kept as they are. BUTTE: buttes and escarpments standing on a plain. */
    enum Mode { RANGE,DESERT,CANYON,BUTTE,REGIONAL }
    record Spec(String id,String name,double lat,double lon,double lengthKm,double widthKm,double axisDeg,Mode mode,
                int zoom,double minimumMeters) {
        Spec(String id,String name,double lat,double lon,double lengthKm,double widthKm,double axisDeg) { this(id,name,lat,lon,lengthKm,widthKm,axisDeg,Mode.RANGE); }
        Spec(String id,String name,double lat,double lon,double lengthKm,double widthKm,double axisDeg,Mode mode) {
            this(id,name,lat,lon,lengthKm,widthKm,axisDeg,mode,ZOOM,Double.NEGATIVE_INFINITY);
        }
    }

    // axisDeg NaN = principal axis of the high ground. Long axis 224 cells.
    static final List<Spec> SPECS=List.of(
        new Spec("wind_river","Wind River Range, Wyoming",43.10,-109.58,62,34,Double.NaN),
        new Spec("tetons","Teton Range, Wyoming",43.76,-110.83,44,26,Double.NaN),
        new Spec("bighorns","Bighorn Mountains (Cloud Peak), Wyoming",44.40,-107.20,46,30,Double.NaN),
        new Spec("north_cascades","North Cascades (Picket Range, Challenger, Fury), Washington",48.77,-121.30,52,38,Double.NaN),
        new Spec("glacier_peak","Glacier Peak Wilderness, Washington",48.11,-121.10,42,34,Double.NaN),
        new Spec("sierra_whitney","Sierra Nevada crest (Mount Whitney), California",36.66,-118.36,58,30,Double.NaN),
        new Spec("denali","Alaska Range (Denali), Alaska",63.05,-151.00,78,44,Double.NaN),
        new Spec("annapurna","Annapurna Himal, Nepal",28.60,83.95,70,36,Double.NaN),
        new Spec("bernese_oberland","Bernese Oberland (Jungfrau, Aletsch), Switzerland",46.52,8.00,60,34,Double.NaN),
        new Spec("pennine_alps","Pennine Alps (Matterhorn, Monte Rosa), Switzerland",45.99,7.76,58,32,Double.NaN),
        new Spec("mont_blanc","Mont Blanc massif, France and Italy",45.86,6.92,44,26,Double.NaN),
        new Spec("fitz_roy","Fitz Roy and Cerro Torre, Patagonia",-49.30,-73.05,40,30,Double.NaN),
        new Spec("torres_del_paine","Torres del Paine, Patagonia",-50.98,-73.05,36,26,Double.NaN),
        new Spec("karakoram","Baltoro Karakoram (K2), Pakistan",35.78,76.45,70,40,Double.NaN),
        new Spec("everest","Khumbu Himal (Everest), Nepal",27.97,86.88,60,38,Double.NaN),
        new Spec("canadian_rockies","Canadian Rockies (Lake Louise), Alberta",51.40,-116.25,56,34,Double.NaN),
        new Spec("glacier_np","Lewis Range (Glacier National Park), Montana",48.75,-113.72,54,34,Double.NaN),
        new Spec("san_juans","San Juan Mountains (Sneffels), Colorado",37.95,-107.75,50,32,Double.NaN),
        new Spec("yosemite","Yosemite Valley and Half Dome, California",37.75,-119.52,46,30,Double.NaN),
        new Spec("kings_canyon","Kings Canyon and Monarch Divide, California",36.82,-118.68,50,32,Double.NaN),
        new Spec("sequoia","Sequoia: Great Western Divide and Kaweah Peaks, California",36.50,-118.60,46,30,Double.NaN),
        new Spec("ruth_gorge","Ruth Gorge and the Moose's Tooth, Alaska",62.96,-150.62,40,26,Double.NaN),
        new Spec("hunter_foraker","Mount Hunter and Mount Foraker, Alaska",62.95,-151.25,50,30,Double.NaN),
        new Spec("hayes_range","Hayes Range, eastern Alaska Range",63.60,-146.65,56,34,Double.NaN),
        new Spec("revelation","Revelation Mountains, Alaska",61.73,-154.15,40,28,Double.NaN),
        new Spec("kichatna","Kichatna Spires (Cathedral Spires), Alaska",62.43,-152.72,34,24,Double.NaN),
        new Spec("arrigetch","Arrigetch Peaks, Brooks Range, Alaska",67.42,-154.05,34,24,Double.NaN),
        new Spec("chugach","Chugach Mountains (Marcus Baker), Alaska",61.44,-147.75,56,34,Double.NaN),
        new Spec("wrangell_st_elias","Saint Elias Mountains (Mount Saint Elias, Mount Logan), Alaska and Yukon",60.42,-140.65,80,46,Double.NaN),
        new Spec("sawtooths","Sawtooth Range, Idaho",44.10,-114.97,44,28,Double.NaN),
        new Spec("eagle_cap","Eagle Cap Wilderness (Wallowa Mountains), Oregon",45.20,-117.30,44,28,Double.NaN),
        new Spec("san_valentin","Cerro San Valentin and the Northern Patagonian Ice Field, Chile",-46.62,-73.35,50,34,Double.NaN),
        new Spec("cordillera_darwin","Cordillera Darwin, Tierra del Fuego",-54.72,-69.45,56,34,Double.NaN),
        new Spec("san_lorenzo","Cerro San Lorenzo, Patagonia",-47.59,-72.31,40,28,Double.NaN),
        new Spec("cerro_castillo","Cerro Castillo, Chile",-46.06,-72.17,34,24,Double.NaN),
        new Spec("tronador","Monte Tronador, Argentina and Chile",-41.16,-71.88,34,26,Double.NaN));

    static final int LONG_CELLS=208,ZOOM=11;
    /** Crops keep the core massif: a whole range squeezed into a few kilometres of blocks packs its valleys too tightly. */
    static final double CROP_SCALE=.62;
    /** Nominal runtime scale, used only to judge and limit grades here: blocks per cell, relief in blocks. */
    static final double BLOCKS_PER_CELL=15,RELIEF_BLOCKS=1000;
    static final double GRADE_P97_LIMIT=3.0;

    private static final class TileClient {
        static final HttpClient HTTP=HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();
    }
    private static Path cache;
    private static final Map<String,float[]> TILES=new HashMap<>();

    public static void main(String[] args) throws Exception {
        if(args.length>0&&args[0].equals("--regional")) {
            if(args.length!=5)throw new IllegalArgumentException("Expected --regional catalog.tsv outputDir previewDir cacheDir");
            cache=Path.of(args[4]);
            Files.createDirectories(cache);
            writeRegionalSets(Path.of(args[1]),Path.of(args[2]),Path.of(args[3]));
            return;
        }
        Path out=Path.of(args[0]),preview=Path.of(args[1]);
        cache=Path.of(args.length>2?args[2]:"build/dem-cache");
        Files.createDirectories(preview);Files.createDirectories(cache);
        String only=System.getProperty("topo.set","all");
        if(V2){writeSet(SPECS,out.resolveSibling("ranges19"),preview.resolve("v2"));return;}
        if(only.equals("salt")){writeSet(SALT_SPECS,out.resolveSibling("salt"),preview.resolve("salt"));return;}
        if(!only.equals("canyons"))writeSet(SPECS,out,preview);
        if(args.length>3&&!only.equals("ranges"))writeSet(CANYON_SPECS,Path.of(args[3]),preview);
    }

    static void writeSet(List<Spec> specs,Path out,Path preview) throws Exception {
        Files.createDirectories(out);Files.createDirectories(preview);
        StringBuilder index=new StringBuilder("# id width height cellMeters reliefMeters baseMeters axisDeg name\n");
        for(var spec:specs) {
            var t=build(spec);
            write(out.resolve(spec.id()+".bct"),t);
            ImageIO.write(hillshade(t.relief,t.w,t.h),"png",preview.resolve(spec.id()+".png").toFile());
            index.append(String.format(java.util.Locale.ROOT,"%s %d %d %.1f %.0f %.0f %.1f %s%n",spec.id(),t.w,t.h,t.cell,t.reliefM,t.baseM,t.axis,spec.name()));
            System.out.printf(java.util.Locale.ROOT,"TEMPLATE %-18s %dx%d cell=%.0fm relief=%.0fm base=%.0fm axis=%.0f gain=%.2f steep=%.3f p97grade=%.2f highShare=%.3f%n",
                spec.id(),t.w,t.h,t.cell,t.reliefM,t.baseM,t.axis,t.gain,t.steep,t.p97,t.high);
            TILES.clear();
        }
        Files.writeString(out.resolve("index.txt"),index);
    }

    private static void writeRegionalSets(Path catalog,Path out,Path preview) throws Exception {
        var provinces=new java.util.LinkedHashMap<String,List<Spec>>();
        var identities=new java.util.HashSet<String>();
        int lineNumber=0;
        for(String line:Files.readAllLines(catalog)) {
            lineNumber++;
            if(line.isBlank()||line.startsWith("#")||line.startsWith("province\t"))continue;
            String[] row=line.split("\t",-1);
            if((row.length!=8&&row.length!=10)||!row[0].matches("[a-z0-9_]+")||!row[1].matches("[a-z0-9_]+")||row[7].isBlank())
                throw new IOException("Invalid regional DEM row "+lineNumber+" in "+catalog);
            int zoom=row.length==8?ZOOM:Integer.parseInt(row[8]);
            double minimum=row.length==8||row[9].equals("-")?Double.NEGATIVE_INFINITY:Double.parseDouble(row[9]);
            var crop=new Spec(row[1],row[7],Double.parseDouble(row[2]),Double.parseDouble(row[3]),
                Double.parseDouble(row[4]),Double.parseDouble(row[5]),Double.parseDouble(row[6]),Mode.REGIONAL,zoom,minimum);
            if(!Double.isFinite(crop.lat())||!Double.isFinite(crop.lon())||Math.abs(crop.lat())>=85
                ||Math.abs(crop.lon())>=180||!Double.isFinite(crop.lengthKm())||!Double.isFinite(crop.widthKm())
                ||crop.widthKm()<1||crop.lengthKm()<crop.widthKm()||crop.lengthKm()>100||!Double.isFinite(crop.axisDeg())
                ||zoom<ZOOM||zoom>13||Double.isNaN(minimum)||minimum==Double.POSITIVE_INFINITY)
                throw new IOException("Invalid regional DEM crop "+crop.id()+" in "+catalog);
            if(!identities.add(row[0]+"/"+crop.id()))throw new IOException("Duplicate regional DEM crop "+crop.id());
            provinces.computeIfAbsent(row[0],ignored->new ArrayList<>()).add(crop);
        }
        if(provinces.isEmpty())throw new IOException("No regional DEM crops in "+catalog);
        for(var entry:provinces.entrySet()) {
            Path assets=out.resolve(entry.getKey()),previews=preview.resolve(entry.getKey());
            Files.createDirectories(assets);
            Files.createDirectories(previews);
            StringBuilder index=new StringBuilder("# id width height cellMeters reliefMeters baseMeters axisDeg name\n");
            for(var crop:entry.getValue()) {
                var template=build(crop);
                write(assets.resolve(crop.id()+".bct"),template);
                ImageIO.write(hillshade(template.relief,template.w,template.h),"png",previews.resolve(crop.id()+".png").toFile());
                index.append(String.format(java.util.Locale.ROOT,"%s %d %d %.9g %.9g %.9g %.9g %s%n",
                    crop.id(),template.w,template.h,template.cell,template.reliefM,template.baseM,template.axis,crop.name()));
                System.out.printf(java.util.Locale.ROOT,"REGIONAL %-24s %-28s %dx%d cell=%.1fm range=%.1f..%.1fm%n",
                    entry.getKey(),crop.id(),template.w,template.h,template.cell,template.baseM,template.baseM+template.reliefM);
                TILES.clear();
            }
            Files.writeString(assets.resolve("index.txt"),index);
        }
    }

    static final class Template { int w,h,blur;double cell,reliefM,baseM,axis,p97,high,steep,gain;float[] relief; }

    /**
     * Terrain 19 (-Dtopo.v2=true, set ranges19/): the real ridge and valley network is kept. A
     * tighter crop, linear heights with a mild hypsometric curve, a single light blur and an
     * envelope only at the rim; the relief is turned down only if the upper slopes get far too
     * steep, and never below 70%. Version one ranked, blurred and damped the relief until the
     * branching was gone and each range read as a dome.
     */
    static final boolean V2=Boolean.getBoolean("topo.v2");
    static final double V2_CROP=.5,V2_HYPSOMETRY=1.15,V2_ENVELOPE=.55,V2_STEEP=.24,V2_MIN_GAIN=.7;
    static Template build(Spec s) throws Exception {
        double crop=s.mode()==Mode.RANGE?V2?V2_CROP:CROP_SCALE:1;
        double length=s.lengthKm()*1000*crop,width=s.widthKm()*1000*crop;
        double axis=Double.isNaN(s.axisDeg())?principalAxis(s,Math.max(length,width)/2):s.axisDeg();
        double ux=Math.cos(Math.toRadians(axis)),uy=Math.sin(Math.toRadians(axis));
        int w=LONG_CELLS,h=(int)Math.round(LONG_CELLS*width/length);
        double cell=length/w;
        float[] e=new float[w*h];
        for(int j=0;j<h;j++)for(int i=0;i<w;i++) {
            double sum=0;
            for(int a=0;a<3;a++)for(int b=0;b<3;b++) {
                double along=((i+(a+.5)/3)-w/2.0)*cell,across=((j+(b+.5)/3)-h/2.0)*cell;
                double east=along*ux-across*uy,north=along*uy+across*ux;
                sum+=elevation(s.lat()+north/111320.0,s.lon()+east/(111320.0*Math.cos(Math.toRadians(s.lat()))),s.zoom());
            }
            e[j*w+i]=(float)Math.max(sum/9,s.minimumMeters());
        }
        if(s.mode()==Mode.REGIONAL)return regional(s,e,w,h,cell,axis);
        float[] sorted=e.clone();Arrays.sort(sorted);
        if(s.mode()==Mode.CANYON||s.mode()==Mode.BUTTE)return plateau(s,e,sorted,w,h,cell,axis);
        double base=sorted[(int)(sorted.length*.04)],top=sorted[sorted.length-1];
        var t=new Template();t.w=w;t.h=h;t.cell=cell;t.reliefM=top-base;t.baseM=base;t.axis=axis;
        double reliefBlocks=s.mode()==Mode.DESERT?DESERT_RELIEF_BLOCKS:RELIEF_BLOCKS,blocksPerCell=s.mode()==Mode.DESERT?DESERT_BLOCKS_PER_CELL:BLOCKS_PER_CELL;
        float[] r=new float[w*h];
        for(int k=0;k<e.length;k++)r[k]=(float)Math.clamp((e[k]-base)/(top-base),0,1);
        if(V2&&s.mode()==Mode.RANGE)return detailed(t,r,w,h,reliefBlocks,blocksPerCell);
        for(int pass=0;pass<2;pass++)r=blur(r,w,h);
        // Hypsometric remap. A real crop is often a high plateau cut by valleys; squeezed into a
        // block world that reads as a flat-topped block. Ranking the heights keeps every ridge
        // and valley exactly where it is (the order of heights is unchanged) but spreads them
        // over the full relief; a little of the linear relief is kept so a dominant summit such
        // as Denali still stands out. The power curve then leaves more low ground than high.
        Integer[] order=new Integer[r.length];
        for(int k=0;k<order.length;k++)order[k]=k;
        final float[] rr=r;
        Arrays.sort(order,(a,b)->Float.compare(rr[a],rr[b]));
        float[] rank=new float[r.length];
        for(int k=0;k<order.length;k++)rank[order[k]]=k/(float)(order.length-1);
        float[] m=new float[w*h];
        for(int j=0;j<h;j++)for(int i=0;i<w;i++) {
            int k=j*w+i;
            double mixed=EQUALIZE*rank[k]+(1-EQUALIZE)*r[k];
            m[k]=(float)(Math.pow(mixed,HYPSOMETRY)*envelope(i,j,w,h));
        }
        normalise(m);
        for(int pass=0;pass<4;pass++)m=blur(m,w,h);
        normalise(m);
        // A real range squeezed into a few kilometres of blocks is far too steep. Split it into
        // the broad massif (a wide blur) and the ridge-and-valley relief riding on it, and turn
        // the relief down until the upper slopes fit, so every ridge and valley stays in place.
        float[] massif=m.clone();
        for(int pass=0;pass<MASSIF_PASSES;pass++)massif=blur(massif,w,h);
        float[] out=new float[m.length];
        double gain=1;
        while(true) {
            for(int k=0;k<m.length;k++)out[k]=(float)Math.max(0,massif[k]+gain*(m[k]-massif[k]));
            normalise(out);
            t.steep=steepShare(out,w,h,reliefBlocks,blocksPerCell);
            if(t.steep<=STEEP_TARGET||gain<.2)break;
            gain*=.9;
        }
        t.gain=gain;
        t.p97=gradeP97(out,w,h);
        int high=0;for(float v:out)if(v>.5)high++;
        t.relief=out;
        t.high=high/(double)out.length;
        return t;
    }

    private static Template regional(Spec spec,float[] elevations,int width,int height,double cell,double axis) throws IOException {
        float base=Float.POSITIVE_INFINITY,top=Float.NEGATIVE_INFINITY;
        for(float elevation:elevations) {
            base=Math.min(base,elevation);
            top=Math.max(top,elevation);
        }
        double relief=(double)top-base;
        if(!Double.isFinite(relief)||relief<=0)throw new IOException("Invalid elevation range for "+spec.id());
        var template=new Template();
        template.w=width;
        template.h=height;
        template.cell=cell;
        template.reliefM=relief;
        template.baseM=base;
        template.axis=axis;
        template.relief=elevations;
        for(int k=0;k<elevations.length;k++)elevations[k]=(float)(((double)elevations[k]-base)/relief);
        return template;
    }

    static Template detailed(Template t,float[] r,int w,int h,double reliefBlocks,double blocksPerCell) {
        r=blur(r,w,h);
        float[] m=new float[w*h];
        for(int j=0;j<h;j++)for(int i=0;i<w;i++)m[j*w+i]=(float)(Math.pow(r[j*w+i],V2_HYPSOMETRY)*envelope(i,j,w,h,V2_ENVELOPE));
        normalise(m);
        float[] massif=m.clone();
        for(int pass=0;pass<MASSIF_PASSES;pass++)massif=blur(massif,w,h);
        float[] out=new float[m.length];double gain=1;
        while(true) {
            for(int k=0;k<m.length;k++)out[k]=(float)Math.max(0,massif[k]+gain*(m[k]-massif[k]));
            normalise(out);
            t.steep=steepShare(out,w,h,reliefBlocks,blocksPerCell);
            if(t.steep<=V2_STEEP||gain<=V2_MIN_GAIN)break;
            gain*=.95;
        }
        t.gain=gain;t.p97=gradeP97(out,w,h);
        int high=0;for(float v:out)if(v>.5)high++;
        t.relief=out;t.high=high/(double)out.length;
        return t;
    }

    /** Red Canyon Country: canyons, butte fields and desert ranges, in their own set. Ids carry the kind. */
    /** Terrain 29 salt flats: rugged peaks standing in salt playas (Owen's Aragonite, Utah site plus his two references). */
    static final List<Spec> SALT_SPECS=List.of(
        new Spec("salt_aragonite","Grayback Hills by Aragonite, Utah",40.795,-113.145,10,6.5,Double.NaN,Mode.BUTTE,12,Double.NEGATIVE_INFINITY),
        new Spec("salt_crater_island","Crater Island, Great Salt Lake Desert, Utah",41.088,-113.770,10,6.5,Double.NaN,Mode.BUTTE,12,Double.NEGATIVE_INFINITY),
        new Spec("salt_cono_de_arita","Cono de Arita, Salar de Arizaro, Argentina",-25.018,-67.729,2.4,1.9,Double.NaN,Mode.BUTTE,12,Double.NEGATIVE_INFINITY));
    static final List<Spec> CANYON_SPECS=List.of(
        new Spec("canyon_grand_canyon","Grand Canyon (Bright Angel and the Kaibab), Arizona",36.10,-112.10,40,26,Double.NaN,Mode.CANYON),
        new Spec("canyon_zion","Zion Canyon and the Kolob Terrace, Utah",37.27,-112.95,24,16,Double.NaN,Mode.CANYON),
        new Spec("canyon_canyonlands","Canyonlands (Island in the Sky and the Confluence), Utah",38.30,-109.90,30,20,Double.NaN,Mode.CANYON),
        new Spec("canyon_glen_canyon","Glen Canyon and Horseshoe Bend, Arizona",36.88,-111.50,20,14,Double.NaN,Mode.CANYON),
        new Spec("canyon_goosenecks","Goosenecks of the San Juan, Utah",37.18,-109.93,14,10,Double.NaN,Mode.CANYON),
        new Spec("canyon_bryce","Bryce Canyon amphitheatres, Utah",37.60,-112.17,16,11,Double.NaN,Mode.CANYON),
        new Spec("canyon_de_chelly","Canyon de Chelly, Arizona",36.13,-109.45,26,16,Double.NaN,Mode.CANYON),
        new Spec("canyon_paria","Paria Canyon and Buckskin Gulch, Utah and Arizona",37.05,-111.95,22,14,Double.NaN,Mode.CANYON),
        new Spec("canyon_capitol_reef","Capitol Reef and the Waterpocket Fold, Utah",38.28,-111.25,26,16,Double.NaN,Mode.CANYON),
        new Spec("canyon_escalante","Escalante canyons, Utah",37.70,-111.35,26,16,Double.NaN,Mode.CANYON),
        new Spec("canyon_marble","Marble Canyon, Arizona",36.55,-111.80,30,18,Double.NaN,Mode.CANYON),
        new Spec("canyon_cedar_breaks","Cedar Breaks, Utah",37.63,-112.84,12,8,Double.NaN,Mode.CANYON),
        new Spec("canyon_arches","Arches and the Salt Valley, Utah",38.73,-109.57,18,12,Double.NaN,Mode.CANYON),
        new Spec("canyon_dead_horse","Dead Horse Point and the Colorado gooseneck, Utah",38.47,-109.74,14,10,Double.NaN,Mode.CANYON),
        new Spec("canyon_havasu","Havasu Canyon, Arizona",36.25,-112.70,20,13,Double.NaN,Mode.CANYON),
        new Spec("butte_monument_valley","Monument Valley, Arizona and Utah",36.98,-110.10,26,16,Double.NaN,Mode.BUTTE),
        new Spec("butte_valley_of_fire","Valley of Fire, Nevada",36.45,-114.52,14,10,Double.NaN,Mode.BUTTE),
        new Spec("butte_sedona","Sedona red rocks, Arizona",34.85,-111.80,20,13,Double.NaN,Mode.BUTTE),
        new Spec("butte_red_rock_nv","Red Rock Canyon, Nevada",36.14,-115.45,20,13,Double.NaN,Mode.BUTTE),
        new Spec("butte_valley_of_the_gods","Valley of the Gods, Utah",37.25,-109.83,14,10,Double.NaN,Mode.BUTTE),
        new Spec("butte_castle_valley","Castle Valley and the Fisher Towers, Utah",38.66,-109.38,16,11,Double.NaN,Mode.BUTTE),
        new Spec("desert_spring_mountains","Spring Mountains (Mount Charleston), Nevada",36.27,-115.68,40,26,Double.NaN,Mode.DESERT),
        new Spec("desert_henry_mountains","Henry Mountains, Utah",38.11,-110.81,36,22,Double.NaN,Mode.DESERT),
        new Spec("desert_navajo_mountain","Navajo Mountain, Utah",37.03,-110.87,20,14,Double.NaN,Mode.DESERT),
        new Spec("desert_la_sal","La Sal Mountains, Utah",38.44,-109.23,30,20,Double.NaN,Mode.DESERT),
        new Spec("desert_san_francisco_peaks","San Francisco Peaks, Arizona",35.35,-111.68,24,18,Double.NaN,Mode.DESERT),
        new Spec("desert_superstition","Superstition Mountains, Arizona",33.45,-111.40,24,16,Double.NaN,Mode.DESERT),
        new Spec("desert_chiricahua","Chiricahua Mountains, Arizona",31.90,-109.30,30,18,Double.NaN,Mode.DESERT),
        new Spec("desert_snake_range","Snake Range (Wheeler Peak), Nevada",38.98,-114.31,34,20,Double.NaN,Mode.DESERT));

    /** Desert ranges: nominal relief and cell size at runtime, for the grade limit. */
    static final double DESERT_RELIEF_BLOCKS=260,DESERT_BLOCKS_PER_CELL=10;

    /**
     * Canyons and butte fields keep their real heights (no ranking): a canyon is a flat rim cut by
     * a gorge, and ranking would tilt the rim. Canyons fill the whole crop and are blended in at
     * runtime; butte fields fade to the plain on a wide envelope.
     */
    static Template plateau(Spec s,float[] e,float[] sorted,int w,int h,double cell,double axis) {
        boolean butte=s.mode()==Mode.BUTTE;
        double base=sorted[(int)(sorted.length*(butte?.15:.01))],top=sorted[(int)(sorted.length*(butte?.997:.995))];
        var t=new Template();t.w=w;t.h=h;t.cell=cell;t.reliefM=top-base;t.baseM=base;t.axis=axis;t.gain=1;
        float[] r=new float[w*h];
        for(int j=0;j<h;j++)for(int i=0;i<w;i++) {
            int k=j*w+i;
            double v=Math.clamp((e[k]-base)/(top-base),0,1);
            r[k]=(float)(butte?v*envelope(i,j,w,h,.55):v);
        }
        r=blur(r,w,h);
        normalise(r);
        t.relief=r;
        int high=0;for(float v:r)if(v>.5)high++;
        t.high=high/(double)r.length;
        t.steep=steepShare(r,w,h,180,8);
        t.p97=gradeP97(r,w,h);
        return t;
    }

    static final int MASSIF_PASSES=180;
    /** Share of upper (relief over .5) cells steeper than 2.5 at the nominal scale. */
    static final double STEEP_TARGET=.07;

    static double steepShare(float[] r,int w,int h,double reliefBlocks,double blocksPerCell) {
        int upper=0,steep=0;
        for(int j=1;j<h-1;j++)for(int i=1;i<w-1;i++) {
            if(r[j*w+i]<.5)continue;
            upper++;
            double gx=(r[j*w+i+1]-r[j*w+i-1])/2.0,gy=(r[(j+1)*w+i]-r[(j-1)*w+i])/2.0;
            if(Math.max(Math.abs(gx),Math.abs(gy))*reliefBlocks/blocksPerCell>2.5)steep++;
        }
        return upper==0?0:steep/(double)upper;
    }

    static final double EQUALIZE=.7,HYPSOMETRY=1.2,ENVELOPE_START=.3;

    /**
     * Rounded-rectangle envelope: full height in the core, easing to zero at the rim so the range
     * sinks into its foothills instead of ending at a crop edge.
     */
    static double envelope(int i,int j,int w,int h) { return envelope(i,j,w,h,ENVELOPE_START); }

    static double envelope(int i,int j,int w,int h,double start) {
        double nu=Math.abs(i-(w-1)/2.0)/((w-1)/2.0),nv=Math.abs(j-(h-1)/2.0)/((h-1)/2.0);
        double d=Math.sqrt(Math.sqrt(nu*nu*nu*nu+nv*nv*nv*nv)),t=Math.clamp((d-start)/(1-start),0,1);
        return 1-t*t*(3-2*t);
    }

    static void normalise(float[] r) {
        float max=0;for(float v:r)max=Math.max(max,v);
        for(int k=0;k<r.length;k++)r[k]/=max;
    }

    /** Direction (degrees, counter-clockwise from east) of the long axis of the upper third of the ground. */
    static double principalAxis(Spec s,double radius) throws Exception {
        List<double[]> points=new ArrayList<>();
        for(double n=-radius;n<=radius;n+=radius/40)for(double east=-radius;east<=radius;east+=radius/40) {
            if(Math.hypot(n,east)>radius)continue;
            points.add(new double[]{east,n,elevation(s.lat()+n/111320.0,s.lon()+east/(111320.0*Math.cos(Math.toRadians(s.lat()))))});
        }
        double[] heights=points.stream().mapToDouble(p->p[2]).sorted().toArray();
        double cut=heights[(int)(heights.length*.67)];
        double n=0,mx=0,my=0,xx=0,yy=0,xy=0;
        for(var p:points)if(p[2]>=cut){n++;mx+=p[0];my+=p[1];xx+=p[0]*p[0];yy+=p[1]*p[1];xy+=p[0]*p[1];}
        mx/=n;my/=n;double a=xx/n-mx*mx,b=yy/n-my*my,c=xy/n-mx*my;
        return Math.toDegrees(.5*Math.atan2(2*c,a-b));
    }

    static double gradeP97(float[] r,int w,int h) {
        double[] g=new double[(w-2)*(h-2)];int k=0;
        for(int j=1;j<h-1;j++)for(int i=1;i<w-1;i++) {
            double gx=(r[j*w+i+1]-r[j*w+i-1])/2.0,gy=(r[(j+1)*w+i]-r[(j-1)*w+i])/2.0;
            g[k++]=Math.hypot(gx,gy)*RELIEF_BLOCKS/BLOCKS_PER_CELL;
        }
        Arrays.sort(g);return g[(int)(g.length*.97)];
    }

    static float[] blur(float[] r,int w,int h) {
        float[] o=new float[r.length];
        for(int j=0;j<h;j++)for(int i=0;i<w;i++) {
            double sum=0,wt=0;
            for(int b=-1;b<=1;b++)for(int a=-1;a<=1;a++) {
                int x=Math.clamp(i+a,0,w-1),y=Math.clamp(j+b,0,h-1);
                double k=(a==0?2:1)*(b==0?2:1);sum+=r[y*w+x]*k;wt+=k;
            }
            o[j*w+i]=(float)(sum/wt);
        }
        return o;
    }

    // ---- Terrarium tiles ---------------------------------------------------------------------

    static double elevation(double lat,double lon) throws Exception {
        return elevation(lat,lon,ZOOM);
    }

    private static double elevation(double lat,double lon,int zoom) throws Exception {
        double n=256*Math.pow(2,zoom);
        double px=(lon+180)/360*n;
        double latR=Math.toRadians(lat);
        double py=(1-Math.log(Math.tan(latR)+1/Math.cos(latR))/Math.PI)/2*n;
        px-=.5;py-=.5;
        int x0=(int)Math.floor(px),y0=(int)Math.floor(py);double fx=px-x0,fy=py-y0;
        double a=pixel(x0,y0,zoom),b=pixel(x0+1,y0,zoom),c=pixel(x0,y0+1,zoom),d=pixel(x0+1,y0+1,zoom);
        return (a*(1-fx)+b*fx)*(1-fy)+(c*(1-fx)+d*fx)*fy;
    }

    private static double pixel(int px,int py,int zoom) throws Exception {
        int tx=Math.floorDiv(px,256),ty=Math.floorDiv(py,256);
        return tile(tx,ty,zoom)[Math.floorMod(py,256)*256+Math.floorMod(px,256)];
    }

    private static float[] tile(int tx,int ty,int zoom) throws Exception {
        String key=zoom+"/"+tx+"/"+ty;
        var cached=TILES.get(key);if(cached!=null)return cached;
        Path file=cache.resolve(key+".png");
        byte[] bytes;
        if(!Files.exists(file)) {
            Files.createDirectories(file.getParent());
            var uri=URI.create("https://s3.amazonaws.com/elevation-tiles-prod/terrarium/"+key+".png");
            byte[] body=null;
            for(int attempt=0;attempt<4&&body==null;attempt++) {
                try {
                    var response=TileClient.HTTP.send(HttpRequest.newBuilder(uri).build(),HttpResponse.BodyHandlers.ofByteArray());
                    if(response.statusCode()==200)body=response.body();
                } catch(IOException ex){Thread.sleep(1000L<<attempt);}
            }
            if(body==null)throw new IOException("Could not fetch "+uri);
            bytes=body;
        } else bytes=Files.readAllBytes(file);
        BufferedImage img=ImageIO.read(new ByteArrayInputStream(bytes));
        if(img==null||img.getWidth()!=256||img.getHeight()!=256)throw new IOException("Invalid Terrarium tile "+key);
        if(!Files.exists(file)) {
            Path staging=Files.createTempFile(file.getParent(),"terrarium-",".tmp");
            try {
                Files.write(staging,bytes);
                Files.move(staging,file,java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } finally { Files.deleteIfExists(staging); }
        }
        float[] out=new float[256*256];
        for(int y=0;y<256;y++)for(int x=0;x<256;x++) {
            int rgb=img.getRGB(x,y);
            out[y*256+x]=(float)(((rgb>>16)&255)*256+((rgb>>8)&255)+(rgb&255)/256.0-32768);
        }
        TILES.put(key,out);
        return out;
    }

    // ---- Output --------------------------------------------------------------------------------

    static void write(Path file,Template t) throws IOException {
        try(var out=new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(file)))) {
            out.writeInt(0x42435452);out.writeShort(1);out.writeShort(t.w);out.writeShort(t.h);
            out.writeFloat((float)t.cell);out.writeFloat((float)t.reliefM);
            for(float v:t.relief)out.writeShort((int)Math.round(Math.clamp(v,0,1)*65535));
        }
    }

    static BufferedImage hillshade(float[] r,int w,int h) {
        int s=3;var img=new BufferedImage(w*s,h*s,BufferedImage.TYPE_INT_RGB);
        for(int j=0;j<h;j++)for(int i=0;i<w;i++) {
            int i0=Math.max(0,i-1),i1=Math.min(w-1,i+1),j0=Math.max(0,j-1),j1=Math.min(h-1,j+1);
            double gx=(r[j*w+i1]-r[j*w+i0])*RELIEF_BLOCKS/BLOCKS_PER_CELL/(i1-i0),gy=(r[j1*w+i]-r[j0*w+i])*RELIEF_BLOCKS/BLOCKS_PER_CELL/(j1-j0);
            double nx=-gx,ny=-gy,nz=1,len=Math.sqrt(nx*nx+ny*ny+1);
            double light=Math.max(0,(nx*-.5+ny*-.5+nz*.7)/len/Math.sqrt(.99));
            double v=r[j*w+i];
            int red=(int)Math.clamp((60+150*v)*(.35+.75*light),0,255),green=(int)Math.clamp((90+120*v)*(.35+.75*light),0,255),blue=(int)Math.clamp((70+170*v)*(.35+.75*light),0,255);
            for(int a=0;a<s;a++)for(int b=0;b<s;b++)img.setRGB(i*s+a,j*s+b,(red<<16)|(green<<8)|blue);
        }
        return img;
    }
}
