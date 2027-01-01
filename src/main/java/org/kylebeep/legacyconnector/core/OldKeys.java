package org.kylebeep.legacyconnector.core;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.function.UnaryOperator;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * What only the old game wrote about an entity, beside what the present game wrote about the same things: a mod finds the health, equipment and effects
 * where its game had them. Read back, an old key counts only where a mod changed it: the present one says more (a stack's components).
 */
public final class OldKeys {
    private static final String WRITTEN = "LegacyConnectorOld", KEPT = "LegacyConnectorKept";
    /** Beside the written keys, only when some effect has no old number: the place of each old entry among the present ones. */
    private static final String PLACES = "LegacyConnectorPlaces";
    /** What every mob of the old game saved. */
    private static final Set<String> OF_ALL = Set.of("HealF", "Health", "HurtTime", "DeathTime", "AttackTime", "AbsorptionAmount", "Attributes", "ActiveEffects",
            "CanPickUpLoot", "PersistenceRequired", "Equipment", "DropChances", "CustomName", "CustomNameVisible", "Leashed", "Leash");

    /**
     * What the mob that reads the tag has in its main hand (as saved) and that item's drop chance: both share a present list with the off hand's. Each is
     * asked for only where the tag lacks it, as a stack too large to save throws.
     */
    public interface Held {
        CompoundTag item();

        float chance();
    }

    private OldKeys() {}

    /** Adds the keys of {@code old} that {@code tag} does not have. {@code places}: where each old effect is in the present list, null when the lists are alike. */
    public static void add(CompoundTag tag, CompoundTag old, int[] places) {
        CompoundTag written = new CompoundTag();
        for (String key : old.getAllKeys()) {
            if (tag.contains(key)) continue;
            tag.put(key, old.get(key));
            written.put(key, old.get(key).copy());
        }
        if (places != null) written.putIntArray(PLACES, places);
        tag.put(WRITTEN, written);
    }

    /** Before another save into the same tag. */
    public static void forget(CompoundTag tag) {
        if (!(tag.get(WRITTEN) instanceof CompoundTag written)) return;
        for (String key : written.getAllKeys()) tag.remove(key);
        tag.remove(WRITTEN);
    }

    /**
     * The tag for a reader of both forms; the same one when {@link #add} did not write it. In the old game only the old keys counted, so what a mod changed
     * in them, added or took away goes, one by one, before the present form of the same thing. {@code attribute}: the present id of an old attribute's
     * name, null for one the present game does not have. {@code held}: of the mob that is there already and reads the tag, null for one still to be
     * made. The old game left alone what the tag did not name.
     */
    public static CompoundTag present(CompoundTag tag, UnaryOperator<String> attribute, Held held) {
        if (!(tag.get(WRITTEN) instanceof CompoundTag written)) return tag;
        CompoundTag out = new CompoundTag();
        for (String key : tag.getAllKeys()) {
            // nothing of the present game says the attack time
            if (!key.equals(WRITTEN) && (key.equals("AttackTime") || !(written.contains(key) && same(written, tag, key)))) out.put(key, tag.get(key));
        }
        if (written.contains("CustomName") && out.contains("CustomName", Tag.TAG_STRING)) SavedName.plain(out);
        if (!same(written, tag, "Equipment")) equipment(out, written.getList("Equipment", Tag.TAG_COMPOUND), held);
        if (!same(written, tag, "DropChances")) {
            out.remove("ArmorDropChances");
            if (out.get("HandDropChances") instanceof ListTag now && now.size() > 1) {
                ListTag hands = new ListTag();
                hands.add(FloatTag.valueOf(held == null ? 0.085F : held.chance()));
                hands.add(now.get(1).copy());
                out.put("HandDropChances", hands);
            }
        }
        if (!same(written, tag, "ActiveEffects")) effects(out, written.getList("ActiveEffects", Tag.TAG_COMPOUND), written.contains(PLACES) ? written.getIntArray(PLACES) : null);
        if (!same(written, tag, "Leashed") || !same(written, tag, "Leash")) {
            out.remove("leash");
            for (String key : new String[] {"Leashed", "Leash"}) if (tag.contains(key)) out.put(key, tag.get(key));
        }
        boolean attributes = attributes(out, tag, written.getList("Attributes", Tag.TAG_COMPOUND), attribute);
        if (tag.contains("HealF", Tag.TAG_ANY_NUMERIC)) {
            out.putFloat("Health", tag.getFloat("HealF"));
            if (attributes) out.put("HealF", tag.get("HealF")); // once more when the greatest health is known
        }
        return out;
    }

    /**
     * For a mob without an entity of the game, which knows the old keys alone: {@code present}, made by {@link #present} from {@code tag}, gets back those of
     * its kind (a donkey's {@code Type}). Health, gear, effects and attributes it reads from the present ones, which say more.
     */
    public static void keepOwn(CompoundTag tag, CompoundTag present) {
        if (tag == present || !(tag.get(WRITTEN) instanceof CompoundTag written)) return;
        for (String key : written.getAllKeys()) {
            if (!key.equals(PLACES) && !OF_ALL.contains(key) && !present.contains(key) && same(written, tag, key)) present.put(key, written.get(key).copy());
        }
    }

    /** Whether a mod changed one of them, or there is something the present game does not read. */
    public static boolean changed(CompoundTag tag) {
        if (!(tag.get(WRITTEN) instanceof CompoundTag written)) return false;
        for (String key : written.getAllKeys()) if (!key.equals(PLACES) && !same(written, tag, key)) return true;
        return !same(written, tag, "ActiveEffects") || !same(written, tag, "Leash") || tag.getShort("AttackTime") != 0;
    }

    /** Whether the key is one {@link #add} wrote and nobody changed; without any of its keys, false. */
    public static boolean unchanged(CompoundTag tag, String key) {
        return tag.get(WRITTEN) instanceof CompoundTag written && written.contains(key) && same(written, tag, key);
    }

    private static boolean same(CompoundTag written, CompoundTag tag, String key) {
        return Objects.equals(written.get(key), tag.get(key));
    }

    /** Held, feet, legs, chest, head: a slot a mod left alone is marked in the old list and stays in the present ones; the others are empty there. */
    private static void equipment(CompoundTag out, ListTag written, Held held) {
        if (!out.contains("Equipment")) {
            // taken away as a whole: nothing says what is held or worn; the off hand shares its list with the main hand
            out.remove("ArmorItems");
            if (out.get("HandItems") instanceof ListTag saved && !saved.isEmpty()) {
                ListTag hands = saved.copy();
                hands.set(0, held == null ? new CompoundTag() : held.item());
                out.put("HandItems", hands);
            }
            return;
        }
        ListTag old = out.get("Equipment") instanceof ListTag list ? list : null, marked = new ListTag();
        ListTag hands = out.getList("HandItems", Tag.TAG_COMPOUND).copy(), armour = out.getList("ArmorItems", Tag.TAG_COMPOUND).copy();
        for (int slot = 0; slot < 5; slot++) {
            ListTag now = slot == 0 ? hands : armour;
            int at = slot == 0 ? 0 : slot - 1;
            boolean kept = old != null && at < now.size() && slot < written.size() && written.get(slot).equals(old.getCompound(slot));
            CompoundTag entry = new CompoundTag();
            if (kept) entry.putBoolean(KEPT, true);
            else if (old != null) entry = old.getCompound(slot);
            marked.add(entry);
            if (!kept && at < now.size()) now.set(at, new CompoundTag());
        }
        if (old != null) out.put("Equipment", marked);
        if (!hands.isEmpty()) out.put("HandItems", hands); // the off hand is the present game's
        if (!armour.isEmpty()) out.put("ArmorItems", armour);
    }

    /** Whether the entry of an {@code Equipment} list only says that the present lists have the slot. */
    public static boolean kept(CompoundTag entry) {
        return entry.getBoolean(KEPT);
    }

    /** Both lists were written in one order, so each effect a mod left alone keeps its present form, and so does one the old list could not name. */
    private static void effects(CompoundTag out, ListTag written, int[] places) {
        ListTag old = out.getList("ActiveEffects", Tag.TAG_COMPOUND), now = out.getList("active_effects", Tag.TAG_COMPOUND);
        ListTag changed = new ListTag(), kept = new ListTag();
        boolean pairs = places == null ? now.size() == written.size() : places.length == written.size();
        for (Tag effect : old) if (!pairs || !written.contains(effect)) changed.add(effect);
        if (pairs) {
            Set<Integer> gone = new HashSet<>();
            for (int i = 0; i < written.size(); i++) if (!old.contains(written.get(i))) gone.add(places == null ? i : places[i]);
            for (int i = 0; i < now.size(); i++) if (!gone.contains(i)) kept.add(now.get(i));
        }
        out.remove("ActiveEffects");
        out.remove("active_effects");
        if (!changed.isEmpty()) out.put("ActiveEffects", changed);
        if (!kept.isEmpty()) out.put("active_effects", kept);
    }

    /** False when nothing old is left to read or to take away. */
    private static boolean attributes(CompoundTag out, CompoundTag tag, ListTag written, UnaryOperator<String> id) {
        ListTag old = tag.getList("Attributes", Tag.TAG_COMPOUND), left = new ListTag(), now = new ListTag();
        Set<String> gone = new HashSet<>();
        for (Tag t : old) {
            String present = id.apply(((CompoundTag) t).getString("Name"));
            if (present != null && written.contains(t)) continue;
            left.add(t);
            if (present != null) gone.add(present);
        }
        for (Tag t : written) if (!old.contains(t)) gone.add(id.apply(((CompoundTag) t).getString("Name")));
        out.remove("Attributes");
        if (!left.isEmpty()) out.put("Attributes", left);
        if (!gone.isEmpty() && out.contains("attributes", Tag.TAG_LIST)) {
            for (Tag t : out.getList("attributes", Tag.TAG_COMPOUND)) if (!gone.contains(((CompoundTag) t).getString("id"))) now.add(t);
            out.put("attributes", now);
        }
        return !left.isEmpty() || !gone.isEmpty();
    }
}
