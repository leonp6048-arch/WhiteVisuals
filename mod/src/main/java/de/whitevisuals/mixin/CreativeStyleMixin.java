package de.whitevisuals.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import de.whitevisuals.InvStyle;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.item.ItemGroup;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Inventar-Design auch im Kreativmodus: Fläche, Fächer, Reiter, Scrollbalken, Suchfeld */
@Mixin(CreativeInventoryScreen.class)
abstract class CreativeStyleMixin {
    @WrapOperation(method = "drawBackground", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/DrawContext;drawTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIFFIIII)V"))
    private void whitevisuals$panel(DrawContext context, RenderPipeline pipeline, Identifier texture, int x, int y, float u, float v, int w, int h,
        int textureWidth, int textureHeight, Operation<Void> original) {
        CreativeInventoryScreen screen = (CreativeInventoryScreen) (Object) this;
        if (!InvStyle.draw(context, (HandledScreen<?>) screen)) {
            original.call(context, pipeline, texture, x, y, u, v, w, h, textureWidth, textureHeight);
            return;
        }
        ItemGroup tab = CreativeAccessor.whitevisuals$tab();
        InvStyle.creative(context, x, y, tab != null && tab.getType() == ItemGroup.Type.SEARCH, screen.isInventoryTabSelected(), tab != null && tab.hasScrollbar());
    }

    @WrapOperation(method = "drawBackground", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/DrawContext;drawGuiTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIII)V"))
    private void whitevisuals$scroller(DrawContext context, RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h, Operation<Void> original) {
        if (!InvStyle.scroller(context, x, y, w, h, sprite.getPath().endsWith("disabled"))) original.call(context, pipeline, sprite, x, y, w, h);
    }

    @WrapOperation(method = "renderTabIcon", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/DrawContext;drawGuiTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIII)V"))
    private void whitevisuals$tabs(DrawContext context, RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h, Operation<Void> original) {
        String path = sprite.getPath();
        if (!InvStyle.tab(context, x, y, w, h, path.contains("_selected"))) original.call(context, pipeline, sprite, x, y, w, h);
    }
}
