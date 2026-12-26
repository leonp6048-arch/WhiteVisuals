package de.whitevisuals.mixin;

import de.whitevisuals.Ghost;
import de.whitevisuals.PlayerStyle;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Kill-Effekt „Geist“ und Spieler-Look: Während WhiteVisuals die Gestalt eines getöteten Wesens oder einen anderen Spieler
 * im gewählten Look zeichnet, bekommt das Modell Farbe und Durchsichtigkeit des Effekts statt des normalen Weiß.
 */
@Mixin(LivingEntityRenderer.class)
abstract class GhostColorMixin {
    private static final String RENDER = "render(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;"
        + "Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V";

    /** Ob der Look für das gerade gezeichnete Modell gesetzt wurde (dann am Ende zurücksetzen) */
    @Unique
    private static boolean whitevisuals$styled;

    @Inject(method = RENDER, at = @At("HEAD"))
    private void whitevisuals$styleStart(LivingEntityRenderState state, MatrixStack matrices, OrderedRenderCommandQueue queue, CameraRenderState camera, CallbackInfo info) {
        if (Ghost.color != 0) return;
        int color = PlayerStyle.color(state);
        if (color == 0) return;
        // durchsichtiger Weg des Spiels; der Zustand wird jedes Bild neu gefüllt, also nichts dauerhaft verändert
        state.invisible = true;
        state.invisibleToPlayer = false;
        Ghost.color = color;
        whitevisuals$styled = true;
    }

    @Inject(method = RENDER, at = @At("RETURN"))
    private void whitevisuals$styleEnd(LivingEntityRenderState state, MatrixStack matrices, OrderedRenderCommandQueue queue, CameraRenderState camera, CallbackInfo info) {
        if (!whitevisuals$styled) return;
        whitevisuals$styled = false;
        Ghost.color = 0;
    }

    @ModifyArg(method = RENDER,
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;submitModel(Lnet/minecraft/client/model/Model;"
            + "Ljava/lang/Object;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/RenderLayer;IIILnet/minecraft/client/texture/Sprite;"
            + "ILnet/minecraft/client/render/command/ModelCommandRenderer$CrumblingOverlayCommand;)V"), index = 6)
    private int whitevisuals$ghostColor(int color) {
        return Ghost.color != 0 ? Ghost.color : color;
    }
}
