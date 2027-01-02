package org.kylebeep.legacyconnector.v1_18_2.jei7;

import java.util.List;
import java.util.Optional;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.transfer.IRecipeTransferInfo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;

/** Added to an old {@code IRecipeTransferInfo}: it names its category by id and asks its slots of the menu alone. */
public interface Jei7TransferInfo extends IRecipeTransferInfo<AbstractContainerMenu, Object> {
    ResourceLocation getRecipeCategoryUid();

    boolean canHandle(AbstractContainerMenu menu);

    List<Slot> getRecipeSlots(AbstractContainerMenu menu);

    List<Slot> getInventorySlots(AbstractContainerMenu menu);

    default boolean requireCompleteSets() {
        return true;
    }

    @Override
    default Optional<MenuType<AbstractContainerMenu>> getMenuType() {
        return Optional.empty();
    }

    @Override
    @SuppressWarnings("unchecked")
    default RecipeType<Object> getRecipeType() {
        return (RecipeType<Object>) Jei7.type(getRecipeCategoryUid());
    }

    @Override
    default boolean canHandle(AbstractContainerMenu menu, Object recipe) {
        return canHandle(menu);
    }

    @Override
    default List<Slot> getRecipeSlots(AbstractContainerMenu menu, Object recipe) {
        return getRecipeSlots(menu);
    }

    @Override
    default List<Slot> getInventorySlots(AbstractContainerMenu menu, Object recipe) {
        return getInventorySlots(menu);
    }

    @Override
    default boolean requireCompleteSets(AbstractContainerMenu menu, Object recipe) {
        return requireCompleteSets();
    }
}
