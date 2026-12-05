package de.whitevisuals;

/**
 * Kleine UI-Animation 0…1 mit weicher Kurve. target() startet immer vom aktuellen Wert aus: schnelles Hin und Her
 * springt nie, sondern dreht mitten in der Bewegung um. Kein Tick, keine Liste: der Wert wird beim Zeichnen aus der Uhr gerechnet.
 */
public final class Anim {
    private final float millis;
    private final boolean quart;
    private float from, to;
    private long start;

    public Anim(float millis, float value, boolean quart) {
        this.millis = millis;
        this.quart = quart;
        from = to = value;
    }

    public void target(float value) {
        if (value == to) return;
        from = value();
        to = value;
        start = System.currentTimeMillis();
    }

    public float target() {
        return to;
    }

    public float value() {
        float k = Math.min(1, (System.currentTimeMillis() - start) / millis);
        return from + (to - from) * (quart ? easeOutQuart(k) : easeOutCubic(k));
    }

    /** Am Ziel angekommen */
    public boolean done() {
        return System.currentTimeMillis() - start >= millis;
    }

    public static float easeOutCubic(float k) {
        float u = 1 - k;
        return 1 - u * u * u;
    }

    public static float easeOutQuart(float k) {
        float u = 1 - k;
        return 1 - u * u * u * u;
    }
}
