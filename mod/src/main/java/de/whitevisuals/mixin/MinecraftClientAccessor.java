package de.whitevisuals.mixin;

import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Fast XP: Wartezeit des Spiels zwischen zwei Benutzungen bei gehaltenem Rechtsklick */
@Mixin(MinecraftClient.class)
public interface MinecraftClientAccessor {
    @Accessor("itemUseCooldown")
    void whitevisuals$setItemUseCooldown(int ticks);
}
