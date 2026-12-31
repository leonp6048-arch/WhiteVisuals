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

    @Shadow private float cameraY;
    @Shadow private float lastCameraY;
    @Shadow private net.minecraft.util.math.Vec3d pos;
    @Shadow protected abstract float clipToSpace(float distance);
    @Shadow protected abstract void moveBy(float forward, float up, float right);

    /**
     * Kamera-Modul und Animationen: eigene Entfernung und Seitenversatz in der dritten Person (auf Wunsch ohne Anstoßen an
     * Wänden), weicher Übergang beim Umschalten, weicher Teleport (Perle), Todes-Kamera kreist um den Körper.
     * Läuft vor Chest View, das danach ohnehin übernimmt.
     */
    @Inject(method = "update", at = @At("TAIL"))
    private void whitevisuals$camera(net.minecraft.world.World area, Entity focused, boolean third, boolean inverse, float tickProgress, CallbackInfo info) {
        if (focused != MinecraftClient.getInstance().player) return;
        net.minecraft.util.math.Vec3d eye = focused.getLerpedPos(tickProgress).add(0, net.minecraft.util.math.MathHelper.lerp(tickProgress, lastCameraY, cameraY), 0);
        float[] orbit = de.whitevisuals.Visuals.deathOrbit(focused, tickProgress);
        if (orbit != null) { // Todes-Kamera: um den Körper kreisen, auf ihn blicken
            thirdPerson = true;
            setPos(new net.minecraft.util.math.Vec3d(orbit[0], orbit[1], orbit[2]));
            setRotation(orbit[3], orbit[4]);
            return;
        }
        float distance = de.whitevisuals.Visuals.cameraDistance(third);
        if (third && distance > 0) {
            setPos(eye);
            float d = clipToSpace(distance); // nie durch Wände (Server-Regeln)
            moveBy(-d, 0, de.whitevisuals.Visuals.cameraOffset());
        }
        net.minecraft.util.math.Vec3d smoothed = de.whitevisuals.Visuals.smoothCamera(pos, eye, third);
        if (smoothed != null) setPos(smoothed);
        if (focused == MinecraftClient.getInstance().player && FreeLook.hidesBody(pos.distanceTo(focused.getCameraPosVec(tickProgress)))) thirdPerson = false;
    }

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

    /** Modul-Einstellungen offen: Kamera fährt vor den Spieler, der Effekt läuft an ihm */
    @Inject(method = "update", at = @At("TAIL"))
    private void whitevisuals$preview(net.minecraft.world.World area, Entity focused, boolean third, boolean inverse, float tickProgress, CallbackInfo info) {
        if (focused != MinecraftClient.getInstance().player) return;
        net.minecraft.util.math.Vec3d eye = focused.getLerpedPos(tickProgress).add(0, net.minecraft.util.math.MathHelper.lerp(tickProgress, lastCameraY, cameraY), 0);
        if (!de.whitevisuals.PreviewCam.move(focused, eye, tickProgress)) return;
        setRotation(de.whitevisuals.PreviewCam.yaw, de.whitevisuals.PreviewCam.pitch);
        setPos(de.whitevisuals.PreviewCam.pos);
        thirdPerson = de.whitevisuals.PreviewCam.outside(eye);
    }
}
