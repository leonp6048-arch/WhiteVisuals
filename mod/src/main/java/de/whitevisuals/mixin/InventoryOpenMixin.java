package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Animationen: Inventar und Kisten wachsen beim Öffnen weich aus der Mitte (animations.inventory) */
@Mixin(HandledScreen.class)
abstract class InventoryOpenMixin {
    @Unique private long whitevisuals$opened;
    @Unique private boolean whitevisuals$pushed;

    @Inject(method = "init", at = @At("TAIL"))
    private void whitevisuals$init(CallbackInfo info) {
        if (whitevisuals$opened == 0) whitevisuals$opened = System.currentTimeMillis();
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void whitevisuals$start(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo info) {
        float scale = Visuals.inventoryOpenScale(whitevisuals$opened);
        whitevisuals$pushed = scale < 0.999f;
        if (!whitevisuals$pushed) return;
        float cx = context.getScaledWindowWidth() / 2f, cy = context.getScaledWindowHeight() / 2f;
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(cx, cy);
        context.getMatrices().scale(scale, scale);
        context.getMatrices().translate(-cx, -cy);
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void whitevisuals$end(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo info) {
        if (whitevisuals$pushed) context.getMatrices().popMatrix();
        whitevisuals$pushed = false;
    }
}
