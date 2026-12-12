package com.owenbard.backcountry_wilds.terrain.landforms;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
/** Developer-only: flat (lake-surface) cells in regional DEM templates, and an ASCII picture of one. Args: [id] */
public final class LakeMaskProbe{private LakeMaskProbe(){}public static void main(String[] a){
 for(var style:TerrainStyle.values())for(var t:RegionalTopoTemplates.forStyle(style)){
  var g=t.grid();var v=g.values();int w=g.width(),h=g.height(),flat=0;
  boolean[] f=new boolean[v.length];
  for(int z=1;z<h-1;z++)for(int x=1;x<w-1;x++){int c=v[z*w+x];boolean ok=true;for(int dz=-1;dz<=1&&ok;dz++)for(int dx=-1;dx<=1;dx++)if(Math.abs(v[(z+dz)*w+x+dx]-c)>Integer.getInteger("eps",3)){ok=false;break;}if(ok){f[z*w+x]=true;flat++;}}
  System.out.printf("MASK %s %s flat=%d%%%n",style,t.id,100*flat/v.length);
  if(a.length>0&&t.id.equals(a[0]))for(int z=0;z<h;z+=2){var sb=new StringBuilder();for(int x=0;x<w;x+=2)sb.append(f[z*w+x]?'~':v[z*w+x]<20000?'.':v[z*w+x]<40000?'+':'#');System.out.println(sb);}
 }}}
