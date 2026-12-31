package de.whitevisuals;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

/**
 * Bilder über dem Kopf: eingebaute Motive (textures/picture) und eigene PNGs aus .minecraft/whitevisuals/pictures
 * („ownpng“ nimmt das neueste dort; laden per Knopf im Menü oder durch Hineinziehen). Eigene Bilder werden höchstens alle 3 s neu gesucht.
 */
final class Pictures {
    private static final int MAX_BYTES = 4 * 1024 * 1024, MAX_SIDE = 4096;
    private static final Map<String, Identifier> LOADED = new HashMap<>();
    private static Identifier custom;
    private static long customChecked;
    private static String customFile = "";
    private static float customAspect = 1;

    private Pictures() {}

    static Path folder() {
        return FabricLoader.getInstance().getGameDir().resolve("whitevisuals").resolve("pictures");
    }

    /** Breite durch Höhe */
    static float aspect(String name) {
        return name.equals("ownpng") ? customAspect : 1;
    }

    /** Liest ein PNG; wirft bei allem, was keins ist oder zu groß wird. Die Maße stehen im Kopf der Datei und werden vor dem Entpacken geprüft. */
    private static NativeImage read(Path file) throws IOException {
        if (Files.size(file) > MAX_BYTES) throw new IOException("too large");
        byte[] bytes = Files.readAllBytes(file);
        if (bytes.length < 24) throw new IOException("no png");
        ByteBuffer head = ByteBuffer.wrap(bytes);
        int w = head.getInt(16), h = head.getInt(20);
        if (head.getLong(0) != 0x89504E470D0A1A0AL || w < 1 || h < 1 || w > MAX_SIDE || h > MAX_SIDE) throw new IOException("no png");
        return NativeImage.read(bytes);
    }

    /** Kopiert ein PNG in den Bilderordner, ohne dort etwas zu überschreiben; es ist dann das neueste und wird gezeigt */
    static boolean load(Path from) {
        try {
            read(from).close();
            Files.createDirectories(folder());
            String name = from.getFileName().toString().replaceFirst("(?i)\\.png$", "");
            Path to = folder().resolve(name + ".png");
            if (!from.toAbsolutePath().normalize().equals(to.toAbsolutePath().normalize())) {
                for (int i = 2; Files.exists(to); i++) to = folder().resolve(name + " " + i + ".png");
                Files.copy(from, to);
            }
            Files.setLastModifiedTime(to, FileTime.fromMillis(System.currentTimeMillis()));
            customChecked = 0;
            return true;
        } catch (IOException | RuntimeException error) {
            return false;
        }
    }

    static Identifier texture(String name) {
        if (!name.equals("ownpng")) return Identifier.of("whitevisuals", "textures/picture/" + name + ".png");
        long now = System.currentTimeMillis();
        if (now - customChecked < 3000) return custom;
        customChecked = now;
        try {
            Files.createDirectories(folder());
            Path newest;
            try (var files = Files.list(folder())) {
                newest = files.filter(p -> p.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".png")).max(Comparator.comparingLong(p -> p.toFile().lastModified())).orElse(null);
            }
            if (newest == null) return custom = null;
            String key = newest.getFileName() + ":" + Files.getLastModifiedTime(newest).toMillis();
            if (key.equals(customFile)) return custom;
            customFile = key;
            NativeImage image = read(newest);
            customAspect = (float) image.getWidth() / image.getHeight();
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
