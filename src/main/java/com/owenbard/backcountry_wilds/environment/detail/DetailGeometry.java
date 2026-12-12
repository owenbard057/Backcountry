package com.owenbard.backcountry_wilds.environment.detail;

import com.owenbard.backcountry_wilds.core.noise.Hash64;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import static com.owenbard.backcountry_wilds.environment.detail.DetailPiece.*;

/** Chunk-independent geometry; component relationships are authored in JSON, never flattened. */
public final class DetailGeometry {
    private DetailGeometry() {}
    public record Column(int y, boolean wet, boolean vegetationAllowed) {}
    public record Voxel(int x,int y,int z,Material material,int rotation) {}
    public static void emit(DetailCandidatePlanner.Candidate candidate,int minX,int minZ,int maxX,int maxZ,
                            BiFunction<Integer,Integer,Column> surface,Consumer<Voxel> output) {
        emit(candidate,minX,minZ,maxX,maxZ,surface,output,false);
    }
    public static void emit(DetailCandidatePlanner.Candidate candidate,int minX,int minZ,int maxX,int maxZ,
                            BiFunction<Integer,Integer,Column> surface,Consumer<Voxel> output,boolean smallStones) {
        emit(candidate,minX,minZ,maxX,maxZ,surface,output,smallStones,false);
    }
    public static void emit(DetailCandidatePlanner.Candidate candidate,int minX,int minZ,int maxX,int maxZ,
                            BiFunction<Integer,Integer,Column> surface,Consumer<Voxel> output,boolean smallStones,boolean irregularOutcrops) {
        if(!candidate.accepted())return;
        var p=candidate.piece(); var t=candidate.transform(); int index=0;
        for(var c:p.components()) {
            long salt=Hash64.mix(candidate.salt()+index++*0x9e3779b97f4a7c15L);
            if(DetailCandidatePlanner.unit(salt)>c.optional())continue;
            var center=t.apply(c.x(),c.z());int cx=candidate.x()+center.x(),cz=candidate.z()+center.z();
            int reach=Math.max(c.rx(),c.rz());
            if(cx+reach<minX||cx-reach>maxX||cz+reach<minZ||cz-reach>maxZ)continue;
            // Small objects retain their shape; broader debris adapts component by component.
            int base=(p.conformity()==Conformity.LIGHT?candidate.context().y():surface.apply(cx,cz).y())+c.y();
            if(smallStones&&p.category()!=Category.OUTCROP&&(c.material()==Material.ROCK||c.material()==Material.MOSS_ROCK)
                &&c.shape()!=Shape.PATCH) {
                for(var stone:SmallStone.shape(salt)) {
                    var point=t.apply(c.x()+stone.x(),c.z()+stone.z());int x=candidate.x()+point.x(),z=candidate.z()+point.z();
                    if(x<minX||x>maxX||z<minZ||z>maxZ)continue;var ground=surface.apply(x,z);if(ground.wet())continue;
                    output.accept(new Voxel(x,ground.y()+1+stone.y(),z,c.material(),t.rotation()));
                }
                continue;
            }
            if(c.shape()==Shape.LOG) {
                var endA=t.apply(c.x()-c.rx(),c.z()-c.rz());var endB=t.apply(c.x()+c.rx(),c.z()+c.rz());
                if(Math.abs(surface.apply(candidate.x()+endA.x(),candidate.z()+endA.z()).y()-base)>2
                    ||Math.abs(surface.apply(candidate.x()+endB.x(),candidate.z()+endB.z()).y()-base)>2)continue;
            }
            for(int dx=-c.rx();dx<=c.rx();dx++)for(int dz=-c.rz();dz<=c.rz();dz++) {
                double nx=dx/(c.rx()+.6),nz=dz/(c.rz()+.6);
                double phase=((salt>>>16)&255)*.025;
                double warp=1+c.roughness()*(Math.sin(dx*.8+dz*.43+phase)*.55+Math.sin(dz*1.07-dx*.36+phase)*.45);
                double edge=switch(c.shape()) {
                    case BLOCK,LEDGE -> Math.max(Math.abs(nx),Math.abs(nz))+.10*Math.abs(nx+nz);
                    case ANGULAR -> Math.pow(Math.abs(nx),1.35)+Math.pow(Math.abs(nz),1.65);
                    case LOG -> Math.max(Math.abs(nx),Math.abs(nz));
                    default -> nx*nx+nz*nz;
                };
                if(smallStones&&c.shape()==Shape.BLOCK)edge=Math.pow(Math.abs(nx),1.35)+Math.pow(Math.abs(nz),1.65);
                if(irregularOutcrops&&(c.material()==Material.ROCK||c.material()==Material.MOSS_ROCK))
                    edge=Math.pow(Math.abs(nx),1.55)+Math.pow(Math.abs(nz),1.75);
                if(edge>warp)continue;
                var point=t.apply(c.x()+dx,c.z()+dz);int x=candidate.x()+point.x(),z=candidate.z()+point.z();
                if(x<minX||x>maxX||z<minZ||z>maxZ)continue;
                var ground=surface.apply(x,z);if(ground.wet())continue;
                if((c.material()==Material.FERN||c.material()==Material.SHRUB||c.material()==Material.MOSS||c.material()==Material.LITTER||p.liveCover())&&!ground.vegetationAllowed())continue;
                long local=Hash64.mix(salt^x*0x9e3779b97f4a7c15L^z*0xc2b2ae3d27d4eb4fL);
                // Sparse perimeter omission is limited to loose groundcover; rocks keep solid edges.
                boolean plants=c.material()==Material.FERN||c.material()==Material.SHRUB||c.material()==Material.LITTER;
                if(plants&&DetailCandidatePlanner.unit(local)>.58*(1-Math.max(0,edge-.35)*.55))continue;
                if(c.shape()==Shape.PATCH) {
                    int y=ground.y()+(plants?1:0);
                    output.accept(new Voxel(x,y,z,c.material(),t.rotation()));continue;
                }
                if(c.shape()==Shape.LOG) {
                    if(base<ground.y()||base>ground.y()+1)continue;
                    for(int dy=1;dy<=c.height();dy++)output.accept(new Voxel(x,base+dy,z,c.material(),(c.rx()>=c.rz()?t.rotation():t.rotation()+1)&3));
                    continue;
                }
                int componentBase=p.conformity()==Conformity.STRONG?ground.y()+c.y():base;
                if(Math.abs(componentBase-ground.y())>4)continue;
                double taper=c.shape()==Shape.LEDGE?.90-.22*Math.abs(nx):c.shape()==Shape.BLOCK&&!smallStones?1:Math.max(.15,1-edge*.65);
                if(irregularOutcrops&&(c.material()==Material.ROCK||c.material()==Material.MOSS_ROCK))
                    taper=Math.max(.12,1-edge*.70+.08*Math.sin(dx*.79+dz*.51+phase));
                int top=componentBase+Math.max(1,(int)Math.ceil(c.height()*taper));
                // Every stone column connects to its existing surface; no detached boulders.
                int bottom=ground.y()-t.burial();
                if(top<ground.y())continue;
                for(int y=bottom;y<=top;y++)output.accept(new Voxel(x,y,z,c.material(),t.rotation()));
            }
        }
    }
}
