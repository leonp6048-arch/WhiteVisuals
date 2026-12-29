package de.whitevisuals.mixin;

import de.whitevisuals.Sounds;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.sound.SoundManager;
import net.minecraft.sound.SoundCategory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Alle Knöpfe des Spiels klingen wie die im Hauptmenü (und hängen nicht am oft leisen Regler „Benutzeroberfläche“) */
@Mixin(ClickableWidget.class)
abstract class ClickSoundMixin {
    @Inject(method = "playClickSound", at = @At("HEAD"), cancellable = true)
    private static void whitevisuals$click(SoundManager sounds, CallbackInfo info) {
        Sounds.menuButton(MinecraftClient.getInstance().options.getSoundVolume(SoundCategory.MASTER));
        info.cancel();
    }
}
