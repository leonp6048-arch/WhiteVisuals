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

    /** Herzen über Wesen (Modul „healthhearts“) */
    private static boolean hearts() {
        return Visuals.settings != null && Visuals.settings.enabled("healthhearts");
    }

    private record Hearts(net.minecraft.entity.LivingEntity entity, float x, float y, double distance, float shown) {}
    private static final java.util.List<Hearts> HEARTS = new java.util.ArrayList<>();
    private static final java.util.Map<Integer, Float> HEARTS_SHOWN = new java.util.HashMap<>();

    private static final Matrix4f VIEW_PROJECTION = new Matrix4f();
    private static boolean ready;

    // Copy the actual frame transform, including view bobbing, damage tilt and zoom.
    public static void beginFrame(Matrix4f view, Matrix4f projection) {
        TAGS.clear();
        HEARTS.clear();
        ready = on() || hearts();
        VIEW_PROJECTION.set(projection).mul(view);
        Visuals.entityParams(MinecraftClient.getInstance()); // vor dem Umriss-Shader desselben Bildes
    }

    /** Blickstrahl durch einen Bildpunkt (−1…1), nicht normiert: linear über das Bild, mit Wackeln und Zoom */
    static org.joml.Vector3f ray(float x, float y) {
        Vector4f at = new Matrix4f(VIEW_PROJECTION).invert().transform(new Vector4f(x, y, 1, 1));
        return new org.joml.Vector3f(at.x, at.y, at.z).div(at.w);
    }

    static Matrix4f unview() {
        return new Matrix4f(VIEW_PROJECTION).invert();
    }

    /** Ort relativ zur Kamera im Bildraum (vor dem Teilen durch w) */
    static Vector4f clip(Vec3d fromEye) {
        return VIEW_PROJECTION.transform(new Vector4f((float) fromEye.x, (float) fromEye.y, (float) fromEye.z, 1));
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
        if (hearts()) collectHearts(client, eye, tickDelta, step);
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

    /** Nur Wesen in freier Sicht und in Reichweite: verrät nichts, was man nicht ohnehin sieht */
    private static void collectHearts(MinecraftClient client, Vec3d eye, float tickDelta, float step) {
        Settings settings = Visuals.settings;
        double range = settings.number("healthhearts.sight");
        String show = settings.get("healthhearts.show");
        if (HEARTS_SHOWN.size() > 512) HEARTS_SHOWN.clear();
        for (net.minecraft.entity.Entity e : client.world.getEntities()) {
            if (!(e instanceof net.minecraft.entity.LivingEntity living) || e == client.player || e instanceof net.minecraft.entity.decoration.ArmorStandEntity || !living.isAlive()) continue;
            boolean human = e instanceof PlayerEntity;
            if (show.equals("players") && !human || show.equals("mobs") && human || e.isSneaking() || e.isSpectator() || e.isInvisibleTo(client.player)) continue;
            if (settings.on("healthhearts.hurtonly") && living.getHealth() >= living.getMaxHealth()) continue;
            Vec3d pos = e.getLerpedPos(tickDelta);
            boolean named = human || e.shouldRenderName() || e.hasCustomName();
            Vec3d top = pos.add(0, e.getHeight() + (human && on() ? 0.24 : named ? 0.62 : 0.32), 0);
            double distance = top.distanceTo(eye);
            if (distance > range) continue;
            float[] at = project(top);
            if (at == null) continue;
            float shown = Math.max(0, Math.min(1, HEARTS_SHOWN.getOrDefault(e.getId(), 0f) + (Visuals.visible(client, e) ? step : -step)));
            HEARTS_SHOWN.put(e.getId(), shown);
            shown *= (float) Math.min(1, (range - distance) / 3);
            if (shown > 0.02f) HEARTS.add(new Hearts(living, at[0], at[1], distance, shown));
        }
        HEARTS.sort((a, b) -> Double.compare(b.distance(), a.distance()));
    }

    private static net.minecraft.util.Identifier heart(String part) {
        return net.minecraft.util.Identifier.ofVanilla("hud/heart/" + part);
    }

    private static final net.minecraft.util.Identifier EMPTY_HEART = heart("container"), FULL_HEART = heart("full"), HALF_HEART = heart("half"),
        GOLD_HEART = heart("absorbing_full"), GOLD_HALF = heart("absorbing_half"), POISON_HEART = heart("poisoned_full"), POISON_HALF = heart("poisoned_half"),
        WITHER_HEART = heart("withered_full"), WITHER_HALF = heart("withered_half");

    private static void drawHearts(DrawContext context, float hudScale) {
        Matrix3x2fStack m = context.getMatrices();
        float width = context.getScaledWindowWidth() / hudScale, height = context.getScaledWindowHeight() / hudScale, before = Ui.fade;
        boolean compact = Visuals.settings.get("healthhearts.style").equals("hhcompact");
        float size = Visuals.settings.number("healthhearts.size") / 100f;
        for (Hearts h : HEARTS) {
            var e = h.entity();
            int life = (int) Math.ceil(e.getHealth()), most = (int) Math.ceil(e.getMaxHealth()), extra = (int) Math.ceil(e.getAbsorptionAmount());
            boolean poison = e.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.POISON), wither = e.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.WITHER);
            var full = wither ? WITHER_HEART : poison ? POISON_HEART : FULL_HEART;
            var half = wither ? WITHER_HALF : poison ? POISON_HALF : HALF_HEART;
            float s = size * (float) Math.max(0.35, Math.min(1.1, 1.25 - h.distance() * 0.035));
            m.pushMatrix();
            // mit Namensschild: Herzen immer genau darüber (das Schild ist im Bild HEIGHT hoch, egal wie weit weg)
            float lift = on() && e instanceof PlayerEntity ? (HEIGHT + 2) * Visuals.settings.number("nametags.size") / 100f * (float) Math.max(0.6, Math.min(1.0, 1.2 - h.distance() * 0.018)) : 0;
            m.translate(h.x() * width, h.y() * height - lift);
            m.scale(s, s);
            int tint = (Math.round(255 * h.shown() * before) << 24) | 0xFFFFFF;
            int hearts = (most + 1) / 2 + (extra + 1) / 2;
            if (compact || hearts > 40) { // sehr viel Leben (Bosse): ein Herz und die Zahl
                String text = String.valueOf(life + extra);
                float w = 11 + Ui.boldWidth(text);
                context.drawGuiTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, EMPTY_HEART, Math.round(-w / 2), -9, 9, 9, tint);
                context.drawGuiTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, extra > 0 ? GOLD_HEART : full, Math.round(-w / 2), -9, 9, 9, tint);
                Ui.fade = before * h.shown();
                Ui.bold(context, text, -w / 2 + 11, -9, 0xFFFFFFFF);
                Ui.fade = before;
            } else {
                int normal = (most + 1) / 2;
                for (int i = 0; i < hearts; i++) {
                    int row = i / 10, inRow = Math.min(10, hearts - row * 10), x = i % 10 * 8 - inRow * 4, y = -9 - row * 9;
                    context.drawGuiTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, EMPTY_HEART, x, y, 9, 9, tint);
                    int left = i < normal ? life - i * 2 : extra - (i - normal) * 2;
                    if (left <= 0) continue;
                    var sprite = i < normal ? left == 1 ? half : full : left == 1 ? GOLD_HALF : GOLD_HEART;
                    context.drawGuiTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, sprite, x, y, 9, 9, tint);
                }
            }
            m.popMatrix();
        }
        HEARTS.clear();
    }

    static void draw(DrawContext context, float hudScale) {
        if (!HEARTS.isEmpty()) drawHearts(context, hudScale);
        if (!on() || TAGS.isEmpty()) return;
        Matrix3x2fStack m = context.getMatrices();
        float width = context.getScaledWindowWidth() / hudScale;
        float height = context.getScaledWindowHeight() / hudScale;
        float before = Ui.fade;
        for (Tag tag : TAGS) {
            PlayerEntity player = tag.player();
            float s = Visuals.settings.number("nametags.size") / 100f * (float) Math.max(0.6, Math.min(1.0, 1.2 - tag.distance() * 0.018));
            String name = player.getGameProfile().name();
            m.pushMatrix();
            m.translate(tag.x() * width, tag.y() * height);
            m.scale(s, s);
            Ui.fade = before * tag.shown();
            tag(context, rank(player, name), rankColor(player), name, player.getHealth() + player.getAbsorptionAmount(), player.getHealth() / Math.max(1, player.getMaxHealth()));
            m.popMatrix();
        }
        Ui.fade = before;
        TAGS.clear();
    }

    static final float HEIGHT = 16;

    /** Schild mit Unterkante in der Mitte von 0,0: Blitz und Privileg, Name, Leben im eigenen Kästchen */
    private static float[] tag(DrawContext context, String rank, int rankColor, String name, float health, float share) {
        Settings settings = Visuals.settings;
        if (!settings.on("nametags.rank")) rank = "";
        if (!settings.on("nametags.rankauto")) rankColor = settings.color("nametags.rankcolor");
        share = Math.max(0, Math.min(1, share));
        int life = !settings.on("nametags.hpauto") ? settings.color("nametags.hpcolor") : share > 0.5f ? Ui.mix(0xFFD166, 0x5FE08C, (share - 0.5f) * 2) : Ui.mix(0xFF5C6C, 0xFFD166, share * 2);
        String hp = settings.on("nametags.hp") ? (int) Math.ceil(health) + "HP" : "";
        float rw = rank.isEmpty() ? 0 : 10 + Ui.boldWidth(rank) + 5, w = plateWidth(rw, name, hp.isEmpty() ? 0 : Ui.boldWidth(hp)), x = -w / 2, y = -HEIGHT;
        plate(context, x, y, w, settings.color("nametags.tagback"), settings.number("nametags.opacity") / 100f);
        boolean light = Ui.light;
        Ui.light = false; // eigene Farben gelten auch im hellen Modus
        if (rw > 0) {
            Ui.icon(context, Ui.Icon.BOLT, x + 5.5f, y + 4, 8, Ui.alpha(rankColor, 1));
            Ui.bold(context, rank, x + 15, y + 4, Ui.alpha(rankColor, 1));
        }
        Ui.bold(context, name, x + 6 + rw, y + 4, Ui.alpha(settings.color("nametags.namecolor"), 1));
        Ui.light = light;
        if (!hp.isEmpty()) badge(context, x + w - Ui.boldWidth(hp) - 11, y, Ui.boldWidth(hp), hp, life, 1);
        return new float[] {x, y, w, HEIGHT};
    }

    /** Beispiel für die Vorschau im Menü */
    static float[] sample(DrawContext context) {
        return tag(context, "Hero", 0x8291FF, "Aetheris", 20, 1);
    }

    /** Breite eines Schilds: Platz links (Bild, Privileg), Text, Kästchen mit Inhalt der Breite badge (0 = keins) */
    static float plateWidth(float left, String text, float badge) {
        return 6 + left + Ui.boldWidth(text) + (badge > 0 ? 5 + badge + 11 : 6);
    }

    static void plate(DrawContext context, float x, float y, float w, int color, float opacity) {
        boolean light = Ui.light;
        Ui.light = false;
        Ui.round(context, x, y, w, HEIGHT, 5, Ui.alpha(color, opacity));
        Ui.outline(context, x, y, w, HEIGHT, 5, Ui.alpha(0xFFFFFF, 0.12f * opacity));
        Ui.light = light;
    }

    /** Farbiges Kästchen am rechten Rand; filled 0…1 füllt es von links */
    static void badge(DrawContext context, float x, float y, float inner, String text, int color, float filled) {
        boolean light = Ui.light;
        Ui.light = false;
        Ui.round(context, x, y + 2.5f, inner + 8, HEIGHT - 5, 3.5f, Ui.alpha(color, filled < 1 ? 0.16f : 0.3f));
        if (filled < 1 && filled > 0.08f) Ui.round(context, x, y + 2.5f, (inner + 8) * filled, HEIGHT - 5, 3.5f, Ui.alpha(color, 0.22f));
        Ui.bold(context, text, x + 4 + (inner - Ui.boldWidth(text)) / 2, y + 4, Ui.alpha(Ui.mix(color, 0xFFFFFF, 0.25f), 1));
        Ui.light = light;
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
        return found[0] < 0 ? Visuals.settings.color("nametags.rankcolor") : Ui.mix(found[0], 0xFFFFFF, 0.12f);
    }
}
