package de.whitevisuals.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.session.Session;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Konto wechseln: die Sitzung des Spiels ersetzen */
@Mixin(MinecraftClient.class)
public interface MinecraftClientAccessor {
    @Mutable
    @Accessor("session")
    void whitevisuals$setSession(Session session);

    /** Fast XP: Pause bis zum nächsten Wurf durch das Spiel selbst */
    @Accessor("itemUseCooldown")
    void whitevisuals$setItemUseCooldown(int ticks);
}
