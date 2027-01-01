package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.world.entity.Entity;
import org.kylebeep.legacyconnector.util.LegacyCallers;

/**
 * The synced values an entity starts with reach a player with the packet that shows the entity. Up to 1.19.2 that packet also settled them; 1.21.1 sends those
 * set before the entity joined once more in the first tick, and {@code onSyncedDataUpdated}, which many mods' entities override, ran twice on the client.
 */
public final class FirstEntityData1201 {
    private FirstEntityData1201() {}

    /** The values for the first packet have been taken. */
    public static void taken(Entity entity) {
        taken(entity, LegacyCallers.writtenFor(entity.getClass()));
    }

    static void taken(Entity entity, String version) {
        if (settledByFirstPacket(version)) entity.getEntityData().packDirty();
    }

    /** The entity data packet's constructor cleared the change marks when it took all values; 1.19.3 stopped that (read in 1.14.4 to 1.20.1). */
    static boolean settledByFirstPacket(String version) {
        int minor = DamageRules1201.minor(version);
        return minor >= 13 && minor < 20;
    }
}
