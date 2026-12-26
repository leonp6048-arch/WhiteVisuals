package de.whitevisuals;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix3x2fStack;

/**
 * Custom NameTags als flache Leiste im HUD statt Schrift in der Welt: Privileg, Name, Leben. Nur bei freier Sicht und in der Nähe.
 * collect() rechnet beim Zeichnen der Welt die Bildschirmposition aus, draw() zeichnet im HUD.
 */
public final class Tags {
    private Tags() {
    }

    private record Tag(PlayerEntity player, float x, float y, double distance, float shown) {
    }

    private static final List<Tag> TAGS = new ArrayList<>();
    /** Sichtbarkeit je Spieler, 0..1: Schilder gleiten aus dem Bild, sobald eine Wand davor steht */
    private static final java.util.Map<Integer, Float> SHOWN = new java.util.HashMap<>();
    private static final double RANGE = 32;
    private static long last;

    static boolean on() {
        return Visuals.settings != null && Visuals.settings.enabled("nametags");
    }

    private static final Matrix4f VIEW_PROJECTION = new Matrix4f();
    private static boolean ready;

    // Copy the actual frame transform, including view bobbing, damage tilt and zoom.
    public static void beginFrame(Matrix4f view, Matrix4f projection) {
        TAGS.clear();
        ready = on();
        VIEW_PROJECTION.set(projection).mul(view);
        Visuals.entityParams(MinecraftClient.getInstance()); // vor dem Umriss-Shader desselben Bildes
    }

    /** Blickstrahl durch einen Bildpunkt (−1…1), nicht normiert: linear über das Bild, mit Wackeln und Zoom */
    static org.joml.Vector3f ray(float x, float y) {
        Vector4f at = new Matrix4f(VIEW_PROJECTION).invert().transform(new Vector4f(x, y, 1, 1));
        return new org.joml.Vector3f(at.x, at.y, at.z).div(at.w);
    }

    /** Ort im Bild wie im Shader (0…1, unten 0), auch außerhalb des Bildes; null hinter der Kamera */
    static float[] screen(Vec3d at) {
        Vec3d eye = MinecraftClient.getInstance().gameRenderer.getCamera().getCameraPos();
        Vector4f clip = VIEW_PROJECTION.transform(new Vector4f((float) (at.x - eye.x), (float) (at.y - eye.y), (float) (at.z - eye.z), 1));
        return clip.isFinite() && clip.w > 0.05f ? new float[] {(1 + clip.x / clip.w) * 0.5f, (1 + clip.y / clip.w) * 0.5f} : null;
    }

    /** Anteil der Bildhöhe, den ein Meter in einem Meter Abstand einnimmt (mit Zoom und Sprint-Sichtfeld) */
    static float zoom() {
        return 0.5f * (float) Math.sqrt(VIEW_PROJECTION.m01() * VIEW_PROJECTION.m01() + VIEW_PROJECTION.m11() * VIEW_PROJECTION.m11() + VIEW_PROJECTION.m21() * VIEW_PROJECTION.m21());
    }

    /** Ort im Bild (0…1, 0…1) eines Punkts der Welt; null, wenn er hinter der Kamera oder außerhalb liegt */
    static float[] project(Vec3d at) {
        Vec3d eye = MinecraftClient.getInstance().gameRenderer.getCamera().getCameraPos();
        Vector4f clip = VIEW_PROJECTION.transform(new Vector4f((float) (at.x - eye.x), (float) (at.y - eye.y), (float) (at.z - eye.z), 1));
        if (!clip.isFinite() || clip.w <= 0.05f || Math.abs(clip.x) > clip.w || Math.abs(clip.y) > clip.w) return null;
        return new float[] {(1 + clip.x / clip.w) * 0.5f, (1 - clip.y / clip.w) * 0.5f};
    }

    static void collect() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!ready || client.world == null || client.player == null) return;
        ready = false;
        Vec3d eye = client.gameRenderer.getCamera().getCameraPos();
        float tickDelta = client.getRenderTickCounter().getTickProgress(false);
        Vector4f clip = new Vector4f();
        long now = System.nanoTime();
        float step = Math.min(1, (now - last) / 120_000_000f); // 0,12 s ein und aus
        last = now;
        if (SHOWN.size() > 256) SHOWN.clear();
        if (!on()) return;
        for (PlayerEntity player : client.world.getPlayers()) {
            if (player == client.player || player.isRemoved() || player.isSneaking() || player.isSpectator()) continue;
            Vec3d pos = player.getLerpedPos(tickDelta);
            double x = pos.x - eye.x, y = pos.y + player.getHeight() + 0.24 - eye.y, z = pos.z - eye.z;
            double distanceSq = x*x + y*y + z*z;
            if (distanceSq > RANGE * RANGE) continue;
            VIEW_PROJECTION.transform(clip.set((float)x, (float)y, (float)z, 1));
            if (!clip.isFinite() || clip.w <= 0.05f || Math.abs(clip.x) > clip.w || Math.abs(clip.y) > clip.w) continue;
            if (player.isInvisibleTo(client.player)) continue;
            float shown = SHOWN.getOrDefault(player.getId(), 0f) + (Visuals.visible(client, player) ? step : -step);
            shown = Math.max(0, Math.min(1, shown));
            SHOWN.put(player.getId(), shown);
            double distance = Math.sqrt(distanceSq);
            shown *= (float) Math.min(1, (RANGE - distance) / 4); // am Rand der Reichweite weich weg
            if (shown < 0.02f) continue;
            TAGS.add(new Tag(player, (1 + clip.x / clip.w) * 0.5f, (1 - clip.y / clip.w) * 0.5f, distance, shown));
        }
        TAGS.sort((a, b) -> Double.compare(b.distance(), a.distance())); // nahe zuletzt, also obenauf
    }

    static void draw(DrawContext context, float hudScale) {
        if (!on() || TAGS.isEmpty()) return;
        Matrix3x2fStack m = context.getMatrices();
        float width = context.getScaledWindowWidth() / hudScale;
        float height = context.getScaledWindowHeight() / hudScale;
        float before = Ui.fade;
        for (Tag tag : TAGS) {
            PlayerEntity player = tag.player();
            float s = (float) Math.max(0.6, Math.min(1.0, 1.2 - tag.distance() * 0.018));
            String name = player.getGameProfile().name(), rank = rank(player, name);
            float rw = rank.isEmpty() ? 0 : Ui.boldWidth(rank) + 7;
            float w = 7 + rw + Ui.boldWidth(name) + 7, h = 15, x = -w / 2, y = -h;
            m.pushMatrix();
            m.translate(tag.x() * width, tag.y() * height);
            m.scale(s, s);
            Ui.fade = before * tag.shown();
            Ui.round(context, x, y, w, h, 5, Ui.alpha(0x0B0C0F, 0.72f));
            Ui.outline(context, x, y, w, h, 5, Ui.alpha(0xFFFFFF, 0.10f));
            float cx = x + 7;
            if (!rank.isEmpty()) {
                Ui.bold(context, rank, cx, y + 3, Ui.alpha(rankColor(player), 1));
                cx += rw;
            }
            Ui.bold(context, name, cx, y + 3, Ui.alpha(0xF4F5F8, 1));
            m.popMatrix();
        }
        Ui.fade = before;
        TAGS.clear();
    }

    /** Privileg: was der Server vor den Namen setzt (Team-Präfix), ohne Klammern, Farbcodes und Bildzeichen der Server-Schrift */
    static String rank(PlayerEntity player, String name) {
        var display = player.getDisplayName();
        String full = display == null ? "" : display.getString();
        int at = full.indexOf(name);
        return at <= 0 ? "" : cleanRank(full.substring(0, at));
    }

    static String cleanRank(String prefix) {
        return prefix.replaceAll("§.", "").replaceAll("[^\\p{L}\\p{N}+ ]", " ").replaceAll("\\s+", " ").trim();
    }

    /** Farbe des ersten farbigen Teils vor dem Namen, sonst die Akzentfarbe */
    private static int rankColor(PlayerEntity player) {
        int[] found = {-1};
        player.getDisplayName().visit((style, part) -> {
            if (style.getColor() != null && !cleanRank(part).isEmpty()) {
                found[0] = style.getColor().getRgb();
                return java.util.Optional.of(true);
            }
            return java.util.Optional.empty();
        }, net.minecraft.text.Style.EMPTY);
        return found[0] < 0 ? Visuals.settings.color(Catalog.ACCENT.key()) : Ui.mix(found[0], 0xFFFFFF, 0.12f);
    }
}
