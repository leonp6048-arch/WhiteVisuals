package de.whitevisuals;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.Channels;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;

/**
 * Discord Rich Presence über die lokale Schnittstelle der Discord-App (Named Pipe bzw. Unix-Socket), ohne Zusatzbibliothek.
 * Nutzt die Anwendung „WhiteVisuals“ (APP_ID, Bild-Schlüssel „logo“); eine eigene ID in whitevisuals/discord.txt ersetzt sie.
 */
final class Discord {
    private final Settings settings;
    private final long started = System.currentTimeMillis() / 1000;
    private InputStream in;
    private OutputStream out;
    private RandomAccessFile pipe;
    private String shown;
    private int timer;
    private long retryAt;

    Discord(Settings settings) {
        this.settings = settings;
        Runtime.getRuntime().addShutdownHook(new Thread(this::close, "whitevisuals-discord-close"));
    }

    /** Pro Tick; arbeitet jede Sekunde, sendet nur bei Änderungen */
    void tick(MinecraftClient client) {
        if (++timer < 20) return;
        timer = 0;
        if (!settings.enabled("discord")) {
            close();
            return;
        }
        if (out == null && !connect(appId())) return;
        JsonObject activity = activity(client);
        String text = activity.toString();
        if (text.equals(shown)) return;
        JsonObject args = new JsonObject();
        args.addProperty("pid", ProcessHandle.current().pid());
        args.add("activity", activity);
        if (send(1, command(args))) shown = text;
    }

    private JsonObject activity(MinecraftClient client) {
        JsonObject activity = new JsonObject();
        String details;
        if (client.world == null) details = tr("whitevisuals.discord.menu");
        else if (client.isInSingleplayer()) details = tr("whitevisuals.discord.single");
        else if (settings.on("discord.server") && client.getCurrentServerEntry() != null) {
            details = tr("whitevisuals.discord.server") + " " + client.getCurrentServerEntry().address;
        } else details = tr("whitevisuals.discord.multi");
        activity.addProperty("details", details);
        if (settings.on("discord.modules")) {
            long count = Catalog.MODULES.keySet().stream().filter(id -> !id.equals("layout") && settings.enabled(id)).count();
            activity.addProperty("state", count + " " + tr("whitevisuals.discord.modules"));
        }
        if (settings.on("discord.playtime")) {
            JsonObject times = new JsonObject();
            times.addProperty("start", started);
            activity.add("timestamps", times);
        }
        JsonObject assets = new JsonObject();
        assets.addProperty("large_image", "logo");
        assets.addProperty("large_text", "WhiteVisuals");
        activity.add("assets", assets);
        return activity;
    }

    private static String tr(String key) {
        return net.minecraft.text.Text.translatable(key).getString();
    }

    private static JsonObject command(JsonObject args) {
        JsonObject command = new JsonObject();
        command.addProperty("cmd", "SET_ACTIVITY");
        command.add("args", args);
        command.addProperty("nonce", UUID.randomUUID().toString());
        return command;
    }

    /** Discord-Anwendung „WhiteVisuals“ (öffentliche ID, kein Geheimnis) */
    private static final String APP_ID = "1576532558462591107";

    /** Eigene ID aus whitevisuals/discord.txt (Instanz, dann .minecraft), sonst die von WhiteVisuals */
    private static String appId() {
        try {
            Path game = FabricLoader.getInstance().getGameDir();
            Path file = game.resolve("whitevisuals").resolve("discord.txt");
            if (!Files.isRegularFile(file) && game.getParent() != null && game.getParent().getParent() != null) {
                file = game.getParent().getParent().resolve("whitevisuals").resolve("discord.txt");
            }
            if (!Files.isRegularFile(file)) return APP_ID;
            String id = Files.readString(file).trim();
            return id.matches("\\d{15,25}") ? id : APP_ID;
        } catch (IOException error) {
            return APP_ID;
        }
    }

    private boolean connect(String id) {
        if (System.currentTimeMillis() < retryAt) return false;
        retryAt = System.currentTimeMillis() + 15_000; // Discord nicht offen: in 15 s wieder versuchen
        for (int slot = 0; slot < 10; slot++) {
            try {
                if (System.getProperty("os.name").toLowerCase().contains("win")) {
                    // Windows-Pipe ohne Lese-Thread: ein wartendes Lesen würde das Schreiben blockieren
                    pipe = new RandomAccessFile("\\\\.\\pipe\\discord-ipc-" + slot, "rw");
                    in = Channels.newInputStream(pipe.getChannel());
                    out = Channels.newOutputStream(pipe.getChannel());
                } else {
                    String dir = System.getenv("XDG_RUNTIME_DIR");
                    if (dir == null) dir = System.getenv("TMPDIR");
                    if (dir == null) dir = "/tmp";
                    SocketChannel channel = SocketChannel.open(UnixDomainSocketAddress.of(Path.of(dir, "discord-ipc-" + slot)));
                    in = Channels.newInputStream(channel);
                    out = Channels.newOutputStream(channel);
                }
            } catch (Exception error) {
                continue;
            }
            JsonObject hello = new JsonObject();
            hello.addProperty("v", 1);
            hello.addProperty("client_id", id);
            if (!send(0, hello)) continue;
            shown = null;
            if (pipe != null) return true; // Windows: Antworten verwirft drain() vor jedem Senden
            // Unix: Antworten in eigenem Thread lesen und verwerfen, damit die Leitung nicht voll läuft
            InputStream stream = in;
            Thread reader = new Thread(() -> {
                byte[] buffer = new byte[4096];
                try {
                    while (stream.read(buffer) >= 0) { /* nichts zu tun */ }
                } catch (IOException ignored) {
                    // Verbindung zu
                }
            }, "whitevisuals-discord");
            reader.setDaemon(true);
            reader.start();
            return true;
        }
        return false;
    }

    /** Ein Rahmen: Opcode und Länge als Little-Endian-int, dann JSON */
    private synchronized boolean send(int opcode, JsonObject body) {
        if (out == null) return false;
        drain();
        byte[] json = body.toString().getBytes(StandardCharsets.UTF_8);
        ByteBuffer frame = ByteBuffer.allocate(8 + json.length).order(ByteOrder.LITTLE_ENDIAN);
        frame.putInt(opcode).putInt(json.length).put(json);
        try {
            out.write(frame.array());
            out.flush();
            return true;
        } catch (IOException error) {
            disconnect();
            return false;
        }
    }

    /** Windows: wartende Antworten von Discord lesen und verwerfen (length() = lesbare Bytes einer Pipe) */
    private void drain() {
        if (pipe == null) return;
        try {
            byte[] buffer = new byte[4096];
            for (long left = pipe.length(); left > 0; left = pipe.length()) pipe.read(buffer, 0, (int) Math.min(buffer.length, left));
        } catch (IOException ignored) {
            // wird beim Schreiben erkannt
        }
    }

    /** Status in Discord leeren und Verbindung schließen (Modul aus oder Spiel beendet) */
    synchronized void close() {
        if (out == null) return;
        JsonObject args = new JsonObject();
        args.addProperty("pid", ProcessHandle.current().pid());
        send(1, command(args));
        disconnect();
    }

    private synchronized void disconnect() {
        try {
            if (out != null) out.close();
            if (in != null) in.close();
        } catch (IOException ignored) {
            // schon zu
        }
        in = null;
        out = null;
        pipe = null;
        shown = null;
    }
}
