package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
import com.owenbard.backcountry_wilds.worldgen.LandSpawnFinder;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import java.awt.*;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.*;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/**
 * Developer-only: a top-down world map. Provinces are coloured and hill-shaded, a grid marks
 * every 2,000 blocks, real mountain ranges, regional places and Red Canyon places are labelled,
 * and each range is joined to its nearest neighbouring range with the summit-to-summit distance.
 * Args: seed layout environment terrain centerX centerZ span step out.png [labels on|off]
 */
public final class WorldMapLook {
    private WorldMapLook() {}

    private static final Map<TerrainStyle,Color> COLOURS=Map.of(
        TerrainStyle.NORTHERN_DIVIDE,new Color(0x8d8f99),
        TerrainStyle.SANDSTONE_PLATEAUS,new Color(0xc8643c),
        TerrainStyle.NORTHERN_FOREST,new Color(0x2f6e4f),
        TerrainStyle.TROPICAL_ARCHIPELAGO,new Color(0x2fb39a),
        TerrainStyle.MEADOW_PLAINS,new Color(0xa9c65a),
        TerrainStyle.ANCIENT_RAINFOREST,new Color(0x1f5a3a),
        TerrainStyle.HIGH_PLATEAU,new Color(0xd3b46a),
        TerrainStyle.APPALACHIAN_HIGHLANDS,new Color(0x6f8f3a),
        TerrainStyle.GRANITE_MOUNTAINS,new Color(0x9a9a9a),
        TerrainStyle.CASCADE_MOUNTAINS,new Color(0x707a80));
    private static final Map<TerrainStyle,String> NAMES=Map.of(
        TerrainStyle.NORTHERN_DIVIDE,"Mountains",TerrainStyle.SANDSTONE_PLATEAUS,"Red Canyon Country (desert)",
        TerrainStyle.NORTHERN_FOREST,"Great Northern Forest",TerrainStyle.TROPICAL_ARCHIPELAGO,"Tropical Archipelago",
        TerrainStyle.MEADOW_PLAINS,"Meadow and Plains",TerrainStyle.ANCIENT_RAINFOREST,"Ancient Rainforest",
        TerrainStyle.HIGH_PLATEAU,"High Plateau",TerrainStyle.APPALACHIAN_HIGHLANDS,"Appalachian Highlands");

    record Marker(String kind,String name,int x,int z) {}

    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ProvinceRegistry.bootstrap();
        long seed=Long.parseLong(args[0]);
        int layout=Integer.parseInt(args[1]),environment=Integer.parseInt(args[2]),terrain=Integer.parseInt(args[3]);
        int cx=Integer.parseInt(args[4]),cz=Integer.parseInt(args[5]),span=Integer.parseInt(args[6]),step=Integer.parseInt(args[7]);
        boolean labels=args.length<=9||!args[9].equals("off");
        var world=new WorldgenContext(seed,"all",null,layout,environment,terrain);
        int n=span/step,x0=cx-span/2,z0=cz-span/2;
        int[][] height=new int[n+2][n+2];
        var done=new AtomicInteger();
        IntStream.range(0,n+2).parallel().forEach(r->{
            for(int c=0;c<n+2;c++)height[r][c]=world.terrain.elevationAt(x0+(c-1)*step,z0+(r-1)*step);
            int d=done.incrementAndGet();if(d%50==0)System.out.println("rows "+d+"/"+(n+2));
        });
        int margin=140,legendW=330;
        var image=new BufferedImage(n+margin+legendW,n+margin,BufferedImage.TYPE_INT_RGB);
        var g=image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0xf4f1ea));g.fillRect(0,0,image.getWidth(),image.getHeight());
        int ox=margin/2+20,oz=margin/2;
        IntStream.range(0,n).parallel().forEach(r->{
            for(int c=0;c<n;c++) {
                int x=x0+c*step,z=z0+r*step;
                double red=0,green=0,blue=0;
                for(var w:world.provinces.weightedInfluencesAt(x,z)) {
                    var col=COLOURS.getOrDefault(w.province().terrain().style(),Color.GRAY);
                    red+=col.getRed()*w.weight();green+=col.getGreen()*w.weight();blue+=col.getBlue()*w.weight();
                }
                int h=height[r+1][c+1];
                if(world.provinces.snowyAt(x,z)){red=red*.35+255*.65;green=green*.35+255*.65;blue=blue*.35+255*.65;}
                if(h<64) {
                    double depth=Math.clamp((64-h)/40.0,0,1);
                    red=red*.25+(70-40*depth);green=green*.25+(130-50*depth);blue=blue*.25+(190-40*depth);
                }
                double dx=height[r+1][c+2]-height[r+1][c],dz=height[r+2][c+1]-height[r][c+1];
                double shade=Math.clamp(1+(-dx-dz)/(4.0*step)*2.2,.55,1.35);
                double lift=Math.clamp((h-80)/700.0,0,.35);
                int rr=(int)Math.clamp(red*shade+255*lift*.5,0,255),gg=(int)Math.clamp(green*shade+255*lift*.5,0,255),bb=(int)Math.clamp(blue*shade+255*lift*.5,0,255);
                image.setRGB(ox+c,oz+r,rr<<16|gg<<8|bb);
            }
        });
        // Grid every 2,000 blocks, labelled in blocks.
        g.setFont(new Font(Font.SANS_SERIF,Font.PLAIN,11));
        int grid=span>30_000?4000:2000;
        for(int v=Math.floorDiv(x0,grid)*grid;v<=x0+span;v+=grid) {
            int px=ox+(v-x0)/step;if(px<ox||px>ox+n)continue;
            g.setColor(new Color(255,255,255,70));g.drawLine(px,oz,px,oz+n);
            g.setColor(Color.DARK_GRAY);g.drawString(String.valueOf(v),px-14,oz-6);
        }
        for(int v=Math.floorDiv(z0,grid)*grid;v<=z0+span;v+=grid) {
            int pz=oz+(v-z0)/step;if(pz<oz||pz>oz+n)continue;
            g.setColor(new Color(255,255,255,70));g.drawLine(ox,pz,ox+n,pz);
            g.setColor(Color.DARK_GRAY);g.drawString(String.valueOf(v),ox-52,pz+4);
        }
        g.setColor(Color.DARK_GRAY);g.drawRect(ox,oz,n,n);
        // Markers.
        var ranges=new ArrayList<Marker>();var places=new ArrayList<Marker>();
        int cell=(int)world.provinces.settings().cellSize();
        world.terrain.majorRanges().ifPresent(m->{
            for(int gx=Math.floorDiv(x0,cell)-1;gx<=Math.floorDiv(x0+span,cell)+1;gx++)
                for(int gz=Math.floorDiv(z0,cell)-1;gz<=Math.floorDiv(z0+span,cell)+1;gz++)
                    m.rangeForCell(gx,gz).ifPresent(r->ranges.add(new Marker("range",pretty(r.template().orElse("range")),(int)r.summitX(),(int)r.summitZ())));
        });
        if(terrain>=17)for(int gx=Math.floorDiv(x0,2600)-1;gx<=Math.floorDiv(x0+span,2600)+1;gx++)
            for(int gz=Math.floorDiv(z0,2600)-1;gz<=Math.floorDiv(z0+span,2600)+1;gz++) {
                var p=world.terrain.redCanyon().placeInCell(gx,gz);
                if(p!=null)places.add(new Marker("red",pretty(p.id()),p.x(),p.z()));
            }
        world.terrain.regionalPlaces().ifPresent(dem->{
            int c=dem.cellSize();
            for(int gx=Math.floorDiv(x0,c)-1;gx<=Math.floorDiv(x0+span,c)+1;gx++)
                for(int gz=Math.floorDiv(z0,c)-1;gz<=Math.floorDiv(z0+span,c)+1;gz++) {
                    var p=dem.placeInCell(gx,gz);
                    if(p!=null)places.add(new Marker("place",pretty(p.id()),p.x(),p.z()));
                }
        });
        // Nearest-neighbour lines between ranges, with distances.
        var distances=new ArrayList<Double>();var gaps=new ArrayList<Double>();g.setClip(ox,oz,n+1,n+1);
        g.setStroke(new BasicStroke(1.6f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND,1,new float[]{6,4},0));
        var drawn=new HashSet<String>();
        for(var a:ranges) {
            Marker best=null;double bestD=Double.MAX_VALUE;
            for(var b:ranges)if(b!=a){double d=Math.hypot(a.x-b.x,a.z-b.z);if(d<bestD){bestD=d;best=b;}}
            if(best==null)continue;
            distances.add(bestD);
            double gap=0;int steps=(int)(bestD/50);
            for(int i=0;i<steps;i++){double t=(i+.5)/steps;int sx2=(int)(a.x+(best.x-a.x)*t),sz2=(int)(a.z+(best.z-a.z)*t);
                if(world.provinces.provinceAt(sx2,sz2).terrain().style()!=TerrainStyle.NORTHERN_DIVIDE)gap+=bestD/steps;}
            gaps.add(gap);
            String key=Math.min(a.hashCode(),best.hashCode())+":"+Math.max(a.hashCode(),best.hashCode());
            if(!drawn.add(key))continue;
            int ax=ox+(a.x-x0)/step,az=oz+(a.z-z0)/step,bx=ox+(best.x-x0)/step,bz=oz+(best.z-z0)/step;
            g.setColor(new Color(30,30,30,170));g.drawLine(ax,az,bx,bz);
            if(labels) {
                String t=String.format(Locale.ROOT,"%.1fk, gap %.1fk",bestD/1000,gap/1000);
                int mx=(ax+bx)/2,mz=(az+bz)/2;
                g.setFont(new Font(Font.SANS_SERIF,Font.BOLD,11));
                int tw=g.getFontMetrics().stringWidth(t);
                g.setColor(new Color(255,255,255,215));g.fillRoundRect(mx-14,mz-10,tw+6,14,6,6);
                g.setColor(Color.BLACK);g.drawString(t,mx-12,mz+1);
            }
        }
        g.setStroke(new BasicStroke(1));
        for(var m:ranges)drawMarker(g,m,ox+(m.x-x0)/step,oz+(m.z-z0)/step,labels,n,ox,oz);
        boolean placeLabels=labels&&(args.length<=9||!args[9].equals("ranges"));
        for(var m:places)drawMarker(g,m,ox+(m.x-x0)/step,oz+(m.z-z0)/step,placeLabels,n,ox,oz);
        g.setClip(null);
        int[] spawn=LandSpawnFinder.find(world);
        if(spawn!=null){
            int sx=ox+(spawn[0]-x0)/step,sz=oz+(spawn[2]-z0)/step;
            if(sx>=ox&&sx<=ox+n&&sz>=oz&&sz<=oz+n){g.setColor(Color.RED);star(g,sx,sz,9);g.setColor(Color.BLACK);g.setFont(new Font(Font.SANS_SERIF,Font.BOLD,12));g.drawString("Spawn",sx+10,sz+4);}
        }
        // Title, scale bar and legend.
        g.setColor(Color.BLACK);g.setFont(new Font(Font.SANS_SERIF,Font.BOLD,16));
        g.drawString(String.format(Locale.ROOT,"Backcountry Wilds seed %d  ·  %,d × %,d blocks around (%d, %d)",seed,span,span,cx,cz),ox,22);
        int bar=5000/step;g.setStroke(new BasicStroke(3));g.drawLine(ox,oz+n+30,ox+bar,oz+n+30);
        g.setFont(new Font(Font.SANS_SERIF,Font.PLAIN,12));g.drawString("5,000 blocks",ox,oz+n+48);
        int lx=ox+n+30,ly=oz+10;g.setFont(new Font(Font.SANS_SERIF,Font.BOLD,13));g.drawString("Provinces",lx,ly);ly+=8;
        g.setFont(new Font(Font.SANS_SERIF,Font.PLAIN,12));
        var styles=new ArrayList<>(NAMES.keySet());styles.sort(Comparator.comparing(NAMES::get));
        for(var s:styles){ly+=20;g.setColor(COLOURS.get(s));g.fillRect(lx,ly-11,16,13);g.setColor(Color.BLACK);g.drawString(NAMES.get(s),lx+24,ly);}
        ly+=20;g.setColor(new Color(0xeef2f6));g.fillRect(lx,ly-11,16,13);g.setColor(Color.GRAY);g.drawRect(lx,ly-11,16,13);g.setColor(Color.BLACK);g.drawString("Snowy country (whitened)",lx+24,ly);
        ly+=30;g.setFont(new Font(Font.SANS_SERIF,Font.BOLD,13));g.drawString("Markers",lx,ly);g.setFont(new Font(Font.SANS_SERIF,Font.PLAIN,12));
        ly+=22;drawMarker(g,new Marker("range","",0,0),lx+8,ly-4,false,1<<30,-(1<<29),-(1<<29));g.setColor(Color.BLACK);g.drawString("Real mountain range (summit)",lx+24,ly);
        ly+=20;drawMarker(g,new Marker("red","",0,0),lx+8,ly-4,false,1<<30,-(1<<29),-(1<<29));g.setColor(Color.BLACK);g.drawString("Red Canyon real place",lx+24,ly);
        ly+=20;drawMarker(g,new Marker("place","",0,0),lx+8,ly-4,false,1<<30,-(1<<29),-(1<<29));g.setColor(Color.BLACK);g.drawString("Other real place",lx+24,ly);
        ly+=20;g.setColor(Color.DARK_GRAY);g.drawLine(lx,ly-4,lx+16,ly-4);g.setColor(Color.BLACK);g.drawString("Nearest range: summit distance,",lx+24,ly);
        ly+=16;g.drawString("gap = lowland crossed between them",lx+24,ly);
        if(!distances.isEmpty()) {
            Collections.sort(gaps);
            Collections.sort(distances);
            double median=distances.get(distances.size()/2);
            ly+=34;g.setFont(new Font(Font.SANS_SERIF,Font.BOLD,13));g.drawString("Range spacing",lx,ly);g.setFont(new Font(Font.SANS_SERIF,Font.PLAIN,12));
            ly+=18;g.drawString(String.format(Locale.ROOT,"%d ranges on this map",ranges.size()),lx,ly);
            ly+=18;g.drawString(String.format(Locale.ROOT,"nearest summit median %.1fk blocks",median/1000),lx,ly);
            ly+=18;g.drawString(String.format(Locale.ROOT,"range %.1fk to %.1fk",distances.getFirst()/1000,distances.getLast()/1000),lx,ly);
            ly+=18;g.drawString(String.format(Locale.ROOT,"lowland gap median %.1fk blocks",gaps.get(gaps.size()/2)/1000),lx,ly);
System.out.printf(Locale.ROOT,"GAPS median %.0f max %.0f%n",gaps.get(gaps.size()/2),gaps.getLast());
System.out.printf(Locale.ROOT,"RANGES %d median nearest %.0f min %.0f max %.0f%n",ranges.size(),median,distances.getFirst(),distances.getLast());
        }
        ImageIO.write(image,"png",Path.of(args[8]).toFile());
        var share=new EnumMap<TerrainStyle,Integer>(TerrainStyle.class);int total=0;
        for(int z=z0;z<z0+span;z+=step*4)for(int x=x0;x<x0+span;x+=step*4){share.merge(world.provinces.provinceAt(x,z).terrain().style(),1,Integer::sum);total++;}
        for(var e:share.entrySet())System.out.printf(Locale.ROOT,"SHARE %-24s %5.1f%%%n",e.getKey(),100.0*e.getValue()/total);
        System.out.println("wrote "+args[8]);
    }

    private static String pretty(String id) {
        String s=id.replaceFirst("^(canyon|butte|desert)_","").replace('_',' ');
        return Character.toUpperCase(s.charAt(0))+s.substring(1);
    }

    private static void drawMarker(Graphics2D g,Marker m,int px,int pz,boolean label,int n,int ox,int oz) {
        if(px<ox||pz<oz||px>ox+n||pz>oz+n)return;
        switch(m.kind) {
            case "range" -> {
                var p=new Path2D.Double();p.moveTo(px,pz-8);p.lineTo(px+7,pz+5);p.lineTo(px-7,pz+5);p.closePath();
                g.setColor(Color.WHITE);g.fill(p);g.setColor(Color.BLACK);g.draw(p);
            }
            case "red" -> {
                var p=new Path2D.Double();p.moveTo(px,pz-6);p.lineTo(px+6,pz);p.lineTo(px,pz+6);p.lineTo(px-6,pz);p.closePath();
                g.setColor(new Color(0xffd9a0));g.fill(p);g.setColor(new Color(0x7a2a10));g.draw(p);
            }
            default -> {g.setColor(new Color(0xfff4b0));g.fillOval(px-5,pz-5,10,10);g.setColor(new Color(0x404000));g.drawOval(px-5,pz-5,10,10);}
        }
        if(!label||m.name.isEmpty())return;
        g.setFont(new Font(Font.SANS_SERIF,m.kind.equals("range")?Font.BOLD:Font.PLAIN,m.kind.equals("range")?12:10));
        var fm=g.getFontMetrics();int w=fm.stringWidth(m.name);
        g.setColor(new Color(255,255,255,190));g.fillRoundRect(px+8,pz-10,w+6,fm.getHeight(),6,6);
        g.setColor(Color.BLACK);g.drawString(m.name,px+11,pz+fm.getAscent()-10);
    }

    private static void star(Graphics2D g,int x,int z,int r) {
        var p=new Path2D.Double();
        for(int i=0;i<10;i++){double a=-Math.PI/2+i*Math.PI/5,rr=i%2==0?r:r*.45;double px=x+Math.cos(a)*rr,pz=z+Math.sin(a)*rr;if(i==0)p.moveTo(px,pz);else p.lineTo(px,pz);}
        p.closePath();g.fill(p);
    }
}
