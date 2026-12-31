package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * The treasure flag of 1.20.1's {@code EnchantmentHelper.selectEnchantment} and {@code getAvailableEnchantmentResults}. 1.21.1 passes the candidate
 * enchantments as a stream in its place, which can be read once and which the method itself reads. {@code EnchantCandidates1201Mixin} wraps both methods:
 * the candidates are kept while the method runs, the method gets a fresh stream of them, and an old mod's hook asks for the flag at any point of it.
 */
public final class EnchantCandidates1201 {
    private EnchantCandidates1201() {}

    /** The candidates of the innermost of the two methods this thread runs; null outside of them. */
    private static final ThreadLocal<List<Holder<Enchantment>>> CANDIDATES = new ThreadLocal<>();

    /** Runs the method with a fresh stream of its candidates, which are kept meanwhile. */
    public static <T> T with(Stream<Holder<Enchantment>> candidates, Function<Stream<Holder<Enchantment>>, T> method) {
        if (candidates == null) return method.apply(null);
        List<Holder<Enchantment>> outer = CANDIDATES.get(), own = candidates.toList();
        CANDIDATES.set(own);
        try {
            return method.apply(own.stream());
        } finally {
            if (outer == null) CANDIDATES.remove();
            else CANDIDATES.set(outer);
        }
    }

    /** Whether the candidates include a treasure enchantment: loot that may roll one, not the enchanting table's list. The stream is not read. */
    public static boolean treasureOf(Stream<Holder<Enchantment>> candidates) {
        List<Holder<Enchantment>> own = CANDIDATES.get();
        return own != null && own.stream().anyMatch(h -> h.is(EnchantmentTags.TREASURE));
    }

    /**
     * {@code rewrap}: the candidates after a hook replaced the flag. Switched on, the treasure enchantments 1.20.1 let the method roll join them (those that
     * were discoverable: soul speed and swift sneak were not); switched off, the treasure ones go.
     */
    public static Stream<Holder<Enchantment>> withTreasure(Stream<Holder<Enchantment>> candidates, boolean treasure) {
        if (candidates == null || treasure == treasureOf(candidates)) return candidates;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (treasure && server == null) return candidates;
        List<Holder<Enchantment>> now = replaced(candidates.toList(), treasure, !treasure ? Stream.empty()
                : server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).listElements().map(h -> h));
        if (CANDIDATES.get() != null) CANDIDATES.set(now);
        return now.stream();
    }

    /** 1.20.1's {@code EnchantmentHelper.getAvailableEnchantmentResults(power, stack, allowTreasure)}, on either side. */
    public static List<EnchantmentInstance> results(int power, ItemStack stack, boolean allowTreasure) {
        var registry = MigrateContext.registries().registry(Registries.ENCHANTMENT);
        return registry.isEmpty() ? new ArrayList<>() : results(power, stack, rollable(registry.get().holders(), allowTreasure));
    }

    /** A list of its own: a mod takes out what it does not want. */
    static List<EnchantmentInstance> results(int power, ItemStack stack, Stream<Holder<Enchantment>> candidates) {
        return new ArrayList<>(EnchantmentHelper.getAvailableEnchantmentResults(power, stack, candidates));
    }

    /**
     * What a call with 1.20.1's treasure flag may roll: only discoverable enchantments (soul speed and swift sneak were not, nor is 1.21's wind burst, nor what a
     * mod says is not), and treasure ones only with the flag.
     */
    static Stream<Holder<Enchantment>> rollable(Stream<? extends Holder<Enchantment>> all, boolean allowTreasure) {
        return rollable(all, allowTreasure, h -> {
            LegacyEnchantment own = LegacyEnchantments.legacy(h);
            return own == null || own.mcc$isView() || own.isDiscoverable();
        });
    }

    static Stream<Holder<Enchantment>> rollable(Stream<? extends Holder<Enchantment>> all, boolean allowTreasure, java.util.function.Predicate<Holder<Enchantment>> discoverable) {
        return all.<Holder<Enchantment>>map(h -> h)
                .filter(h -> !h.is(EnchantmentTags.TREASURE) || allowTreasure && h.is(EnchantmentTags.ON_RANDOM_LOOT)).filter(discoverable);
    }

    static List<Holder<Enchantment>> replaced(List<Holder<Enchantment>> candidates, boolean treasure, Stream<Holder<Enchantment>> all) {
        List<Holder<Enchantment>> now = new ArrayList<>(candidates);
        if (!treasure) now.removeIf(h -> h.is(EnchantmentTags.TREASURE));
        else all.filter(h -> h.is(EnchantmentTags.TREASURE) && h.is(EnchantmentTags.ON_RANDOM_LOOT) && !now.contains(h)).toList().forEach(now::add);
        return now;
    }
}
