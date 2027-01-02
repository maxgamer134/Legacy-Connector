package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.DefaultedRegistry;
import net.minecraft.core.Holder;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import org.kylebeep.legacyconnector.v1_20_1.migrate.PendingRecipeTags1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A tag ingredient asked for its items while recipes load sees the tags of that load ({@link PendingRecipeTags1201}). */
@Mixin(targets = "net.minecraft.world.item.crafting.Ingredient$TagValue")
public abstract class IngredientPendingTags1201Mixin {
    @WrapOperation(method = "getItems", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/DefaultedRegistry;getTagOrEmpty(Lnet/minecraft/tags/TagKey;)Ljava/lang/Iterable;"))
    private Iterable<Holder<Item>> legacyconnector$pendingTag(DefaultedRegistry<Item> registry, TagKey<Item> tag, Operation<Iterable<Holder<Item>>> original) {
        return PendingRecipeTags1201.members(tag, () -> original.call(registry, tag));
    }
}
