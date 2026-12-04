package de.whitevisuals.mixin;

import de.whitevisuals.Loading;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Verbinden mit einem Server: eigener Ladebildschirm, der Abbrechen-Knopf des Spiels bleibt */
@Mixin(ConnectScreen.class)
abstract class LoadingConnectMixin extends Screen {
    @Shadow private Text status;

    private LoadingConnectMixin() {
        super(Text.empty());
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$render(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo info) {
        if (!Loading.handles(this)) return;
        Loading.draw(context, width, height, status, -1);
        super.render(context, mouseX, mouseY, delta);
        info.cancel();
    }
}
