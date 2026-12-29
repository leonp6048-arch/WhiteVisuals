package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.util.memory.ObjectPool;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    @Shadow @Final private MinecraftClient client;
    @Shadow @Final private ObjectPool pool;

    // Fullbright mit Shaderpack: Iris gibt diesen Wert als Uniform „nightVision“ an das Pack weiter
    @Inject(method = "getNightVisionStrength", at = @At("HEAD"), cancellable = true)
    private static void whitevisuals$nightVision(net.minecraft.entity.LivingEntity entity, float tickProgress,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Float> info) {
        if (Visuals.nightVision(entity)) info.setReturnValue(1f);
    }

    // Chest View: während der Kamerafahrt keine Hand (vor beforeHand, damit beide Hälften entfallen)
    @Inject(method = "renderHand", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$noHand(float tickProgress, boolean sleeping, Matrix4f positionMatrix, CallbackInfo info) {
        if (de.whitevisuals.ChestView.camera() > 0) info.cancel();
    }

    // Welt ohne Hand merken: die Glas-Hand zeigt, was dahinter liegt
    @Inject(method = "renderHand", at = @At("HEAD"))
    private void whitevisuals$beforeHand(float tickProgress, boolean sleeping, Matrix4f positionMatrix, CallbackInfo info) {
        Visuals.beforeHand(client);
    }

    @Inject(method = "renderHand", at = @At("TAIL"))
    private void whitevisuals$handShader(float tickProgress, boolean sleeping, Matrix4f positionMatrix, CallbackInfo info) {
        Visuals.afterHand(client, pool);
    }

    // Nur das Sichtfeld der Welt, nicht das der Hand
    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void whitevisuals$zoom(net.minecraft.client.render.Camera camera, float tickProgress, boolean changingFov,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Float> info) {
        if (changingFov) info.setReturnValue(Visuals.fov(info.getReturnValue()));
    }

    // Modulmenü: unscharf nur hinter den Karten statt im ganzen Bild
    @Inject(method = "renderBlur", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$panelBlur(CallbackInfo info) {
        if (client.currentScreen instanceof de.whitevisuals.MenuScreen menu && menu.blurPanels(pool)) info.cancel();
        if (Visuals.wheelGlass(client, pool)) info.cancel();
    }

    // Vor dem Leeren der Tiefe für die Hand: mit Iris steht die Hand hier noch im Tiefenpuffer
    @Inject(method = "renderWorld", at = @At(value = "INVOKE",
        target = "Lcom/mojang/blaze3d/systems/CommandEncoder;clearDepthTexture(Lcom/mojang/blaze3d/textures/GpuTexture;D)V"))
    private void whitevisuals$irisHand(RenderTickCounter tickCounter, CallbackInfo info) {
        Visuals.beforeHandClear(client, pool);
    }

    @Inject(method = "renderWorld", at = @At("TAIL"))
    private void whitevisuals$worldShader(RenderTickCounter tickCounter, CallbackInfo info) {
        Visuals.afterWorld(client, pool);
    }
}
