package de.whitevisuals.mixin;

import de.whitevisuals.NamedState;
import net.minecraft.client.render.entity.state.EntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Merkt sich am Render-Zustand, ob das Wesen benannt ist (für Mob-Cosmetics „benannte“) */
@Mixin(EntityRenderState.class)
abstract class NamedStateMixin implements NamedState {
    @Unique private boolean whitevisuals$named;

    @Override
    public boolean whitevisuals$named() {
        return whitevisuals$named;
    }

    @Override
    public void whitevisuals$setNamed(boolean named) {
        whitevisuals$named = named;
    }
}
