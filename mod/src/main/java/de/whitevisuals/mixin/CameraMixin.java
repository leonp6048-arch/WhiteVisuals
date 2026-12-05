package de.whitevisuals.mixin;

import de.whitevisuals.FreeLook;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Free Look: die Kamera nimmt ihre eigene Richtung statt der der Figur. Chest View: Fahrt in die Seitenansicht. */
@Mixin(Camera.class)
abstract class CameraMixin {
    @Redirect(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;getYaw(F)F"))
    private float whitevisuals$yaw(Entity entity, float tickProgress) {
        float original = entity.getYaw(tickProgress);
        return entity == MinecraftClient.getInstance().player ? FreeLook.yaw(original) : original;
    }

    @Redirect(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;getPitch(F)F"))
    private float whitevisuals$pitch(Entity entity, float tickProgress) {
        float original = entity.getPitch(tickProgress);
        return entity == MinecraftClient.getInstance().player ? FreeLook.pitch(original, entity.getYaw(tickProgress)) : original;
    }

    @Shadow private boolean thirdPerson;
    @Shadow private float yaw;
    @Shadow private float pitch;
    @Shadow protected abstract void setPos(net.minecraft.util.math.Vec3d pos);
    @Shadow protected abstract void setRotation(float yaw, float pitch);

    /** Truhe offen: Kamera gleitet zur Seite, dein Spieler wird sichtbar */
    @Inject(method = "update", at = @At("TAIL"))
    private void whitevisuals$chest(net.minecraft.world.World area, Entity focused, boolean third, boolean inverse, float tickProgress, CallbackInfo info) {
        float k = de.whitevisuals.ChestView.camera();
        if (k <= 0 || focused != MinecraftClient.getInstance().player) return;
        float[] rotation = de.whitevisuals.ChestView.cameraRotation(k, yaw, pitch);
        setRotation(rotation[0], rotation[1]);
        setPos(de.whitevisuals.ChestView.cameraPos(k));
        thirdPerson = k > 0.6f; // eigene Figur erst, wenn die Kamera weit genug weg ist (nicht durch den Kopf)
    }
}
