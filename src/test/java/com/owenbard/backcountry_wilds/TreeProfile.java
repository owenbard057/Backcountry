package com.owenbard.backcountry_wilds;
public final class TreeProfile{private TreeProfile(){}public static void main(String[] a){
 var s=com.owenbard.backcountry_wilds.worldgen.TreeGeometry.spire(0,0,0,Integer.parseInt(a[0]),Boolean.parseBoolean(a[1]),Long.parseLong(a[2]));
 int[] lo=new int[80],hi=new int[80],c=new int[80];java.util.Arrays.fill(lo,99);java.util.Arrays.fill(hi,-99);
 for(var v:s.voxels()){int y=v.y()+1;lo[y]=Math.min(lo[y],v.x());hi[y]=Math.max(hi[y],v.x());if(v.kind().name().equals("LEAF"))c[y]++;}
 for(int y=79;y>=0;y--)if(hi[y]>-99)System.out.println("PROF y="+y+" "+" ".repeat(lo[y]+10)+"#".repeat(hi[y]-lo[y]+1)+" leaves="+c[y]);}}
