package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.Ingredient;
import legacyconnector.v1_12_2.net.minecraftforge.common.crafting.CompoundIngredient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Forge had every ingredient forget what it packed when the numbers of the items may have changed, before any mod heard of it. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class ForgottenNumbers1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static class Own extends Ingredient {
        final List<String> log;
        boolean simple = true;

        Own(List<String> log) {
            super(new ItemStack(Items.DIAMOND));
            this.log = log;
        }

        @Override
        public void invalidate() {
            log.add("ingredient");
        }

        @Override
        public boolean isSimple() {
            return simple;
        }
    }

    @Test
    void everyIngredientForgetsBeforeTheModsAreTold() {
        List<String> log = new ArrayList<>();
        var own = new Own(log);
        new Numbers1122(event -> log.add("mods")).loaded();
        assertEquals(List.of("ingredient", "mods"), log);
        assertTrue(own.isSimple()); // still held here
    }

    /** {@code CompoundIngredient}: whether it is simple was asked once, when it was made; its stacks are collected anew after the numbers changed. */
    @Test
    void aMixedIngredientAsksItsPartsOnce() {
        var part = new Own(new ArrayList<>());
        class Mixed extends CompoundIngredient {
            Mixed() {
                super(List.of(part));
            }
        }
        var mixed = new Mixed();
        part.simple = false;
        assertTrue(mixed.isSimple());
        var before = mixed.getMatchingStacks();
        assertSame(before, mixed.getMatchingStacks());
        Ingredient.invalidateAll();
        assertNotSame(before, mixed.getMatchingStacks());
        assertEquals(1, mixed.getMatchingStacks().length);
    }
}
