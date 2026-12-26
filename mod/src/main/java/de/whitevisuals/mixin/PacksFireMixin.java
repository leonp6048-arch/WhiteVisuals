package de.whitevisuals.mixin;

import de.whitevisuals.Packs;
import net.minecraft.client.gui.hud.InGameOverlayRenderer;
import net.minecraft.client.texture.Sprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Resource Packs: Feuer auf dem Bildschirm im Bild der gewählten Farbwelt (siehe Packs.fire) */
@Mixin(InGameOverlayRenderer.class)
abstract class PacksFireMixin {
    @ModifyVariable(method = "renderFireOverlay", at = @At("HEAD"), argsOnly = true)
    private static Sprite whitevisuals$fire(Sprite sprite) {
        return Packs.fire(sprite);
    }
}
