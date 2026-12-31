package org.kylebeep.legacyconnector.core;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

/** The form of the names a world is saved with ({@link MissingContent}): what in it is damaged, and what a later build added. */
final class SavedNames {
    private static final Set<String> PARTS = Set.of("names", "sources", "moved", "aliases", "backports");

    private SavedNames() {}

    /** What is not as every build writes it, or null. Parts that are not known are no fault. */
    static String problem(Tag saved) {
        if (!(saved instanceof CompoundTag all)) return "it is no compound";
        for (String part : new String[] {"names", "sources", "aliases"}) if (all.contains(part) && !(all.get(part) instanceof CompoundTag)) return part + " is no compound";
        for (String part : new String[] {"moved", "backports"}) if (all.contains(part) && !entries(all.get(part))) return part + " is no list of entries";
        CompoundTag names = all.getCompound("names"), aliases = all.getCompound("aliases");
        for (String version : names.getAllKeys()) {
            if (!(names.get(version) instanceof CompoundTag kinds)) return version + " is no compound";
            for (var kind : MissingContent.Kind.values()) {
                String wrong = list(kinds.get(kind.key), version + " " + kind.key, "K");
                if (wrong != null) return wrong;
            }
            if (kinds.contains(MissingContent.TWINS) && !(kinds.get(MissingContent.TWINS) instanceof CompoundTag)) return version + " twins is no compound";
            for (var kind : java.util.List.of(MissingContent.Kind.BLOCK, MissingContent.Kind.ITEM)) {
                String wrong = list(kinds.getCompound(MissingContent.TWINS).get(kind.key), version + " twins " + kind.key, "K", "B");
                if (wrong != null) return wrong;
            }
            Tag registries = kinds.get(MissingContent.REGISTRIES);
            if (registries == null) continue;
            if (!(registries instanceof CompoundTag c)) return version + " registries is no compound";
            for (String registry : c.getAllKeys()) if (!entries(c.get(registry))) return version + " " + registry + " is no list of entries";
        }
        for (var kind : MissingContent.Kind.values()) {
            String wrong = list(aliases.get(kind.key), "aliases " + kind.key, "K", "V");
            if (wrong != null) return wrong;
        }
        return null;
    }

    private static boolean entries(Tag tag) {
        return tag instanceof ListTag list && (list.isEmpty() || list.getElementType() == Tag.TAG_COMPOUND);
    }

    private static String list(Tag tag, String what, String... ids) {
        if (tag == null) return null;
        if (!entries(tag)) return what + " is no list of entries";
        for (Tag entry : (ListTag) tag) {
            for (String id : ids) {
                String name = ((CompoundTag) entry).getString(id);
                if (name.isEmpty() || ResourceLocation.tryParse(name) == null) return what + " has the entry " + entry;
            }
        }
        return null;
    }

    /** The parts not known here, by the compound they are in: {@code ""} for the whole, {@code aliases}, {@code names.<version>}. */
    static Map<String, CompoundTag> unknown(CompoundTag saved) {
        Map<String, CompoundTag> out = new LinkedHashMap<>();
        Set<String> kinds = new java.util.HashSet<>();
        for (var kind : MissingContent.Kind.values()) kinds.add(kind.key);
        put(out, "", saved, PARTS);
        put(out, "aliases", saved.getCompound("aliases"), kinds);
        kinds.add(MissingContent.REGISTRIES);
        kinds.add(MissingContent.TWINS);
        CompoundTag names = saved.getCompound("names");
        for (String version : names.getAllKeys()) put(out, "names." + version, names.getCompound(version), kinds);
        return out;
    }

    private static void put(Map<String, CompoundTag> out, String where, CompoundTag in, Set<String> known) {
        CompoundTag left = new CompoundTag();
        for (String key : in.getAllKeys()) if (!known.contains(key)) left.put(key, in.get(key).copy());
        if (!left.isEmpty()) out.put(where, left);
    }
}
