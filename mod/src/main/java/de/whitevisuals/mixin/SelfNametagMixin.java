package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Self Nametag: eigener Name über dem Kopf in der Ansicht von außen */
@Mixin(LivingEntityRenderer.class)
abstract class SelfNametagMixin {
    @Inject(method = "hasLabel(Lnet/minecraft/entity/LivingEntity;D)Z", at = @At("RETURN"), cancellable = true)
    private void whitevisuals$self(LivingEntity entity, double distance, CallbackInfoReturnable<Boolean> info) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (entity == client.player && Visuals.selfNametag() && !client.options.getPerspective().isFirstPerson() && MinecraftClient.isHudEnabled()) {
            info.setReturnValue(true);
        }
    }
}
