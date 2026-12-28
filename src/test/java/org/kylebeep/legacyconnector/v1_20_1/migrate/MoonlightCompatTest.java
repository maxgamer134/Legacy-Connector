package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

class MoonlightCompatTest {

    /** Shaped like Moonlight 1.21.1's config type. */
    enum FakeType {
        COMMON,
        COMMON_SYNCED,
        CLIENT
    }

    /** Shaped like Moonlight 1.21.1's ConfigBuilder: the type is a protected final field of the abstract base. */
    abstract static class FakeBuilderBase {
        protected final FakeType type;

        FakeBuilderBase(FakeType type) {
            this.type = type;
        }
    }

    static final class FakeBuilder extends FakeBuilderBase {
        FakeBuilder(FakeType type) {
            super(type);
        }
    }

    @Test
    void setSyncedMakesACommonConfigSynced() {
        FakeBuilder builder = new FakeBuilder(FakeType.COMMON);
        assertSame(builder, MoonlightCompat.setSynced(builder));
        assertEquals(FakeType.COMMON_SYNCED, builder.type);
    }

    @Test
    void aClientConfigCannotBeSynced() {
        FakeBuilder builder = new FakeBuilder(FakeType.CLIENT);
        assertThrows(UnsupportedOperationException.class, () -> MoonlightCompat.setSynced(builder));
        assertEquals(FakeType.CLIENT, builder.type);
    }

    static final class MessageA {}

    static final class Message$B {}

    @Test
    void messageIdsAreValidAndStablePerClass() {
        Identifier a = LegacyMoonlightNetwork.idOf("Some Mod:Channel", MessageA.class);
        Identifier b = LegacyMoonlightNetwork.idOf("Some Mod:Channel", Message$B.class);
        assertEquals("legacyconnector", a.getNamespace());
        assertTrue(a.getPath().startsWith("moonlight/some_mod_channel/"), a.getPath());
        assertTrue(Identifier.isValidPath(b.getPath()), b.getPath());
        assertNotEquals(a, b);
        assertSame(a, LegacyMoonlightNetwork.idOf("other", MessageA.class), "a class keeps its first id");
    }
}
