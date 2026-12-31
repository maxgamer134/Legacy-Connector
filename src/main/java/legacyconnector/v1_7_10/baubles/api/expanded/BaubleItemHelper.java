package legacyconnector.v1_7_10.baubles.api.expanded;

import java.util.List;
import legacyconnector.v1_7_10.baubles.api.BaublesApi;
import legacyconnector.v1_7_10.baubles.api.IBauble;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.PlayerCapabilities;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.StatCollector;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** Baubles Expanded's helpers for bauble items: the slot line of the tooltip and equipping by right click. */
public class BaubleItemHelper {
    /** With shift held a heading and the kinds of slots, one a line, else the hint to hold shift. Answers whether shift is held. */
    public static boolean addSlotInformation(List<String> tooltip, String[] types) {
        boolean shift = legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreen.isShiftKeyDown();
        mcc$slotLines(tooltip, legacyconnector.v1_7_10.baubles.common.BaublesConfig.getDisplayTypesWithUniversalOverrides(types), shift, StatCollector::translateToLocal);
        return shift;
    }

    /** The lines; {@code texts} answers the key itself for one it does not have (the library's own language files are not there without its jar). */
    public static void mcc$slotLines(List<String> tooltip, String[] types, boolean shift, java.util.function.UnaryOperator<String> texts) {
        if (!shift) {
            tooltip.add(text(texts, "tooltip.shiftprompt", "Hold \u00a7bSHIFT\u00a77 for more info."));
            return;
        }
        tooltip.add(text(texts, "tooltip.compatibleslots", "Equippable in the following slots:"));
        java.util.Set<String> kinds = new java.util.LinkedHashSet<>();
        if (types != null) for (String type : types) if (type != null && !type.isBlank()) kinds.add(type.trim());
        int left = kinds.size();
        for (String kind : kinds) tooltip.add(text(texts, "slot." + kind, "\u00a7a" + mcc$plainName(kind) + "\u00a77") + (--left > 0 ? "," : ""));
    }

    private static String text(java.util.function.UnaryOperator<String> texts, String key, String otherwise) {
        String text = texts.apply(key);
        return text == null || text.equals(key) ? otherwise : text;
    }

    /** A kind nobody has a text for: its name with a capital letter and spaces. */
    public static String mcc$plainName(String kind) {
        String words = kind.replace('_', ' ');
        return words.isEmpty() ? words : words.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + words.substring(1);
    }

    /** Puts the held bauble into the first free slot that takes it (server side) and returns the stack. */
    public static ItemStack onBaubleRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (world == null || world.isRemote || stack == null || !(stack.getItem() instanceof IBauble bauble)) return stack;
        IInventory baubles = BaublesApi.getBaubles(player);
        if (baubles == null) return stack;
        for (int i = 0; i < baubles.getSizeInventory(); i++) {
            if (baubles.getStackInSlot(i) == null && baubles.isItemValidForSlot(i, stack)) {
                baubles.setInventorySlotContents(i, stack.copy());
                if (!PlayerCapabilities.mcc$get$isCreativeMode(player.capabilities)) {
                    ItemStack.mcc$set$stackSize(stack, 0);
                    player.inventory.setInventorySlotContents(legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer.mcc$get$currentItem(player.inventory), null);
                }
                bauble.onEquipped(stack, player);
                break;
            }
        }
        return stack;
    }
}
