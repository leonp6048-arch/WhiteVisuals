package de.whitevisuals;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.entity.player.PlayerSkinType;
import net.minecraft.util.AssetInfo;
import net.minecraft.util.Identifier;

/**
 * Eigener Skin aus whitevisuals/skin.png, gewählt im Launcher oder im Hauptmenü (SkinScreen). Aktiv, solange die Datei da ist;
 * ihn sehen du selbst und deine Freunde in Aetheris (OnlineClient lädt ihn nach jeder Änderung hoch). Für alle sichtbar wird er
 * mit einem Microsoft-Konto: upload() trägt ihn über die offizielle Schnittstelle von Mojang ins Konto ein.
 */
public final class Skins {
    static final Identifier ID = Identifier.of("whitevisuals", "dynamic/skin");
    private static AssetInfo.TextureAsset asset;
    private static long stamp = -1, checked;

    private Skins() {}

    static Path file() {
        return FabricLoader.getInstance().getGameDir().resolve("whitevisuals").resolve("skin.png");
    }

    /** Textur des eigenen Skins oder null (Modul aus, keine Datei, kaputte Datei) */
    public static AssetInfo.TextureAsset asset() {
        long now = System.currentTimeMillis();
        if (now - checked > 1000) { // höchstens einmal pro Sekunde auf die Festplatte schauen
            checked = now;
            try {
                long modified = Files.isRegularFile(file()) ? Files.getLastModifiedTime(file()).toMillis() : -1;
                if (modified != stamp) {
                    stamp = modified;
                    slim = null; // der Launcher schreibt Bild und Modell zusammen
                    asset = modified < 0 ? null : load(file());
                }
            } catch (IOException error) {
                asset = null;
            }
        }
        return asset;
    }

    /** Stand der Datei, -1 = kein eigener Skin */
    static long stamp() {
        asset();
        return stamp;
    }

    private static AssetInfo.TextureAsset load(Path path) {
        try (InputStream in = Files.newInputStream(path)) {
            NativeImage image = NativeImage.read(in);
            if (image.getWidth() != 64 || image.getHeight() != 64) {
                image.close();
                return null;
            }
            MinecraftClient.getInstance().getTextureManager().registerTexture(ID, new NativeImageBackedTexture(() -> "whitevisuals skin", image));
            return new AssetInfo.TextureAssetInfo(ID, ID);
        } catch (IOException | RuntimeException error) {
            return null;
        }
    }

    public static PlayerSkinType model() {
        return slim() ? PlayerSkinType.SLIM : PlayerSkinType.WIDE;
    }

    private static Boolean slim;

    /** Schmales Modell (Alex); gespeichert in whitevisuals/skin-model.txt */
    static boolean slim() {
        if (slim == null) {
            try {
                slim = Files.readString(file().resolveSibling("skin-model.txt")).trim().equals("slim");
            } catch (IOException missing) {
                slim = false;
            }
        }
        return slim;
    }

    static void slim(boolean value) {
        slim = value;
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file().resolveSibling("skin-model.txt"), value ? "slim" : "classic");
            if (Files.isRegularFile(file())) Files.setLastModifiedTime(file(), FileTime.fromMillis(System.currentTimeMillis())); // OnlineClient lädt dann auch das Modell hoch
        } catch (IOException ignored) {
            // gilt bis zum Neustart
        }
    }

    /** Konto mit echtem Mojang-Zugang (Microsoft); Offline- und TLauncher-Konten nicht */
    static boolean account() {
        var session = MinecraftClient.getInstance().getSession();
        // Microsoft-Konten haben eine Xbox-Kennung und ein JWT als Zugang; Offline-Konten (TLauncher) nur einen Platzhalter
        String token = session.getAccessToken();
        return token != null && token.length() > 100 && (token.startsWith("eyJ") || session.getXuid().isPresent());
    }

    /**
     * Skin ins Minecraft-Konto übernehmen (offizielle Schnittstelle von Mojang, wie auf minecraft.net): danach sehen ihn alle
     * Spieler auf jedem Server. Läuft im Hintergrund; done bekommt null (gut) oder einen Fehler-Textschlüssel.
     */
    static void upload(java.util.function.Consumer<String> done) {
        if (!account()) {
            done.accept("whitevisuals.skin.offline");
            return;
        }
        String token = MinecraftClient.getInstance().getSession().getAccessToken();
        Thread worker = new Thread(() -> {
            String result;
            try {
                byte[] png = Files.readAllBytes(file());
                String boundary = "aetheris" + System.nanoTime();
                var body = new java.io.ByteArrayOutputStream();
                body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"variant\"\r\n\r\n" + (slim() ? "slim" : "classic") + "\r\n"
                    + "--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"skin.png\"\r\nContent-Type: image/png\r\n\r\n")
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8));
                body.write(png);
                body.write(("\r\n--" + boundary + "--\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
                var request = java.net.http.HttpRequest.newBuilder(java.net.URI.create("https://api.minecraftservices.com/minecraft/profile/skins"))
                    .timeout(java.time.Duration.ofSeconds(20)).header("Authorization", "Bearer " + token)
                    .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                    .POST(java.net.http.HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())).build();
                int status = java.net.http.HttpClient.newHttpClient().send(request, java.net.http.HttpResponse.BodyHandlers.discarding()).statusCode();
                result = status / 100 == 2 ? null : status == 401 ? "whitevisuals.skin.offline" : "whitevisuals.skin.failed";
            } catch (IOException | InterruptedException | RuntimeException error) {
                result = "whitevisuals.skin.failed";
            }
            String outcome = result;
            MinecraftClient.getInstance().execute(() -> done.accept(outcome));
        }, "Aetheris skin upload");
        worker.setDaemon(true);
        worker.start();
    }

    /** Neue Datei übernehmen: muss ein 64×64-PNG sein. Gibt einen Fehler-Textschlüssel zurück oder null */
    static String importFile(Path from) {
        try (InputStream in = Files.newInputStream(from)) {
            NativeImage image = NativeImage.read(in);
            boolean ok = image.getWidth() == 64 && image.getHeight() == 64;
            image.close();
            if (!ok) return "whitevisuals.skin.size";
            Files.createDirectories(file().getParent());
            Files.copy(from, file(), StandardCopyOption.REPLACE_EXISTING);
            checked = 0;
            stamp = -2; // sofort neu laden
            return null;
        } catch (IOException | RuntimeException error) {
            return "whitevisuals.skin.broken";
        }
    }

    static void reset() {
        try {
            Files.deleteIfExists(file());
        } catch (IOException ignored) {
            // bleibt liegen; beim nächsten Start erneut versuchen
        }
        checked = 0;
    }
}
