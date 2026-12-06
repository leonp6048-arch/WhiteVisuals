package de.whitevisuals.mixin;

import de.whitevisuals.SwordLook;
import net.minecraft.client.item.ItemModelManager;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.HeldItemContext;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Schwert-Designs: das Item-Modell jedes eigenen Schwerts auf whitevisuals:sword_<Design> umlenken (siehe SwordLook) */
@Mixin(ItemModelManager.class)
abstract class SwordModelMixin {
    @ModifyVariable(method = "update", at = @At(value = "STORE", ordinal = 0))
    private Identifier whitevisuals$sword(Identifier model, ItemRenderState state, ItemStack stack, ItemDisplayContext context, World world, HeldItemContext holder, int seed) {
        return SwordLook.model(stack, holder, model);
    }
}
