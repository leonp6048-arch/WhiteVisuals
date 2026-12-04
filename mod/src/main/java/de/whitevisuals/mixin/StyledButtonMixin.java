package de.whitevisuals.mixin;

import de.whitevisuals.Styled;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.CheckboxWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.PressableWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Knöpfe in den Einstellungen im eigenen Stil (Häkchen und reine Icon-Knöpfe bleiben, wie sie sind) */
@Mixin(PressableWidget.class)
abstract class StyledButtonMixin {
    @Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$styled(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo info) {
        Object self = this;
        ClickableWidget widget = (ClickableWidget) self;
        if (self instanceof CheckboxWidget || widget.getWidth() <= 24 || self.getClass().getName().startsWith("de.whitevisuals") || !Styled.active()) return;
        Styled.button(context, widget);
        info.cancel();
    }
}
