package org.kylebeep.legacyconnector.core;

import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * Attributes that only an old mod knows, with what the mod did to them. The old games wrote every attribute of a living entity into its {@code Attributes};
 * the present entity writes only those it has itself. Its persistent data holds the others, in the old game's form: a list for each old version, as an
 * entity can have attributes of mods of both.
 */
public final class OwnAttributes {
    public static final String KEY = "LegacyConnectorAttributes";

    private OwnAttributes() {}

    /** {@code now} is what the old entity holds, {@code held} the names of it. Entries of a mod that is not there now stay as they were. */
    public static void write(CompoundTag persistent, String version, ListTag now, Set<String> held) {
        CompoundTag all = persistent.getCompound(KEY);
        for (Tag before : all.getList(version, Tag.TAG_COMPOUND)) {
            if (!held.contains(((CompoundTag) before).getString("Name"))) now.add(before.copy());
        }
        if (now.isEmpty()) all.remove(version);
        else all.put(version, now);
        if (all.isEmpty()) persistent.remove(KEY);
        else persistent.put(KEY, all);
    }

    public static ListTag read(CompoundTag persistent, String version) {
        return persistent.getCompound(KEY).getList(version, Tag.TAG_COMPOUND);
    }
}
