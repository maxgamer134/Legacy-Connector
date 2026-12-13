package org.kylepitcock.legacyconnector.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.kylepitcock.legacyconnector.api.internal.Convert;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * One mod in two legacy versions of the pack (a 1.7.10 jar and a 1.12.2 jar of the same mod): the same block or item of both versions
 * is one thing. Mods are the same when their main class is the same (relocation prefixes aside); ids are not trusted, since unrelated
 * mods share ids and one mod changes its id between versions. Their items are paired by English name, and only when enough of them
 * match (the two versions really hold the same content), never by name alone.
 *
 * <p>For each pair the newer version's item is shown: the older one is hidden from JEI and EMI, recipes the data pack holds make the
 * shown one and take either, and the shown one's tooltip names both versions. Both items stay registered (worlds and each mod's own
 * code keep theirs).
 */
public final class VersionTwins {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/VersionTwins");
    /** Pairs below this many matching names, or below this share of the smaller mod's items, are not the same content. */
    private static final int MIN_MATCHES = 5;
    private static final double MIN_SHARE = 0.3;

    /** Hidden item -> shown item, and every item of a pair -> both (modern ids). */
    private static final Map<String, String> SHOWN = new ConcurrentHashMap<>();
    private static final Map<String, List<String>> GROUP = new ConcurrentHashMap<>();
    /** Shown item -> the mods of the pair, in version order ("Electroblob's Wizardry 1.7.10"). */
    private static final Map<Item, String> MODS = new ConcurrentHashMap<>();
    private static boolean listening;

    private VersionTwins() {}

    /** Pairs the items; once every legacy mod registered its content. */
    public static synchronized void apply() {
        // one group per mod: the same main class or the same mod id (a side-by-side copy's "_l1710" suffix aside) joins two records;
        // the content check in pair() turns down unrelated mods that share an id
        Map<String, List<LegacyModRecord>> byKey = new LinkedHashMap<>();
        Map<String, List<LegacyModRecord>> groups = new LinkedHashMap<>();
        for (LegacyModRecord m : LegacyMods.all()) {
            if (!LegacyMods.shimHostedId(m.modernId)) continue;
            List<LegacyModRecord> group = null;
            for (String key : keys(m)) {
                List<LegacyModRecord> g = byKey.get(key);
                if (g != null && g != group) {
                    if (group == null) group = g;
                    else { // two groups this record joins
                        for (LegacyModRecord x : g) if (!group.contains(x)) group.add(x);
                        List<LegacyModRecord> merged = group;
                        byKey.replaceAll((k, v) -> v == g ? merged : v);
                        groups.values().remove(g);
                    }
                }
            }
            if (group == null) {
                group = new ArrayList<>();
                groups.put(m.modernId, group);
            }
            group.add(m);
            for (String key : keys(m)) byKey.put(key, group);
        }
        int paired = 0;
        for (List<LegacyModRecord> mods : groups.values()) {
            if (mods.size() < 2) continue;
            mods.sort((a, b) -> compareVersions(a.version, b.version));
            LegacyModRecord newest = mods.get(mods.size() - 1);
            for (LegacyModRecord older : mods.subList(0, mods.size() - 1)) {
                if (older.version != null && older.version.equals(newest.version)) continue; // two jars of one version: not this
                paired += pair(older, newest);
            }
        }
        if (paired > 0 && !listening) {
            listening = true;
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(VersionTwins::tooltip);
        }
        if (paired > 0) LOG.info("Same mod in two versions: {} item(s) shown once", paired);
    }

    private static List<String> keys(LegacyModRecord m) {
        List<String> keys = new ArrayList<>();
        if (m.mainClassName != null) keys.add("class:" + baseClass(m.mainClassName));
        keys.add("id:" + baseId(m.legacyId != null ? m.legacyId : m.modernId));
        keys.add("id:" + baseId(m.modernId));
        return keys;
    }

    /** {@code thaumcraft} for {@code Thaumcraft} and for a side-by-side copy's {@code thaumcraft_l1710}. */
    public static String baseId(String id) {
        return id.toLowerCase(java.util.Locale.ROOT).replaceFirst("_l[0-9]+$", "");
    }

    private static int pair(LegacyModRecord older, LegacyModRecord newer) {
        if (older.modernId.equals(newer.modernId)) {
            LOG.info("{} ({}) and {} ({}) share the registry namespace {}: their items cannot be told apart, not paired", older.legacyId,
                    older.version, newer.legacyId, newer.version, older.modernId);
            return 0;
        }
        Map<String, ResourceLocation> a = byName(older.modernId);
        Map<String, ResourceLocation> b = byName(newer.modernId);
        List<String> same = new ArrayList<>();
        for (String name : a.keySet()) if (b.containsKey(name)) same.add(name);
        // blocks a mod renamed between versions (legacyconnector/version-twins.tsv): counted and paired like same names
        Map<String, String> renamed = new LinkedHashMap<>();
        for (String[] row : RENAMED) {
            if (!row[0].equals(baseId(older.modernId)) && !row[0].equals(baseId(newer.modernId))) continue;
            if (row[2].equals("-")) continue;
            if (a.containsKey(row[1]) && b.containsKey(row[2]) && !same.contains(row[1])) renamed.put(row[1], row[2]);
        }
        int smaller = Math.min(a.size(), b.size());
        if (same.size() + renamed.size() < MIN_MATCHES || same.size() + renamed.size() < smaller * MIN_SHARE) {
            LOG.info("{} ({}) and {} ({}) share a main class but only {} of {} item names: not paired", older.legacyId, older.version,
                    newer.legacyId, newer.version, same.size(), smaller);
            return 0;
        }
        String label = older.name() + " " + older.version + " & " + newer.name() + " " + newer.version; // oldest version first
        Map<String, String> all = new LinkedHashMap<>();
        for (String name : same) all.put(name, name);
        all.putAll(renamed);
        // items kept apart (a "-" row): counted above as shared content, never paired
        for (String[] row : RENAMED) {
            if (!row[2].equals("-") || !row[0].equals(baseId(older.modernId)) && !row[0].equals(baseId(newer.modernId))) continue;
            all.keySet().removeIf(name -> name.equalsIgnoreCase(row[1]));
        }
        int states = 0;
        for (var e : all.entrySet()) {
            String name = e.getKey();
            String hidden = a.get(name).toString();
            String shown = b.get(e.getValue()).toString();
            SHOWN.put(hidden, shown);
            List<String> both = List.of(shown, hidden);
            GROUP.put(hidden, both);
            GROUP.put(shown, both);
            Item shownItem = BuiltInRegistries.ITEM.get(b.get(e.getValue()));
            if (pairStates(BuiltInRegistries.ITEM.get(a.get(name)), older, shownItem, newer)) states++;
            MODS.put(shownItem, label);
            try {
                org.kylepitcock.legacyconnector.compat.nei.NeiBridge.hideModern(new ItemStack(BuiltInRegistries.ITEM.get(a.get(name))));
            } catch (RuntimeException | LinkageError ex) {
                // no recipe viewer bridge: nothing to hide from
            }
        }
        LOG.info("{} ({}) and {} ({}) are one mod: {} of {} items paired ({} renamed), {} block(s) that count as each other", older.legacyId,
                older.version, newer.legacyId, newer.version, all.size(), smaller, renamed.size(), states);
        return all.size();
    }

    // ------------------------------------------------------------------ blocks

    /** Rows {@code mod, older English name, newer English name} of legacyconnector/version-twins.tsv (lower case). */
    private static final List<String[]> RENAMED = readRenamed();
    /** Block states of one version -> the twin state of the other, per version that reads it; only blocks without a block entity. */
    private static final Map<net.minecraft.world.level.block.state.BlockState, net.minecraft.world.level.block.state.BlockState> AS_1710 =
            new java.util.IdentityHashMap<>();
    private static final Map<net.minecraft.world.level.block.state.BlockState, net.minecraft.world.level.block.state.BlockState> AS_1122 =
            new java.util.IdentityHashMap<>();
    /** Read without a lock on every block read of legacy code; set once the maps are filled. */
    public static volatile boolean blocksPaired;

    private static List<String[]> readRenamed() {
        List<String[]> rows = new ArrayList<>();
        try (var in = VersionTwins.class.getResourceAsStream("/legacyconnector/version-twins.tsv")) {
            if (in == null) return rows;
            for (String line : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\\R")) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] p = line.split("\t");
                if (p.length >= 3) rows.add(new String[] {p[0].strip().toLowerCase(java.util.Locale.ROOT), p[1].strip().toLowerCase(java.util.Locale.ROOT),
                        p[2].strip().toLowerCase(java.util.Locale.ROOT)});
            }
        } catch (java.io.IOException e) {
            LOG.warn("Could not read version-twins.tsv: {}", e.toString());
        }
        return rows;
    }

    /**
     * The block states two paired block items place: each version's code reads the other version's block as its own one (a smeltery of
     * both versions' bricks is whole for either controller). Blocks with a block entity are left alone: the other version's code would
     * get a tile entity of a class it does not know.
     */
    private static boolean pairStates(Item olderItem, LegacyModRecord older, Item newerItem, LegacyModRecord newer) {
        var x = placedState(olderItem, older.version);
        var y = placedState(newerItem, newer.version);
        if (x == null || y == null || x == y || x.hasBlockEntity() || y.hasBlockEntity()) return false;
        if (!register(x, older.version, y) || !register(y, newer.version, x)) return false;
        blocksPaired = true;
        return true;
    }

    /** {@code state} of {@code version} is read as {@code twin} by the other version's code. */
    private static boolean register(net.minecraft.world.level.block.state.BlockState state, String version,
                                    net.minecraft.world.level.block.state.BlockState twin) {
        String twinVersion = Convert.versionOf(twin).map(v -> v.id()).orElse("");
        if (twinVersion.startsWith("1.7") || twinVersion.startsWith("1.6") || twinVersion.startsWith("1.5") || twinVersion.startsWith("1.4")) {
            synchronized (AS_1710) { AS_1710.put(state, twin); }
        } else if (twinVersion.startsWith("1.12")) {
            synchronized (AS_1122) { AS_1122.put(state, twin); }
        } else {
            return false;
        }
        return true;
    }

    /** The state 1.7.10 code reads for {@code state}: its own twin for a paired block of another version, otherwise the state itself. */
    public static net.minecraft.world.level.block.state.BlockState as1710(net.minecraft.world.level.block.state.BlockState state) {
        if (!blocksPaired) return state;
        var twin = AS_1710.get(state);
        return twin != null ? twin : state;
    }

    /** The state 1.12.2 code reads for {@code state}, like {@link #as1710}. */
    public static net.minecraft.world.level.block.state.BlockState as1122(net.minecraft.world.level.block.state.BlockState state) {
        if (!blocksPaired) return state;
        var twin = AS_1122.get(state);
        return twin != null ? twin : state;
    }

    /** What happens instead when 1.7.10 code places a block whose mechanic moved to the newer version. */
    @FunctionalInterface
    public interface Placement {
        /** The state to place instead (null: place nothing; the handler did what the block stood for). */
        net.minecraft.world.level.block.state.BlockState place(net.minecraft.world.level.LevelAccessor level, net.minecraft.core.BlockPos pos,
                                                               net.minecraft.world.level.block.state.BlockState state);
    }

    private static final Map<net.minecraft.world.level.block.Block, Placement> PLACEMENTS = new ConcurrentHashMap<>();

    /** Registers what a 1.7.10 block's placement becomes (a compat class of a mod in two versions). */
    public static void onPlacedBy1710(net.minecraft.world.level.block.Block older, Placement placement) {
        PLACEMENTS.put(older, placement);
    }

    /**
     * The state 1.7.10 code really places: the newer version's twin of a paired block (the newer block is the one kept; 1.7.10 code
     * reading it back sees its own block, {@link #as1710}), or what a registered placement makes of it; null to place nothing.
     */
    public static net.minecraft.world.level.block.state.BlockState placedBy1710(net.minecraft.world.level.LevelAccessor level, net.minecraft.core.BlockPos pos,
                                                                              net.minecraft.world.level.block.state.BlockState state) {
        if (state == null || !blocksPaired && PLACEMENTS.isEmpty()) return state;
        Placement placement = PLACEMENTS.get(state.getBlock());
        if (placement != null) {
            try {
                return placement.place(level, pos, state);
            } catch (RuntimeException | LinkageError e) {
                LOG.debug("Placement of {} by its newer version failed: {}", state, e.toString());
                return state;
            }
        }
        var newer = AS_1122.get(state);
        return newer != null ? newer : state;
    }

    /** The modern state a block item of a legacy version places (its block with the metadata of the item's damage), or null. */
    private static net.minecraft.world.level.block.state.BlockState placedState(Item item, String version) {
        try {
            var stack = new ItemStack(item);
            if (version.startsWith("1.12")) {
                var legacy = (legacyconnector.v1_12_2.net.minecraft.item.ItemStack) Convert.itemToLegacy(stack, org.kylepitcock.legacyconnector.api.LegacyVersion.V1_12_2);
                var block = legacyconnector.v1_12_2.net.minecraft.block.Block.getBlockFromItem(legacy.getItem());
                if (block == null || block == legacyconnector.v1_12_2.net.minecraft.init.Blocks.AIR) return null;
                return Convert.blockFromLegacy(block, legacy.getItem().getMetadata(legacy.getItemDamage())).orElse(null);
            }
            if (version.startsWith("1.7") || version.startsWith("1.6") || version.startsWith("1.5") || version.startsWith("1.4")) {
                var legacy = (legacyconnector.v1_7_10.net.minecraft.item.ItemStack) Convert.itemToLegacy(stack, org.kylepitcock.legacyconnector.api.LegacyVersion.V1_7_10);
                if (legacy == null || legacy.getItem() == null) return null;
                var block = legacyconnector.v1_7_10.net.minecraft.block.Block.getBlockFromItem(legacy.getItem());
                if (block == null || block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.air) return null;
                return Convert.blockFromLegacy(block, legacy.getItem().getMetadata(legacy.getItemDamage())).orElse(null);
            }
        } catch (RuntimeException | LinkageError e) {
            // not a block item of that version
        }
        return null;
    }

    /** The mod's items by English name (lower case); names two of its items share are left out. */
    private static Map<String, ResourceLocation> byName(String namespace) {
        Map<String, ResourceLocation> out = new HashMap<>();
        Set<String> doubled = new java.util.HashSet<>();
        for (var entry : BuiltInRegistries.ITEM.entrySet()) {
            ResourceLocation id = entry.getKey().location();
            if (!id.getNamespace().equals(namespace)) continue;
            String english = ModernNames.english(entry.getValue(), namespace);
            if (english == null) continue;
            if (out.putIfAbsent(english, id) != null) doubled.add(english);
        }
        doubled.forEach(out::remove);
        return out;
    }

    /** {@code a.b.Main} for {@code legacyconnector_relocated.v1_7_10.a.b.Main}. */
    private static String baseClass(String name) {
        return name.replaceFirst("^legacyconnector_relocated\\.[^.]+\\.", "");
    }

    private static int compareVersions(String a, String b) {
        String[] x = (a == null ? "" : a).split("[^0-9]+");
        String[] y = (b == null ? "" : b).split("[^0-9]+");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length && !x[i].isEmpty() ? Integer.parseInt(x[i]) : 0;
            int q = i < y.length && !y[i].isEmpty() ? Integer.parseInt(y[i]) : 0;
            if (p != q) return Integer.compare(p, q);
        }
        return 0;
    }

    /** Ingredient item ids: each paired item also takes its twin. */
    public static void widen(Set<String> ids) {
        if (GROUP.isEmpty()) return;
        for (String id : new ArrayList<>(ids)) {
            List<String> both = GROUP.get(id);
            if (both != null) ids.addAll(both);
        }
    }

    /** A recipe result: a hidden twin becomes the shown item (same count and components). */
    public static ItemStack result(ItemStack stack) {
        if (SHOWN.isEmpty() || stack.isEmpty()) return stack;
        String shown = SHOWN.get(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        if (shown == null) return stack;
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(shown));
        ItemStack out = new ItemStack(item.builtInRegistryHolder(), stack.getCount(), stack.getComponentsPatch());
        return out.isEmpty() ? stack : out;
    }

    private static void tooltip(net.neoforged.neoforge.event.entity.player.ItemTooltipEvent e) {
        String label = MODS.get(e.getItemStack().getItem());
        if (label != null) e.getToolTip().add(Component.literal(label).withStyle(ChatFormatting.BLUE, ChatFormatting.ITALIC));
    }
}
