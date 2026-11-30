package de.whitevisuals.mixin;

import de.whitevisuals.InvStyle;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Titel im Inventar: hell auf dunklem Aussehen, sonst wie im Spiel */
@Mixin({HandledScreen.class, InventoryScreen.class, net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen.class})
abstract class InventoryTitleMixin {
    @ModifyArg(method = "drawForeground", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/DrawContext;drawText(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/text/Text;IIIZ)V"), index = 4)
    private int whitevisuals$title(int color) {
        return InvStyle.titleColor(color);
    }
}
