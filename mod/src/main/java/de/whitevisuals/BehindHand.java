package de.whitevisuals;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.util.Identifier;

/**
 * Bild der Welt kurz bevor die Ego-Hand gezeichnet wird. Der Glas-Hand-Shader liest es, damit man durch die Hand
 * hindurchsieht. Liegt als Textur whitevisuals:hand_behind beim Spiel, damit der Post-Effekt es laden kann.
 */
final class BehindHand extends AbstractTexture {
    private static final Identifier ID = Identifier.of("whitevisuals", "textures/effect/hand_behind.png");
    private static BehindHand instance;

    private BehindHand() {}

    /** Muss existieren, bevor der Hand-Shader zum ersten Mal geladen wird */
    static void ensure(MinecraftClient client) {
        if (instance != null) return;
        instance = new BehindHand();
        instance.resize(1, 1, client.getFramebuffer().getColorAttachment());
        client.getTextureManager().registerTexture(ID, instance);
    }

    /** Welt ohne Hand kopieren (eine schnelle Kopie auf der Grafikkarte) */
    static void capture(MinecraftClient client) {
        ensure(client);
        GpuTexture source = client.getFramebuffer().getColorAttachment();
        int width = source.getWidth(0), height = source.getHeight(0);
        if (instance.glTexture.getWidth(0) != width || instance.glTexture.getHeight(0) != height) instance.resize(width, height, source);
        RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(source, instance.glTexture, 0, 0, 0, 0, 0, width, height);
    }

    private void resize(int width, int height, GpuTexture like) {
        if (glTextureView != null) glTextureView.close();
        if (glTexture != null) glTexture.close();
        var device = RenderSystem.getDevice();
        glTexture = device.createTexture("whitevisuals hand_behind", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, like.getFormat(), width, height, 1, 1);
        glTextureView = device.createTextureView(glTexture);
    }
}
