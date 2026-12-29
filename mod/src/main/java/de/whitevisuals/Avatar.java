package de.whitevisuals;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

/** Rundes Bild des Kontos: whitevisuals/avatar.png (der Launcher legt es ab), sonst der Kopf des Skins. Genau in der gezeigten Pixelgröße berechnet, damit es scharf ist. */
final class Avatar {
    private static final Identifier ID = Identifier.of("whitevisuals", "dynamic/avatar");
    private static final int SAMPLES = 5;
    private static String shown = "";
    private static long stamp = -1, checked;

    private Avatar() {}

    /** Bild als Farben mit Kantenlänge side; der Ausschnitt beginnt oben links */
    private record Source(int[] pixels, int side) {}

    private static Path file() {
        return FabricLoader.getInstance().getGameDir().resolve("whitevisuals").resolve("avatar.png");
    }

    static void draw(DrawContext context, MinecraftClient client, float x, float y, float size) {
        long now = System.currentTimeMillis();
        if (now - checked > 1000) { // der Launcher kann es während des Spiels ändern
            checked = now;
            stamp = Files.isRegularFile(file()) ? file().toFile().lastModified() : -1;
        }
        var skin = client.player != null ? client.player.getSkin() : client.getSkinProvider().supplySkinTextures(client.getGameProfile(), false).get();
        Identifier texture = client.player == null && Skins.asset() != null ? Skins.ID : skin.body().texturePath();
        int px = Math.max(8, Math.min(256, Ui.pixels(context, size)));
        String wanted = px + "|" + stamp + "|" + texture + "|" + Skins.stamp();
        if (!wanted.equals(shown)) {
            shown = wanted;
            Source source = stamp < 0 ? null : picture();
            if (source == null) source = head(client, texture);
            client.getTextureManager().registerTexture(ID, new NativeImageBackedTexture(() -> "whitevisuals avatar", round(source, px)));
        }
        Ui.picture(context, ID, x, y, size, px);
    }

    private static Source picture() {
        try (InputStream in = Files.newInputStream(file()); NativeImage image = NativeImage.read(in)) {
            int side = Math.min(image.getWidth(), image.getHeight());
            return cut(image, (image.getWidth() - side) / 2, (image.getHeight() - side) / 2, side);
        } catch (IOException | RuntimeException broken) {
            return null; // kaputte Datei: Skin
        }
    }

    /** Gesicht (8 × 8) samt Hutebene darüber */
    private static Source head(MinecraftClient client, Identifier texture) {
        NativeImage image = client.getTextureManager().getTexture(texture) instanceof NativeImageBackedTexture dynamic ? dynamic.getImage() : null;
        if (image != null) return face(image);
        try (InputStream in = client.getResourceManager().open(texture); NativeImage read = NativeImage.read(in)) {
            return face(read);
        } catch (IOException | RuntimeException missing) {
            return new Source(new int[] {0xFFC9CCD6}, 1);
        }
    }

    private static Source face(NativeImage skin) {
        int k = skin.getWidth() / 64;
        Source face = cut(skin, 8 * k, 8 * k, 8 * k), hat = cut(skin, 40 * k, 8 * k, 8 * k);
        for (int i = 0; i < face.pixels.length; i++) if (hat.pixels[i] >>> 24 > 127) face.pixels[i] = hat.pixels[i];
        return face;
    }

    private static Source cut(NativeImage image, int x, int y, int side) {
        int[] pixels = new int[side * side];
        for (int i = 0; i < pixels.length; i++) pixels[i] = image.getColorArgb(x + i % side, y + i / side);
        return new Source(pixels, side);
    }

    /** Auf px × px verkleinert oder vergrößert und rund ausgeschnitten; jeder Bildpunkt ist das Mittel vieler Proben */
    private static NativeImage round(Source source, int px) {
        NativeImage out = new NativeImage(px, px, false);
        int n = Math.max(SAMPLES, source.side / px + 1);
        for (int y = 0; y < px; y++) for (int x = 0; x < px; x++) {
            float r = 0, g = 0, b = 0, a = 0;
            for (int s = 0; s < n * n; s++) {
                float u = (x + (s % n + 0.5f) / n) / px, v = (y + (s / n + 0.5f) / n) / px;
                if ((u - 0.5f) * (u - 0.5f) + (v - 0.5f) * (v - 0.5f) > 0.25f) continue;
                int c = source.pixels[Math.min(source.side - 1, (int) (v * source.side)) * source.side + Math.min(source.side - 1, (int) (u * source.side))];
                float w = (c >>> 24) / 255f;
                r += (c >> 16 & 255) * w;
                g += (c >> 8 & 255) * w;
                b += (c & 255) * w;
                a += w;
            }
            out.setColorArgb(x, y, a == 0 ? 0 : Math.round(a / (n * n) * 255) << 24 | Math.round(r / a) << 16 | Math.round(g / a) << 8 | Math.round(b / a));
        }
        return out;
    }
}
