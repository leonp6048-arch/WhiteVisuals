package de.whitevisuals;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.entity.player.PlayerSkinType;
import net.minecraft.util.AssetInfo;
import net.minecraft.util.Identifier;

/**
 * Eigener Skin aus whitevisuals/skin.png, gewählt im Launcher. Aktiv, solange die Datei da ist;
 * ihn sehen du selbst und deine Freunde in Aetheris (OnlineClient lädt ihn nach jeder Änderung hoch).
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
}
