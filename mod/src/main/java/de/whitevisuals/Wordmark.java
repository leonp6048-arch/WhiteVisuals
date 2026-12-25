package de.whitevisuals;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import java.io.InputStream;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import org.joml.Matrix3x2fStack;

/**
 * Große Wortmarke im Hauptmenü, animiert wie im Intro von Website und Launcher: der Stern dreht sich auf, die Feder zieht
 * die Schwünge und schreibt den Namen. pen.png (tools/splash.py) trägt je Bildpunkt Deckung (Alpha) und Schreibzeit (Rot);
 * daraus entsteht eine Textur in echter Bildschirmgröße, die nur während des Schreibens neu berechnet wird.
 */
final class Wordmark {
    /** Maße aus tools/splash.py, Stern als Anteil der Höhe */
    static final float ASPECT = 1423f / 420;
    private static final float STAR_X = 0.4124f, STAR_Y = 0.4873f, STAR_SIZE = 0.7498f, SECONDS = 2, SOFT = 0.07f;
    private static final Identifier TEXT = Identifier.of("whitevisuals", "dynamic/wordmark"), STAR = Identifier.of("whitevisuals", "dynamic/wordmark_star");

    private static long started;
    private static int height, starSize;
    private static boolean done, broken;
    /** je Bildpunkt der Bildschirmgröße: Deckung 0…1 und Zeitpunkt in Sekunden */
    private static float[] cover, when;
    private static NativeImageBackedTexture text;

    private Wordmark() {}

    /** Von vorn schreiben */
    static void write() {
        started = System.currentTimeMillis();
        done = false;
    }

    /** Mitte centre, Oberkante top und Höhe in GUI-Einheiten; tone = Farbe des Sterns */
    static void draw(DrawContext context, float centre, float top, float size, int tone) {
        float gui = (float) MinecraftClient.getInstance().getWindow().getScaleFactor();
        int h = Math.round(size * gui), w = Math.round(h * ASPECT);
        if (h != height) build(h, w);
        if (broken) { // ohne Vorlage: die feste Wortmarke
            Ui.wordmark(context, centre - size * 0.6f * Ui.WORDMARK_ASPECT / 2, top + size * 0.2f, size * 0.6f, 0xFFFFFFFF);
            return;
        }
        float seconds = (System.currentTimeMillis() - started) / 1000f;
        if (!done) paint(w, h, seconds);
        int left = Math.round(centre * gui - w / 2f), y = Math.round(top * gui);
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.identity();
        matrices.scale(1 / gui, 1 / gui);
        // Stern: dreht sich auf, danach funkelt er ruhig
        float in = Math.min(1, seconds / 0.8f), open = 1 - (1 - in) * (1 - in) * (1 - in);
        float pulse = 0.5f + 0.5f * (float) Math.sin(seconds * 1.7), flash = Math.max(0, 1 - Math.abs(seconds - 0.75f) / 0.45f);
        matrices.translate(left + STAR_X * h, y + STAR_Y * h);
        matrices.rotate((1 - open) * (float) -Math.PI / 2);
        star(context, STAR_SIZE * h * (0.2f + 0.8f * open) * (1.18f + 0.1f * pulse + 0.35f * flash), Ui.alpha(tone, open * (0.12f + 0.1f * pulse + 0.35f * flash)));
        star(context, STAR_SIZE * h * (0.2f + 0.8f * open), Ui.alpha(Ui.mix(tone, 0xFFFFFF, 0.25f + 0.2f * pulse + 0.5f * flash), open));
        matrices.identity();
        matrices.scale(1 / gui, 1 / gui);
        context.drawTexture(RenderPipelines.GUI_TEXTURED, TEXT, left, y, 0, 0, w, h, w, h, 0xFFFFFFFF);
        matrices.popMatrix();
    }

    private static void star(DrawContext context, float size, int argb) {
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.scale(size / starSize, size / starSize);
        matrices.translate(-starSize / 2f, -starSize / 2f);
        context.drawTexture(RenderPipelines.GUI_TEXTURED, STAR, 0, 0, 0, 0, starSize, starSize, starSize, starSize, argb);
        matrices.popMatrix();
    }

    /** Textur auf den Stand nach seconds bringen: was die Feder schon erreicht hat, ist sichtbar */
    private static void paint(int w, int h, float seconds) {
        NativeImage image = text.getImage();
        for (int i = 0; i < cover.length; i++) {
            if (cover[i] == 0) continue;
            float inked = Math.max(0, Math.min(1, (seconds - when[i]) / SOFT));
            image.setColorArgb(i % w, i / w, Math.round(cover[i] * inked * 255) << 24 | 0xFFFFFF);
        }
        text.upload();
        done = seconds > SECONDS + SOFT;
    }

    private static void build(int h, int w) {
        height = h;
        done = false;
        try (NativeImage pen = read("pen")) {
            cover = new float[w * h];
            when = new float[w * h];
            shrink(pen, w, h, cover, when);
            starSize = Math.round(STAR_SIZE * h);
            float[] shape = new float[starSize * starSize];
            try (NativeImage star = read("penstar")) {
                shrink(star, starSize, starSize, shape, null);
            }
            NativeImage small = new NativeImage(starSize, starSize, true);
            for (int i = 0; i < shape.length; i++) small.setColorArgb(i % starSize, i / starSize, Math.round(shape[i] * 255) << 24 | 0xFFFFFF);
            var textures = MinecraftClient.getInstance().getTextureManager();
            textures.registerTexture(STAR, new NativeImageBackedTexture(() -> "whitevisuals wordmark star", small) {
                { // gedreht gezeichnet
                    sampler = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
                }
            });
            text = new NativeImageBackedTexture(() -> "whitevisuals wordmark", new NativeImage(w, h, true));
            textures.registerTexture(TEXT, text); // schließt die vorige
        } catch (java.io.IOException | RuntimeException error) {
            Visuals.error("wordmark", error instanceof RuntimeException runtime ? runtime : new RuntimeException(error));
            broken = true;
        }
    }

    /** Vorlage auf Bildschirmgröße mitteln (Flächenmittel, damit die Haarlinien ruhig bleiben); when = Schreibzeit, null = ohne */
    private static void shrink(NativeImage from, int w, int h, float[] cover, float[] when) {
        int pw = from.getWidth(), ph = from.getHeight();
        for (int y = 0; y < h; y++) {
            int y0 = y * ph / h, y1 = Math.max(y0 + 1, (y + 1) * ph / h);
            for (int x = 0; x < w; x++) {
                int x0 = x * pw / w, x1 = Math.max(x0 + 1, (x + 1) * pw / w);
                float a = 0, t = 0;
                for (int py = y0; py < y1; py++) for (int px = x0; px < x1; px++) {
                    int c = from.getColorArgb(px, py), alpha = c >>> 24;
                    a += alpha;
                    t += alpha * (c >> 16 & 255);
                }
                if (a == 0) continue;
                cover[y * w + x] = a / (255f * (y1 - y0) * (x1 - x0));
                if (when != null) when[y * w + x] = t / a / 255 * SECONDS;
            }
        }
    }

    private static NativeImage read(String name) throws java.io.IOException {
        try (InputStream in = Wordmark.class.getResourceAsStream("/assets/whitevisuals/textures/gui/" + name + ".png")) {
            if (in == null) throw new java.io.IOException(name + ".png fehlt");
            return NativeImage.read(in);
        }
    }
}
