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
            Look look = look(s.get("armorfx.style"), t, s.color("armorfx.color"), s.color("armorfx.color2"));
            rgb = Ui.mix(rgb, look.rgb(), 0.75f * look.beat() * s.number("armorfx.intensity") / 100f);
        }
        return argb & 0xFF000000 | rgb;
    }

    /**
     * Leuchtschicht auf derselben Form, gleich nach dem Rüstungsteil selbst. Nur Schichten des Spiels, die Iris kennt:
     * 1. die Rüstungstextur noch einmal, leuchtend in der Effektfarbe: liegt genau auf den Pixeln der Rüstung (durchsichtige
     *    Stellen wie das Helm-Gesicht bleiben frei), Stärke und Farbe folgen dem Stil;
     * 2. nur bei energy, glint, wave zusätzlich ein feines wanderndes Muster (Energie-Schicht des geladenen Creepers), schwach
     *    dosiert und nie am Helm, damit es edel statt fleckig wirkt.
     */
    public static <S> void overlay(RenderCommandQueue queue, Model<? super S> model, S state, MatrixStack matrices, Identifier texture, ItemStack stack) {
        var s = Visuals.settings;
        String style = s.get("armorfx.style");
        float intensity = s.number("armorfx.intensity") / 100f;
        double t = (System.currentTimeMillis() % 3_600_000L) / 1000.0 * s.number("armorfx.speed") / 100f;
        Look look = look(style, t, s.color("armorfx.color"), s.color("armorfx.color2"));
        int rgb = look.rgb();
        if (texture != null) submit(queue, model, state, matrices, RenderLayers.entityTranslucentEmissive(texture), intensity * look.beat() * 0.8f, rgb);
        var equippable = stack.get(net.minecraft.component.DataComponentTypes.EQUIPPABLE);
        boolean helmet = equippable != null && equippable.slot() == net.minecraft.entity.EquipmentSlot.HEAD;
        if (helmet || !(style.equals("energy") || style.equals("glint") || style.equals("wave"))) return;
        float scroll = (float) (t * 0.05 % 1.0);
        RenderLayer layer = switch (style) {
            case "energy" -> RenderLayers.energySwirl(tile("energy"), scroll, scroll * 0.7f);
            case "glint" -> RenderLayers.energySwirl(tile("glint"), scroll * 1.6f, 0);
            default -> RenderLayers.energySwirl(tile("wave"), 0, scroll * 1.5f);
        };
        // die Energie-Schicht addiert: Farbe schwach vormultiplizieren, sonst wird helle Rüstung weiß und fleckig
        submit(queue, model, state, matrices, layer, 1, scale(rgb, 0.12f + 0.28f * intensity));
    }

    /**
     * Stärke (0…1) und Farbe eines Stils zur Zeit t.
     * glow atmet · heartbeat Herzschlag · energy flackert · glint Glanz in Wellen · shimmer Lichtstreif · wave gleichmäßig ·
     * rainbow Farbkreis · frost kühles Weißblau · ember Glut, die glimmt · duo wechselt langsam zwischen beiden Farben
     */
    record Look(float beat, int rgb) {}

    static Look look(String style, double t, int first, int second) {
        float swing = 0.5f + 0.5f * (float) Math.sin(t * 1.7), phase = (float) (t * 0.25 % 1.0);
        float beat;
        int rgb = Ui.mix(first, second, swing);
        switch (style) {
            case "glow" -> beat = 0.45f + 0.55f * swing;
            case "heartbeat" -> { // zwei kurze Schläge, dann Ruhe
                double p = t * 1.1 % 1.0;
                beat = 0.25f + 0.75f * (float) Math.max(Math.exp(-Math.pow((p - 0.1) / 0.05, 2)), 0.7 * Math.exp(-Math.pow((p - 0.3) / 0.05, 2)));
            }
            case "energy" -> beat = 0.55f + 0.45f * (float) (Math.sin(t * 5.3) * Math.sin(t * 3.1 + 1));
            case "glint" -> beat = 0.35f + 0.65f * (float) Math.pow(0.5 + 0.5 * Math.sin(t * 2.4), 3);
            case "shimmer" -> beat = 0.25f + 0.75f * (float) Math.exp(-Math.pow(phase - 0.5, 2) / 0.012);
            case "rainbow" -> {
                beat = 0.75f;
                rgb = java.awt.Color.HSBtoRGB((float) (t * 0.12 % 1.0), 0.65f, 1f) & 0xFFFFFF;
            }
            case "frost" -> {
                beat = 0.5f + 0.2f * swing;
                rgb = Ui.mix(0xBFEFFF, 0xFFFFFF, swing);
            }
            case "ember" -> {
                beat = 0.45f + 0.35f * (float) (0.5 + 0.5 * Math.sin(t * 2.3) * Math.sin(t * 0.7 + 2));
                rgb = Ui.mix(0xFF3B1F, 0xFFB23A, swing);
            }
            case "duo" -> {
                beat = 0.7f;
                rgb = Ui.mix(first, second, (float) (0.5 + 0.5 * Math.sin(t * 0.6)));
            }
            default -> beat = 0.4f + 0.6f * (0.5f + 0.5f * (float) Math.sin(t * 2.2)); // wave
        }
        return new Look(beat, rgb);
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
