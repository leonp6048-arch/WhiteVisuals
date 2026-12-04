package de.whitevisuals.mixin;

import de.whitevisuals.Styled;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Regler in den Einstellungen im eigenen Stil */
@Mixin(SliderWidget.class)
abstract class StyledSliderMixin {
    @Shadow protected double value;

    @Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$styled(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo info) {
        if (!Styled.active()) return;
        Styled.slider(context, (ClickableWidget) (Object) this, value);
        info.cancel();
    }
}
