package de.whitevisuals;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.item.property.select.SelectProperty;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;

/**
 * Item-Modell-Eigenschaft „whitevisuals:sword“ (assets/minecraft/items/*_sword.json, erzeugt von tools/swords.py):
 * gewähltes Schwert-Design, wenn das Modul an ist, sonst „none“ = Modell des Spiels. Nur Aussehen, nur eigene Schwerter
 * (in der Hand, im Inventar); andere Spieler behalten ihr Aussehen. Wechsel ohne Neuladen der Ressourcen.
 */
public record SwordLook() implements SelectProperty<String> {
    public static final SelectProperty.Type<SwordLook, String> TYPE = SelectProperty.Type.create(MapCodec.unit(new SwordLook()), Codec.STRING);

    @Override
    public String getValue(ItemStack stack, ClientWorld world, LivingEntity entity, int seed, ItemDisplayContext context) {
        Settings settings = Visuals.settings;
        if (settings == null || !settings.enabled("swords")) return "none";
        if (entity != null && entity != MinecraftClient.getInstance().player) return "none";
        return settings.get("swords.design");
    }

    @Override
    public Codec<String> valueCodec() {
        return Codec.STRING;
    }

    @Override
    public SelectProperty.Type<SwordLook, String> getType() {
        return TYPE;
    }
}
