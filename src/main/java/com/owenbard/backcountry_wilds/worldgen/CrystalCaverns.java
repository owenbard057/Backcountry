package com.owenbard.backcountry_wilds.worldgen;

import com.owenbard.backcountry_wilds.core.noise.GradientNoise;
import com.owenbard.backcountry_wilds.core.noise.Hash64;
import com.owenbard.backcountry_wilds.hydrology.engine.WaterFeatureType;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;

/**
 * Terrain 15: very large crystal caverns deep under the land.
 *
 * <p>A cavern is a cluster of three to five overlapping halls, each up to about 180 blocks
 * across and 30 to 80 blocks high, with flattened floors. The noise router carves them, so
 * vanilla caves, aquifers and ores still meet them naturally.
 *
 * <p>They follow the Cave of the Crystals at Naica: the giant crystals are the point. Each
 * cavern holds 40 to 70 milky quartz beams, 25 to 75 blocks long and up to 10 blocks thick,
 * leaning out of the floor and walls at every angle and crossing the halls. The rock behind
 * them is mostly pale calcite and tuff with a little smooth basalt; amethyst is an accent,
 * with a few glowing clusters and the occasional purple beam.
 */
public final class CrystalCaverns {
    public static final int CELL=448;
    private static final double CHANCE=.34;
    public record Chamber(double x,double y,double z,double rx,double ry,double rz,double angle) {}
    public record Beam(double x0,double y0,double z0,double x1,double y1,double z1,double radius,boolean amethyst) {}
    public record Cavern(int x,int z,List<Chamber> chambers,List<Beam> beams,int minX,int minY,int minZ,int maxX,int maxY,int maxZ) {
        public boolean contains(int x,int y,int z,int margin) {
            return x>=minX-margin&&x<=maxX+margin&&z>=minZ-margin&&z<=maxZ+margin&&y>=minY-margin&&y<=maxY+margin;
        }
    }

    /**
     * Highest block any cavern box can reach. Main halls centre below Y20 with a height under 44
     * (top under 20+44*1.25+4=79); side halls centre below Y30 with a height under 30 (under 72);
     * beams start below Y28 and rise at most sin(50 deg)*75=57.5 with a radius under 6.2 (under 92).
     * layout() enforces it, so the density function can answer for everything above in O(1).
     */
    static final int MAX_CAVERN_Y=96;
    /** Direction.values() copies its array on every call; line() needs it for every hall block. */
    private static final Direction[] DIRECTIONS=Direction.values();
    /**
     * Wobble is .16 times the mean of two gradient-noise samples, each within +-sqrt(2), so it
     * moves the field by at most .227. Where the nearest hall surface is farther than these
     * limits the answer is already known without sampling the noise.
     */
    private static final double DENSITY_LIMIT=2.0,LINING_LIMIT=.6;

    /** A cavern with the per-hall rotation terms precomputed; cached per cell. */
    private record Prepared(Optional<Cavern> found,double[] cos,double[] sin) {
        static final Prepared NONE=new Prepared(Optional.empty(),new double[0],new double[0]);
        static Prepared of(Cavern cavern) {
            if(cavern==null)return NONE;
            int n=cavern.chambers().size();
            double[] cos=new double[n],sin=new double[n];
            for(int i=0;i<n;i++){cos[i]=Math.cos(cavern.chambers().get(i).angle());sin[i]=Math.sin(cavern.chambers().get(i).angle());}
            return new Prepared(Optional.of(cavern),cos,sin);
        }
        Cavern cavern() { return found.orElse(null); }
    }
    /** The caverns of the 3x3 cells around one cell, memoised per worker for the density function. */
    private static final class Nearby {
        int cx=Integer.MIN_VALUE,cz=Integer.MIN_VALUE;
        Prepared[] caverns=new Prepared[0];
    }

    private final WorldgenContext world;
    private final GradientNoise roughness;
    // A layout samples hydrology at 49 points around the cell. Share layouts between chunk
    // workers; each depends only on the seed and its cell.
    private final com.owenbard.backcountry_wilds.core.SharedCache<Prepared> caverns=new com.owenbard.backcountry_wilds.core.SharedCache<>(1024);
    // Holds only cavern geometry, never this object or the world, so discarded worlds stay collectable.
    private final ThreadLocal<Nearby> nearby=ThreadLocal.withInitial(Nearby::new);

    public CrystalCaverns(WorldgenContext world) {
        this.world=world;
        roughness=new GradientNoise(world.seed^0x4352595354414cL);
    }

    public Optional<Cavern> cavernInCell(int cx,int cz) {
        return prepared(cx,cz).found();
    }

    private Prepared prepared(int cx,int cz) {
        return caverns.get(cx,cz,key->Prepared.of(layout(cx,cz)));
    }

    private Prepared[] nearby(int cx,int cz) {
        var memo=nearby.get();
        if(memo.cx!=cx||memo.cz!=cz) {
            List<Prepared> found=new ArrayList<>(3);
            for(int ix=cx-1;ix<=cx+1;ix++)for(int iz=cz-1;iz<=cz+1;iz++) {
                var p=prepared(ix,iz);
                if(p!=Prepared.NONE)found.add(p);
            }
            var caverns=found.toArray(new Prepared[0]);
            memo.caverns=caverns;memo.cx=cx;memo.cz=cz;
            return caverns;
        }
        return memo.caverns;
    }

    private Cavern layout(int cx,int cz) {
        long h=Hash64.mix(world.seed^cx*0x9e3779b97f4a7c15L^cz*0xc2b2ae3d27d4eb4fL^0x43415645L);
        if(unit(h)>CHANCE)return null;
        var random=new long[]{h};
        int x=(int)((cx+.3+.4*next(random))*CELL),z=(int)((cz+.3+.4*next(random))*CELL);
        // Stay well under the lowest nearby ground and away from the sea.
        int ground=Integer.MAX_VALUE;
        for(int dx=-240;dx<=240;dx+=80)for(int dz=-240;dz<=240;dz+=80) {
            var water=world.hydrology.columnAt(x+dx,z+dz);
            if(water.type()==WaterFeatureType.OCEAN)return null;
            ground=Math.min(ground,water.bedY());
        }
        double centreY=-24+next(random)*44;
        double tallest=30+next(random)*14;
        centreY=Math.min(centreY,ground-34-tallest);
        if(centreY<-34)return null;
        List<Chamber> chambers=new ArrayList<>();
        chambers.add(new Chamber(x,centreY,z,62+next(random)*28,tallest,0,next(random)*Math.PI));
        int count=3+(int)(next(random)*3);
        for(int i=1;i<count;i++) {
            double angle=next(random)*Math.PI*2,distance=60+next(random)*80;
            double ry=16+next(random)*14;
            double y=Math.max(-34,Math.min(centreY+(next(random)-.5)*20,ground-34-ry));
            chambers.add(new Chamber(x+Math.cos(angle)*distance,y,z+Math.sin(angle)*distance,42+next(random)*46,ry,0,next(random)*Math.PI));
        }
        for(int i=0;i<chambers.size();i++) {
            var c=chambers.get(i);
            chambers.set(i,new Chamber(c.x(),c.y(),c.z(),c.rx(),c.ry(),c.rx()*(.6+next(random)*.4),c.angle()));
        }
        // Giant beams lean out of the floor and lower walls at every angle, many nearly level,
        // so that they cross the halls and each other as at Naica.
        List<Beam> beams=new ArrayList<>();
        int beamCount=40+(int)(next(random)*31);
        for(int i=0;i<beamCount;i++) {
            var c=chambers.get((int)(next(random)*chambers.size()));
            double around=next(random)*Math.PI*2,out=.30+next(random)*.65;
            double u=Math.cos(around)*c.rx()*out,w=Math.sin(around)*c.rz()*out;
            double bx=c.x()+u*Math.cos(c.angle())-w*Math.sin(c.angle()),bz=c.z()+u*Math.sin(c.angle())+w*Math.cos(c.angle());
            double by=c.y()-c.ry()*.65*Math.sqrt(Math.max(0,1-out*out))-2;
            // Aim across the hall: toward the far side with a random swing, rising 5 to 50 degrees.
            double heading=Math.atan2(c.z()-bz,c.x()-bx)+(next(random)-.5)*2.2;
            double rise=Math.toRadians(5+next(random)*45);
            double length=25+next(random)*50;
            double radius=next(random)<.25?3.4+next(random)*1.8:2.0+next(random)*1.6;
            double ex=bx+Math.cos(heading)*Math.cos(rise)*length,ez=bz+Math.sin(heading)*Math.cos(rise)*length,ey=by+Math.sin(rise)*length;
            beams.add(new Beam(bx,by,bz,ex,ey,ez,radius,next(random)<.12));
        }
        int minX=Integer.MAX_VALUE,minY=Integer.MAX_VALUE,minZ=Integer.MAX_VALUE,maxX=Integer.MIN_VALUE,maxY=Integer.MIN_VALUE,maxZ=Integer.MIN_VALUE;
        for(var c:chambers) {
            double reach=Math.max(c.rx(),c.rz())*1.25+4;
            minX=Math.min(minX,(int)Math.floor(c.x()-reach));maxX=Math.max(maxX,(int)Math.ceil(c.x()+reach));
            minZ=Math.min(minZ,(int)Math.floor(c.z()-reach));maxZ=Math.max(maxZ,(int)Math.ceil(c.z()+reach));
            minY=Math.min(minY,(int)Math.floor(c.y()-c.ry()*.65-6));maxY=Math.max(maxY,(int)Math.ceil(c.y()+c.ry()*1.25+4));
        }
        for(var beam:beams) {
            double r=beam.radius()+1;
            minX=Math.min(minX,(int)Math.floor(Math.min(beam.x0(),beam.x1())-r));maxX=Math.max(maxX,(int)Math.ceil(Math.max(beam.x0(),beam.x1())+r));
            minZ=Math.min(minZ,(int)Math.floor(Math.min(beam.z0(),beam.z1())-r));maxZ=Math.max(maxZ,(int)Math.ceil(Math.max(beam.z0(),beam.z1())+r));
            minY=Math.min(minY,(int)Math.floor(Math.min(beam.y0(),beam.y1())-r));maxY=Math.max(maxY,(int)Math.ceil(Math.max(beam.y0(),beam.y1())+r));
        }
        if(maxY>MAX_CAVERN_Y)throw new IllegalStateException("Cavern at "+x+","+z+" reaches Y"+maxY+", above the density bound");
        return new Cavern(x,z,List.copyOf(chambers),List.copyOf(beams),minX,minY,minZ,maxX,maxY,maxZ);
    }

    /** Negative inside a hall, positive in rock. */
    public double fieldAt(int x,int y,int z) {
        int cx=Math.floorDiv(x,CELL),cz=Math.floorDiv(z,CELL);
        double field=Double.MAX_VALUE;
        for(int ix=cx-1;ix<=cx+1;ix++)for(int iz=cz-1;iz<=cz+1;iz++) {
            var p=prepared(ix,iz);
            if(p==Prepared.NONE||!p.cavern().contains(x,y,z,2))continue;
            field=Math.min(field,fieldIn(p,x,y,z,Double.MAX_VALUE));
        }
        return field;
    }

    /**
     * The hall field with its noise wobble. When every hall surface is farther than limit the
     * wobble cannot bring the field back under limit-.227, so this returns Double.MAX_VALUE
     * without sampling the noise; callers only compare such results against smaller thresholds.
     */
    private double fieldIn(Prepared prepared,int x,int y,int z,double limit) {
        var chambers=prepared.cavern().chambers();
        double best=Double.MAX_VALUE;
        for(int i=0;i<chambers.size();i++) {
            var c=chambers.get(i);
            double cos=prepared.cos()[i],sin=prepared.sin()[i];
            double dx=x-c.x(),dz=z-c.z();
            double u=(dx*cos+dz*sin)/c.rx(),w=(-dx*sin+dz*cos)/c.rz();
            // Flattened floors, vaulted roofs.
            double v=(y-c.y())/(y<c.y()?c.ry()*.65:c.ry());
            best=Math.min(best,Math.sqrt(u*u+v*v+w*w)-1);
        }
        if(best>limit)return Double.MAX_VALUE;
        double wobble=roughness.sample(x/26.0+y/41.0,z/26.0)*.5+roughness.sample(x/31.0-7,z/31.0-y/35.0)*.5;
        return best+.16*wobble;
    }

    /** True within margin blocks of a cavern's bounding box. */
    public boolean near(int x,int y,int z,int margin) {
        if(y>MAX_CAVERN_Y+margin)return false;
        for(var p:nearby(Math.floorDiv(x,CELL),Math.floorDiv(z,CELL)))if(p.cavern().contains(x,y,z,margin))return true;
        return false;
    }

    /** Density for the noise router: strongly negative in the halls, neutral (maximum) elsewhere. */
    public double densityAt(int x,int y,int z) {
        // Runs for every block of every chunk, so reject the world above all caverns first.
        if(y>MAX_CAVERN_Y+2)return 64;
        double field=Double.MAX_VALUE;
        for(var p:nearby(Math.floorDiv(x,CELL),Math.floorDiv(z,CELL))) {
            if(!p.cavern().contains(x,y,z,2))continue;
            // A field of 1.6 or more already clamps to 64, the same answer as no hall at all.
            field=Math.min(field,fieldIn(p,x,y,z,DENSITY_LIMIT));
        }
        if(field==Double.MAX_VALUE)return 64;
        return Math.clamp(field*40,-64,64);
    }

    // ---- Decoration -----------------------------------------------------------------------

    public void decorate(WorldGenLevel level,ChunkAccess chunk) {
        int sx=chunk.getPos().getMinBlockX(),sz=chunk.getPos().getMinBlockZ();
        int cx=Math.floorDiv(sx,CELL),cz=Math.floorDiv(sz,CELL);
        var position=new BlockPos.MutableBlockPos();var neighbor=new BlockPos.MutableBlockPos();
        for(int ix=cx-1;ix<=cx+1;ix++)for(int iz=cz-1;iz<=cz+1;iz++) {
            var prepared=prepared(ix,iz);
            if(prepared==Prepared.NONE)continue;
            var cavern=prepared.cavern();
            if(cavern.maxX()<sx-8||cavern.minX()>sx+23||cavern.maxZ()<sz-8||cavern.minZ()>sz+23)continue;
            line(level,chunk,prepared,sx,sz,position,neighbor);
            for(var beam:cavern.beams())beam(chunk,beam,sx,sz,position);
        }
    }

    private void line(WorldGenLevel level,ChunkAccess chunk,Prepared prepared,int sx,int sz,BlockPos.MutableBlockPos position,BlockPos.MutableBlockPos neighbor) {
        var cavern=prepared.cavern();
        var chambers=cavern.chambers();
        int x0=Math.max(sx,cavern.minX()),x1=Math.min(sx+15,cavern.maxX()),z0=Math.max(sz,cavern.minZ()),z1=Math.min(sz+15,cavern.maxZ());
        for(int x=x0;x<=x1;x++)for(int z=z0;z<=z1;z++) {
            // Only blocks within LINING_LIMIT of a hall surface can be lined. Bound them per
            // column: inside a hall's (1+LINING_LIMIT) shell, the vertical reach is the rest of
            // that radius, scaled by the hall's roof and flattened floor heights.
            double reach=1+LINING_LIMIT,low=Double.MAX_VALUE,high=-Double.MAX_VALUE;
            for(int i=0;i<chambers.size();i++) {
                var c=chambers.get(i);
                double cos=prepared.cos()[i],sin=prepared.sin()[i],dx=x-c.x(),dz=z-c.z();
                double u=(dx*cos+dz*sin)/c.rx(),w=(-dx*sin+dz*cos)/c.rz(),flat=u*u+w*w;
                if(flat>=reach*reach)continue;
                double v=Math.sqrt(reach*reach-flat);
                low=Math.min(low,c.y()-v*c.ry()*.65);high=Math.max(high,c.y()+v*c.ry());
            }
            if(low>high)continue;
            int y0=Math.max(cavern.minY(),(int)Math.floor(low)-1),y1=Math.min(cavern.maxY(),(int)Math.ceil(high)+1);
            for(int y=y0;y<=y1;y++) {
                position.set(x,y,z);
                if(!chunk.getBlockState(position).isAir())continue;
                if(fieldIn(prepared,x,y,z,LINING_LIMIT)>.25)continue;
                long h=Hash64.mix(world.seed^((long)x<<40)^((long)y<<20)^z^0x47454f44L);
                for(Direction direction:DIRECTIONS) {
                    neighbor.setWithOffset(position,direction);
                    boolean inside=neighbor.getX()>=sx&&neighbor.getX()<sx+16&&neighbor.getZ()>=sz&&neighbor.getZ()<sz+16;
                    BlockState rock=inside?chunk.getBlockState(neighbor):level.getBlockState(neighbor);
                    if(!isHostRock(rock))continue;
                    if(inside)chunk.setBlockState(neighbor,lining(Hash64.mix(h+direction.ordinal()),direction==Direction.DOWN));
                    // A few clusters grow off the walls and ceiling and give the hall faint points of light.
                    double roll=unit(Hash64.mix(h+17+direction.ordinal()));
                    if(roll<(direction==Direction.DOWN?.012:.03)) {
                        var bud=roll<.006?Blocks.AMETHYST_CLUSTER:roll<.018?Blocks.LARGE_AMETHYST_BUD:Blocks.MEDIUM_AMETHYST_BUD;
                        chunk.setBlockState(position,bud.defaultBlockState().setValue(BlockStateProperties.FACING,direction.getOpposite()));
                        break;
                    }
                    if(direction==Direction.DOWN)continue;
                    // Glowstone knots hang from the roof; glow lichen creeps over walls and ceiling.
                    double glow=unit(Hash64.mix(h+41+direction.ordinal()));
                    if(direction==Direction.UP&&glow<1/4000.0) {
                        glowstone(chunk,position.immutable(),h,sx,sz);
                        break;
                    }
                    // Glow berry strands hang from the roof, gathered in patches rather than sprinkled evenly.
                    if(direction==Direction.UP&&unit(Hash64.mix(h+59))<1/250.0&&vinePatch(x,z)) {
                        caveVines(chunk,position.immutable(),h,sx,sz);
                        break;
                    }
                    if(glow>=1-.06) {
                        chunk.setBlockState(position,Blocks.GLOW_LICHEN.defaultBlockState()
                            .setValue(net.minecraft.world.level.block.PipeBlock.PROPERTY_BY_DIRECTION.get(direction),true));
                        break;
                    }
                }
            }
        }
    }

    /** A small knot of 3-7 glowstone grown down and sideways from a roof block into open air. */
    private static void glowstone(ChunkAccess chunk,BlockPos start,long hash,int sx,int sz) {
        var cursor=new BlockPos.MutableBlockPos().set(start);
        int size=3+(int)(unit(Hash64.mix(hash+97))*5);
        for(int i=0;i<size;i++) {
            if(cursor.getX()<sx||cursor.getX()>=sx+16||cursor.getZ()<sz||cursor.getZ()>=sz+16)break;
            if(!chunk.getBlockState(cursor).isAir())break;
            chunk.setBlockState(cursor,Blocks.GLOWSTONE.defaultBlockState());
            double r=unit(Hash64.mix(hash+131+i));
            if(r<.5)cursor.move(Direction.DOWN);
            else cursor.move(Direction.from2DDataValue((int)((r-.5)*8)));
        }
    }

    /** Coarse 8x8-block patches where glow berry strands are allowed. */
    private boolean vinePatch(int x,int z) {
        long cell=Hash64.mix(world.seed^((long)(x>>3)*0x9e3779b97f4a7c15L)^((long)(z>>3)*0xc2b2ae3d27d4eb4fL)^0x56494e45L);
        return unit(cell)>.45;
    }

    /** A strand of 3-10 cave vines hanging straight down from a roof block into open air. */
    private static void caveVines(ChunkAccess chunk,BlockPos start,long hash,int sx,int sz) {
        if(start.getX()<sx||start.getX()>=sx+16||start.getZ()<sz||start.getZ()>=sz+16)return;
        int length=3+(int)(unit(Hash64.mix(hash+211))*8);
        // Count how far the air actually reaches so the tip is always the bottom block.
        var cursor=new BlockPos.MutableBlockPos().set(start);
        int run=0;
        while(run<length&&chunk.getBlockState(cursor).isAir()) {run++;cursor.move(Direction.DOWN);}
        cursor.set(start);
        for(int i=0;i<run;i++) {
            boolean berries=unit(Hash64.mix(hash+223+i))<.4;
            var block=i==run-1?Blocks.CAVE_VINES:Blocks.CAVE_VINES_PLANT;
            chunk.setBlockState(cursor,block.defaultBlockState().setValue(BlockStateProperties.BERRIES,berries));
            cursor.move(Direction.DOWN);
        }
    }

    private static boolean isHostRock(BlockState state) {
        return state.is(Blocks.STONE)||state.is(Blocks.DEEPSLATE)||state.is(Blocks.TUFF)||state.is(Blocks.GRANITE)||state.is(Blocks.DIORITE)
            ||state.is(Blocks.ANDESITE)||state.is(Blocks.GRAVEL)||state.is(Blocks.DIRT)||state.is(Blocks.CALCITE);
    }

    /** Pale mineral crust; amethyst is an accent, rarer on the floor than on walls and roof. */
    private static BlockState lining(long hash,boolean floor) {
        double roll=unit(hash);
        double amethyst=floor?.05:.12;
        // Diamond-rich lining: well above vanilla's density, exposed on the cave faces.
        double diamond=floor?.004:.006;
        if(roll>=1-diamond)return Blocks.DEEPSLATE_DIAMOND_ORE.defaultBlockState();
        if(roll<amethyst*.2)return Blocks.BUDDING_AMETHYST.defaultBlockState();
        if(roll<amethyst)return Blocks.AMETHYST_BLOCK.defaultBlockState();
        if(roll<amethyst+.48)return Blocks.CALCITE.defaultBlockState();
        if(roll<amethyst+.75)return Blocks.TUFF.defaultBlockState();
        return Blocks.SMOOTH_BASALT.defaultBlockState();
    }

    private void beam(ChunkAccess chunk,Beam beam,int sx,int sz,BlockPos.MutableBlockPos position) {
        double r=beam.radius()+1;
        int x0=Math.max(sx,(int)Math.floor(Math.min(beam.x0(),beam.x1())-r)),x1=Math.min(sx+15,(int)Math.ceil(Math.max(beam.x0(),beam.x1())+r));
        int z0=Math.max(sz,(int)Math.floor(Math.min(beam.z0(),beam.z1())-r)),z1=Math.min(sz+15,(int)Math.ceil(Math.max(beam.z0(),beam.z1())+r));
        if(x0>x1||z0>z1)return;
        int y0=(int)Math.floor(Math.min(beam.y0(),beam.y1())-r),y1=(int)Math.ceil(Math.max(beam.y0(),beam.y1())+r);
        double dx=beam.x1()-beam.x0(),dy=beam.y1()-beam.y0(),dz=beam.z1()-beam.z0(),lengthSq=dx*dx+dy*dy+dz*dz;
        var core=beam.amethyst()?Blocks.AMETHYST_BLOCK.defaultBlockState():Blocks.QUARTZ_BLOCK.defaultBlockState();
        var skin=beam.amethyst()?Blocks.AMETHYST_BLOCK.defaultBlockState():Blocks.SMOOTH_QUARTZ.defaultBlockState();
        for(int x=x0;x<=x1;x++)for(int z=z0;z<=z1;z++)for(int y=y0;y<=y1;y++) {
            double t=Math.clamp(((x+.5-beam.x0())*dx+(y+.5-beam.y0())*dy+(z+.5-beam.z0())*dz)/lengthSq,0,1);
            double px=beam.x0()+dx*t-x-.5,py=beam.y0()+dy*t-y-.5,pz=beam.z0()+dz*t-z-.5;
            // Prism of nearly constant width with a short pointed termination.
            double radius=beam.radius()*(t<.9?1-.12*t:(1-.12*.9)*(1-t)/.1);
            double distanceSq=px*px+py*py+pz*pz;
            if(distanceSq>radius*radius)continue;
            position.set(x,y,z);
            var state=chunk.getBlockState(position);
            if(!state.getFluidState().isEmpty()||state.is(Blocks.BEDROCK))continue;
            chunk.setBlockState(position,distanceSq>(radius-1)*(radius-1)?skin:core);
        }
    }

    private static Direction dominant(double dx,double dy,double dz) {
        if(Math.abs(dy)>=Math.abs(dx)&&Math.abs(dy)>=Math.abs(dz))return dy>0?Direction.UP:Direction.DOWN;
        if(Math.abs(dx)>=Math.abs(dz))return dx>0?Direction.EAST:Direction.WEST;
        return dz>0?Direction.SOUTH:Direction.NORTH;
    }

    private static double next(long[] state) { state[0]=Hash64.mix(state[0]+0x9e3779b97f4a7c15L);return unit(state[0]); }
    private static double unit(long hash) { return (hash>>>11)*0x1.0p-53; }
}
