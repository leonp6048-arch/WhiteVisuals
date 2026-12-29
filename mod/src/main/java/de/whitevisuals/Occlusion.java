package de.whitevisuals;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockView;

/**
 * Optimierung „Verdecktes weglassen“: Tiere, Gegenstände, Kisten und Schilder ganz hinter festen Blöcken nicht zeichnen. Neun Strahlen
 * vom Auge zu Ecken und Mitte; kommt einer durch, wird gezeichnet. Spieler, leuchtende und benannte Wesen zeichnet das Spiel
 * immer, ihr Name oder Umriss ist auch durch Wände zu sehen.
 */
public final class Occlusion {
    private record Seen(boolean visible, long until) {}

    private static final Map<Object, Seen> CACHE = new HashMap<>();
    private static ClientWorld world;
    private static long cleaned;

    private Occlusion() {}

    public static boolean hides(Entity entity, double x, double y, double z) {
        if (!Visuals.occlusion() || entity instanceof PlayerEntity || entity instanceof DisplayEntity || entity.isGlowing() || entity.isCustomNameVisible()
            || entity == MinecraftClient.getInstance().getCameraEntity()) return false;
        Box box = entity.getBoundingBox();
        return box.getLengthX() < 4 && box.getLengthY() < 4 && hidden(entity, box, new Vec3d(x, y, z));
    }

    public static boolean hides(BlockEntity entity, Vec3d eye) {
        return Visuals.occlusion() && hidden(entity, new Box(entity.getPos()).contract(0.05), eye);
    }

    private static boolean hidden(Object key, Box box, Vec3d eye) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null) return false;
        long now = System.currentTimeMillis();
        if (client.world != world || now - cleaned > 5000) {
            if (client.world != world) CACHE.clear();
            else CACHE.values().removeIf(seen -> now > seen.until + 1000);
            world = client.world;
            cleaned = now;
        }
        Seen old = CACHE.get(key);
        if (old != null && now < old.until) return !old.visible;
        double distance = Math.sqrt(box.squaredMagnitude(eye));
        // Ganz nah immer zeichnen; Verdecktes oft prüfen, damit es an der Ecke sofort da ist, Sichtbares seltener
        boolean visible = distance < 3 || clear(world, eye, box);
        CACHE.put(key, new Seen(visible, now + (visible ? 400 : 40 + (long) distance)));
        return !visible;
    }

    private static boolean clear(ClientWorld world, Vec3d eye, Box box) {
        if (ray(world, eye, box.getCenter())) return true;
        for (int i = 0; i < 8; i++) {
            if (ray(world, eye, new Vec3d((i & 1) == 0 ? box.minX : box.maxX, (i & 2) == 0 ? box.maxY : box.minY, (i & 4) == 0 ? box.minZ : box.maxZ))) return true;
        }
        return false;
    }

    /** Freie Sicht: kein undurchsichtiger voller Block dazwischen; der Block am Ziel selbst zählt nicht */
    private static boolean ray(ClientWorld world, Vec3d eye, Vec3d target) {
        BlockPos end = BlockPos.ofFloored(target);
        return BlockView.raycast(eye, target, world, (view, pos) -> {
            if (pos.equals(end)) return null;
            BlockState state = view.getBlockState(pos);
            return state.isOpaqueFullCube() ? Boolean.FALSE : null;
        }, view -> Boolean.TRUE);
    }
}
