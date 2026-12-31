package org.kylebeep.legacyconnector.core;

import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A saved player as a mod reads the file: its items have the {@code Count}, {@code Damage} and {@code tag} of the mod's version beside what the present game
 * wrote. The file keeps the present form: written back, an entry the mod left alone is the present one again and one it changed or added is converted.
 */
public final class OldPlayerTags {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Players");
    /** In the player: the tag was handed out by {@link #give}. In an entry: the old keys as they were handed out, and the present item's id. */
    private static final String GIVEN = "LegacyConnectorGiven", ID = "LegacyConnectorId";
    private static final String[] LISTS = {"Inventory", "EnderItems"};

    private OldPlayerTags() {}

    /** How one version reads and writes an entry; {@code old} may answer null for an item the version cannot name. */
    public record Shape(Function<CompoundTag, CompoundTag> old, Function<CompoundTag, ItemStack> stack, Supplier<HolderLookup.Provider> registries) {}

    /**
     * A player as the present game saves it, or one since 1.20.5, whose items have the same form. A file of an older version that was not loaded since is none:
     * the game brings it up to date from the version it names, and what is in it has to stay of that version.
     */
    private static boolean player(CompoundTag tag) {
        if (!tag.contains("DataVersion", Tag.TAG_ANY_NUMERIC) || !tag.contains("playerGameType") || !tag.contains("Inventory", Tag.TAG_LIST)) return false;
        return tag.getInt("DataVersion") >= OriginalWorld.FIRST_WITH_COMPONENTS
                || any(tag, entry -> entry.contains("count") || entry.contains("components")); // brought up to date after it was read
    }

    private static boolean any(CompoundTag tag, Predicate<CompoundTag> asked) {
        for (String key : LISTS) {
            for (Tag t : tag.getList(key, Tag.TAG_COMPOUND)) if (asked.test((CompoundTag) t)) return true;
        }
        return false;
    }

    /** The tag for the mod: the same one when it is no saved player, else a copy. */
    public static CompoundTag give(CompoundTag tag, Shape shape) {
        if (tag == null || !player(tag) || tag.contains(GIVEN)) return tag;
        CompoundTag out = tag.copy();
        out.putBoolean(GIVEN, true);
        for (String key : LISTS) {
            for (Tag t : out.getList(key, Tag.TAG_COMPOUND)) {
                CompoundTag entry = (CompoundTag) t;
                if (entry.contains("Count") || !entry.contains("count") && !entry.contains("components")) continue;
                CompoundTag old;
                try {
                    old = shape.old().apply(entry);
                } catch (RuntimeException | LinkageError unknown) {
                    continue; // it stays as it is saved
                }
                if (old == null || !old.contains("id")) continue;
                CompoundTag given = old.copy();
                given.put(ID, entry.get("id"));
                for (String k : old.getAllKeys()) entry.put(k, old.get(k));
                entry.put(GIVEN, given);
            }
        }
        return out;
    }

    /**
     * The tag for the present game: the same one when it is no player or holds nothing of the old form, else a copy. Nothing in it stops the write: the mod
     * may have emptied the file already.
     */
    public static CompoundTag take(CompoundTag tag, Shape shape) {
        if (tag == null || !tag.contains(GIVEN) && !(player(tag) && any(tag, SavedLiving::older))) return tag;
        CompoundTag out = tag.copy();
        out.remove(GIVEN);
        for (String key : LISTS) {
            if (!(out.get(key) instanceof ListTag list)) continue;
            ListTag now = new ListTag();
            for (Tag t : list) {
                if (!(t instanceof CompoundTag entry)) continue;
                CompoundTag present = present(entry, shape.stack(), shape.registries());
                if (present != null) now.add(present);
            }
            out.put(key, now);
        }
        return out;
    }

    /** Whether {@link #give} handed this entry out: it has the old keys beside the present ones, wherever the mod has put it since. */
    static boolean given(CompoundTag entry) {
        return entry.contains(GIVEN, Tag.TAG_COMPOUND);
    }

    /** An entry as the present game reads it: the same one when it is not of the old form, null when it holds nothing. {@code stack} is the old reader. */
    static CompoundTag present(CompoundTag entry, Function<CompoundTag, ItemStack> stack, Supplier<HolderLookup.Provider> registries) {
        if (!SavedLiving.older(entry)) return entry;
        CompoundTag same = unchanged(entry);
        if (same != null) return same;
        CompoundTag given = given(entry) ? entry.getCompound(GIVEN) : null;
        boolean sameItem = given != null && Objects.equals(given.get("id"), entry.get("id"));
        try {
            return convert(entry, given, sameItem, stack, registries);
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("A saved item a mod changed cannot be written in the present form, it stays as it was: {}", entry, e);
            return sameItem ? handed(entry, given) : entry;
        }
    }

    private static CompoundTag convert(CompoundTag entry, CompoundTag given, boolean sameItem, Function<CompoundTag, ItemStack> stack,
            Supplier<HolderLookup.Provider> registries) {
        CompoundTag old = entry.copy();
        // another item than the one that was handed out: what the layer wrote beside its number names the old one
        if (given != null && !sameItem) for (String k : given.getAllKeys()) if (k.startsWith("mcc")) old.remove(k);
        for (String k : new String[] {GIVEN, "count", "components"}) old.remove(k);
        // more than the byte of the old form can say, and not changed by the mod
        int many = sameItem && entry.getInt("count") > Byte.MAX_VALUE && Objects.equals(given.get("Count"), entry.get("Count")) ? entry.getInt("count") : 0;
        if (many > 0) old.putByte("Count", (byte) 1);
        ItemStack read = stack.apply(old);
        if (read == null || read.isEmpty()) return null;
        CompoundTag out = save(read, registries.get());
        if (many > 0) out.putInt("count", many);
        if (sameItem && Objects.equals(given.get(ID), out.get("id"))) keepUnseen(entry.getCompound("components"), given, out, stack, registries);
        if (entry.contains("Slot")) out.put("Slot", entry.get("Slot"));
        return out;
    }

    /** The components the old form has no word for stay with an item the mod changed: it could neither see them nor mean to take them away. */
    private static void keepUnseen(CompoundTag had, CompoundTag given, CompoundTag out, Function<CompoundTag, ItemStack> stack, Supplier<HolderLookup.Provider> registries) {
        if (had.isEmpty()) return;
        CompoundTag handed = given.copy();
        handed.remove(ID);
        handed.putByte("Count", (byte) 1);
        ItemStack read = stack.apply(handed);
        if (read == null || read.isEmpty()) return;
        CompoundTag seen = save(read, registries.get()).getCompound("components"), now = out.getCompound("components");
        for (String key : had.getAllKeys()) {
            String opposite = key.startsWith("!") ? key.substring(1) : "!" + key; // a component taken away
            if (!seen.contains(key) && !now.contains(key) && !now.contains(opposite)) now.put(key, had.get(key).copy());
        }
        if (!now.isEmpty()) out.put("components", now);
    }

    /** The stack as the present game saves it, whatever its count: the old versions saved any, the present game's own codec stops at 99. */
    public static CompoundTag save(ItemStack stack, HolderLookup.Provider registries) {
        if (stack.getCount() <= Item.ABSOLUTE_MAX_STACK_SIZE) return (CompoundTag) stack.save(registries);
        CompoundTag out = (CompoundTag) stack.copyWithCount(1).save(registries);
        out.putInt("count", stack.getCount());
        return out;
    }

    /** The present form of an entry a mod was given and did not change; null for any other. */
    public static CompoundTag unchanged(CompoundTag entry) {
        if (!(entry.get(GIVEN) instanceof CompoundTag given)) return null;
        for (String k : new String[] {"id", "Count", "Damage", "tag", "ForgeCaps"}) if (!Objects.equals(given.get(k), entry.get(k))) return null;
        return handed(entry, given);
    }

    private static CompoundTag handed(CompoundTag entry, CompoundTag given) {
        CompoundTag out = entry.copy();
        for (String k : given.getAllKeys()) out.remove(k);
        for (String k : new String[] {"tag", "ForgeCaps", GIVEN}) out.remove(k);
        out.put("id", given.get(ID).copy());
        return out;
    }
}
