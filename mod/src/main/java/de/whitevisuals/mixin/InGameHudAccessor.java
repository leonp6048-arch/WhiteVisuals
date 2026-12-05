package de.whitevisuals.mixin;

import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Zeile über der Hotbar (Actionbar): FT Helper liest Ereignis-Hinweise daraus */
@Mixin(InGameHud.class)
public interface InGameHudAccessor {
    @Accessor("overlayMessage")
    Text whitevisuals$overlay();

    @Accessor("overlayRemaining")
    int whitevisuals$overlayRemaining();
}
