package de.whitevisuals;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.ScreenRect;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.text.Text;

/**
 * Auswahlrad: Taste halten, mit der Maus eine Sorte wählen, loslassen. Wurftränke fliegen sofort (ein Wurf je Auswahl),
 * trinkbare Tränke kommen in die Hand, Pfeile und Totems in die Zweithand. Nur Inventar-Klicks wie beim normalen Umsortieren.
 */
final class SwapWheelScreen extends Screen {
    private static final float INNER = 48, OUTER = 98;
    private static final int DARK = 0x0B0B0D;

    /** Eine Sorte: ein Stapel als Vorbild, die Gesamtzahl und was sie bewirkt */
    private static final class Sort {
        final ItemStack stack;
        final String key;
        final List<String> buffs;
        int count;
        float glow;

        Sort(ItemStack stack, String key) {
            this.stack = stack.copyWithCount(1);
            this.key = key;
            this.buffs = buffs(stack);
        }
    }

    private final String kind;
    private final int key;
    private final List<Sort> sorts = new ArrayList<>();
    private final long opened = System.currentTimeMillis();
    private int hovered = -1;

    /** kind: potions, arrows oder totems (wie die Einstellung swapwheel.<kind>) */
    SwapWheelScreen(String kind, int key) {
        super(Text.empty());
        this.kind = kind;
        this.key = key;
        var inventory = MinecraftClient.getInstance().player.getInventory();
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (!fits(stack)) continue;
            String id = sortKey(stack);
            Sort sort = sorts.stream().filter(s -> s.key.equals(id)).findFirst().orElse(null);
            if (sort == null) {
                if (sorts.size() >= 12) continue;
                sorts.add(sort = new Sort(stack, id));
            }
            sort.count += stack.getCount();
        }
    }

    private boolean fits(ItemStack stack) {
        return switch (kind) {
            case "arrows" -> stack.isIn(ItemTags.ARROWS);
            case "totems" -> stack.isOf(Items.TOTEM_OF_UNDYING);
            default -> stack.isOf(Items.POTION) || stack.isOf(Items.SPLASH_POTION) || stack.isOf(Items.LINGERING_POTION);
        };
    }

    /** Gleiche Wirkung = gleiche Sorte: Server hängen unsichtbare Daten an, darum zählen nicht alle Eigenschaften, nur die sichtbare Wirkung */
    static String sortKey(ItemStack stack) {
        List<String> effects = new ArrayList<>();
        var potion = stack.get(DataComponentTypes.POTION_CONTENTS);
        if (potion != null) for (var effect : potion.getEffects()) effects.add(effect.getTranslationKey() + "/" + effect.getAmplifier() + "/" + effect.getDuration());
        effects.sort(null);
        String item = stack.getItem().toString();
        if (!effects.isEmpty()) return item + effects;
        return item + stack.getName().getString() + (stack.isOf(Items.TOTEM_OF_UNDYING) ? buffs(stack) : "");
    }

    /** Was die Sorte bewirkt: Trank-Effekte, sonst Werte (Totems mit Buffs), sonst die Beschreibung des Servers */
    static List<String> buffs(ItemStack stack) {
        List<String> lines = new ArrayList<>();
        var potion = stack.get(DataComponentTypes.POTION_CONTENTS);
        if (potion != null) for (var effect : potion.getEffects()) {
            int ticks = Math.round(effect.getDuration() * stack.getOrDefault(DataComponentTypes.POTION_DURATION_SCALE, 1f));
            lines.add(Text.translatable(effect.getTranslationKey()).getString() + (effect.getAmplifier() > 0 ? " " + Settings.level(effect.getAmplifier()) : "")
                + (ticks > 20 ? " " + Settings.duration(ticks) : "")); // sofort wirkende und endlose Effekte ohne Zeit
        }
        var values = stack.get(DataComponentTypes.ATTRIBUTE_MODIFIERS);
        if (values != null) for (var entry : values.modifiers()) {
            var modifier = entry.modifier();
            boolean plain = modifier.operation() == net.minecraft.entity.attribute.EntityAttributeModifier.Operation.ADD_VALUE;
            String value = new java.text.DecimalFormat("+0.##;-0.##", java.text.DecimalFormatSymbols.getInstance(java.util.Locale.ROOT)).format(modifier.value() * (plain ? 1 : 100));
            lines.add(value + (plain ? " " : "% ") + Text.translatable(entry.attribute().value().getTranslationKey()).getString());
        }
        var lore = stack.get(DataComponentTypes.LORE);
        if (lines.isEmpty() && lore != null) for (Text line : lore.lines()) if (!line.getString().isBlank()) lines.add(line.getString().strip());
        return lines;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        int n = sorts.size();
        float cx = width / 2f, cy = height / 2f, k = Math.min(1, (System.currentTimeMillis() - opened) / 130f), size = 0.9f + 0.1f * k;
        double dx = mouseX - cx, dy = mouseY - cy, part = Math.PI * 2 / Math.max(1, n);
        int before = hovered;
        hovered = n == 0 || Math.hypot(dx, dy) < 18 ? -1 : (int) Math.floor((Math.atan2(dy, dx) + Math.PI / 2 + Math.PI * 2 + part / 2) % (Math.PI * 2) / part) % n;
        if (hovered >= 0 && hovered != before) Sounds.ui("step", client.options.getSoundVolume(net.minecraft.sound.SoundCategory.MASTER));
        // Matter Ring aus Feldern, das gewählte wird weiß; in der Mitte ein Kreis mit Name und Wirkung
        sector(context, cx, cy, 0, (INNER - 4) * size, 0, Math.PI * 2, DARK, 0.94f * k);
        if (n == 0) sector(context, cx, cy, INNER * size, OUTER * size, 0, Math.PI * 2, DARK, 0.94f * k);
        for (int i = 0; i < n; i++) {
            Sort sort = sorts.get(i);
            sort.glow += ((i == hovered ? 1 : 0) - sort.glow) * 0.35f;
            double a = -Math.PI / 2 + i * part;
            sector(context, cx, cy, INNER * size, OUTER * size, a - part / 2, a + part / 2, Ui.mix(DARK, 0xFFFFFF, sort.glow), 0.94f * k);
            float x = cx + (float) Math.cos(a) * (INNER + OUTER) / 2 * size, y = cy + (float) Math.sin(a) * (INNER + OUTER) / 2 * size;
            context.drawItem(sort.stack, Math.round(x - 8), Math.round(y - 8));
            if (sort.count < 2) continue;
            String count = String.valueOf(sort.count);
            Ui.bold(context, count, x + 11 - Ui.boldWidth(count) / 2f, y + 6, Ui.alpha(sort.glow > 0.5f ? DARK : 0xFFFFFF, k));
        }
        List<String> lines = hovered < 0 ? List.of() : sorts.get(hovered).buffs;
        String title = hovered >= 0 ? sorts.get(hovered).stack.getName().getString() : Text.translatable("whitevisuals.swapwheel." + (n == 0 ? "none" : kind)).getString();
        // „Wurftrank der …“ passt nicht in den Kreis: dann steht die Wirkung selbst oben
        if (Ui.boldWidth(title) > 80 && !lines.isEmpty() && sorts.get(hovered).stack.contains(DataComponentTypes.POTION_CONTENTS)) {
            title = lines.get(0);
            lines = lines.subList(1, lines.size());
        }
        int shown = Math.min(3, lines.size());
        float top = cy - shown * 5;
        title = Ui.fit(title, 80);
        Ui.bold(context, title, cx - Ui.boldWidth(title) / 2f, top - 4, Ui.alpha(0xFFFFFF, k));
        for (int i = 0; i < shown; i++) {
            String line = Ui.fit(lines.get(i), 84);
            MenuScreen.sized(context, line, cx - Ui.width(line) * 0.4f, top + 12 + i * 10, 0.8f, Ui.alpha(0xFFFFFF, 0.6f * k));
        }
    }

    /** Ringstück mit weichen Kanten (r0 = 0: Kreis), zwischen Nachbarn bleibt ein schmaler Spalt gleicher Breite */
    private void sector(DrawContext context, float cx, float cy, float r0, float r1, double from, double to, int rgb, float alpha) {
        float soft = 1f / client.getWindow().getScaleFactor(); // eine Bildschirm-Pixelbreite
        boolean whole = to - from > Math.PI * 2 - 0.01;
        float[] radii = {Math.max(0, r0 - soft), r0, r1, r1 + soft}, cover = {r0 == 0 ? 1 : 0, 1, 1, 0};
        int steps = Math.max(6, (int) Math.ceil((to - from) * 16)), cols = whole ? steps : steps + 2, at = 0;
        float[] quads = new float[cols * 3 * 28];
        for (int s = 0; s < cols; s++) for (int r = 0; r < 3; r++) for (int c = 0; c < 4; c++) {
            int col = s + (c == 1 || c == 2 ? 1 : 0), row = r + (c > 1 ? 1 : 0);
            float radius = radii[row], fade = cover[row];
            double angle;
            if (whole) angle = from + (to - from) * col / steps;
            else {
                boolean edge = col == 0 || col == cols; // äußerste Spalte läuft auf null aus
                double inset = (edge ? 0.75 : 0.75 + soft) / Math.max(1, radius), a = from + inset, b = to - inset;
                angle = a + (b - a) * Math.max(0, Math.min(steps, col - 1)) / steps;
                if (edge) fade = 0;
            }
            quads[at] = cx + (float) Math.cos(angle) * radius;
            quads[at + 1] = cy + (float) Math.sin(angle) * radius;
            quads[at + 3] = Float.intBitsToFloat(rgb);
            quads[at + 4] = fade;
            quads[at + 5] = quads[at + 6] = 0.9375f; // Mitte der größten Scheibe: deckend weiß
            at += 7;
        }
        FlatQuads.add(context, quads, 0, quads.length, alpha, new ScreenRect(0, 0, width, height), Ui.DISC);
    }

    /** Taste losgelassen: gewählte Sorte nehmen */
    @Override
    public boolean keyReleased(KeyInput input) {
        if (input.key() == key) {
            choose();
            return true;
        }
        return super.keyReleased(input);
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
        choose();
        return true;
    }

    private void choose() {
        MinecraftClient client = MinecraftClient.getInstance();
        Sort sort = hovered >= 0 && hovered < sorts.size() ? sorts.get(hovered) : null;
        close();
        if (sort != null) pick(client, sort.stack);
    }

    /** Gewählte Sorte benutzen: Wurftrank werfen, sonst in die Hand oder Zweithand */
    static void pick(MinecraftClient client, ItemStack stack) {
        String wanted = sortKey(stack);
        java.util.function.Predicate<ItemStack> same = s -> sortKey(s).equals(wanted);
        if (stack.isOf(Items.SPLASH_POTION) || stack.isOf(Items.LINGERING_POTION)) Swaps.toss(client, same);
        else Swaps.bring(client, same, !stack.isOf(Items.POTION));
    }

    /** Hält der Spieler die Taste nicht mehr (z. B. losgelassen, bevor das Menü offen war): wählen und schließen */
    @Override
    public void tick() {
        if (key > 0 && !Keys.down(key)) choose();
    }
}
