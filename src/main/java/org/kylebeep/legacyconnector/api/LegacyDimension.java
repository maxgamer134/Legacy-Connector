package org.kylebeep.legacyconnector.api;

import net.minecraft.resources.Identifier;

/**
 * A dimension of a legacy mod: the key of its modern level, the number the mod gave it, and the binary name of the mod's {@code WorldProvider} class.
 * See {@link LegacyWorlds#dimensions}. API 0.5.
 */
public record LegacyDimension(Identifier key, int id, String providerClass) {}
