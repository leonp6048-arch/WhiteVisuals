package de.whitevisuals;

import de.whitevisuals.mixin.GameRendererAccessor;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix3x2fStack;

/**
 * Custom NameTags als flache Leiste im HUD statt Schrift in der Welt: dunkle Pille mit Kopf, Name, Leben und Ping,
 * darüber Rüstung und Gegenstände in der Hand. collect() rechnet beim Zeichnen der Welt die Bildschirmposition aus, draw() zeichnet im HUD.
 */
final class Tags {
    private Tags() {
    }

    private record Tag(PlayerEntity player, float x, float y, double distance) {
    }

    private static final List<Tag> TAGS = new ArrayList<>();
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    static boolean on() {
        return Visuals.settings != null && Visuals.settings.enabled("nametags");
    }

    /** Beim Zeichnen der Welt: Kopfpunkt jedes sichtbaren Spielers auf den Bildschirm (GUI-Einheiten) umrechnen */
    static void collect() {
        TAGS.clear();
        MinecraftClient client = MinecraftClient.getInstance();
        if (!on() || client.world == null || client.player == null) return;
        var camera = client.gameRenderer.getCamera();
        float tickDelta = client.getRenderTickCounter().getTickProgress(false);
        Vec3d eye = camera.getCameraPos();
        double yaw = Math.toRadians(camera.getYaw()), pitch = Math.toRadians(camera.getPitch());
        Vec3d right = new Vec3d(-Math.cos(yaw), 0, -Math.sin(yaw));
        Vec3d up = new Vec3d(-Math.sin(yaw) * Math.sin(pitch), Math.cos(pitch), Math.cos(yaw) * Math.sin(pitch));
        Vec3d forward = new Vec3d(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
        // echtes Sichtfeld dieses Bilds (Sprint, Zoom), wie es die Welt verwendet
        float fov = ((GameRendererAccessor) client.gameRenderer).whitevisuals$fov(camera, tickDelta, true);
        double f = 1 / Math.tan(Math.toRadians(fov) / 2);
        var window = client.getWindow();
        double aspect = window.getFramebufferWidth() / Math.max(1.0, window.getFramebufferHeight());
        int gw = window.getScaledWidth(), gh = window.getScaledHeight();
        for (PlayerEntity player : client.world.getPlayers()) {
            if (player == client.player) continue;
            if (player.isInvisibleTo(client.player) || player.isSneaking() || player.isSpectator()) continue;
            Vec3d head = player.getLerpedPos(tickDelta).add(0, player.getHeight() + 0.42, 0);
            Vec3d rel = head.subtract(eye);
            double z = rel.dotProduct(forward), distance = rel.length();
            if (z < 0.1 || distance > 64) continue;
            double nx = rel.dotProduct(right) / z * f / aspect * Visuals.stretch(), ny = rel.dotProduct(up) / z * f;
            if (Math.abs(nx) > 1.2 || Math.abs(ny) > 1.2) continue;
            TAGS.add(new Tag(player, (float) ((nx + 1) / 2 * gw), (float) ((1 - ny) / 2 * gh), distance));
        }
        TAGS.sort((a, b) -> Double.compare(b.distance(), a.distance())); // nahe zuletzt, also obenauf
    }

    static void draw(DrawContext context) {
        if (!on() || TAGS.isEmpty()) return;
        var settings = Visuals.settings;
        boolean health = settings.on("nametags.health"), items = settings.on("nametags.armor"), ping = settings.on("nametags.ping"), totem = settings.on("nametags.totem");
        var handler = MinecraftClient.getInstance().getNetworkHandler();
        Matrix3x2fStack m = context.getMatrices();
        for (Tag tag : TAGS) {
            PlayerEntity player = tag.player();
            float s = (float) Math.max(0.6, Math.min(1.0, 1.25 - tag.distance() * 0.012));
            String name = player.getDisplayName() == null ? player.getName().getString() : player.getDisplayName().getString();
            String life = null, lag = null;
            int lifeColor = 0, lagColor = 0;
            if (health) {
                float hp = player.getHealth() + player.getAbsorptionAmount(), share = player.getHealth() / Math.max(1, player.getMaxHealth());
                life = hp == Math.round(hp) ? String.valueOf(Math.round(hp)) : String.format(java.util.Locale.ROOT, "%.1f", hp);
                lifeColor = share > 0.6f ? 0x4DFFB5 : share > 0.3f ? 0xFFD23F : 0xFF4D5E;
            }
            if (ping && handler != null) {
                var entry = handler.getPlayerListEntry(player.getUuid());
                if (entry != null) {
                    lag = entry.getLatency() + "ms";
                    lagColor = entry.getLatency() < 80 ? 0x9AA3B2 : entry.getLatency() < 160 ? 0xFFD23F : 0xFF4D5E;
                }
            }
            float w = 4 + 9 + 4 + Ui.boldWidth(name) + (life == null ? 0 : 5 + Ui.boldWidth(life)) + (lag == null ? 0 : 5 + Ui.width(lag)) + 5, h = 15;
            m.pushMatrix();
            m.translate(tag.x(), tag.y());
            m.scale(s, s);
            float x = -w / 2, y = -h;
            boolean pop = totem && Visuals.holdsTotem(player);
            Ui.round(context, x, y + 1, w, h, 7.5f, 0x38000000);                                   // weicher Schatten
            Ui.round(context, x, y, w, h, 7.5f, 0xC00C0E12);                                       // dunkle Pille
            Ui.outline(context, x, y, w, h, 7.5f, pop ? 0x99FFD23F : 0x17FFFFFF);                  // Totem in der Hand: goldener Rand
            var skin = skin(player);
            if (skin != null) PlayerSkinDrawer.draw(context, skin, Math.round(x + 4), Math.round(y + 3), 9);
            float cx = x + 17;
            Ui.bold(context, name, cx, y + 3, 0xFFF2F4F8);
            cx += Ui.boldWidth(name) + 5;
            if (life != null) {
                Ui.bold(context, life, cx, y + 3, 0xFF000000 | lifeColor);
                cx += Ui.boldWidth(life) + 5;
            }
            if (lag != null) Ui.text(context, lag, cx, y + 3, 0xFF000000 | lagColor);
            if (items) items(context, player, y - 2);
            m.popMatrix();
        }
    }

    private static net.minecraft.entity.player.SkinTextures skin(PlayerEntity player) {
        return player instanceof net.minecraft.client.network.AbstractClientPlayerEntity p ? p.getSkin() : null;
    }

    /** Hand, Rüstung, Nebenhand in einer Reihe über der Pille, je 12 Einheiten */
    private static void items(DrawContext context, PlayerEntity player, float bottom) {
        List<ItemStack> stacks = new ArrayList<>();
        if (!player.getMainHandStack().isEmpty()) stacks.add(player.getMainHandStack());
        for (EquipmentSlot slot : ARMOR) if (!player.getEquippedStack(slot).isEmpty()) stacks.add(player.getEquippedStack(slot));
        if (!player.getOffHandStack().isEmpty()) stacks.add(player.getOffHandStack());
        if (stacks.isEmpty()) return;
        Matrix3x2fStack m = context.getMatrices();
        float size = 12, gap = 1, row = stacks.size() * (size + gap) - gap, x = -row / 2;
        for (ItemStack stack : stacks) {
            m.pushMatrix();
            m.translate(x, bottom - size);
            m.scale(size / 16, size / 16);
            context.drawItem(stack, 0, 0);
            m.popMatrix();
            x += size + gap;
        }
    }
}
