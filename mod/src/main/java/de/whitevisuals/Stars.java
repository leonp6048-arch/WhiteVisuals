package de.whitevisuals;

import java.util.Random;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import org.joml.Matrix3x2fStack;

/**
 * Leiser Sternenhimmel für Menüs, Startbildschirm und das Innere aller Karten: feste Zufallspositionen, langsames Driften
 * nach links (nahe Sterne schneller), sanftes Funkeln. Farbe und An/Aus im Design-Menü (design.starcolor, design.stars).
 * In echten Bildschirmpixeln, nur fill-Aufrufe: keine Textur, kein Tick, kaum Kosten.
 */
public final class Stars {
    private static final int COUNT = 160;
    private static final float[] X = new float[COUNT], Y = new float[COUNT], SPEED = new float[COUNT], PHASE = new float[COUNT], BRIGHT = new float[COUNT];
    private static final boolean[] BIG = new boolean[COUNT];

    static {
        Random random = new Random(7);
        for (int i = 0; i < COUNT; i++) {
            X[i] = random.nextFloat();
            Y[i] = random.nextFloat();
            float near = random.nextFloat();
            SPEED[i] = 0.0015f + 0.006f * near * near; // Anteil der Breite je Sekunde
            PHASE[i] = random.nextFloat() * 6.283f;
            BRIGHT[i] = 0.2f + 0.8f * near * near * near;
            BIG[i] = near > 0.93f;
        }
    }

    private Stars() {}

    /** Im Design-Menü eingeschaltet (vor dem Laden der Einstellungen, z. B. beim Spielstart: an) */
    static boolean enabled() {
        return Visuals.settings == null || Visuals.settings.on("design.stars");
    }

    private static int color() {
        return Visuals.settings == null ? 0xFFFFFF : Visuals.settings.color("design.starcolor");
    }

    /** Ganzer Bildschirm */
    public static void draw(DrawContext context, float alpha) {
        if (!enabled()) return;
        var window = MinecraftClient.getInstance().getWindow();
        sky(context, 0, 0, window.getFramebufferWidth(), window.getFramebufferHeight(), COUNT, alpha, true);
    }

    /** In einer Fläche (GUI-Einheiten, auch unter verschobener/skalierter Matrix): etwa ein Stern je 40 × 40 Pixel, gedämpft */
    static void inside(DrawContext context, float x, float y, float width, float height, float alpha) {
        if (width <= 0 || height <= 0) return;
        Matrix3x2fStack m = context.getMatrices();
        float gui = (float) MinecraftClient.getInstance().getWindow().getScaleFactor();
        float left = (m.m00() * x + m.m20()) * gui, top = (m.m11() * y + m.m21()) * gui, w = m.m00() * width * gui, h = m.m11() * height * gui;
        sky(context, left, top, w, h, Math.min(COUNT, Math.round(w * h / 1600f)), alpha * 0.45f, false);
    }

    private static void sky(DrawContext context, float left, float top, float w, float h, int count, float alpha, boolean big) {
        if (alpha < 0.01f || count <= 0) return;
        float gui = (float) MinecraftClient.getInstance().getWindow().getScaleFactor();
        int small = Math.max(1, Math.round(gui * 0.5f)), large = big ? Math.max(2, Math.round(gui * 0.8f)) : small, rgb = color();
        double t = System.currentTimeMillis() / 1000.0;
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.identity();
        matrices.scale(1 / gui, 1 / gui);
        for (int i = 0; i < count; i++) {
            float twinkle = 0.6f + 0.4f * (float) Math.sin(t * (0.7 + SPEED[i] * 150) + PHASE[i]);
            int a = (int) (255 * Math.min(1, alpha) * BRIGHT[i] * twinkle);
            if (a < 3) continue;
            float fx = (float) ((X[i] - t * SPEED[i] * (big ? 1 : 0.4)) % 1.0);
            if (fx < 0) fx += 1;
            int x = (int) (left + fx * (w - large)), y = (int) (top + Y[i] * (h - large)), s = BIG[i] ? large : small;
            context.fill(x, y, x + s, y + s, a << 24 | rgb);
        }
        matrices.popMatrix();
    }
}
