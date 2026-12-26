package de.whitevisuals.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import de.whitevisuals.Packs;
import net.minecraft.client.render.entity.equipment.EquipmentModel;
import net.minecraft.client.render.entity.equipment.EquipmentRenderer;
import net.minecraft.item.equipment.EquipmentAsset;
import net.minecraft.registry.RegistryKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Resource Packs: die getragene Rüstung des eigenen Spielers bekommt das Rüstungsbild der gewählten Farbwelt (siehe Packs.armor) */
@Mixin(EquipmentRenderer.class)
abstract class PacksMixin {
    @ModifyVariable(method = "render(Lnet/minecraft/client/render/entity/equipment/EquipmentModel$LayerType;Lnet/minecraft/registry/RegistryKey;"
        + "Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/util/math/MatrixStack;"
        + "Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;ILnet/minecraft/util/Identifier;II)V", at = @At("HEAD"), argsOnly = true)
    private RegistryKey<EquipmentAsset> whitevisuals$armor(RegistryKey<EquipmentAsset> asset, @Local(argsOnly = true) EquipmentModel.LayerType type,
                                                          @Local(argsOnly = true) Object state) {
        return Packs.armor(asset, type, state);
    }
}
