package com.owenbard.backcountry_wilds.environment.detail;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import com.owenbard.backcountry_wilds.core.noise.Hash64;

/** Immutable, validated authoring vocabulary. Every footprint is bounded before placement. */
public record DetailPiece(String id, Category category, Scale scale, Anchor anchor,
                          Conformity conformity, boolean mirror, double weight, double rarity,
                          int minimumSpacing, int minBurial, int maxBurial, Rules rules,
                          List<Component> components, Map<String,Double> provinceAffinities) {
    /** Compatibility constructor for external diagnostics and existing authored definitions. */
    public DetailPiece(String id,Category category,Scale scale,Anchor anchor,Conformity conformity,boolean mirror,double weight,double rarity,
        int minimumSpacing,int minBurial,int maxBurial,Rules rules,List<Component> components) {
        this(id,category,scale,anchor,conformity,mirror,weight,rarity,minimumSpacing,minBurial,maxBurial,rules,components,Map.of());
    }
    public enum Category { BOULDER, OUTCROP, DEADWOOD, FOREST_FLOOR, UNDERSTORY, TALUS, ALPINE, RIPARIAN }
    public enum Scale { MICRO, SMALL, MEDIUM, LARGE }
    public enum Anchor { SURFACE, FOREST_FLOOR, SLOPE, CLIFF_BASE, RIDGE, VALLEY, STREAM_BANK, ALPINE_SLOPE }
    public enum Conformity { LIGHT, MODERATE, STRONG }
    public enum Material { ROCK, MOSS_ROCK, GRAVEL, SOIL, MOSS, LOG, FERN, SHRUB, LITTER }
    public enum Shape { BLOCK, ANGULAR, ROUNDED, LEDGE, LOG, PATCH }
    public record Range(double min, double max) {
        public Range { if (!Double.isFinite(min) || !Double.isFinite(max) || min > max) throw new IllegalArgumentException("Invalid range"); }
        public boolean contains(double value) { return value >= min && value <= max; }
    }
    public record Rules(Range elevation, Range slope, Range curvature, Range moisture, Range erosion,
                        Range exposure, Range forest, double minimumDrainage, double minimumBank,
                        boolean requiresWater, boolean requiresVegetation, boolean requiresCliffUpslope) {
        public Rules(Range elevation,Range slope,Range curvature,Range moisture,Range erosion,Range exposure,Range forest,double minimumDrainage,
                     double minimumBank,boolean requiresWater,boolean requiresVegetation) {
            this(elevation,slope,curvature,moisture,erosion,exposure,forest,minimumDrainage,minimumBank,requiresWater,requiresVegetation,false);
        }
        public Rules {
            Objects.requireNonNull(elevation);Objects.requireNonNull(slope);Objects.requireNonNull(curvature);
            Objects.requireNonNull(moisture);Objects.requireNonNull(erosion);Objects.requireNonNull(exposure);Objects.requireNonNull(forest);
            if(!Double.isFinite(minimumDrainage)||minimumDrainage<0||!Double.isFinite(minimumBank)||minimumBank<0||minimumBank>1)
                throw new IllegalArgumentException("Invalid hydrology suitability");
        }
    }
    public record Component(int x, int y, int z, int rx, int height, int rz, Shape shape,
                            Material material, double optional, double roughness) {
        public Component {
            Objects.requireNonNull(shape);Objects.requireNonNull(material);
            if (rx < 0 || rz < 0 || height < 1 || height > 12 || optional < 0 || optional > 1
                || !Double.isFinite(optional) || !Double.isFinite(roughness)
                || roughness < 0 || roughness > .4 || (shape==Shape.LOG)!=(material==Material.LOG)) throw new IllegalArgumentException("Invalid component");
        }
    }
    public DetailPiece {
        Objects.requireNonNull(category);Objects.requireNonNull(scale);Objects.requireNonNull(anchor);Objects.requireNonNull(conformity);Objects.requireNonNull(rules);
        components = List.copyOf(components);
        provinceAffinities = Map.copyOf(provinceAffinities);
        if(provinceAffinities.values().stream().anyMatch(v->!Double.isFinite(v)||v<0))throw new IllegalArgumentException("Invalid province affinity");
        if (id == null || !id.matches("[a-z0-9_]+") || components.isEmpty() || components.size() > 24
            || !Double.isFinite(weight) || !Double.isFinite(rarity) || weight <= 0 || rarity < 0 || rarity > 1 || minimumSpacing < 6 || minimumSpacing > 96
            || minBurial < 0 || maxBurial > 4 || minBurial > maxBurial) throw new IllegalArgumentException("Invalid piece: " + id);
        for (Component c : components)
            if (Math.max(Math.abs(c.x()) + c.rx(), Math.abs(c.z()) + c.rz()) > 48 || Math.abs(c.y()) > 6)
                throw new IllegalArgumentException("Unbounded detail footprint: " + id);
    }
    /** Rotation never changes this conservative horizontal reach. */
    public int reach() { return components.stream().mapToInt(c -> Math.max(Math.abs(c.x()) + c.rx(), Math.abs(c.z()) + c.rz())).max().orElse(0); }
    public boolean liveCover() { return rules.requiresVegetation(); }
    public static double provinceWeight(Map<String, Double> weights, Map<String, Double> pool) {
        return weights.entrySet().stream().mapToDouble(e -> e.getValue() * pool.getOrDefault(e.getKey(), 0.0)).sum();
    }
    public static String weightedProvince(Map<String,Double> weights,long salt) {
        var sorted=weights.entrySet().stream().sorted(Map.Entry.comparingByKey()).toList();
        if(sorted.isEmpty())throw new IllegalArgumentException("Empty province palette");
        double total=sorted.stream().mapToDouble(Map.Entry::getValue).sum();double choice=DetailCandidatePlanner.unit(Hash64.mix(salt+0x50414c45545445L))*total;
        for(var entry:sorted){choice-=entry.getValue();if(choice<=0)return entry.getKey();}
        return sorted.getLast().getKey();
    }
}
