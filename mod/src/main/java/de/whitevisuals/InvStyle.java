package de.whitevisuals;

import de.whitevisuals.mixin.HandledScreenAccessor;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.screen.slot.Slot;

/**
 * Aussehen von Inventar (Modul „invstyle“) und Kistenansicht (Modul „chestview“): Fläche und Fächer statt der Spiel-Textur.
 * Fächer liegen genau dort, wo das Spiel sie hat (slot.x, slot.y), Bedienung bleibt gleich.
 */
public final class InvStyle {
    private InvStyle() {}

    /** Titelfarbe: auf dunklen Stilen hell; helle behalten das Grau des Spiels */
    public static int titleColor(int color) {
        var screen = net.minecraft.client.MinecraftClient.getInstance().currentScreen;
        if (own(screen)) return style().equals("sakura") ? 0xFFAF5271 : light(style()) ? color : 0xFFE8E8EE;
        if (!ChestView.active(screen)) return color;
        return Ui.lightOn() ? 0xFFAF5271 : ChestView.lightPanel() ? color : 0xFFE8E8EE;
    }

    /** true = gezeichnet, Spiel-Textur weglassen */
    public static boolean draw(DrawContext context, HandledScreen<?> screen) {
        if (own(screen)) {
            size = Visuals.settings.number("invstyle.invslot");
            paint(context, screen, style(), style().equals("sakura") && Visuals.settings.get("invstyle.color").equals("accent") ? 0xC56A88 : Visuals.settings.color("invstyle.color"),
                Visuals.settings.number("invstyle.opacity") / 100);
            size = SIZE;
            return true;
        }
        if (!ChestView.active(screen)) return false;
        ChestView.panel(context, screen);
        return true;
    }

    /** Eigenes Inventar mit eingeschaltetem Modul */
    private static boolean own(net.minecraft.client.gui.screen.Screen screen) {
        return screen instanceof InventoryScreen && Visuals.settings != null && Visuals.settings.enabled("invstyle");
    }

    private static String style() {
        String style = Visuals.settings.get("invstyle.style");
        return style.equals("hbauto") ? Ui.lightOn() ? "sakura" : "glass" : style;
    }

    /** Kante der Fächer; der Gegenstand darin hat 16 */
    private static final float SIZE = 16;
    private static float size = SIZE;

    /** helle Stile: dunkle Schrift des Spiels bleibt lesbar */
    static boolean light(String style) {
        return style.equals("light") || style.equals("frost");
    }

    /** Deckkraft beim Einblenden (Kistenansicht), wirkt auf jede Farbe */
    private static float fade = 1;

    private static int f(int argb) {
        return Math.round((argb >>> 24) * fade) << 24 | (argb & 0xFFFFFF);
    }

    /** Fläche und Fächer im Stil */
    static void paint(DrawContext context, HandledScreen<?> screen, String style, int accent, float opacity) {
        fade = opacity;
        HandledScreenAccessor at = (HandledScreenAccessor) screen;
        int x = at.whitevisuals$x(), y = at.whitevisuals$y(), w = at.whitevisuals$width(), h = at.whitevisuals$height();
        back(context, style, accent, x, y, w, h);
        if (screen instanceof net.minecraft.client.gui.screen.ingame.GenericContainerScreen chest) {
            float divider = y + 18 + chest.getScreenHandler().getRows() * 18;
            Ui.round(context, x + 7, divider, w - 14, 1, 0.5f, Ui.alpha(accent, 0.46f * fade));
            Ui.round(context, x + 7, y + h - 25, w - 14, 19, 3, Ui.alpha(accent, 0.13f * fade));
        }
        for (Slot slot : screen.getScreenHandler().slots) {
            if (!slot.isEnabled()) continue;
            slot(context, style, accent, x + slot.x + 8 - size / 2, y + slot.y + 8 - size / 2);
        }
        if (screen instanceof InventoryScreen) { // Fenster für die Spielerfigur, Pfeil zum Ergebnis der Werkbank
            boolean pink = style.equals("sakura");
            Ui.round(context, x + 26, y + 8, 49, 70, 6, f(pink ? 0xFFF3D3DE : style.equals("light") ? 0xFF1C1C22 : 0x90000000));
            int arrow = f(pink ? 0xFFC56A88 : light(style) ? 0xFF6A6A74 : Ui.alpha(accent, 0.8f));
            context.fill(x + 135, y + 34, x + 145, y + 37, arrow);
            for (int i = 0; i < 5; i++) context.fill(x + 145 + i, y + 31 + i, x + 146 + i, y + 40 - i, arrow);
        }
        fade = 1;
    }

    /** Fläche hinter den Fächern je Stil */
    private static void back(DrawContext context, String style, int accent, int x, int y, int w, int h) {
        Ui.ownStyle = style.equals("carbon");
        switch (style) {
            case "dark" -> Ui.round(context, x, y, w, h, 8, f(0xF5121520));
            case "light" -> {
                Ui.round(context, x, y, w, h, 8, f(0xF5F2F2F6));
                Ui.outline(context, x, y, w, h, 8, f(0xFFFFFFFF));
            }
            case "sakura" -> {
                Ui.round(context, x, y, w, h, 8, f(0xF5FCEDF3));
                Ui.outline(context, x, y, w, h, 8, f(0xFFF3CBD9));
            }
            case "neon" -> {
                Hud.glow(context, x, y, w, h, 10, accent, 0.24f * fade);
                Ui.round(context, x, y, w, h, 10, f(0xF4050507));
                Ui.outline(context, x, y, w, h, 10, Ui.alpha(accent, 0.9f * fade));
            }
            case "minimal" -> { } // keine Fläche, nur Fächer
            case "frost" -> { // helles Milchglas mit dunklen Fächern
                Ui.round(context, x, y, w, h, 8, f(0xC8C9CBD2));
                Ui.outline(context, x, y, w, h, 8, f(0xB3FFFFFF));
            }
            case "outline" -> Ui.outline(context, x, y, w, h, 9, Ui.alpha(accent, 0.85f * fade)); // nur ein feiner Rahmen
            case "smoke" -> { // dunkles Rauchglas, feiner heller Rand
                Ui.round(context, x, y, w, h, 9, Ui.alpha(0x101524, 0.86f * fade));
                Ui.outline(context, x, y, w, h, 9, Ui.alpha(0xFFFFFF, 0.12f * fade));
            }
            case "carbon" -> { // tiefschwarz mit Sternen, Rand in der Farbe
                Ui.black(context, x, y, w, h, 9, accent, 0.96f * fade);
                Ui.outline(context, x, y, w, h, 9, Ui.alpha(accent, 0.45f * fade));
            }
            default -> Ui.card(context, x, y, w, h, 10, accent, 0.92f * fade); // glass
        }
        Ui.ownStyle = false;
    }

    private static void slot(DrawContext context, String style, int accent, float x, float y) {
        switch (style) {
            case "dark" -> Ui.round(context, x, y, size, size, 4, f(0xFF212635));
            case "light" -> {
                Ui.round(context, x, y, size, size, 4, f(0xFFB4B4BE)); // dunkel genug für die weißen Stapelzahlen
                Ui.outline(context, x, y, size, size, 4, f(0xFF9C9CA6));
            }
            case "sakura" -> {
                Ui.round(context, x, y, size, size, 4, f(0xFFE3B4C4)); // dunkel genug für die weißen Stapelzahlen
                Ui.outline(context, x, y, size, size, 4, f(0xFFD59BB0));
            }
            case "neon" -> {
                Ui.round(context, x, y, size, size, 4, f(0xFF0C0C10));
                Ui.outline(context, x, y, size, size, 4, f(Ui.alpha(accent, 0.29f)));
            }
            case "minimal" -> Ui.round(context, x, y, size, size, 4, f(0xA0000000));
            case "frost" -> Ui.round(context, x, y, size, size, 4, f(0xD04A4C55));
            case "smoke" -> {
                Ui.round(context, x, y, size, size, 4, f(Ui.alpha(0xFFFFFF, 0.1f)));
                Ui.outline(context, x, y, size, size, 4, f(Ui.alpha(0xFFFFFF, 0.1f)));
            }
            case "outline" -> Ui.outline(context, x, y, size, size, 4, f(Ui.alpha(accent, 0.4f)));
            case "carbon" -> {
                Ui.round(context, x, y, size, size, 4, f(0xFF0E0E12));
                Ui.outline(context, x, y, size, size, 4, f(0x1FFFFFFF));
            }
            default -> {
                Ui.round(context, x, y, size, size, 4, f(0x24FFFFFF));
                Ui.outline(context, x, y, size, size, 4, f(0x1FFFFFFF));
            }
        }
    }
}
