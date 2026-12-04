package de.whitevisuals.mixin;

import de.whitevisuals.Loading;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.world.LevelLoadingScreen;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Welt laden (Einzelspieler und Server-Beitritt): eigener Ladebildschirm mit echtem Fortschritt */
@Mixin(LevelLoadingScreen.class)
abstract class LoadingLevelMixin extends Screen {
    @Shadow private float loadProgress;

    private LoadingLevelMixin() {
        super(Text.empty());
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$render(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo info) {
        if (!Loading.handles(this)) return;
        Loading.draw(context, width, height, Text.translatable("multiplayer.downloadingTerrain"), loadProgress);
        info.cancel();
    }

    @Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$background(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo info) {
        if (Loading.handles(this)) info.cancel();
    }
}
