package org.kylebeep.legacyconnector.mixin;

import net.minecraft.network.chat.contents.TranslatableContents;
import org.kylebeep.legacyconnector.core.LegacyPrintf;
import org.kylebeep.legacyconnector.core.OldMessageTexts;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Legacy translations use {@code String.format} conversions ({@code %d}, {@code %.2f}); the modern template parser only knows {@code %s}
 * and shows anything else raw ("Teleported to %.2f %.2f %.2f"). A template it would reject is rewritten first ({@link LegacyPrintf}); a
 * template it accepts is passed through untouched, so modern translations never change. Before that, the texts of old Forge mods get their
 * {@code {0}} filled as Forge did ({@link OldMessageTexts}).
 */
@Mixin(TranslatableContents.class)
public abstract class TranslatablePrintfMixin {
    @Shadow
    @Final
    private Object[] args;

    @Shadow
    @Final
    private String key;

    @ModifyVariable(method = "decomposeTemplate", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    private String legacyconnector$printf(String template) {
        return LegacyPrintf.rewrite(OldMessageTexts.fill(key, template, args), args);
    }
}
