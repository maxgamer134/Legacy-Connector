package org.kylebeep.legacyconnector.compat.hwyla;

import java.util.Set;
import net.minecraft.resources.Identifier;

/** The options Waila plugins added. */
public interface IPluginConfig {
    Set<Identifier> getKeys(String namespace);

    Set<Identifier> getKeys();

    default boolean get(Identifier key) {
        return get(key, false);
    }

    boolean get(Identifier key, boolean defaultValue);
}
