package de.whitevisuals;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.LineEvent;

/** Bedienklänge von Swap Wheel und Reglern, im Code erzeugt. Mehr eigene Klänge hat der Client nicht. */
public final class Sounds {
    private static final int RATE = 44100;
    static final java.util.List<String> NAMES = java.util.List.of("ui_select", "ui_step", "ui_open", "ui_close");

    private Sounds() {}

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

    /** Eine Resonanz (Mode) mit hartem Anschlag: Sinus, der mit decay je Sekunde abklingt; t < 0 ist still */
    private static double mode(double t, double freq, double decay) {
        return t < 0 ? 0 : Math.min(1, t / 0.0004) * Math.exp(-t * decay) * Math.sin(2 * Math.PI * freq * t);
    }

    /** Fertiger Klang {links, rechts} */
    private static double[][] synth(String name) {
        double seconds = switch (name) {
            case "ui_select" -> 0.05;
            case "ui_step" -> 0.035;
            default -> 0.07;
        };
        double[] out = new double[(int) (RATE * seconds)];
        java.util.Random noise = new java.util.Random(name.hashCode());
        Filter a = new Filter(), b = new Filter();
        double phase1 = 0;
        for (int i = 0; i < out.length; i++) {
            double t = i / (double) RATE, n = noise.nextDouble() * 2 - 1, v = 0;
            switch (name) {
                // Menü wie ein gutes Gerät: kurze mechanische Klicks (5–40 ms) aus einem Rauschanschlag, zwei, drei hohen
                // Resonanzen, die sofort verklingen, und einem leisen tiefen Körper. Keine Melodie, kein Hall.
                case "ui_select" -> { // Auswahl: knackiger Klick um 4,3 kHz mit feinem 8-kHz-Glanz und winzigem Körper
                    v += 0.6 * env(t, 0.0002, 900) * a.step(n, 4300, 2.2)[1];
                    v += 0.55 * mode(t, 4300, 190) + 0.35 * mode(t, 4150, 230) + 0.16 * mode(t, 8050, 320);
                    v += 0.3 * env(t, 0.0006, 260) * Math.sin(2 * Math.PI * 480 * t);
                }
                case "ui_step" -> // Regler und Scrollen: trockene Rastung um 1,5–2,5 kHz, 20 ms
                    v += 0.5 * env(t, 0.0002, 700) * a.step(n, 2000, 2.0)[1] + 0.4 * env(t, 0.0001, 900) * b.step(n, 6000, 0.8)[2]
                        + 0.5 * mode(t, 1523, 170) + 0.32 * mode(t, 1980, 210) + 0.22 * mode(t, 2320, 250) + 0.14 * mode(t, 2500, 280);
                // Öffnen, Schließen, Seite wechseln: weicher, trockener Tipp ohne Nachklang (das Klingeln über 5 kHz störte)
                default -> {
                    double base = name.equals("ui_open") ? 1 : 0.8;
                    phase1 += 2 * Math.PI * base * (230 + 210 * Math.exp(-t * 130)) / RATE;
                    v += 0.75 * env(t, 0.0012, 105) * Math.sin(phase1);
                    v += 0.32 * env(t, 0.0004, 330) * a.step(n, 1700 * base, 1.1)[1] + 0.2 * mode(t, 980 * base, 170);
                }
            }
            out[i] = v;
        }
        return master(out, 0.02);
    }

    /** Stereo, 16 Bit, links und rechts abwechselnd */
    private static byte[] bytes(double[][] signal, float volume) {
        byte[] data = new byte[signal[0].length * 4];
        for (int i = 0; i < data.length / 2; i++) {
            short value = (short) Math.round(Math.max(-1, Math.min(1, signal[i % 2][i / 2] * 0.55 * volume)) * Short.MAX_VALUE);
            data[i * 2] = (byte) value;
            data[i * 2 + 1] = (byte) (value >> 8);
        }
        return data;
    }

    static byte[] samples(String name, float volume) {
        return bytes(synth(name), volume);
    }

    /**
     * Fertig mischen: Gleichanteil weg, etwas Wärme, kleiner Raumhall mit eigener Fahne links und rechts (dadurch weit statt
     * flach), weiche Sättigung, alle Klänge gleich laut. Liefert {links, rechts}.
     */
    static double[][] master(double[] dry, double wet) {
        int length = dry.length + (int) (RATE * (wet > 0.1 ? 0.35 : 0.06)); // Platz zum Ausklingen
        double[] body = new double[length];
        double lowpass = 0, warm = 0;
        for (int i = 0; i < length; i++) { // Hochpass ~30 Hz, unter 300 Hz etwas voller
            double in = i < dry.length ? dry[i] * Math.min(1, (dry.length - i) / (RATE * 0.02)) : 0;
            lowpass += (in - lowpass) * (2 * Math.PI * 30 / RATE);
            warm += (in - lowpass - warm) * (2 * Math.PI * 300 / RATE);
            body[i] = in - lowpass + 0.3 * warm;
        }
        double[][] out = {room(body, wet, 0), room(body, wet, 37)};
        double peak = 1e-6;
        for (double[] side : out) for (double v : side) peak = Math.max(peak, Math.abs(v));
        // Gleich laut statt gleich hohe Spitzen: lauteste 50 ms zählen, Tiefen unter 200 Hz weniger (so hört das Ohr)
        double loudest = 1e-9;
        int window = RATE / 20;
        for (double[] side : out) {
            double low = 0, sum = 0;
            double[] heard = new double[length];
            for (int i = 0; i < length; i++) {
                double fade = Math.min(1, (length - i) / (RATE * 0.03)), rise = Math.min(1, i / (RATE * 0.0015)); // kein Knacken am Rand
                side[i] = Math.tanh(side[i] / peak * 1.2) / Math.tanh(1.2) * fade * rise;
                low += (side[i] - low) * (2 * Math.PI * 200 / RATE);
                heard[i] = (side[i] - low) * (side[i] - low);
                sum += heard[i] - (i >= window ? heard[i - window] : 0);
                loudest = Math.max(loudest, sum / window);
            }
        }
        double gain = Math.min(0.9, 0.2 / Math.sqrt(loudest));
        for (double[] side : out) for (int i = 0; i < length; i++) side[i] *= gain;
        return out;
    }

    /** Raumhall einer Seite: sechs Kammfilter, zwei Allpässe; spread verschiebt die Laufzeiten, damit beide Seiten verschieden klingen */
    private static double[] room(double[] dry, double wet, int spread) {
        int[] combs = {1116, 1188, 1277, 1356, 1422, 1491};
        double[] room = new double[dry.length], out = new double[dry.length];
        for (int comb : combs) {
            int c = comb + spread;
            double[] buffer = new double[c];
            double damp = 0;
            for (int i = 0; i < dry.length; i++) {
                double delayed = buffer[i % c];
                damp = delayed * 0.6 + damp * 0.4; // Höhen verlieren sich im Raum
                buffer[i % c] = dry[i] + damp * 0.76;
                room[i] += delayed / combs.length;
            }
        }
        for (int pass : new int[] {556, 441}) {
            int a = pass + spread;
            double[] buffer = new double[a];
            for (int i = 0; i < dry.length; i++) {
                double delayed = buffer[i % a];
                double v = room[i] + delayed * 0.5;
                buffer[i % a] = v;
                room[i] = delayed - v * 0.5;
            }
        }
        for (int i = 0; i < dry.length; i++) out[i] = dry[i] * (1 - wet * 0.5) + room[i] * wet * 2.2;
        return out;
    }

    /** Bedienklang: select, step, open, close */
    static void ui(String kind, float volume) {
        start("ui_" + kind, volume * 0.6f * (kind.equals("step") ? 0.4f : kind.equals("select") ? 0.75f : 0.6f));
    }

    /** Ein Thread für alle Klänge */
    private static final java.util.concurrent.ExecutorService AUDIO = java.util.concurrent.Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "whitevisuals-sound");
        thread.setDaemon(true);
        return thread;
    });
    /** Fertig berechnete Klänge (Name, Lautstärke gerundet) */
    private static final java.util.Map<String, byte[]> CACHE = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.atomic.AtomicInteger PLAYING = new java.util.concurrent.atomic.AtomicInteger();

    private static void start(String name, float volume) {
        if (volume <= 0.001f || PLAYING.get() >= 6) return; // höchstens 6 gleichzeitig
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
                byte[] data = CACHE.computeIfAbsent(name + ":" + Math.round(volume * 50), key -> samples(name, Math.round(volume * 50) / 50f));
                clip.open(new AudioFormat(RATE, 16, 2, true, false), data, 0, data.length);
                clip.start();
            } catch (Exception error) {
                // Ohne Audiogerät bleibt es still
            }
        });
    }
}
