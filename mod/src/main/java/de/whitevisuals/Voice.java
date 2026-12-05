package de.whitevisuals;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.TargetDataLine;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.InputUtil;

/**
 * Gruppen-Sprachchat (Modul „group“): Push-to-talk, 16 kHz mono, µ-law in 40-ms-Paketen über die bestehende
 * Verbindung zum WhiteVisuals-Server, der nur an die Gruppe weiterreicht und nichts speichert.
 * Das Mikrofon ist nur offen, solange die Taste gehalten wird. Wiedergabe: alle Sprecher in einer Leitung gemischt.
 */
final class Voice {
    static final AudioFormat FORMAT = new AudioFormat(16000f, 16, 1, true, false);
    static final int SAMPLES = 640; // 40 ms
    private static final int QUEUE = 8; // höchstens 320 ms Rückstand je Sprecher, sonst ältestes weg

    private static final Map<String, ArrayDeque<short[]>> incoming = new ConcurrentHashMap<>();
    /** uuid → letzter Empfang (ms), für die Sprecher-Anzeige; eigene UUID-Taste "self" beim Senden */
    static final Map<String, Long> heard = new ConcurrentHashMap<>();
    private static volatile boolean talking;
    private static volatile float volume = 1, gain = 1;
    private static Thread capture, playback;
    private static volatile boolean micFailed;

    private Voice() {}

    static boolean talking() {
        return talking;
    }

    /** Jeden Tick: Taste und Lautstärken */
    static void tick(MinecraftClient client, Settings settings) {
        Online online = OnlineClient.online;
        boolean on = settings.enabled("group") && online != null && online.online() && online.group != null;
        int key = Math.round(settings.number("group.talk"));
        talking = on && key > 0 && client.currentScreen == null && InputUtil.isKeyPressed(client.getWindow(), key);
        volume = settings.number("group.volume") / 100f;
        gain = settings.number("group.mic") / 100f;
        if (talking && capture == null) start();
    }

    /* ---------- Senden ---------- */

    private static synchronized void start() {
        if (capture != null) return;
        capture = new Thread(Voice::captureLoop, "whitevisuals-voice-in");
        capture.setDaemon(true);
        capture.start();
    }

    private static void captureLoop() {
        TargetDataLine line = null;
        byte[] pcm = new byte[SAMPLES * 2], ulaw = new byte[SAMPLES];
        while (true) {
            try {
                if (!talking) {
                    if (line != null) { // Mikrofon sofort freigeben
                        line.close();
                        line = null;
                    }
                    Thread.sleep(20);
                    continue;
                }
                if (line == null) {
                    line = AudioSystem.getTargetDataLine(FORMAT);
                    line.open(FORMAT, SAMPLES * 4);
                    line.start();
                    micFailed = false;
                }
                int read = 0;
                while (read < pcm.length && talking) read += line.read(pcm, read, pcm.length - read);
                if (read < pcm.length) continue;
                for (int i = 0; i < SAMPLES; i++) {
                    int sample = Math.round((short) ((pcm[i * 2] & 0xFF) | pcm[i * 2 + 1] << 8) * gain);
                    ulaw[i] = encode(Math.max(-32768, Math.min(32767, sample)));
                }
                heard.put("self", System.currentTimeMillis());
                Online online = OnlineClient.online;
                if (online != null) online.sendVoice(ulaw.clone());
            } catch (InterruptedException stop) {
                return;
            } catch (Exception | LinkageError noMic) {
                if (line != null) line.close();
                line = null;
                if (!micFailed) Visuals.error("voice", noMic); // einmal melden (kein Mikrofon, gesperrt)
                micFailed = true;
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException stop) {
                    return;
                }
            }
        }
    }

    static boolean micFailed() {
        return micFailed;
    }

    /* ---------- Empfangen und Abspielen ---------- */

    /** Netz-Thread: Paket eines Gruppenmitglieds einreihen */
    static void receive(String uuid, byte[] ulaw) {
        if (ulaw.length != SAMPLES) return;
        short[] frame = new short[SAMPLES];
        for (int i = 0; i < SAMPLES; i++) frame[i] = decode(ulaw[i]);
        ArrayDeque<short[]> queue = incoming.computeIfAbsent(uuid, u -> new ArrayDeque<>());
        synchronized (queue) {
            if (queue.size() >= QUEUE) queue.poll();
            queue.add(frame);
        }
        heard.put(uuid, System.currentTimeMillis());
        startPlayback();
    }

    private static synchronized void startPlayback() {
        if (playback != null) return;
        playback = new Thread(Voice::playLoop, "whitevisuals-voice-out");
        playback.setDaemon(true);
        playback.start();
    }

    private static void playLoop() {
        SourceDataLine line = null;
        byte[] out = new byte[SAMPLES * 2];
        int[] mix = new int[SAMPLES];
        long quietSince = System.currentTimeMillis();
        while (true) {
            try {
                java.util.Arrays.fill(mix, 0);
                boolean any = false;
                for (ArrayDeque<short[]> queue : incoming.values()) {
                    short[] frame;
                    synchronized (queue) {
                        frame = queue.poll();
                    }
                    if (frame == null) continue;
                    any = true;
                    for (int i = 0; i < SAMPLES; i++) mix[i] += frame[i];
                }
                if (!any) { // nichts da: Leitung nach 2 s Stille schließen
                    if (line != null && System.currentTimeMillis() - quietSince > 2000) {
                        line.drain();
                        line.close();
                        line = null;
                    }
                    Thread.sleep(10);
                    continue;
                }
                quietSince = System.currentTimeMillis();
                if (line == null) {
                    line = AudioSystem.getSourceDataLine(FORMAT);
                    line.open(FORMAT, SAMPLES * 8);
                    line.start();
                }
                for (int i = 0; i < SAMPLES; i++) {
                    int sample = Math.max(-32768, Math.min(32767, Math.round(mix[i] * volume)));
                    out[i * 2] = (byte) sample;
                    out[i * 2 + 1] = (byte) (sample >> 8);
                }
                line.write(out, 0, out.length); // blockiert passend zum Takt
            } catch (InterruptedException stop) {
                return;
            } catch (Exception | LinkageError noSpeaker) {
                if (line != null) line.close();
                line = null;
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException stop) {
                    return;
                }
            }
        }
    }

    /** Spricht gerade (in den letzten 250 ms gehört)? */
    static boolean speaking(String uuid) {
        Long at = heard.get(uuid);
        return at != null && System.currentTimeMillis() - at < 250;
    }

    /* ---------- µ-law (G.711) ---------- */

    static byte encode(int sample) {
        int sign = sample < 0 ? 0x80 : 0;
        int magnitude = Math.min(32635, Math.abs(sample)) + 0x84;
        int exponent = 7;
        for (int mask = 0x4000; (magnitude & mask) == 0 && exponent > 0; mask >>= 1) exponent--;
        int mantissa = (magnitude >> (exponent + 3)) & 0x0F;
        return (byte) ~(sign | exponent << 4 | mantissa);
    }

    static short decode(byte value) {
        int u = ~value & 0xFF;
        int sign = u & 0x80, exponent = (u >> 4) & 0x07, mantissa = u & 0x0F;
        int magnitude = ((mantissa << 3) + 0x84 << exponent) - 0x84;
        return (short) (sign != 0 ? -magnitude : magnitude);
    }
}
