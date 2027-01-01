package org.kylebeep.legacyconnector.compat.mekanism;

import java.util.function.Supplier;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.NonNullSupplier;

/** Mekanism 10.4's {@code FloatingLongSupplier} (1.20.1); 10.7 takes a {@code LongSupplier}. */
@FunctionalInterface
public interface FloatingLongSupplier extends Supplier<FloatingLong>, NonNullSupplier<FloatingLong> {
    @Override
    FloatingLong get();
}
