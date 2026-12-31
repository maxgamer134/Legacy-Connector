package org.kylebeep.legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_7_10.cpw.mods.fml.common.Mod;
import org.junit.jupiter.api.Test;

/** {@code @Mod.InstanceFactory} gives the mod's object, as FML 1.7.10 took it. */
class InstanceFactory1710Test {
    static class Single {
        static final Single ONLY = new Single(1);

        private Single(int ignored) {}

        @Mod.InstanceFactory
        private static Single instance() {
            return ONLY;
        }
    }

    static class Plain {
        @Mod.InstanceFactory
        Object notStatic() {
            throw new AssertionError();
        }
    }

    @Test
    void theFactoryIsAsked() throws Exception {
        assertSame(Single.ONLY, Platform1710.create(Single.class));
    }

    @Test
    void anUnusableOneIsNot() throws Exception {
        assertNull(Platform1710.factory(Plain.class));
        assertInstanceOf(Plain.class, Platform1710.create(Plain.class));
    }
}
