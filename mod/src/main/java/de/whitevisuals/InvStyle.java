package de.whitevisuals;

import de.whitevisuals.mixin.HandledScreenAccessor;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.screen.slot.Slot;

/**
 * Eigenes Inventar-Aussehen (Modul „invstyle“): Fläche und Fächer statt der Spiel-Textur.
 * Fächer liegen genau dort, wo das Spiel sie hat (slot.x, slot.y), Bedienung bleibt gleich.
 */
public final class InvStyle {
    private InvStyle() {}

    /** Stil „chest“: wie die Kistenansicht (Stil und Farbe von dort), damit Inventar, Schnellleiste und Kisten zusammenpassen */
    static String style() {
        String style = Visuals.settings.get("invstyle.style");
        return style.equals("chest") ? ChestView.style() : style;
    }

    static int accent() {
        return Visuals.settings.get("invstyle.style").equals("chest") ? Visuals.settings.color("chestview.color") : Visuals.settings.color("invstyle.color");
    }

    static boolean on() {
        return Visuals.settings != null && Visuals.settings.enabled("invstyle");
    }

    /** Titelfarbe: auf dunklen Stilen hell; „light“ behält das Grau des Spiels */
    public static int titleColor(int color) {
        if (ChestView.active(net.minecraft.client.MinecraftClient.getInstance().currentScreen)) return ChestView.lightPanel() ? color : 0xFFE8E8EE;
        if (!on() || light(style())) return color; // helle Flächen: dunkle Schrift des Spiels
        return 0xFFE8E8EE;
    }

    /** true = gezeichnet, Spiel-Textur weglassen */
    public static boolean draw(DrawContext context, HandledScreen<?> screen) {
        if (ChestView.active(screen)) {
            ChestView.panel(context, screen);
            return true;
        }
        if (!on()) return false; // ohne Kistenansicht bekommen auch Kisten den Inventar-Stil
        paint(context, screen, style(), accent(), 1);
        return true;
    }

    /** helle Stile: dunkle Schrift des Spiels bleibt lesbar */
    static boolean light(String style) {
        return style.equals("light") || style.equals("frost");
    }

    /** Deckkraft beim Einblenden (Kistenansicht), wirkt auf jede Farbe */
    private static float fade = 1;

    private static int f(int argb) {
        return Math.round((argb >>> 24) * fade) << 24 | (argb & 0xFFFFFF);
    }

    /** Fläche und Fächer im Stil; gemeinsam für Inventar, Kisten und Kistenansicht */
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
            slot(context, style, accent, x + slot.x - 0.5f, y + slot.y - 0.5f); // 17 px mit 1 px Abstand
        }
        if (screen instanceof InventoryScreen) {
            // Fenster für die Spielerfigur und Pfeil zum Ergebnis der Werkbank
            int window = style.equals("light") ? 0xFF1C1C22 : 0xB0000000;
            Ui.round(context, x + 26, y + 8, 49, 70, 6, f(window));
            int arrow = style.equals("light") ? 0xFF8A8A94 : Ui.alpha(accent, 0.8f);
            context.fill(x + 135, y + 34, x + 145, y + 37, f(arrow));
            for (int i = 0; i < 5; i++) context.fill(x + 145 + i, y + 31 + i, x + 146 + i, y + 40 - i, f(arrow));
        }
        fade = 1;
    }

    /** Vorschau im Menü: Fläche mit 5 × 3 Fächern im gewählten Stil, einige Gegenstände darin; oben links bei x, y */
    static void preview(DrawContext context, int x, int y) {
        String style = style();
        int accent = accent();
        fade = 1;
        back(context, style, accent, x, y, 96, 62);
        net.minecraft.item.Item[] items = {net.minecraft.item.Items.DIAMOND_SWORD, net.minecraft.item.Items.GOLDEN_APPLE, net.minecraft.item.Items.ENDER_PEARL,
            net.minecraft.item.Items.TOTEM_OF_UNDYING, net.minecraft.item.Items.OAK_LOG, net.minecraft.item.Items.BOW, net.minecraft.item.Items.COOKED_BEEF};
        for (int row = 0; row < 3; row++) for (int col = 0; col < 5; col++) {
            float sx = x + 4 + col * 18, sy = y + 4 + row * 18;
            slot(context, style, accent, sx, sy);
            int i = row * 5 + col;
            if (i < items.length && (row + col) % 2 == 0) context.drawItem(new net.minecraft.item.ItemStack(items[i]), Math.round(sx + 0.5f), Math.round(sy + 0.5f));
        }
    }

    /** Fläche hinter dem Inventar je Stil */
    private static void back(DrawContext context, String style, int accent, int x, int y, int w, int h) {
        switch (style) {
            case "dark" -> Ui.round(context, x, y, w, h, 8, f(0xF5121520));
            case "light" -> {
                Ui.round(context, x, y, w, h, 8, f(0xF5F2F2F6));
                Ui.outline(context, x, y, w, h, 8, f(0xFFFFFFFF));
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
    }

    /** Kreativ: Suchfeld, Fenster der Figur (Inventar-Reiter) und Schiene des Scrollbalkens */
    public static void creative(DrawContext context, int x, int y, boolean search, boolean inventory, boolean scrollbar) {
        String style = style();
        boolean light = style.equals("light");
        if (search) {
            Ui.round(context, x + 80, y + 4, 91, 12, 4, light ? 0xFFDDDDE3 : 0xA0000000);
            Ui.outline(context, x + 80, y + 4, 91, 12, 4, light ? 0xFFC6C6CE : 0x33FFFFFF);
        }
        if (inventory) Ui.round(context, x + 73, y + 6, 32, 43, 5, light ? 0xFF1C1C22 : 0xB0000000);
        if (scrollbar) Ui.round(context, x + 175, y + 18, 12, 112, 4, light ? 0xFFDDDDE3 : 0x60000000);
    }

    /** Griff des Scrollbalkens; false = Spiel zeichnet seinen eigenen */
    public static boolean scroller(DrawContext context, int x, int y, int w, int h, boolean disabled) {
        if (!on()) return false;
        int accent = accent();
        boolean light = style().equals("light");
        int color = disabled ? (light ? 0xFFB8B8C0 : 0x40FFFFFF) : light ? 0xFF8A8A94 : Ui.alpha(accent, 0.85f);
        Ui.round(context, x + 1, y, w - 2, h, (w - 2) / 2f, color);
        return true;
    }

    /** Reiter oben und unten; der gewählte hell und mit der Fläche verbunden */
    public static boolean tab(DrawContext context, int x, int y, int w, int h, boolean selected) {
        if (!on()) return false;
        String style = style();
        int accent = accent();
        boolean light = style.equals("light");
        float tx = x + 1, ty = y + 2, tw = w - 2, th = h - 4;
        if (selected) {
            if (style.equals("neon")) Hud.glow(context, tx, ty, tw, th, 6, accent, 0.5f);
            Ui.round(context, tx, ty, tw, th, 6, light ? 0xFFF2F2F6 : style.equals("glass") ? Ui.alpha(accent, 0.35f) : 0xF21E1E25);
            Ui.outline(context, tx, ty, tw, th, 6, light ? 0xFFFFFFFF : Ui.alpha(accent, 0.9f));
        } else {
            Ui.round(context, tx, ty, tw, th, 6, light ? 0xE6DDDDE3 : 0xC0101014);
            Ui.outline(context, tx, ty, tw, th, 6, light ? 0xFFC6C6CE : 0x22FFFFFF);
        }
        return true;
    }

    /** Eat Helper: weicher Schein in Fachform (für das eigene Inventar-Design) */
    public static boolean eatHint(DrawContext context, int x, int y, int color) {
        if (!on()) return false;
        float pulse = 0.55f + 0.25f * (float) Math.sin(System.currentTimeMillis() / 220.0);
        Ui.round(context, x - 0.5f, y - 0.5f, 17, 17, 2, Ui.alpha(color, pulse * 0.6f));
        Ui.outline(context, x - 0.5f, y - 0.5f, 17, 17, 2, Ui.alpha(color, 0.95f));
        return true;
    }

    private static void slot(DrawContext context, String style, int accent, float x, float y) {
        switch (style) {
            case "dark" -> Ui.round(context, x, y, 17, 17, 2, f(0xFF212635));
            case "light" -> {
                Ui.round(context, x, y, 17, 17, 2, f(0xFFB4B4BE)); // dunkel genug für die weißen Stapelzahlen
                Ui.outline(context, x, y, 17, 17, 2, f(0xFF9C9CA6));
            }
            case "neon" -> {
                Ui.round(context, x, y, 17, 17, 2, f(0xFF0C0C10));
                Ui.outline(context, x, y, 17, 17, 2, f(Ui.alpha(accent, 0.29f)));
            }
            case "minimal" -> Ui.round(context, x, y, 17, 17, 2, f(0xA0000000));
            case "frost" -> Ui.round(context, x, y, 17, 17, 3, f(0xD04A4C55));
            case "smoke" -> {
                Ui.round(context, x, y, 17, 17, 2, f(Ui.alpha(0xFFFFFF, 0.1f)));
                Ui.outline(context, x, y, 17, 17, 2, f(Ui.alpha(0xFFFFFF, 0.1f)));
            }
            case "outline" -> Ui.outline(context, x, y, 17, 17, 2, f(Ui.alpha(accent, 0.4f)));
            case "carbon" -> {
                Ui.round(context, x, y, 17, 17, 2, f(0xFF0E0E12));
                Ui.outline(context, x, y, 17, 17, 2, f(0x1FFFFFFF));
            }
            default -> {
                Ui.round(context, x, y, 17, 17, 2, f(0x24FFFFFF));
                Ui.outline(context, x, y, 17, 17, 2, f(0x1FFFFFFF));
            }
        }
    }
}
