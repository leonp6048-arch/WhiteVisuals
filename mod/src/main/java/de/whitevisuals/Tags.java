package de.whitevisuals;

import org.joml.Matrix4f;
import org.joml.Vector4f;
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
public final class Tags {
    private Tags() {
    }

    private record Tag(PlayerEntity player, float x, float y, double distance) {
    }

    private static final List<Tag> TAGS = new ArrayList<>();
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    static boolean on() {
        return Visuals.settings != null && Visuals.settings.enabled("nametags");
    }

    private static final Matrix4f VIEW_PROJECTION = new Matrix4f();
    private static boolean ready;

    // Copy the actual frame transform, including view bobbing, damage tilt and zoom.
    public static void beginFrame(Matrix4f view, Matrix4f projection) {
        TAGS.clear();
        ready = on();
        if (ready) VIEW_PROJECTION.set(projection).mul(view);
    }

    static void collect() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!ready || client.world == null || client.player == null) return;
        ready = false;
        Vec3d eye = client.gameRenderer.getCamera().getCameraPos();
        float tickDelta = client.getRenderTickCounter().getTickProgress(false);
        Vector4f clip = new Vector4f();
        for (PlayerEntity player : client.world.getPlayers()) {
            if (player == client.player || player.isRemoved() || player.isSneaking() || player.isSpectator()) continue;
            Vec3d pos = player.getLerpedPos(tickDelta);
            double x = pos.x - eye.x, y = pos.y + player.getHeight() + 0.24 - eye.y, z = pos.z - eye.z;
            double distanceSq = x*x + y*y + z*z;
            if (distanceSq > 64*64) continue;
            VIEW_PROJECTION.transform(clip.set((float)x, (float)y, (float)z, 1));
            if (!clip.isFinite() || clip.w <= 0.05f || Math.abs(clip.x) > clip.w || Math.abs(clip.y) > clip.w) continue;
            if (player.isInvisibleTo(client.player)) continue;
            TAGS.add(new Tag(player, (1 + clip.x / clip.w) * 0.5f, (1 - clip.y / clip.w) * 0.5f, Math.sqrt(distanceSq)));
        }
        TAGS.sort((a, b) -> Double.compare(b.distance(), a.distance())); // nahe zuletzt, also obenauf
    }

    static void draw(DrawContext context, float hudScale) {
        if (!on() || TAGS.isEmpty()) return;
        var settings = Visuals.settings;
        boolean health = settings.on("nametags.health"), items = settings.on("nametags.armor"), ping = settings.on("nametags.ping"), totem = settings.on("nametags.totem");
        var handler = MinecraftClient.getInstance().getNetworkHandler();
        Matrix3x2fStack m = context.getMatrices();
        float width = context.getScaledWindowWidth() / hudScale;
        float height = context.getScaledWindowHeight() / hudScale;
        List<ItemStack> equipment = items ? new ArrayList<>(6) : null;
        for (Tag tag : TAGS) {
            PlayerEntity player = tag.player();
            float s = (float) Math.max(0.6, Math.min(1.0, 1.25 - tag.distance() * 0.012));
            var display = player.getDisplayName();
            String name = (display == null ? player.getName() : display).getString();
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
            m.translate(tag.x() * width, tag.y() * height);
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
            if (items) items(context, player, y - 2, equipment);
            m.popMatrix();
        }
        TAGS.clear();
    }

    private static net.minecraft.entity.player.SkinTextures skin(PlayerEntity player) {
        return player instanceof net.minecraft.client.network.AbstractClientPlayerEntity p ? p.getSkin() : null;
    }

    /** Hand, Rüstung, Nebenhand in einer Reihe über der Pille, je 12 Einheiten */
    private static void items(DrawContext context, PlayerEntity player, float bottom, List<ItemStack> stacks) {
        stacks.clear();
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
