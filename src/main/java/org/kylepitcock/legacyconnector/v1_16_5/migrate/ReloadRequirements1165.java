package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;

/** Forge 36's {@code ReloadRequirements} (removed in Forge 37): predicates over {@link ResourceType1165}. */
public final class ReloadRequirements1165 {
    public ReloadRequirements1165() {}

    public static Predicate<ResourceType1165> all() {
        return type -> true;
    }

    public static Predicate<ResourceType1165> include(ResourceType1165... types) {
        Set<ResourceType1165> set = new HashSet<>(Arrays.asList(types));
        return set::contains;
    }
}
