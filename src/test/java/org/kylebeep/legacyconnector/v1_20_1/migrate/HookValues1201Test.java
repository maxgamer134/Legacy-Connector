package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.LootTable;
import org.junit.jupiter.api.Test;

/** What the wrappers of 1.20.1 hooks into {@code AdvancementRewards.loot} and {@code EntityRenderer.shadowRadius} hand back to the game. */
class HookValues1201Test {
    private static ResourceKey<LootTable> table(String name) {
        return ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.fromNamespaceAndPath("example", name));
    }

    @Test
    void theRewardsAHookLeavesAreTheOnesGiven() {
        List<ResourceKey<LootTable>> loot = List.of(table("books/one"), table("gift"));
        ResourceLocation[] ids = HookValues1201.rewardIds(loot);
        assertArrayEquals(new ResourceLocation[] {table("books/one").location(), table("gift").location()}, ids);
        assertSame(loot, HookValues1201.rewardKeys(ids, loot), "nothing changed");
        assertEquals(List.of(table("gift")), HookValues1201.rewardKeys(new ResourceLocation[] {ids[1]}, loot));
        assertEquals(List.of(table("gift"), table("other")), HookValues1201.rewardKeys(new ResourceLocation[] {ids[1], table("other").location()}, loot));
    }

    @Test
    void anUnchangedShadowKeepsTheScaleOfTheEntity() {
        assertEquals(0.25f, HookValues1201.shadow(0.5f, 0.5f, () -> 0.25f), "the renderer's own radius: a small entity's shadow stays small");
        assertEquals(2f, HookValues1201.shadow(2f, 0.5f, () -> 0.25f), "the disguise's radius");
    }
}
