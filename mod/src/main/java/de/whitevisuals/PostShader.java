package de.whitevisuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.PostEffectProcessor;
import net.minecraft.client.render.DefaultFramebufferSet;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.memory.ObjectAllocator;
import net.minecraft.util.Identifier;

/**
 * Ein Bildschirm-Shader aus post_effect/&lt;name&gt;.json. Werte gehen als Parametertextur an den Shader,
 * weil Post-Effekte zur Laufzeit keine veränderbaren Uniforms haben.
 */
final class PostShader {
    private final String name;
    private NativeImageBackedTexture params;
    private boolean broken;
    /** Zuletzt hochgeladene Werte: Hochladen in eine Textur, die die Grafikkarte gerade liest, lässt das Bild stocken */
    private int[] sent;

    private final Identifier id;

    PostShader(String name) {
        this.name = name;
        this.id = Identifier.of("whitevisuals", name);
    }

    /** values: Werte als 0xRRGGBB */
    void render(MinecraftClient client, ObjectAllocator pool, int... values) {
        if (params(client, values)) run(client, pool);
    }

    /** Nur die Werte hochladen (für eine gemeinsame Kette, die sie liest); false, wenn der Shader abgeschaltet ist */
    boolean params(MinecraftClient client, int... values) {
        if (broken) return false;
        try {
            if (params == null) {
                params = new NativeImageBackedTexture("whitevisuals " + name, Math.max(8, values.length), 1, true);
                client.getTextureManager().registerTexture(Identifier.of("whitevisuals", "textures/effect/" + name + "_params.png"), params);
            }
            if (java.util.Arrays.equals(sent, values)) return true;
            NativeImage image = params.getImage();
            for (int i = 0; i < values.length; i++) image.setColorArgb(i, 0, 0xFF000000 | values[i]);
            params.upload();
            sent = values.clone();
            return true;
        } catch (RuntimeException error) {
            fail(error);
            return false;
        }
    }

    /** Die Kette post_effect/<name>.json über das Bild legen */
    boolean run(MinecraftClient client, ObjectAllocator pool) {
        if (broken) return false;
        try {
            // Fehler beim Laden (z. B. durch fremde Shaderpakete) liefert null
            PostEffectProcessor effect = client.getShaderLoader().loadPostEffect(id, DefaultFramebufferSet.MAIN_ONLY);
            if (effect == null) return false;
            effect.render(client.getFramebuffer(), pool);
            return true;
        } catch (RuntimeException error) {
            fail(error);
            return false;
        }
    }

    private void fail(RuntimeException error) {
        Visuals.error("shader " + name, error);
        broken = true; // Lieber ohne Effekt als ein Absturz
        System.err.println("WhiteVisuals: Shader „" + name + "“ abgeschaltet: " + error);
    }


    private static final boolean FROZEN = Boolean.getBoolean("wv.freeze");

    /** Uhr der Shader-Animationen als Anteil einer Minute; im Bildvergleich angehalten */
    static int clock() {
        return share(FROZEN ? 0.25 : (System.currentTimeMillis() % 60_000L) / 60_000.0);
    }

    /** Anteil 0..1 als 16-Bit-Wert: rot = oberes, grün = unteres Byte */
    static int share(double value) {
        int fixed = (int) Math.round(Math.max(0, Math.min(1, value)) * 65535);
        return ((fixed >> 8) << 16) | ((fixed & 255) << 8);
    }

    /** Sekunden für ruhige Bewegungen, beginnt jede Stunde neu */
    static float seconds() {
        return FROZEN ? 15 : (System.currentTimeMillis() % 3_600_000L) / 1000f;
    }

    /** Platz für size Zahlen; die ersten 16 sind die Umkehrung der Blickmatrix (exact.glsl) */
    static float[] view(int size) {
        float[] values = new float[size];
        Tags.unview().get(values);
        return values;
    }

    static void color(float[] values, int at, int rgb) {
        for (int i = 0; i < 3; i++) values[at + i] = ((rgb >> (16 - 8 * i)) & 255) / 255f;
    }

    /** Kommazahlen bitgenau als Werte der Parametertextur, zwei je Zahl (exact.glsl liest sie) */
    static int[] exact(float... values) {
        int[] out = new int[values.length * 2];
        for (int i = 0; i < values.length; i++) {
            int bits = Float.floatToIntBits(values[i]);
            out[i * 2] = (bits >>> 16) << 8;
            out[i * 2 + 1] = (bits & 0xFFFF) << 8;
        }
        return out;
    }

    static int byteOf(float value) {
        return Math.round(Math.max(0, Math.min(1, value)) * 255);
    }
}
