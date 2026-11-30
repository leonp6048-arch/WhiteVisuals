package de.whitevisuals.mixin;

import de.whitevisuals.Stats;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.WorldTimeUpdateS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Liest nur mit: Aus dem Abstand der Zeit-Pakete ergibt sich die Server-TPS. */
@Mixin(ClientPlayNetworkHandler.class)
abstract class PlayNetworkMixin {
    @Inject(method = "onWorldTimeUpdate", at = @At("TAIL"))
    private void whitevisuals$tps(WorldTimeUpdateS2CPacket packet, CallbackInfo info) {
        Stats.worldTime(packet.time());
    }
}
