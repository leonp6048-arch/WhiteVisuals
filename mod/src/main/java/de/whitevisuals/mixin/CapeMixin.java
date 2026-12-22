package de.whitevisuals.mixin;

import de.whitevisuals.Visuals;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.util.AssetInfo;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Eigener Umhang, nur für dich sichtbar: textures/cape/<Design>.png (WhiteVisuals oder ein Website-Design) */
@Mixin(AbstractClientPlayerEntity.class)
abstract class CapeMixin {
    private static final java.util.Map<String, AssetInfo.TextureAsset> CAPES = new java.util.HashMap<>();

    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void whitevisuals$cape(CallbackInfoReturnable<SkinTextures> info) {
        if ((Object) this != MinecraftClient.getInstance().player) {
            whitevisuals$others((AbstractClientPlayerEntity) (Object) this, info);
            return;
        }
        AssetInfo.TextureAsset body = de.whitevisuals.Skins.asset();
        boolean cape = Visuals.cape();
        String wings = Visuals.elytraSkin();
        if (body == null && !cape && wings == null) return;
        SkinTextures skin = info.getReturnValue();
        info.setReturnValue(new SkinTextures(body != null ? body : skin.body(),
            cape ? CAPES.computeIfAbsent(Visuals.capeDesign(), d -> new AssetInfo.TextureAssetInfo(Identifier.of("whitevisuals", "cape/" + d))) : skin.cape(),
            wings != null ? CAPES.computeIfAbsent(wings, d -> new AssetInfo.TextureAssetInfo(Identifier.of("whitevisuals", "elytra/" + d))) : skin.elytra(), body != null ? de.whitevisuals.Skins.model() : skin.model(), skin.secure()));
    }

    /** Andere WhiteVisuals-Spieler: ihr Umhang; Freunde zusätzlich mit ihrem hochgeladenen Skin */
    private static void whitevisuals$others(AbstractClientPlayerEntity player, CallbackInfoReturnable<SkinTextures> info) {
        AssetInfo.TextureAsset cape = de.whitevisuals.OnlineClient.capeOf(player);
        String name = player.getGameProfile().name();
        AssetInfo.TextureAsset body = de.whitevisuals.OnlineClient.skinOf(name);
        if (cape == null && body == null) return;
        SkinTextures skin = info.getReturnValue();
        info.setReturnValue(new SkinTextures(body != null ? body : skin.body(), cape != null ? cape : skin.cape(), skin.elytra(),
            body != null ? de.whitevisuals.OnlineClient.skinModel(name) : skin.model(), skin.secure()));
    }
}
