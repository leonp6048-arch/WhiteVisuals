package de.whitevisuals;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.entity.player.PlayerSkinType;
import net.minecraft.util.AssetInfo;
import net.minecraft.util.Identifier;

/**
 * Eigener Skin aus whitevisuals/skin.png (Modul „skin“). Nur bei dir sichtbar, wie der Umhang:
 * für alle anderen bleibt dein Konto-Skin (den ändert man auf minecraft.net).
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
        if (Visuals.settings == null || !Visuals.settings.enabled("skin")) return null;
        long now = System.currentTimeMillis();
        if (now - checked > 1000) { // höchstens einmal pro Sekunde auf die Festplatte schauen
            checked = now;
            try {
                long modified = Files.isRegularFile(file()) ? Files.getLastModifiedTime(file()).toMillis() : -1;
                if (modified != stamp) {
                    stamp = modified;
                    asset = modified < 0 ? null : load(file());
                }
            } catch (IOException error) {
                asset = null;
            }
        }
        return asset;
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
        return Visuals.settings.get("skin.model").equals("slim") ? PlayerSkinType.SLIM : PlayerSkinType.WIDE;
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
            // bleibt, Modul wird trotzdem ausgeschaltet
        }
        checked = 0;
    }
}
