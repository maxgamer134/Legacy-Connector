package org.kylebeep.legacyconnector.fabric;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.SharedConstants;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.fabric.v1_16_5.LegacyServerStopCallback;
import org.kylebeep.legacyconnector.fabric.v1_16_5.LegacyServerTickCallback;
import org.kylebeep.legacyconnector.fabric.v1_20_1.FabricObjects;
import org.kylebeep.legacyconnector.v1_20_1.migrate.CritCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyFabricAttributeSource;
import org.kylebeep.legacyconnector.v1_20_1.migrate.OverrideHooks1201;

/** What translated Fabric mods get from the layer: the old tick and stop callbacks, and FabricItem's attribute modifiers (default and overridden). */
class FabricBehaviour1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void oldServerCallbacksFollowTheLifecycleEvents() {
        List<String> called = new ArrayList<>();
        LegacyServerTickCallback.EVENT.register(server -> called.add("tick"));
        LegacyServerStopCallback.EVENT.register(server -> called.add("stop"));
        ServerTickEvents.END_SERVER_TICK.invoker().onEndTick(null);
        ServerLifecycleEvents.SERVER_STOPPING.invoker().onServerStopping(null);
        assertEquals(List.of("tick", "stop"), called);
    }

    /** Armor keeps its values in what the item answers for a stack, not in the component: a super call must not come back empty. */
    @Test
    void theDefaultAttributeModifiersAreTheItemsOwnForTheSlot() {
        var chest = FabricObjects.attributeModifiers(Items.IRON_CHESTPLATE, new ItemStack(Items.IRON_CHESTPLATE), EquipmentSlot.CHEST);
        assertTrue(chest.containsKey(Attributes.ARMOR.value()), chest.toString());
        assertTrue(FabricObjects.attributeModifiers(Items.IRON_CHESTPLATE, new ItemStack(Items.IRON_CHESTPLATE), EquipmentSlot.MAINHAND).isEmpty());
        var sword = FabricObjects.attributeModifiers(Items.IRON_SWORD, new ItemStack(Items.IRON_SWORD), EquipmentSlot.MAINHAND);
        assertTrue(sword.containsKey(Attributes.ATTACK_DAMAGE.value()), sword.toString());
        assertFalse(sword.containsKey(Attributes.ARMOR.value()));
    }

    /** An item that overrides FabricItem.getAttributeModifiers answers with its own values, which replace the prototype's. */
    @Test
    void anItemsOwnAttributeOverrideReplacesThePrototypes() {
        class Gauntlet extends Item implements LegacyFabricAttributeSource {
            Gauntlet() {
                super(new Item.Properties().attributes(SwordItem.createAttributes(Tiers.IRON, 3, -2.4F)));
            }

            @Override
            public Multimap<Attribute, AttributeModifier> getAttributeModifiers(ItemStack stack, EquipmentSlot slot) {
                Multimap<Attribute, AttributeModifier> own = HashMultimap.create();
                if (slot == EquipmentSlot.OFFHAND) {
                    own.put(Attributes.ARMOR.value(), new AttributeModifier(ResourceLocation.fromNamespaceAndPath("mod", "gauntlet"), 4,
                            AttributeModifier.Operation.ADD_VALUE));
                }
                return own;
            }
        }
        ((MappedRegistry<Item>) BuiltInRegistries.ITEM).unfreeze(); // left open: other tests of this JVM make items they never register
        Item item = Registry.register(BuiltInRegistries.ITEM, ResourceLocation.fromNamespaceAndPath("mod", "gauntlet"), new Gauntlet());
        var event = new ItemAttributeModifierEvent(new ItemStack(item), item.components().get(DataComponents.ATTRIBUTE_MODIFIERS));
        OverrideHooks1201.onItemAttributes(event);
        assertEquals(1, event.getModifiers().size(), event.getModifiers().toString());
        var entry = event.getModifiers().get(0);
        assertEquals(Attributes.ARMOR.value(), entry.attribute().value());
        assertEquals(4, entry.modifier().amount());
        assertEquals(EquipmentSlotGroup.OFFHAND, entry.slot());
    }

    @Test
    void anOldEquipmentPredicateIsReadFromItsJson() {
        var predicate = CritCompat.equipmentFromJson(JsonParser.parseString("{\"head\":{\"items\":[\"minecraft:diamond_helmet\"]}}"));
        assertTrue(predicate.head().isPresent());
        assertTrue(predicate.head().get().test(new ItemStack(Items.DIAMOND_HELMET)));
        assertFalse(predicate.head().get().test(new ItemStack(Items.IRON_HELMET)));
    }
}
