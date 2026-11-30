package de.whitevisuals;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

/**
 * Vor dem Spielstart: Complementary Reimagined in shaderpacks/ ablegen (von Modrinth, mit Prüfsumme) und einmalig in Iris
 * einschalten. Nur wenn Iris installiert ist (Launcher oder Modpack laden Sodium und Iris von Modrinth; sie stecken nicht
 * in der Mod). Hat der Launcher die Shader schon eingerichtet, legt er die Marke an und hier passiert nichts.
 */
public final class ShaderSetup implements PreLaunchEntrypoint {
    static final String PACK = "ComplementaryReimagined_r5.10.zip";
    private static final String URL = "https://cdn.modrinth.com/data/HVnmMxH1/versions/RKfUB9VC/ComplementaryReimagined_r5.10.zip";
    private static final String SHA512 = "edced01fb330af215ac73b8d9d31011565089f971f87145b87f413f40ee2128b48970aed26f8e5e879899647ec847b3eefca64bfc013aabbcf25275a207f663d";

    @Override
    public void onPreLaunch() {
        if (!FabricLoader.getInstance().isModLoaded("iris")) return;
        Path game = FabricLoader.getInstance().getGameDir();
        Path marker = game.resolve("whitevisuals").resolve("shaders-ready");
        if (Files.exists(marker)) return; // nur beim ersten Start; danach entscheidet der Spieler im Iris-Menü (Taste O)
        try {
            Path pack = game.resolve("shaderpacks").resolve(PACK);
            if (!valid(pack)) download(pack);
            enable(game.resolve("config").resolve("iris.properties"));
            Files.createDirectories(marker.getParent());
            Files.writeString(marker, PACK);
        } catch (Exception error) {
            // Ohne Internet startet das Spiel trotzdem; beim nächsten Start wird es erneut versucht
            System.err.println("WhiteVisuals: Shaderpack nicht eingerichtet: " + error);
        }
    }

    static boolean valid(Path file) {
        try {
            return Files.isRegularFile(file) && sha512(Files.readAllBytes(file)).equals(SHA512);
        } catch (IOException error) {
            return false;
        }
    }

    static String sha512(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-512").digest(data));
        } catch (java.security.NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }

    private static void download(Path target) throws IOException, InterruptedException {
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build();
        HttpRequest request = HttpRequest.newBuilder(URI.create(URL)).timeout(Duration.ofSeconds(20)).header("User-Agent", "whitevisuals-mod").build();
        byte[] data = client.send(request, HttpResponse.BodyHandlers.ofByteArray()).body();
        if (!sha512(data).equals(SHA512)) throw new IOException("Prüfsumme passt nicht");
        Files.createDirectories(target.getParent());
        Path temp = target.resolveSibling(target.getFileName() + ".tmp");
        Files.write(temp, data);
        Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
    }

    /** Schaltet das Pack ein, wenn noch keins gewählt ist; eine bewusst gewählte andere Wahl bleibt */
    static void enable(Path config) throws IOException {
        Properties properties = new Properties();
        if (Files.exists(config)) {
            try (Reader reader = Files.newBufferedReader(config)) {
                properties.load(reader);
            }
        }
        String chosen = properties.getProperty("shaderPack", "").trim();
        if (!chosen.isEmpty()) return;
        properties.setProperty("shaderPack", PACK);
        properties.setProperty("enableShaders", "true");
        Files.createDirectories(config.getParent());
        try (Writer writer = Files.newBufferedWriter(config)) {
            properties.store(writer, "Iris (WhiteVisuals hat Complementary Reimagined eingeschaltet)");
        }
    }
}
