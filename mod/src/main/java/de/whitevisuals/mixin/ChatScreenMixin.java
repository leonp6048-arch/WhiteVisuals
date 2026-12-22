package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.client.gui.hud.ChatHudLine;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Chat Helper: Rechtsklick auf eine Nachricht kopiert sie ganz, auch wenn sie über mehrere Zeilen geht */
@Mixin(ChatScreen.class)
abstract class ChatScreenMixin {
    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$copy(Click click, boolean doubled, CallbackInfoReturnable<Boolean> info) {
        if (click.button() != 1 || !Visuals.chatOption("copy")) return;
        MinecraftClient client = MinecraftClient.getInstance();
        ChatHud hud = client.inGameHud.getChatHud();
        ChatHudAccessor chat = (ChatHudAccessor) hud;
        List<ChatHudLine.Visible> lines = chat.whitevisuals$lines();
        double scale = chat.whitevisuals$scale();
        double up = (client.getWindow().getScaledHeight() - 40 - click.y()) / scale / chat.whitevisuals$lineHeight();
        int at = (int) Math.floor(up) + chat.whitevisuals$scrolled();
        if (up < 0 || up >= hud.getVisibleLineCount() || at >= lines.size() || click.x() > ChatHud.getWidth(client.options.getChatWidth().getValue()) * scale + 12) return;
        int first = at, last = at; // Liste: neueste Zeile vorn, das Ende einer Nachricht ist markiert
        while (last > 0 && !lines.get(last).endOfEntry()) last--;
        while (first + 1 < lines.size() && !lines.get(first + 1).endOfEntry()) first++;
        StringBuilder text = new StringBuilder();
        for (int i = first; i >= last; i--) {
            if (i < first) text.append(' ');
            lines.get(i).content().accept((index, style, code) -> {
                text.appendCodePoint(code);
                return true;
            });
        }
        client.keyboard.setClipboard(text.toString().replaceFirst("^\\d\\d:\\d\\d(:\\d\\d)?  ", "").replaceFirst("^▌ ", "").trim());
        client.inGameHud.setOverlayMessage(Text.translatable("whitevisuals.chat.copied"), false);
        info.setReturnValue(true);
    }
}
