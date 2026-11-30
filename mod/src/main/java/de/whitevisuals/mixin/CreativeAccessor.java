package de.whitevisuals.mixin;

import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.item.ItemGroup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Gewählter Reiter im Kreativ-Inventar */
@Mixin(CreativeInventoryScreen.class)
public interface CreativeAccessor {
    @Accessor("selectedTab")
    static ItemGroup whitevisuals$tab() {
        throw new AssertionError();
    }
}
