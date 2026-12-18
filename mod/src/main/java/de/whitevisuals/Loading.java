package de.whitevisuals;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.MessageScreen;
import net.minecraft.client.gui.screen.ProgressScreen;
import net.minecraft.client.gui.screen.ReconfiguringScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.screen.world.LevelLoadingScreen;
import net.minecraft.text.Text;
import org.joml.Matrix3x2fStack;

/**
 * Ladebildschirme (Verbinden, Welt laden, Speichern, Server-Wechsel) im WhiteVisuals-Stil: Saturn im Sternenhimmel,
 * darunter Name, Status und eine feine Leiste. Fortschritt unbekannt = ein Lichtstück läuft durch die Leiste.
 */
public final class Loading {
    private static float shown = -1;
    private static long since, lastDraw;

    private Loading() {}

    /** Diese Bildschirme zeichnet Loading; Hintergrund des Spiels entfällt */
    public static boolean handles(Screen screen) {
        return Visuals.mainMenu() && (screen instanceof ConnectScreen || screen instanceof LevelLoadingScreen || screen instanceof ProgressScreen
            || screen instanceof MessageScreen || screen instanceof ReconfiguringScreen);
    }

    /** progress 0…1, unter 0 = unbekannt */
    public static void draw(DrawContext context, int width, int height, Text status, float progress) {
        long now = System.currentTimeMillis();
        String text = status == null ? "" : Ui.fit(status.getString(), Math.max(40, width - 32));
        if (now - lastDraw > 1000) since = now; // neuer Ladevorgang: wieder einblenden
        lastDraw = now;
        MainMenu.sky(0.5f, 0.36f, 0.13f);
        context.fillGradient(0, 0, width, height, 0x00000000, 0x8C000000);
        float appear = Math.min(1, (now - since) / 500f), ease = 1 - (1 - appear) * (1 - appear) * (1 - appear);
        float cx = width / 2f, y = Math.max(12, height * 0.5f - 43);
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(0, (1 - ease) * 8);
        String brand = "Aetheris";
        float bw = 18 + 5 + Ui.boldWidth(brand) * 1.3f;
        matrices.pushMatrix();
        matrices.translate(cx - bw / 2, y);
        Ui.logo(context, 0, -2, 16);
        matrices.translate(23, 0);
        matrices.scale(1.3f, 1.3f);
        Ui.bold(context, brand, 0, 0, Ui.alpha(0xFFFFFF, ease));
        matrices.popMatrix();
        // Status, bei Bedarf gekürzt
        while (Ui.width(text) > width - 40 && text.length() > 4) text = text.substring(0, text.length() - 2);
        Ui.text(context, text, cx - Ui.width(text) / 2f, y + 22, Ui.alpha(0xB8B8C2, ease));
        // Leiste: weich nachlaufender Wert, heller Kopf mit Schein
        float bar = Math.min(220, width - 60), bx = cx - bar / 2, by = y + 38;
        Ui.round(context, bx, by, bar, 2, 1, Ui.alpha(0xFFFFFF, 0.14f * ease));
        if (progress >= 0) {
            shown = shown < 0 || progress < shown - 0.3f ? progress : shown + (progress - shown) * 0.12f;
            float fill = Math.max(2, bar * Math.min(1, shown));
            Hud.glow(context, bx, by, fill, 2, 1, 0xFFFFFF, 0.5f * ease);
            Ui.round(context, bx, by, fill, 2, 1, Ui.alpha(0xFFFFFF, ease));
            String percent = Math.round(shown * 100) + " %";
            Ui.text(context, percent, cx - Ui.width(percent) / 2f, by + 7, Ui.alpha(0x8A8A94, ease));
        } else {
            shown = -1;
            float phase = ((now - since) % 1400) / 1400f, eased = phase * phase * (3 - 2 * phase), piece = bar * 0.22f;
            float from = bx - piece + (bar + piece) * eased, left = Math.max(bx, from), right = Math.min(bx + bar, from + piece);
            if (right > left) {
                Hud.glow(context, left, by, right - left, 2, 1, 0xFFFFFF, 0.45f * ease);
                Ui.round(context, left, by, right - left, 2, 1, Ui.alpha(0xFFFFFF, ease));
            }
        }
        matrices.popMatrix();
        String foot = "Aetheris " + UpdateCheck.current() + " " + MainMenu.EDITION + "  ·  Minecraft 1.21.11";
        Ui.text(context, foot, cx - Ui.width(foot) / 2f, height - 18, Ui.alpha(0x6C6C76, ease));
    }
}
