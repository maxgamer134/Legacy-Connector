package org.kylepitcock.legacyconnector.v1_16_5.migrate;

/** Forge 36's {@code ThreeConsumer} (removed in Forge 39): a consumer of three values. */
@FunctionalInterface
public interface ThreeConsumer1165<A, B, C> {
    void accept(A a, B b, C c);
}
