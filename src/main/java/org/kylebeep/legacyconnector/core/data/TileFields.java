package org.kylebeep.legacyconnector.core.data;

import java.util.Set;
import net.minecraft.nbt.CompoundTag;

/**
 * A hosted tile entity's own data in the tag of its host. The layer saves it under {@code legacy}; a command, a structure template or an item's
 * BlockEntityTag names the tile entity's fields at the top level, as the old game did ({@code /setblock ... {color:5}}).
 */
public final class TileFields {
    private TileFields() {}

    /** What every block entity tag may carry, and the layer's own keys; anything else at the top level is a field of the old tile entity. */
    private static final Set<String> NOT_FIELDS = Set.of("x", "y", "z", "id", "components", "neoforge:attachments", "NeoForgeData", "keepPacked", "legacy", "hosted", "legacy_turns",
            "ForgeDataVersion");
    /** The keys of the hosts' update tags begin with this: such a tag holds a packet for the client's tile entity, not its fields. */
    private static final String SYNC = "mcc$";

    /**
     * The old tile entity's data, or null when the tag says nothing about it.
     *
     * @param running whether the tile entity is in the world already: then the tag is its own saved one with fields added by {@code /data merge},
     *     which count over the saved values. In a tag loaded with a chunk such fields are another mod's additions to the host.
     */
    public static CompoundTag of(CompoundTag tag, boolean running) {
        boolean saved = tag.contains("legacy");
        CompoundTag data = saved ? tag.getCompound("legacy") : null;
        if (saved && !running) return data;
        if (!saved) for (String key : tag.getAllKeys()) if (key.startsWith(SYNC)) return null;
        boolean copied = false;
        for (String key : tag.getAllKeys()) {
            if (NOT_FIELDS.contains(key) || key.startsWith(SYNC)) continue;
            if (!saved) return tag.copy();
            if (!copied) data = data.copy();
            copied = true;
            // a compound given in part keeps the rest, as the command itself merges
            if (tag.get(key) instanceof CompoundTag part && data.get(key) instanceof CompoundTag old) old.merge(part);
            else data.put(key, tag.get(key).copy());
        }
        return data;
    }
}
