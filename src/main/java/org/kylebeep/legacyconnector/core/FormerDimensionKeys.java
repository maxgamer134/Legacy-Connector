package org.kylebeep.legacyconnector.core;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;

/** The keys earlier builds gave a mod's dimension when they took another mod for its owner ({@link LegacyModRecord#formerOwner}). */
public final class FormerDimensionKeys {
    private FormerDimensionKeys() {}

    public static Path folder(Path world, ResourceLocation key) {
        return world.resolve("dimensions").resolve(key.getNamespace()).resolve(key.getPath());
    }

    /** The first of the keys a world has a folder of, or null. */
    public static ResourceLocation saved(Path world, List<ResourceLocation> keys) {
        for (ResourceLocation key : keys) if (Files.isDirectory(folder(world, key))) return key;
        return null;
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
