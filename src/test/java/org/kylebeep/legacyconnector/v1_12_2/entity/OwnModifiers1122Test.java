package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.RangedAttribute;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item;
import org.kylebeep.legacyconnector.v1_12_2.bridge.OwnModifiers1122;
import testmod1122.Focus1122;
import testmod1122.Monsters1122;

/** A mod's own attribute, changed by what its owner holds or wears. */
class OwnModifiers1122Test {
    private static OpenItemRegistry items;
    private static ItemStack focus, robe;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.living();
        TestComponents.bindLegacyMeta();
        items = OpenItemRegistry.open();
        focus = stack(new Focus1122.Focus());
        robe = stack(new Focus1122.Robe());
    }

    @AfterAll
    static void close() throws Exception {
        if (items != null) items.restore();
    }

    private static ItemStack stack(Item item) {
        return new ItemStack(new Legacy1122Item(item, 0, new net.minecraft.world.item.Item.Properties()));
    }

    private static Monsters1122.Zombie mob(boolean knows) throws ReflectiveOperationException {
        var mob = HostedMob1122.in(Monsters1122.Zombie.class, BlocksLevel.of(Map.of()).withWorldData().withDamage());
        if (knows) mob.getAttributeMap().registerAttribute(new RangedAttribute(null, Focus1122.NAME, 10, 0, 100));
        return mob;
    }

    private static void change(Monsters1122.Zombie mob, EquipmentSlot slot, ItemStack from, ItemStack to) {
        OwnModifiers1122.changed(new LivingEquipmentChangeEvent(HostedMob1122.host(mob), slot, from, to));
    }

    private static double power(Monsters1122.Zombie mob) {
        return mob.getAttributeMap().getAttributeInstanceByName(Focus1122.NAME).getAttributeValue();
    }

    @Test
    void heldItCountsAndLaidAsideNot() throws ReflectiveOperationException {
        var mob = mob(true);
        change(mob, EquipmentSlot.MAINHAND, ItemStack.EMPTY, focus);
        assertEquals(15, power(mob));
        change(mob, EquipmentSlot.MAINHAND, focus, focus.copyWithCount(2));
        assertEquals(15, power(mob), "once, however often the stack changes");
        change(mob, EquipmentSlot.MAINHAND, focus, ItemStack.EMPTY);
        assertEquals(10, power(mob));
    }

    @Test
    void wornAndHeldAddUp() throws ReflectiveOperationException {
        var mob = mob(true);
        change(mob, EquipmentSlot.CHEST, ItemStack.EMPTY, robe);
        assertEquals(12, power(mob));
        change(mob, EquipmentSlot.MAINHAND, ItemStack.EMPTY, focus);
        assertEquals(17, power(mob));
        change(mob, EquipmentSlot.CHEST, robe, ItemStack.EMPTY);
        assertEquals(15, power(mob));
    }

    @Test
    void armourInTheHandGivesNothing() throws ReflectiveOperationException {
        var mob = mob(true);
        change(mob, EquipmentSlot.MAINHAND, ItemStack.EMPTY, robe);
        assertEquals(10, power(mob));
    }

    @Test
    void oneWhoDoesNotKnowTheAttributeIsLeftAlone() throws ReflectiveOperationException {
        var mob = mob(false);
        change(mob, EquipmentSlot.MAINHAND, ItemStack.EMPTY, focus);
        assertEquals(null, mob.getAttributeMap().getAttributeInstanceByName(Focus1122.NAME));
    }
}
