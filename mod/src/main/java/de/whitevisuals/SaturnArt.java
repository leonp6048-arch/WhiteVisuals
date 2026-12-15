package de.whitevisuals;

import java.util.concurrent.CompletableFuture;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

/**
 * Saturn als fertiges Bild: Kugel mit Wolkenbändern und Tag-Nacht-Grenze, Ringe mit Teilungen, beide werfen Schatten aufeinander.
 * Wird im Hintergrund einmal je Farbwahl gerechnet (je Bildpunkt 2 × 2 Proben) und danach als ein Viereck gezeichnet.
 */
final class SaturnArt {
    static final Identifier TEXTURE = Identifier.of("whitevisuals", "dynamic/saturn");
    private static final int SIZE = 1024;
    /** halbe Bildbreite in Planetenradien: Ringe bis 2,3, dazu der Schein */
    static final double HALF = 2.9;
    private static final double ROLL = Math.toRadians(-17), OPEN = Math.toRadians(21);
    private static final double NX = Math.sin(ROLL) * Math.cos(OPEN), NY = Math.cos(ROLL) * Math.cos(OPEN), NZ = Math.sin(OPEN);
    private static final double[] LIGHT = unit(-0.58, 0.42, 0.7);

    private static CompletableFuture<int[]> work;
    private static long wanted = Long.MIN_VALUE;
    private static boolean ready;

    private SaturnArt() {}

    /** Stößt die Rechnung an, sobald sich die Farben ändern; true = Textur liegt bereit (bis dahin gilt das vorige Bild) */
    static boolean ready(int[] body, int ring, double halo) {
        long key = java.util.Arrays.hashCode(body) * 31L * 31 + ring * 31L + Math.round(halo * 100);
        if (key != wanted && (work == null || work.isDone())) {
            wanted = key;
            int[] colors = body.clone();
            work = CompletableFuture.supplyAsync(() -> paint(colors, ring, halo));
        }
        if (work != null && work.isDone()) {
            CompletableFuture<int[]> done = work;
            work = null;
            if (!done.isCompletedExceptionally()) {
                int[] pixels = done.join();
                NativeImage image = new NativeImage(SIZE, SIZE, false);
                for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) image.setColorArgb(x, y, pixels[y * SIZE + x]);
                MinecraftClient.getInstance().getTextureManager().registerTexture(TEXTURE, new NativeImageBackedTexture(() -> "whitevisuals saturn", image));
                ready = true;
            }
        }
        return ready;
    }

    private static double[] unit(double x, double y, double z) {
        double l = Math.sqrt(x * x + y * y + z * z);
        return new double[] {x / l, y / l, z / l};
    }

    private static double hash(int n) {
        double v = Math.sin(n * 12.9898) * 43758.5453;
        return v - Math.floor(v);
    }

    private static double noise(double x) {
        int i = (int) Math.floor(x);
        double f = x - i;
        f = f * f * (3 - 2 * f);
        return hash(i) * (1 - f) + hash(i + 1) * f;
    }

    private static double step(double a, double b, double x) {
        double t = Math.max(0, Math.min(1, (x - a) / (b - a)));
        return t * t * (3 - 2 * t);
    }

    /** Dichte der Ringe im Abstand r (Planetenradien): blasser Innenring, heller Hauptring, Cassini-Teilung, Außenring mit feiner Lücke */
    static double density(double r) {
        if (r < 1.24 || r > 2.27) return 0;
        double d = r < 1.52 ? 0.12 + 0.28 * step(1.24, 1.52, r) : r < 1.95 ? 0.88 : r < 2.03 ? 0.06 : 0.62;
        if (r > 2.2 && r < 2.215) d *= 0.15;
        d *= 0.72 + 0.28 * noise(r * 70) + 0.2 * (noise(r * 190) - 0.5);
        return Math.max(0, Math.min(1, d)) * step(1.24, 1.27, r) * (1 - step(2.24, 2.27, r));
    }

    static int[] paint(int[] body, int ring, double halo) {
        int[] out = new int[SIZE * SIZE];
        java.util.stream.IntStream.range(0, SIZE).parallel().forEach(py -> {
            double[] c = new double[4];
            for (int px = 0; px < SIZE; px++) {
                double r = 0, g = 0, b = 0, a = 0;
                for (int s = 0; s < 4; s++) {
                    sample(((px + 0.25 + 0.5 * (s & 1)) / SIZE * 2 - 1) * HALF, (1 - (py + 0.25 + 0.5 * (s >> 1)) / SIZE * 2) * HALF, body, ring, halo, c);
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

    /** Farbe (nicht mit der Deckkraft vervielfacht) und Deckkraft am Bildpunkt x, y in Planetenradien */
    private static void sample(double x, double y, int[] body, int ring, double halo, double[] out) {
        double d2 = x * x + y * y;
        double rz = -(x * NX + y * NY) / NZ, rr = Math.sqrt(d2 + rz * rz), dense = density(rr);
        double ringLight = 0;
        if (dense > 0) {
            double along = x * LIGHT[0] + y * LIGHT[1] + rz * LIGHT[2], off = Math.sqrt(Math.max(0, rr * rr - along * along));
            ringLight = (0.78 + 0.22 * noise(rr * 45)) * (along < 0 ? 0.1 + 0.9 * step(0.97, 1.05, off) : 1); // Schatten der Kugel
        }
        double pr = 0, pg = 0, pb = 0, pa = 0;
        double z = d2 < 1 ? Math.sqrt(1 - d2) : -9;
        if (d2 < 1) {
            double latitude = x * NX + y * NY + z * NZ;
            double band = latitude * 4.2 + 0.35 * noise(latitude * 19 + 40) + 0.12 * noise(latitude * 60);
            double t = 0.5 + 0.5 * Math.sin(band * 2.1) * 0.75 + 0.3 * (noise(latitude * 33 + 9) - 0.5);
            int color = t < 0.5 ? Ui.mix(body[0], body[1], (float) Math.max(0, t * 2)) : Ui.mix(body[1], body[2], (float) Math.min(1, t * 2 - 1));
            double sun = x * LIGHT[0] + y * LIGHT[1] + z * LIGHT[2];
            double light = 0.07 + 0.98 * Math.pow(Math.max(0, step(-0.12, 1, sun)), 0.8) * (0.72 + 0.28 * z);
            // Schatten der Ringe auf der Kugel: Strahl zur Sonne bis zur Ringebene
            double toPlane = -latitude / (LIGHT[0] * NX + LIGHT[1] * NY + LIGHT[2] * NZ);
            if (toPlane > 0) {
                double qx = x + toPlane * LIGHT[0], qy = y + toPlane * LIGHT[1], qz = z + toPlane * LIGHT[2];
                light *= 1 - 0.6 * density(Math.sqrt(qx * qx + qy * qy + qz * qz));
            }
            pr = (color >> 16 & 255) / 255.0 * light;
            pg = (color >> 8 & 255) / 255.0 * light;
            pb = (color & 255) / 255.0 * light;
            pa = 1;
        }
        double tr = (ring >> 16 & 255) / 255.0 * ringLight, tg = (ring >> 8 & 255) / 255.0 * ringLight, tb = (ring & 255) / 255.0 * ringLight;
        // Schein rundum, läuft zum Bildrand ganz aus
        double far = Math.sqrt(d2), glow = halo * Math.pow(Math.max(0, 1 - far / (HALF * 0.98)), 2.2);
        double r = (ring >> 16 & 255) / 255.0, g = (ring >> 8 & 255) / 255.0, b = (ring & 255) / 255.0, a = glow;
        boolean front = rz > z;
        for (int layer = 0; layer < 2; layer++) {
            boolean rings = (layer == 1) == front;
            double la = rings ? dense * 0.95 : pa;
            if (la <= 0) continue;
            double total = la + a * (1 - la);
            r = ((rings ? tr : pr) * la + r * a * (1 - la)) / total;
            g = ((rings ? tg : pg) * la + g * a * (1 - la)) / total;
            b = ((rings ? tb : pb) * la + b * a * (1 - la)) / total;
            a = total;
        }
        out[0] = r;
        out[1] = g;
        out[2] = b;
        out[3] = a;
    }
}
