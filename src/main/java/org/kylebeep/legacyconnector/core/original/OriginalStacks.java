package org.kylebeep.legacyconnector.core.original;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.slf4j.LoggerFactory;

/**
 * The mods' item stacks of an original world, in the places the game's own data is upgraded (containers, players, entities). The upgrade turns a
 * numbered mod item into air and reshapes what it keeps, so before it each mod stack is wrapped, whole, in a stand-in the upgrade only carries along;
 * afterwards the stand-in becomes the hosted stack. Stacks in the mods' own data are not touched: their code reads them as it wrote them.
 */
public final class OriginalStacks {
    static final String STAND_IN = "legacyconnector:original_item";
    /** Beside the old stack in a stand-in's data: its item's name, for {@link MissingModItem}. */
    static final String NAME = "lc_name";
    private static final String ORIGINAL = "lc_original";

    private OriginalStacks() {}

    /** Wraps every mod stack below {@code tag}, in place; returns how many. */
    static int wrap(Tag tag, OriginalIds ids) {
        int found = 0;
        if (tag instanceof ListTag list) {
            for (Tag entry : list) found += wrap(entry, ids);
        } else if (tag instanceof CompoundTag c) {
            String name = modName(c, ids);
            if (name != null) {
                CompoundTag whole = c.copy();
                whole.remove("Slot");
                for (String key : List.copyOf(c.getAllKeys())) if (!key.equals("Slot")) c.remove(key);
                c.putString("id", STAND_IN);
                c.putByte("Count", (byte) 1);
                CompoundTag held = new CompoundTag();
                held.put(ORIGINAL, whole);
                held.putString(NAME, name);
                c.put("tag", held);
                return 1;
            }
            for (String key : c.getAllKeys()) found += wrap(c.get(key), ids);
        }
        return found;
    }

    /** The mod item a compound is a saved stack of, or null. */
    private static String modName(CompoundTag c, OriginalIds ids) {
        if (!c.contains("id") || !c.contains("Count", Tag.TAG_ANY_NUMERIC) || !c.contains("Damage", Tag.TAG_ANY_NUMERIC)) return null;
        String name = c.contains("id", Tag.TAG_ANY_NUMERIC) ? ids.items().get(c.getInt("id"))
                : c.contains("id", Tag.TAG_STRING) ? c.getString("id") : null;
        return OriginalIds.ofMod(name) && !name.equals(STAND_IN) ? name : null;
    }

    /**
     * Turns the stand-ins below {@code tag}, upgraded by now, into the hosted stacks, in place. Returns the originals nobody here hosts; their stand-ins
     * stay where they are.
     */
    static List<CompoundTag> unwrap(Tag tag, OriginalIds ids, Function<CompoundTag, CompoundTag> host) {
        List<CompoundTag> unplaced = new ArrayList<>();
        unwrap(tag, ids, host, unplaced);
        return unplaced;
    }

    private static void unwrap(Tag tag, OriginalIds ids, Function<CompoundTag, CompoundTag> host, List<CompoundTag> unplaced) {
        if (tag instanceof ListTag list) {
            for (Tag entry : list) unwrap(entry, ids, host, unplaced);
            return;
        }
        if (!(tag instanceof CompoundTag c)) return;
        if (!c.getString("id").equals(STAND_IN)) {
            for (String key : c.getAllKeys()) unwrap(c.get(key), ids, host, unplaced);
            return;
        }
        CompoundTag custom = c.getCompound("components").getCompound("minecraft:custom_data");
        CompoundTag original = (custom.contains(ORIGINAL) ? custom : c.getCompound("tag")).getCompound(ORIGINAL);
        if (original.isEmpty()) return;
        CompoundTag hosted = host.apply(original);
        if (hosted == null) {
            unplaced.add(original);
            return;
        }
        Tag slot = c.get("Slot");
        for (String key : List.copyOf(c.getAllKeys())) c.remove(key);
        for (String key : hosted.getAllKeys()) c.put(key, hosted.get(key));
        if (slot != null) c.put("Slot", slot);
    }

    /**
     * A stack saved inside another one's data, as the game saves it now: a mod's item hosted, or held by a stand-in when nobody here has it, so that it is
     * there again once its mod is. Null when it is no mod's stack.
     */
    public static CompoundTag inside(CompoundTag original, HolderLookup.Provider registries) {
        OriginalIds ids = OriginalIds.current();
        String name = ids == null ? null : modName(original, ids);
        if (name == null) return null;
        CompoundTag hosted = host(original, ids, registries);
        if (hosted != null) return hosted;
        CompoundTag held = new CompoundTag();
        held.put(ORIGINAL, original.copy());
        held.putString(NAME, name);
        CompoundTag components = new CompoundTag(), out = new CompoundTag();
        components.put("minecraft:custom_data", held);
        out.putString("id", STAND_IN);
        out.putInt("count", 1);
        out.put("components", components);
        return out;
    }

    /** The hosted stack of an original one, from the first platform that has its item. */
    static CompoundTag host(CompoundTag original, OriginalIds ids, HolderLookup.Provider registries) {
        String name = modName(original, ids);
        if (name == null) return null;
        for (OriginalLane lane : OriginalChunks.lanes()) {
            try {
                CompoundTag hosted = lane.item(name, original, registries);
                if (hosted != null) return hosted;
            } catch (RuntimeException | LinkageError e) {
                LoggerFactory.getLogger("LegacyConnector/OriginalWorld").warn("The item {} of the original world cannot be made", name, e);
            }
        }
        return null;
    }
}
