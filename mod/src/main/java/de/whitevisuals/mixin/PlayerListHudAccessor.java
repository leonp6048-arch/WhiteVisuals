package de.whitevisuals.mixin;

import net.minecraft.client.gui.hud.PlayerListHud;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Kopf- und Fußzeile der TAB-Liste (FT Helper: Anarchie-Nummer, Ereignis-Hinweise) */
@Mixin(PlayerListHud.class)
public interface PlayerListHudAccessor {
    @Accessor("header")
    Text whitevisuals$header();

    @Accessor("footer")
    Text whitevisuals$footer();
}
