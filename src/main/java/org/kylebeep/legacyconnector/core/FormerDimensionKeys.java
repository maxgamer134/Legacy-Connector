package org.kylebeep.legacyconnector.core;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The keys earlier builds gave a mod's dimension when they took another mod for its owner ({@link LegacyModRecord#formerOwner}). */
public final class FormerDimensionKeys {
    /** A mod dimension: its key now and those it may have had, the likeliest first ({@link #of}). */
    public record Dimension(ResourceLocation now, List<ResourceLocation> former) {}

    /** Each answers the mod dimensions of one legacy version, in the order of their numbers, in which earlier builds named them. */
    private static final List<Supplier<List<Dimension>>> VERSIONS = new CopyOnWriteArrayList<>();

    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Dimensions");
    /** The warnings given: the game asks for a level's folder several times. */
    private static final Set<String> DOUBTS = ConcurrentHashMap.newKeySet();

    private FormerDimensionKeys() {}

    public static void dimensionsOf(Supplier<List<Dimension>> version) {
        VERSIONS.add(version);
    }

    public static Path folder(Path world, ResourceLocation key) {
        return world.resolve("dimensions").resolve(key.getNamespace()).resolve(key.getPath());
    }

    /** The key whose folder holds a dimension's chunks in a world that has none under {@code now}: the first of {@code others} with a folder, else its former key; or null. */
    public static ResourceLocation saved(Path world, ResourceLocation now, List<ResourceLocation> others) {
        for (ResourceLocation key : others) if (Files.isDirectory(folder(world, key))) return key;
        ResourceLocation former = assign(all(), key -> Files.isDirectory(folder(world, key)), doubt -> {
            if (DOUBTS.add(world + " " + doubt)) LOG.warn("{} ({})", doubt, world);
        }).get(now);
        return former != null && Files.isDirectory(folder(world, former)) ? former : null;
    }

    /** The key now of the dimension that had the key {@code former} in the running world (without one: that earlier builds would have given it), or null. */
    public static ResourceLocation now(ResourceLocation former) {
        List<Dimension> all = all();
        if (all.stream().noneMatch(d -> d.former().contains(former))) return null;
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        Path world = server == null ? null : server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
        for (var e : assign(all, key -> world != null && Files.isDirectory(folder(world, key)), doubt -> {}).entrySet()) if (e.getValue().equals(former)) return e.getKey();
        return null;
    }

    private static List<Dimension> all() {
        List<Dimension> out = new ArrayList<>();
        for (var version : VERSIONS) out.addAll(version.get());
        return out;
    }

    /**
     * One former key for each dimension, never the same for two: they would write the same region files. Mods that were taken for one ({@code second:moon} and
     * {@code third:moon} were {@code first:moon} and {@code first:moon_6}) are told apart by the world's folders. A folder only one dimension can have had is
     * that one's; what is left goes by the order in which earlier builds gave the names, and {@code doubts} is told of each folder given by that order alone.
     */
    static Map<ResourceLocation, ResourceLocation> assign(List<Dimension> dimensions, Predicate<ResourceLocation> inWorld, Consumer<String> doubts) {
        Set<ResourceLocation> given = new HashSet<>();
        for (Dimension d : dimensions) given.add(d.now());
        List<Dimension> open = new ArrayList<>();
        Map<ResourceLocation, Integer> claims = new HashMap<>();
        for (Dimension d : dimensions) {
            if (d.former().isEmpty() || inWorld.test(d.now())) continue; // saved under its key already: an earlier folder is another one's
            open.add(d);
            for (ResourceLocation key : d.former()) claims.merge(key, 1, Integer::sum);
        }
        Map<ResourceLocation, ResourceLocation> out = new LinkedHashMap<>();
        give(open, out, given, key -> claims.get(key) == 1 && inWorld.test(key));
        Set<ResourceLocation> sure = Set.copyOf(out.keySet());
        give(open, out, given, inWorld);
        out.forEach((now, key) -> {
            if (sure.contains(now)) return;
            List<String> others = open.stream().filter(d -> !d.now().equals(now) && !sure.contains(d.now()) && d.former().contains(key))
                    .map(d -> d.now().toString()).toList();
            if (!others.isEmpty()) doubts.accept("The folder of " + key + " can hold the land of " + now + " or of " + String.join(" or ", others) + ": " + now
                    + " uses it, by the order of their numbers. Nothing in it was moved or deleted");
        });
        give(open, out, given, key -> true);
        return out;
    }

    private static void give(List<Dimension> open, Map<ResourceLocation, ResourceLocation> out, Set<ResourceLocation> given, Predicate<ResourceLocation> fits) {
        for (Dimension d : open) {
            if (out.containsKey(d.now())) continue;
            for (ResourceLocation key : d.former()) {
                if (given.contains(key) || !fits.test(key)) continue;
                given.add(key);
                out.put(d.now(), key);
                break;
            }
        }
    }

    /**
     * {@code names}: what the provider class and the type suggest, null for none; each is also tried with the dimension's number, which it got when the mod
     * taken for the owner had a dimension of that name itself. {@code taken}: the keys dimensions have now, which are theirs.
     */
    public static List<ResourceLocation> of(Class<?> provider, int dimension, ResourceLocation now, Predicate<ResourceLocation> taken, String... names) {
        LegacyModRecord before = provider == null ? null : LegacyModRecord.formerOwner(provider);
        if (before == null || before.holds(provider)) return List.of();
        String namespace = (before.container != null ? before.container.getModId() : before.legacyId).toLowerCase(Locale.ROOT);
        List<ResourceLocation> out = new ArrayList<>(2);
        if (!ResourceLocation.isValidNamespace(namespace)) return out;
        List<String> paths = new ArrayList<>(List.of(now.getPath()));
        String number = "_" + (dimension < 0 ? "m" + -dimension : Integer.toString(dimension));
        for (String name : names) if (name != null) paths.addAll(List.of(name, name + number));
        for (String path : paths) {
            if (!ResourceLocation.isValidPath(path)) continue;
            // the plain name is another dimension's of this mod, so it was that one's before too: two levels must not share a folder
            if (!path.equals(now.getPath()) && taken.test(now.withPath(path))) continue;
            ResourceLocation key = ResourceLocation.fromNamespaceAndPath(namespace, path);
            if (!key.equals(now) && !out.contains(key) && !taken.test(key)) out.add(key);
        }
        return out;
    }
}
