package de.whitevisuals;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.ScreenRect;
import net.minecraft.client.gui.render.state.SimpleGuiElementRenderState;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.texture.TextureSetup;
import net.minecraft.util.Identifier;
import org.joml.Matrix3x2f;

/**
 * Vierecke mit freien Ecken im GUI (die Spiel-API kennt nur Rechtecke): für die Welt-Cosmetics in der Vorschau.
 * Ecken: je 7 Werte x, y (GUI), Tiefe, rgb, alpha, u, v; die Textur ist die Leucht-Textur der Welt-Effekte.
 */
record FlatQuads(float[] corners, int from, int to, float alpha, ScreenRect scissorArea, ScreenRect bounds, Identifier texture) implements SimpleGuiElementRenderState {
    private static final Identifier GLOW = Identifier.of("whitevisuals", "textures/effect/glow.png");
    private static final Matrix3x2f IDENTITY = new Matrix3x2f();

    /** Vierecke [from, to) (Vielfache von 28) in die Zeichenliste; innerhalb von clip */
    static void add(DrawContext context, float[] corners, int from, int to, float alpha, ScreenRect clip) {
        add(context, corners, from, to, alpha, clip, GLOW);
    }

    /** Wie oben, mit eigener Textur (u, v über die ganze Textur, z. B. die Pfeil-Flosse am Fadenkreuz) */
    static void add(DrawContext context, float[] corners, int from, int to, float alpha, ScreenRect clip, Identifier texture) {
        if (to <= from || alpha < 0.01f) return;
        ((de.whitevisuals.mixin.DrawContextAccessor) context).whitevisuals$state().addSimpleElement(new FlatQuads(corners, from, to, alpha, clip, clip, texture));
    }

    @Override
    public void setupVertices(VertexConsumer consumer) {
        for (int q = from; q < to; q += 28) {
            // gleiche Drehrichtung für alle Vierecke, falls die Rückseite weggeschnitten wird
            float area = 0;
            for (int k = 0; k < 4; k++) {
                int a = q + k * 7, b = q + (k + 1) % 4 * 7;
                area += corners[a] * corners[b + 1] - corners[b] * corners[a + 1];
            }
            for (int k = 0; k < 4; k++) {
                int i = q + (area <= 0 ? k : 3 - k) * 7, rgb = Float.floatToRawIntBits(corners[i + 3]);
                int a = Math.round(Math.max(0, Math.min(1, corners[i + 4] * alpha)) * 255);
                consumer.vertex(IDENTITY, corners[i], corners[i + 1]).texture(corners[i + 5], corners[i + 6]).color(a << 24 | rgb & 0xFFFFFF);
            }
        }
    }

    @Override
    public RenderPipeline pipeline() {
        return RenderPipelines.GUI_TEXTURED;
    }

    @Override
    public TextureSetup textureSetup() {
        var image = MinecraftClient.getInstance().getTextureManager().getTexture(texture);
        return TextureSetup.of(image.getGlTextureView(), image.getSampler());
    }
}
