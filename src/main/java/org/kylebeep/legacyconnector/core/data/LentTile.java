package org.kylebeep.legacyconnector.core.data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** The data of a mod's tile entity that one of the game's own holds while the mod is not there. */
public final class LentTile {
    /**
     * What the game's tile entities count or find out by themselves, as 1.7.10 and 1.12.2 save it: a hopper counts on with nothing in it, a beacon looks at
     * its pyramid, a comparator at its neighbour. None of it can be taken out.
     */
    private static final Set<String> CLOCKS = Set.of("TransferCooldown", "BurnTime", "CookTime", "CookTimeTotal", "BrewTime", "Levels", "Delay", "OutputSignal", "Age",
            "SuccessCount", "LastOutput", "LastExecution", "powered", "conditionMet");

    /** Who and where it is, and the versions of the mods that wrote it (1.12.2). */
    private static final Set<String> PLACE = Set.of("id", "x", "y", "z", "ForgeDataVersion");

    /** What Minecraft and Forge save of a stack. */
    private static final Set<String> STACK = Set.of("Slot", "id", "Count", "Damage", "tag", "ForgeCaps");
    private static final String ITEMS = "Items";

    private LentTile() {}

    /** Whether the tile entity, saved as {@code now}, still has all it took over ({@code lent}) and nothing else, wherever it stands. */
    public static boolean untouched(CompoundTag now, CompoundTag lent) {
        return !lent.isEmpty() && held(now).equals(held(lent));
    }

    /**
     * The mod's data with what became of them meanwhile, the stacks that have no place in them, and the mod's entries of used slots that only the mod could
     * read.
     */
    public record Back(CompoundTag data, List<CompoundTag> left, List<CompoundTag> unread) {}

    /**
     * What goes back to the mod: {@code away}, its data, changed only where the game's tile entity, saved as {@code now}, is no longer as it was when it took
     * them over ({@code lent}). What the game's could not take over, a slot past its last one or a value it has no name for, nobody can have touched: it
     * stays. A stack put into a slot the mod's data have no stack for comes along beside them, as nothing says that the mod has that slot.
     *
     * <p>A used slot whose stack the mod saved with something of its own beside it is empty for the mod. What is in it now comes along beside the data: that
     * something may be the stack's real count, under any name and in any form, so it cannot stay with what is left; and some mods take a stack without it for
     * one of nothing (Inductive Logistics, QuantumStorage), so the rest cannot go back without it either.
     *
     * <p>Null when the two cannot be put together safely.
     */
    public static Back back(CompoundTag now, CompoundTag lent, CompoundTag away) {
        if (lent.isEmpty()) return null;
        if (untouched(now, lent)) return new Back(away.copy(), List.of(), List.of());
        CompoundTag out = away.copy();
        List<CompoundTag> left = new ArrayList<>(), unread = new ArrayList<>();
        Set<String> keys = new TreeSet<>(now.getAllKeys());
        keys.addAll(lent.getAllKeys());
        keys.removeAll(PLACE);
        for (String key : keys) {
            Tag is = now.get(key), was = lent.get(key);
            if (Objects.equals(is, was)) continue;
            if (key.equals(ITEMS)) {
                if (!stacks(is, was, out, left, unread)) return null;
            } else if (!out.contains(key)) {
                if (!CLOCKS.contains(key)) return null;
            } else if (was == null) {
                return null; // the mod has something there that the game's tile entity could not read
            } else if (is == null) {
                out.remove(key);
            } else {
                out.put(key, is.copy());
            }
        }
        return new Back(out, left, unread);
    }

    private static boolean stacks(Tag is, Tag was, CompoundTag out, List<CompoundTag> left, List<CompoundTag> unread) {
        Map<Byte, CompoundTag> now = bySlot(is), lent = bySlot(was);
        ListTag mods = out.get(ITEMS) instanceof ListTag list ? list : new ListTag();
        Set<Byte> slots = new TreeSet<>(now.keySet());
        slots.addAll(lent.keySet());
        List<Tag> taken = new ArrayList<>();
        for (byte slot : slots) {
            CompoundTag here = now.get(slot), before = lent.get(slot);
            if (Objects.equals(here, before)) continue;
            if (before == null) {
                left.add(here.copy());
                continue;
            }
            int at = shown(mods, slot);
            if (at < 0) return false;
            int more = unseen(mods.getCompound(at), before);
            if (more < 0) return false;
            if (more(mods.getCompound(at), before)) {
                CompoundTag whole = mods.getCompound(at);
                if (true) return false;
                unread.add(whole);
                taken.add(whole);
                if (more > 0) left.add(part(whole, more));
                if (here != null) left.add(here.copy());
            } else if (more > 0) { // the mod had more than the game's tile entity can count: that part nobody could take
                boolean same = here != null && kind(here).equals(kind(before));
                count(mods.getCompound(at), more + (same ? here.getInt("Count") : 0));
                if (here != null && !same) left.add(here.copy());
            } else if (here == null) {
                taken.add(mods.get(at));
            } else {
                CompoundTag changed = here.copy();
                changed.put("Slot", mods.getCompound(at).get("Slot").copy());
                mods.set(at, changed);
            }
        }
        mods.removeIf(stack -> taken.stream().anyMatch(t -> t == stack));
        return true;
    }

    /** How many of the mod's stack the game's tile entity did not have: it reads the count as a byte, 44 of 300. */
    private static int unseen(CompoundTag mods, CompoundTag shown) {
        int seen = Math.max(0, shown.getInt("Count"));
        return mods.contains("Count", Tag.TAG_ANY_NUMERIC) ? mods.getInt("Count") - seen : 0;
    }

    /**
     * Whether the mod saved something of its own with the stack that the game's tile entity did not take over ({@code shown}, null when it has no such stack):
     * the real count of a large one, say. What it means only the mod knows.
     */
    private static boolean more(CompoundTag mods, CompoundTag shown) {
        for (String key : mods.getAllKeys()) {
            if (key.startsWith("mcc") || (shown == null ? STACK.contains(key) : shown.contains(key))) continue; // "mcc": written by this layer
            if (!(mods.get(key) instanceof CompoundTag tag && tag.isEmpty())) return true;
        }
        return false;
    }

    static CompoundTag part(CompoundTag stack, int count) {
        CompoundTag out = stack.copy();
        count(out, count);
        return out;
    }

    private static CompoundTag kind(CompoundTag stack) {
        CompoundTag out = stack.copy();
        out.remove("Count");
        return out;
    }

    /** As wide as the mod wrote it. */
    private static void count(CompoundTag stack, int count) {
        if (stack.contains("Count", Tag.TAG_BYTE) && count <= Byte.MAX_VALUE) stack.putByte("Count", (byte) count);
        else if (stack.contains("Count", Tag.TAG_SHORT) && count <= Short.MAX_VALUE) stack.putShort("Count", (short) count);
        else stack.putInt("Count", count);
    }

    private static Map<Byte, CompoundTag> bySlot(Tag stacks) {
        Map<Byte, CompoundTag> out = new LinkedHashMap<>();
        if (stacks instanceof ListTag list) for (Tag stack : list) if (stack instanceof CompoundTag tag) out.put(tag.getByte("Slot"), tag);
        return out;
    }

    /** The stack of the mod's list that the game's tile entity read into this slot: the last one, and it reads the slot as a byte. -1 for none. */
    private static int shown(ListTag mods, byte slot) {
        for (int i = mods.size() - 1; i >= 0; i--) if (mods.get(i) instanceof CompoundTag tag && tag.contains("Slot", Tag.TAG_ANY_NUMERIC) && tag.getByte("Slot") == slot) return i;
        return -1;
    }

    /** What of the mod's data the game's tile entity never showed, for when the block goes before the mod is back. */
    public record Hidden(List<CompoundTag> stacks, CompoundTag rest) {}

    /**
     * The stacks of the usual list that lie in no slot of the game's tile entity, or the part of one that it did not show; and all other data it did not take over,
     * which only the mod can read. A stack with something of the mod's own beside it is among those too.
     */
    public static Hidden hidden(CompoundTag away, CompoundTag lent) {
        List<CompoundTag> stacks = new ArrayList<>();
        CompoundTag rest = away.copy();
        lent.getAllKeys().forEach(rest::remove);
        CLOCKS.forEach(rest::remove);
        PLACE.forEach(rest::remove);
        if (away.get(ITEMS) instanceof ListTag mods) {
            Map<Byte, CompoundTag> seen = bySlot(lent.get(ITEMS));
            ListTag unread = new ListTag();
            for (int i = 0; i < mods.size(); i++) {
                if (!(mods.get(i) instanceof CompoundTag stack)) continue;
                CompoundTag shown = shown(mods, stack.getByte("Slot")) == i ? seen.get(stack.getByte("Slot")) : null;
                boolean counted = stack.contains("Count", Tag.TAG_ANY_NUMERIC);
                int more = shown != null ? unseen(stack, shown) : counted ? stack.getInt("Count") : 1;
                if (more > 0) stacks.add(counted ? part(stack, more) : stack.copy());
                if (more < 0 || more(stack, shown)) unread.add(stack.copy());
            }
            if (unread.isEmpty()) rest.remove(ITEMS);
            else rest.put(ITEMS, unread);
        }
        return new Hidden(stacks, rest);
    }

    private static CompoundTag held(CompoundTag saved) {
        CompoundTag out = saved.copy();
        CLOCKS.forEach(out::remove);
        for (String at : new String[] {"x", "y", "z"}) out.remove(at);
        return out;
    }
}
