package de.whitevisuals.mixin;

import de.whitevisuals.Loading;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ReconfiguringScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextWidget;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Server-Wechsel über einen Proxy (Lobby → Spiel): eigener Ladebildschirm, „Verbindung trennen“ bleibt */
@Mixin(ReconfiguringScreen.class)
abstract class LoadingReconfigureMixin extends Screen {
    private LoadingReconfigureMixin() {
        super(Text.empty());
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void whitevisuals$init(CallbackInfo info) {
        if (!Loading.handles(this)) return;
        for (var child : java.util.List.copyOf(children())) if (child instanceof TextWidget text) text.visible = false;
    }

    /** Ohne eigenes render im Spiel: hier ergänzt, zeichnet den Ladebildschirm und dann die Knöpfe */
    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        if (Loading.handles(this)) Loading.draw(context, width, height, getTitle(), -1);
        super.render(context, mouseX, mouseY, delta);
    }
}
