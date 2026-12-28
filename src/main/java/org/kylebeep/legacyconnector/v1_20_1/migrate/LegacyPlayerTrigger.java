package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.advancements.criterion.PlayerTrigger;
import net.minecraft.resources.Identifier;

/**
 * Forge 1.20.1's {@code new PlayerTrigger(id)}: a trigger that carries its own id (1.21.1's takes its id from the registry). {@link MiscCompat#registerTrigger}
 * reads {@code getId()} to register it under that name.
 */
public final class LegacyPlayerTrigger extends PlayerTrigger {
    private final Identifier id;

    public LegacyPlayerTrigger(Identifier id) {
        this.id = id;
    }

    public Identifier getId() {
        return id;
    }

    /** The constructor call of the mod. */
    public static PlayerTrigger create(Identifier id) {
        return new LegacyPlayerTrigger(id);
    }
}
