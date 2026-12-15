package nightclient.lite;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.text.LiteralText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

/** Anschluss an Minecraft 1.16.5 */
public final class Game implements ClientModInitializer, Platform {
    private static final Identifier LOGO = new Identifier("nightclient", "textures/logo.png");
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND};
    private final MinecraftClient client = MinecraftClient.getInstance();
    private final MatrixStack matrices = new MatrixStack();
    private boolean smooth;

    @Override
    public void onInitializeClient() {
        Lite.INSTANCE.start(this);
    }

    /** Zeichnet in echten Bildschirmpixeln statt GUI-Einheiten */
    static void pixels(Runnable draw) {
        float scale = 1 / (float) MinecraftClient.getInstance().getWindow().getScaleFactor();
        RenderSystem.pushMatrix();
        RenderSystem.scalef(scale, scale, 1);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        draw.run();
        RenderSystem.popMatrix();
        RenderSystem.enableBlend();
    }

    @Override public int width() { return client.getWindow().getFramebufferWidth(); }
    @Override public int height() { return client.getWindow().getFramebufferHeight(); }
    @Override public float gui() { return (float) client.getWindow().getScaleFactor(); }
    @Override public void layer() {}
    @Override public void fill(int x1, int y1, int x2, int y2, int argb) { DrawableHelper.fill(matrices, x1, y1, x2, y2, argb); }

    private static Text styled(String text, boolean bold, int size) {
        return new LiteralText(text).setStyle(Style.EMPTY.withFont(new Identifier("nightclient", (bold ? "b" : "m") + size)));
    }

    @Override public void text(String text, int x, int y, int argb, boolean bold, int size) { client.textRenderer.draw(matrices, styled(text, bold, size), x, y, argb); }
    @Override public int textWidth(String text, boolean bold, int size) { return client.textRenderer.getWidth(styled(text, bold, size)); }

    @Override
    public void logo(int x, int y, int size) {
        client.getTextureManager().bindTexture(LOGO);
        if (!smooth) {
            client.getTextureManager().getTexture(LOGO).setFilter(true, false);
            smooth = true;
        }
        RenderSystem.enableBlend();
        RenderSystem.color4f(1, 1, 1, 1);
        DrawableHelper.drawTexture(matrices, x, y, size, size, 0, 0, 64, 64, 64, 64);
    }

    @Override
    public float item(int slot, int x, int y, float scale) {
        ItemStack stack = client.player.getEquippedStack(SLOTS[slot]);
        if (stack.isEmpty() || slot == 4 && !stack.isDamageable()) return -1;
        RenderSystem.pushMatrix();
        RenderSystem.translatef(x, y, 0);
        RenderSystem.scalef(scale, scale, 1);
        client.getItemRenderer().renderInGuiWithOverrides(stack, 0, 0);
        RenderSystem.popMatrix();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        return stack.isDamageable() ? 1 - stack.getDamage() / (float) Math.max(1, stack.getMaxDamage()) : 1;
    }

    @Override public boolean inWorld() { return client.player != null && client.currentScreen == null; }
    @Override public int fps() { return Integer.parseInt(client.fpsDebugString.isEmpty() ? "0" : client.fpsDebugString.split(" ")[0]); }

    @Override
    public int ping() {
        PlayerListEntry entry = client.getNetworkHandler() == null ? null : client.getNetworkHandler().getPlayerListEntry(client.player.getUuid());
        return entry == null ? 0 : entry.getLatency();
    }

    @Override public String name() { return client.getSession().getUsername(); }
    @Override public double[] position() { return new double[] {client.player.getX(), client.player.getY(), client.player.getZ()}; }

    @Override
    public boolean pressed(int index) {
        KeyBinding[] keys = {client.options.keyForward, client.options.keyLeft, client.options.keyBack, client.options.keyRight, client.options.keyJump, client.options.keyAttack, client.options.keyUse};
        return keys[index].isPressed();
    }

    @Override public String keyName(int code) { return InputUtil.Type.KEYSYM.createFromCode(code).getLocalizedText().getString().toUpperCase(java.util.Locale.ROOT); }
    @Override public boolean keyDown(int code) { return InputUtil.isKeyPressed(client.getWindow().getHandle(), code); }
    @Override public String language() { return client.options.language; }
    @Override public java.io.File folder() { return new java.io.File(client.runDirectory, "config"); }
    @Override public void openMenu() { client.openScreen(new MenuScreen()); }
    @Override public int[] keys() { return new int[] {GLFW.GLFW_KEY_RIGHT_SHIFT, GLFW.GLFW_KEY_ESCAPE, GLFW.GLFW_KEY_BACKSPACE, GLFW.GLFW_KEY_C}; }
}
