package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.lang.reflect.Constructor;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.ValidationContext;
import net.minecraft.world.level.storage.loot.entries.EntryGroup;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer;
import net.minecraft.world.level.storage.loot.entries.SequentialEntry;
import net.minecraft.world.level.storage.loot.entries.TagEntry;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSet;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.providers.number.BinomialDistributionGenerator;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.world.level.storage.loot.providers.number.NumberProvider;
import org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171;

/**
 * 1.16's loot API where 1.17-1.20.5 changed it:
 * <ul>
 * <li>{@code new EntryGroup(entries, conditions)} / {@code new SequentialEntry(...)} took arrays; 1.20.5 takes lists and made the constructors
 * package-private (the builders call them);</li>
 * <li>{@code LootTable.createStackSplitter(consumer)}: stacks above their maximum size are handed on in full stacks (1.21.1's form also wants a
 * level, for the feature flags of the item; 1.16 had none);</li>
 * <li>{@code new ValidationContext(params, conditionLookup, tableLookup)}: 1.20.2 resolves references through the registries: the server's loot
 * registries when a server runs, none otherwise;</li>
 * <li>{@code TagEntry.expandTag(tag)}: the tag by its name (a 1.16 named tag);</li>
 * <li>{@code BinomialDistributionGenerator.n} / {@code p}: 1.16's int and float, number providers now (their constant value; 0 for a provider that
 * needs a loot context).</li>
 * </ul>
 */
public final class Loot1165 {
    private Loot1165() {}

    public static EntryGroup entryGroup(LootPoolEntryContainer[] entries, LootItemCondition[] conditions) {
        return construct(EntryGroup.class, entries, conditions);
    }

    public static SequentialEntry sequentialEntry(LootPoolEntryContainer[] entries, LootItemCondition[] conditions) {
        return construct(SequentialEntry.class, entries, conditions);
    }

    private static <T> T construct(Class<T> type, LootPoolEntryContainer[] entries, LootItemCondition[] conditions) {
        try {
            Constructor<T> c = type.getDeclaredConstructor(List.class, List.class);
            c.setAccessible(true);
            return c.newInstance(List.of(entries), List.of(conditions));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("No (List, List) constructor of " + type.getName(), e);
        }
    }

    public static Consumer<ItemStack> createStackSplitter(Consumer<ItemStack> output) {
        return stack -> {
            if (stack.getCount() < stack.getMaxStackSize()) {
                output.accept(stack);
                return;
            }
            int count = stack.getCount();
            while (count > 0) {
                ItemStack part = stack.copyWithCount(Math.min(stack.getMaxStackSize(), count));
                count -= part.getCount();
                output.accept(part);
            }
        };
    }

    public static ValidationContext validationContext(LootContextParamSet params, Function<Identifier, LootItemCondition> conditions,
            Function<Identifier, LootTable> tables) {
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        ProblemReporter.Collector problems = new ProblemReporter.Collector();
        return server == null ? new ValidationContext(problems, params) : new ValidationContext(problems, params, server.reloadableRegistries().lookup());
    }

    @SuppressWarnings("unchecked")
    public static LootPoolSingletonContainer.Builder<?> expandTag(Tag1171<?> tag) {
        if (!(tag instanceof Tag1171.Named<?> named))
            throw new IllegalArgumentException("A loot tag entry needs a named item tag (1.18 loot tables name their tags): " + tag);
        return TagEntry.expandTag(TagKey.create(Registries.ITEM, named.getName()));
    }

    public static int binomialN(BinomialDistributionGenerator generator) {
        return (int) constant(generator.n());
    }

    public static float binomialP(BinomialDistributionGenerator generator) {
        return constant(generator.p());
    }

    private static float constant(NumberProvider provider) {
        return provider instanceof ConstantValue c ? c.value() : 0.0F;
    }
}
