package de.whitevisuals.mixin;

import java.util.List;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.client.gui.hud.ChatHudLine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Sichtbare Chatzeilen und ihre Maße (für „Nachricht kopieren“) */
@Mixin(ChatHud.class)
interface ChatHudAccessor {
    @Accessor("visibleMessages")
    List<ChatHudLine.Visible> whitevisuals$lines();

    @Accessor("scrolledLines")
    int whitevisuals$scrolled();

    @Invoker("getChatScale")
    double whitevisuals$scale();

    @Invoker("getLineHeight")
    int whitevisuals$lineHeight();
}
