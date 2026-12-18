package org.kylepitcock.legacyconnector.mixin;

import java.util.function.Function;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The game font's glyph sets, for fonts that draw legacy text but measure and wrap like the game's. */
@Mixin(Font.class)
public interface FontAccess {
    @Accessor("fonts")
    Function<ResourceLocation, FontSet> legacyconnector$fonts();
}
