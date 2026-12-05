package de.whitevisuals.mixin;

import de.whitevisuals.MainMenu;
import de.whitevisuals.MenuScreen;
import de.whitevisuals.Visuals;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Menüs außerhalb der Welt (Weltenliste, Server, Optionen): klarer Sternenhimmel des Hauptmenüs statt des
 * verschwommenen Panoramas, damit Text gestochen scharf auf ruhigem Grund steht.
 */
@Mixin(Screen.class)
abstract class MenuBackgroundMixin {
    @Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
    private void whitevisuals$stars(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo info) {
        Object self = this;
        // Ladebildschirme zeichnen ihren Himmel selbst (Loading)
        if (self instanceof Screen screen && de.whitevisuals.Loading.handles(screen)) {
            info.cancel();
            return;
        }
        if (MinecraftClient.getInstance().world != null || !Visuals.mainMenu() || self instanceof TitleScreen || self instanceof MenuScreen) return;
        MainMenu.sky(1.7f, 0.5f, 0.2f); // Planet außerhalb des Bildes: nur Sterne
        context.fill(0, 0, context.getScaledWindowWidth(), context.getScaledWindowHeight(), 0x33000000);
        info.cancel();
    }

    /** Eigene Menüs im Spiel (Events, Freunde, Wegpunkte …): leise Sterne über dem abgedunkelten Hintergrund */
    @Inject(method = "renderBackground", at = @At("TAIL"))
    private void whitevisuals$ownStars(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo info) {
        if (MinecraftClient.getInstance().world != null && getClass().getName().startsWith("de.whitevisuals")) de.whitevisuals.Stars.draw(context, 0.8f);
    }
}
