package com.owenbard.backcountry_wilds.province;
/** Optional compact placement and preference for shared major-water geography. */
public record ProvincePlacement(double coreRadius,double transitionWidth,double waterChance,double inlandChance) {
    public static final ProvincePlacement BROAD=new ProvincePlacement(0,0,1,1);
    public ProvincePlacement {
        if(coreRadius<0||transitionWidth<0||waterChance<0||waterChance>1||inlandChance<0||inlandChance>1)
            throw new IllegalArgumentException("Invalid province placement");
    }
    public boolean compact(){return coreRadius>0;}
}
