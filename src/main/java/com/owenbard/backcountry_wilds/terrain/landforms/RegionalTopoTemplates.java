package com.owenbard.backcountry_wilds.terrain.landforms;

import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.zip.GZIPInputStream;

/** Frozen terrain-21 catalog. Decode only grids selected by the active world. */
final class RegionalTopoTemplates {
    private static final String ROOT = "/backcountry_wilds_topography/regional21/";

    static final class Template {
        final String id;
        final int width, height;
        final double cellMeters, reliefMeters, baseMeters;
        private final String resource;
        private volatile Grid grid;

        private Template(String directory, String[] columns) {
            id = columns[0];
            width = Integer.parseInt(columns[1]);
            height = Integer.parseInt(columns[2]);
            cellMeters = Double.parseDouble(columns[3]);
            reliefMeters = Double.parseDouble(columns[4]);
            baseMeters = Double.parseDouble(columns[5]);
            double axis = Double.parseDouble(columns[6]);
            if (!id.matches("[a-z0-9_]+") || width < 3 || height < 3 || width > 1024 || height > 1024
                || !Double.isFinite(cellMeters) || cellMeters <= 0 || !Double.isFinite(reliefMeters) || reliefMeters <= 0
                || !Double.isFinite(baseMeters) || !Double.isFinite(axis) || columns[7].isBlank()) {
                throw new IllegalArgumentException("Invalid regional topography metadata for " + id);
            }
            resource = directory + id + ".bct";
        }

        private volatile double waterShare=-1,waterValue;
        /** Terrain 29: the normalised elevation below which the given share of the crop lies. */
        double waterValue(double share) {
            if (waterShare == share) return waterValue;
            synchronized (this) {
                var v = grid().values().clone();java.util.Arrays.sort(v);
                waterValue = v[Math.clamp((int) (share * v.length), 0, v.length - 1)] / 65535.0;waterShare = share;
                return waterValue;
            }
        }

        private volatile float[] bedDistance;
        /** Terrain 29: grid-cell distance from each cell to the nearest lake bed cell (two-pass chamfer). */
        float[] bedDistance(double share) {
            float[] current = bedDistance;
            if (current != null) return current;
            synchronized (this) {
                if (bedDistance != null) return bedDistance;
                var g = grid();int w = g.width(), h = g.height();double value = waterValue(share) * 65535;
                var d = new float[w * h];
                for (int i = 0; i < d.length; i++) d[i] = g.values()[i] < value ? 0 : 1e6f;
                float diag = 1.4142f;
                for (int z = 0; z < h; z++) for (int x = 0; x < w; x++) {int i = z * w + x;
                    if (x > 0) d[i] = Math.min(d[i], d[i - 1] + 1);
                    if (z > 0) { d[i] = Math.min(d[i], d[i - w] + 1);
                        if (x > 0) d[i] = Math.min(d[i], d[i - w - 1] + diag);
                        if (x < w - 1) d[i] = Math.min(d[i], d[i - w + 1] + diag); } }
                for (int z = h - 1; z >= 0; z--) for (int x = w - 1; x >= 0; x--) {int i = z * w + x;
                    if (x < w - 1) d[i] = Math.min(d[i], d[i + 1] + 1);
                    if (z < h - 1) { d[i] = Math.min(d[i], d[i + w] + 1);
                        if (x < w - 1) d[i] = Math.min(d[i], d[i + w + 1] + diag);
                        if (x > 0) d[i] = Math.min(d[i], d[i + w - 1] + diag); } }
                bedDistance = d;return d;
            }
        }

        Grid grid() {
            Grid current = grid;
            if (current != null) return current;
            synchronized (this) {
                if (grid == null) grid = decode();
                return grid;
            }
        }

        private Grid decode() {
            try (var input = new DataInputStream(new GZIPInputStream(open(resource)))) {
                if (input.readInt() != 0x42435452 || input.readUnsignedShort() != 1
                    || input.readUnsignedShort() != width || input.readUnsignedShort() != height
                    || !near(input.readFloat(), cellMeters) || !near(input.readFloat(), reliefMeters)) {
                    throw new IOException("BCT header does not match its index");
                }
                var values = new char[width * height];
                long total = 0;
                int land = 0;
                double aboveSea = (.20 - baseMeters) / reliefMeters * 65535;
                for (int i = 0; i < values.length; i++) {
                    values[i] = (char) input.readUnsignedShort();
                    total += values[i];
                    if (values[i] > aboveSea) land++;
                }
                if (input.read() != -1) throw new IOException("Trailing elevation values");
                return new Grid(values, total / (65535.0 * values.length), width, height, land / (double) values.length);
            } catch (IOException e) {
                throw new IllegalStateException("Cannot decode regional elevations " + resource, e);
            }
        }
    }

    // Bilinear sampling preserves bounded, signed elevations when paired with the index datum.
    record Grid(char[] values, double mean, int width, int height, double landShare) {
        double sample(double x, double z) {
            int x0 = Math.min((int) x, width - 2), z0 = Math.min((int) z, height - 2);
            double u = x - x0, v = z - z0;
            int at = z0 * width + x0;
            double a = Math.fma(values[at + 1] - values[at], u, values[at]);
            double b = Math.fma(values[at + width + 1] - values[at + width], u, values[at + width]);
            return Math.fma(b - a, v, a) / 65535.0;
        }
    }

    private RegionalTopoTemplates() {}

    static List<Template> forStyle(TerrainStyle style) {
        return switch (style) {
            case NORTHERN_FOREST -> Northern.SET;
            case TROPICAL_ARCHIPELAGO -> Tropical.SET;
            case MEADOW_PLAINS -> Plains.SET;
            case ANCIENT_RAINFOREST -> Rainforest.SET;
            case APPALACHIAN_HIGHLANDS -> Appalachian.SET;
            case HIGH_PLATEAU -> Plateau.SET;
            default -> List.of();
        };
    }

    private static final class Northern { private static final List<Template> SET = load("great_northern_forest"); }
    private static final class Tropical { private static final List<Template> SET = load("tropical_archipelago"); }
    private static final class Plains { private static final List<Template> SET = load("meadow_plains"); }
    private static final class Rainforest { private static final List<Template> SET = load("ancient_rainforest"); }
    private static final class Appalachian { private static final List<Template> SET = load("appalachian_highlands"); }
    private static final class Plateau { private static final List<Template> SET = load("high_plateau"); }

    private static List<Template> load(String set) {
        String directory = ROOT + set + "/";
        var templates = new ArrayList<Template>();
        var ids = new HashSet<String>();
        try (var reader = new BufferedReader(new InputStreamReader(open(directory + "index.txt"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.strip();
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] columns = line.split("\\s+", 8);
                if (columns.length != 8 || !ids.add(columns[0])) throw new IOException("Invalid or duplicate index row: " + line);
                templates.add(new Template(directory, columns));
            }
            if (templates.isEmpty()) throw new IOException("Index contains no templates");
            return List.copyOf(templates);
        } catch (IOException | IllegalArgumentException e) {
            throw new IllegalStateException("Cannot load regional elevation index " + set, e);
        }
    }

    private static boolean near(double value, double expected) {
        return Double.isFinite(value) && Math.abs(value - expected) <= Math.max(.002, Math.abs(expected) * .0001);
    }

    private static InputStream open(String resource) throws IOException {
        var stream = RegionalTopoTemplates.class.getResourceAsStream(resource);
        if (stream == null) throw new IOException("Missing resource " + resource);
        return stream;
    }
}
