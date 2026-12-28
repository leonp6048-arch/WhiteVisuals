package de.whitevisuals.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import de.whitevisuals.Toasts;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.toast.AdvancementToast;
import net.minecraft.client.toast.RecipeToast;
import net.minecraft.client.toast.SystemToast;
import net.minecraft.client.toast.TutorialToast;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Kacheln oben rechts in unserem Stil; require = 0, weil nicht jede Kachel beide Text-Arten zeichnet */
@Mixin({AdvancementToast.class, RecipeToast.class, SystemToast.class, TutorialToast.class})
abstract class ToastMixin {
    @WrapOperation(method = "draw", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/DrawContext;drawGuiTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIII)V"))
    private void whitevisuals$card(DrawContext context, RenderPipeline pipeline, Identifier texture, int x, int y, int w, int h, Operation<Void> original) {
        if (!Toasts.card(context, w, h)) original.call(context, pipeline, texture, x, y, w, h);
    }

    @WrapOperation(method = "draw", require = 0, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/DrawContext;drawText(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/text/Text;IIIZ)V"))
    private void whitevisuals$title(DrawContext context, TextRenderer font, Text text, int x, int y, int color, boolean shadow, Operation<Void> original) {
        if (!Toasts.text(context, text.asOrderedText(), x, y, color)) original.call(context, font, text, x, y, color, shadow);
    }

    @WrapOperation(method = "draw", require = 0, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/DrawContext;drawText(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/text/OrderedText;IIIZ)V"))
    private void whitevisuals$line(DrawContext context, TextRenderer font, OrderedText text, int x, int y, int color, boolean shadow, Operation<Void> original) {
        if (!Toasts.text(context, text, x, y, color)) original.call(context, font, text, x, y, color, shadow);
    }
}
