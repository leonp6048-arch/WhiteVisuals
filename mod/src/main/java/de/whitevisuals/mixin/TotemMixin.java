package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.gui.hud.InGameOverlayRenderer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.random.Random;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Totem-Pop auf dem Bildschirm: kleiner (Visuals.totemScale), länger (Visuals.totemDuration) und mit Animation:
 * der Kopf neigt sich mit Schwung nach rechts, federt zurück und zwinkert dabei (Modell whitevisuals:totem_wink).
 * Länger: das Spiel rechnet den Ablauf aus seinem 40-Tick-Zähler; wir geben ihm eine eigene, gedehnte Zeit vor.
 */
@Mixin(InGameOverlayRenderer.class)
abstract class TotemMixin {
    @Shadow private ItemStack floatingItem;
    @Shadow private int floatingItemTimer;
    @Unique private static final Identifier WINK = Identifier.of("whitevisuals", "totem_wink");
    @Unique private long whitevisuals$started;
    @Unique private ItemStack whitevisuals$original;
    @Unique private int whitevisuals$realTimer = -1;

    /** Jeder neue Pop startet die Animation von vorn */
    @Inject(method = "setFloatingItem", at = @At("TAIL"))
    private void whitevisuals$start(ItemStack stack, Random random, CallbackInfo info) {
        whitevisuals$started = System.currentTimeMillis();
    }

    @Unique
    private boolean whitevisuals$stretched() {
        return floatingItem != null && floatingItem.isOf(Items.TOTEM_OF_UNDYING) && Visuals.totemDuration() > 2000;
    }

    /** Gedehnt: der Zähler des Spiels läuft erst ab, wenn unsere längere Zeit vorbei ist */
    @Inject(method = "tickFloatingItemTimer", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$hold(CallbackInfo info) {
        if (!whitevisuals$stretched()) return;
        if (System.currentTimeMillis() - whitevisuals$started < Visuals.totemDuration()) info.cancel();
        else floatingItemTimer = Math.min(floatingItemTimer, 1); // jetzt beenden
    }

    /** Bruchteil des Ticks passend zur gedehnten Zeit (das Spiel rechnet (40 - Zähler + Bruchteil) / 40) */
    @ModifyVariable(method = "renderFloatingItem", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float whitevisuals$progress(float tickProgress) {
        if (!whitevisuals$stretched()) return tickProgress;
        float ticks = Math.min(39.99f, (System.currentTimeMillis() - whitevisuals$started) / (float) Visuals.totemDuration() * 40f);
        whitevisuals$realTimer = floatingItemTimer;
        floatingItemTimer = Math.max(1, 40 - (int) ticks);
        return ticks - (int) ticks;
    }

    @Inject(method = "renderFloatingItem", at = @At("HEAD"))
    private void whitevisuals$shrink(MatrixStack matrices, float tickProgress, OrderedRenderCommandQueue queue, CallbackInfo info) {
        matrices.push();
        float scale = Visuals.totemScale();
        matrices.scale(scale, scale, 1); // nur Breite und Höhe; schrumpft zur Bildmitte
        // Zwinkern: für die Dauer des Zwinkerns das Modell mit geschlossenem Auge zeigen
        long age = System.currentTimeMillis() - whitevisuals$started;
        if (floatingItem != null && floatingItem.isOf(Items.TOTEM_OF_UNDYING) && Visuals.totemWink(age)) {
            whitevisuals$original = floatingItem;
            floatingItem = floatingItem.copy();
            floatingItem.set(DataComponentTypes.ITEM_MODEL, WINK);
        }
    }

    /** Neigung nach dem Skalieren des Spiels: dreht um die Mitte des Totems, nicht um die Bildmitte */
    @Inject(method = "renderFloatingItem", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
        target = "Lnet/minecraft/client/util/math/MatrixStack;scale(FFF)V"))
    private void whitevisuals$tilt(MatrixStack matrices, float tickProgress, OrderedRenderCommandQueue queue, CallbackInfo info) {
        float angle = Visuals.totemTilt(System.currentTimeMillis() - whitevisuals$started);
        if (angle != 0) matrices.multiply(RotationAxis.NEGATIVE_Z.rotationDegrees(angle)); // positiv = Kopf nach rechts
    }

    @Inject(method = "renderFloatingItem", at = @At("RETURN"))
    private void whitevisuals$restore(MatrixStack matrices, float tickProgress, OrderedRenderCommandQueue queue, CallbackInfo info) {
        matrices.pop();
        if (whitevisuals$original != null) {
            floatingItem = whitevisuals$original;
            whitevisuals$original = null;
        }
        if (whitevisuals$realTimer >= 0) {
            floatingItemTimer = whitevisuals$realTimer;
            whitevisuals$realTimer = -1;
        }
    }
}
