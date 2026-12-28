package org.kylebeep.legacyconnector.v1_18_2.world;

import com.mojang.serialization.Lifecycle;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.levelgen.WorldOptions;

/**
 * 1.18.2's private {@code WorldGenSettings.stable()}: whether the dimensions are vanilla's three with vanilla's generators. Its answer was the lifecycle
 * of the world's settings, and a world with other ones asks about "experimental settings"; a mod with a dimension of its own answers true there so that
 * nobody is asked. 1.21.1 makes the same check per dimension when it bakes them ({@code WorldDimensions.bake}).
 */
public final class StableDimensions1182 {
    private StableDimensions1182() {}

    /** What the layer's mixin gives {@code WorldGenSettings}. */
    public interface Settings {
        boolean legacyconnector$stable();
    }

    /** The baked dimensions, as stable ones when 1.21.1 calls them experimental and a hook of {@code stable()} says otherwise. */
    public static WorldDimensions.Complete baked(WorldDimensions.Complete complete) {
        if (complete.lifecycle() == Lifecycle.stable()) return complete;
        // the options are not known here; 1.18.2's own check read the seed only to compare the generators' seeds with it
        Object settings = new WorldGenSettings(new WorldOptions(0L, false, false), new WorldDimensions(complete.dimensions()));
        if (!((Settings) settings).legacyconnector$stable()) return complete;
        return new WorldDimensions.Complete(stable(complete.dimensions()), complete.specialWorldProperty());
    }

    /** The same entries in the same order, each and all of them stable. */
    static <T> Registry<T> stable(Registry<T> registry) {
        MappedRegistry<T> out = new MappedRegistry<>(registry.key(), Lifecycle.stable());
        for (Holder.Reference<T> h : registry.listElements().toList()) {
            out.register(h.key(), h.value(), new RegistrationInfo(registry.registrationInfo(h.key()).flatMap(RegistrationInfo::knownPackInfo), Lifecycle.stable()));
        }
        return out.freeze();
    }
}
