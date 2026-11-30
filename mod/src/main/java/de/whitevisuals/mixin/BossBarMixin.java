package de.whitevisuals.mixin;

import de.whitevisuals.Hud;
import de.whitevisuals.Visuals;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.BossBarHud;
import net.minecraft.client.gui.hud.ClientBossBar;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Bossleiste: schlank im Glas-Stil oder ganz ausgeblendet */
@Mixin(BossBarHud.class)
abstract class BossBarMixin {
    @Shadow @Final Map<UUID, ClientBossBar> bossBars;

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$bossbar(DrawContext context, CallbackInfo info) {
        if (!Visuals.bossbar()) return;
        Hud.bossBarList = bossBars.values(); // gezeichnet in Hud.render, damit der HUD-Editor sie verschieben kann
        info.cancel();
    }
}
