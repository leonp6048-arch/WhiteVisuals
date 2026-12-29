package de.whitevisuals;

import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.EntityHitResult;

/**
 * Tape Mouse für Farmen: klickt alle paar Ticks die gewählte Maustaste, solange das Modul an ist. Nie auf Spieler und nie im
 * PvP-Modus, damit es kein Auto-Clicker für Kämpfe wird. Nach dem Verlassen der Welt ist es aus.
 */
final class TapeMouse {
    private static int wait;
    private static boolean running;

    private TapeMouse() {}

    static void tick(MinecraftClient client, Settings settings) {
        if (!settings.enabled("tapemouse") || client.player == null) {
            if (running && client.world == null && settings.chosen("tapemouse")) {
                settings.toggle("tapemouse");
                settings.save();
            }
            running = false;
            wait = 0;
            return;
        }
        running = true;
        if (++wait < Math.round(settings.number("tapemouse.tmdelay"))) return;
        if (client.currentScreen != null && !(client.currentScreen instanceof ChatScreen)) return;
        if (client.player.isDead() || PvpGuard.left() > 0 || client.crosshairTarget instanceof EntityHitResult hit && hit.getEntity() instanceof PlayerEntity) return;
        wait = 0;
        KeyBinding button = settings.get("tapemouse.tmbutton").equals("tmright") ? client.options.useKey : client.options.attackKey;
        KeyBinding.onKeyPressed(KeyBindingHelper.getBoundKeyOf(button)); // wie ein echter Druck, das Spiel verarbeitet ihn im nächsten Tick
    }
}
