package de.whitevisuals.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import de.whitevisuals.Blossom;
import de.whitevisuals.StatusBars;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.bar.ExperienceBar;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Erfahrungsleiste in eigenen Stilen (Modul „statusbars“, Einstellung „xp“) */
@Mixin(ExperienceBar.class)
abstract class XpBarMixin {
    @Inject(method = "renderBar", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$xp(DrawContext context, RenderTickCounter ticks, CallbackInfo info) {
        var player = MinecraftClient.getInstance().player;
        if (player != null && StatusBars.xp(context, player)) info.cancel();
    }

    @WrapOperation(method = "renderBar", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/DrawContext;drawGuiTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIII)V"))
    private void whitevisuals$ground(DrawContext context, RenderPipeline pipeline, Identifier texture, int x, int y, int w, int h, Operation<Void> original) {
        if (!Blossom.xp(context, x, y, w, false)) original.call(context, pipeline, texture, x, y, w, h);
    }

    @WrapOperation(method = "renderBar", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/DrawContext;drawGuiTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIIIIIII)V"))
    private void whitevisuals$filled(DrawContext context, RenderPipeline pipeline, Identifier texture, int fullW, int fullH, int u, int v, int x, int y, int w, int h, Operation<Void> original) {
        if (!Blossom.xp(context, x, y, w, true)) original.call(context, pipeline, texture, fullW, fullH, u, v, x, y, w, h);
    }
}
