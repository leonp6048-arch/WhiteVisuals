package de.whitevisuals;

import com.mojang.blaze3d.systems.RenderSystem;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

/**
 * Hintergründe des Hauptmenüs: eigene Aufnahmen aus dem Spiel mit Shadern (scenes/&lt;name&gt;.jpg, HudGameTest -Pscenes) und das gerechnete Weltall (tools/space.py), die der Shader
 * post/scenery belebt (Kamera, Schnee, Blätter, Blüten, Nordlicht). Geladen wird nur das gewählte Bild, neben dem Zeichnen.
 */
final class Scenery {
    /** Auswahl in mainmenu.background; mbsaturn ist der gezeichnete Planet */
    static final List<String> NAMES = List.of("mbsaturn", "mbspring", "mbsummer", "mbautumn", "mbwinter", "mbaurora", "mbspace", "mbdusk");
    static final Map<String, Ui.Icon> ICONS = Map.of("mbdusk", Ui.Icon.CLOUD, "mbsaturn", Ui.Icon.SATURN, "mbspring", Ui.Icon.BLOSSOM, "mbsummer", Ui.Icon.SUN, "mbautumn", Ui.Icon.LEAF, "mbwinter", Ui.Icon.SNOW, "mbaurora", Ui.Icon.AURORA, "mbspace", Ui.Icon.MOON);
    /** Ton der Ladeleisten, passend zum Bild */
    private static final Map<String, Integer> TINTS = Map.of("mbdusk", 0xFFC79A, "mbspring", 0xFFB7CF, "mbsummer", 0xFFD98A, "mbautumn", 0xFFB070, "mbwinter", 0xCFEAFF, "mbaurora", 0x7DFFCB, "mbspace", 0xA9C8FF);
    private static final PostShader SHADER = new PostShader("scenery");
    private static final int W = 1920, H = 1080;
    private static final Identifier PICTURE = Identifier.of("whitevisuals", "textures/effect/scenery_picture.png");
    private static NativeImageBackedTexture picture;
    private static String shown = "", loading = "", held = ""; // held = Bild, das gerade in der Textur liegt
    private static CompletableFuture<NativeImage> job;
    private static long since;

    private Scenery() {}

    static String chosen() {
        return Visuals.settings == null ? "mbdusk" : Visuals.settings.get("mainmenu.background");
    }

    /** Zeichnet die gewählte Szene; false = Saturn gewählt oder Bild noch nicht da, dann zeichnet der Aufrufer den Planeten */
    static boolean draw(MinecraftClient client, net.minecraft.client.util.memory.ObjectAllocator pool, double seconds, double mouseX, double mouseY) {
        String wanted = chosen();
        if (!NAMES.contains(wanted) || wanted.equals("mbsaturn")) {
            shown = "";
            return false;
        }
        load(client, wanted);
        if (shown.isEmpty()) return false;
        // neues Bild blendet weich ein; beim Wechsel bleibt das alte stehen, bis das neue geladen ist
        float fresh = Math.min(1, (System.currentTimeMillis() - since) / 500f);
        if (!SHADER.params(client, PostShader.share(seconds % 600 / 600), PostShader.share(mouseX), PostShader.share(mouseY), NAMES.indexOf(shown) << 16, PostShader.share(fresh))) return false;
        return SHADER.run(client, pool);
    }

    static int tint() {
        return TINTS.getOrDefault(chosen(), 0xFFFFFF);
    }

    /** Startbildschirm: das gewählte Bild ohne Shader (die sind noch nicht geladen), füllend in fw × fh Bildschirmpixeln und nach unten abgedunkelt */
    static void still(net.minecraft.client.gui.DrawContext context, int fw, int fh, float alpha) {
        String wanted = chosen();
        load(MinecraftClient.getInstance(), wanted);
        if (!shown.equals(wanted)) return;
        float fresh = alpha * Math.min(1, (System.currentTimeMillis() - since) / 500f), zoom = Math.max(fw / (float) W, fh / (float) H);
        int rw = Math.round(fw / zoom), rh = Math.round(fh / zoom);
        context.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, PICTURE, 0, 0, (W - rw) / 2f, (H - rh) / 2f, fw, fh, rw, rh, W, H, Ui.alpha(0xFFFFFF, fresh));
        context.fillGradient(0, 0, fw, fh, Ui.alpha(0, 0.12f * fresh), Ui.alpha(0, 0.55f * fresh));
    }

    private static void load(MinecraftClient client, String wanted) {
        if (picture == null) {
            picture = new NativeImageBackedTexture("nightclient scenery", W, H, false);
            client.getTextureManager().registerTexture(PICTURE, picture);
        }
        if (!wanted.equals(loading)) {
            loading = wanted;
            job = CompletableFuture.supplyAsync(() -> read(wanted));
        }
        if (job == null && held.equals(wanted) && !shown.equals(wanted)) { // zurück von Saturn: Bild liegt noch da
            shown = wanted;
            since = System.currentTimeMillis();
        }
        if (job == null || !job.isDone()) return;
        NativeImage image = job.isCompletedExceptionally() ? null : job.join();
        job = null;
        if (image == null) return; // Bild fehlt: Saturn bleibt
        RenderSystem.assertOnRenderThread();
        picture.setImage(image); // schließt das vorige
        picture.upload();
        shown = held = wanted;
        since = System.currentTimeMillis();
    }

    /** JPEG aus dem Jar: spart gegenüber PNG rund neun Zehntel */
    private static NativeImage read(String name) {
        try (InputStream in = Scenery.class.getResourceAsStream("/assets/whitevisuals/scenes/" + name + ".jpg")) {
            if (in == null) return null;
            BufferedImage source = javax.imageio.ImageIO.read(in);
            NativeImage image = new NativeImage(W, H, false);
            int[] row = new int[W];
            for (int y = 0; y < H; y++) {
                source.getRGB(0, y, W, 1, row, 0, W);
                for (int x = 0; x < W; x++) image.setColorArgb(x, y, row[x] | 0xFF000000);
            }
            return image;
        } catch (java.io.IOException | RuntimeException error) {
            Visuals.error("scenery " + name, error instanceof RuntimeException runtime ? runtime : new RuntimeException(error));
            return null;
        }
    }
}
