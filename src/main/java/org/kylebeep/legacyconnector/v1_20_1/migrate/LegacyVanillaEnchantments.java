package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.resources.Identifier;

/** Compatibility checks of the 1.20.1 enchantment stand-ins: whether an enchantment is a given vanilla one (vanilla compared with {@code Enchantments.X}). */
final class LegacyVanillaEnchantments {
    private LegacyVanillaEnchantments() {}

    static boolean is(LegacyEnchantment e, String vanillaPath) {
        if (e == null) return false;
        Identifier id = e.wrappedId();
        return id != null && "minecraft".equals(id.getNamespace()) && vanillaPath.equals(id.getPath());
    }
}
