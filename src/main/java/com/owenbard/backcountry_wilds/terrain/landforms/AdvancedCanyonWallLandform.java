package com.owenbard.backcountry_wilds.terrain.landforms;

import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.core.noise.*;
import com.owenbard.backcountry_wilds.terrain.engine.RedCanyonTerrain;
import com.owenbard.backcountry_wilds.terrain.profiles.AdvancedTerrainProfile;
import com.owenbard.backcountry_wilds.terrain.landforms.LandformFields.LandformType;

/** Angular wall buttresses and elongated side cuts oriented down the native canyon walls.
 * Immutable world cells cache fracture orientation, never chunk-relative geometry. */
public final class AdvancedCanyonWallLandform {
    public record Contribution(double relief,double incision) {}
    private record Joint(double x,double z,double nx,double nz,double width,double reach,double strength) {}
    private final long seed;
    private final AdvancedTerrainProfile profile;
    private final RedCanyonTerrain terrain;
    private final GradientNoise breakup;
    private final BoundedCache<Joint> joints=new BoundedCache<>(512);
    private static final int CELL=160;
    public AdvancedCanyonWallLandform(long seed,AdvancedTerrainProfile profile,RedCanyonTerrain terrain){
        this.seed=seed;this.profile=profile;this.terrain=terrain;breakup=new GradientNoise(seed^0x43414e594f4e574cL);
    }
    private static double unit(long h){return(h>>>11)*0x1.0p-53;}
    private static double smooth(double t){t=Math.clamp(t,0,1);return t*t*(3-2*t);}
    private Joint joint(int cx,int cz){return joints.get(cx,cz,k->{
        long h=Hash64.mix(seed^cx*0x9e3779b97f4a7c15L^cz*0xc2b2ae3d27d4eb4fL^0x57414c4c524942L);
        double x=(cx+.15+unit(h)*.7)*CELL,z=(cz+.15+unit(Hash64.mix(h+1))*.7)*CELL;
        var drainage=terrain.tributaries();double nx=drainage.majorFieldAt(x+24,z)-drainage.majorFieldAt(x-24,z),
            nz=drainage.majorFieldAt(x,z+24)-drainage.majorFieldAt(x,z-24);double length=Math.hypot(nx,nz);
        if(length<1e-9){nx=Math.cos(unit(h)*6.28);nz=Math.sin(unit(h)*6.28);length=1;}
        return new Joint(x,z,nx/length,nz/length,18+unit(Hash64.mix(h+2))*24,130+unit(Hash64.mix(h+3))*170,.65+unit(Hash64.mix(h+4))*.35);
    });}
    public Contribution sampleAt(int x,int z,RedCanyonTerrain.Sample nativeSample){
        if(!profile.enabled()||profile.mesoRoughness()==0)return new Contribution(0,0);
        double distance=Math.abs(terrain.tributaries().majorFieldAt(x,z));
        // Main-channel grades and their sealed banks remain authoritative.
        double mask=smooth((distance-.035)/.045)*(1-smooth((distance-.38)/.12))
            *smooth((nativeSample.canyon()-.08)/.5)*smooth((nativeSample.height()-95)/65)*(.25+.75*nativeSample.plateau());
        if(mask==0)return new Contribution(0,0);
        double incision=0,ribs=0;int cx=Math.floorDiv(x,CELL),cz=Math.floorDiv(z,CELL);
        double broken=breakup.sample(x/47.0+7.3,z/47.0-12.8);
        for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++){
            var j=joint(cx+dx,cz+dz);double rx=x-j.x,rz=z-j.z;
            double along=Math.abs(rx*j.nx+rz*j.nz)/j.reach;
            double cross=Math.abs(-rx*j.nz+rz*j.nx+broken*9)/j.width;
            // Piecewise cross sections create angular heads and rock ribs, rather than round bumps.
            double head=Math.max(0,1-along),cut=Math.max(0,1-cross);
            incision=Math.max(incision,cut*head*j.strength);
            double rib=Math.max(0,1-Math.abs(cross-1.9)/.85)*head*j.strength;
            ribs=Math.max(ribs,rib);
        }
        double cut=incision*profile.weight(LandformType.TRIBUTARY_CANYON)*profile.fluvialInfluence()*profile.mesoRoughness()*2.4;
        double projection=ribs*profile.weight(LandformType.ESCARPMENT)*profile.mesoRoughness()*1.3;
        // Differential resistance leaves broken shelves on the exposed wall faces.
        double beds=Math.sin((nativeSample.height()+breakup.sample(x/115.0,z/115.0)*7)/8.5);
        double shelf=Math.max(0,beds)*broken*profile.weight(LandformType.TERRACE)*profile.mesoRoughness()*.45;
        return new Contribution(Math.clamp((projection-cut+shelf)*mask,-2*profile.mesoRoughness(),2*profile.mesoRoughness()),cut*mask);
    }
}
