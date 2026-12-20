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
        // Realistic Hands: Trägheit beim Umsehen und weiches Wippen beim Gehen, um die Stelle der Hand
        float[] sway = Visuals.handSway(player, tickProgress);
        if (sway != null && !eating) {
            matrices.translate(sway[0], sway[1] + sway[3], 0); // beide Hände in dieselbe Richtung
            matrices.translate(px, py, pz);
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(sway[2]));
            if (sway[4] != 0) matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sway[4]));
            if (sway[5] != 0) matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(sway[5]));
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
        // Realistic Hands: Ansehen (Taste, Standard Y), beim Sprinten tiefer, ab und zu ein kleines Drehen im Stand
        if (Visuals.realHands() && !item.isEmpty() && !eating) {
            float look = hand == Hand.MAIN_HAND ? Visuals.inspectProgress() : 1;
            float run = Visuals.sprintBlend(player);
            double t = System.currentTimeMillis() / 1000.0;
            double fidget = (t + (off ? 4.5 : 0)) % 11.0; // alle 11 s, die Off-Hand versetzt
            float idle = fidget < 1.4 && player.getVelocity().horizontalLengthSquared() < 0.001 ? (float) Math.sin(fidget / 1.4 * Math.PI) : 0;
            matrices.translate(px, py, pz);
            matrices.translate(0, -0.06f * run, 0.03f * run);
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-8 * run));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * 9 * idle));
            if (look < 1) {
                float lift = (float) Math.sin(look * Math.PI), turn = look * look * (3 - 2 * look);
                lift = lift * lift * (3 - 2 * lift);
                matrices.translate(side * -0.16f * lift, 0.1f * lift, 0.04f * lift); // zur Mitte und hoch
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-22 * lift));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * (-40 * lift + 360 * turn))); // einmal ganz herum
            }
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
        String style = Visuals.swingStyle();
        if (style == null) return;
        float s = Visuals.testSwing >= 0 ? Visuals.testSwing : hand == player.preferredHand ? player.getHandSwingProgress(tickProgress) : 0;
        if (s <= 0 || style.equals("none")) return; // „Ohne“: Gegenstand bleibt beim Schlag ruhig
        if (Visuals.swingCubic()) s = s < 0.5f ? 4 * s * s * s : 1 - (float) Math.pow(-2 * s + 2, 3) / 2; // kubisch beschleunigt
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
            default -> { // smooth: runder Bogen ohne Ruck am Ende
                matrices.translate(side * -0.1f * half, 0.05f * arc, -0.1f * half);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -22 * arc));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-38 * half));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * -12 * half));
            }
        }
        matrices.translate(-px, -py, -pz);
    }

    @org.spongepowered.asm.mixin.Shadow
    private void renderArmHoldingItem(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, float equip, float swing, Arm arm) {}

    /** Realistic Hands: der Arm bleibt sichtbar, auch wenn die Hand etwas hält (nach whitevisuals$move, also mit Ansicht und Schwung) */
    @Inject(method = "renderFirstPersonItem", at = @At("HEAD"))
    private void whitevisuals$arm(AbstractClientPlayerEntity player, float tickProgress, float pitch, Hand hand, float swing,
            ItemStack item, float equip, MatrixStack matrices, OrderedRenderCommandQueue queue, int light, CallbackInfo info) {
        if (!Visuals.realHands() || item.isEmpty() || player.isInvisible() || item.isOf(net.minecraft.item.Items.FILLED_MAP)) return;
        // Bogen spannen, Armbrust laden, Schild heben, Dreizack werfen, essen: das Spiel hält den Gegenstand selbst anders,
        // ein zusätzlicher Arm stünde dann quer durchs Bild
        if (player.isUsingItem() && player.getActiveHand() == hand) return;
        Arm arm = hand == Hand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        matrices.push();
        // Arm wie bei leerer Hand, leicht nach innen gedreht, damit die Hand den Griff umfasst; Lage je Stil
        float side = arm == Arm.RIGHT ? 1 : -1;
        float[] pose = switch (Visuals.realHandsStyle()) {
            case "relaxed" -> new float[] {0.17f, -0.11f, 0.0f, -8};   // tiefer und lockerer
            case "close" -> new float[] {0.12f, -0.05f, -0.05f, -2};    // dicht am Griff
            case "wide" -> new float[] {0.21f, -0.08f, 0.02f, -12};    // weiter außen, stärker angewinkelt
            case "pro" -> new float[] {0.13f, -0.09f, -0.03f, -6};     // flach wie bei PvP-Spielern
            default -> new float[] {0.15f, -0.07f, -0.02f, -4};       // natural
        };
        Visuals.handPose(matrices, side);
        matrices.translate(side * pose[0], pose[1], pose[2]);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * pose[3]));
        renderArmHoldingItem(matrices, queue, light, equip, swing, arm);
        matrices.pop();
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
