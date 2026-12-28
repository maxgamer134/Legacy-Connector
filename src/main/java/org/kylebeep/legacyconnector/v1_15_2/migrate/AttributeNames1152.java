package org.kylebeep.legacyconnector.v1_15_2.migrate;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_20_1.migrate.EntityCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MiddleCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat;

/**
 * Attributes by their name, as up to 1.15 ({@code generic.maxHealth}, a mod's own {@code tconstruct.reach}): 1.16 made them a registry. The forward rows
 * of an attribute map's lookup by name, an item's modifier by name, and the map a mod makes for itself.
 */
public final class AttributeNames1152 {
    /** Names whose attribute is not just the snake case form of them in the game's own namespace. */
    private static final Map<String, String> MOVED = Map.of("horse.jumpStrength", "minecraft:generic.jump_strength",
            "horse.jump_strength", "minecraft:generic.jump_strength", "minecraft:horse.jump_strength", "minecraft:generic.jump_strength",
            "generic.reachDistance", "minecraft:player.block_interaction_range", "forge.swimSpeed", "neoforge:swim_speed",
            "forge.entity_gravity", "minecraft:generic.gravity", "forge.nameTagDistance", "neoforge:nametag_distance");

    private AttributeNames1152() {}

    /** The attribute's id for a name of the game or of Forge, or null for a name that is no id at all. */
    static Identifier id(String name) {
        String moved = MOVED.get(name);
        return Identifier.tryParse(moved != null ? moved : name.replaceAll("([a-z])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT));
    }

    /** The attribute of that name: the game's, else the one a mod made with it (its name is its translation key now). Null when there is none. */
    public static Holder<Attribute> find(String name) {
        if (name == null) return null;
        Identifier id = id(name);
        Holder<Attribute> known = id == null ? null : BuiltInRegistries.ATTRIBUTE.get(id).orElse(null);
        if (known != null) return known;
        return BuiltInRegistries.ATTRIBUTE.listElements().filter(h -> h.value().getDescriptionId().equals(name)).findFirst().orElse(null);
    }

    /** {@code attributes.getInstance(name)}: null for an attribute the entity does not have, as before. */
    public static AttributeInstance getInstance(AttributeMap attributes, String name) {
        Holder<Attribute> attribute = find(name);
        return attribute == null || !attributes.hasAttribute(attribute) ? null : attributes.getInstance(attribute);
    }

    /**
     * {@code new AttributeMap()}: a map of a mod's own (to work out an item's damage), empty until it registered what it needs. 1.21.1's map knows the
     * attributes of its supplier only, so this one knows them all, each at its default value until it is used.
     */
    public static AttributeMap newMap() {
        AttributeSupplier.Builder all = AttributeSupplier.builder();
        BuiltInRegistries.ATTRIBUTE.listElements().forEach(all::add);
        return new AttributeMap(all.build());
    }

    /** {@code stack.addAttributeModifier(name, modifier, slot)}; a name nothing registered did nothing in the game either. */
    public static void addAttributeModifier(ItemStack stack, String name, AttributeModifier modifier, EquipmentSlot slot) {
        Holder<Attribute> attribute = find(name);
        if (attribute == null) return;
        EquipmentSlotGroup group = slot == null ? EquipmentSlotGroup.ANY : EquipmentSlotGroup.bySlot(slot);
        stack.set(DataComponents.ATTRIBUTE_MODIFIERS, stack.getAttributeModifiers().withModifierAdded(attribute, modifier, group));
    }

    /** {@code item.getAttributeModifiers(slot)}, a mod's {@code super} call most of all: a new map by name, which the mod adds to and removes from. */
    public static Multimap<String, AttributeModifier> defaultModifiers(Item item, EquipmentSlot slot) {
        return byName(EntityCompat.defaultAttributeModifiers(item, slot));
    }

    /** {@code item.getAttributeModifiers(slot, stack)}. */
    public static Multimap<String, AttributeModifier> itemModifiers(Item item, EquipmentSlot slot, ItemStack stack) {
        return byName(MiddleCompat.getAttributeModifiers(item, slot, stack));
    }

    /** {@code super.getAttributeModifiers(slot, stack)}. */
    public static Multimap<String, AttributeModifier> superItemModifiers(Item item, EquipmentSlot slot, ItemStack stack) {
        return byName(MiddleCompat.superAttributeModifiers(item, slot, stack));
    }

    /** {@code stack.getAttributeModifiers(slot)}. */
    public static Multimap<String, AttributeModifier> stackModifiers(ItemStack stack, EquipmentSlot slot) {
        return byName(MiscCompat.getAttributeModifiers(stack, slot));
    }

    /** The keys are what {@code attribute.getName()} answers these mods; a mod's own map has names already. */
    private static Multimap<String, AttributeModifier> byName(Multimap<?, AttributeModifier> modifiers) {
        Multimap<String, AttributeModifier> out = HashMultimap.create();
        if (modifiers != null) modifiers.forEach((key, modifier) -> out.put(key instanceof Attribute a ? a.getDescriptionId() : (String) key, modifier));
        return out;
    }
}
