package org.kylebeep.legacyconnector.api.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * API 0.5 {@code LegacyRecipes} for recipes whose matching and result are the legacy mod's own code (1.12.2's legacy-backed recipes): the
 * group members a grouped item may stand for, and the result swap of a made stack.
 */
class RecipeRewritesItemsTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static Identifier rl(String s) {
        return Identifier.parse(s);
    }

    @Test
    void groupMembersStandForOneAnotherFirstGroupWins() {
        RecipeRewrites.sameThing(rl("lctest:same/flower_a"), List.of(rl("minecraft:poppy"), rl("minecraft:dandelion"), rl("lctest:not_registered")));
        RecipeRewrites.sameThing(rl("lctest:same/flower_b"), List.of(rl("minecraft:dandelion"), rl("minecraft:blue_orchid")));
        assertTrue(RecipeRewrites.anyGroup());
        assertEquals(List.of(Items.DANDELION), RecipeRewrites.sameAs(Items.POPPY), "unregistered items are left out");
        assertEquals(List.of(Items.POPPY), RecipeRewrites.sameAs(Items.DANDELION), "an item in two groups takes the first one declared");
        assertEquals(List.of(Items.DANDELION), RecipeRewrites.sameAs(Items.BLUE_ORCHID));
        assertEquals(List.of(), RecipeRewrites.sameAs(Items.STICK));
        // a later declaration is seen
        RecipeRewrites.sameThing(rl("lctest:same/flower_a"), List.of(rl("minecraft:allium")));
        assertEquals(List.of(Items.DANDELION, Items.ALLIUM), RecipeRewrites.sameAs(Items.POPPY));
    }

    @Test
    void madeStacksTakeTheSwappedItem() {
        RecipeRewrites.resultAs(rl("minecraft:dead_bush"), rl("minecraft:fern"));
        ItemStack made = new ItemStack(Items.DEAD_BUSH, 3);
        ItemStack swapped = RecipeRewrites.swapped(made);
        assertSame(Items.FERN, swapped.getItem());
        assertEquals(3, swapped.getCount());
        ItemStack other = new ItemStack(Items.STICK, 2);
        assertSame(other, RecipeRewrites.swapped(other), "other results stay as they are");
        assertSame(ItemStack.EMPTY, RecipeRewrites.swapped(ItemStack.EMPTY));
    }
}
