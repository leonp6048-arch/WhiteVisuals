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
    @org.spongepowered.asm.mixin.Unique private boolean whitevisuals$moved;

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$bossbar(DrawContext context, CallbackInfo info) {
        if (Visuals.removed("bossbar")) {
            info.cancel();
            return;
        }
        float offset = Visuals.listOffset(); // Animationen: Bossleiste nach unten verschieben (z. B. unter die Insel)
        whitevisuals$moved = offset != 0;
        if (whitevisuals$moved) {
            context.getMatrices().pushMatrix();
            context.getMatrices().translate(0, offset);
        }
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void whitevisuals$after(DrawContext context, CallbackInfo info) {
        if (whitevisuals$moved) context.getMatrices().popMatrix();
        whitevisuals$moved = false;
    }
}
