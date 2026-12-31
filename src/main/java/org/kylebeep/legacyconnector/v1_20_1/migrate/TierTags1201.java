package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.common.collect.MapMaker;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.Reader;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import legacyconnector.v1_20_1.net.minecraftforge.common.TierSortingRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagEntry;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.TagLoader;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.level.block.Block;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The blocks a tier cannot drop. Up to 1.20.1 {@link TierSortingRegistry} decided it: a tier in Forge's order refuses the blocks of the tag of every tier
 * AFTER it, a tier outside that order goes by its level and the game's three {@code needs_*_tool} tags. 1.21.1 asks the tier for one tag of refused
 * blocks, which a tool keeps from the moment it is made. So each legacy tier names a tag of its own here, and the tag gets its contents when the block
 * tags load ({@code TagLoaderLegacyTags1165Mixin}), once every mod has registered its tiers. The game's own tiers keep their tags, which also get the
 * tags of the tiers sorted after them.
 */
public final class TierTags1201 {
    private TierTags1201() {}

    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/TierTags");
    static final String SOURCE = "legacyconnector tier order";
    /** Forge's {@code data/forge/item_tier_ordering.json}: a data pack's own order of all tiers. */
    private static final ResourceLocation ORDER = ResourceLocation.fromNamespaceAndPath("forge", "item_tier_ordering.json");

    /** The tag each tier answered with (by identity), and the tier behind each tag. */
    private static final Map<Tier, TagKey<Block>> TAGS = new MapMaker().weakKeys().makeMap();
    private static final Map<ResourceLocation, Legacy> TIERS = new ConcurrentHashMap<>();

    /** A tier and the level it was first asked with. */
    private record Legacy(Tier tier, int level) {}

    private static volatile boolean filled;

    /**
     * {@code getIncorrectBlocksForDrops()} of a legacy tier with its {@code getLevel()}: the same tag at every call, on both sides. The level comes with the
     * call: a tier whose level had to be looked up here could be asked for its blocks again.
     */
    public static TagKey<Block> incorrectFor(Tier tier, int level) {
        TagKey<Block> known = TAGS.get(tier);
        if (known != null) return known;
        ResourceLocation name = TierSortingRegistry.getName(tier);
        // a tier first asked for in a running game: its own tag has no blocks before the next reload, the level's has
        if (filled) return MiscCompat.incorrectBlocksForLevel(level);
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("legacyconnector", "incorrect_for_tier/"
                + (name != null ? name.getNamespace() + "/" + name.getPath() : described(tier, level)));
        TIERS.putIfAbsent(id, new Legacy(tier, level));
        TagKey<Block> tag = TagKey.create(Registries.BLOCK, id);
        TagKey<Block> other = TAGS.putIfAbsent(tier, tag);
        return other != null ? other : tag;
    }

    /** A name for a tier without one: the same for the same tier in every run, as a client gets the tag's blocks from the server. */
    private static String described(Tier tier, int level) {
        StringBuilder s = new StringBuilder(tier.getClass().getName()).append('/');
        if (tier instanceof Enum<?> constant) return path(s.append(constant.name()));
        try {
            s.append(level).append('_').append(tier.getUses()).append('_').append(tier.getSpeed()).append('_')
                    .append(tier.getAttackDamageBonus()).append('_').append(tier.getEnchantmentValue());
            TagKey<Block> own = Round6Compat.tierTag(tier);
            if (own != null) s.append('/').append(own.location().getNamespace()).append('/').append(own.location().getPath());
        } catch (RuntimeException e) {
            LOG.debug("The tier {} cannot tell its values yet", tier.getClass().getName(), e);
        }
        return path(s);
    }

    private static String path(CharSequence s) {
        return s.toString().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9/._-]", "_");
    }

    /** Whether the registry's order decides for the tier, and if so the tags of the tiers after it, in order. */
    private static Set<ResourceLocation> later(Tier tier) {
        Set<ResourceLocation> out = new LinkedHashSet<>();
        List<Tier> sorted = TierSortingRegistry.getSortedTiers();
        for (int i = sorted.indexOf(tier) + 1; i < sorted.size(); i++) {
            TagKey<Block> tag = Round6Compat.tierTag(sorted.get(i));
            if (tag != null) out.add(tag.location());
        }
        return out;
    }

    /** The block tags have been read from the data packs: sorts the tiers and adds the tags of the legacy ones. */
    public static void onLoad(String directory, Map<ResourceLocation, List<TagLoader.EntryWithSource>> tags, ResourceManager resources,
            Supplier<List<TagLoader.EntryWithSource>> newList) {
        if (!Registries.tagsDirPath(Registries.BLOCK).equals(directory)) return;
        TierSortingRegistry.sort(order(resources));
        fill(tags, newList);
    }

    private static JsonObject order(ResourceManager resources) {
        var resource = resources.getResource(ORDER);
        if (resource.isEmpty()) return null;
        try (Reader in = resource.get().openAsReader()) {
            return JsonParser.parseReader(in).getAsJsonObject();
        } catch (IOException | JsonParseException | IllegalStateException e) {
            LOG.error("Could not read Tier sorting file {}", ORDER, e);
            return null;
        }
    }

    static void fill(Map<ResourceLocation, List<TagLoader.EntryWithSource>> tags, Supplier<List<TagLoader.EntryWithSource>> newList) {
        // a sorted tier no tool was made with may still be asked for later
        filled = false;
        for (Tier tier : TierSortingRegistry.getSortedTiers()) tier.getIncorrectBlocksForDrops();
        // the tiers outside the order first: the game's tags as the data packs wrote them
        Map<ResourceLocation, List<TagLoader.EntryWithSource>> made = new java.util.LinkedHashMap<>();
        TIERS.forEach((id, legacy) -> {
            Tier tier = legacy.tier();
            List<TagLoader.EntryWithSource> list = newList.get();
            if (TierSortingRegistry.isTierSorted(tier)) {
                addTags(list, later(tier));
            } else {
                int level = EntityCompat.declaredTierLevel(tier).orElse(legacy.level());
                List<TagLoader.EntryWithSource> game = tags.get(MiscCompat.incorrectBlocksForLevel(level).location());
                // only the stone, iron and diamond tags counted for such a tier; NeoForge added the netherite one
                if (game != null) for (TagLoader.EntryWithSource e : game) if (!isNetheriteTag(e.entry())) list.add(e);
                // before 1.17 a block's harvest level could be higher than diamond, and the level alone decided
                for (ResourceLocation block : org.kylebeep.legacyconnector.v1_16_5.migrate.Harvest1165.blocksAbove(Math.max(level, 3))) {
                    list.add(new TagLoader.EntryWithSource(TagEntry.optionalElement(block), SOURCE));
                }
            }
            made.put(id, list);
        });
        for (Tiers tier : Tiers.values()) {
            Set<ResourceLocation> later = later(tier);
            later.removeIf(tag -> !tags.containsKey(tag));
            if (later.isEmpty()) continue;
            ResourceLocation id = tier.getIncorrectBlocksForDrops().location();
            List<TagLoader.EntryWithSource> list = newList.get();
            List<TagLoader.EntryWithSource> game = tags.get(id);
            if (game != null) {
                list.addAll(game);
                for (TagLoader.EntryWithSource e : game) if (e.entry().isTag() && !e.remove()) later.remove(e.entry().getId());
            }
            addTags(list, later);
            tags.put(id, list);
        }
        tags.putAll(made);
        filled = true;
    }

    private static boolean isNetheriteTag(TagEntry entry) {
        return entry.isTag() && entry.getId().equals(net.neoforged.neoforge.common.Tags.Blocks.NEEDS_NETHERITE_TOOL.location());
    }

    private static void addTags(List<TagLoader.EntryWithSource> list, Set<ResourceLocation> tags) {
        for (ResourceLocation tag : tags) list.add(new TagLoader.EntryWithSource(TagEntry.optionalTag(tag), SOURCE));
    }

    /** For tests. */
    static void clear() {
        TAGS.clear();
        TIERS.clear();
        filled = false;
    }
}
