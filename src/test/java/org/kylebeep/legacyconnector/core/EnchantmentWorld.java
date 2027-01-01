package org.kylebeep.legacyconnector.core;

import com.mojang.serialization.Lifecycle;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;

/** The registries of a world with a few enchantments, for tests without a server. {@link #join} makes it the current world, {@link #leave} leaves it. */
public final class EnchantmentWorld {
    private RegistryAccess access;

    public EnchantmentWorld(String... ids) {
        this(HolderSet.empty(), ids);
    }

    /** With enchantments that these items take. */
    public EnchantmentWorld(HolderSet<net.minecraft.world.item.Item> items, String... ids) {
        var enchantments = new MappedRegistry<>(Registries.ENCHANTMENT, Lifecycle.stable());
        var definition = Enchantment.definition(items, 1, 5, Enchantment.constantCost(1), Enchantment.constantCost(2), 1);
        for (String id : ids) {
            enchantments.register(key(id), new Enchantment(Component.literal(id), definition, HolderSet.empty(), DataComponentMap.EMPTY), RegistrationInfo.BUILT_IN);
        }
        enchantments.freeze();
        // every world has dimension types: an access without them does not count as a world's
        var dimensions = new MappedRegistry<>(Registries.DIMENSION_TYPE, Lifecycle.stable());
        dimensions.freeze();
        access = new RegistryAccess.ImmutableRegistryAccess(List.of(enchantments, dimensions)).freeze();
    }

    /** With the game's goat horns too. Not for a test that puts the game's own registries beside this world's: they have them already. */
    public EnchantmentWorld withHorns() {
        var all = new java.util.ArrayList<net.minecraft.core.Registry<?>>();
        access.registries().forEach(r -> all.add(r.value()));
        all.add(net.minecraft.core.registries.BuiltInRegistries.INSTRUMENT);
        access = new RegistryAccess.ImmutableRegistryAccess(all).freeze();
        return this;
    }

    public static ResourceKey<Enchantment> key(String id) {
        return ResourceKey.create(Registries.ENCHANTMENT, ResourceLocation.parse(id));
    }

    public EnchantmentWorld join() {
        MigrateContext.remember(access);
        return this;
    }

    public RegistryAccess access() {
        return access;
    }

    public static void leave() {
        MigrateContext.reset();
    }

    public Holder<Enchantment> holder(String id) {
        return access.registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(key(id));
    }

    /** What the game does to a stack (anvil, enchanting table): one enchantment set, the others kept; level 0 takes it away. */
    public void enchant(ItemStack stack, DataComponentType<ItemEnchantments> type, String id, int level) {
        var all = new ItemEnchantments.Mutable(stack.getOrDefault(type, ItemEnchantments.EMPTY));
        all.set(holder(id), level);
        stack.set(type, all.toImmutable());
    }

    public int level(ItemStack stack, DataComponentType<ItemEnchantments> type, String id) {
        return stack.getOrDefault(type, ItemEnchantments.EMPTY).getLevel(holder(id));
    }
}
