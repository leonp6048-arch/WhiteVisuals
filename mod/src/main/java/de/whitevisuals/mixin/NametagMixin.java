package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.entity.PlayerLikeEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Custom NameTags an: das Namensschild des Spiels ausblenden, Tags zeichnet stattdessen die Leiste im HUD */
@Mixin(PlayerEntityRenderer.class)
abstract class NametagMixin {
    @Inject(method = "updateRenderState(Lnet/minecraft/entity/PlayerLikeEntity;Lnet/minecraft/client/render/entity/state/PlayerEntityRenderState;F)V", at = @At("TAIL"))
    private void whitevisuals$nametag(PlayerLikeEntity entity, PlayerEntityRenderState state, float tickProgress, CallbackInfo info) {
        if (state.displayName != null && entity instanceof PlayerEntity player && player != MinecraftClient.getInstance().player && Visuals.on("nametags")) {
            state.displayName = null; // Custom NameTags zeichnet das HUD (Tags)
        }
    }
}
