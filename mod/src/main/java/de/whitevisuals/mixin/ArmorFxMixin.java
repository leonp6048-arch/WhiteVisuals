package de.whitevisuals.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import de.whitevisuals.ArmorFx;
import net.minecraft.client.model.Model;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.command.ModelCommandRenderer;
import net.minecraft.client.render.command.RenderCommandQueue;
import net.minecraft.client.render.entity.equipment.EquipmentModel;
import net.minecraft.client.render.entity.equipment.EquipmentRenderer;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Rüstungs-Effekte (ArmorFx): Tönung des Rüstungsteils und eine Leuchtschicht direkt danach, auf derselben Form */
@Mixin(EquipmentRenderer.class)
abstract class ArmorFxMixin {
    private static final String RENDER = "render(Lnet/minecraft/client/render/entity/equipment/EquipmentModel$LayerType;Lnet/minecraft/registry/RegistryKey;"
        + "Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/util/math/MatrixStack;"
        + "Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;ILnet/minecraft/util/Identifier;II)V";

    /** Textur des gerade gezeichneten Rüstungsteils: Maske der Leuchtschicht (durchsichtige Stellen wie das Helm-Gesicht bleiben frei) */
    @Unique private Identifier whitevisuals$texture;

    @WrapOperation(method = RENDER, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/render/RenderLayers;armorCutoutNoCull(Lnet/minecraft/util/Identifier;)Lnet/minecraft/client/render/RenderLayer;"))
    private RenderLayer whitevisuals$texture(Identifier texture, Operation<RenderLayer> original) {
        whitevisuals$texture = texture;
        return original.call(texture);
    }

    @WrapOperation(method = RENDER, at = @At(value = "INVOKE", ordinal = 0,
        target = "Lnet/minecraft/client/render/command/RenderCommandQueue;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/RenderLayer;IIILnet/minecraft/client/texture/Sprite;ILnet/minecraft/client/render/command/ModelCommandRenderer$CrumblingOverlayCommand;)V"))
    private void whitevisuals$armor(RenderCommandQueue queue, Model<Object> model, Object state, MatrixStack matrices, RenderLayer layer, int light, int overlay,
                                    int color, Sprite sprite, int outline, ModelCommandRenderer.CrumblingOverlayCommand crumbling, Operation<Void> original,
                                    @Local(argsOnly = true) EquipmentModel.LayerType type, @Local(argsOnly = true) ItemStack stack) {
        boolean fx = ArmorFx.applies(type, state);
        original.call(queue, model, state, matrices, layer, light, overlay, fx ? ArmorFx.tint(color) : color, sprite, outline, crumbling);
        if (fx) ArmorFx.overlay(queue, model, state, matrices, whitevisuals$texture, stack);
    }
}
