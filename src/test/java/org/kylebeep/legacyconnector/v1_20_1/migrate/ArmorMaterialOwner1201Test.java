package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.SharedConstants;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** An armour material's entry belongs to the mod whose jar holds its class; horse armour's to the mod whose code makes the item. */
class ArmorMaterialOwner1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final class BaseMaterial implements LegacyArmorMaterial {
        public int getDurabilityForType(ArmorItem.Type type) {
            return 1;
        }

        public int getDefenseForType(ArmorItem.Type type) {
            return 1;
        }

        public int getEnchantmentValue() {
            return 1;
        }

        public SoundEvent getEquipSound() {
            return SoundEvents.ARMOR_EQUIP_IRON.value();
        }

        public Ingredient getRepairIngredient() {
            return Ingredient.EMPTY;
        }

        public String getName() {
            return "other:base";
        }

        public float getToughness() {
            return 0;
        }
    }

    /** Stands for a mod's own horse armour class. */
    private static final class OwnHorseArmor extends LegacyHorseArmorItem {
        OwnHorseArmor() {
            super(4, "gold", new Item.Properties());
        }
    }

    @Test
    void theClassSaysWhichModAnEntryBelongsTo() {
        var real = ArmorCompat.modOfClass;
        // no mod file holds a test's classes: these two stand for a mod's
        ArmorCompat.modOfClass = c -> c == BaseMaterial.class || c == OwnHorseArmor.class ? "basemod" : null;
        ((MappedRegistry<?>) BuiltInRegistries.ARMOR_MATERIAL).unfreeze();
        ((MappedRegistry<?>) BuiltInRegistries.ITEM).unfreeze();
        try {
            assertEquals("basemod:armormaterialowner1201test_basematerial", ArmorCompat.holder(new BaseMaterial()).getKey().location().toString());
            var horse = Registry.register(BuiltInRegistries.ITEM, ResourceLocation.fromNamespaceAndPath("test", "own_horse"), new OwnHorseArmor());
            assertEquals("basemod:horse_armor/gold", horse.getMaterial().getKey().location().toString());
        } finally {
            ArmorCompat.modOfClass = real;
        }
    }
}
