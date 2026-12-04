package de.whitevisuals.mixin;

import de.whitevisuals.Loading;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.MessageScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.NarratedMultilineTextWidget;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Kurze Meldungen („Welt wird gespeichert“, „Verbindung getrennt …“ beim Laden): eigener Ladebildschirm */
@Mixin(MessageScreen.class)
abstract class LoadingMessageMixin extends Screen {
    @Shadow private NarratedMultilineTextWidget textWidget;

    private LoadingMessageMixin() {
        super(Text.empty());
    }

    @Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$background(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo info) {
        if (!Loading.handles(this)) return;
        if (textWidget != null) textWidget.visible = false; // der Text steht im eigenen Bildschirm
        Loading.draw(context, width, height, getTitle(), -1);
        info.cancel();
    }
}
