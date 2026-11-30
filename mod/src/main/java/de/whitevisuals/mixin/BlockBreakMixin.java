package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Block wirklich abgebaut (Spiel meldet Erfolg): Block-Effekt */
@Mixin(ClientPlayerInteractionManager.class)
abstract class BlockBreakMixin {
    @Inject(method = "breakBlock", at = @At("RETURN"))
    private void whitevisuals$broken(BlockPos pos, CallbackInfoReturnable<Boolean> info) {
        if (info.getReturnValueZ()) Visuals.blockBroken(pos.toImmutable());
    }
}
