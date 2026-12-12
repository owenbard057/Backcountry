package com.owenbard.backcountry_wilds.core;

import com.owenbard.backcountry_wilds.core.noise.Hash64;

/**
 * Chooses which of {@code n} real-place templates a lattice site uses so that nearby sites never
 * repeat one. Site (i, j) takes slot {@code (i + stride*j) mod n} through a seeded permutation.
 * The stride is chosen so no two sites within {@link #window()} lattice steps of each other
 * share a slot: every nearby place is a different real place, and a template comes back only
 * after the others in the set have been used around it.
 */
public final class TemplateRotation {
    private final int n,stride,window;
    private final double repeatDistance;
    private final int[] permutation;

    public TemplateRotation(long seed,long salt,int n) {
        if(n<=0)throw new IllegalArgumentException("Empty template set");
        this.n=n;
        // Pick the stride whose nearest repeat (the shortest lattice step that lands on the same
        // slot) is as far away as possible: repeats then sit about sqrt(n) sites apart in every
        // direction, the most any rotation of n templates can manage.
        int bestStride=1;long bestRepeat=-1;
        for(int s=1;s<Math.max(2,n);s++) {
            long repeat=nearestRepeat(s);
            if(repeat>bestRepeat){bestRepeat=repeat;bestStride=s;}
        }
        stride=bestStride;
        int k=0;
        while(k<n&&distinct(stride,k+1))k++;
        window=k;
        repeatDistance=Math.sqrt(bestRepeat);
        permutation=new int[n];
        for(int i=0;i<n;i++)permutation[i]=i;
        long h=Hash64.mix(seed^salt*0x9E3779B97F4A7C15L);
        for(int i=n-1;i>0;i--) {
            h=Hash64.mix(h+0x632BE59BD9B4E019L);
            int j=(int)Math.floorMod(h,(long)(i+1));
            int t=permutation[i];permutation[i]=permutation[j];permutation[j]=t;
        }
    }
    /** Whether every pair of sites within a k-step square window gets a different slot. */
    private boolean distinct(int s,int k) {
        for(int dz=-k;dz<=k;dz++)for(int dx=-k;dx<=k;dx++) {
            if(dx==0&&dz==0)continue;
            if(Math.floorMod(dx+(long)s*dz,n)==0)return false;
        }
        return true;
    }
    /** Squared length of the shortest non-zero lattice step that repeats a slot. */
private long nearestRepeat(int s) {
    long best=Long.MAX_VALUE;
    for(int dz=-n;dz<=n;dz++)for(int dx=-n;dx<=n;dx++) {
        if(dx==0&&dz==0)continue;
        if(Math.floorMod(dx+(long)s*dz,n)==0)best=Math.min(best,(long)dx*dx+(long)dz*dz);
    }
    return best;
}
/** Lattice distance between two sites that share a template, at its shortest. */
public double repeatDistance(){return repeatDistance;}
/** Template index for a lattice site. */
    public int index(int i,int j){return permutation[(int)Math.floorMod(i+(long)stride*j,n)];}
    /** Sites up to this many lattice steps apart (in x and z) always differ. */
    public int window(){return window;}
}
