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
        if (client.options.getPerspective().isFirstPerson() && (FtHelper.active() || settings.enabled("waypoints") && settings.on("waypoints.arrows"))) waypointArrows(context, client);
        if (settings.enabled("group")) speakers(context, client);

        boxes.clear();
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.scale(SCALE, SCALE);
        width = Math.round(context.getScaledWindowWidth() / SCALE);
        height = Math.round(context.getScaledWindowHeight() / SCALE);

        if (settings.enabled("island")) element(context, "island", () -> island(context, client));
        else Music.want(false);
        element(context, "column", () -> column(context, client));
        if (pillShown("coords", "island.iscoords")) element(context, "coordspill", () -> pill(context, Ui.Icon.PIN, 5, 5, settings.color("coords.color"),
            "XYZ: " + client.player.getBlockX() + ", " + client.player.getBlockY() + ", " + client.player.getBlockZ(), ""));
        if (pillShown("speed", "island.isbps")) element(context, "speedpill", () -> pill(context, Ui.Icon.WING, width * 0.148f, height * 0.49f, settings.color("speed.color"),
            String.format(Locale.ROOT, "%.2f", Stats.bps()), "BPS"));
        if (settings.enabled("potions")) element(context, "potions", () -> potions(context, client));
        if (settings.enabled("inventory")) element(context, "inventory", () -> inventory(context, client));
        if (settings.enabled("enchants")) element(context, "enchants", () -> enchants(context, client));
        if (settings.enabled("itemcounter")) element(context, "itemcounter", () -> itemCounter(context, client));
        if (settings.enabled("debuginfo")) element(context, "debuginfo", () -> debugInfo(context, client));
        if (settings.enabled("deathcam") && settings.on("deathcam.banner") && Visuals.deathSeconds() >= 0) deathBanner(context, client);
        if (Visuals.killEditTime() >= 0 && !settings.get("killedit.text").equals("none")) killEditText(context);
        if (settings.enabled("killcards")) element(context, "killcards", () -> deckStyle() ? killDeck(context, client) : killCards(context, client));
        if (settings.enabled("hotkeys")) element(context, "hotkeys", () -> hotkeys(context, client));
        if (settings.enabled("arraylist")) element(context, "arraylist", () -> arrayList(context));
        Tags.draw(context, SCALE);
        if (settings.enabled("notifications")) notifications(context);
        if (settings.enabled("playtime")) element(context, "playtime", () -> playtime(context, client));
        if (settings.enabled("widgets") && settings.on("widgets.gauge")) element(context, "gauge", () -> gauge(context, client));
        if (settings.enabled("widgets")) element(context, "badges", () -> badges(context, client));
        if (settings.enabled("keystrokes")) element(context, "keystrokes", () -> keystrokes(context, client));
        if (settings.enabled("armorhud")) element(context, "armorhud", () -> { // gezeichnet in GUI-Einheiten wie bisher, Fläche in HUD-Einheiten
            Matrix3x2fStack inner = context.getMatrices();
            inner.pushMatrix();
            inner.scale(1 / SCALE, 1 / SCALE);
            Ui.hudText(false); // Werte sitzen dicht unter den Stücken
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
        if (FtHelper.active()) element(context, "fthelper", () -> ftHelper(context, client));
        if (RwHelper.active() || settings.enabled("rwhelper") && client.currentScreen instanceof HudEditorScreen) element(context, "rwhelper", () -> rwHelper(context, client));
        matrices.popMatrix();
        if (settings.enabled("paperdoll") && !client.player.isInvisible()) paperdoll(context, client);
        if (settings.enabled("hitmarker")) hitmarker(context);
        if (settings.enabled("bowcharge") && settings.on("bowcharge.firstperson") && client.options.getPerspective().isFirstPerson()) bowRing(context, client);
        if (settings.enabled("killcards") && deckStyle()) killMoment(context);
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
        if (bowShown > 0.01f) {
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
        return sharedInventory(name) != null ? 104 + (friendLook(name).isEmpty() ? 0 : 12) : nearby(client, name) != null ? 40 : 22;
    }

    /** Getragene Cosmetics eines Freundes (Name je Platz), leer wenn unbekannt */
    private static List<String> friendLook(String name) {
        Online.Friend remote = OnlineClient.online == null ? null : OnlineClient.online.friend(name);
        java.util.Map<String, String> look = remote == null ? null : OnlineClient.online.looks.get(remote.uuid());
        List<String> worn = new ArrayList<>();
        if (look != null) for (String id : look.values()) if (id != null && !id.isEmpty() && !id.equals("none")) worn.add(Text.translatable("whitevisuals.choice." + id).getString());
        return worn;
    }

    private static final float PITCH = 15.5f;
    private static final net.minecraft.util.Identifier FIN = net.minecraft.util.Identifier.of("whitevisuals", "textures/gui/fin.png");

    private static void drawFriends(DrawContext context, MinecraftClient client, java.util.Map<String, String> all, int accent, int w, int h) {
        Ui.black(context, 0, 0, w, h, 10, accent, 0.95f);
        Ui.icon(context, Ui.Icon.PERSON, 8, 6, 8, WHITE);
        Ui.signature(context, Text.translatable("whitevisuals.module.friends").getString(), 20, 6.5f, WHITE);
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
            Ui.signature(context, shownName, 24, fy + 5, 0xFF000000 | accent);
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
                    // Haupthand: der gewählte Platz der Schnellleiste (in der Nähe kommt sie aus der Welt)
                    if (friend == null && remote != null) gear[4] = items[Math.max(0, Math.min(8, OnlineClient.online.selectedSlots.getOrDefault(remote.uuid(), 0)))];
                }
                float gy = fy + 17;
                for (int i = 0; i < 6; i++) slot(context, 9 + i * PITCH, gy, gear[i], i >= 4 ? Ui.alpha(accent, 0.16f) : 0x14FFFFFF);
                if (shared != null) for (int row = 0; row < 3; row++) {
                    for (int col = 0; col < 9; col++) slot(context, 9 + col * PITCH, gy + 18 + row * PITCH, items[9 + row * 9 + col], 0x0AFFFFFF);
                }
                if (shared != null) for (int col = 0; col < 9; col++) slot(context, 9 + col * PITCH, gy + 18 + 3 * PITCH + 3, items[col], 0x14FFFFFF); // Schnellleiste, leicht abgesetzt
                List<String> worn = shared != null ? friendLook(name) : List.of();
                if (!worn.isEmpty()) { // getragene Cosmetics als eine Zeile unter der Schnellleiste
                    Ui.icon(context, Ui.Icon.SPARK, 9, gy + 18 + 4 * PITCH + 6, 7, Ui.alpha(accent, 0.9f));
                    Ui.text(context, Ui.fit(String.join(" · ", worn), w - 32), 19, gy + 18 + 4 * PITCH + 6, SOFT);
                }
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
        float fade = Ui.fade;
        Ui.fade = fade * Math.min(1, shown(id) * 1.6f);
        Ui.bare = !settings.on("layout." + id + ".backdrop");
        float[] box;
        try {
            box = element.draw();
        } finally {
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
            case "island" -> () -> island(context, client);
            case "coords" -> () -> pill(context, Ui.Icon.PIN, 5, 5, settings.color("coords.color"),
                "XYZ: " + client.player.getBlockX() + ", " + client.player.getBlockY() + ", " + client.player.getBlockZ(), "");
            case "speed" -> () -> pill(context, Ui.Icon.WING, 5, 5, settings.color("speed.color"), String.format(Locale.ROOT, "%.2f", Stats.bps()), "BPS");
            case "potions" -> () -> potions(context, client);
            case "inventory" -> () -> inventory(context, client);
            case "enchants" -> () -> enchants(context, client);
            case "itemcounter" -> () -> itemCounter(context, client);
            case "debuginfo" -> () -> debugInfo(context, client);
            case "killcards" -> () -> deckStyle() ? killDeck(context, client) : killCards(context, client);
            case "hotkeys" -> () -> hotkeys(context, client);
            case "arraylist" -> () -> arrayList(context);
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
        int y = pillShown("coords", "island.iscoords") && settings.number("layout.coordspill.x") < 0 ? 26 : 5; // Platz für die Koordinaten-Pille
        if (settings.enabled("watermark")) y = chip(context, 5, y, Ui.Icon.LOGO, "Aetheris", settings.color("watermark.color"));
        if (settings.enabled("fps")) y = fps(context, client, y);
        if (settings.enabled("coords") && !Ui.clean) y = chip(context, 5, y, Ui.Icon.PIN, position(client), settings.color("coords.color"));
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
        Hud.glow(context, x, y, w, h, 8, color, 0.2f);
        Ui.card(context, x, y, w, h, 8, color, 0.85f);
        itemAt(context, stack, x + 5, y + 4, 0.75f);
        Ui.signature(context, title, x + 20, y + 6, WHITE);
        context.fill(Math.round(x + 6), Math.round(y + 19), Math.round(x + w - 6), Math.round(y + 20), 0x14FFFFFF);
        for (int i = 0; i < rows.size(); i++) {
            float ry = y + 23 + i * 11;
            int c = 0xFF000000 | colors.get(i);
            Ui.text(context, rows.get(i)[0], x + 6, ry, c == (0xFF000000 | 0xD8D8E0) ? SOFT : c);
            Ui.bold(context, rows.get(i)[1], x + w - 7 - Ui.boldWidth(rows.get(i)[1]), ry, c);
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

    /** Schild-Farbe je Stufe: I grau, II grün, III blau, IV lila, V rot, darüber (Server-Items) gold */
    private static final int[] LEVEL_COLORS = {0x8A8A94, 0x3FA45B, 0x2F6FD0, 0x8A4DD8, 0xD8343F, 0xE0A020};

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
            float badge = level.isEmpty() ? 0 : Ui.boldWidth(level) + 8, w = 13 + Ui.width(row.name()) + (badge > 0 ? 5 + badge : 0), x = width / 2f - w / 2;
            widest = Math.max(widest, w);
            if (fade > 0.35f) itemAt(context, new ItemStack(row.icon()), x, ry, 0.62f); // Gegenstände lassen sich nicht blass zeichnen
            Ui.text(context, row.name(), x + 13, ry + 1, Ui.alpha(row.curse() ? 0xFF6A74 : 0xD6D6DE, fade));
            if (badge > 0) {
                int tone = LEVEL_COLORS[Math.min(LEVEL_COLORS.length, row.level()) - 1];
                Ui.round(context, x + w - badge, ry - 0.5f, badge, 11, 3, Ui.alpha(tone, fade));
                Ui.round(context, x + w - badge + 0.5f, ry, badge - 1, 4.5f, 2.5f, Ui.alpha(0xFFFFFF, 0.18f * fade));
                Ui.bold(context, level, x + w - badge + 4, ry + 1, Ui.alpha(0xFFFFFF, fade));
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
        Ui.round(context, x + 2.5f, y + 2.5f, 15, 15, 4, Ui.alpha(color, 0.2f));
        Ui.outline(context, x + 2.5f, y + 2.5f, 15, 15, 4, Ui.alpha(color, 0.35f));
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
            value = Math.max(value, Ui.boldWidth(row[1]));
        }
        float w = label + value + 22, h = rows.size() * 11 + 8, x = 5, y = height - h - 60 / SCALE;
        Ui.card(context, x, y, w, h, 8, color, 0.85f);
        float ry = y + 5;
        for (String[] row : rows) {
            Ui.text(context, row[0], x + 7, ry, Ui.alpha(Ui.mix(0xFFFFFF, color, 0.35f), 0.75f));
            Ui.bold(context, row[1], x + w - 7 - Ui.boldWidth(row[1]), ry, WHITE);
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
        glow(context, x, y, w, h, 6, color, 0.7f * ease);
        Ui.card(context, x, y, w, h, 6, color, 0.95f);
        Ui.round(context, x, y + h - 3, w * ease, 3, 1.5f, 0xFF000000 | color);
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(width / 2f, y + 7);
        matrices.scale(2, 2);
        Ui.signature(context, title, -Ui.boldWidth(title) / 2, 0, WHITE);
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
            // ruhige dunkle Pille: Symbol in der Farbe, Name weiß, Zustand grau; nur ein feiner Zeitstrich unten
            float w = Ui.boldWidth(name) + Ui.width(state) + 34, x = width - w - 6 + (1 - in) * (1 - in) * (1 - in) * 50;
            Ui.round(context, x, y + 1, w, 20, 10, Ui.alpha(0x000000, 0.22f * fade));
            Ui.round(context, x, y, w, 20, 10, Ui.alpha(0x0C0E12, 0.78f * fade));
            Ui.outline(context, x, y, w, 20, 10, Ui.alpha(0xFFFFFF, 0.07f * fade));
            int icon = Ui.alpha(t.on() ? accent : 0x8A8A94, fade);
            if (!Ui.moduleIcon(context, t.module(), x + 6, y + 5, 10, icon)) Ui.round(context, x + 8, y + 7, 6, 6, 3, icon);
            Ui.signature(context, name, x + 21, y + 6, Ui.alpha(0xF2F4F8, fade));
            Ui.text(context, state, x + 21 + Ui.boldWidth(name) + 5, y + 6, Ui.alpha(t.on() ? 0xB4BCC8 : 0x7C8492, fade));
            Ui.round(context, x + 10, y + 18.6f, (w - 20) * Math.max(0, 1 - age / 2), 0.6f, 0.3f, Ui.alpha(accent, 0.45f * fade));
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
        float w = 0;
        for (String[] r : rows) w = Math.max(w, Ui.width(r[0]) + Ui.boldWidth(r[1]) + 34);
        float h = rows.size() * 12 + 18, x = 5, y = height / 2f - h / 2;
        Ui.card(context, x, y, w, h, 8, color, 0.85f);
        Ui.signature(context, "Hotkeys", x + 7, y + 5, WHITE);
        float ry = y + 16;
        for (String[] r : rows) {
            boolean on = r[2].equals("1");
            Ui.round(context, x + 7, ry + 3, 4, 4, 2, on ? 0xFF4DFF88 : 0xFF5A5A66);
            Ui.text(context, r[0], x + 15, ry, on ? WHITE : 0xFF9A9AA6);
            Ui.bold(context, r[1], x + w - 7 - Ui.boldWidth(r[1]), ry, Ui.alpha(color, 0.9f));
            ry += 12;
        }
        return new float[] {x, y, w, h};
    }

    /** Einblenden je Modul (0..1), damit neu eingeschaltete Einträge hereingleiten und ausgeschaltete hinausgleiten */
    private final java.util.Map<String, Float> listShown = new java.util.HashMap<>();
    /** Module, die immer laufen oder nur Menüs betreffen: nicht in der Liste */
    private static final java.util.Set<String> LIST_HIDDEN = java.util.Set.of("island", "mainmenu", "menuwaves", "arraylist", "serverguard", "online", "discord", "customsounds", "vanillaplus");

    /** Modulliste: alle eingeschalteten Module rechts oben, nach Breite sortiert, gleiten herein und hinaus */
    private float[] arrayList(DrawContext context) {
        boolean left = settings.get("arraylist.side").equals("left"), rainbow = settings.on("arraylist.rainbow"), background = settings.on("arraylist.background");
        boolean byName = settings.get("arraylist.sort").equals("name");
        int color = settings.color("arraylist.color");
        java.util.List<String> names = new java.util.ArrayList<>();
        for (String id : Catalog.MODULES.keySet()) {
            if (LIST_HIDDEN.contains(id)) continue;
            float shown = listShown.getOrDefault(id, 0f);
            shown += ((settings.enabled(id) ? 1 : 0) - shown) * 0.2f;
            if (shown < 0.01f) {
                listShown.remove(id);
                continue;
            }
            listShown.put(id, shown);
            names.add(id);
        }
        if (names.isEmpty()) return null;
        java.util.Map<String, String> label = new java.util.HashMap<>();
        for (String id : names) label.put(id, Text.translatable("whitevisuals.module." + id).getString());
        names.sort(byName ? java.util.Comparator.comparing(label::get) : java.util.Comparator.comparing((String id) -> -Ui.width(label.get(id))));
        float y = 4, widest = 0, top = y;
        for (String id : names) widest = Math.max(widest, Ui.width(label.get(id)) + 10);
        long now = System.currentTimeMillis();
        for (int i = 0; i < names.size(); i++) {
            String id = names.get(i), text = label.get(id);
            float shown = listShown.get(id), w = Ui.width(text) + 10, h = 11 * shown;
            float x = left ? 4 - (1 - shown) * w : width - 4 - w + (1 - shown) * w;
            int tone = rainbow ? java.awt.Color.HSBtoRGB(((now / 4000f) + i * 0.06f) % 1f, 0.55f, 1f) & 0xFFFFFF : color;
            if (background) Ui.round(context, x, y, w, h, 0, Ui.alpha(0x050507, 0.55f * shown));
            Ui.round(context, left ? x : x + w - 1.5f, y, 1.5f, h, 0, Ui.alpha(tone, shown));
            if (shown > 0.4f) Ui.text(context, text, x + 5, y + (h - 9) / 2 + 0.5f, Ui.alpha(Ui.mix(0xFFFFFF, tone, 0.35f), shown));
            y += h;
        }
        return new float[] {left ? 4 : width - 4 - widest, top, widest, y - top};
    }

    private static final long SESSION_START = System.currentTimeMillis();

    /** Spielzeit: seit dem Start des Spiels und Uhrzeit */
    private float[] playtime(DrawContext context, MinecraftClient client) {
        long seconds = (System.currentTimeMillis() - SESSION_START) / 1000;
        String time = String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
        String clock = java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"));
        String text = time + (settings.on("playtime.clock") ? "  ·  " + clock : "");
        int color = settings.color("playtime.color");
        float w = Ui.width(text) + 26, h = 16, x = 5, y = 5;
        if (Ui.clean) h = 17;
        Ui.card(context, x, y, w, h, Ui.clean ? 6 : 8, color, 0.86f);
        Ui.icon(context, Ui.Icon.CLOCK, x + 6, y + (h - 9) / 2, 9, 0xFF000000 | color);
        Ui.text(context, text, x + 19, y + (h - 8) / 2, WHITE);
        return new float[] {x, y, w, h};
    }

    /**
     * Text des Kill-Edits: Zeile tippt sich Buchstabe für Buchstabe ein, ruckt auf jeden Schlag kurz größer, mit Balken oben und
     * unten wie im Kino; am Ende blendet alles aus.
     */
    private void killEditText(DrawContext context) {
        float t = Visuals.killEditTime(), k = Visuals.killEditStrength(), flash = Visuals.killEditFlash();
        String mode = settings.get("killedit.text");
        String name = Visuals.killEditName().toUpperCase(Locale.ROOT);
        String line = mode.equals("name") ? name : mode.equals("eliminated") ? Text.translatable("whitevisuals.killedit.eliminated").getString().toUpperCase(Locale.ROOT)
            : Text.translatable("whitevisuals.killedit.eliminated").getString().toUpperCase(Locale.ROOT) + "  ·  " + name;
        int shown = Math.min(line.length(), (int) (t * 28)); // tippt sich ein
        String part = line.substring(0, shown);
        int color = settings.color("killedit.color");
        float bars = 26 * k; // Kino-Balken
        Ui.round(context, 0, 0, width, bars, 0, Ui.alpha(0x000000, 0.92f * k));
        Ui.round(context, 0, height - bars, width, bars, 0, Ui.alpha(0x000000, 0.92f * k));
        float scale = 2.4f * (1 + flash * 0.12f);
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(width / 2f, height / 2f - 20);
        matrices.scale(scale, scale);
        float w = Ui.boldWidth(line);
        Ui.bold(context, part, -w / 2 + 0.6f, 0.6f, Ui.alpha(color, 0.8f * k)); // farbiger Versatz dahinter
        Ui.bold(context, part, -w / 2, 0, Ui.alpha(0xFFFFFF, k));
        matrices.popMatrix();
        Ui.round(context, width / 2f - w * scale / 2, height / 2f - 20 + 12 * scale, w * scale * Math.min(1, t * 1.5f), 1.5f, 0, Ui.alpha(color, k));
    }

    /** Letzte Kills für die Kill-Karten: Name, Waffe, Zeitpunkt */
    private record KillCard(String name, ItemStack weapon, long at, boolean player) {}
    private static final java.util.Deque<KillCard> KILL_CARDS = new java.util.ArrayDeque<>();

    /** Aus WorldFx: das zuletzt getroffene Ziel ist gestorben */
    static void killed(net.minecraft.entity.LivingEntity victim, ItemStack weapon) {
        KILL_CARDS.addFirst(new KillCard(victim.getName().getString(), weapon.copy(), System.currentTimeMillis(), victim instanceof net.minecraft.entity.player.PlayerEntity));
        while (KILL_CARDS.size() > 5) KILL_CARDS.removeLast();
        Settings s = Visuals.settings;
        if (s == null || !(victim instanceof net.minecraft.entity.player.PlayerEntity) && !s.on("killcards.mobs")) return;
        long now = System.currentTimeMillis();
        if (now - deckLast > s.number("killcards.reset") * 1000) deckCount = 0; // neue Runde
        deckCount++;
        deckLast = now;
        deckBorn = now;
        momentAt = s.on("killcards.effect") ? now : 0;
    }

    /* ---------- Kill-Karten wie in CS2: je Kill eine Karte mit Muster und Nummer, gestapelt wie ein Blatt Karten ---------- */

    private static int deckCount;
    private static long deckLast, deckBorn, momentAt;
    /** Mitte der vordersten Karte auf dem Bildschirm und ihr Maßstab (vom letzten Bild), Ziel des Flugs */
    private static float deckX = -1, deckY, deckScale = 1;
    private static final float CARD_W = 22, CARD_H = 31, MOMENT = 1150;

    private boolean deckStyle() {
        return !settings.get("killcards.style").equals("feed");
    }

    /** Stärke des Zeitlupen-Moments 0…1 (für den Shader killslow) */
    static float killSlow() {
        if (momentAt == 0 || Visuals.settings == null || !Visuals.settings.enabled("killcards")) return 0;
        float t = (System.currentTimeMillis() - momentAt) / MOMENT;
        if (t >= 1) return 0;
        return Math.min(1, Math.min(t / 0.07f, (1 - t) / 0.35f));
    }

    static int killSlowTint() {
        return Visuals.settings.color("killcards.edge");
    }

    /** Leiste mit dem Stapel: links neben der Schnellleiste, die neueste Karte vorn; ältere ragen gefächert dahinter hervor */
    private float[] killDeck(DrawContext context, MinecraftClient client) {
        long now = System.currentTimeMillis();
        boolean editor = client.currentScreen instanceof HudEditorScreen || client.currentScreen instanceof MenuScreen; // Vorschau: Beispiel-Stapel
        if (client.player != null && client.player.isDead()) deckCount = 0;
        if (deckCount > 0 && now - deckLast > settings.number("killcards.reset") * 1000) deckCount = 0;
        int count = editor && deckCount == 0 ? 3 : deckCount;
        float idle = (now - deckLast) / 1000f, hide = editor ? 1 : Math.max(0, Math.min(1, (settings.number("killcards.reset") - idle) / 0.8f));
        if (count == 0 || hide <= 0) {
            deckX = -1;
            return null;
        }
        int color = settings.color("killcards.color");
        float s = 1 / SCALE, cw = CARD_W * s, ch = CARD_H * s;
        float right = width / 2f - 128 * s, bottom = height - 5 * s, frontX = right - cw / 2, frontY = bottom - ch / 2;
        // Leiste: schmales Glas unter dem Stapel, Zähler rechts
        int shown = Math.min(5, count);
        float trayW = cw + (shown - 1) * 8 * s + 34 * s, trayX = right - trayW + 30 * s;
        Ui.card(context, trayX - 4 * s, bottom - 12 * s, trayW + 4 * s, 13 * s, 6.5f * s, color, 0.8f * hide);
        Ui.round(context, trayX, bottom - 7 * s, trayW - 8 * s, 1.2f * s, 0.6f * s, Ui.alpha(color, 0.5f * hide));
        String label = "×" + count;
        Ui.bold(context, label, right + 4 * s, bottom - 10 * s, Ui.alpha(0xFFFFFF, hide));
        // Karte, die gerade noch fliegt, erscheint erst nach der Landung im Stapel
        float flight = momentAt == 0 ? 1 : (now - momentAt) / MOMENT;
        boolean landing = !editor && flight < 1 && momentAt == deckBorn;
        var m = context.getMatrices();
        for (int i = shown - 1; i >= 0; i--) {
            int number = count - i;
            if (i == 0 && landing) continue;
            float bump = i == 0 ? bump(now - deckBorn - (momentAt == deckBorn ? (long) (MOMENT * 0.86f) : 0)) : 0;
            m.pushMatrix();
            m.translate(frontX - i * 8 * s, frontY - i * 2.2f * s - bump * 3 * s);
            m.rotate((float) Math.toRadians(-7 * i + bump * 4));
            m.scale(s * (1 + bump * 0.12f), s * (1 + bump * 0.12f));
            drawCard(context, number, color, hide * (i == 0 ? 1 : 0.92f - i * 0.08f), i == 0);
            m.popMatrix();
        }
        // Ziel des Flugs: Mitte der vordersten Karte in Bildschirm-Koordinaten
        org.joml.Vector2f at = m.transformPosition(frontX, frontY, new org.joml.Vector2f());
        deckX = at.x;
        deckY = at.y;
        deckScale = m.m00() * s;
        // Landung ohne Zeitlupe: kleiner Lichtstoß an der vordersten Karte
        long sinceBorn = now - deckBorn - (momentAt == deckBorn ? (long) (MOMENT * 0.86f) : 0);
        if (sinceBorn >= 0 && sinceBorn < 450 && !landing) burst(context, frontX, frontY, ch * 0.9f, sinceBorn / 450f, color);
        return new float[] {trayX - 4 * s - (shown - 1) * 2 * s, frontY - ch / 2 - (shown - 1) * 2.2f * s - 3 * s, trayW + 4 * s + 30 * s, ch + (shown - 1) * 2.2f * s + 6 * s};
    }

    /** Kleiner Hüpfer nach dem Erscheinen: 0 → 1 → 0 in 0,35 s */
    private static float bump(long ms) {
        if (ms < 0 || ms > 350) return 0;
        float t = ms / 350f;
        return (float) Math.sin(t * Math.PI) * (1 - t);
    }

    /**
     * Eine Karte um (0, 0), Größe CARD_W × CARD_H: dunkler Grund mit diagonalem Muster in der Farbe, Neonkante,
     * große Nummer in der Mitte, kleine Nummern in den Ecken wie bei Spielkarten.
     */
    private void drawCard(DrawContext context, int number, int color, float alpha, boolean front) {
        float w = CARD_W, h = CARD_H, x = -w / 2, y = -h / 2, r = 3.2f;
        Ui.round(context, x + 1.2f, y + 1.8f, w, h, r, Ui.alpha(0x000000, 0.45f * alpha)); // Schatten
        if (settings.on("killcards.glow") && front) glow(context, x, y, w, h, r, color, 0.55f * alpha);
        Ui.round(context, x, y, w, h, r, Ui.alpha(Ui.mix(0x0C0C12, color, 0.14f), 0.97f * alpha));
        // Muster: nur innerhalb des Rahmens (ohne Schere, damit gedrehte Karten sauber bleiben)
        int pattern = Ui.alpha(color, 0.22f * alpha);
        float ix = x + 2.5f, iy = y + 2.5f, iw = w - 5, ih = h - 5;
        switch (settings.get("killcards.pattern")) {
            case "pdots" -> {
                for (float py = iy + 1.5f; py < iy + ih - 0.5f; py += 3) for (float px = ix + ((py - iy) % 6 < 3 ? 1.5f : 3f); px < ix + iw - 0.5f; px += 3)
                    Ui.round(context, px - 0.5f, py - 0.5f, 1, 1, 0.5f, pattern);
            }
            case "pgrid" -> {
                for (float px = ix + 3; px < ix + iw; px += 3.5f) Ui.round(context, px, iy, 0.5f, ih, 0, pattern);
                for (float py = iy + 3; py < iy + ih; py += 3.5f) Ui.round(context, ix, py, iw, 0.5f, 0, pattern);
            }
            case "pchevron" -> {
                for (float py = iy - 2; py < iy + ih; py += 4) for (float px = ix; px < ix + iw; px += 0.8f) {
                    float yy = py + Math.abs(px - (ix + iw / 2)) * 0.6f;
                    if (yy > iy && yy < iy + ih - 0.6f) Ui.round(context, px, yy, 0.8f, 0.8f, 0, pattern);
                }
            }
            default -> { // Streifen diagonal
                for (float k = -ih; k < iw; k += 3.2f) for (float t = 0; t < ih; t += 0.8f) {
                    float px = ix + k + t * 0.75f, py = iy + t;
                    if (px > ix && px < ix + iw - 0.6f) Ui.round(context, px, py, 0.8f, 0.8f, 0, pattern);
                }
            }
        }
        Ui.outline(context, x + 1.5f, y + 1.5f, w - 3, h - 3, r - 1, Ui.alpha(color, 0.35f * alpha));
        Ui.outline(context, x, y, w, h, r, Ui.alpha(Ui.mix(color, 0xFFFFFF, front ? 0.35f : 0.1f), 0.95f * alpha));
        String n = String.valueOf(number);
        var m = context.getMatrices();
        float big = n.length() > 1 ? 1.35f : 1.75f;
        m.pushMatrix();
        m.translate(-Ui.boldWidth(n) * big / 2, -4.6f * big);
        m.scale(big, big);
        Ui.bold(context, n, 0.6f, 0.6f, Ui.alpha(color, 0.8f * alpha));
        Ui.bold(context, n, 0, 0, Ui.alpha(0xFFFFFF, alpha));
        m.popMatrix();
        m.pushMatrix();
        m.translate(x + 2.3f, y + 2.1f);
        m.scale(0.45f, 0.45f);
        Ui.bold(context, n, 0, 0, Ui.alpha(0xFFFFFF, 0.85f * alpha));
        m.popMatrix();
        m.pushMatrix();
        m.translate(x + w - 2.3f, y + h - 2.1f);
        m.rotate((float) Math.PI);
        m.scale(0.45f, 0.45f);
        Ui.bold(context, n, 0, 0, Ui.alpha(0xFFFFFF, 0.85f * alpha));
        m.popMatrix();
    }

    /** Kleine weiße Neon-Explosion um (cx, cy): Ring läuft aus, kurze Strahlen, Funken; t 0…1 */
    private static void burst(DrawContext context, float cx, float cy, float size, float t, int color) {
        float ease = 1 - (1 - t) * (1 - t) * (1 - t), fade = 1 - t;
        float out = size * (0.35f + 0.9f * ease);
        Ui.circle(context, cx - out, cy - out, 2 * out, 1.2f + 1.4f * fade, Ui.alpha(Ui.mix(0xFFFFFF, color, 0.25f), 0.9f * fade));
        Ui.round(context, cx - size * 0.3f * fade, cy - size * 0.3f * fade, size * 0.6f * fade, size * 0.6f * fade, size * 0.3f * fade, Ui.alpha(0xFFFFFF, 0.5f * fade));
        for (int i = 0; i < 12; i++) {
            double a = Math.PI * 2 * i / 12 + (i % 2) * 0.12;
            float from = size * (0.25f + 0.8f * ease), len = size * (i % 2 == 0 ? 0.45f : 0.25f) * fade;
            for (float d = 0; d < len; d += 0.9f) {
                float px = cx + (float) Math.cos(a) * (from + d), py = cy + (float) Math.sin(a) * (from + d);
                Ui.round(context, px - 0.6f, py - 0.6f, 1.2f, 1.2f, 0.6f, Ui.alpha(i % 3 == 0 ? color : 0xFFFFFF, fade * (1 - d / Math.max(1, len))));
            }
        }
    }

    /** Kill-Moment in Bildschirm-Koordinaten: große Karte in der Mitte mit Explosion, dann Flug hinunter in den Stapel */
    private void killMoment(DrawContext context) {
        if (momentAt == 0) return;
        float t = (System.currentTimeMillis() - momentAt) / MOMENT;
        if (t >= 1) return;
        int color = settings.color("killcards.color");
        float cx = context.getScaledWindowWidth() / 2f, cy = context.getScaledWindowHeight() * 0.42f, big = 2.6f;
        float x = cx, y = cy, scale, turn;
        if (t < 0.3f) { // Erscheinen mit Überschwinger und leichter Drehung
            float k = t / 0.3f;
            scale = big * Visuals.easeOutBack(k);
            turn = (1 - k) * -14;
        } else if (t < 0.62f) { // kurz stehen, leise schweben
            scale = big;
            turn = (float) Math.sin((t - 0.3f) * 12) * 1.5f;
            y -= (t - 0.3f) * 10;
        } else { // Flug in den Stapel: erst leicht hoch, dann im Bogen hinunter
            float k = (t - 0.62f) / 0.38f, e = k < 0.5f ? 4 * k * k * k : 1 - (float) Math.pow(-2 * k + 2, 3) / 2;
            float tx = deckX < 0 ? cx - 150 : deckX, ty = deckX < 0 ? context.getScaledWindowHeight() - 30 : deckY;
            float sy = cy - 3.2f;
            x = cx + (tx - cx) * e;
            y = sy + (ty - sy) * e - (float) Math.sin(k * Math.PI) * 30;
            scale = big + (deckScale - big) * e;
            turn = 1.5f - 10 * (float) Math.sin(k * Math.PI);
        }
        if (t < 0.45f) burst(context, cx, cy, 42, t / 0.45f, color);
        var m = context.getMatrices();
        m.pushMatrix();
        m.translate(x, y);
        m.rotate((float) Math.toRadians(turn));
        m.scale(scale, scale);
        drawCard(context, Math.max(1, deckCount), color, Math.min(1, t / 0.05f), true);
        m.popMatrix();
    }

    /** Kill-Karten oben rechts im Stil eines Killfeeds: Waffe, Totenkopf-Strich, Name; gleiten ein und verblassen nach 6 s */
    private float[] killCards(DrawContext context, MinecraftClient client) {
        long now = System.currentTimeMillis();
        KILL_CARDS.removeIf(card -> now - card.at() > 6000);
        boolean mobs = settings.on("killcards.mobs"), glow = settings.on("killcards.glow");
        java.util.List<KillCard> shown = new java.util.ArrayList<>();
        for (KillCard card : KILL_CARDS) if (card.player() || mobs) shown.add(card);
        if (shown.isEmpty() && client.currentScreen instanceof HudEditorScreen) shown.add(new KillCard("Steve", new ItemStack(net.minecraft.item.Items.NETHERITE_SWORD), now - 1000, true));
        if (shown.isEmpty()) return null;
        int color = settings.color("killcards.color");
        float w = 0;
        for (KillCard card : shown) w = Math.max(w, Ui.boldWidth(card.name()) + 44);
        float x = width - w - 5, y = 40 / SCALE, top = y;
        for (KillCard card : shown) {
            float age = (now - card.at()) / 1000f;
            float in = Math.min(1, age / 0.25f), fade = Math.min(1, (6 - age) / 0.8f), slide = (1 - in) * (1 - in) * 30;
            if (glow) Ui.outline(context, x + slide - 1, y - 1, w + 2, 20, 9, Ui.alpha(color, 0.35f * fade));
            Ui.card(context, x + slide, y, w, 18, 8, color, 0.9f * fade);
            Ui.round(context, x + slide + 2, y + 4, 2, 10, 1, Ui.alpha(color, fade)); // Farbstrich links
            itemAt(context, card.weapon(), x + slide + 6, y + 2, 0.8f);
            Ui.icon(context, Ui.Icon.TARGET, x + slide + 21, y + 5, 8, Ui.alpha(0xFF4D5E, fade));
            Ui.signature(context, card.name(), x + slide + 33, y + 5, Ui.alpha(0xFFFFFF, fade));
            y += 21;
        }
        return new float[] {x, top, w, y - top - 3};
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
        float left = Ui.clean ? 24 : 25, line = y + (Ui.clean ? 4.5f : 4);
        Ui.card(context, 5, y, w, Ui.clean ? 17 : 16, Ui.clean ? 6 : 8, color, Ui.clean ? 0.86f : 0.85f);
        Ui.icon(context, Ui.Icon.FPS, Ui.clean ? 11 : 12, y + (Ui.clean ? 4 : 3.5f), 9, 0xFF000000 | color);
        Ui.text(context, label, left, line, value);
        if (settings.on("fps.ping")) Ui.text(context, text.substring(label.length()), left + Ui.width(label), line, WHITE);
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
        return y + (Ui.clean ? 20 : 19);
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
            if (i > 0) Ui.round(context, cursor - 6.4f, y + 7.6f, 1.8f, 1.8f, 0.9f, 0x66AEB6C8);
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
            int w = Ui.width(name) + Ui.boldWidth(time) + 36;
            int x = width - w - 5;
            Ui.card(context, x, y, w, 19, 9.5f, color, 0.85f);
            context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, net.minecraft.client.gui.hud.InGameHud.getEffectTexture(effect.getEffectType()), x + 6, y + 4, 10, 10);
            if (split) Ui.round(context, x + 1.5f, y + 5, 1.5f, 9, 0.75f, bad ? 0xFFFF4D5E : 0xFF4DFF88);
            Ui.text(context, name, x + 20, y + 4, WHITE);
            Ui.bold(context, time, x + w - 8 - Ui.boldWidth(time), y + 4, 0xFF000000 | color);
            // Restzeit als feine Linie in der Effektfarbe; die volle Länge ist die längste Dauer, die dieser Effekt hier hatte
            String key = effect.getEffectType().getIdAsString();
            int most = Math.max(effect.getDuration(), POTION_MAX.getOrDefault(key, 0));
            POTION_MAX.put(key, most);
            float left = effect.isInfinite() ? 1 : effect.getDuration() / (float) Math.max(1, most), track = w - 28;
            Ui.round(context, x + 20, y + 14.5f, track, 1.2f, 0.6f, 0x1AFFFFFF);
            Ui.round(context, x + 20, y + 14.5f, Math.max(1, track * left), 1.2f, 0.6f, 0xE0000000 | tint);
            widest = Math.max(widest, w);
            y += 22;
        }
        if (effects.isEmpty()) POTION_MAX.clear();
        return new float[] {width - widest - 5, 44, widest, y - 47};
    }

    /** Längste gesehene Dauer je Effekt (Ticks), damit der Restzeit-Balken weiß, was „voll“ ist */
    private static final java.util.Map<String, Integer> POTION_MAX = new java.util.HashMap<>();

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
                Ui.round(context, x + i * 19, y + 15.5f, Math.max(1, 15 * f), 1.4f, 0.7f, 0xFF000000 | (f > 0.5f ? Ui.mix(0xFFD23F, 0x8BE04E, (f - 0.5f) * 2) : Ui.mix(0xFF4D5E, 0xFFD23F, f * 2)));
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
        int c = 0xFF000000 | (f > 0.5f ? Ui.mix(0xFFD23F, 0x6AFF7A, (f - 0.5f) * 2) : Ui.mix(0xFF4D5E, 0xFFD23F, f * 2));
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
                        int c = 0xFF000000 | (f > 0.5f ? Ui.mix(0xFFD23F, 0x6AFF7A, (f - 0.5f) * 2) : Ui.mix(0xFF4D5E, 0xFFD23F, f * 2));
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

    /** Ziel-Bogen: drei Viertel eines Kreises füllen sich bis zum Ziel, Prozent in der Mitte, darunter Wert und Ziel */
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
        float x = width - 70, y = 6, cx = x + 32, cy = y + 30, r = 24;
        // Bogen aus dicht gesetzten runden Punkten: glatt in jeder Größe, ohne Treppen
        int steps = 150;
        for (int i = 0; i <= steps; i++) {
            double a = Math.toRadians(135 + 270.0 * i / steps);
            boolean on = i <= part * steps;
            float px = cx + (float) Math.cos(a) * r, py = cy + (float) Math.sin(a) * r;
            Ui.round(context, px - 2.5f, py - 2.5f, 5, 5, 2.5f, on ? 0xFF000000 | color : 0x33FFFFFF);
        }
        String percent = Math.round(part * 100) + "%";
        Ui.bold(context, percent, cx - Ui.boldWidth(percent) / 2f, cy - 4, WHITE);
        String count = (int) value + "/" + (int) goal;
        Ui.bold(context, count, cx - Ui.boldWidth(count) / 2f, y + 60, WHITE);
        String label = Text.translatable("whitevisuals.widgets." + source).getString();
        Ui.text(context, label, cx - Ui.width(label) / 2f, y + 72, 0xFFB8B8C0);
        return new float[] {x, y, 64, 82};
    }

    /** Plaketten: Tag der Welt, Sitzungszeit, FPS, je ein kleines dunkles Glasfeld */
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
        float total = 0;
        for (String part : parts) total += Ui.width(part) + 14;
        total += (parts.size() - 1) * 3;
        float x = width - total - 6, y = 96, at = x; // oben rechts unter dem Ziel-Bogen, frei von Rüstung und Schnellleiste
        for (String part : parts) {
            float w = Ui.width(part) + 14;
            Ui.black(context, at, y, w, 16, 4, color, 0.85f);
            Ui.text(context, part, at + 7, y + 4, WHITE);
            at += w + 3;
        }
        return new float[] {x, y, total, 16};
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

    /** Target HUD im Clean-Stil: Kopf, Name, Ausrüstung und rechts das Leben als Ring mit Zahl */
    private float[] cleanTarget(DrawContext context, MinecraftClient client, LivingEntity shown, int color, float share, float size) {
        boolean extra = settings.on("targethud.extra");
        int w = 122, h = extra ? 46 : 32;
        float x = 0.2f * Math.max(0, width - w * size) + width * 0.12f, y = 0.66f * Math.max(0, height - h * size);
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x, y + (1 - targetAppear) * 5);
        matrices.scale(size, size);
        float before = Ui.fade;
        Ui.fade = before * Math.min(1, targetAppear * 1.1f);
        try {
            Ui.card(context, 0, 0, w, h, 8, color, 0.9f);
            if (shown instanceof AbstractClientPlayerEntity player && targetAppear > 0.5f) PlayerSkinDrawer.draw(context, player.getSkin(), 5, 5, 22);
            else {
                Ui.round(context, 5, 5, 22, 22, 5, Ui.alpha(Ui.mix(0x0B0E13, color, 0.12f), 1));
                String initial = shown.getName().getString().substring(0, 1);
                Ui.bold(context, initial, 16 - Ui.boldWidth(initial) / 2f, 12, 0xFF000000 | color);
            }
            Ui.signature(context, Ui.fit(shown.getName().getString(), 58), 32, 6, 0xFFF2F4F8);
            int at = 32;
            if (targetAppear > 0.6f) for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                ItemStack stack = shown.getEquippedStack(slot);
                if (stack.isEmpty()) continue;
                itemAt(context, stack, at, 17, 0.6f);
                at += 10;
            }
            if (at == 32) Ui.text(context, String.format(Locale.ROOT, "%.1f m", client.player.distanceTo(shown)), 32, 17, 0xFF9DA5B6);
            // Ring aus dicht gesetzten Punkten, oben beginnend; verlorenes Leben läuft hell nach
            int steps = 56, bar = settings.color("targethud.bar");
            for (int i = 0; i < steps; i++) {
                double a = Math.PI * 2 * i / steps - Math.PI / 2;
                float part = i / (float) steps, px = 106 + (float) Math.cos(a) * 10, py = 16 + (float) Math.sin(a) * 10;
                int tint = part < share ? 0xFF000000 | Ui.mix(bar, color, Math.min(1, share * 1.2f)) : part < shownHealth ? 0xC8FFFFFF : 0x30AEB6C8;
                Ui.round(context, px - 1.1f, py - 1.1f, 2.2f, 2.2f, 1.1f, tint);
            }
            String health = String.valueOf(Math.round(Visuals.health(shown) + shown.getAbsorptionAmount()));
            Ui.bold(context, health, 106 - Ui.boldWidth(health) / 2f, 11.5f, 0xFFF2F4F8);
            if (extra) {
                matrices.translate(-8, -6);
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
        boolean normal = settings.enabled("waypoints") && settings.on("waypoints.arrows");
        List<Waypoints.Point> points = normal ? new java.util.ArrayList<>(waypoints.active(client)) : new java.util.ArrayList<>();
        FtFilters.points(client,points);
        Online online = normal ? OnlineClient.online : null;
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
            } else Ui.round(context, x + 10, ry + 2.5f, 4, 4, 2, 0xFF000000 | tones.get(i));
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
        int[] counts = new int[2];
        int limit = Math.max(1, Math.min(3, (height - 68) / (coords ? 50 : 30)));
        float w = 186, h = 52;
        for (var event : list) {
            int group = event.running(now) ? 0 : 1;
            if (++counts[group] <= limit) h += coords && event.at() != null ? 25 : 15;
        }
        for (int count : counts) if (count == 0) h += 15;
        float x = 5, y = height / 2f - h / 2;
        Ui.card(context,x,y,w,h,8,color,0.87f);
        Ui.icon(context,Ui.Icon.CLOCK,x+7,y+5,9,0xFF000000 | color);
        Ui.bold(context,"FT Events   #" + FtHelper.anarchy,x+20,y+5,WHITE);
        String source = FtFilters.label(FtFeed.live(now) ? "live" : "local");
        Ui.text(context,source,x+w-8-Ui.width(source),y+5,SOFT);
        context.fill(Math.round(x+8),Math.round(y+16),Math.round(x+w-8),Math.round(y+17),0x14FFFFFF);
        float row = y+20;
        for (int group = 0; group < 2; group++) {
            int tint = group == 0 ? 0xFF000000 | Ui.AURORA : WHITE;
            String title = Text.translatable("whitevisuals.events.tab." + (group == 0 ? "current" : "upcoming")).getString();
            Ui.text(context,title,x+8,row,SOFT);
            Ui.text(context,String.valueOf(counts[group]),x+w-8-Ui.width(String.valueOf(counts[group])),row,SOFT);
            row += 14;
            if (counts[group] == 0) {
                Ui.text(context,FtFilters.label("emptylist"),x+8,row,SOFT);
                row += 15;
            }
            int displayed = 0;
            for (var e : list) {
                if (e.running(now) != (group == 0)) continue;
                if (++displayed > limit) break;
                String right = e.timer(now);
                Ui.bold(context,right,x+w-8-Ui.boldWidth(right),row,tint);
                String label = "#" + e.anarchy() + "  " + (e.unknown() ? FtFilters.label("soon") : e.name()) + FtFilters.suffix(e);
                Ui.text(context,Ui.fit(label,w-24-Ui.boldWidth(right)),x+8,row,e.anarchy().equals(FtHelper.anarchy) ? WHITE : SOFT);
                row += 15;
                if (coords && e.at() != null) {
                    int[] at = e.at();
                    String place = at[0]+"  "+at[1]+"  "+at[2];
                    if (e.anarchy().equals(FtHelper.anarchy) && !FtHelper.anarchy.equals("?"))
                        place += "   ·   "+Math.round(Math.hypot(at[0]-client.player.getX(),at[2]-client.player.getZ()))+" m";
                    Ui.text(context,place,x+8,row-5,SOFT);
                    row += 10;
                }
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
