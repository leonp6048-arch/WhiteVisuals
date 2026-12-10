package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.BossBarHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Removals: Bossleisten ausblenden */
@Mixin(BossBarHud.class)
abstract class RemovalBossBarMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$bossbar(DrawContext context, CallbackInfo info) {
        if (Visuals.removed("bossbar")) info.cancel();
    }
}
