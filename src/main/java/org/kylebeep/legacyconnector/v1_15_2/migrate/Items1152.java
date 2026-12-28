package org.kylebeep.legacyconnector.v1_15_2.migrate;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.IShearable;

/** Forward stage A0 (1.15.2), items: model properties added by the item itself, and Forge 31's shearing without a player. */
public final class Items1152 {
    private Items1152() {}

    /** 1.15's {@code item.getPropertyGetter(id)}: null without one, and on a dedicated server. */
    public static LegacyItemProperty1152 getProperty(Item item, Identifier id) {
        return FMLEnvironment.getDist().isClient() ? Client1152.getProperty(item, id) : null;
    }

    /** 1.15's {@code item.addPropertyOverride(id, getter)} (1.16: {@code ItemProperties.register} on the client only); a dedicated server has no models. */
    public static void addProperty(Item item, Identifier id, LegacyItemProperty1152 getter) {
        ADDED.computeIfAbsent(item, i -> new java.util.concurrent.ConcurrentHashMap<>()).put(id, getter);
        if (FMLEnvironment.getDist().isClient()) Client1152.addProperty(item, id, getter);
    }

    /** Forge 31's {@code isShearable(stack, reader, pos)}. */
    public static boolean isShearable(IShearable target, ItemStack shears, LevelReader reader, BlockPos pos) {
        Level level = Dims1152.levelOf(reader);
        return level != null && target.isShearable(null, shears, level, pos);
    }

    /** Forge 31's {@code onSheared(stack, world, pos, fortune)}; 1.21.1 reads the fortune from the shears. */
    public static List<ItemStack> onSheared(IShearable target, ItemStack shears, LevelAccessor accessor, BlockPos pos, int fortune) {
        Level level = Dims1152.levelOf(accessor);
        return level == null ? List.of() : target.onSheared(null, shears, level, pos);
    }

    /** 1.15's {@code attackSpeed} field of the tool classes: the attack speed the item was made with, now one of its default attribute modifiers. */
    public static float attackSpeed(Item item) {
        double[] speed = {0};
        item.components().getOrDefault(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS, net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY)
                .forEach(net.minecraft.world.entity.EquipmentSlot.MAINHAND, (attribute, modifier) -> {
                    if (attribute.is(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_SPEED)) speed[0] += modifier.amount();
                });
        return (float) speed[0];
    }

    /** The getters mods added, by item: a dedicated server has no model properties, but a mod may ask there whether an item has one. */
    private static final java.util.Map<Item, java.util.Map<Identifier, LegacyItemProperty1152>> ADDED = new java.util.concurrent.ConcurrentHashMap<>();

    /** 1.14/1.15's {@code Item.properties}: the getters mods added to the item; a name asked for is looked up among the game's own too. */
    public static java.util.Map<Identifier, LegacyItemProperty1152> properties(Item item) {
        return new java.util.AbstractMap<>() {
            @Override
            public LegacyItemProperty1152 get(Object id) {
                LegacyItemProperty1152 added = added(item).get(id);
                return added != null || !(id instanceof Identifier name) ? added : getProperty(item, name);
            }

            @Override
            public boolean containsKey(Object id) {
                return get(id) != null;
            }

            @Override
            public LegacyItemProperty1152 put(Identifier id, LegacyItemProperty1152 getter) {
                LegacyItemProperty1152 old = get(id);
                addProperty(item, id, getter);
                return old;
            }

            @Override
            public java.util.Set<Entry<Identifier, LegacyItemProperty1152>> entrySet() {
                return java.util.Collections.unmodifiableMap(added(item)).entrySet();
            }
        };
    }

    private static java.util.Map<Identifier, LegacyItemProperty1152> added(Item item) {
        return ADDED.getOrDefault(item, java.util.Map.of());
    }
}
