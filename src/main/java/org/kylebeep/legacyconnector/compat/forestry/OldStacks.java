package org.kylebeep.legacyconnector.compat.forestry;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import org.kylebeep.legacyconnector.compat.forestry.genetics.OldBees;
import org.kylebeep.legacyconnector.compat.forestry.genetics.OldTrees;
import org.kylebeep.legacyconnector.core.original.OriginalStacks;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge;

/**
 * Forestry 4's stacks of an original world as Forestry CE's. Where CE saves something differently it is carried over (a bag's contents, a bee); data this
 * does not know is not guessed at: the answer is null then, and the world keeps the old stack as it is.
 */
final class OldStacks {
    /** What the game itself kept in any stack's tag. */
    private static final Set<String> PLAIN = Set.of("ench", "display", "RepairCost", "Unbreakable", "AttributeModifiers");
    /** The most slots a bag of Forestry 4 had (the apiarist's and lepidopterist's; the others 45 and 15, which CE's have too). */
    private static final int NATURALIST = 125;
    /** Forestry 4's bees and the bee type they are. */
    private static final Map<String, String> BEES = Map.of("beeDroneGE", "DRONE", "beePrincessGE", "PRINCESS", "beeQueenGE", "QUEEN", "beeLarvaeGE", "LARVAE");

    /** Its saplings and pollen. */
    private static final Map<String, String> TREES = Map.of("sapling", "SAPLING", "pollenFertile", "POLLEN");

    private OldStacks() {}

    /** An individual's stack with what the game itself kept beside it: a name from an anvil. */
    private static ItemStack plainToo(ItemStack individual, CompoundTag tag) {
        CompoundTag plain = new CompoundTag();
        for (String key : PLAIN) if (tag.contains(key)) plain.put(key, tag.get(key).copy());
        if (individual == null || plain.isEmpty()) return individual;
        ItemStack out = tagged(new ItemStack(individual.getItem(), individual.getCount()), plain);
        out.applyComponents(individual.getComponentsPatch());
        return out;
    }

    static ItemBridge.OriginalForm form(String name, Item[] kinds) {
        if (name.endsWith("Bag") || name.endsWith("BagT2")) return (damage, count, tag, registries) -> bag(kinds[0], damage, count, tag, registries);
        String bee = BEES.get(name);
        if (bee != null) return (damage, count, tag, registries) -> plainToo(OldBees.stack(bee, count, tag), tag);
        String tree = TREES.get(name);
        if (tree != null) return (damage, count, tag, registries) -> plainToo(OldTrees.stack(tree, count, tag), tag);
        boolean board = name.equals("chipsets"); // the layout and circuits are saved alike in both
        return (damage, count, tag, registries) -> plain(kinds, damage, count, tag, board);
    }

    private static ItemStack plain(Item[] kinds, int damage, int count, CompoundTag tag, boolean anyTag) {
        if (tag.contains("UID") && tag.getCompound("Slots").isEmpty()) { // an analyser or imprinter that was opened, with nothing in it
            tag = tag.copy();
            tag.remove("UID");
            tag.remove("Slots");
        }
        if (!anyTag && !PLAIN.containsAll(tag.getAllKeys())) return null;
        Item item = kinds[0];
        ItemStack out;
        if (kinds.length == 1 && item != null && new ItemStack(item).isDamageableItem()) {
            out = new ItemStack(item, count);
            out.setDamageValue(Math.max(0, Math.min(damage, out.getMaxDamage() - 1)));
        } else {
            if (damage < 0 || damage >= kinds.length || kinds[damage] == null) return null;
            out = new ItemStack(kinds[damage], count);
        }
        return tagged(out, tag);
    }

    private static ItemStack tagged(ItemStack stack, CompoundTag tag) {
        if (tag.isEmpty()) return stack;
        var legacy = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack);
        legacy.setTagCompound(new NBTTagCompound(tag.copy()));
        return legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(legacy);
    }

    /**
     * A bag: Forestry 4 saved its contents under {@code Slots}, each by its slot's number in base 36 (before that as a list, {@code Items}), and its mode as
     * the damage; CE saves them as the game's own container contents, and the mode as the damage too.
     */
    static ItemStack bag(Item bag, int damage, int count, CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag rest = tag.copy();
        rest.remove("UID"); // made anew by CE
        rest.remove("Slots");
        rest.remove("Items");
        if (!PLAIN.containsAll(rest.getAllKeys())) return null;
        List<ItemStack> contents = new ArrayList<>();
        if (tag.contains("Slots", Tag.TAG_COMPOUND)) {
            CompoundTag slots = tag.getCompound("Slots");
            for (String key : slots.getAllKeys()) {
                int slot;
                try {
                    slot = Integer.parseInt(key, 36);
                } catch (NumberFormatException e) {
                    return null;
                }
                if (!put(contents, slot, slots.getCompound(key), registries)) return null;
            }
        } else if (tag.contains("Items", Tag.TAG_LIST)) {
            ListTag items = tag.getList("Items", Tag.TAG_COMPOUND);
            for (int i = 0; i < items.size(); i++) if (!put(contents, items.getCompound(i).getByte("Slot") & 0xFF, items.getCompound(i), registries)) return null;
        }
        ItemStack out = tagged(new ItemStack(bag, count), rest);
        if (damage > 0) out.set(DataComponents.DAMAGE, Math.min(damage, 3));
        if (!contents.isEmpty()) out.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(contents));
        return out;
    }

    private static boolean put(List<ItemStack> contents, int slot, CompoundTag saved, HolderLookup.Provider registries) {
        if (slot < 0 || slot >= NATURALIST) return false;
        ItemStack stack;
        CompoundTag mods = OriginalStacks.inside(saved, registries);
        if (mods != null) {
            stack = ItemStack.parseOptional(registries, mods);
        } else {
            var old = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.loadItemStackFromNBT(new NBTTagCompound(saved.copy()));
            if (old == null) return saved.getByte("Count") <= 0; // nothing was in it, or something nobody knows
            stack = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(old);
        }
        if (stack.isEmpty()) return false;
        while (contents.size() <= slot) contents.add(ItemStack.EMPTY);
        contents.set(slot, stack);
        return true;
    }
}
