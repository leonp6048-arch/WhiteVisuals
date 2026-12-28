package de.whitevisuals;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.OrderedText;

/** Kacheln des Spiels oben rechts (Fortschritt, Rezept, System, Tutorial) im Stil unserer Meldungen, dunkel und hell */
public final class Toasts {
    private Toasts() {}

    private static void styled(Runnable part) {
        Ui.clean = Visuals.settings.get("design.hudstyle").equals("hudclean");
        Ui.hudText(true);
        Ui.light = Ui.lightOn();
        try {
            part.run();
        } finally {
            Ui.clean = Ui.light = false;
            Ui.hudText(false);
        }
    }

    /** Karte statt der Textur; false = Einstellungen noch nicht geladen, das Spiel zeichnet selbst */
    public static boolean card(DrawContext context, int w, int h) {
        if (Visuals.settings == null) return false;
        styled(() -> Ui.card(context, 1, 1, w - 3, h - 2, 8, Visuals.settings.color("design.accent"), 1));
        return true;
    }

    /** Das Spiel schreibt Titel bunt und den Text darunter weiß oder schwarz: Titel wird Akzent und fett, Text hell */
    public static boolean text(DrawContext context, OrderedText line, int x, int y, int argb) {
        if (Visuals.settings == null) return false;
        StringBuilder plain = new StringBuilder();
        line.accept((index, style, code) -> {
            plain.appendCodePoint(code);
            return true;
        });
        int rgb = argb & 0xFFFFFF;
        float alpha = (argb >>> 24) / 255f;
        boolean body = rgb == 0xFFFFFF || rgb == 0;
        styled(() -> {
            if (body) Ui.text(context, plain.toString(), x, y, Ui.alpha(0xD2D8E2, alpha));
            else Ui.bold(context, plain.toString(), x, y, Ui.alpha(Visuals.settings.color("design.accent"), alpha));
        });
        return true;
    }
}
