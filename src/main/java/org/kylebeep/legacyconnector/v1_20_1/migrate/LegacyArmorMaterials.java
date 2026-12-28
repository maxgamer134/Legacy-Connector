package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorMaterials;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * Stands in for the vanilla {@code ArmorMaterials} enum of 1.20.1: each constant wraps the 1.21.1 material of the same name. It is an enum, as the 1.20.1
 * class was, so mods that treat it as one ({@code defineEnum} config values, {@code EnumMap}s, {@code name()}, {@code ordinal()}) get the same answers:
 * the constants keep the 1.20.1 names and order.
 */
public enum LegacyArmorMaterials implements LegacyArmorMaterial, net.minecraft.util.StringRepresentable {
    LEATHER("leather", ArmorMaterials.LEATHER),
    CHAIN("chainmail", ArmorMaterials.CHAIN),
    IRON("iron", ArmorMaterials.IRON),
    GOLD("gold", ArmorMaterials.GOLD),
    DIAMOND("diamond", ArmorMaterials.DIAMOND),
    TURTLE("turtle", ArmorMaterials.TURTLE),
    NETHERITE("netherite", ArmorMaterials.NETHERITE);

    /** {@code ArmorMaterials.CODEC} (the 1.20.1 enum was a {@code StringRepresentable}): the materials by name, read in loot modifier and similar codecs. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static final net.minecraft.util.StringRepresentable.EnumCodec CODEC = MiscCompat.fromEnum(LegacyArmorMaterials::values);

    /** The private table of the 1.20.1 enum (base durability per slot), which mods read through an access transformer. */
    /** 1.16 to 1.19's {@code ArmorMaterials.HEALTH_PER_SLOT} (feet, legs, chest, head; mods read it through an access transformer). */
    public static final int[] HEALTH_PER_SLOT = {13, 15, 16, 11};

    public static final java.util.EnumMap<ArmorItem.Type, Integer> HEALTH_FUNCTION_FOR_TYPE = new java.util.EnumMap<>(ArmorItem.Type.class);

    static {
        HEALTH_FUNCTION_FOR_TYPE.put(ArmorItem.Type.BOOTS, 13);
        HEALTH_FUNCTION_FOR_TYPE.put(ArmorItem.Type.LEGGINGS, 15);
        HEALTH_FUNCTION_FOR_TYPE.put(ArmorItem.Type.CHESTPLATE, 16);
        HEALTH_FUNCTION_FOR_TYPE.put(ArmorItem.Type.HELMET, 11);
    }

    /** The 1.20.1 material name ({@code getName()}, {@code getSerializedName()}). */
    final String id;
    final Holder<ArmorMaterial> holder;

    LegacyArmorMaterials(String id, Holder<ArmorMaterial> holder) {
        this.id = id;
        this.holder = holder;
    }

    /** The multiplier vanilla used per material (the 1.21.1 record keeps no durability). */
    private int multiplier() {
        return switch (id) {
            case "leather" -> 5;
            case "chainmail" -> 15;
            case "iron" -> 15;
            case "gold" -> 7;
            case "diamond" -> 33;
            case "turtle" -> 25;
            default -> 37;
        };
    }

    @Override
    public int getDurabilityForType(ArmorItem.Type type) {
        return HEALTH_FUNCTION_FOR_TYPE.getOrDefault(type, 13) * multiplier();
    }

    @Override
    public int getDefenseForType(ArmorItem.Type type) {
        return holder.value().getDefense(type);
    }

    @Override
    public int getEnchantmentValue() {
        return holder.value().enchantmentValue();
    }

    @Override
    public SoundEvent getEquipSound() {
        return holder.value().equipSound().value();
    }

    @Override
    public Ingredient getRepairIngredient() {
        return holder.value().repairIngredient().get();
    }

    @Override
    public String getName() {
        return id;
    }

    @Override
    public String getSerializedName() {
        return id;
    }

    @Override
    public float getToughness() {
        return holder.value().toughness();
    }

    @Override
    public float getKnockbackResistance() {
        return holder.value().knockbackResistance();
    }
}
