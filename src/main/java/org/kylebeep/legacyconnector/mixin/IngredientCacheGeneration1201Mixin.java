package org.kylebeep.legacyconnector.mixin;

import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.crafting.ICustomIngredient;
import org.kylebeep.legacyconnector.v1_20_1.migrate.IngredientGeneration;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MiddleCompat;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Forge 1.18-1.20.1 dropped every ingredient's cached item list when tags were updated ({@code Ingredient.invalidateAll}, checked by
 * {@code getItems()} and {@code getStackingIds()}); NeoForge 1.21.1 keeps the first list for good. Legacy code relied
 * on the refresh: a script mod answers a tag value's items from its own tag view while recipes load, an empty tag there gives an empty list, and
 * without the refresh that empty list stayed: the recipe could never match, and its reader refused the empty ingredient the server sent (the client was
 * disconnected). The layer's tag-update count ({@link MiddleCompat#invalidateAll}) is checked here as Forge did. A stale list is computed again on the spot:
 * a performance mod keeps the list in a field of its own and asks this one first.
 */
@Mixin(Ingredient.class)
public abstract class IngredientCacheGeneration1201Mixin {
    @Shadow
    public ItemStack[] itemStacks;
    @Shadow
    private IntList stackingIds;

    @Shadow
    @Final
    private Ingredient.Value[] values;
    @Shadow
    private ICustomIngredient customIngredient;
    /** The tag-update count the caches were filled under, or the ingredient was made under. */
    @Unique
    private int legacyconnector$generation = IngredientGeneration.now();

    @Inject(method = {"getItems", "getStackingIds"}, at = @At("HEAD"))
    private void legacyconnector$dropStaleCaches(CallbackInfoReturnable<?> cir) {
        int now = IngredientGeneration.now();
        if (legacyconnector$generation == now) return;
        legacyconnector$generation = now;
        stackingIds = null;
        itemStacks = null;
        // a mod's subclass fills the list in its own getItems
        if (customIngredient == null && (Object) this.getClass() == Ingredient.class) itemStacks = IngredientGeneration.stacks(values);
    }
}
