package de.whitevisuals;

import java.nio.file.Files;
import java.nio.file.Path;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.LineEvent;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Eigene, weiche Klänge, im Code erzeugt: Sinustöne mit sanftem Ein- und Ausklang, ohne harte Klicks.
 * Eigene Dateien: whitevisuals/sounds/&lt;crit|hit|click&gt;.wav ersetzen den gewählten Klang.
 */
final class Sounds {
    private static final int RATE = 44100;

    /** Ein Ton: Frequenz gleitet von freq nach end, setzt nach delay ein und klingt mit decay ab; h2/h3 = Obertöne */
    private record Note(double freq, double end, double delay, double decay, double h2, double h3) {}

    private Sounds() {}

    /* ---------- Aufgenommene Klänge aus Minecraft selbst ----------
       Echte Schläge, Glas und Kristall aus dem Spiel, geschichtet und gestimmt. Sie liegen schon im Spiel (nichts wird
       mitgeliefert), klingen natürlich und folgen den Lautstärkereglern von Minecraft. */
    private record Layer(net.minecraft.sound.SoundEvent sound, float pitch, float volume) {}

    /** Namen der aufgenommenen Klänge (ohne Minecraft-Klassen, damit Settings auch im Selbsttest lädt) */
    static final java.util.Set<String> RECORDED = java.util.Set.of("punch", "smack", "slice", "ding", "xp", "crystal", "crack", "heavy", "metal");

    /** Schichten je Klang; erst im Spiel geladen (die Klang-Register gibt es nur dort) */
    private static final class Recorded {
        static final java.util.Map<String, Layer[]> LAYERS = java.util.Map.of(
        "punch", new Layer[] {new Layer(net.minecraft.sound.SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, 1.0f, 1.0f), new Layer(net.minecraft.sound.SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, 0.85f, 0.45f)},
        "smack", new Layer[] {new Layer(net.minecraft.sound.SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, 1.35f, 0.9f), new Layer(net.minecraft.sound.SoundEvents.ENTITY_PLAYER_ATTACK_WEAK, 1.6f, 0.5f)},
        "slice", new Layer[] {new Layer(net.minecraft.sound.SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 1.45f, 0.75f), new Layer(net.minecraft.sound.SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, 1.2f, 0.5f)},
        "ding", new Layer[] {new Layer(net.minecraft.sound.SoundEvents.ENTITY_ARROW_HIT_PLAYER, 1.0f, 0.8f)},
        "xp", new Layer[] {new Layer(net.minecraft.sound.SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 1.5f, 0.6f)},
        "crystal", new Layer[] {new Layer(net.minecraft.sound.SoundEvents.BLOCK_AMETHYST_BLOCK_HIT, 1.0f, 1.0f), new Layer(net.minecraft.sound.SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1.25f, 0.8f)},
        "crack", new Layer[] {new Layer(net.minecraft.sound.SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, 1.1f, 0.75f), new Layer(net.minecraft.sound.SoundEvents.BLOCK_GLASS_BREAK, 1.8f, 0.3f)},
        "heavy", new Layer[] {new Layer(net.minecraft.sound.SoundEvents.ITEM_MACE_SMASH_GROUND, 1.3f, 0.45f), new Layer(net.minecraft.sound.SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, 0.85f, 0.8f)},
        "metal", new Layer[] {new Layer(net.minecraft.sound.SoundEvents.ENTITY_ZOMBIE_ATTACK_IRON_DOOR, 1.7f, 0.22f), new Layer(net.minecraft.sound.SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, 1.0f, 0.7f)});
    }

    private static final java.util.Random VARY = new java.util.Random();

    /** Aufgenommenen Klang abspielen; volume 0..1 (eigener Regler), pitch 0.5..2. Leicht variiert, damit Treffer nicht gleich klingen. */
    private static boolean recorded(String name, float volume, float pitch) {
        if (!RECORDED.contains(name)) return false;
        Layer[] layers = Recorded.LAYERS.get(name);
        net.minecraft.client.MinecraftClient client = net.minecraft.client.MinecraftClient.getInstance();
        float vary = 1 + (VARY.nextFloat() - 0.5f) * 0.08f;
        client.execute(() -> {
            for (Layer layer : layers) {
                client.getSoundManager().play(net.minecraft.client.sound.PositionedSoundInstance.ui(layer.sound(),
                    Math.max(0.5f, Math.min(2f, layer.pitch() * pitch * vary)), Math.min(1f, layer.volume() * volume)));
            }
        });
        return true;
    }

    private static Note[] preset(String name) {
        return switch (name) {
            case "bubble" -> new Note[] {new Note(380, 920, 0, 24, 0.1, 0)};
            case "pop" -> new Note[] {new Note(620, 210, 0, 42, 0.15, 0)};
            case "chime" -> new Note[] {new Note(1046.5, 1046.5, 0, 10, 0.2, 0.05), new Note(1318.5, 1318.5, 0.045, 10, 0.2, 0.05), new Note(1568, 1568, 0.09, 9, 0.2, 0.05)};
            case "kalimba" -> new Note[] {new Note(880, 880, 0, 13, 0, 0.12), new Note(2428.8, 2428.8, 0, 40, 0, 0)};
            case "marimba" -> new Note[] {new Note(523.3, 523.3, 0, 19, 0, 0.3), new Note(2093, 2093, 0, 55, 0, 0)};
            case "coin" -> new Note[] {new Note(987.8, 987.8, 0, 16, 0.25, 0.2), new Note(1318.5, 1318.5, 0.065, 11, 0.25, 0.2)};
            case "boop" -> new Note[] {new Note(330, 250, 0, 15, 0.3, 0.1)};
            case "sparkle" -> new Note[] {new Note(2093, 2093, 0, 22, 0, 0), new Note(2637, 2637, 0.025, 22, 0, 0), new Note(3136, 3136, 0.05, 22, 0, 0), new Note(4186, 4186, 0.075, 24, 0, 0)};
            case "drop" -> new Note[] {new Note(1250, 480, 0, 30, 0.05, 0)};
            case "duck" -> new Note[] {new Note(430, 310, 0, 11, 0.6, 0.45), new Note(445, 320, 0.0, 11, 0.4, 0.3)};
            case "glass_off" -> new Note[] {new Note(880, 880, 0, 22, 0.18, 0), new Note(587.3, 587.3, 0.055, 22, 0.18, 0)};
            default -> new Note[] {new Note(784, 784, 0, 22, 0.18, 0), new Note(1174.7, 1174.7, 0.055, 22, 0.18, 0)}; // glass
        };
    }

    /* ---------- Treffer-Klänge mit Rauschen und Filtern (für Krits) ---------- */

    static final java.util.Set<String> SYNTH = java.util.Set.of("strike", "slash", "shimmer", "thud", "clicky", "tactile", "linear", "thock", "mouse", "phonk");

    /** Zustandsvariablen-Filter (Chamberlin): Tief-, Band- und Hochpass in einem */
    private static final class Filter {
        double low, band;

        /** gibt {tief, band, hoch} zurück; freq in Hz, q 0.5..10 */
        double[] step(double in, double freq, double q) {
            double f = 2 * Math.sin(Math.PI * Math.min(freq, RATE / 6.0) / RATE);
            low += f * band;
            double high = in - low - band / q;
            band += f * high;
            return new double[] {low, band, high};
        }
    }

    private static double env(double t, double attack, double decay) {
        if (t < 0) return 0;
        double a = Math.min(1, t / attack);
        return a * a * Math.exp(-t * decay);
    }

    /** Rohsignal −1..1; pitch verschiebt alle Frequenzen und die Länge */
    static double[] synth(String name, float pitch) {
        double seconds = switch (name) {
            case "shimmer" -> 0.9;
            case "slash" -> 0.45;
            case "clicky", "tactile", "linear", "thock", "mouse" -> 0.14; // Tasten: kurz
            case "phonk" -> 4 * Visuals.EDIT_BEAT / 1000.0; // vier Schläge für den Kill-Edit
            default -> 0.6;
        } / pitch;
        if (!name.equals("phonk")) seconds = Math.min(0.95, seconds); // tiefe Tonhöhe: nie länger als eine Sekunde
        int length = (int) (RATE * seconds);
        double[] out = new double[length];
        java.util.Random noise = new java.util.Random(name.hashCode());
        Filter a = new Filter(), b = new Filter();
        double phase1 = 0, phase2 = 0, phase3 = 0, phase4 = 0;
        for (int i = 0; i < length; i++) {
            double t = i / (double) RATE * pitch, n = noise.nextDouble() * 2 - 1, v = 0;
            switch (name) {
                case "strike" -> { // tiefer Schlag + kurzer Anschlag + metallischer Nachklang
                    phase1 += 2 * Math.PI * (55 + 95 * Math.exp(-t * 22)) * pitch / RATE;
                    v += 0.9 * env(t, 0.002, 16) * Math.sin(phase1);
                    v += 0.45 * env(t, 0.0005, 110) * a.step(n, 3200 * pitch, 0.8)[0];
                    double ring = t - 0.006;
                    phase2 += 2 * Math.PI * 1840 * pitch / RATE;
                    phase3 += 2 * Math.PI * 2770 * pitch / RATE;
                    phase4 += 2 * Math.PI * 4130 * pitch / RATE;
                    v += env(ring, 0.003, 9) * (0.3 * Math.sin(phase2) + 0.16 * Math.sin(phase3) * Math.exp(-ring * 4) + 0.09 * Math.sin(phase4) * Math.exp(-ring * 8));
                }
                case "slash" -> { // Luftzug, dessen Ton von hoch nach tief fällt, dann ein heller Klang
                    double sweep = 1800 + 5200 * Math.exp(-t * 14);
                    v += 1.3 * env(t, 0.012, 13) * a.step(n, sweep * pitch, 3.5)[1];
                    phase2 += 2 * Math.PI * 2400 * pitch / RATE;
                    v += 0.22 * env(t - 0.04, 0.002, 18) * Math.sin(phase2);
                }
                case "shimmer" -> { // Glocke mit unharmonischen Obertönen, zweiter Ton etwas später, darüber Luft
                    phase1 += 2 * Math.PI * 1318.5 * pitch / RATE;
                    phase2 += 2 * Math.PI * 1318.5 * 2.76 * pitch / RATE;
                    phase3 += 2 * Math.PI * 1975.5 * pitch / RATE;
                    phase4 += 2 * Math.PI * 1975.5 * 2.76 * pitch / RATE;
                    v += env(t, 0.002, 6) * (0.42 * Math.sin(phase1) + 0.14 * Math.sin(phase2) * Math.exp(-t * 6));
                    v += env(t - 0.045, 0.002, 6.5) * (0.36 * Math.sin(phase3) + 0.12 * Math.sin(phase4) * Math.exp(-t * 6));
                    v += 0.12 * env(t, 0.004, 22) * a.step(n, 7000 * pitch, 0.7)[2];
                }
                case "clicky" -> { // klickender Schalter: heller Klick, dann das Aufsetzen der Taste
                    v += 0.9 * env(t, 0.0003, 260) * a.step(n, 5200 * pitch, 1.2)[2];
                    phase1 += 2 * Math.PI * 3100 * pitch / RATE;
                    v += 0.35 * env(t, 0.0002, 180) * Math.sin(phase1);
                    v += 0.7 * env(t - 0.028, 0.0005, 120) * b.step(n, 1400 * pitch, 1.4)[0];
                }
                case "tactile" -> { // fühlbarer Druckpunkt: weicher Anschlag, satter Boden
                    v += 0.45 * env(t, 0.0006, 150) * a.step(n, 2600 * pitch, 1.1)[2];
                    phase1 += 2 * Math.PI * (420 + 300 * Math.exp(-t * 90)) * pitch / RATE;
                    v += 0.8 * env(t - 0.012, 0.001, 70) * Math.sin(phase1);
                    v += 0.4 * env(t - 0.012, 0.0005, 110) * b.step(n, 900 * pitch, 1.2)[0];
                }
                case "linear" -> { // gleitender Schalter: nur ein gedämpftes Aufsetzen
                    phase1 += 2 * Math.PI * (300 + 200 * Math.exp(-t * 80)) * pitch / RATE;
                    v += 0.9 * env(t, 0.001, 60) * Math.sin(phase1);
                    v += 0.35 * env(t, 0.0005, 140) * b.step(n, 700 * pitch, 1.0)[0];
                }
                case "thock" -> { // tiefes „Thock“ schwerer Tastenkappen
                    phase1 += 2 * Math.PI * (180 + 160 * Math.exp(-t * 60)) * pitch / RATE;
                    v += 1.0 * env(t, 0.001, 45) * Math.sin(phase1);
                    v += 0.3 * env(t, 0.0004, 200) * a.step(n, 1800 * pitch, 0.9)[0];
                }
                case "phonk" -> { // langsamer, düsterer Phonk: 808-Bass mit Gleiten, Cowbell-Melodie, Hi-Hat; Echo danach
                    double beat = Visuals.EDIT_BEAT / 1000.0, half = beat / 2;
                    double bassAt = t % (beat * 2); // Bass auf Schlag 1 und 3
                    phase1 += 2 * Math.PI * (44 + 30 * Math.exp(-bassAt * 9)) * pitch / RATE;
                    v += 1.3 * Math.tanh(3 * env(bassAt, 0.004, 1.6) * Math.sin(phase1)) * 0.7;
                    double[] notes = {587.3, 523.3, 466.2, 523.3, 587.3, 698.5, 587.3, 466.2}; // Cowbell-Melodie in Achteln
                    int step = (int) (t / half) % notes.length;
                    double noteAt = t % half, f = notes[step] * pitch;
                    phase2 += 2 * Math.PI * f / RATE;
                    phase3 += 2 * Math.PI * f * 1.48 / RATE;
                    double bell = Math.signum(Math.sin(phase2)) * 0.5 + Math.signum(Math.sin(phase3)) * 0.35; // metallischer Cowbell-Klang
                    v += 0.32 * env(noteAt, 0.002, 11) * b.step(bell, 2600 * pitch, 0.9)[0];
                    v += 0.1 * env(t % (half / 2), 0.0005, 90) * a.step(n, 9000 * pitch, 0.7)[2]; // Hi-Hat in Sechzehnteln
                }
                case "mouse" -> { // Maustaste: kurzer, trockener Klick
                    v += 0.8 * env(t, 0.0002, 380) * a.step(n, 4200 * pitch, 1.5)[2];
                    phase1 += 2 * Math.PI * 2200 * pitch / RATE;
                    v += 0.3 * env(t, 0.0002, 300) * Math.sin(phase1);
                }
                default -> { // thud: dumpfer, satter Schlag
                    phase1 += 2 * Math.PI * (45 + 60 * Math.exp(-t * 18)) * pitch / RATE;
                    v += 1.0 * env(t, 0.003, 11) * Math.sin(phase1);
                    v += 0.5 * env(t, 0.001, 30) * b.step(n, 420 * pitch, 0.9)[0];
                    v += 0.2 * env(t, 0.0004, 160) * a.step(n, 2500 * pitch, 0.8)[1];
                }
            }
            out[i] = v;
        }
        if (name.equals("phonk")) { // Echo eine Achtel später, leiser (wirkt wie Hall im Edit)
            int delay = (int) (RATE * Visuals.EDIT_BEAT / 2000.0 / pitch);
            for (int i = delay; i < length; i++) out[i] += out[i - delay] * 0.32;
        }
        // Spitze auf 0.9 bringen, sanft sättigen, Ende ausblenden
        double peak = 1e-6;
        for (double v : out) peak = Math.max(peak, Math.abs(v));
        for (int i = 0; i < length; i++) {
            double fade = Math.min(1, (length - i) / (RATE * 0.03));
            out[i] = Math.tanh(out[i] / peak * 1.3) / Math.tanh(1.3) * 0.9 * fade;
        }
        return out;
    }

    private static byte[] bytes(double[] signal, float volume) {
        byte[] data = new byte[signal.length * 2];
        for (int i = 0; i < signal.length; i++) {
            short value = (short) Math.round(Math.max(-1, Math.min(1, signal[i] * 0.55 * volume)) * Short.MAX_VALUE);
            data[i * 2] = (byte) value;
            data[i * 2 + 1] = (byte) (value >> 8);
        }
        return data;
    }

    /** Klang beim eigenen Totem-Pop (Modul totempop, „off“ = keiner) */
    static void totem(float volume) {
        Settings settings = Visuals.settings;
        if (settings == null || settings.get("totempop.sound").equals("off")) return;
        float own = settings.enabled("customsounds") ? settings.number("customsounds.volume") / 100f : 0.7f;
        start(null, settings.get("totempop.sound"), volume * own, 1);
    }

    /** Klang des Krit-Effekts (Modul critfx) */
    static void crit(float volume) {
        Settings settings = Visuals.settings;
        if (settings == null) return;
        float own = settings.enabled("customsounds") ? settings.number("customsounds.volume") / 100f : 0.7f;
        start(null, settings.get("critfx.sound"), volume * own, 1);
    }

    static byte[] samples(String name, float volume, float pitch) {
        if (SYNTH.contains(name)) return bytes(synth(name, pitch), volume);
        Note[] notes = preset(name);
        double longest = 0;
        for (Note note : notes) longest = Math.max(longest, note.delay + 6.0 / note.decay);
        int length = (int) (RATE * Math.min(0.9, longest / pitch));
        byte[] data = new byte[length * 2];
        double[] phase = new double[notes.length];
        for (int i = 0; i < length; i++) {
            double t = i / (double) RATE * pitch;
            double mix = 0;
            for (int n = 0; n < notes.length; n++) {
                Note note = notes[n];
                double local = t - note.delay;
                if (local < 0) continue;
                double glide = Math.min(1, local / 0.12);
                double freq = note.freq * Math.pow(note.end / note.freq, glide) * pitch;
                phase[n] += 2 * Math.PI * freq / RATE;
                double attack = Math.min(1, local / 0.01);
                double envelope = attack * attack * Math.exp(-local * note.decay);
                double vibrato = name.equals("duck") ? 1 + 0.25 * Math.sin(local * 60) : 1;
                mix += envelope * vibrato * (Math.sin(phase[n]) + note.h2 * Math.sin(2 * phase[n]) + note.h3 * Math.sin(3 * phase[n]));
            }
            double fade = Math.min(1, (length - i) / (RATE * 0.02)); // kein Knacken am Ende
            short value = (short) Math.round(Math.max(-1, Math.min(1, mix * fade * 0.26 * volume)) * Short.MAX_VALUE);
            data[i * 2] = (byte) value;
            data[i * 2 + 1] = (byte) (value >> 8);
        }
        return data;
    }

    /** Menü- und Schaltklang: an = gewählter Klick, aus = derselbe etwas tiefer */
    static void play(boolean on, float volume) {
        Settings settings = Visuals.settings;
        if (settings != null && settings.enabled("customsounds")) {
            String name = settings.get("customsounds.clicksound");
            if (name.equals("off")) return;
            float pitch = settings.number("customsounds.pitch") / 100f * (on ? 1f : 0.84f);
            start("click", name, volume * settings.number("customsounds.volume") / 100f, pitch);
            return;
        }
        start(null, on ? "glass" : "glass_off", volume, 1);
    }

    /** Klang für ein Ereignis (crit, hit) aus den Einstellungen */
    static void event(String event, float volume) {
        Settings settings = Visuals.settings;
        if (settings == null || !settings.enabled("customsounds")) return;
        String name = settings.get("customsounds." + event + "sound");
        if (name.equals("off")) return;
        start(event, name, volume * settings.number("customsounds.volume") / 100f, settings.number("customsounds.pitch") / 100f);
    }

    /** Musik des Kill-Edits (selbst erzeugt), leicht verlangsamt wie ein „slowed“-Edit */
    static void phonk(float volume) {
        start(null, "phonk", volume, 1f); // Tonhöhe 1: Takt bleibt genau auf den Blitzen des Edits
    }

    private static final java.util.Random KEY_VARY = new java.util.Random();

    /** Tastatur- und Mausklänge (Modul keysounds): leicht schwankende Tonhöhe wie bei echten Tasten */
    static void key(boolean mouse) {
        Settings settings = Visuals.settings;
        if (settings == null || !settings.enabled("keysounds")) return;
        if (mouse ? !settings.on("keysounds.mouse") : !settings.on("keysounds.keyboard")) return;
        String type = settings.get("keysounds.switch");
        // Schaltertypen: Grundklang und Tonhöhe (PBT-Kappen klingen tiefer und satter als ABS)
        String name = mouse ? "mouse" : switch (type) {
            case "blue", "blue2", "clicky" -> "clicky";
            case "brown", "brownpbt", "tactile" -> "tactile";
            case "black", "red", "linear" -> "linear";
            default -> "thock";
        };
        float base = mouse ? 1 : switch (type) {
            case "blue2" -> 1.12f;
            case "brownpbt" -> 0.86f;
            case "black" -> 0.82f;
            case "red" -> 1.1f;
            case "blackpbt" -> 0.9f;
            default -> 1f;
        };
        float volume = settings.number("keysounds.volume") / 100f * (1 + settings.number("keysounds.boost") / 100f);
        float pitch = base * (0.94f + KEY_VARY.nextInt(5) * 0.03f); // fünf Stufen: genug Abwechslung, wenig Rechnen
        start(null, name, Math.min(2, volume), pitch);
    }

    /** Vorhören im Menü */
    static void preview(String name, float volume) {
        Settings settings = Visuals.settings;
        if (name.equals("off")) return;
        float own = settings == null ? 0.7f : settings.number("customsounds.volume") / 100f;
        start(null, name, volume * own, settings == null ? 1 : settings.number("customsounds.pitch") / 100f);
    }

    /** Ein Thread für alle Klänge (vorher einer pro Klang: bei schnellem Klicken im PvP zu viele) */
    private static final java.util.concurrent.ExecutorService AUDIO = java.util.concurrent.Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "whitevisuals-sound");
        thread.setDaemon(true);
        return thread;
    });
    /** Fertig berechnete Klänge (Name, Lautstärke, Tonhöhe gerundet) */
    private static final java.util.Map<String, byte[]> CACHE = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.atomic.AtomicInteger PLAYING = new java.util.concurrent.atomic.AtomicInteger();

    private static void start(String event, String name, float volume, float pitch) {
        if (volume <= 0.001f) return;
        Path ownFile = event == null ? null : FabricLoader.getInstance().getGameDir().resolve("whitevisuals").resolve("sounds").resolve(event + ".wav");
        float master = net.minecraft.client.MinecraftClient.getInstance().options.getSoundVolume(net.minecraft.sound.SoundCategory.MASTER);
        if ((ownFile == null || !Files.isRegularFile(ownFile)) && recorded(name, master > 0.001f ? volume / master : 0, pitch)) return;
        if (PLAYING.get() >= 6) return; // höchstens 6 gleichzeitig
        AUDIO.execute(() -> {
            try {
                Clip clip = AudioSystem.getClip();
                PLAYING.incrementAndGet();
                clip.addLineListener(line -> {
                    if (line.getType() == LineEvent.Type.STOP) {
                        clip.close();
                        PLAYING.decrementAndGet();
                    }
                });
                Path own = event == null ? null : FabricLoader.getInstance().getGameDir().resolve("whitevisuals").resolve("sounds").resolve(event + ".wav");
                if (own != null && Files.isRegularFile(own)) {
                    try (AudioInputStream stream = AudioSystem.getAudioInputStream(own.toFile())) {
                        clip.open(stream);
                    }
                    if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                        FloatControl gain = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
                        gain.setValue(Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), (float) (20 * Math.log10(Math.max(0.0001, volume))))));
                    }
                } else {
                    byte[] data = CACHE.computeIfAbsent(name + ":" + Math.round(volume * 50) + ":" + Math.round(pitch * 50),
                        key -> samples(name, Math.round(volume * 50) / 50f, Math.round(pitch * 50) / 50f));
                    clip.open(new AudioFormat(RATE, 16, 1, true, false), data, 0, data.length);
                }
                clip.start();
            } catch (Exception error) {
                // Ohne Audiogerät oder bei kaputter Datei bleibt es still
            }
        });
    }
}
