package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Optional;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.advancements.Criterion;
import net.minecraft.advancements.critereon.PlayerTrigger;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Misc1165;

/** Small answers of 1.20.1 and older: an advancement's criterion names its trigger, contents need no type, an item's size does not depend on a foreign stack. */
class CriterionKnowsItsTriggerTest {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    @Test
    void triggersThatShareAConditionClassAreToldApart() {
        var tick = new Criterion<>(CriteriaTriggers.TICK, new PlayerTrigger.TriggerInstance(Optional.empty()));
        var slept = new Criterion<>(CriteriaTriggers.SLEPT_IN_BED, new PlayerTrigger.TriggerInstance(Optional.empty()));
        assertEquals(ResourceLocation.withDefaultNamespace("tick"), Round6Compat.criterionId(Round6Compat.criterionInstance(tick)));
        assertEquals(ResourceLocation.withDefaultNamespace("slept_in_bed"), Round6Compat.criterionId(Round6Compat.criterionInstance(slept)));
        assertNull(Round6Compat.criterionInstance(new Criterion<>(CriteriaTriggers.TICK, null)), "a criterion the server sent has no condition");
    }

    @Test
    void contentsWithoutATypeGoIntoTheContainer() {
        var codec = net.minecraft.world.level.storage.loot.functions.SetContainerContents.CODEC.codec();
        var function = (net.minecraft.world.level.storage.loot.functions.SetContainerContents) LootCompat.setContents()
                .withEntry(net.minecraft.world.level.storage.loot.entries.LootItem.lootTableItem(Items.APPLE)).build();
        var json = codec.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, function).getOrThrow().getAsJsonObject();
        assertEquals("minecraft:container", json.get("component").getAsString());
        assertEquals(1, json.getAsJsonArray("entries").size());
    }

    private static Item made(java.util.function.Supplier<Item> item) {
        ((net.minecraft.core.MappedRegistry<?>) net.minecraft.core.registries.BuiltInRegistries.ITEM).unfreeze();
        return item.get();
    }

    @Test
    void anItemsSizeIsItsOwn() {
        assertEquals(16, MiddleCompat.itemStackMaxStackSize(Items.EGG, ItemStack.EMPTY));
        assertEquals(1, MiddleCompat.itemStackMaxStackSize(Items.IRON_SWORD, ItemStack.EMPTY));
        assertEquals(64, MiddleCompat.itemStackMaxStackSize(Items.AIR, ItemStack.EMPTY));
        assertEquals(16, MiddleCompat.itemStackMaxStackSize(Items.EGG, new ItemStack(Items.STONE)), "the item was asked, not the stack");
        assertEquals(64, Misc1165.stackLimit(Items.STONE, ItemStack.EMPTY));
        ItemStack marked = new ItemStack(Items.STONE);
        marked.set(DataComponents.MAX_STACK_SIZE, 7);
        assertEquals(7, MiddleCompat.itemStackMaxStackSize(Items.STONE, marked), "a pack may change a stack's size today");
        Item own = made(() -> new Item(new Item.Properties()) {
            @Override
            public int getMaxStackSize(ItemStack stack) {
                return stack.isEmpty() ? 5 : 6;
            }
        });
        assertEquals(5, MiddleCompat.itemStackMaxStackSize(own, ItemStack.EMPTY));
        assertEquals(6, MiddleCompat.itemStackMaxStackSize(own, new ItemStack(Items.STONE)));
    }
}
