package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.entity.Entity;
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Totem ausgelöst (Status 35): eigener Effekt an dem Wesen, bei dir und bei Gegnern */
@Mixin(ClientPlayNetworkHandler.class)
abstract class TotemPopMixin {
    @Inject(method = "onEntityStatus", at = @At("TAIL"))
    private void whitevisuals$pop(EntityStatusS2CPacket packet, CallbackInfo info) {
        var world = MinecraftClient.getInstance().world;
        if (packet.getStatus() != 35 || world == null) return;
        Entity entity = packet.getEntity(world);
        if (entity != null) Visuals.totemPop(entity);
    }
}
