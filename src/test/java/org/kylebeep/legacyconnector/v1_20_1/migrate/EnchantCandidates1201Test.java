package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.item.enchantment.Enchantment;
import org.junit.jupiter.api.Test;

/** The treasure flag asked of the candidates without using their stream up. */
class EnchantCandidates1201Test {
    @SuppressWarnings("unchecked")
    static Holder<Enchantment> enchantment(String name, Object... tags) {
        return (Holder<Enchantment>) Proxy.newProxyInstance(EnchantCandidates1201Test.class.getClassLoader(), new Class<?>[] {Holder.class}, (self, m, args) -> switch (m.getName()) {
            case "is" -> List.of(tags).contains(args[0]);
            case "equals" -> self == args[0];
            case "hashCode" -> System.identityHashCode(self);
            default -> name;
        });
    }

    private static final Holder<Enchantment> SHARPNESS = enchantment("sharpness", EnchantmentTags.ON_RANDOM_LOOT);
    private static final Holder<Enchantment> MENDING = enchantment("mending", EnchantmentTags.TREASURE, EnchantmentTags.ON_RANDOM_LOOT);
    private static final Holder<Enchantment> SOUL_SPEED = enchantment("soul_speed", EnchantmentTags.TREASURE);

    @Test
    void theFlagIsAskedAndTheStreamIsStillWhole() {
        List<Holder<Enchantment>> seen = EnchantCandidates1201.with(Stream.of(SHARPNESS, MENDING), s -> {
            assertTrue(EnchantCandidates1201.treasureOf(s));
            assertTrue(EnchantCandidates1201.treasureOf(s), "as often as hooks ask");
            List<Holder<Enchantment>> all = s.toList();
            assertTrue(EnchantCandidates1201.treasureOf(s), "also after the method has read it");
            return all;
        });
        assertEquals(List.of(SHARPNESS, MENDING), seen);
        assertFalse(EnchantCandidates1201.with(Stream.of(SHARPNESS), EnchantCandidates1201::treasureOf), "the enchanting table");
    }

    @Test
    void aCallInsideACallHasItsOwnFlag() {
        EnchantCandidates1201.with(Stream.of(MENDING), outer -> {
            assertFalse(EnchantCandidates1201.with(Stream.of(SHARPNESS), EnchantCandidates1201::treasureOf));
            assertThrows(IllegalStateException.class, () -> EnchantCandidates1201.with(Stream.of(SHARPNESS), s -> { throw new IllegalStateException(); }));
            assertTrue(EnchantCandidates1201.treasureOf(outer));
            return null;
        });
        assertFalse(EnchantCandidates1201.treasureOf(Stream.of(MENDING)), "nothing is kept afterwards");
    }

    @Test
    void anOldCallRollsDiscoverableEnchantmentsOnly() {
        Holder<Enchantment> hidden = enchantment("hidden");
        List<Holder<Enchantment>> all = List.of(SHARPNESS, MENDING, SOUL_SPEED, hidden);
        assertEquals(List.of(SHARPNESS, MENDING), EnchantCandidates1201.rollable(all.stream(), true, h -> h != hidden).toList());
        assertEquals(List.of(SHARPNESS), EnchantCandidates1201.rollable(all.stream(), false, h -> h != hidden).toList());
    }

    @Test
    void aReplacedFlagChangesTheCandidates() {
        List<Holder<Enchantment>> table = List.of(SHARPNESS);
        assertEquals(List.of(SHARPNESS, MENDING), EnchantCandidates1201.replaced(table, true, Stream.of(SHARPNESS, MENDING, SOUL_SPEED)), "soul speed was never rolled");
        assertEquals(List.of(SHARPNESS), EnchantCandidates1201.replaced(List.of(SHARPNESS, MENDING), false, Stream.empty()));
        EnchantCandidates1201.with(Stream.of(SHARPNESS, MENDING), s -> {
            assertSame(s, EnchantCandidates1201.withTreasure(s, true), "the same flag");
            Stream<Holder<Enchantment>> off = EnchantCandidates1201.withTreasure(s, false);
            assertFalse(EnchantCandidates1201.treasureOf(off), "a later hook sees the new flag");
            assertEquals(List.of(SHARPNESS), off.toList());
            return null;
        });
    }
}
