package de.whitevisuals.mixin;

import de.whitevisuals.ChestView;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Chest View: Fenster zur Seite, gleitet herein; Welt ohne Unschärfe und Abdunkeln */
@Mixin(HandledScreen.class)
abstract class ChestViewMixin extends Screen {
    private ChestViewMixin() {
        super(Text.empty());
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void whitevisuals$place(CallbackInfo info) {
        if (ChestView.active(this)) ChestView.init((HandledScreen<?>) (Object) this, width);
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void whitevisuals$slide(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo info) {
        if (ChestView.active(this)) ChestView.place((HandledScreen<?>) (Object) this);
    }

    @Inject(method = "removed", at = @At("TAIL"))
    private void whitevisuals$closed(CallbackInfo info) {
        ChestView.closed();
    }

    /** Statt Unschärfe und Verlauf nur das Fenster selbst (drawBackground läuft weiter) */
    @Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$clear(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo info) {
        if (!ChestView.active(this)) return;
        ((HandledScreenInvoker) this).whitevisuals$drawBackground(context, delta, mouseX, mouseY);
        info.cancel();
    }
}
