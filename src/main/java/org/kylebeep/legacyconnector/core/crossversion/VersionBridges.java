package org.kylebeep.legacyconnector.core.crossversion;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.kylebeep.legacyconnector.core.LegacyLifecycle;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;

/**
 * Declared version bridges: a hosted release of a mod for one legacy version that answers another version's add-ons, which reach that mod by
 * data only ({@code Loader.isModLoaded}, {@code GameRegistry.findItem} with the old release's names and metadata, the ore dictionary, IMC).
 * Such add-ons never link to the mod's classes, so {@code CrossVersionFit} leaves the mod absent for their version; plain presence of the mod
 * in another version flips nothing. A bridge is declared (by a labelled class under {@code compat/}, with the old release's item and block
 * names) and is active while the hosted release runs and the add-ons' own release of the mod is not installed. Then:
 * <ul>
 * <li>the mod counts as loaded for the add-ons' version ({@link #loaded});</li>
 * <li>the old names are items and blocks of that version from its preInit on, bound to the hosted release's items once they exist
 *     ({@link #itemsReady}; the version's side: {@code VersionBridges1710});</li>
 * <li>the ore dictionary answers across versions already ({@link CrossOreDict}); messages whose format changed go through a
 *     {@link CrossImc#registerTranslator translator}.</li>
 * </ul>
 */
public final class VersionBridges {
    /**
     * @param fromFamily the add-ons' version ("1.7.10")
     * @param legacyId   the mod id the add-ons use ("EnderIO")
     * @param legacyName the old release's display name in the mod list ("Ender IO")
     * @param legacyVersion the version of the old release the names are those of, as its {@code @Mod} says it
     * @param toFamily   the hosted release's version ("1.12.2")
     * @param hostId     the hosted release's mod id and default item namespace ("enderio")
     * @param items      old item name to its subtypes' targets by meta: {@code "path:meta"} or {@code "namespace:path:meta"}, alternatives
     *                   split by {@code |} (the first that exists wins); {@code "=namespace:path"} is the modern item or block of that id, for one
     *                   the hosted version has no item name for (a fluid's filled bucket, a block without an item)
     * @param blocks     the same for old block names (targets are the hosted blocks' items)
     */
    public record Bridge(String fromFamily, String legacyId, String legacyName, String legacyVersion, String toFamily, String hostId,
            Map<String, String[]> items, Map<String, String[]> blocks) {}

    /** A version's items by name: the modern item of {@code namespace:path} at {@code meta}, or null. */
    public interface Items {
        net.minecraft.world.item.Item item(String namespace, String path, int meta);

        /**
         * The modern item that stands for a metadata value the item takes but lists no subtype for (a material the pack has no ingot of),
         * with the value on the stack as its legacy meta; or null.
         */
        default net.minecraft.world.item.Item carrier(String namespace, String path, int meta) {
            return null;
        }
    }

    /** A target's modern item and the hosted version's meta its stacks must carry ({@code -1}: none, the item says it all). */
    public record Bound(net.minecraft.world.item.Item item, int carriedMeta) {}

    private static final List<Bridge> BRIDGES = new CopyOnWriteArrayList<>();
    private static final Map<String, Items> ITEMS = new ConcurrentHashMap<>();
    private static final Map<String, List<Runnable>> READY = new ConcurrentHashMap<>();

    private VersionBridges() {}

    public static void declare(Bridge bridge) {
        BRIDGES.add(bridge);
    }

    public static List<Bridge> bridges() {
        return BRIDGES;
    }

    /** The hosted release runs (or partly does) and the add-ons' own release of the mod is not installed. */
    public static boolean active(Bridge b) {
        LegacyModRecord hosted = null;
        for (LegacyModRecord r : LegacyMods.all()) {
            if (r.legacyId == null) continue;
            String family = LegacyMods.family(r.version);
            if (family.equals(b.fromFamily()) && r.legacyId.equalsIgnoreCase(b.legacyId())) return false;
            if (family.equals(b.toFamily()) && r.legacyId.equalsIgnoreCase(b.hostId())) hosted = r;
        }
        return hosted != null && (!LegacyLifecycle.hasFailed(hosted) || LegacyLifecycle.isPartlyLoaded(hosted));
    }

    /** The active bridges that answer {@code family}'s mods. */
    public static List<Bridge> active(String family) {
        if (BRIDGES.isEmpty()) return List.of();
        List<Bridge> out = new java.util.ArrayList<>();
        for (Bridge b : BRIDGES) if (b.fromFamily().equals(family) && answers(b)) out.add(b);
        return out;
    }

    private static boolean answers(Bridge b) {
        try {
            return active(b);
        } catch (RuntimeException | LinkageError ignored) {
            return false; // a bridge that cannot tell is not there
        }
    }

    /** Whether an active bridge answers {@code id} (any case) for the mods of {@code family}. */
    public static boolean loaded(String family, String id) {
        if (id == null || BRIDGES.isEmpty()) return false;
        for (Bridge b : BRIDGES) {
            if (b.fromFamily().equals(family) && b.legacyId().equalsIgnoreCase(id) && answers(b)) return true;
        }
        return false;
    }

    /** A version's item lookup, used to bind bridged names to that version's items. */
    public static void registerItems(String family, Items items) {
        ITEMS.put(family, items);
    }

    private static final int MODERN = -1;

    /** One option of a bridge target: the hosted version's {@code namespace:path} at {@code meta}, or a modern id ({@link #MODERN}). */
    record Option(String namespace, String path, int meta) {
        @Override
        public String toString() {
            return meta == MODERN ? "=" + namespace + ":" + path : namespace + ":" + path + ":" + meta;
        }
    }

    /** A bridge target's options in order ({@code "path:meta"} or {@code "namespace:path:meta"}, split by {@code |}); malformed ones left out. */
    static List<Option> options(Bridge b, String target) {
        List<Option> out = new java.util.ArrayList<>();
        for (String option : target.split("\\|")) {
            if (option.trim().startsWith("=")) {
                var id = net.minecraft.resources.Identifier.tryParse(option.trim().substring(1));
                if (id != null) out.add(new Option(id.getNamespace(), id.getPath(), MODERN));
                continue;
            }
            String[] parts = option.trim().split(":");
            if (parts.length < 2 || parts.length > 3) continue;
            try {
                int meta = Integer.parseInt(parts[parts.length - 1]);
                out.add(new Option((parts.length == 3 ? parts[0] : b.hostId()).toLowerCase(Locale.ROOT), parts[parts.length - 2], meta));
            } catch (NumberFormatException e) {
                // left out
            }
        }
        return out;
    }

    private static net.minecraft.world.item.Item lookup(Items items, Option o) {
        try {
            if (o.meta() == MODERN) return net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(id(o)).orElse(null);
            return items.item(o.namespace(), o.path(), o.meta());
        } catch (RuntimeException | LinkageError e) {
            return null; // a target the version cannot look up is not there
        }
    }

    private static net.minecraft.resources.Identifier id(Option o) {
        return net.minecraft.resources.Identifier.fromNamespaceAndPath(o.namespace(), o.path());
    }

    /** The modern block of a target's first existing modern id, for a hosted block that has no item; or null. */
    public static net.minecraft.world.level.block.Block block(Bridge b, String target) {
        for (Option o : options(b, target)) {
            var block = o.meta() == MODERN ? net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(id(o)).orElse(null) : null;
            if (block != null) return block;
        }
        return null;
    }

    /** The modern item of the first existing option of a bridge target, or null. */
    public static net.minecraft.world.item.Item item(Bridge b, String target) {
        Items items = ITEMS.get(b.toFamily());
        if (items == null) return null;
        for (Option o : options(b, target)) {
            var item = lookup(items, o);
            if (item != null) return item;
        }
        return null;
    }

    /** As {@link #item}, and when the hosted version lists none of the options, the first one it takes without listing it; or null. */
    public static Bound bound(Bridge b, String target) {
        var listed = item(b, target);
        if (listed != null) return new Bound(listed, -1);
        Option o = carried(b, target);
        return o == null ? null : new Bound(ITEMS.get(b.toFamily()).carrier(o.namespace(), o.path(), o.meta()), o.meta());
    }

    private static Option carried(Bridge b, String target) {
        Items items = ITEMS.get(b.toFamily());
        if (items == null) return null;
        for (Option o : options(b, target)) {
            try {
                if (o.meta() != MODERN && items.carrier(o.namespace(), o.path(), o.meta()) != null) return o;
            } catch (RuntimeException | LinkageError e) {
                // a target the version cannot look up is not there
            }
        }
        return null;
    }

    /** The first existing option of a bridge target as {@code namespace:path:meta} in the hosted version's names, or null. */
    public static String targetName(Bridge b, String target) {
        Items items = ITEMS.get(b.toFamily());
        if (items == null) return null;
        for (Option o : options(b, target)) if (o.meta() != MODERN && lookup(items, o) != null) return o.toString();
        Option unlisted = carried(b, target);
        return unlisted == null ? null : unlisted.toString();
    }

    /** Runs {@code r} each time {@code family}'s items are ready (after its registry events, and again once its subtypes are complete). */
    public static void onItemsReady(String family, Runnable r) {
        READY.computeIfAbsent(family, f -> new CopyOnWriteArrayList<>()).add(r);
    }

    /** {@code family}'s items exist (its platform calls this). */
    public static void itemsReady(String family) {
        for (Runnable r : READY.getOrDefault(family, List.of())) r.run();
    }
}
