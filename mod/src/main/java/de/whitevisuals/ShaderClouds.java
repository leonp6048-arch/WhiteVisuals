package de.whitevisuals;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;

/**
 * „No Sky“ mit Shaderpack: Complementary zeichnet eigene Wolken, die Wolken-Einstellung des Spiels greift dort nicht.
 * Darum setzt No Sky in den Pack-Einstellungen von Iris (shaderpacks/&lt;Pack&gt;.txt) CLOUD_STYLE_DEFINE auf 0 (aus) und lädt
 * die Shader einmal neu. Der vorige Wert liegt in whitevisuals/shader-clouds.txt und kommt beim Ausschalten zurück.
 */
public final class ShaderClouds {
    private ShaderClouds() {}

    private static final String KEY = "CLOUD_STYLE_DEFINE";
    private static Boolean applied;
    private static long checked;

    /** Jeden Tick aufgerufen, prüft höchstens einmal je Sekunde */
    public static void tick(MinecraftClient client) {
        long now = System.currentTimeMillis();
        if (now - checked < 1000 || Visuals.settings == null || !FabricLoader.getInstance().isModLoaded("iris")) return;
        checked = now;
        boolean want = Visuals.noSky("clouds");
        if (applied != null && applied == want) return;
        applied = want;
        try {
            if (write(want) && HandShader.irisPack()) reload();
        } catch (IOException | RuntimeException error) {
            System.out.println("[WhiteVisuals] Shader-Wolken nicht umgestellt: " + error);
        }
    }

    /** true = Datei geändert */
    private static boolean write(boolean off) throws IOException {
        Path game = FabricLoader.getInstance().getGameDir();
        Properties iris = load(game.resolve("config").resolve("iris.properties"));
        String pack = iris.getProperty("shaderPack", "");
        if (!pack.contains("Complementary")) return false; // andere Packs kennen die Einstellung nicht
        Path file = game.resolve("shaderpacks").resolve(pack + ".txt"), backup = game.resolve("whitevisuals").resolve("shader-clouds.txt");
        Properties options = load(file);
        String current = options.getProperty(KEY);
        if (off) {
            if ("0".equals(current)) return false;
            if (!Files.exists(backup)) {
                Files.createDirectories(backup.getParent());
                Files.writeString(backup, current == null ? "" : current);
            }
            options.setProperty(KEY, "0");
        } else {
            if (!Files.exists(backup)) return false; // nie von uns geändert
            String before = Files.readString(backup).trim();
            Files.delete(backup);
            if (before.isEmpty()) options.remove(KEY);
            else options.setProperty(KEY, before);
        }
        try (Writer writer = Files.newBufferedWriter(file)) {
            options.store(writer, null);
        }
        return true;
    }

    private static Properties load(Path file) throws IOException {
        Properties properties = new Properties();
        if (Files.exists(file)) try (Reader reader = Files.newBufferedReader(file)) {
            properties.load(reader);
        }
        return properties;
    }

    /** Iris liest die Pack-Einstellungen neu (wie „Anwenden“ im Shader-Menü) */
    private static void reload() {
        try {
            Class.forName("net.irisshaders.iris.Iris").getMethod("reload").invoke(null);
        } catch (ReflectiveOperationException error) {
            System.out.println("[WhiteVisuals] Iris-Neuladen nicht möglich: " + error);
        }
    }
}
