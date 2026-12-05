package de.whitevisuals.mixin;

import net.minecraft.client.gui.screen.ingame.HandledScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lage und Größe eines Inventar-Fensters für das eigene Aussehen */
@Mixin(HandledScreen.class)
public interface HandledScreenAccessor {
    @Accessor("x") int whitevisuals$x();
    @Accessor("x") void whitevisuals$setX(int x);
    @Accessor("y") int whitevisuals$y();
    @Accessor("y") void whitevisuals$setY(int y);
    @Accessor("backgroundWidth") int whitevisuals$width();
    @Accessor("backgroundHeight") int whitevisuals$height();
}
