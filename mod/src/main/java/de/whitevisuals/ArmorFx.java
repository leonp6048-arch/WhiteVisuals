package de.whitevisuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.Model;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.command.RenderCommandQueue;
import net.minecraft.client.render.entity.equipment.EquipmentModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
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
     * Grundfarbe der Rüstung, zur Tönung hin gemischt (0 % = unverändert).
     */
    public static int tint(int argb) {
        var s = Visuals.settings;
        int rgb = argb & 0xFFFFFF;
        float k = s.number("armorfx.tintstrength") / 100f;
        if (k > 0) rgb = Ui.mix(rgb, mul(rgb, s.color("armorfx.tint")), k);
        // Shaderpacks dämpfen durchscheinende Schichten stark: dort fließt zusätzlich die Rüstung selbst im Takt zur Effektfarbe
        if (HandShader.irisPack()) {
            double t = (System.currentTimeMillis() % 3_600_000L) / 1000.0 * s.number("armorfx.speed") / 100f;
            float swing = 0.5f + 0.5f * (float) Math.sin(t * 1.7);
            int effect = Ui.mix(s.color("armorfx.color"), s.color("armorfx.color2"), swing);
            rgb = Ui.mix(rgb, mul(0xFFFFFF, effect), (0.3f + 0.45f * swing) * s.number("armorfx.intensity") / 100f);
        }
        return argb & 0xFF000000 | rgb;
    }

    /**
     * Leuchtschicht auf derselben Form, gleich nach dem Rüstungsteil selbst. Nur Schichten des Spiels, die Iris kennt (eigene
     * Shader ersetzte Iris, deshalb war der Effekt mit Shaderpack unsichtbar):
     * 1. die Rüstungstextur noch einmal, leuchtend in der Effektfarbe, im Takt des Stils: durchsichtige Stellen bleiben frei;
     * 2. bei Mustern zusätzlich die wandernde Energie-Schicht des geladenen Creepers, außer am Helm (sie läge sonst übers Gesicht).
     */
    public static <S> void overlay(RenderCommandQueue queue, Model<? super S> model, S state, MatrixStack matrices, Identifier texture, ItemStack stack) {
        var s = Visuals.settings;
        String style = s.get("armorfx.style");
        float speed = s.number("armorfx.speed") / 100f, intensity = s.number("armorfx.intensity") / 100f;
        double t = (System.currentTimeMillis() % 3_600_000L) / 1000.0 * speed;
        float swing = 0.5f + 0.5f * (float) Math.sin(t * 1.7), phase = (float) (t * 0.25 % 1.0);
        int rgb = Ui.mix(s.color("armorfx.color"), s.color("armorfx.color2"), swing);
        float beat = switch (style) {
            case "glow" -> 0.45f + 0.55f * swing;
            case "energy" -> 0.55f + 0.45f * (float) (Math.sin(t * 5.3) * Math.sin(t * 3.1 + 1));
            case "glint" -> 0.35f + 0.65f * (float) Math.pow(0.5 + 0.5 * Math.sin(t * 2.4), 3);
            case "shimmer" -> 0.25f + 0.75f * (float) Math.exp(-Math.pow(phase - 0.5, 2) / 0.012);
            default -> 0.4f + 0.6f * (0.5f + 0.5f * (float) Math.sin(t * 2.2));
        };
        if (texture != null) submit(queue, model, state, matrices, RenderLayers.entityTranslucentEmissive(texture), intensity * beat * 0.85f, rgb);
        var equippable = stack.get(net.minecraft.component.DataComponentTypes.EQUIPPABLE);
        if (style.equals("glow") || equippable != null && equippable.slot() == net.minecraft.entity.EquipmentSlot.HEAD) return;
        float scroll = (float) (t * 0.06 % 1.0);
        RenderLayer layer = switch (style) {
            case "energy" -> RenderLayers.energySwirl(tile("energy"), scroll, scroll * 0.7f);
            case "glint" -> RenderLayers.energySwirl(tile("glint"), scroll * 1.6f, 0);
            case "shimmer" -> RenderLayers.energySwirl(tile("shimmer"), phase, 0);
            default -> RenderLayers.energySwirl(tile("wave"), 0, scroll * 1.5f);
        };
        // die Energie-Schicht addiert: Farbe mit der Stärke vormultiplizieren, sonst wird helle Rüstung nur weiß
        submit(queue, model, state, matrices, layer, 1, scale(rgb, 0.3f + 0.5f * intensity));
    }

    private static <S> void submit(RenderCommandQueue queue, Model<? super S> model, S state, MatrixStack matrices, RenderLayer layer, float alpha, int rgb) {
        // volle Variante: die kurze setzt die Farbe fest auf Weiß (ihr drittes int ist die Umrissfarbe)
        queue.submitModel(model, state, matrices, layer, 0xF000F0, OverlayTexture.DEFAULT_UV, Math.round(Math.max(0, Math.min(1, alpha)) * 255) << 24 | rgb, null, 0, null);
    }

    private static int scale(int rgb, float k) {
        return Math.round((rgb >> 16 & 255) * k) << 16 | Math.round((rgb >> 8 & 255) * k) << 8 | Math.round((rgb & 255) * k);
    }

    private static Identifier tile(String name) {
        return Identifier.of("whitevisuals", "textures/effect/armor/" + name + ".png");
    }

    private static int mul(int a, int b) {
        return ((a >> 16 & 255) * (b >> 16 & 255) / 255) << 16 | ((a >> 8 & 255) * (b >> 8 & 255) / 255) << 8 | (a & 255) * (b & 255) / 255;
    }
}
