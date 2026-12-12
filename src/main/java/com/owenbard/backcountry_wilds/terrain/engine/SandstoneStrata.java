package com.owenbard.backcountry_wilds.terrain.engine;
import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.core.noise.GradientNoise;

/** Regional layer thickness/deformation shared by exposed materials and differential erosion. */
public final class SandstoneStrata {
    public record Column(int palette,double offset,double thickness) {}
    private final GradientNoise regional,weather;
    private final BoundedCache<Column> columns=new BoundedCache<>(4096);
    public SandstoneStrata(long seed){regional=new GradientNoise(seed^0x47454f4c);weather=new GradientNoise(seed^0x535452415441L);}
    public Column at(int x,int z) {
        return columns.get(x,z,u->{
            double r=regional.sample(x/5200.0+7.5,z/5200.0-18.3);
            int palette=r<-.32?0:r<-.12?1:r<.10?2:r<.30?3:4;
            return new Column(palette,weather.sample(x/850.0-3.2,z/850.0+9.1)*18,
                30+(regional.sample(x/3900.0-14.7,z/3900.0+4.1)+1)*16);
        });
    }
    public int layerAt(int x,int y,int z) {
        var s=at(x,z);return Math.floorMod((int)Math.floor((y+s.offset())/s.thickness()),7);
    }
    public double ledgesAt(int x,int z,double height,double exposure) {
        var s=at(x,z);double level=(height+s.offset())/s.thickness(),base=Math.floor(level),t=level-base;
        // Resistant caps flatten a short shelf; weaker layers carry eroded ramps below it.
        double resistance=.58+weather.sample(x/330.0+19.3,z/330.0-7.2)*.18;
        double a=t<resistance?t*.17:resistance*.17+(1-resistance*.17)*smooth((t-resistance)/(1-resistance));
        double terrace=(base+a)*s.thickness()-s.offset();
        return height+(terrace-height)*Math.clamp(exposure,0,.9);
    }
    private static double smooth(double t){t=Math.clamp(t,0,1);return t*t*(3-2*t);}
}
