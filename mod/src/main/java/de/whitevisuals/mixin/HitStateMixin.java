package de.whitevisuals.mixin;

import de.whitevisuals.HitFade;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Platz für die Stärke der Treffer-Farbe im Render-Zustand */
@Mixin(LivingEntityRenderState.class)
abstract class HitStateMixin implements HitFade {
    @Unique
    private float whitevisuals$hit;

    @Override
    public float whitevisuals$hitFade() {
        return whitevisuals$hit;
    }

    @Override
    public void whitevisuals$setHitFade(float value) {
        whitevisuals$hit = value;
    }
}
