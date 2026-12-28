package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;

/**
 * Forge 36's {@code RegistryBuilder.tagFolder(folder)}: the tags of a mod's own registry are read from {@code data/<ns>/tags/<folder>/}. NeoForge 21.1
 * reads a registry's tags only from the folder of its name ({@code Registries.tagsDirPath}: {@code tags/<registry ns>/<registry path>}), so a tag
 * file a mod (or any data pack written for it) put in the old folder named nothing. The registry's tag loader also reads the old folder
 * ({@code TagLoaderLegacyTags1165Mixin}); entries from NeoForge's folder follow the old folder's.
 */
public final class TagFolders1165 {
    private TagFolders1165() {}

    /** NeoForge's tag directory of a registry -> the old directory ({@code tags/<folder>}). */
    private static final Map<String, String> OLD = new ConcurrentHashMap<>();

    /** The folder each registry was given, as given (Forge 36's {@code ForgeRegistry.getTagFolder()}). */
    private static final Map<net.minecraft.resources.Identifier, String> GIVEN = new ConcurrentHashMap<>();

    /** Records the folder a mod gave its registry; a folder that is already NeoForge's own (or none) is not read a second time. */
    public static void register(ResourceKey<? extends Registry<?>> registry, String folder) {
        if (registry == null || folder == null) return;
        GIVEN.put(registry.identifier(), folder);
        String f = folder.trim();
        while (f.startsWith("/")) f = f.substring(1);
        while (f.endsWith("/")) f = f.substring(0, f.length() - 1);
        if (f.isEmpty()) return;
        String old = "tags/" + f;
        String now = Registries.tagsDirPath(registry);
        if (old.equals(now) || isTagsDirOfAnother(old)) return;
        OLD.put(now, old);
    }

    /**
     * Forge 36's {@code ForgeRegistry.getTagFolder()}: the folder under {@code tags/} its builder named ({@code tagFolder(folder)}), or null for a registry
     * given none (vanilla's, whose tags Forge 36 did not load through the registry). Mods build tag file paths from it ({@code "tags/" + folder}).
     */
    public static String folder(ResourceKey<?> registry) {
        return registry == null ? null : GIVEN.get(registry.identifier());
    }

    /** The old directory the tag loader of {@code directory} also reads, or null. */
    public static String oldDirectory(String directory) {
        return directory == null ? null : OLD.get(directory);
    }

    /**
     * A folder that is a vanilla registry's own ({@code tags/block}, {@code tags/item}...) is not read a second time for the mod's registry: its
     * files are that registry's tags, never the mod's. NeoForge's tag folders keep the registry namespace ({@code tags/<ns>/<path>}) for others.
     */
    private static boolean isTagsDirOfAnother(String dir) {
        for (String vanilla : List.of("tags/block", "tags/item", "tags/fluid", "tags/entity_type", "tags/game_event", "tags/worldgen")) {
            if (dir.equals(vanilla) || dir.startsWith(vanilla + "/")) return true;
        }
        return false;
    }

    /**
     * 1.21 made the vanilla tag folders singular ({@code tags/item}); 1.16 named them in the plural, and Forge 36 gave potions, enchantments and
     * tile entity types folders of its own ({@code GameData.init}: {@code tagFolder("potions")}, {@code "enchantments"}, {@code "tile_entity_types"}).
     */
    private static final Map<String, String> VANILLA_1_16 = Map.of(
            "tags/block", "tags/blocks", "tags/item", "tags/items", "tags/fluid", "tags/fluids", "tags/entity_type", "tags/entity_types",
            "tags/block_entity_type", "tags/tile_entity_types", "tags/potion", "tags/potions", "tags/enchantment", "tags/enchantments");

    private static volatile java.lang.reflect.Field directoryField;

    /** 1.21.1's {@code TagLoader.directory} of this loader ({@code tags/item}). */
    public static String directory(net.minecraft.tags.TagLoader<?> loader) {
        try {
            java.lang.reflect.Field f = directoryField;
            if (f == null) {
                f = net.minecraft.tags.TagLoader.class.getDeclaredField("directory");
                f.setAccessible(true);
                directoryField = f;
            }
            return (String) f.get(loader);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return "";
        }
    }

    /** A 1.21.1 tag directory as 1.16 named it ({@code tags/items}, a mod registry's own {@code tags/<folder>}); others unchanged. */
    public static String legacyDirectory(String directory) {
        if (directory == null) return null;
        String v = VANILLA_1_16.get(directory);
        if (v != null) return v;
        String old = oldDirectory(directory);
        return old != null ? old : directory;
    }

    /** 1.16's {@code TagLoader.directory} of this loader ({@code tags/items}). */
    public static String tagLoaderDirectory(net.minecraft.tags.TagLoader<?> loader) {
        return legacyDirectory(directory(loader));
    }

    /** 1.16's {@code TagLoader.name}, the kind of the tags ({@code item}, {@code block}, {@code fluid}, {@code entity_type}; a mod registry: its folder). */
    public static String tagLoaderName(net.minecraft.tags.TagLoader<?> loader) {
        String d = directory(loader);
        String old = oldDirectory(d);
        if (VANILLA_1_16.containsKey(d) || old == null) return d.startsWith("tags/") ? d.substring(5) : d;
        return old.substring(old.lastIndexOf('/') + 1);
    }

    /** For tests. */
    static void clear() {
        OLD.clear();
    }
}
