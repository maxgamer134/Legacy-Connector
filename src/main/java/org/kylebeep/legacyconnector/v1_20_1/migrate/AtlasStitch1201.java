package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * Up to 1.19.2 {@code TextureAtlas.prepareToStitch(resources, names, profiler, mipLevel)} collected the names of the atlas's sprites into a set before it read
 * them; a mod's mixin adds its own to that set (Watut's particle icons). 1.21.1 reads the atlas definitions instead, so the mixin moves here (mixin-targets C
 * row). When one did, the set of each atlas goes through {@link #prepareToStitch} where the legacy stitch event is posted, and what was added joins the atlas.
 */
public final class AtlasStitch1201 {
    private final TextureAtlas atlas;

    private AtlasStitch1201(TextureAtlas atlas) {
        this.atlas = atlas;
    }

    /** The {@code this} of the old method, for a handler that takes the mixin for the atlas. */
    public static TextureAtlas atlas(Object self) {
        return ((AtlasStitch1201) self).atlas;
    }

    /** The names mods add to those of {@code atlas} through the old method. */
    public static Set<Identifier> added(TextureAtlas atlas, Set<Identifier> names, ResourceManager resources) {
        if (!MixedIn1201.any(AtlasStitch1201.class)) return Set.of();
        Set<Identifier> all = new AtlasStitch1201(atlas).prepareToStitch(resources, names.stream(), InactiveProfiler.INSTANCE, 0);
        all.addAll(new AtlasStitch1201(atlas).prepareToStitch1144(resources, new LinkedHashSet<>(all), InactiveProfiler.INSTANCE));
        all.removeAll(names);
        return all;
    }

    /** The old method up to its second section: the set is its first local, there when the profiler moves on. */
    private Set<Identifier> prepareToStitch(ResourceManager resources, Stream<Identifier> names, ProfilerFiller profiler, int mipLevel) {
        profiler.push("preparing");
        Set<Identifier> sprites = names.collect(Collectors.toCollection(LinkedHashSet::new));
        profiler.popPush("extracting_frames");
        profiler.pop();
        return sprites;
    }

    /** The same in 1.14.4, whose method took the names as an {@code Iterable} and made the set before its first section. */
    private Set<Identifier> prepareToStitch1144(ResourceManager resources, Iterable<Identifier> names, ProfilerFiller profiler) {
        Set<Identifier> sprites = new LinkedHashSet<>();
        profiler.push("preparing");
        for (Identifier name : names) sprites.add(name);
        profiler.popPush("extracting_frames");
        profiler.pop();
        return sprites;
    }
}
