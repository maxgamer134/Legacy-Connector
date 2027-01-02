package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.PrimedTnt;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import testentries.MakesExplosions;

/** Which explosions hurt by whole numbers. */
class OldExplosionsTest {
    private final java.util.function.Predicate<Class<?>> before = OldExplosions.translated;

    /** A mod's own primed block. */
    static class ModTnt extends PrimedTnt {
        ModTnt() {
            super(null, null);
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @AfterEach
    void putBack() {
        OldExplosions.translated = before;
    }

    @Test
    void theModThatMakesIt() {
        assertFalse(MakesExplosions.ask(() -> OldExplosions.madeByOldMod(null)), "a modern mod's");
        OldExplosions.translated = c -> c == MakesExplosions.class;
        assertTrue(MakesExplosions.ask(() -> OldExplosions.madeByOldMod(null)));
        assertFalse(OldExplosions.madeByOldMod(null), "nobody's on the stack");
    }

    @Test
    void theNearestModDecides() {
        OldExplosions.translated = c -> c.getName().startsWith("org.junit.");
        assertFalse(MakesExplosions.ask(() -> OldExplosions.madeByOldMod(null)), "another mod's code made it, further out an old one");
        assertTrue(OldExplosions.madeByOldMod(null));
    }

    @Test
    void theModsEntityThatExplodes() throws ReflectiveOperationException {
        OldExplosions.translated = c -> c == ModTnt.class;
        Entity own = Allocated.of(ModTnt.class), game = Allocated.of(PrimedTnt.class);
        assertTrue(OldExplosions.madeByOldMod(own));
        assertFalse(OldExplosions.madeByOldMod(game));
    }

    @Test
    void beforeTheCombatUpdate() {
        assertTrue(OldExplosions.beforeCombatUpdate("1.7.10"));
        assertTrue(OldExplosions.beforeCombatUpdate("b1.7.3"));
        assertTrue(OldExplosions.beforeCombatUpdate("1.8.9"));
        assertFalse(OldExplosions.beforeCombatUpdate("1.9.4"));
        assertFalse(OldExplosions.beforeCombatUpdate("1.12.2"));
        assertFalse(OldExplosions.beforeCombatUpdate(""));
        assertEquals(65.0F, OldExplosions.beforeSeven(57.0F));
        assertEquals(1.0F, OldExplosions.beforeSeven(1.0F));
    }

    @Test
    void roundedDown() {
        assertEquals(17.0F, OldExplosions.whole(17.96F));
        assertEquals(1.0F, OldExplosions.whole(1.0F));
    }
}
