package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.SharedConstants;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorMaterials;
import net.minecraft.world.item.crafting.Ingredient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The second texture of an old mod's dyeable armour. */
class ArmorOverlay1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void theOverlayIsNamedAsForgeNamedIt() {
        ArmorMaterial own = ArmorCompat.holder(new LegacyArmorMaterial() {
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
                return null;
            }

            public Ingredient getRepairIngredient() {
                return Ingredient.EMPTY;
            }

            public String getName() {
                return "example:robe";
            }

            public float getToughness() {
                return 0;
            }

            public float getKnockbackResistance() {
                return 0;
            }
        }).value();
        ArmorMaterial.Layer overlay = ArmorCompat.overlay(own);
        assertEquals(Identifier.fromNamespaceAndPath("example", "textures/models/armor/robe_layer_1_overlay.png"), overlay.texture(false));
        assertSame(overlay, ArmorCompat.overlay(own));
        assertTrue(ArmorCompat.isOverlay(own, overlay));
        assertFalse(ArmorCompat.isOverlay(own, own.layers().get(0)));
        // leather names both of its layers itself
        ArmorMaterial leather = ArmorMaterials.LEATHER.value();
        assertNull(ArmorCompat.overlay(leather));
        assertTrue(ArmorCompat.isOverlay(leather, leather.layers().get(1)));
    }
}
