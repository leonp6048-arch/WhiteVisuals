package de.whitevisuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.entity.player.PlayerEntity;

/**
 * Andere Spieler in einem eigenen Look zeichnen (Geist, Phantom, Schatten, Glas, Hologramm, Statue, Gold oder eigene Farbe).
 * Reine Darstellung: Tiefentest, Hitbox, Name und Rüstung bleiben wie sie sind, es wird nichts sichtbar, was sonst verdeckt wäre.
 * Gezeichnet über den durchsichtigen Weg des Spiels für Unsichtbare; GhostColorMixin setzt Farbe und Deckkraft.
 */
public final class PlayerStyle {
    private PlayerStyle() {}

    /** Farbe (ARGB) für diesen Spieler oder 0 für normal */
    public static int color(LivingEntityRenderState living) {
        if (!(living instanceof PlayerEntityRenderState state) || living.invisible || Visuals.settings == null || !Visuals.settings.enabled("playerstyle")) return 0;
        MinecraftClient client = MinecraftClient.getInstance();
        boolean staged = "playerstyle".equals(PreviewCam.stage); // Vorschau: am eigenen Spieler
        if (client.player == null || client.world == null || state.id == client.player.getId() && !staged) return 0;
        String who = Visuals.settings.get("playerstyle.who");
        if (!who.equals("all") && !staged) {
            boolean friend = client.world.getEntityById(state.id) instanceof PlayerEntity player && Visuals.friends != null
                && Visuals.friends.isFriend(player.getGameProfile().name());
            if (friend != who.equals("friends")) return 0;
        }
        float opacity = Visuals.settings.number("playerstyle.opacity") / 100f;
        long now = System.currentTimeMillis();
        int rgb;
        float alpha;
        switch (Visuals.settings.get("playerstyle.style")) {
            case "phantom" -> { rgb = 0xB4C6FF; alpha = 0.55f + 0.08f * (float) Math.sin(now / 420.0 + state.id); }
            case "shadow" -> { rgb = 0x101014; alpha = 0.8f; }
            case "glass" -> { rgb = 0xE6F2FF; alpha = 0.24f; }
            case "hologram" -> { // ruhiges Flimmern mit seltenen kurzen Aussetzern
                rgb = 0x5CE1FF;
                double t = now / 1000.0 + state.id * 0.37;
                alpha = 0.42f + 0.1f * (float) Math.sin(t * 9) + (Math.sin(t * 1.3) > 0.985 ? -0.25f : 0);
            }
            case "statue" -> { rgb = 0xA2A2A8; alpha = 1f; }
            case "gold" -> { rgb = 0xFFD45E; alpha = 1f; }
            case "custom" -> { rgb = Visuals.settings.color("playerstyle.color"); alpha = 1f; }
            default -> { rgb = 0xFFFFFF; alpha = 0.4f; } // Geist
        }
        alpha = Math.max(0.05f, Math.min(1, alpha * opacity));
        return (Math.round(alpha * 255) << 24) | (rgb & 0xFFFFFF);
    }
}
