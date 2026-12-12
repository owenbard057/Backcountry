package com.owenbard.backcountry_wilds.terrain.fields;

import com.owenbard.backcountry_wilds.core.noise.GradientNoise;
import com.owenbard.backcountry_wilds.core.noise.Hash64;
import java.util.Objects;

/** Small immutable mathematical vocabulary. All graph allocation happens at recipe creation. */
public final class FieldOps {
    private FieldOps(){}
    private static double finite(double v){if(!Double.isFinite(v))throw new IllegalArgumentException("Non-finite field parameter");return v;}
    public static SurfaceField constant(double value){finite(value);return(x,z,c)->value;}
    public static DensityField densityConstant(double value){finite(value);return(x,y,z,c)->value;}
    public static SurfaceField add(SurfaceField a,SurfaceField b){return(x,z,c)->a.sample(x,z,c)+b.sample(x,z,c);}
    public static SurfaceField subtract(SurfaceField a,SurfaceField b){return(x,z,c)->a.sample(x,z,c)-b.sample(x,z,c);}
    public static SurfaceField multiply(SurfaceField a,SurfaceField b){return(x,z,c)->a.sample(x,z,c)*b.sample(x,z,c);}
    public static SurfaceField min(SurfaceField a,SurfaceField b){return(x,z,c)->Math.min(a.sample(x,z,c),b.sample(x,z,c));}
    public static SurfaceField max(SurfaceField a,SurfaceField b){return(x,z,c)->Math.max(a.sample(x,z,c),b.sample(x,z,c));}
    public static double smoothMinimum(double a,double b,double radius){
        if(radius<=0)return Math.min(a,b);
        double h=Math.clamp(.5+.5*(b-a)/radius,0,1);return b+(a-b)*h-radius*h*(1-h);
    }
    public static SurfaceField smoothMin(SurfaceField a,SurfaceField b,double radius){finite(radius);if(radius<0)throw new IllegalArgumentException("Negative blend radius");return(x,z,c)->smoothMinimum(a.sample(x,z,c),b.sample(x,z,c),radius);}
    public static SurfaceField smoothMax(SurfaceField a,SurfaceField b,double radius){finite(radius);if(radius<0)throw new IllegalArgumentException("Negative blend radius");return(x,z,c)->-smoothMinimum(-a.sample(x,z,c),-b.sample(x,z,c),radius);}
    public static SurfaceField clamp(SurfaceField field,double low,double high){finite(low);finite(high);if(low>high)throw new IllegalArgumentException("Reversed clamp");return(x,z,c)->Math.clamp(field.sample(x,z,c),low,high);}
    public static SurfaceField lerp(SurfaceField a,SurfaceField b,SurfaceField amount){return(x,z,c)->{double av=a.sample(x,z,c);return av+(b.sample(x,z,c)-av)*Math.clamp(amount.sample(x,z,c),0,1);};}
    public static SurfaceField remap(SurfaceField f,double inLow,double inHigh,double outLow,double outHigh){finite(inLow);finite(inHigh);finite(outLow);finite(outHigh);if(inLow==inHigh)throw new IllegalArgumentException("Empty remap interval");return(x,z,c)->outLow+(f.sample(x,z,c)-inLow)/(inHigh-inLow)*(outHigh-outLow);}
    public static SurfaceField power(SurfaceField f,double exponent){finite(exponent);if(exponent<0)throw new IllegalArgumentException("Negative power");return(x,z,c)->Math.pow(Math.max(0,f.sample(x,z,c)),exponent);}
    public static SurfaceField abs(SurfaceField field){return(x,z,c)->Math.abs(field.sample(x,z,c));}
    public static SurfaceField ridge(SurfaceField field){return(x,z,c)->Math.max(0,1-Math.abs(field.sample(x,z,c)));}
    public static SurfaceField mask(SurfaceField field,SurfaceField mask){return(x,z,c)->field.sample(x,z,c)*Math.clamp(mask.sample(x,z,c),0,1);}
    public static SurfaceField domainWarp(SurfaceField field,SurfaceField warpX,SurfaceField warpZ,double strength){finite(strength);return(x,z,c)->field.sample(x+warpX.sample(x,z,c)*strength,z+warpZ.sample(x,z,c)*strength,c);}
    public static SurfaceField noise(long seed,long salt,double wavelength){
        finite(wavelength);if(wavelength<=0)throw new IllegalArgumentException("Non-positive wavelength");
        var noise=new GradientNoise(Hash64.mix(seed^salt));return(x,z,c)->noise.sample(x/wavelength+17.31,z/wavelength-9.73);
    }
    public static DensityField lift(SurfaceField field){Objects.requireNonNull(field);return(x,y,z,c)->field.sample(x,z,c);}
    public static DensityField add(DensityField a,DensityField b){return(x,y,z,c)->a.sample(x,y,z,c)+b.sample(x,y,z,c);}
    public static DensityField subtract(DensityField a,DensityField b){return(x,y,z,c)->a.sample(x,y,z,c)-b.sample(x,y,z,c);}
    public static DensityField multiply(DensityField a,DensityField b){return(x,y,z,c)->a.sample(x,y,z,c)*b.sample(x,y,z,c);}
    public static DensityField min(DensityField a,DensityField b){return(x,y,z,c)->Math.min(a.sample(x,y,z,c),b.sample(x,y,z,c));}
    public static DensityField max(DensityField a,DensityField b){return(x,y,z,c)->Math.max(a.sample(x,y,z,c),b.sample(x,y,z,c));}
    public static DensityField smoothMin(DensityField a,DensityField b,double radius){finite(radius);if(radius<0)throw new IllegalArgumentException("Negative blend radius");return(x,y,z,c)->smoothMinimum(a.sample(x,y,z,c),b.sample(x,y,z,c),radius);}
    public static DensityField smoothMax(DensityField a,DensityField b,double radius){finite(radius);if(radius<0)throw new IllegalArgumentException("Negative blend radius");return(x,y,z,c)->-smoothMinimum(-a.sample(x,y,z,c),-b.sample(x,y,z,c),radius);}
    public static DensityField clamp(DensityField f,double low,double high){finite(low);finite(high);if(low>high)throw new IllegalArgumentException("Reversed clamp");return(x,y,z,c)->Math.clamp(f.sample(x,y,z,c),low,high);}
    public static DensityField domainWarp(DensityField f,DensityField wx,DensityField wy,DensityField wz,double strength){finite(strength);return(x,y,z,c)->f.sample(x+wx.sample(x,y,z,c)*strength,y+wy.sample(x,y,z,c)*strength,z+wz.sample(x,y,z,c)*strength,c);}
}
