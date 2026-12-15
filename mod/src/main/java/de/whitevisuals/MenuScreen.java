package de.whitevisuals;

import java.awt.Color;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

/**
 * Modulmenü auf der rechten Umschalttaste: ein kompaktes Glasfenster in der Bildmitte.
 * Links die Kategorien, rechts Module, Einstellungen oder Configs (scrollbar).
 */
public final class MenuScreen extends Screen {
    private static final int ROW = 15, COLUMN = 108, GAP = 5, HEAD = 22, VISIBLE = 10;
    /** Fenster für Einstellungen und Configs */
    private static final int W = 300, H = 250;
    private static final int WHITE = 0xFFFFFFFF, SOFT = 0xFF9C9CA6, FAINT = 0x14FFFFFF;
    private static final String[] SWATCHES = {"accent", "#ffffff", "#ff4d5e", "#ff9a3d", "#ffd23f", "#4dff88", "#4fe3ff", "#8fc4ff", "#8f7bff", "#ff74d4"};
    private static final Catalog.Module DESIGN = new Catalog.Module("design", "design", Catalog.THEME);
    /** Icon je Modul; sonst das der Kategorie */
    /** Überfahr-Fortschritt je Modul-Icon (0…1) */
    private final Map<String, Float> iconPop = new HashMap<>();
    private static final Map<String, Ui.Icon> CATEGORY_ICONS = Map.of("hud", Ui.Icon.LAYOUT, "effects", Ui.Icon.SPARK, "world", Ui.Icon.SUN, "hand", Ui.Icon.HAND, "cosmetics", Ui.Icon.HEART, "extra", Ui.Icon.GEAR);

    /** Klickbare Fläche des zuletzt gezeichneten Bildes */
    /** Klick an Position (x, y) im Fenster mit Maustaste button */
    private interface Hit { void at(float x, float y, int button); }

    private record Spot(float x, float y, float width, float height, boolean draggable, Hit action) {}

    private final Settings settings;
    private final List<Spot> spots = new ArrayList<>();
    private final Map<String, Float> switches = new HashMap<>();
    private final long opened = System.currentTimeMillis();
    /** Öffnen und Schließen: Einblenden und kräftiges Wachsen aus der Bildmitte (easeOutQuart), dreht bei schnellem Hin und Her sauber um */
    private final Anim shown = new Anim(280, 0, true);
    private boolean closing;
    private final Screen parent;
    private String category = Catalog.CATEGORIES.get(0);
    private Catalog.Module editing;
    private boolean presetsOpen;
    private String presetName = "", deleting;
    /** Config, die gerade direkt in ihrer Zeile umbenannt wird (Stift, nach jedem Import sofort), und der neue Name */
    private String renaming, renameText = "";
    private List<String> presets = List.of();
    private Spot dragging;
    private String search = "";
    private float scale = 1, originX, originY, pointerX, pointerY, scroll, scrollGoal, contentHeight;
    private boolean inPane;
    /** Farbe, deren Auswahlfeld gerade offen ist; Option, die auf eine Taste wartet */
    private String openColor, binding;
    private String notice;
    private long noticeAt;
    private float paneX, paneW, paneTop, paneBottom;
    private final Map<String, Float> columnScroll = new HashMap<>();
    private final Map<String, float[]> columnArea = new HashMap<>();

    MenuScreen(Settings settings, Screen parent) {
        super(Text.literal("WhiteVisuals"));
        this.settings = settings;
        this.parent = parent;
    }

    private static String tr(String key) {
        return Text.translatable(key).getString();
    }

    private static String moduleName(String id) {
        return tr("whitevisuals.module." + id);
    }

    /** Farbthemen: Akzent (Schalter, Ränder, HUD-Elemente mit „Akzent“) und Tönung des Glases; „Eigene“ lässt beides frei */
    private static final Map<String, String[]> THEMES = Map.ofEntries(
        Map.entry("midnight", new String[] {"#8fc4ff", "#000000"}), Map.entry("ocean", new String[] {"#4fe3ff", "#062a3a"}), Map.entry("sakura", new String[] {"#ff9ccf", "#2a0a1c"}),
        Map.entry("emerald", new String[] {"#4dff88", "#06241a"}), Map.entry("sunset", new String[] {"#ff9a3d", "#2a1206"}), Map.entry("violet", new String[] {"#a98bff", "#160a2e"}),
        Map.entry("ruby", new String[] {"#ff4d5e", "#2a0608"}), Map.entry("mono", new String[] {"#ffffff", "#000000"}), Map.entry("thcoral", new String[] {"#ff7f5c", "#2a100a"}),
        Map.entry("thamber", new String[] {"#ffb020", "#241804"}), Map.entry("thlime", new String[] {"#9be24a", "#122006"}), Map.entry("thteal", new String[] {"#2fd6b4", "#04221e"}));

    private void theme(String id) {
        String[] colors = THEMES.get(id);
        if (colors == null) return;
        settings.set(Catalog.ACCENT.key(), colors[0]);
        settings.set("design.glasscolor", colors[1]);
    }

    /** Anordnung „Gruppen“: fünf Spalten mit passenden Namen statt der sechs Kategorien (nur, wenn es die sechs gibt) */
    private static final Map<String, List<String>> GROUPS = new java.util.LinkedHashMap<>();
    static {
        GROUPS.put("interface", List.of("hud"));
        GROUPS.put("effects", List.of("effects"));
        GROUPS.put("world", List.of("world"));
        GROUPS.put("player", List.of("hand", "cosmetics"));
        GROUPS.put("utility", List.of("extra"));
    }

    private boolean grouped() {
        return !settings.get("design.layout").equals("classic") && Catalog.CATEGORIES.containsAll(List.of("hud", "effects", "world", "hand", "cosmetics", "extra"));
    }

    /** Anordnung „Glas-Spalten“: schlanke Karten ohne Seitenleiste, rechts eine Karte mit den Farbthemen */
    private boolean panels() {
        return settings.get("design.layout").equals("panels");
    }

    /** Platz links von den Spalten */
    private float offset() {
        return panels() ? 0 : RAIL + GAP;
    }

    private List<String> columns() {
        List<String> all = new ArrayList<>(grouped() ? GROUPS.keySet() : Catalog.CATEGORIES);
        if (panels()) all.add("themes");
        return all;
    }

    private List<Catalog.Module> modulesOf(String column) {
        if (!grouped()) return Catalog.inCategory(column);
        List<Catalog.Module> all = new ArrayList<>();
        for (String category : GROUPS.getOrDefault(column, List.of())) all.addAll(Catalog.inCategory(category));
        return all;
    }

    private static Ui.Icon columnIcon(String id) {
        return switch (id) {
            case "interface" -> Ui.Icon.LAYOUT;
            case "player" -> Ui.Icon.PERSON;
            case "utility" -> Ui.Icon.GEAR;
            case "themes" -> Ui.Icon.PALETTE;
            default -> CATEGORY_ICONS.getOrDefault(id, Ui.Icon.SWORD);
        };
    }

    private boolean glassMode() {
        return settings.on("design.glassmode");
    }

    private int accent() {
        return settings.color(Catalog.ACCENT.key());
    }

    /** ClickGUI-Thema: Tönung der Glasflächen und ihre Deckkraft (Design-Menü) */
    private int panel() {
        return settings.color("design.glasscolor");
    }

    private float glass() {
        return settings.number("design.opacity") / 92f;
    }

    private boolean over(float x, float y, float w, float h) {
        return pointerX >= x && pointerX < x + w && pointerY >= y && pointerY < y + h
            && (!inPane || pointerY - scroll >= paneTop && pointerY - scroll < paneBottom);
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        if (client.world == null) MainMenu.sky(0.5f, 0.5f, 0.17f); // aus dem Hauptmenü geöffnet
        // Unschärfe statt schwerer Abdunklung: Welt bzw. Saturn bleiben als weicher Hintergrund erkennbar, nur leicht schwarz getönt;
        // darüber leise driftende Sterne, mit dem Menü ein- und ausgeblendet
        float appear = shown.value();
        if (settings.on("design.blur")) applyBlur(context);
        float dim = settings.number("design.dim") / 50f; // 50 = wie bisher
        context.fillGradient(0, 0, width, height, Ui.alpha(Ui.base(), Math.min(1, 0.5f * dim) * appear), Ui.alpha(Ui.base(), Math.min(1, 0.32f * dim) * appear));
        Stars.draw(context, appear);
        if (settings.enabled("menuwaves")) waves(context);
    }

    /** Seidenbänder hinter den Karten: Höhe im Bild, Wellenzahl, Phase, Helligkeit */
    private static final float[][] RIBBONS = {{0.74f, 5.2f, 0f, 1f}, {0.26f, 4.1f, 2.4f, 0.8f}, {0.5f, 6.3f, 4.4f, 0.55f}, {0.9f, 4.6f, 1.3f, 0.7f}, {0.1f, 5.6f, 5.5f, 0.6f}};
    private static final int STRANDS = 11, STEPS = 72;

    /**
     * Wellen: jedes Band besteht aus feinen Fäden, die sich langsam umeinander drehen (wie Seide im Wind), links weiß und nach rechts
     * in die Farbe laufend. Enden blenden aus. Alles geht in einem Rutsch in die Zeichenliste.
     */
    private void silk(DrawContext context) {
        float opacity = settings.number("menuwaves.opacity") / 100f * shown.value(), glow = settings.number("menuwaves.glow") / 100f;
        float motion = settings.number("menuwaves.motion") / 100f, pixel = 1f / (float) client.getWindow().getScaleFactor();
        float thin = Math.max(1.6f * pixel, height * 0.0028f * settings.number("menuwaves.thickness") / 100f);
        int rgb = settings.color("menuwaves.color"), count = Math.min(RIBBONS.length, Math.round(settings.number("menuwaves.count")));
        if (opacity < 0.01f) return;
        double clock = (System.currentTimeMillis() % 100_000_000L) / 1000.0 * settings.number("menuwaves.speed") / 100.0;
        float[] quads = new float[count * (STRANDS + 1) * STEPS * 28];
        int used = 0;
        for (int b = 0; b < count; b++) {
            float[] ribbon = RIBBONS[b];
            for (int strand = -1; strand < STRANDS; strand++) { // -1 = breiter, leiser Schein unter dem Band
                boolean halo = strand < 0;
                if (halo && glow <= 0) continue;
                double place = halo ? 0 : (strand / (STRANDS - 1.0) - 0.5) * 2;
                float thick = halo ? height * 0.16f : thin, strength = halo ? 0.05f * glow : strand == 0 || strand == STRANDS - 1 ? 0.42f : 0.15f;
                float px = 0, py = 0, pa = 0;
                int pc = 0;
                for (int i = 0; i <= STEPS; i++) {
                    double t = i / (double) STEPS, a = t * ribbon[1], drift = clock * 0.28 + ribbon[2];
                    double twist = Math.sin(a * 0.9 + drift * 0.8 + ribbon[2]); // wo es 0 ist, kreuzen sich die Fäden
                    double wave = Math.sin(a + drift) * 0.06 + Math.sin(a * 1.7 - drift * 0.7) * 0.03;
                    float x = (float) (t * 1.1 - 0.05) * width;
                    float y = (float) (ribbon[0] + wave * (0.5 + 0.5 * motion) + place * (0.012 + 0.05 * twist)) * height;
                    float alpha = opacity * ribbon[3] * strength * (float) Math.pow(Math.sin(Math.PI * t), 0.8);
                    int color = Ui.mix(0xFFFFFF, rgb, (float) Math.min(1, t * 1.15));
                    if (i > 0) {
                        float dx = x - px, dy = y - py, length = Math.max(0.001f, (float) Math.hypot(dx, dy)), nx = -dy / length * thick / 2, ny = dx / length * thick / 2;
                        used = corner(quads, used, px + nx, py + ny, pc, pa, 0);
                        used = corner(quads, used, x + nx, y + ny, color, alpha, 0);
                        used = corner(quads, used, x - nx, y - ny, color, alpha, 1);
                        used = corner(quads, used, px - nx, py - ny, pc, pa, 1);
                    }
                    px = x;
                    py = y;
                    pa = alpha;
                    pc = color;
                }
            }
        }
        FlatQuads.add(context, quads, 0, used, 1, new net.minecraft.client.gui.ScreenRect(0, 0, width, height));
    }

    private void waves(DrawContext context) {
        String style = settings.get("menuwaves.wavestyle");
        if (!style.equals("mwarcs")) silk(context);
        if (!style.equals("mwsilk")) arcs(context);
    }

    /**
     * Große Lichtbögen, je Zeile: Mitte x, Mitte y, Radius, Winkel von/bis (Grad), Helligkeit, Breite, Phase; gemessen an einem Bild mit 1280 × 720.
     */
    private static final float[][] ARCS = {
        {-203, 588, 367, -64, 32, 1f, 1.25f, 0f},          // links: dicker Bogen vom Rand nach unten
        {597, 1618, 1458, -85, -57, 0.9f, 1f, 1.7f},       // rechts oben: flacher Bogen hinter dem Menü
        {-2440, -3967, 5052, 50.3f, 58.8f, 0.8f, 0.85f, 3.1f}, // lange, fast gerade Linie von oben schräg nach links
        {-149, 1420, 1396, -46, -24, 0.85f, 1f, 4.4f},     // rechts unten
        {-144, 1448, 1052, -61, -40, 0.55f, 0.8f, 5.6f}};  // Mitte unten, leise
    private static final int ARC_STEPS = 96;

    /** Wellen „Bögen“: weiter Schein, weicher Rand und heller Kern je Bogen, dazu ein leiser Ring, der beim Suchfeld aufgeht */
    private void arcs(DrawContext context) {
        float opacity = settings.number("menuwaves.opacity") / 100f * shown.value(), thick = settings.number("menuwaves.thickness") / 100f;
        float glow = settings.number("menuwaves.glow") / 100f, motion = settings.number("menuwaves.motion") / 100f;
        if (opacity < 0.01f) return;
        int rgb = settings.color("menuwaves.color"), count = Math.min(ARCS.length, Math.round(settings.number("menuwaves.count")));
        float pixel = 1f / (float) client.getWindow().getScaleFactor(), fit = Math.max(width / 1280f, height / 720f);
        double clock = (System.currentTimeMillis() % 100_000_000L) / 1000.0 * settings.number("menuwaves.speed") / 100.0;
        float[] quads = new float[(count + 1) * 3 * ARC_STEPS * 28];
        int used = 0;
        for (int n = 0; n <= count; n++) {
            boolean ring = n == count;
            float[] arc = ARCS[ring ? 0 : n];
            double drift = clock * 0.22 + arc[7];
            float phase = (float) (clock / 4 % 1), cx, cy, rx, ry, alpha, core;
            double from, span;
            if (ring) {
                cx = width / 2f + 130 * fit;
                cy = height / 2f + 115 * fit;
                rx = (30 + phase * 70) * fit;
                ry = rx * 0.32f;
                alpha = opacity * 0.5f * (float) Math.pow(1 - phase, 1.6) * Math.min(1, phase * 6);
                core = 1.6f * pixel;
                from = 0;
                span = Math.PI * 2;
            } else {
                cx = width / 2f + (arc[0] - 640 + 14 * motion * (float) Math.sin(drift)) * fit;
                cy = height / 2f + (arc[1] - 360 + 10 * motion * (float) Math.cos(drift * 0.8)) * fit;
                rx = ry = arc[2] * fit * (1 + 0.012f * motion * (float) Math.sin(drift * 1.3));
                alpha = opacity * arc[5];
                core = Math.max(1.5f * pixel, height * 0.0065f * thick * arc[6]);
                from = Math.toRadians(arc[3] + 1.4f * motion * (float) Math.sin(drift * 0.6));
                span = Math.toRadians(arc[4] - arc[3]);
            }
            for (int layer = 0; layer < 3; layer++) { // Schein, Rand, Kern
                float wide = core * (layer == 0 ? 9 : layer == 1 ? 3.4f : 1.5f), strength = layer == 0 ? 0.1f * glow : layer == 1 ? 0.26f : 0.75f;
                int color = layer == 2 ? Ui.mix(rgb, 0xFFFFFF, 0.45f) : rgb;
                if (strength <= 0) continue;
                for (int i = 0; i < ARC_STEPS; i++) {
                    for (int k = 0; k < 4; k++) { // außen, außen weiter, innen weiter, innen
                        boolean next = k == 1 || k == 2, inner = k >= 2;
                        double t = (i + (next ? 1 : 0)) / (double) ARC_STEPS, a = from + span * t;
                        float r = (inner ? -wide : wide) / 2;
                        float along = ring ? 1 : (float) (Math.pow(Math.max(0, Math.sin(Math.PI * t)), 0.7) * (0.7 + 0.3 * Math.cos(t * 6.28 - drift * 0.8)));
                        used = corner(quads, used, cx + (float) Math.cos(a) * (rx + r), cy + (float) Math.sin(a) * (ry + r), color, Math.min(1, alpha * strength * along), inner ? 1 : 0);
                    }
                }
            }
        }
        FlatQuads.add(context, quads, 0, used, 1, new net.minecraft.client.gui.ScreenRect(0, 0, width, height));
    }

    /** Eine Ecke für FlatQuads; u liegt im Linienteil der Schein-Textur, v läuft quer zur Linie */
    private static int corner(float[] quads, int at, float x, float y, int rgb, float alpha, float v) {
        quads[at++] = x;
        quads[at++] = y;
        quads[at++] = 0;
        quads[at++] = Float.intBitsToFloat(rgb & 0xFFFFFF);
        quads[at++] = alpha;
        quads[at++] = 0.65f;
        quads[at++] = v;
        return at;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        spots.clear();
        shown.target(closing ? 0 : 1);
        float appear = shown.value();
        if (closing && shown.done()) {
            client.setScreen(parent);
            return;
        }
        Ui.fade = appear;
        try {
            if (presetsOpen || editing != null) detail(context, mouseX, mouseY, appear);
            else {
                settings.preview = null;
                board(context, mouseX, mouseY, appear);
                renderPanel(context, mouseX, mouseY, delta);
            }
        } finally {
            Ui.fade = 1;
        }
    }

    private void place(float w, float h, float appear, int mouseX, int mouseY) {
        // Mittig: höchstens 68 % der GUI-Größe, links und rechts und oben und unten mindestens 9 % frei
        // Öffnen wächst von 86 % mit einem kleinen Überschwinger auf 100 %, Schließen schrumpft ohne Überschwinger zurück
        float pop = 0.86f + 0.14f * appear + (closing ? 0 : 0.035f * (float) Math.sin(Math.PI * appear));
        // eingebettet (Fenster der Seitenleiste): das Fenster ist schon im Menü-Maßstab, also nur einpassen
        // Menügröße (Design): ab 100 % darf das Menü bis fast an den Rand
        float size = settings.number("design.menusize") / 100f, room = Math.min(0.96f, 0.82f * Math.max(1, size));
        scale = embedded ? Math.min(1f, Math.min(width / w, height / h)) * pop : Math.min(0.68f * size, Math.min(width * room / w, height * room / h)) * pop;
        originX = (width - w * scale) / 2;
        originY = (height - h * scale) / 2;
        pointerX = (mouseX - originX) / scale;
        pointerY = (mouseY - originY) / scale;
    }

    /** Spalten wie in der Vorlage: je Kategorie eine Karte, Suche darunter */
    private void board(DrawContext context, int mouseX, int mouseY, float appear) {
        List<String> columns = columns();
        int count = columns.size();
        // Alle Spalten in voller Breite, mittig. Nur wenn das Bild dafür zu schmal ist (sie würden unter MIN_SCALE schrumpfen),
        // zeigt es so viele ganze Spalten wie passen; der Rest scrollt waagerecht (Shift + Mausrad, Touchpad, Pfeile)
        float wide = count * COLUMN + (count - 1) * GAP, columnHeight = HEAD + VISIBLE * ROW + 6, top = 24;
        int fit = Math.max(2, (int) ((width * 0.82f / MIN_SCALE + GAP) / (COLUMN + GAP)));
        float total = Math.min(wide, fit * COLUMN + (fit - 1) * GAP);
        sideMax = wide - total;
        sideGoal = Math.max(0, Math.min(sideGoal, sideMax));
        side += (sideGoal - side) * 0.3f;
        place(offset() + total, top + columnHeight + 24, appear, mouseX, mouseY);
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(originX, originY);
        context.getMatrices().scale(scale, scale);

        shiftX = 0;
        // Kopfzeile: nur die Marke, mittig über allem
        float brandW = Ui.boldWidth("WhiteVisuals") + 32, full = offset() + total;
        boolean slim = panels();
        shownAbout = about;
        about = null;
        if (slim && shownAbout != null) about(context, shownAbout, full);
        else {
        Ui.black(context, full / 2 - brandW / 2, 0, brandW, 18, 9, panel(), 0.9f * glass() * appear);
        Ui.icon(context, Ui.Icon.PLANET, full / 2 - brandW / 2 + 9, 4, 10, WHITE);
        Ui.bold(context, "White", full / 2 - brandW / 2 + 23, 5, WHITE);
        Ui.bold(context, "Visuals", full / 2 - brandW / 2 + 23 + Ui.boldWidth("White", scale), 5, 0xFF000000 | Ui.mix(0xFFFFFF, accent(), 0.8f));
        }
        if (!slim) rail(context, top, columnHeight, appear);
        // Spalten rechts neben der Seitenleiste
        context.getMatrices().translate(offset(), 0);
        pointerX -= offset();
        shiftX = offset();

        float x = 0;
        String needle = search.toLowerCase(Locale.ROOT);
        context.enableScissor(-2, Math.round(top), Math.round(total + 2), Math.round(top + columnHeight));
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(-side, 0);
        pointerX += side;
        shiftX -= side;
        for (String id : columns) {
            if (slim) slab(context, x, top, COLUMN, columnHeight, 9, appear);
            else Ui.black(context, x, top, COLUMN, columnHeight, 11, panel(), 0.92f * glass() * appear);
            List<Catalog.Module> modules = modulesOf(id);
            String enabled = String.valueOf(modules.stream().filter(m -> settings.chosen(m.id())).count());
            if (slim || glassMode()) { // Glas: Icon und Titel mittig, Zahl der aktiven klein rechts
                String title = tr("whitevisuals.category." + id);
                float tw = Ui.boldWidth(title) + 12, tx = x + COLUMN / 2f - tw / 2;
                Ui.icon(context, columnIcon(id), tx, top + 6.5f, 8, Ui.alpha(Ui.mix(accent(), 0xFFFFFF, 0.3f), 1));
                Ui.bold(context, title, tx + 12, top + 7, WHITE);
                if (!slim) Ui.text(context, enabled, x + COLUMN - 9 - Ui.width(enabled), top + 7, 0xFF6C6C76);
            } else {
                Ui.bold(context, tr("whitevisuals.category." + id), x + 9, top + 7, WHITE);
                Ui.icon(context, columnIcon(id), x + COLUMN - 17, top + 6.5f, 8, SOFT);
                Ui.text(context, enabled, x + COLUMN - 21 - Ui.width(enabled), top + 7, SOFT);
            }
            // Liste der Spalte, scrollt für sich
            paneX = x + 4;
            paneW = COLUMN - 8;
            paneTop = top + HEAD;
            paneBottom = top + columnHeight - 4;
            columnArea.put(id, new float[] {x, top, COLUMN, columnHeight});
            scroll = columnScroll.getOrDefault(id, 0f);
            context.enableScissor(Math.round(paneX - 2), Math.round(paneTop), Math.round(paneX + paneW + 2), Math.round(paneBottom));
            context.getMatrices().pushMatrix();
            context.getMatrices().translate(0, -scroll);
            pointerY += scroll;
            inPane = true;
            float y = paneTop;
            for (Catalog.Module module : modules) {
                String name = moduleName(module.id());
                if (!search.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(needle)) continue;
                row(context, module, name, paneX, y);
                y += ROW;
            }
            if (id.equals("themes")) y = themeRows(context, paneX, y, paneW);
            inPane = false;
            pointerY -= scroll;
            context.getMatrices().popMatrix();
            context.disableScissor();
            float room = paneBottom - paneTop, content = y - paneTop;
            float goal = Math.max(0, Math.min(columnScroll.getOrDefault(id + "#goal", 0f), content - room));
            columnScroll.put(id + "#goal", goal);
            columnScroll.put(id, scroll + (goal - scroll) * 0.35f);
            if (content > room) {
                // Weiche Kanten: oben, sobald gescrollt ist, unten, solange noch mehr folgt; dazu eine schmale Leiste (heller über der Spalte)
                int edge = Ui.alpha(Ui.base(), (slim || glassMode() ? 0.3f : 0.9f) * appear), clear = Ui.alpha(Ui.base(), 0);
                float fadeTop = Math.min(1, scroll / 8), fadeBottom = Math.min(1, (content - room - scroll) / 8);
                if (fadeTop > 0.02f) context.fillGradient(Math.round(paneX), Math.round(paneTop), Math.round(paneX + paneW), Math.round(paneTop + 8 * fadeTop), edge, clear);
                if (fadeBottom > 0.02f) context.fillGradient(Math.round(paneX), Math.round(paneBottom - 8 * fadeBottom), Math.round(paneX + paneW), Math.round(paneBottom), clear, edge);
                float bar = Math.max(10, room * room / content), at = paneTop + (room - bar) * scroll / (content - room);
                boolean near = pointerX >= x && pointerX < x + COLUMN && pointerY >= top && pointerY < top + columnHeight;
                Ui.round(context, x + COLUMN - 3.5f, paneTop, 1.5f, room, 0.75f, 0x0DFFFFFF);
                Ui.round(context, x + COLUMN - 3.5f, at, 1.5f, bar, 0.75f, near ? 0x8CFFFFFF : 0x40FFFFFF);
            }
            x += COLUMN + GAP;
        }
        pointerX -= side;
        shiftX += side;
        context.getMatrices().popMatrix();
        context.disableScissor();
        if (sideMax > 0) {
            // weiche Ränder, wo noch Spalten folgen, und runde Pfeil-Knöpfe außen
            int edge = Ui.alpha(Ui.base(), 0.85f * appear), clear = Ui.alpha(Ui.base(), 0);
            if (side > 1) {
                fillSide(context, 0, top, 14, columnHeight, edge, clear);
                arrow(context, -16, top + columnHeight / 2 - 7, true, appear);
            }
            if (side < sideMax - 1) {
                fillSide(context, total - 14, top, 14, columnHeight, clear, edge);
                arrow(context, total + 2, top + columnHeight / 2 - 7, false, appear);
            }
        }

        pointerX += offset();
        shiftX = 0;
        context.getMatrices().translate(-offset(), 0);
        dock(context, full, top + columnHeight + 6, appear);
        context.getMatrices().popMatrix();
    }

    /** Modul unter der Maus: sein Name und seine Beschreibung stehen über den Glas-Spalten (Stand des vorigen Bildes) */
    private String about, shownAbout;

    private void about(DrawContext context, String id, float full) {
        String name = moduleName(id), key = "whitevisuals.desc." + id, text = Ui.fit(Text.translatable(key).getString(), full);
        Ui.bold(context, name, full / 2 - Ui.boldWidth(name) / 2f, 0, 0xFF000000 | accent());
        if (!text.startsWith("whitevisuals.")) Ui.text(context, text, full / 2 - Ui.width(text) / 2f, 11, 0xFFE4E6EC);
    }

    /** Fläche der Glas-Spalten: ruhiges, durchscheinendes Schieferglas ohne Glanzkante */
    private void slab(DrawContext context, float x, float y, float w, float h, float radius, float appear) {
        Ui.round(context, x - 1, y + 1, w + 2, h + 1, radius + 1, Ui.alpha(0x000000, 0.16f * appear));
        Ui.round(context, x, y, w, h, radius, Ui.alpha(Ui.mix(0x12161E, panel(), 0.3f), Math.min(1, 0.8f * glass()) * appear));
    }

    private static final List<String> THEME_ORDER = List.of("midnight", "ocean", "violet", "ruby", "thcoral", "thamber", "sunset", "thlime", "emerald", "thteal", "sakura", "mono");
    private static final String[] GLASS_TONES = {"#000000", "#12161e", "#0a1a2e", "#062a3a", "#06241a", "#241804", "#2a0608", "#2a0a1c", "#160a2e", "#2a2c34"};
    private boolean colorTab;

    /** Inhalt der Themen-Karte: oben Themen oder Farben, darunter die Auswahl; ein Klick gilt sofort */
    private float themeRows(DrawContext context, float x, float y, float w) {
        for (int tab = 0; tab < 2; tab++) {
            boolean active = colorTab == (tab == 1);
            float tx = x + tab * (w / 2);
            String label = tr(tab == 0 ? "whitevisuals.menu.themes" : "whitevisuals.menu.colors");
            if (active || over(tx, y, w / 2 - 1, 13)) Ui.round(context, tx, y, w / 2 - 1, 13, 5, active ? Ui.alpha(accent(), 0.28f) : 0x12FFFFFF);
            Ui.text(context, label, tx + w / 4 - Ui.width(label) / 2f, y + 2.5f, active ? WHITE : SOFT);
            boolean colors = tab == 1;
            spot(tx, y, w / 2 - 1, 13, false, (px, py, b) -> {
                colorTab = colors;
                Sounds.play(true, volume());
            });
        }
        y += 17;
        if (!colorTab) {
            for (String id : THEME_ORDER) {
                String[] theme = THEMES.get(id);
                int rgb = Integer.parseInt(theme[0].substring(1), 16);
                boolean active = accent() == rgb && settings.get("design.theme").equals(id), hover = over(x, y, w, 13);
                if (active || hover) Ui.round(context, x, y, w, 13, 4, active ? Ui.alpha(rgb, 0.24f) : 0x12FFFFFF);
                Ui.round(context, x + 4, y + 2.5f, 8, 8, 2.5f, 0xFF000000 | rgb);
                Ui.text(context, Ui.fit(tr("whitevisuals.choice." + id), w - 20), x + 16, y + 2.5f, active || hover ? WHITE : 0xFFC4C6D0);
                spot(x, y, w, 13, false, (px, py, b) -> {
                    settings.set("design.theme", id);
                    theme(id);
                    Sounds.play(true, volume());
                });
                y += ROW;
            }
            return y;
        }
        for (int part = 0; part < 2; part++) {
            String key = part == 0 ? Catalog.ACCENT.key() : "design.glasscolor";
            Ui.text(context, Ui.fit(tr(part == 0 ? "whitevisuals.menu.accent" : "whitevisuals.option.glasscolor"), w), x + 2, y, SOFT);
            y += 12;
            String[] tones = part == 0 ? java.util.Arrays.copyOfRange(SWATCHES, 1, SWATCHES.length) : GLASS_TONES;
            for (int i = 0; i < tones.length; i++) {
                String value = tones[i];
                int rgb = Integer.parseInt(value.substring(1), 16);
                float cx = x + i % 5 * (w / 5) + 1, cy = y + i / 5 * 18;
                Ui.round(context, cx, cy, w / 5 - 3, 14, 4, 0xFF000000 | rgb);
                boolean active = settings.color(key) == rgb;
                Ui.outline(context, cx, cy, w / 5 - 3, 14, 4, active ? WHITE : over(cx, cy, w / 5 - 3, 14) ? 0xA0FFFFFF : 0x28FFFFFF);
                spot(cx, cy, w / 5 - 3, 14, false, (px, py, b) -> {
                    settings.set("design.theme", "custom");
                    settings.set(key, value);
                    Sounds.play(true, volume());
                });
            }
            y += (tones.length + 4) / 5 * 18 + 4;
        }
        button(context, x, y, w, tr("whitevisuals.design.more"), () -> openPanel("design", 24));
        return y + 18;
    }

    /** Glas-Spalten ohne Seitenleiste: ihre Einträge als Symbole in einer Pille links neben der Suche */
    private void shortcuts(DrawContext context, float right, float y, float appear) {
        List<RailItem> items = railItems();
        float w = items.size() * 18 + 6, x = right - w;
        slab(context, x, y, w, 16, 6, appear);
        for (int i = 0; i < items.size(); i++) {
            RailItem item = items.get(i);
            float ix = x + 3 + i * 18;
            boolean open = item.id().equals(panelId) && panelScreen != null, hover = over(ix, y, 18, 16);
            if (open || hover) Ui.round(context, ix + 1, y + 1.5f, 16, 13, 5, open ? Ui.alpha(accent(), 0.28f) : 0x16FFFFFF);
            Ui.icon(context, item.icon(), ix + 5, y + 4, 8, open || hover ? WHITE : SOFT);
            if (hover) Ui.text(context, item.label(), ix + 9 - Ui.width(item.label()) / 2f, y + 19, WHITE);
            spot(ix, y, 18, 16, false, (px, py, b) -> openPanel(item.id(), 24));
        }
    }

    /* ---------- Untere Leiste: Suche (mittig unter dem Logo), Schnellauswahl der Farbe, Einstellungen des Menüs ---------- */

    private static final List<String> QUICK = List.of("mono", "midnight", "ocean", "violet", "sakura", "ruby", "sunset", "emerald");
    private boolean dockOpen;

    private void dock(DrawContext context, float full, float y, float appear) {
        float sw = 130, sx = full / 2 - sw / 2;
        boolean slim = panels();
        if (slim) {
            slab(context, sx, y, sw, 16, 6, appear);
            shortcuts(context, sx - GAP, y, appear);
        } else Ui.black(context, sx, y, sw, 16, 8, panel(), 0.92f * glass() * appear);
        if (!search.isEmpty()) Ui.outline(context, sx, y, sw, 16, 8, 0x80FFFFFF);
        Ui.icon(context, Ui.Icon.SEARCH, sx + 7, y + 4, 8, SOFT);
        String typed = search.isEmpty() ? tr("whitevisuals.search") : search + (System.currentTimeMillis() / 500 % 2 == 0 ? "_" : "");
        Ui.text(context, typed, sx + 19, y + 4, search.isEmpty() ? 0xFF6C6C76 : WHITE);

        // Zahnrad ganz rechts, links davon die Farben; bei wenigen Spalten nur so viele Farben, wie neben die Suche passen
        float gear = full - 22;
        boolean over = over(gear, y, 22, 16);
        if (slim) slab(context, gear, y, 22, 16, 6, appear);
        else Ui.black(context, gear, y, 22, 16, 8, panel(), 0.92f * glass() * appear);
        if (dockOpen || over) Ui.round(context, gear, y, 22, 16, 8, dockOpen ? Ui.alpha(accent(), 0.22f) : 0x14FFFFFF);
        Ui.icon(context, Ui.Icon.SLIDERS, gear + 7, y + 4, 8, dockOpen || over ? WHITE : SOFT);
        spot(gear, y, 22, 16, false, (px, py, b) -> {
            dockOpen = !dockOpen;
            Sounds.play(dockOpen, volume());
        });
        int fits = slim ? 0 : Math.max(0, Math.min(QUICK.size(), (int) ((gear - GAP - (sx + sw + GAP) - 10) / 19)));
        if (fits > 0) {
            float w = fits * 19 + 7, x = gear - GAP - w;
            Ui.black(context, x, y, w, 16, 8, panel(), 0.92f * glass() * appear);
            for (int i = 0; i < fits; i++) {
                String id = QUICK.get(i);
                int rgb = Integer.parseInt(THEMES.get(id)[0].substring(1), 16);
                float cx = x + 5 + i * 19;
                boolean active = accent() == rgb;
                blend(context, cx, y + 4, 16, 8, 4, 0xFFFFFF, rgb);
                if (active || over(cx - 1, y, 18, 16)) Ui.outline(context, cx - 1.5f, y + 2.5f, 19, 11, 5.5f, active ? WHITE : 0x80FFFFFF);
                spot(cx - 1, y, 18, 16, false, (px, py, b) -> {
                    settings.set("design.theme", id);
                    theme(id);
                    Sounds.play(true, volume());
                });
            }
        }
        if (dockOpen) dockPanel(context, full, y, appear);
    }

    /** Kleine Karte über dem Zahnrad: das Aussehen des Menüs selbst, jede Zeile ein Schalter */
    private void dockPanel(DrawContext context, float full, float bottom, float appear) {
        String[][] rows = {{"design.blur", tr("whitevisuals.option.blur")}, {"menuwaves", moduleName("menuwaves")}, {"design.glassmode", tr("whitevisuals.option.glassmode")},
            {"design.stars", tr("whitevisuals.option.stars")}, {"design.glare", tr("whitevisuals.option.glare")}, {"design.icons", tr("whitevisuals.option.icons")},
            {"design.layout", tr("whitevisuals.option.layout") + ": " + tr("whitevisuals.choice." + settings.get("design.layout"))}};
        float w = 128, h = rows.length * 16 + 43, x = full - w, y = bottom - h - 4;
        Ui.round(context, x, y, w, h, 10, Ui.alpha(0x0B0B0F, 0.99f * appear)); // liegt über den Spalten: kräftiger Grund
        Ui.outline(context, x, y, w, h, 10, 0x2EFFFFFF);
        spot(x, y, w, h, false, (px, py, b) -> {}); // Klicks neben den Zeilen nicht an die Module darunter geben
        float ry = y + 4;
        for (String[] row : rows) {
            String key = row[0];
            boolean module = key.equals("menuwaves"), layout = key.equals("design.layout");
            boolean on = module ? settings.chosen(key) : layout ? !settings.get(key).equals("classic") : settings.on(key);
            if (over(x + 3, ry, w - 6, 16)) Ui.round(context, x + 3, ry, w - 6, 16, 6, 0x14FFFFFF);
            Ui.text(context, Ui.fit(row[1], w - 36), x + 9, ry + 4, on ? WHITE : SOFT);
            Ui.toggle(context, x + w - 24, ry + 3.5f, accent(), glide("dock:" + key, on));
            spot(x + 3, ry, w - 6, 16, false, (px, py, b) -> {
                if (module) settings.toggle(key);
                else settings.set(key, layout ? nextLayout() : on ? "off" : "on");
                Sounds.play(!on, volume());
            });
            ry += 16;
        }
        // Größe in Schritten: ein Regler würde das Menü unter der Maus wegziehen
        int size = Math.round(settings.number("design.menusize"));
        Ui.text(context, tr("whitevisuals.option.menusize"), x + 9, ry + 5, WHITE);
        String shown = size + " %";
        Ui.text(context, shown, x + w - 34 - Ui.width(shown) / 2f, ry + 5, WHITE);
        for (int step : new int[] {-10, 10}) {
            float bx = step < 0 ? x + w - 67 : x + w - 20;
            Ui.round(context, bx, ry + 2, 14, 13, 6, over(bx, ry + 2, 14, 13) ? 0x33FFFFFF : 0x1AFFFFFF);
            Ui.bold(context, step < 0 ? "–" : "+", bx + 7 - Ui.boldWidth(step < 0 ? "–" : "+") / 2f, ry + 4.5f, WHITE);
            spot(bx, ry + 2, 14, 13, false, (px, py, b) -> {
                settings.set("design.menusize", String.valueOf(Math.max(60, Math.min(160, size + step))));
                Sounds.play(true, volume());
            });
        }
        ry += 18;
        button(context, x + 4, ry + 2, w - 8, tr("whitevisuals.design.more"), () -> {
            dockOpen = false;
            openPanel("design", 24);
        });
    }

    private String nextLayout() {
        return switch (settings.get("design.layout")) {
            case "panels" -> "groups";
            case "groups" -> "classic";
            default -> "panels";
        };
    }

    /** Weicher Übergang eines Schalters, 0 = aus, 1 = an */
    private float glide(String key, boolean on) {
        float value = switches.getOrDefault(key, on ? 1f : 0f);
        value += ((on ? 1 : 0) - value) * 0.28f;
        switches.put(key, value);
        return value;
    }

    /** Pille mit Verlauf von links nach rechts; jede Stufe liegt mit eigener Rundung über der vorigen */
    private static void blend(DrawContext context, float x, float y, float w, float h, float radius, int from, int to) {
        Ui.round(context, x, y, w, h, radius, 0xFF000000 | from);
        float room = w - 2 * radius;
        for (int i = 1; i <= 8 && room > 0; i++) Ui.round(context, x + room * i / 8, y, w - room * i / 8, h, radius, 0xFF000000 | Ui.mix(from, to, i / 8f));
    }

    /** Farbton einer Zeile: oben in der Spalte fast weiß, nach unten die gewählte Farbe */
    private int tone(float y) {
        return Ui.mix(0xFFFFFF, accent(), Math.max(0.2f, Math.min(1, (y - scroll - paneTop) / Math.max(1, paneBottom - paneTop - ROW))));
    }

    /* ---------- Seitenleiste: Configs, Design, HUD-Editor, Wegpunkte, Freunde, Events ---------- */

    /** Breite der Seitenleiste links neben den Spalten; Verschiebung der gerade gezeichneten Fläche für die Klickflächen */
    private static final int RAIL = 88;
    private float shiftX;
    /** Fenster, das rechts aus der Seitenleiste fährt: Inhalt, gewählter Eintrag, Höhe seines Knopfs, Ausfahr-Animation */
    private Screen panelScreen;
    private String panelId;
    private float panelAnchor;
    private Anim panelShown = new Anim(260, 0, true);
    /** In einem Fenster der Seitenleiste eingebettet: „Zurück“ schließt das Fenster statt zur Modulauswahl zu gehen */
    private boolean embedded, embeddedDone;

    private record RailItem(String id, Ui.Icon icon, String label) {}

    private List<RailItem> railItems() {
        List<RailItem> items = new java.util.ArrayList<>(List.of(new RailItem("configs", Ui.Icon.SLIDERS, "Configs"),
            new RailItem("design", Ui.Icon.PALETTE, "Design"), new RailItem("hud", Ui.Icon.LAYOUT, tr("whitevisuals.module.layout"))));
        if (client.world != null) items.add(new RailItem("waypoints", Ui.Icon.PIN, tr("whitevisuals.module.waypoints")));
        items.add(new RailItem("friends", Ui.Icon.PERSON, tr("whitevisuals.module.friends")));
        items.add(new RailItem("events", Ui.Icon.CLOCK, tr("whitevisuals.events.title")));
        return items;
    }

    private void rail(DrawContext context, float top, float height, float appear) {
        Ui.black(context, 0, top, RAIL, height, 11, panel(), 0.92f * glass() * appear);
        Ui.bold(context, "Menu", 9, top + 7, WHITE);
        Ui.round(context, RAIL - 18, top + 7.5f, 8, 8, 4, 0xFF000000 | accent()); // Akzentfarbe auf einen Blick
        float y = top + HEAD;
        for (RailItem item : railItems()) {
            boolean open = item.id().equals(panelId) && panelScreen != null, hover = over(4, y, RAIL - 8, 20);
            Ui.round(context, 4, y, RAIL - 8, 20, 7, open ? Ui.alpha(accent(), 0.22f) : hover ? 0x1AFFFFFF : 0x0AFFFFFF);
            if (open) Ui.round(context, 4, y + 5, 2, 10, 1, 0xFF000000 | accent());
            Ui.icon(context, item.icon(), 11, y + 6, 8, open || hover ? WHITE : SOFT);
            Ui.text(context, Ui.fit(item.label(), RAIL - 36), 24, y + 6, open || hover ? WHITE : SOFT);
            Ui.text(context, "›", RAIL - 15, y + 5.5f, open ? WHITE : 0xFF55555E);
            float anchor = y;
            spot(4, y, RAIL - 8, 20, false, (px, py, b) -> openPanel(item.id(), anchor));
            y += 24;
        }
    }

    /** Eintrag öffnen: HUD-Editor als ganzer Bildschirm, alles andere als Fenster rechts vom Knopf; erneuter Klick schließt */
    private void openPanel(String id, float anchor) {
        Sounds.play(true, volume());
        if (id.equals("hud")) {
            client.setScreen(new HudEditorScreen(settings, this));
            return;
        }
        if (id.equals(panelId) && panelScreen != null) {
            closePanel();
            return;
        }
        Screen screen = switch (id) {
            case "waypoints" -> new WaypointScreen(this);
            case "friends" -> new FriendsScreen(this);
            case "events" -> new EventsScreen(this);
            default -> { // Configs und Design: dieselbe Ansicht wie bisher, nur eingebettet
                MenuScreen inner = new MenuScreen(settings, this);
                inner.embedded = true;
                if (id.equals("configs")) inner.showConfigs();
                else inner.editing = DESIGN;
                yield inner;
            }
        };
        panelScreen = screen;
        panelId = id;
        panelAnchor = anchor;
        panelShown = new Anim(260, 0, true);
        panelShown.target(1);
        float[] r = panelRect();
        screen.init(Math.round(r[2]), Math.round(r[3])); // in Menü-Einheiten: Inhalt so groß wie die Spalten
    }

    private void closePanel() {
        panelShown.target(0);
    }

    /** Fenster in Menü-Einheiten: direkt rechts an der Seitenleiste, so hoch wie Spalten und Suche, höchstens 330 breit */
    private float[] panelRect() {
        return new float[] {panels() ? 6 : RAIL + 6, 24, PANEL_W, HEAD + VISIBLE * ROW + 6 + 22};
    }

    private static final int PANEL_W = 330;

    /** Bildschirm-Punkt → Punkt im Fenster (Menü-Einheiten) */
    private double[] toPanel(double x, double y) {
        float[] r = panelRect();
        return new double[] {(x - originX) / scale - r[0], (y - originY) / scale - r[1]};
    }

    /** Fenster zeichnen: fährt von links aus der Leiste heraus (Breite wächst, Inhalt gleitet mit und blendet ein) */
    private void renderPanel(DrawContext context, int mouseX, int mouseY, float delta) {
        if (panelScreen == null) return;
        float t = panelShown.value();
        if (t <= 0.001f && panelShown.done()) {
            panelScreen = null;
            panelId = null;
            return;
        }
        if (panelScreen instanceof MenuScreen inner && inner.embeddedDone) {
            inner.embeddedDone = false;
            closePanel();
        }
        float[] r = panelRect();
        context.createNewRootLayer();
        var matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(originX, originY);
        matrices.scale(scale, scale);
        matrices.translate(r[0] - (1 - t) * 24, r[1]);
        context.enableScissor(-2, -2, Math.round(r[2] * t) + 2, Math.round(r[3]) + 2); // Breite wächst beim Ausfahren
        float fade = Ui.fade;
        Ui.fade = fade * t;
        try {
            // deckender Grund, damit die Spalten nicht durchscheinen; darauf der Inhalt
            Hud.glow(context, 0, 0, r[2], r[3], 12, accent(), 0.18f * t);
            Ui.round(context, 0, 0, r[2], r[3], 12, Ui.alpha(0x050507, 0.97f * t));
            Ui.black(context, 0, 0, r[2], r[3], 12, panel(), 0.98f);
            Ui.outline(context, 0, 0, r[2], r[3], 12, 0x1FFFFFFF);
            double[] at = toPanel(mouseX, mouseY);
            panelScreen.render(context, (int) Math.round(at[0]), (int) Math.round(at[1]), delta);
        } finally {
            Ui.fade = fade;
            context.disableScissor();
            matrices.popMatrix();
        }
    }

    private boolean inPanel(double x, double y) {
        if (panelScreen == null || panelShown.value() < 0.5f) return false;
        float[] r = panelRect();
        double[] at = toPanel(x, y);
        return at[0] >= 0 && at[0] < r[2] && at[1] >= 0 && at[1] < r[3];
    }

    private Click shifted(Click click) {
        double[] at = toPanel(click.x(), click.y());
        return new Click(at[0], at[1], click.buttonInfo());
    }

    /** Kleinste Größe der Spalten, bevor waagerecht gescrollt wird; waagerechte Verschiebung (aktuell, Ziel, höchstens) */
    private static final float MIN_SCALE = 0.5f;
    private float side, sideGoal, sideMax;

    /** Waagerechter Verlauf (links → rechts) */
    private static void fillSide(DrawContext context, float x, float y, float w, float h, int from, int to) {
        int steps = 7;
        for (int i = 0; i < steps; i++) {
            int color = Ui.alpha(from, 0) | (Math.round(((from >>> 24) + ((to >>> 24) - (from >>> 24)) * (i + 0.5f) / steps)) << 24);
            context.fill(Math.round(x + w * i / steps), Math.round(y), Math.round(x + w * (i + 1) / steps), Math.round(y + h), color);
        }
    }

    /** Runder Pfeil-Knopf neben den Spalten: eine Spalte weiter */
    private void arrow(DrawContext context, float x, float y, boolean back, float appear) {
        boolean hover = over(x, y, 14, 14);
        Ui.black(context, x, y, 14, 14, 7, panel(), 0.92f * glass() * appear);
        Ui.outline(context, x, y, 14, 14, 7, hover ? 0x99FFFFFF : 0x26FFFFFF);
        for (int k = 0; k < 3; k++) {
            float px = back ? x + 9 - k : x + 5 + k; // Spitze zeigt nach außen
            context.fill(Math.round(px), Math.round(y + 4 + k), Math.round(px + 1), Math.round(y + 10 - k), WHITE);
        }
        spot(x, y, 14, 14, false, (px, py, b) -> sideGoal += (back ? -1 : 1) * (COLUMN + GAP));
    }

    /** Breite der Vorschau rechts neben den Einstellungen eines Cosmetics */
    private static final int PREVIEW = 112;
    private float previewYaw = 200, dragAnchor;
    private long lastDrag, lastFrame, changedAt;
    private String lastLook = "";

    private boolean previewing() {
        return !presetsOpen && editing != null && editing != DESIGN && ("cosmetics".equals(Catalog.HOME.get(editing.id())) && client.player != null || bars());
    }

    /** Leben, Hunger, Rüstung: Vorschau der Symbole statt der Figur */
    private boolean bars() {
        return editing != null && editing.id().equals("statusbars");
    }

    /**
     * Vorschau: der eigene Spieler mit Skin und allen angelegten Cosmetics, dreht sich langsam; Ziehen dreht ihn von Hand.
     * Gezeichnet wird der echte Spieler über den Weg des Inventars, darum erscheint alles genau wie im Spiel.
     */
    private void preview(DrawContext context, float appear) {
        float x = W + 6;
        Ui.black(context, x, 0, PREVIEW, H, 14, panel(), 0.95f * glass() * appear);
        Ui.bold(context, tr("whitevisuals.preview"), x + 12, 11, WHITE);
        if (bars()) { // Beispielwerte im gewählten Stil, zweifach vergrößert
            var matrices = context.getMatrices();
            matrices.pushMatrix();
            matrices.translate(x + (PREVIEW - 81 * 1.2f) / 2f, 40);
            matrices.scale(1.2f, 1.2f);
            StatusBars.preview(context, 0, 0);
            matrices.popMatrix();
            return;
        }
        String hint = tr("whitevisuals.preview.hint");
        Ui.text(context, hint, x + PREVIEW / 2f - Ui.width(hint) / 2f, H - 16, SOFT);
        Ui.round(context, x + PREVIEW * 0.2f, H - 30, PREVIEW * 0.6f, 3, 1.5f, 0x1AFFFFFF); // Boden
        spot(x, 27, PREVIEW, H - 27, true, (px, py, button) -> {
            long now = System.currentTimeMillis();
            if (now - lastDrag > 120) dragAnchor = px;
            previewYaw += (px - dragAnchor) * 2.4f;
            dragAnchor = px;
            lastDrag = now;
        });
        long now = System.currentTimeMillis();
        float dt = lastFrame == 0 ? 0 : Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        if (now - lastDrag > 1800) previewYaw += dt * 24; // nach dem Loslassen dreht er sich weiter
    }

    /** Spieler in die Vorschau (Bildschirm-Koordinaten, nach dem Zurücksetzen der Matrix) */
    private void previewFigure(DrawContext context) {
        var player = client.player;
        int x1 = Math.round(originX + (W + 10) * scale), x2 = Math.round(originX + (W + 2 + PREVIEW) * scale);
        int y1 = Math.round(originY + 30 * scale), y2 = Math.round(originY + (H - 26) * scale);
        // Design gewechselt: weiche Drehung und kurzes Einfedern statt hartem Umspringen
        StringBuilder look = new StringBuilder(editing.id());
        for (var option : editing.options()) look.append('|').append(settings.get(option.key()));
        if (!look.toString().equals(lastLook)) {
            if (!lastLook.isEmpty() && lastLook.startsWith(editing.id() + "|")) changedAt = System.currentTimeMillis();
            lastLook = look.toString();
        }
        float t = changedAt == 0 ? 1 : Math.min(1, (System.currentTimeMillis() - changedAt) / 480f);
        float ease = t < 0.5f ? 4 * t * t * t : 1 - (float) Math.pow(-2 * t + 2, 3) / 2, pop = 1 - 0.07f * (float) Math.sin(Math.PI * t);
        var state = client.getEntityRenderDispatcher().getAndUpdateRenderState(player, 1f);
        if (state instanceof net.minecraft.client.render.entity.state.LivingEntityRenderState living) {
            living.bodyYaw = previewYaw + 360 * ease;
            living.relativeHeadYaw = 0;
            living.pitch = 0;
            living.displayName = null;
            living.invisible = false;
        }
        // Figur so klein, dass Hut, Flügel, Haustier, Aura und Gegenstand ganz ins Fenster passen (vorher füllte sie es und wurde abgeschnitten)
        float size = Math.min((y2 - y1) / 3.4f, (x2 - x1) / 1.9f) * pop;
        // Welt-Cosmetics (Aura, Hut, Kopfhörer-Funken) flach dazu: Hinteres vor der Figur zeichnen, Vorderes danach darüber
        float[] quads = Visuals.effects == null ? new float[0] : Visuals.effects.previewQuads(client, player.getYaw() - previewYaw);
        float cx = (x1 + x2) / 2f, cy = (y1 + y2) / 2f, middle = player.getHeight() / 2 + 0.0625f;
        float[] back = new float[quads.length], front = new float[quads.length];
        int backEnd = 0, frontEnd = 0;
        for (int q = 0; q + 28 <= quads.length; q += 28) {
            float depth = (quads[q + 2] + quads[q + 9] + quads[q + 16] + quads[q + 23]) / 4;
            float[] target = depth > 0 ? back : front;
            int at = depth > 0 ? backEnd : frontEnd;
            for (int k = 0; k < 28; k += 7) {
                target[at + k] = cx + quads[q + k] * size;
                target[at + k + 1] = cy - (quads[q + k + 1] - middle) * size;
                System.arraycopy(quads, q + k + 2, target, at + k + 2, 5);
            }
            if (depth > 0) backEnd += 28; else frontEnd += 28;
        }
        // nur im Vorschaufenster, nie über dessen Rand
        var clip = new net.minecraft.client.gui.ScreenRect(Math.round(originX + (W + 7) * scale), Math.round(originY + 28 * scale),
            Math.round((PREVIEW - 2) * scale), Math.round((H - 32) * scale));
        FlatQuads.add(context, back, 0, backEnd, Ui.fade, clip);
        org.joml.Quaternionf turn = new org.joml.Quaternionf().rotateZ((float) Math.PI).rotateX((float) Math.toRadians(-8));
        context.addEntity(state, size / player.getScale(), new org.joml.Vector3f(0, player.getHeight() / 2 + 0.0625f, 0), turn,
            new org.joml.Quaternionf().rotateX((float) Math.toRadians(8)), x1, y1, x2, y2);
        if (frontEnd > 0) {
            context.createNewRootLayer();
            FlatQuads.add(context, front, 0, frontEnd, Ui.fade, clip);
        }
        // Bild über dem Kopf: in der Welt ein Billboard, hier flach über der Figur (wippt wie im Spiel)
        if (editing.id().equals("picture")) {
            var texture = Pictures.texture(settings.get("picture.image"));
            if (texture != null) {
                float side = (float) (settings.number("picture.size") / 100.0 * 0.8 * size);
                float top = cy - (player.getHeight() + 0.1f + settings.number("picture.height") / 100f - middle) * size
                    + (float) Math.sin(System.currentTimeMillis() / 600.0) * size * 0.05f;
                top = Math.max(top, y1 + side); // bleibt im Fenster
                context.createNewRootLayer();
                context.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, texture, Math.round(cx - side / 2), Math.round(top - side),
                    0, 0, Math.round(side), Math.round(side), Math.round(side), Math.round(side));
            }
        }
    }

    /** Fenster für Einstellungen eines Moduls und für Configs */
    private void detail(DrawContext context, int mouseX, int mouseY, float appear) {
        boolean preview = previewing();
        place(preview ? W + 6 + PREVIEW : W, H, appear, mouseX, mouseY);
        paneX = 12;
        paneW = W - 24;
        paneTop = 30;
        paneBottom = H - 8;
        scroll += (scrollGoal - scroll) * 0.35f;
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(originX, originY);
        context.getMatrices().scale(scale, scale);
        Ui.black(context, 0, 0, W, H, 14, panel(), 0.95f * glass() * appear);
        String title = presetsOpen ? "Configs" : editing == DESIGN ? tr("whitevisuals.design") : moduleName(editing.id());
        float titleX = paneX + 2;
        boolean module = !presetsOpen && editing != DESIGN;
        if (module && Ui.moduleIcon(context, editing.id(), paneX + 1, 8, 12, WHITE)) titleX += 17;
        Ui.bold(context, title, titleX, 11, WHITE);
        button(context, W - 58, 7, 46, tr("whitevisuals.back"), this::back);
        if (module) { // Modul direkt hier an- und ausschalten
            String id = editing.id();
            boolean on = settings.chosen(id);
            float progress = switches.getOrDefault("module:" + id, on ? 1f : 0f);
            progress += ((on ? 1 : 0) - progress) * 0.28f;
            switches.put("module:" + id, progress);
            Ui.toggle(context, W - 82, 10.5f, accent(), progress);
            spot(W - 86, 6, 24, 17, false, (px, py, b) -> toggle(id));
        }
        context.fill(12, 27, W - 12, 28, FAINT);

        context.enableScissor(Math.round(paneX - 4), Math.round(paneTop), Math.round(paneX + paneW + 4), Math.round(paneBottom));
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(0, -scroll);
        pointerY += scroll;
        inPane = true;
        float end = presetsOpen ? configs(context) : options(context);
        inPane = false;
        pointerY -= scroll;
        context.getMatrices().popMatrix();
        context.disableScissor();
        contentHeight = end - paneTop;
        float room = paneBottom - paneTop;
        scrollGoal = Math.max(0, Math.min(scrollGoal, contentHeight - room));
        if (contentHeight > room) {
            float bar = room * room / contentHeight, at = paneTop + (room - bar) * scroll / (contentHeight - room);
            Ui.round(context, W - 5, at, 2, bar, 1, 0x40FFFFFF);
        }
        if (preview) preview(context, appear);
        context.getMatrices().popMatrix();
        // das bearbeitete Cosmetic ist in der Vorschau (und im Bild dahinter) zu sehen, auch wenn es noch aus ist
        settings.preview = preview && !bars() ? editing.id() : null;
        if (preview && !bars()) previewFigure(context);
    }

    private void back() {
        if (embedded && (presetsOpen || editing != null) && binding == null) embeddedDone = true; // eingebettet: Fenster schließen
        binding = null;
        openColor = null;
        presetsOpen = false;
        editing = null;
        scroll = scrollGoal = 0;
    }

    private void row(DrawContext context, Catalog.Module module, String name, float x, float y) {
        boolean on = settings.chosen(module.id());
        boolean locked = settings.blocked(module.id());
        float w = paneW;
        int tone = tone(y);
        float h = ROW - 2, mid = y + h / 2; // Mittellinie: Icon, Text, Schild und Schalter sitzen darauf
        boolean hover = over(x, y, w, h), slim = panels();
        if (hover) about = module.id();
        if (slim) { // Glas-Spalten: feiner Rand, aktive Zeilen heller mit Akzent
            Ui.round(context, x, y + 0.5f, w, h - 1, 4.5f, on ? Ui.alpha(Ui.mix(0x9AA6BC, accent(), 0.45f), hover ? 0.3f : 0.22f) : hover ? 0x18FFFFFF : 0x07FFFFFF);
            Ui.outline(context, x, y + 0.5f, w, h - 1, 4.5f, on ? Ui.alpha(Ui.mix(0xFFFFFF, accent(), 0.4f), 0.3f) : 0x0EFFFFFF);
        } else if (glassMode()) { // Glas: jede Zeile eine eigene Pille, aktive heller und mit Hauch der Akzentfarbe
            Ui.round(context, x, y + 0.5f, w, h - 1, 5, on ? Ui.alpha(Ui.mix(0xFFFFFF, tone, 0.25f), hover ? 0.2f : 0.15f) : hover ? 0x16FFFFFF : 0x0AFFFFFF);
            if (on) Ui.outline(context, x, y + 0.5f, w, h - 1, 5, Ui.alpha(tone, 0.35f));
        } else {
            if (on || hover) Ui.round(context, x, y, w, h, 4, on ? (hover ? 0x1AFFFFFF : 0x10FFFFFF) : 0x09FFFFFF);
            if (on) Ui.round(context, x, mid - 3, 1.5f, 6, 0.75f, 0xFF000000 | tone); // feiner Akzentstrich links
        }
        float progress = switches.getOrDefault(module.id(), on ? 1f : 0f);
        progress += ((on ? 1 : 0) - progress) * 0.28f;
        switches.put(module.id(), progress);
        boolean hasOptions = !module.options().isEmpty();
        // Rechts der Schalter; die Optionen-Punkte erscheinen links davon nur beim Überfahren, sonst gehört der Platz dem Namen
        float toggleX = x + w - (slim ? 4 : 20), dotsX = toggleX - 12;
        float textX = x + 6, textEnd = (hasOptions && (hover || slim) ? dotsX : toggleX) - 4;
        if (settings.on("design.icons") && !slim) {
            // eigenes Icon je Modul; beim Überfahren springt es weich etwas größer, aktive atmen leise mit einem Schein dahinter
            float pop = iconPop.getOrDefault(module.id(), 0f);
            pop += ((hover ? 1 : 0) - pop) * 0.3f;
            iconPop.put(module.id(), pop);
            float size = 8 + 1.6f * pop, breath = on ? 0.5f + 0.5f * (float) Math.sin(System.currentTimeMillis() / 700.0 + module.id().hashCode()) : 0;
            if (on) Ui.round(context, x + 4.5f, mid - 5.5f, 11, 11, 5.5f, Ui.alpha(tone, 0.10f + 0.10f * breath));
            int tint = locked ? 0xFF6C6C76 : on ? Ui.alpha(Ui.mix(tone, 0xFFFFFF, 0.35f), 0.85f + 0.15f * breath) : hover ? WHITE : SOFT;
            if (!Ui.moduleIcon(context, module.id(), x + 10 - size / 2, mid - size / 2, size, tint)) {
                Ui.icon(context, CATEGORY_ICONS.getOrDefault(Catalog.HOME.getOrDefault(module.id(), module.category()), Ui.Icon.SWORD), x + 6, mid - 4, 8, tint);
            }
            textX += 13;
        }
        // zu breite Namen erst leicht schmaler setzen (bis 80 %), erst danach mit „…“ kürzen: so bleibt der volle Name lesbar
        float room = textEnd - textX - (locked ? 10 : 0), full = Ui.width(name), squeeze = full > room ? Math.max(0.8f, room / full) : 1;
        String label = Ui.fit(name, room / squeeze);
        var m = context.getMatrices();
        m.pushMatrix();
        m.translate(textX, 0);
        m.scale(squeeze, 1);
        Ui.text(context, label, 0, mid - 4.5f, locked ? 0xFF6C6C76 : on || hover ? WHITE : slim ? 0xFF8E929E : SOFT);
        m.popMatrix();
        float labelEnd = textX + Ui.width(label) * squeeze;
        // rotes Schild nur, wenn der Server-Schutz das Modul hier gerade sperrt
        if (locked) Ui.icon(context, Ui.Icon.SHIELD, labelEnd + 3, mid - 3.5f, 7, 0xFFFF4D5E);
        if (!slim) Ui.toggle(context, toggleX, mid - 4.5f, tone, progress);
        spot(x, y, w, h, false, (px, py, button) -> {
            if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT && hasOptions) edit(module);
            else toggle(module.id());
        });
        if (hasOptions) {
            boolean overDots = over(dotsX - 2, y, 12, h);
            if (hover || slim) Ui.icon(context, Ui.Icon.DOTS, dotsX, mid - 4, 8, overDots ? WHITE : 0xFF5C5C66);
            spot(dotsX - 2, y, 12, h, false, (px, py, button) -> edit(module));
        }
    }

    private void edit(Catalog.Module module) {
        back();
        editing = module;
    }

    /** Karte hinter einer Einstellung; heller, solange die Maus darüber ist */
    private void card(DrawContext context, float y, float h) {
        Ui.round(context, paneX, y, paneW, h, 7, over(paneX, y, paneW, h) ? 0x14FFFFFF : 0x0AFFFFFF);
    }

    private float options(DrawContext context) {
        float y = paneTop + 2;
        if (editing != DESIGN) y = about(context, y);
        List<Catalog.Option> all = editing.options();
        for (int i = 0; i < all.size(); i++) {
            Catalog.Option option = all.get(i);
            String label = label(option);
            switch (option.kind()) {
                case SLIDER -> {
                    card(context, y, 25);
                    Ui.text(context, label, paneX + 8, y + 5, 0xFFD6D6DC);
                    String value = String.valueOf(Math.round(settings.number(option.key())));
                    boolean changed = !settings.get(option.key()).equals(option.fallback());
                    float vw = Math.max(20, Ui.width(value) + 10), vx = paneX + paneW - 6 - vw;
                    float share = Math.max(0, Math.min(1, (settings.number(option.key()) - option.min()) / (option.max() - option.min())));
                    float track = paneW - 20, tx = paneX + 10;
                    Ui.round(context, tx, y + 18, track, 3, 1.5f, 0xFF26262C);
                    blend(context, tx, y + 18, Math.max(3, track * share), 3, 1.5f, 0xFFFFFF, accent());
                    slider(context, tx, y + 18, track, share,
                        t -> settings.set(option.key(), String.valueOf(Math.round(option.min() + t * (option.max() - option.min())))));
                    // Wert rechts; geändert: hervorgehoben, ein Klick setzt auf die Vorgabe zurück
                    Ui.round(context, vx, y + 3, vw, 11, 5.5f, changed ? Ui.alpha(accent(), over(vx, y + 3, vw, 11) ? 0.4f : 0.22f) : 0x14FFFFFF);
                    Ui.text(context, value, vx + vw / 2 - Ui.width(value) / 2f, y + 5, WHITE);
                    if (changed) spot(vx, y + 2, vw, 12, false, (px, py, b) -> settings.set(option.key(), option.fallback()));
                    y += 28;
                }
                case CHOICE -> y = choiceRow(context, option, label, y);
                case TOGGLE -> {
                    // zwei Schalter nebeneinander, wenn beide Namen in die halbe Breite passen
                    float half = (paneW - 4) / 2;
                    Catalog.Option next = i + 1 < all.size() ? all.get(i + 1) : null;
                    if (next != null && next.kind() == Catalog.Kind.TOGGLE && Ui.width(label) <= half - 34 && Ui.width(label(next)) <= half - 34) {
                        switchCell(context, option, paneX, half, y);
                        switchCell(context, next, paneX + half + 4, half, y);
                        i++;
                    } else switchCell(context, option, paneX, paneW, y);
                    y += 21;
                }
                case KEY -> {
                    card(context, y, 18);
                    Ui.text(context, label, paneX + 8, y + 5, 0xFFD6D6DC);
                    int code = Math.round(settings.number(option.key()));
                    String shown = option.key().equals(binding) ? tr("whitevisuals.key.press")
                        : code == 0 ? tr("whitevisuals.key.none") : net.minecraft.client.util.InputUtil.Type.KEYSYM.createFromCode(code).getLocalizedText().getString();
                    float w = Math.max(34, Ui.width(shown) + 14), kx = paneX + paneW - 4 - w;
                    boolean active = option.key().equals(binding);
                    Ui.round(context, kx, y + 2.5f, w, 13, 6.5f, active ? 0xFF000000 | accent() : over(kx, y + 2.5f, w, 13) ? 0x33FFFFFF : 0x1AFFFFFF);
                    Ui.text(context, shown, kx + 7, y + 5, active ? 0xFF000000 : WHITE);
                    spot(kx, y + 2.5f, w, 13, false, (px, py, b) -> binding = option.key().equals(binding) ? null : option.key());
                    y += 22;
                }
                case COLOR -> y = colorRow(context, option, label, y);
            }
        }
        button(context, paneX, y + 2, paneW, tr("whitevisuals.reset"), () -> settings.reset(editing));
        return y + 22;
    }

    private static String label(Catalog.Option option) {
        return tr("whitevisuals.option." + option.key().substring(option.key().indexOf('.') + 1));
    }

    private void switchCell(DrawContext context, Catalog.Option option, float x, float w, float y) {
        boolean on = settings.on(option.key());
        Ui.round(context, x, y, w, 18, 7, on ? Ui.alpha(accent(), over(x, y, w, 18) ? 0.16f : 0.1f) : over(x, y, w, 18) ? 0x14FFFFFF : 0x0AFFFFFF);
        Ui.text(context, Ui.fit(label(option), w - 34), x + 8, y + 5, on ? WHITE : 0xFFD6D6DC);
        Ui.toggle(context, x + w - 22, y + 4.5f, accent(), glide(option.key(), on));
        spot(x, y, w, 18, false, (px, py, b) -> {
            settings.set(option.key(), on ? "off" : "on");
            Sounds.play(!on, volume());
        });
    }

    /** Beschreibung in einer Karte; Warnungen darunter in Gelb (Rot, wenn hier gerade gesperrt) */
    private float about(DrawContext context, float y) {
        List<String> lines = wrap(tr("whitevisuals.desc." + editing.id()), paneW - 26); // Rand: kleine Schriftstufen laufen etwas breiter
        List<String> warnings = new java.util.ArrayList<>();
        Safety.Risk risk = Safety.RISKS.get(editing.id());
        boolean blocked = settings.blocked(editing.id());
        if (risk != null && blocked) warnings.addAll(wrap(tr("whitevisuals.guard.here") + " " + tr("whitevisuals.guard.reason." + risk.reason()), paneW - 34));
        if (Safety.NO_EFFECT_WITH_SHADERS.contains(editing.id()) && HandShader.irisPack()) warnings.addAll(wrap(tr("whitevisuals.guard.shaderpack"), paneW - 34));
        if (Safety.LIMITED_WITH_SHADERS.contains(editing.id()) && HandShader.irisPack()) warnings.addAll(wrap(tr("whitevisuals.guard.shaderbright"), paneW - 34));
        float h = 8 + lines.size() * 10 + (warnings.isEmpty() ? 0 : 4 + warnings.size() * 10);
        Ui.round(context, paneX, y, paneW, h, 7, 0x0AFFFFFF);
        float ty = y + 5;
        for (String line : lines) {
            Ui.text(context, line, paneX + 8, ty, SOFT);
            ty += 10;
        }
        if (!warnings.isEmpty()) {
            ty += 4;
            int tone = blocked ? 0xFFFF4D5E : 0xFFFFB020;
            Ui.icon(context, Ui.Icon.SHIELD, paneX + 8, ty, 7, tone);
            for (String line : warnings) {
                Ui.text(context, line, paneX + 18, ty, Ui.mix(tone, 0xFFFFFF, 0.25f) | 0xFF000000);
                ty += 10;
            }
        }
        return y + h + 6;
    }

    /** Text auf eine Breite umbrechen; „ \n “ beginnt einen neuen Absatz */
    private static List<String> wrap(String text, float width) {
        List<String> lines = new java.util.ArrayList<>();
        String line = "";
        for (String word : text.split(" ")) {
            if (word.equals("\n")) {
                if (!line.isEmpty()) lines.add(line);
                line = "";
                continue;
            }
            String next = line.isEmpty() ? word : line + " " + word;
            if (Ui.width(next) > width && !line.isEmpty()) {
                lines.add(line);
                next = word;
            }
            line = next;
        }
        if (!line.isEmpty()) lines.add(line);
        return lines;
    }

    /**
     * Auswahl: passen alle Werte nebeneinander, ein Segment-Schalter über die ganze Breite (die Markierung gleitet);
     * sonst ein gleichmäßiges Raster aus Kacheln statt unterschiedlich langer Chips.
     */
    private float choiceRow(DrawContext context, Catalog.Option option, String label, float y) {
        boolean sound = option.key().startsWith("customsounds.");
        List<String> choices = Owned.visible(option.key(), option.choices());
        float inner = paneW - 12, x0 = paneX + 6;
        int count = Math.max(1, choices.size());
        float widest = 0;
        for (String choice : choices) widest = Math.max(widest, Ui.width(tr("whitevisuals.choice." + choice)) + 12);
        boolean segmented = count <= 5 && widest * count <= inner;
        int columns = segmented ? count : Math.max(2, Math.min(4, (int) (inner / Math.max(1, widest))));
        int rows = choices.isEmpty() ? 1 : (count + columns - 1) / columns;
        float cell = (inner - (segmented ? 0 : (columns - 1) * 3)) / columns, h = 20 + rows * 15 + (segmented ? 2 : 0);
        card(context, y, h);
        Ui.text(context, label, paneX + 8, y + 5, 0xFFD6D6DC);
        float top = y + 17;
        if (choices.isEmpty()) {
            Ui.text(context, tr("whitevisuals.owned.none"), x0 + 2, top + 2, 0xFF6C6C76);
            return y + h + 4;
        }
        String current = settings.get(option.key());
        if (segmented) {
            Ui.round(context, x0, top, inner, 14, 7, 0x14FFFFFF);
            int index = Math.max(0, choices.indexOf(current));
            float slide = switches.getOrDefault("seg:" + option.key(), (float) index);
            slide += (index - slide) * 0.3f;
            switches.put("seg:" + option.key(), slide);
            if (choices.contains(current)) Ui.round(context, x0 + slide * cell + 1, top + 1, cell - 2, 12, 6, 0xFF000000 | accent());
        }
        for (int i = 0; i < choices.size(); i++) {
            String choice = choices.get(i), name = Ui.fit(tr("whitevisuals.choice." + choice), cell - 6);
            float cx = x0 + (i % columns) * (cell + (segmented ? 0 : 3)), cy = top + (i / columns) * 15;
            boolean active = current.equals(choice), hover = over(cx, cy, cell, 13);
            if (!segmented) Ui.round(context, cx, cy, cell, 13, 6.5f, active ? 0xFF000000 | accent() : hover ? 0x33FFFFFF : 0x14FFFFFF);
            else if (hover && !active) Ui.round(context, cx + 1, cy + 1, cell - 2, 12, 6, 0x1AFFFFFF);
            boolean dark = active && Ui.luminance(accent()) > 0.55f;
            Ui.text(context, name, cx + cell / 2 - Ui.width(name) / 2f, cy + (segmented ? 3.5f : 3), active ? (dark ? 0xFF000000 : WHITE) : 0xFFD6D6DC);
            spot(cx, cy, cell, 13, false, (px, py, b) -> {
                settings.set(option.key(), choice);
                if (option.key().equals("design.theme")) theme(choice);
                if (sound) Sounds.preview(choice, volume()); // Klang direkt vorhören
                else Sounds.play(true, volume());
            });
        }
        return y + h + 4;
    }

    /** Farbe: eine Zeile mit Farbpunkt; ein Klick klappt Farbfeld, Farbton und Vorlagen auf */
    private float colorRow(DrawContext context, Catalog.Option option, String label, float y) {
        boolean open = option.key().equals(openColor);
        int current = settings.color(option.key());
        card(context, y, open ? 102 : 18);
        Ui.text(context, label, paneX + 8, y + 5, open ? WHITE : 0xFFD6D6DC);
        String value = settings.get(option.key()).equals("accent") ? tr("whitevisuals.color.accent") : String.format("#%06X", current);
        Ui.text(context, value, paneX + paneW - 26 - Ui.width(value), y + 5, SOFT);
        Ui.round(context, paneX + paneW - 20, y + 3, 14, 12, 4, 0xFF000000 | current);
        Ui.outline(context, paneX + paneW - 20, y + 3, 14, 12, 4, open ? WHITE : 0x40FFFFFF);
        spot(paneX, y, paneW, 18, false, (px, py, b) -> openColor = open ? null : option.key());
        y += 20;
        if (!open) return y + 2;

        float[] hsb = Color.RGBtoHSB((current >> 16) & 255, (current >> 8) & 255, current & 255, null);
        float fx = paneX + 8, fw = paneW - 16, fh = 46;
        int hue = Color.HSBtoRGB(hsb[0], 1, 1) & 0xFFFFFF;
        // Feld: links weiß, rechts reiner Farbton, nach unten schwarz
        Ui.round(context, fx, y, fw, fh, 5, WHITE);
        Ui.gradient(context, Ui.RAMP, fx, y, fw, fh, 0xFF000000 | hue);
        context.fillGradient(Math.round(fx), Math.round(y), Math.round(fx + fw), Math.round(y + fh), 0x00000000, 0xFF000000);
        Ui.outline(context, fx, y, fw, fh, 5, 0x26FFFFFF);
        float kx = fx + hsb[1] * fw, ky = y + (1 - hsb[2]) * fh;
        Ui.outline(context, kx - 4, ky - 4, 8, 8, 4, WHITE);
        float top = y, base = scroll;
        spot(fx, y, fw, fh, true, (px, py, b) -> {
            float s = Math.max(0, Math.min(1, (px - fx) / fw));
            float v = 1 - Math.max(0, Math.min(1, (py + base - top) / fh));
            settings.set(option.key(), String.format("#%06x", Color.HSBtoRGB(hsb[0], s, v) & 0xFFFFFF));
        });
        y += fh + 7;
        Ui.gradient(context, Ui.HUE, fx, y, fw, 4, WHITE);
        slider(context, fx, y, fw, hsb[0], t -> {
            float s = hsb[1] < 0.15f ? 0.75f : hsb[1], v = hsb[2] < 0.3f ? 1f : hsb[2];
            settings.set(option.key(), String.format("#%06x", Color.HSBtoRGB(t, s, v) & 0xFFFFFF));
        });
        y += 11;
        float sx = fx;
        for (String swatch : SWATCHES) {
            if (option == Catalog.ACCENT && swatch.equals("accent")) continue;
            boolean isAccent = swatch.equals("accent");
            int rgb = isAccent ? accent() : Integer.parseInt(swatch.substring(1), 16);
            Ui.round(context, sx, y, 10, 10, 5, 0xFF000000 | rgb);
            if (settings.get(option.key()).equals(swatch)) Ui.outline(context, sx - 2, y - 2, 14, 14, 7, WHITE);
            if (isAccent) Ui.bold(context, "A", sx + 5 - Ui.boldWidth("A") / 2f, y + 1, 0xFF000000);
            spot(sx, y, 10, 10, false, (px, py, b) -> settings.set(option.key(), swatch));
            sx += 17;
        }
        return y + 22;
    }

    private float configs(DrawContext context) {
        float y = paneTop + 2;
        // Namensfeld: einfach tippen, Eingabetaste speichert
        Ui.round(context, paneX, y, paneW - 62, 16, 8, 0x14FFFFFF);
        Ui.outline(context, paneX, y, paneW - 62, 16, 8, 0x40FFFFFF);
        String cursor = System.currentTimeMillis() / 500 % 2 == 0 ? "_" : "";
        Ui.text(context, presetName.isEmpty() ? tr("whitevisuals.config.name") : presetName + cursor, paneX + 8, y + 4, presetName.isEmpty() ? 0xFF6C6C76 : WHITE);
        button(context, paneX + paneW - 58, y, 58, tr("whitevisuals.config.save"), this::savePreset);
        y += 20;
        float half = (paneW - 4) / 2;
        button(context, paneX, y, half, tr("whitevisuals.config.import"), () -> imported(client.keyboard.getClipboard()));
        button(context, paneX + half + 4, y, half, tr("whitevisuals.config.importfile"), this::importFile);
        y += 22;
        if (presets.isEmpty()) {
            Ui.text(context, tr("whitevisuals.config.empty"), paneX + 2, y + 4, SOFT);
            y += 14;
        }
        for (String name : presets) {
            boolean edit = name.equals(renaming);
            Ui.round(context, paneX, y, paneW, 17, 6, edit ? 0x22FFFFFF : over(paneX, y, paneW, 17) ? 0x1AFFFFFF : 0x0DFFFFFF);
            if (edit) {
                Ui.outline(context, paneX, y, paneW - 154, 17, 6, 0xB3FFFFFF);
                Ui.text(context, renameText + cursor, paneX + 8, y + 4.5f, WHITE);
            } else {
                Ui.text(context, Ui.fit(name, paneW - 164), paneX + 8, y + 4.5f, WHITE);
                spot(paneX, y, paneW - 156, 17, false, (px, py, b) -> startRename(name)); // Klick auf den Namen: umbenennen
            }
            button(context, paneX + paneW - 152, y + 0.5f, 44, tr("whitevisuals.config.load"), () -> Sounds.play(settings.loadPreset(name), volume()));
            button(context, paneX + paneW - 106, y + 0.5f, 30, tr("whitevisuals.config.file"), () -> exportFile(name));
            // Stift: direkt in der Zeile umbenennen; im Umbenennen bestätigt er
            iconButton(context, paneX + paneW - 72, y + 0.5f, Ui.Icon.PENCIL, () -> {
                if (edit) finishRename();
                else startRename(name);
            });
            iconButton(context, paneX + paneW - 48, y + 0.5f, Ui.Icon.EXPORT, () -> {
                String json = settings.exportPreset(name);
                if (json != null) client.keyboard.setClipboard(json);
                notice(tr("whitevisuals.config.copied"));
            });
            // Löschen braucht einen zweiten Klick
            boolean sure = name.equals(deleting);
            iconButton(context, paneX + paneW - 24, y + 0.5f, sure ? Ui.Icon.QUESTION : Ui.Icon.CLOSE, () -> {
                if (!sure) {
                    deleting = name;
                    return;
                }
                settings.deletePreset(name);
                presets = settings.presets();
                deleting = null;
                Sounds.play(false, volume());
            });
            y += 20;
        }
        boolean fresh = notice != null && System.currentTimeMillis() - noticeAt < 3000;
        Ui.text(context, fresh ? notice : tr("whitevisuals.config.hint"), paneX + 2, y + 6, fresh ? WHITE : 0xFF6C6C76);
        return cloud(context, y + 22);
    }

    /* Cloud: Configs des verknüpften Website-Kontos speichern, laden, per Code teilen und einlösen */
    private float cloud(DrawContext context, float y) {
        Ui.text(context, "Cloud", paneX + 2, y + 2, WHITE);
        y += 14;
        Online online = OnlineClient.online;
        if (online == null || !online.online() || !online.linked()) {
            String why = online == null || !online.configured() ? "whitevisuals.cloud.unavailable" : !online.online() ? "whitevisuals.cloud.offline" : "whitevisuals.cloud.link";
            Ui.text(context, tr(why), paneX + 2, y + 2, 0xFF6C6C76);
            return y + 16;
        }
        float half = (paneW - 4) / 2;
        // Hochladen: angeklickte (oder eingetippte) lokale Config; Einlösen: Code im Namensfeld
        button(context, paneX, y, half, tr("whitevisuals.cloud.upload"), () -> {
            String name = presetName.trim();
            String json = presets.contains(name) ? settings.exportPreset(name) : null;
            if (json == null) notice(tr("whitevisuals.cloud.pick"));
            else online.uploadConfig(name, json);
        });
        button(context, paneX + half + 4, y, half, tr("whitevisuals.cloud.redeem"), () -> {
            String code = presetName.trim();
            if (code.length() < 6) {
                notice(tr("whitevisuals.cloud.code"));
                return;
            }
            online.fetchShared(code, (name, json) -> imported(json, name));
        });
        y += 22;
        if (online.cloud.isEmpty()) {
            Ui.text(context, tr("whitevisuals.cloud.empty"), paneX + 2, y + 4, SOFT);
            y += 14;
        }
        for (Online.CloudConfig config : online.cloud) {
            Ui.round(context, paneX, y, paneW, 17, 6, 0x0DFFFFFF);
            Ui.text(context, config.name(), paneX + 8, y + 4.5f, WHITE);
            button(context, paneX + paneW - 124, y + 0.5f, 44, tr("whitevisuals.config.load"), () -> imported(config.json(), config.name()));
            button(context, paneX + paneW - 76, y + 0.5f, 48, tr("whitevisuals.cloud.share"), () -> online.shareCloud(config.id(), code -> {
                client.keyboard.setClipboard(code);
                notice(Text.translatable("whitevisuals.cloud.shared", code).getString());
            }));
            String key = "cloud:" + config.id();
            boolean sure = key.equals(deleting);
            iconButton(context, paneX + paneW - 24, y + 0.5f, sure ? Ui.Icon.QUESTION : Ui.Icon.CLOSE, () -> {
                if (!sure) {
                    deleting = key;
                    return;
                }
                online.deleteCloud(config.id());
                deleting = null;
            });
            y += 20;
        }
        return y + 4;
    }

    private void startRename(String name) {
        renaming = name;
        renameText = name;
    }

    /** Neuen Namen übernehmen; unverändert oder ungültig: nichts tun */
    private void finishRename() {
        String to = renameText.trim();
        boolean done = renaming != null && (to.equals(renaming) || settings.renamePreset(renaming, to));
        if (done) {
            renaming = null;
            presets = settings.presets();
        }
        Sounds.play(done, volume());
    }

    private void imported(String json) {
        imported(json, "Import");
    }

    /** Aus Zwischenablage, Datei oder Cloud als lokale Config übernehmen (danach „Laden“) */
    private void imported(String json, String base) {
        String name = json == null ? null : settings.importPreset(json, base);
        notice(name == null ? tr("whitevisuals.config.failed") : Text.translatable("whitevisuals.config.imported", name).getString());
        presets = settings.presets();
        Sounds.play(name != null, volume());
        if (name != null) startRename(name); // gleich einen eigenen Namen geben statt „Import 2“
    }

    /* Datei-Dialoge des Systems (blockieren kurz, wie jeder Datei-Dialog) */
    private void importFile() {
        String path;
        try (var stack = org.lwjgl.system.MemoryStack.stackPush()) {
            var filters = stack.mallocPointer(1);
            filters.put(stack.UTF8("*.json"));
            filters.flip();
            path = org.lwjgl.util.tinyfd.TinyFileDialogs.tinyfd_openFileDialog(tr("whitevisuals.config.importfile"), "", filters, "JSON", false);
        }
        if (path == null) return;
        try {
            java.nio.file.Path file = java.nio.file.Path.of(path);
            imported(java.nio.file.Files.size(file) > 256 * 1024 ? null : java.nio.file.Files.readString(file));
        } catch (java.io.IOException | RuntimeException error) {
            imported(null);
        }
    }

    private void exportFile(String name) {
        String json = settings.exportPreset(name);
        if (json == null) return;
        String path;
        try (var stack = org.lwjgl.system.MemoryStack.stackPush()) {
            var filters = stack.mallocPointer(1);
            filters.put(stack.UTF8("*.json"));
            filters.flip();
            path = org.lwjgl.util.tinyfd.TinyFileDialogs.tinyfd_saveFileDialog(tr("whitevisuals.config.file"), "whitevisuals-" + name + ".json", filters, "JSON");
        }
        if (path == null) return;
        try {
            java.nio.file.Files.writeString(java.nio.file.Path.of(path), json);
            notice(tr("whitevisuals.config.saved"));
            Sounds.play(true, volume());
        } catch (java.io.IOException | RuntimeException error) {
            notice(tr("whitevisuals.config.failed"));
            Sounds.play(false, volume());
        }
    }

    private void notice(String text) {
        notice = text;
        noticeAt = System.currentTimeMillis();
    }

    /** Für den Spieltest: Menü über einem anderen Fenster öffnen */
    /** Für den Spieltest: Eintrag der Seitenleiste öffnen wie per Klick */
    public void testRail(String id) {
        openPanel(id, 46);
    }

    public static MenuScreen testOpen(net.minecraft.client.gui.screen.Screen parent) {
        return new MenuScreen(Visuals.settings, parent);
    }

    /** Für den Spieltest: Optionen eines Moduls öffnen */
    public void testEdit(String module) {
        edit(Catalog.MODULES.get(module));
    }

    /** Öffnet das Config-Fenster (auch für den Spieltest) */
    public void showConfigs() {
        back();
        presetsOpen = true;
        presets = settings.presets();
        deleting = null;
        Online online = OnlineClient.online;
        if (online != null && online.online() && online.linked()) online.refreshCloud();
    }

    private void savePreset() {
        String name = presetName.trim();
        if (!settings.savePreset(name)) return;
        presetName = "";
        presets = settings.presets();
        Sounds.play(true, volume());
    }

    private interface Change { void to(float t); }

    /* Anfasser und Klickfläche über einer bereits gezeichneten Spur */
    private void slider(DrawContext context, float x, float y, float width, float share, Change change) {
        float knob = x + Math.max(0, Math.min(1, share)) * width;
        Ui.round(context, knob - 5, y - 3.5f, 10, 10, 5, 0xFF000000 | accent());
        Ui.round(context, knob - 3.5f, y - 2, 7, 7, 3.5f, WHITE);
        spot(x - 5, y - 4, width + 10, 12, true, (px, py, b) -> change.to(Math.max(0, Math.min(1, (px - x) / width))));
    }

    /** Pille der Kopfzeile: Icon und Text, Breite passt zum Text */

    /** Runder Knopf mit gezeichnetem Icon statt Schriftzeichen (die fehlen in der Schrift und wirken verschwommen) */
    private void iconButton(DrawContext context, float x, float y, Ui.Icon icon, Runnable action) {
        boolean hover = over(x, y, 22, 16);
        Ui.round(context, x, y, 22, 16, 8, hover ? 0x2EFFFFFF : 0x14FFFFFF);
        Ui.outline(context, x, y, 22, 16, 8, hover ? 0x99FFFFFF : 0x26FFFFFF);
        Ui.icon(context, icon, x + 7, y + 4, 8, WHITE);
        spot(x, y, 22, 16, false, (px, py, b) -> action.run());
    }

    private void button(DrawContext context, float x, float y, float width, String label, Runnable action) {
        boolean hover = over(x, y, width, 16);
        Ui.round(context, x, y, width, 16, 8, hover ? 0x2EFFFFFF : 0x14FFFFFF);
        Ui.outline(context, x, y, width, 16, 8, hover ? 0x99FFFFFF : 0x26FFFFFF);
        Ui.text(context, label, x + (width - Ui.width(label)) / 2f, y + 4, WHITE);
        spot(x, y, width, 16, false, (px, py, b) -> action.run());
    }

    /* Klickflächen im Scrollbereich zählen nur, soweit sie sichtbar sind; gespeichert in Fensterkoordinaten */
    private void spot(float x, float y, float width, float height, boolean draggable, Hit action) {
        if (inPane) {
            float top = Math.max(y - scroll, paneTop), bottom = Math.min(y - scroll + height, paneBottom);
            if (bottom <= top) return;
            spots.add(new Spot(x + shiftX, top, width, bottom - top, draggable, action));
        } else {
            spots.add(new Spot(x + shiftX, y, width, height, draggable, action));
        }
    }

    private float volume() {
        return client == null ? 1 : client.options.getSoundVolume(SoundCategory.MASTER);
    }

    void toggle(String module) {
        Sounds.play(settings.toggle(module), volume());
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (closing) return true; // beim Ausblenden nichts mehr anklicken
        if (inPanel(click.x(), click.y())) return panelScreen.mouseClicked(shifted(click), doubled);
        if (panelScreen != null) closePanel(); // Klick daneben schließt das Fenster (ein anderer Eintrag öffnet gleich sein eigenes)
        float x = (float) ((click.x() - originX) / scale), y = (float) ((click.y() - originY) / scale);
        // Zuletzt Gezeichnetes liegt oben
        for (int i = spots.size() - 1; i >= 0; i--) {
            Spot spot = spots.get(i);
            if (x >= spot.x && x <= spot.x + spot.width && y >= spot.y && y <= spot.y + spot.height) {
                if (spot.draggable) dragging = spot;
                spot.action.at(x, y, click.button());
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        if (dragging == null && inPanel(click.x(), click.y())) return panelScreen.mouseDragged(shifted(click), deltaX, deltaY);
        if (dragging == null) return false;
        dragging.action.at((float) ((click.x() - originX) / scale), (float) ((click.y() - originY) / scale), click.button());
        return true;
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (panelScreen != null) panelScreen.mouseReleased(shifted(click));
        dragging = null;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (inPanel(mouseX, mouseY)) {
            double[] at = toPanel(mouseX, mouseY);
            return panelScreen.mouseScrolled(at[0], at[1], horizontal, vertical);
        }
        if (presetsOpen || editing != null) {
            scrollGoal = Math.max(0, scrollGoal - (float) vertical * ROW * 2);
            return true;
        }
        float x = (float) ((mouseX - originX) / scale), y = (float) ((mouseY - originY) / scale);
        // waagerecht: Touchpad seitwärts oder Shift + Mausrad
        boolean shift = InputUtil.isKeyPressed(client.getWindow(), GLFW.GLFW_KEY_LEFT_SHIFT) || InputUtil.isKeyPressed(client.getWindow(), GLFW.GLFW_KEY_RIGHT_SHIFT);
        if (sideMax > 0 && (horizontal != 0 || shift)) {
            sideGoal = Math.max(0, Math.min(sideMax, sideGoal - (float) (horizontal != 0 ? horizontal : vertical) * (COLUMN + GAP) / 2));
            return true;
        }
        x += side - offset();
        for (Map.Entry<String, float[]> area : columnArea.entrySet()) {
            float[] r = area.getValue();
            if (x >= r[0] && x < r[0] + r[2] && y >= r[1] && y < r[1] + r[3]) {
                String key = area.getKey() + "#goal";
                columnScroll.put(key, Math.max(0, columnScroll.getOrDefault(key, 0f) - (float) vertical * ROW * 2));
            }
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        if (closing) {
            if (key == GLFW.GLFW_KEY_ESCAPE) close();
            return true;
        }
        // offenes Fenster der Seitenleiste bekommt die Tasten; Esc schließt es (eingebettete Configs/Design entscheiden selbst)
        if (panelScreen != null && panelShown.value() > 0.5f) {
            if (key == GLFW.GLFW_KEY_ESCAPE && !(panelScreen instanceof MenuScreen)) closePanel();
            else panelScreen.keyPressed(input);
            return true;
        }
        if (binding != null) {
            // Esc oder Rücktaste: keine Taste
            // Modul-Schalter: Umschalt, Strg, Alt, Super nicht annehmen (sonst schaltet Schleichen das Modul um)
            if (binding.endsWith(".key") && key >= GLFW.GLFW_KEY_LEFT_SHIFT && key <= GLFW.GLFW_KEY_RIGHT_SUPER) return true;
            settings.set(binding, key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_BACKSPACE ? "0" : String.valueOf(key));
            binding = null;
            Sounds.play(true, volume());
            return true;
        }
        if (presetsOpen && renaming != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE) renaming = null;
            else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) finishRename();
            else if (key == GLFW.GLFW_KEY_BACKSPACE && !renameText.isEmpty()) renameText = renameText.substring(0, renameText.length() - 1);
            return true;
        }
        if (presetsOpen) {
            // Rechte Umschalttaste schließt hier nicht: Sie wird zum Tippen gebraucht
            if (key == GLFW.GLFW_KEY_ESCAPE) back();
            else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) savePreset();
            else if (key == GLFW.GLFW_KEY_BACKSPACE && !presetName.isEmpty()) presetName = presetName.substring(0, presetName.length() - 1);
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && editing != null) {
            back();
            return true;
        }
        if (key == GLFW.GLFW_KEY_RIGHT_SHIFT || key == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        if (key == GLFW.GLFW_KEY_BACKSPACE && !search.isEmpty()) {
            search = search.substring(0, search.length() - 1);
            columnScroll.clear();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (closing) return true;
        if (panelScreen != null && panelShown.value() > 0.5f) return panelScreen.charTyped(input);
        if (presetsOpen && renaming != null) {
            String next = renameText + input.asString();
            if (next.length() <= 24 && Settings.validPreset(next.stripTrailing())) renameText = next;
            return true;
        }
        if (presetsOpen) {
            // Nur Zeichen annehmen, aus denen ein gültiger Name werden kann
            String next = presetName + input.asString();
            if (next.length() <= 24 && Settings.validPreset(next.stripTrailing())) presetName = next;
            return true;
        }
        if (editing != null || !input.isValidChar() || search.length() >= 18) return false;
        search += input.asString();
        columnScroll.clear();
        return true;
    }

    @Override
    public void close() {
        // Erst ausblenden; ein zweites Schließen während der Animation geht sofort
        if (closing) client.setScreen(parent);
        else closing = true;
    }

    /** Für den Spieltest: Farbfeld einer Einstellung aufklappen */
    public void openColor(String key) {
        openColor = key;
    }

    /** Für den Spieltest: Einstellungen eines Moduls öffnen */
    /** Für den Spieltest: Einstellungen des Menüs aufklappen */
    public void showDock() {
        dockOpen = true;
    }

    public void edit(String module) {
        edit(Catalog.MODULES.get(module));
    }

    @Override
    public void removed() {
        settings.preview = null;
        settings.save();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
