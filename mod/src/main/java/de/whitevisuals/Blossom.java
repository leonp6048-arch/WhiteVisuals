package de.whitevisuals;

import net.minecraft.client.gui.DrawContext;

/**
 * Schnellleiste und Erfahrungsleiste. Modul „hotbar“: Stil, Größe und Rundung der Fächer, Deckkraft, Farbe.
 * Ohne das Modul zeichnet das Spiel sie selbst, im hellen Modus steht dort die rosa Leiste.
 */
public final class Blossom {
    private Blossom() {}

    private static final int ROSE = 0xC56A88;

    /** Grund, Fach, gewähltes Fach (ARGB, 0 = nichts) und ob das Fach nur ein Rahmen ist */
    private record Look(int back, int slot, int chosen, boolean line) {}

    private static boolean on() {
        return Visuals.settings != null && Visuals.settings.enabled("hotbar");
    }

    /** Gewählter Stil oder null = Spiel zeichnet selbst */
    private static String style() {
        String style = on() ? Visuals.settings.get("hotbar.style") : Ui.lightOn() ? "sakura" : "hbgame";
        if (style.equals("hbauto")) style = Ui.lightOn() ? "sakura" : "glass";
        return style.equals("hbgame") ? null : style;
    }

    private static Look look(String style) {
        return switch (style) {
            case "sakura" -> new Look(0xF0000000 | Ui.PETAL, 0xFFE3B4C4, 0xFFFFF8FB, false);
            case "light" -> new Look(0xF0F2F2F6, 0xFFB4B4BE, 0xFFFFFFFF, false);
            case "dark" -> new Look(0xF5121520, 0xFF212635, 0xFF343B50, false);
            case "smoke" -> new Look(0xB8101524, 0x1FFFFFFF, 0x40FFFFFF, false);
            case "minimal" -> new Look(0, 0x90000000, 0xB0000000, false);
            case "outline" -> new Look(0, 0x70FFFFFF, 0x24FFFFFF, true);
            default -> new Look(0x70101216, 0x24FFFFFF, 0x46FFFFFF, false); // glass
        };
    }

    private static int accent(String style) {
        boolean own = on() && !Visuals.settings.get("hotbar.color").equals("accent");
        return own ? Visuals.settings.color("hotbar.color") : style.equals("sakura") ? ROSE : on() ? Visuals.settings.color("hotbar.color") : ROSE;
    }

    private static int faded(int argb) {
        return on() ? Math.round((argb >>> 24) * Visuals.settings.number("hotbar.opacity") / 100) << 24 | argb & 0xFFFFFF : argb;
    }

    /** Fach mittig um den 16-px-Gegenstand bei x, y */
    private static void slot(DrawContext context, Look look, float x, float y) {
        float size = on() ? Visuals.settings.number("hotbar.hbslot") : 16, r = on() ? Visuals.settings.number("hotbar.hbround") : 4;
        if (look.line) Ui.outline(context, x + 8 - size / 2, y + 8 - size / 2, size, size, r, faded(look.slot));
        else Ui.round(context, x + 8 - size / 2, y + 8 - size / 2, size, size, r, faded(look.slot));
    }

    /** Schnellleiste: true = gezeichnet, Textur des Spiels weglassen */
    public static boolean hotbar(DrawContext context, String texture, int x, int y) {
        String style = style();
        if (style == null) return false;
        Look look = look(style);
        switch (texture) {
            case "hud/hotbar" -> {
                Ui.round(context, x, y, 182, 22, 6, faded(look.back));
                for (int i = 0; i < 9; i++) slot(context, look, x + 3 + i * 20, y + 3);
            }
            case "hud/hotbar_selection" -> { // 24 px breit, der Gegenstand liegt bei 4 … 20
                float size = Math.max(18, (on() ? Visuals.settings.number("hotbar.hbslot") : 16) + 2), r = (on() ? Visuals.settings.number("hotbar.hbround") : 4) + 1;
                Ui.round(context, x + 12 - size / 2, y + 12 - size / 2, size, size, r, faded(look.chosen));
                Ui.outline(context, x + 11.5f - size / 2, y + 11.5f - size / 2, size + 1, size + 1, r + 0.5f, 0xFF000000 | accent(style));
            }
            case "hud/hotbar_offhand_left", "hud/hotbar_offhand_right" -> {
                int left = texture.endsWith("left") ? x : x + 7;
                Ui.round(context, left, y + 1, 22, 22, 6, faded(look.back));
                slot(context, look, left + 3, y + 4);
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Erfahrungsleiste: Grund (182 px) und Füllung */
    public static boolean xp(DrawContext context, int x, int y, int width, boolean filled) {
        String style = style();
        if (style == null || on() && !Visuals.settings.on("hotbar.hbxp")) return false;
        int back = look(style).back;
        Ui.round(context, x, y, width, 5, 2.5f, filled ? 0xFF000000 | accent(style) : faded(back == 0 ? 0x80000000 : back));
        return true;
    }
}
