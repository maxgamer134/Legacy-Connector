package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.AttributeModifier;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemAdapter;
import testmod1710.Charms1710;

/** What an item says of the stack at hand is what the one who holds or wears it gets, every attribute of it. */
class HeldModifiers1710Test {
    private static OpenItemRegistry items;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
        items = OpenItemRegistry.open();
    }

    @AfterAll
    static void close() throws Exception {
        if (items != null) items.restore();
    }

    private static ItemStack stack(Item item, int count) throws ReflectiveOperationException {
        var properties = ItemBridge.class.getDeclaredMethod("properties", Item.class);
        properties.setAccessible(true);
        var variant = new LegacyItemAdapter(item, 0, (net.minecraft.world.item.Item.Properties) properties.invoke(null, item));
        item.mcc$variants.put(0, variant);
        return new ItemStack(variant, count);
    }

    private static ItemAttributeModifiers asked(ItemStack stack) {
        var event = new ItemAttributeModifierEvent(stack, stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY));
        HeldModifiers1710.onModifiers(event);
        return event.build();
    }

    private static ItemAttributeModifiers.Entry of(ItemAttributeModifiers all, Holder<Attribute> attribute) {
        var found = all.modifiers().stream().filter(e -> e.attribute().equals(attribute)).toList();
        assertEquals(true, found.size() < 2, "once each: " + found);
        return found.isEmpty() ? null : found.get(0);
    }

    @Test
    void theStackAtHandIsAsked() throws ReflectiveOperationException {
        var item = new Charms1710.Charm();
        var one = asked(stack(item, 1));
        assertEquals(3, of(one, Attributes.ATTACK_DAMAGE).modifier().amount());
        assertNull(of(one, Attributes.MOVEMENT_SPEED));
        var five = asked(stack(item, 5));
        assertEquals(7, of(five, Attributes.ATTACK_DAMAGE).modifier().amount());
        var quick = of(five, Attributes.MOVEMENT_SPEED);
        assertEquals(0.5, quick.modifier().amount());
        assertEquals(net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, quick.modifier().operation());
        assertEquals(EquipmentSlotGroup.MAINHAND, quick.slot());
        assertEquals(AttributeModifier.mcc$id(Charms1710.SPEED), quick.modifier().id());
    }

    @Test
    void modifiersWrittenToTheStackStandInTheirPlace() throws ReflectiveOperationException {
        var stack = stack(new Charms1710.Charm(), 5);
        stack.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        assertEquals(0, asked(stack).modifiers().size());
    }

    @Test
    void aWornPieceKeepsItsArmour() throws ReflectiveOperationException {
        var all = asked(stack(new Charms1710.Plate(), 1));
        assertEquals(EquipmentSlotGroup.CHEST, of(all, Attributes.ARMOR).slot());
        var strong = of(all, Attributes.ATTACK_DAMAGE);
        assertEquals(4, strong.modifier().amount());
        assertEquals(EquipmentSlotGroup.CHEST, strong.slot());
    }

    @Test
    void anItemThatSaysNothingIsLeftAlone() throws ReflectiveOperationException {
        assertEquals(0, asked(stack(new Item(), 1)).modifiers().size());
        assertEquals(0, asked(new ItemStack(net.minecraft.world.item.Items.APPLE)).modifiers().size());
    }
}
