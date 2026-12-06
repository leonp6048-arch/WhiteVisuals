package de.whitevisuals;

import java.util.Locale;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.player.PlayerEntity;

/**
 * Modul „statusbars“: Leben, Hunger und Rüstung über der Schnellleiste in eigenen Stilen statt der Symbole des Spiels
 * (StatusBarsMixin). Je Anzeige fünf Stile auf derselben Fläche wie im Spiel (81 × 9): vanilla, bar (feiner Balken),
 * pill (Kapsel mit Zahl), segments (zehn Felder), numeric (Symbol und Zahl), icons (zehn eigene Symbole).
 */
public final class StatusBars {
    private StatusBars() {}

    private static final int W = 81;

    /** null = das Spiel zeichnet selbst */
    private static String style(String kind) {
        if (!Visuals.on("statusbars")) return null;
        String style = Visuals.settings.get("statusbars." + kind);
        return style.equals("vanilla") ? null : style;
    }

    /** Leben links über der Schnellleiste; true = gezeichnet */
    public static boolean health(DrawContext context, PlayerEntity player, int x, int y, float max, int health, int absorption) {
        String style = style("health");
        if (style == null) return false;
        int color = Visuals.settings.color("statusbars.healthcolor");
        // wenig Leben: pulsiert
        if (health <= 4) color = Ui.mix(color, 0xFFFFFF, 0.35f * (0.5f + 0.5f * (float) Math.sin(System.currentTimeMillis() / 140.0)));
        draw(context, style, Ui.Icon.HEART, x, y, health / 2f, Math.max(1, max / 2f), absorption / 2f, color, false);
        return true;
    }

    /** Hunger rechts über der Schnellleiste (right = rechte Kante) */
    public static boolean food(DrawContext context, PlayerEntity player, int top, int right) {
        String style = style("food");
        if (style == null) return false;
        var hunger = player.getHungerManager();
        draw(context, style, Ui.Icon.DROP, right - W, top, hunger.getFoodLevel() / 2f, 10, 0, Visuals.settings.color("statusbars.foodcolor"), true);
        return true;
    }

    /** Rüstung über dem Leben; ohne Rüstung nichts (wie im Spiel) */
    public static boolean armor(DrawContext context, PlayerEntity player, int y, int x) {
        String style = style("armor");
        if (style == null) return false;
        int armor = player.getArmor();
        if (armor > 0) draw(context, style, Ui.Icon.SHIELD, x, y, armor / 2f, 10, 0, Visuals.settings.color("statusbars.armorcolor"), false);
        return true;
    }

    /** value und max in ganzen Symbolen (10 = voll); extra: Zusatz (Absorption) in Gold; mirror: von rechts füllen */
    private static void draw(DrawContext context, String style, Ui.Icon icon, int x, int y, float value, float max, float extra, int color, boolean mirror) {
        float part = Math.max(0, Math.min(1, value / max)), plus = Math.max(0, Math.min(1, extra / max));
        int c = 0xFF000000 | color;
        switch (style) {
            case "bar" -> {
                Ui.round(context, x, y + 2, W, 5, 2.5f, 0x66000000);
                Ui.outline(context, x, y + 2, W, 5, 2.5f, 0x26FFFFFF);
                float fill = W * part;
                if (fill > 0) Ui.round(context, mirror ? x + W - fill : x, y + 2, fill, 5, 2.5f, c);
                if (plus > 0) Ui.round(context, x, y + 2, W * plus, 2, 1, 0xFFFFD23F);
            }
            case "pill" -> {
                Ui.round(context, x, y, W, 9, 4.5f, 0x8C000000);
                float fill = Math.max(9, W * part);
                if (part > 0) Ui.round(context, mirror ? x + W - fill : x, y, fill, 9, 4.5f, Ui.alpha(color, 0.75f));
                Ui.outline(context, x, y, W, 9, 4.5f, plus > 0 ? 0xFFFFD23F : 0x33FFFFFF);
                String text = number(value * 2) + (extra > 0 ? " +" + number(extra * 2) : "");
                Ui.text(context, text, x + (W - Ui.width(text)) / 2f, y + 1, 0xFFFFFFFF);
            }
            case "segments" -> {
                for (int i = 0; i < 10; i++) {
                    float sx = x + (mirror ? 9 - i : i) * 8.1f, filled = Math.max(0, Math.min(1, value - i));
                    Ui.round(context, sx, y + 1, 7, 7, 2, 0x59000000);
                    if (filled > 0) Ui.round(context, sx, y + 1 + 7 * (1 - filled), 7, 7 * filled, 2, c);
                    Ui.outline(context, sx, y + 1, 7, 7, 2, i < extra ? 0xFFFFD23F : 0x22FFFFFF);
                }
            }
            case "numeric" -> {
                String text = number(value * 2) + " / " + number(max * 2) + (extra > 0 ? "  +" + number(extra * 2) : "");
                float tx = mirror ? x + W - Ui.boldWidth(text) - 11 : x + 11;
                Ui.icon(context, icon, mirror ? x + W - 9 : x, y, 9, c);
                Ui.bold(context, text, tx, y + 1, 0xFFFFFFFF);
            }
            default -> { // icons: zehn eigene Symbole, halb gefüllte halb durchsichtig
                for (int i = 0; i < 10; i++) {
                    float sx = x + (mirror ? 9 - i : i) * 8;
                    float filled = Math.max(0, Math.min(1, value - i));
                    Ui.icon(context, icon, sx, y, 8, 0x40FFFFFF);
                    if (filled > 0) Ui.icon(context, icon, sx, y, 8, Ui.alpha(color, filled >= 1 ? 1 : 0.55f));
                    if (i < extra) Ui.icon(context, icon, sx, y - 1, 8, 0xB3FFD23F);
                }
            }
        }
    }

    private static String number(float v) {
        return v == Math.floor(v) ? String.valueOf((int) v) : String.format(Locale.ROOT, "%.1f", v);
    }
}
