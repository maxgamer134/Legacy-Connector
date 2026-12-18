package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.util.Objects;

/**
 * Runtime side of the loader pass of the same name: a 1.20.1 mod's comparison of a resource location's namespace with {@code "forge"}. Forge 1.20.1
 * kept its registries and ids under {@code forge}, NeoForge 1.21.1 under {@code neoforge}: both stand for the mod loader, so they compare equal.
 */
public final class ForgeNamespace1201 {
    private ForgeNamespace1201() {}

    /** {@code a.equals(b)} (or {@code Objects.equals(a, b)}) with {@code forge} and {@code neoforge} taken as one namespace. */
    public static boolean namespaceEquals(Object a, Object b) {
        if (Objects.equals(a, b)) return true;
        return a instanceof String x && b instanceof String y && loader(x) && loader(y);
    }

    private static boolean loader(String namespace) {
        return namespace.equals("forge") || namespace.equals("neoforge");
    }
}
