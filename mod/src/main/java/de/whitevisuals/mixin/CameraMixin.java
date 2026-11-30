package de.whitevisuals.mixin;

import de.whitevisuals.FreeLook;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Free Look: die Kamera nimmt ihre eigene Richtung statt der der Figur */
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
}
