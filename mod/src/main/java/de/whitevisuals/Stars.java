package de.whitevisuals;

import java.util.Random;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import org.joml.Matrix3x2fStack;

/**
 * Leiser Sternenhimmel für Modulmenü und Startbildschirm: feste Zufallspositionen, langsames Driften nach links
 * (nahe Sterne schneller), sanftes Funkeln. In echten Bildschirmpixeln, nur fill-Aufrufe: keine Textur, kein Tick, kaum Kosten.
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

    public static void draw(DrawContext context, float alpha) {
        if (alpha < 0.01f) return;
        var window = MinecraftClient.getInstance().getWindow();
        int w = window.getFramebufferWidth(), h = window.getFramebufferHeight();
        float gui = (float) window.getScaleFactor();
        int small = Math.max(1, Math.round(gui * 0.5f)), big = Math.max(2, Math.round(gui * 0.8f));
        double t = System.currentTimeMillis() / 1000.0;
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.identity();
        matrices.scale(1 / gui, 1 / gui);
        for (int i = 0; i < COUNT; i++) {
            float twinkle = 0.6f + 0.4f * (float) Math.sin(t * (0.7 + SPEED[i] * 150) + PHASE[i]);
            int a = (int) (255 * alpha * BRIGHT[i] * twinkle);
            if (a < 3) continue;
            float fx = (float) ((X[i] - t * SPEED[i]) % 1.0);
            if (fx < 0) fx += 1;
            int x = (int) (fx * w), y = (int) (Y[i] * h), s = BIG[i] ? big : small;
            context.fill(x, y, x + s, y + s, a << 24 | 0xFFFFFF);
        }
        matrices.popMatrix();
    }
}
