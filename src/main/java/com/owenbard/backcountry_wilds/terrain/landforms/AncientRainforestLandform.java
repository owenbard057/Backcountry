package com.owenbard.backcountry_wilds.terrain.landforms;

import com.owenbard.backcountry_wilds.core.RegionalCache;
import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.core.noise.*;
import com.owenbard.backcountry_wilds.province.engine.*;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
import java.util.*;

/** Native Pacific coast: a continuous erosional shore, rooted stacks and low forest uplands.
 * Coast anchors are region-cached; sampling never searches generated chunks or hydrology. */
public final class AncientRainforestLandform implements HierarchicalLandform {
    public record Coast(double distance,double normalX,double normalZ,double cliff,double headland,double cove,double stack,double exposure,double beach,double tidePool) {}
    private record Column(Sample sample,Shape shape,Coast coast) {}
    private record Stack(double x,double z,double radiusX,double radiusZ,double height,double lean,long salt) {}
    private final long seed;
    private final ProvinceEngine provinces;
    private final boolean pure;
    private final GradientNoise warp,coast,upland,joints;
    private final BoundedCache<Column> columns=new BoundedCache<>(8192);
    private final RegionalCache<List<ProvinceCell>> anchors=new RegionalCache<>(128);
    private final RegionalCache<Optional<Stack>> stacks=new RegionalCache<>(512);
    public AncientRainforestLandform(long seed,ProvinceEngine provinces){
        this.seed=seed;this.provinces=provinces;pure=provinces.registeredProvinces().size()==1;
        warp=new GradientNoise(seed^0x414e43434f415354L);coast=new GradientNoise(seed^0x414e43484541444cL);
        upland=new GradientNoise(seed^0x414e4355504c414eL);joints=new GradientNoise(seed^0x414e434a4f494e54L);
    }
    private static double smooth(double t){t=Math.clamp(t,0,1);return t*t*(3-2*t);}
    private static double u(long h){return(h>>>11)*0x1.0p-53;}
    private double headAt(int x,int z){return smooth((coast.fbm(x/480.0+7,z/480.0-13,2,2,.4)+.20)/.48);}
    private double beachWidthAt(int x,int z){return 145+coast.sample(x/370.0-11,z/410.0+23)*100;}
    private double distanceAt(int x,int z){
        double base;
        if(pure)base=Math.sin(x/9000.0*Math.PI*2+u(Hash64.mix(seed))*6.28)*1600;
        else {
            double size=provinces.settings().cellSize();int gx=(int)Math.floor(x/size),gz=(int)Math.floor(z/size);
            var sites=anchors.get(gx,gz,k->{var list=new ArrayList<ProvinceCell>();
                for(int dx=-3;dx<=3;dx++)for(int dz=-3;dz<=3;dz++){
                    var s=provinces.regionalSiteAt(gx+dx,gz+dz);
                    if(s.province().terrain().style()==TerrainStyle.ANCIENT_RAINFOREST)list.add(s);
                }return List.copyOf(list);});
            double total=0,weighted=0,radius=size*2.3;
            // Compact, smooth anchor weights retain the coast's west-facing orientation
            // without switching abruptly at a nearest-site bisector or cache-cell boundary.
            for(var site:sites){double dx=x-site.seedX(),dz=z-site.seedZ(),t=Math.max(0,1-(dx*dx+dz*dz)/(radius*radius));double weight=t*t*t*t;total+=weight;weighted+=(x-site.seedX()+1000)*weight;}
            base=total==0?1600:weighted/total;
        }
        double d=base+warp.fbm(x/980.0,z/980.0,3,2,.42)*480+coast.sample(x/240.0+17,z/240.0-9)*65;
        // Broken points and narrow coastal gullies belong to the shore, not the forest hills.
        double broken=coast.sample(x/53.0+31,z/61.0-17)*19+joints.sample(x/19.0-7,z/23.0+11)*4;
        return d+broken*(1-smooth(Math.abs(d)/280));
    }
    private Optional<Stack> stackAt(int gx,int gz){return stacks.get(gx,gz,k->{
        long salt=Hash64.mix(seed^gx*0x9e3779b97f4a7c15L^gz*0xc2b2ae3d27d4eb4fL^0x534541535441434bL);
        double x=(gx+.15+u(Hash64.mix(salt+1))*.7)*96,z=(gz+.15+u(Hash64.mix(salt+2))*.7)*96;
        double d=distanceAt((int)x,(int)z),group=coast.sample(x/440.0-7,z/440.0+13);
        boolean beach=d>=-28&&d<beachWidthAt((int)x,(int)z)-15&&headAt((int)x,(int)z)<.30;
        if((d>-28&&!beach)||d<-360||u(salt)>.50+group*.6)return Optional.empty();
        return Optional.of(new Stack(x,z,11+u(Hash64.mix(salt+3))*23,9+u(Hash64.mix(salt+4))*19,
            14+Math.pow(u(Hash64.mix(salt+5)),1.7)*58,u(Hash64.mix(salt+6))*8-4,salt));
    });}
    private Column column(int x,int z){return columns.get(x,z,k->{
        double d=distanceAt(x,z),dx=(distanceAt(x+8,z)-distanceAt(x-8,z))/16,dz=(distanceAt(x,z+8)-distanceAt(x,z-8))/16;
        double norm=Math.max(.001,Math.hypot(dx,dz));
        double head=headAt(x,z),cove=1-head;
        double beach=smooth((cove-.50)/.32)*smooth((d+100)/65)*(1-smooth((d-beachWidthAt(x,z))/90));
        double cliff=24+head*66,cliffMask=head*smooth((d+16)/22)*(1-smooth((d-100)/180));
        double inland=smooth(d/850),h;
        double hills=upland.fbm(x/710.0,z/710.0,3,2,.42)*38;
        double ravine=Math.pow(Math.max(0,1-Math.abs(upland.sample(x/460.0+19,z/460.0-11))/.14),2);
        double micro=joints.sample(x/23.0,z/23.0)*2.4;
        if(d<0){h=56-42*smooth(-d/500)+micro*(1-smooth(-d/230));}
        else {
            double rise=head*smooth(d/24)+(1-head)*smooth(d/180);
            h=62+cliff*rise+(29+hills)*inland-ravine*19*inland+micro*(.35+.65*head);
            h+=head*(1-smooth(d/230))*(joints.fbm(x/46.0,z/46.0,2,2,.4)*10);
        }
        double pools=(1-smooth(Math.abs(joints.sample(x/23.0+13,z/29.0-19))/.19))
            *smooth((coast.sample(x/89.0-7,z/83.0+5)+.15)/.3);
        double intertidal=64.7+Math.max(0,d)/beachWidthAt(x,z)*1.1+coast.sample(x/61.0,z/67.0)*1.2-pools*3.1;
        h=h*(1-beach)+intertidal*beach;
        double stack=0;int gx=Math.floorDiv(x,96),gz=Math.floorDiv(z,96);
        if(d<380&&d>-450)for(int ax=-1;ax<=1;ax++)for(int az=-1;az<=1;az++){
            var candidate=stackAt(gx+ax,gz+az);if(candidate.isEmpty())continue;var s=candidate.get();
            double phase=u(Hash64.mix(s.salt+7))*Math.PI*2,angle=phase*.63;
            double px=x-s.x-s.lean,pz=z-s.z;
            double wx=px*Math.cos(angle)-pz*Math.sin(angle),wz=px*Math.sin(angle)+pz*Math.cos(angle);
            wx+=joints.sample(x/19.0+5,z/19.0-8)*4.5;wz+=joints.sample(x/21.0-13,z/21.0+7)*4.5;
            double theta=Math.atan2(wz/s.radiusZ,wx/s.radiusX);
            double lobes=1+.17*Math.sin(theta*3+phase)+.11*Math.sin(theta*5-phase*.7)+.07*Math.sin(theta*7+phase*1.3);
            double radius=Math.sqrt(wx*wx/(s.radiusX*s.radiusX)+wz*wz/(s.radiusZ*s.radiusZ))/lobes;
            if(radius>=1.55)continue;
            double foundation=14+42*smooth((1.55-radius)/.55);
            double core=Math.max(0,1-radius),envelope=smooth(core/.25);
            double shoulder=joints.fbm(x/11.0+phase,z/13.0-phase,2,2,.45)*Math.min(9,s.height*.16);
            // Oblique clefts split some summits and leave resistant shoulders, rather than
            // giving every stack one centered cone. The foundation remains fully rooted.
            double seam=wx-wz*(.2+u(Hash64.mix(s.salt+8))*.55)+Math.sin(wz/9+phase)*2.5;
            double cleft=Math.exp(-seam*seam/8)*(u(Hash64.mix(s.salt+9))>.35?Math.min(18,s.height*.3):4);
            double crown=64+s.height*Math.pow(core,.55)+(shoulder-cleft)*envelope+micro*1.2;
            double height=radius<1?crown:foundation;
            h=Math.max(h,height);stack=Math.max(stack,smooth((1.1-radius)/.3));
        }
        double relief=Math.clamp((h-65)/150,0,.65);
        var shape=new Shape(90,relief,head*.2,0,ravine*inland,0,hills*inland,micro);
        return new Column(new Sample(h,.65,relief,ravine*inland,hills*inland+micro),shape,
            new Coast(d,dx/norm,dz/norm,cliffMask,head,cove,stack,head*(1-smooth(Math.max(0,d)/210)),beach,pools*beach));
    });}
    public Sample sampleAt(int x,int z){return column(x,z).sample;}
    public Shape shapeAt(int x,int z){return column(x,z).shape;}
    public Coast coastAt(int x,int z){return column(x,z).coast;}
    @Override public double minimumHeight(int seaLevel){return 8;}
    @Override public int waterPlaneAt(int x,int z){var c=column(x,z);
        // Authorize the tidal datum across the low beach, including its dry banks.
        // The terrain/hydrology contract fills only columns below it; its protection
        // also prevents generic forest relief from raising the intertidal sediment.
        return c.coast.distance()<12||c.coast.beach()>.6&&c.coast.stack()<.2&&c.sample.height()<72?64:-1;
    }
}
