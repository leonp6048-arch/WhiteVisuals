package nightclient.lite;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;

/** Anschluss an Minecraft 26.3 */
public final class Game implements ClientModInitializer, Platform {
    private static final Identifier LOGO = Identifier.fromNamespaceAndPath("nightclient", "textures/logo.png");
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND};
    private static GuiGraphicsExtractor graphics;
    private final Minecraft client = Minecraft.getInstance();

    @Override
    public void onInitializeClient() {
        Lite.INSTANCE.start(this);
    }

    /** Zeichnet in echten Bildschirmpixeln statt GUI-Einheiten */
    static void pixels(GuiGraphicsExtractor target, Runnable draw) {
        float scale = 1f / Minecraft.getInstance().getWindow().getGuiScale();
        graphics = target;
        target.pose().pushMatrix();
        target.pose().scale(scale, scale);
        draw.run();
        target.pose().popMatrix();
    }

    @Override public int width() { return client.getWindow().getWidth(); }
    @Override public int height() { return client.getWindow().getHeight(); }
    @Override public float gui() { return client.getWindow().getGuiScale(); }
    @Override public void layer() { graphics.nextStratum(); }
    @Override public void fill(int x1, int y1, int x2, int y2, int argb) { graphics.fill(x1, y1, x2, y2, argb); }

    private static Component styled(String text, boolean bold, int size) {
        return Component.literal(text).setStyle(Style.EMPTY.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath("nightclient", (bold ? "b" : "m") + size))));
    }

    @Override public void text(String text, int x, int y, int argb, boolean bold, int size) { graphics.text(client.font, styled(text, bold, size), x, y, argb, false); }
    @Override public int textWidth(String text, boolean bold, int size) { return client.font.width(styled(text, bold, size)); }
    @Override public void logo(int x, int y, int size) { graphics.blit(RenderPipelines.GUI_TEXTURED, LOGO, x, y, 0, 0, size, size, 64, 64, 64, 64); }

    @Override
    public float item(int slot, int x, int y, float scale) {
        var stack = client.player.getItemBySlot(SLOTS[slot]);
        if (stack.isEmpty() || slot == 4 && !stack.isDamageableItem()) return -1;
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(scale, scale);
        graphics.item(stack, 0, 0);
        graphics.pose().popMatrix();
        return stack.isDamageableItem() ? 1 - stack.getDamageValue() / (float) Math.max(1, stack.getMaxDamage()) : 1;
    }

    @Override public boolean inWorld() { return client.player != null && client.gui.screen() == null; }
    @Override public int fps() { return client.getFps(); }

    @Override
    public int ping() {
        var entry = client.getConnection() == null ? null : client.getConnection().getPlayerInfo(client.player.getUUID());
        return entry == null ? 0 : entry.getLatency();
    }

    @Override public String name() { return client.getUser().getName(); }
    @Override public double[] position() { return new double[] {client.player.getX(), client.player.getY(), client.player.getZ()}; }

    @Override
    public boolean pressed(int index) {
        KeyMapping[] keys = {client.options.keyUp, client.options.keyLeft, client.options.keyDown, client.options.keyRight, client.options.keyJump, client.options.keyAttack, client.options.keyUse};
        return keys[index].isDown();
    }

    @Override public String keyName(int code) { return InputConstants.Type.KEYBOARD.getOrCreate(code).getDisplayName().getString().toUpperCase(java.util.Locale.ROOT); }
    @Override public boolean keyDown(int code) { return InputConstants.isKeyDown(code); }
    @Override public String language() { return client.options.languageCode; }
    @Override public java.io.File folder() { return new java.io.File(client.gameDirectory, "config"); }
    @Override public void openMenu() { client.gui.setScreen(new MenuScreen()); }
    @Override public int[] keys() { return new int[] {InputConstants.KEY_RSHIFT, InputConstants.KEY_ESCAPE, InputConstants.KEY_BACKSPACE, InputConstants.KEY_C}; }
}
