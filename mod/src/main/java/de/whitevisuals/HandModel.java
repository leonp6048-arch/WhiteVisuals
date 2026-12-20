package de.whitevisuals;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import org.joml.Vector3f;

/**
 * Realistische Hand in der Ich-Ansicht (Modul „realhands“): runder Unterarm, flache Handfläche, vier Finger mit je drei
 * Gliedern und ein Daumen, glatt schattiert. Farben kommen aus dem eigenen Skin (Arm und Handpartie), die Finger
 * umgreifen einen gehaltenen Gegenstand. Maße in Modell-Pixeln im Raum des Arms (y nach unten, Handfläche zeigt nach innen).
 */
public final class HandModel {
    private static final int SIDES = 10;

    private HandModel() {}

    /** Skin-Bereich des Arms: Ursprung (u, v) und Breite einer Seite (4 klassisch, 3 schmal) */
    private record Skin(float u, float v, float w) {}

    /**
     * @param right rechter Arm (Handfläche nach +x), sonst gespiegelt
     * @param grip  hält etwas: Finger geschlossen
     */
    public static void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, Identifier skin, boolean right, boolean slim, boolean grip) {
        Skin s = right ? new Skin(40, 16, slim ? 3 : 4) : new Skin(32, 48, slim ? 3 : 4);
        float centerX = slim ? (right ? -0.5f : 0.5f) : (right ? -1 : 1);
        float mirror = right ? 1 : -1;
        matrices.push();
        matrices.scale(1 / 16f, 1 / 16f, 1 / 16f);
        queue.submitCustom(matrices, RenderLayers.entityCutoutNoCull(skin), (entry, consumer) -> {
            Builder b = new Builder(entry, consumer, light, s, mirror, centerX);
            b.build(slim, grip);
        });
        matrices.pop();
    }

    private static final class Builder {
        final MatrixStack.Entry entry;
        final VertexConsumer out;
        final int light;
        final Skin skin;
        final float mirror, centerX;

        Builder(MatrixStack.Entry entry, VertexConsumer out, int light, Skin skin, float mirror, float centerX) {
            this.entry = entry;
            this.out = out;
            this.light = light;
            this.skin = skin;
            this.mirror = mirror;
            this.centerX = centerX;
        }

        void build(boolean slim, boolean grip) {
            float k = slim ? 0.82f : 1f; // schmale Arme: alles etwas zierlicher
            // Unterarm: von oben (außerhalb des Bildes) bis zum Handgelenk, leicht abgeflacht
            tube(new Vector3f(0, -2, 0), new Vector3f(0, 7.6f, 0), new float[] {2.05f * k, 1.95f * k}, new float[] {1.62f * k, 1.3f * k},
                20, 29.4f, false, 0.45f);
            // Handfläche: flach (dünn in x), breit in z
            Vector3f wrist = new Vector3f(0.1f, 7.4f, 0), palmEnd = new Vector3f(0.25f, 10.7f, 0);
            tube(wrist, palmEnd, new float[] {0.82f * k, 1.78f * k}, new float[] {0.78f * k, 1.9f * k}, 29.2f, 30.6f, false, 0);
            // Finger: Zeigefinger vorne (−z) bis kleiner Finger hinten (+z)
            float[][] lengths = {{1.55f, 1.05f, 0.8f}, {1.7f, 1.15f, 0.85f}, {1.6f, 1.05f, 0.8f}, {1.25f, 0.85f, 0.65f}};
            float[] widths = {0.47f, 0.5f, 0.47f, 0.4f};
            float[] curlOpen = {0.2f, 0.25f, 0.2f}, curlGrip = {1.3f, 1.5f, 1.15f};
            float gripStrength = grip ? Visuals.value("realhands.grip") / 100f : 0;
            for (int f = 0; f < 4; f++) {
                float z = (-1.35f + f * 0.9f) * k;
                Vector3f at = new Vector3f(0.3f, 10.55f - (f == 0 || f == 3 ? 0.2f : 0), z);
                float angle = 0;
                for (int j = 0; j < 3; j++) {
                    float open = curlOpen[j] + f * 0.04f;
                    angle += open + (curlGrip[j] - open) * gripStrength;
                    float len = lengths[f][j] * k;
                    // Beugung zur Handfläche (+x): Richtung (sin, cos) in der x-y-Ebene
                    Vector3f to = new Vector3f(at).add((float) Math.sin(angle) * len, (float) Math.cos(angle) * len, 0);
                    float r0 = widths[f] * k * (1 - j * 0.1f), r1 = widths[f] * k * (1 - (j + 1) * 0.1f);
                    tube(at, to, new float[] {r0, r1}, new float[] {r0 * 0.92f, r1 * 0.92f}, 30.6f, 31.9f, j == 2, 0);
                    at = to;
                }
            }
            // Daumen: setzt vorne an der Handfläche an, zeigt schräg nach vorn und legt sich beim Greifen um den Griff
            Vector3f base = new Vector3f(0.55f, 8.3f, -1.55f * k);
            Vector3f dir = new Vector3f(0.45f, 0.75f, -0.5f).lerp(new Vector3f(0.75f, 0.45f, 0.5f), gripStrength);
            dir.normalize();
            Vector3f mid = new Vector3f(base).add(new Vector3f(dir).mul(1.45f * k));
            Vector3f dir2 = new Vector3f(0.35f, 0.85f, -0.35f).lerp(new Vector3f(0.6f, 0.35f, 0.72f), gripStrength).normalize();
            Vector3f tip = new Vector3f(mid).add(new Vector3f(dir2).mul(1.15f * k));
            tube(base, mid, new float[] {0.62f * k, 0.52f * k}, new float[] {0.55f * k, 0.48f * k}, 30, 31, false, 0);
            tube(mid, tip, new float[] {0.52f * k, 0.44f * k}, new float[] {0.48f * k, 0.4f * k}, 31, 31.9f, true, 0);
        }

        /**
         * Runde, abgeflachte Röhre von a nach b; rx = Radius quer (x), rz = Radius (z), je Anfang und Ende.
         * Textur: Umfang läuft über die vier Armseiten, Länge über v0..v1. cap = abgerundete Kuppe am Ende.
         */
        void tube(Vector3f a, Vector3f b, float[] rx, float[] rz, float v0, float v1, boolean cap, float sideShade) {
            Vector3f axis = new Vector3f(b).sub(a);
            float length = axis.length();
            if (length < 1e-4f) return;
            axis.div(length);
            // zwei Querrichtungen: eine möglichst entlang x (Handflächen-Richtung), eine entlang z
            Vector3f side = new Vector3f(1, 0, 0).sub(new Vector3f(axis).mul(axis.x));
            if (side.lengthSquared() < 1e-4f) side.set(0, 1, 0).sub(new Vector3f(axis).mul(axis.y));
            side.normalize();
            Vector3f depth = new Vector3f(axis).cross(side).normalize();
            int rings = cap ? 4 : 1;
            Vector3f[][] ring = new Vector3f[rings + 1][SIDES + 1];
            Vector3f[][] normal = new Vector3f[rings + 1][SIDES + 1];
            float[] vs = new float[rings + 1];
            for (int r = 0; r <= rings; r++) {
                float t, sx, sz;
                Vector3f center;
                if (r == 0) {
                    t = 0; sx = rx[0]; sz = rz[0];
                    center = new Vector3f(a);
                } else if (!cap || r == 1) {
                    t = 1; sx = rx[1]; sz = rz[1];
                    center = new Vector3f(b);
                } else { // Kuppe: Viertelkreis über die Länge eines Radius
                    float q = (r - 1) / (float) (rings - 1) * (float) Math.PI / 2;
                    t = 1;
                    sx = rx[1] * (float) Math.cos(q);
                    sz = rz[1] * (float) Math.cos(q);
                    center = new Vector3f(b).add(new Vector3f(axis).mul((float) Math.sin(q) * Math.max(rx[1], rz[1]) * 0.9f));
                }
                vs[r] = v0 + (v1 - v0) * t;
                for (int i = 0; i <= SIDES; i++) {
                    double phi = Math.PI * 2 * i / SIDES;
                    float c = (float) Math.cos(phi), sn = (float) Math.sin(phi);
                    Vector3f p = new Vector3f(center).add(new Vector3f(side).mul(c * sx)).add(new Vector3f(depth).mul(sn * sz));
                    Vector3f n = new Vector3f(side).mul(c / Math.max(0.01f, sx)).add(new Vector3f(depth).mul(sn / Math.max(0.01f, sz)));
                    if (r > 1) n.add(new Vector3f(axis).mul((r - 1) / (float) (rings - 1) * 1.5f));
                    ring[r][i] = p;
                    normal[r][i] = n.normalize();
                }
            }
            for (int r = 0; r < rings; r++) {
                for (int i = 0; i < SIDES; i++) {
                    float u0 = u(i), u1 = u(i + 1);
                    float shade = 1 - sideShade * Math.max(0, -(float) Math.cos(Math.PI * 2 * (i + 0.5) / SIDES));
                    vertex(ring[r][i], normal[r][i], u0, vs[r], shade);
                    vertex(ring[r][i + 1], normal[r][i + 1], u1, vs[r], shade);
                    vertex(ring[r + 1][i + 1], normal[r + 1][i + 1], u1, vs[r + 1], shade);
                    vertex(ring[r + 1][i], normal[r + 1][i], u0, vs[r + 1], shade);
                }
            }
        }

        /** Umfang 0..SIDES auf die vier Seitenflächen des Arms im Skin (u in Pixeln) */
        private float u(int i) {
            float share = (i % SIDES) / (float) SIDES;
            if (i == SIDES) share = 0.999f;
            return skin.u + share * skin.w * 4;
        }

        /** Hand um die Armachse gedreht: Handrücken zur Kamera, Handfläche nach vorn (−z) */
        private static final float TURN = (float) Math.toRadians(82), COS = (float) Math.cos(TURN), SIN = (float) Math.sin(TURN);

        private void vertex(Vector3f p, Vector3f n, float u, float v, float shade) {
            float px = p.x * COS + p.z * SIN, pz = -p.x * SIN + p.z * COS;
            float nx = n.x * COS + n.z * SIN, nz = -n.x * SIN + n.z * COS;
            float x = centerX + px * mirror;
            int grey = Math.round(255 * shade);
            out.vertex(entry, x, p.y, pz).color(grey, grey, grey, 255)
                .texture(Math.min(u, skin.u + skin.w * 4 - 0.01f) / 64f, (Math.min(v, 31.95f) + skin.v - 16) / 64f) // linker Arm liegt 32 tiefer
                .overlay(OverlayTexture.DEFAULT_UV).light(light).normal(entry, nx * mirror, n.y, nz);
        }
    }
}
