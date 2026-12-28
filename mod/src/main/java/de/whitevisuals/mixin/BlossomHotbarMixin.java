package de.whitevisuals.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import de.whitevisuals.Blossom;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Heller Modus: rosa Schnellleiste */
@Mixin(InGameHud.class)
abstract class BlossomHotbarMixin {
    @WrapOperation(method = "renderHotbar", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/DrawContext;drawGuiTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIII)V"))
    private void whitevisuals$hotbar(DrawContext context, RenderPipeline pipeline, Identifier texture, int x, int y, int w, int h, Operation<Void> original) {
        if (!Blossom.hotbar(context, texture.getPath(), x, y)) original.call(context, pipeline, texture, x, y, w, h);
    }
}
