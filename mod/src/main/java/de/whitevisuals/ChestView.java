package de.whitevisuals;

import de.whitevisuals.mixin.HandledScreenAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.ShulkerBoxScreen;
import net.minecraft.screen.slot.Slot;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;

/**
 * Modul „chestview“: Truhen, Fässer, Endertruhen und Shulker-Kisten ohne abgedunkelte Welt, das Fenster gleitet
 * zur gewählten Seite, eigener Look; die geöffnete Truhe leuchtet in der Welt (WorldFx.chest).
 * Verschoben wird das Fenster selbst (Feld x), deshalb treffen Klicks immer genau.
 */
public final class ChestView {
    private ChestView() {}

    private static BlockPos opened;
    private static long openedAt;
    private static int target;
    private static Screen current;
    /** Kamerafahrt: Startpunkt (Augen), Ziel seitlich hinter dir, Mitte der Truhe */
    private static net.minecraft.util.math.Vec3d camFrom, camTo, chestCentre;
    private static long closedAt;
    private static float closedFrom;

    public static boolean active(Screen screen) {
        return Visuals.settings != null && Visuals.settings.enabled("chestview") && container(screen);
    }

    /** Kisten-Fenster: Truhe, Doppeltruhe, Fass, Endertruhe, Shulker-Kiste. Gehören nur zur Kistenansicht, nie zum Inventar-Stil */
    static boolean container(Screen screen) {
        return screen instanceof GenericContainerScreen || screen instanceof ShulkerBoxScreen;
    }

    /** Geöffneter Block, solange sein Fenster offen ist */
    static BlockPos opened() {
        return active(MinecraftClient.getInstance().currentScreen) ? opened : null;
    }

    /** Nach init: Zielspalte merken, Block unter dem Fadenkreuz merken; beim ersten Öffnen gleitet das Fenster herein */
    public static void init(HandledScreen<?> screen, int width) {
        HandledScreenAccessor at = (HandledScreenAccessor) screen;
        int w = at.whitevisuals$width();
        target = switch (Visuals.settings.get("chestview.side")) {
            case "left" -> Math.max(8, Math.min(width / 4 - w / 2, width / 2 - w / 2));
            case "right" -> Math.min(width - w - 8, Math.max(width * 3 / 4 - w / 2, width / 2 - w / 2));
            default -> width / 2 - w / 2;
        };
        if (current != screen) { // neu geöffnet (nicht nur Fenstergröße geändert)
            current = screen;
            openedAt = System.currentTimeMillis();
            MinecraftClient client = MinecraftClient.getInstance();
            opened = client.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos() : null;
            aim(client);
        }
        place(screen);
    }

    /** Jedes Bild: 220 ms weiches Hineingleiten von der Mitte zur Zielspalte */
    public static void place(HandledScreen<?> screen) {
        HandledScreenAccessor at = (HandledScreenAccessor) screen;
        float t = Math.min(1, (System.currentTimeMillis() - openedAt) / 220f), ease = 1 - (1 - t) * (1 - t) * (1 - t);
        int centre = screen.width / 2 - at.whitevisuals$width() / 2;
        float[] beside = camera() > 0 ? beside(screen, at.whitevisuals$width(), at.whitevisuals$height()) : null;
        if (beside != null) { // neben der Truhe im Bild, folgt der Kamerafahrt
            at.whitevisuals$setX(Math.round(beside[0]));
            at.whitevisuals$setY(Math.round(beside[1]));
            return;
        }
        at.whitevisuals$setX(Math.round(centre + (target - centre) * ease));
    }

    public static void closed() {
        if (current != null && camTo != null) { // Kamera gleitet zurück
            closedFrom = camera();
            closedAt = System.currentTimeMillis();
        }
        opened = null;
        current = null;
    }

    /* ---------- Kamerafahrt in die Seitenansicht ---------- */

    private static boolean wantsCamera() {
        return Visuals.settings.on("chestview.sideview") && MinecraftClient.getInstance().options.getPerspective().isFirstPerson();
    }

    /** Ziel der Kamera: rechts hinter dir, leicht erhöht; Wände kürzen den Abstand */
    private static void aim(MinecraftClient client) {
        camTo = null;
        if (client.player == null || client.world == null || !wantsCamera()) return;
        var eye = client.player.getEyePos();
        chestCentre = opened != null ? centre(client, opened) : eye.add(client.player.getRotationVector().multiply(2.5));
        var flat = new net.minecraft.util.math.Vec3d(chestCentre.x - eye.x, 0, chestCentre.z - eye.z);
        double distance = Math.max(1, flat.length());
        var d = flat.lengthSquared() < 1e-4 ? client.player.getRotationVector().multiply(1, 0, 1).normalize() : flat.normalize();
        var right = new net.minecraft.util.math.Vec3d(-d.z, 0, d.x);
        var wanted = eye.add(right.multiply(1.7)).subtract(d.multiply(0.7)).add(0, 0.25, 0); // nah neben dir: du groß am linken Rand
        var hit = client.world.raycast(new net.minecraft.world.RaycastContext(eye, wanted, net.minecraft.world.RaycastContext.ShapeType.VISUAL,
            net.minecraft.world.RaycastContext.FluidHandling.NONE, client.player));
        camFrom = eye;
        camTo = hit.getType() == HitResult.Type.MISS ? wanted : eye.add(hit.getPos().subtract(eye).multiply(0.85));
        closedAt = 0;
    }

    private static net.minecraft.util.math.Vec3d centre(MinecraftClient client, BlockPos pos) {
        var shape = client.world.getBlockState(pos).getOutlineShape(client.world, pos);
        return shape.isEmpty() ? net.minecraft.util.math.Vec3d.ofCenter(pos) : shape.getBoundingBox().offset(pos).getCenter();
    }

    /** 0 = Augen, 1 = Seitenansicht; 450 ms hin, 300 ms zurück, weich */
    public static float camera() {
        if (camTo == null) return 0;
        long now = System.currentTimeMillis();
        if (current != null && active(current)) return smooth(Math.min(1, (now - openedAt) / 450f));
        if (closedAt == 0) return 0;
        float back = closedFrom * (1 - smooth(Math.min(1, (now - closedAt) / 300f)));
        if (back <= 0) camTo = null;
        return Math.max(0, back);
    }

    private static float smooth(float t) {
        return t * t * (3 - 2 * t);
    }

    /** Kameraposition für diesen Frame (null = Spiel wie immer) */
    public static net.minecraft.util.math.Vec3d cameraPos(float k) {
        return camFrom.lerp(camTo, k);
    }

    /** Blick: von deiner Blickrichtung zur Truhe in der Seitenansicht; [yaw, pitch] */
    public static float[] cameraRotation(float k, float yaw, float pitch) {
        var look = chestCentre.subtract(camTo);
        // 14° nach rechts gedreht: Truhe etwas links der Mitte, rechts daneben Platz für das Fenster
        float yawTo = (float) Math.toDegrees(Math.atan2(-look.x, look.z)) + 14;
        float pitchTo = (float) -Math.toDegrees(Math.atan2(look.y, Math.sqrt(look.x * look.x + look.z * look.z)));
        return new float[] {yaw + net.minecraft.util.math.MathHelper.wrapDegrees(yawTo - yaw) * k, pitch + (pitchTo - pitch) * k};
    }

    /** Fenster rechts neben der Truhe im Bild (links, wenn rechts kein Platz ist); null = Truhe nicht im Bild */
    private static float[] beside(Screen screen, int w, int h) {
        MinecraftClient client = MinecraftClient.getInstance();
        var camera = client.gameRenderer.getCamera();
        var v = chestCentre.subtract(camera.getCameraPos());
        double yaw = Math.toRadians(camera.getYaw()), pitch = Math.toRadians(camera.getPitch());
        var forward = new net.minecraft.util.math.Vec3d(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
        var right = forward.crossProduct(new net.minecraft.util.math.Vec3d(0, 1, 0)).normalize();
        var up = right.crossProduct(forward);
        double depth = v.dotProduct(forward);
        if (depth < 0.2) return null;
        double tan = Math.tan(Math.toRadians(client.options.getFov().getValue()) / 2), aspect = screen.width / (double) screen.height;
        double sx = (v.dotProduct(right) / (depth * tan * aspect) + 1) / 2 * screen.width, sy = (1 - v.dotProduct(up) / (depth * tan)) / 2 * screen.height;
        double half = 0.55 / (depth * tan) * screen.height / 2; // halbe Truhenbreite in GUI-Pixeln
        double x = sx + half + 10 + w <= screen.width - 6 ? sx + half + 10 : sx - half - 10 - w;
        return new float[] {(float) Math.max(6, Math.min(screen.width - w - 6, x)), (float) Math.max(6, Math.min(screen.height - h - 6, sy - h / 2.0))};
    }

    /** Stil der Kistenansicht als Inventar-/Schnellleisten-Stil (frost, glass, smoke, outline heißen dort gleich) */
    static String sharedStyle() {
        return Visuals.settings.get("chestview.style");
    }

    /** Titel: dunkel auf „frost“, sonst hell */
    static boolean lightPanel() {
        return Visuals.settings.get("chestview.style").equals("frost");
    }

    public static void panel(DrawContext context, HandledScreen<?> screen) {
        HandledScreenAccessor at = (HandledScreenAccessor) screen;
        int x = at.whitevisuals$x(), y = at.whitevisuals$y(), w = at.whitevisuals$width(), h = at.whitevisuals$height();
        String style = Visuals.settings.get("chestview.style");
        int accent = Visuals.settings.color("chestview.color");
        float fade = Math.min(1, (System.currentTimeMillis() - openedAt) / 160f);
        switch (style) {
            case "glass" -> Ui.card(context, x, y, w, h, 10, accent, 0.9f * fade);
            case "smoke" -> {
                Ui.round(context, x, y, w, h, 9, Ui.alpha(0x0B0B10, 0.72f * fade));
                Ui.outline(context, x, y, w, h, 9, Ui.alpha(0xFFFFFF, 0.12f * fade));
            }
            case "outline" -> Ui.outline(context, x, y, w, h, 9, Ui.alpha(accent, 0.85f * fade));
            default -> { // frost: helles, halb durchsichtiges Glas mit dunklen Fächern
                Ui.round(context, x, y, w, h, 7, Ui.alpha(0xC9CBD2, 0.78f * fade));
                Ui.outline(context, x, y, w, h, 7, Ui.alpha(0xFFFFFF, 0.7f * fade));
            }
        }
        for (Slot slot : screen.getScreenHandler().slots) {
            if (!slot.isEnabled()) continue;
            float sx = x + slot.x - 0.5f, sy = y + slot.y - 0.5f;
            switch (style) {
                case "frost" -> Ui.round(context, sx, sy, 17, 17, 3, Ui.alpha(0x4A4C55, 0.82f * fade));
                case "outline" -> Ui.outline(context, sx, sy, 17, 17, 4, Ui.alpha(accent, 0.35f * fade));
                default -> {
                    Ui.round(context, sx, sy, 17, 17, 4, Ui.alpha(0xFFFFFF, 0.1f * fade));
                    Ui.outline(context, sx, sy, 17, 17, 4, Ui.alpha(0xFFFFFF, 0.1f * fade));
                }
            }
        }
    }
}
