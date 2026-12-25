package de.whitevisuals.mixin;

import de.whitevisuals.MainMenu;
import de.whitevisuals.Visuals;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.client.gui.widget.TextWidget;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Pause-Menü im WhiteVisuals-Stil: eigene Knöpfe an denselben Stellen (gleiche Wirkung), Kopf mit Ort und Werten,
 * kühler Hintergrund. Dazu „Neu verbinden“ direkt unter „Verbindung trennen“.
 */
@Mixin(GameMenuScreen.class)
abstract class GameMenuMixin extends Screen {
    @Shadow private ButtonWidget exitButton;
    @Shadow @Final private boolean showMenu;

    private GameMenuMixin() {
        super(Text.empty());
    }

    @org.spongepowered.asm.mixin.Unique private ButtonWidget whitevisuals$reconnect;

    @Inject(method = "initWidgets", at = @At("TAIL"))
    private void whitevisuals$widgets(CallbackInfo info) {
        whitevisuals$reconnect = null;
        if (client == null || !showMenu) return;
        ButtonWidget reconnect = null;
        if (exitButton != null) {
            ServerInfo server = client.getCurrentServerEntry();
            // Nur bei echten Servern; Einzelspieler und Realms haben kein festes Ziel
            boolean target = server != null && !client.isInSingleplayer() && !server.isRealm() && ServerAddress.isValid(server.address);
            reconnect = ButtonWidget.builder(Text.translatable("whitevisuals.reconnect"), press -> {
                ServerInfo again = client.getCurrentServerEntry();
                if (again == null) return;
                client.disconnect(Text.translatable("whitevisuals.reconnect.status"));
                // Scheitert die Verbindung, zeigt ConnectScreen den Fehler und führt zur Serverliste zurück
                ConnectScreen.connect(new MultiplayerScreen(new TitleScreen()), client, ServerAddress.parse(again.address), again, false, null);
            }).dimensions(exitButton.getX(), exitButton.getY() + exitButton.getHeight() + 4, exitButton.getWidth(), exitButton.getHeight()).build();
            reconnect.active = target;
            if (!target) reconnect.setTooltip(Tooltip.of(Text.translatable("whitevisuals.reconnect.none")));
            addDrawableChild(reconnect);
        }
        whitevisuals$reconnect = reconnect;
        addDrawableChild(ButtonWidget.builder(Text.translatable("whitevisuals.accounts.title"), button ->
            client.setScreen(new de.whitevisuals.OfflineAccountsScreen((Screen) (Object) this)))
            .dimensions(width - 124, 8, 116, 18).build());
    }

    /** Nach init (dort kommt die Überschrift dazu): eigene Knöpfe statt der des Spiels, die Überschrift ersetzt der Kopf */
    @Inject(method = "init", at = @At("TAIL"))
    private void whitevisuals$restyle(CallbackInfo info) {
        if (client == null || !showMenu || !Visuals.mainMenu()) return;
        ButtonWidget reconnect = whitevisuals$reconnect;
        MainMenu.pauseOpened();
        for (Element child : java.util.List.copyOf(children())) {
            if (child instanceof TextWidget text) remove(text);
            else if (child instanceof ButtonWidget button) {
                PressableWidget styled = MainMenu.restyle(button);
                if (button == reconnect && !button.active) styled.setTooltip(Tooltip.of(Text.translatable("whitevisuals.reconnect.none")));
                remove(button);
                addDrawableChild(styled);
            }
        }
    }

    /** „Fehler melden“ und „Feedback geben“ führen zur WhiteVisuals-Website (Support) statt zu Mojang */
    @org.spongepowered.asm.mixin.injection.ModifyVariable(method = "createUrlButton", at = @At("HEAD"), argsOnly = true)
    private static java.net.URI whitevisuals$site(java.net.URI original) {
        return java.net.URI.create("https://leonp6048-arch.github.io/WhiteVisuals/#support");
    }

    @Inject(method = "renderBackground", at = @At("TAIL"))
    private void whitevisuals$background(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo info) {
        if (showMenu && Visuals.mainMenu()) MainMenu.pauseBackground(context, width, height);
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void whitevisuals$header(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo info) {
        if (!showMenu || !Visuals.mainMenu()) return;
        int top = height;
        for (Element child : children()) if (child instanceof ClickableWidget widget && widget.visible && widget.getY() > 30) top = Math.min(top, widget.getY());
        MainMenu.pauseHeader(context, width, top - 8);
    }
}
