package org.kylebeep.legacyconnector.compat.curios;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.baubles.api.BaubleType;
import legacyconnector.v1_7_10.baubles.api.IBauble;
import legacyconnector.v1_7_10.baubles.common.container.InventoryBaubles;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemAdapter;

/** A client takes the old bauble off and puts the new one on when the server says that a slot changed. */
class ClientBaublesTest {
    private static final String SLOT = "ring:0";
    private static final List<String> CALLS = new ArrayList<>();
    private static ItemStack first, second;
    private final WornTold told = new WornTold();
    private final Object wearer = new Object();

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
        var registry = OpenItemRegistry.open();
        try {
            first = worn("first");
            second = worn("second");
        } finally {
            registry.restore();
        }
    }

    /** A stack with an item of the game's, as every registered one has: what a client was told is kept as the game's stack. */
    private static ItemStack worn(String name) {
        var item = new LegacyItemAdapter(new Ring(name), 0, new net.minecraft.world.item.Item.Properties());
        return ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(net.minecraft.core.Holder.direct(item)));
    }

    private static final class Ring extends Item implements IBauble {
        private final String name;

        Ring(String name) { this.name = name; }

        @Override public BaubleType getBaubleType(ItemStack stack) { return BaubleType.RING; }
        @Override public void onWornTick(ItemStack stack, EntityLivingBase player) {}
        @Override public void onEquipped(ItemStack stack, EntityLivingBase player) { CALLS.add(name + " on"); }
        @Override public void onUnequipped(ItemStack stack, EntityLivingBase player) { CALLS.add(name + " off"); }
        @Override public boolean canEquip(ItemStack stack, EntityLivingBase player) { return true; }
        @Override public boolean canUnequip(ItemStack stack, EntityLivingBase player) { return true; }
    }

    @Test
    void theOldOneIsTakenOffAlsoWhenCuriosSentTheNewStackFirst() {
        CALLS.clear();
        var slots = new InventoryBaubles(null);
        slots.blockEvents = true;
        ClientBaubles.changed(told, wearer, SLOT, slots, 1, first, null, true);
        slots.setInventorySlotContents(1, second);
        ClientBaubles.changed(told, wearer, SLOT, slots, 1, second, null, true);
        ClientBaubles.changed(told, wearer, SLOT, slots, 1, null, null, true);
        assertEquals(List.of("first on", "first off", "second on", "second off"), CALLS);
    }

    @Test
    void blockedEventsWriteTheSlotOnly() {
        CALLS.clear();
        var slots = new InventoryBaubles(null);
        slots.blockEvents = true;
        ClientBaubles.changed(told, wearer, SLOT, slots, 1, first, null, false);
        assertSame(first, slots.getStackInSlot(1));
        assertEquals(List.of(), CALLS);
    }
}
