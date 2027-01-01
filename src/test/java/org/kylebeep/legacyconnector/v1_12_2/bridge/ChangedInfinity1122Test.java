package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.item.ItemArrow;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.EnchantmentWorld;

/** A coremod changed Forge's {@code ItemArrow.isInfinite}: the game's own arrows follow it when a bow is shot. */
class ChangedInfinity1122Test {
    private static EnchantmentWorld world;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        world = new EnchantmentWorld("minecraft:infinity").join();
    }

    @AfterAll
    static void leave() {
        EnchantmentWorld.leave();
    }

    private static ItemStack bow(boolean infinity) {
        var bow = new ItemStack(Items.BOW);
        if (infinity) world.enchant(bow, DataComponents.ENCHANTMENTS, "minecraft:infinity", 1);
        return bow;
    }

    /** The shim's own answer stands for the coremod's: yes for a plain arrow and a bow with Infinity, else no. */
    @Test
    void theChangedAnswerDecides() throws Exception {
        LivingEntity shooter = AServerPlayer.of(BlocksLevel.of(Map.of()), GameType.SURVIVAL);
        var arrow = new ItemStack(Items.ARROW, 3);
        assertFalse(Arrows1122.infinite(arrow, bow(true), shooter), "no coremod: the enchantment decides");
        assertEquals(0, Arrows1122.used(0, arrow, bow(false), shooter));
        ChangedGetter.with(CoremodGetters1122.ARROW, ItemArrow.class, Set.of(ItemArrow.class), () -> {
            assertTrue(Arrows1122.infinite(arrow, bow(true), shooter));
            assertFalse(Arrows1122.infinite(arrow, bow(false), shooter));
            assertEquals(1, Arrows1122.used(0, arrow, bow(false), shooter), "no, whatever the enchantment says");
            assertEquals(0, Arrows1122.used(0, arrow, bow(true), shooter));
            assertEquals(2, Arrows1122.used(2, arrow, bow(false), shooter), "another number the game came to stays");
            assertEquals(0, Arrows1122.used(0, new ItemStack(Items.FIREWORK_ROCKET), bow(false), shooter), "no arrow");
        });
        assertFalse(Arrows1122.infinite(arrow, bow(true), shooter));
    }
}
