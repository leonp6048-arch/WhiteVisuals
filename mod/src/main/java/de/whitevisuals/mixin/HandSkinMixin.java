package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.Dilation;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Modul „handskin“: Handschuhe, Rüstung oder Ärmel über dem eigenen Arm in der Ich-Ansicht. Ein eigener, etwas dickerer Arm
 * (wie eine Rüstungsschicht) mit Überzugs-Textur im Skin-Raster (tools/hands.py) liegt über Skin und Ärmelschicht.
 */
@Mixin(PlayerEntityRenderer.class)
abstract class HandSkinMixin {
    /** [klassisch, schmal], einmal gebaut */
    @Unique private static ModelPart[] whitevisuals$roots;

    @Inject(method = "renderArm", at = @At("TAIL"))
    private void whitevisuals$skin(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, Identifier skin, ModelPart arm, boolean sleeve, CallbackInfo info) {
        Identifier overlay = Visuals.handSkin();
        var player = MinecraftClient.getInstance().player;
        if (overlay == null || player == null) return;
        if (whitevisuals$roots == null) whitevisuals$roots = new ModelPart[] {
            TexturedModelData.of(PlayerEntityModel.getTexturedModelData(new Dilation(0.35f), false), 64, 64).createModel(),
            TexturedModelData.of(PlayerEntityModel.getTexturedModelData(new Dilation(0.35f), true), 64, 64).createModel()};
        PlayerEntityModel model = (PlayerEntityModel) ((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel();
        boolean slim = player.getSkin().model() == net.minecraft.entity.player.PlayerSkinType.SLIM;
        ModelPart ours = whitevisuals$roots[slim ? 1 : 0].getChild(arm == model.rightArm ? "right_arm" : "left_arm");
        ours.setTransform(arm.getTransform());
        queue.submitModelPart(ours, matrices, RenderLayers.entityTranslucent(overlay), light, OverlayTexture.DEFAULT_UV, null);
    }
}
