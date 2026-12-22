package de.whitevisuals;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.model.Model;
import net.minecraft.client.render.LayeringTransform;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.command.RenderCommandQueue;
import net.minecraft.client.render.entity.equipment.EquipmentModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

/**
 * Rüstungs-Effekte (Modul „armorfx“, ArmorFxMixin): Tönung der Rüstung und eine leuchtende zweite Schicht auf derselben Form.
 * Das Muster entsteht als kleine Textur je Rüstungsteil, maskiert mit dessen eigener Textur: Haut und Lücken bleiben frei.
 * Gezeichnet mit der Augen-Pipeline des Spiels, die auch Iris kennt, und mit demselben Tiefenversatz wie die Rüstung
 * (ohne ihn lag die Schicht hinter der Rüstung und war nie zu sehen).
 */
public final class ArmorFx {
    private ArmorFx() {}

    private static final int W = 128, H = 64;

    /** Muster-Textur eines Rüstungsteils; light: Helligkeit der Rüstung je Bildpunkt, 0 = Lücke; edge: Rand eines Teils */
    private static final class Sheet {
        final float[] light = new float[W * H];
        final boolean[] edge = new boolean[W * H];
        final NativeImageBackedTexture texture = new NativeImageBackedTexture(() -> "whitevisuals armor fx", new NativeImage(W, H, true));
        RenderLayer layer;
        long drawn, read;
    }

    private static final Map<Identifier, Sheet> SHEETS = new HashMap<>();
    private static int names;

    /** Diese Rüstung bekommt Effekte: Modul an, Rüstung am Körper (nicht Elytra, Pferd …), Spieler passt zu „wer“ */
    public static boolean applies(EquipmentModel.LayerType type, Object state) {
        if (!Visuals.on("armorfx") || type != EquipmentModel.LayerType.HUMANOID && type != EquipmentModel.LayerType.HUMANOID_LEGGINGS) return false;
        if (!(state instanceof PlayerEntityRenderState player)) return false;
        var self = MinecraftClient.getInstance().player;
        return Visuals.settings.get("armorfx.who").equals("players") || self != null && player.id == self.getId();
    }

    /** Grundfarbe der Rüstung, zur Tönung hin gemischt (0 % = unverändert) */
    public static int tint(int argb) {
        var s = Visuals.settings;
        float k = s.number("armorfx.tintstrength") / 100f;
        int rgb = argb & 0xFFFFFF;
        return argb & 0xFF000000 | (k > 0 ? Ui.mix(rgb, mul(rgb, s.color("armorfx.tint")), k) : rgb);
    }

    public static <S> void overlay(RenderCommandQueue queue, Model<? super S> model, S state, MatrixStack matrices, Identifier texture) {
        if (texture == null) return;
        Sheet sheet = SHEETS.computeIfAbsent(texture, key -> create());
        long now = System.currentTimeMillis();
        if (now - sheet.read > 30_000) { // ab und zu neu lesen: ein anderes Ressourcenpaket kann andere Rüstung bringen
            sheet.read = now;
            mask(sheet, texture);
        }
        if (now - sheet.drawn > 33) { // 30 Bilder je Sekunde genügen, gerechnet nur für getragene Rüstung
            sheet.drawn = now;
            paint(sheet, now);
        }
        // volle Variante: die kurze setzt die Farbe fest auf Weiß (ihr drittes int ist die Umrissfarbe)
        queue.submitModel(model, state, matrices, sheet.layer, 0xF000F0, OverlayTexture.DEFAULT_UV, -1, null, 0, null);
    }

    private static Sheet create() {
        Sheet sheet = new Sheet();
        Identifier id = Identifier.of("whitevisuals", "armorfx/" + names++);
        MinecraftClient.getInstance().getTextureManager().registerTexture(id, sheet.texture);
        sheet.layer = de.whitevisuals.mixin.RenderLayerInvoker.whitevisuals$of("whitevisuals_armor_fx", RenderSetup.builder(RenderPipelines.ENTITY_EYES)
            .texture("Sampler0", id).translucent().layeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING).build());
        return sheet;
    }

    private static void mask(Sheet sheet, Identifier texture) {
        java.util.Arrays.fill(sheet.light, 0);
        java.util.Arrays.fill(sheet.edge, false);
        sheet.texture.getImage().fillRect(0, 0, W, H, 0);
        try (var in = MinecraftClient.getInstance().getResourceManager().open(texture); NativeImage image = NativeImage.read(in)) {
            for (int i = 0; i < W * H; i++) {
                int argb = image.getColorArgb((i % W) * image.getWidth() / W, (i / W) * image.getHeight() / H);
                if ((argb >>> 24) > 25) sheet.light[i] = 0.5f + 0.5f * Ui.luminance(argb & 0xFFFFFF);
            }
        } catch (java.io.IOException | RuntimeException unreadable) {
            return; // ohne Maske kein Effekt
        }
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            if (sheet.light[y * W + x] == 0) continue;
            for (int[] o : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int nx = x + o[0], ny = y + o[1];
                if (nx < 0 || ny < 0 || nx >= W || ny >= H || sheet.light[ny * W + nx] == 0) sheet.edge[y * W + x] = true;
            }
        }
    }

    private static void paint(Sheet sheet, long now) {
        var s = Visuals.settings;
        String style = s.get("armorfx.style");
        float strength = 0.35f + 0.65f * s.number("armorfx.intensity") / 100f;
        double t = (now % 3_600_000L) / 1000.0 * s.number("armorfx.speed") / 100.0;
        int first = s.color("armorfx.color"), second = s.color("armorfx.color2");
        float[] out = new float[4];
        NativeImage image = sheet.texture.getImage();
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            int i = y * W + x;
            if (sheet.light[i] == 0) continue; // bleibt durchsichtig
            look(style, x * 64.0 / W, y * 32.0 / H, t, sheet.edge[i], first, second, out);
            float alpha = Math.max(0, Math.min(1, out[3] * strength * sheet.light[i]));
            image.setColorArgb(x, y, Math.round(alpha * 255) << 24 | Math.round(out[0]) << 16 | Math.round(out[1]) << 8 | Math.round(out[2]));
        }
        sheet.texture.upload();
    }

    /** Höhe am Körper (0 Füße, 32 Scheitel) eines Punkts der Rüstungstextur 64×32, damit Muster über alle Teile laufen */
    static double height(double u, double v) {
        if (v < 8) return 32;
        if (v < 16) return 32 - (v - 8);
        double down = Math.max(0, v - 20);
        return u < 16 ? 12 - down : 24 - down;
    }

    /** Farbe (0…255) und Deckkraft eines Stils an einem Punkt der Textur, zur Zeit t */
    static void look(String style, double u, double v, double t, boolean edge, int first, int second, float[] out) {
        double h = height(u, v), a;
        int rgb;
        switch (style) {
            case "heartbeat" -> { // zwei Schläge, die von der Brust nach außen laufen
                double p = (t * 1.05 - Math.abs(h - 18) * 0.012) % 1.0;
                if (p < 0) p += 1;
                double beat = Math.max(bell(p, 0.12, 0.06), 0.65 * bell(p, 0.32, 0.07));
                a = 0.14 + 0.8 * beat;
                rgb = Ui.mix(first, second, (float) (0.7 * beat));
            }
            case "energy" -> { // feine Adern aus Strom
                double n = noise(u * 0.34 + t * 0.9, v * 0.34 - t * 1.4, 3), m = noise(u * 0.7 - t * 1.7, v * 0.7, 9);
                double vein = Math.pow(1 - Math.min(1, Math.abs(n * 0.7 + m * 0.3 - 0.5) * 7), 2);
                a = 0.16 + 0.84 * vein;
                rgb = Ui.mix(first, second, (float) vein);
            }
            case "glint" -> { // schräge Glanzbänder, wie poliertes Metall
                double band = 0.5 + 0.5 * Math.sin((u + v * 1.4) * 0.42 - t * 2.4), fine = 0.5 + 0.5 * Math.sin((u * 1.3 + v) * 1.1 - t * 3.3);
                a = 0.12 + 0.62 * band * band * band + 0.2 * fine * band;
                rgb = Ui.mix(first, second, (float) (band * band));
            }
            case "shimmer" -> { // ein Lichtstreif wandert von unten nach oben
                double line = bell(h + (u % 16) * 0.25, (t * 14) % 58 - 8, 2.6);
                a = 0.12 + 0.88 * line;
                rgb = Ui.mix(first, second, (float) line);
            }
            case "rainbow" -> {
                a = 0.62;
                rgb = java.awt.Color.HSBtoRGB((float) ((h / 40 + t * 0.14) % 1.0), 0.6f, 1f) & 0xFFFFFF;
            }
            case "frost" -> { // Reif an den Kanten, funkelnde Kristalle
                double n = noise(u * 0.5, v * 0.5, 5), spark = Math.pow(Math.max(0, Math.sin(t * 2.1 + noise(u * 2, v * 2, 7) * 40)), 24);
                a = 0.14 + 0.4 * smooth(n, 0.45, 0.8) + (edge ? 0.34 : 0) + 0.5 * spark;
                rgb = Ui.mix(0x9FE0FF, 0xFFFFFF, (float) Math.min(1, n * 0.6 + spark + (edge ? 0.3 : 0)));
            }
            case "ember" -> { // Glut steigt auf
                double n = noise(u * 0.4, v * 0.4 + t * 1.6, 11) * 0.65 + noise(u * 0.9, v * 0.9 + t * 2.7, 13) * 0.35, heat = smooth(n, 0.38, 0.78);
                a = 0.12 + 0.88 * heat;
                rgb = heat < 0.6 ? Ui.mix(0xC81E08, 0xFF7A1C, (float) (heat / 0.6)) : Ui.mix(0xFF7A1C, 0xFFE28A, (float) ((heat - 0.6) / 0.4));
            }
            case "duo" -> { // Verlauf zwischen beiden Farben, wandert langsam
                a = 0.6;
                rgb = Ui.mix(first, second, (float) (0.5 + 0.5 * Math.sin(h * 0.2 - t * 1.1)));
            }
            case "wave" -> { // breite, weiche Bänder laufen den Körper hinauf
                double band = 0.5 + 0.5 * Math.sin(h * 0.5 - t * 2.6);
                a = 0.1 + 0.75 * band * band;
                rgb = Ui.mix(first, second, (float) band);
            }
            default -> { // glow: ruhiges Atmen, Kanten etwas heller
                double swing = 0.5 + 0.5 * Math.sin(t * 1.7 - h * 0.05);
                a = 0.26 + 0.4 * swing + (edge ? 0.22 : 0);
                rgb = Ui.mix(first, second, (float) (0.35 * swing));
            }
        }
        out[0] = rgb >> 16 & 255;
        out[1] = rgb >> 8 & 255;
        out[2] = rgb & 255;
        out[3] = (float) a;
    }

    private static double bell(double x, double at, double width) {
        double d = (x - at) / width;
        return Math.exp(-d * d);
    }

    private static double smooth(double x, double from, double to) {
        double k = Math.max(0, Math.min(1, (x - from) / (to - from)));
        return k * k * (3 - 2 * k);
    }

    /** Weiches Rauschen 0…1 */
    static double noise(double x, double y, int salt) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y);
        double fx = x - ix, fy = y - iy;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        double top = grain(ix, iy, salt) * (1 - fx) + grain(ix + 1, iy, salt) * fx, low = grain(ix, iy + 1, salt) * (1 - fx) + grain(ix + 1, iy + 1, salt) * fx;
        return top * (1 - fy) + low * fy;
    }

    private static double grain(int x, int y, int salt) {
        int h = x * 374761393 + y * 668265263 + salt * 1274126177;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65535.0;
    }

    private static int mul(int a, int b) {
        return ((a >> 16 & 255) * (b >> 16 & 255) / 255) << 16 | ((a >> 8 & 255) * (b >> 8 & 255) / 255) << 8 | (a & 255) * (b & 255) / 255;
    }
}
