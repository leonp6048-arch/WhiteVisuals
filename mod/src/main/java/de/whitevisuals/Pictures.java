package de.whitevisuals;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

/**
 * Bilder über dem Kopf: eingebaute Motive (textures/picture) und eigene PNGs aus .minecraft/whitevisuals/pictures
 * („custom“ nimmt das erste Bild dort, alphabetisch). Eigene Bilder werden höchstens alle 3 s neu gesucht.
 */
final class Pictures {
    static final String[] BUILTIN = {"heart", "star", "crown", "ghost", "flame", "moon"};
    private static final Map<String, Identifier> LOADED = new HashMap<>();
    private static Identifier custom;
    private static long customChecked;
    private static String customFile = "";

    private Pictures() {}

    static Path folder() {
        return FabricLoader.getInstance().getGameDir().resolve("whitevisuals").resolve("pictures");
    }

    static Identifier texture(String name) {
        if (!name.equals("custom")) return Identifier.of("whitevisuals", "textures/picture/" + name + ".png");
        long now = System.currentTimeMillis();
        if (now - customChecked < 3000) return custom;
        customChecked = now;
        try {
            Files.createDirectories(folder());
            Path first;
            try (var files = Files.list(folder())) {
                first = files.filter(p -> p.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".png")).sorted().findFirst().orElse(null);
            }
            if (first == null) return custom = null;
            String key = first.getFileName() + ":" + Files.getLastModifiedTime(first).toMillis();
            if (key.equals(customFile)) return custom;
            customFile = key;
            if (Files.size(first) > 4 * 1024 * 1024) return custom = null; // kein Riesenbild in den Speicher
            NativeImage image;
            try (InputStream in = Files.newInputStream(first)) {
                image = NativeImage.read(in);
            }
            Identifier id = Identifier.of("whitevisuals", "textures/picture/custom_" + Integer.toHexString(key.hashCode()) + ".png");
            MinecraftClient.getInstance().getTextureManager().registerTexture(id, new NativeImageBackedTexture(() -> "whitevisuals picture", image));
            Identifier old = LOADED.put("custom", id);
            if (old != null) MinecraftClient.getInstance().getTextureManager().destroyTexture(old);
            return custom = id;
        } catch (Exception error) { // kaputtes Bild: einfach keins zeigen
            return custom = null;
        }
    }
}
