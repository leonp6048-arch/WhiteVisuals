package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.block.enums.CameraSubmersionType;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.fog.FogRenderer;
import net.minecraft.client.world.ClientWorld;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/** Nebelfarbe und -dichte – nur an der Luft, nie unter Wasser, in Lava oder Pulverschnee. */
@Mixin(FogRenderer.class)
abstract class FogRendererMixin {
    private static boolean whitevisuals$inAir(Camera camera) {
        CameraSubmersionType type = camera.getSubmersionType();
        return type == CameraSubmersionType.NONE || type == CameraSubmersionType.ATMOSPHERIC;
    }

    @Inject(method = "getFogColor", at = @At("RETURN"))
    private void whitevisuals$color(Camera camera, float tickProgress, ClientWorld world, int viewDistance, float skyDarkness,
            CallbackInfoReturnable<Vector4f> info) {
        if (whitevisuals$inAir(camera)) Visuals.fogColor(info.getReturnValue());
    }

    // Argumente: Puffer, Position, Farbe, Umgebung Anfang/Ende, Sichtweite Anfang/Ende, Himmel, Wolken
    @ModifyArgs(method = "applyFog(Lnet/minecraft/client/render/Camera;ILnet/minecraft/client/render/RenderTickCounter;FLnet/minecraft/client/world/ClientWorld;)Lorg/joml/Vector4f;",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/fog/FogRenderer;applyFog(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V"))
    private void whitevisuals$distance(Args args) {
        whitevisuals$change(args);
        Visuals.fogRange(args.get(3), args.get(4), args.get(5), args.get(6));
    }

    private static void whitevisuals$change(Args args) {
        float ownEnd = Visuals.fogEnd(), start = Visuals.fogStart();
        if (ownEnd > 0 && whitevisuals$inAir(net.minecraft.client.MinecraftClient.getInstance().gameRenderer.getCamera())) {
            // Fog Distance: eigenes Ende (Anteil der Sichtweite) und eigener Anfang (Anteil des Endes).
            // Auch der Umgebungs-Nebel (Biom, Wetter, Dimension) folgt, sonst überdeckt er die Einstellung.
            float far = (float) args.get(6) * Math.min(ownEnd, Visuals.fogDistance());
            args.set(6, far);
            args.set(5, far * start);
            args.set(4, far);
            args.set(3, far * start);
            return;
        }
        float share = Visuals.fogDistance();
        if (share >= 1 && Visuals.plusFog() && whitevisuals$inAir(net.minecraft.client.MinecraftClient.getInstance().gameRenderer.getCamera())) {
            args.set(5, Math.min((float) args.get(5), (float) args.get(6) * 0.55f)); // Dunst ab gut der Hälfte der Sichtweite
            return;
        }
        if (share >= 1) return;
        net.minecraft.client.MinecraftClient client = net.minecraft.client.MinecraftClient.getInstance();
        if (!whitevisuals$inAir(client.gameRenderer.getCamera())) return;
        float end = args.get(6);
        // Der Sichtweiten-Nebel rückt näher heran
        args.set(5, Math.min((float) args.get(5), end * share * 0.25f));
        args.set(6, end * share);
    }
}
