package org.kylebeep.legacyconnector.core;

import java.util.function.Function;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.horse.AbstractChestedHorse;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffers;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;

/**
 * Item stacks in the data of the game's own entities, for old mods that load one from a tag of the shape their version wrote ({@code id}, {@code Count},
 * {@code Damage}, {@code tag}): the cart's and the chested horse's {@code Items}, the frame's {@code Item}, the rocket, saddle, armour, a villager's
 * inventory and offers. The present game reads such an entry as one undamaged item, or as nothing. Hands and armour of mobs: {@link SavedLiving}.
 */
public final class OldStackTags {
    private static final String[] SINGLE = {"Item", "FireworksItem", "SaddleItem"};
    private static final String[] LISTS = {"Items", "Inventory", "EnderItems"};

    private OldStackTags() {}

    /** The stack of an entry in the present shape, or null when it is none: for the old versions' own readers, which mods hand entries of either shape. */
    public static ItemStack present(CompoundTag tag, java.util.function.Supplier<HolderLookup.Provider> registries) {
        CompoundTag given = OldPlayerTags.unchanged(tag);
        if (given != null) return ItemStack.parseOptional(registries.get(), given);
        if (tag.contains("Count") || !tag.contains("count") && !tag.contains("components")) return null;
        return ItemStack.parseOptional(registries.get(), tag);
    }

    /** The place of a donkey's {@code Items} entry in the old inventory, where the saddle and the armour had the first two; today's save counts the chest alone. */
    public static int chestSlot(CompoundTag entry) {
        return (entry.getByte("Slot") & 255) + (entry.contains("count") && !entry.contains("Count") ? 2 : 0);
    }

    /**
     * A stack the layer wrote for a mod of ANOTHER version than the reader's, which would find one item, none, or not all of it: read by the writer's own
     * reader. The writers leave their marks: 1.7.10 the item's name under a key of the layer's beside the number, 1.12.2 the components its form has no
     * place for, 1.13 to 1.20.1 today's keys beside {@code Count}. Null when the entry has no such mark or is the reader's own.
     *
     * @param own the reader's version: 1.7.10, 1.12.2, 1.20.1, or empty for the present game
     */
    public static ItemStack foreign(CompoundTag tag, String own) {
        if (!tag.contains("Count", Tag.TAG_ANY_NUMERIC) || OldPlayerTags.given(tag)) return null;
        if (tag.contains("mcc:item", Tag.TAG_STRING)) {
            if (own.equals("1.7.10")) return null;
            var read = org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.readLegacyNBT(new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound(tag.copy()));
            return read == null ? null : read.mcc$modern();
        }
        // beside the tag for a mod's item, in it for one of the game's; with a number for a name it is what a mod of 1.7.10 wrote itself
        boolean marked = tag.contains(Stacks1122.COMPONENTS) || tag.contains("id", Tag.TAG_STRING) && tag.getCompound("tag").contains(Stacks1122.COMPONENTS);
        if (tag.contains("Damage")) return !own.equals("1.12.2") && marked ? of1122(tag) : null;
        if (own.equals("1.20.1") || !tag.contains("count") && !tag.contains("components")) return null;
        return org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt.of(tag);
    }

    /** A stack in 1.12.2's form ({@code Damage} beside the name) as its mods read it. */
    static ItemStack of1122(CompoundTag tag) {
        return Stacks1122.toModern(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound(tag.copy())));
    }

    /**
     * The data as the present game reads it: the tag itself when no stack in it is old, else a copy with those converted. {@code stack} and
     * {@code offers} are the readers of the mod's version.
     */
    public static CompoundTag present(Entity entity, CompoundTag tag, Function<CompoundTag, ItemStack> stack, Function<CompoundTag, MerchantOffers> offers) {
        tag = OldHangings.present(entity, tag);
        CompoundTag out = tag;
        var registries = entity.registryAccess();
        for (String key : SINGLE) {
            if (!(tag.get(key) instanceof CompoundTag old) || !SavedLiving.older(old)) continue;
            out = shallow(out, tag);
            put(out, key, OldPlayerTags.present(old, stack, () -> registries));
        }
        if (entity instanceof AbstractHorse && !tag.contains("body_armor_item")) {
            for (String key : new String[] {"ArmorItem", "DecorItem"}) {
                if (!(tag.get(key) instanceof CompoundTag old) || !SavedLiving.older(old)) continue;
                out = shallow(out, tag);
                put(out, "body_armor_item", OldPlayerTags.present(old, stack, () -> registries));
                out.putFloat("body_armor_drop_chance", 2.0F); // always dropped, as the game's own upgrade writes it
            }
        }
        for (String key : LISTS) {
            // the saddle and the armour had the first two numbers up to 1.20.4
            ListTag made = list(tag.get(key), entity instanceof AbstractChestedHorse && key.equals("Items") ? 2 : 0, stack, registries);
            if (made != null) (out = shallow(out, tag)).put(key, made);
        }
        if (tag.get("Offers") instanceof CompoundTag old && oldOffers(old)) {
            var now = MerchantOffers.CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), offers.apply(old)).result();
            out = shallow(out, tag);
            if (now.isPresent()) out.put("Offers", now.get()); else out.remove("Offers");
        }
        return out;
    }

    /**
     * An entry of a player's file as mods read it (the old keys beside the present ones), in the present form with what the mod changed and with the
     * components the old form has no word for; any other entry as it is; null when it holds nothing.
     */
    public static CompoundTag handedOut(CompoundTag entry, Function<CompoundTag, ItemStack> stack, java.util.function.Supplier<HolderLookup.Provider> registries) {
        return OldPlayerTags.given(entry) ? OldPlayerTags.present(entry, stack, registries) : entry;
    }

    private static ListTag list(Tag value, int first, Function<CompoundTag, ItemStack> stack, HolderLookup.Provider registries) {
        if (!(value instanceof ListTag old)) return null;
        ListTag out = null;
        for (int i = 0; i < old.size(); i++) {
            if (!(old.get(i) instanceof CompoundTag entry) || !SavedLiving.older(entry)) {
                if (out != null) out.add(old.get(i));
                continue;
            }
            if (out == null) {
                out = new ListTag();
                for (int j = 0; j < i; j++) out.add(old.get(j));
            }
            var made = OldPlayerTags.present(entry, stack, () -> registries);
            int slot = (entry.getByte("Slot") & 255) - first;
            if (made == null || slot < 0) continue;
            if (entry.contains("Slot")) {
                if (made == entry) made = entry.copy(); // the mod's own tag
                made.putByte("Slot", (byte) slot);
            }
            out.add(made);
        }
        return out;
    }

    private static boolean oldOffers(CompoundTag offers) {
        for (Tag t : offers.getList("Recipes", Tag.TAG_COMPOUND)) {
            if (SavedLiving.older(((CompoundTag) t).getCompound("buy")) || SavedLiving.older(((CompoundTag) t).getCompound("sell"))) return true;
        }
        return false;
    }

    private static void put(CompoundTag out, String key, CompoundTag stack) {
        if (stack == null) out.remove(key); else out.put(key, stack);
    }

    private static CompoundTag shallow(CompoundTag out, CompoundTag tag) {
        if (out != tag) return out;
        CompoundTag copy = new CompoundTag();
        for (String key : tag.getAllKeys()) copy.put(key, tag.get(key));
        return copy;
    }
}
