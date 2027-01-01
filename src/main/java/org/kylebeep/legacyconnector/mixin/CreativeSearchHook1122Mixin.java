package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.searchtree.SearchTree;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesPictures1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook site (generic, {@code CoremodSitesPictures1122.search}): a 1.12.2 coremod that puts its own word list in the place of {@code SuffixArray} is
 * asked by the search tab of the creative inventory too. A no-op without such a swap.
 */
@CoremodHook
@Mixin(CreativeModeInventoryScreen.class)
public abstract class CreativeSearchHook1122Mixin {
    @Shadow private static CreativeModeTab selectedTab;
    @Shadow private EditBox searchBox;

    @WrapOperation(method = "refreshSearchResults", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/searchtree/SearchTree;search(Ljava/lang/String;)Ljava/util/List;"),
            require = 0)
    private List<ItemStack> legacyconnector$coremodPictures1122Search(SearchTree<ItemStack> tree, String text, Operation<List<ItemStack>> original) {
        List<ItemStack> found = original.call(tree, text);
        return CoremodSitesPictures1122.searches() && CoremodSitesPictures1122.asks(selectedTab, searchBox.getValue()) ? CoremodSitesPictures1122.search(text, found) : found;
    }
}
