package de.whitevisuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

/** 11×1-Textur mit Werten für einen Shader, den das Spiel selbst startet (z. B. den Umriss-Shader) */
final class NativeParams {
    private final NativeImageBackedTexture texture;

    NativeParams(MinecraftClient client, String name) {
        texture = new NativeImageBackedTexture("whitevisuals " + name, 11, 1, true);
        client.getTextureManager().registerTexture(Identifier.of("whitevisuals", "textures/effect/" + name + "_params.png"), texture);
    }

    void set(int... values) {
        for (int i = 0; i < values.length; i++) texture.getImage().setColorArgb(i, 0, 0xFF000000 | values[i]);
        texture.upload();
    }
}
