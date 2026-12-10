package de.whitevisuals;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;

/**
 * Auswahlrad für Tränke oder Pfeile: Taste halten, mit der Maus eine Sorte wählen, loslassen. Tränke kommen in die Hand,
 * Pfeile in die Zweithand (der Bogen nimmt zuerst die Pfeile dort). Nur Inventar-Klicks wie beim normalen Umsortieren.
 */
final class SwapWheelScreen extends Screen {
    private final boolean arrows;
    private final int key;
    private final List<ItemStack> sorts = new ArrayList<>();
    private final List<Integer> counts = new ArrayList<>();
    private final long opened = System.currentTimeMillis();
    private int hovered = -1;

    SwapWheelScreen(boolean arrows, int key) {
        super(Text.empty());
        this.arrows = arrows;
        this.key = key;
        var inventory = MinecraftClient.getInstance().player.getInventory();
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            boolean fits = arrows ? stack.isIn(net.minecraft.registry.tag.ItemTags.ARROWS)
                : stack.isOf(Items.POTION) || stack.isOf(Items.SPLASH_POTION) || stack.isOf(Items.LINGERING_POTION);
            if (!fits) continue;
            int found = -1;
            for (int k = 0; k < sorts.size(); k++) if (ItemStack.areItemsAndComponentsEqual(sorts.get(k), stack)) found = k;
            if (found >= 0) counts.set(found, counts.get(found) + stack.getCount());
            else if (sorts.size() < 12) {
                sorts.add(stack.copyWithCount(1));
                counts.add(stack.getCount());
            }
        }
    }

    boolean empty() {
        return sorts.isEmpty();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        float cx = width / 2f, cy = height / 2f, k = Math.min(1, (System.currentTimeMillis() - opened) / 150f);
        float radius = 70 * (0.8f + 0.2f * k);
        double dx = mouseX - cx, dy = mouseY - cy;
        hovered = Math.hypot(dx, dy) < 18 || sorts.isEmpty() ? -1
            : (int) Math.floor(((Math.atan2(dy, dx) + Math.PI / 2 + Math.PI * 2 + Math.PI / sorts.size()) % (Math.PI * 2)) / (Math.PI * 2 / sorts.size())) % sorts.size();
        int accent = Visuals.settings.color(Catalog.ACCENT.key());
        // Mitte: runde Glasfläche mit dem Namen; die Sorten sitzen als runde Felder im Kreis darum
        Ui.round(context, cx - 48, cy - 48, 96, 96, 48, Ui.alpha(0x050507, 0.75f * k));
        Ui.outline(context, cx - 48, cy - 48, 96, 96, 48, Ui.alpha(0xFFFFFF, 0.18f * k));
        for (int i = 0; i < sorts.size(); i++) {
            double a = -Math.PI / 2 + i * Math.PI * 2 / sorts.size();
            float x = cx + (float) Math.cos(a) * radius, y = cy + (float) Math.sin(a) * radius;
            boolean on = i == hovered;
            Ui.round(context, x - 15, y - 15, 30, 30, 15, on ? Ui.alpha(accent, 0.45f) : Ui.alpha(0x16161C, 0.9f));
            if (on) Ui.outline(context, x - 15, y - 15, 30, 30, 15, 0xFF000000 | accent);
            context.drawItem(sorts.get(i), Math.round(x - 8), Math.round(y - 9));
            String count = String.valueOf(counts.get(i));
            Ui.bold(context, count, x - Ui.boldWidth(count) / 2, y + 17, 0xFFFFFFFF);
        }
        String title = hovered >= 0 ? Ui.fit(sorts.get(hovered).getName().getString(), 88)
            : Text.translatable(arrows ? "whitevisuals.swapwheel.arrows" : "whitevisuals.swapwheel.potions").getString();
        if (sorts.isEmpty()) title = Text.translatable("whitevisuals.swapwheel.none").getString();
        Ui.bold(context, title, cx - Ui.boldWidth(title) / 2, cy - 4, 0xFFFFFFFF);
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
        if (hovered >= 0 && hovered < sorts.size()) {
            ItemStack wanted = sorts.get(hovered);
            close();
            Swaps.bring(client, stack -> ItemStack.areItemsAndComponentsEqual(stack, wanted), arrows);
        } else close();
    }

    /** Hält der Spieler die Taste nicht mehr (z. B. losgelassen, bevor das Menü offen war): wählen und schließen */
    @Override
    public void tick() {
        if (key > 0 && !InputUtil.isKeyPressed(MinecraftClient.getInstance().getWindow(), key)) choose();
    }
}
