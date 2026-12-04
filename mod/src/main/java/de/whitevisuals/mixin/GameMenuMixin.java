package de.whitevisuals.mixin;

import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pause-Menü: „Neu verbinden“ direkt unter „Verbindung trennen“ */
@Mixin(GameMenuScreen.class)
abstract class GameMenuMixin extends Screen {
    @Shadow private ButtonWidget exitButton;

    private GameMenuMixin() {
        super(Text.empty());
    }

    @Inject(method = "initWidgets", at = @At("TAIL"))
    private void whitevisuals$reconnect(CallbackInfo info) {
        if (exitButton == null || client == null) return;
        ServerInfo server = client.getCurrentServerEntry();
        // Nur bei echten Servern; Einzelspieler und Realms haben kein festes Ziel
        boolean target = server != null && !client.isInSingleplayer() && !server.isRealm() && ServerAddress.isValid(server.address);
        ButtonWidget button = ButtonWidget.builder(Text.translatable("whitevisuals.reconnect"), press -> {
            ServerInfo again = client.getCurrentServerEntry();
            if (again == null) return;
            client.disconnect(Text.translatable("whitevisuals.reconnect.status"));
            // Scheitert die Verbindung, zeigt ConnectScreen den Fehler und führt zur Serverliste zurück
            ConnectScreen.connect(new MultiplayerScreen(new TitleScreen()), client, ServerAddress.parse(again.address), again, false, null);
        }).dimensions(exitButton.getX(), exitButton.getY() + exitButton.getHeight() + 4, exitButton.getWidth(), exitButton.getHeight()).build();
        button.active = target;
        if (!target) button.setTooltip(Tooltip.of(Text.translatable("whitevisuals.reconnect.none")));
        addDrawableChild(button);
    }
}
