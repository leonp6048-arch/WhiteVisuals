package de.whitevisuals;

import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.util.Identifier;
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
        // immer der aktuelle Stand des Spielers (das Spiel reicht einen verzögerten Wert für sein Blinken herein)
        health = net.minecraft.util.math.MathHelper.ceil(player.getHealth());
        absorption = net.minecraft.util.math.MathHelper.ceil(player.getAbsorptionAmount());
        max = player.getMaxHealth();
        int color = Visuals.settings.color("statusbars.healthcolor");
        // wenig Leben: pulsiert
        if (health <= 4 && Visuals.settings.on("statusbars.lowpulse")) color = Ui.mix(color, 0xFFFFFF, 0.35f * (0.5f + 0.5f * (float) Math.sin(System.currentTimeMillis() / 140.0)));
        if (style.equals("pixel")) pixels(context, HEART, x, y, health / 2f, Math.min(10, Math.max(1, max / 2f)), absorption / 2f, color, false);
        else draw(context, style, Ui.Icon.HEART, x, y, health / 2f, Math.max(1, max / 2f), absorption / 2f, color, false);
        return true;
    }

    /** Hunger rechts über der Schnellleiste (right = rechte Kante) */
    public static boolean food(DrawContext context, PlayerEntity player, int top, int right) {
        String style = style("food");
        if (style == null) return false;
        var hunger = player.getHungerManager();
        int color = Visuals.settings.color("statusbars.foodcolor");
        if (style.equals("pixel")) pixels(context, foodIcon(), right - W, top, hunger.getFoodLevel() / 2f, 10, 0, color, true);
        else draw(context, style, Ui.Icon.DROP, right - W, top, hunger.getFoodLevel() / 2f, 10, 0, color, true);
        return true;
    }

    /** Rüstung über dem Leben; ohne Rüstung nichts (wie im Spiel) */
    public static boolean armor(DrawContext context, PlayerEntity player, int y, int x) {
        String style = style("armor");
        if (style == null) return false;
        int armor = player.getArmor();
        int color = Visuals.settings.color("statusbars.armorcolor");
        if (armor > 0 && style.equals("pixel")) pixels(context, CHEST, x, y, armor / 2f, 10, 0, color, false);
        else if (armor > 0) draw(context, style, Ui.Icon.SHIELD, x, y, armor / 2f, 10, 0, color, false);
        return true;
    }

    /** Erfahrungsleiste (182 × 5 wie im Spiel); true = gezeichnet */
    public static boolean xp(DrawContext context, PlayerEntity player) {
        String style = style("xp");
        if (style == null) return false;
        xpBar(context, style, context.getScaledWindowWidth() / 2 - 91, context.getScaledWindowHeight() - 29, Math.max(0, Math.min(1, player.experienceProgress)));
        return true;
    }

    /** Erfahrungsleiste 182 × 5 an (x, y), part = Füllung 0…1 */
    private static void xpBar(DrawContext context, String style, int x, int y, float part) {
        int a = Visuals.settings.color("statusbars.xpcolor"), b = Visuals.settings.color("statusbars.xpcolor2");
        double t = System.currentTimeMillis() / 1000.0;
        int fill = Math.round(182 * part);
        switch (style) {
            case "vine" -> { // Ranke mit Blättern und kleinen Blüten, gefüllt wird sie grün und die Blüten leuchten
                for (int i = 0; i < 182; i++) {
                    int vy = y + 2 + (int) Math.round(Math.sin(i / 7.0) * 1.2);
                    context.fill(x + i, vy, x + i + 1, vy + 1, i < fill ? 0xFF000000 | a : 0xFF2C3A2A);
                    if (i % 14 == 4) context.fill(x + i, vy - 1, x + i + 2, vy, i < fill ? 0xFF000000 | Ui.mix(a, 0x000000, 0.25f) : 0xFF3A4A36);
                    if (i % 28 == 18) { // Blüte: kleines Kreuz
                        int c = i < fill ? 0xFF000000 | Ui.mix(b, 0xFFFFFF, 0.6f) : 0xFF6A6A70;
                        context.fill(x + i - 1, vy, x + i + 2, vy + 1, c);
                        context.fill(x + i, vy - 1, x + i + 1, vy + 2, c);
                    }
                }
            }
            case "dotted" -> {
                for (int i = 0; i < 26; i++) {
                    float dx = x + 1 + i * 7;
                    Ui.round(context, dx, y + 0.5f, 4, 4, 2, i * 7 < fill ? 0xFF000000 | Ui.mix(a, b, i / 25f) : 0x59000000);
                }
            }
            default -> {
                Ui.round(context, x, y, 182, 5, 1, 0x8C000000);
                Ui.outline(context, x, y, 182, 5, 1, 0x1FFFFFFF);
                for (int i = 0; i < fill; i++) {
                    int c = switch (style) {
                        case "gradient" -> Ui.mix(a, b, i / 181f);
                        case "rainbow" -> java.awt.Color.HSBtoRGB((float) ((i / 182.0 - t * 0.15) % 1 + 1) % 1, 0.65f, 1f) & 0xFFFFFF;
                        case "striped" -> ((i + (int) (t * 12)) / 3) % 2 == 0 ? a : Ui.mix(a, 0xFFFFFF, 0.35f);
                        default -> a;
                    };
                    int top = i == 0 || i == fill - 1 ? 1 : 0; // runde Enden
                    context.fill(x + i, y + 1 + top, x + i + 1, y + 4 - top, 0xFF000000 | c);
                }
                if (fill > 2) context.fill(x + 1, y + 1, x + fill - 1, y + 2, 0x40FFFFFF); // Glanz oben
            }
        }
    }

    /** Menü-Vorschau: Rüstung, Leben, Hunger und Erfahrung mit Beispielwerten im gewählten Stil (81 breit, etwa 44 hoch) */
    public static void preview(DrawContext context, int x, int y) {
        Settings s = Visuals.settings;
        row(context, s.get("statusbars.armor"), "armor", x, y, 6, 0, s.color("statusbars.armorcolor"), false);
        row(context, s.get("statusbars.health"), "health", x, y + 12, 7, 2, s.color("statusbars.healthcolor"), false);
        row(context, s.get("statusbars.food"), "food", x, y + 24, 6.5f, 0, s.color("statusbars.foodcolor"), true);
        var matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x, y + 38);
        matrices.scale(81 / 182f, 81 / 182f * 1.6f);
        String xp = s.get("statusbars.xp");
        if (xp.equals("vanilla")) {
            context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, Identifier.ofVanilla("hud/experience_bar_background"), 0, 0, 182, 5);
            context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, Identifier.ofVanilla("hud/experience_bar_progress"), 182, 5, 0, 0, 0, 0, 113, 5);
        } else xpBar(context, xp, 0, 0, 0.62f);
        matrices.popMatrix();
    }

    /** Eine Zeile der Vorschau; value in Symbolen (10 = voll), extra = Absorption */
    private static void row(DrawContext context, String style, String kind, int x, int y, float value, float extra, int color, boolean mirror) {
        if (style.equals("vanilla")) {
            String base = kind.equals("health") ? "hud/heart/" : "hud/" + kind + "_";
            for (int i = 0; i < 10; i++) {
                int sx = x + (mirror ? 9 - i : i) * 8;
                float filled = value - i;
                String back = kind.equals("health") ? "hud/heart/container" : base + "empty";
                context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, Identifier.ofVanilla(back), sx, y, 9, 9);
                if (filled > 0) context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, Identifier.ofVanilla(base + (filled >= 1 ? "full" : "half")), sx, y, 9, 9);
            }
            return;
        }
        if (style.equals("pixel")) pixels(context, kind.equals("health") ? HEART : kind.equals("armor") ? CHEST : foodIcon(), x, y, value, 10, extra, color, mirror);
        else draw(context, style, kind.equals("health") ? Ui.Icon.HEART : kind.equals("armor") ? Ui.Icon.SHIELD : Ui.Icon.DROP, x, y, value, 10, extra, color, mirror);
    }

    /** Stufe über der Erfahrungsleiste; false = das Spiel zeichnet sie */
    public static boolean level(DrawContext context, int level) {
        if (!Visuals.on("statusbars") || Visuals.settings.get("statusbars.level").equals("vanilla")) return false;
        String mode = Visuals.settings.get("statusbars.level");
        if (mode.equals("hidden")) return true;
        String text = String.valueOf(level);
        int color = 0xFF000000 | Visuals.settings.color("statusbars.xpcolor");
        float x = (context.getScaledWindowWidth() - Ui.boldWidth(text)) / 2f, y = context.getScaledWindowHeight() - 37;
        if (mode.equals("outline")) for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) Ui.bold(context, text, x + d[0], y + d[1], 0xFF000000);
        else Ui.bold(context, text, x + 0.7f, y + 0.7f, 0xA0000000);
        Ui.bold(context, text, x, y, color);
        return true;
    }

    // Pixel-Symbole 9 × 9: o Rand, c Farbe, h Licht, s Schatten, w Knochen/Stiel, g Blatt
    private static final String[] HEART = {".ooo.ooo.", "ohhcoccco", "ohcccccso", "occcccsso", ".occccso.", "..occso..", "...oso...", "....o....", "........."};
    private static final String[] CHEST = {".oo...oo.", "ohcooocco", "ohcccccso", ".ohcccso.", ".occccso.", ".occccso.", ".ocsssso.", ".ooooooo.", "........."};
    private static final Map<String, String[]> FOOD = Map.of(
        "drumstick", new String[] {".....ooo.", "....ohcco", "...ohccso", "...occsso", "..oocsso.", ".owoooo..", "owwo.....", ".oo......", "........."},
        "mushroom", new String[] {"..ooooo..", ".ocwccco.", "occcccwco", "owcccccco", "ooooooooo", "..owwwo..", "..owwwo..", "..ooooo..", "........."},
        "moon", new String[] {"...ooo...", "..ohco...", ".ohco....", ".occo....", ".occo....", ".occso.o.", "..ocsssoo", "...oooo..", "........."},
        "gem", new String[] {"..ooooo..", ".ohhccco.", "ohhccccso", ".ochccso.", "..occso..", "...oso...", "....o....", ".........", "........."},
        "apple", new String[] {"....og...", "..ooooo..", ".ohcccco.", "ohcccccso", "occcccsso", "occccssso", ".occssso.", "..ooooo..", "........."},
        "heart", HEART);

    private static String[] foodIcon() {
        return FOOD.getOrDefault(Visuals.settings.get("statusbars.foodicon"), FOOD.get("drumstick"));
    }

    /** Zehn Pixel-Symbole wie im Spiel (8 Einheiten Abstand), halbe Symbole links gefüllt; leer = dunkelgrau */
    private static void pixels(DrawContext context, String[] icon, int x, int y, float value, float max, float extra, int color, boolean mirror) {
        int count = Math.round(max);
        for (int i = 0; i < count; i++) {
            int sx = x + (mirror ? 9 - i : i) * 8;
            float filled = Math.max(0, Math.min(1, value - i));
            boolean gold = i < extra;
            for (int row = 0; row < 9; row++) for (int col = 0; col < 9; col++) {
                char p = icon[row].charAt(col);
                if (p == '.') continue;
                boolean lit = gold || filled >= 1 || filled > 0 && (mirror ? col >= 4 : col <= 4);
                int base = gold ? absorb() : lit ? color : Visuals.settings.color("statusbars.emptycolor");
                int c = switch (p) {
                    case 'o' -> Ui.mix(base, 0x000000, 0.8f);
                    case 'h' -> Ui.mix(base, 0xFFFFFF, lit ? 0.5f : 0.15f);
                    case 's' -> Ui.mix(base, 0x000000, 0.35f);
                    case 'w' -> lit ? 0xF2ECDD : 0x6A6A70;
                    case 'g' -> lit ? 0x4CAF50 : 0x3A4A36;
                    default -> base;
                };
                context.fill(sx + col, y + row, sx + col + 1, y + row + 1, 0xFF000000 | c);
            }
        }
    }

    /** Farbe leerer Symbole und Hintergründe (einstellbar), mit Deckkraft */
    private static int empty(float alpha) {
        return Ui.alpha(Visuals.settings.color("statusbars.emptycolor"), alpha);
    }

    /** Farbe der Absorption (goldene Herzen), einstellbar */
    private static int absorb() {
        return Visuals.settings.color("statusbars.absorbcolor");
    }

    private static int gold() {
        return 0xFF000000 | absorb();
    }

    /** value und max in ganzen Symbolen (10 = voll); extra: Zusatz (Absorption) in Gold; mirror: von rechts füllen */
    private static void draw(DrawContext context, String style, Ui.Icon icon, int x, int y, float value, float max, float extra, int color, boolean mirror) {
        float part = Math.max(0, Math.min(1, value / max)), plus = Math.max(0, Math.min(1, extra / max));
        int c = 0xFF000000 | color;
        boolean light = Ui.light;
        Ui.light = light || Ui.lightOn() && !style.equals("numeric"); // Zahlen ohne Fläche stehen direkt vor der Welt
        switch (style) {
            case "bar" -> {
                Ui.round(context, x, y + 2, W, 5, 1, empty(0.55f));
                Ui.outline(context, x, y + 2, W, 5, 1, 0x26FFFFFF);
                float fill = W * part;
                if (fill > 0) Ui.round(context, mirror ? x + W - fill : x, y + 2, fill, 5, 1, c);
                if (plus > 0) Ui.round(context, x, y + 2, W * plus, 2, 1, gold());
            }
            case "pill" -> {
                Ui.round(context, x, y, W, 9, 1.5f, empty(0.7f));
                float fill = Math.max(9, W * part);
                if (part > 0) Ui.round(context, mirror ? x + W - fill : x, y, fill, 9, 1.5f, Ui.alpha(color, 0.75f));
                Ui.outline(context, x, y, W, 9, 1.5f, plus > 0 ? gold() : 0x33FFFFFF);
                String text = number(value * 2) + (extra > 0 ? " +" + number(extra * 2) : "");
                Ui.text(context, text, x + (W - Ui.width(text)) / 2f, y + 1, 0xFFFFFFFF);
            }
            case "segments" -> {
                for (int i = 0; i < 10; i++) {
                    float sx = x + (mirror ? 9 - i : i) * 8.1f, filled = Math.max(0, Math.min(1, value - i));
                    Ui.round(context, sx, y + 1, 7, 7, 2, empty(0.5f));
                    if (filled > 0) Ui.round(context, sx, y + 1 + 7 * (1 - filled), 7, 7 * filled, 2, c);
                    Ui.outline(context, sx, y + 1, 7, 7, 2, i < extra ? gold() : 0x22FFFFFF);
                }
            }
            case "numeric" -> {
                String text = number(value * 2) + " / " + number(max * 2) + (extra > 0 ? "  +" + number(extra * 2) : "");
                float tx = mirror ? x + W - Ui.boldWidth(text) - 11 : x + 11;
                Ui.icon(context, icon, mirror ? x + W - 9 : x, y, 9, c);
                Ui.bold(context, text, tx, y + 1, 0xFFFFFFFF);
            }
            case "minimal" -> { // zehn ruhige Punkte, der angebrochene halb
                for (int i = 0; i < 10; i++) {
                    float sx = x + 1 + (mirror ? 9 - i : i) * 8, filled = Math.max(0, Math.min(1, value - i));
                    Ui.round(context, sx, y + 2, 6, 6, 3, empty(0.8f));
                    if (filled > 0) Ui.round(context, sx, y + 2, 6, 6, 3, Ui.alpha(color, filled >= 1 ? 1 : 0.5f));
                    if (i < extra) Ui.outline(context, sx - 0.5f, y + 1.5f, 7, 7, 3.5f, gold());
                }
            }
            default -> { // icons: zehn eigene Symbole, halb gefüllte halb durchsichtig
                for (int i = 0; i < 10; i++) {
                    float sx = x + (mirror ? 9 - i : i) * 8;
                    float filled = Math.max(0, Math.min(1, value - i));
                    Ui.icon(context, icon, sx, y, 8, empty(0.8f));
                    if (filled > 0) Ui.icon(context, icon, sx, y, 8, Ui.alpha(color, filled >= 1 ? 1 : 0.55f));
                    if (i < extra) Ui.icon(context, icon, sx, y - 1, 8, Ui.alpha(absorb(), 0.7f));
                }
            }
        }
        Ui.light = light;
    }

    private static String number(float v) {
        return v == Math.floor(v) ? String.valueOf((int) v) : String.format(Locale.ROOT, "%.1f", v);
    }
}
