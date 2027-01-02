package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemBlock;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.TwinNames;
import org.kylebeep.legacyconnector.core.registry.LegacyRegistrar;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122PlainBlock;
import org.kylebeep.legacyconnector.v1_12_2.adapter.TwinOreBlock1122;
import org.kylebeep.legacyconnector.v1_12_2.adapter.TwinOreItem1122;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Deepslate variants of 1.12.2 mod ores, which 1.12 never had: a real block and item per ore in the mod's own namespace ({@code <ore>_deepslate}),
 * standing for the same legacy block and metadata (hardness rules, drops, ore dictionary, legacy machines). World generation that writes the ore
 * into deepslate places the variant. Made after postInit, when the ore dictionary says which blocks and metadata are ores.
 */
public final class TwinOres1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/WorldGen");

    /**
     * One ore block's variant.
     *
     * @param items stack metadata to the variant's item (empty for a block without an ItemBlock)
     * @param metas the stack metadata that are ores
     * @param oreNames the ore dictionary names of those
     * @param compat the variant of a split block ({@link SubtypeBlocks1122}) none of whose stone ores is in the original block: it only exists
     *     so that saved worlds and the items of its subtypes keep their ids, and carries no tags of its own
     */
    public record Twin(Block legacy, Legacy1122PlainBlock base, Legacy1122PlainBlock block, Map<Integer, net.minecraft.world.item.Item> items,
            Set<Integer> metas, Set<String> oreNames, boolean compat) {}

    private static final Map<net.minecraft.world.level.block.Block, Twin> BY_BASE = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<net.minecraft.world.item.Item, net.minecraft.world.item.Item> ITEMS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final List<Twin> TWINS = new java.util.concurrent.CopyOnWriteArrayList<>();

    private TwinOres1122() {}

    public static List<Twin> all() {
        return TWINS;
    }

    /** The variant of a base ore's item, or null. */
    public static net.minecraft.world.item.Item twinItem(net.minecraft.world.item.Item base) {
        return ITEMS.get(base);
    }

    /** The deepslate item that legacy code reads as {@code base}: a mod ore's variant, or the game's own deepslate ore. Or null. */
    public static net.minecraft.world.item.Item deepslateForm(net.minecraft.world.item.Item base) {
        var twin = ITEMS.get(base);
        return twin != null ? twin : org.kylebeep.legacyconnector.core.flatten.VanillaFlattening.deepslateOreItem(base);
    }

    public static Twin of(net.minecraft.world.level.block.Block base) {
        return BY_BASE.get(base);
    }

    /** The state world generation places for an ore written into deepslate: the variant's, or the state itself. */
    public static BlockState inDeepslate(BlockState state) {
        Twin t = BY_BASE.get(state.getBlock());
        if (t == null) return state;
        int meta = state.getValue(Legacy1122Block.META);
        if (!canPlaceTwin(t.legacy(), meta, t.metas())) return state;
        return t.block().defaultBlockState().setValue(Legacy1122Block.META, meta);
    }

    /** A drop can have the same damage for ores in different rocks. Check the state being placed before consulting the drop metadata. */
    static boolean canPlaceTwin(Block block, int blockMeta, Set<Integer> itemMetas) {
        try {
            IBlockState state = block.getStateFromMeta(blockMeta);
            return !stateNamesRock(state) && (itemMetas.isEmpty() || itemMetas.contains(block.damageDropped(state)));
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** Variant blocks removed in the current tick, per level and position. */
    private record Removed(net.minecraft.world.level.Level level, long pos) {}

    private static final Map<Removed, Map.Entry<Long, net.minecraft.world.level.block.Block>> REMOVED = new java.util.concurrent.ConcurrentHashMap<>();

    static {
        // the last ones stay until 256 more are mined, and each holds its level
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(REMOVED::clear);
    }

    private static boolean listening;

    public static void removed(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.Block twin) {
        long now = level.getGameTime();
        if (REMOVED.size() > 256) REMOVED.values().removeIf(e -> e.getKey() != now);
        REMOVED.put(new Removed(level, pos.asLong()), Map.entry(now, twin));
    }

    /**
     * Whether a variant's item, which places {@code itemsBlock}, is of the variant block {@code mined}. The items of a block of several ores all place the
     * variant of its first block; each other ore of it stands in the world as a variant block of its own, of the same old block.
     */
    public static boolean sameOreBlock(net.minecraft.world.level.block.Block itemsBlock, net.minecraft.world.level.block.Block mined) {
        return itemsBlock == mined || itemsBlock instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.TwinOreBlock1122 a
                && mined instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.TwinOreBlock1122 b && a.legacy() == b.legacy();
    }

    /**
     * {@code block.getDrops(...)} as a mod's code asks it, to put the drops into an inventory itself (#328): the block only knows the ore's own item, so where
     * its deepslate variant stands, or was taken away in this tick, that item is the variant's. The loader puts this in place of such calls ({@code AskedDrops}).
     */
    public static List<ItemStack> drops(Block block, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, IBlockState state, int fortune) {
        List<ItemStack> drops = block.getDrops(world, pos, state, fortune);
        var variant = drops == null || drops.isEmpty() ? null : variantAt(block, world, pos);
        if (variant == null) return drops;
        List<ItemStack> out = new ArrayList<>(drops); // the mod's list and stacks may be its own
        inForm(out, 0, variant);
        return out;
    }

    /** The form that adds to a list; what was in it before is not looked at. */
    public static void drops(Block block, legacyconnector.v1_12_2.net.minecraft.util.NonNullList<ItemStack> drops,
            legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, IBlockState state, int fortune) {
        int before = drops == null ? 0 : drops.size();
        block.getDrops(drops, world, pos, state, fortune);
        var variant = drops == null || drops.size() <= before ? null : variantAt(block, world, pos);
        if (variant != null) inForm(drops, before, variant);
    }

    /** The variant of that block which stands there or was taken away in this tick, or null. */
    private static net.minecraft.world.level.block.Block variantAt(Block block, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess access,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos at) {
        if (TWINS.isEmpty() || at == null || !(access instanceof legacyconnector.v1_12_2.net.minecraft.world.World world)
                || !(world.mcc$liveLevel() instanceof net.minecraft.server.level.ServerLevel level)) return null;
        var pos = at.mcc$modern();
        var there = level.getBlockState(pos).getBlock();
        if (there instanceof TwinOreBlock1122 twin && twin.legacy() == block) return there;
        if (world.getBlockState(at).getBlock() == block) return null; // the stone ore stands there, whatever was taken away before it in this tick
        var removed = REMOVED.get(new Removed(level, pos.asLong()));
        return removed != null && removed.getKey() == level.getGameTime() && removed.getValue() instanceof TwinOreBlock1122 twin && twin.legacy() == block ? removed.getValue() : null;
    }

    static void inForm(List<ItemStack> drops, int from, net.minecraft.world.level.block.Block variant) {
        for (int i = from; i < drops.size(); i++) {
            ItemStack drop = drops.get(i);
            if (drop == null || drop.isEmpty() || drop.mcc$deepslate) continue;
            var ore = ItemBridge1122.modern(drop.getItem(), drop.mcc$rawDamage());
            if (ore == null || !(ITEMS.get(ore) instanceof net.minecraft.world.item.BlockItem item)
                    || !sameOreBlock(item.getBlock(), variant)) continue;
            ItemStack own = drop.copy();
            own.mcc$deepslate = true;
            drops.set(i, own);
        }
    }

    /** An item entity of the stone ore's item appearing where the variant was just mined is the variant's. */
    private static void onJoin(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) {
        if (REMOVED.isEmpty() || event.loadedFromDisk() || !(event.getEntity() instanceof net.minecraft.world.entity.item.ItemEntity entity)) return;
        var twin = ITEMS.get(entity.getItem().getItem());
        if (!(twin instanceof net.minecraft.world.item.BlockItem item)) return;
        var removed = REMOVED.get(new Removed(event.getLevel(), entity.blockPosition().asLong()));
        if (removed == null || removed.getKey() != event.getLevel().getGameTime() || !sameOreBlock(item.getBlock(), removed.getValue())) return;
        var stack = entity.getItem();
        entity.setItem(new net.minecraft.world.item.ItemStack(twin.builtInRegistryHolder(), stack.getCount(), stack.getComponentsPatch()));
    }

    public static synchronized void register() {
        if (!listening) {
            listening = true;
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(TwinOres1122::onJoin);
        }
        nameOnlyOres();
        var entries = oreEntries();
        for (Block block : BlockBridge1122.modBlocks()) {
            try {
                var base = BlockBridge1122.modern(block);
                if (base == null || base.getClass() != org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122PlainBlock.class || BY_BASE.containsKey(base)) continue;
                ResourceLocation id = BuiltInRegistries.BLOCK.getKey(base);
                if ("minecraft".equals(id.getNamespace()) || "legacyconnector".equals(id.getNamespace())) continue;
                // stone-hosted entries only: the nether and end ore names say another rock
                Map<Integer, Set<String>> ores = new LinkedHashMap<>();
                entries.getOrDefault(block, Map.of()).forEach((meta, names) -> {
                    var stone = names.stream().filter(TwinOres1122::isOreEntry).toList();
                    if (!stone.isEmpty()) ores.put(meta, new LinkedHashSet<>(stone));
                });
                if (foreignHost(id.getPath())) {
                    skipped(id, SubtypeBlocks1122.parts(block));
                    continue;
                }
                if (ores.isEmpty() && !oreNamed(id.getPath())) continue;
                var item = ItemBridge1122.itemOf(block);
                // the names say nothing, the picture may: an ore drawn on netherrack. A block of several ores has one file for all of them
                if ((item == null || ItemBridge1122.variants(item).size() <= 1) && OreHost.drawnOn(id, TwinOres1122::asset) != null) {
                    skipped(id, SubtypeBlocks1122.parts(block));
                    continue;
                }
                if (block.getMaterialLegacy() != Material.ROCK || !block.getDefaultState().isFullCube()) continue;
                register(block, (Legacy1122PlainBlock) base, id, ores);
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("No deepslate variant for {}: {}", block.getRegistryName(), e.toString());
            }
        }
        formerTwins(entries);
        if (!TWINS.isEmpty()) LOG.info("1.12.2 deepslate ore variants: {} blocks ({} items): {}", TWINS.size(), ITEMS.size(),
                TWINS.stream().map(t -> BuiltInRegistries.BLOCK.getKey(t.block()).toString()).sorted().limit(40).toList());
    }

    /**
     * The deepslate names an earlier build may have given a rock block that is called or listed as an ore, its parts and their items, and which nothing has now
     * ({@link TwinNames#dropped}).
     */
    private static void formerTwins(Map<Block, Map<Integer, Set<String>>> entries) {
        int known = 0;
        for (Block block : BlockBridge1122.modBlocks()) {
            try {
                net.minecraft.world.level.block.Block base = BlockBridge1122.modern(block);
                if (base == null || block.getMaterialLegacy() != Material.ROCK || base instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.TwinOreBlock1122) continue;
                ResourceLocation id = BuiltInRegistries.BLOCK.getKey(base);
                if ("minecraft".equals(id.getNamespace()) || "legacyconnector".equals(id.getNamespace())) continue;
                if (!entries.containsKey(block) && !oreNamed(id.getPath()) && oreMaterial(block.getUnlocalizedName(), id.getPath()) == null) continue;
                Item item = ItemBridge1122.itemOf(block);
                known += formerTwins(base, SubtypeBlocks1122.parts(block), item == null ? List.of() : ItemBridge1122.variants(item).values());
            } catch (RuntimeException | LinkageError e) {
                LOG.debug("The former deepslate names of {} are not known: {}", block.getRegistryName(), e.toString());
            }
        }
        if (known > 0) LOG.info("{} deepslate name(s) that earlier builds may have saved read as what they were made from", known);
    }

    static int formerTwins(net.minecraft.world.level.block.Block base, List<SubtypeBlocks1122.Part> parts,
            java.util.Collection<? extends net.minecraft.world.item.Item> items) {
        int known = formerTwin(BuiltInRegistries.BLOCK, BuiltInRegistries.BLOCK.getKey(base));
        for (var part : parts) known += formerTwin(BuiltInRegistries.BLOCK, BuiltInRegistries.BLOCK.getKey(part.block()));
        for (var item : items) known += formerTwin(BuiltInRegistries.ITEM, BuiltInRegistries.ITEM.getKey(item));
        return known;
    }

    private static int formerTwin(net.minecraft.core.Registry<?> registry, ResourceLocation id) {
        return TwinNames.dropped("1.12.2", registry, id.withSuffix(TwinNames.SUFFIX), id, id) ? 1 : 0;
    }

    /** A file of the mods' jars (both sides have them), or null. */
    private static String asset(String path) {
        try (var in = org.kylebeep.legacyconnector.core.pack.ModAssetIndex.open(path, Thread.currentThread().getContextClassLoader())) {
            return in == null ? null : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            return null;
        }
    }

    /**
     * Ore blocks the mod never put in the ore dictionary (a rock block named {@code graphiteOre} whose generator places it directly): they are
     * registered as {@code ore<Material>} here, as the mod should have, so the tags ({@code c:ores}, {@code c:ores/<material>}), the deepslate
     * variant and the generator's placement all treat them as the ores they are.
     */
    private static void nameOnlyOres() {
        var known = oreEntries();
        for (Block block : BlockBridge1122.modBlocks()) {
            try {
                var base = BlockBridge1122.modern(block);
                if (base == null || base.getClass() != Legacy1122PlainBlock.class || known.containsKey(block)) continue;
                ResourceLocation id = BuiltInRegistries.BLOCK.getKey(base);
                if ("minecraft".equals(id.getNamespace()) || "legacyconnector".equals(id.getNamespace()) || foreignHost(id.getPath())) continue;
                if (block.getMaterialLegacy() != Material.ROCK || !block.getDefaultState().isFullCube() || ItemBridge1122.itemOf(block) == null) continue;
                String material = oreMaterial(block.getUnlocalizedName(), id.getPath());
                if (material == null) continue;
                OreDictionary.registerOre("ore" + material, new ItemStack(ItemBridge1122.itemOf(block), 1, 0));
                LOG.info("1.12.2 ore dictionary: {} was not registered by its mod, added as ore{}", id, material);
            } catch (RuntimeException | LinkageError e) {
                LOG.debug("Name-only ore check failed for {}: {}", block.getRegistryName(), e.toString());
            }
        }
    }

    /** {@code tile.graphiteOre} or {@code graphite_ore}/{@code graphiteore}: "Graphite"; null when the name is no ore's. */
    public static String oreMaterial(String unlocalized, String path) {
        String name = unlocalized == null ? "" : unlocalized.substring(unlocalized.lastIndexOf('.') + 1);
        var camel = java.util.regex.Pattern.compile("^([a-z][a-z0-9]*?)Ore(?:[A-Z0-9_].*)?$").matcher(name);
        if (camel.matches()) return Character.toUpperCase(camel.group(1).charAt(0)) + camel.group(1).substring(1);
        String[] words = path.toLowerCase(Locale.ROOT).split("[^a-z0-9]+");
        for (int i = 0; i < words.length; i++) {
            if (words[i].equals("ore") || words[i].equals("ores")) {
                if (i == 0) return null;
                return Character.toUpperCase(words[i - 1].charAt(0)) + words[i - 1].substring(1);
            }
        }
        // one word that ends in "ore" ("graphiteore"), not "core", "store" and the like
        for (String w : words) {
            if (w.length() > 5 && w.endsWith("ore") && !w.endsWith("core") && !w.endsWith("store") && !w.endsWith("shore") && !w.equals("more")
                    && !w.endsWith("spore") && !w.endsWith("ignore") && !w.endsWith("adore")) {
                String m = w.substring(0, w.length() - 3);
                return Character.toUpperCase(m.charAt(0)) + m.substring(1);
            }
        }
        return null;
    }

    /** Every {@code ore*} ore dictionary entry of a block: block, then stack metadata (may be the wildcard), then the names. */
    static Map<Block, Map<Integer, Set<String>>> oreEntries() {
        Map<Block, Map<Integer, Set<String>>> out = new IdentityHashMap<>();
        for (var e : OreDictionary.mcc$registrations().entrySet()) {
            String name = e.getKey();
            if (name.length() <= 3 || !name.startsWith("ore") || !Character.isUpperCase(name.charAt(3))) continue;
            for (ItemStack s : e.getValue()) {
                if (s == null || s.isEmpty() || !(s.getItem() instanceof ItemBlock ib) || ib.getBlock() == null) continue;
                out.computeIfAbsent(ib.getBlock(), k -> new LinkedHashMap<>()).computeIfAbsent(s.mcc$rawDamage(), k -> new LinkedHashSet<>()).add(name);
            }
        }
        return out;
    }

    /** Whether the names of the subtype say a rock of the mod's own: such an ore has no deepslate form ({@link OreHost#inOtherRock}). */
    private static boolean inOtherRock(Item item, int meta, Set<String> oreNames) {
        List<String> texts = new ArrayList<>(oreNames);
        try {
            texts.add(item.getUnlocalizedName(new ItemStack(item, 1, meta)));
        } catch (RuntimeException | LinkageError e) {
            // the ore names alone
        }
        texts.removeIf(java.util.Objects::isNull);
        return OreHost.inOtherRock(texts);
    }

    /**
     * Whether the block state of a subtype names a rock of the mod's own. A mod that makes one ore block per mineral, with the rock as a property
     * ({@code type=limestone}), often leaves the rock out of every name a server can ask for: it stands in the state alone.
     */
    static boolean stateNamesRock(Block block, Item item, int meta) {
        try {
            return stateNamesRock(block.getStateFromMeta(item.getMetadata(meta) & 15));
        } catch (RuntimeException | LinkageError e) {
            // no state for this metadata: the names tell
            return false;
        }
    }

    private static boolean stateNamesRock(IBlockState state) {
        if (state == null) return false;
        for (var property : state.getProperties().entrySet()) {
            if (rockValue(property.getKey(), property.getValue())) return true;
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    private static <T extends Comparable<T>> boolean rockValue(legacyconnector.v1_12_2.net.minecraft.block.properties.IProperty<T> property, Comparable<?> value) {
        return OreHost.isRockAmong(property.getName((T) value), property.getAllowedValues().stream().map(property::getName).toList());
    }

    /**
     * The ground one ore subtype sits in when that is not stone ({@link OreHost#of}): one block often holds ores of several grounds
     * (sand, gravel, stone, netherrack and end stone), so the question is asked per metadata.
     */
    static String ground(Block block, Item item, int meta, Set<String> oreNames) {
        List<String> texts = new ArrayList<>(oreNames);
        String tool = null;
        try {
            texts.add(new ItemStack(item, 1, meta).getDisplayName());
        } catch (RuntimeException | LinkageError e) {
            // no name without a client: the ore names and the tool still tell
        }
        try {
            tool = block.getHarvestTool(block.getStateFromMeta(item.getMetadata(meta) & 15));
        } catch (RuntimeException | LinkageError e) {
            // a harvest rule that needs a world
        }
        return OreHost.of(texts, tool);
    }

    private static void register(Block legacy, Legacy1122PlainBlock base, ResourceLocation id, Map<Integer, Set<String>> ores) {
        ResourceLocation twinId = id.withSuffix("_deepslate");
        if (BuiltInRegistries.BLOCK.containsKey(twinId)) return;
        Item item = ItemBridge1122.itemOf(legacy);
        Set<Integer> metas = ores.containsKey(OreDictionary.WILDCARD_VALUE) ? Set.of() : Set.copyOf(ores.keySet());
        Set<String> oreNames = new LinkedHashSet<>();
        if (item != null) {
            // only the subtypes that sit in stone have a deepslate form
            Set<Integer> candidates = new LinkedHashSet<>(metas.isEmpty() ? ItemBridge1122.variants(item).keySet() : metas);
            Set<Integer> stone = new LinkedHashSet<>();
            for (int meta : candidates) {
                Set<String> names = namesOf(ores, meta);
                if (ground(legacy, item, meta, names) != null || inOtherRock(item, meta, names) || stateNamesRock(legacy, item, meta)) continue;
                stone.add(meta);
                oreNames.addAll(names);
            }
            // a subtype without a deepslate form: the deepslate item an earlier build gave it reads as the ore itself
            for (var v : ItemBridge1122.variants(item).entrySet()) {
                if (candidates.contains(v.getKey()) && !stone.contains(v.getKey())) skippedItem(BuiltInRegistries.ITEM.getKey(v.getValue()));
            }
            if (!candidates.isEmpty() && stone.isEmpty()) {
                skipped(id, SubtypeBlocks1122.parts(legacy));
                return;
            }
            if (stone.size() < candidates.size()) metas = Set.copyOf(stone);
        } else {
            ores.values().forEach(oreNames::addAll);
            if (OreHost.of(oreNames, null) != null) { // no item to ask: the ore names alone say a ground other than stone
                skipped(id, SubtypeBlocks1122.parts(legacy));
                return;
            }
        }
        BlockBehaviour.Properties p = BlockBehaviour.Properties.ofFullCopy(base).sound(SoundType.DEEPSLATE);
        float hardness = base.defaultDestroyTime();
        if (hardness > 0) p.destroyTime(hardness * 1.5F);
        Legacy1122PlainBlock twin = new TwinOreBlock1122(legacy, p);
        if (LegacyRegistrar.register(BuiltInRegistries.BLOCK, twinId, (net.minecraft.world.level.block.Block) twin) != twin) return;
        TwinNames.note("1.12.2", BuiltInRegistries.BLOCK, twinId, id);
        Map<Integer, net.minecraft.world.item.Item> items = new LinkedHashMap<>();
        if (item != null) {
            for (var v : ItemBridge1122.variants(item).entrySet()) {
                if (!metas.isEmpty() && !metas.contains(v.getKey())) continue;
                ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(v.getValue()).withSuffix("_deepslate");
                if (BuiltInRegistries.ITEM.containsKey(itemId)) continue;
                var modern = new TwinOreItem1122(item, v.getKey(), twin, ItemBridge1122.properties(item));
                LegacyRegistrar.register(BuiltInRegistries.ITEM, itemId, (net.minecraft.world.item.Item) modern);
                TwinNames.note("1.12.2", BuiltInRegistries.ITEM, itemId, BuiltInRegistries.ITEM.getKey(v.getValue()));
                items.put(v.getKey(), modern);
                ITEMS.put(v.getValue(), modern);
            }
            if (!items.isEmpty()) net.minecraft.world.item.Item.BY_BLOCK.put(twin, items.values().iterator().next());
        }
        var parts = SubtypeBlocks1122.parts(legacy);
        final Set<Integer> stoneMetas = metas;
        boolean compat = parts.size() > 1 && parts.get(0).itemMetas().stream().noneMatch(m -> stoneMetas.isEmpty() || stoneMetas.contains(m));
        Twin t = new Twin(legacy, base, twin, items, metas, Set.copyOf(oreNames), compat);
        TWINS.add(t);
        BY_BASE.put(base, t);
        // a split block: each of its other blocks has the deepslate variant of its own stone ores (the items stay the variant above's)
        for (int i = 1; i < parts.size(); i++) {
            var part = parts.get(i);
            Set<Integer> stone = new LinkedHashSet<>();
            Set<String> names = new LinkedHashSet<>();
            for (int meta : part.itemMetas()) {
                if (!metas.isEmpty() && !metas.contains(meta)) continue;
                stone.add(meta);
                names.addAll(namesOf(ores, meta));
            }
            ResourceLocation partTwinId = BuiltInRegistries.BLOCK.getKey(part.block()).withSuffix("_deepslate");
            if (stone.isEmpty()) {
                skippedBlock(BuiltInRegistries.BLOCK.getKey(part.block()));
                continue;
            }
            if (BuiltInRegistries.BLOCK.containsKey(partTwinId)) continue;
            BlockBehaviour.Properties pp = BlockBehaviour.Properties.ofFullCopy(part.block()).sound(SoundType.DEEPSLATE);
            if (hardness > 0) pp.destroyTime(hardness * 1.5F);
            Legacy1122PlainBlock partTwin = new TwinOreBlock1122(legacy, pp);
            if (LegacyRegistrar.register(BuiltInRegistries.BLOCK, partTwinId, (net.minecraft.world.level.block.Block) partTwin) != partTwin) continue;
            TwinNames.note("1.12.2", BuiltInRegistries.BLOCK, partTwinId, BuiltInRegistries.BLOCK.getKey(part.block()));
            var own = items.get(stone.iterator().next());
            if (own != null) net.minecraft.world.item.Item.BY_BLOCK.put(partTwin, own);
            Twin pt = new Twin(legacy, (Legacy1122PlainBlock) part.block(), partTwin, Map.of(), Set.copyOf(stone), Set.copyOf(names), false);
            TWINS.add(pt);
            BY_BASE.put(part.block(), pt);
        }
    }

    /**
     * No deepslate form for this block: a twin id of an earlier build (saved worlds, items in chests) reads as the plain ore instead of
     * a missing entry.
     */
    static void skipped(ResourceLocation id, List<SubtypeBlocks1122.Part> parts) {
        skippedBlock(id);
        skippedItem(id);
        // a split block: each of its other blocks had a deepslate block of its own
        for (int i = 1; i < parts.size(); i++) skippedBlock(BuiltInRegistries.BLOCK.getKey(parts.get(i).block()));
    }

    private static void skippedBlock(ResourceLocation id) {
        try {
            ResourceLocation twin = id.withSuffix("_deepslate");
            if (!BuiltInRegistries.BLOCK.containsKey(twin)) BuiltInRegistries.BLOCK.addAlias(twin, id);
            TwinNames.note("1.12.2", BuiltInRegistries.BLOCK, twin, id);
        } catch (RuntimeException e) {
            // an alias is a courtesy to old worlds, never a reason to fail a registration
        }
    }

    private static void skippedItem(ResourceLocation id) {
        try {
            ResourceLocation twin = id.withSuffix("_deepslate");
            if (!BuiltInRegistries.ITEM.containsKey(twin) && BuiltInRegistries.ITEM.containsKey(id)) BuiltInRegistries.ITEM.addAlias(twin, id);
            TwinNames.note("1.12.2", BuiltInRegistries.ITEM, twin, id);
        } catch (RuntimeException e) {
            // as above
        }
    }

    static Set<String> namesOf(Map<Integer, Set<String>> ores, int meta) {
        Set<String> out = new LinkedHashSet<>(ores.getOrDefault(meta, Set.of()));
        out.addAll(ores.getOrDefault(OreDictionary.WILDCARD_VALUE, Set.of()));
        return out;
    }

    /** {@code oreCopper}, not the nether and end variants (their host rock is never deepslate). */
    private static boolean isOreEntry(String name) {
        return name.length() > 3 && name.startsWith("ore") && Character.isUpperCase(name.charAt(3))
                && OreHost.of(List.of(name), null) == null;
    }

    private static boolean foreignHost(String path) {
        return path.contains("nether") || path.startsWith("end_") || path.contains("_end") || path.contains("deepslate")
                || OreHost.of(List.of(path), null) != null;
    }

    private static boolean oreNamed(String path) {
        for (String word : path.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
            if (word.equals("ore") || word.equals("ores") || word.equals("oreblock")) return true;
        }
        return false;
    }
}
