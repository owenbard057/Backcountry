package com.owenbard.backcountry_wilds.terrain.landforms;

import com.owenbard.backcountry_wilds.core.RegionalCache;
import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.core.noise.GradientNoise;
import com.owenbard.backcountry_wilds.core.noise.Hash64;
import com.owenbard.backcountry_wilds.province.engine.ProvinceEngine;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
import com.owenbard.backcountry_wilds.terrain.detail.TerrainLandform.Sample;

/** Connected Northern Divide massifs with a weather side and a sheltered side. */
public final class SummitRangeLandform implements HierarchicalLandform {
    private record Range(double x,double z,double cos,double sin,double rise,double width,double offset,boolean high) {}
    private record Column(Sample sample,Shape shape) {}
    private record Face(double height,double crest,double drainage,double rock) {}
    private static final Face FLAT=new Face(0,0,0,0);

    private final long seed;
    private final ProvinceEngine province;
    private final GradientNoise broad,joints;
    private final boolean weathered;
    private final boolean foothills;
    private final boolean tapered;
    private final RegionalCache<Range> ranges=new RegionalCache<>(256);
    private final BoundedCache<Column> columns=new BoundedCache<>(8192);

    public SummitRangeLandform(long seed,ProvinceEngine province,boolean weathered,boolean foothills) {
        this(seed,province,weathered,foothills,false);
    }

    /** @param tapered terrain 14: summits narrow gradually out of a wider pedestal instead of standing on it. */
    public SummitRangeLandform(long seed,ProvinceEngine province,boolean weathered,boolean foothills,boolean tapered) {
        this.seed=seed;
        this.tapered=foothills&&tapered;
        this.province=province;
        this.weathered=weathered;
        this.foothills=foothills;
        broad=new GradientNoise(seed^0x53554d4d495442L);
        joints=new GradientNoise(seed^0x53554d4d49544aL);
    }

    @Override public Sample sampleAt(int x,int z) { return column(x,z).sample(); }
    @Override public Shape shapeAt(int x,int z) { return column(x,z).shape(); }

    private Column column(int x,int z) {
        return columns.get(x,z,key->build(x,z));
    }

    private Range rangeAt(int gx,int gz) {
        return ranges.get(gx,gz,key->{
            var site=province.regionalSiteAt(gx,gz);
            long id=Hash64.mix(seed^gx*0x9e3779b97f4a7c15L^gz*0xc2b2ae3d27d4eb4fL);
            double heading=unit(id)*Math.PI;
            boolean divide=site.province().terrain().style()==TerrainStyle.NORTHERN_DIVIDE;
            boolean high=divide&&unit(Hash64.mix(id+4))>.28;
            double cx=site.seedX(),cz=site.seedZ();
            if(tapered&&divide) {
                // Terrain 14 centres the massif on the province's core. The seed can sit a few
                // hundred blocks from the edge, where the province blend would cut the flank.
                double sx=0,sz=0,sw=0;
                for(int ox=-1120;ox<=1120;ox+=160)for(int oz=-1120;oz<=1120;oz+=160) {
                    double w=Math.pow(province.influenceAt((int)(cx+ox),(int)(cz+oz),TerrainStyle.NORTHERN_DIVIDE),8);
                    sx+=ox*w;sz+=oz*w;sw+=w;
                }
                if(sw>0) {
                    double mx=sx/sw,mz=sz/sw,shift=Math.hypot(mx,mz),limit=Math.min(1,700/Math.max(1,shift));
                    cx+=mx*limit;cz+=mz*limit;
                }
            }
            return new Range(cx,cz,Math.cos(heading),Math.sin(heading),740+unit(Hash64.mix(id+1))*175,
                .87+unit(Hash64.mix(id+2))*.31,unit(Hash64.mix(id+3))*44-22,high);
        });
    }

    private Column build(int x,int z) {
        double foothill=100+broad.fbm(x/750.0,z/750.0,3,2,.43)*49;
        double massif=0,crest=0,drainage=0,roughness=0;
        double spacing=province.settings().cellSize();
        int gx=(int)Math.floor(x/spacing),gz=(int)Math.floor(z/spacing);
        for(int ix=gx-1;ix<=gx+1;ix++)for(int iz=gz-1;iz<=gz+1;iz++) {
            var range=rangeAt(ix,iz);
            double dx=x-range.x,dz=z-range.z;
            int reach=tapered?1960:foothills?1810:1180;
            if(Math.abs(dx)>reach||Math.abs(dz)>reach)continue;
            var local=foothills?connectedFace(range,x,z,dx,dz):face(range,x,z,dx,dz);
            if(local.height>massif) {
                massif=local.height;crest=local.crest;drainage=local.drainage;roughness=local.rock;
            }
        }
        double raw=foothill+massif;
        if(tapered&&massif>0) {
            // Terrain 14. The province blend multiplies the range by its own weight, and that
            // weight falls from 1 to 0.5 over a few hundred blocks. A summit near that edge was
            // cut into a sheer outer wall. Lowering the massif ahead of the edge spreads the
            // same drop over several times the distance.
            double room=province.influenceAt(x,z,TerrainStyle.NORTHERN_DIVIDE);
            double fit=Math.pow(Math.clamp(room,0,1),2);
            raw=foothill+massif*fit;
            // Round the last few blocks below the ceiling instead of cutting the tallest summits flat.
            if(raw>975)raw=975+55*Math.tanh((raw-975)/55);
        }
        double height=Math.clamp(raw,70,1030);
        double envelope=Math.clamp(massif/440,0,1);
        return new Column(new Sample(height,.57,envelope,drainage,roughness),
            new Shape(foothill,envelope,crest,crest*.52,drainage,drainage*.45,roughness,0));
    }

    private Face face(Range range,int x,int z,double dx,double dz) {
        double along=dx*range.cos+dz*range.sin;
        double across=-dx*range.sin+dz*range.cos;
        double bend=56*broad.sample(along/310.0+5,range.offset)+23*joints.sample(x/180.0,z/180.0);
        double u=along+28*broad.sample(x/390.0+13,z/390.0-6),v=(across-bend)/range.width;
        double root=1-smooth(Math.hypot(u/1050,v/790));
        if(root<=0)return FLAT;
        double windward=v<0?.80:1.16;
        double middle=horn(u,v,weathered?535:515,(weathered?385:325)*windward);
        double west=horn(u+365,v+105+range.offset,weathered?440:390,weathered?310:260)*.78;
        double east=horn(u-355,v-55+range.offset,weathered?490:440,weathered?285:250)*.86;
        double linking=(1-smooth(Math.abs(u)/850))*(1-smooth(Math.abs(v)/290))*.48;
        double summit=Math.max(linking,Math.max(middle,Math.max(west,east)));
        double wings=smooth(Math.abs(v)/230)*(1-smooth((Math.abs(v)-400)/285));
        double ribPhase=(u+v*.29+45*joints.sample(x/210.0+4,z/210.0-10))/99;
        double groove=Math.pow(.5+.5*Math.cos(ribPhase),3)*wings;
        double rock=joints.fbm(x/68.0-5,z/68.0+8,2,2,.46)*27*root;
        double rise=range.high?range.rise:range.rise*.48;
        double lift=rise*(root*.25+summit*.75)-groove*(range.high?112:62)*root+rock;
        if(weathered) {
            // Side ridges rise out of the same grounded mass. Oblique chutes turn and split
            // between them, including on the end faces where the transverse gullies vanish.
            double radius=Math.hypot(u,v);
            double phase=Math.atan2(v*1.19,u)+joints.sample(x/245.0+8,z/245.0-3)*.38;
            double first=.5+.5*Math.sin(phase*6+radius/172.0+range.offset);
            double second=.5+.5*Math.cos(phase*9-radius/203.0+range.offset*.37);
            double aprons=smooth((radius-78)/137)*(1-smooth((radius-470)/415))*root;
            double headwaters=Math.pow(first,3)*.76+Math.pow(second,4)*.24;
            double isolatedRock=joints.fbm(x/111.0+6,z/111.0-8,3,2,.47)*88*aprons;
            lift+=aprons*(42*(1-headwaters)-headwaters*(range.high?154:89))+isolatedRock;
            groove=Math.max(groove,headwaters*aprons);
        }
        return new Face(Math.max(0,lift),summit,groove*.8,rock);
    }

    private Face connectedFace(Range range,int x,int z,double dx,double dz) {
        double along=dx*range.cos+dz*range.sin;
        double across=-dx*range.sin+dz*range.cos;
        double bend=93*broad.sample(along/385.0+5,range.offset)+27*joints.sample(x/290.0,z/290.0);
        double u=along+36*broad.sample(x/390.0+13,z/390.0-6);
        double v=(across-bend)/range.width;
        double windward=v<0?(tapered?.96:.88):1.13;
        double radius=tapered?Math.hypot(u/1640,v/(1330*windward)):Math.hypot(u/1590,v/(1160*windward));
        if(radius>=1)return FLAT;

        // A wide pedestal gradually comes up from the plains. Separate outlying ridges
        // make the climb asymmetrical and give the valleys a route down to the lowlands.
        double apron=Math.pow(1-smooth(radius),1.30);
        double westShoulder=softHorn(u+570,v+242+range.offset,750,580)*.27;
        double eastShoulder=softHorn(u-625,v-195+range.offset,720,510)*.30;
        double linkedShoulder=softHorn(u-65,v+305,1000,630)*.14;
        double rise=range.high?range.rise:range.rise*.50;
        double lower=rise*(apron*.51+Math.max(linkedShoulder,Math.max(westShoulder,eastShoulder))*.71);

        // The steep upper forms join along a crooked divide. Saddles and secondary
        // horns break the skyline without carrying the same steep profile to the base.
        double crestV=v+35*joints.sample(u/190.0+9,range.offset)+17*joints.sample(x/112.0,z/112.0);
        double central=softHorn(u-36,crestV+11,445,294*windward);
        double west=softHorn(u+310,crestV+61+range.offset,380,265)*.80;
        double east=softHorn(u-375,crestV-64+range.offset,407,265)*.88;
        double saddle=softHorn(u-30,crestV,895,230)*.49;
        double crest=Math.max(saddle,Math.max(central,Math.max(west,east)));
        double alpine=smooth((lower/rise-.29)/.21);
        double upper=rise*crest*.51*alpine;
        if(tapered) {
            // Terrain 14. The terrain 13 crest was a narrow dome multiplied by an alpine gate,
            // so the grade jumped from about 0.5 on the pedestal to 2.5 under the summits.
            // These horns are wider and concave: each starts level at its foot and steepens
            // gradually toward a softened tip, so the climb keeps getting steeper with height
            // without turning into a wall. The pedestal widens on the narrow axis to carry it.
            double taperCentral=taperHorn(u-36,crestV+11,445*1.55,294*2.35*windward);
            double taperWest=taperHorn(u+310,crestV+61+range.offset,380*1.55,265*2.35)*.80;
            double taperEast=taperHorn(u-375,crestV-64+range.offset,407*1.55,265*2.35)*.88;
            double taperSaddle=taperHorn(u-30,crestV,895*1.55,230*2.35)*.49;
            crest=Math.max(taperSaddle,Math.max(taperCentral,Math.max(taperWest,taperEast)));
            upper=rise*crest*.53;
        }

        double angle=Math.atan2(v*1.10,u);
        double distance=Math.hypot(u,v);
        double phase=angle+joints.sample(x/220.0+8,z/220.0-3)*.40;
        double primary=Math.pow(.5+.5*Math.sin(phase*6+distance/218.0+range.offset),3);
        double branch=Math.pow(.5+.5*Math.cos(phase*11-distance/205.0+range.offset*.37),4);
        double channels=(primary*.73+branch*.27)*smooth((distance-100)/210);
        // Terrain 14 keeps the lower gullies but stops them and the fins from cutting
        // slots and blades into the upper horns, which read as near-vertical walls.
        double incisions=rise*channels*apron*(.11+(tapered?.07:.17)*alpine);
        double broken=joints.fbm(x/73.0+6,z/73.0-8,3,2,.47)*(18*apron+(tapered?34:72)*alpine*crest);
        double fins=(.5+.5*joints.sample(x/33.0-7,z/37.0+4))*joints.sample(x/94.0+5,z/94.0)*(tapered?16:42)*alpine*crest;
        return new Face(Math.max(0,lower+upper-incisions+broken+fins),crest*alpine,channels*apron,broken+fins);
    }

    /** Concave peak profile: level at its foot, steepening steadily to a slightly softened tip. */
    private static double taperHorn(double u,double v,double length,double width) {
        double radius=Math.hypot(u/length,v/width);
        radius=Math.sqrt(radius*radius+.0025)-.05;
        return Math.pow(Math.max(0,1-radius),1.75);
    }

    private static double softHorn(double u,double v,double length,double width) {
        return 1-smooth(Math.hypot(u/length,v/width));
    }

    private double horn(double u,double v,double length,double width) {
        double radius=Math.hypot(u/length,v/width);
        double sharp=Math.pow(Math.max(0,1-radius),1.15);
        return weathered?sharp*.76+(1-smooth(radius))*.24:sharp;
    }
    private static double smooth(double t) { t=Math.clamp(t,0,1);return t*t*(3-2*t); }
    private static double unit(long hash) { return (hash>>>11)*0x1.0p-53; }
}
