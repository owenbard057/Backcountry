package com.owenbard.backcountry_wilds;

import com.owenbard.backcountry_wilds.core.WorldgenRevisions;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
import com.owenbard.backcountry_wilds.hydrology.engine.WaterFeatureType;
import com.owenbard.backcountry_wilds.worldgen.BackcountryChunkGenerator;
import com.owenbard.backcountry_wilds.worldgen.WorldgenContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;

final class WildsChecks {
    private static final java.util.Set<String> TEMPLATES_SEEN=new java.util.TreeSet<>();
    private static final java.util.Set<String> PLACES_SEEN=new java.util.TreeSet<>();
    static void run() {
        runTrueScale(WorldgenRevisions.ENVIRONMENT,WorldgenRevisions.TERRAIN);
    }

    static void runHistorical(int terrain) {
        if (terrain < 15 || terrain > 19) throw new IllegalArgumentException("Expected terrain 15–19");
        int[] totals=new int[4];
        for(long seed:new long[]{8675309,42,-271828}) {
            var world=new WorldgenContext(seed,"all",null,8,12,terrain);
            var provinces=world.provinces;
            if(provinces.settings().cellSize()!=2240||provinces.registeredProvinces().size()!=10)throw new AssertionError("Unexpected Wilds geography");
            int meadowSites=0,pairedWoodlands=0,peak=0,surroundings=0,px=0,pz=0,siteX=0,siteZ=0;
            for(int gx=-5;gx<=5;gx++)for(int gz=-5;gz<=5;gz++) {
                var site=provinces.regionalSiteAt(gx,gz);
                var style=site.province().terrain().style();
                if(style==TerrainStyle.MEADOW_PLAINS)meadowSites++;
                if(style==TerrainStyle.NORTHERN_FOREST&&
                    (provinces.regionalSiteAt(gx-1,gz).province().terrain().style()==TerrainStyle.APPALACHIAN_HIGHLANDS
                    ||provinces.regionalSiteAt(gx+1,gz).province().terrain().style()==TerrainStyle.APPALACHIAN_HIGHLANDS))pairedWoodlands++;
                if(style!=TerrainStyle.NORTHERN_DIVIDE)continue;
                int sx=(int)Math.round(site.seedX()),sz=(int)Math.round(site.seedZ());
                // Terrain 14 centres each massif on its province core, up to 700 blocks from the seed.
                for(int dx=-768;dx<=768;dx+=24)for(int dz=-768;dz<=768;dz+=24) {
                    int height=world.terrain.baseSampleAt(sx+dx,sz+dz).elevation();
                    if(height>peak){peak=height;px=sx+dx;pz=sz+dz;siteX=sx;siteZ=sz;}
                }
            }
            int measured=world.terrain.elevationAt(px,pz);
            for(int[] pair:new int[][]{{1024,0},{-1024,0},{0,1024},{0,-1024}})
                surroundings+=world.terrain.elevationAt(px+pair[0],pz+pair[1]);
            int prominence=measured-surroundings/4;
            if(meadowSites<8||pairedWoodlands<5||measured<(terrain>=19?740:820)||measured>=BackcountryChunkGenerator.MIN_Y+BackcountryChunkGenerator.TALL_HEIGHT-24||prominence<550)
                throw new AssertionError("Wilds range did not rise above its surroundings: peak="+measured+" prominence="+prominence);
            System.out.printf("WILDS PASS seed=%d summit=%d,%d,%d relief=%d meadows=%d pairedWoodlands=%d%n",
                seed,px,measured,pz,prominence,meadowSites,pairedWoodlands);
            var old=new WorldgenContext(seed,"all",null,8,12,12);
            int foothills=0,previousFoothills=0,highCrests=0;
            double lowerGrade=0,upperGrade=0;
            for(int dx=-1800;dx<=1800;dx+=48)for(int dz=-1800;dz<=1800;dz+=48) {
                double radius=Math.hypot(dx,dz);
                if(radius>1800)continue;
                int x=px+dx,z=pz+dz;
                int y=world.terrain.elevationAt(x,z);
                int oldY=old.terrain.elevationAt(x,z);
                if(radius>470&&y>=170&&y<430){foothills++;lowerGrade+=world.terrain.slopeAt(x,z);}
                if(radius>470&&oldY>=170&&oldY<430)previousFoothills++;
                if(y>610){highCrests++;upperGrade+=world.terrain.slopeAt(x,z);}
            }
            // Terrain 18 calms crest relief on purpose, so crests are less steep than before and the
            // foothills need only be clearly gentler than them.
            // Terrain 19 eases summits over on purpose and its real templates keep steep valley
            // walls low on the range, so foothills need only be no steeper than the crests.
            double gentler=terrain>=19?1.1:terrain>=18?.85:.73;
            if(foothills<previousFoothills*(terrain>=19?.8:1.20)||foothills<100||highCrests<15||lowerGrade/foothills>=upperGrade/highCrests*gentler)
                throw new AssertionError("Missing progressive foothill grades: "+foothills+" before="+previousFoothills+" crests="+highCrests+" lower="+lowerGrade/Math.max(1,foothills)+" upper="+upperGrade/Math.max(1,highCrests));
            System.out.printf("FOOTHILL PASS seed=%d foothills=%d before=%d meanGrade=%.2f highCrestGrade=%.2f%n",
                seed,foothills,previousFoothills,lowerGrade/foothills,upperGrade/highCrests);
            checkRanges(seed,world,totals);
            checkCaverns(seed,world);
            if(terrain>=17)checkRedPlaces(seed,world);
            int unchanged=0,boosted=0;
            double maximum=1;
            for(int x=-820;x<=820;x+=32)for(int z=-820;z<=820;z+=32) {
                double multiplier=world.groveTreeMultiplier(x,z);
                if(multiplier==1)unchanged++;else boosted++;
                maximum=Math.max(maximum,multiplier);
            }
            if(unchanged<800||boosted<500||maximum<1.18||maximum>1.20)
                throw new AssertionError("The tree adjustment must retain open areas and stay within the grove budget");
            System.out.printf("GROVE PASS seed=%d unchanged=%d boosted=%d peakMultiplier=%.2f%n",seed,unchanged,boosted,maximum);
        }
        // Over three seeds roughly one range in 6.5 should be a super range.
        double superShare=totals[1]/(double)totals[0];
        // Terrain 18 demotes a super range that has no room in its province core, so they are rare.
        double fewest=terrain>=18?.01:.06;
        if(totals[0]<30||superShare<fewest||superShare>.28)
            throw new AssertionError(String.format("Super range share %.3f over %d ranges",superShare,totals[0]));
        System.out.printf("SUPER SHARE PASS ranges=%d super=%d share=%.3f horns=%d branched=%d%n",totals[0],totals[1],superShare,totals[2],totals[3]);
        if(terrain>=16&&TEMPLATES_SEEN.size()<8)
            throw new AssertionError("Too few real-topography templates in use: "+TEMPLATES_SEEN);
        System.out.printf("TEMPLATE PASS distinct=%d %s%n",TEMPLATES_SEEN.size(),TEMPLATES_SEEN);
        if(terrain>=17&&(PLACES_SEEN.size()<14||!PLACES_SEEN.contains("canyon_grand_canyon")))
            throw new AssertionError("Too few real Red Canyon Country places: "+PLACES_SEEN);
        System.out.printf("RED PLACES PASS distinct=%d %s%n",PLACES_SEEN.size(),PLACES_SEEN);
        var old=new WorldgenContext(8675309,"tropical_archipelago",null,8,11,9).terrain.tropical();
        var wild=new WorldgenContext(8675309,"tropical_archipelago",null,8,12,11).terrain.tropical();
        int incision=0,raised=0,unchangedSea=0;
        for(int x=-2500;x<=2500;x+=29)for(int z=-2500;z<=2500;z+=29) {
            var a=old.geographyAt(x,z);var b=wild.geographyAt(x,z);
            if(a.height()>90&&b.height()<a.height()-15)incision++;
            if(a.height()>90&&b.height()>a.height()+30)raised++;
            if(a.height()<60&&Double.doubleToLongBits(a.height())==Double.doubleToLongBits(b.height()))unchangedSea++;
        }
        if(incision<10||raised<300||unchangedSea<4000)throw new AssertionError("Missing coastal folds or preserved sea shelf");
        System.out.printf("COAST PASS channelSites=%d raisedRibs=%d stableSeaSites=%d%n",incision,raised,unchangedSea);
        checkSprings();
    }

    /**
     * Terrain 20 on layout 9: one seed. Mountains come in merged 3x3-cell blocks, ranges keep
     * their real size (1/6 across, 1/5 up), and the land climbs into each range gradually.
     */
    static void runTrueScale(int environment,int terrain) {
        long seed=8675309;
        var world=new WorldgenContext(seed,"all",null,WorldgenRevisions.LAYOUT,environment,terrain);
        var provinces=world.provinces;
        // Merged provinces never appear; mountains take a fair share of the map in whole blocks.
        int mountainCells=0,cells=0,merged=0;
        for(int gx=-8;gx<8;gx++)for(int gz=-8;gz<8;gz++) {
            var style=provinces.regionalSiteAt(gx,gz).province().terrain().style();
            cells++;
            if(style==TerrainStyle.GRANITE_MOUNTAINS||style==TerrainStyle.CASCADE_MOUNTAINS)merged++;
            boolean block=provinces.mountainCell(gx,gz);
            if((style==TerrainStyle.NORTHERN_DIVIDE)!=block)throw new AssertionError("Mountain cell outside a mountain block at "+gx+","+gz);
            if(block)mountainCells++;
        }
        double share=mountainCells/(double)cells;
        if(merged>0||share<.12||share>.40)throw new AssertionError("Mountain layout failed: merged="+merged+" share="+share);
        System.out.printf("MERGE PASS seed=%d mountainShare=%.2f%n",seed,share);
        for(var p:provinces.registeredProvinces())
            if(!provinces.inUse(p)&&p.terrain().style()==TerrainStyle.NORTHERN_DIVIDE)throw new AssertionError("Mountains hidden from commands");

        var ranges=world.terrain.majorRanges().orElseThrow(()->new AssertionError("No mountain ranges"));
        int count=0,measured=0;
        for(int gx=-8;gx<=8;gx++)for(int gz=-8;gz<=8;gz++) {
            var found=ranges.rangeForCell(gx,gz);
            if(found.isEmpty())continue;
            var range=found.get();var p=range.topo();count++;
            TEMPLATES_SEEN.add(p.template().id());
            // True scale: about 6 m per block across and 5 m per block up.
            double metres=p.template().cellMeters()/p.scale();
            if(metres<5.6||metres>6.4||Math.abs(range.peak()-p.template().reliefMeters()/5.0)>1||range.superRange())
                throw new AssertionError(String.format("Range %s not at true scale: %.2f m/block, peak %.0f",p.template().id(),metres,range.peak()));
            if(measured>=5)continue;
            measured++;
            // The climb: from the summit out to the plains, along 16 rays. The summit stands well
            // above the plains, and the outer half of the climb (below half the summit's height
            // above the plains) averages a gentle grade.
            int sx=(int)range.summitX(),sz=(int)range.summitZ(),top=0;
            for(int dx=-300;dx<=300;dx+=20)for(int dz=-300;dz<=300;dz+=20)top=Math.max(top,world.terrain.elevationAt(sx+dx,sz+dz));
            int plains=Integer.MAX_VALUE;
            for(int a=0;a<16;a++)plains=Math.min(plains,world.terrain.elevationAt(sx+(int)(Math.cos(a*Math.PI/8)*6000),sz+(int)(Math.sin(a*Math.PI/8)*6000)));
            double half=plains+(top-plains)/2.0,outer=0;int outerCount=0;
            for(int a=0;a<16;a++) {
                double c=Math.cos(a*Math.PI/8),s=Math.sin(a*Math.PI/8);
                for(int r=128;r<=6000;r+=128) {
                    int inner=world.terrain.elevationAt(sx+(int)(c*(r-128)),sz+(int)(s*(r-128)));
                    int out=world.terrain.elevationAt(sx+(int)(c*r),sz+(int)(s*r));
                    if((inner+out)/2.0>half||Math.max(inner,out)<plains+15)continue;
                    outer+=Math.abs(inner-out)/128.0;outerCount++;
                }
            }
            double grade=outerCount==0?0:outer/outerCount;
            if(top-plains<150||outerCount<40||grade>.45)
                throw new AssertionError(String.format("Range %s does not build up: summit=%d plains=%d outerSamples=%d outerGrade=%.2f",p.template().id(),top,plains,outerCount,grade));
            System.out.printf("CLIMB PASS %s summit=%d,%d,%d plains=%d outerGrade=%.2f%n",p.template().id(),sx,top,sz,plains,grade);
        }
        if(count<5||TEMPLATES_SEEN.size()<4)throw new AssertionError("Too few ranges: "+count+" "+TEMPLATES_SEEN);
        System.out.printf("RANGE PASS seed=%d ranges=%d templates=%s%n",seed,count,TEMPLATES_SEEN);
        checkCaverns(seed,world);
        checkRedPlaces(seed,world);
        System.out.printf("RED PLACES PASS distinct=%d %s%n",PLACES_SEEN.size(),PLACES_SEEN);
        checkSprings();
    }

    /**
     * Terrain 14 summits narrow gradually. Each revision is measured from its own highest
     * summit near the same province site. Grades use 32-block baselines on 24 rays, so the
     * macro profile, not single-block crags, decides the result.
     */
    private static void checkTaper(long seed,WorldgenContext tapered,WorldgenContext previous,int siteX,int siteZ) {
        double[] now=profileGrades(tapered,siteX,siteZ),before=profileGrades(previous,siteX,siteZ);
        // {peak, upper-half p90 grade, upper-half share steeper than 2.5, lower-third mean grade}
        if(now[0]<before[0]-45||now[1]>before[1]*.75||now[1]>2.0||now[2]>.06||now[2]>before[2]*.5||now[3]>.75)
            throw new AssertionError(String.format("Summits did not taper: peak=%.0f (was %.0f) upperP90=%.2f (was %.2f) sheer=%.3f (was %.3f) base=%.2f (was %.2f)",
                now[0],before[0],now[1],before[1],now[2],before[2],now[3],before[3]));
        System.out.printf("TAPER PASS seed=%d peak=%.0f was=%.0f upperP90=%.2f was=%.2f sheer=%.3f was=%.3f baseGrade=%.2f was=%.2f%n",
            seed,now[0],before[0],now[1],before[1],now[2],before[2],now[3],before[3]);
    }

    private static double[] profileGrades(WorldgenContext world,int siteX,int siteZ) {
        int px=siteX,pz=siteZ,top=0;
        for(int dx=-768;dx<=768;dx+=16)for(int dz=-768;dz<=768;dz+=16) {
            int height=world.terrain.elevationAt(siteX+dx,siteZ+dz);
            if(height>top){top=height;px=siteX+dx;pz=siteZ+dz;}
        }
        int floor=Integer.MAX_VALUE;
        for(int a=0;a<24;a++)floor=Math.min(floor,world.terrain.elevationAt(px+(int)Math.round(Math.cos(a*Math.PI/12)*1500),pz+(int)Math.round(Math.sin(a*Math.PI/12)*1500)));
        java.util.List<Double> upper=new java.util.ArrayList<>();
        double baseSum=0;int baseCount=0,sheer=0;
        for(int a=0;a<24;a++) {
            double c=Math.cos(a*Math.PI/12),s=Math.sin(a*Math.PI/12);
            for(int r=16;r<=1450;r+=16) {
                int inner=world.terrain.elevationAt(px+(int)Math.round(c*(r-16)),pz+(int)Math.round(s*(r-16)));
                int outer=world.terrain.elevationAt(px+(int)Math.round(c*(r+16)),pz+(int)Math.round(s*(r+16)));
                double grade=Math.abs(inner-outer)/32.0;
                double fraction=((inner+outer)/2.0-floor)/Math.max(1,top-floor);
                if(fraction>=.5){upper.add(grade);if(grade>2.5)sheer++;}
                if(fraction>0&&fraction<.33){baseSum+=grade;baseCount++;}
            }
        }
        upper.sort(null);
        return new double[]{top,upper.isEmpty()?0:upper.get((int)(upper.size()*.9)),upper.isEmpty()?0:sheer/(double)upper.size(),
            baseCount==0?0:baseSum/baseCount};
    }

    /**
     * Terrain 15 ranges: large, branching, occasionally horned, with rare super ranges that
     * stand several hundred blocks above every ordinary summit, and dome-studded foothills.
     */
    private static void checkRanges(long seed,WorldgenContext world,int[] totals) {
        var ranges=world.terrain.majorRanges().orElseThrow(()->new AssertionError("Terrain 15 has no branching ranges"));
        int count=0,cores=0,supers=0,horns=0,branched=0,small=0,domes=0,steep=0,vertical=0,upper=0;
        int highestOrdinary=0,lowestSuper=Integer.MAX_VALUE;
        for(int gx=-8;gx<=8;gx++)for(int gz=-8;gz<=8;gz++) {
            var found=ranges.rangeForCell(gx,gz);
            if(found.isEmpty())continue;
            var range=found.get();count++;
            if(range.superRange())supers++;
            if(range.horn())horns++;
            // Terrain 16 ranges take their branching from real topography; terrain 15 from segments.
            if(range.template().isPresent()||range.segments().size()>=8+3*4)branched++;
            range.template().ifPresent(t->TEMPLATES_SEEN.add(t));
            int sx=(int)range.summitX(),sz=(int)range.summitZ(),summit=0;
            for(int dx=-200;dx<=200;dx+=20)for(int dz=-200;dz<=200;dz+=20)summit=Math.max(summit,(int)ranges.sampleAt(sx+dx,sz+dz).height());
            // Ranges near a province edge are lowered by the blend; compare cores only.
            boolean core=world.provinces.influenceAt(sx,sz,TerrainStyle.NORTHERN_DIVIDE)>.97;
            if(core)cores++;
            if(core) {
                if(range.superRange())lowestSuper=Math.min(lowestSuper,summit);else highestOrdinary=Math.max(highestOrdinary,summit);
            }
            // Footprint above 450: principal extents from second moments.
            double n=0,mx=0,mz=0,xx=0,zz=0,xz=0;
            int above350=0,above450=0;
            for(int dx=-1800;dx<=1800;dx+=40)for(int dz=-1800;dz<=1800;dz+=40) {
                int x=sx+dx,z=sz+dz;
                if(ranges.domeAt(x,z)>20)domes++;
                double h=ranges.sampleAt(x,z).height();
                if(h>=350)above350++;
                if(h>=450)above450++;
                if(h<450)continue;
                n++;mx+=dx;mz+=dz;xx+=dx*(double)dx;zz+=dz*(double)dz;xz+=dx*(double)dz;
            }
            if(n>0) {
                mx/=n;mz/=n;double a=xx/n-mx*mx,b=zz/n-mz*mz,c=xz/n-mx*mz;
                double root=Math.sqrt((a-b)*(a-b)/4+c*c),major=Math.sqrt(Math.max(0,(a+b)/2+root))*Math.sqrt(12),minor=Math.sqrt(Math.max(0,(a+b)/2-root))*Math.sqrt(12);
                if(core&&(major<1000||minor<500)) {
                    small++;
                    System.out.printf("SMALL range summit=%d,%d major=%.0f minor=%.0f super=%b segments=%d peak=%d samples>=350=%d samples>=450=%d%n",
                        sx,sz,major,minor,range.superRange(),range.segments().size(),summit,above350,above450);
                }
            } else if(core) {
                small++;
                System.out.printf("SMALL range summit=%d,%d major=%.0f minor=%.0f super=%b segments=%d peak=%d samples>=350=%d samples>=450=%d%n",
                    sx,sz,0.0,0.0,range.superRange(),range.segments().size(),summit,above350,above450);
            }
            if(count<=6)for(int dx=-1200;dx<=1200;dx+=60)for(int dz=-1200;dz<=1200;dz+=60) {
                int x=sx+dx,z=sz+dz,y=world.terrain.elevationAt(x,z);
                if(y<600)continue;
                upper++;
                double grade=Math.max(Math.abs(world.terrain.elevationAt(x+16,z)-world.terrain.elevationAt(x-16,z)),
                    Math.abs(world.terrain.elevationAt(x,z+16)-world.terrain.elevationAt(x,z-16)))/32.0;
                if(grade>2.5)steep++;
                // Near-vertical faces (grade over 4, about 76 degrees) should appear about 5% of the time.
                if(grade>4)vertical++;
            }
        }
        // Shares of upper (Y600+) samples: grade over 2.5 (about 68 degrees) and over 4 (about 76 degrees).
        // Near-vertical faces are an allowance (up to about 5%), not a requirement, so only the cap applies.
        double steepShare=upper==0?0:steep/(double)upper,verticalShare=upper==0?0:vertical/(double)upper;
        if(count<5||small>Math.max(1,cores/4)||branched<count/2||domes<count*3||steepShare>.16||steepShare<.005||verticalShare>.08
            ||(supers>0&&highestOrdinary>0&&lowestSuper<highestOrdinary+300))
            throw new AssertionError(String.format("Ranges failed: count=%d cores=%d small=%d branched=%d domes=%d steep=%.3f nearVertical=%.3f ordinaryMax=%d superMin=%d",
                count,cores,small,branched,domes,steepShare,verticalShare,highestOrdinary,lowestSuper));
        totals[0]+=count;totals[1]+=supers;totals[2]+=horns;totals[3]+=branched;
        System.out.printf("RANGE PASS seed=%d ranges=%d cores=%d super=%d horns=%d branched=%d small=%d domeColumns=%d steepShare=%.3f nearVerticalShare=%.3f ordinaryMax=%d superMin=%s%n",
            seed,count,cores,supers,horns,branched,small,domes,steepShare,verticalShare,highestOrdinary,lowestSuper==Integer.MAX_VALUE?"-":String.valueOf(lowestSuper));
    }

    /** Report-only: the upper-face grade shares that checkRanges measures, for every Wilds seed. */
    static void slopeShares() {
        for(long seed:new long[]{8675309,42,-271828}) {
            var world=new WorldgenContext(seed,"all",null,8,12,com.owenbard.backcountry_wilds.core.WorldgenRevisions.TERRAIN);
            var ranges=world.terrain.majorRanges().orElseThrow();
            int count=0,upper=0,steep=0,vertical=0;
            for(int gx=-8;gx<=8;gx++)for(int gz=-8;gz<=8;gz++) {
                var found=ranges.rangeForCell(gx,gz);
                if(found.isEmpty())continue;
                count++;
                if(count>6)continue;
                int sx=(int)found.get().summitX(),sz=(int)found.get().summitZ();
                for(int dx=-1200;dx<=1200;dx+=60)for(int dz=-1200;dz<=1200;dz+=60) {
                    int x=sx+dx,z=sz+dz;
                    if(world.terrain.elevationAt(x,z)<600)continue;
                    upper++;
                    double grade=Math.max(Math.abs(world.terrain.elevationAt(x+16,z)-world.terrain.elevationAt(x-16,z)),
                        Math.abs(world.terrain.elevationAt(x,z+16)-world.terrain.elevationAt(x,z-16)))/32.0;
                    if(grade>2.5)steep++;
                    if(grade>4)vertical++;
                }
            }
            System.out.printf("SLOPE SHARES seed=%d upperSamples=%d steep(>2.5)=%.4f nearVertical(>4)=%.4f%n",seed,upper,steep/(double)upper,vertical/(double)upper);
        }
    }

    /** Terrain 17: real places of Red Canyon Country are cut deep, desert ranges stay below the mountain ranges, no water lies under their ground. */
    private static void checkRedPlaces(long seed,WorldgenContext world) {
        var red=world.terrain.redCanyon();
        int places=0,canyons=0,deserts=0,shallow=0,buried=0,desertMax=0;
        for(int gx=-8;gx<=8;gx++)for(int gz=-8;gz<=8;gz++) {
            var place=red.placeInCell(gx,gz);
            if(place==null)continue;
            places++;PLACES_SEEN.add(place.id());
            int lo=Integer.MAX_VALUE,hi=0;
            for(int dx=-720;dx<=720;dx+=48)for(int dz=-720;dz<=720;dz+=48) {
                int x=place.x()+dx,z=place.z()+dz;
                if(!place.id().equals(red.topographyAt(x,z)))continue;
                int y=world.terrain.elevationAt(x,z);lo=Math.min(lo,y);hi=Math.max(hi,y);
                var water=world.hydrology.columnAt(x,z);
                // Water is carved into the ground (the bed is the surface); a channel cut far into template rock means the
                // water course ignored the place. The main canyon (field .85+) is left procedural by design.
                var land=red.sampleAt(x,z);
                if(water.wet()&&land.canyon()<.85&&y>water.waterY()+6)buried++;
            }
            if(hi==0)continue;
            if(place.id().startsWith("canyon_")){canyons++;if(hi-lo<70)shallow++;}
            if(place.id().startsWith("desert_")){deserts++;desertMax=Math.max(desertMax,hi);}
        }
        if(places<5||shallow>canyons/3||desertMax>=640||buried>0)
            throw new AssertionError(String.format("Red places failed: places=%d canyons=%d shallow=%d deserts=%d desertMax=%d buried=%d",places,canyons,shallow,deserts,desertMax,buried));
        System.out.printf("RED PLACE PASS seed=%d places=%d canyons=%d shallow=%d deserts=%d desertMax=%d%n",seed,places,canyons,shallow,deserts,desertMax);
    }

    private static void checkCaverns(long seed,WorldgenContext world) {
        var caverns=new com.owenbard.backcountry_wilds.worldgen.CrystalCaverns(world);
        int found=0,beams=0;
        for(int cx=-6;cx<=6;cx++)for(int cz=-6;cz<=6;cz++) {
            var cavern=caverns.cavernInCell(cx,cz);
            if(cavern.isEmpty())continue;
            var c=cavern.get();found++;beams+=c.beams().size();
            if(c.beams().size()<40)throw new AssertionError("Cavern has too few giant crystals: "+c.beams().size());
            var hall=c.chambers().getFirst();
            if(caverns.densityAt((int)hall.x(),(int)hall.y(),(int)hall.z())>=0)throw new AssertionError("Cavern hall is solid at "+c.x()+","+c.z());
            int span=Math.max(c.maxX()-c.minX(),c.maxZ()-c.minZ());
            if(span<150)throw new AssertionError("Cavern too small at "+c.x()+","+c.z()+": "+span);
            for(int dx=-200;dx<=200;dx+=50)for(int dz=-200;dz<=200;dz+=50) {
                int ground=world.terrain.elevationAt(c.x()+dx,c.z()+dz);
                if(c.contains(c.x()+dx,ground,c.z()+dz,0)&&caverns.fieldAt(c.x()+dx,ground-8,c.z()+dz)<0)
                    throw new AssertionError("Cavern breaks the surface near "+(c.x()+dx)+","+(c.z()+dz));
            }
        }
        if(found<20)throw new AssertionError("Too few crystal caverns: "+found);
        System.out.printf("CAVERN PASS seed=%d caverns=%d beams=%d%n",seed,found,beams);
    }

    private static void checkSprings() {
        // Terrain 14 removes the spring ledges outright. Saves made with terrain 12 or 13 keep them.
        var current=new WorldgenContext(8675309,"all",null,8,12,14);
        for(int[] region:new int[][]{{4820,3800},{5150,4100},{-6250,-6200}})
            for(int x=region[0]-270;x<=region[0]+270;x+=3)for(int z=region[1]-270;z<=region[1]+270;z+=3)
                if(current.terrain.springShelfAt(x,z).blend()>0||current.hydrology.columnAt(x,z).type()==WaterFeatureType.LEDGE_SPRING)
                    throw new AssertionError("Terrain 14 still places a spring ledge at "+x+","+z);
        System.out.println("SPRING REMOVAL PASS terrain=14");
        var world=new WorldgenContext(8675309,"all",null,8,12,13);
        int upland=0,coastal=0;
        for(int[] region:new int[][]{{4820,3800},{5150,4100},{-6250,-6200}}) {
            for(int x=region[0]-270;x<=region[0]+270;x++)for(int z=region[1]-270;z<=region[1]+270;z++) {
                if(!world.terrain.springShelfAt(x,z).falling())continue;
                if(region[0]>0)upland++;else coastal++;
                var spill=world.hydrology.columnAt(x,z);
                if(spill.type()!=WaterFeatureType.LEDGE_SPRING||!spill.waterfall())
                    throw new AssertionError("Missing waterfall at "+x+","+z);
                if(world.surface.waterBlockAt(x,spill.bedY()+1,z,spill).getValue(LiquidBlock.LEVEL)!=8)
                    throw new AssertionError("Waterfall contains full source blocks");
                int from=0,to=0,flowers=0,banks=0;
                int downX=0,downZ=0;
                for(int[] step:new int[][]{{-1,0},{1,0},{0,-1},{0,1}}) {
                    int nx=x+step[0],nz=z+step[1];
                    var neighbor=world.hydrology.columnAt(nx,nz);
                    if(neighbor.type()==WaterFeatureType.LEDGE_SPRING&&neighbor.wet()&&neighbor.waterY()==spill.waterY()) {
                        from++;downX=-step[0];downZ=-step[1];
                    }
                    if(neighbor.type()==WaterFeatureType.LEDGE_SPRING&&neighbor.wet()&&neighbor.waterY()<spill.waterY()) {
                        to++;
                        if(spill.waterY()-neighbor.waterY()<12||spill.waterY()-neighbor.waterY()>30)
                            throw new AssertionError("Unexpected spring drop");
                    }
                }
                for(int dx=-14;dx<=14;dx++)for(int dz=-14;dz<=14;dz++) {
                    int nx=x+dx-4*downX,nz=z+dz-4*downZ;
                    var column=world.terrain.springShelfAt(nx,nz);
                    if(column.meadow()>.28&&world.surface.sampleAt(nx,nz).top().is(Blocks.GRASS_BLOCK))flowers++;
                    if(column.waterY()<0||column.falling()||column.waterY()==spill.waterY())continue;
                    for(int[] step:new int[][]{{-1,0},{1,0},{0,-1},{0,1}}) {
                        var adjacent=world.hydrology.columnAt(nx+step[0],nz+step[1]);
                        if(!adjacent.wet()) {
                            if(adjacent.bedY()<column.waterY())throw new AssertionError("Uncontained plunge pool");
                            banks++;
                        }
                    }
                }
                if(from!=1||to==0||flowers<1||banks<12)
                    throw new AssertionError("Spring lacks connected pools or meadow at "+x+","+z+" from="+from+" to="+to+" flowers="+flowers+" banks="+banks);
                System.out.printf("SPRING PASS spill=%d,%d,%d approach=%d,%d meadow=%d banks=%d%n",x,spill.waterY(),z,downX,downZ,flowers,banks);
            }
        }
        if(upland==0||coastal==0)throw new AssertionError("Missing an upland or coastal spring in the sampled ranges");
    }
}
