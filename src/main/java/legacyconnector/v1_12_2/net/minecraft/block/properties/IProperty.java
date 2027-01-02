package legacyconnector.v1_12_2.net.minecraft.block.properties;

import java.util.Collection;

public interface IProperty<T extends Comparable<T>> {
    String getName();

    Collection<T> getAllowedValues();

    Class<T> getValueClass();

    String getName(T value);

    /** Not abstract: Minecraft 1.9 added it, so a property of a 1.8.9 jar has none; the allowed value of that name. */
    default com.google.common.base.Optional<T> parseValue(String value) {
        for (T allowed : getAllowedValues()) if (getName(allowed).equals(value)) return com.google.common.base.Optional.of(allowed);
        return com.google.common.base.Optional.absent();
    }
}
