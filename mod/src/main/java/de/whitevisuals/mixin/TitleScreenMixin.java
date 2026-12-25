package de.whitevisuals.mixin;

import de.whitevisuals.MainMenu;
import de.whitevisuals.Visuals;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Eigenes Hauptmenü. Die Klasse bleibt TitleScreen, damit andere Mods sie weiter erkennen. */
@Mixin(TitleScreen.class)
abstract class TitleScreenMixin extends Screen {
    @Unique private boolean whitevisuals$custom, whitevisuals$written;

    private TitleScreenMixin(Text title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void whitevisuals$buttons(CallbackInfo info) {
        // Die Demo behält ihre eigenen Knöpfe
        whitevisuals$custom = Visuals.mainMenu() && !client.isDemo();
        if (!whitevisuals$custom) return;
        if (!whitevisuals$written) MainMenu.write(); // neu geöffnet, nicht nur die Fenstergröße geändert
        whitevisuals$written = true;
        clearChildren();
        MainMenu.buttons(this).forEach(this::addDrawableChild);
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$render(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo info) {
        if (!whitevisuals$custom) return;
        MainMenu.render(context, width, height);
        super.render(context, mouseX, mouseY, delta);
        info.cancel();
    }
}
