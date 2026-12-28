package de.whitevisuals;

import java.util.regex.Pattern;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

/** Chat-Befehl „.gps x z“ oder „.gps x y z“: ein eigenes Ziel in derselben Anzeige wie die Events; „.gps off“ beendet es. Geht nie an den Server */
final class Gps {
    private static final Pattern NUMBER = Pattern.compile("-?\\d{1,8}(?:\\.\\d+)?");

    /** Aktuelles Ziel oder null; gilt bis „.gps off“ oder Spielende */
    static Waypoints.Point target;

    private Gps() {}

    /** true = Befehl, nicht senden */
    static boolean command(MinecraftClient client, String message) {
        String text = message.strip().toLowerCase(java.util.Locale.ROOT);
        if (client.player == null || !text.matches("\\.gps(\\s.*)?")) return false;
        String rest = text.substring(4).strip();
        double[] at = parse(rest);
        Text answer;
        if (at != null) {
            target = new Waypoints.Point(at[0], Double.isNaN(at[1]) ? client.player.getY() : at[1], at[2], "mark");
            answer = Text.translatable("whitevisuals.gps.set", Math.round(at[0]) + " " + Math.round(at[2]));
        } else if (rest.equals("off")) {
            target = null;
            answer = Text.translatable("whitevisuals.gps.off");
        } else answer = Text.translatable("whitevisuals.gps.help");
        client.inGameHud.getChatHud().addMessage(answer);
        return true;
    }

    /** Zwei Zahlen = x z (Höhe NaN), drei = x y z, sonst null; Kommas, Klammern und „x=“ stören nicht */
    static double[] parse(String text) {
        double[] n = NUMBER.matcher(text).results().mapToDouble(m -> Double.parseDouble(m.group())).toArray();
        return n.length == 2 ? new double[] {n[0], Double.NaN, n[1]} : n.length == 3 ? n : null;
    }
}
