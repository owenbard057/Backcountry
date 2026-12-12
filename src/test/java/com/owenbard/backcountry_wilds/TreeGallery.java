package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.worldgen.TreeGeometry;
import com.owenbard.backcountry_wilds.worldgen.PalmGeometry.*;
import java.awt.*;import java.awt.image.BufferedImage;import java.util.*;import java.util.List;
/** Developer-only: isometric voxel gallery of tree models. Args: out family:height:giant[:lighter] ... */
public final class TreeGallery{private TreeGallery(){}
 public static void main(String[] a)throws Exception{
  int n=a.length-1,s=Integer.getInteger("s",8),cell=Integer.getInteger("cell",260);var img=new BufferedImage(cell*n,Integer.getInteger("hgt",560),BufferedImage.TYPE_INT_RGB);var g=img.createGraphics();
  g.setColor(new Color(200,225,245));g.fillRect(0,0,img.getWidth(),img.getHeight());
  for(int i=0;i<n;i++){String[] p=a[i+1].split(":");long salt=p.length>4?Long.parseLong(p[4]):1234567L+i*7919L;
   var shape=p[0].equals("SLENDER")?TreeGeometry.slenderBirch(0,0,0,Integer.parseInt(p[1]),salt):p[0].startsWith("SPIRE")?TreeGeometry.spire(0,0,0,Integer.parseInt(p[1]),Boolean.parseBoolean(p[2]),salt,p[0].equals("SPIREFULL")):TreeGeometry.tree(0,0,0,Integer.parseInt(p[1]),p[0],Boolean.parseBoolean(p[2]),salt,p.length<=3||Boolean.parseBoolean(p[3]));
   List<Voxel> v=new ArrayList<>(shape.voxels());v.sort(Comparator.comparingInt(q->q.x()+q.z()+q.y()));
   int ox=cell*i+cell/2,oy=img.getHeight()-40;
   g.setColor(new Color(110,90,60));g.fillRect(cell*i+10,oy+2,cell-20,4);
   for(var q:v){boolean log=q.kind().name().contains("LOG");
    Color top=log?new Color(120,90,55):new Color(70,130,60),left=top.darker(),right=left.darker();
    int sx=ox+(q.x()-q.z())*s*2/2*1,sy=oy+(q.x()+q.z())*s/2-q.y()*s;
    int[] tx={sx,sx+s,sx,sx-s},ty={sy-s/2,sy,sy+s/2,sy};g.setColor(top);g.fillPolygon(tx,ty,4);
    g.setColor(left);g.fillPolygon(new int[]{sx-s,sx,sx,sx-s},new int[]{sy,sy+s/2,sy+s/2+s,sy+s},4);
    g.setColor(right);g.fillPolygon(new int[]{sx,sx+s,sx+s,sx},new int[]{sy+s/2,sy,sy+s,sy+s/2+s},4);}
   g.setColor(Color.BLACK);g.drawString(a[i+1],cell*i+8,16);}
  javax.imageio.ImageIO.write(img,"png",new java.io.File(a[0]));}}
