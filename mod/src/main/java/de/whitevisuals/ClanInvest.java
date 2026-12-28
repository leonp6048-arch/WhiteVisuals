package de.whitevisuals;

import net.minecraft.client.MinecraftClient;

/**
 * FunTime Helper: zahlt alle paar Minuten den eingestellten Betrag in die Clankasse (/clan invest). FunTime erlaubt das
 * (AutoClanInvest steht in der Liste der erlaubten Mods, Stand 26.12.2026). Von Haus aus aus, nur auf FunTime, nicht im PvP-Modus.
 */
final class ClanInvest {
    private static long due;

    private ClanInvest() {}

    static void tick(MinecraftClient client, Settings settings) {
        if (!settings.enabled("funtime") || !settings.on("funtime.invest") || !FtHelper.onFuntime()) {
            due = 0;
            return;
        }
        long now = System.currentTimeMillis(), wait = Math.round(settings.number("funtime.investevery")) * 60_000L;
        // erste Zahlung erst nach einer vollen Pause; ein kürzer gestellter Regler gilt sofort
        if (due == 0 || due > now + wait) due = now + wait;
        if (now < due || client.player == null || client.player.isDead() || PvpGuard.left() > 0) return;
        due = now + wait;
        client.player.networkHandler.sendChatCommand("clan invest " + Math.round(settings.number("funtime.investamount")) * 1000L);
    }
}
