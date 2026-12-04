package de.whitevisuals;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.math.Vec3d;

/**
 * Übungs-Puppe zum Ausprobieren von Umriss, Aura, Leuchten, Target HUD, Schadenszahlen und Kill-Effekten.
 * Ein Spieler mit deinem Skin, den es nur in deinem Spiel gibt: der Server kennt ihn nicht, Schläge auf ihn
 * werden nie gesendet (WhiteVisualsClient: Angriff endet hier). Stirbt er, steht er kurz darauf wieder auf.
 */
final class Dummy {
    private static final UUID PROFILE = UUID.nameUUIDFromBytes("whitevisuals-dummy".getBytes(java.nio.charset.StandardCharsets.UTF_8));
    /** Eigene, negative Wesen-Nummern: kollidieren nie mit denen des Servers */
    private static final int FIRST_ID = -0x5EED0;
    private static int nextId = FIRST_ID;
    private static OtherClientPlayerEntity dummy;
    private static ClientWorld world;
    private static Vec3d home;
    private static int ticks, deadTicks;

    private Dummy() {}

    static boolean is(Entity entity) {
        return entity != null && entity == dummy;
    }

    /** Jeden Tick: erscheinen, verschwinden (Modul aus, neue Welt), bewegen, nach dem Tod neu aufstehen */
    static void tick(MinecraftClient client, Settings settings) {
        boolean wanted = settings != null && settings.enabled("dummy") && client.world != null && client.player != null;
        if (dummy != null && (!wanted || client.world != world || dummy.isRemoved())) remove();
        if (!wanted) {
            home = null;
            return;
        }
        if (dummy == null) spawn(client);
        ticks++;
        if (dummy.isDead()) {
            dummy.deathTime = Math.min(20, ++deadTicks); // liegt nach 20 Ticks, wie im Spiel
            if (deadTicks > 40) { // nach 2 s wieder da (neue Nummer, damit Kill-Effekte erneut kommen)
                remove();
                spawn(client);
            }
            return;
        }
        dressed(settings.on("dummy.armor"));
        Vec3d eye = client.player.getEyePos();
        switch (settings.get("dummy.motion")) {
            case "walk" -> { // langsamer Kreis um den Startpunkt, Blick in Laufrichtung
                double a = ticks * 0.035;
                Vec3d at = home.add(Math.cos(a) * 2.5, 0, Math.sin(a) * 2.5);
                float yaw = (float) Math.toDegrees(Math.atan2(Math.cos(a), -Math.sin(a))) - 90;
                move(at, yaw);
            }
            case "turn" -> move(home, (ticks * 3) % 360f);
            default -> { // steht und schaut dich an
                Vec3d d = eye.subtract(home);
                move(home, (float) Math.toDegrees(Math.atan2(d.z, d.x)) - 90);
            }
        }
    }

    /** Ein Schlag von dir: Leben sinkt nur hier, rot aufleuchten wie bei einem echten Treffer */
    static void hit(boolean crit) {
        if (dummy == null || dummy.isDead()) return;
        dummy.setHealth(Math.max(0, dummy.getHealth() - (crit ? 6 : 4)));
        dummy.animateDamage(0);
    }

    private static void spawn(MinecraftClient client) {
        world = client.world;
        if (home == null) { // drei Blöcke vor dir, auf deiner Höhe
            Vec3d look = client.player.getRotationVector().multiply(1, 0, 1);
            look = look.lengthSquared() < 1e-4 ? new Vec3d(0, 0, 1) : look.normalize();
            home = client.player.getEntityPos().add(look.multiply(3));
        }
        GameProfile profile = new GameProfile(PROFILE, "Dummy");
        dummy = new OtherClientPlayerEntity(world, profile) {
            /** Dein eigener Skin statt des Standard-Skins */
            @Override
            public SkinTextures getSkin() {
                MinecraftClient mc = MinecraftClient.getInstance();
                return mc.player != null ? mc.player.getSkin() : super.getSkin();
            }
        };
        dummy.setId(nextId--);
        if (nextId < FIRST_ID - 10_000) nextId = FIRST_ID;
        dummy.refreshPositionAndAngles(home.x, home.y, home.z, 0, 0);
        dummy.setHealth(dummy.getMaxHealth());
        world.addEntity(dummy);
        deadTicks = 0;
    }

    private static void move(Vec3d at, float yaw) {
        dummy.setPosition(at.x, at.y, at.z);
        dummy.setYaw(yaw);
        dummy.setBodyYaw(yaw);
        dummy.setHeadYaw(yaw);
    }

    /** Diamant-Rüstung und Schwert zum Testen von Rüstungs- und Ziel-Anzeigen; sonst leer */
    private static void dressed(boolean armor) {
        boolean has = !dummy.getEquippedStack(EquipmentSlot.CHEST).isEmpty();
        if (armor == has) return;
        dummy.equipStack(EquipmentSlot.HEAD, armor ? new ItemStack(Items.DIAMOND_HELMET) : ItemStack.EMPTY);
        dummy.equipStack(EquipmentSlot.CHEST, armor ? new ItemStack(Items.DIAMOND_CHESTPLATE) : ItemStack.EMPTY);
        dummy.equipStack(EquipmentSlot.LEGS, armor ? new ItemStack(Items.DIAMOND_LEGGINGS) : ItemStack.EMPTY);
        dummy.equipStack(EquipmentSlot.FEET, armor ? new ItemStack(Items.DIAMOND_BOOTS) : ItemStack.EMPTY);
        dummy.equipStack(EquipmentSlot.MAINHAND, armor ? new ItemStack(Items.DIAMOND_SWORD) : ItemStack.EMPTY);
    }

    private static void remove() {
        if (dummy != null && world != null) world.removeEntity(dummy.getId(), Entity.RemovalReason.DISCARDED);
        dummy = null;
        world = null;
    }
}
