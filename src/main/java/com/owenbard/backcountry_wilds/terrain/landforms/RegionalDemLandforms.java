package com.owenbard.backcountry_wilds.terrain.landforms;

import com.owenbard.backcountry_wilds.core.RegionalCache;
import com.owenbard.backcountry_wilds.core.BoundedCache;
import com.owenbard.backcountry_wilds.core.TemplateRotation;
import com.owenbard.backcountry_wilds.core.noise.GradientNoise;
import com.owenbard.backcountry_wilds.core.noise.Hash64;
import com.owenbard.backcountry_wilds.province.engine.ProvinceEngine;
import com.owenbard.backcountry_wilds.province.engine.ProvinceInfluence;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
import com.owenbard.backcountry_wilds.terrain.engine.TerrainSample;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Real places outside the mountains and Red Canyon Country (terrain 21 and later). Their anchors
 * never query final terrain, ecology or water routing.
 *
 * <p>Terrain 22 lays every place at the same true scale as the mountain ranges: 6 m per block
 * across and 5 m per block up. Terrain 21 squeezed each crop to about a quarter of its size,
 * clamped its length to 350-1,440 blocks and exaggerated its relief about twice. Terrain 22 also
 * spaces the places on a wider grid, never repeats a place next to itself, fades every edge
 * continuously, and gives each place's main valleys a tail: a gently graded trench that carries
 * the real river valley out across the native land until the ground falls away on its own, so a
 * river leaves a real place instead of ending at its edge.
 */
public final class RegionalDemLandforms {
    private static final int CELL = 1900, TRUE_SCALE_CELL = 3300;
    private static final long ANCHOR_SALT = 0x4c4f43414c44454dL;
    /** Terrain 22 scale, shared with the mountain ranges. */
    public static final double H_METRES_PER_BLOCK = 6, V_METRES_PER_BLOCK = 5;
    private static final double TAIL_RING = .62, TAIL_LENGTH = 1700, TAIL_MAX_CUT = 42, TAIL_FALL = .0035;

    @FunctionalInterface
    public interface Baseline { TerrainSample sample(int x, int z); }

    @FunctionalInterface
    public interface NativeProtection { double at(TerrainStyle style, int x, int z); }

    /**
     * @param lakeLevel  terrain 29: the water plane of the lake district place here, or -1
     * @param lakeWeight how strongly that place owns this column (0-1)
     * @param lakeWater  whether the place's lake bed lies under this column
     */
    public record Sample(double offset, double valley, String id, boolean marine, int lakeLevel, double lakeWeight, boolean lakeWater) {
        public static final Sample NONE = new Sample(0, 0, "", false);
        public Sample(double offset, double valley, String id, boolean marine){this(offset,valley,id,marine,-1,0,false);}
        /** Terrain 29: open water of a lake district place stands in this column. */
        public boolean lakeOpen(){return lakeLevel>=0&&lakeWater&&lakeWeight>.6;}
    }
    /** Terrain 29: lake district places and the share of each crop that is lake. */
    private static final Map<String,Double> LAKE_SHARE=Map.of("boundary_waters",.30,"voyageurs",.32,"quetico",.30,"algonquin",.20,"killarney",.12,"tiveden",.18);
    private boolean lakePlaces;
    private java.util.function.BiPredicate<Integer,Integer> nativeLake=(x,z)->false;
    /** Terrain 29: lake district places carry their own lakes, unless a native lake already lies on them. */
    public RegionalDemLandforms lakePlaces(boolean on,java.util.function.BiPredicate<Integer,Integer> nativeLake){lakePlaces=on;this.nativeLake=nativeLake;return this;}

    private record Scale(double maxRelief, double metersToHeight, double maxGrade) {}

    /** A valley leaving a place: start point, outward direction, floor height there and its fall per block. */
    private record Tail(double x, double z, double dirX, double dirZ, double floor, double fall, double width, double phase) {}

    private record Feature(TerrainStyle style, RegionalTopoTemplates.Template template, double x, double z,
                           double cos, double sin, double scale, double elevation, double dx, double dz, boolean coast,
                           List<Tail> tails, double lakeValue, int lakeLevel) {
        Feature(TerrainStyle style, RegionalTopoTemplates.Template template, double x, double z,double cos, double sin, double scale, double elevation, double dx, double dz, boolean coast,List<Tail> tails){
            this(style,template,x,z,cos,sin,scale,elevation,dx,dz,coast,tails,-1,-1);}
    }

    private final long seed;
    private final ProvinceEngine provinces;
    private final Baseline baseline;
    private final NativeProtection nativeProtection;
    private final Set<String> overridden;
    private final GradientNoise edge;
    private final RegionalCache<Optional<Feature>> features = new RegionalCache<>(256);
    private final boolean trueScale;
    private final int cell;
    private final Map<TerrainStyle, TemplateRotation> rotations = new ConcurrentHashMap<>();

    public RegionalDemLandforms(long seed, ProvinceEngine provinces, Baseline baseline,
                                NativeProtection nativeProtection, Set<String> overridden) {
        this(seed, provinces, baseline, nativeProtection, overridden, false);
    }

    /**
     * @param trueScale terrain 22: places at the mountains' 1/6 scale (6 m per block across, 5 m
     *                  up) on a wider grid, never the same place as a neighbour, with smooth
     *                  fades and valley tails that carry their rivers out into the native land
     */
    public RegionalDemLandforms(long seed, ProvinceEngine provinces, Baseline baseline,
                                NativeProtection nativeProtection, Set<String> overridden, boolean trueScale) {
        this.trueScale = trueScale;
        this.cell = trueScale ? TRUE_SCALE_CELL : CELL;
        this.seed = seed;
        this.provinces = provinces;
        this.baseline = baseline;
        this.nativeProtection = nativeProtection;
        this.overridden = Set.copyOf(overridden);
        edge = new GradientNoise(seed ^ ANCHOR_SALT);
    }

    public Sample sampleAt(int x, int z, double nativeHeight, List<ProvinceInfluence> influences) {
        boolean eligible = false;
        for (var influence : influences) {
            if (scale(influence.province().terrain().style()) != null && !overridden.contains(influence.province().key())) {
                eligible = true;
                break;
            }
        }
        if (!eligible) return Sample.NONE;
        int gx = Math.floorDiv(x, cell), gz = Math.floorDiv(z, cell);
        double bestWeight = 0, totalWeight = 0, offset = 0, valley = 0;
        double tailCut = 0, tailValley = 0;
        String chosen = "";
        boolean marine = false;
        int lakeLevel = -1;double lakeWeight = 0;boolean lakeWater = false;double lakeReach = 1e9;
        for (int ix = gx - 1; ix <= gx + 1; ix++) for (int iz = gz - 1; iz <= gz + 1; iz++) {
            var feature = featureAt(ix, iz).orElse(null);
            if (feature == null) continue;
            double wx = x - feature.x, wz = z - feature.z;
            double provinceWeight = -1;
            if (trueScale && !feature.tails.isEmpty()) {
                provinceWeight = provinceWeight(feature, influences);
                double cut = 0;
                for (var tail : feature.tails) cut = Math.max(cut, tailCut(tail, x, z, nativeHeight));
                if (cut > 0) {
                    cut *= provinceWeight * (1 - nativeProtection.at(feature.style, x, z));
                    if (cut > tailCut) tailCut = cut;
                    tailValley = Math.max(tailValley, Math.clamp(cut / 12, 0, 1));
                }
            }
            double gridX = (wx * feature.cos + wz * feature.sin) / feature.scale + (feature.template.width - 1) * .5;
            double gridZ = (wz * feature.cos - wx * feature.sin) / feature.scale + (feature.template.height - 1) * .5;
            double nx = Math.abs(2 * gridX / (feature.template.width - 1) - 1);
            double nz = Math.abs(2 * gridZ / (feature.template.height - 1) - 1);
            if (nx >= 1 || nz >= 1) continue;
            double radius = Math.hypot(nx, nz);
            if(radius>=1)continue;
            double irregular = edge.fbm(x / 280.0, z / 280.0, 2, 2, .5) * .30 + .11;
            double weight = fade((1 - radius * (1 + Math.max(0, irregular))) / .69);
            if (weight <= 0) continue;
            double radial = weight;
            if (provinceWeight < 0) provinceWeight = provinceWeight(feature, influences);
            weight *= provinceWeight * (1 - nativeProtection.at(feature.style, x, z));
            if (weight <= 0) continue;

            var grid = feature.template.grid();
            double elevation = grid.sample(gridX, gridZ);
            double realElevation = Math.fma(elevation, feature.template.reliefMeters, feature.template.baseMeters);
            Scale tuning = scale(feature.style);
            double relief = relief(feature);
            double fitted = feature.elevation + feature.dx * wx + feature.dz * wz + (elevation - grid.mean()) * relief;
            if (feature.coast) {
                // Fit signed coastal relief around Wilds' sea datum. Low cays keep playable
                // clearance above water, while the outside of the crop fades into the native shore.
                double conversion = Double.compare(realElevation, 0) >= 0 ? metersToHeight(tuning) : .24;
                if (feature.template.reliefMeters < 15) conversion = Math.max(conversion, .9);
                fitted = Math.clamp(64 + realElevation * conversion, 8, 64 + tuning.maxRelief);
            } else if (isCoastalProvince(feature.style)) {
                // An inland crop contributes hills and ravines only on dry ground.
                if (trueScale) {
                    // Terrain 22: fade out toward the native shore and toward the place's own sea
                    // level instead of switching off, which left a step wherever either crossed.
                    weight *= fade((nativeHeight - 64) / 35) * fade(realElevation / 8);
                } else {
                    if (nativeHeight <= 64 || realElevation <= 0) continue;
                    weight *= fade((nativeHeight - 64) / 35);
                }
                fitted = Math.max(66, fitted);
            }
            if (weight <= 0) continue;
            if (feature.lakeLevel >= 0) {
                // Terrain 29: lake beds sit at least two blocks under the plane, islands and
                // shores at least on it, so the water has a whole shoreline.
                // Lakes shrink to their own deeper contours toward the crop edge, so no shore
                // follows the fade ring.
                boolean bed = elevation < feature.lakeValue - fade((1 - radial) / .55) * .3;
                fitted = bed ? feature.lakeLevel - 2 - Math.min(9, (feature.lakeValue - elevation) * relief * 1.6)
                    : Math.max(fitted, feature.lakeLevel + 1 + (elevation - feature.lakeValue) * relief * .4);
                if (weight > lakeWeight) {
                    lakeWeight = weight; lakeLevel = feature.lakeLevel; lakeWater = bed;
                    var distance = feature.template.bedDistance(LAKE_SHARE.get(feature.template.id));
                    int cx = Math.clamp((int) Math.round(gridX), 0, grid.width() - 1), cz = Math.clamp((int) Math.round(gridZ), 0, grid.height() - 1);
                    lakeReach = distance[cz * grid.width() + cx] * feature.scale;
                }
            }

            double nx0 = Math.max(0, gridX - 5), nx1 = Math.min(grid.width() - 1, gridX + 5);
            double nz0 = Math.max(0, gridZ - 5), nz1 = Math.min(grid.height() - 1, gridZ + 5);
            double surround = (grid.sample(nx0, gridZ) + grid.sample(nx1, gridZ)
                + grid.sample(gridX, nz0) + grid.sample(gridX, nz1)) * .25;
            double hollow = Math.clamp((surround - elevation) * relief * .18, 0, 1);
            totalWeight += weight;
            double change = fitted - nativeHeight;
            if(!feature.coast) {
                double limit=trueScale?relief+40:tuning.maxRelief*.70;
                change=Math.clamp(change,-limit,limit);
            }
            offset += change * weight;
            valley += hollow * weight;
            if (weight > bestWeight) {
                bestWeight = weight;
                chosen = feature.template.id;
                marine = feature.coast && weight > .25;
            }
        }
        if (totalWeight == 0 && tailCut <= 0) return Sample.NONE;
        double normalizer = Math.max(1, totalWeight);
        double blendedOffset = totalWeight == 0 ? 0 : offset / normalizer;
        double blendedValley = totalWeight == 0 ? 0 : valley / normalizer;
        if (tailCut > 0) {
            // A tail deepens the land only where the places themselves are not already in charge.
            double room = 1 - Math.min(1, totalWeight);
            blendedOffset -= tailCut * room;
            blendedValley = Math.max(blendedValley, tailValley * room);
        }
        lakeWeight = Math.min(1, lakeWeight);
        if (lakeLevel >= 0 && lakeWeight >= .34 && !(lakeWater && lakeWeight > .6)) {
            // Only ground near a lake bed needs the rim; farther out the land keeps its own blend.
            double raise = fade((lakeWeight - .34) / .1) * (1 - fade((lakeReach - 30) / 50));
            // Every dry column round the open water stands at least on the plane: no water can
            // leak out through a low blend with the native land.
            double height = nativeHeight + blendedOffset;
            // Four blocks of margin: later detail passes roughen and cut the ground by a few blocks.
            if (height < lakeLevel + 4) blendedOffset += (lakeLevel + 4 - height) * raise;
        }
        return new Sample(blendedOffset, blendedValley, chosen, marine, lakeLevel, lakeWeight, lakeWater);
    }

    /** A placed real place, for maps and tests. */
    public record Place(String id, TerrainStyle style, int x, int z, int lengthBlocks, int widthBlocks, int tails) {}
    public int cellSize() { return cell; }
    /** The place anchored in a grid cell, or null. */
    public Place placeInCell(int gx, int gz) {
        var f = featureAt(gx, gz).orElse(null);
        if (f == null) return null;
        return new Place(f.template.id, f.style, (int) f.x, (int) f.z, (int) ((f.template.width - 1) * f.scale),
            (int) ((f.template.height - 1) * f.scale), f.tails.size());
    }

    private double provinceWeight(Feature feature, List<ProvinceInfluence> influences) {
        double provinceWeight = 0;
        for (var influence : influences) {
            if (influence.province().terrain().style() == feature.style && !overridden.contains(influence.province().key())) {
                provinceWeight += influence.weight();
            }
        }
        return provinceWeight;
    }

    /**
     * How deep a valley tail cuts at this column: a trench whose floor falls gently away from the
     * place, as wide as it is deep several times over (no slots), meandering a little, ending once
     * the native ground is below its floor or after {@link #TAIL_LENGTH} blocks.
     */
    private double tailCut(Tail tail, int x, int z, double nativeHeight) {
        double rx = x - tail.x, rz = z - tail.z;
        double along = rx * tail.dirX + rz * tail.dirZ;
        if (along < -60 || along > TAIL_LENGTH) return 0;
        double across = -rx * tail.dirZ + rz * tail.dirX;
        // Meander: a slow lateral swing that grows away from the place.
        double swing = Math.sin(along / 310.0 + tail.phase) * Math.min(1, Math.max(0, along) / 400) * 70
            + Math.sin(along / 127.0 + tail.phase * 2.3) * 14;
        across -= swing;
        double floor = tail.floor - tail.fall * Math.max(0, along);
        double cut = Math.min(TAIL_MAX_CUT, nativeHeight - floor);
        if (cut <= 0) return 0;
        double half = tail.width + cut * 3.2;
        double lateral = Math.abs(across) / half;
        if (lateral >= 1) return 0;
        double profile = 1 - smooth(lateral);
        double ease = smooth((along + 60) / 160) * (1 - smooth((along - TAIL_LENGTH * .65) / (TAIL_LENGTH * .35)));
        return cut * profile * ease;
    }

    private Optional<Feature> featureAt(int gx, int gz) {
        return features.get(gx, gz, key -> {
            long hash = Hash64.mix(seed ^ key ^ ANCHOR_SALT);
            if ((hash & 7) == 0) return Optional.empty();
            double x = (gx + .30 + .40 * unit(Hash64.mix(hash + 1))) * cell;
            double z = (gz + .30 + .40 * unit(Hash64.mix(hash + 2))) * cell;
            int bx = (int) Math.round(x), bz = (int) Math.round(z);
            var influence = provinces.underlyingInfluencesAt(bx, bz).getFirst();
            var province = influence.province();
            if (influence.weight() < .64 || overridden.contains(province.key())) return Optional.empty();
            TerrainStyle style = province.terrain().style();
            Scale tuning = scale(style);
            if (tuning == null) return Optional.empty();
            var templates = RegionalTopoTemplates.forStyle(style);
            int pick = (int) Math.floorMod(Hash64.mix(hash + 3), templates.size());
            if (trueScale) pick = rotations.computeIfAbsent(style,
                s -> new TemplateRotation(seed, 0x5245474fL ^ s.ordinal(), templates.size())).index(gx, gz);
            var template = templates.get(pick);
            double angle = unit(Hash64.mix(hash + 4)) * Math.TAU;
            int longest = Math.max(template.width, template.height) - 1;
            double gridScale = trueScale ? template.cellMeters / H_METRES_PER_BLOCK
                : Math.clamp(template.cellMeters * longest * .23, 350, 1440) / longest;
            int probe = 300;
            double elevation = baseline.sample(bx, bz).preciseElevation();
            var east = baseline.sample(bx + probe, bz);
            var west = baseline.sample(bx - probe, bz);
            var north = baseline.sample(bx, bz - probe);
            var south = baseline.sample(bx, bz + probe);
            double dx = grade(east, west, probe, tuning);
            double dz = grade(south, north, probe, tuning);
            double lowest = Math.min(elevation,Math.min(Math.min(east.preciseElevation(),west.preciseElevation()),
                Math.min(north.preciseElevation(),south.preciseElevation())));
            double highest = Math.max(elevation,Math.max(Math.max(east.preciseElevation(),west.preciseElevation()),
                Math.max(north.preciseElevation(),south.preciseElevation())));
            // A mainland headland needs a native coast to join. Island groups with mostly
            // marine data can also become new islands out in the tropical ocean.
            boolean coast = isCoastalProvince(style) && lowest < 64 && template.baseMeters < 0
                && template.baseMeters + template.reliefMeters > 0
                && (highest >= 64 || style == TerrainStyle.TROPICAL_ARCHIPELAGO && template.grid().landShare() < .46);
            double cos = Math.cos(angle), sin = Math.sin(angle);
            var feature = new Feature(style, template, x, z, cos, sin, gridScale, elevation, dx, dz, coast, List.of());
            if (trueScale && !coast && lakePlaces && LAKE_SHARE.containsKey(template.id) && !nativeLakeOn(x, z, template, gridScale)) {
                // Terrain 29: one water plane for the whole place, at the level that floods its
                // lowest share. The place is laid level (no tilt) so the plane fits it everywhere.
                double value = template.waterValue(LAKE_SHARE.get(template.id));
                var probeFeature = new Feature(style, template, x, z, cos, sin, gridScale, elevation, 0, 0, false, List.of());
                int level = (int) Math.round(elevation + (value - template.grid().mean()) * relief(probeFeature));
                feature = new Feature(style, template, x, z, cos, sin, gridScale, elevation, 0, 0, false, List.of(), value, Math.max(66, level));
            }
            if (trueScale && !coast) feature = withTails(feature, hash);
            return Optional.of(feature);
        });
    }

    /**
     * Finds where a place's valleys cross its fade ring: the lowest point of the ring (the outlet)
     * and the deepest other notch well away from it (an inlet), and starts a tail at each.
     */
    private boolean nativeLakeOn(double x, double z, RegionalTopoTemplates.Template template, double scale) {
        double reach = Math.max(template.width, template.height) * scale * .5;
        for (int i = -2; i <= 2; i++) for (int k = -2; k <= 2; k++)
            if (nativeLake.test((int) Math.round(x + i * reach / 2), (int) Math.round(z + k * reach / 2))) return true;
        return false;
    }

    private Feature withTails(Feature f, long hash) {
        var grid = f.template.grid();
        int samples = 72;
        double[] ring = new double[samples];
        double mean = 0;
        for (int i = 0; i < samples; i++) {
            double a = i * Math.TAU / samples;
            ring[i] = grid.sample(gridX(f, Math.cos(a) * TAIL_RING), gridZ(f, Math.sin(a) * TAIL_RING));
            mean += ring[i] / samples;
        }
        double relief = relief(f);
        int outlet = 0;
        for (int i = 1; i < samples; i++) if (ring[i] < ring[outlet]) outlet = i;
        int inlet = -1;
        for (int i = 0; i < samples; i++) {
            int gap = Math.abs(i - outlet);
            gap = Math.min(gap, samples - gap);
            if (gap < samples / 6) continue;
            boolean notch = ring[i] <= ring[(i + 1) % samples] && ring[i] <= ring[(i + samples - 1) % samples];
            if (notch && (inlet < 0 || ring[i] < ring[inlet])) inlet = i;
        }
        var tails = new java.util.ArrayList<Tail>(2);
        addTail(tails, f, outlet, ring[outlet], mean, relief, samples, TAIL_FALL, hash);
        // An inlet valley rises gently away from the place, the way a river comes down into it.
        if (inlet >= 0 && (mean - ring[inlet]) * relief > 6)
            addTail(tails, f, inlet, ring[inlet], mean, relief, samples, -TAIL_FALL * .6, hash + 7);
        return new Feature(f.style, f.template, f.x, f.z, f.cos, f.sin, f.scale, f.elevation, f.dx, f.dz, f.coast, List.copyOf(tails), f.lakeValue, f.lakeLevel);
    }

    private void addTail(List<Tail> tails, Feature f, int index, double value, double mean, double relief,
                         int samples, double fall, long hash) {
        double depth = (mean - value) * relief;
        if (depth < 4) return;
        double a = index * Math.TAU / samples;
        double gx = gridX(f, Math.cos(a) * TAIL_RING), gz = gridZ(f, Math.sin(a) * TAIL_RING);
        double u = (gx - (f.template.width - 1) * .5) * f.scale, v = (gz - (f.template.height - 1) * .5) * f.scale;
        double wx = u * f.cos - v * f.sin, wz = u * f.sin + v * f.cos;
        double length = Math.hypot(wx, wz);
        if (length < 1) return;
        // The place's own height at the ring, blended the way sampleAt blends it there.
        int px = (int) Math.round(f.x + wx), pz = (int) Math.round(f.z + wz);
        double nativeThere = baseline.sample(px, pz).preciseElevation();
        double fitted = f.elevation + f.dx * wx + f.dz * wz + (value - f.template.grid().mean()) * relief;
        double ringWeight = fade((1 - TAIL_RING * 1.11) / .69);
        double floor = nativeThere + ringWeight * (fitted - nativeThere);
        if (isCoastalProvince(f.style)) floor = Math.max(66, floor);
        double width = Math.clamp(depth * 1.4, 18, 70);
        double phase = unit(Hash64.mix(hash + 11)) * Math.TAU;
        tails.add(new Tail(f.x + wx, f.z + wz, wx / length, wz / length, floor, fall, width, phase));
    }

    private static double gridX(Feature f, double normalized) { return (normalized + 1) * .5 * (f.template.width - 1); }
    private static double gridZ(Feature f, double normalized) { return (normalized + 1) * .5 * (f.template.height - 1); }

    private double relief(Feature feature) {
        Scale tuning = scale(feature.style);
        // Terrain 22 keeps the real relief (a sanity cap only), like the mountain ranges.
        if (trueScale) return Math.min(360, feature.template.reliefMeters / V_METRES_PER_BLOCK);
        return Math.min(tuning.maxRelief, feature.template.reliefMeters * metersToHeight(tuning));
    }

    private double metersToHeight(Scale tuning) { return trueScale ? 1 / V_METRES_PER_BLOCK : tuning.metersToHeight; }

    private static double grade(TerrainSample east, TerrainSample west, int probe, Scale tuning) {
        return Math.clamp((east.preciseElevation() - west.preciseElevation()) / (2 * probe), -tuning.maxGrade, tuning.maxGrade);
    }

    private static final Scale NORTHERN = new Scale(104, .38, .075);
    private static final Scale TROPICAL = new Scale(175, .40, .09);
    private static final Scale PLAINS = new Scale(38, .31, .035);
    private static final Scale RAINFOREST = new Scale(122, .38, .08);
    private static final Scale APPALACHIANS = new Scale(155, .42, .09);
    private static final Scale PLATEAU = new Scale(160, .41, .09);

    private static boolean isCoastalProvince(TerrainStyle style) {
        return style == TerrainStyle.TROPICAL_ARCHIPELAGO || style == TerrainStyle.ANCIENT_RAINFOREST;
    }

    private static Scale scale(TerrainStyle style) {
        return switch (style) {
            case NORTHERN_FOREST -> NORTHERN;
            case TROPICAL_ARCHIPELAGO -> TROPICAL;
            case MEADOW_PLAINS -> PLAINS;
            case ANCIENT_RAINFOREST -> RAINFOREST;
            case APPALACHIAN_HIGHLANDS -> APPALACHIANS;
            case HIGH_PLATEAU -> PLATEAU;
            default -> null;
        };
    }

    private static double fade(double x) {
        double t = Math.clamp(x, 0, 1);
        return t * t * t * (10 + t * (-15 + 6 * t));
    }

    private static double smooth(double t) { t = Math.clamp(t, 0, 1); return t * t * (3 - 2 * t); }

    private static double unit(long hash) { return (hash >>> 11) * 0x1.0p-53; }
}
