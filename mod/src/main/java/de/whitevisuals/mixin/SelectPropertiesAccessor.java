package de.whitevisuals.mixin;

import net.minecraft.client.render.item.property.select.SelectProperties;
import net.minecraft.client.render.item.property.select.SelectProperty;
import net.minecraft.util.Identifier;
import net.minecraft.util.dynamic.Codecs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Eigene Item-Modell-Eigenschaften anmelden (Schwert-Designs) */
@Mixin(SelectProperties.class)
public interface SelectPropertiesAccessor {
    @Accessor("ID_MAPPER")
    static Codecs.IdMapper<Identifier, SelectProperty.Type<?, ?>> whitevisuals$ids() {
        throw new AssertionError();
    }
}
