package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.RangedAttribute;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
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
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemAdapter;
import org.kylebeep.legacyconnector.v1_7_10.bridge.OwnModifiers1710;
import testmod1710.Focus1710;
import testmod1710.Monsters1710;

/** A mod's own attribute, changed by what its owner holds or wears. */
class OwnModifiers1710Test {
    private static OpenItemRegistry items;
    private static ItemStack focus, robe;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.living();
        TestComponents.bindLegacyMeta();
        items = OpenItemRegistry.open();
        focus = stack(new Focus1710.Focus());
        robe = stack(new Focus1710.Robe());
    }

    @AfterAll
    static void close() throws Exception {
        if (items != null) items.restore();
    }

    private static ItemStack stack(Item item) {
        var variant = new LegacyItemAdapter(item, 0, new net.minecraft.world.item.Item.Properties());
        item.mcc$variants.put(0, variant);
        return new ItemStack(variant);
    }

    private static Monsters1710.Zombie mob(boolean knows) throws ReflectiveOperationException {
        var mob = HostedMob1710.in(Monsters1710.Zombie.class, BlocksLevel.of(Map.of()).withWorldData().withDamage());
        if (knows) mob.getAttributeMap().registerAttribute(new RangedAttribute(Focus1710.NAME, 10, 0, 100));
        return mob;
    }

    private static void change(Monsters1710.Zombie mob, EquipmentSlot slot, ItemStack from, ItemStack to) {
        OwnModifiers1710.changed(new LivingEquipmentChangeEvent(HostedMob1710.host(mob), slot, from, to));
    }

    private static double power(Monsters1710.Zombie mob) {
        return mob.getAttributeMap().getAttributeInstanceByName(Focus1710.NAME).getAttributeValue();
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
        assertEquals(null, mob.getAttributeMap().getAttributeInstanceByName(Focus1710.NAME));
    }
}
