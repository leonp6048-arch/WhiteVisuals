package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Item Scroller: Shift + linke Maustaste halten und über Fächer ziehen. Jedes überfahrene Fach wird einmal wie ein
 * Shift-Klick verschoben (Inventar ↔ Kiste, Hotbar ↔ Inventar). Nur was du selbst überfährst, nichts automatisch.
 */
@Mixin(HandledScreen.class)
abstract class ItemScrollerMixin<T extends ScreenHandler> {
    @Shadow @Final protected T handler;
    @Shadow private Slot getSlotAt(double x, double y) { return null; }
    @Shadow protected abstract void onMouseClick(Slot slot, int id, int button, SlotActionType type);

    /** Fächer dieses Zugs: jedes nur einmal */
    @Unique private final Set<Slot> whitevisuals$done = new HashSet<>();
    @Unique private long whitevisuals$last;

    @Inject(method = "mouseClicked", at = @At("HEAD"))
    private void whitevisuals$start(Click click, boolean doubled, CallbackInfoReturnable<Boolean> info) {
        whitevisuals$done.clear();
        // Das erste Fach verschiebt schon der normale Shift-Klick
        if (click.button() == 0 && click.hasShift()) whitevisuals$done.add(getSlotAt(click.x(), click.y()));
    }

    @Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$drag(Click click, double dx, double dy, CallbackInfoReturnable<Boolean> info) {
        if (click.button() != 0 || !click.hasShift() || !Visuals.on("itemscroller") || !handler.getCursorStack().isEmpty()) return;
        Slot slot = getSlotAt(click.x(), click.y());
        long now = System.currentTimeMillis();
        // Verzögerung zwischen zwei Fächern (manche Server mögen keine sehr schnellen Klicks)
        if (slot != null && slot.hasStack() && !whitevisuals$done.contains(slot) && now - whitevisuals$last >= Visuals.scrollerDelay()) {
            whitevisuals$done.add(slot);
            whitevisuals$last = now;
            onMouseClick(slot, slot.id, 0, SlotActionType.QUICK_MOVE);
        }
        info.setReturnValue(true);
    }
}
