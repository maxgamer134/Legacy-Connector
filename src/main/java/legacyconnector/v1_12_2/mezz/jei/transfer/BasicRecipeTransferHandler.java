package legacyconnector.v1_12_2.mezz.jei.transfer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import legacyconnector.v1_12_2.mezz.jei.JustEnoughItems;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IGuiIngredient;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IRecipeLayout;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.transfer.IRecipeTransferError;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.transfer.IRecipeTransferInfo;
import legacyconnector.v1_12_2.mezz.jei.config.ServerInfo;
import legacyconnector.v1_12_2.mezz.jei.network.packets.PacketRecipeTransfer;
import legacyconnector.v1_12_2.mezz.jei.startup.StackHelper;
import legacyconnector.v1_12_2.mezz.jei.util.Log;
import legacyconnector.v1_12_2.mezz.jei.util.Translator;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.Container;
import legacyconnector.v1_12_2.net.minecraft.inventory.Slot;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;

/**
 * JEI 4's (1.12.2) handler for a container that only names its slots: says what is missing, or asks the server to move the items. The viewers fill
 * such a container themselves from {@link #info}; this is for the plugins that call or extend it.
 */
public class BasicRecipeTransferHandler<C extends Container> implements IRecipeTransferHandler<C> {
    private final StackHelper stackHelper;
    private final IRecipeTransferHandlerHelper handlerHelper;
    private final IRecipeTransferInfo<C> transferHelper;

    public BasicRecipeTransferHandler(StackHelper stackHelper, IRecipeTransferHandlerHelper handlerHelper, IRecipeTransferInfo<C> transferHelper) {
        this.stackHelper = stackHelper;
        this.handlerHelper = handlerHelper;
        this.transferHelper = transferHelper;
    }

    public IRecipeTransferInfo<C> info() {
        return transferHelper;
    }

    @Override
    public Class<C> getContainerClass() {
        return transferHelper.getContainerClass();
    }

    @Override
    public String getRecipeCategoryUid() {
        return transferHelper.getRecipeCategoryUid();
    }

    @Override
    public IRecipeTransferError transferRecipe(C container, IRecipeLayout recipeLayout, EntityPlayer player, boolean maxTransfer, boolean doTransfer) {
        if (!ServerInfo.isJeiOnServer()) return handlerHelper.createUserErrorWithTooltip(Translator.translateToLocal("jei.tooltip.error.recipe.transfer.no.server"));
        if (!transferHelper.canHandle(container)) return handlerHelper.createInternalError();
        var recipe = recipeLayout.getItemStacks().getGuiIngredients();
        return new Move<>(container, transferHelper, handlerHelper, stackHelper).run(recipe, recipe, player, maxTransfer, doTransfer, transferHelper.requireCompleteSets());
    }

    /** What this handler and the one of the player's own grid have in common. */
    record Move<C extends Container>(C container, IRecipeTransferInfo<C> info, IRecipeTransferHandlerHelper helper, StackHelper stacks) {
        /** {@code placed}: the ingredients as the slots of the container take them; {@code shown}: as the page has them, for marking what is missing. */
        IRecipeTransferError run(Map<Integer, ? extends IGuiIngredient<ItemStack>> placed, Map<Integer, ? extends IGuiIngredient<ItemStack>> shown, EntityPlayer player,
                boolean maxTransfer, boolean doTransfer, boolean completeSets) {
            Map<Integer, Slot> inventory = new TreeMap<>(), crafting = new TreeMap<>();
            for (Slot slot : info.getInventorySlots(container)) inventory.put(slot.slotNumber, slot);
            for (Slot slot : info.getRecipeSlots(container)) crafting.put(slot.slotNumber, slot);
            int inputs = 0;
            for (var ingredient : shown.values()) if (ingredient.isInput() && !ingredient.getAllIngredients().isEmpty()) inputs++;
            if (inputs > crafting.size()) {
                Log.get().error("Recipe Transfer helper {} does not work for container {}", info.getClass(), container.getClass());
                return helper.createInternalError();
            }
            int filled = 0, empty = 0;
            Map<Integer, ItemStack> available = new HashMap<>();
            for (Slot slot : crafting.values()) {
                ItemStack stack = slot.getStack();
                if (stack.isEmpty()) continue;
                if (!slot.canTakeStack(player)) {
                    Log.get().error("Recipe Transfer helper {} does not work for container {}. Player can't move item out of Crafting Slot number {}", info.getClass(),
                            container.getClass(), slot.slotNumber);
                    return helper.createInternalError();
                }
                filled++;
                available.put(slot.slotNumber, stack.copy());
            }
            for (Slot slot : inventory.values()) {
                ItemStack stack = slot.getStack();
                if (stack.isEmpty()) empty++;
                else available.put(slot.slotNumber, stack.copy());
            }
            if (filled - inputs > empty) return helper.createUserErrorWithTooltip(Translator.translateToLocal("jei.tooltip.error.recipe.transfer.inventory.full"));
            var found = stacks.getMatchingItems(available, placed);
            if (!found.missingItems.isEmpty()) {
                if (placed != shown) found = stacks.getMatchingItems(available, shown);
                return helper.createUserErrorForSlots(Translator.translateToLocal("jei.tooltip.error.recipe.transfer.missing"), found.missingItems);
            }
            List<Integer> craftingSlots = new ArrayList<>(crafting.keySet()), inventorySlots = new ArrayList<>(inventory.keySet());
            for (int input : found.matchingItems.keySet()) {
                int slot = input < craftingSlots.size() ? craftingSlots.get(input) : -1;
                if (slot < 0 || slot >= container.inventorySlots.size()) {
                    Log.get().error("Recipes Transfer Helper {} references slot {} outside of the inventory's size {}", info.getClass(), slot, container.inventorySlots.size());
                    return helper.createInternalError();
                }
            }
            if (doTransfer) JustEnoughItems.getProxy().sendPacketToServer(new PacketRecipeTransfer(found.matchingItems, craftingSlots, inventorySlots, maxTransfer, completeSets));
            return null;
        }
    }
}
