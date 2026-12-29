package de.whitevisuals;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import org.joml.Matrix3x2fStack;

/**
 * Startbildschirm des Spiels (statt Mojang Studios, SplashMixin): das gewählte Hintergrundbild des Hauptmenüs, Wortmarke, feine Leiste.
 * Er läuft, bevor die Ressourcen geladen sind: die Wortmarke kommt direkt aus dem Jar (textures/gui/splash/<Höhe>.png,
 * tools/splash.py) und wird 1:1 in Bildschirmpixeln gezeichnet, alles andere sind Flächen.
 */
public final class Splash {
    public static final int BLACK = 0xFF050507;
    /** Dieselbe Liste steht in tools/splash.py */
    private static final int[] HEIGHTS = {16, 20, 24, 28, 32, 36, 40, 48, 56, 64, 80, 96, 128};
    /** Höhe → Breite der geladenen Wortmarke, 0 = fehlt */
    private static final Map<Integer, Integer> WIDTHS = new HashMap<>();
    /** Unterkante der Wortmarke in Pixeln, für die Leiste darunter */
    private static int below = -1, size;

    private Splash() {}

    /** Sterne und Wortmarke, alpha 0…1 = Ein- und Ausblenden des Spiels */
    public static void logo(DrawContext context, float alpha) {
        Stars.draw(context, alpha * 0.7f);
        var window = MinecraftClient.getInstance().getWindow();
        int fw = window.getFramebufferWidth(), fh = window.getFramebufferHeight();
        pixels(context, () -> Scenery.still(context, fw, fh, alpha));
        size = Ui.nearest(HEIGHTS, Math.min(fh * 0.11f, fw * 0.6f / Ui.WORDMARK_ASPECT)); // Schreibschrift-Wortmarke
        int width = load(size);
        if (width == 0) return;
        int left = (fw - width) / 2, top = Math.round(fh * 0.46f - size / 2f);
        below = top + size;
        pixels(context, () -> context.drawTexture(RenderPipelines.GUI_TEXTURED, Identifier.of("whitevisuals", "splash/" + size),
            left, top, 0, 0, width, size, width, size, Math.round(alpha * 255) << 24 | 0xFFFFFF));
    }

    /** Leiste unter der Wortmarke: blasse Spur, weißer Fortschritt */
    public static void bar(DrawContext context, float progress, float alpha) {
        var window = MinecraftClient.getInstance().getWindow();
        int fw = window.getFramebufferWidth(), fh = window.getFramebufferHeight();
        int length = Math.round(Math.min(fw * 0.26f, size * Ui.WORDMARK_ASPECT)), thick = Math.max(2, Math.round((float) window.getScaleFactor()));
        int left = (fw - length) / 2, top = (below < 0 ? Math.round(fh * 0.5f) : below) + Math.max(18, size);
        int a = Math.round(Math.max(0, Math.min(1, alpha)) * 255);
        pixels(context, () -> {
            context.fill(left, top, left + length, top + thick, Math.round(a * 0.24f) << 24 | 0xFFFFFF);
            context.fill(left, top, left + Math.round(length * Math.max(0, Math.min(1, progress))), top + thick, a << 24 | Scenery.tint());
        });
    }

    /** Zeichnet in echten Bildschirmpixeln statt GUI-Einheiten */
    private static void pixels(DrawContext context, Runnable draw) {
        Matrix3x2fStack matrices = context.getMatrices();
        float gui = (float) MinecraftClient.getInstance().getWindow().getScaleFactor();
        matrices.pushMatrix();
        matrices.identity();
        matrices.scale(1 / gui, 1 / gui);
        draw.run();
        matrices.popMatrix();
    }

    /** Wortmarke einmal aus dem Jar laden und anmelden; Breite oder 0 */
    private static int load(int height) {
        return WIDTHS.computeIfAbsent(height, h -> {
            try (InputStream in = Splash.class.getResourceAsStream("/assets/whitevisuals/textures/gui/splash/" + h + ".png")) {
                if (in == null) return 0;
                NativeImage image = NativeImage.read(in);
                Identifier id = Identifier.of("whitevisuals", "splash/" + h);
                MinecraftClient.getInstance().getTextureManager().registerTexture(id, new NativeImageBackedTexture(id::toString, image));
                return image.getWidth();
            } catch (Exception broken) {
                return 0; // ohne Wortmarke bleiben Sterne und Leiste
            }
        });
    }
}
