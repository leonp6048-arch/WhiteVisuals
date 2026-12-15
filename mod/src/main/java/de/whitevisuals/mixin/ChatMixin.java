package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import java.util.List;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.client.gui.hud.ChatHudLine;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Chat: Uhrzeit (Chat Helper), gleiche Zeilen stapeln [x3], längerer Verlauf, Name Protect, Auto-GG */
@Mixin(ChatHud.class)
abstract class ChatMixin {
    @Shadow @Final private List<ChatHudLine> messages;
    @Shadow private void refresh() {}
    @Unique private String whitevisuals$last;
    @Unique private int whitevisuals$count;

    @ModifyVariable(method = "addMessage(Lnet/minecraft/text/Text;Lnet/minecraft/network/message/MessageSignatureData;Lnet/minecraft/client/gui/hud/MessageIndicator;)V",
        at = @At("HEAD"), argsOnly = true)
    private Text whitevisuals$line(Text message) {
        Visuals.autoGg(message);
        String raw = message.getString();
        de.whitevisuals.FtHelper.chat(raw);
        de.whitevisuals.RwHelper.chat(raw);
        if (Visuals.chatStack() && raw.equals(whitevisuals$last) && !messages.isEmpty()) {
            whitevisuals$count++;
            messages.remove(0); // neueste Zeile steht vorn
            refresh();
            message = message.copy().append(Text.literal(" [x" + whitevisuals$count + "]").formatted(Formatting.GRAY));
        } else {
            whitevisuals$last = raw;
            whitevisuals$count = 1;
        }
        return Visuals.chatLine(Visuals.protect(message));
    }

    @ModifyConstant(method = {"addMessage(Lnet/minecraft/client/gui/hud/ChatHudLine;)V", "addVisibleMessage"}, constant = @Constant(intValue = 100), require = 0)
    private int whitevisuals$history(int limit) {
        return Visuals.chatHistory(limit);
    }
}
