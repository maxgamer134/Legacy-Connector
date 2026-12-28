package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MenuBackgrounds1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The menu separators a 1.20.1 mod wrote into {@code CreateWorldScreen.HEADER_SEPERATOR} / {@code FOOTER_SEPERATOR} (a menu theme): 1.21.1 draws the same
 * lines from {@code Screen.HEADER_SEPARATOR} / {@code FOOTER_SEPARATOR}, under the tab bar, above the world creation footer and around lists shown while no
 * world is loaded; each of those reads takes the mod's texture ({@link MenuBackgrounds1201}). Nothing written: the game's own. This class: the header line
 * under the tab bar and above lists; {@link MenuFooterSeparators1201Mixin}: the footer line.
 */
@Mixin({TabNavigationBar.class, AbstractSelectionList.class})
public abstract class MenuSeparators1201Mixin {
    @ModifyExpressionValue(method = {"render", "renderListSeparators"},
            at = @At(value = "FIELD", target = "Lnet/minecraft/client/gui/screens/Screen;HEADER_SEPARATOR:Lnet/minecraft/resources/Identifier;"), require = 0)
    private Identifier legacyconnector$headerSeparator(Identifier vanilla) {
        return MenuBackgrounds1201.headerSeparatorOr(vanilla);
    }

}
