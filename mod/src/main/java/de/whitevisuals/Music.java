package de.whitevisuals;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Base64;
import java.util.Locale;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

/**
 * Musik in der Island-Leiste (Untermodul „island.music“, nur Windows): was gerade am PC läuft (Spotify, Browser, …)
 * mit Cover, Titel und Interpret. Ein kleiner PowerShell-Helfer (assets/whitevisuals/media.ps1) liest die
 * Windows-Mediensteuerung und schreibt JSON-Zeilen; er läuft nur, solange das Untermodul an ist, und endet mit dem Spiel.
 */
final class Music {
    record Track(String title, String artist, boolean playing) {}

    private static final Track NONE = new Track("", "", false);
    private static final Identifier COVER = Identifier.of("whitevisuals", "dynamic/music_cover");
    private static volatile Process process;
    private static volatile Track track = NONE;
    /** Neues Cover aus dem Helfer, wird im Render-Thread zur Textur */
    private static volatile byte[] pendingCover;
    private static boolean hasCover;
    private static long startedAt, changedAt;

    private Music() {}

    static boolean supported() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    /** Helfer starten oder beenden; gefahrlos jedes Bild aufrufbar */
    static void want(boolean on) {
        on &= supported();
        if (process != null && !process.isAlive()) {
            process = null;
            track = NONE;
            pendingCover = new byte[0];
        }
        if (on == (process != null)) return;
        if (!on) {
            process.destroy();
            pendingCover = new byte[0];
            process = null;
            track = NONE;
            return;
        }
        long now = System.currentTimeMillis();
        if (now - startedAt < 10_000) return; // nach Absturz nicht dauernd neu starten
        startedAt = now;
        try {
            Path script = FabricLoader.getInstance().getGameDir().resolve("whitevisuals").resolve("media.ps1");
            Files.createDirectories(script.getParent());
            try (InputStream in = Music.class.getResourceAsStream("/assets/whitevisuals/media.ps1")) {
                if (in == null) return;
                Files.copy(in, script, StandardCopyOption.REPLACE_EXISTING);
            }
            Process started = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
                "-WindowStyle", "Hidden", "-File", script.toString(), String.valueOf(ProcessHandle.current().pid()))
                .redirectError(ProcessBuilder.Redirect.DISCARD).start();
            process = started;
            Thread reader = new Thread(() -> read(started), "whitevisuals-music");
            reader.setDaemon(true);
            reader.start();
        } catch (Exception error) {
            process = null; // ohne PowerShell einfach keine Musik
        }
    }

    private static void read(Process from) {
        try (BufferedReader lines = new BufferedReader(new InputStreamReader(from.getInputStream(), StandardCharsets.UTF_8))) {
            for (String line; (line = lines.readLine()) != null && from == process; ) accept(line);
        } catch (Exception ended) {
            // Helfer beendet
        }
        if (from == process) track = NONE;
    }

    /** Eine Zeile des Helfers übernehmen (auch für Tests ohne Prozess) */
    static void accept(String line) {
        try {
            JsonObject o = JsonParser.parseString(line).getAsJsonObject();
            Track next = new Track(clip(o.get("title").getAsString()), clip(o.get("artist").getAsString()), o.get("playing").getAsBoolean());
            String cover = o.has("cover") ? o.get("cover").getAsString() : "";
            if (!cover.isEmpty() && cover.length() < 200_000) pendingCover = Base64.getDecoder().decode(cover);
            else if (!next.title().equals(track.title()) || !next.artist().equals(track.artist())) pendingCover = new byte[0]; // neuer Titel ohne Bild: altes weg
            if (!next.equals(track)) changedAt = System.currentTimeMillis();
            track = next;
        } catch (Exception broken) {
            // kaputte Zeile überspringen
        }
    }

    private static String clip(String text) {
        String clean = text.replaceAll("\\p{Cntrl}", "").strip();
        return clean.length() > 80 ? clean.substring(0, 80) : clean;
    }

    static Track track() {
        return track;
    }

    /** Läuft etwas, das angezeigt werden soll? */
    static boolean showing() {
        return process != null && !track.title().isEmpty();
    }

    /** Neues Cover als Textur anlegen (Render-Thread) */
    private static void upload() {
        byte[] png = pendingCover;
        if (png == null) return;
        pendingCover = null;
        var textures = MinecraftClient.getInstance().getTextureManager();
        if (png.length == 0) {
            if (hasCover) textures.destroyTexture(COVER);
            hasCover = false;
            return;
        }
        try {
            NativeImage image = NativeImage.read(png);
            textures.registerTexture(COVER, new NativeImageBackedTexture(() -> "whitevisuals music cover", image));
            hasCover = true;
        } catch (Exception broken) {
            hasCover = false;
        }
    }

    /**
     * Dritte Island-Zeile, mittig bei y: Cover, Titel (fett), Interpret und ein kleiner Pegel, der nur bei Wiedergabe tanzt.
     * Liefert die Breite der Karte.
     */
    static float draw(DrawContext context, int screen, float y, int color, float opacity) {
        upload();
        Track now = track;
        String artist = now.artist().isEmpty() ? "" : now.artist();
        int max = Math.clamp(screen - 68, 42, 205);
        String title = fit(now.title(), artist.isEmpty() ? max : (int)(max * 0.67), true);
        artist = fit(artist, max - Ui.boldWidth(title) - 8, false);
        float text = Ui.boldWidth(title) + (artist.isEmpty() ? 0 : 6 + Ui.width(artist));
        float w = 8 + 13 + 6 + text + 8 + 11 + 8, h = 17;
        float x = Math.round((screen - w) / 2);
        // beim Titelwechsel kurz aufleuchten wie die Dynamic Island
        float flash = Math.max(0, 1 - (System.currentTimeMillis() - changedAt) / 600f);
        Ui.card(context, x, y, w, h, 8.5f, color, Math.min(1, opacity + flash * 0.15f));
        if (hasCover) {
            context.drawTexture(RenderPipelines.GUI_TEXTURED, COVER, Math.round(x + 6), Math.round(y + 2), 0, 0, 13, 13, 64, 64, 64, 64, 0xFFFFFFFF);
        } else {
            Ui.round(context, x + 6, y + 2, 13, 13, 4, Ui.alpha(color, 0.25f));
            Ui.icon(context, Ui.Icon.NOTE, x + 8, y + 4, 9, 0xFF000000 | color);
        }
        float tx = x + 8 + 13 + 6;
        Ui.bold(context, title, tx, y + 4.5f, now.playing() ? 0xFFFFFFFF : 0xFF9A9AA4);
        if (!artist.isEmpty()) Ui.text(context, artist, tx + Ui.boldWidth(title) + 6, y + 4.5f, 0xFF9A9AA4);
        // Pegel: vier Balken, ruhig bei Pause
        float bx = x + w - 8 - 11, base = y + h - 4;
        long t = System.currentTimeMillis();
        for (int i = 0; i < 4; i++) {
            float level = now.playing() ? 0.35f + 0.65f * (0.5f + 0.5f * (float) Math.sin(t / (140f + i * 37f) + i * 1.7f)) : 0.25f;
            float bh = 9 * level;
            Ui.round(context, bx + i * 3, base - bh, 1.6f, bh, 0.8f, 0xFF000000 | color);
        }
        return w;
    }

    /** Text kürzen, bis er in die Breite passt (mit …) */
    private static String fit(String value, int width, boolean bold) {
        if (width < 12) return "";
        String out = value;
        while (out.length() > 1 && (bold ? Ui.boldWidth(out) : Ui.width(out)) > width) out = out.substring(0, out.length() - 2) + "…";
        return out;
    }
}
