package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.List;
import java.util.Set;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.EnchantWithLevelsFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctions;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.providers.number.NumberProvider;

/**
 * {@code EnchantWithLevelsFunction} built by a mod's code (1.14.4 to 1.20.1). Its {@code treasure} switch chose between the enchantments of the enchanting
 * table (discoverable, no treasure: {@code #minecraft:in_enchanting_table}) and every discoverable one ({@code #minecraft:on_random_loot}); 1.21.1 takes
 * the set and needs the registries for it. Built while there are none (a mod's loot of common setup), the set is looked up when the loot rolls, as in
 * {@link RollTimeEnchantRandomly1201}; such a function is never written to a data pack.
 */
public final class RollTimeEnchantWithLevels1201 extends LootItemConditionalFunction {
    private final NumberProvider levels;
    private final boolean treasure;

    RollTimeEnchantWithLevels1201(List<LootItemCondition> conditions, NumberProvider levels, boolean treasure) {
        super(conditions);
        this.levels = levels;
        this.treasure = treasure;
    }

    @Override
    public LootItemFunctionType<? extends LootItemConditionalFunction> getType() {
        return LootItemFunctions.ENCHANT_WITH_LEVELS;
    }

    @Override
    public Set<LootContextParam<?>> getReferencedContextParams() {
        return levels.getReferencedContextParams();
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        return resolved(context.getLevel().registryAccess(), List.of()).apply(stack, context);
    }

    LootItemFunction resolved(HolderLookup.Provider registries, List<LootItemCondition> conditions) {
        var builder = new EnchantWithLevelsFunction.Builder(levels).withOptions(registries.lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(treasure ? EnchantmentTags.ON_RANDOM_LOOT : EnchantmentTags.IN_ENCHANTING_TABLE));
        for (LootItemCondition condition : conditions) builder.when(() -> condition);
        return builder.build();
    }

    /** The builder the mod gets: vanilla's function when the registries are there, else the one above. */
    public static final class Builder extends EnchantWithLevelsFunction.Builder {
        private final NumberProvider levels;
        private boolean treasure;

        Builder(NumberProvider levels) {
            super(levels);
            this.levels = levels;
        }

        Builder allowTreasure() {
            treasure = true;
            return this;
        }

        @Override
        public LootItemFunction build() {
            var function = new RollTimeEnchantWithLevels1201(getConditions(), levels, treasure);
            var provider = MigrateContext.provider();
            return provider == null || provider.lookup(Registries.ENCHANTMENT).isEmpty() ? function : function.resolved(provider, getConditions());
        }
    }
}
