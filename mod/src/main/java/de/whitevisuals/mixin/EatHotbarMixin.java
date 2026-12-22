package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Eat Helper in der Schnellleiste des Spiels (die eigene Leiste zeichnet ihn selbst) */
@Mixin(InGameHud.class)
abstract class EatHotbarMixin {
    @Inject(method = "renderHotbarItem", at = @At("HEAD"))
    private void whitevisuals$eat(DrawContext context, int x, int y, RenderTickCounter counter, PlayerEntity player, ItemStack stack, int seed, CallbackInfo info) {
        int color = Visuals.eatHint(stack);
        if (color != 0) Visuals.eatMark(context, x - 0.5f, y - 0.5f, 17, color);
    }
}
