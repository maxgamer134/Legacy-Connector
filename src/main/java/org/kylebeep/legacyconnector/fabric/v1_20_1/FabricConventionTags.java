package org.kylebeep.legacyconnector.fabric.v1_20_1;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ConventionTags1201;

/**
 * {@code TagKey.create} of a Fabric 1.20.1 mod: a common tag ({@code c:iron_ingots}) under its 1.21.1 name, by the loader's table the mod's data went through
 * ({@code FabricTags}, also for Fabric API's old tool tags), so code and data agree. Everything else goes the way of the 1.20.1 lane.
 */
public final class FabricConventionTags {
    private static final MethodHandle MAP = find();

    private FabricConventionTags() {}

    private static MethodHandle find() {
        try {
            Class<?> c = Class.forName("org.kylebeep.legacyconnector.loader.fabric.FabricTags", true, FabricConventionTags.class.getClassLoader());
            return MethodHandles.publicLookup().findStatic(c, "map", MethodType.methodType(String.class, String.class, String.class));
        } catch (ReflectiveOperationException | LinkageError e) {
            return null; // no loader table: the names stay
        }
    }

    public static <T> TagKey<T> create(ResourceKey<? extends Registry<T>> registry, Identifier location) {
        if (MAP != null && location != null && (location.getNamespace().equals("c") || location.getNamespace().equals("fabric"))) {
            try {
                Identifier now = Identifier.tryParse((String) MAP.invokeExact(registry.identifier().getPath(), location.toString()));
                if (now != null) location = now;
            } catch (Throwable t) {
                // the old name
            }
        }
        return ConventionTags1201.create(registry, location);
    }
}
