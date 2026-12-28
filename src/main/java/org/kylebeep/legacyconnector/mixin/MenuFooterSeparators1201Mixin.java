package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MenuBackgrounds1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The footer line of {@link MenuSeparators1201Mixin}: above the world creation footer and below lists shown while no world is loaded. */
@Mixin({AbstractSelectionList.class, CreateWorldScreen.class})
public abstract class MenuFooterSeparators1201Mixin {
    @ModifyExpressionValue(method = {"render", "renderListSeparators"},
            at = @At(value = "FIELD", target = "Lnet/minecraft/client/gui/screens/Screen;FOOTER_SEPARATOR:Lnet/minecraft/resources/Identifier;"), require = 0)
    private Identifier legacyconnector$footerSeparator(Identifier vanilla) {
        return MenuBackgrounds1201.footerSeparatorOr(vanilla);
    }
}
