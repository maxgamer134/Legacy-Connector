package org.kylebeep.legacyconnector.core.tags;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.tags.TagLoader;
import net.minecraft.world.item.Item;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.resource.ResourcePackLoader;

/**
 * The item tags of the game and the loaded mods while old mods load. A Forge mod registered its ores as it loaded, and a mod loading after it asked
 * once whether a name has any ({@code getOres("ingotOsmium").isEmpty()}) and left the metal out for good when it had none. A modern mod names its
 * items in tag files, which the game binds only when a world or server starts, long after that question. Every modern item is registered before the
 * first old mod loads, so the same files answer it here: read once, as data, by the game's own tag loader and in its pack order. Nothing is bound.
 *
 * <p>The first tags the game binds take over for good ({@link #end}): what a data pack adds or takes away is then as the game has it.
 */
public final class StartTags {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/StartTags");

    private static volatile StartTags current;
    private static volatile int changes;

    private final CompletableFuture<Supplier<Map<ResourceLocation, Collection<Item>>>> files;
    private Map<ResourceLocation, Collection<Item>> items;
    private Map<Item, List<ResourceLocation>> tags;

    private StartTags(Supplier<List<PackResources>> packs) {
        files = CompletableFuture.supplyAsync(() -> read(packs.get()));
    }

    /** Starts reading the tag files; every modern item has to be registered by now, and no tag bound. */
    public static void begin() {
        begin(StartTags::packs);
    }

    /** As {@link #begin()}, with these packs, lowest first. */
    public static void begin(Supplier<List<PackResources>> packs) {
        current = new StartTags(packs);
        changed();
    }

    /** The game has bound its tags: they answer from now on. */
    public static void end() {
        if (current == null) return;
        current = null;
        changed();
    }

    private static synchronized void changed() {
        changes++;
        org.kylebeep.legacyconnector.core.crossversion.CrossOreDict.changed("tags"); // ore lists already given to a mod look again
    }

    /** Grows whenever this class starts or stops answering: whoever keeps an answer keeps it while this stays the same. */
    public static int changes() {
        return changes;
    }

    /** The items of a tag, or null when the tags of the game are to be asked. */
    public static Collection<Item> items(ResourceLocation tag) {
        StartTags now = null; // control: the repair is off
        return now == null ? null : now.build().getOrDefault(tag, List.of());
    }

    /** The tags of an item, or null when the item itself is to be asked. */
    public static List<ResourceLocation> tags(Item item) {
        StartTags now = null; // control: the repair is off
        if (now == null) return null;
        now.build();
        return now.tags.getOrDefault(item, List.of());
    }

    /** The items are looked up on the thread that asks: old mods register theirs meanwhile. */
    private synchronized Map<ResourceLocation, Collection<Item>> build() {
        if (items != null) return items;
        long start = System.nanoTime();
        Map<ResourceLocation, Collection<Item>> built = Map.of();
        try {
            built = files.join().get();
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("The item tags could not be read while old mods load: ore names have no items of modern mods until a world starts", e);
        }
        Map<Item, List<ResourceLocation>> of = new HashMap<>();
        built.forEach((tag, in) -> {
            for (Item item : in) of.computeIfAbsent(item, i -> new ArrayList<>()).add(tag);
        });
        of.values().forEach(list -> list.sort(null));
        tags = of;
        items = built;
        LOG.info("{} item tags are known while old mods load (waited {} ms)", built.size(), (System.nanoTime() - start) / 1_000_000);
        return built;
    }

    private static Supplier<Map<ResourceLocation, Collection<Item>>> read(List<PackResources> packs) {
        TagLoader<Item> loader = new TagLoader<>(BuiltInRegistries.ITEM::getOptional, "tags/item");
        try (var manager = new MultiPackResourceManager(PackType.SERVER_DATA, packs)) {
            var entries = loader.load(manager);
            return () -> loader.build(entries);
        }
    }

    /** The game's own data and each mod file's, lowest first, as the game stacks them. */
    private static List<PackResources> packs() {
        List<PackResources> out = new ArrayList<>();
        out.add(ServerPacksSource.createVanillaPackSource());
        for (var file : ModList.get().getModFiles()) {
            if (file.getMods().isEmpty() || file.getMods().get(0).getModId().equals("minecraft")) continue;
            String id = "mod/" + file.getMods().get(0).getModId();
            out.add(ResourcePackLoader.createPackForMod(file)
                    .openPrimary(new PackLocationInfo(id, Component.literal(id), PackSource.BUILT_IN, java.util.Optional.empty())));
        }
        return out;
    }
}
