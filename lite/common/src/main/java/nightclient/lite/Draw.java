package nightclient.lite;

/** Zeichenhilfen in Einheiten, die mit der Bildhöhe wachsen (540 Einheiten hoch); gerundet auf ganze Pixel, damit alles scharf bleibt */
final class Draw {
    private static final int[] SIZES = {7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 26, 28, 30, 32, 36, 40};
    final Platform p;
    final float unit;
    /** Deckkraft für alles (Ein- und Ausblenden) */
    float fade = 1;
    /** Verschiebung und Ausschnitt für scrollende Listen; außerhalb wird abgeschnitten */
    float offsetX, offsetY, clipTop = Float.NEGATIVE_INFINITY, clipBottom = Float.POSITIVE_INFINITY;

    Draw(Platform platform) {
        p = platform;
        unit = Math.max(1, platform.height() / 540f);
    }

    float screenWidth() {
        return p.width() / unit;
    }

    int px(float value) {
        return Math.round(value * unit);
    }

    static int mix(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t), g = Math.round(((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        return r << 16 | g << 8 | Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
    }

    static int alpha(int rgb, float alpha) {
        return Math.round(Math.max(0, Math.min(1, alpha)) * 255) << 24 | rgb & 0xFFFFFF;
    }

    private void fill(int x1, int y1, int x2, int y2, int argb) {
        int top = clipTop == Float.NEGATIVE_INFINITY ? y1 : Math.max(y1, px(clipTop)), bottom = clipBottom == Float.POSITIVE_INFINITY ? y2 : Math.min(y2, px(clipBottom));
        int a = Math.round((argb >>> 24) * fade);
        if (x2 > x1 && bottom > top && a > 0) p.fill(x1, top, x2, bottom, a << 24 | argb & 0xFFFFFF);
    }

    /** Gefülltes Rechteck mit runden, geglätteten Ecken: je Zeile ein Streifen, der Rand anteilig gedeckt */
    void round(float x, float y, float w, float h, float radius, int argb) {
        int left = px(x + offsetX), top = px(y + offsetY), right = px(x + offsetX + w), bottom = px(y + offsetY + h);
        p.layer();
        int r = Math.min(px(radius), Math.min(right - left, bottom - top) / 2);
        for (int row = 0; row < r; row++) {
            double up = r - row - 0.5, reach = r - Math.sqrt(Math.max(0, (double) r * r - up * up));
            int whole = (int) Math.ceil(reach);
            float part = (float) (whole - reach);
            for (int y1 : new int[] {top + row, bottom - row - 1}) {
                fill(left + whole, y1, right - whole, y1 + 1, argb);
                int edge = Math.round((argb >>> 24) * part) << 24 | argb & 0xFFFFFF;
                if (whole > 0) {
                    fill(left + whole - 1, y1, left + whole, y1 + 1, edge);
                    fill(right - whole, y1, right - whole + 1, y1 + 1, edge);
                }
            }
        }
        fill(left, top + r, right, bottom - r, argb);
    }

    /** Dunkles Glas mit weichem Schatten: Fläche aller HUD-Anzeigen */
    void card(float x, float y, float w, float h, float radius) {
        round(x - 1, y, w + 2, h + 1.6f, radius + 1, 0x22000000);
        round(x, y, w, h, radius, 0xDC0A0B0D);
    }

    private int size(float scale) {
        float wanted = 8 * unit * scale;
        int best = SIZES[0];
        for (int size : SIZES) if (Math.abs(size - wanted) < Math.abs(best - wanted)) best = size;
        return best;
    }

    float width(String text, boolean bold) {
        return width(text, 1, bold);
    }

    float width(String text, float scale, boolean bold) {
        return p.textWidth(text, bold, size(scale)) / unit;
    }

    /** middle = senkrechte Mitte der Großbuchstaben */
    void text(String text, float x, float middle, int rgb, float scale, boolean bold) {
        text(text, x, middle, rgb, 1, scale, bold);
    }

    void text(String text, float x, float middle, int rgb, float alpha, float scale, boolean bold) {
        int size = size(scale), a = Math.round(255 * alpha * fade);
        float at = middle + offsetY;
        if (a < 5 || at < clipTop + 3 || at > clipBottom - 3) return;
        p.text(text, px(x + offsetX), Math.round(at * unit + size * 0.36f) - 7, a << 24 | rgb & 0xFFFFFF, bold, size); // Grundlinie liegt 7 unter der Zeile
    }

    void logo(float x, float y, float size) {
        if (fade > 0.5f) p.logo(px(x + offsetX), px(y + offsetY), px(size));
    }
}
