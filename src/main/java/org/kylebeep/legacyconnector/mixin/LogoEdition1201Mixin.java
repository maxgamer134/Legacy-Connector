package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.gui.components.LogoRenderer;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MenuBackgrounds1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The line under the title logo is the picture a 1.14-1.19 mod put in place of the title screen's "Java Edition" ({@link MenuBackgrounds1201}). */
@Mixin(LogoRenderer.class)
public abstract class LogoEdition1201Mixin {
    @ModifyExpressionValue(method = "renderLogo(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IFI)V", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/gui/components/LogoRenderer;MINECRAFT_EDITION:Lnet/minecraft/resources/Identifier;"), require = 0)
    private Identifier legacyconnector$edition(Identifier vanilla) {
        Identifier swapped = MenuBackgrounds1201.writtenEdition();
        return swapped != null ? swapped : vanilla;
    }
}
