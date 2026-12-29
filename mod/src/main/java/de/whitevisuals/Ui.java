package de.whitevisuals;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.joml.Matrix3x2fStack;

/**
 * Zeichenhilfen im WhiteVisuals-Stil. Alles wird auf echte Bildschirmpixel gerundet und mit Bildern
 * gezeichnet, die genau für diese Pixelgröße erzeugt wurden (mod/tools/assets.py) – dadurch bleibt es scharf.
 */
final class Ui {
    /** Reihenfolge wie in assets.py */
    enum Icon { LOGO, PERSON, FPS, CLOUD, CLOCK, PIN, SIGNAL, GAUGE, GLOBE, SLIDERS, GEAR, POWER, SEARCH, DOTS, HEART, LAYOUT, SPARK, SUN, HAND, SHIELD, PENCIL, EXPORT, CLOSE, QUESTION, EYE, STAR, CUBE, WING, CROWN, SWORD, DROP, WAVE, BOLT, TARGET, CHEST, MIC, CHAT, PAW, PALETTE, STEPS, FIRE, NOTE, CAMERA, KEY, PLAY, CHEVRON, KEYBOARD, SATURN, BLOSSOM, LEAF, SNOW, AURORA, LOCK, CHECK, GROUP, MOON, CALENDAR, LINEALL, LINESTAR, LINEBOLT, LINESCREEN, LINEEFFECTS, LINEWORLD, LINEPLAYER, LINECROWN, LINEUTILITY, LINECONFIGS, LINEDROP, LINEGROUP, LINEKEYBOARD, LINEPICTURE }

    // Schriftgrößen in Pixeln, Listen wie in assets.py
    private static final int[] SIZES = {6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 30, 32, 34, 36, 38, 40};
    private static final int[] BOLD_SIZES = {6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 30, 32, 34, 36, 38, 40, 44, 48, 52, 56, 60};
    private static final int[] ICON_SIZES = {8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 31, 32, 33, 34, 35, 36, 37, 38, 39, 40, 44, 48, 52, 56, 60, 64};
    /** Schriftgröße in GUI-Einheiten (Geviert) */
    private static final float EM = 7.5f;
    /** Das HUD schreibt etwas größer (Hud.render stellt um und danach zurück), damit kleine Schrift nicht gedrungen wirkt */
    static final float HUD_EM = 8.2f;
    static float em = EM;
    /** Maßstab, unter dem gerade gezeichnet wird: gemessen wird die Schriftgröße, die dann wirklich dasteht (Hud setzt ihn, sonst 1) */
    static float unit = 1;

    static void hudText(boolean on) {
        em = on ? HUD_EM : EM;
    }

    static final Identifier HUE = id("textures/gui/hue.png");
    static final Identifier RAMP = id("textures/gui/ramp.png");
    static final Identifier DISC = id("textures/gui/disc.png");
    private static final Identifier[] RINGS = {id("textures/gui/ring1.png"), id("textures/gui/ring2.png"), id("textures/gui/ring3.png")};
    private static final Map<Integer, Style> FONTS = new HashMap<>();

    /** Farben der Marke, gleich wie auf der Website: Eisweiß und Nordlicht */
    static final int ICE = 0xE8F4FB, AURORA = 0x4DFFB5;

    private Ui() {}

    private static Identifier id(String path) {
        return Identifier.of("whitevisuals", path);
    }

    static int nearest(int[] sizes, float wanted) {
        int best = sizes[0];
        for (int size : sizes) if (Math.abs(size - wanted) < Math.abs(best - wanted)) best = size;
        return best;
    }

    private static float gui() {
        return (float) MinecraftClient.getInstance().getWindow().getScaleFactor();
    }

    /* ---------- Schrift ---------- */

    /** Fertig gesetzte Texte je Größe; dieselben Wörter stehen Bild für Bild da */
    private static final Map<String, Text> TEXTS = new HashMap<>();
    private static final int[] SIDES = new int[0x500];

    static {
        for (int i = 0; i < GlyphSides.CHARS.length(); i++) if (GlyphSides.CHARS.charAt(i) < SIDES.length) SIDES[GlyphSides.CHARS.charAt(i)] = i + 1;
    }

    static Text styled(String value, boolean bold, int size) {
        String key = (bold ? -size : size) + "|" + value;
        Text known = TEXTS.get(key);
        if (known != null) return known;
        if (TEXTS.size() > 2048) TEXTS.clear();
        Style style = FONTS.computeIfAbsent(bold ? -size : size,
            sign -> Style.EMPTY.withFont(new StyleSpriteSource.Font(id((bold ? "b" : "m") + size))));
        Text text = Text.literal(spaced(value, bold ? 1 : 0, size)).setStyle(style);
        TEXTS.put(key, text);
        return text;
    }

    /**
     * Setzt die Lücke zwischen je zwei Zeichen auf ganze Pixel, gemessen von Tinte zu Tinte: dasselbe Paar steht überall gleich weit
     * auseinander. Rücken übernehmen unsichtbare Zeichen (SHIFT in assets.py); nach jedem Zeichen rückt das Spiel selbst schon um 1.
     */
    static String spaced(String value, int weight, int size) {
        StringBuilder out = new StringBuilder(value.length() * 2);
        float gap = 0, edge = 1; // gap: Tausendstel Geviert seit der letzten Tinte; edge: wie viel ihrer letzten Pixelspalte sie füllt
        boolean first = true, blank = false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == ' ') {
                gap += 250;
                blank = true;
                continue;
            }
            int side = c < SIDES.length ? SIDES[c] - 1 : GlyphSides.CHARS.indexOf(c);
            int pixels = Math.round((gap + (side < 0 ? 0 : GlyphSides.LEFT[weight][side])) * size / 1000);
            if (!first && !blank) pixels = Math.max(edge < 0.5f ? 0 : 1, pixels); // Buchstaben dürfen nicht zusammenkleben
            shift(out, first ? pixels : pixels - 1);
            out.append(c);
            float ink = side < 0 ? 1 : GlyphSides.INK[weight][side] * size / 1000f, box = (float) Math.max(1, Math.ceil(ink));
            edge = 1 - (box - ink);
            gap = side < 0 ? 1000f / size : GlyphSides.RIGHT[weight][side] - (box - ink) * 1000 / size; // fremdes Zeichen: bringt seinen Abstand mit
            first = blank = false;
        }
        if (blank) shift(out, Math.round(gap * size / 1000) - (first ? 0 : 1));
        return out.toString();
    }

    private static void shift(StringBuilder out, int pixels) {
        for (; pixels > 119; pixels -= 119) out.append((char) (0xE108 + 119));
        if (pixels != 0) out.append((char) (0xE108 + Math.max(-8, pixels)));
    }

    /** Gemessene Breiten je Größe und Text; Text wie „111 fps“ wechselt selten, Messen kostet je Zeichen */
    private static final Map<String, Float> WIDTHS = new HashMap<>();

    static float measure(String value, boolean bold) {
        float perUnit = gui() * unit, wanted = em * perUnit;
        int size = nearest(bold ? BOLD_SIZES : SIZES, wanted);
        String key = (bold ? -size : size) + "|" + wanted + "|" + perUnit + "|" + value;
        Float known = WIDTHS.get(key);
        if (known != null) return known;
        if (WIDTHS.size() > 2048) WIDTHS.clear(); // wechselnde Zahlen: Speicher klein halten
        float width = MinecraftClient.getInstance().textRenderer.getWidth(styled(value, bold, size)) * (unit == 1 || Math.abs(wanted / size - 1) > 0.12f ? wanted / size : 1) / perUnit;
        WIDTHS.put(key, width);
        return width;
    }

    static int width(String value) {
        return (int) Math.ceil(measure(value, false));
    }

    static int boldWidth(String value) {
        return (int) Math.ceil(measure(value, true));
    }

    /** Breite von fettem Text, wie er unter einer Skalierung wirklich gezeichnet wird (andere Schriftgröße, andere Laufweite) */
    static float boldWidth(String value, float scale) {
        float wanted = em * gui() * scale;
        int size = nearest(BOLD_SIZES, wanted);
        float rest = wanted / size;
        return MinecraftClient.getInstance().textRenderer.getWidth(styled(value, true, size))
            * (Math.abs(rest - 1) > 0.12f ? rest : 1) / (gui() * scale);
    }

    /** Kürzt value mit „…“, bis er in max passt (statt ihn zu stauchen) */
    static String fit(String value, float max) {
        if (measure(value, false) <= max) return value;
        String cut = value;
        while (cut.length() > 1 && measure(cut + "…", false) > max) cut = cut.substring(0, cut.length() - 1);
        return cut.stripTrailing() + "…";
    }

    static void text(DrawContext context, String value, float x, float y, int argb) {
        write(context, value, x, y, argb, false);
    }

    static void bold(DrawContext context, String value, float x, float y, int argb) {
        write(context, value, x, y, argb, true);
    }

    private static final Identifier SCRIPT_SMALL = id("textures/gui/pinyon16.png");
    private static final Identifier SCRIPT_LARGE = id("textures/gui/pinyon32.png");

    // Preserve the label slot and use Inter for unsupported scripts.
    static void signature(DrawContext context, String value, float x, float y, int argb) {
        argb = ink(argb);
        int tint = faded(argb);
        if ((tint >>> 24) < 4 || value.isEmpty()) return;
        int advance = 0;
        for (int i = 0; i < value.length(); i++) {
            int glyph = value.charAt(i) - 32;
            if (glyph < 0 || glyph >= ScriptMetrics.ADVANCE.length) {
                bold(context, value, x, y, argb);
                return;
            }
            advance += ScriptMetrics.ADVANCE[glyph];
        }
        float slot = boldWidth(value);
        float size = Math.min(11.5f, slot * 256 / Math.max(advance, 1));
        if (size < 7.5f) {
            bold(context, value, x, y, argb);
            return;
        }
        var m = context.getMatrices();
        int emPixels = size * gui() * m.m11() <= 22 ? 16 : 32;
        Identifier atlas = emPixels == 16 ? SCRIPT_SMALL : SCRIPT_LARGE;
        int tile = emPixels * 2;
        m.pushMatrix();
        m.translate(x + (slot - advance * size / 256) / 2, y + 7);
        m.scale(size / emPixels, size / emPixels);
        int pen = 0;
        for (int i = 0; i < value.length(); i++) {
            int glyph = value.charAt(i) - 32;
            if (glyph != 0) context.drawTexture(RenderPipelines.GUI_TEXTURED, atlas,
                    Math.round(pen * emPixels / 256f) - 3 * emPixels / 8, -5 * emPixels / 4,
                    glyph % 16 * 64, glyph / 16 * 64, tile, tile, 1024, 512, tint);
            pen += ScriptMetrics.ADVANCE[glyph];
        }
        m.popMatrix();
    }

    /* y ist die Oberkante einer 9 Einheiten hohen Zeile, die Grundlinie liegt 7 darunter. */
    private static void write(DrawContext context, String value, float x, float y, int argb, boolean bold) {
        argb = ink(argb);
        if ((faded(argb) >>> 24) < 4) return; // fast unsichtbar: das Spiel würde so blassen Text sonst deckend zeichnen
        Matrix3x2fStack matrices = context.getMatrices();
        // Waagrecht gestauchter Text (lange Namen) bekommt die nächstkleinere Schrift: gestauchte Bilder wären unscharf
        float gui = gui(), wanted = em * gui * Math.min(matrices.m00(), matrices.m11());
        if (!(wanted >= 1)) return;
        int size = nearest(bold ? BOLD_SIZES : SIZES, wanted);
        float rest = wanted / size;
        int px = Math.round((matrices.m00() * x + matrices.m20()) * gui);
        int baseline = Math.round((matrices.m11() * (y + 7 + (em - EM) * 0.35f) + matrices.m21()) * gui);
        matrices.pushMatrix();
        matrices.identity();
        matrices.scale(1 / gui, 1 / gui);
        matrices.translate(px, baseline);
        // Nur außerhalb der vorhandenen Größen wird nachskaliert
        if (Math.abs(rest - 1) > 0.12f) matrices.scale(rest, rest);
        context.drawText(MinecraftClient.getInstance().textRenderer, styled(value, bold, size), 0, -7, faded(argb), false);
        matrices.popMatrix();
    }

    /* ---------- Farben ---------- */

    /** Deckkraft für alles, was Ui zeichnet (Ein- und Ausblenden ganzer Menüs); 1 = unverändert */
    static float fade = 1;

    /** Heller Modus: an, solange HUD oder Menü zeichnen; die Welt, Kisten und das Hauptmenü bleiben, wie sie sind */
    static boolean light;

    static boolean lightOn() {
        return Visuals.settings != null && Visuals.settings.on("design.light");
    }

    /** Heller Modus: Blütenpapier, Sakura-Rosa für Knöpfe und Symbole, dunkleres Altrosa für Schrift (matt und voll) */
    static final int PETAL = 0xFFF8FB, SAKURA = 0xC56A88, INK_SOFT = 0xB56F89, INK = 0xAF5271;

    /** Farbe im hellen Modus: Weiß wird Sakura-Rosa, Schwarz wird Papier, helle bunte Farben werden dunkler, damit sie auf Weiß lesbar sind */
    static int tone(int argb) {
        if (!light) return argb;
        int r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255;
        float l = luminance(argb);
        if (Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) >= 40)
            return l <= 0.53f ? argb : argb & 0xFF000000 | mix(0, argb & 0xFFFFFF, 0.53f / l);
        float out = l < 0.3f ? 0.98f - 0.2f * l : l < 0.5f ? 0.92f - 2.3f * (l - 0.3f) : 0.46f - 0.7f * (l - 0.5f);
        return argb & 0xFF000000 | mix(SAKURA, PETAL, Math.max(0, Math.min(1, (out - 0.11f) / 0.87f)));
    }

    /** Schrift im hellen Modus: helle Grautöne werden rosa (blasser = matter); dunkle Schrift auf Knöpfen und bunte bleiben wie bei tone */
    static int ink(int argb) {
        int r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255;
        float l = luminance(argb);
        if (!light || l < 0.3f || Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) >= 40) return argb;
        return argb & 0xFF000000 | mix(INK_SOFT, INK, Math.min(1, (l - 0.3f) / 0.6f));
    }

    /** Server-Text (Scoreboard, Bossleiste) im hellen Modus: ohne eigene Farbe rosa, helle Farben dunkler; sonst unverändert */
    static net.minecraft.text.Text legible(net.minecraft.text.Text text) {
        if (!light) return text;
        var out = net.minecraft.text.Text.empty();
        text.visit((style, part) -> {
            int rgb = style.getColor() == null ? 0xFFFFFF : style.getColor().getRgb();
            out.append(net.minecraft.text.Text.literal(part).setStyle(style.withColor(tone(ink(0xFF000000 | rgb)) & 0xFFFFFF)));
            return java.util.Optional.empty();
        }, net.minecraft.text.Style.EMPTY);
        return out;
    }

    /** Farbfeld zum Auswählen: zeigt immer die echte Farbe, auch im hellen Modus */
    static void swatch(DrawContext context, float x, float y, float width, float height, float radius, int argb) {
        boolean before = light;
        light = false;
        round(context, x, y, width, height, radius, argb);
        if (before && luminance(argb) > 0.8f) outline(context, x, y, width, height, radius, 0x60C56A88); // Weiß auf Weiß
        light = before;
    }

    private static int faded(int argb) {
        argb = tone(argb);
        if (fade >= 1) return argb;
        return (Math.round((argb >>> 24) * Math.max(0, fade)) << 24) | (argb & 0xFFFFFF);
    }

    static int alpha(int rgb, float alpha) {
        return (Math.round(Math.max(0, Math.min(1, alpha)) * 255) << 24) | (rgb & 0xFFFFFF);
    }

    /** Wahrgenommene Helligkeit 0..1: entscheidet, ob Schrift auf der Farbe schwarz oder weiß sein muss */
    static float luminance(int rgb) {
        return (0.299f * ((rgb >> 16) & 255) + 0.587f * ((rgb >> 8) & 255) + 0.114f * (rgb & 255)) / 255f;
    }

    /** Zwei Schichten auf derselben Fläche (erst rgb1, darüber rgb2) als eine Farbe mit Deckkraft: halb so viel zu zeichnen */
    static int over(int rgb1, float alpha1, int rgb2, float alpha2) {
        alpha1 = Math.max(0, Math.min(1, alpha1));
        alpha2 = Math.max(0, Math.min(1, alpha2));
        float total = 1 - (1 - alpha1) * (1 - alpha2);
        if (total <= 0) return 0;
        return alpha(mix(rgb1, rgb2, alpha2 / total), total);
    }

    static int mix(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int g = Math.round(((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return (r << 16) | (g << 8) | bl;
    }

    /* ---------- Formen ---------- */

    private interface Pixels {
        void draw(int width, int height, float perUnit);
    }

    /* Setzt die Zeichenfläche auf ganze Bildschirmpixel: (0,0) ist die linke obere Ecke des Rechtecks. */
    private static void snapped(DrawContext context, float x, float y, float width, float height, Pixels draw) {
        Matrix3x2fStack matrices = context.getMatrices();
        float gui = gui(), perUnit = gui * matrices.m00();
        int left = Math.round((matrices.m00() * x + matrices.m20()) * gui), top = Math.round((matrices.m11() * y + matrices.m21()) * gui);
        int w = Math.round((matrices.m00() * (x + width) + matrices.m20()) * gui) - left;
        int h = Math.round((matrices.m11() * (y + height) + matrices.m21()) * gui) - top;
        if (w <= 0 || h <= 0) return;
        // Neue Ebene: Minecraft rundet die Flächen sehr dünner Elemente beim Sortieren ab und
        // schöbe sonst z. B. die untere Randlinie unter den Hintergrund
        context.createNewRootLayer();
        matrices.pushMatrix();
        matrices.identity();
        matrices.scale(1 / gui, 1 / gui);
        matrices.translate(left, top);
        draw.draw(w, h, perUnit);
        matrices.popMatrix();
    }

    /** Gefülltes Rechteck mit glatten runden Ecken */
    static void round(DrawContext context, float x, float y, float width, float height, float radius, int color) {
        int argb = faded(color);
        snapped(context, x, y, width, height, (w, h, k) -> {
            int r = Math.min(Math.min(Math.round(radius * k), 64), Math.min(w, h) / 2);
            if (r <= 0) {
                context.fill(0, 0, w, h, argb);
                return;
            }
            corners(context, DISC, w, h, r, argb);
            context.fill(r, 0, w - r, r, argb);
            context.fill(0, r, w, h - r, argb);
            context.fill(r, h - r, w - r, h, argb);
        });
    }

    /** Nur der Rand */
    /** Kästchen zum Ankreuzen, 7,5 breit im Platz von 9 × 9: aus = zarter Rand, an = hell mit Haken; progress = 0 aus … 1 an */
    static void check(DrawContext context, float x, float y, float progress, float alpha) {
        round(context, x + 0.75f, y + 0.75f, 7.5f, 7.5f, 2.3f, alpha(0xFFFFFF, (0.07f + 0.86f * progress) * alpha));
        outline(context, x + 0.75f, y + 0.75f, 7.5f, 7.5f, 2.3f, alpha(0xFFFFFF, (0.3f + 0.7f * progress) * alpha));
        if (progress > 0.05f) icon(context, Icon.CHECK, x + 2, y + 2.1f, 5, alpha(0x0A0B0D, progress * alpha));
    }

    static void outline(DrawContext context, float x, float y, float width, float height, float radius, int color) {
        int argb = faded(color);
        snapped(context, x, y, width, height, (w, h, k) -> {
            int line = Math.max(1, Math.min(3, Math.round(k * 0.45f)));
            int r = Math.min(Math.min(Math.round(radius * k), 64), Math.min(w, h) / 2);
            if (r > 0) corners(context, RINGS[line - 1], w, h, r, argb);
            context.fill(r, 0, w - r, line, argb);
            context.fill(r, h - line, w - r, h, argb);
            context.fill(0, Math.max(r, line), line, h - Math.max(r, line), argb);
            context.fill(w - line, Math.max(r, line), w, h - Math.max(r, line), argb);
        });
    }

    private static void corners(DrawContext context, Identifier sheet, int w, int h, int r, int argb) {
        int u = (r - 1) % 8 * 128, v = (r - 1) / 8 * 128;
        context.drawTexture(RenderPipelines.GUI_TEXTURED, sheet, 0, 0, u, v, r, r, 1024, 1024, argb);
        context.drawTexture(RenderPipelines.GUI_TEXTURED, sheet, w - r, 0, u + r, v, r, r, 1024, 1024, argb);
        context.drawTexture(RenderPipelines.GUI_TEXTURED, sheet, 0, h - r, u, v + r, r, r, 1024, 1024, argb);
        context.drawTexture(RenderPipelines.GUI_TEXTURED, sheet, w - r, h - r, u + r, v + r, r, r, 1024, 1024, argb);
    }

    interface Span { void draw(int x, int y, int width, int diameter, int argb); }

    /** Glatter Kreis oder Ring in jeder Größe (die Eckbilder von round() reichen nur bis 64 Pixel Radius):
     *  zeilenweise in Bildschirmpixeln, der Rand bekommt die anteilige Deckung. line = 0 füllt ganz. */
    static void circle(DrawContext context, float x, float y, float size, float line, int color, Span span) {
        int argb = faded(color);
        snapped(context, x, y, size, size, (d, h, k) -> {
            float r = d / 2f, inner = line <= 0 ? -1 : r - Math.max(1, line * k);
            for (int row = 0; row < d; row++) {
                int start = 0, last = 0;
                for (int col = 0; col <= d; col++) {
                    int alpha = 0;
                    if (col < d) {
                        float dist = (float) Math.hypot(col + .5f - r, row + .5f - r);
                        float cover = Math.max(0, Math.min(1, r - dist + .5f));
                        if (inner >= 0) cover *= Math.max(0, Math.min(1, dist - inner + .5f));
                        alpha = Math.round((argb >>> 24) * cover);
                    }
                    if (alpha == last) continue;
                    if (last > 0) span.draw(start, row, col - start, d, argb & 0xFFFFFF | last << 24);
                    start = col;
                    last = alpha;
                }
            }
        });
    }

    static void circle(DrawContext context, float x, float y, float size, float line, int color) {
        circle(context, x, y, size, line, color, (px, py, w, d, argb) -> context.fill(px, py, px + w, py + 1, argb));
    }

    /** Verlaufsbild (256×1) auf ein Rechteck gezogen */
    static void gradient(DrawContext context, Identifier texture, float x, float y, float width, float height, int argb) {
        snapped(context, x, y, width, height,
            (w, h, k) -> context.drawTexture(RenderPipelines.GUI_TEXTURED, texture, 0, 0, 0, 0, w, h, 256, 1, 256, 1, faded(argb)));
    }

    /** Schwarzes Feld mit feinem Rand: Grundform aller Anzeigen */
    /** Durchscheinendes Glas: dunkle Fläche, feiner Rand, heller Lichtstreif oben */
    /** Glaskarte: dunkles, durchscheinendes Glas mit Glanz oben, hellem Lichtrand und weichem Schatten */
    /** HUD-Stil „Clean“: an, solange das HUD gezeichnet wird; card und black werden zu ruhigem Schieferglas ohne Rand und Glanz */
    static boolean clean;

    /** Dasselbe matte Glas wie die Spalten des Modulmenüs: Farbe und Deckkraft aus dem Design-Menü, kein Rand, nur ein leiser Schatten */
    static void glass(DrawContext context, float x, float y, float width, float height, float radius, float opacity) {
        int tone = Visuals.settings == null ? 0 : Visuals.settings.color("design.glasscolor");
        float strength = Visuals.settings == null ? 1 : Visuals.settings.number("design.opacity") / 92f, r = Math.min(radius, Math.min(height, width) / 2);
        if (light) {
            light = false;
            round(context, x - 1, y - 0.2f, width + 2, height + 2, r + 1, alpha(0x9A5E74, 0.14f * opacity));
            round(context, x, y, width, height, r, alpha(paper(), Math.min(1, 0.95f * strength * opacity)));
            light = true;
            return;
        }
        if (clean) { // HUD: hat keine Unschärfe dahinter, darum gleich in dem matten Grau, das beim Menü aus Unschärfe und Tönung entsteht
            round(context, x - 1, y - 0.3f, width + 2, height + 2, r + 1, alpha(0x000000, 0.07f * opacity));
            round(context, x, y, width, height, r, alpha(matte(), Math.min(1, 0.82f * strength * opacity)));
            return;
        }
        round(context, x - 0.5f, y + 0.4f, width + 1, height + 0.8f, r + 0.5f, alpha(0x000000, 0.16f * opacity));
        round(context, x, y, width, height, r, alpha(mix(0x0E0F12, tone, tone == 0 ? 0 : 0.35f), Math.min(1, 0.76f * strength * opacity)));
    }

    /** Grund aller Flächen im hellen Modus: Weiß mit einem Hauch der Akzentfarbe */
    static int paper() {
        return mix(0xFCEDF3, Visuals.settings.color(Catalog.ACCENT.key()), 0.05f);
    }

    /** Hauch der Elementfarbe, der zur rechten Kante hin kräftiger wird */
    private static void sheen(DrawContext context, float x, float y, float width, float height, float radius, int color, float opacity) {
        int argb = faded(alpha(color, 0.13f * opacity));
        snapped(context, x, y, width, height, (w, h, k) -> {
            int r = Math.min(Math.min(Math.round(radius * k), 64), Math.min(w, h) / 2), from = w * 9 / 20;
            if (r <= 0) return;
            context.drawTexture(RenderPipelines.GUI_TEXTURED, RAMP, from, 0, 0, 0, w - r - from, h, 256, 1, 256, 1, argb);
            // rechte Ecken und die Kante dazwischen in voller Stärke
            int u = (r - 1) % 8 * 128, v = (r - 1) / 8 * 128;
            context.drawTexture(RenderPipelines.GUI_TEXTURED, DISC, w - r, 0, u + r, v, r, r, 1024, 1024, argb);
            context.drawTexture(RenderPipelines.GUI_TEXTURED, DISC, w - r, h - r, u + r, v + r, r, r, 1024, 1024, argb);
            context.fill(w - r, r, w, h - r, argb);
        });
    }

    /** Mattes Grau aller Flächen ohne Unschärfe dahinter (HUD, Suchfenster, kleine Einstellfenster), getönt wie im Design-Menü */
    static int matte() {
        int tone = Visuals.settings == null ? 0 : Visuals.settings.color("design.glasscolor");
        return mix(0x2A2B30, tone, tone == 0 ? 0 : 0.35f);
    }

    /** Inventar-Stile zeichnen ihre eigenen Flächen, auch wenn sonst alles das Glas des Menüs nutzt */
    static boolean ownStyle;

    private static boolean menuGlass() {
        return clean || !ownStyle && Visuals.settings != null && Visuals.settings.get("design.hudstyle").equals("hudclean");
    }

    /** Alle Anzeigen haben dieselbe knappe Ecke, egal wie hoch sie sind: keine Pillen neben Karten */
    private static final float HUD_RADIUS = 7;

    /** HUD-Element ohne Hintergrund (HUD-Editor): card und black zeichnen dann nichts */
    static boolean bare;

    static void card(DrawContext context, float x, float y, float width, float height, float radius, int accent, float opacity) {
        if (bare) return;
        if (menuGlass()) {
            glass(context, x, y, width, height, Math.min(radius, HUD_RADIUS), opacity);
            if (clean) sheen(context, x, y, width, height, Math.min(radius, HUD_RADIUS), accent, opacity);
            return;
        }
        round(context, x - 0.5f, y + 1, width + 1, height + 0.5f, radius, alpha(0x000000, 0.22f * opacity));        // Schatten
        round(context, x, y, width, height, radius, over(base(), 0.72f * opacity, accent, 0.035f * opacity));        // schwarze Grundfläche mit Hauch der Elementfarbe
        round(context, x + 1, y + 1, width - 2, height * 0.45f, Math.max(0, radius - 1), alpha(0xFFFFFF, 0.03f * opacity)); // Glanz oben
        outline(context, x, y, width, height, radius, alpha(mix(0xFFFFFF, accent, 0.4f), 0.16f * Math.min(1, opacity * 1.25f)));
        round(context, x + radius * 0.8f, y, width - radius * 1.6f, 0.6f, 0, alpha(0xFFFFFF, 0.35f * opacity));    // Lichtkante
        sky(context, x, y, width, height, radius, opacity);
    }

    /** Grundfarbe aller Flächen: Schwarz, mit der Tönung aus dem Design-Menü (design.glasscolor) leicht eingefärbt */
    static int base() {
        return mix(0x050507, Visuals.settings == null ? 0 : Visuals.settings.color("design.glasscolor"), 0.12f);
    }

    /** Leise Sterne in der Fläche, mit Abstand zu den runden Ecken (design.stars) */
    private static void sky(DrawContext context, float x, float y, float width, float height, float radius, float opacity) {
        if (Stars.enabled()) Stars.inside(context, x + radius * 0.6f, y + radius * 0.6f, width - radius * 1.2f, height - radius * 1.2f, opacity * fade);
    }

    /** Schwarzes Glas fürs Modulmenü: fast deckend schwarz, haarfeiner Rand, leise Lichtkante; tint färbt nur den Rand */
    static void black(DrawContext context, float x, float y, float width, float height, float radius, int tint, float opacity) {
        if (bare) return;
        if (menuGlass()) {
            glass(context, x, y, width, height, Math.min(radius, HUD_RADIUS), opacity);
            return;
        }
        if (Visuals.settings != null && Visuals.settings.on("design.glassmode")) { // Milchglas: hell getönt, durchscheinend, deutlicher Lichtrand
            round(context, x - 0.5f, y + 1.5f, width + 1, height + 0.5f, radius, alpha(0x000000, 0.25f * opacity));
            round(context, x, y, width, height, radius, alpha(mix(0x2a2c34, tint, 0.25f), 0.62f * opacity));
            round(context, x + 1, y + 1, width - 2, height * 0.5f, Math.max(0, radius - 1), alpha(0xFFFFFF, 0.045f * opacity));
            outline(context, x, y, width, height, radius, alpha(0xFFFFFF, 0.16f * Math.min(1, opacity * 1.25f)));
            round(context, x + radius * 0.8f, y, width - radius * 1.6f, 0.7f, 0, alpha(0xFFFFFF, 0.4f * opacity));
            glare(context, x, y, width, height, radius, opacity);
            return;
        }
        round(context, x - 0.5f, y + 1, width + 1, height + 0.5f, radius, alpha(0x000000, 0.3f * opacity));          // Schatten
        round(context, x, y, width, height, radius, alpha(mix(0x040405, tint, 0.1f), 0.9f * opacity));               // Körper, leicht getönt
        round(context, x + 1, y + 1, width - 2, height * 0.4f, Math.max(0, radius - 1), alpha(0xFFFFFF, 0.02f * opacity)); // Glanz oben
        outline(context, x, y, width, height, radius, alpha(mix(0xFFFFFF, tint, 0.3f), 0.1f * Math.min(1, opacity * 1.25f)));
        round(context, x + radius * 0.8f, y, width - radius * 1.6f, 0.6f, 0, alpha(0xFFFFFF, 0.25f * opacity));     // Lichtkante
        sky(context, x, y, width, height, radius, opacity);
        glare(context, x, y, width, height, radius, opacity);
    }

    /** Glanz (design.glare): ein weicher Lichtstreif wandert alle paar Sekunden über die Fläche */
    private static void glare(DrawContext context, float x, float y, float width, float height, float radius, float opacity) {
        if (Visuals.settings == null || !Visuals.settings.on("design.glare")) return;
        float period = 6000f, k = (System.currentTimeMillis() % (long) period) / period;
        float band = Math.max(16, width * 0.3f), middle = x - band + k * (width + band * 2) * 1.6f; // nach dem Durchlauf eine Pause
        // viele schmale Lagen, außen fast nichts: ein weicher Schimmer ohne sichtbare Kanten
        for (int layer = 1; layer <= 14; layer++) {
            float half = band / 2 * layer / 14f, left = middle - half, right = middle + half;
            // nur Lagen, die ganz hineinpassen: abgeschnitten bildeten sie am Rand eine harte Kante
            if (left >= x + radius && right <= x + width - radius) round(context, left, y + 0.6f, right - left, height - 1.2f, 0, alpha(0xFFFFFF, 0.0045f * opacity));
        }
    }

    /** Icon mit der Kantenlänge size, passend zur Pixelgröße gewählt */
    private static final int[] LOGO_SIZES = {12, 14, 16, 18, 20, 22, 24, 26, 28, 30, 32, 36, 40, 44, 48, 56, 64, 72, 80, 96, 112, 128};

    /** Aetheris-Zeichen (textures/gui/logo/<px>.png), immer in echter Bildschirmgröße, nie verwaschen skaliert */
    static void logo(DrawContext context, float x, float y, float size) {
        Matrix3x2fStack matrices = context.getMatrices();
        float gui = gui(), wanted = size * gui * matrices.m00();
        int px = nearest(LOGO_SIZES, wanted);
        int left = Math.round((matrices.m00() * (x + size / 2) + matrices.m20()) * gui - px / 2f);
        int top = Math.round((matrices.m11() * (y + size / 2) + matrices.m21()) * gui - px / 2f);
        matrices.pushMatrix();
        matrices.identity();
        matrices.scale(1 / gui, 1 / gui);
        matrices.translate(left, top);
        context.drawTexture(RenderPipelines.GUI_TEXTURED, id("textures/gui/logo/" + px + ".png"), 0, 0, 0, 0, px, px, px, px, faded(0xFF000000 | MainMenu.accent())); // Textur ist weiß
        matrices.popMatrix();
    }

    /** Höhen der Schreibschrift-Wortmarke (textures/gui/splash/<px>.png, tools/splash.py) und ihr Seitenverhältnis */
    private static final int[] WORDMARK_SIZES = {16, 20, 24, 28, 32, 36, 40, 48, 56, 64, 80, 96, 128};
    static final float WORDMARK_ASPECT = 3.5899f;

    /** Schreibschrift-Wortmarke „Aetheris“ ab x, y mit der Höhe height, in echter Bildschirmgröße (Textur ist weiß) */
    static void wordmark(DrawContext context, float x, float y, float height, int argb) {
        Matrix3x2fStack matrices = context.getMatrices();
        float gui = gui();
        int px = nearest(WORDMARK_SIZES, height * gui * matrices.m00()), pw = Math.round(px * WORDMARK_ASPECT);
        int left = Math.round((matrices.m00() * (x + height * WORDMARK_ASPECT / 2) + matrices.m20()) * gui - pw / 2f);
        int top = Math.round((matrices.m11() * (y + height / 2) + matrices.m21()) * gui - px / 2f);
        matrices.pushMatrix();
        matrices.identity();
        matrices.scale(1 / gui, 1 / gui);
        matrices.translate(left, top);
        context.drawTexture(RenderPipelines.GUI_TEXTURED, id("textures/gui/splash/" + px + ".png"), 0, 0, 0, 0, pw, px, pw, px, faded(argb));
        matrices.popMatrix();
    }

    /** Größen der Modul-Icons (tools/icons.py) */
    private static final int[] STRIP_SIZES = {8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 31, 32, 33, 34, 35, 36, 37, 38, 39, 40, 44, 48};
    /** Reihenfolge der Modul-Icons: wie die Module in Catalog (tools/icons.py liest dieselbe Reihenfolge) */
    private static java.util.List<String> moduleOrder;

    /** Eigenes Icon eines Moduls (Glas-Stil); unbekannte Module bekommen das Icon ihrer Kategorie */
    static boolean moduleIcon(DrawContext context, String module, float x, float y, float size, int argb) {
        if (moduleOrder == null) moduleOrder = java.util.List.copyOf(Catalog.ORDER);
        int index = moduleOrder.indexOf(module);
        if (index < 0) return false;
        strip(context, "modicons", STRIP_SIZES, index, moduleOrder.size(), x, y, size, argb);
        return true;
    }

    /** Animierte Island-Icons (tools/icons.py, ISLAND): Icon → Platz im Streifen und Dauer einer Schleife in ms */
    private static final java.util.Map<Icon, int[]> ISLAND = java.util.Map.of(Icon.PERSON, new int[] {0, 4000}, Icon.FPS, new int[] {1, 1400},
        Icon.CLOUD, new int[] {2, 2400}, Icon.CLOCK, new int[] {3, 8000}, Icon.PIN, new int[] {4, 1600}, Icon.SIGNAL, new int[] {5, 3000}, Icon.GAUGE, new int[] {6, 3600});
    private static final int ISLAND_FRAMES = 16;

    /** Island-Icon als ruhige Schleife (Pegel wippt, Zeiger laufen, Nadel hüpft …); ohne eigene Animation das normale Icon */
    static void islandIcon(DrawContext context, Icon icon, float x, float y, float size, int argb) {
        int[] spec = ISLAND.get(icon);
        if (spec == null) {
            icon(context, icon, x, y, size, argb);
            return;
        }
        int frame = (int) (System.currentTimeMillis() % spec[1] * ISLAND_FRAMES / spec[1]);
        strip(context, "island", STRIP_SIZES, spec[0] * ISLAND_FRAMES + frame, ISLAND.size() * ISLAND_FRAMES, x, y, size, argb);
    }

    /** Fertiges Bild in genau seiner Größe (px × px) in echten Farben, auf ganze Bildschirmpixel gesetzt; size = Kante in GUI-Einheiten */
    static void picture(DrawContext context, Identifier texture, float x, float y, float size, int px) {
        Matrix3x2fStack matrices = context.getMatrices();
        float gui = gui();
        int left = Math.round((matrices.m00() * (x + size / 2) + matrices.m20()) * gui - px / 2f), top = Math.round((matrices.m11() * (y + size / 2) + matrices.m21()) * gui - px / 2f);
        matrices.pushMatrix();
        matrices.identity();
        matrices.scale(1 / gui, 1 / gui);
        context.drawTexture(RenderPipelines.GUI_TEXTURED, texture, left, top, 0, 0, px, px, px, px, alpha(0xFFFFFF, fade));
        matrices.popMatrix();
    }

    /** So viele Bildschirmpixel ist eine Kante gerade breit */
    static int pixels(DrawContext context, float size) {
        return Math.round(size * gui() * context.getMatrices().m00());
    }

    static void icon(DrawContext context, Icon icon, float x, float y, float size, int argb) {
        strip(context, "icons", ICON_SIZES, icon.ordinal(), Icon.values().length, x, y, size, argb);
    }

    /** Bild index aus einem Streifen je Pixelgröße, auf ganze Bildschirmpixel gesetzt: bei jeder GUI-Skalierung scharf */
    private static void strip(DrawContext context, String folder, int[] sizes, int index, int count, float x, float y, float size, int argb) {
        Matrix3x2fStack matrices = context.getMatrices();
        float gui = gui(), turn = (float) Math.atan2(matrices.m01(), matrices.m00()), cx = x + size / 2, cy = y + size / 2;
        float wanted = size * gui * (float) Math.hypot(matrices.m00(), matrices.m01());
        int px = nearest(sizes, wanted);
        int left = Math.round((matrices.m00() * cx + matrices.m10() * cy + matrices.m20()) * gui - px / 2f);
        int top = Math.round((matrices.m01() * cx + matrices.m11() * cy + matrices.m21()) * gui - px / 2f);
        matrices.pushMatrix();
        matrices.identity();
        matrices.scale(1 / gui, 1 / gui);
        matrices.translate(left, top);
        if (turn != 0) matrices.rotateAbout(turn, px / 2f, px / 2f);
        context.drawTexture(RenderPipelines.GUI_TEXTURED, id("textures/gui/" + folder + "/" + px + ".png"), 0, 0,
            index * px, 0, px, px, px * count, px, faded(argb));
        matrices.popMatrix();
    }
}
