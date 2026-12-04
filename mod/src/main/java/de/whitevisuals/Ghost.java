package de.whitevisuals;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;

/**
 * Zeichnet die echte Gestalt eines getöteten Wesens (Schwein, Creeper, Spieler …) mit seinem eigenen Modell als
 * leuchtenden, halb durchsichtigen Geist. Das Spiel macht das für unsichtbare Wesen genauso (durchsichtige Ebene);
 * GhostColorMixin setzt dabei Farbe und Deckkraft des Effekts.
 */
public final class Ghost {
    private Ghost() {}

    /** Farbe (ARGB) für das gerade gezeichnete Modell; 0 = normal zeichnen */
    public static int color;

    /** Gestalt an pos (Füße), um yaw gedreht; false, wenn das Wesen keine eigene Figur hat (dann zeichnet WorldFx Blöcke) */
    static boolean draw(WorldRenderContext context, LivingEntity entity, Vec3d pos, float yaw, int rgb, float alpha) {
        return draw(context, entity, pos, yaw, rgb, alpha, false);
    }

    /** lying: auf der Seite liegend wie am Ende der Todes-Animation (für das Grab) */
    static boolean draw(WorldRenderContext context, LivingEntity entity, Vec3d pos, float yaw, int rgb, float alpha, boolean lying) {
        if (entity == null || alpha <= 0.01f || context.commandQueue() == null) return false;
        MinecraftClient client = MinecraftClient.getInstance();
        var manager = client.getEntityRenderDispatcher();
        float tickDelta = client.getRenderTickCounter().getTickProgress(false);
        EntityRenderState state = manager.getAndUpdateRenderState(entity, tickDelta);
        if (!(state instanceof LivingEntityRenderState living)) return false;
        // Aufrecht und unverletzt, wie im Leben; durchsichtig über den Weg, den das Spiel für Unsichtbare nimmt
        living.deathTime = lying ? 20 : 0;
        living.hurt = false;
        living.bodyYaw = yaw;
        living.invisible = true;
        living.invisibleToPlayer = false;
        living.onFire = false;
        living.displayName = null;
        living.outlineColor = 0;
        living.light = 0xF000F0; // leuchtet aus sich heraus
        living.shadowPieces.clear();
        var camera = context.worldState().cameraRenderState;
        color = (Math.round(Math.max(0, Math.min(1, alpha)) * 255) << 24) | (rgb & 0xFFFFFF);
        try {
            manager.render(living, camera, pos.x - camera.pos.x, pos.y - camera.pos.y, pos.z - camera.pos.z, context.matrices(), context.commandQueue());
        } finally {
            color = 0;
        }
        return true;
    }
}
