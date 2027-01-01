package org.kylebeep.legacyconnector.v1_12_2.entity;

import java.util.LinkedHashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.potion.Potion;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect;
import net.minecraft.world.entity.EquipmentSlot;

/**
 * What a living thing of 1.12.2 knows of itself while no entity of the game stands behind it: one made without a world, or in a world a mod made itself.
 * It goes over to the game's entity when there is one.
 */
public final class LivingWithoutHost1122 {
    public float health, absorption;
    public int arrows;
    /** By the number of the game's slot; null for an empty one. */
    public final ItemStack[] gear = new ItemStack[EquipmentSlot.values().length];
    public final Map<Potion, PotionEffect> effects = new LinkedHashMap<>();
}
