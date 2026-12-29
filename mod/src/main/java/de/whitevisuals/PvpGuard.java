package de.whitevisuals;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;

/**
 * Kein Anarchie-Wechsel im PvP-Modus: FunTime tötet beim Verlassen, die Sachen sind weg. Gesperrt sind /an<Nummer>, der Doppelklick
 * im Events-Fenster und Klicks auf eine Anarchie in Server-Menüs. Die Restzeit nennt der Server (Bossleiste, Zeile über der
 * Hotbar, Chat); nennt er keine, gelten 30 Sekunden ab dem letzten Treffer mit Schaden zwischen Spielern. Modul „Safe Mode“.
 */
public final class PvpGuard {
    private static final long HIT_MS = 30_000;
    private static final Pattern PVP = Pattern.compile("[pр][vв][pр]|пвп");
    private static final Pattern TIME = Pattern.compile("(\\d{1,2}):(\\d{2})|(\\d{1,3})");
    private static final Pattern WAIT = Pattern.compile("(?:[pр][vв][pр]|пвп).*?подождите\\s+(\\d{1,3})\\s*сек");
    private static final Pattern COMMAND = Pattern.compile("^an[-#]?\\d{1,4}(\\s|$)");
    private static final Pattern MENU = Pattern.compile("анархи[а-я]*[\\s#№:-]*\\d{1,4}|anarchy[\\s#:-]*\\d{1,4}");

    private static long until;
    /** Beim letzten Tick war die PvP-Leiste des Servers da: verschwindet sie, ist der Modus vorbei */
    private static boolean bar;
    private static String said = "";
    /** Zuletzt geschlagener Spieler: zählt erst, wenn der Server Schaden meldet (in Safe Zones kommt keiner) */
    private static PlayerEntity struck;
    private static long struckAt;

    private PvpGuard() {}

    /** Eigener Schlag auf jemanden */
    static void attacked(Entity other) {
        if (!(other instanceof PlayerEntity player)) return;
        struck = player;
        struckAt = System.currentTimeMillis();
    }

    /** Treffer mit Schaden zwischen Spielern, egal in welche Richtung. Freunde und Gruppe zählen nicht: Spaßkämpfe, der Server startet dort keinen PvP-Modus */
    private static void hit(Entity other) {
        if (other instanceof PlayerEntity player && !Dummy.is(other) && other != MinecraftClient.getInstance().player && !Visuals.friend(player) && !Visuals.grouped(player)) until = Math.max(until, System.currentTimeMillis() + HIT_MS);
    }

    /** Jeder Tick */
    static void tick(MinecraftClient client) {
        var player = client.player;
        if (client.world == null || player == null || player.isDead()) {
            until = 0;
            bar = false;
            struck = null;
            return;
        }
        if (player.hurtTime > 0 && player.hurtTime == player.maxHurtTime && player.getRecentDamageSource() != null) hit(player.getRecentDamageSource().getAttacker());
        long now = System.currentTimeMillis();
        if (struck != null && now - struckAt > 1000) struck = null; // so lange darf die Antwort des Servers dauern
        if (struck != null && struck.hurtTime > 0) {
            hit(struck);
            struck = null;
        }
        boolean shown = false;
        for (var boss : ((de.whitevisuals.mixin.BossBarHudAccessor) client.inGameHud.getBossBarHud()).whitevisuals$bars().values()) {
            int seconds = seconds(boss.getName().getString());
            if (seconds < 0) continue;
            shown = true;
            until = now + Math.max(1, seconds) * 1000L;
        }
        if (bar && !shown) until = 0;
        bar = shown;
        var overlay = (de.whitevisuals.mixin.InGameHudAccessor) client.inGameHud;
        if (!shown && overlay.whitevisuals$overlayRemaining() > 0 && overlay.whitevisuals$overlay() != null) {
            String line = overlay.whitevisuals$overlay().getString();
            int seconds = line.equals(said) ? -1 : seconds(line);
            // dieselbe Zeile bleibt stehen: nur neu setzen, wenn sie sich ändert
            if (seconds > 0) until = now + seconds * 1000L;
            if (seconds >= 0) said = line;
        }
    }

    /** Jede Chatzeile (ChatMixin): „Вы не можете открывать эндер-сундуки в PvP. Подождите 25 сек.“ */
    public static void chat(String line) {
        int seconds = wait(line);
        if (seconds > 0) until = System.currentTimeMillis() + seconds * 1000L;
    }

    /** Spieler-Chat zählt nicht */
    private static int wait(String line) {
        if (line.contains("⇨") || line.contains("»")) return -1;
        Matcher m = WAIT.matcher(FtHelper.plain(line, false));
        return m.find() ? Integer.parseInt(m.group(1)) : -1;
    }

    /** PvP-Anzeige des Servers: genannte Restzeit, 0 = ohne Zeit, -1 = keine PvP-Anzeige */
    private static int seconds(String text) {
        String plain = FtHelper.plain(text, false);
        if (!PVP.matcher(plain).find()) return -1;
        Matcher m = TIME.matcher(plain);
        if (!m.find()) return 0;
        return m.group(3) != null ? Integer.parseInt(m.group(3)) : Integer.parseInt(m.group(1)) * 60 + Integer.parseInt(m.group(2));
    }

    /** Sekunden, die der Wechsel noch gesperrt ist, 0 = frei */
    static long left() {
        if (Visuals.settings == null) return 0;
        return Math.max(0, (until - System.currentTimeMillis() + 999) / 1000);
    }

    /** Safe Mode an und noch im PvP-Modus */
    static boolean active() {
        return left() > 0 && Visuals.on("safemode");
    }

    static Text message(long left) {
        return Text.translatable("whitevisuals.events.pvp", left);
    }

    /** Befehl zurückhalten? */
    static boolean blocks(String command) {
        return COMMAND.matcher(command.strip().toLowerCase(java.util.Locale.ROOT)).find() && stop();
    }

    /** Klick auf eine Anarchie in einem Server-Menü zurückhalten? */
    public static boolean blocks(ItemStack stack) {
        if (stack.isEmpty() || !active()) return false;
        StringBuilder text = new StringBuilder(stack.getName().getString());
        var lore = stack.get(net.minecraft.component.DataComponentTypes.LORE);
        if (lore != null) for (Text line : lore.lines()) text.append('\n').append(line.getString());
        return MENU.matcher(FtHelper.plain(text.toString(), false)).find() && stop();
    }

    /** true = gesperrt, mit Hinweis oben in der Mitte */
    static boolean stop() {
        if (!active()) return false;
        Notices.locked();
        Sounds.play(false, MinecraftClient.getInstance().options.getSoundVolume(net.minecraft.sound.SoundCategory.MASTER));
        return true;
    }

    /** Selbsttest (SelfCheck) */
    static void check() {
        if (seconds("PvP-режим: 27 сек") != 27 || seconds("ᴘᴠᴘ 0:15") != 15 || seconds("Режим ПВП") != 0 || seconds("Вулкан через 5 минут") != -1) throw new IllegalStateException("PvP-Sperre: Leiste");
        if (wait("13:25  ⚠ Вы не можете открывать эндер-сундуки в PvP. Подождите 25 сек.") != 25 || wait("Ⓖ Name ⇨ pvp подождите 25 сек") != -1) throw new IllegalStateException("PvP-Sperre: Chat");
        if (!COMMAND.matcher("an305").find() || !COMMAND.matcher("an-305").find() || COMMAND.matcher("anvil").find() || COMMAND.matcher("ah sell 5").find()) throw new IllegalStateException("PvP-Sperre: Befehl");
        if (!MENU.matcher("анархия #305").find() || MENU.matcher("алмазный меч 5").find()) throw new IllegalStateException("PvP-Sperre: Menü");
    }
}
