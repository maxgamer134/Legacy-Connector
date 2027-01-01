package org.kylebeep.legacyconnector.v1_20_1.compat.ironsspells;

import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import io.redspace.ironsspellbooks.registries.ItemRegistry;
import io.redspace.ironsspellbooks.util.ModTags;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.Tags;

/**
 * The 1.20.1 enum of the same name, with its values. The 1.21.1 build has registry entries instead, and other numbers: one entry for all the schools, an
 * enchantment value of 20 or 40 where every material had 15, no attributes. An add-on's armour made of one of these keeps what it had.
 * Minecraft's and the mod's own things are asked for on first use: an add-on may name a material before those classes may load.
 */
public enum ExtendedArmorMaterials implements SpellArmorMaterial {
    TARNISHED("tarnished", 25, () -> makeArmorMap(0, 0, 0, 0), () -> SoundEvents.ARMOR_EQUIP_DIAMOND, 0, 0, () -> Ingredient.of(Items.IRON_INGOT), a -> {
        a.add(AttributeRegistry.MAX_MANA, 150, Operation.ADD_VALUE);
        a.add(AttributeRegistry.MANA_REGEN, 0.25, Operation.ADD_MULTIPLIED_TOTAL);
        a.add(Attributes.ATTACK_DAMAGE, -0.15, Operation.ADD_MULTIPLIED_TOTAL);
    }),
    DEV("dev", 25, () -> makeArmorMap(0, 0, 0, 20), () -> SoundEvents.ARMOR_EQUIP_DIAMOND, 0, 0, () -> Ingredient.of(Items.GOLD_INGOT), a -> {
        a.add(AttributeRegistry.MAX_MANA, 10000, Operation.ADD_VALUE);
        a.add(AttributeRegistry.COOLDOWN_REDUCTION, 0.75, Operation.ADD_MULTIPLIED_TOTAL);
        a.add(AttributeRegistry.SPELL_POWER, 1, Operation.ADD_MULTIPLIED_TOTAL);
    }),
    WANDERING_MAGICIAN("wandering_magician", 10, () -> makeArmorMap(2, 5, 6, 2), () -> SoundEvents.ARMOR_EQUIP_LEATHER, 0, 0, () -> Ingredient.of(Items.LEATHER),
            a -> a.add(AttributeRegistry.MAX_MANA, 25, Operation.ADD_VALUE)),
    PUMPKIN("pumpkin", 33, ExtendedArmorMaterials::schoolArmorMap, () -> SoundEvents.ARMOR_EQUIP_TURTLE, 0, 0, () -> Ingredient.of(Items.HAY_BLOCK),
            a -> a.add(AttributeRegistry.MAX_MANA, 75, Operation.ADD_VALUE)),
    PYROMANCER("pyromancer", () -> AttributeRegistry.FIRE_SPELL_POWER),
    ARCHEVOKER("archevoker", () -> AttributeRegistry.EVOCATION_SPELL_POWER),
    CULTIST("cultist", () -> AttributeRegistry.BLOOD_SPELL_POWER),
    PRIEST("priest", () -> AttributeRegistry.HOLY_SPELL_POWER),
    CRYOMANCER("cryomancer", () -> AttributeRegistry.ICE_SPELL_POWER),
    SHADOWWALKER("shadowwalker", () -> AttributeRegistry.ENDER_SPELL_POWER),
    PLAGUED("plagued", () -> AttributeRegistry.NATURE_SPELL_POWER),
    ELECTROMANCER("electromancer", () -> AttributeRegistry.LIGHTNING_SPELL_POWER),
    NETHERITE_BATTLEMAGE("netherite", 38, ExtendedArmorMaterials::schoolArmorMap, () -> SoundEvents.ARMOR_EQUIP_NETHERITE, 3, 0, () -> Ingredient.of(Tags.Items.INGOTS_NETHERITE), a -> {
        a.add(AttributeRegistry.MAX_MANA, 125, Operation.ADD_VALUE);
        a.add(AttributeRegistry.SPELL_POWER, 0.05, Operation.ADD_MULTIPLIED_BASE);
    }),
    PALADIN("paladin", 40, ExtendedArmorMaterials::schoolArmorMap, () -> SoundEvents.ARMOR_EQUIP_NETHERITE, 4, 0.4F, () -> Ingredient.of(ModTags.MITHRIL_INGOT), a -> {
        a.add(AttributeRegistry.MAX_MANA, 150, Operation.ADD_VALUE);
        a.add(AttributeRegistry.SPELL_POWER, 0.1, Operation.ADD_MULTIPLIED_BASE);
    }),
    INFERNAL_SORCERER("infernal_sorcerer", 40, ExtendedArmorMaterials::schoolArmorMap, () -> SoundEvents.ARMOR_EQUIP_NETHERITE, 0, 0, () -> Ingredient.of(ModTags.MITHRIL_INGOT), a -> {
        a.add(AttributeRegistry.MAX_MANA, 150, Operation.ADD_VALUE);
        a.add(AttributeRegistry.SPELL_POWER, 0.1, Operation.ADD_MULTIPLIED_BASE);
    }),
    BOOTS_OF_SPEED("speed_boots", 40, ExtendedArmorMaterials::schoolArmorMap, () -> SoundEvents.ARMOR_EQUIP_LEATHER, 0, 0, () -> Ingredient.of(ModTags.MITHRIL_INGOT), a -> {
        a.add(AttributeRegistry.MAX_MANA, 150, Operation.ADD_VALUE);
        a.add(AttributeRegistry.SPELL_POWER, 0.1, Operation.ADD_MULTIPLIED_BASE);
        a.add(AttributeRegistry.CASTING_MOVESPEED, 0.6, Operation.ADD_MULTIPLIED_BASE);
        a.add(Attributes.MOVEMENT_SPEED, 0.25, Operation.ADD_MULTIPLIED_BASE);
    }),
    WIZARD("wizard", 38, ExtendedArmorMaterials::schoolArmorMap, () -> SoundEvents.ARMOR_EQUIP_LEATHER, 0, 0, () -> Ingredient.of(ItemRegistry.MAGIC_CLOTH.get()), a -> {
        a.add(AttributeRegistry.MAX_MANA, 125, Operation.ADD_VALUE);
        a.add(AttributeRegistry.SPELL_POWER, 0.05, Operation.ADD_MULTIPLIED_BASE);
    });

    private final String name;
    private final int durabilityMultiplier;
    private final Supplier<EnumMap<ArmorItem.Type, Integer>> defense;
    private final Supplier<Holder<SoundEvent>> sound;
    private final float toughness;
    private final float knockbackResistance;
    private final Supplier<Ingredient> repair;
    private final Consumer<Gives> gives;
    private EnumMap<ArmorItem.Type, Integer> protection;
    private Ingredient repairIngredient;
    private Map<Attribute, AttributeModifier> attributes;

    ExtendedArmorMaterials(String name, int durabilityMultiplier, Supplier<EnumMap<ArmorItem.Type, Integer>> defense, Supplier<Holder<SoundEvent>> sound, float toughness,
            float knockbackResistance, Supplier<Ingredient> repair, Consumer<Gives> gives) {
        this.name = name;
        this.durabilityMultiplier = durabilityMultiplier;
        this.defense = defense;
        this.sound = sound;
        this.toughness = toughness;
        this.knockbackResistance = knockbackResistance;
        this.repair = repair;
        this.gives = gives;
    }

    /** One of the eight schools' robes: they differ in the name and the school. */
    ExtendedArmorMaterials(String name, Supplier<Holder<Attribute>> school) {
        this(name, 38, ExtendedArmorMaterials::schoolArmorMap, () -> SoundEvents.ARMOR_EQUIP_LEATHER, 0, 0, () -> Ingredient.of(ItemRegistry.MAGIC_CLOTH.get()), a -> {
            a.add(AttributeRegistry.MAX_MANA, 125, Operation.ADD_VALUE);
            a.add(school.get(), 0.1, Operation.ADD_MULTIPLIED_BASE);
            a.add(AttributeRegistry.SPELL_POWER, 0.05, Operation.ADD_MULTIPLIED_BASE);
        });
    }

    public static EnumMap<ArmorItem.Type, Integer> makeArmorMap(int helmet, int chestplate, int leggings, int boots) {
        EnumMap<ArmorItem.Type, Integer> map = new EnumMap<>(ArmorItem.Type.class);
        map.put(ArmorItem.Type.BOOTS, boots);
        map.put(ArmorItem.Type.LEGGINGS, leggings);
        map.put(ArmorItem.Type.CHESTPLATE, chestplate);
        map.put(ArmorItem.Type.HELMET, helmet);
        return map;
    }

    public static EnumMap<ArmorItem.Type, Integer> schoolArmorMap() {
        return makeArmorMap(3, 8, 6, 3);
    }

    private static int durability(EquipmentSlot slot) {
        return switch (slot) {
            case FEET -> 13;
            case LEGS -> 15;
            case CHEST -> 16;
            case HEAD -> 11;
            default -> throw new IllegalArgumentException("no armour slot: " + slot);
        };
    }

    public int getDurabilityForSlot(EquipmentSlot slot) {
        return durability(slot) * durabilityMultiplier;
    }

    @Override
    public int getDurabilityForType(ArmorItem.Type type) {
        return durability(type.getSlot()) * durabilityMultiplier;
    }

    private synchronized EnumMap<ArmorItem.Type, Integer> protection() {
        if (protection == null) protection = defense.get();
        return protection;
    }

    @Override
    public int getDefenseForType(ArmorItem.Type type) {
        return protection().get(type);
    }

    @Override
    public int getEnchantmentValue() {
        return 15;
    }

    @Override
    public SoundEvent getEquipSound() {
        return sound.get().value();
    }

    @Override
    public synchronized Ingredient getRepairIngredient() {
        if (repairIngredient == null) repairIngredient = repair.get();
        return repairIngredient;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public float getToughness() {
        return toughness;
    }

    @Override
    public float getKnockbackResistance() {
        return knockbackResistance;
    }

    @Override
    public synchronized Map<Attribute, AttributeModifier> getAdditionalAttributes() {
        if (attributes == null) {
            Gives made = new Gives();
            gives.accept(made);
            attributes = java.util.Collections.unmodifiableMap(made.map);
        }
        return attributes;
    }

    /** The attributes of one material, read when an item asks: the mod's own are not registered yet when the enum loads. */
    private static final class Gives {
        private final Map<Attribute, AttributeModifier> map = new LinkedHashMap<>();

        void add(Holder<Attribute> attribute, double amount, Operation operation) {
            ResourceLocation id = attribute.unwrapKey().orElseThrow().location();
            map.put(attribute.value(), new AttributeModifier(id, amount, operation));
        }
    }
}
