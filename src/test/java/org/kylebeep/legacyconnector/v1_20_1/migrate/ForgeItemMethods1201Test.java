package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Forge item methods 1.21.1 lacks, found by their signature on a hosted item: the per-slot inventory tick and the default tooltip hide flags. */
class ForgeItemMethods1201Test {
    private static Item both;

    public static class BothTicks extends Item {
        static int slot = -1;

        BothTicks() {
            super(new Properties());
        }

        @Override
        public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {}

        public void onInventoryTick(ItemStack stack, Level level, Player player, int slot, int selected) {
            BothTicks.slot = slot;
        }

        public int getDefaultTooltipHideFlags(ItemStack stack) {
            return 2 | 4;
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        if (BuiltInRegistries.ITEM instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
        MigrateContext.remember(net.minecraft.core.HolderLookup.Provider.create(java.util.stream.Stream.of(BuiltInRegistries.ITEM.asLookup(),
                BuiltInRegistries.DATA_COMPONENT_TYPE.asLookup())));
        ShareTags1201.hosted = c -> c == BothTicks.class;
        both = Registry.register(BuiltInRegistries.ITEM, Identifier.fromNamespaceAndPath("itemmethods", "both"), new BothTicks());
    }

    @Test
    void anItemThatTicksBothWaysHasItsSlotTick() {
        InventoryTicks1201.onInventoryTick(both, new ItemStack(both), null, null, 40, 0);
        assertEquals(40, BothTicks.slot);
        InventoryTicks1201.onInventoryTick(net.minecraft.world.item.Items.STICK, ItemStack.EMPTY, null, null, 1, 0);
        assertEquals(40, BothTicks.slot);
    }

    @Test
    void theDefaultHidesItsPartsUntilTheStackHasItsOwnFlags() {
        ItemStack stack = new ItemStack(both);
        assertTrue(TooltipHideFlags1201.hides(stack, TooltipHideFlags1201.MODIFIERS));
        assertTrue(TooltipHideFlags1201.hides(stack, DataComponents.UNBREAKABLE));
        assertFalse(TooltipHideFlags1201.hides(stack, DataComponents.ENCHANTMENTS));
        CompoundTag own = new CompoundTag();
        own.putInt("HideFlags", 1);
        ItemStackNbt.setTag(stack, own);
        assertFalse(TooltipHideFlags1201.hides(stack, TooltipHideFlags1201.MODIFIERS));
        assertFalse(TooltipHideFlags1201.hides(new ItemStack(net.minecraft.world.item.Items.STICK), TooltipHideFlags1201.MODIFIERS));
    }
}
