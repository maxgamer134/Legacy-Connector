package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.List;
import java.util.Set;
import java.util.function.UnaryOperator;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.kylebeep.legacyconnector.core.SavedCounts;
import org.kylebeep.legacyconnector.core.inventory.BigStacks;

/**
 * The items in the saved data of the game's block entities and entities, for mods up to 1.20.1. They were {@code id}, {@code Count} and {@code tag} there; the
 * game now writes {@code id}, {@code count} and {@code components}, so a mod that asked a chest for its data and read or changed {@code Items[0].Count} found
 * nothing. A mod gets the old keys beside today's ({@link #shown}); what it hands back is read by the old keys where it changed them, and the game gets it in
 * its own form ({@link #present}). {@link ItemStackNbt} knows both forms of one stack.
 *
 * <p>The data of a block entity or an entity is no stack itself, though its {@code id} is often an item's too, and it may well have a {@code Count} of its own.
 * Inside it only what has nothing but the keys of a stack is taken for one. A mod's own entry can still look the same: it keeps every key and value it has,
 * and a changed {@code count} counts as much as a changed {@code Count}.</p>
 */
public final class OldItemKeys1201 {
    private OldItemKeys1201() {}

    /** The {@code count} an entry had when it was shown to a mod. */
    private static final String SHOWN = "legacyconnector:shown";
    /** What the game writes a stack with, and the slot a container puts beside it. */
    private static final Set<String> TODAY = Set.of("id", "count", "components", "Slot");
    private static final Set<String> EITHER = Set.of("id", "count", "components", "Slot", "Count", "tag", "ForgeCaps", ItemStackNbt.WRITTEN, SHOWN);
    /** Where the data of a whole entity or block entity stands inside other data: riders, spawners, bees, falling blocks, parrots on a shoulder, items. */
    private static final Set<String> WHOLE = Set.of("Passengers", "SpawnData", "Entity", "entity", "EntityData", "entity_data", "EntityTag", "TileEntityData",
            "BlockEntityTag", "ShoulderEntityLeft", "ShoulderEntityRight");

    /** Data the game has written, for a mod. The tag itself when no item is in it; it is never changed. */
    public static CompoundTag shown(CompoundTag tag) {
        return tag == null ? null : (CompoundTag) walk(tag, OldItemKeys1201::show, true);
    }

    /** The same in the tag of the caller, who may keep it instead of the answer. */
    private static CompoundTag showIn(CompoundTag tag) {
        CompoundTag shown = shown(tag);
        if (shown != tag) for (String key : shown.getAllKeys()) if (tag.get(key) != shown.get(key)) tag.put(key, shown.get(key));
        return tag;
    }

    /** Data of a mod (or of an old world, kept by one) for the game to read. The tag itself when no item is in it; it is never changed. */
    public static CompoundTag present(CompoundTag tag) {
        return tag == null ? null : (CompoundTag) walk(tag, OldItemKeys1201::read, true);
    }

    /** {@code whole}: the data of an entity or a block entity (or a list of them), which is no stack itself. */
    private static Tag walk(Tag tag, UnaryOperator<CompoundTag> entry, boolean whole) {
        if (tag instanceof CompoundTag c) {
            CompoundTag stack = whole ? null : entry.apply(c);
            if (stack != null) return stack;
            CompoundTag out = null;
            for (String key : c.getAllKeys()) {
                if (key.equals("components")) continue; // today's form is the game's own
                Tag was = c.get(key), now = walk(was, entry, WHOLE.contains(key));
                if (now == was) continue;
                if (out == null) {
                    out = new CompoundTag();
                    for (String k : c.getAllKeys()) out.put(k, c.get(k));
                }
                out.put(key, now);
            }
            return out == null ? c : out;
        }
        if (!(tag instanceof ListTag list) || list.getElementType() != Tag.TAG_COMPOUND && list.getElementType() != Tag.TAG_LIST) return tag;
        ListTag out = new ListTag();
        boolean changed = false;
        for (Tag was : list) {
            Tag now = walk(was, entry, whole);
            changed |= now != was;
            // a slot of the game's that a mod has emptied: its reader reports an entry without an item
            if (now != was && now instanceof CompoundTag c && !c.contains("id") && c.contains("Slot")) continue;
            out.add(now);
        }
        return changed ? out : list;
    }

    /** Nothing but a stack's keys, and an item in {@code id}. Air has nothing to translate. */
    private static boolean stack(CompoundTag tag, Set<String> keys) {
        if (!tag.contains("id", Tag.TAG_STRING) || !keys.containsAll(tag.getAllKeys())) return false;
        for (String key : new String[] {"tag", "components"}) if (tag.contains(key) && !tag.contains(key, Tag.TAG_COMPOUND)) return false;
        ResourceLocation id = ResourceLocation.tryParse(tag.getString("id"));
        return id != null && BuiltInRegistries.ITEM.containsKey(id) && BuiltInRegistries.ITEM.get(id) != Items.AIR;
    }

    /** A number of the game's own stacks. More than 99 only in a slot, and where stacks are that large: a mod's own entry may have any number. */
    private static boolean counts(CompoundTag tag) {
        return tag.get("count") instanceof IntTag n && n.getAsInt() >= 1 && (n.getAsInt() <= 99 || large(tag));
    }

    private static boolean large(CompoundTag tag) {
        return tag.contains("Slot", Tag.TAG_BYTE) && BigStacks.saved();
    }

    /** A stack as the game's codec writes it, with the old keys; null for anything else. */
    private static CompoundTag show(CompoundTag tag) {
        if (!counts(tag) || !stack(tag, TODAY)) return null;
        ItemStack stack = ItemStackNbt.of(tag);
        if (stack.isEmpty()) return null;
        CompoundTag out = ItemStackNbt.save(stack, tag.copy());
        out.putInt(SHOWN, tag.getInt("count"));
        return out;
    }

    /** A stack with old keys, with today's made from what they say now; null for anything else. */
    private static CompoundTag read(CompoundTag tag) {
        if (!stack(tag, EITHER)) return null;
        boolean shown = tag.contains(SHOWN, Tag.TAG_INT), counted = tag.get("Count") instanceof NumericTag n
                && (n.getAsLong() == n.getAsByte() || n.getAsLong() == n.getAsInt() && large(tag));
        if (!counted && (tag.contains("Count") || !shown && !tag.contains(ItemStackNbt.WRITTEN))) return null;
        CompoundTag said = tag;
        if (shown) {
            int was = tag.getInt(SHOWN);
            if (!counted) { // taken out: 1.20.1 read none
                said = tag.copy();
                said.putByte("Count", (byte) 0);
            } else if (tag.getInt("Count") == Math.min(was, Byte.MAX_VALUE) && !(tag.get("count") instanceof IntTag n && n.getAsInt() == was)) {
                // the mod's own number, by the name it always had
                if (!counts(tag)) return asItWas(tag);
                said = tag.copy();
                SavedCounts.write(said, tag.getInt("count"));
            }
        }
        ItemStack stack = ItemStackNbt.of(said);
        CompoundTag out = tag.copy();
        if (stack.isEmpty()) {
            if (shown) {
                for (String key : EITHER) if (!key.equals("Slot")) out.remove(key);
            } else if (!tag.contains("count") || tag.contains(ItemStackNbt.WRITTEN)) {
                out.putInt("count", 0); // the game's reader takes an entry without one for a single item
            }
            return out;
        }
        for (String key : new String[] {"count", "components", ItemStackNbt.WRITTEN, SHOWN}) out.remove(key);
        ItemStackNbt.save(stack, out);
        // without large stacks the game's reader takes no more than 99; a mod's reads the old key, which is another then
        if (!BigStacks.saved() && stack.getCount() > 99 && stack.getCount() <= Byte.MAX_VALUE) out.putInt("count", 99);
        return out;
    }

    /** Without what {@link #show} put beside it. */
    private static CompoundTag asItWas(CompoundTag tag) {
        CompoundTag out = tag.copy();
        out.remove("Count");
        out.remove(SHOWN);
        if (out.contains(ItemStackNbt.WRITTEN)) {
            out.remove(ItemStackNbt.WRITTEN);
            out.remove("tag");
        }
        return out;
    }

    // ------------------------------------------------------------------ entities

    /** {@code entity.saveWithoutId(tag)}. */
    public static CompoundTag saveWithoutId(Entity entity, CompoundTag tag) {
        return showIn(entity.saveWithoutId(tag));
    }

    /** {@code entity.save(tag)}. */
    public static boolean save(Entity entity, CompoundTag tag) {
        boolean saved = entity.save(tag);
        if (saved) showIn(tag);
        return saved;
    }

    /** {@code entity.saveAsPassenger(tag)}. */
    public static boolean saveAsPassenger(Entity entity, CompoundTag tag) {
        boolean saved = entity.saveAsPassenger(tag);
        if (saved) showIn(tag);
        return saved;
    }

    /** {@code entity.load(tag)}. */
    public static void load(Entity entity, CompoundTag tag) {
        entity.load(present(tag));
    }

    /** {@code EntityType.loadEntitiesRecursive(tags, level)}. */
    public static List<? extends Tag> presentAll(List<? extends Tag> tags) {
        return tags.stream().map(tag -> tag instanceof CompoundTag c ? present(c) : tag).toList();
    }
}
