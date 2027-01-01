package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import org.jetbrains.annotations.Nullable;
import org.kylebeep.legacyconnector.core.UnregisteredItems;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Up to 1.20.1 a condition on items compared the item itself, so one never registered was simply another item. NeoForge compares holders by their key and
 * looks an item's fuel value up by it: without a key it throws, and the server stops as soon as such an item is in a player's inventory (every
 * "has this item" advancement asks). A redirect, so that nothing is made for each of the many questions about registered items ({@link UnregisteredItems}).
 */
@Mixin(Holder.Reference.class)
public abstract class HolderUnregisteredItemMixin {
    @Shadow @Nullable private ResourceKey<?> key;

    @Redirect(method = {"hashCode", "equals", "getData"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/core/Holder$Reference;key()Lnet/minecraft/resources/ResourceKey;"), require = 0)
    private ResourceKey<?> legacyconnector$ofItsOwn(Holder.Reference<?> self) {
        return key != null ? key : UnregisteredItems.comparedAs(self);
    }
}
