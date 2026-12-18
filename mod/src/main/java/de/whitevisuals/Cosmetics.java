package de.whitevisuals;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Cosmetics der Website (Flügel, Hüte, Rucksäcke, Gesichter, Gegenstand) als Voxel-Modelle am eigenen Spieler.
 * Daten: assets/whitevisuals/cosmetics.json, erzeugt von tools/cosmetics.js aus js/models.js und js/cosmetics.js.
 * Nur bei dir sichtbar, wie der Umhang: andere sehen sie erst mit dem WhiteVisuals-Server.
 */
public final class Cosmetics {
    private static final Identifier WHITE = Identifier.of("whitevisuals", "textures/effect/white.png");
    /** Flächen eines Modells: je Fläche 4 Ecken (12 Werte), Normale (3) und Farbe; bei Blockmodellen zusätzlich
     *  Texturkoordinaten (8 je Fläche, 0…1) und die eigene Textur */
    record Mesh(float[] corners, float[] normals, int[] colors, float[] uvs, Identifier texture) {
        Mesh(float[] corners, float[] normals, int[] colors) {
            this(corners, normals, colors, null, null);
        }
    }

    private static JsonObject data;
    private static final Map<String, Mesh> MESHES = new HashMap<>();

    private Cosmetics() {}

    private static JsonObject data() {
        if (data == null) {
            try (var stream = Cosmetics.class.getResourceAsStream("/assets/whitevisuals/cosmetics.json")) {
                data = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (Exception error) {
                data = new JsonObject();
            }
        }
        return data;
    }

    /** Liste aus der Datei, z. B. „dances“ oder „moods“ */
    static List<String> names(String list) {
        List<String> result = new ArrayList<>();
        if (data().has(list)) for (var entry : data().getAsJsonArray(list)) result.add(entry.getAsString());
        return result;
    }

    /* ---------- Modelle bauen ---------- */

    // Würfelseiten: Normale und 4 Ecken (0/1 je Achse)
    private static final int[][] DIRS = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    private static final float[][][] FACES = {
        {{1, 0, 0}, {1, 1, 0}, {1, 1, 1}, {1, 0, 1}}, {{0, 0, 1}, {0, 1, 1}, {0, 1, 0}, {0, 0, 0}},
        {{0, 1, 0}, {0, 1, 1}, {1, 1, 1}, {1, 1, 0}}, {{0, 0, 1}, {0, 0, 0}, {1, 0, 0}, {1, 0, 1}},
        {{1, 0, 1}, {1, 1, 1}, {0, 1, 1}, {0, 0, 1}}, {{0, 0, 0}, {0, 1, 0}, {1, 1, 0}, {1, 0, 0}}};

    private static final class Builder {
        final List<Float> corners = new ArrayList<>(), normals = new ArrayList<>();
        final List<Integer> colors = new ArrayList<>();

        /** Seite dir eines Quaders ab (x, y, z) mit Größe (w, h, d) */
        void face(int dir, float x, float y, float z, float w, float h, float d, int rgb) {
            for (float[] c : FACES[dir]) {
                corners.add(x + c[0] * w);
                corners.add(y + c[1] * h);
                corners.add(z + c[2] * d);
            }
            for (int n : DIRS[dir]) normals.add((float) n);
            // leichte Schattierung wie auf der Website: oben heller, unten dunkler
            float shade = dir == 2 ? 1f : dir == 3 ? 0.62f : dir < 2 ? 0.84f : 0.92f;
            colors.add(Ui.mix(0, rgb, shade));
        }

        Mesh build() {
            float[] c = new float[corners.size()], n = new float[normals.size()];
            for (int i = 0; i < c.length; i++) c[i] = corners.get(i);
            for (int i = 0; i < n.length; i++) n[i] = normals.get(i);
            return new Mesh(c, n, colors.stream().mapToInt(Integer::intValue).toArray());
        }
    }

    /** Blockmodell mit gemalter Textur (js/rigs.js), sonst null. Die Textur wird beim ersten Zeichnen beim Spiel angemeldet. */
    private static Mesh rig(String id) {
        JsonObject all = data().getAsJsonObject("rigs");
        if (all == null || !all.has(id)) return null;
        JsonObject r = all.getAsJsonObject(id);
        int w = r.get("w").getAsInt(), h = r.get("h").getAsInt();
        byte[] px = java.util.Base64.getDecoder().decode(r.get("px").getAsString());
        Identifier texture = Identifier.of("whitevisuals", "textures/rig/" + id + ".png");
        var image = new net.minecraft.client.texture.NativeImageBackedTexture(() -> "whitevisuals rig " + id, w, h, false);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int i = (y * w + x) * 4;
            image.getImage().setColorArgb(x, y, (px[i + 3] & 0xFF) << 24 | (px[i] & 0xFF) << 16 | (px[i + 1] & 0xFF) << 8 | (px[i + 2] & 0xFF));
        }
        image.upload();
        MinecraftClient.getInstance().getTextureManager().registerTexture(texture, image);
        JsonArray q = r.getAsJsonArray("q");
        int faces = q.size() / 19;
        float[] corners = new float[faces * 12], normals = new float[faces * 3], uvs = new float[faces * 8];
        int[] colors = new int[faces];
        for (int f = 0; f < faces; f++) {
            int o = f * 19;
            for (int k = 0; k < 12; k++) corners[f * 12 + k] = q.get(o + k).getAsFloat();
            for (int k = 0; k < 3; k++) normals[f * 3 + k] = q.get(o + 12 + k).getAsFloat();
            float u = q.get(o + 15).getAsFloat(), v = q.get(o + 16).getAsFloat(), uw = q.get(o + 17).getAsFloat(), vh = q.get(o + 18).getAsFloat();
            float e = 0.02f; // Abstand zum Rand der Fläche gegen Farbsäume, wie auf der Website
            float u0 = (u + e) / w, u1 = (u + uw - e) / w, v0 = (v + e) / h, v1 = (v + vh - e) / h;
            float[] corner = {u0, v0, u1, v0, u1, v1, u0, v1}; // oben links, oben rechts, unten rechts, unten links
            System.arraycopy(corner, 0, uvs, f * 8, 8);
            colors[f] = 0xFFFFFF;
        }
        return new Mesh(corners, normals, colors, uvs, texture);
    }

    /** Voxel-Modell (Hut, Rucksack, Gesicht, Symbol): nur Seiten ohne Nachbarn, Einheit = halber Skin-Pixel */
    static Mesh voxels(String id) {
        return MESHES.computeIfAbsent("v:" + id, key -> {
            Mesh model = smooth(id);
            if (model != null) return model;
            Mesh rigged = rig(id);
            if (rigged != null) return rigged;
            JsonObject all = data().getAsJsonObject("voxels");
            Map<Long, Integer> cells = new HashMap<>();
            if (all != null && all.has(id)) {
                JsonArray flat = all.getAsJsonArray(id);
                for (int i = 0; i + 3 < flat.size(); i += 4) cells.put(pack(flat.get(i).getAsInt(), flat.get(i + 1).getAsInt(), flat.get(i + 2).getAsInt()), flat.get(i + 3).getAsInt());
            } else if (!builtin(id, cells)) {
                return null;
            }
            Builder builder = new Builder();
            greedy(cells, builder);
            return builder.build();
        });
    }

    /**
     * Sichtbare Seiten der Würfel, gleichfarbige Nachbarn in derselben Ebene zu Rechtecken zusammengefasst (Greedy-Meshing):
     * sieht genau gleich aus, hat aber nur einen Bruchteil der Flächen (spart Zeit beim Zeichnen in jedem Bild).
     */
    static void greedy(Map<Long, Integer> cells, Builder builder) {
        for (int dir = 0; dir < 6; dir++) {
            int axis = dir / 2, ua = axis == 0 ? 1 : 0, va = axis == 2 ? 1 : 2; // Normalen-Achse und die zwei Achsen der Ebene
            // je Ebene (Lage auf der Normalen-Achse): sichtbare Zellen mit Farbe
            Map<Integer, Map<Long, Integer>> planes = new HashMap<>();
            for (var cell : cells.entrySet()) {
                int[] c = unpack(cell.getKey());
                if (cells.containsKey(pack(c[0] + DIRS[dir][0], c[1] + DIRS[dir][1], c[2] + DIRS[dir][2]))) continue;
                planes.computeIfAbsent(c[axis], k -> new HashMap<>()).put(pack2(c[ua], c[va]), cell.getValue());
            }
            for (var plane : planes.entrySet()) {
                Map<Long, Integer> left = plane.getValue();
                List<Long> order = new ArrayList<>(left.keySet());
                order.sort(null);
                for (long key : order) {
                    Integer rgb = left.get(key);
                    if (rgb == null) continue;
                    int u = (int) (key >> 32) - (1 << 20), v = (int) (key & 0xFFFFFFFFL) - (1 << 20);
                    int w = 1, h = 1;
                    while (rgb.equals(left.get(pack2(u, v + h)))) h++; // zuerst entlang v (gleiche Reihenfolge wie die Sortierung)
                    grow:
                    while (true) {
                        for (int k = 0; k < h; k++) if (!rgb.equals(left.get(pack2(u + w, v + k)))) break grow;
                        w++;
                    }
                    for (int a = 0; a < w; a++) for (int k = 0; k < h; k++) left.remove(pack2(u + a, v + k));
                    float[] o = new float[3], size = {1, 1, 1};
                    o[axis] = plane.getKey();
                    o[ua] = u;
                    o[va] = v;
                    size[ua] = w;
                    size[va] = h;
                    builder.face(dir, o[0], o[1], o[2], size[0], size[1], size[2], rgb);
                }
            }
        }
    }

    private static long pack2(int u, int v) {
        return ((long) (u + (1 << 20)) << 32) | ((v + (1 << 20)) & 0xFFFFFFFFL);
    }

    private static int[] unpack(long key) {
        return new int[] {(int) (key >> 40) - 512, (int) ((key >> 20) & 0xFFFFF) - 512, (int) (key & 0xFFFFF) - 512};
    }

    /* ---------- Eigene Modelle (nicht aus dem Shop): Kopfbedeckungen und Haustiere ---------- */

    private static void box(Map<Long, Integer> cells, int x0, int y0, int z0, int x1, int y1, int z1, int rgb) {
        for (int x = x0; x < x1; x++) for (int y = y0; y < y1; y++) for (int z = z0; z < z1; z++) cells.put(pack(x, y, z), rgb);
    }

    /** Ohren: je Seite eine spitz zulaufende Platte auf dem Kopf (Einheit halbe Skin-Pixel, Kopf −8…8) */
    private static void ears(Map<Long, Integer> cells, int height, int outer, int inner, int tip) {
        for (int side = -1; side <= 1; side += 2) {
            for (int k = 0; k < height; k++) {
                int half = Math.max(0, 3 - k * 3 / height), cx = side * 5;
                for (int x = cx - half; x <= cx + half; x++) {
                    int rgb = k >= height - 2 && tip != 0 ? tip : outer;
                    cells.put(pack(x, 8 + k, 0), rgb);
                    cells.put(pack(x, 8 + k, -1), rgb);
                    if (Math.abs(x - cx) < half && k < height - 2) cells.put(pack(x, 8 + k, 1), inner); // Innenseite vorne
                }
            }
        }
    }

    /** Farben eines Headsets: Bügel, Muscheln, Polster, Leuchtakzent; Mikrofon ja/nein */
    private record Headset(int band, int cup, int cushion, int accent, boolean mic) {}

    private static final Map<String, Headset> HEADSETS = Map.of(
        "headset_studio", new Headset(0x1C1C22, 0x2A2A32, 0x111114, 0xC8CCD8, false),
        "headset_neon", new Headset(0x15151C, 0x1E1E28, 0x0E0E14, 0x4FE3FF, false),
        "headset_gamer", new Headset(0x121214, 0x1A1A1E, 0x0C0C0E, 0xFF3B50, true),
        "headset_aurora", new Headset(0xEDEDF2, 0xDCDCE6, 0xB8B8C8, 0x8F7BFF, false),
        "headset_mono", new Headset(0xF4F4F4, 0x0E0E10, 0x1C1C20, 0xFFFFFF, true));

    /** Leuchtfarbe eines Headsets (für die Partikel), 0 = kein Headset */
    static int headsetAccent(String id) {
        Headset kind = id == null ? null : HEADSETS.get(id);
        return kind == null ? 0 : kind.accent();
    }

    /**
     * Headset (Einheit halbe Skin-Pixel, Kopf −8…8): Bügel über dem Helm (außerhalb ±10), Muscheln an den Ohren,
     * Polster zum Kopf hin, Mikrofonarm am linken Ohr. Leuchtringe als eigenes Modell „…_glow“ (volle Helligkeit).
     */
    private static void headset(Headset kind, boolean glow, Map<Long, Integer> cells) {
        if (glow) {
            for (int side = -1; side <= 1; side += 2) {
                int x = side < 0 ? -16 : 15;
                for (int y = -6; y <= 1; y++) for (int z = -4; z <= 3; z++) {
                    boolean ring = y == -6 || y == 1 || z == -4 || z == 3;
                    if (ring) cells.put(pack(x, y, z), kind.accent());
                }
            }
            if (kind.mic()) box(cells, -11, -7, 10, -8, -5, 12, kind.accent()); // Mikrofon-Spitze
            return;
        }
        box(cells, -9, 11, -2, 9, 12, 2, kind.band());              // Bügel oben
        box(cells, -11, 9, -2, -9, 11, 2, kind.band());             // Ecken
        box(cells, 9, 9, -2, 11, 11, 2, kind.band());
        box(cells, -12, 3, -1, -10, 9, 1, kind.band());             // Seiten nach unten
        box(cells, 10, 3, -1, 12, 9, 1, kind.band());
        box(cells, -15, -6, -4, -12, 2, 4, kind.cup());             // Muscheln
        box(cells, 12, -6, -4, 15, 2, 4, kind.cup());
        box(cells, -12, -5, -3, -10, 1, 3, kind.cushion());         // Polster
        box(cells, 10, -5, -3, 12, 1, 3, kind.cushion());
        box(cells, -16, -5, -3, -15, 1, 3, Ui.mix(kind.cup(), 0, 0.3f)); // Deckel außen (Ring leuchtet darum)
        box(cells, 15, -5, -3, 16, 1, 3, Ui.mix(kind.cup(), 0, 0.3f));
        if (kind.mic()) {
            box(cells, -13, -5, 4, -12, -4, 9, kind.band());        // Arm nach vorn
            box(cells, -12, -6, 8, -11, -5, 11, kind.band());
        }
    }

    /** Eingebaute Modelle; false = unbekannt */
    private static boolean builtin(String id, Map<Long, Integer> cells) {
        Headset headset = HEADSETS.get(id.endsWith("_glow") ? id.substring(0, id.length() - 5) : id);
        if (headset != null) {
            headset(headset, id.endsWith("_glow"), cells);
            return true;
        }
        switch (id) {
            case "catears" -> ears(cells, 5, 0x34343A, 0xFF9FB5, 0);
            case "foxears" -> ears(cells, 7, 0xE0782A, 0xF3E3D0, 0x2B1A10);
            case "bandana" -> {
                // Ring außerhalb von Haar-Schicht (±9) und Helm (±10), sonst verdecken sie das Tuch
                for (int x = -11; x < 11; x++) for (int z = -11; z < 11; z++) for (int y = 3; y < 7; y++) {
                    if (x != -11 && x != 10 && z != -11 && z != 10) continue;
                    cells.put(pack(x, y, z), Math.floorMod(x + 2 * y + z, 6) == 0 ? 0xF4F4F4 : 0xD92C3A);
                }
                box(cells, -2, 3, -14, 2, 7, -11, 0xB5202C); // Knoten hinten
                box(cells, -4, -1, -15, -1, 3, -13, 0xD92C3A);
                box(cells, 1, -2, -15, 4, 2, -13, 0xD92C3A);
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /**
     * Bewegung eines Haustiers: Flügel (Ruhewinkel, Ausschlag, Tempo), Schwanz (Ausschlag, Tempo), leuchtende Augen.
     * Welche Teile es gibt und wo ihr Gelenk sitzt, steht in pets.json (tools/pets.py).
     */
    private record PetMotion(float rest, float swing, float speed, float wag, float wagSpeed, boolean glowingEyes) {}

    private static final PetMotion STILL = new PetMotion(0, 0, 0, 0, 0, false);
    private static final Map<String, PetMotion> PET_MOTION = Map.of(
        "pet:fox", new PetMotion(0, 0, 0, 0.35f, 2.4f, false),
        "pet:cat", new PetMotion(0, 0, 0, 0.22f, 1.3f, false),
        "pet:spirit", new PetMotion(0, 0, 0, 0.3f, 1.6f, false),
        "pet:bee", new PetMotion(0.15f, 0.45f, 30f, 0, 0, false),
        "pet:phantom", new PetMotion(0.05f, 0.55f, 3.2f, 0, 0, true),
        "pet:owl", new PetMotion(0.02f, 0.08f, 1.4f, 0, 0, false),
        "pet:bat", new PetMotion(0.25f, 0.75f, 11f, 0, 0, false),
        "pet:dragon", new PetMotion(0.35f, 0.4f, 2.6f, 0.25f, 1.8f, true),
        "pet:penguin", new PetMotion(0.05f, 0.3f, 3.5f, 0, 0, false),
        "pet:axolotl", new PetMotion(0, 0, 0, 0.45f, 3.2f, false));

    /* ---------- Glatte Haustier-Modelle (pets.json, tools/pets.py) ---------- */

    private static JsonObject pets;

    private static JsonObject pets() {
        if (pets == null) {
            try (var stream = Cosmetics.class.getResourceAsStream("/assets/whitevisuals/pets.json")) {
                pets = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (Exception error) {
                pets = new JsonObject();
            }
        }
        return pets;
    }

    /** Modell aus pets.json: Vierecke (12 Werte), Farbe je Viereck; Normalen aus den Ecken */
    private static Mesh smooth(String id) {
        JsonObject entry = pets().getAsJsonObject(id);
        if (entry == null) return null;
        JsonArray q = entry.getAsJsonArray("q"), c = entry.getAsJsonArray("c");
        float[] corners = new float[q.size()], normals = new float[c.size() * 3];
        int[] colors = new int[c.size()];
        for (int i = 0; i < corners.length; i++) corners[i] = q.get(i).getAsFloat();
        Vector3f a = new Vector3f(), b = new Vector3f(), n = new Vector3f();
        for (int f = 0; f < colors.length; f++) {
            colors[f] = c.get(f).getAsInt();
            int o = f * 12;
            // Diagonalen (bei Dreiecken mit doppelter Ecke: zwei Kanten)
            a.set(corners[o + 6] - corners[o], corners[o + 7] - corners[o + 1], corners[o + 8] - corners[o + 2]);
            b.set(corners[o + 9] - corners[o + 3], corners[o + 10] - corners[o + 4], corners[o + 11] - corners[o + 5]);
            a.cross(b, n);
            if (n.lengthSquared() < 1e-12f) {
                a.set(corners[o + 3] - corners[o], corners[o + 4] - corners[o + 1], corners[o + 5] - corners[o + 2]);
                b.set(corners[o + 6] - corners[o], corners[o + 7] - corners[o + 1], corners[o + 8] - corners[o + 2]);
                a.cross(b, n);
            }
            n.normalize();
            normals[f * 3] = n.x;
            normals[f * 3 + 1] = n.y;
            normals[f * 3 + 2] = n.z;
        }
        return new Mesh(corners, normals, colors);
    }

    /** Gelenk eines beweglichen Teils (Schwanz, rechter Flügel) */
    private static Vector3f pivot(String id) {
        JsonObject entry = pets().getAsJsonObject(id);
        JsonArray p = entry == null ? null : entry.getAsJsonArray("p");
        return p == null ? new Vector3f() : new Vector3f(p.get(0).getAsFloat(), p.get(1).getAsFloat(), p.get(2).getAsFloat());
    }

    /** Mitte eines Modells (Augen blinzeln um ihre Mitte) */
    private static Vector3f centre(Mesh mesh) {
        Vector3f sum = new Vector3f();
        for (int i = 0; i < mesh.corners.length; i += 3) sum.add(mesh.corners[i], mesh.corners[i + 1], mesh.corners[i + 2]);
        return sum.div(Math.max(1, mesh.corners.length / 3));
    }

    private static long pack(int x, int y, int z) {
        return ((long) (x + 512) << 40) | ((long) (y + 512) << 20) | (z + 512);
    }

    /** Pixel-Grafik mit Tiefe (Flügel, Dreizack): 1×1×Tiefe je Pixel, Flügel leicht nach hinten gewölbt */
    static Mesh sprite(String id) {
        return MESHES.computeIfAbsent("s:" + id, key -> {
            JsonObject all = data().getAsJsonObject("sprites");
            if (all == null || !all.has(id)) return null;
            JsonObject sprite = all.getAsJsonObject(id);
            int size = data().get("size").getAsInt();
            int ox = sprite.getAsJsonArray("origin").get(0).getAsInt(), oy = sprite.getAsJsonArray("origin").get(1).getAsInt();
            JsonArray flat = sprite.getAsJsonArray("px");
            boolean wing = !id.equals("tidebreaker") && !id.startsWith("item_"); // Gegenstände bleiben gerade
            Map<Long, Float> depth = new HashMap<>();
            for (int i = 0; i + 3 < flat.size(); i += 4) depth.put(pack(flat.get(i).getAsInt(), flat.get(i + 1).getAsInt(), 0), flat.get(i + 2).getAsInt() / 10f);
            Builder builder = new Builder();
            for (int i = 0; i + 3 < flat.size(); i += 4) {
                int px = flat.get(i).getAsInt(), py = flat.get(i + 1).getAsInt(), rgb = flat.get(i + 3).getAsInt();
                float d = flat.get(i + 2).getAsInt() / 10f;
                float bend = wing ? -(float) Math.pow((px - ox) / (double) size, 2) * 4 : 0;
                float x = px - ox - 0.5f, y = oy - py - 0.5f, z = bend - d / 2;
                for (int dir = 0; dir < 4; dir++) { // Kanten: verdeckt, wenn der Nachbar mindestens so tief ist
                    int nx = px + (dir == 0 ? 1 : dir == 1 ? -1 : 0), ny = py + (dir == 2 ? -1 : dir == 3 ? 1 : 0);
                    Float other = depth.get(pack(nx, ny, 0));
                    if (other != null && other >= d) continue;
                    builder.face(dir, x, y, z, 1, 1, d, rgb);
                }
            }
            // Vorder- und Rückseite: senkrechte Läufe gleicher Farbe und Tiefe als eine Fläche (gleiche Spalte = gleiche Wölbung)
            Map<Integer, java.util.TreeMap<Integer, int[]>> columns = new HashMap<>();
            for (int i = 0; i + 3 < flat.size(); i += 4) {
                columns.computeIfAbsent(flat.get(i).getAsInt(), k -> new java.util.TreeMap<>())
                    .put(flat.get(i + 1).getAsInt(), new int[] {flat.get(i + 2).getAsInt(), flat.get(i + 3).getAsInt()});
            }
            for (var column : columns.entrySet()) {
                int px = column.getKey();
                float bend = wing ? -(float) Math.pow((px - ox) / (double) size, 2) * 4 : 0;
                Integer start = null, last = null;
                int[] run = null;
                for (var entry : column.getValue().entrySet()) {
                    int py = entry.getKey();
                    int[] cell = entry.getValue();
                    if (run != null && py == last + 1 && cell[0] == run[0] && cell[1] == run[1]) {
                        last = py;
                        continue;
                    }
                    if (run != null) runFaces(builder, px - ox - 0.5f, oy - last - 0.5f, bend, last - start + 1, run);
                    start = py;
                    last = py;
                    run = cell;
                }
                if (run != null) runFaces(builder, px - ox - 0.5f, oy - last - 0.5f, bend, last - start + 1, run);
            }
            return builder.build();
        });
    }

    /** Vorder- und Rückseite eines senkrechten Pixel-Laufs: y = Unterkante, length = Zahl der Pixel, run = {Tiefe×10, Farbe} */
    private static void runFaces(Builder builder, float x, float y, float bend, int length, int[] run) {
        float d = run[0] / 10f, z = bend - d / 2;
        builder.face(4, x, y, z, 1, length, d, run[1]);
        builder.face(5, x, y, z, 1, length, d, run[1]);
    }

    /* ---------- Zeichnen ---------- */

    /** Ein Modell mit local (Modell-Einheiten → Teil-Koordinaten in Blöcken) in den Befehlsstrom des Spiels */
    static void draw(MatrixStack matrices, OrderedRenderCommandQueue queue, Mesh mesh, Matrix4f local, int light) {
        draw(matrices, queue, mesh, local, light, 0);
    }

    /** tint: Farbe mit Stärke im Alpha-Byte (0 = Originalfarben) */
    static void draw(MatrixStack matrices, OrderedRenderCommandQueue queue, Mesh mesh, Matrix4f local, int light, int tint) {
        if (mesh == null) return;
        RenderLayer layer = RenderLayers.entityCutoutNoCull(mesh.texture != null ? mesh.texture : WHITE);
        Matrix3f normal = new Matrix3f(local).invert().transpose();
        queue.submitCustom(matrices, layer, (entry, consumer) -> emit(entry, consumer, mesh, local, normal, light, tint));
    }

    /** Eigene Einfärbung eines Cosmetic-Moduls: Farbe und Stärke (Modul.tint, Modul.tintstrength); 0 = aus */
    static int tint(Settings settings, String module) {
        float amount = settings.number(module + ".tintstrength") / 100f;
        return amount <= 0 ? 0 : Math.round(amount * 255) << 24 | settings.color(module + ".tint");
    }

    /**
     * Färbt um, ohne Hell und Dunkel zu verlieren: Helligkeit der Originalfarbe mal Zielfarbe, mit der Stärke gemischt.
     * Texturierte Modelle (Hüte, Rucksäcke) haben weiße Eckfarben: dort wirkt dasselbe als Multiplikation.
     */
    private static int recolor(int rgb, int tint) {
        int amount = tint >>> 24;
        if (amount == 0) return rgb;
        float lum = (0.3f * (rgb >> 16 & 0xFF) + 0.59f * (rgb >> 8 & 0xFF) + 0.11f * (rgb & 0xFF)) / 255f * 1.25f;
        int r = Math.min(255, Math.round((tint >> 16 & 0xFF) * lum)), g = Math.min(255, Math.round((tint >> 8 & 0xFF) * lum)), b = Math.min(255, Math.round((tint & 0xFF) * lum));
        return Ui.mix(rgb, r << 16 | g << 8 | b, amount / 255f);
    }

    /** Eingefärbte Flächenfarben je Modell und Tönung: ändern sich nur, wenn der Spieler die Tönung ändert */
    private static final Map<Mesh, int[]> TINTED = new java.util.IdentityHashMap<>();
    private static final Map<Mesh, Integer> TINTED_FOR = new java.util.IdentityHashMap<>();

    private static int[] colors(Mesh mesh, int tint) {
        if (tint == 0) return mesh.colors;
        Integer known = TINTED_FOR.get(mesh);
        int[] out = TINTED.get(mesh);
        if (known == null || known != tint || out == null) {
            out = new int[mesh.colors.length];
            for (int i = 0; i < out.length; i++) out[i] = recolor(mesh.colors[i], tint);
            TINTED.put(mesh, out);
            TINTED_FOR.put(mesh, tint);
        }
        return out;
    }

    /**
     * Eckpunkte einmal mit der fertig verknüpften Matrix (Spielerteil × Modell) umrechnen statt zweimal je Punkt,
     * Normale je Fläche einmal; so kostet ein großes Voxel-Modell (Flügel, Rucksack) etwa halb so viel.
     */
    private static void emit(MatrixStack.Entry entry, VertexConsumer consumer, Mesh mesh, Matrix4f local, Matrix3f normalMatrix, int light, int tint) {
        Matrix4f m = new Matrix4f(entry.getPositionMatrix()).mul(local);
        Matrix3f nm = new Matrix3f(entry.getNormalMatrix()).mul(normalMatrix);
        Vector3f p = new Vector3f(), n = new Vector3f();
        float[] c = mesh.corners, ns = mesh.normals, uvs = mesh.uvs;
        int[] colors = colors(mesh, tint);
        for (int face = 0; face < colors.length; face++) {
            n.set(ns[face * 3], ns[face * 3 + 1], ns[face * 3 + 2]).mul(nm).normalize();
            int argb = 0xFF000000 | colors[face];
            for (int k = 0; k < 4; k++) {
                int i = face * 12 + k * 3;
                m.transformPosition(c[i], c[i + 1], c[i + 2], p);
                float u = uvs == null ? 0.5f : uvs[face * 8 + k * 2], v = uvs == null ? 0.5f : uvs[face * 8 + k * 2 + 1];
                consumer.vertex(p.x, p.y, p.z).color(argb).texture(u, v).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(n.x, n.y, n.z);
            }
        }
    }

    /**
     * Website-Figur (Pixel, y nach oben, Füße bei 0, vorne +z) → Teil-Koordinaten des Spielermodells (Blöcke, y nach unten,
     * vorne −z), relativ zum Drehpunkt des Teils (px, py in Modell-Pixeln).
     */
    static Matrix4f figure(float pivotX, float pivotY) {
        return new Matrix4f().scale(1 / 16f).translate(-pivotX, 24 - pivotY, 0).scale(1, -1, -1);
    }

    static boolean self(PlayerEntityRenderState state) {
        MinecraftClient client = MinecraftClient.getInstance();
        return client.player != null && state.id == client.player.getId() && !state.invisible;
    }

    /** Was ein Spieler trägt; null = nicht getragen */
    record Worn(String hat, String mood, boolean moodIcon, String back, String wings, boolean flap, String pet, String petSpot, String item) {
        static Worn own(Settings s) {
            return new Worn(mine(s, "headwear"), mine(s, "mood"), s.on("mood.icon"), mine(s, "backpack"), mine(s, "wings"), s.on("wings.flap"),
                s.enabled("pet") ? s.get("pet.type") : null, s.get("pet.spot"), mine(s, "helditem"));
        }

        /** Gewähltes Design, wenn das Modul an und das Stück frei oder gekauft ist */
        private static String mine(Settings s, String module) {
            String id = s.enabled(module) ? s.get(module + ".design") : null;
            return id != null && Owned.has(id) ? id : null;
        }

        /** Veröffentlichter Look vom Server; unbekannte Namen zeichnet voxels()/sprite() einfach nicht */
        static Worn remote(Map<String, String> look) {
            String hat = pick(look, "hat");
            return new Worn("cone".equals(hat) ? null : hat, pick(look, "mood"), true, pick(look, "back"), pick(look, "wings"), true,
                pick(look, "pet"), look.getOrDefault("petspot", "shoulder"), pick(look, "item"));
        }

        private static String pick(Map<String, String> look, String slot) {
            String id = look.get(slot);
            return id == null || id.equals("none") || !id.matches("[a-z0-9_]{1,32}") ? null : id;
        }
    }

    /** Zeichnet die Cosmetics am eigenen Spieler und, online, an anderen WhiteVisuals-Spielern */
    public static final class Feature extends FeatureRenderer<PlayerEntityRenderState, PlayerEntityModel> {
        public Feature(FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> context) {
            super(context);
        }

        @Override
        public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, PlayerEntityRenderState state, float limbAngle, float limbDistance) {
            Settings settings = Visuals.settings;
            if (settings == null || state.invisible) return;
            try {
                MinecraftClient client = MinecraftClient.getInstance();
                var entity = client.world == null ? null : client.world.getEntityById(state.id);
                if (!(entity instanceof net.minecraft.entity.player.PlayerEntity player)) return;
                if (self(state)) {
                    draw(Worn.own(settings), player, matrices, queue, light, state, true);
                } else {
                    Map<String, String> look = OnlineClient.look(player);
                    if (look != null) draw(Worn.remote(look), player, matrices, queue, light, state, false);
                }
            } catch (RuntimeException error) {
                Visuals.error("cosmetics", error); // ein kaputtes Modell soll nie den Spieler unsichtbar machen
            }
        }

        /** Geglättete Öffnung der Flügel je Spieler (Wechsel der Haltung ohne Sprung) */
        private static final Map<Integer, Float> WING_POSE = new java.util.concurrent.ConcurrentHashMap<>();
        /** Flügel aus Licht: voll hell, auch nachts */
        private static final java.util.Set<String> GLOW_WINGS = java.util.Set.of("angelwing", "aetherwing", "aurorawing", "stormwing", "sakurawing", "goldwing", "frostwing", "nebulawing", "polarwing", "tidewing");

        private void draw(Worn worn, net.minecraft.entity.player.PlayerEntity player, MatrixStack matrices, OrderedRenderCommandQueue queue, int light, PlayerEntityRenderState state, boolean own) {
            PlayerEntityModel model = getContextModel();
            // eigene Einfärbung nur am eigenen Spieler (andere sehen die Originalfarben)
            Settings settings = Visuals.settings;
            int hatTint = own ? tint(settings, "headwear") : 0, backTint = own ? tint(settings, "backpack") : 0, wingTint = own ? tint(settings, "wings") : 0;
            int petTint = own ? tint(settings, "pet") : 0, itemTint = own ? tint(settings, "helditem") : 0;
            float t = (System.currentTimeMillis() % 1_000_000L) / 1000f;
            boolean walking = state.limbSwingAmplitude > 0.15f;
            boolean packed = worn.back() != null;

            // Kopf: Hut und Gesicht (onHead: Kopfmitte bei y = 28, halbe Pixel)
            String hat = worn.hat(), mood = worn.mood();
            if (hat != null || mood != null) {
                matrices.push();
                model.head.applyTransform(matrices);
                Matrix4f onHead = figure(0, 0).translate(0, 28, 0).scale(0.5f);
                if (mood != null) Cosmetics.draw(matrices, queue, voxels(mood), onHead, light);
                // Heiligenschein schwebt und dreht sich langsam; alle anderen sitzen fest auf dem Kopf
                Matrix4f hatAt = "halo".equals(hat) ? new Matrix4f(onHead).translate(0, 1.5f + (float) Math.sin(t * 2) * 0.8f, 0).rotateY(t * 0.9f) : onHead;
                if (hat != null) Cosmetics.draw(matrices, queue, voxels(hat), hatAt, light, hatTint);
                if (hat != null && HEADSETS.containsKey(hat)) Cosmetics.draw(matrices, queue, voxels(hat + "_glow"), onHead, 0xF000F0); // Leuchtringe
                matrices.pop();
            }
            // Symbol der Stimmung schwebt neben dem Kopf
            if (mood != null && worn.moodIcon()) {
                Matrix4f sign = figure(0, 0).translate(9.5f, 35 + (float) Math.sin(t * 3.2) * 1f, 0).rotateY((float) Math.sin(t * 2) * 0.6f).scale(0.62f);
                Cosmetics.draw(matrices, queue, voxels("icon:" + mood), sign, 0xF000F0);
            }
            // Rücken: Rucksack und Flügel hängen am Oberkörper
            if (packed || worn.wings() != null) {
                matrices.push();
                model.body.applyTransform(matrices);
                // Rucksack hüpft beim Laufen leicht mit jedem Schritt und kippt dabei ein wenig
                float hop = walking ? Math.abs((float) Math.sin(t * 7)) * 0.35f : (float) Math.sin(t * 1.6) * 0.06f;
                if (packed) Cosmetics.draw(matrices, queue, voxels(worn.back()), figure(0, 0).translate(0, 17.5f + hop, -2.1f).rotateX(hop * 0.08f).scale(0.5f), light, backTint);
                if (worn.wings() != null) {
                    Mesh wing = sprite(worn.wings());
                    // Haltung nach Bewegung: geduckt angelegt, im Fall/Flug weit offen und gleitend, beim Sprinten kräftiger
                    boolean falling = !player.isOnGround() && player.getVelocity().y < -0.15 || player.isGliding();
                    float speed = player.isSprinting() ? 7 : walking ? 5 : 2.2f;
                    double beat = t * speed;
                    // Flügelschlag: schnell nach unten, langsamer hoch (zweiter Oberton verschiebt die Kurve)
                    float stroke = (float) (Math.sin(beat) + 0.3 * Math.sin(beat * 2 - 0.75));
                    float want = !worn.flap() ? 0.42f : player.isSneaking() ? 0.12f + 0.02f * (float) Math.sin(t * 1.4)
                        : falling ? 0.98f + 0.05f * (float) Math.sin(t * 1.6) : 0.46f + 0.22f * stroke;
                    float open = WING_POSE.merge(state.id, want, (old, next) -> old + (next - old) * 0.18f); // weich zwischen den Haltungen
                    float lift = worn.flap() && !player.isSneaking() ? (falling ? 0.05f : 0.1f * stroke) : 0f;
                    int glow = GLOW_WINGS.contains(worn.wings()) ? 0xF000F0 : light; // Licht-Flügel leuchten selbst
                    for (int side = -1; side <= 1; side += 2) {
                        Matrix4f at = figure(0, 0).translate(side * 1.4f, 20.5f, packed ? -8 : -3.6f).scale(side * 0.66f, 0.66f, 0.66f)
                            .rotateY(open).rotateX(lift).rotateZ(worn.flap() ? 0.065f * (float) Math.cos(beat) : 0f);
                        Cosmetics.draw(matrices, queue, wing, at, glow, wingTint);
                    }
                }
                matrices.pop();
            }
            // Haustier: auf der linken Schulter (wippt leicht) oder schwebend neben dem Kopf
            if (worn.pet() != null) {
                String pet = "pet:" + worn.pet();
                int glow = pet.equals("pet:spirit") ? 0xF000F0 : light; // der Geist leuchtet selbst
                boolean floating = "float".equals(worn.petSpot());
                Matrix4f at;
                if (floating) {
                    at = figure(0, 0).translate(12, 31 + (float) Math.sin(t * 2.2) * 1.2f, -2).rotateY((float) Math.sin(t * 0.9) * 0.5f).scale(0.6f);
                } else {
                    matrices.push();
                    model.body.applyTransform(matrices);
                    at = figure(0, 0).translate(6, 24 + Math.abs((float) Math.sin(t * 3)) * 0.4f, -0.5f).rotateY(0.35f).scale(0.48f);
                }
                // Atmen und leichtes Wiegen; beim Laufen hält es sich fester (weniger Wiegen)
                float sway = (walking ? 0.025f : 0.06f) * (float) Math.sin(t * 1.3);
                at.rotateZ(sway).rotateX(0.04f * (float) Math.sin(t * 0.7)).scale(1, 1 + 0.03f * (float) Math.sin(t * 2.4), 1);
                Cosmetics.draw(matrices, queue, voxels(pet), at, glow, petTint);
                PetMotion motion = PET_MOTION.getOrDefault(pet, STILL);
                Mesh wing = voxels(pet + "_wing");
                if (wing != null) {
                    // Flügelschlag: schnell hoch, langsamer runter; beim Laufen etwas kräftiger
                    Vector3f joint = pivot(pet + "_wing");
                    double beat = t * motion.speed() * (walking ? 1.3 : 1);
                    float lift = motion.rest() + motion.swing() * (float) (Math.sin(beat) + 0.25 * Math.sin(beat * 2 - 0.6));
                    for (int side = -1; side <= 1; side += 2) {
                        Matrix4f m = new Matrix4f(at).translate(side * joint.x, joint.y, joint.z).rotateZ(side * lift).scale(side, 1, 1);
                        Cosmetics.draw(matrices, queue, wing, m, glow, petTint);
                    }
                }
                Mesh tail = voxels(pet + "_tail");
                if (tail != null) {
                    // Wedeln zur Seite, dazu leichtes Heben; beim Laufen schneller
                    float wag = motion.wag() * (float) Math.sin(t * motion.wagSpeed() * (walking ? 1.6 : 1));
                    Matrix4f m = new Matrix4f(at).translate(pivot(pet + "_tail")).rotateY(wag).rotateX(0.08f * (float) Math.sin(t * 1.1));
                    Cosmetics.draw(matrices, queue, tail, m, glow, petTint);
                }
                Mesh eyes = voxels(pet + "_eyes");
                if (eyes != null) {
                    // alle gut 4 Sekunden kurz blinzeln (Lider zu, wieder auf), je Tier versetzt
                    double cycle = (t + Math.floorMod(pet.hashCode(), 7)) % 4.2;
                    float open = cycle < 0.14 ? Math.max(0.1f, (float) Math.abs(cycle / 0.07 - 1)) : 1;
                    Vector3f c = centre(eyes);
                    Matrix4f m = new Matrix4f(at).translate(c).scale(1, open, 1).translate(-c.x, -c.y, -c.z);
                    Cosmetics.draw(matrices, queue, eyes, m, motion.glowingEyes() ? 0xF000F0 : glow, 0);
                }
                if (!floating) matrices.pop();
            }
            // Gegenstand in der rechten Hand, nur mit leerer Hand
            if (worn.item() != null && player.getMainHandStack().isEmpty()) {
                matrices.push();
                model.rightArm.applyTransform(matrices);
                // Faust: unteres Ende des Arms (Teil-Pixel x −1 / schmal −0,5, y 10), Stiel knapp vor dem Arm
                boolean slim = state.skinTextures.model() == net.minecraft.entity.player.PlayerSkinType.SLIM;
                // leises Wiegen in der Hand, damit das Stück lebendig wirkt
                Matrix4f held = new Matrix4f().scale(1 / 16f).translate(slim ? -0.5f : -1, 9.6f, -2.4f).scale(1, -1, -1).rotateX(0.1f)
                    .rotateY(0.6f + (float) Math.sin(t * 1.3) * 0.08f).rotateZ((float) Math.sin(t * 1.7) * 0.05f).scale(0.85f);
                Cosmetics.draw(matrices, queue, sprite(worn.item()), held, light, itemTint);
                matrices.pop();
            }
        }
    }
}
