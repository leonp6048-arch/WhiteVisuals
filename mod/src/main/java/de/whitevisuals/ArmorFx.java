package de.whitevisuals;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.Model;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.TextureTransform;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.command.RenderCommandQueue;
import net.minecraft.client.render.entity.equipment.EquipmentModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

/**
 * Rüstungs-Effekte (Modul „armorfx“, ArmorFxMixin) für den eigenen Spieler und auf Wunsch alle anderen: Tönung der Rüstung
 * und eine leuchtende zweite Schicht auf derselben Form. Stile: glow (die Rüstung atmet in der Farbe), energy (Plasma
 * wie beim geladenen Creeper), glint (farbiger Verzauberungs-Glanz), shimmer (ein Lichtstreif wandert darüber), wave (Wellenbänder).
 * Je Rüstungsteil genau ein zusätzlicher Durchgang auf der vorhandenen Geometrie: kein eigenes Modell, kein eigener Shader, kein Tick.
 */
public final class ArmorFx {
    private ArmorFx() {}

    /** Diese Rüstung bekommt Effekte: Modul an, Rüstung am Körper (nicht Elytra, Pferd …), Spieler passt zu „wer“ */
    public static boolean applies(EquipmentModel.LayerType type, Object state) {
        if (!Visuals.on("armorfx") || type != EquipmentModel.LayerType.HUMANOID && type != EquipmentModel.LayerType.HUMANOID_LEGGINGS) return false;
        if (!(state instanceof PlayerEntityRenderState player)) return false;
        var self = MinecraftClient.getInstance().player;
        return Visuals.settings.get("armorfx.who").equals("players") || self != null && player.id == self.getId();
    }

    /**
     * Grundfarbe der Rüstung, zur Tönung hin gemischt (0 % = unverändert). Mit Shaderpack ersetzt Iris jeden eigenen Shader und eine
     * zweite Schicht wird verfälscht; dort trägt die Farbe der Rüstung selbst den Effekt: sie fließt im Takt des Stils zur Effektfarbe.
     */
    public static int tint(int argb) {
        var s = Visuals.settings;
        int rgb = argb & 0xFFFFFF;
        float k = s.number("armorfx.tintstrength") / 100f;
        if (k > 0) rgb = Ui.mix(rgb, mul(rgb, s.color("armorfx.tint")), k);
        if (HandShader.irisPack()) {
            double t = (System.currentTimeMillis() % 3_600_000L) / 1000.0 * s.number("armorfx.speed") / 100f;
            float swing = 0.5f + 0.5f * (float) Math.sin(t * 1.7), phase = (float) (t * 0.25 % 1.0);
            float beat = switch (s.get("armorfx.style")) {
                case "glow" -> 0.35f + 0.65f * swing;
                case "energy" -> 0.55f + 0.45f * (float) (Math.sin(t * 5.3) * Math.sin(t * 3.1 + 1));
                case "glint" -> 0.3f + 0.7f * (float) Math.pow(0.5 + 0.5 * Math.sin(t * 2.4), 3);
                case "shimmer" -> 0.2f + 0.8f * (float) Math.exp(-Math.pow(phase - 0.5, 2) / 0.012);
                default -> 0.35f + 0.65f * (0.5f + 0.5f * (float) Math.sin(t * 2.2));
            };
            int effect = Ui.mix(s.color("armorfx.color"), s.color("armorfx.color2"), swing);
            rgb = Ui.mix(rgb, mul(0xFFFFFF, effect), 0.75f * beat * s.number("armorfx.intensity") / 100f);
        }
        return argb & 0xFF000000 | rgb;
    }

    /** Leuchtschicht auf derselben Form, gleich nach dem Rüstungsteil selbst */
    public static <S> void overlay(RenderCommandQueue queue, Model<? super S> model, S state, MatrixStack matrices) {
        if (HandShader.irisPack()) return; // mit Shaderpack wirkt der Effekt über die Farbe der Rüstung selbst (tint)
        var s = Visuals.settings;
        String style = s.get("armorfx.style");
        float speed = s.number("armorfx.speed") / 100f, intensity = s.number("armorfx.intensity") / 100f;
        double t = (System.currentTimeMillis() % 3_600_000L) / 1000.0 * speed;
        // Farbe pendelt weich zwischen den beiden gewählten Farben; „glow“ atmet dazu in der Deckkraft
        float swing = 0.5f + 0.5f * (float) Math.sin(t * 1.7);
        float alpha = intensity * (style.equals("glow") ? 0.25f + 0.45f * swing : 1);
        int rgb = Ui.mix(s.color("armorfx.color"), s.color("armorfx.color2"), swing);
        float scroll = (float) (t * 0.06 % 1.0);
        RenderLayer layer = switch (style) {
            case "glow" -> pattern(Identifier.of("whitevisuals", "textures/effect/white.png"), 0, 0); // ganze Rüstung atmet in der Farbe
            case "energy" -> pattern(tile("energy"), scroll, scroll * 0.7f);
            case "glint" -> pattern(tile("glint"), scroll * 1.6f, 0);
            case "shimmer" -> pattern(tile("shimmer"), (float) (t * 0.25 % 1.0), 0);
            default -> pattern(tile("wave"), 0, scroll * 1.5f);
        };
        // Die Schicht liegt in der gewählten Farbe über der Rüstung (nicht addiert: helle Rüstung würde sonst nur weiß),
        // leuchtet auch im Dunkeln; die Deckkraft trägt Muster mal Stärke
        // volle Variante: die kurze setzt die Farbe fest auf Weiß (ihr drittes int ist die Umrissfarbe)
        submit(queue, model, state, matrices, layer, alpha, rgb);
    }

    private static <S> void submit(RenderCommandQueue queue, Model<? super S> model, S state, MatrixStack matrices, RenderLayer layer, float alpha, int rgb) {
        queue.submitModel(model, state, matrices, layer, 0xF000F0, OverlayTexture.DEFAULT_UV, Math.round(Math.max(0, Math.min(1, alpha)) * 255) << 24 | rgb, null, 0, null);
    }


    /**
     * Wandernde Musterschicht wie der Energie-Shader des Spiels (geladener Creeper), überlagernd statt addierend und mit Tiefentest „gleich“: sie liegt nur,
     * wo die Rüstung selbst schon gezeichnet ist (wie der Verzauberungs-Glanz). Durchsichtige Stellen wie das Helm-Gesicht bleiben frei.
     */
    private static RenderLayer pattern(Identifier texture, float u, float v) {
        if (pipeline == null) {
            pipeline = RenderPipeline.builder(de.whitevisuals.mixin.PipelinesAccessor.whitevisuals$fogSnippet())
                .withLocation(Identifier.of("whitevisuals", "pipeline/armor_fx"))
                .withVertexShader("core/entity").withFragmentShader("core/entity")
                .withShaderDefine("ALPHA_CUTOUT", 0.1f).withShaderDefine("EMISSIVE").withShaderDefine("NO_OVERLAY")
                .withShaderDefine("NO_CARDINAL_LIGHTING").withShaderDefine("APPLY_TEXTURE_MATRIX")
                .withSampler("Sampler0").withBlend(BlendFunction.TRANSLUCENT).withCull(false)
                .withDepthWrite(false).withDepthTestFunction(DepthTestFunction.EQUAL_DEPTH_TEST)
                .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS)
                .build();
        }
        RenderSetup setup = RenderSetup.builder(pipeline).texture("Sampler0", texture)
            .textureTransform(new TextureTransform.OffsetTexturing(u, v)).useLightmap().useOverlay()
            .layeringTransform(net.minecraft.client.render.LayeringTransform.VIEW_OFFSET_Z_LAYERING).build(); // gleiche Tiefe wie die Rüstung
        return de.whitevisuals.mixin.RenderLayerInvoker.whitevisuals$of("whitevisuals_armor_fx", setup);
    }

    private static RenderPipeline pipeline;

    private static Identifier tile(String name) {
        return Identifier.of("whitevisuals", "textures/effect/armor/" + name + ".png");
    }

    private static int mul(int a, int b) {
        return ((a >> 16 & 255) * (b >> 16 & 255) / 255) << 16 | ((a >> 8 & 255) * (b >> 8 & 255) / 255) << 8 | (a & 255) * (b & 255) / 255;
    }
}
