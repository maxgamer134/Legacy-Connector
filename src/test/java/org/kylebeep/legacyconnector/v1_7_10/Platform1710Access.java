package org.kylebeep.legacyconnector.v1_7_10;

import org.kylebeep.legacyconnector.core.LegacyModRecord;

/** For tests of other packages. */
public final class Platform1710Access {
    private Platform1710Access() {}

    public static void knowVersion(LegacyModRecord mod, ClassLoader loader) {
        Platform1710.knowVersion(mod, loader);
    }
}
