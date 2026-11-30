package de.whitevisuals;

import java.io.InputStream;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import org.joml.Vector3f;

/**
 * Backt flache Himmelskörper (Saturn) in eine Textur: die aufgenommenen Vierecke liegen alle in einer Ebene vor der
 * Kamera, also lassen sie sich einmal in Software rastern und danach als ein einziges Viereck zeichnen.
 * Mischung wie im Spiel (Leuchten-Ebene mit normalem Alpha-Blending): jedes Viereck legt sich in Zeichenreihenfolge über die vorigen.
 */
final class SkyBake {
    static final int SIZE = 1024;
    private static int[] glow;
    private static int glowW, glowH;

    private SkyBake() {}

    private static boolean loadGlow(Identifier id) {
        if (glow != null) return true;
        try (InputStream in = MinecraftClient.getInstance().getResourceManager().getResource(id).orElseThrow().getInputStream()) {
            NativeImage image = NativeImage.read(in);
            glowW = image.getWidth();
            glowH = image.getHeight();
            glow = new int[glowW * glowH];
            for (int y = 0; y < glowH; y++) for (int x = 0; x < glowW; x++) glow[y * glowW + x] = image.getColorArgb(x, y);
            image.close();
            return true;
        } catch (Exception error) {
            return false;
        }
    }

    /** Textur-Wert bilinear: out[0..2] rgb vormultipliziert mit Deckkraft, out[3] Deckkraft */
    private static void sample(float u, float v, float[] out) {
        float fx = Math.max(0, Math.min(glowW - 1.001f, u * glowW - 0.5f)), fy = Math.max(0, Math.min(glowH - 1.001f, v * glowH - 0.5f));
        int x = (int) fx, y = (int) fy;
        float tx = fx - x, ty = fy - y;
        out[0] = out[1] = out[2] = out[3] = 0;
        for (int k = 0; k < 4; k++) {
            int px = x + (k & 1), py = y + (k >> 1);
            float w = ((k & 1) == 0 ? 1 - tx : tx) * ((k >> 1) == 0 ? 1 - ty : ty);
            int c = glow[py * glowW + px];
            float a = (c >>> 24) / 255f * w;
            out[0] += ((c >> 16) & 255) / 255f * a;
            out[1] += ((c >> 8) & 255) / 255f * a;
            out[2] += (c & 255) / 255f * a;
            out[3] += a;
        }
    }

    /**
     * Rastert aufgenommene Ecken (je 7 Werte: x, y, z relativ zum Auge, rgb, Deckkraft, u, v; je 4 = ein Viereck)
     * in die Ebene durch centre mit den Achsen ru (rechts) und rv (oben), Halbbreite half.
     * Gibt die fertige Textur zurück (registriert unter id) oder null.
     */
    static Identifier bake(Identifier id, Identifier glowTexture, float[] data, int length, Vector3f centre, Vector3f ru, Vector3f rv, float half) {
        if (!loadGlow(glowTexture)) return null;
        float[] acc = new float[SIZE * SIZE * 4]; // vormultipliziert: r, g, b, a
        float scale = SIZE / (2 * half);
        float[] px = new float[4], py = new float[4], tex = new float[4];
        Vector3f p = new Vector3f();
        for (int q = 0; q + 27 < length; q += 28) {
            for (int k = 0; k < 4; k++) {
                int i = q + k * 7;
                p.set(data[i], data[i + 1], data[i + 2]).sub(centre);
                px[k] = (p.dot(ru) + half) * scale;
                py[k] = (half - p.dot(rv)) * scale;
            }
            triangle(acc, data, q, 0, 1, 2, px, py, tex);
            triangle(acc, data, q, 0, 2, 3, px, py, tex);
        }
        NativeImage image = new NativeImage(SIZE, SIZE, false);
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                int i = (y * SIZE + x) * 4;
                float a = acc[i + 3];
                if (a < 1 / 512f) {
                    image.setColorArgb(x, y, 0);
                    continue;
                }
                int r = Math.round(Math.min(1, acc[i] / a) * 255), g = Math.round(Math.min(1, acc[i + 1] / a) * 255), b = Math.round(Math.min(1, acc[i + 2] / a) * 255);
                image.setColorArgb(x, y, (Math.round(Math.min(1, a) * 255) << 24) | (r << 16) | (g << 8) | b);
            }
        }
        MinecraftClient.getInstance().getTextureManager().registerTexture(id, new NativeImageBackedTexture(() -> "whitevisuals sky", image));
        return id;
    }

    /** Dreieck a-b-c eines Vierecks: Farbe, Deckkraft und uv linear über die Fläche, Textur bilinear, „über“ das Bisherige gelegt */
    private static void triangle(float[] acc, float[] d, int q, int a, int b, int c, float[] px, float[] py, float[] tex) {
        float x0 = px[a], y0 = py[a], x1 = px[b], y1 = py[b], x2 = px[c], y2 = py[c];
        float area = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0);
        if (Math.abs(area) < 1e-6f) return;
        int minX = Math.max(0, (int) Math.floor(Math.min(x0, Math.min(x1, x2)))), maxX = Math.min(SIZE - 1, (int) Math.ceil(Math.max(x0, Math.max(x1, x2))));
        int minY = Math.max(0, (int) Math.floor(Math.min(y0, Math.min(y1, y2)))), maxY = Math.min(SIZE - 1, (int) Math.ceil(Math.max(y0, Math.max(y1, y2))));
        int ia = q + a * 7, ib = q + b * 7, ic = q + c * 7;
        for (int y = minY; y <= maxY; y++) {
            float sy = y + 0.5f;
            for (int x = minX; x <= maxX; x++) {
                float sx = x + 0.5f;
                float w0 = ((x1 - sx) * (y2 - sy) - (x2 - sx) * (y1 - sy)) / area;
                float w1 = ((x2 - sx) * (y0 - sy) - (x0 - sx) * (y2 - sy)) / area;
                float w2 = 1 - w0 - w1;
                if (w0 < 0 || w1 < 0 || w2 < 0) continue;
                float u = w0 * d[ia + 5] + w1 * d[ib + 5] + w2 * d[ic + 5], v = w0 * d[ia + 6] + w1 * d[ib + 6] + w2 * d[ic + 6];
                float alpha = Math.max(0, Math.min(1, w0 * d[ia + 4] + w1 * d[ib + 4] + w2 * d[ic + 4]));
                if (alpha <= 0.001f) continue;
                int rgb = Float.floatToRawIntBits(d[ia + 3]);
                sample(u, v, tex);
                int i = (y * SIZE + x) * 4;
                float srcA = tex[3] * alpha, keep = 1 - srcA;
                acc[i] = tex[0] * ((rgb >> 16) & 255) / 255f * alpha + acc[i] * keep;
                acc[i + 1] = tex[1] * ((rgb >> 8) & 255) / 255f * alpha + acc[i + 1] * keep;
                acc[i + 2] = tex[2] * (rgb & 255) / 255f * alpha + acc[i + 2] * keep;
                acc[i + 3] = srcA + acc[i + 3] * keep;
            }
        }
    }
}
