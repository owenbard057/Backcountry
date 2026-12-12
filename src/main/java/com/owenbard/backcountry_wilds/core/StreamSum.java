package com.owenbard.backcountry_wilds.core;

/**
 * Bit-for-bit the same total as {@code DoubleStream.sum()} (Kahan compensated summation plus a
 * simple sum for infinities), without building a stream on hot per-column paths.
 */
public final class StreamSum {
    private double high,low,simple;
    public void add(double value) {
        double tmp=value-low;
        double sum=high;
        double velvel=sum+tmp;
        low=(velvel-sum)-tmp;
        high=velvel;
        simple+=value;
    }
    public double sum() {
        double tmp=high-low;
        if(Double.isNaN(tmp)&&Double.isInfinite(simple))return simple;
        return tmp;
    }
}
