package de.whitevisuals;

import net.minecraft.client.gui.DrawContext;

/** Heller Modus für das, was das Spiel selbst zeichnet: Schnellleiste und Erfahrungsleiste */
public final class Blossom {
    private Blossom() {}

    private static final int SLOT = 0xE3B4C4, ROSE = 0xC56A88;

    /** Schnellleiste: true = gezeichnet, Textur des Spiels weglassen */
    public static boolean hotbar(DrawContext context, String texture, int x, int y) {
        if (!Ui.lightOn()) return false;
        int paper = 0xF0000000 | Ui.paper();
        switch (texture) {
            case "hud/hotbar" -> {
                Ui.round(context, x, y, 182, 22, 5, paper);
                for (int i = 0; i < 9; i++) Ui.round(context, x + 2 + i * 20, y + 2, 18, 18, 3, 0xFF000000 | SLOT);
            }
            case "hud/hotbar_selection" -> { // 24 px breit um das 18-px-Fach
                Ui.round(context, x + 1, y + 1, 22, 22, 5, 0xFF000000 | ROSE);
                Ui.round(context, x + 3, y + 3, 18, 18, 3, 0xFFFFF8FB);
            }
            case "hud/hotbar_offhand_left", "hud/hotbar_offhand_right" -> {
                int left = texture.endsWith("left") ? x : x + 7;
                Ui.round(context, left, y + 1, 22, 22, 5, paper);
                Ui.round(context, left + 2, y + 3, 18, 18, 3, 0xFF000000 | SLOT);
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Erfahrungsleiste: Grund (182 px) und Füllung */
    public static boolean xp(DrawContext context, int x, int y, int width, boolean filled) {
        if (!Ui.lightOn()) return false;
        Ui.round(context, x, y, width, 5, 2.5f, filled ? 0xFF000000 | ROSE : 0xF0000000 | Ui.paper());
        return true;
    }
}
