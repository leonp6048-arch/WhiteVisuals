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
        int color = chest ? ChestView.accent() : settings.color("hotbar.color");
        String style = chest ? ChestView.style() : settings.get("hotbar.style");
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
            case "dark" -> { // einzelne dunkle, durchscheinende Fächer, das gewählte mit leuchtendem Rand in der Farbe
                for (int slot = 0; slot < 9; slot++) {
                    Ui.round(context, x + 1.5f + slot * 20, y + 1.5f, 19, 19, 2.5f, 0x9C0C0C10);
                    Ui.outline(context, x + 1.5f + slot * 20, y + 1.5f, 19, 19, 2.5f, 0x1FFFFFFF);
                }
                Hud.glow(context, sx, y + 1, 20, 20, 3, color, 0.55f);
                Ui.outline(context, sx, y + 1, 20, 20, 3, 0xFF000000 | color);
            }
            case "pixel" -> pixelFrame(context, x, y, Math.round(sx), color);
            case "vine" -> { // dunkles Glas, oben eine Ranke mit Blättern und Blüten, Auswahl als gepunkteter grüner Rahmen
                Ui.round(context, x, y, 182, 22, 4, 0xB00E120E);
                int flower = 0xFF000000 | Ui.mix(settings.color("hotbar.frame"), 0xFFFFFF, 0.2f);
                for (int i = 0; i < 182; i++) {
                    int vy = y - 1 + (int) Math.round(Math.sin(i / 6.0) * 1.1);
                    context.fill(x + i, vy, x + i + 1, vy + 1, 0xFF3E6A34);
                    if (i % 9 == 3) context.fill(x + i, vy - 1, x + i + 2, vy, 0xFF7CC860);
                    if (i % 30 == 14) {
                        context.fill(x + i - 1, vy, x + i + 2, vy + 1, flower);
                        context.fill(x + i, vy - 1, x + i + 1, vy + 2, flower);
                    }
                }
                int s = Math.round(sx);
                for (int k = 0; k < 20; k += 2) {
                    context.fill(s + k, y + 1, s + k + 1, y + 2, 0xFF8CE06A);
                    context.fill(s + k, y + 20, s + k + 1, y + 21, 0xFF8CE06A);
                    context.fill(s, y + 1 + k, s + 1, y + 2 + k, 0xFF8CE06A);
                    context.fill(s + 19, y + 1 + k, s + 20, y + 2 + k, 0xFF8CE06A);
                }
            }
            default -> { // glass
                Ui.card(context, x, y, 182, 22, 8, color, 0.85f);
                Ui.round(context, sx, y + 1, 20, 20, 3, Ui.alpha(color, 0.16f));
                Ui.outline(context, sx, y + 1, 20, 20, 3, Ui.alpha(color, 0.9f));
            }
        }
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = client.player.getInventory().getStack(slot);
            if (stack.isEmpty()) continue;
            // Eat Helper: passendes Essen leuchtet, in der Form des gewählten Stils
            int eat = Visuals.eatHint(stack);
            if (eat != 0) Visuals.eatMark(context, x + 2 + slot * 20, y + 2, 18, eat);
            context.drawItem(stack, x + 3 + slot * 20, y + 3);
            context.drawStackOverlay(client.textRenderer, stack, x + 3 + slot * 20, y + 3);
        }
        ItemStack offhand = client.player.getOffHandStack();
        boolean right = client.player.getMainArm() == net.minecraft.util.Arm.RIGHT;
        int ox = right ? x - 26 : x + 186;
        if (!offhand.isEmpty()) {
            sideSlot(context, style, ox, y, color);
            context.drawItem(offhand, ox + 3, y + 3);
            context.drawStackOverlay(client.textRenderer, offhand, ox + 3, y + 3);
            ox += right ? -26 : 26;
        }
        if (settings.on("hotbar.head")) { // eigenes Gesicht in einem Fach neben der Leiste
            sideSlot(context, style, ox, y, color);
            PlayerSkinDrawer.draw(context, client.player.getSkin(), ox + 3, y + 3, 16);
        }
        return true;
    }

    /** Einzelnes Fach neben der Schnellleiste (Zweithand, Gesicht) im Stil der Leiste */
    private void sideSlot(DrawContext context, String style, int x, int y, int color) {
        switch (style) {
            case "solid" -> Ui.round(context, x, y, 22, 22, 6, 0xF0121216);
            case "minimal" -> {}
            case "dark", "vine" -> Ui.round(context, x + 1.5f, y + 1.5f, 19, 19, 2.5f, 0x9C0C0C10);
            case "pixel" -> {
                int f = 0xFF000000 | settings.color("hotbar.frame");
                context.fill(x, y, x + 22, y + 22, 0xFF000000 | Ui.mix(f, 0x000000, 0.45f));
                context.fill(x + 1, y + 1, x + 21, y + 21, f);
                context.fill(x + 2, y + 2, x + 20, y + 20, 0xFF000000 | Ui.mix(f, 0x18161C, 0.75f));
            }
            default -> Ui.card(context, x, y, 22, 22, 8, color, 0.85f);
        }
    }

    /** Pixel-Rahmen: Holz- oder Pastellrahmen mit Lichtkante, Fächer mit Innenschatten, Auswahl als doppelter Rahmen */
    private void pixelFrame(DrawContext context, int x, int y, int s, int color) {
        int f = settings.color("hotbar.frame"), dark = 0xFF000000 | Ui.mix(f, 0x000000, 0.45f);
        context.fill(x - 1, y - 1, x + 183, y + 23, dark);
        context.fill(x, y, x + 182, y + 22, 0xFF000000 | f);
        context.fill(x, y, x + 182, y + 1, 0xFF000000 | Ui.mix(f, 0xFFFFFF, 0.4f));
        for (int slot = 0; slot < 9; slot++) {
            int sx = x + 2 + slot * 20;
            context.fill(sx, y + 2, sx + 18, y + 20, 0xE0000000 | Ui.mix(f, 0x18161C, 0.75f));
            context.fill(sx, y + 2, sx + 18, y + 3, 0x66000000); // Innenschatten oben und links
            context.fill(sx, y + 3, sx + 1, y + 20, 0x66000000);
        }
        int c = 0xFF000000 | color;
        context.fill(s - 1, y - 1, s + 21, y + 1, c);
        context.fill(s - 1, y + 21, s + 21, y + 23, c);
        context.fill(s - 1, y + 1, s + 1, y + 21, c);
        context.fill(s + 19, y + 1, s + 21, y + 21, c);
        context.fill(s + 1, y + 1, s + 3, y + 2, 0xFFFFFFFF); // Glanz oben links
    }

    void render(DrawContext context) {
        Ui.clean = settings.get("design.hudstyle").equals("hudclean");
        Ui.hudText(true);
        try {
            draw(context);
        } finally {
            Ui.clean = false;
            Ui.unit = 1;
            Ui.hudText(false);
        }
    }

    private void draw(DrawContext context) {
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
        if (client.options.getPerspective().isFirstPerson() && (FtHelper.active() || (settings.enabled("waypoints") || OnlineClient.grouped()) && settings.on("waypoints.arrows"))) waypointArrows(context, client);
        WaypointMarks.draw(context, settings.get("waypoints.style"));
        WaypointMarks.drawTnt(context);
        if (settings.enabled("group")) speakers(context, client);

        boxes.clear();
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.scale(SCALE, SCALE);
        Ui.unit = SCALE;
        width = Math.round(context.getScaledWindowWidth() / SCALE);
        height = Math.round(context.getScaledWindowHeight() / SCALE);

        if (settings.enabled("island")) element(context, "island", () -> island(context, client));
        else Music.want(false);
        element(context, "column", () -> column(context, client));
        if (pillShown("speed", "island.isbps")) element(context, "speedpill", () -> pill(context, Ui.Icon.WING, width * 0.148f, height * 0.49f, settings.color("speed.color"),
            String.format(Locale.ROOT, "%.2f", Stats.bps()), "BPS"));
        if (settings.enabled("potions")) element(context, "potions", () -> potions(context, client));
        if (settings.enabled("inventory")) element(context, "inventory", () -> inventory(context, client));
        if (settings.enabled("enchants")) element(context, "enchants", () -> enchants(context, client));
        if (settings.enabled("itemcounter")) element(context, "itemcounter", () -> itemCounter(context, client));
        if (settings.enabled("debuginfo")) element(context, "debuginfo", () -> debugInfo(context, client));
        if (settings.enabled("deathcam") && settings.on("deathcam.banner") && Visuals.deathSeconds() >= 0) deathBanner(context, client);
        if (settings.enabled("hotkeys")) element(context, "hotkeys", () -> hotkeys(context, client));
        Tags.draw(context, SCALE);
        if (settings.enabled("notifications")) notifications(context);
        if (settings.enabled("usetracker")) element(context, "usetracker", () -> UseTracker.draw(context, client, width, height));
        if (settings.enabled("playtime")) element(context, "playtime", () -> playtime(context, client));
        for (String id : SMALL) if (settings.enabled(id)) element(context, id, () -> small(context, client, id));
        if (settings.enabled("widgets") && settings.on("widgets.gauge")) element(context, "gauge", () -> gauge(context, client));
        if (settings.enabled("widgets")) element(context, "badges", () -> badges(context, client));
        if (settings.enabled("keystrokes")) element(context, "keystrokes", () -> keystrokes(context, client));
        if (settings.enabled("armorhud")) element(context, "armorhud", () -> { // gezeichnet in GUI-Einheiten wie bisher, Fläche in HUD-Einheiten
            Matrix3x2fStack inner = context.getMatrices();
            inner.pushMatrix();
            inner.scale(1 / SCALE, 1 / SCALE);
            Ui.hudText(false); // Werte sitzen dicht unter den Stücken
            Ui.unit /= SCALE;
            try {
                float[] b = armor(context, client);
                return b == null ? null : new float[] {b[0] / SCALE, b[1] / SCALE, b[2] / SCALE, b[3] / SCALE};
            } finally {
                Ui.hudText(true);
                inner.popMatrix();
            }
        });
        if (settings.enabled("armorwarn")) armorWarning(context, client);
        effectNotify(context, client);
        if (settings.enabled("targethud")) element(context, "targethud", () -> targetHud(context, client));
        if (settings.enabled("compass")) element(context, "compass", () -> compass(context, client));
        if (settings.enabled("bossbar") && !Visuals.removed("bossbar")) element(context, "bossbar", () -> bossbars(context, client));
        if (settings.enabled("scoreboard") && !Visuals.removed("scoreboard")) element(context, "scoreboard", () -> scoreboard(context, client));
        if (Visuals.on("fthelper")) element(context, "fthelper", () -> ftHelper(context, client));
        if (RwHelper.active() || settings.enabled("rwhelper") && client.currentScreen instanceof HudEditorScreen) element(context, "rwhelper", () -> rwHelper(context, client));
        matrices.popMatrix();
        if (settings.enabled("paperdoll") && !client.player.isInvisible()) paperdoll(context, client);
        if (settings.enabled("hitmarker")) hitmarker(context);
        if (settings.enabled("bowcharge") && settings.on("bowcharge.firstperson") && client.options.getPerspective().isFirstPerson()) bowRing(context, client);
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
    private float bowPull, bowShown;
    private long bowReleased, bowFull;

    /**
     * Bogen spannen (Ich-Sicht): ein feiner Ring genau um das Fadenkreuz füllt sich im Uhrzeigersinn mit der Spannung,
     * voll gespannt rastet er ein (Aufleuchten, ruhiges Pulsieren). Beim Loslassen läuft ein Lichtring nach außen.
     */
    private void bowLook(DrawContext context, String look, float cx, float cy, float size, int color, float pull, float a, long now) {
        float ease = 1 - (1 - pull) * (1 - pull), snap = pull >= 1 ? Math.max(0, 1 - (now - bowFull) / 240f) : 0;
        int tone = Ui.alpha(Ui.mix(Ui.mix(0xFFFFFF, color, 0.25f + 0.75f * pull), 0xFFFFFF, snap * 0.6f), a), track = Ui.alpha(0xFFFFFF, 0.16f * a);
        switch (look) {
            case "bcfocus" -> { // Sucher: vier Winkel ziehen sich um das Fadenkreuz zusammen
                float d = (17 - 9 * ease + 2 * snap) * size, leg = 4.5f * size, w = 1.1f;
                for (int sx = -1; sx <= 1; sx += 2) for (int sy = -1; sy <= 1; sy += 2) {
                    float x = cx + sx * d, y = cy + sy * d;
                    Ui.round(context, Math.min(x, x - sx * leg), y - w / 2, leg, w, w / 2, tone);
                    Ui.round(context, x - w / 2, Math.min(y, y - sy * leg), w, leg, w / 2, tone);
                }
            }
            case "bcbar" -> { // schmaler Balken unter dem Fadenkreuz, füllt sich von der Mitte nach außen
                float w = 34 * size, h = 2.4f, y = cy + 13 * size;
                Ui.round(context, cx - w / 2, y, w, h, h / 2, Ui.alpha(0x0B0C10, 0.55f * a));
                Ui.round(context, cx - w / 2 * pull, y, w * pull, h, h / 2, tone);
                if (snap > 0) Ui.outline(context, cx - w / 2 - 2 * snap, y - 2 * snap, w + 4 * snap, h + 4 * snap, 3, Ui.alpha(color, snap * a));
            }
            case "bcwings" -> { // zwei Bögen links und rechts wachsen von unten nach oben
                float r = 13 * size;
                int steps = Math.round(30 * size) + 10;
                for (int side = -1; side <= 1; side += 2) for (int i = 0; i <= steps; i++) {
                    double ang = Math.toRadians(52 - 104.0 * i / steps);
                    float x = cx + side * (float) Math.cos(ang) * r, y = cy + (float) Math.sin(ang) * r;
                    Ui.round(context, x - 0.7f, y - 0.7f, 1.4f, 1.4f, 0.7f, i <= steps * pull ? tone : track);
                }
            }
            case "bcdots" -> { // zwölf Punkte zünden nacheinander
                float r = (12 + 1.5f * snap) * size;
                for (int i = 0; i < 12; i++) {
                    double ang = -Math.PI / 2 + Math.PI * 2 * i / 12;
                    float lit = Math.max(0, Math.min(1, pull * 12 - i)), d = (1.5f + 1.1f * lit) * (float) Math.sqrt(size);
                    Ui.round(context, cx + (float) Math.cos(ang) * r - d / 2, cy + (float) Math.sin(ang) * r - d / 2, d, d, d / 2, lit > 0 ? Ui.alpha(Ui.mix(0xFFFFFF, color, lit), (0.3f + 0.7f * lit) * a) : track);
                }
            }
            default -> { // bcarrow: drei Winkel unter dem Fadenkreuz leuchten auf und rücken nach oben
                for (int i = 0; i < 3; i++) {
                    float lit = Math.max(0, Math.min(1, pull * 3 - i)), y = cy + (20 - i * 5 - 2.5f * ease) * size, half = (6.5f - i) * size;
                    int c = lit > 0 ? Ui.alpha(Ui.mix(0xFFFFFF, color, lit), (0.25f + 0.75f * lit) * a) : track;
                    for (float d = 0; d <= half; d += 0.6f) for (int side = -1; side <= 1; side += 2) Ui.round(context, cx + side * d - 0.6f, y + d * 0.55f - 0.6f, 1.2f, 1.2f, 0.6f, c);
                }
            }
        }
    }

    private void bowRing(DrawContext context, MinecraftClient client) {
        long now = System.currentTimeMillis();
        float pull = WorldFx.pull(client.player);
        if (pull == 0 && bowPull > 0.2f && settings.on("bowcharge.pulse")) bowReleased = now;
        if (pull >= 1 && bowPull < 1) bowFull = now;
        bowPull = pull;
        bowShown += ((pull > 0 ? 1 : 0) - bowShown) * 0.25f; // weich ein- und ausblenden
        float cx = context.getScaledWindowWidth() / 2f, cy = context.getScaledWindowHeight() / 2f;
        float size = settings.number("bowcharge.size") / 100f, bright = Math.min(1, settings.number("bowcharge.brightness") / 100f);
        int color = settings.color("bowcharge.color");
        float r = 10 * size;
        String look = settings.get("bowcharge.style");
        if (!look.equals("bcring")) {
            if (bowShown > 0.01f) bowLook(context, look, cx, cy, size, color, Math.min(1, pull), bowShown * bright, now);
        } else if (bowShown > 0.01f) {
            float a = bowShown * bright;
            Ui.circle(context, cx - r, cy - r, 2 * r, 1, Ui.alpha(0xFFFFFF, 0.16f * a)); // Spur
            int steps = 96, filled = Math.round(steps * Math.min(1, pull));
            for (int i = 0; i < filled; i++) { // Bogen von oben im Uhrzeigersinn, zum Ende hin in der Farbe
                double ang = -Math.PI / 2 + Math.PI * 2 * i / steps;
                float x = cx + (float) Math.cos(ang) * r, y = cy + (float) Math.sin(ang) * r, k = i / (float) steps;
                int c = Ui.mix(0xFFFFFF, color, 0.35f + 0.65f * k);
                Ui.round(context, x - 1.6f, y - 1.6f, 3.2f, 3.2f, 1.6f, Ui.alpha(c, 0.16f * a)); // weicher Schein
                Ui.round(context, x - 0.75f, y - 0.75f, 1.5f, 1.5f, 0.75f, Ui.alpha(c, 0.95f * a));
            }
            if (filled > 0 && pull < 1) { // Kopf des Bogens: kleiner heller Punkt
                double ang = -Math.PI / 2 + Math.PI * 2 * pull;
                float x = cx + (float) Math.cos(ang) * r, y = cy + (float) Math.sin(ang) * r;
                Ui.round(context, x - 1.6f, y - 1.6f, 3.2f, 3.2f, 1.6f, Ui.alpha(0xFFFFFF, a));
            }
            if (pull >= 1) { // eingerastet: kurzes Aufleuchten, danach ruhiges Atmen nach außen
                float snap = Math.min(1, (now - bowFull) / 260f), wave = ((now - bowFull) % 900) / 900f;
                float flash = (1 - snap) * (1 - snap);
                Ui.circle(context, cx - r - 2 * flash, cy - r - 2 * flash, 2 * r + 4 * flash, 1.4f, Ui.alpha(Ui.mix(color, 0xFFFFFF, 0.5f), (0.5f + 0.5f * flash) * a));
                float out = r + 7 * wave;
                Ui.circle(context, cx - out, cy - out, 2 * out, 1, Ui.alpha(color, 0.35f * (1 - wave) * a));
            }
        }
        long since = now - bowReleased;
        float life = Math.max(200, settings.number("bowcharge.pulseduration"));
        if (bowReleased > 0 && since < life) { // Loslassen: Lichtring läuft nach außen, vier kurze Strahlen
            float k = since / life, ease = 1 - (1 - k) * (1 - k) * (1 - k), fade = (1 - k) * bright;
            float out = r + 26 * size * ease;
            Ui.circle(context, cx - out, cy - out, 2 * out, 1.5f * (1 - k) + 0.5f, Ui.alpha(Ui.mix(color, 0xFFFFFF, 0.3f), 0.9f * fade));
            for (int i = 0; i < 4; i++) {
                double ang = Math.PI / 4 + Math.PI / 2 * i;
                float from = r + 4 + 14 * size * ease, to = from + 5 * size * (1 - k);
                for (float d = from; d < to; d += 0.8f)
                    Ui.round(context, cx + (float) Math.cos(ang) * d - 0.6f, cy + (float) Math.sin(ang) * d - 0.6f, 1.2f, 1.2f, 0.6f, Ui.alpha(0xFFFFFF, fade));
            }
        }
    }

    private void hitmarker(DrawContext context) {
        float t = (System.currentTimeMillis() - Stats.lastHitTime()) / settings.number("hitmarker.duration");
        if (t >= 1 || t < 0) return;
        float size = settings.number("hitmarker.size") / 100f;
        boolean crit = Stats.lastCrit;
        int color = switch (settings.get("hitmarker.colormode")) {
            case "accent" -> settings.color(Catalog.ACCENT.key());
            case "health" -> { // nach Leben des Ziels: grün voll, rot fast tot
                LivingEntity target = Stats.target();
                float share = target == null ? 1 : Visuals.health(target) / Math.max(1, Visuals.maxHealth(target));
                yield Ui.mix(0xFF4D5E, 0x4DFF88, Math.max(0, Math.min(1, share)));
            }
            default -> settings.color("hitmarker.color");
        };
        if (crit && settings.on("hitmarker.crit")) color = settings.color("hitmarker.critcolor");
        float s = (11 + 5 * t) * size * (crit && settings.on("hitmarker.crit") ? 1.3f : 1), cx = context.getScaledWindowWidth() / 2f, cy = context.getScaledWindowHeight() / 2f;
        int argb = Ui.alpha(color, 1 - t * t);
        switch (settings.get("hitmarker.style")) {
            case "brackets" -> { // vier Winkel, die nach außen gehen
                float d = s * 0.5f, l = s * 0.28f;
                for (int q = 0; q < 4; q++) {
                    float sx = q % 2 == 0 ? -1 : 1, sy = q < 2 ? -1 : 1;
                    Ui.round(context, cx + sx * d - (sx < 0 ? 0 : 1.2f), cy + sy * d - (sy < 0 ? 0 : l), 1.2f, l, 0.6f, argb);
                    Ui.round(context, cx + sx * d - (sx < 0 ? 0 : l), cy + sy * d - (sy < 0 ? 0 : 1.2f), l, 1.2f, 0.6f, argb);
                }
            }
            case "circle" -> Ui.outline(context, cx - s / 2, cy - s / 2, s, s, s / 2, argb);
            case "text" -> { // Schaden als Zahl, steigt rechts vom Fadenkreuz auf
                LivingEntity target = Stats.target();
                float lost = target == null || Stats.healthAtHit < 0 ? 0 : Stats.healthAtHit - Visuals.health(target);
                String text = lost > 0.05f ? String.format(Locale.ROOT, "-%.1f", lost) : crit ? "CRIT" : "HIT";
                context.getMatrices().pushMatrix();
                context.getMatrices().translate(cx + 8, cy - 4 - t * 10);
                context.getMatrices().scale(size, size);
                Ui.bold(context, text, 0, 0, argb);
                context.getMatrices().popMatrix();
            }
            default -> Ui.icon(context, Ui.Icon.CLOSE, cx - s / 2, cy - s / 2, s, argb);
        }
    }

    /** Kompass oben: Himmelsrichtungen um die Blickrichtung, darunter die Server-Adresse */
    private float[] compass(DrawContext context, MinecraftClient client) {
        int color = settings.color("compass.color");
        float w = 200, h = 16, x = (width - w) / 2f, y = settings.enabled("island") ? islandBottom() + 5 : 6;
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
        Ui.round(context, x + w / 2 - 0.5f, y, 1, 3, 0, 0xFF000000 | color);
        String server = client.getCurrentServerEntry() == null ? null : client.getCurrentServerEntry().address;
        if (server == null || !settings.on("compass.server")) return new float[] {x, y, w, h};
        Ui.text(context, server, x + (w - Ui.width(server)) / 2, y + h + 3, SOFT);
        return new float[] {x, y, w, h + 13};
    }

    /**
     * Esc-Menü rechts: die Gruppe mit Rüstung, Händen, Inventar und Schnellleiste. Alles kommt vom Spiel des Mitglieds selbst,
     * egal wo es ist; die Rüstung an der Figur zählt nicht, weil Server sie für Teams gegen gefärbtes Leder tauschen.
     */
    public static void friendsPanel(DrawContext context) {
        Settings settings = Visuals.settings;
        MinecraftClient client = MinecraftClient.getInstance();
        Online online = OnlineClient.online;
        if (settings == null || !settings.enabled("friends") || !settings.on("friends.panel") || client.world == null || online == null || !online.online()) return;
        Online.Group group = online.group;
        List<Online.Member> members = new ArrayList<>();
        if (group != null) for (Online.Member member : group.members()) if (!member.uuid().equals(online.uuid())) members.add(member);
        members.sort(java.util.Comparator.comparing(member -> !member.online()));
        if (members.size() > 4) members = members.subList(0, 4);
        float w = 9 * PITCH + 11, h = 20;
        for (Online.Member member : members) h += memberHeight(online, member);
        List<String> hint = members.isEmpty() ? MenuScreen.wrap(Text.translatable(group == null ? "whitevisuals.friends.nogroup" : "whitevisuals.group.add").getString(), w - 14) : List.of();
        h += hint.isEmpty() ? 0 : hint.size() * 10 + 5;
        context.createNewRootLayer();
        // rechts neben den Knöpfen des Spiels (204 breit, mittig): so verkleinert, dass nichts überlappt
        float room = (context.getScaledWindowWidth() - 214) / 2f - 8, fit = Math.min(1, Math.min(room / w, (context.getScaledWindowHeight() - 40f) / h));
        var matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(context.getScaledWindowWidth() - 8 - w * fit, 32); // unter dem Knopf „Deine Konten“
        matrices.scale(fit, fit);
        try {
            Ui.glass(context, 0, 0, w, h, 5, 1);
            Ui.bold(context, Ui.fit(group == null ? Text.translatable("whitevisuals.module.group").getString() : group.name(), w - 40), 7, 6, WHITE);
            if (group != null) {
                String count = group.members().stream().filter(Online.Member::online).count() + "/" + group.members().size();
                Ui.text(context, count, w - 7 - Ui.width(count), 6, SOFT);
            }
            float y = 20;
            for (String line : hint) {
                Ui.text(context, line, 7, y, SOFT);
                y += 10;
            }
            for (Online.Member member : members) {
                Ui.round(context, 7, y, w - 14, 0.5f, 0, 0x1EFFFFFF);
                drawMember(context, client, online, member, w, y);
                y += memberHeight(online, member);
            }
        } finally {
            matrices.popMatrix();
        }
    }

    private static final float PITCH = 14.5f;
    private static final net.minecraft.util.Identifier FIN = net.minecraft.util.Identifier.of("whitevisuals", "textures/gui/fin.png");

    private static float memberHeight(Online online, Online.Member member) {
        return !member.online() ? 18 : online.inventories.get(member.uuid()) == null ? 29 : 27 + 5 * PITCH;
    }

    /** Name und Server; Rüstung links, Haupt- und Zweithand rechts; drei Reihen Inventar; Schnellleiste mit gewähltem Fach */
    private static void drawMember(DrawContext context, MinecraftClient client, Online online, Online.Member member, float w, float y) {
        Online.Friend friend = online.friends.stream().filter(f -> f.uuid().equals(member.uuid())).findFirst().orElse(null);
        String name = Ui.fit(member.name(), 78);
        Ui.bold(context, name, 7, y + 5, member.online() ? WHITE : 0xFF7C7C86);
        String where = !member.online() ? Text.translatable("whitevisuals.friends.offline").getString() : friend == null ? "" : friend.server();
        where = Ui.fit(where == null ? "" : where, w - 22 - Ui.boldWidth(name));
        Ui.text(context, where, w - 7 - Ui.width(where), y + 5, SOFT);
        if (!member.online()) return;
        List<Online.Item> shared = online.inventories.get(member.uuid());
        if (shared == null) {
            Ui.text(context, Ui.fit(Text.translatable("whitevisuals.friends.waiting").getString(), w - 14), 7, y + 16, SOFT);
            return;
        }
        ItemStack[] items = new ItemStack[41]; // wie im Spiel: 0–8 Schnellleiste, 9–35 Inventar, 36–39 Füße bis Kopf, 40 Zweithand
        java.util.Arrays.fill(items, ItemStack.EMPTY);
        for (Online.Item item : shared) if (item.slot() >= 0 && item.slot() < items.length) items[item.slot()] = OnlineClient.stack(item);
        int selected = Math.max(0, Math.min(8, online.selectedSlots.getOrDefault(member.uuid(), 0)));
        float left = 5.75f, top = y + 17;
        for (int i = 0; i < 4; i++) slot(context, left + i * PITCH, top, items[39 - i], 0x16FFFFFF);
        slot(context, left + 7 * PITCH, top, items[selected], 0x16FFFFFF);
        slot(context, left + 8 * PITCH, top, items[40], 0x16FFFFFF);
        for (int i = 0; i < 27; i++) slot(context, left + i % 9 * PITCH, top + 2.5f + (1 + i / 9) * PITCH, items[9 + i], 0x0CFFFFFF);
        for (int i = 0; i < 9; i++) slot(context, left + i * PITCH, top + 5 + 4 * PITCH, items[i], i == selected ? 0x4CFFFFFF : 0x16FFFFFF);
    }

    /** Ein Fach der Gruppen-Karte: Feld, Gegenstand verkleinert, Haltbarkeit, Anzahl ab 2 */
    private static void slot(DrawContext context, float x, float y, ItemStack stack, int fill) {
        Ui.round(context, x, y, PITCH - 1, PITCH - 1, 1.5f, fill);
        if (stack.isEmpty()) return;
        itemAt(context, stack, x + 0.75f, y + 0.75f, 0.75f);
        if (stack.isDamaged()) {
            Ui.round(context, x + 2, y + 11.6f, 9.5f, 1, 0, 0x90000000);
            Ui.round(context, x + 2, y + 11.6f, Math.max(1, 9.5f * (stack.getMaxDamage() - stack.getDamage()) / stack.getMaxDamage()), 1, 0, 0xFF000000 | stack.getItemBarColor());
        }
        if (stack.getCount() > 1) count(context, String.valueOf(stack.getCount()), x + PITCH - 1, y + PITCH - 0.5f);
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
        float top = (settings.enabled("island") ? islandBottom() + 9 : 6) + (settings.enabled("compass") ? 26 : 0);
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
            appear(matrices, id, last, tx, ty, k);
            matrices.translate(-last[0], -last[1]);
        }
        float fade = Ui.fade, unit = Ui.unit;
        if (last != null) Ui.unit = unit * k;
        Ui.fade = fade * Math.min(1, shown(id) * 1.6f);
        Ui.bare = !settings.on("layout." + id + ".backdrop");
        float[] box;
        try {
            box = element.draw();
        } finally {
            Ui.unit = unit;
            Ui.fade = fade;
            Ui.bare = false;
        }
        matrices.popMatrix();
        if (box == null || box[2] <= 0 || box[3] <= 0) return;
        long now = System.currentTimeMillis();
        long[] times = born.computeIfAbsent(id, key -> new long[] {now, now});
        if (now - times[1] > 250) times[0] = now; // war weg und kommt wieder
        times[1] = now;
        if (last == null) {
            tx = box[0];
            ty = box[1];
            k = 1;
        }
        defaults.put(id, box);
        boxes.add(new Box(id, tx * SCALE, ty * SCALE, box[2] * k * SCALE, box[3] * k * SCALE));
    }

    /** Modul → HUD-Element, das es zeichnet (für die Vorschau im Menü) */
    private Element previewElement(DrawContext context, MinecraftClient client, String module) {
        return switch (module) {
            case "lookat", "date", "countdown", "jumps", "fpsgraph", "speeddial" -> () -> small(context, client, module);
            case "island" -> () -> island(context, client);
            case "usetracker" -> () -> UseTracker.draw(context, client, width, height);
            case "speed" -> () -> pill(context, Ui.Icon.WING, 5, 5, settings.color("speed.color"), String.format(Locale.ROOT, "%.2f", Stats.bps()), "BPS");
            case "potions" -> () -> potions(context, client);
            case "inventory" -> () -> inventory(context, client);
            case "enchants" -> () -> enchants(context, client);
            case "itemcounter" -> () -> itemCounter(context, client);
            case "debuginfo" -> () -> debugInfo(context, client);
            case "hotkeys" -> () -> hotkeys(context, client);
            case "playtime" -> () -> playtime(context, client);
            case "widgets" -> () -> settings.on("widgets.gauge") ? gauge(context, client) : badges(context, client);
            case "keystrokes" -> () -> keystrokes(context, client);
            case "targethud" -> () -> targetHud(context, client);
            case "compass" -> () -> compass(context, client);
            case "scoreboard" -> () -> scoreboard(context, client);
            case "armorhud" -> () -> {
                Matrix3x2fStack inner = context.getMatrices();
                inner.pushMatrix();
                inner.scale(1 / SCALE, 1 / SCALE);
                Ui.hudText(false);
                previewWrap = true;
                try {
                    float[] b = armor(context, client);
                    return b == null ? null : new float[] {b[0] / SCALE, b[1] / SCALE, b[2] / SCALE, b[3] / SCALE};
                } finally {
                    previewWrap = false;
                    Ui.hudText(true);
                    inner.popMatrix();
                }
            };
            default -> null;
        };
    }

    boolean hasPreview(String module) {
        return previewElement(null, null, module) != null;
    }

    /** Größe des Elements beim letzten Vorschaubild, damit das nächste genau ins Fenster passt */
    private final java.util.Map<String, float[]> previewBoxes = new java.util.HashMap<>();

    /**
     * Zeichnet das HUD-Element eines Moduls in der gerade gewählten Einstellung mittig und passend verkleinert in das
     * Rechteck x, y, w, h (Einheiten der aufrufenden Matrix). Das erste Bild misst nur (unsichtbar), ab dem zweiten passt es.
     */
    void preview(DrawContext context, MinecraftClient client, String module, float x, float y, float w, float h) {
        Element element = client.player == null ? null : previewElement(context, client, module);
        if (element == null) return;
        float[] last = previewBoxes.get(module);
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        float fade = Ui.fade;
        if (last == null) Ui.fade = 0;
        else {
            float k = Math.min(1.6f, Math.min(w / last[2], h / last[3]));
            matrices.translate(x + (w - last[2] * k) / 2, y + (h - last[3] * k) / 2);
            matrices.scale(k, k);
            matrices.translate(-last[0], -last[1]);
        }
        try {
            float[] box = element.draw();
            if (box != null && box[2] > 0 && box[3] > 0) previewBoxes.put(module, box);
        } finally {
            Ui.fade = fade;
            matrices.popMatrix();
        }
    }

    /** Je Element: seit wann es zu sehen ist, wann es zuletzt gezeichnet wurde */
    private final java.util.Map<String, long[]> born = new java.util.HashMap<>();

    /** Einblenden noch einmal zeigen (Vorschau im HUD-Editor) */
    void replay(String id) {
        long[] times = born.get(id);
        if (times != null) times[0] = System.currentTimeMillis();
    }

    /** Fortschritt des Einblendens, 0 … 1 in 340 ms; ohne Animation immer 1 */
    private float shown(String id) {
        if (settings.get("layout." + id + ".haanim").equals("hanone")) return 1;
        long[] times = born.get(id);
        long now = System.currentTimeMillis();
        return times == null || now - times[1] > 250 ? 0 : Math.min(1, (now - times[0]) / 340f);
    }

    /** Einblend-Animation um die Mitte des Elements: Aufploppen, Hereingleiten von der nächsten Kante oder Umklappen */
    private void appear(Matrix3x2fStack matrices, String id, float[] last, float tx, float ty, float k) {
        float t = shown(id);
        if (t >= 1) return;
        float ease = 1 - (float) Math.pow(1 - t, 3), cx = last[2] / 2, cy = last[3] / 2;
        switch (settings.get("layout." + id + ".haanim")) {
            case "hapop" -> {
                float back = 1 + 2.7f * (float) Math.pow(t - 1, 3) + 1.7f * (float) Math.pow(t - 1, 2), size = 0.55f + 0.45f * back; // schwingt leicht über
                matrices.translate(cx, cy);
                matrices.scale(size, size);
                matrices.translate(-cx, -cy);
            }
            case "haslide" -> {
                float mx = tx + cx * k, my = ty + cy * k;
                float left = mx, right = width - mx, up = my, down = height - my, nearest = Math.min(Math.min(left, right), Math.min(up, down)), away = 40 * (1 - ease);
                matrices.translate(nearest == left ? -away : nearest == right ? away : 0, nearest == left || nearest == right ? 0 : nearest == up ? -away : away);
            }
            case "haflip" -> {
                matrices.translate(cx, cy);
                matrices.scale(1, Math.max(0.02f, ease));
                matrices.translate(-cx, -cy);
            }
            default -> { }
        }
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
        if (settings.enabled("watermark")) y = chip(context, 5, y, Ui.Icon.LOGO, "Aetheris", settings.color("watermark.color"));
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
            // wenig Totems: Zahl rot und pulsierend, damit man es im Kampf sofort sieht
            int warn = totems <= 1 ? Ui.mix(0xFF4D5E, 0xFFFFFF, 0.25f + 0.25f * (float) Math.sin(System.currentTimeMillis() / 160.0)) : 0xFFFFFF;
            y = chipItem(context, 5, y, new ItemStack(net.minecraft.item.Items.TOTEM_OF_UNDYING), totems + "  " + Text.translatable("whitevisuals.hud.totems").getString(),
                settings.color("totems.color"), 0xFF000000 | warn);
        }
        if (settings.enabled("speed") && !Ui.clean) y = chip(context, 5, y, Ui.Icon.GAUGE, String.format(Locale.ROOT, "%.2f BPS", Stats.bps()), settings.color("speed.color"));
        if (settings.enabled("cooldowns")) y = cooldowns(context, client, y);
        return new float[] {5, 5, columnWidth, y - 8};
    }

    /**
     * Eigenes HUD „Verzauberungen“ (verschieb- und skalierbar im HUD-Editor, nicht Teil der linken Spalte): Karte mit
     * Gegenstand und Name, darunter je Verzauberung Name links und Stufe rechts; Höchststufe in der Farbe, Flüche rot.
     * Standardplatz rechts neben der Schnellleiste. Im HUD-Editor ohne verzauberten Gegenstand ein Beispiel zum Verschieben.
     */
    private static ItemStack enchantSeen = ItemStack.EMPTY;
    private static long enchantSince;

    private float[] enchants(DrawContext context, MinecraftClient client) {
        if (settings.get("enchants.mode").equals("ensigns")) return enchantSigns(context, client);
        if (settings.get("enchants.mode").equals("enicons")) return enchantIcons(context, client);
        ItemStack stack = client.player.getMainHandStack();
        var list = net.minecraft.enchantment.EnchantmentHelper.getEnchantments(stack);
        boolean example = list.isEmpty() && client.currentScreen instanceof HudEditorScreen;
        if (list.isEmpty() && !example) return null;
        int color = settings.color("enchants.color");
        List<String[]> rows = new java.util.ArrayList<>();
        List<Integer> colors = new java.util.ArrayList<>();
        if (example) {
            stack = new ItemStack(net.minecraft.item.Items.NETHERITE_SWORD);
            rows.add(new String[] {"Sharpness", "V"});
            colors.add(color);
            rows.add(new String[] {"Unbreaking", "II"});
            colors.add(0xD8D8E0);
        }
        for (var entry : list.getEnchantmentEntries()) {
            if (rows.size() == 8) break;
            var enchantment = entry.getKey();
            int level = entry.getIntValue();
            String roman = enchantment.value().getMaxLevel() == 1 ? "" : Text.translatable("enchantment.level." + level).getString();
            rows.add(new String[] {enchantment.value().description().getString(), roman});
            colors.add(enchantment.isIn(net.minecraft.registry.tag.EnchantmentTags.CURSE) ? 0xFF3B50 : level >= enchantment.value().getMaxLevel() ? color : 0xD8D8E0);
        }
        float nameW = 0, levelW = 0;
        for (String[] row : rows) {
            nameW = Math.max(nameW, Ui.width(row[0]));
            levelW = Math.max(levelW, Ui.boldWidth(row[1]));
        }
        String title = Ui.fit(stack.getName().getString(), 120);
        int w = Math.round(Math.max(Ui.boldWidth(title) + 30, nameW + levelW + 24)), h = 22 + rows.size() * 11;
        float x = width / 2f + 96 / SCALE, y = height - h - 4; // rechts neben der Schnellleiste (91 GUI-Pixel halbe Breite)
        Ui.card(context, x, y, w, 17, 4, color, 0.95f);
        itemAt(context, stack, x + 4, y + 2.5f, 0.75f);
        Ui.text(context, title, x + 20, y + 4.5f, WHITE);
        for (int i = 0; i < rows.size(); i++) {
            float ry = y + 23 + i * 11;
            int c = 0xFF000000 | colors.get(i);
            loose(context, rows.get(i)[0], x + 6, ry, c);
            loose(context, rows.get(i)[1], x + w - 6 - Ui.measure(rows.get(i)[1], false), ry, c);
        }
        return new float[] {x, y, w, h};
    }

    /** Symbol je Verzauberung: ein Gegenstand des Spiels, der sie erklärt */
    private static final java.util.Map<String, net.minecraft.item.Item> ENCHANT_ICONS = java.util.Map.ofEntries(
        java.util.Map.entry("sharpness", net.minecraft.item.Items.DIAMOND_SWORD), java.util.Map.entry("smite", net.minecraft.item.Items.ZOMBIE_HEAD), java.util.Map.entry("bane_of_arthropods", net.minecraft.item.Items.SPIDER_EYE),
        java.util.Map.entry("knockback", net.minecraft.item.Items.PISTON), java.util.Map.entry("fire_aspect", net.minecraft.item.Items.BLAZE_POWDER), java.util.Map.entry("looting", net.minecraft.item.Items.EMERALD),
        java.util.Map.entry("sweeping_edge", net.minecraft.item.Items.IRON_SWORD), java.util.Map.entry("efficiency", net.minecraft.item.Items.GOLDEN_PICKAXE), java.util.Map.entry("silk_touch", net.minecraft.item.Items.FEATHER),
        java.util.Map.entry("fortune", net.minecraft.item.Items.DIAMOND), java.util.Map.entry("unbreaking", net.minecraft.item.Items.ANVIL), java.util.Map.entry("mending", net.minecraft.item.Items.EXPERIENCE_BOTTLE),
        java.util.Map.entry("protection", net.minecraft.item.Items.SHIELD), java.util.Map.entry("fire_protection", net.minecraft.item.Items.MAGMA_CREAM), java.util.Map.entry("blast_protection", net.minecraft.item.Items.TNT),
        java.util.Map.entry("projectile_protection", net.minecraft.item.Items.ARROW), java.util.Map.entry("feather_falling", net.minecraft.item.Items.FEATHER), java.util.Map.entry("thorns", net.minecraft.item.Items.CACTUS),
        java.util.Map.entry("respiration", net.minecraft.item.Items.PUFFERFISH), java.util.Map.entry("aqua_affinity", net.minecraft.item.Items.HEART_OF_THE_SEA), java.util.Map.entry("depth_strider", net.minecraft.item.Items.PRISMARINE_SHARD),
        java.util.Map.entry("frost_walker", net.minecraft.item.Items.ICE), java.util.Map.entry("soul_speed", net.minecraft.item.Items.SOUL_SAND), java.util.Map.entry("swift_sneak", net.minecraft.item.Items.SCULK),
        java.util.Map.entry("power", net.minecraft.item.Items.BOW), java.util.Map.entry("punch", net.minecraft.item.Items.PISTON), java.util.Map.entry("flame", net.minecraft.item.Items.FIRE_CHARGE), java.util.Map.entry("infinity", net.minecraft.item.Items.SPECTRAL_ARROW),
        java.util.Map.entry("quick_charge", net.minecraft.item.Items.CROSSBOW), java.util.Map.entry("multishot", net.minecraft.item.Items.FIREWORK_ROCKET), java.util.Map.entry("piercing", net.minecraft.item.Items.TIPPED_ARROW),
        java.util.Map.entry("loyalty", net.minecraft.item.Items.LEAD), java.util.Map.entry("riptide", net.minecraft.item.Items.TRIDENT), java.util.Map.entry("channeling", net.minecraft.item.Items.LIGHTNING_ROD), java.util.Map.entry("impaling", net.minecraft.item.Items.PRISMARINE_CRYSTALS),
        java.util.Map.entry("density", net.minecraft.item.Items.HEAVY_CORE), java.util.Map.entry("breach", net.minecraft.item.Items.MACE), java.util.Map.entry("wind_burst", net.minecraft.item.Items.WIND_CHARGE),
        java.util.Map.entry("lure", net.minecraft.item.Items.FISHING_ROD), java.util.Map.entry("luck_of_the_sea", net.minecraft.item.Items.NAUTILUS_SHELL), java.util.Map.entry("vanishing_curse", net.minecraft.item.Items.ENDER_EYE), java.util.Map.entry("binding_curse", net.minecraft.item.Items.CHAIN_COMMAND_BLOCK));

    /** Farbe je Stufe: I grau, II grün, III blau, IV lila, V rot, darüber (Server-Items) gold */

    /** true, solange die eigene Anzeige mit Namen zu sehen ist: dann bleibt der Name des Spiels über der Schnellleiste weg */
    public static boolean enchantTitle() {
        Settings settings = Visuals.settings;
        return settings != null && settings.enabled("enchants") && settings.get("enchants.mode").equals("enicons") && System.currentTimeMillis() - enchantSince < 3500
            && !net.minecraft.enchantment.EnchantmentHelper.getEnchantments(enchantSeen).isEmpty();
    }

    /**
     * Symbol-Modus (wie auf PvP-Packs): nach dem Wechsel auf ein verzaubertes Item stehen mittig über der Lebensleiste der Name und
     * darunter je Zeile Symbol, Verzauberung und ein farbiges Schild mit der Stufe. Blendet nach 3,5 s aus.
     */
    private float[] enchantIcons(DrawContext context, MinecraftClient client) {
        boolean editor = client.currentScreen instanceof HudEditorScreen;
        ItemStack stack = client.player.getMainHandStack();
        long now = System.currentTimeMillis();
        if (!ItemStack.areItemsEqual(stack, enchantSeen) || !java.util.Objects.equals(stack.get(net.minecraft.component.DataComponentTypes.ENCHANTMENTS), enchantSeen.get(net.minecraft.component.DataComponentTypes.ENCHANTMENTS))) {
            enchantSeen = stack.copy();
            enchantSince = now;
        }
        var list = net.minecraft.enchantment.EnchantmentHelper.getEnchantments(stack);
        float age = (now - enchantSince) / 1000f;
        if (!editor && (list.isEmpty() || age > 3.5f)) return null;
        float fade = editor ? 1 : Math.min(1, Math.min(age / 0.18f, (3.5f - age) / 0.5f));
        record Row(net.minecraft.item.Item icon, String name, int level, boolean curse) {}
        List<Row> rows = new ArrayList<>();
        for (var entry : list.getEnchantmentEntries()) {
            if (rows.size() == 9) break;
            var enchantment = entry.getKey();
            String path = enchantment.getKey().map(k -> k.getValue().getPath()).orElse("");
            rows.add(new Row(ENCHANT_ICONS.getOrDefault(path, net.minecraft.item.Items.ENCHANTED_BOOK), enchantment.value().description().getString(),
                enchantment.value().getMaxLevel() == 1 && entry.getIntValue() == 1 ? 0 : entry.getIntValue(), enchantment.isIn(net.minecraft.registry.tag.EnchantmentTags.CURSE)));
        }
        if (rows.isEmpty()) {
            rows.add(new Row(net.minecraft.item.Items.GOLDEN_PICKAXE, "Efficiency", 5, false));
            rows.add(new Row(net.minecraft.item.Items.ANVIL, "Unbreaking", 3, false));
            rows.add(new Row(net.minecraft.item.Items.EXPERIENCE_BOTTLE, "Mending", 0, false));
        }
        String title = stack.isEmpty() ? "Pickaxe" : stack.getName().getString();
        boolean island = settings.enabled("armorhud") && settings.get("armorhud.layout").startsWith("island");
        float bottom = height - (island ? 82 : 60) / SCALE, h = 14 + rows.size() * 12, y = bottom - h + (1 - fade) * 4, widest = Ui.boldWidth(title);
        Ui.signature(context, title, width / 2f - Ui.boldWidth(title) / 2f, y, Ui.alpha(settings.color("enchants.color"), fade));
        float ry = y + 13;
        for (Row row : rows) {
            String level = row.level() == 0 ? "" : row.level() <= 10 ? Text.translatable("enchantment.level." + row.level()).getString() : String.valueOf(row.level());
            float badge = Ui.boldWidth(level), w = 13 + Ui.width(row.name()) + (badge > 0 ? 5 + badge : 0), x = width / 2f - w / 2;
            widest = Math.max(widest, w);
            if (fade > 0.35f) itemAt(context, new ItemStack(row.icon()), x, ry, 0.62f); // Gegenstände lassen sich nicht blass zeichnen
            Ui.text(context, row.name(), x + 13, ry + 1, Ui.alpha(row.curse() ? 0xFF6A74 : 0xD6D6DE, fade));
            if (badge > 0) {
                Ui.bold(context, level, x + w - badge, ry + 1, Ui.alpha(0xFFFFFF, fade));
            }
            ry += 12;
        }
        return new float[] {width / 2f - widest / 2, y, widest, h};
    }

    /**
     * Zeichen-Modus: wechselt man auf ein verzaubertes Item, erscheint 3 s lang über der Schnellleiste eine Reihe kleiner Abzeichen,
     * je Verzauberung zwei Buchstaben und die Stufe; volle Stufe in der Modulfarbe, Flüche rot. Blendet weich ein und aus.
     */
    private float[] enchantSigns(DrawContext context, MinecraftClient client) {
        ItemStack stack = client.player.getMainHandStack();
        long now = System.currentTimeMillis();
        if (!ItemStack.areItemsAndComponentsEqual(stack, enchantSeen)) {
            enchantSeen = stack.copy();
            enchantSince = now;
        }
        var list = net.minecraft.enchantment.EnchantmentHelper.getEnchantments(stack);
        boolean editor = client.currentScreen instanceof HudEditorScreen;
        float age = (now - enchantSince) / 1000f;
        if (!editor && (list.isEmpty() || age > 3)) return null;
        float fade = editor ? 1 : Math.min(1, Math.min(age / 0.18f, (3 - age) / 0.5f));
        int color = settings.color("enchants.color");
        List<String[]> signs = new ArrayList<>();
        List<Integer> tints = new ArrayList<>();
        for (var entry : list.getEnchantmentEntries()) {
            var enchantment = entry.getKey();
            String name = enchantment.value().description().getString().replaceAll("[^\\p{L}]", "");
            String sign = name.length() >= 2 ? name.substring(0, 1).toUpperCase(Locale.ROOT) + name.substring(1, 2).toLowerCase(Locale.ROOT) : name;
            int level = entry.getIntValue();
            signs.add(new String[] {sign, enchantment.value().getMaxLevel() == 1 ? "" : Text.translatable("enchantment.level." + level).getString()});
            tints.add(enchantment.isIn(net.minecraft.registry.tag.EnchantmentTags.CURSE) ? 0xFF3B50 : level >= enchantment.value().getMaxLevel() ? color : 0xD8D8E0);
        }
        if (signs.isEmpty()) {
            signs.add(new String[] {"Sh", "V"});
            tints.add(color);
        }
        float total = -4;
        for (String[] s : signs) total += Ui.boldWidth(s[0]) + (s[1].isEmpty() ? 0 : Ui.width(s[1]) + 2) + 12 + 4;
        float x = Math.round(width / 2f - total / 2), y = height - 92 + (1 - fade) * 4;
        float startX = x;
        for (int i = 0; i < signs.size(); i++) {
            String[] s = signs.get(i);
            float w = Ui.boldWidth(s[0]) + (s[1].isEmpty() ? 0 : Ui.width(s[1]) + 2) + 12;
            int tint = tints.get(i);
            Ui.card(context, x, y, w, 14, 7, tint, 0.85f * fade);
            Ui.bold(context, s[0], x + 6, y + 3, Ui.alpha(tint, fade));
            if (!s[1].isEmpty()) Ui.text(context, s[1], x + 8 + Ui.boldWidth(s[0]), y + 3, Ui.alpha(0xB8B8C0, fade));
            x += w + 4;
        }
        return new float[] {startX, y, total, 14};
    }

    /**
     * Item-Zähler links neben der Schnellleiste: wie viele vom gehaltenen Item im Inventar sind (Blöcke, Perlen, Äpfel …),
     * mit Bogen oder Armbrust die Pfeile, mit angelegter Elytra die Raketen. Nichts zu zählen: nichts gezeigt.
     */
    private float[] itemCounter(DrawContext context, MinecraftClient client) {
        var inventory = client.player.getInventory();
        ItemStack held = client.player.getMainHandStack(), shown = held;
        java.util.function.Predicate<ItemStack> counted = null;
        boolean ammo = settings.on("itemcounter.ammo");
        if (ammo && (held.isOf(net.minecraft.item.Items.BOW) || held.isOf(net.minecraft.item.Items.CROSSBOW))) {
            counted = stack -> stack.isIn(net.minecraft.registry.tag.ItemTags.ARROWS);
            shown = new ItemStack(net.minecraft.item.Items.ARROW);
        } else if (ammo && client.player.getEquippedStack(net.minecraft.entity.EquipmentSlot.CHEST).isOf(net.minecraft.item.Items.ELYTRA) && (held.isEmpty() || held.isOf(net.minecraft.item.Items.FIREWORK_ROCKET))) {
            counted = stack -> stack.isOf(net.minecraft.item.Items.FIREWORK_ROCKET);
            shown = new ItemStack(net.minecraft.item.Items.FIREWORK_ROCKET);
        } else if (!held.isEmpty() && held.isStackable() && (settings.on("itemcounter.blocks") || !(held.getItem() instanceof net.minecraft.item.BlockItem))) {
            ItemStack same = held;
            counted = stack -> ItemStack.areItemsAndComponentsEqual(stack, same);
        }
        boolean example = counted == null && client.currentScreen instanceof HudEditorScreen;
        if (counted == null && !example) return null;
        int total = 0;
        if (example) {
            shown = new ItemStack(net.minecraft.item.Items.ENDER_PEARL);
            total = 48;
        } else {
            for (int i = 0; i < inventory.size(); i++) if (counted.test(inventory.getStack(i))) total += inventory.getStack(i).getCount(); // mit Zweithand
        }
        if (total <= 0 && !example) return null;
        int color = settings.color("itemcounter.color");
        String value = String.valueOf(total);
        float w = Ui.boldWidth(value) + 30, h = 20, x = width / 2f - 96 / SCALE - w, y = height - h - 4; // links neben der Schnellleiste (91 GUI-Pixel halbe Breite)
        Ui.black(context, x, y, w, h, 6, color, 0.92f);
        itemAt(context, shown, x + 4, y + 4, 0.75f);
        // wenig übrig: Zahl in Rot, damit es auffällt
        Ui.bold(context, value, x + 23, y + 6, total <= 4 ? 0xFFFF4D5E : WHITE);
        return new float[] {x, y, w, h};
    }

    /**
     * Kompaktes F3: FPS, Ping, Koordinaten, Blickrichtung und Tempo in einer Karte, unten links über dem Chat.
     * Ersetzt das große F3 nicht, zeigt nur das Wichtigste ruhig an.
     */
    private float[] debugInfo(DrawContext context, MinecraftClient client) {
        var player = client.player;
        java.util.List<String[]> rows = new java.util.ArrayList<>();
        rows.add(new String[] {"FPS", String.valueOf(client.getCurrentFps())});
        if (settings.on("debuginfo.ping")) rows.add(new String[] {"Ping", ping(client) + " ms"});
        rows.add(new String[] {"XYZ", String.format(java.util.Locale.ROOT, "%.1f  %.1f  %.1f", player.getX(), player.getY(), player.getZ())});
        if (settings.on("debuginfo.direction")) {
            float yaw = net.minecraft.util.math.MathHelper.wrapDegrees(player.getYaw());
            String facing = player.getHorizontalFacing().asString();
            rows.add(new String[] {Text.translatable("whitevisuals.debuginfo.facing").getString(),
                Text.translatable("whitevisuals.debuginfo." + facing).getString() + String.format(java.util.Locale.ROOT, "  %.0f°", yaw)});
        }
        if (settings.on("debuginfo.speed")) {
            var v = player.getVelocity();
            double bps = Math.sqrt((player.getX() - player.lastX) * (player.getX() - player.lastX) + (player.getZ() - player.lastZ) * (player.getZ() - player.lastZ)) * 20;
            if (v.lengthSquared() < 1e-8 && bps < 0.01) bps = 0;
            rows.add(new String[] {Text.translatable("whitevisuals.debuginfo.speed").getString(), String.format(java.util.Locale.ROOT, "%.2f b/s", bps)});
        }
        int color = settings.color("debuginfo.color");
        float label = 0, value = 0;
        for (String[] row : rows) {
            label = Math.max(label, Ui.width(row[0]));
            value = Math.max(value, Ui.width(row[1]));
        }
        float w = Math.max(78, label + value + 22), h = rows.size() * 11 + 18, x = 5, y = height - h - 60 / SCALE;
        head(context, x, y, w, Ui.Icon.GAUGE, "info", color);
        float ry = y + 20;
        for (String[] row : rows) {
            loose(context, row[0], x + 6, ry, 0xFFC4C4CC);
            loose(context, row[1], x + w - 6 - Ui.measure(row[1], false), ry, WHITE);
            ry += 11;
        }
        return new float[] {x, y, w, h};
    }

    /** Todes-Plakette: breites Band fährt von oben herein, darunter die Koordinaten des Todes */
    private void deathBanner(DrawContext context, MinecraftClient client) {
        float t = Visuals.deathSeconds(), k = Math.min(1, t / 0.45f), ease = 1 - (1 - k) * (1 - k) * (1 - k);
        int color = settings.color("deathcam.color");
        String title = Text.translatable("whitevisuals.deathcam.title").getString().toUpperCase(Locale.ROOT);
        String where = String.format(Locale.ROOT, "%d  %d  %d", client.player.getBlockX(), client.player.getBlockY(), client.player.getBlockZ());
        float w = Math.max(Ui.boldWidth(title) * 2 + 40, 220), h = 40, x = width / 2f - w / 2, y = 22 - (1 - ease) * 60;
        Ui.card(context, x, y, w, h, 6, color, 0.95f);
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(width / 2f, y + 7);
        matrices.scale(2, 2);
        Ui.signature(context, title, -Ui.boldWidth(title) / 2, 0, 0xFF000000 | color);
        matrices.popMatrix();
        Ui.text(context, where, width / 2f - Ui.width(where) / 2, y + h + 4, Ui.alpha(0xFFFFFF, 0.8f * ease));
    }

    private record Toggle(String module, boolean on, long at) {}
    private static final java.util.ArrayDeque<Toggle> TOGGLES = new java.util.ArrayDeque<>();

    /** Modul per Taste umgeschaltet: kurze Karte (Benachrichtigungen) */
    public static void toggled(String module, boolean on) {
        TOGGLES.addFirst(new Toggle(module, on, System.currentTimeMillis()));
        while (TOGGLES.size() > 4) TOGGLES.removeLast();
    }

    /** Benachrichtigungen unten rechts: Modulname, an (grün) oder aus (rot); gleiten herein und verblassen nach 2 s */
    private void notifications(DrawContext context) {
        long now = System.currentTimeMillis();
        TOGGLES.removeIf(t -> now - t.at() > 2000);
        float y = height - 30;
        int accent = settings.color("notifications.color");
        for (Toggle t : TOGGLES) {
            float age = (now - t.at()) / 1000f, in = Math.min(1, age / 0.22f), fade = Math.min(1, (2 - age) / 0.4f);
            String name = Text.translatable("whitevisuals.module." + t.module()).getString();
            String state = Text.translatable(t.on() ? "whitevisuals.notifications.on" : "whitevisuals.notifications.off").getString();
            // Symbol in der Farbe, Name weiß, Zustand grau
            float w = Ui.boldWidth(name) + Ui.width(state) + 34, x = width - w - 6 + (1 - in) * (1 - in) * (1 - in) * 50;
            Ui.card(context, x, y, w, 20, 8, accent, fade);
            int icon = Ui.alpha(t.on() ? accent : 0x8A8A94, fade);
            if (!Ui.moduleIcon(context, t.module(), x + 6, y + 5, 10, icon)) Ui.round(context, x + 8, y + 7, 6, 6, 3, icon);
            Ui.signature(context, name, x + 21, y + 6, Ui.alpha(0xF2F4F8, fade));
            Ui.text(context, state, x + 21 + Ui.boldWidth(name) + 5, y + 6, Ui.alpha(t.on() ? 0xB4BCC8 : 0x7C8492, fade));
            y -= 24;
        }
    }

    // Only the catalog is static. Read each binding live so edits take effect immediately.
    private record HotkeyOption(String id, String key) {}
    private static final java.util.List<HotkeyOption> HOTKEY_OPTIONS = Catalog.MODULES.values().stream()
            .filter(module -> module.options().stream().anyMatch(o -> o.key().equals(module.id() + ".key")))
            .map(module -> new HotkeyOption(module.id(), module.id() + ".key"))
            .toList();

    /** Hotkeys: alle Module mit eigener Taste, mit Tastenname und Zustand */
    private float[] hotkeys(DrawContext context, MinecraftClient client) {
        java.util.List<String[]> rows = new java.util.ArrayList<>();
        for (HotkeyOption module : HOTKEY_OPTIONS) {
            int code = Math.round(settings.number(module.key()));
            if (code <= 0) continue;
            String key = Keys.name(code);
            rows.add(new String[] {Text.translatable("whitevisuals.module." + module.id()).getString(), key, settings.enabled(module.id()) ? "1" : "0"});
        }
        if (rows.isEmpty() && client.currentScreen instanceof HudEditorScreen) rows.add(new String[] {"Zoom", "C", "1"});
        if (rows.isEmpty()) return null;
        int color = settings.color("hotkeys.color");
        float w = 78;
        for (String[] r : rows) w = Math.max(w, Ui.width(r[0]) + Ui.width(r[1]) + 34);
        float h = rows.size() * 12 + 18, x = 5, y = height / 2f - h / 2;
        head(context, x, y, w, Ui.Icon.KEYBOARD, "hot keys", color);
        float ry = y + 20;
        for (String[] r : rows) {
            boolean on = r[2].equals("1");
            int ink = on ? 0xFFE6E6EA : 0xFFA4A4AC;
            Ui.outline(context, x + 5.5f, ry + 1, 8, 5, 2.5f, ink); // kleiner Schalter: Punkt rechts = an
            Ui.round(context, x + (on ? 9.5f : 7), ry + 2.5f, 2.5f, 2, 1, ink);
            loose(context, r[0], x + 17, ry, ink);
            loose(context, r[1], x + w - 6 - Ui.measure(r[1], false), ry, on ? 0xFFC4C4CC : 0xFF94949C);
            ry += 12;
        }
        return new float[] {x, y, w, h};
    }

    /** Kopf einer Liste: dunkle Leiste mit Symbol, feinem Trennstrich und Titel; die Zeilen darunter stehen frei (loose) */
    private static void head(DrawContext context, float x, float y, float w, Ui.Icon icon, String title, int color) {
        Ui.card(context, x, y, w, 15, 4, color, 0.95f);
        Ui.icon(context, icon, x + 5, y + 3.5f, 8, 0xFF000000 | color);
        Ui.round(context, x + 15, y + 5, 0.5f, 5, 0, 0x2EFFFFFF);
        Ui.text(context, title, x + 17.5f, y + 3.5f, WHITE);
    }

    /** Text ohne Fläche darunter: ein weicher Schatten hält ihn auch vor hellem Himmel lesbar */
    private static void loose(DrawContext context, String text, float x, float y, int argb) {
        Ui.text(context, text, x + 0.5f, y + 0.5f, 0x8C000000);
        Ui.text(context, text, x, y, argb);
    }

    private static final long SESSION_START = System.currentTimeMillis();

    /** Spielzeit: seit dem Start des Spiels und Uhrzeit */
    private float[] playtime(DrawContext context, MinecraftClient client) {
        long seconds = (System.currentTimeMillis() - SESSION_START) / 1000;
        String time = String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
        String clock = java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"));
        String text = time + (settings.on("playtime.clock") ? "   " + clock : "");
        int color = settings.color("playtime.color");
        float w = Ui.width(text) + 26, h = 16, x = 5, y = 5;
        if (Ui.clean) h = 17;
        Ui.card(context, x, y, w, h, Ui.clean ? 6 : 8, color, 0.86f);
        Ui.icon(context, Ui.Icon.CLOCK, x + 6, y + (h - 9) / 2, 9, 0xFF000000 | color);
        Ui.text(context, text, x + 19, y + (h - 8) / 2, WHITE);
        return new float[] {x, y, w, h};
    }

    private int chipWidth(String text) {
        return Ui.width(text) + (Ui.clean ? 26 : 31);
    }

    /** Kleine Pille mit Icon und Text; liefert die nächste freie Höhe */
    /** Kärtchen der linken Spalte: dunkles Glas, Symbol in einer kleinen getönten Kachel, Text weiß */
    private int chip(DrawContext context, int x, int y, Ui.Icon icon, String text, int color) {
        chipBase(context, x, y, text, color);
        Ui.icon(context, icon, x + (Ui.clean ? 6 : 5.5f), y + (Ui.clean ? 4 : 4.5f), 9, 0xFF000000 | color);
        Ui.text(context, text, x + (Ui.clean ? 19 : 24), y + (Ui.clean ? 4.5f : 5), WHITE);
        return y + (Ui.clean ? 20 : 21);
    }

    /** Wie chip, aber mit echtem Gegenstand in der Kachel (Totem-Zähler) und eigener Textfarbe */
    private int chipItem(DrawContext context, int x, int y, ItemStack stack, String text, int color, int textColor) {
        chipBase(context, x, y, text, color);
        itemAt(context, stack, x + (Ui.clean ? 4 : 3), y + 2.5f, Ui.clean ? 0.75f : 0.8f);
        Ui.bold(context, text, x + (Ui.clean ? 19 : 24), y + (Ui.clean ? 4.5f : 5), textColor);
        return y + (Ui.clean ? 20 : 21);
    }

    private void chipBase(DrawContext context, int x, int y, String text, int color) {
        float w = chipWidth(text);
        columnWidth = Math.max(columnWidth, w);
        if (Ui.clean) { // gleiche Pille wie Koordinaten und Tempo, ohne Kachel hinter dem Symbol
            Ui.card(context, x, y, w, 17, 6, color, 0.86f);
            return;
        }
        Ui.black(context, x, y, w, 18, 6, color, 0.92f);
        Ui.round(context, x + 2.5f, y + 2.5f, 13, 13, 4, Ui.alpha(color, 0.2f));
        Ui.outline(context, x + 2.5f, y + 2.5f, 13, 13, 4, Ui.alpha(color, 0.35f));
    }

    /** Clean-Stil: Koordinaten und Tempo sind eigene, frei verschiebbare Pillen (eigenes Modul an oder Teil der schlanken Island) */
    private boolean pillShown(String module, String part) {
        return Ui.clean && (settings.enabled(module) || settings.enabled("island") && settings.get("island.rows").equals("isclean") && settings.on(part));
    }

    /** Einzelne Pille: kräftiges Symbol, Wert weiß, Einheit grau */
    private static float[] pill(DrawContext context, Ui.Icon icon, float x, float y, int color, String value, String unit) {
        float w = 25 + Ui.boldWidth(value) + (unit.isEmpty() ? 0 : Ui.width(unit) + 3);
        Ui.card(context, x, y, w, 17, 6, color, 0.86f);
        Ui.icon(context, icon, x + 6, y + 4, 9, 0xFF000000 | color);
        Ui.bold(context, value, x + 19, y + 4.5f, 0xFFF2F4F8);
        if (!unit.isEmpty()) Ui.text(context, unit, x + 22 + Ui.boldWidth(value), y + 4.5f, 0xFFD2D6E0);
        return new float[] {x, y, w, 17};
    }

    /** Kleine Anzeigen, jede für sich verschiebbar */
    private static final List<String> SMALL = List.of("lookat", "date", "countdown", "jumps", "fpsgraph", "speeddial");

    private float[] small(DrawContext context, MinecraftClient client, String id) {
        int color = settings.color(id + ".color");
        float y = height * 0.49f;
        return switch (id) {
            case "lookat" -> lookAt(context, client, color);
            case "date" -> {
                String language = client.options.language;
                Locale locale = Locale.forLanguageTag((language.contains("_") ? language.substring(0, language.indexOf('_')) : language));
                yield pill(context, Ui.Icon.CLOCK, 5, y, color, java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("d MMMM", locale)),
                    java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("EE", locale)));
            }
            case "countdown" -> {
                boolean christmas = settings.get("countdown.event").equals("cdchristmas");
                yield pill(context, christmas ? Ui.Icon.SNOW : Ui.Icon.STAR, 5, y + 21, color, String.valueOf(Stats.daysUntil(java.time.LocalDate.now(), christmas ? 12 : 1, christmas ? 25 : 1)),
                    Text.translatable("whitevisuals.hud.until." + settings.get("countdown.event")).getString());
            }
            case "jumps" -> pill(context, Ui.Icon.STEPS, 5, y + 42, color, String.valueOf(Stats.jumps()), Text.translatable("whitevisuals.hud.jumps").getString());
            case "fpsgraph" -> fpsGraph(context, client, color, 5, y + 63);
            default -> speedDial(context, color, 5, y + 107);
        };
    }

    /** Name von Block oder Wesen unter dem Fadenkreuz; Unsichtbares verrät die Anzeige nicht */
    private float[] lookAt(DrawContext context, MinecraftClient client, int color) {
        ItemStack stack = ItemStack.EMPTY;
        String name = null;
        if (client.crosshairTarget instanceof net.minecraft.util.hit.EntityHitResult hit) {
            if (!hit.getEntity().isInvisible()) name = hit.getEntity().getName().getString();
        } else if (client.crosshairTarget instanceof net.minecraft.util.hit.BlockHitResult hit && hit.getType() == net.minecraft.util.hit.HitResult.Type.BLOCK) {
            var block = client.world.getBlockState(hit.getBlockPos()).getBlock();
            stack = new ItemStack(block);
            name = block.getName().getString();
        }
        if (name == null) {
            if (client.currentScreen == null) return null;
            stack = new ItemStack(net.minecraft.item.Items.GRASS_BLOCK); // Beispiel für Editor und Vorschau
            name = stack.getName().getString();
        }
        float w = 26 + Ui.boldWidth(name), x = (width - w) / 2, y = 46;
        Ui.card(context, x, y, w, 17, 6, color, 0.86f);
        if (stack.isEmpty()) Ui.icon(context, Ui.Icon.EYE, x + 6, y + 4, 9, 0xFF000000 | color);
        else itemAt(context, stack, x + 4, y + 2.5f, 0.75f);
        Ui.bold(context, name, x + 19, y + 4.5f, WHITE);
        return new float[] {x, y, w, 17};
    }

    /** Bilder je Sekunde der letzten Sekunden, alle 0,15 s ein Wert */
    private final int[] frames = new int[44];
    private long nextFrames;

    private float[] fpsGraph(DrawContext context, MinecraftClient client, int color, float x, float y) {
        long now = System.currentTimeMillis();
        int fps = client.getCurrentFps();
        if (now >= nextFrames) {
            nextFrames = now + 150;
            System.arraycopy(frames, 1, frames, 0, frames.length - 1);
            frames[frames.length - 1] = fps;
        }
        int top = 60;
        for (int value : frames) top = Math.max(top, value);
        float w = 104, h = 40;
        Ui.card(context, x, y, w, h, 7, color, 0.86f);
        Ui.text(context, "FPS", x + 8, y + 5, SOFT);
        String text = String.valueOf(fps);
        Ui.bold(context, text, x + w - 8 - Ui.boldWidth(text), y + 5, WHITE);
        for (int i = 0; i < frames.length; i++) {
            float tall = 19f * frames[i] / top;
            if (tall >= 0.5f) Ui.round(context, x + 8 + i * 2, y + 35 - tall, 1.2f, tall, 0, Ui.alpha(color, 0.35f + 0.6f * i / frames.length));
        }
        return new float[] {x, y, w, h};
    }

    /** Tacho: Punkte im Bogen füllen sich bis 20 Blöcke je Sekunde */
    private float[] speedDial(DrawContext context, int color, float x, float y) {
        float size = 54, middle = size / 2, full = Math.min(1, Stats.bps() / 20);
        Ui.card(context, x, y, size, size, 12, color, 0.86f);
        final int dots = 25;
        for (int i = 0; i < dots; i++) {
            double angle = Math.toRadians(135 + 270.0 * i / (dots - 1));
            boolean lit = full > 0.01f && i <= full * (dots - 1);
            float dot = lit ? 2.6f : 1.8f;
            Ui.round(context, x + middle + (float) Math.cos(angle) * 20.5f - dot / 2, y + middle + (float) Math.sin(angle) * 20.5f - dot / 2, dot, dot, dot / 2, lit ? 0xFF000000 | color : 0x38FFFFFF);
        }
        String value = String.format(Locale.ROOT, "%.1f", Stats.bps());
        Ui.bold(context, value, x + middle - Ui.boldWidth(value) / 2f, y + middle - 6, WHITE);
        Ui.text(context, "BPS", x + middle - Ui.width("BPS") / 2f, y + middle + 4, SOFT);
        return new float[] {x, y, size, size};
    }

    private static String position(MinecraftClient client) {
        return "x " + client.player.getBlockX() + "  y " + client.player.getBlockY() + "  z " + client.player.getBlockZ();
    }

    /** Island-Leiste oben in der Mitte: zwei schmale Zeilen */
    private float[] island(DrawContext context, MinecraftClient client) {
        int color = settings.color("island.color");
        float opacity = settings.number("island.opacity") / 100f;
        // Inhalt frei wählbar; eine Zeile = alles in einer Leiste, zwei Zeilen = Spieler oben, Welt unten
        List<Part> top = new ArrayList<>(List.of(new Part(Ui.Icon.LOGO, "")));
        if (settings.on("island.isname")) top.add(new Part(Ui.Icon.PERSON, settings.on("nameprotect.island") ? Visuals.protectName(nickname(client)) : nickname(client)));
        if (settings.on("island.isfps")) top.add(new Part(Ui.Icon.FPS, client.getCurrentFps() + " fps"));
        if (settings.on("island.isping")) top.add(new Part(Ui.Icon.CLOUD, ping(client) + " ms"));
        if (settings.on("island.isclock")) top.add(new Part(Ui.Icon.CLOCK, LocalTime.now().format(CLOCK)));
        List<Part> bottom = new ArrayList<>();
        if (settings.on("island.iscoords")) bottom.add(new Part(Ui.Icon.PIN, position(client)));
        if (settings.on("island.istps")) bottom.add(new Part(Ui.Icon.SIGNAL, String.format(Locale.ROOT, "%.1f tps", Stats.tps())));
        if (settings.on("island.isbps")) bottom.add(new Part(Ui.Icon.GAUGE, String.format(Locale.ROOT, "%.1f bps", Stats.bps())));
        if (Ui.clean && settings.get("island.rows").equals("isclean")) bottom.removeIf(part -> part.icon() != Ui.Icon.SIGNAL); // Ort und Tempo haben eigene Pillen
        if (!settings.get("island.rows").equals("tworows")) {
            top.addAll(bottom);
            bottom.clear();
        }
        float wide = bar(context, width, 4, top, color, opacity), next = 22;
        if (!bottom.isEmpty()) {
            wide = Math.max(wide, bar(context, width, 22, bottom, color, opacity));
            next = 40;
        }
        // Untermodul Musik: weitere Zeile mit Cover und Titel, nur wenn am PC gerade etwas läuft
        Music.want(settings.on("island.music"));
        if (Music.showing()) {
            wide = Math.max(wide, Music.draw(context, width, (int) next, color, opacity));
            next += 18;
        }
        islandEnd = next - 3;
        return new float[] {(width - wide) / 2, 4, wide, next - 7};
    }

    /** Unterkante der Island-Leiste (je nach Zeilen und Musik), damit Kompass und Co. darunter rutschen */
    private static float islandEnd = 37;

    private static float islandBottom() {
        return islandEnd;
    }

    /** Eigener Name, wie der Server ihn kennt (Profil des Spielers), sonst der Name der Anmeldung */
    private static String nickname(MinecraftClient client) {
        return client.player != null ? client.player.getGameProfile().name() : client.getSession().getUsername();
    }

    private static float partWidth(Part part) {
        return part.text().isEmpty() ? 11 : cleanWidth(part) - 0.5f; // Wert fett, Einheit normal: wie im Clean-Stil gemessen
    }

    /** Island im Clean-Stil: Kopf vor dem Namen, kräftige Symbole, Einheiten grau, Punkte als Trenner */
    private static float cleanBar(DrawContext context, int screen, int y, List<Part> parts, int color, float opacity) {
        var player = MinecraftClient.getInstance().player;
        float width = 14;
        for (int i = 0; i < parts.size(); i++) width += cleanWidth(parts.get(i)) + (i > 0 ? 11 : 0);
        float x = Math.round((screen - width) / 2), cursor = x + 7;
        Ui.card(context, x, y, width, 17, 6, color, opacity);
        for (int i = 0; i < parts.size(); i++) {
            Part part = parts.get(i);
            if (part.text().isEmpty()) Ui.icon(context, part.icon(), cursor, y + 3, 11, 0xFF000000 | color);
            else {
                if (part.icon() == Ui.Icon.PERSON && player != null) PlayerSkinDrawer.draw(context, player.getSkin(), Math.round(cursor), y + 4, 9);
                else Ui.islandIcon(context, part.icon(), cursor, y + 4, 9, 0xFF000000 | color);
                int cut = part.icon() == Ui.Icon.PERSON ? -1 : part.text().lastIndexOf(' ');
                String value = cut < 0 ? part.text() : part.text().substring(0, cut), unit = cut < 0 ? "" : part.text().substring(cut + 1);
                if (part.icon() == Ui.Icon.PIN) {
                    value = part.text();
                    unit = "";
                }
                if (part.icon() == Ui.Icon.FPS) rollingFps(context, value, "", cursor + 12.5f, y + 4.5f, 0xF2F4F8, true);
                else if (part.icon() == Ui.Icon.PERSON) Ui.signature(context, value, cursor + 12.5f, y + 4.5f, 0xFFF2F4F8);
                else Ui.bold(context, value, cursor + 12.5f, y + 4.5f, 0xFFF2F4F8);
                if (!unit.isEmpty()) Ui.text(context, unit, cursor + 14.5f + Ui.boldWidth(value), y + 4.5f, 0xFF9DA5B6);
            }
            cursor += cleanWidth(part) + 11;
        }
        return width;
    }

    private static String fpsShown = "", fpsBefore = "";
    private static long fpsChanged;

    /** Bildrate wie auf einer Klappzahlen-Uhr: geänderte Ziffern rollen hoch, wenn sie steigt, und herunter, wenn sie fällt */
    private static void rollingFps(DrawContext context, String value, String unit, float x, float y, int rgb, boolean bold) {
        long now = System.currentTimeMillis();
        if (!value.equals(fpsShown)) {
            fpsBefore = fpsShown;
            fpsShown = value;
            fpsChanged = now;
        }
        int same = 0; // feste Ziffern vorn; bei anderer Stellenzahl rollt alles
        if (fpsBefore.length() == value.length()) while (same < value.length() && fpsBefore.charAt(same) == value.charAt(same)) same++;
        float k = (now - fpsChanged) / 280f;
        if (k >= 1 || fpsBefore.isEmpty()) {
            digits(context, value + unit, x, y, 0xFF000000 | rgb, bold);
            return;
        }
        boolean rising = Integer.parseInt(value) > Integer.parseInt(fpsBefore);
        float eased = Anim.easeOutCubic(k), travel = rising ? 7 : -7, at = x + Ui.measure(value.substring(0, same), bold);
        if (same > 0) digits(context, value.substring(0, same), x, y, 0xFF000000 | rgb, bold);
        digits(context, fpsBefore.substring(same), at, y - travel * eased, Ui.alpha(rgb, 1 - eased * 1.3f), bold);
        digits(context, value.substring(same), at, y + travel * (1 - eased), Ui.alpha(rgb, eased), bold);
        if (!unit.isEmpty()) digits(context, unit, x + Ui.measure(value, bold), y, 0xFF000000 | rgb, bold);
    }

    private static void digits(DrawContext context, String text, float x, float y, int argb, boolean bold) {
        if (bold) Ui.bold(context, text, x, y, argb);
        else Ui.text(context, text, x, y, argb);
    }

    private static float cleanWidth(Part part) {
        if (part.text().isEmpty()) return 11;
        int cut = part.icon() == Ui.Icon.PERSON || part.icon() == Ui.Icon.PIN ? -1 : part.text().lastIndexOf(' ');
        return 12.5f + (cut < 0 ? Ui.boldWidth(part.text()) : Ui.boldWidth(part.text().substring(0, cut)) + 2 + Ui.width(part.text().substring(cut + 1)));
    }

    private static float bar(DrawContext context, int screen, int y, List<Part> parts, int color, float opacity) {
        if (Ui.clean) return cleanBar(context, screen, y, parts, color, opacity);
        float width = 16 + (parts.size() - 1) * 11;
        for (Part part : parts) width += partWidth(part);
        float x = Math.round((screen - width) / 2);
        Ui.card(context, x, y, width, 15, 7.5f, color, opacity);
        float cursor = x + 8;
        for (int i = 0; i < parts.size(); i++) {
            Part part = parts.get(i);
            if (i > 0) Ui.round(context, cursor - 6, y + 4.5f, 0.6f, 6, 0, 0x2EFFFFFF);
            if (part.text().isEmpty()) Ui.icon(context, part.icon(), cursor - 0.5f, y + 1.5f, 12, 0xFF000000 | color);
            else {
                // kleine Schleifen-Animation je Icon (tools/icons.py); der Text bleibt ruhig und voll lesbar
                Ui.islandIcon(context, part.icon(), cursor - 0.5f, y + 3, 9, Ui.alpha(color, 0.75f));
                // Wert fett und weiß, Einheit in der Leistenfarbe
                int cut = part.icon() == Ui.Icon.PERSON || part.icon() == Ui.Icon.PIN ? -1 : part.text().lastIndexOf(' ');
                String value = cut < 0 ? part.text() : part.text().substring(0, cut), unit = cut < 0 ? "" : part.text().substring(cut + 1);
                if (part.icon() == Ui.Icon.FPS) rollingFps(context, value, "", cursor + 12, y + 3.5f, 0xF2F4F8, true);
                else if (part.icon() == Ui.Icon.PERSON) Ui.signature(context, value, cursor + 12, y + 3.5f, 0xFFF2F4F8);
                else Ui.bold(context, value, cursor + 12, y + 3.5f, 0xFFF2F4F8);
                if (!unit.isEmpty()) Ui.text(context, unit, cursor + 12 + Ui.boldWidth(value) + 2, y + 3.5f, Ui.alpha(Ui.mix(color, 0xFFFFFF, 0.25f), 0.9f));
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
        List<StatusEffectInstance> effects = new ArrayList<>(client.player.getStatusEffects());
        if (effects.isEmpty()) return null;
        boolean split = settings.on("potions.split");
        // Buffs zuerst, dann Debuffs in Rot, dazwischen etwas Abstand
        if (split) effects.sort(java.util.Comparator.comparingInt(e -> harmful(e) ? 1 : 0));
        float w = 0, h = -4, y = 5;
        Set<String> now = new HashSet<>();
        for (int i = 0; i < effects.size(); i++) {
            StatusEffectInstance effect = effects.get(i);
            now.add(effectKey(effect));
            effectLongest.merge(effectKey(effect), effect.getDuration(), Math::max);
            w = Math.max(w, effectWidth(effect));
            h += 20;
            if (split && i > 0 && harmful(effect) != harmful(effects.get(i - 1))) h += 4;
        }
        effectLongest.keySet().retainAll(now);
        float x = width - w - 5, row = y, saved = settings.number("layout.potions.x");
        boolean right = saved < 0 || saved / 1000f * width + w / 2 > width / 2f; // Kärtchen sind verschieden breit: bündig zur näheren Bildschirmkante
        for (int i = 0; i < effects.size(); i++) {
            StatusEffectInstance effect = effects.get(i);
            boolean bad = split && harmful(effect), ending = !effect.isInfinite() && effect.getDuration() < 200;
            if (split && i > 0 && harmful(effect) != harmful(effects.get(i - 1))) row += 4;
            float pw = effectWidth(effect), px = right ? x + w - pw : x;
            Ui.card(context, px, row, pw, 16, 4, color, 0.85f);
            context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, net.minecraft.client.gui.hud.InGameHud.getEffectTexture(effect.getEffectType()), Math.round(px + 4), Math.round(row + 3), 9, 9);
            Ui.text(context, effectTitle(effect), px + 17, row + 3.5f, bad ? 0xFFFF8088 : WHITE);
            Ui.text(context, effectShort(effect), px + 21 + Ui.width(effectTitle(effect)), row + 3.5f, ending ? 0xFFFF5A66 : 0xFF9A9AA4); // die letzten 10 Sekunden rot
            // Restzeit als Linie an der Unterkante, gemessen an der längsten Dauer seit Beginn des Effekts
            float share = effect.isInfinite() ? 1 : Math.min(1, effect.getDuration() / (float) Math.max(1, effectLongest.get(effectKey(effect))));
            Ui.round(context, px + 2, row + 15, (pw - 4) * share, 1, 0.5f, bad || ending ? 0xFFFF5A66 : 0xFF000000 | color);
            row += 20;
        }
        return new float[] {x, y, w, h};
    }

    /** true: die Effekt-Symbole des Spiels bleiben weg, sie stünden doppelt in derselben Ecke */
    public static boolean ownEffects() {
        return Visuals.settings != null && Visuals.settings.enabled("potions");
    }

    /** Längste gesehene Dauer je laufendem Effekt samt Stufe (Ticks) */
    private final java.util.Map<String, Integer> effectLongest = new java.util.HashMap<>();

    private static String effectKey(StatusEffectInstance effect) {
        return effect.getTranslationKey() + effect.getAmplifier();
    }

    private static String effectTitle(StatusEffectInstance effect) {
        return effect.getEffectType().value().getName().getString() + " " + (effect.getAmplifier() + 1);
    }

    /** Restzeit knapp: ganze Minuten, in der letzten Minute Sekunden */
    private static String effectShort(StatusEffectInstance effect) {
        if (effect.isInfinite()) return "∞";
        int seconds = effect.getDuration() / 20;
        return Text.translatable(seconds >= 60 ? "whitevisuals.hud.minutes" : "whitevisuals.hud.seconds", seconds >= 60 ? seconds / 60 : seconds).getString();
    }

    private static float effectWidth(StatusEffectInstance effect) {
        return 27 + Ui.width(effectTitle(effect)) + Ui.width(effectShort(effect));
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

    /**
     * Rüstung mit Haltbarkeit neben der Schnellleiste (nicht verkleinert). Anordnung: Reihe rechts, Spalte rechts oder
     * geteilt (Werkzeug und Elytra links, Rüstung rechts); Wert als Prozent, Zahl oder feiner Balken; dazu die Totems.
     */
    /** Armor-HUD; gibt die gezeichnete Fläche in GUI-Einheiten zurück (für den HUD-Editor), null = nichts zu zeigen */
    private float[] armor(DrawContext context, MinecraftClient client) {
        int color = settings.color("armorhud.color");
        String layout = settings.get("armorhud.layout"), value = settings.get("armorhud.value");
        if (settings.on("armorhud.armorsplit")) layout = switch (layout) { // Schalter „Geteilt“: jede Anordnung in ihrer geteilten Form
            case "islandbar", "ahclean" -> "islandsplit";
            case "row", "column" -> "split";
            default -> layout;
        };
        List<ItemStack> worn = new ArrayList<>(), tools = new ArrayList<>();
        for (EquipmentSlot slot : WORN) {
            ItemStack stack = client.player.getEquippedStack(slot);
            if (stack.isEmpty()) continue;
            (layout.equals("split") && stack.isOf(net.minecraft.item.Items.ELYTRA) ? tools : worn).add(stack);
        }
        ItemStack held = client.player.getMainHandStack();
        if (settings.on("armorhud.held") && held.isDamageable()) tools.add(0, held);
        int totems = 0;
        if (settings.on("armorhud.totems")) {
            var inventory = client.player.getInventory();
            for (int i = 0; i < inventory.size(); i++) if (inventory.getStack(i).isOf(net.minecraft.item.Items.TOTEM_OF_UNDYING)) totems += inventory.getStack(i).getCount();
        }
        int sw = context.getScaledWindowWidth(), sh = context.getScaledWindowHeight();
        boolean island = layout.equals("islandbar") || layout.equals("islandsplit");
        // Teilen gleitet weich auf und zu (beim Umschalten zwischen Island und geteilter Island)
        islandSplit += ((layout.equals("islandsplit") ? 1 : 0) - islandSplit) * 0.14f;
        if (island) {
            worn.addAll(tools);
            if (worn.isEmpty() && totems == 0) return null;
            return armorIsland(context, worn, totems, sw, sh, color, islandSplit);
        }
        if (layout.equals("ahclean")) { // nur die Stücke, darunter je ein feiner Balken; rechts über der Schnellleiste
            if (worn.isEmpty()) return null;
            float x = sw / 2f + 91 - worn.size() * 19, y = sh - 60;
            for (int i = 0; i < worn.size(); i++) {
                ItemStack stack = worn.get(i);
                float f = stack.isDamageable() ? 1 - stack.getDamage() / (float) Math.max(1, stack.getMaxDamage()) : 1;
                itemAt(context, stack, x + i * 19, y, 0.9f);
                Ui.round(context, x + i * 19, y + 15.5f, 15, 1.4f, 0.7f, 0x90101318);
                Ui.round(context, x + i * 19, y + 15.5f, Math.max(1, 15 * f), 1.4f, 0.7f, 0xFF000000 | (f > 0.5f ? 0xF2F4F8 : Ui.mix(0xFF4D5E, 0xFFD23F, f * 2)));
            }
            return new float[] {x, y, worn.size() * 19, 18};
        }
        if (layout.equals("row")) {
            worn.addAll(tools);
            if (worn.isEmpty() && totems == 0) return null;
            int x = sw / 2 + 99, y = sh - 20, n = worn.size() + (totems > 0 ? 1 : 0);
            Ui.card(context, x - 3, y - 2, n * 17 + 4, 20, 7, color, 0.8f);
            for (int i = 0; i < worn.size(); i++) armorItem(context, client, worn.get(i), x + i * 17, y, value, false);
            if (totems > 0) totemCount(context, x + worn.size() * 17, y, totems);
            return new float[] {x - 3, y - 2, n * 17 + 4, 20};
        }
        // Spalten: von unten nach oben, Wert rechts neben dem Symbol
        if (layout.equals("column")) worn.addAll(0, tools);
        int right = sw / 2 + 99, bottom = sh - 18;
        for (int i = 0; i < worn.size(); i++) armorItem(context, client, worn.get(worn.size() - 1 - i), right, bottom - i * 17, value, true);
        if (totems > 0) totemCount(context, right, bottom - worn.size() * 17, totems);
        int rows = worn.size() + (totems > 0 ? 1 : 0);
        float left = right, top = bottom - Math.max(0, rows - 1) * 17;
        if (layout.equals("split")) {
            int l = sw / 2 - 91 - 26 - (client.player.getOffHandStack().isEmpty() ? 0 : 26) - (settings.enabled("hotbar") && settings.on("hotbar.head") ? 26 : 0) - 44;
            for (int i = 0; i < tools.size(); i++) armorItem(context, client, tools.get(tools.size() - 1 - i), l, bottom - i * 17, value, true);
            if (!tools.isEmpty()) {
                left = l;
                top = Math.min(top, bottom - (tools.size() - 1) * 17);
            }
        }
        if (rows == 0 && left == right) return null;
        return new float[] {left, top, right + 46 - left, bottom + 17 - top};
    }

    /** 0 = eine Island, 1 = jedes Stück in einer eigenen Pille; gleitet dazwischen */
    private float islandSplit;

    /** Ein Gegenstand mit Haltbarkeit: Farbe von Grün über Gelb nach Rot; side = Wert rechts daneben statt im Symbol */
    private void armorItem(DrawContext context, MinecraftClient client, ItemStack stack, int x, int y, String value, boolean side) {
        context.drawItem(stack, x, y);
        if (!stack.isDamageable() || value.equals("none")) {
            if (!side) context.drawStackOverlay(client.textRenderer, stack, x, y);
            return;
        }
        int max = stack.getMaxDamage(), left = max - stack.getDamage();
        float f = left / (float) Math.max(1, max);
        int c = 0xFF000000 | (f > 0.5f ? 0xF2F4F8 : Ui.mix(0xFF4D5E, 0xFFD23F, f * 2));
        if (value.equals("bar")) {
            Ui.round(context, x + 1, y + 15, 14, 2, 1, 0x99000000);
            Ui.round(context, x + 1, y + 15, Math.max(1, 14 * f), 2, 1, c);
            return;
        }
        String text = value.equals("number") ? String.valueOf(left) : Math.round(f * 100) + "%";
        if (side) {
            Ui.bold(context, text, x + 18.5f, y + 4.5f, 0xA0000000);
            Ui.bold(context, text, x + 18, y + 4, c);
        } else count(context, text, x + 17, y + 17);
    }

    /**
     * Glas-Pille wie die Island über der Lebensleiste: je Stück das Symbol und daneben die Haltbarkeit in Prozent.
     * split 0 … 1: die Pille teilt sich in eine eigene Pille je Stück, die auseinandergleiten und danach leicht schweben.
     */
    private float[] armorIsland(DrawContext context, List<ItemStack> worn, int totems, int sw, int sh, int color, float split) {
        List<String> labels = new ArrayList<>();
        List<Float> inner = new ArrayList<>();
        for (ItemStack stack : worn) {
            String label = stack.isDamageable() ? Math.round(100f * (stack.getMaxDamage() - stack.getDamage()) / Math.max(1, stack.getMaxDamage())) + "%" : "";
            labels.add(label);
            inner.add(13f + (label.isEmpty() ? 0 : Ui.boldWidth(label) + 2));
        }
        if (totems > 0) inner.add(13f + Ui.boldWidth("×" + totems) + 2);
        int n = inner.size(), per = previewWrap ? 2 : Math.max(1, n); // Vorschau: in Reihen zu 2, damit es im schmalen Fenster groß bleibt
        float gap = 8 + 9 * split;
        double t = System.currentTimeMillis() / 1000.0;
        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, top = sh - 78 - (float) Math.ceil(n / (double) per - 1) * 24;
        for (int from = 0, row = 0; from < n; from += per, row++) {
            int to = Math.min(n, from + per);
            float total = 10 - gap;
            for (int i = from; i < to; i++) total += inner.get(i) + gap;
            float x = Math.round(sw / 2f - total / 2), y = top + row * 24;
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x + total);
            if (split < 0.98f) Ui.card(context, x, y, total, 17, 8.5f, color, 0.82f * (1 - split));
            float cursor = x + 5;
            for (int i = from; i < to; i++) {
                float w = inner.get(i);
                float bob = split * (float) Math.sin(t * 2.2 + i * 0.9) * 1.2f; // geteilt: Pillen schweben versetzt
                if (split > 0.02f) Ui.card(context, cursor - 5, y + bob, w + 10, 17, 8.5f, color, 0.82f * split);
                else if (i > from) Ui.round(context, cursor - 4.5f, y + 5, 0.6f, 7, 0, 0x2EFFFFFF);
                if (i < worn.size()) {
                    ItemStack stack = worn.get(i);
                    itemAt(context, stack, cursor, y + 2.5f + bob, 0.75f);
                    String label = labels.get(i);
                    if (!label.isEmpty()) {
                        float f = (stack.getMaxDamage() - stack.getDamage()) / (float) Math.max(1, stack.getMaxDamage());
                        int c = 0xFF000000 | (f > 0.5f ? 0xF2F4F8 : Ui.mix(0xFF4D5E, 0xFFD23F, f * 2));
                        Ui.bold(context, label, cursor + 14, y + 4.5f + bob, c);
                    }
                } else {
                    itemAt(context, new ItemStack(net.minecraft.item.Items.TOTEM_OF_UNDYING), cursor, y + 2.5f + bob, 0.75f);
                    Ui.bold(context, "×" + totems, cursor + 14, y + 4.5f + bob, 0xFFFFD23F);
                }
                cursor += w + gap;
            }
        }
        return new float[] {minX, top - 2, maxX - minX, sh - 78 + 21 - top + 2};
    }

    /** true nur während des Vorschaubilds in den Einstellungen: Armor-Island in Reihen statt einer langen Leiste */
    private boolean previewWrap;

    private void totemCount(DrawContext context, int x, int y, int totems) {
        context.drawItem(new ItemStack(net.minecraft.item.Items.TOTEM_OF_UNDYING), x, y);
        count(context, String.valueOf(totems), x + 17, y + 17);
    }

    /** Ziel: Name links, Wert und Ziel rechts, darunter der Fortschritt */
    private float[] gauge(DrawContext context, MinecraftClient client) {
        String source = settings.get("widgets.source");
        float goal = settings.number("widgets.goal"), value;
        switch (source) {
            case "durability" -> {
                ItemStack held = client.player.getMainHandStack();
                goal = held.isDamageable() ? held.getMaxDamage() : 1;
                value = held.isDamageable() ? goal - held.getDamage() : 0;
            }
            case "day" -> value = client.world.getTimeOfDay() / 24000L;
            case "blocks" -> value = Stats.blocks();
            case "hits" -> value = Stats.hits();
            case "health" -> {
                value = client.player.getHealth();
                goal = client.player.getMaxHealth();
            }
            default -> value = client.player.totalExperience;
        }
        float part = Math.max(0, Math.min(1, value / Math.max(1, goal)));
        int color = settings.color("widgets.color");
        String label = Text.translatable("whitevisuals.widgets." + source).getString(), count = (int) value + " / " + (int) goal;
        float w = Math.max(96, Ui.width(label) + Ui.boldWidth(count) + 24), h = 21, x = width - w - 6, y = 4;
        Ui.card(context, x, y, w, h, 8, color, 0.85f);
        Ui.text(context, label, x + 7, y + 4, SOFT);
        Ui.bold(context, count, x + w - 7 - Ui.boldWidth(count), y + 4, WHITE);
        Ui.round(context, x + 7, y + 15.5f, w - 14, 1.5f, 0, 0x24FFFFFF);
        Ui.round(context, x + 7, y + 15.5f, (w - 14) * part, 1.5f, 0, 0xFF000000 | color);
        return new float[] {x, y, w, h};
    }

    /** Tag der Welt, Sitzungszeit, FPS nebeneinander in einem Feld */
    private float[] badges(DrawContext context, MinecraftClient client) {
        List<String> parts = new ArrayList<>();
        if (settings.on("widgets.days")) parts.add(Text.translatable("whitevisuals.widgets.daycount", client.world.getTimeOfDay() / 24000L).getString());
        if (settings.on("widgets.session")) {
            long seconds = (System.currentTimeMillis() - SESSION_START) / 1000;
            parts.add(String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60));
        }
        if (settings.on("widgets.fps")) parts.add(client.getCurrentFps() + " FPS");
        if (parts.isEmpty()) return null;
        int color = settings.color("widgets.color");
        float total = 14 + (parts.size() - 1) * 10;
        for (String part : parts) total += Ui.width(part);
        float x = width - total - 6, y = 27, at = x + 7; // zwischen Ziel und Trank-Effekten
        Ui.black(context, x, y, total, 15, 4, color, 0.85f);
        for (String part : parts) {
            Ui.text(context, part, at, y + 3.5f, WHITE);
            at += Ui.width(part) + 10;
        }
        return new float[] {x, y, total, 15};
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
        Ui.hudText(false); // schmale Taste: normale Schriftgröße
        Ui.text(context, value, x + (28 - Ui.width(value)) / 2f, y + 14.5f, pressed ? 0xB3000000 : SOFT);
        Ui.hudText(true);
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

    private final java.util.Map<EquipmentSlot, Float> armorAlert = new java.util.EnumMap<>(EquipmentSlot.class);

    /** Schwache Rüstungsteile nebeneinander in einem Glas: Gegenstand, Wert und feiner Balken; unter 8 % atmet das Zeichen */
    private void armorWarning(DrawContext context, MinecraftClient client) {
        int color = settings.color("armorwarn.color");
        boolean number = settings.get("armorwarn.value").equals("number");
        List<Object[]> low = new ArrayList<>();
        float w = 5;
        for (EquipmentSlot slot : WORN) {
            ItemStack stack = client.player.getEquippedStack(slot);
            float share = stack.isEmpty() || !stack.isDamageable() ? 1 : (float) (stack.getMaxDamage() - stack.getDamage()) / stack.getMaxDamage();
            float seen = armorAlert.merge(slot, share * 100 <= settings.number("armorwarn.below") ? 0.12f : -0.12f, (old, step) -> Math.max(0, Math.min(1, old + step)));
            if (seen <= 0 || share >= 1) continue;
            String value = number ? String.valueOf(stack.getMaxDamage() - stack.getDamage()) : Math.round(share * 100) + "%";
            float cell = (24 + Ui.boldWidth(value)) * seen;
            low.add(new Object[] {stack, share, seen, value, cell});
            w += cell;
        }
        if (low.isEmpty()) return;
        float x = (width - w) / 2f, y = height - 96, cx = x + 5;
        Ui.card(context, x, y, w, 21, 8, color, 0.9f);
        for (Object[] part : low) {
            float share = (float) part[1], seen = (float) part[2], cell = (float) part[4];
            int tone = Ui.mix(0xFF4B4B, color, Math.min(1, share * 100 / Math.max(1f, settings.number("armorwarn.below"))));
            float breathe = share < 0.08f ? 0.7f + 0.3f * (float) Math.sin(System.currentTimeMillis() / 160.0) : 1;
            if (seen > 0.6f) {
                itemAt(context, (ItemStack) part[0], cx, y + 2.5f, 0.8f);
                Ui.bold(context, (String) part[3], cx + 15.5f, y + 5, Ui.alpha(Ui.mix(tone, 0xFFFFFF, 0.25f), breathe));
            }
            Ui.round(context, cx + 1, y + 17, cell - 7, 1.4f, 0.7f, 0x24FFFFFF);
            Ui.round(context, cx + 1, y + 17, Math.max(1.4f, (cell - 7) * share), 1.4f, 0.7f, Ui.alpha(tone, breathe));
            cx += cell;
        }
    }

    /** Milchglas mit Neonrand: farbiger Schein, der atmet, helle durchscheinende Fläche, leuchtende Kante mit weißem Kern */
    private void neonGlass(DrawContext context, int w, int h, float r, int color, float a) {
        float pulse = 0.88f + 0.12f * (float) Math.sin(System.currentTimeMillis() / 450.0);
        for (int i = 9; i >= 1; i--) { // nur Ringe: unter dem Glas bliebe sonst eine satte Farbfläche
            float g = i * 0.9f;
            Ui.outline(context, -g, -g, w + 2 * g, h + 2 * g, r + g, Ui.alpha(color, 0.5f * a * pulse * (10 - i) * (10 - i) / 81f));
        }
        Ui.round(context, 0, 0, w, h, r, Ui.alpha(Ui.mix(0x20242E, color, 0.16f), 0.62f * a));
        Ui.round(context, 0, 0, w, h, r, Ui.alpha(Ui.mix(0xFFFFFF, color, 0.25f), 0.13f * a));
        Ui.round(context, 1, 1, w - 2, h * 0.45f, Math.max(0, r - 1), Ui.alpha(0xFFFFFF, 0.1f * a));
        Ui.outline(context, 0, 0, w, h, r, Ui.alpha(color, a));
        Ui.outline(context, 0.5f, 0.5f, w - 1, h - 1, Math.max(0, r - 0.5f), Ui.alpha(Ui.mix(color, 0xFFFFFF, 0.75f), 0.75f * a * pulse));
    }

    /** Kopf des Ziels (Wesen ohne Skin: Anfangsbuchstabe) im leuchtenden Rahmen; ein Treffer färbt ihn kurz rot */
    private void targetHead(DrawContext context, LivingEntity shown, float x, float y, int size, int color) {
        float hurt = Math.min(1, shown.hurtTime / 8f);
        int tone = Ui.mix(color, 0xFF3B50, hurt);
        glow(context, x, y, size, size, 3, tone, 0.55f + 0.9f * hurt);
        if (shown instanceof AbstractClientPlayerEntity player) {
            PlayerSkinDrawer.draw(context, player.getSkin(), Math.round(x), Math.round(y), size);
        } else {
            Ui.round(context, x, y, size, size, 3, 0xFF000000 | Ui.mix(0x101014, color, 0.22f));
            String initial = shown.getName().getString().substring(0, 1);
            Ui.bold(context, initial, x + (size - Ui.boldWidth(initial)) / 2f, y + size / 2f - 4, 0xFF000000 | Ui.mix(color, 0xFFFFFF, 0.5f));
        }
        if (hurt > 0) Ui.round(context, x, y, size, size, 0, Ui.alpha(0xFF2A3C, 0.45f * hurt));
        Ui.outline(context, x - 1, y - 1, size + 2, size + 2, 3, Ui.alpha(Ui.mix(tone, 0xFFFFFF, 0.45f), 0.95f));
    }

    /** Lebensbalken als Neonröhre: Schein, heller Kern, wandernder Glanz, Lichtpunkt an der Spitze; verlorenes Leben läuft hell nach */
    private void neonBar(DrawContext context, float x, float y, float w, float h, float share, int bar) {
        long now = System.currentTimeMillis();
        boolean low = share < 0.3f;
        float pulse = 0.82f + 0.18f * (float) Math.sin(now / (low ? 130.0 : 400.0)), r = h / 2;
        Ui.round(context, x, y, w, h, r, 0x66000000);
        Ui.round(context, x, y, w, h, r, 0x26FFFFFF);
        if (shownHealth > share) Ui.round(context, x, y, w * shownHealth, h, r, Ui.alpha(0xFFFFFF, 0.7f));
        if (share <= 0.02f) return;
        float full = Math.max(h, w * share);
        glow(context, x, y, full, h, r, bar, (low ? 2f : 1.5f) * pulse);
        Ui.round(context, x, y, full, h, r, 0xFF000000 | bar);
        Ui.round(context, x + 0.5f, y + h * 0.18f, full - 1, h * 0.4f, h * 0.2f, Ui.alpha(Ui.mix(bar, 0xFFFFFF, 0.7f), 0.9f));
        float at = (now % 1900) / 1900f * (full + 26) - 18, from = Math.max(0, at), to = Math.min(full, at + 18);
        if (to - from > 1) Ui.round(context, x + from, y, to - from, h, r, Ui.alpha(0xFFFFFF, 0.32f));
        glow(context, x + full - h, y, h, h, r, 0xFFFFFF, 0.8f * pulse);
        Ui.round(context, x + full - h, y, h, h, r, Ui.alpha(0xFFFFFF, 0.95f));
    }

    /** Zielkarte: Kopf, Name, Leben, Balken, Ausrüstung, Distanz */
    private float[] targetHud(DrawContext context, MinecraftClient client) {
        LivingEntity target = Stats.target();
        // Im Chat und im HUD-Editor bleibt die Karte zum Anschauen sichtbar
        if (target == null && (client.currentScreen instanceof net.minecraft.client.gui.screen.ChatScreen
            || client.currentScreen instanceof HudEditorScreen)) target = client.player;
        if (target != null && target != lastTarget) shownHealth = Visuals.health(target) / Math.max(1, Visuals.maxHealth(target));
        if (target != null) lastTarget = target;
        targetAppear += ((target != null ? 1 : 0) - targetAppear) * 0.18f;
        if (targetAppear < 0.05f || lastTarget == null) return null;
        LivingEntity shown = lastTarget;

        int color = settings.color("targethud.color");
        float share = Math.max(0, Math.min(1, Visuals.health(shown) / Math.max(1, Visuals.maxHealth(shown))));
        shownHealth += (share - shownHealth) * 0.12f;
        float size = settings.number("targethud.size") / 100f;
        if (Ui.clean) return cleanTarget(context, client, shown, color, share, size);
        boolean extra = settings.on("targethud.extra");
        int w = 128, h = extra ? 52 : 40;
        float x = 0.8f * Math.max(0, width - w * size), y = 0.6f * Math.max(0, height - h * size);

        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x, y + (1 - targetAppear) * 6);
        matrices.scale(size, size);
        neonGlass(context, w, h, 10, Ui.mix(color, 0xFF3B50, 0.7f * Stats.hitFade()), targetAppear);
        if (targetAppear > 0.6f) {
            int bar = settings.color("targethud.bar");
            targetHead(context, shown, 7, 7, 26, color);
            // Leben rechts oben, der Name bekommt den Rest der Zeile
            String health = String.format(Locale.ROOT, "%.1f", Visuals.health(shown) + shown.getAbsorptionAmount());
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
            Ui.signature(context, name, 40, 6, WHITE);
            float barWidth = w - 47;
            neonBar(context, 40, 17.5f, barWidth, 4, share, bar);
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

    /** Target HUD im Clean-Stil: Kopf (nur Spieler), Name, Ausrüstung, Leben als Zahl und als Balken über die ganze Breite */
    private float[] cleanTarget(DrawContext context, MinecraftClient client, LivingEntity shown, int color, float share, float size) {
        boolean extra = settings.on("targethud.extra");
        int w = 124, h = extra ? 48 : 36, bar = settings.color("targethud.bar");
        float x = 0.2f * Math.max(0, width - w * size) + width * 0.12f, y = 0.66f * Math.max(0, height - h * size);
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x, y + (1 - targetAppear) * 5);
        matrices.scale(size, size);
        float before = Ui.fade;
        Ui.fade = before * Math.min(1, targetAppear * 1.1f);
        try {
            neonGlass(context, w, h, 6, Ui.mix(color, 0xFF3B50, 0.7f * Stats.hitFade()), 1);
            if (targetAppear > 0.5f) targetHead(context, shown, 7, 6, 20, color);
            int left = 33, at = left;
            String health = String.valueOf(Math.round(Visuals.health(shown) + shown.getAbsorptionAmount()));
            Ui.bold(context, health, w - 7 - Ui.boldWidth(health), 6, 0xFF000000 | Ui.mix(0xFF4D5E, 0xF2F4F8, Math.min(1, share * 3)));
            Ui.signature(context, Ui.fit(shown.getName().getString(), w - left - 13 - Ui.boldWidth(health)), left, 6, 0xFFF2F4F8);
            if (targetAppear > 0.6f) for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                ItemStack stack = shown.getEquippedStack(slot);
                if (stack.isEmpty()) continue;
                itemAt(context, stack, at, 17, 0.6f);
                at += 10;
            }
            String distance = String.format(Locale.ROOT, "%.1f m", client.player.distanceTo(shown));
            Ui.text(context, distance, at == left ? left : w - 7 - Ui.width(distance), 17, 0xFF9DA5B6);
            neonBar(context, 6, h - 5.5f, w - 12, 3.5f, share, bar);
            if (extra) {
                matrices.translate(left - 40, -9.5f);
                targetExtra(context, shown, w);
            }
        } finally {
            Ui.fade = before;
            matrices.popMatrix();
        }
        return new float[] {x, y, w * size, h * size};
    }

    /** Target HUD, dritte Zeile: Totem in der Hand, gezählte Totem-Pops, Trankwirkungen (soweit der Client sie kennt) */
    private void targetExtra(DrawContext context, LivingEntity shown, int w) {
        float cx = 40, y = 39;
        boolean totem = Visuals.holdsTotem(shown);
        String state = Text.translatable(totem ? "whitevisuals.target.totem" : "whitevisuals.target.nototem").getString();
        Ui.text(context, state, cx, y, totem ? 0xFFFFD23F : SOFT);
        cx += Ui.width(state) + 6;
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

    private float crosshairSpread;

    /**
     * Eigenes Fadenkreuz: Länge, Lücke und Stärke frei; dynamisch weitet es sich beim Laufen und nach dem Schlag (Abklingzeit)
     * und zieht sich weich zusammen; zeigt es auf ein Wesen, wechselt es auf Wunsch die Farbe.
     */
    private void crosshair(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        boolean hover = settings.on("crosshair.hover") && client.targetedEntity != null;
        int color = 0xFF000000 | settings.color(hover ? "crosshair.hovercolor" : "crosshair.color");
        float size = settings.number("crosshair.size"), gap = settings.number("crosshair.gap") / 2f, thick = settings.number("crosshair.thickness") / 2f;
        float goal = 0;
        if (settings.on("crosshair.dynamic") && client.player != null) {
            goal = (float) Math.min(1, client.player.getVelocity().horizontalLength() * 4) + (1 - client.player.getAttackCooldownProgress(0)) * 1.2f;
            goal *= settings.number("crosshair.expansion") / 100f;
        }
        crosshairSpread += (goal - crosshairSpread) * 0.2f;
        gap += crosshairSpread * 4;
        float x = context.getScaledWindowWidth() / 2f, y = context.getScaledWindowHeight() / 2f;
        switch (settings.get("crosshair.shape")) {
            case "dot" -> Ui.round(context, x - size / 2f, y - size / 2f, size, size, size / 2f, color);
            case "ring" -> Ui.outline(context, x - size - gap, y - size - gap, (size + gap) * 2, (size + gap) * 2, size + gap, color);
            default -> {
                float h = thick / 2;
                Ui.round(context, x - gap - size, y - h, size, thick, 0, color);
                Ui.round(context, x + gap, y - h, size, thick, 0, color);
                Ui.round(context, x - h, y - gap - size, thick, size, 0, color);
                Ui.round(context, x - h, y + gap, thick, size, 0, color);
            }
        }
        if (settings.on("crosshair.reload") && client.player != null) reload(context, client, x, y);
    }

    private float reloadBefore = -1;
    private long reloadReadyAt;

    /** Nachladen der Waffe am Fadenkreuz: Bogen/Armbrust spannen, Dreizack, Abklingzeit (Perle, Schild …), sonst Schlag-Abklingzeit */
    private void reload(DrawContext context, MinecraftClient client, float x, float y) {
        float progress = reloadProgress(client);
        long now = System.currentTimeMillis();
        if (reloadBefore >= 0 && reloadBefore < 1 && (progress < 0 || progress >= 1)) reloadReadyAt = now;
        reloadBefore = progress;
        int rgb = settings.color("crosshair.reloadcolor"), on = 0xFF000000 | rgb, off = Ui.alpha(rgb, 0.25f);
        float r = settings.number("crosshair.reloadsize"), t = settings.number("crosshair.reloadthick");
        if (progress >= 0 && progress < 1) {
            switch (settings.get("crosshair.reloadstyle")) {
                case "bar" -> {
                    Ui.round(context, x - r, y + r, r * 2, t, t / 2, off);
                    Ui.round(context, x - r, y + r, r * 2 * progress, t, t / 2, on);
                }
                case "dots" -> {
                    for (int i = 0; i < 8; i++) {
                        double a = Math.PI * 2 * i / 8 - Math.PI / 2;
                        float lit = Math.max(0, Math.min(1, progress * 8 - i));
                        dot(context, x + (float) Math.cos(a) * r, y + (float) Math.sin(a) * r, t + 1.5f, Ui.alpha(rgb, 0.25f + 0.75f * lit));
                    }
                }
                case "sides" -> { // zwei Klammern links und rechts, füllen sich von unten nach oben
                    int n = Math.max(12, Math.round(r * 2));
                    for (int i = 0; i <= n; i++) {
                        float s = i / (float) n;
                        int color = s <= progress ? on : off;
                        double left = Math.toRadians(125 + s * 110), right = Math.toRadians(55 - s * 110);
                        dot(context, x + (float) Math.cos(left) * r, y + (float) Math.sin(left) * r, t, color);
                        dot(context, x + (float) Math.cos(right) * r, y + (float) Math.sin(right) * r, t, color);
                    }
                }
                default -> { // Ring: füllt sich im Uhrzeigersinn von oben
                    int n = Math.max(24, Math.round(r * 4));
                    for (int i = 0; i < n; i++) {
                        float s = i / (float) n;
                        double a = Math.PI * 2 * s - Math.PI / 2;
                        dot(context, x + (float) Math.cos(a) * r, y + (float) Math.sin(a) * r, t, s < progress ? on : off);
                    }
                }
            }
        }
        long since = now - reloadReadyAt;
        if (settings.on("crosshair.reloadready") && since < 260) { // kurzer Ring nach außen: bereit
            float k = since / 260f, rr = r * (1 + 0.4f * k);
            int flash = Ui.alpha(Ui.mix(rgb, 0xFFFFFF, 0.5f), 1 - k);
            int n = Math.max(24, Math.round(rr * 4));
            for (int i = 0; i < n; i++) {
                double a = Math.PI * 2 * i / n;
                dot(context, x + (float) Math.cos(a) * rr, y + (float) Math.sin(a) * rr, t * (1 - k * 0.5f), flash);
            }
        }
    }

    private static void dot(DrawContext context, float x, float y, float size, int color) {
        Ui.round(context, x - size / 2, y - size / 2, size, size, size / 2, color);
    }

    /** 0..1 Nachladen der Waffe in der Hand, -1 = nichts lädt */
    private static float reloadProgress(MinecraftClient client) {
        var player = client.player;
        float delta = client.getRenderTickCounter().getTickProgress(true);
        if (player.isUsingItem()) {
            ItemStack using = player.getActiveItem();
            int used = player.getItemUseTime();
            if (using.isOf(net.minecraft.item.Items.BOW)) return net.minecraft.item.BowItem.getPullProgress(used);
            if (using.isOf(net.minecraft.item.Items.CROSSBOW)) return Math.min(1, used / (float) Math.max(1, net.minecraft.item.CrossbowItem.getPullTime(using, player)));
            if (using.isOf(net.minecraft.item.Items.TRIDENT)) return Math.min(1, used / 10f);
        }
        ItemStack held = player.getMainHandStack();
        var cooldowns = player.getItemCooldownManager();
        if (!held.isEmpty() && cooldowns.isCoolingDown(held)) return 1 - cooldowns.getCooldownProgress(held, delta);
        float attack = player.getAttackCooldownProgress(delta);
        return attack < 1 ? attack : -1;
    }

    /**
     * Kleine Pfeile im Kreis um das Fadenkreuz, je Wegpunkt einer, in seine Richtung (oben = geradeaus). Liegt er fast genau
     * vorn, verschwindet der Pfeil; nah = deutlicher. Eigene, schnelle und von Freunden geteilte Wegpunkte.
     */
    private void waypointArrows(DrawContext context, MinecraftClient client) {
        boolean arrows = settings.on("waypoints.arrows"), normal = arrows && settings.enabled("waypoints");
        List<Waypoints.Point> points = normal ? new java.util.ArrayList<>(waypoints.active(client)) : new java.util.ArrayList<>();
        FtFilters.points(client,points);
        Online online = arrows && OnlineClient.grouped() ? OnlineClient.online : null;
        if (online != null && settings.on("waypoints.friends")) {
            String dimension = client.world.getRegistryKey().getValue().toString();
            for (Online.Waypoint shared : online.waypoints) {
                if (shared.dimension().equals(dimension)) points.add(new Waypoints.Point(shared.x() + 0.5, shared.y(), shared.z() + 0.5, "meet"));
            }
        }
        if (points.isEmpty()) return;
        var player = client.player;
        float cx = context.getScaledWindowWidth() / 2f, cy = context.getScaledWindowHeight() / 2f;
        float[] quads = new float[points.size() * 28];
        int used = 0;
        List<float[]> labels = new java.util.ArrayList<>(); // x, y, Entfernung, Deckkraft
        for (Waypoints.Point point : points) {
            double dx = point.x() - player.getX(), dz = point.z() - player.getZ();
            double distance = Math.sqrt(dx * dx + dz * dz);
            if (distance < 1.5) continue;
            float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            float diff = net.minecraft.util.math.MathHelper.wrapDegrees(yaw - player.getYaw());
            float fade = Math.min(1, (Math.abs(diff) - 6) / 8f); // fast genau vorn: der Punkt selbst ist im Bild
            if (fade <= 0) continue;
            float alpha = fade * (float) Math.max(0.45, 1 - distance / 400);
            int color = Ui.mix(point.color(), 0xE4E7EE, 0.38f); // fast weiß wie ein Navigationspfeil, leicht getönt
            used = navArrow(quads, used, cx, cy, diff, 34, 9, color, alpha);
            if (settings.on("waypoints.arrowdistance")) labels.add(new float[] {navX(cx, diff, 34), navY(cy, diff, 34) + 7, (float) distance, alpha});
        }
        navDraw(context, quads, used);
        // Entfernung klein unter jedem Pfeil, waagrecht (wie die Beschriftung unter einem Navigationspfeil)
        for (float[] label : labels) navLabel(context, label[0], label[1], navDistance(label[2]), label[3]);
    }

    static float navX(float cx, double diff, float radius) {
        return (float) (cx + Math.sin(Math.toRadians(diff)) * radius);
    }

    static float navY(float cy, double diff, float radius) {
        return (float) (cy - Math.cos(Math.toRadians(diff)) * radius);
    }

    /**
     * Ein Navigationspfeil (kurzer, runder Pfeil) im Kreis um (cx, cy), Spitze nach außen; diff in Grad, 0 = oben/geradeaus.
     * Schreibt 28 Werte ab used in quads und gibt das neue Ende zurück; gezeichnet wird mit navDraw.
     */
    static int navArrow(float[] quads, int used, float cx, float cy, double diff, float radius, float half, int rgb, float alpha) {
        double ang = Math.toRadians(diff), ux = Math.sin(ang), uy = -Math.cos(ang);
        float mx = (float) (cx + ux * radius), my = (float) (cy + uy * radius);
        float[][] corner = {{-1, -1, 0, 0}, {1, -1, 1, 0}, {1, 1, 1, 1}, {-1, 1, 0, 1}}; // Bild oben = außen
        for (float[] c : corner) {
            double lx = c[0] * half * 0.88, ly = c[1] * half * 1.1; // erst im Bild, dann gedreht: y zeigt nach außen
            quads[used++] = (float) (mx + lx * -uy - ly * ux);
            quads[used++] = (float) (my + lx * ux - ly * uy);
            quads[used++] = 0;
            quads[used++] = Float.intBitsToFloat(rgb & 0xFFFFFF);
            quads[used++] = alpha;
            quads[used++] = c[2];
            quads[used++] = c[3];
        }
        return used;
    }

    static void navDraw(DrawContext context, float[] quads, int used) {
        FlatQuads.add(context, quads, 0, used, 1, new net.minecraft.client.gui.ScreenRect(0, 0, context.getScaledWindowWidth(), context.getScaledWindowHeight()), FIN);
    }

    static String navDistance(double distance) {
        return distance >= 1000 ? String.format(java.util.Locale.ROOT, "%.1fk", distance / 1000) : Math.round(distance) + "m";
    }

    /** Kleine Beschriftung mittig unter einem Pfeil */
    static void navLabel(DrawContext context, float x, float y, String text, float alpha) {
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(x, y);
        context.getMatrices().scale(0.62f, 0.62f);
        Ui.bold(context, text, -Ui.boldWidth(text) / 2, 0, Ui.alpha(0xFFFFFF, alpha * 0.9f));
        context.getMatrices().popMatrix();
    }

    /** RW Helper: PvP-Modus, vom Server genannte Frist und der letzte Airdrop mit Richtung und Entfernung; nichts los = nichts zu sehen */
    private float[] rwHelper(DrawContext context, MinecraftClient client) {
        long now = System.currentTimeMillis(), pvp = settings.on("rwhelper.rwpvp") ? RwHelper.pvpSeconds(now) : -1, left = settings.on("rwhelper.rwpvp") ? RwHelper.left(now) : -1;
        RwHelper.Drop drop = settings.on("rwhelper.rwdrop") ? RwHelper.drop(now) : null;
        if (pvp < 0 && left < 0 && drop == null) {
            if (!(client.currentScreen instanceof HudEditorScreen)) return null;
            drop = new RwHelper.Drop("Аирдроп", new int[] {-2276, -564}, now, null);
        }
        int color = settings.color("rwhelper.color");
        List<String[]> rows = new ArrayList<>(); // links, rechts
        List<Integer> tones = new ArrayList<>();
        if (pvp >= 0) {
            rows.add(new String[] {Text.translatable("whitevisuals.rw.pvp").getString(), String.format(Locale.ROOT, "%d:%02d", pvp / 60, pvp % 60)});
            tones.add(0xFF4D5E);
        }
        if (left >= 0) {
            rows.add(new String[] {Text.translatable(RwHelper.pickup() ? "whitevisuals.rw.loot" : "whitevisuals.rw.round").getString(), String.format(Locale.ROOT, "%d:%02d", left / 60, left % 60)});
            tones.add(0xFFC34D);
        }
        double dx = 0, dz = 0;
        if (drop != null) {
            String right = "";
            if (drop.at() != null) {
                dx = drop.at()[0] + 0.5 - client.player.getX();
                dz = drop.at()[1] + 0.5 - client.player.getZ();
                right = navDistance(Math.sqrt(dx * dx + dz * dz));
            }
            rows.add(new String[] {drop.name(), right});
            tones.add(color);
        }
        String detail = drop == null ? "" : (drop.at() == null ? "" : drop.at()[0] + " ; " + drop.at()[1]) + (drop.boss() == null ? "" : "  ·  " + Text.translatable("whitevisuals.rw.boss", drop.boss()).getString());
        float w = Math.max(130, Ui.width(detail) + 38);
        for (String[] row : rows) w = Math.max(w, Ui.width(row[0]) + Ui.boldWidth(row[1]) + 46);
        float h = 20 + rows.size() * 14 + (detail.isEmpty() ? 2 : 13), x = 5, y = height / 2f - h / 2;
        Ui.card(context, x, y, w, h, 8, color, 0.85f);
        Ui.icon(context, Ui.Icon.CHEST, x + 7, y + 5.5f, 9, 0xFF000000 | color);
        Ui.signature(context, "RW Helper", x + 20, y + 6, WHITE);
        float ry = y + 20;
        for (int i = 0; i < rows.size(); i++) {
            String[] row = rows.get(i);
            boolean last = drop != null && i == rows.size() - 1;
            if (last && drop.at() != null) { // kleiner Pfeil zeigt zum Airdrop, oben = geradeaus
                double diff = Math.toRadians(Math.toDegrees(Math.atan2(-dx, dz)) - client.player.getYaw());
                var m = context.getMatrices();
                m.pushMatrix();
                m.translate(x + 12, ry + 4.5f);
                m.rotate((float) diff);
                for (int s = 0; s < 9; s++) Ui.round(context, -s * 0.36f - 0.2f, -4.5f + s * 0.9f, s * 0.72f + 0.4f, 1, 0, 0xFF000000 | color); // schlankes Dreieck
                m.popMatrix();
            }
            Ui.text(context, row[0], x + 20, ry, WHITE);
            Ui.bold(context, row[1], x + w - 8 - Ui.boldWidth(row[1]), ry, 0xFF000000 | tones.get(i));
            ry += 14;
        }
        if (!detail.isEmpty()) Ui.text(context, detail, x + 20, ry - 2, SOFT);
        return new float[] {x, y, w, h};
    }

    /** FT Helper: Ereignisse der Anarchie mit Countdown oder „läuft“, darunter die vom Server genannten Koordinaten und Entfernung */
    private float[] ftHelper(DrawContext context, MinecraftClient client) {
        int color = settings.color("fthelper.color");
        long now = System.currentTimeMillis();
        boolean coords = settings.on("fthelper.eventcoords");
        var list = FtFilters.rows(now);
        int limit = Math.max(1, Math.min(3, (height - 68) / (coords ? 50 : 30)));
        List<FtHelper.Entry> shown = new ArrayList<>(); // erst laufende, dann kommende
        for (boolean running : new boolean[] {true, false}) list.stream().filter(e -> e.running(now) == running).limit(limit).forEach(shown::add);
        long active = shown.stream().filter(e -> e.running(now)).count();
        boolean gap = active > 0 && active < shown.size();
        float w = 186, h = 24 + (shown.isEmpty() ? 13 : 0) + (gap ? 7 : 0), number = 0;
        for (var e : shown) {
            h += coords && e.at() != null ? 24 : 13;
            number = Math.max(number, Ui.width(e.anarchy()));
        }
        float x = 5, y = height / 2f - h / 2, row = y + 20;
        Ui.card(context, x, y, w, h, 8, color, 0.87f);
        Ui.bold(context, "FT Events", x + 8, y + 6, 0xFF000000 | color);
        String source = !FtFeed.live(now) ? FtFilters.label("local") : FtHelper.anarchy.equals("?") ? "" : "#" + FtHelper.anarchy;
        Ui.text(context, source, x + w - 8 - Ui.width(source), y + 6, SOFT);
        if (shown.isEmpty()) Ui.text(context, FtFilters.label("emptylist"), x + 8, row, SOFT);
        for (int i = 0; i < shown.size(); i++) {
            var e = shown.get(i);
            if (gap && i == active) {
                Ui.round(context, x + 8, row, w - 16, 0.5f, 0, 0x24FFFFFF);
                row += 7;
            }
            boolean here = e.anarchy().equals(FtHelper.anarchy);
            String right = e.timer(now), label = (e.unknown() ? FtFilters.label("soon") : e.name()) + FtFilters.suffix(e);
            float name = x + 14 + number;
            Ui.text(context, e.anarchy(), x + 8, row, here ? WHITE : SOFT);
            Ui.text(context, Ui.fit(label, x + w - 14 - Ui.boldWidth(right) - name), name, row, WHITE);
            Ui.bold(context, right, x + w - 8 - Ui.boldWidth(right), row, e.running(now) ? 0xFF000000 | Ui.AURORA : WHITE);
            row += 13;
            if (coords && e.at() != null) {
                int[] at = e.at();
                String place = at[0] + " " + at[1] + " " + at[2];
                if (here) place += "   " + Math.round(Math.hypot(at[0] - client.player.getX(), at[2] - client.player.getZ())) + " m";
                Ui.text(context, place, name, row - 2, SOFT);
                row += 11;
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
        for (Online.Member member : group.members()) {
            boolean own = member.uuid().equals(online.uuid());
            if (!(own ? Voice.talking() : Voice.speaking(member.uuid()))) continue;
            float w = Ui.width(member.name()) + 24, x = context.getScaledWindowWidth() - w - 6;
            Ui.card(context, x, y, w, 15, 7.5f, color, 0.85f);
            Ui.icon(context, Ui.Icon.MIC, x + 6, y + 3.5f, 8, 0xFF000000 | color);
            Ui.text(context, member.name(), x + 17, y + 4, 0xFFFFFFFF);
            y += 18;
        }
    }
}
