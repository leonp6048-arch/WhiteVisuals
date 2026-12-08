package de.whitevisuals;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.joml.Matrix3x2fStack;

/** Alle Anzeigen auf dem Bildschirm, verkleinert gezeichnet (Schrift bleibt dank passender Pixelgrößen scharf). */
public final class Hud {
    /** Größe aller Anzeigen gegenüber der GUI-Skala */
    private static final float SCALE = 0.68f;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int SOFT = 0xFF9C9CA6;
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");
    private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final Identifier VIGNETTE = Identifier.of("whitevisuals", "textures/gui/vignette.png");

    /** Fläche eines verschiebbaren Elements in GUI-Koordinaten (für den HUD-Editor) */
    record Box(String id, float x, float y, float width, float height) {}

    private interface Element { float[] draw(); }

    /** Ein Abschnitt einer Leiste; text darf leer sein */
    private record Part(Ui.Icon icon, String text) {}

    private final Settings settings;
    private final Waypoints waypoints;
    private long nextReload;
    private float shownHealth = 1, targetAppear;
    private LivingEntity lastTarget;
    private int width, height;
    private float columnWidth;
    private final List<Box> boxes = new ArrayList<>();
    /** Standardfläche jedes Elements aus dem letzten Bild: {x, y, Breite, Höhe} */
    private final java.util.Map<String, float[]> defaults = new java.util.HashMap<>();
    private Set<String> effects = new HashSet<>();
    private String ended;
    private long endedAt;

    Hud(Settings settings, Waypoints waypoints) {
        this.settings = settings;
        this.waypoints = waypoints;
    }

    /** Schnellleiste im Glas-Stil; false = die normale zeichnen */
    /** Gleitende Auswahl der Schnellleiste (Fach als Kommazahl) */
    private float slide = -1;

    boolean hotbar(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!settings.enabled("hotbar") || client.player == null || client.interactionManager == null
            || client.interactionManager.getCurrentGameMode() == net.minecraft.world.GameMode.SPECTATOR) return false;
        // Stil „chest“: Schnellleiste wie die Kistenansicht (Stil und Farbe von dort)
        boolean chest = settings.get("hotbar.style").equals("chest");
        int color = chest ? settings.color("chestview.color") : settings.color("hotbar.color");
        String style = chest ? ChestView.sharedStyle() : settings.get("hotbar.style");
        int x = context.getScaledWindowWidth() / 2 - 91, y = context.getScaledWindowHeight() - 22;
        int selected = client.player.getInventory().getSelectedSlot();
        slide = slide < 0 || Math.abs(slide - selected) > 4 ? selected : slide + (selected - slide) * 0.35f;
        float sx = x + 1 + slide * 20;
        switch (style) {
            case "slots" -> { // einzelne Glasfelder, das gewählte hebt sich
                for (int slot = 0; slot < 9; slot++) Ui.card(context, x + 2 + slot * 20, y + 2, 18, 18, 6, color, 0.75f);
                Hud.glow(context, sx + 1, y, 18, 20, 6, color, 0.35f);
                Ui.round(context, sx + 1, y + 1, 18, 20, 6, Ui.alpha(color, 0.22f));
                Ui.outline(context, sx + 1, y + 1, 18, 20, 6, Ui.alpha(color, 0.95f));
            }
            case "minimal" -> { // keine Fläche: Punkte unter den Fächern, Strich unter dem gewählten
                for (int slot = 0; slot < 9; slot++) Ui.round(context, x + 10 + slot * 20, y + 20, 2, 2, 1, 0x66FFFFFF);
                Ui.round(context, sx + 3, y + 1, 18, 18, 6, 0x1FFFFFFF);
                Ui.round(context, sx + 5, y + 19.5f, 14, 2, 1, 0xFF000000 | color);
            }
            case "solid" -> { // dunkel und deckend, Auswahl gefüllt
                Ui.round(context, x, y, 182, 22, 6, 0xF0121216);
                Ui.round(context, sx + 1, y + 2, 18, 18, 5, Ui.alpha(color, 0.35f));
                Ui.outline(context, sx + 1, y + 2, 18, 18, 5, Ui.alpha(color, 0.8f));
            }
            case "pill" -> { // schmale Kapsel, Auswahl als leuchtende Blase
                Ui.card(context, x - 2, y + 2, 186, 18, 9, color, 0.8f);
                Hud.glow(context, sx, y, 20, 22, 11, color, 0.4f);
                Ui.round(context, sx, y, 20, 22, 10, Ui.alpha(color, 0.3f));
                Ui.outline(context, sx, y, 20, 22, 10, 0xE6FFFFFF);
            }
            case "frost" -> { // helles Milchglas mit dunklen Fächern, wie die Kistenansicht „frost“
                Ui.round(context, x, y, 182, 22, 7, Ui.alpha(0xC9CBD2, 0.78f));
                Ui.outline(context, x, y, 182, 22, 7, Ui.alpha(0xFFFFFF, 0.7f));
                for (int slot = 0; slot < 9; slot++) Ui.round(context, x + 2 + slot * 20, y + 2, 18, 18, 3, Ui.alpha(0x4A4C55, 0.82f));
                Ui.outline(context, sx + 1, y + 1, 20, 20, 4, 0xFFFFFFFF);
            }
            case "smoke" -> { // dunkles Rauchglas, wie die Kistenansicht „smoke“
                Ui.round(context, x, y, 182, 22, 9, Ui.alpha(0x0B0B10, 0.72f));
                Ui.outline(context, x, y, 182, 22, 9, Ui.alpha(0xFFFFFF, 0.12f));
                Ui.round(context, sx + 1, y + 2, 18, 18, 4, Ui.alpha(0xFFFFFF, 0.14f));
                Ui.outline(context, sx + 1, y + 2, 18, 18, 4, Ui.alpha(0xFFFFFF, 0.5f));
            }
            case "outline" -> { // nur feine Rahmen in der Farbe
                Ui.outline(context, x, y, 182, 22, 9, Ui.alpha(color, 0.85f));
                for (int slot = 0; slot < 9; slot++) Ui.outline(context, x + 2 + slot * 20, y + 2, 18, 18, 4, Ui.alpha(color, 0.35f));
                Ui.round(context, sx + 1, y + 2, 18, 18, 4, Ui.alpha(color, 0.25f));
            }
            case "neon" -> { // schwarz mit leuchtendem Rand, Auswahl als hell glühendes Fach
                Hud.glow(context, x, y, 182, 22, 8, color, 0.45f);
                Ui.round(context, x, y, 182, 22, 8, 0xF4050507);
                Ui.outline(context, x, y, 182, 22, 8, Ui.alpha(color, 0.75f));
                Hud.glow(context, sx + 1, y + 1, 18, 20, 6, color, 0.6f);
                Ui.outline(context, sx + 1, y + 2, 18, 18, 6, 0xFF000000 | color);
            }
            case "dock" -> { // schwebendes Dock: Fächer frei, gewähltes hebt sich an und hat einen Punkt darunter
                Ui.black(context, x - 3, y + 4, 188, 18, 9, color, 0.85f);
                Ui.round(context, sx + 1, y - 1, 18, 18, 6, Ui.alpha(color, 0.28f));
                Ui.outline(context, sx + 1, y - 1, 18, 18, 6, 0xCCFFFFFF);
                Ui.round(context, sx + 8.5f, y + 18.5f, 3, 3, 1.5f, 0xFFFFFFFF);
            }
            case "split" -> { // zwei Hälften mit Spalt in der Mitte, Auswahl als Klammern
                Ui.card(context, x, y, 99, 22, 8, color, 0.85f);
                Ui.card(context, x + 102, y, 80, 22, 8, color, 0.85f);
                for (int i = 0; i < 2; i++) {
                    float bx = sx + 1 + i * 17;
                    Ui.round(context, bx, y + 2, 2, 18, 1, 0xFF000000 | color);
                }
            }
            default -> { // glass
                Ui.card(context, x, y, 182, 22, 8, color, 0.85f);
                Ui.round(context, sx, y + 1, 20, 20, 7, Ui.alpha(color, 0.16f));
                Ui.outline(context, sx, y + 1, 20, 20, 7, Ui.alpha(color, 0.9f));
            }
        }
        float pulse = 0.55f + 0.25f * (float) Math.sin(System.currentTimeMillis() / 220.0);
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = client.player.getInventory().getStack(slot);
            if (stack.isEmpty()) continue;
            // Eat Helper: passendes Essen leuchtet, in der Form des gewählten Stils
            int eat = Visuals.eatHint(stack);
            if (eat != 0) {
                float ex = x + 2 + slot * 20, ey = y + 2;
                switch (style) {
                    case "minimal" -> {
                        Ui.round(context, ex + 1, ey, 18, 18, 6, Ui.alpha(eat, pulse * 0.35f));
                        Ui.round(context, ex + 4, ey + 17.5f, 12, 2, 1, 0xFF000000 | eat);
                    }
                    case "pill" -> {
                        Ui.round(context, ex - 1, ey - 2, 20, 22, 10, Ui.alpha(eat, pulse * 0.5f));
                        Ui.outline(context, ex - 1, ey - 2, 20, 22, 10, Ui.alpha(eat, 0.95f));
                    }
                    default -> {
                        float r = style.equals("solid") ? 5 : 6;
                        Ui.round(context, ex, ey, 18, 18, r, Ui.alpha(eat, pulse * 0.5f));
                        Ui.outline(context, ex, ey, 18, 18, r, Ui.alpha(eat, 0.95f));
                    }
                }
            }
            context.drawItem(stack, x + 3 + slot * 20, y + 3);
            context.drawStackOverlay(client.textRenderer, stack, x + 3 + slot * 20, y + 3);
        }
        ItemStack offhand = client.player.getOffHandStack();
        if (!offhand.isEmpty()) {
            int ox = client.player.getMainArm() == net.minecraft.util.Arm.RIGHT ? x - 26 : x + 186;
            if (style.equals("solid")) Ui.round(context, ox, y, 22, 22, 6, 0xF0121216);
            else if (!style.equals("minimal")) Ui.card(context, ox, y, 22, 22, 8, color, 0.85f);
            context.drawItem(offhand, ox + 3, y + 3);
            context.drawStackOverlay(client.textRenderer, offhand, ox + 3, y + 3);
        }
        return true;
    }

    void render(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        long now = System.currentTimeMillis();
        if (now >= nextReload) {
            nextReload = now + 1000;
            settings.reload();
        }
        // F1, F3 und das Modulmenü bleiben frei
        if (client.player == null || client.options.hudHidden || client.inGameHud.getDebugHud().shouldShowDebugHud()
            || client.currentScreen instanceof MenuScreen) return;

        // Vor dem Verkleinern: liegt über dem ganzen Bild
        if (settings.enabled("lowhp")) lowHealth(context, client);
        popFlash(context);
        trajectoryInfo(context);
        if (settings.enabled("crosshair") && client.options.getPerspective().isFirstPerson()) crosshair(context);
        if (settings.enabled("waypoints") && settings.on("waypoints.arrows") && client.options.getPerspective().isFirstPerson()) waypointArrows(context, client);
        if (settings.enabled("armorhud")) armor(context, client);
        if (settings.enabled("group")) speakers(context, client);

        boxes.clear();
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.scale(SCALE, SCALE);
        width = Math.round(context.getScaledWindowWidth() / SCALE);
        height = Math.round(context.getScaledWindowHeight() / SCALE);

        if (settings.enabled("island")) element(context, "island", () -> island(context, client));
        element(context, "column", () -> column(context, client));
        if (settings.enabled("potions")) element(context, "potions", () -> potions(context, client));
        if (settings.enabled("inventory")) element(context, "inventory", () -> inventory(context, client));
        if (settings.enabled("keystrokes")) element(context, "keystrokes", () -> keystrokes(context, client));
        if (settings.enabled("armorwarn")) armorWarning(context, client);
        effectNotify(context, client);
        if (settings.enabled("targethud")) element(context, "targethud", () -> targetHud(context, client));
        if (settings.enabled("compass")) element(context, "compass", () -> compass(context, client));
        if (settings.enabled("bossbar")) element(context, "bossbar", () -> bossbars(context, client));
        if (settings.enabled("scoreboard")) element(context, "scoreboard", () -> scoreboard(context, client));
        if (FtHelper.active()) element(context, "fthelper", () -> ftHelper(context, client));
        matrices.popMatrix();
        if (settings.enabled("paperdoll") && !client.player.isInvisible()) paperdoll(context, client);
        if (settings.enabled("hitmarker")) hitmarker(context);
        PotionGlitter.hand(context, client);
    }

    /**
     * Kleine Figur, spiegelt Laufen, Schleichen, Elytra. Verschieb- und skalierbar wie die anderen Elemente; die Figur selbst
     * zeichnet das Spiel in Bildschirm-Koordinaten, darum hier ohne Matrix gerechnet (GUI-Einheiten).
     */
    private void paperdoll(DrawContext context, MinecraftClient client) {
        int screenW = context.getScaledWindowWidth(), screenH = context.getScaledWindowHeight();
        float k = scale("paperdoll");
        int size = Math.round(settings.number("paperdoll.size") * k);
        boolean health = settings.on("paperdoll.health");
        int w = size * 2, h = size * 3 + (health ? 16 : 0);
        int x1 = Math.round(place(settings.number("layout.paperdoll.x"), screenW, 8, w, 1));
        int y1 = Math.round(place(settings.number("layout.paperdoll.y"), screenH, screenH / 2f - size, h, 1));
        int x2 = x1 + w, y2 = y1 + size * 3;
        paperdollBack(context, x1, y1, x2, y2);
        net.minecraft.client.gui.screen.ingame.InventoryScreen.drawEntity(context, x1, y1, x2, y2, size, 0.0625f, (x1 + x2) / 2f + 20, y1 + size * 0.8f, client.player);
        paperdollFront(context, x1, y1, x2, y2);
        if (health) paperdollHealth(context, client, x1, x2, y2);
        boxes.add(new Box("paperdoll", x1, y1, w, h));
    }

    /** Hinter der Paperdoll: weicher Schein in der Farbe von Player Glow, Feuer-Aura oder Akzent */
    private void paperdollBack(DrawContext context, int x1, int y1, int x2, int y2) {
        int color = settings.enabled("fireaura") ? Ui.mix(settings.color("fireaura.color"), settings.color("fireaura.hit"), Stats.hitFade())
            : settings.enabled("playerglow") ? settings.color("playerglow.color") : settings.color(Catalog.ACCENT.key());
        float w = x2 - x1, h = y2 - y1, pulse = 0.75f + 0.25f * (float) Math.sin(System.currentTimeMillis() / 520.0);
        glow(context, x1 + w * 0.22f, y1 + h * 0.08f, w * 0.56f, h * 0.86f, w * 0.28f, color, 0.42f * pulse);
        // Boden: flacher Lichtfleck unter den Füßen
        Ui.round(context, x1 + w * 0.25f, y2 - h * 0.04f, w * 0.5f, h * 0.035f, h * 0.0175f, Ui.alpha(color, 0.35f));
    }

    /** Vor der Paperdoll: Aura-Funkeln oder Schnee, Feuerfunken nach oben (wie die Effekte in der Welt) */
    private void paperdollFront(DrawContext context, int x1, int y1, int x2, int y2) {
        float w = x2 - x1, h = y2 - y1, t = (System.currentTimeMillis() % 1_000_000L) / 1000f;
        java.util.Random rnd = new java.util.Random(7);
        if (settings.enabled("aura")) {
            boolean snow = settings.get("aura.style").equals("snow");
            for (int i = 0; i < 18; i++) {
                float a = rnd.nextFloat() * 6.283f + t * 0.4f, r = 0.32f + rnd.nextFloat() * 0.18f, fall = 0.08f + rnd.nextFloat() * 0.1f;
                float x = x1 + w / 2 + (float) Math.sin(a) * r * w;
                float y = snow ? y1 + ((rnd.nextFloat() + t * fall) % 1f) * h : y1 + h * (0.1f + rnd.nextFloat() * 0.85f);
                float s = snow ? 1.4f : Math.max(0, (float) Math.sin(t * 1.6 + i)) * 3.2f;
                if (s < 0.3f) continue;
                int color = snow ? 0xFFD8ECFF : 0xFF000000 | settings.color(i % 2 == 1 ? "aura.color" : "aura.color2");
                if (snow) Ui.round(context, x - s / 2, y - s / 2, s, s, s / 2, color);
                else {
                    context.fill(Math.round(x - s), Math.round(y), Math.round(x + s), Math.round(y + 1), color);
                    context.fill(Math.round(x), Math.round(y - s), Math.round(x + 1), Math.round(y + s), color);
                }
            }
        }
        if (settings.enabled("fireaura")) {
            int color = Ui.mix(settings.color("fireaura.color"), settings.color("fireaura.hit"), Stats.hitFade());
            for (int i = 0; i < 14; i++) {
                float speed = 0.35f + rnd.nextFloat() * 0.4f, phase = (rnd.nextFloat() + t * speed) % 1f;
                float x = x1 + w * (0.3f + rnd.nextFloat() * 0.4f) + (float) Math.sin(t * 3 + i) * 2;
                float y = y2 - h * 0.05f - phase * h * 0.95f, s = 2.6f * (1 - phase);
                Ui.round(context, x - s / 2, y - s / 2, s, s, s / 2, Ui.alpha(Ui.mix(0xFFFFFF, color, phase), 0.85f * (1 - phase)));
            }
        }
    }

    private float dollHealth = -1, dollTrail = -1;
    private long dollFrame;

    /**
     * Leben unter der Paperdoll: feine Leiste, Verlust läuft hell nach, Absorption als goldene Linie darüber, Wert in Zahlen darunter.
     * Unter 30 % pulsiert die Leiste leicht rot.
     */
    private void paperdollHealth(DrawContext context, MinecraftClient client, int x1, int x2, int y2) {
        float max = Math.max(1, client.player.getMaxHealth()), health = Math.max(0, client.player.getHealth()), extra = client.player.getAbsorptionAmount();
        long now = System.currentTimeMillis();
        float dt = dollFrame == 0 ? 1 : Math.min(1, (now - dollFrame) / 1000f);
        dollFrame = now;
        if (dollHealth < 0) dollHealth = dollTrail = health;
        dollHealth += (health - dollHealth) * (1 - (float) Math.exp(-dt * 14));
        dollTrail = health >= dollTrail ? dollHealth : dollTrail + (health - dollTrail) * (1 - (float) Math.exp(-dt * 2.2));
        float w = (x2 - x1) * 0.66f, x = (x1 + x2 - w) / 2f, y = y2 + 3;
        boolean low = health / max <= 0.3f;
        int fill = low ? Ui.mix(0xFFFFFF, 0xFF5050, 0.55f + 0.45f * (float) Math.sin(now / 160.0)) : 0xFFFFFF;
        Ui.round(context, x, y, w, 2, 1, 0x2EFFFFFF);
        Ui.round(context, x, y, w * Math.min(1, dollTrail / max), 2, 1, 0x80FF6A6A);
        Ui.round(context, x, y, Math.max(2, w * Math.min(1, dollHealth / max)), 2, 1, Ui.alpha(fill, 0.95f));
        if (extra > 0) Ui.round(context, x, y - 2.5f, Math.max(2, w * Math.min(1, extra / max)), 1, 0.5f, 0xE6FFD166);
        String value = number(health) + (extra > 0 ? " +" + number(extra) : ""), cap = " / " + number(max);
        float tw = Ui.boldWidth(value) + Ui.width(cap), tx = (x1 + x2 - tw) / 2f;
        Ui.bold(context, value, tx, y + 4, low ? Ui.alpha(fill, 1) : 0xFFFFFFFF);
        Ui.text(context, cap, tx + Ui.boldWidth(value), y + 4, 0x99FFFFFF);
    }

    private static String number(float value) {
        return Math.abs(value - Math.round(value)) < 0.05f ? String.valueOf(Math.round(value)) : String.format(java.util.Locale.ROOT, "%.1f", value);
    }

    /** Eigener Totem-Pop: Bildschirm leuchtet kurz in der gewählten Farbe auf, stärker am Rand (Vignette) */
    private void popFlash(DrawContext context) {
        float t = (System.currentTimeMillis() - Visuals.popFlash) / 700f;
        if (t < 0 || t >= 1 || !settings.enabled("totempop")) return;
        int color = settings.color("totempop.flashcolor");
        float strength = (float) Math.sin(Math.PI * Math.min(1, t * 3)) * (1 - t) + (1 - t) * 0.3f;
        int w = context.getScaledWindowWidth(), hgt = context.getScaledWindowHeight();
        context.fill(0, 0, w, hgt, Ui.alpha(color, 0.12f * strength));
        for (int i = 0; i < 6; i++) { // Rand: sechs Ringe, außen am stärksten
            int inset = i * Math.max(4, Math.min(w, hgt) / 40);
            int a = Ui.alpha(color, 0.07f * strength * (6 - i) / 6f);
            context.fill(inset, inset, w - inset, inset + 4, a);
            context.fill(inset, hgt - inset - 4, w - inset, hgt - inset, a);
            context.fill(inset, inset + 4, inset + 4, hgt - inset - 4, a);
            context.fill(w - inset - 4, inset + 4, w - inset, hgt - inset - 4, a);
        }
    }

    /** Trajectory-Details: Distanz und Flugzeit bis zum Aufschlag, klein unter dem Fadenkreuz */
    private void trajectoryInfo(DrawContext context) {
        if (Visuals.trajectoryDistance < 0 || !settings.enabled("trajectories") || !settings.on("trajectories.info")) return;
        String text = String.format(Locale.ROOT, "%.1f m  ·  %.1f s", Visuals.trajectoryDistance, Visuals.trajectorySeconds);
        float w = Ui.width(text) + 12, x = context.getScaledWindowWidth() / 2f - w / 2, y = context.getScaledWindowHeight() / 2f + 12;
        Ui.round(context, x, y, w, 13, 6.5f, 0x8C0B0B10);
        Ui.text(context, text, x + 6, y + 2.5f, 0xFFE8E8EE);
    }

    /** Kurzes Kreuz am Fadenkreuz bei einem Treffer */
    private void hitmarker(DrawContext context) {
        float t = (System.currentTimeMillis() - Stats.lastHitTime()) / 260f;
        if (t >= 1 || t < 0) return;
        float s = 11 + 5 * t, cx = context.getScaledWindowWidth() / 2f, cy = context.getScaledWindowHeight() / 2f;
        Ui.icon(context, Ui.Icon.CLOSE, cx - s / 2, cy - s / 2, s, Ui.alpha(settings.color("hitmarker.color"), 1 - t));
    }

    /** Kompass oben: Himmelsrichtungen um die Blickrichtung, darunter die Server-Adresse */
    private float[] compass(DrawContext context, MinecraftClient client) {
        int color = settings.color("compass.color");
        float w = 200, h = 16, x = (width - w) / 2f, y = settings.enabled("island") ? 42 : 6;
        Ui.card(context, x, y, w, h, 8, color, 0.8f);
        float yaw = net.minecraft.util.math.MathHelper.wrapDegrees(client.player.getYaw());
        String[] names = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
        for (int step = 0; step < 24; step++) {
            float d = net.minecraft.util.math.MathHelper.wrapDegrees(step * 15 - yaw);
            if (Math.abs(d) > 80) continue;
            float px = x + w / 2 + d / 80 * (w / 2 - 12), fade = 1 - Math.abs(d) / 85;
            if (step % 3 == 0) {
                String label = names[step / 3];
                boolean main = label.length() == 1;
                float lw = main ? Ui.boldWidth(label) : Ui.width(label);
                if (main) Ui.bold(context, label, px - lw / 2, y + 4.5f, Ui.alpha(0xFFFFFF, fade));
                else Ui.text(context, label, px - lw / 2, y + 4.5f, Ui.alpha(0xAFAFB8, fade));
            } else {
                Ui.round(context, px - 0.5f, y + 6.5f, 1, 3, 0.5f, Ui.alpha(0xFFFFFF, fade * 0.45f));
            }
        }
        Ui.round(context, x + w / 2 - 1.5f, y + h - 3, 3, 3, 1.5f, 0xFF000000 | color);
        String server = client.getCurrentServerEntry() == null ? null : client.getCurrentServerEntry().address;
        if (server == null || !settings.on("compass.server")) return new float[] {x, y, w, h};
        Ui.text(context, server, x + (w - Ui.width(server)) / 2, y + h + 3, SOFT);
        return new float[] {x, y, w, h + 13};
    }

    /**
     * Esc-Menü rechts: Freunde mit Spitzname, Rüstung, Haupt- und Zweithand (wie im Spiel sichtbar).
     * Das ganze Inventar und geteilte Wegpunkte kommen mit dem WhiteVisuals-Server.
     */
    public static void friendsPanel(DrawContext context) {
        Settings settings = Visuals.settings;
        MinecraftClient client = MinecraftClient.getInstance();
        if (settings == null || !settings.enabled("friends") || !settings.on("friends.panel") || Visuals.friends == null || client.world == null) return;
        // angenommene Freunde vom Server zuerst (auch wenn sie in der eigenen Liste fehlen), dann die eigene Liste ohne Konto
        java.util.Map<String, String> all = new java.util.LinkedHashMap<>();
        if (OnlineClient.online != null && OnlineClient.online.online()) {
            for (Online.Friend f : OnlineClient.online.friends) {
                if (!f.state().equals("accepted")) continue;
                String nick = Visuals.friends.nick(f.name());
                all.put(f.name().toLowerCase(Locale.ROOT), nick == null ? "" : nick);
            }
        } else {
            all.putAll(Visuals.friends.all());
        }
        int accent = settings.color("friends.color");
        int w = 152, h = 20;
        int shown = 0;
        for (String name : all.keySet()) {
            if (shown++ == 4) break;
            h += friendHeight(client, name);
        }
        if (all.isEmpty()) h += 14;
        context.createNewRootLayer();
        // rechts neben den Knöpfen des Spiels (204 breit, mittig): so verkleinert, dass nichts überlappt
        float room = (context.getScaledWindowWidth() - 214) / 2f - 8, fit = Math.min(1, Math.min(room / w, (context.getScaledWindowHeight() - 16f) / h));
        var matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(context.getScaledWindowWidth() - 8 - w * fit, 8);
        matrices.scale(fit, fit);
        try {
            drawFriends(context, client, all, accent, w, h);
        } finally {
            matrices.popMatrix();
        }
    }

    /** Freund in der Nähe (gleiche Welt) oder null */
    private static AbstractClientPlayerEntity nearby(MinecraftClient client, String name) {
        for (var player : client.world.getPlayers()) if (player.getGameProfile().name().equalsIgnoreCase(name)) return player;
        return null;
    }

    /** Geteiltes Inventar eines Freundes vom Server oder null */
    private static List<Online.Item> sharedInventory(String name) {
        Online.Friend remote = OnlineClient.online == null ? null : OnlineClient.online.friend(name);
        return remote == null ? null : OnlineClient.online.inventories.get(remote.uuid());
    }

    /** Geteiltes Inventar: Kopf, Rüstung, drei Inventar-Reihen, Schnellleiste; nur in der Nähe: Kopf und Rüstung; sonst nur die Kopfzeile */
    private static int friendHeight(MinecraftClient client, String name) {
        return sharedInventory(name) != null ? 104 : nearby(client, name) != null ? 40 : 22;
    }

    private static final float PITCH = 15.5f;

    private static void drawFriends(DrawContext context, MinecraftClient client, java.util.Map<String, String> all, int accent, int w, int h) {
        Ui.black(context, 0, 0, w, h, 10, accent, 0.95f);
        Ui.icon(context, Ui.Icon.PERSON, 8, 6, 8, WHITE);
        Ui.bold(context, Text.translatable("whitevisuals.module.friends").getString(), 20, 6.5f, WHITE);
        if (all.isEmpty()) {
            Ui.text(context, Text.translatable("whitevisuals.friends.empty").getString(), 8, 24, SOFT);
            return;
        }
        int fy = 18, shown = 0;
        for (var entry : all.entrySet()) {
            if (shown++ == 4) break;
            String name = entry.getKey(), nick = entry.getValue().isEmpty() ? name : entry.getValue();
            AbstractClientPlayerEntity friend = nearby(client, name);
            Online.Friend remote = OnlineClient.online == null ? null : OnlineClient.online.friend(name);
            List<Online.Item> shared = sharedInventory(name);
            int rowH = friendHeight(client, name);
            Ui.round(context, 5, fy, w - 10, rowH - 4, 7, 0x0DFFFFFF);
            Ui.outline(context, 5, fy, w - 10, rowH - 4, 7, 0x12FFFFFF);
            // Kopfzeile: Gesicht, Punkt für online, Name, Ort bzw. Zustand
            boolean online = friend != null || remote != null && remote.online();
            if (friend != null) PlayerSkinDrawer.draw(context, friend.getSkin(), 9, fy + 4, 10);
            else Ui.round(context, 9, fy + 4, 10, 10, 3, 0xFF2A2A30);
            Ui.round(context, 17, fy + 12, 3, 3, 1.5f, online ? 0xFF4DFF88 : 0xFF55555E);
            String shownName = Ui.fit(nick, 62);
            Ui.bold(context, shownName, 24, fy + 5, 0xFF000000 | accent);
            String where = friend != null ? String.format(Locale.ROOT, "%.0f m", client.player.distanceTo(friend))
                : remote == null ? Text.translatable("whitevisuals.friends.local").getString()
                : !remote.online() ? Text.translatable("whitevisuals.friends.offline").getString()
                : shared == null ? Text.translatable("whitevisuals.friends.noshare").getString() : remote.server().isEmpty() ? "Online" : remote.server();
            Ui.text(context, Ui.fit(where, w - 34 - Ui.boldWidth(shownName)), 28 + Ui.boldWidth(shownName), fy + 5, SOFT);
            if (rowH > 22) {
                // Rüstung, Haupt- und Zweithand: in der Nähe aus der Welt, sonst aus der Übertragung; Inventar 9–35, Schnellleiste 0–8
                ItemStack[] gear = new ItemStack[6], items = new ItemStack[36];
                java.util.Arrays.fill(items, ItemStack.EMPTY);
                EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};
                for (int i = 0; i < 6; i++) gear[i] = friend != null ? friend.getEquippedStack(slots[i]) : ItemStack.EMPTY;
                if (shared != null) {
                    for (Online.Item item : shared) {
                        ItemStack stack = OnlineClient.stack(item);
                        if (item.slot() < 36) items[item.slot()] = stack;
                        else if (friend == null && item.slot() <= 40) gear[item.slot() == 40 ? 5 : 39 - item.slot()] = stack;
                    }
                }
                float gy = fy + 17;
                for (int i = 0; i < 6; i++) slot(context, 9 + i * PITCH, gy, gear[i], i >= 4 ? Ui.alpha(accent, 0.16f) : 0x14FFFFFF);
                if (shared != null) for (int row = 0; row < 3; row++) {
                    for (int col = 0; col < 9; col++) slot(context, 9 + col * PITCH, gy + 18 + row * PITCH, items[9 + row * 9 + col], 0x0AFFFFFF);
                }
                if (shared != null) for (int col = 0; col < 9; col++) slot(context, 9 + col * PITCH, gy + 18 + 3 * PITCH + 3, items[col], 0x14FFFFFF); // Schnellleiste, leicht abgesetzt
            }
            fy += rowH;
        }
    }

    /** Ein Fach der Freundes-Karte: Glasfeld, Gegenstand verkleinert, Anzahl ab 2 */
    private static void slot(DrawContext context, float x, float y, ItemStack stack, int fill) {
        Ui.round(context, x, y, 14, 14, 3, fill);
        if (stack.isEmpty()) return;
        itemAt(context, stack, x + 1, y + 1, 0.75f);
        if (stack.getCount() > 1) {
            String count = String.valueOf(stack.getCount());
            Ui.text(context, count, x + 14.5f - Ui.width(count), y + 7.5f, WHITE);
        }
    }

    /** Scoreboard rechts in einer Glaskarte; rote Zahlen nur, wenn eingeschaltet */
    /** Vom ScoreboardMixin: aktuelle Seitenleiste merken, gezeichnet in render() (verschieb- und skalierbar) */
    private static net.minecraft.scoreboard.ScoreboardObjective sidebar;
    private static long sidebarSeen;

    public static void scoreboard(DrawContext context, net.minecraft.scoreboard.ScoreboardObjective objective) {
        sidebar = objective;
        sidebarSeen = System.currentTimeMillis();
    }

    /** Scoreboard rechts in der Mitte, Größe einstellbar; im HUD-Editor ein Beispiel zum Verschieben */
    private float[] scoreboard(DrawContext context, MinecraftClient client) {
        var font = client.textRenderer;
        boolean numbers = settings.on("scoreboard.numbers");
        Text title;
        List<Text> names = new ArrayList<>(), values = new ArrayList<>();
        if (sidebar != null && System.currentTimeMillis() - sidebarSeen < 250) {
            var board = sidebar.getScoreboard();
            var format = sidebar.getNumberFormatOr(net.minecraft.scoreboard.number.StyledNumberFormat.RED);
            List<net.minecraft.scoreboard.ScoreboardEntry> entries = board.getScoreboardEntries(sidebar).stream().filter(e -> !e.hidden())
                .sorted(java.util.Comparator.comparingInt(net.minecraft.scoreboard.ScoreboardEntry::value).reversed()
                    .thenComparing(net.minecraft.scoreboard.ScoreboardEntry::owner, String.CASE_INSENSITIVE_ORDER)).limit(15).toList();
            title = sidebar.getDisplayName();
            for (var entry : entries) {
                names.add(net.minecraft.scoreboard.Team.decorateName(board.getScoreHolderTeam(entry.owner()), entry.name()));
                values.add(entry.formatted(format));
            }
        } else if (client.currentScreen instanceof HudEditorScreen) {
            title = Text.literal("Scoreboard");
            for (int i = 0; i < 5; i++) {
                names.add(Text.literal("Line " + (i + 1)));
                values.add(Text.literal(String.valueOf(5 - i)));
            }
        } else {
            return null;
        }
        int widest = font.getWidth(title);
        for (int i = 0; i < names.size(); i++) widest = Math.max(widest, font.getWidth(names.get(i)) + (numbers ? font.getWidth(values.get(i)) + 8 : 0));
        int lineH = 10, w = widest + 16, boardH = 22 + names.size() * lineH;
        // Größe 100 % = wie das ungeschrumpfte Scoreboard vorher (das HUD selbst ist auf SCALE verkleinert)
        float k = settings.number("scoreboard.size") / 100f / SCALE;
        float x = width - w * k - 6 / SCALE, y = height / 2f - boardH * k / 2;
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x, y);
        matrices.scale(k, k);
        Ui.card(context, 0, 0, w, boardH, 8, settings.color("scoreboard.color"), 0.85f);
        context.drawText(font, title, (w - font.getWidth(title)) / 2, 6, 0xFFFFFFFF, false);
        context.fill(8, 17, w - 8, 18, 0x22FFFFFF);
        for (int i = 0; i < names.size(); i++) {
            int ly = 21 + i * lineH;
            context.drawText(font, names.get(i), 8, ly, 0xFFFFFFFF, false);
            if (numbers) context.drawText(font, values.get(i), w - 8 - font.getWidth(values.get(i)), ly, 0xFFFFFFFF, false);
        }
        matrices.popMatrix();
        return new float[] {x, y, w * k, boardH * k};
    }

    /** Bossleisten schlank: Name und dünner Balken in Glas, oder ganz aus */
    /** Bossleisten des Spiels (vom BossBarMixin), gezeichnet in render() */
    public static java.util.Collection<net.minecraft.client.gui.hud.ClientBossBar> bossBarList = java.util.List.of();

    /** Bossleisten schlank in Glas, mittig oben, mit eigener Größe; im HUD-Editor ein Beispiel zum Verschieben */
    private float[] bossbars(DrawContext context, MinecraftClient client) {
        if (settings.get("bossbar.mode").equals("hide")) return null;
        List<Text> names = new ArrayList<>();
        List<Float> shares = new ArrayList<>();
        for (var bar : bossBarList) {
            names.add(bar.getName());
            shares.add(bar.getPercent());
        }
        if (names.isEmpty() && client.currentScreen instanceof HudEditorScreen) {
            names.add(Text.literal("Boss bar"));
            shares.add(0.6f);
        }
        if (names.isEmpty()) return null;
        var font = client.textRenderer;
        float size = settings.number("bossbar.size") / 100f;
        int color = settings.color("bossbar.color");
        float top = (settings.enabled("island") ? 46 : 6) + (settings.enabled("compass") ? 26 : 0);
        float widest = 0, y = 0;
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(width / 2f, top);
        matrices.scale(size, size);
        for (int i = 0; i < names.size(); i++) {
            int w = Math.max(110, font.getWidth(names.get(i)) + 18);
            widest = Math.max(widest, w);
            Ui.card(context, -w / 2f, y, w, 19, 8, color, 0.85f);
            context.drawText(font, names.get(i), -font.getWidth(names.get(i)) / 2, Math.round(y + 3), 0xFFFFFFFF, false);
            Ui.round(context, -w / 2f + 8, y + 14, w - 16, 1.5f, 0.75f, 0xFF24242A);
            Ui.round(context, -w / 2f + 8, y + 14, Math.max(1.5f, (w - 16) * shares.get(i)), 1.5f, 0.75f, 0xFF000000 | color);
            y += 22;
            if (y * size > height / 3f) break;
        }
        matrices.popMatrix();
        return new float[] {width / 2f - widest * size / 2, top, widest * size, (y - 3) * size};
    }

    List<Box> boxes() {
        return boxes;
    }

    /**
     * Zeichnet ein Element dort, wo es im HUD-Editor hingezogen wurde. Gezeichnet wird an der Standardstelle und
     * um den Abstand zur gespeicherten Stelle verschoben; die Standardfläche stammt aus dem vorigen Bild.
     */
    private void element(DrawContext context, String id, Element element) {
        float[] last = defaults.get(id);
        float k = scale(id);
        // Linke obere Ecke nach dem Verschieben und Skalieren; ohne eigene Stelle wächst es von seiner Kante weg (rechts bleibt rechts)
        float tx = 0, ty = 0;
        if (last != null) {
            tx = place(settings.number("layout." + id + ".x"), width, last[0], last[2], k);
            ty = place(settings.number("layout." + id + ".y"), height, last[1], last[3], k);
        }
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        if (last != null) {
            matrices.translate(tx, ty);
            matrices.scale(k, k);
            matrices.translate(-last[0], -last[1]);
        }
        float[] box = element.draw();
        matrices.popMatrix();
        if (box == null || box[2] <= 0 || box[3] <= 0) return;
        if (last == null) {
            tx = box[0];
            ty = box[1];
            k = 1;
        }
        defaults.put(id, box);
        boxes.add(new Box(id, tx * SCALE, ty * SCALE, box[2] * k * SCALE, box[3] * k * SCALE));
    }

    /** Größe eines Elements aus dem HUD-Editor (Mausrad), 0,5 … 2 */
    private float scale(String id) {
        return Math.max(0.5f, Math.min(2f, settings.number("layout." + id + ".scale") / 100f));
    }

    /**
     * Eine Achse: gespeicherte Stelle (Promille, −1 = Standard) oder Standardstelle; beim Vergrößern wächst das Element
     * von der nächsten Bildschirmkante weg, in der Mitte nach beiden Seiten. Bleibt immer ganz im Bild.
     */
    static float place(float saved, float screen, float start, float size, float k) {
        float scaled = size * k, at;
        if (saved >= 0) at = saved / 1000f * screen;
        else {
            float centre = start + size / 2, anchor = centre < screen / 3f ? 0 : centre > screen * 2 / 3f ? 1 : 0.5f;
            at = start + size * anchor - scaled * anchor;
        }
        return Math.max(0, Math.min(screen - scaled, at));
    }

    /** Linke Spalte: Wasserzeichen, FPS, Koordinaten, Sättigung, Treffer, Wegpunkte, Abklingzeiten */
    private float[] column(DrawContext context, MinecraftClient client) {
        columnWidth = 0;
        int y = 5;
        if (settings.enabled("watermark")) y = chip(context, 5, y, Ui.Icon.PLANET, "WhiteVisuals", settings.color("watermark.color"));
        if (settings.enabled("fps")) y = fps(context, client, y);
        if (settings.enabled("coords")) y = chip(context, 5, y, Ui.Icon.PIN, position(client), settings.color("coords.color"));
        if (settings.enabled("saturation")) {
            var hunger = client.player.getHungerManager();
            y = chip(context, 5, y, Ui.Icon.HEART, String.format(Locale.ROOT, "%s %.1f  ·  %d / 20",
                Text.translatable("whitevisuals.hud.saturation").getString(), hunger.getSaturationLevel(), hunger.getFoodLevel()), settings.color("saturation.color"));
        }
        if (settings.enabled("hitcounter")) y = chip(context, 5, y, Ui.Icon.SPARK, Text.translatable("whitevisuals.hud.hits").getString() + " " + Stats.hits()
            + "  ·  " + Text.translatable("whitevisuals.hud.combo").getString() + " " + Stats.combo(), settings.color("hitcounter.color"));
        if (settings.enabled("waypoints")) {
            for (Waypoints.Point point : waypoints.list(client)) {
                double distance = point.pos().distanceTo(client.player.getEntityPos());
                y = chip(context, 5, y, Waypoints.icon(point.type()), String.format(Locale.ROOT, "%s  %.0f %.0f %.0f  ·  %.0f m",
                    Text.translatable("whitevisuals.waypoint." + point.type()).getString(), Math.floor(point.x()), Math.floor(point.y()), Math.floor(point.z()), distance), point.color());
                if (y > height / 2) break;
            }
        }
        if (settings.enabled("cps")) y = chip(context, 5, y, Ui.Icon.HAND, Stats.cps(0) + " | " + Stats.cps(1) + " CPS", settings.color("cps.color"));
        if (settings.enabled("streak")) y = chip(context, 5, y, Ui.Icon.SPARK, Text.translatable("whitevisuals.hud.streak").getString() + " " + Stats.streak(), settings.color("streak.color"));
        if (settings.enabled("totems")) {
            int totems = 0;
            for (int i = 0; i < client.player.getInventory().size(); i++) {
                ItemStack stack = client.player.getInventory().getStack(i);
                if (stack.isOf(net.minecraft.item.Items.TOTEM_OF_UNDYING)) totems += stack.getCount();
            }
            y = chip(context, 5, y, Ui.Icon.SHIELD, Text.translatable("whitevisuals.hud.totems").getString() + " " + totems, settings.color("totems.color"));
        }
        if (settings.enabled("speed")) y = chip(context, 5, y, Ui.Icon.GAUGE, String.format(Locale.ROOT, "%.2f BPS", Stats.bps()), settings.color("speed.color"));
        if (settings.enabled("cooldowns")) y = cooldowns(context, client, y);
        if (settings.enabled("enchants")) y = enchants(context, client, y);
        return new float[] {5, 5, columnWidth, y - 8};
    }

    /**
     * Verzauberungen des Gegenstands in der Haupthand als eine Karte: oben Gegenstand und Name, darunter je Verzauberung
     * Name links und Stufe rechts; Höchststufe in der Farbe, Flüche rot.
     */
    private int enchants(DrawContext context, MinecraftClient client, int y) {
        ItemStack stack = client.player.getMainHandStack();
        var list = net.minecraft.enchantment.EnchantmentHelper.getEnchantments(stack);
        if (list.isEmpty()) return y;
        int color = settings.color("enchants.color");
        List<String[]> rows = new java.util.ArrayList<>();
        List<Integer> colors = new java.util.ArrayList<>();
        float nameW = 0, levelW = 0;
        for (var entry : list.getEnchantmentEntries()) {
            if (rows.size() == 8) break;
            var enchantment = entry.getKey();
            int level = entry.getIntValue();
            String name = enchantment.value().description().getString();
            String roman = enchantment.value().getMaxLevel() == 1 ? "" : Text.translatable("enchantment.level." + level).getString();
            rows.add(new String[] {name, roman});
            colors.add(enchantment.isIn(net.minecraft.registry.tag.EnchantmentTags.CURSE) ? 0xFF3B50 : level >= enchantment.value().getMaxLevel() ? color : 0xD8D8E0);
            nameW = Math.max(nameW, Ui.width(name));
            levelW = Math.max(levelW, Ui.boldWidth(roman));
        }
        String title = Ui.fit(stack.getName().getString(), 120);
        int w = Math.round(Math.max(Ui.boldWidth(title) + 30, nameW + levelW + 24)), h = 22 + rows.size() * 11;
        columnWidth = Math.max(columnWidth, w);
        Ui.card(context, 5, y, w, h, 8, color, 0.85f);
        itemAt(context, stack, 10, y + 4, 0.75f);
        Ui.bold(context, title, 25, y + 6, WHITE);
        context.fill(11, y + 19, 5 + w - 6, y + 20, 0x14FFFFFF);
        for (int i = 0; i < rows.size(); i++) {
            float ry = y + 23 + i * 11;
            int c = 0xFF000000 | colors.get(i);
            Ui.text(context, rows.get(i)[0], 11, ry, c == (0xFF000000 | 0xD8D8E0) ? SOFT : c);
            Ui.bold(context, rows.get(i)[1], 5 + w - 7 - Ui.boldWidth(rows.get(i)[1]), ry, c);
        }
        return y + h + 3;
    }

    /** FPS-Verlauf der letzten 15 Sekunden (vier Werte je Sekunde) */
    private final float[] fpsHistory = new float[60];
    private int fpsHead;
    private long fpsSampled;

    /**
     * FPS-Anzeige nach Wunsch: Beschriftung (fps, FPS, nur Zahl), Ping an/aus, Farbe nach Ziel-FPS (grün, gelb, rot) und ein
     * kleiner Verlauf der letzten 15 Sekunden in der Pille
     */
    private int fps(DrawContext context, MinecraftClient client, int y) {
        int fps = client.getCurrentFps();
        long now = System.currentTimeMillis();
        if (now - fpsSampled >= 250) {
            fpsSampled = now;
            fpsHistory[fpsHead = (fpsHead + 1) % fpsHistory.length] = fps;
        }
        String label = switch (settings.get("fps.label")) {
            case "upper" -> fps + " FPS";
            case "number" -> String.valueOf(fps);
            default -> fps + " fps";
        };
        String text = label + (settings.on("fps.ping") ? "  ·  " + ping(client) + " ms" : "");
        int color = settings.color("fps.color"), target = Math.round(settings.number("fps.target"));
        int value = !settings.on("fps.colorcode") ? WHITE : fps >= target ? 0xFF4DFF88 : fps >= target / 2 ? 0xFFFFD23F : 0xFFFF4D5E;
        boolean graph = settings.on("fps.graph");
        int w = chipWidth(text) + (graph ? 36 : 0);
        columnWidth = Math.max(columnWidth, w);
        Ui.card(context, 5, y, w, 16, 8, color, 0.85f);
        Ui.icon(context, Ui.Icon.FPS, 12, y + 3.5f, 9, 0xFF000000 | color);
        Ui.text(context, label, 25, y + 4, value);
        if (settings.on("fps.ping")) Ui.text(context, text.substring(label.length()), 25 + Ui.width(label), y + 4, WHITE);
        if (graph) { // Verlauf: senkrechte Striche, Höhe im Verhältnis zum größten Wert
            float max = 1;
            for (float v : fpsHistory) max = Math.max(max, v);
            float gx = 5 + w - 40;
            for (int i = 0; i < 30; i++) {
                float v = fpsHistory[Math.floorMod(fpsHead - 29 + i, fpsHistory.length)];
                float h = Math.max(1, v / max * 9);
                Ui.round(context, gx + i, y + 12.5f - h, 0.8f, h, 0, Ui.alpha(color, 0.35f + 0.65f * i / 29f));
            }
        }
        return y + 19;
    }

    private int chipWidth(String text) {
        return Ui.width(text) + 27;
    }

    /** Kleine Pille mit Icon und Text; liefert die nächste freie Höhe */
    private int chip(DrawContext context, int x, int y, Ui.Icon icon, String text, int color) {
        columnWidth = Math.max(columnWidth, chipWidth(text));
        Ui.card(context, x, y, chipWidth(text), 16, 8, color, 0.85f);
        Ui.icon(context, icon, x + 7, y + 3.5f, 9, 0xFF000000 | color);
        Ui.text(context, text, x + 20, y + 4, WHITE);
        return y + 19;
    }

    private static String position(MinecraftClient client) {
        return "x " + client.player.getBlockX() + "  y " + client.player.getBlockY() + "  z " + client.player.getBlockZ();
    }

    /** Island-Leiste oben in der Mitte: zwei schmale Zeilen */
    private float[] island(DrawContext context, MinecraftClient client) {
        int color = settings.color("island.color");
        float opacity = settings.number("island.opacity") / 100f;
        List<Part> top = List.of(new Part(Ui.Icon.PLANET, ""),
            new Part(Ui.Icon.PERSON, settings.on("nameprotect.island") ? Visuals.protectName(nickname(client)) : nickname(client)),
            new Part(Ui.Icon.FPS, client.getCurrentFps() + " fps"),
            new Part(Ui.Icon.CLOUD, ping(client) + " ms"),
            new Part(Ui.Icon.CLOCK, LocalTime.now().format(CLOCK)));
        List<Part> bottom = List.of(new Part(Ui.Icon.PIN, position(client)),
            new Part(Ui.Icon.SIGNAL, String.format(Locale.ROOT, "%.1f tps", Stats.tps())),
            new Part(Ui.Icon.GAUGE, String.format(Locale.ROOT, "%.1f bps", Stats.bps())));
        float wide = Math.max(bar(context, width, 4, top, color, opacity), bar(context, width, 22, bottom, color, opacity));
        return new float[] {(width - wide) / 2, 4, wide, 33};
    }

    /** Eigener Name, wie der Server ihn kennt (Profil des Spielers), sonst der Name der Anmeldung */
    private static String nickname(MinecraftClient client) {
        return client.player != null ? client.player.getGameProfile().name() : client.getSession().getUsername();
    }

    private static float partWidth(Part part) {
        return part.text().isEmpty() ? 11 : 12 + Ui.width(part.text());
    }

    private static float bar(DrawContext context, int screen, int y, List<Part> parts, int color, float opacity) {
        float width = 16 + (parts.size() - 1) * 11;
        for (Part part : parts) width += partWidth(part);
        float x = Math.round((screen - width) / 2);
        Ui.card(context, x, y, width, 15, 7.5f, color, opacity);
        float cursor = x + 8;
        for (int i = 0; i < parts.size(); i++) {
            Part part = parts.get(i);
            if (i > 0) Ui.round(context, cursor - 6, y + 4.5f, 0.6f, 6, 0, 0x2EFFFFFF);
            if (part.text().isEmpty()) Ui.icon(context, part.icon(), cursor - 0.5f, y + 1.5f, 12, 0xFF000000 | color); // Planet, taumelt langsam
            else {
                // kleine Schleifen-Animation je Icon (tools/icons.py); der Text bleibt ruhig und voll lesbar
                Ui.islandIcon(context, part.icon(), cursor - 0.5f, y + 3, 9, Ui.alpha(color, 0.75f));
                Ui.text(context, part.text(), cursor + 12, y + 3.5f, 0xFFE8E8EE);
            }
            cursor += partWidth(part) + 11;
        }
        return width;
    }

    private static int ping(MinecraftClient client) {
        if (client.getNetworkHandler() == null) return 0;
        PlayerListEntry entry = client.getNetworkHandler().getPlayerListEntry(client.player.getUuid());
        return entry == null ? 0 : entry.getLatency();
    }

    private float[] potions(DrawContext context, MinecraftClient client) {
        int color = settings.color("potions.color");
        int y = 44, widest = 0;
        boolean split = settings.on("potions.split");
        List<StatusEffectInstance> effects = new ArrayList<>(client.player.getStatusEffects());
        // Buffs zuerst, dann Debuffs; dazwischen etwas Abstand, links ein farbiger Streifen
        if (split) effects.sort(java.util.Comparator.comparingInt(e -> harmful(e) ? 1 : 0));
        Boolean lastBad = null;
        for (StatusEffectInstance effect : effects) {
            boolean bad = harmful(effect);
            if (split && lastBad != null && lastBad != bad) y += 6;
            lastBad = bad;
            String time = effect.isInfinite() ? "∞" : Settings.duration(effect.getDuration());
            String name = effect.getEffectType().value().getName().getString() + " " + Settings.level(effect.getAmplifier());
            int tint = effect.getEffectType().value().getColor();
            int w = Ui.width(name) + Ui.boldWidth(time) + 30;
            int x = width - w - 5;
            Ui.card(context, x, y, w, 16, 8, color, 0.85f);
            Ui.round(context, x + 7, y + 5, 6, 6, 3, 0xFF000000 | tint);
            if (split) Ui.round(context, x + 1.5f, y + 4, 2, 8, 1, bad ? 0xFFFF4D5E : 0xFF4DFF88);
            Ui.text(context, name, x + 17, y + 4, WHITE);
            Ui.bold(context, time, x + w - 8 - Ui.boldWidth(time), y + 4, 0xFF000000 | color);
            widest = Math.max(widest, w);
            y += 19;
        }
        return new float[] {width - widest - 5, 44, widest, y - 47};
    }

    /** Hinweis, wenn ein Effekt abläuft */
    private void effectNotify(DrawContext context, MinecraftClient client) {
        Set<String> now = new HashSet<>();
        for (StatusEffectInstance effect : client.player.getStatusEffects()) now.add(effect.getEffectType().value().getName().getString());
        for (String name : effects) {
            if (!now.contains(name)) {
                ended = name;
                endedAt = System.currentTimeMillis();
            }
        }
        effects = now;
        long age = System.currentTimeMillis() - endedAt;
        if (ended == null || age > 2600 || !settings.enabled("effectnotify")) return;
        String text = Text.translatable("whitevisuals.hud.ended", ended).getString();
        float fade = Math.min(1, Math.min(age / 200f, (2600 - age) / 400f));
        int w = chipWidth(text);
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(0, (1 - fade) * -6);
        Ui.card(context, (width - w) / 2f, 42, w, 16, 8, settings.color("effectnotify.color"), 0.85f * fade);
        Ui.icon(context, Ui.Icon.CLOCK, (width - w) / 2f + 7, 45.5f, 9, Ui.alpha(settings.color("effectnotify.color"), fade));
        Ui.text(context, text, (width - w) / 2f + 20, 46, Ui.alpha(0xFFFFFF, fade));
        matrices.popMatrix();
    }

    /** Gegenstände mit Abklingzeit (z. B. Enderperle) mit Fortschrittsbalken */
    private int cooldowns(DrawContext context, MinecraftClient client, int y) {
        int color = settings.color("cooldowns.color");
        var manager = client.player.getItemCooldownManager();
        Set<String> shown = new HashSet<>();
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = client.player.getInventory().getStack(slot);
            if (stack.isEmpty() || !manager.isCoolingDown(stack) || !shown.add(stack.getItem().toString())) continue;
            float left = manager.getCooldownProgress(stack, 0);
            Ui.card(context, 5, y, 70, 16, 8, color, 0.85f);
            itemAt(context, stack, 7, y, 0.75f);
            Ui.round(context, 24, y + 7, 44, 2.5f, 1.25f, 0xFF2A2A30);
            Ui.round(context, 24, y + 7, 44 * left, 2.5f, 1.25f, 0xFF000000 | color);
            columnWidth = Math.max(columnWidth, 70);
            y += 19;
        }
        return y;
    }

    /** Hauptinventar als kleines Raster rechts */
    private float[] inventory(DrawContext context, MinecraftClient client) {
        int color = settings.color("inventory.color");
        float cell = 13, x = width - 9 * cell - 13, y = height / 2f - 26;
        Ui.card(context, x - 4, y - 4, 9 * cell + 8, 3 * cell + 8, 8, color, 0.8f);
        for (int i = 0; i < 27; i++) {
            ItemStack stack = client.player.getInventory().getStack(9 + i);
            float cx = x + i % 9 * cell, cy = y + i / 9 * cell;
            Ui.round(context, cx + 0.5f, cy + 0.5f, cell - 1, cell - 1, 3, 0x12FFFFFF);
            // Fach: cx+0.5 … cx+cell-0.5; Gegenstand 11 px groß, genau in der Mitte
            if (!stack.isEmpty()) itemAt(context, stack, cx + (cell - 11) / 2f, cy + (cell - 11) / 2f, 11 / 16f);
            if (stack.getCount() > 1) count(context, String.valueOf(stack.getCount()), cx + cell - 0.5f, cy + cell - 0.5f);
        }
        return new float[] {x - 4, y - 4, 9 * cell + 8, 3 * cell + 8};
    }

    /** Stapel-Anzahl unten rechts im Fach, klein mit dunklem Schatten, damit sie auf jedem Gegenstand lesbar bleibt */
    private static void count(DrawContext context, String value, float right, float bottom) {
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(right, bottom);
        matrices.scale(0.72f, 0.72f);
        float w = Ui.boldWidth(value);
        Ui.bold(context, value, -w + 0.8f, -8.2f, 0xD0000000);
        Ui.bold(context, value, -w, -9, WHITE);
        matrices.popMatrix();
    }

    /** Rüstung mit Haltbarkeit links neben der Schnellleiste (nicht verkleinert) */
    private void armor(DrawContext context, MinecraftClient client) {
        int color = settings.color("armorhud.color");
        List<ItemStack> worn = new ArrayList<>();
        for (EquipmentSlot slot : WORN) {
            ItemStack stack = client.player.getEquippedStack(slot);
            if (!stack.isEmpty()) worn.add(stack);
        }
        if (worn.isEmpty()) return;
        int x = context.getScaledWindowWidth() / 2 + 99, y = context.getScaledWindowHeight() - 20;
        Ui.card(context, x - 3, y - 2, worn.size() * 17 + 4, 20, 7, color, 0.8f);
        for (int i = 0; i < worn.size(); i++) {
            context.drawItem(worn.get(i), x + i * 17, y);
            context.drawStackOverlay(client.textRenderer, worn.get(i), x + i * 17, y);
        }
    }

    /* Ein Gegenstand in Bildschirm-Einheiten bei (x, y), size = Anteil von 16 */
    private static void itemAt(DrawContext context, ItemStack stack, float x, float y, float size) {
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x, y);
        matrices.scale(size, size);
        context.drawItem(stack, 0, 0);
        matrices.popMatrix();
    }

    /** Roter Rand bei wenig Leben, pulsiert stärker je weniger übrig ist */
    private void lowHealth(DrawContext context, MinecraftClient client) {
        float health = client.player.getHealth(), limit = settings.number("lowhp.threshold") * 2;
        if (health > limit || client.player.isDead()) return;
        float danger = 1 - health / limit;
        float pulse = 0.55f + 0.45f * (float) Math.sin(System.currentTimeMillis() / (420.0 - danger * 220));
        int w = context.getScaledWindowWidth(), h = context.getScaledWindowHeight();
        context.drawTexture(RenderPipelines.GUI_TEXTURED, VIGNETTE, 0, 0, 0, 0, w, h, 256, 256, 256, 256,
            Ui.alpha(settings.color("lowhp.color"), (0.35f + 0.5f * danger) * pulse));
    }

    private float[] keystrokes(DrawContext context, MinecraftClient client) {
        GameOptions options = client.options;
        int color = settings.color("keystrokes.color");
        // Reihen ohne Überlappung: W | A S D | Maustasten (mit CPS höher) | Leertaste, je 2 Einheiten Abstand
        boolean cps = settings.on("keystrokes.cps");
        int mouseH = cps ? 26 : 18, total = 18 + 2 + 18 + 2 + mouseH + 2 + 18;
        int x = width - 64, y = height - 6 - total;
        key(context, options.forwardKey, "W", x + 20, y, 18, color);
        key(context, options.leftKey, "A", x, y + 20, 18, color);
        key(context, options.backKey, "S", x + 20, y + 20, 18, color);
        key(context, options.rightKey, "D", x + 40, y + 20, 18, color);
        int mouseY = y + 40, jumpY = mouseY + mouseH + 2;
        if (cps) {
            mouseKey(context, options.attackKey, "LMB", Stats.cps(0), x, mouseY, color);
            mouseKey(context, options.useKey, "RMB", Stats.cps(1), x + 30, mouseY, color);
        } else {
            key(context, options.attackKey, "LMB", x, mouseY, 28, color);
            key(context, options.useKey, "RMB", x + 30, mouseY, 28, color);
        }
        key(context, options.jumpKey, "", x, jumpY, 58, color);
        Ui.round(context, x + 19, jumpY + 8, 20, 1.5f, 0.75f, options.jumpKey.isPressed() ? 0xFF000000 : WHITE);
        return new float[] {x, y, 58, total};
    }

    /** Maustaste mit CPS darunter, 26 hoch */
    private static void mouseKey(DrawContext context, KeyBinding binding, String label, int cps, int x, int y, int color) {
        boolean pressed = binding.isPressed();
        if (pressed) Ui.round(context, x, y, 28, 26, 5, 0xFF000000 | color);
        else Ui.card(context, x, y, 28, 26, 5, color, 0.8f);
        Ui.bold(context, label, x + (28 - Ui.boldWidth(label)) / 2f, y + 4, pressed ? 0xFF000000 : WHITE);
        String value = cps + " CPS";
        Ui.text(context, value, x + (28 - Ui.width(value)) / 2f, y + 14.5f, pressed ? 0xB3000000 : SOFT);
    }

    private static void key(DrawContext context, KeyBinding binding, String label, int x, int y, int w, int color) {
        boolean pressed = binding.isPressed();
        if (pressed) Ui.round(context, x, y, w, 18, 5, 0xFF000000 | color);
        else Ui.card(context, x, y, w, 18, 5, color, 0.8f);
        Ui.bold(context, label, x + (w - Ui.boldWidth(label)) / 2f, y + 5, pressed ? 0xFF000000 : WHITE);
    }

    private static boolean harmful(StatusEffectInstance effect) {
        return effect.getEffectType().value().getCategory() == net.minecraft.entity.effect.StatusEffectCategory.HARMFUL;
    }

    private void armorWarning(DrawContext context, MinecraftClient client) {
        int color = settings.color("armorwarn.color");
        for (EquipmentSlot slot : WORN) {
            ItemStack stack = client.player.getEquippedStack(slot);
            if (stack.isEmpty() || !stack.isDamageable()) continue;
            int left = stack.getMaxDamage() - stack.getDamage();
            if (left * 100 > stack.getMaxDamage() * settings.number("armorwarn.below")) continue;
            String value = settings.get("armorwarn.value").equals("number") ? left + " / " + stack.getMaxDamage() : Math.round(100f * left / stack.getMaxDamage()) + " %";
            String text = Text.translatable("whitevisuals.armor_low", stack.getName()).getString() + "  ·  " + value;
            chip(context, (width - chipWidth(text)) / 2, height - 92, Ui.Icon.SHIELD, text, color);
            return;
        }
    }

    /** Zielkarte: Kopf, Name, Leben, Balken, Ausrüstung, Distanz */
    private float[] targetHud(DrawContext context, MinecraftClient client) {
        LivingEntity target = Stats.target();
        // Im Chat und im HUD-Editor bleibt die Karte zum Anschauen sichtbar
        if (target == null && (client.currentScreen instanceof net.minecraft.client.gui.screen.ChatScreen
            || client.currentScreen instanceof HudEditorScreen)) target = client.player;
        if (target != null && target != lastTarget) shownHealth = target.getHealth() / Math.max(1, target.getMaxHealth());
        if (target != null) lastTarget = target;
        targetAppear += ((target != null ? 1 : 0) - targetAppear) * 0.18f;
        if (targetAppear < 0.05f || lastTarget == null) return null;
        LivingEntity shown = lastTarget;

        int color = settings.color("targethud.color");
        float share = Math.max(0, Math.min(1, shown.getHealth() / Math.max(1, shown.getMaxHealth())));
        shownHealth += (share - shownHealth) * 0.12f;
        float size = settings.number("targethud.size") / 100f;
        boolean extra = settings.on("targethud.extra");
        int w = 128, h = extra ? 52 : 40;
        float x = 0.8f * Math.max(0, width - w * size), y = 0.6f * Math.max(0, height - h * size);

        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x, y + (1 - targetAppear) * 6);
        matrices.scale(size, size);
        glow(context, 0, 0, w, h, 10, color, 0.55f * targetAppear);
        Ui.card(context, 0, 0, w, h, 10, color, 0.88f * targetAppear);
        if (targetAppear > 0.6f) {
            int bar = settings.color("targethud.bar");
            if (shown instanceof AbstractClientPlayerEntity player) {
                PlayerSkinDrawer.draw(context, player.getSkin(), 6, 6, 28);
            } else {
                Ui.round(context, 6, 6, 28, 28, 7, 0xFF000000 | Ui.mix(0x101014, color, 0.14f));
                String initial = shown.getName().getString().substring(0, 1);
                Ui.bold(context, initial, 20 - Ui.boldWidth(initial) / 2f, 16, 0xFF000000 | color);
            }
            // Leben rechts oben, der Name bekommt den Rest der Zeile
            String health = String.format(Locale.ROOT, "%.1f", shown.getHealth() + shown.getAbsorptionAmount());
            float healthX = w - 7 - Ui.boldWidth(health);
            Ui.bold(context, health, healthX, 6, WHITE);
            glow(context, healthX - 9, 6.5f, 7, 7, 3.5f, bar, 0.9f);
            Ui.icon(context, Ui.Icon.HEART, healthX - 9, 6.5f, 7, 0xFF000000 | Ui.mix(bar, 0xFFFFFF, 0.15f));
            String name = shown.getName().getString();
            float room = healthX - 13 - 40;
            if (Ui.boldWidth(name) > room) {
                while (name.length() > 1 && Ui.boldWidth(name + "…") > room) name = name.substring(0, name.length() - 1);
                name += "…";
            }
            Ui.bold(context, name, 40, 6, WHITE);
            float barWidth = w - 47;
            Ui.round(context, 40, 18, barWidth, 3, 1.5f, 0xFF24242A);
            if (shownHealth > share) Ui.round(context, 40, 18, barWidth * shownHealth, 3, 1.5f, Ui.alpha(0xFFFFFF, 0.7f));
            if (share > 0.02f) {
                // leuchtender Balken: Schein darunter, Balken, heller Kern
                float pulse = 0.85f + 0.15f * (float) Math.sin(System.currentTimeMillis() / 400.0);
                glow(context, 40, 18, barWidth * share, 3, 1.5f, bar, 1.4f * pulse);
                Ui.round(context, 40, 18, barWidth * share, 3, 1.5f, 0xFF000000 | bar);
                Ui.round(context, 40.5f, 18.6f, Math.max(1, barWidth * share - 1), 1.1f, 0.55f, Ui.alpha(Ui.mix(bar, 0xFFFFFF, 0.65f), 0.9f));
            }
            List<ItemStack> gear = new ArrayList<>();
            for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.MAINHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                ItemStack stack = shown.getEquippedStack(slot);
                if (!stack.isEmpty()) gear.add(stack);
            }
            String distance = String.format(Locale.ROOT, "%.1f m", client.player.distanceTo(shown));
            if (gear.isEmpty()) Ui.text(context, Text.translatable("whitevisuals.armor", shown.getArmor()).getString(), 40, 26, SOFT);
            else for (int i = 0; i < Math.min(5, gear.size()); i++) itemAt(context, gear.get(i), 39 + i * 11, 24, 0.62f);
            Ui.text(context, distance, w - 7 - Ui.width(distance), 26, SOFT);
            if (extra) targetExtra(context, shown, w);
        }
        matrices.popMatrix();
        return new float[] {x, y, w * size, h * size};
    }

    /** Target HUD, dritte Zeile: Totem in der Hand, gezählte Totem-Pops, Trankwirkungen (soweit der Client sie kennt) */
    private void targetExtra(DrawContext context, LivingEntity shown, int w) {
        float cx = 40, y = 39;
        context.fill(40, 36, w - 7, 37, 0x14FFFFFF);
        boolean totem = Visuals.holdsTotem(shown);
        Ui.icon(context, Ui.Icon.SHIELD, cx, y, 7, totem ? 0xFFFFD23F : 0xFF55555E);
        String state = Text.translatable(totem ? "whitevisuals.target.totem" : "whitevisuals.target.nototem").getString();
        Ui.text(context, state, cx + 9, y, totem ? 0xFFFFD23F : SOFT);
        cx += 9 + Ui.width(state) + 6;
        int pops = Visuals.pops(shown);
        if (pops > 0) {
            String text = pops + "× Pop";
            Ui.bold(context, text, cx, y, 0xFF4DFF88);
            cx += Ui.boldWidth(text) + 6;
        }
        for (StatusEffectInstance effect : shown.getStatusEffects()) {
            if (cx > w - 12) break;
            int tint = effect.getEffectType().value().getColor();
            boolean bad = effect.getEffectType().value().getCategory() == net.minecraft.entity.effect.StatusEffectCategory.HARMFUL;
            Ui.round(context, cx, y + 0.5f, 6, 6, 3, 0xFF000000 | tint);
            if (bad) Ui.outline(context, cx - 0.5f, y, 7, 7, 3.5f, 0xFFFF4D5E);
            cx += 8;
        }
    }

    /** Weicher Schein um eine Fläche: mehrere wachsende, immer blassere runde Flächen */
    static void glow(DrawContext context, float x, float y, float w, float h, float r, int rgb, float strength) {
        if (strength <= 0.01f) return;
        for (int i = 7; i >= 1; i--) {
            float g = i * 1.3f;
            Ui.round(context, x - g, y - g, w + 2 * g, h + 2 * g, r + g, Ui.alpha(rgb, Math.min(1, strength * 0.14f * (8 - i) / 7f)));
        }
    }

    private void crosshair(DrawContext context) {
        int color = 0xFF000000 | settings.color("crosshair.color");
        int size = Math.round(settings.number("crosshair.size"));
        int x = context.getScaledWindowWidth() / 2, y = context.getScaledWindowHeight() / 2;
        switch (settings.get("crosshair.shape")) {
            case "dot" -> Ui.round(context, x - size / 2f, y - size / 2f, size, size, size / 2f, color);
            case "ring" -> Ui.outline(context, x - size, y - size, size * 2, size * 2, size, color);
            default -> {
                context.fill(x - size - 1, y, x - 1, y + 1, color);
                context.fill(x + 2, y, x + size + 2, y + 1, color);
                context.fill(x, y - size - 1, x + 1, y - 1, color);
                context.fill(x, y + 2, x + 1, y + size + 2, color);
            }
        }
    }

    /**
     * Kleine Pfeile im Kreis um das Fadenkreuz, je Wegpunkt einer, in seine Richtung (oben = geradeaus). Liegt er fast genau
     * vorn, verschwindet der Pfeil; nah = deutlicher. Eigene, schnelle und von Freunden geteilte Wegpunkte.
     */
    private void waypointArrows(DrawContext context, MinecraftClient client) {
        List<Waypoints.Point> points = new java.util.ArrayList<>(waypoints.active(client));
        Online online = OnlineClient.online;
        if (online != null && settings.on("waypoints.friends")) {
            String dimension = client.world.getRegistryKey().getValue().toString();
            for (Online.Waypoint shared : online.waypoints) {
                if (shared.dimension().equals(dimension)) points.add(new Waypoints.Point(shared.x() + 0.5, shared.y(), shared.z() + 0.5, "meet"));
            }
        }
        if (points.isEmpty()) return;
        var player = client.player;
        float cx = context.getScaledWindowWidth() / 2f, cy = context.getScaledWindowHeight() / 2f;
        float[] quads = new float[points.size() * 3 * 28];
        int used = 0;
        for (Waypoints.Point point : points) {
            double dx = point.x() - player.getX(), dz = point.z() - player.getZ();
            double distance = Math.sqrt(dx * dx + dz * dz);
            if (distance < 1.5) continue;
            float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            float diff = net.minecraft.util.math.MathHelper.wrapDegrees(yaw - player.getYaw());
            float fade = Math.min(1, (Math.abs(diff) - 6) / 8f); // fast genau vorn: der Punkt selbst ist im Bild
            if (fade <= 0) continue;
            float alpha = fade * (float) Math.max(0.45, 1 - distance / 400);
            int color = Ui.alpha(Ui.mix(point.color(), 0xFFFFFF, 0.55f), alpha);
            // schlanker Winkel aus zwei geglätteten Strichen, 17 px vom Mittelpunkt, Spitze nach außen; weicher Schein darunter
            double a = Math.toRadians(diff), ux = Math.sin(a), uy = -Math.cos(a); // Richtung nach außen
            float tipX = (float) (cx + ux * 19), tipY = (float) (cy + uy * 19);
            used = quad(quads, used, tipX - (float) ux * 2, tipY - (float) uy * 2, 4.5f, point.color(), alpha * 0.35f, true, 0, 0);
            for (int side = -1; side <= 1; side += 2) {
                double back = a + Math.PI + side * Math.toRadians(42); // vom Tip schräg zurück
                float endX = tipX + (float) (Math.sin(back) * 5.2), endY = tipY - (float) (Math.cos(back) * 5.2);
                used = quad(quads, used, tipX, tipY, 0.5f, color, 1, false, endX, endY);
            }
        }
        FlatQuads.add(context, quads, 0, used, 1, new net.minecraft.client.gui.ScreenRect(0, 0, context.getScaledWindowWidth(), context.getScaledWindowHeight()));
    }

    /**
     * Ein Viereck für FlatQuads: orb = weicher runder Punkt um (x, y) mit Radius r; sonst ein geglätteter Strich von (x, y)
     * nach (ex, ey) mit halber Breite r (die Textur läuft quer zum Strich weich aus, wie die Linien der Welt-Effekte).
     */
    private static int quad(float[] q, int at, float x, float y, float r, int argb, float alpha, boolean orb, float ex, float ey) {
        float[][] corners;
        if (orb) {
            corners = new float[][] {{x - r, y - r, 0, 0}, {x + r, y - r, 0.5f, 0}, {x + r, y + r, 0.5f, 1}, {x - r, y + r, 0, 1}};
        } else {
            float dx = ex - x, dy = ey - y, len = (float) Math.sqrt(dx * dx + dy * dy), nx = -dy / len * r * 1.6f, ny = dx / len * r * 1.6f;
            corners = new float[][] {{x + nx, y + ny, 0.656f, 1}, {ex + nx, ey + ny, 0.656f, 1}, {ex - nx, ey - ny, 0.656f, 0}, {x - nx, y - ny, 0.656f, 0}};
        }
        float a = alpha * ((argb >>> 24) == 0 ? 1 : (argb >>> 24) / 255f);
        for (float[] c : corners) {
            q[at++] = c[0];
            q[at++] = c[1];
            q[at++] = 0;
            q[at++] = Float.intBitsToFloat(argb & 0xFFFFFF);
            q[at++] = a;
            q[at++] = c[2];
            q[at++] = c[3];
        }
        return at;
    }

    /** FT Helper: Ereignisse der Anarchie mit Countdown oder „läuft“, darunter die vom Server genannten Koordinaten und Entfernung */
    private float[] ftHelper(DrawContext context, MinecraftClient client) {
        int color = settings.color("fthelper.color");
        long now = System.currentTimeMillis();
        boolean coords = settings.on("fthelper.eventcoords");
        List<FtHelper.Entry> list = FtHelper.shown(now);
        String title = "FT Helper", where = Text.translatable("whitevisuals.ft.anarchy", FtHelper.anarchy).getString();
        String running = Text.translatable("whitevisuals.ft.running").getString();
        float w = Math.max(150, Ui.boldWidth(title) + Ui.width(where) + 26);
        for (FtHelper.Entry e : list) {
            String time = FtHelper.countdown(e, now);
            w = Math.max(w, Ui.width("#" + e.anarchy() + " " + e.name()) + Ui.boldWidth(time == null ? running : time) + 42);
        }
        float h = 20;
        for (FtHelper.Entry e : list) h += coords && e.at() != null ? 25 : 15;
        if (list.isEmpty()) h += 15;
        float x = 5, y = height / 2f - h / 2;
        Ui.card(context, x, y, w, h, 8, color, 0.85f);
        Ui.icon(context, Ui.Icon.CLOCK, x + 7, y + 5.5f, 9, 0xFF000000 | color);
        Ui.bold(context, title, x + 20, y + 6, WHITE);
        Ui.text(context, where, x + w - 8 - Ui.width(where), y + 6, SOFT);
        float row = y + 21;
        if (list.isEmpty()) Ui.text(context, Text.translatable("whitevisuals.ft.empty").getString(), x + 8, row, SOFT);
        for (FtHelper.Entry e : list) {
            String time = FtHelper.countdown(e, now);
            boolean soon = time != null && e.start() - now < 60_000;
            Ui.round(context, x + 8, row + 2.5f, 4, 4, 2, time == null ? 0xFF4DFF88 : soon ? 0xFFFFC34D : 0xFF000000 | color);
            // eigene Anarchie hell, andere gedämpft, eigene Timer am leisesten
            Ui.text(context, "#" + e.anarchy() + " " + e.name(), x + 16, row, e.own() ? 0xFF6C6C76 : e.anarchy().equals(FtHelper.anarchy) ? WHITE : SOFT);
            String right = time == null ? running : time;
            Ui.bold(context, right, x + w - 8 - Ui.boldWidth(right), row, time == null ? 0xFF4DFF88 : 0xFF000000 | color);
            if (coords && e.at() != null) {
                int[] at = e.at();
                double dx = at[0] - client.player.getX(), dz = at[2] - client.player.getZ();
                Ui.text(context, at[0] + " " + at[1] + " " + at[2] + "  ·  " + Math.round(Math.sqrt(dx * dx + dz * dz)) + " m", x + 16, row + 10, SOFT);
                row += 25;
            } else {
                row += 15;
            }
        }
        return new float[] {x, y, w, h};
    }

    /** Gruppen-Sprache: wer gerade spricht (und das eigene Mikrofon), rechts oben untereinander */
    private void speakers(DrawContext context, MinecraftClient client) {
        Online online = OnlineClient.online;
        Online.Group group = online == null ? null : online.group;
        if (group == null) return;
        int color = 0x4DFF88;
        try {
            color = Integer.parseInt(group.color().substring(1), 16);
        } catch (RuntimeException keep) {
            // Standardfarbe
        }
        float y = 6;
        String me = client.getSession().getUsername();
        for (Online.Member member : group.members()) {
            boolean own = member.name().equalsIgnoreCase(me);
            if (!(own ? Voice.talking() : Voice.speaking(member.uuid()))) continue;
            float w = Ui.width(member.name()) + 24, x = context.getScaledWindowWidth() - w - 6;
            Ui.card(context, x, y, w, 15, 7.5f, color, 0.85f);
            Ui.icon(context, Ui.Icon.MIC, x + 6, y + 3.5f, 8, 0xFF000000 | color);
            Ui.text(context, member.name(), x + 17, y + 4, 0xFFFFFFFF);
            y += 18;
        }
    }
}
