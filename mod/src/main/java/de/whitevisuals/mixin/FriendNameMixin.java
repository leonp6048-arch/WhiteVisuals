package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Freunde mit eigenem Spitznamen über dem Kopf (nur bei dir sichtbar) */
@Mixin(PlayerEntity.class)
abstract class FriendNameMixin {
    @Inject(method = "getDisplayName", at = @At("RETURN"), cancellable = true)
    private void whitevisuals$nick(CallbackInfoReturnable<Text> info) {
        Text nick = Visuals.friendName((PlayerEntity) (Object) this);
        if (nick != null) info.setReturnValue(nick);
    }
}
