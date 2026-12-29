package de.whitevisuals.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import de.whitevisuals.InvStyle;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.screen.ingame.ShulkerBoxScreen;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Eigenes Aussehen statt der Hintergrund-Textur: Inventar, Truhen und Shulker-Kisten (Kistenansicht) */
@Mixin({InventoryScreen.class, GenericContainerScreen.class, ShulkerBoxScreen.class})
abstract class InventoryStyleMixin {
    @WrapOperation(method = "drawBackground", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/DrawContext;drawTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIFFIIII)V"))
    private void whitevisuals$style(DrawContext context, RenderPipeline pipeline, Identifier texture, int x, int y, float u, float v, int w, int h,
        int textureWidth, int textureHeight, Operation<Void> original) {
        if (!InvStyle.draw(context, (HandledScreen<?>) (Object) this)) original.call(context, pipeline, texture, x, y, u, v, w, h, textureWidth, textureHeight);
    }
}
