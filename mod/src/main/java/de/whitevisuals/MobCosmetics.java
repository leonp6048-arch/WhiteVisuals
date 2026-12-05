package de.whitevisuals;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.SpawnGroup;
import org.joml.Matrix4f;

/**
 * Modul „mobcosmetics“: Hüte der Cosmetics auf Mobs (nur bei dir sichtbar). Sitzt auf dem Kopf des Mob-Modells:
 * Oberkante und Breite des Kopfes werden aus seinen Quadern gelesen, der Hut wird passend skaliert.
 * Wer: benannte Mobs (Haustiere mit Namensschild), alle Tiere, alle Mobs.
 */
public final class MobCosmetics<S extends LivingEntityRenderState, M extends EntityModel<? super S>> extends FeatureRenderer<S, M> {
    /** Kopf-Maße je Modell (Pixel): Mitte x, Oberkante y, Mitte z, Breite */
    private static final Map<ModelPart, float[]> HEADS = new WeakHashMap<>();

    public MobCosmetics(FeatureRendererContext<S, M> context) {
        super(context);
    }

    /** Für jeden Mob-Renderer mit Kopf; die Typen der Fabric-Anmeldung passen nur roh zusammen */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void register(Object renderer, net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback.RegistrationHelper helper) {
        helper.register(new MobCosmetics((FeatureRendererContext) renderer));
    }

    @Override
    public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, S state, float limbAngle, float limbDistance) {
        Settings settings = Visuals.settings;
        if (settings == null || !settings.enabled("mobcosmetics") || state.invisible) return;
        M model = getContextModel();
        ModelPart root = model.getRootPart(), head = root.hasChild("head") ? root.getChild("head") : null; // fast alle Mob-Modelle nennen ihn so
        if (head == null) return;
        if (!wanted(settings.get("mobcosmetics.mobs"), state)) return;
        String hat = settings.get("mobcosmetics.hat");
        try {
            float[] box = HEADS.computeIfAbsent(head, MobCosmetics::measure);
            if (box == null) return;
            float scale = box[3] / 8f * settings.number("mobcosmetics.size") / 100f;
            matrices.push();
            root.applyTransform(matrices);
            head.applyTransform(matrices);
            // Hut sitzt beim Spieler auf einem 8er-Kopf mit Oberkante bei −8: verschieben und skalieren
            Matrix4f at = new Matrix4f().translate(box[0] / 16f, (box[1] + 8 * scale) / 16f, box[2] / 16f).scale(scale)
                .mul(Cosmetics.figure(0, 0).translate(0, 28, 0).scale(0.5f));
            Cosmetics.draw(matrices, queue, Cosmetics.voxels(hat), at, light, Cosmetics.tint(settings, "mobcosmetics"));
            matrices.pop();
        } catch (RuntimeException error) {
            Visuals.error("mobcosmetics", error); // ein unbekanntes Modell soll nie den Mob unsichtbar machen
        }
    }

    private static boolean wanted(String who, LivingEntityRenderState state) {
        return switch (who) {
            case "all" -> true;
            case "animals" -> state.entityType != null && state.entityType.getSpawnGroup() != SpawnGroup.MONSTER && state.entityType.getSpawnGroup() != SpawnGroup.MISC;
            default -> ((NamedState) state).whitevisuals$named(); // benannt (Namensschild)
        };
    }

    /** Oberkante (kleinstes y), Mitte und Breite der eigenen Quader des Kopfes; null ohne Quader */
    private static float[] measure(ModelPart head) {
        float[] box = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        head.forEachCuboid(new MatrixStack(), (entry, path, index, cuboid) -> {
            if (!path.isEmpty()) return; // nur der Kopf selbst, keine Ohren oder Hörner
            box[0] = Math.min(box[0], cuboid.minX);
            box[1] = Math.min(box[1], cuboid.minY);
            box[2] = Math.min(box[2], cuboid.minZ);
            box[3] = Math.max(box[3], cuboid.maxX);
            box[4] = Math.max(box[4], cuboid.maxY);
            box[5] = Math.max(box[5], cuboid.maxZ);
        });
        if (box[0] == Float.MAX_VALUE) return null;
        return new float[] {(box[0] + box[3]) / 2, box[1], (box[2] + box[5]) / 2, Math.max(2, box[3] - box[0])};
    }
}
