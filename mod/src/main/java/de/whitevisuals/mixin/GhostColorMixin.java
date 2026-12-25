package de.whitevisuals.mixin;

import de.whitevisuals.Ghost;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Kill-Effekt „Geist“ und Spieler-Look: Während WhiteVisuals die Gestalt eines getöteten Wesens oder einen anderen Spieler
 * im gewählten Look zeichnet, bekommt das Modell Farbe und Durchsichtigkeit des Effekts statt des normalen Weiß.
 */
@Mixin(LivingEntityRenderer.class)
abstract class GhostColorMixin {
    private static final String RENDER = "render(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;"
        + "Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V";

    @ModifyArg(method = RENDER,
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;submitModel(Lnet/minecraft/client/model/Model;"
            + "Ljava/lang/Object;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/RenderLayer;IIILnet/minecraft/client/texture/Sprite;"
            + "ILnet/minecraft/client/render/command/ModelCommandRenderer$CrumblingOverlayCommand;)V"), index = 6)
    private int whitevisuals$ghostColor(int color) {
        return Ghost.color != 0 ? Ghost.color : color;
    }
}
