package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;

import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import org.kylebeep.legacyconnector.util.LegacyCallers;

/**
 * Registrations a legacy mod makes through one of vanilla's own static helpers after the registries closed. Forge kept vanilla's registries open until
 * the game started (1.14.4 to 1.20.1), so mods call {@code StructurePieceType.setPieceId}, {@code StructureProcessorType.register},
 * {@code TreeDecoratorType.register}, {@code LootItemFunctions.register}, ... in common setup or its deferred work. {@code Registry.register} in the mod's
 * own code is redirected to {@link MiscCompat#registerLate}; the call inside a vanilla helper is vanilla code, so the registry itself has to let it through
 * ({@code LateVanillaHelperMixin}). A native mod's late registration keeps failing, as does any on a data pack registry.
 */
public final class LateRegistration1201 {
    private LateRegistration1201() {}

    /** One registration on {@code registry}: opened for this entry when it is closed and a legacy mod is the one registering, else {@code vanilla} as it is. */
    public static <T> Holder.Reference<T> register(MappedRegistry<T> registry, ResourceKey<T> key, Supplier<Holder.Reference<T>> vanilla) {
        if (!registry.frozen || !BuiltInRegistries.REGISTRY.containsKey(registry.key().identifier()) || !legacyCaller()) return vanilla.get();
        return open(registry, key, vanilla);
    }

    static <T> Holder.Reference<T> open(MappedRegistry<T> registry, ResourceKey<T> key, Supplier<Holder.Reference<T>> vanilla) {
        synchronized (MiscCompat.LATE_REGISTRATION) {
            var present = registry.get(key);
            if (present.isPresent()) {
                MiscCompat.logDuplicate(registry, key.identifier());
                return present.get();
            }
            boolean frozen = registry.frozen;
            registry.frozen = false;
            try {
                return vanilla.get();
            } finally {
                registry.frozen = frozen;
            }
        }
    }

    private static boolean legacyCaller() {
        return StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE)
                .walk(s -> registeredBy(s.map(StackWalker.StackFrame::getDeclaringClass), LegacyCallers::fromTranslatedJar));
    }

    /** Whether the nearest class that is neither the game's, the JDK's nor the layer's is a legacy mod's: the one that called vanilla's helper. */
    static boolean registeredBy(Stream<Class<?>> frames, Predicate<Class<?>> translated) {
        return frames.filter(c -> !platform(c.getName())).findFirst().map(translated::test).orElse(false);
    }

    private static boolean platform(String name) {
        return name.startsWith("net.minecraft.") || name.startsWith("java.") || name.startsWith("jdk.")
                || name.startsWith("org.kylebeep.legacyconnector.") || name.startsWith("legacyconnector.") || name.startsWith("com.llamalad7.mixinextras.");
    }
}
