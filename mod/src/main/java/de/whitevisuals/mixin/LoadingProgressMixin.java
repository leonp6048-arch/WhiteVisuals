package de.whitevisuals.mixin;

import de.whitevisuals.Loading;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ProgressScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fortschritt (z. B. Welt vorbereiten, Daten laden): eigener Ladebildschirm */
@Mixin(ProgressScreen.class)
abstract class LoadingProgressMixin extends Screen {
    @Shadow private Text title;
    @Shadow private Text task;
    @Shadow private int progress;
    @Shadow private boolean done;

    private LoadingProgressMixin() {
        super(Text.empty());
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$render(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo info) {
        if (!Loading.handles(this) || done) return;
        Text line = task == null || task.getString().isEmpty() ? title : task;
        Loading.draw(context, width, height, line, progress > 0 ? progress / 100f : -1);
        info.cancel();
    }
}
