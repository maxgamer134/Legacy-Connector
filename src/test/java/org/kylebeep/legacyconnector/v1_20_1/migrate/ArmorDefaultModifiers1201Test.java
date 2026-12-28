package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.Multimap;
import java.lang.reflect.Field;
import java.util.IdentityHashMap;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.equipment.ArmorMaterials;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A 1.20.1 armour item's {@code defaultModifiers} multimap, read and written through {@link Round6Compat} (the widened field and accessor mixins). */
class ArmorDefaultModifiers1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /**
     * An armour item outside registration: the item registry is open (unfrozen, taking intrusive holders) only for the constructor call, then is as it
     * was; the item's holder is never registered and is dropped with the map.
     */
    private static ArmorItem helmet() throws Exception {
        Field frozen = MappedRegistry.class.getDeclaredField("frozen");
        frozen.setAccessible(true);
        Field intrusive = MappedRegistry.class.getDeclaredField("unregisteredIntrusiveHolders");
        intrusive.setAccessible(true);
        boolean wasFrozen = frozen.getBoolean(BuiltInRegistries.ITEM);
        Object before = intrusive.get(BuiltInRegistries.ITEM);
        frozen.setBoolean(BuiltInRegistries.ITEM, false);
        intrusive.set(BuiltInRegistries.ITEM, new IdentityHashMap<>());
        try {
            return new ArmorItem(ArmorMaterials.IRON, ArmorItem.Type.HELMET, new Item.Properties());
        } finally {
            intrusive.set(BuiltInRegistries.ITEM, before);
            frozen.setBoolean(BuiltInRegistries.ITEM, wasFrozen);
        }
    }

    @Test
    void anAddedModifierIsWornInTheArmoursSlotWithTheRegisteredAttribute() throws Exception {
        ArmorItem helmet = helmet();
        Multimap<Attribute, AttributeModifier> map = LinkedHashMultimap.create(Round6Compat.armorDefaultModifiers(helmet));
        int vanilla = map.size();
        assertTrue(map.containsKey(Attributes.ARMOR.value()), map.toString());
        map.put(Attributes.LUCK.value(), HolderCompat.newModifier(new UUID(1, 2), "luck", 2.0, AttributeModifier.Operation.ADD_VALUE));
        Round6Compat.setArmorDefaultModifiers(helmet, map);

        ItemAttributeModifiers now = helmet.getDefaultAttributeModifiers();
        assertEquals(vanilla + 1, now.modifiers().size());
        ItemAttributeModifiers.Entry luck = now.modifiers().stream().filter(e -> e.attribute().value() == Attributes.LUCK.value()).findFirst().orElseThrow();
        // the registered holder, which an entity's attribute map matches (a direct holder would not)
        assertSame(Attributes.LUCK.value(), luck.attribute().value());
        assertTrue(luck.attribute().is(Attributes.LUCK.unwrapKey().orElseThrow()), luck.attribute().toString());
        assertEquals(EquipmentSlotGroup.HEAD, luck.slot());
        assertEquals(2.0, luck.modifier().amount());
        // and it reads back as the 1.20.1 multimap
        assertTrue(Round6Compat.armorDefaultModifiers(helmet).containsKey(Attributes.LUCK.value()));
    }
}
