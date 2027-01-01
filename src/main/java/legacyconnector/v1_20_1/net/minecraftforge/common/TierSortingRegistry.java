package legacyconnector.v1_20_1.net.minecraftforge.common;

import com.google.common.graph.ElementOrder;
import com.google.common.graph.GraphBuilder;
import com.google.common.graph.MutableGraph;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.loading.toposort.TopologicalSort;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.kylebeep.legacyconnector.v1_20_1.migrate.EntityCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.Round6Compat;

/**
 * Forge 1.20.1's tier ordering registry: the tiers mods register, sorted by the tiers each names as before and after it (a data pack can give the whole
 * order). A sorted tier does not drop the blocks of the tag of any tier after it. NeoForge 1.21.1 replaced the ordering by a tag of blocks per tier, which
 * the tiers get from this order ({@link org.kylebeep.legacyconnector.v1_20_1.migrate.TierTags1201}).
 */
public final class TierSortingRegistry {
    private static final Logger LOGGER = LogManager.getLogger();
    private static final Map<ResourceLocation, Tier> BY_NAME = new LinkedHashMap<>();
    private static final Map<Tier, ResourceLocation> NAMES = new HashMap<>();
    /** {before, after}: kept by name, a tier named here may be registered later or never. */
    private static final List<ResourceLocation[]> EDGES = new ArrayList<>();
    /** A data pack's order; dropped when a tier is registered after it was read. */
    private static List<Tier> dataOrder;
    private static volatile List<Tier> SORTED = List.of();

    static {
        process(Tiers.WOOD, "wood", List.of(), List.of());
        process(Tiers.GOLD, "gold", List.of("wood"), List.of("stone"));
        process(Tiers.STONE, "stone", List.of("wood"), List.of("iron"));
        process(Tiers.IRON, "iron", List.of("stone"), List.of("diamond"));
        process(Tiers.DIAMOND, "diamond", List.of("iron"), List.of("netherite"));
        process(Tiers.NETHERITE, "netherite", List.of("diamond"), List.of());
        recalculate();
    }

    private TierSortingRegistry() {}

    private static void process(Tier tier, String name, List<Object> after, List<Object> before) {
        process(tier, ResourceLocation.withDefaultNamespace(name), after, before);
    }

    private static void process(Tier tier, ResourceLocation name, List<Object> after, List<Object> before) {
        List<ResourceLocation[]> edges = new ArrayList<>();
        for (Object a : after) edges.add(new ResourceLocation[] {nameOf(a), name});
        for (Object b : before) edges.add(new ResourceLocation[] {name, nameOf(b)});
        BY_NAME.put(name, tier);
        NAMES.putIfAbsent(tier, name);
        EDGES.addAll(edges);
    }

    /** What a mod names a tier by: its id (as text too) or the tier itself. */
    private static ResourceLocation nameOf(Object entry) {
        if (entry instanceof String s) return ResourceLocation.parse(s);
        if (entry instanceof ResourceLocation id) return id;
        if (entry instanceof Tier tier) {
            return Objects.requireNonNull(NAMES.get(tier), "Can't have sorting dependencies for tiers not registered in the TierSortingRegistry");
        }
        throw new IllegalStateException("Invalid object type passed into the tier dependencies " + (entry == null ? null : entry.getClass()));
    }

    public static synchronized Tier registerTier(Tier tier, ResourceLocation name, List<Object> after, List<Object> before) {
        if (BY_NAME.containsKey(name)) return BY_NAME.get(name);
        process(tier, name, after, before);
        dataOrder = null;
        recalculate();   // Forge sorted when the data loaded; a mod that asks earlier gets the order so far
        return tier;
    }

    /** The data packs are read: Forge's order file, or null without one. */
    public static synchronized void sort(@Nullable JsonObject data) {
        dataOrder = null;
        if (data != null && data.size() > 0) {
            try {
                List<Tier> order = new ArrayList<>();
                for (JsonElement entry : GsonHelper.getAsJsonArray(data, "order")) {
                    ResourceLocation id = ResourceLocation.parse(entry.getAsString());
                    Tier tier = BY_NAME.get(id);
                    if (tier == null) throw new IllegalStateException("Tier not found with name " + id);
                    order.add(tier);
                }
                List<Tier> missing = BY_NAME.values().stream().filter(tier -> !order.contains(tier)).toList();
                if (!missing.isEmpty()) {
                    throw new IllegalStateException("Tiers missing from the ordered list: "
                            + missing.stream().map(tier -> Objects.toString(NAMES.get(tier))).collect(Collectors.joining(", ")));
                }
                dataOrder = List.copyOf(order);
            } catch (RuntimeException e) {
                LOGGER.error("Error parsing Tier sorting file forge:item_tier_ordering.json", e);
            }
        }
        recalculate();
    }

    /** Client: the order the server told. A tier only the server has cannot be asked about here. */
    static synchronized void follow(List<ResourceLocation> names) {
        List<Tier> order = new ArrayList<>();
        for (ResourceLocation name : names) {
            Tier tier = BY_NAME.get(name);
            if (tier == null) LOGGER.warn("The server sorts a tier this game does not have: {}", name);
            else order.add(tier);
        }
        dataOrder = List.copyOf(order);
        recalculate();
    }

    private static void recalculate() {
        if (dataOrder != null) {
            SORTED = dataOrder;
            return;
        }
        MutableGraph<Tier> graph = GraphBuilder.directed().nodeOrder(ElementOrder.insertion()).build();
        for (Tier tier : BY_NAME.values()) graph.addNode(tier);
        for (ResourceLocation[] edge : EDGES) {
            Tier before = BY_NAME.get(edge[0]);
            Tier after = BY_NAME.get(edge[1]);
            if (before == null || after == null) continue;
            if (before.equals(after)) LOGGER.error("The tier {} is sorted before or after itself", edge[0]);
            else graph.putEdge(before, after);
        }
        try {
            SORTED = Collections.unmodifiableList(TopologicalSort.topologicalSort(graph, null));
        } catch (IllegalArgumentException e) {
            LOGGER.error("The tiers cannot be sorted, they keep the last order that could: {}", e.getMessage());
        }
    }

    public static List<Tier> getSortedTiers() {
        return SORTED;
    }

    @Nullable
    public static synchronized Tier byName(ResourceLocation name) {
        return BY_NAME.get(name);
    }

    @Nullable
    public static synchronized ResourceLocation getName(Tier tier) {
        return NAMES.get(tier);
    }

    public static List<Tier> getTiersLowerThan(Tier tier) {
        return isTierSorted(tier) ? SORTED.stream().takeWhile(t -> t != tier).toList() : List.of();
    }

    public static boolean isTierSorted(Tier tier) {
        return getName(tier) != null;
    }

    public static boolean isCorrectTierForDrops(Tier tier, BlockState state) {
        if (!isTierSorted(tier)) {
            // a tier of a 1.21.1 mod has no level: its own tag tells
            java.util.OptionalInt level = EntityCompat.declaredTierLevel(tier);
            return level.isPresent() ? isCorrectTierVanilla(level.getAsInt(), state) : !state.is(tier.getIncorrectBlocksForDrops());
        }
        List<Tier> order = SORTED;
        for (int i = order.indexOf(tier) + 1; i < order.size(); i++) {
            TagKey<Block> tag = Round6Compat.tierTag(order.get(i));
            if (tag != null && state.is(tag)) return false;
        }
        return true;
    }

    private static boolean isCorrectTierVanilla(int level, BlockState state) {
        if (level < 3 && state.is(BlockTags.NEEDS_DIAMOND_TOOL)) return false;
        if (level < 2 && state.is(BlockTags.NEEDS_IRON_TOOL)) return false;
        return level >= 1 || !state.is(BlockTags.NEEDS_STONE_TOOL);
    }

    public static boolean isCorrectTierForDrops(BlockState state, Tier tier) {
        return isCorrectTierForDrops(tier, state);
    }
}
