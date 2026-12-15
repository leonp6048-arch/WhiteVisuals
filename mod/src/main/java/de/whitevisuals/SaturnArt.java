package de.whitevisuals;

import java.util.Random;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

/**
 * Saturn wie auf der Startseite: tiefschwarze Kugel mit feinen, gebogenen Streifen und vielen dünnen Ringlinien.
 * Wird im Hintergrund einmal je Farbwahl gerechnet (je Bildpunkt 2 × 2 Proben) und danach als ein Viereck gezeichnet.
 */
final class SaturnArt {
    static final Identifier TEXTURE = Identifier.of("whitevisuals", "dynamic/saturn");
    private static final int SIZE = 1024;
    /** halbe Bildbreite in Planetenradien: Ringe bis 2,75, dazu der Schein */
    static final double HALF = 2.95;
    private static final double TILT = Math.toRadians(-16), INCLINE = 0.38, FLAT = Math.sin(INCLINE); // leicht von oben gesehen
    private static final int RINGS = 46, BANDS = 25;
    /** je Linie: Radius, Helligkeit, halbe Breite (Streifen zusätzlich die Höhe ihrer Mitte) */
    private static final double[][] RING = new double[RINGS][], BAND = new double[BANDS][];

    static {
        Random seed = new Random(5);
        for (int i = 0; i < RINGS; i++) // Lücke wie die Cassini-Teilung
            RING[i] = new double[] {1.32 + 1.4 * i / (RINGS - 1.0) + seed.nextGaussian() * 0.006,
                (0.2 + 0.8 * Math.pow(seed.nextDouble(), 0.6)) * (i >= 27 && i <= 29 ? 0.12 : 1), (0.045 + 0.03 * (i % 3)) * 0.8 / 9};
        for (int k = 0; k < BANDS; k++) { // Breitenkreise, unten heller
            double latitude = Math.toRadians(-80 + 160.0 * (k + 1) / (BANDS + 1) + seed.nextGaussian() * 1.5);
            BAND[k] = new double[] {Math.cos(latitude), (0.3 + 0.7 * seed.nextDouble()) * (latitude < 0 ? 1 : 0.35),
                (0.08 + 0.07 * seed.nextDouble()) * 0.8 / 9, Math.sin(latitude) * Math.cos(INCLINE)};
        }
    }

    private static CompletableFuture<int[]> work;
    private static long wanted = Long.MIN_VALUE;
    private static boolean ready;

    private SaturnArt() {}

    /** Stößt die Rechnung an, sobald sich die Farben ändern; true = Textur liegt bereit (bis dahin gilt das vorige Bild) */
    static boolean ready(int ring, int band, double halo, double contrast) {
        long key = java.util.Objects.hash(ring, band, halo, contrast);
        if (key != wanted && (work == null || work.isDone())) {
            wanted = key;
            work = CompletableFuture.supplyAsync(() -> paint(ring, band, halo, contrast));
        }
        if (work != null && work.isDone()) {
            CompletableFuture<int[]> done = work;
            work = null;
            if (!done.isCompletedExceptionally()) {
                int[] pixels = done.join();
                NativeImage image = new NativeImage(SIZE, SIZE, false);
                for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) image.setColorArgb(x, y, pixels[y * SIZE + x]);
                MinecraftClient.getInstance().getTextureManager().registerTexture(TEXTURE, new NativeImageBackedTexture(() -> "whitevisuals saturn", image) {
                    { // weich abtasten, sonst wirken die feinen Ringe gepunktet
                        sampler = com.mojang.blaze3d.systems.RenderSystem.getSamplerCache().get(com.mojang.blaze3d.textures.FilterMode.LINEAR);
                    }
                });
                ready = true;
            }
        }
        return ready;
    }

    /** Deckung einer Ellipsenlinie (Halbachse r, gestaucht um FLAT) am Punkt x, y mit weichem Rand */
    private static double stroke(double x, double y, double r, double half) {
        double v = y / FLAT, e = Math.hypot(x, v);
        if (e < 1e-6) return 0;
        double d = Math.abs(e - r) * e / Math.hypot(x, v / FLAT);
        return Math.max(0, Math.min(1, 1.5 - 1.5 * d / half));
    }

    static int[] paint(int ring, int band, double halo, double contrast) {
        int[] out = new int[SIZE * SIZE];
        java.util.stream.IntStream.range(0, SIZE).parallel().forEach(py -> {
            double[] c = new double[4];
            for (int px = 0; px < SIZE; px++) {
                double r = 0, g = 0, b = 0, a = 0;
                for (int s = 0; s < 4; s++) {
                    sample(((px + 0.25 + 0.5 * (s & 1)) / SIZE * 2 - 1) * HALF, (1 - (py + 0.25 + 0.5 * (s >> 1)) / SIZE * 2) * HALF, ring, band, halo, contrast, c);
                    r += c[0] * c[3];
                    g += c[1] * c[3];
                    b += c[2] * c[3];
                    a += c[3];
                }
                if (a < 1e-3) continue;
                out[py * SIZE + px] = (int) Math.round(a / 4 * 255) << 24 | channel(r / a) << 16 | channel(g / a) << 8 | channel(b / a);
            }
        });
        return out;
    }

    private static int channel(double v) {
        return (int) Math.round(Math.max(0, Math.min(1, v)) * 255);
    }

    /** Legt eine Farbe mit Deckkraft über das Bisherige in out (Farbe nicht mit der Deckkraft vervielfacht) */
    private static void over(double[] out, int color, double alpha) {
        if (alpha <= 0) return;
        double total = alpha + out[3] * (1 - alpha);
        for (int i = 0; i < 3; i++) out[i] = ((color >> 16 - 8 * i & 255) / 255.0 * alpha + out[i] * out[3] * (1 - alpha)) / total;
        out[3] = total;
    }

    /** Farbe und Deckkraft am Bildpunkt px, py in Planetenradien: Schein, Kugel mit Streifen, Ringe (hinten verdeckt die Kugel sie) */
    private static void sample(double px, double py, int ring, int band, double halo, double contrast, double[] out) {
        double x = px * Math.cos(TILT) + py * Math.sin(TILT), y = py * Math.cos(TILT) - px * Math.sin(TILT), dist = Math.hypot(x, y);
        out[0] = out[1] = out[2] = out[3] = 0;
        over(out, ring, halo * Math.pow(Math.max(0, 1 - dist / (HALF * 0.98)), 2.2));
        if (dist < 1) {
            over(out, 0x040405, 1);
            for (double[] b : BAND) {
                double down = b[3] - y;
                if (down >= 0) over(out, band, Math.pow(b[1], contrast) * stroke(x, down, b[0], b[2])); // nur die vordere Hälfte
            }
            double arc = (Math.atan2(y, x) / Math.PI - 0.15) / 0.7; // feine Lichtkante oben
            if (arc > 0 && arc < 1) over(out, ring, Math.pow(0.55 * Math.sin(Math.PI * arc), contrast) * Math.max(0, 1 - Math.abs(dist - 0.99) / 0.01));
        }
        if (dist < 1 && y > 0) return;
        double e = Math.hypot(x, y / FLAT);
        int near = (int) Math.round((e - 1.32) / 1.4 * (RINGS - 1));
        for (int i = Math.max(0, near - 2); i <= Math.min(RINGS - 1, near + 2); i++)
            over(out, ring, Math.pow(RING[i][1] * 0.95, contrast) * stroke(x, y, RING[i][0], RING[i][2]));
    }
}
