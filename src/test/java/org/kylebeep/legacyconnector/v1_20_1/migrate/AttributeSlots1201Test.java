package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.common.collect.Multimap;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * What legacy injections into the put-back {@code getAttributeModifiers(slot)} change reaches NeoForge's {@code ItemAttributeModifierEvent} for that slot
 * only, after the other listeners, whose modifiers stay.
 */
class AttributeSlots1201Test {
    @BeforeAll
    static void bootstrapMinecraft() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(
                java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static AttributeModifier mod(String id, double v) {
        return new AttributeModifier(ResourceLocation.fromNamespaceAndPath("test", id), v, AttributeModifier.Operation.ADD_VALUE);
    }

    /** A sword's own modifiers (the item's component, which a bare bootstrap does not bind). */
    private static ItemAttributeModifiers swordDefaults() {
        return ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE, mod("sword_damage", 5), EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ATTACK_SPEED, mod("sword_speed", -2.4), EquipmentSlotGroup.MAINHAND)
                .build();
    }

    @Test
    void whatTheInjectionAddsComesInForItsSlotAndOtherListenersStay() {
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        ItemAttributeModifierEvent event = new ItemAttributeModifierEvent(sword, swordDefaults());
        // another mod's listener ran before ours
        AttributeModifier other = mod("other_mod", 2);
        event.addModifier(Attributes.ARMOR, other, EquipmentSlotGroup.ANY);
        int before = event.getModifiers().size();
        // the legacy injection added an attack bonus for the main hand
        Multimap<Attribute, AttributeModifier> had = AttributeSlots1201.forSlot(event.getModifiers(), EquipmentSlot.MAINHAND);
        Multimap<Attribute, AttributeModifier> has = com.google.common.collect.ArrayListMultimap.create(had);
        AttributeModifier bonus = mod("infusion", 3);
        has.put(Attributes.ATTACK_DAMAGE.value(), bonus);
        AttributeSlots1201.apply(event, EquipmentSlot.MAINHAND, had, has);
        List<ItemAttributeModifiers.Entry> after = event.getModifiers();
        assertEquals(before + 1, after.size());
        assertTrue(after.stream().anyMatch(e -> e.modifier().equals(other) && e.slot() == EquipmentSlotGroup.ANY), "the other mod's modifier stays");
        assertTrue(after.stream().anyMatch(e -> e.modifier().equals(bonus) && e.slot() == EquipmentSlotGroup.MAINHAND));
        assertFalse(AttributeSlots1201.forSlot(after, EquipmentSlot.OFFHAND).containsValue(bonus), "only in its slot");
    }

    @Test
    void whatTheInjectionRemovesGoesAndAnUnchangedAnswerChangesNothing() {
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        ItemAttributeModifierEvent event = new ItemAttributeModifierEvent(sword, swordDefaults());
        List<ItemAttributeModifiers.Entry> start = List.copyOf(event.getModifiers());
        Multimap<Attribute, AttributeModifier> had = AttributeSlots1201.forSlot(event.getModifiers(), EquipmentSlot.MAINHAND);
        AttributeSlots1201.apply(event, EquipmentSlot.MAINHAND, had, com.google.common.collect.ArrayListMultimap.create(had));
        assertEquals(start, event.getModifiers());
        Multimap<Attribute, AttributeModifier> has = com.google.common.collect.ArrayListMultimap.create(had);
        has.removeAll(Attributes.ATTACK_SPEED.value());
        AttributeSlots1201.apply(event, EquipmentSlot.MAINHAND, had, has);
        assertTrue(event.getModifiers().stream().noneMatch(e -> e.attribute().is(Attributes.ATTACK_SPEED)));
        assertTrue(event.getModifiers().stream().anyMatch(e -> e.attribute().is(Attributes.ATTACK_DAMAGE)));
    }

    private static void withForge(java.util.function.Consumer<legacyconnector.v1_20_1.net.minecraftforge.event.ItemAttributeModifierEvent> handler,
            ItemAttributeModifierEvent event) {
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        bus.start();
        bus.addListener(legacyconnector.v1_20_1.net.minecraftforge.event.ItemAttributeModifierEvent.class, handler);
        try {
            AttributeSlots1201.postForge(event);
        } finally {
            bus.unregister(handler);
        }
    }

    /** Every stack's modifiers pass here: old events are made only for somebody who hears them. */
    @Test
    void nothingIsPostedWhileNobodyListens() {
        int[] asked = new int[1];
        class Counted extends ItemAttributeModifierEvent {
            Counted() {
                super(new ItemStack(Items.IRON_SWORD), swordDefaults());
            }

            @Override
            public ItemStack getItemStack() { // each old event takes the stack
                asked[0]++;
                return super.getItemStack();
            }
        }
        var event = new Counted();
        var start = List.copyOf(event.getModifiers());
        AttributeSlots1201.postForge(event);
        assertEquals(0, asked[0]);
        assertEquals(start, event.getModifiers());
        withForge(e -> {}, event);
        assertEquals(AttributeSlots1201.LEGACY_SLOTS.length, asked[0], "a handler that comes later is heard");
        assertEquals(start, event.getModifiers());
        asked[0] = 0;
        AttributeSlots1201.postForge(event);
        assertEquals(0, asked[0], "and gone again");
    }

    /** Forge 1.20.1's own event: asked for each slot, and armour bonuses count where the handler asked for them. */
    @Test
    void forgesEventIsPostedForEachSlot() {
        ItemAttributeModifierEvent event = new ItemAttributeModifierEvent(new ItemStack(Items.IRON_SWORD), swordDefaults());
        AttributeModifier boots = mod("boots", 2);
        List<EquipmentSlot> asked = new java.util.ArrayList<>();
        withForge(e -> {
            asked.add(e.getSlotType());
            assertEquals(e.getSlotType() == EquipmentSlot.MAINHAND ? 2 : 0, e.getModifiers().size());
            if (e.getSlotType() == EquipmentSlot.FEET) assertTrue(e.addModifier(Attributes.ARMOR.value(), boots));
            if (e.getSlotType() == EquipmentSlot.MAINHAND) assertEquals(1, e.removeAttribute(Attributes.ATTACK_SPEED.value()).size());
        }, event);
        assertEquals(List.of(AttributeSlots1201.LEGACY_SLOTS), asked);
        assertEquals(List.of(boots), List.copyOf(AttributeSlots1201.forSlot(event.getModifiers(), EquipmentSlot.FEET).values()));
        assertTrue(AttributeSlots1201.forSlot(event.getModifiers(), EquipmentSlot.CHEST).isEmpty());
        assertEquals(1, AttributeSlots1201.forSlot(event.getModifiers(), EquipmentSlot.MAINHAND).size());
    }

    /** A handler that never looks at the slot gave its modifier to all of them; the event of 1.21.1 takes an id once. */
    @Test
    void oneModifierForEverySlotCountsInEach() {
        ItemAttributeModifierEvent event = new ItemAttributeModifierEvent(new ItemStack(Items.IRON_SWORD), swordDefaults());
        AttributeModifier bonus = mod("everywhere", 3);
        withForge(e -> e.addModifier(Attributes.ARMOR.value(), bonus), event);
        for (EquipmentSlot slot : AttributeSlots1201.LEGACY_SLOTS) {
            var there = AttributeSlots1201.forSlot(event.getModifiers(), slot).get(Attributes.ARMOR.value());
            assertEquals(1, there.size(), slot.getName());
            assertEquals(bonus, there.iterator().next()); // with its own id: equipping two such pieces puts one in the other's place
        }
        assertEquals(8, event.build().modifiers().size());
    }

    /** 1.20.1's modifiers were equal by their id alone (read in {@code AttributeModifier.equals}). */
    @Test
    void anIdCountsOnceInASlot() {
        ItemAttributeModifierEvent event = new ItemAttributeModifierEvent(new ItemStack(Items.IRON_SWORD), swordDefaults());
        withForge(e -> {
            if (e.getSlotType() != EquipmentSlot.HEAD) return;
            assertTrue(e.addModifier(Attributes.ARMOR.value(), mod("same", 1)));
            assertFalse(e.addModifier(Attributes.ARMOR.value(), mod("same", 2)));
            assertTrue(e.addModifier(Attributes.ARMOR.value(), mod("other", 4)));
            assertTrue(e.removeModifier(Attributes.ARMOR.value(), mod("other", 9)));
        }, event);
        assertEquals(List.of(mod("same", 1)), List.copyOf(AttributeSlots1201.forSlot(event.getModifiers(), EquipmentSlot.HEAD).values()));
    }

    /** Fabric API's per-slot callback: what it does to the slot's map is done to the event, the other slots keep theirs. */
    @Test
    void aPerSlotCallbackChangesTheEvent() {
        ItemAttributeModifierEvent event = new ItemAttributeModifierEvent(new ItemStack(Items.IRON_SWORD), swordDefaults());
        AttributeModifier bonus = mod("callback", 3);
        List<EquipmentSlot> asked = new java.util.ArrayList<>();
        AttributeSlots1201.modify(event, (slot, modifiers) -> {
            asked.add(slot);
            if (slot != EquipmentSlot.MAINHAND) return;
            modifiers.removeAll(Attributes.ATTACK_SPEED.value());
            modifiers.put(Attributes.ARMOR.value(), bonus);
        });
        assertEquals(List.of(AttributeSlots1201.LEGACY_SLOTS), asked);
        Multimap<Attribute, AttributeModifier> main = AttributeSlots1201.forSlot(event.getModifiers(), EquipmentSlot.MAINHAND);
        assertEquals(List.of(bonus), List.copyOf(main.get(Attributes.ARMOR.value())));
        assertTrue(main.get(Attributes.ATTACK_SPEED.value()).isEmpty());
        assertEquals(1, main.get(Attributes.ATTACK_DAMAGE.value()).size());
        assertTrue(AttributeSlots1201.forSlot(event.getModifiers(), EquipmentSlot.HEAD).isEmpty());
    }
}
