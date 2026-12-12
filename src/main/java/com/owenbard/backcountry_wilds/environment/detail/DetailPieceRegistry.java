package com.owenbard.backcountry_wilds.environment.detail;

import com.google.gson.*;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static com.owenbard.backcountry_wilds.environment.detail.DetailPiece.*;

/** Packaged JSON proof library. Authoring new compositions requires no placement code. */
public final class DetailPieceRegistry {
    public record Profile(String province, Map<Category, Double> categories, double density, Material ground) {
        public Profile { categories = Map.copyOf(categories); }
    }
    private final List<DetailPiece> pieces;
    private final Map<String, Profile> profiles;
    public DetailPieceRegistry(List<DetailPiece> pieces, Map<String, Profile> profiles) {
        this.pieces = List.copyOf(pieces); this.profiles = Map.copyOf(profiles);
        var ids = new HashSet<String>();
        for (var piece : pieces) if (!ids.add(piece.id())) throw new IllegalArgumentException("Duplicate piece " + piece.id());
        if (pieces.isEmpty() || profiles.isEmpty() || profiles.entrySet().stream().anyMatch(e->!e.getKey().equals(e.getValue().province())))
            throw new IllegalArgumentException("Detail library needs pieces and matching named province profiles");
        for (var profile : profiles.values()) {
            if (!Double.isFinite(profile.density()) || profile.density() <= 0 || profile.density() > 1 || profile.categories().values().stream().anyMatch(v -> v < 0 || !Double.isFinite(v)))
                throw new IllegalArgumentException("Invalid profile " + profile.province());
            for (var category : profile.categories().keySet()) if (pieces.stream().noneMatch(p -> p.category() == category))
                throw new IllegalArgumentException("Empty detail pool " + category);
        }
    }
    public List<DetailPiece> pieces() { return pieces; }
    public Map<String, Profile> profiles() { return profiles; }
    public double poolWeight(DetailPiece piece, Map<String, Double> weights) {
        return weights.entrySet().stream().mapToDouble(e -> {
            var profile = profiles.get(e.getKey());
            double compatibility=piece.provinceAffinities().isEmpty()?1:piece.provinceAffinities().getOrDefault(e.getKey(),0.0);
            return profile == null ? 0 : e.getValue() * profile.categories().getOrDefault(piece.category(), 0.0)*compatibility;
        }).sum();
    }
    private static JsonObject resource(String name) {
        var input = DetailPieceRegistry.class.getResourceAsStream("/data/backcountry_wilds/environment_detail/" + name + ".json");
        if (input == null) throw new IllegalStateException("Missing detail resource " + name);
        try (var reader = new InputStreamReader(input, StandardCharsets.UTF_8)) { return JsonParser.parseReader(reader).getAsJsonObject(); }
        catch (java.io.IOException exception) { throw new IllegalStateException(exception); }
    }
    private static Range range(JsonObject rules, String name) {
        var a = rules.getAsJsonArray(name); return new Range(a.get(0).getAsDouble(), a.get(1).getAsDouble());
    }
    public static DetailPieceRegistry load() {
        var pieces = new ArrayList<DetailPiece>();
        for(String file:List.of("library","refinements","ancient"))for (var entry : resource(file).getAsJsonArray("pieces")) {
            var p = entry.getAsJsonObject(); var r = p.getAsJsonObject("rules"); var components = new ArrayList<Component>();
            for (var value : p.getAsJsonArray("components")) {
                var c = value.getAsJsonObject(); var o = c.getAsJsonArray("offset"); var size = c.getAsJsonArray("size");
                components.add(new Component(o.get(0).getAsInt(), o.get(1).getAsInt(), o.get(2).getAsInt(), size.get(0).getAsInt(), size.get(1).getAsInt(), size.get(2).getAsInt(),
                    Shape.valueOf(c.get("shape").getAsString()), Material.valueOf(c.get("material").getAsString()), c.get("optional").getAsDouble(), c.get("roughness").getAsDouble()));
            }
            var burial = p.getAsJsonArray("burial");
            var affinities=new LinkedHashMap<String,Double>();
            if(p.has("provinces"))p.getAsJsonObject("provinces").entrySet().forEach(e->affinities.put(e.getKey(),e.getValue().getAsDouble()));
            pieces.add(new DetailPiece(p.get("id").getAsString(), Category.valueOf(p.get("category").getAsString()), Scale.valueOf(p.get("scale").getAsString()),
                Anchor.valueOf(p.get("anchor").getAsString()), Conformity.valueOf(p.get("conformity").getAsString()), p.get("mirror").getAsBoolean(),
                p.get("weight").getAsDouble(), p.get("rarity").getAsDouble(), p.get("spacing").getAsInt(), burial.get(0).getAsInt(), burial.get(1).getAsInt(),
                new Rules(range(r,"elevation"), range(r,"slope"), range(r,"curvature"), range(r,"moisture"), range(r,"erosion"), range(r,"exposure"), range(r,"forest"),
                    r.get("minimumDrainage").getAsDouble(), r.get("minimumBank").getAsDouble(), r.get("requiresWater").getAsBoolean(), r.get("requiresVegetation").getAsBoolean(),
                    r.has("requiresCliffUpslope")&&r.get("requiresCliffUpslope").getAsBoolean()), components,affinities));
        }
        var profiles = new LinkedHashMap<String, Profile>();
        for (var entry : resource("profiles").getAsJsonArray("profiles")) {
            var p = entry.getAsJsonObject(); var categories = new EnumMap<Category,Double>(Category.class);
            p.getAsJsonObject("categories").entrySet().forEach(e -> categories.put(Category.valueOf(e.getKey()),e.getValue().getAsDouble()));
            var id = p.get("province").getAsString();
            if (profiles.put(id,new Profile(id,categories,p.get("density").getAsDouble(),Material.valueOf(p.get("ground").getAsString()))) != null)
                throw new IllegalArgumentException("Duplicate profile " + id);
        }
        return new DetailPieceRegistry(pieces,profiles);
    }
}
