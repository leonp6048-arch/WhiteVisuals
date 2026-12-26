package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.consume.UseAction;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.RotationAxis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ego-Hand verschieben, drehen und skalieren (beide Hände gespiegelt), nur mit Gegenstand und nicht beim Essen. */
@Mixin(HeldItemRenderer.class)
abstract class HeldItemRendererMixin {
    /** Wie stark der ViewModel gerade wirkt, je Hand (0 = Lage des Spiels), wird pro Bild weich nachgeführt */
    @org.spongepowered.asm.mixin.Unique private final float[] whitevisuals$blend = new float[2], whitevisuals$pose = new float[2];
    private static final String ITEM = "renderItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;"
        + "Lnet/minecraft/item/ItemDisplayContext;Lnet/minecraft/client/util/math/MatrixStack;"
        + "Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;I)V";

    /** Mini-Items: nur der Gegenstand in der Ego-Ansicht wird kleiner, nicht der Arm. */
    @Inject(method = ITEM, at = @At("HEAD"))
    private void whitevisuals$shrink(LivingEntity entity, ItemStack item, ItemDisplayContext context, MatrixStack matrices,
            OrderedRenderCommandQueue queue, int light, CallbackInfo info) {
        matrices.push();
        float scale = context.isFirstPerson() ? Visuals.itemScale() : 1f;
        matrices.scale(scale, scale, scale);
    }

    @Inject(method = ITEM, at = @At("RETURN"))
    private void whitevisuals$grow(LivingEntity entity, ItemStack item, ItemDisplayContext context, MatrixStack matrices,
            OrderedRenderCommandQueue queue, int light, CallbackInfo info) {
        matrices.pop();
    }

    @Inject(method = "renderFirstPersonItem", at = @At("HEAD"))
    private void whitevisuals$move(AbstractClientPlayerEntity player, float tickProgress, float pitch, Hand hand, float swing,
            ItemStack item, float equip, MatrixStack matrices, OrderedRenderCommandQueue queue, int light, CallbackInfo info) {
        matrices.push();
        Arm arm = hand == Hand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        float side = arm == Arm.RIGHT ? 1 : -1;
        // Gedreht und skaliert wird um die Stelle, an der die Hand sitzt
        float px = 0.56f * side, py = -0.52f, pz = -0.72f;
        // ViewModel nur mit Gegenstand in der Hand; beim Essen und Trinken gleitet er weich zurück auf die Lage des Spiels,
        // damit die Ess-Animation zum Mund unverändert bleibt
        boolean off = hand == Hand.OFF_HAND;
        boolean eating = player.isUsingItem() && player.getActiveHand() == hand
            && (item.getUseAction() == UseAction.EAT || item.getUseAction() == UseAction.DRINK);
        int index = off ? 1 : 0;
        whitevisuals$blend[index] += ((Visuals.viewmodel() != null && !item.isEmpty() && !eating ? 1 : 0) - whitevisuals$blend[index]) * 0.25f;
        float w = whitevisuals$blend[index] < 0.002f ? 0 : whitevisuals$blend[index];
        String style = Visuals.swingStyle();
        float s = Visuals.testSwing >= 0 ? Visuals.testSwing : hand == player.preferredHand ? player.getHandSwingProgress(tickProgress) : 0;
        if ("swdrop".equals(style) && s > 0) { // vor aller Haltung, also in Bildrichtung: Klinge kippt auf der Stelle, Spitze nach unten und zum Betrachter
            float t = Visuals.swingCubic() ? whitevisuals$cubic(s) : s, drop = whitevisuals$soft(t, 0.85f) * Visuals.swingAmount();
            float[] at = Visuals.swingPose(off);
            float cx = px + side * ((Visuals.value("viewmodel.x") + (off ? Visuals.value("viewmodel.offx") : 0)) * w + (at == null ? 0 : at[0])) / 160f;
            float cy = py + ((Visuals.value("viewmodel.y") + (off ? Visuals.value("viewmodel.offy") : 0)) * w + (at == null ? 0 : at[1])) / 160f;
            float cz = pz + ((Visuals.value("viewmodel.z") + (off ? Visuals.value("viewmodel.offz") : 0)) * w + (at == null ? 0 : at[2])) / 160f;
            matrices.translate(cx, cy - 0.015f * drop, cz);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 13 * drop));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * 33 * drop));
            matrices.translate(-cx, -cy, -cz);
        }
        if (w > 0) {
            matrices.translate(px + w * (side * Visuals.value("viewmodel.x") / 160f + (off ? side * Visuals.value("viewmodel.offx") / 160f : 0)),
                py + w * (Visuals.value("viewmodel.y") / 160f + (off ? Visuals.value("viewmodel.offy") / 160f : 0)),
                pz + w * (Visuals.value("viewmodel.z") / 160f + (off ? Visuals.value("viewmodel.offz") / 160f : 0)));
            // Die Off-Hand dreht sich mit eigenen Reglern, unabhängig von der Haupthand
            String rot = off ? "viewmodel.offrot" : "viewmodel.rot";
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(w * Visuals.value(rot + "x")));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(w * side * Visuals.value(rot + "y")));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(w * side * Visuals.value(rot + "z")));
            float scale = 1 + w * (Visuals.value("viewmodel.scale") / 100f * (off ? Visuals.value("viewmodel.offscale") / 100f : 1) - 1);
            matrices.scale(scale, scale, scale);
            matrices.translate(-px, -py, -pz);
        }
        // Haltung aus der Schwung-Animation; gleitet beim Essen wie der ViewModel zurück und kommt zu ihm dazu
        float[] pose = Visuals.swingPose(off);
        whitevisuals$pose[index] += ((pose != null && !item.isEmpty() && !eating ? 1 : 0) - whitevisuals$pose[index]) * 0.25f;
        float h = whitevisuals$pose[index];
        if (pose != null && h > 0.002f) {
            matrices.translate(px + h * side * pose[0] / 160f, py + h * pose[1] / 160f, pz + h * pose[2] / 160f);
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(h * pose[4]));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(h * side * pose[5]));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(h * side * pose[6]));
            float grow = 1 + h * (pose[3] / 100f - 1);
            matrices.scale(grow, grow, grow);
            matrices.translate(-px, -py, -pz);
        }
        // Item Swap: nach einem Wechsel kommt der neue Gegenstand von unten-außen, dreht sich ein und federt in seine Lage
        float swap = Visuals.swapProgress(hand == Hand.MAIN_HAND, item);
        if (swap < 1) {
            float k = 1 - swap, ease = k * k * (3 - 2 * k);
            matrices.translate(px, py, pz);
            matrices.translate(side * 0.18f * ease, -0.35f * ease, 0.05f * ease);
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * 35 * ease));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-25 * ease));
            matrices.translate(-px, -py, -pz);
        }
        // Eigener Schwung: der Originalwert, den das Spiel gleich auf 0 bekommt (siehe whitevisuals$noSwing)
        // Größe gilt immer, nicht nur während des Schlags: sonst schrumpft der Gegenstand bei jedem Treffer kurz
        float size = item.isEmpty() ? 1 : Visuals.swingItemSize();
        if (size != 1) {
            matrices.translate(px, py, pz);
            matrices.scale(size, size, size);
            matrices.translate(-px, -py, -pz);
        }
        if (style == null || s <= 0 || style.equals("none") || style.equals("swdrop")) return; // „Ohne“: Gegenstand bleibt beim Schlag ruhig
        if (Visuals.swingCubic()) s = whitevisuals$cubic(s); // kubisch beschleunigt
        float arc = (float) Math.sin(Math.sqrt(s) * Math.PI), half = (float) Math.sin(s * Math.PI);
        float amount = Visuals.swingAmount(); // Ausschlag (Winkel) des Schwungs
        arc *= amount;
        half *= amount;
        matrices.translate(px, py, pz);
        float tilt = Visuals.swingTilt();
        if (tilt != 0) matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * tilt * (float) Math.sin(s * Math.PI)));
        switch (style) {
            case "fluidslash" -> {
                float strike = s < 0.24f ? s / 0.24f : (1 - s) / 0.76f;
                strike = strike * strike * (3 - 2 * strike) * amount;
                float recovery = s > 0.24f ? (float) Math.sin((s - 0.24f) / 0.76f * Math.PI) * amount : 0;
                matrices.translate(side * (-0.10f * strike + 0.022f * recovery), 0.037f * strike - 0.024f * recovery, -0.082f * strike);
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-18 * strike + 8 * recovery));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-side * 19 * strike));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * (32 * strike - 12 * recovery)));
            }
            case "short" -> { // verkürzt: kleiner, schneller Hieb
                matrices.translate(side * -0.05f * half, 0.02f * arc, -0.05f * half);
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-20 * half));
            }
            case "cleancut" -> { // PvP: kleiner, flacher Schnitt, gibt die Mitte des Bildes nie auf
                matrices.translate(side * -0.04f * half, -0.02f * half, -0.06f * half);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -14 * arc));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-24 * half));
            }
            case "crisp" -> { // PvP: sofort vorn, ruhig zurück
                float snap = s < 0.2f ? s / 0.2f : (1 - s) / 0.8f, hit = snap * snap * (3 - 2 * snap) * amount;
                matrices.translate(side * -0.06f * hit, 0.03f * hit, -0.1f * hit);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -18 * hit));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-42 * hit));
            }
            case "pvpslash" -> { // PvP: Spitze schnellt hoch und leicht nach vorn, kehrt ruhig in die waagrechte Lage zurück
                float snap = s < 0.22f ? s / 0.22f : (1 - s) / 0.78f, hit = snap * snap * (3 - 2 * snap) * amount;
                matrices.translate(side * -0.03f * hit, 0.05f * hit, -0.08f * hit);
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * Visuals.SLASH * hit));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-12 * hit));
            }
            case "wave" -> { // Welle: Klinge schwingt in einer Acht
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * 25 * (float) Math.sin(s * Math.PI * 2) * amount));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-30 * half));
            }
            case "slide" -> { // Klinge gleitet waagrecht von außen nach innen
                matrices.translate(side * (0.2f - 0.4f * s) * half, -0.05f * half, -0.08f * half);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 30 * half));
            }
            case "dive" -> { // taucht nach vorn unten ab und federt zurück
                matrices.translate(0, -0.2f * half, -0.25f * half);
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-50 * arc));
            }
            case "flick" -> { // schnelles Schnippen aus dem Handgelenk
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * -50 * (float) Math.sin(Math.min(1, s * 2) * Math.PI) * amount));
            }
            case "oldblock" -> { // 1.7: Klinge kippt nach innen und schlägt von oben nach unten
                matrices.translate(side * -0.06f * arc, 0.06f * arc, 0);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -30 * arc));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * -25 * arc));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-70 * half));
            }
            case "spin" -> matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -360 * s));
            case "bonk" -> { // von oben auf den Kopf
                matrices.translate(0, -0.12f * half, -0.08f * half);
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-95 * half));
            }
            case "stab" -> { // gerader Stich nach vorn
                matrices.translate(side * -0.05f * half, 0.03f * half, -0.35f * half);
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-15 * half));
            }
            case "chop" -> { // Hieb schräg von oben rechts nach unten links
                matrices.translate(side * -0.15f * half, 0.12f * arc - 0.1f * half, -0.05f * half);
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * 45 * half));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-60 * half));
            }
            case "swirl" -> { // Klinge dreht sich einmal um die eigene Achse nach vorn
                matrices.translate(0, 0.05f * half, -0.1f * half);
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-360 * s));
            }
            case "push" -> { // flacher Stoß zur Seite, Hand bleibt tief
                matrices.translate(side * -0.25f * half, -0.08f * half, -0.12f * half);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -35 * half));
            }
            // Weiche Stile: sin² beginnt und endet ohne Ruck, der Weg ist klein und bleibt am Rand des Bildes
            case "swsilk" -> { // seidig: ein Zug nach innen, der sanft nachschwingt
                float in = whitevisuals$soft(s, 0.62f) * amount, after = whitevisuals$soft(Math.max(0, s * 1.6f - 0.6f), 1) * amount;
                matrices.translate(side * -0.09f * in, 0.03f * in - 0.015f * after, -0.09f * in);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * (-20 * in + 5 * after)));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-30 * in + 6 * after));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * (-9 * in + 4 * after)));
            }
            case "swglide" -> { // gleitet flach vor dem Körper vorbei
                float in = whitevisuals$soft(s, 0.7f) * amount;
                matrices.translate(side * -0.17f * in, -0.03f * in, -0.06f * in);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -32 * in));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-10 * in));
            }
            case "swfeather" -> { // federleicht: fast nur ein Atmen der Hand
                float in = whitevisuals$soft(s, 0.75f) * amount;
                matrices.translate(side * -0.03f * in, 0.02f * in, -0.05f * in);
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-14 * in));
            }
            case "swdrift" -> { // Klinge legt sich zuerst zur Seite, dann folgt die Hand
                float lean = whitevisuals$soft(s, 0.5f) * amount, follow = whitevisuals$soft(s, 0.95f) * amount;
                matrices.translate(side * -0.08f * follow, 0.04f * lean - 0.03f * follow, -0.07f * follow);
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * 28 * lean));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-26 * follow));
            }
            case "swarc" -> { // großer, ruhiger Bogen von oben
                float in = whitevisuals$soft(s, 0.6f) * amount;
                matrices.translate(side * -0.12f * in, 0.09f * whitevisuals$soft(s, 0.45f) * amount - 0.08f * in, -0.1f * in);
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * 18 * in));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-52 * in));
            }
            case "swtap" -> { // kurzes Antippen, die zweite Hälfte steht schon wieder still
                float in = whitevisuals$soft(Math.min(1, s * 1.7f), 0.7f) * amount;
                matrices.translate(0, 0.01f * in, -0.09f * in);
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-22 * in));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -8 * in));
            }
            default -> { // smooth: runder Bogen ohne Ruck am Ende
                matrices.translate(side * -0.1f * half, 0.05f * arc, -0.1f * half);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -22 * arc));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-38 * half));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * -12 * half));
            }
        }
        matrices.translate(-px, -py, -pz);
    }

    @org.spongepowered.asm.mixin.Unique
    private static float whitevisuals$cubic(float s) {
        return s < 0.5f ? 4 * s * s * s : 1 - (float) Math.pow(-2 * s + 2, 3) / 2;
    }

    /** 0 → 1 → 0 mit ruhigem Anfang und Ende; peak unter 1 zieht den Höhepunkt nach vorn */
    @org.spongepowered.asm.mixin.Unique
    private static float whitevisuals$soft(float s, float peak) {
        double wave = Math.sin(Math.PI * Math.pow(s, peak));
        return (float) (wave * wave);
    }

    /** Eigene Schwung-Stile ersetzen den des Spiels ganz */
    @org.spongepowered.asm.mixin.injection.ModifyVariable(method = "renderFirstPersonItem", at = @At("HEAD"), ordinal = 2, argsOnly = true)
    private float whitevisuals$noSwing(float swing) {
        return Visuals.swingStyle() == null ? swing : 0;
    }

    /** Equip-Glättung: Fortschritt beim Hoch-/Runterfahren weich statt linear */
    @org.spongepowered.asm.mixin.injection.ModifyVariable(method = "renderFirstPersonItem", at = @At("HEAD"), ordinal = 3, argsOnly = true)
    private float whitevisuals$equip(float equip) {
        return Visuals.equip(equip);
    }

    @Inject(method = "renderFirstPersonItem", at = @At("RETURN"))
    private void whitevisuals$restore(AbstractClientPlayerEntity player, float tickProgress, float pitch, Hand hand, float swing,
            ItemStack item, float equip, MatrixStack matrices, OrderedRenderCommandQueue queue, int light, CallbackInfo info) {
        matrices.pop();
    }
}
