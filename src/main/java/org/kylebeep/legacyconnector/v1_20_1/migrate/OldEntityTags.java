package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import org.kylebeep.legacyconnector.v1_15_2.migrate.AttributeNames1152;

/**
 * Entity data in the shape up to 1.20.4, as mods write it into code, JSON files, commands and structures (the data fixer leaves the mobs of mods alone):
 * {@code Attributes: [{Name, Base, Modifiers: [{UUID, Name, Amount, Operation}]}]} with the names of any version, {@code ActiveEffects: [{Id, ...}]}, and
 * held items and armour with a {@code tag}. 1.21.1 reads other keys, so such a mob had none of it.
 */
public final class OldEntityTags {
    /**
     * The height itself, which is newer than this shape; NeoForge's own old one was an addition too, and its data fixer drops it. Forge's addition is the layer's
     * attribute ({@link StepHeightAddition1201}, by its alias).
     */
    private static final Set<String> STEP_HEIGHT = Set.of("neoforge:step_height", "minecraft:generic.step_height");
    private static final String[] ITEMS = {"HandItems", "ArmorItems"};

    private OldEntityTags() {}

    /**
     * The data as the game reads it: the tag itself when nothing in it is old, else a copy with the present keys beside the old ones (a mod's entity may
     * read its own). An old list of attributes wins over a present one: only a mod can have put it there, after it saved another mob.
     */
    public static CompoundTag present(CompoundTag tag) {
        if (tag == null) return null;
        ListTag attributes = attributes(tag), effects = effects(tag);
        CompoundTag out = tag;
        if (attributes != null) (out = shallow(out, tag)).put("attributes", attributes);
        if (effects != null) (out = shallow(out, tag)).put("active_effects", effects);
        for (String key : ITEMS) {
            ListTag items = items(tag, key);
            if (items != null) (out = shallow(out, tag)).put(key, items);
        }
        return out;
    }

    private static CompoundTag shallow(CompoundTag out, CompoundTag tag) {
        if (out != tag) return out;
        CompoundTag copy = new CompoundTag();
        for (String key : tag.getAllKeys()) copy.put(key, tag.get(key));
        return copy;
    }

    private static ListTag attributes(CompoundTag tag) {
        if (!(tag.get("Attributes") instanceof ListTag old) || old.isEmpty()) return null;
        if (org.kylebeep.legacyconnector.core.OldKeys.unchanged(tag, "Attributes") && tag.contains("attributes", Tag.TAG_LIST)) return null; // written beside them, for mods to read
        ListTag out = new ListTag();
        for (Tag t : old) {
            if (!(t instanceof CompoundTag c)) return null;
            if (c.contains("id", Tag.TAG_STRING) && c.contains("base", Tag.TAG_ANY_NUMERIC)) { // AttributeMap.save() of now, under the old key
                out.add(c);
                continue;
            }
            if (!c.contains("Name", Tag.TAG_STRING)) return null; // a list of the mod's own
            String name = c.getString("Name");
            var attribute = STEP_HEIGHT.contains(name) ? null : AttributeNames1152.find(name);
            if (attribute == null) continue;
            CompoundTag made = new CompoundTag();
            made.putString("id", attribute.unwrapKey().orElseThrow().location().toString());
            made.putDouble("base", c.getDouble("Base"));
            ListTag modifiers = new ListTag();
            for (Tag m : c.getList("Modifiers", Tag.TAG_COMPOUND)) {
                CompoundTag modifier = (CompoundTag) m;
                java.util.UUID id = ItemTagKeys.uuid(modifier, "UUID");
                int operation = modifier.getInt("Operation");
                if (id == null || operation < 0 || operation > 2) continue;
                modifiers.add(new AttributeModifier(HolderCompat.modifierId(id), modifier.getDouble("Amount"), AttributeModifier.Operation.BY_ID.apply(operation)).save());
            }
            if (!modifiers.isEmpty()) made.put("modifiers", modifiers);
            out.add(made);
        }
        return out;
    }

    /** Also a list under the present key whose entries are numbered: the function converter renames the key only. */
    private static ListTag effects(CompoundTag tag) {
        boolean now = tag.contains("active_effects", Tag.TAG_LIST);
        ListTag old = tag.getList(now ? "active_effects" : "ActiveEffects", Tag.TAG_COMPOUND);
        boolean numbered = false;
        for (int i = 0; i < old.size() && !numbered; i++) numbered = numbered(old.getCompound(i));
        if (!numbered) return null;
        ListTag out = new ListTag();
        for (int i = 0; i < old.size(); i++) {
            CompoundTag c = old.getCompound(i);
            if (!numbered(c)) {
                out.add(c);
                continue;
            }
            CompoundTag plain = new CompoundTag();
            for (String key : c.getAllKeys()) {
                plain.put(switch (key) {
                    case "duration" -> "Duration";
                    case "amplifier" -> "Amplifier";
                    case "ambient" -> "Ambient";
                    case "show_particles" -> "ShowParticles";
                    case "show_icon" -> "ShowIcon";
                    default -> key;
                }, c.get(key));
            }
            var effect = ItemTagKeys.effect(plain, MigrateContext.provider());
            if (effect != null) out.add(effect.save());
        }
        return out;
    }

    private static boolean numbered(CompoundTag effect) {
        return !effect.contains("id") && effect.contains("Id", Tag.TAG_ANY_NUMERIC);
    }

    private static ListTag items(CompoundTag tag, String key) {
        if (!(tag.get(key) instanceof ListTag old)) return null;
        ListTag out = null;
        for (int i = 0; i < old.size(); i++) {
            // 1.12.2 and older had the damage beside the tag, and other keys in it: their own classes convert those
            if (!(old.get(i) instanceof CompoundTag c) || !c.contains("tag", Tag.TAG_COMPOUND) || c.contains("components") || c.contains("Damage")) continue;
            var stack = ItemStackNbt.of(c);
            if (stack.isEmpty()) continue;
            if (out == null) out = shallowList(old);
            out.set(i, stack.save(MigrateContext.provider()));
        }
        return out;
    }

    private static ListTag shallowList(ListTag old) {
        ListTag out = new ListTag();
        out.addAll(old);
        return out;
    }
}
