package org.kylebeep.legacyconnector.core.tags;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.resource.ResourcePackLoader;

/**
 * The item tags of the game and the loaded mods while old mods load. A Forge mod registered its ores as it loaded, and a mod loading after it asked
 * once whether a name has any ({@code getOres("ingotOsmium").isEmpty()}) and left the metal out for good when it had none. A modern mod names its
 * items in tag files, which the game binds only when a world or server starts, long after that question. Every modern item is registered before the
 * first old mod loads, so the same files answer it here: read as data, at the first question and only once, by the game's own tag loader and in its
 * pack order. Nothing is bound, and a start in which nobody asks reads nothing.
 *
 * <p>The first tags the game binds take over for good ({@link #end}): what a data pack adds or takes away is then as the game has it.
 */
public final class StartTags {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/StartTags");
    /** More than there can be items: a change of this class counts for more than any number of them. */
    private static final int STEP = 1 << 22;

    private static volatile StartTags current;
    private static volatile int changes;

    private final Supplier<List<PackResources>> packs;
    /** What the files say, by tag and by item: names only, so an item that is not registered (yet) is just not there. */
    private Map<ResourceLocation, Collection<ResourceLocation>> items;
    private Map<ResourceLocation, List<ResourceLocation>> tags;

    private StartTags(Supplier<List<PackResources>> packs) {
        this.packs = packs;
    }

    /** From now on the tag files answer; every modern item has to be registered by now, and no tag bound. */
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
    }

    /** Whether the tag files answer now, and not the game's tags. */
    public static boolean answering() {
        return current != null;
    }

    /** Grows whenever an answer may be another one: whoever keeps one keeps it while this stays the same. */
    public static int changes() {
        return changes * STEP + (current == null ? 0 : BuiltInRegistries.ITEM.size());
    }

    /** The registered items of a tag, or null when the tags of the game are to be asked. */
    public static List<Item> items(ResourceLocation tag) {
        StartTags now = null; // control: as without the repair
        if (now == null) return null;
        now.read();
        List<Item> out = new ArrayList<>();
        for (ResourceLocation id : now.items.getOrDefault(tag, List.of())) {
            BuiltInRegistries.ITEM.getOptional(id).filter(item -> item != Items.AIR).ifPresent(out::add);
        }
        return out;
    }

    /** The tags of an item, or null when the item itself is to be asked. */
    public static List<ResourceLocation> tags(Item item) {
        StartTags now = null; // control: as without the repair
        if (now == null) return null;
        now.read();
        return BuiltInRegistries.ITEM.getResourceKey(item).map(key -> now.tags.getOrDefault(key.location(), List.of())).orElse(List.of());
    }

    private synchronized void read() {
        if (items != null) return;
        long start = System.nanoTime();
        Map<ResourceLocation, Collection<ResourceLocation>> read = Map.of();
        int from = 0;
        try {
            List<PackResources> all = packs.get();
            from = all.size();
            try (var manager = new MultiPackResourceManager(PackType.SERVER_DATA, all)) {
                read = new TagLoader<ResourceLocation>(Optional::of, "tags/item").loadAndBuild(manager);
            }
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("The item tags could not be read while old mods load: ore names have no items of modern mods until a world starts", e);
        }
        Map<ResourceLocation, List<ResourceLocation>> of = new HashMap<>();
        read.forEach((tag, in) -> {
            for (ResourceLocation item : in) of.computeIfAbsent(item, i -> new ArrayList<>()).add(tag);
        });
        of.values().forEach(list -> list.sort(null));
        tags = of;
        items = read;
        LOG.info("An old mod asks for ore names while it loads: read {} item tags of {} packs in {} ms", read.size(), from, (System.nanoTime() - start) / 1_000_000);
    }

    /** The game's own data and each mod file's, lowest first, as the game stacks them. */
    private static List<PackResources> packs() {
        List<PackResources> out = new ArrayList<>();
        out.add(ServerPacksSource.createVanillaPackSource());
        for (var file : ModList.get().getModFiles()) {
            if (file.getMods().isEmpty() || file.getMods().get(0).getModId().equals("minecraft")) continue;
            String id = "mod/" + file.getMods().get(0).getModId();
            out.add(ResourcePackLoader.createPackForMod(file)
                    .openPrimary(new PackLocationInfo(id, Component.literal(id), PackSource.BUILT_IN, Optional.empty())));
        }
        return out;
    }
}
