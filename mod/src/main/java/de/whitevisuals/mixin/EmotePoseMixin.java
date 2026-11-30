package de.whitevisuals.mixin;

import de.whitevisuals.Emotes;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Emote-Pose nach der normalen Pose des Spiels: eigener Spieler und, online, andere WhiteVisuals-Spieler */
@Mixin(PlayerEntityModel.class)
abstract class EmotePoseMixin {
    @Inject(method = "setAngles(Lnet/minecraft/client/render/entity/state/PlayerEntityRenderState;)V", at = @At("TAIL"))
    private void whitevisuals$emote(PlayerEntityRenderState state, CallbackInfo info) {
        Emotes.pose((PlayerEntityModel) (Object) this, state.id);
    }
}
