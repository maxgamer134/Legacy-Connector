package org.kylebeep.legacyconnector.v1_18_2.client;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.resources.Identifier;

/**
 * The order of the legacy stitch events. Up to 1.19.2 the model bakery stitched the model atlases in one loop over a hash map of their names, so
 * their events came in a fixed order with the block atlas first, and a mod may fill a table in the block atlas's event and read it in a later one.
 * 1.21.1 reads the atlas definitions on the reload's workers, in any order. So the first of these
 * atlases read in a reload posts the events of all of them in the old order, and the others take their sprites from there.
 */
final class StitchOrder1182 {
    /** The model atlases' definitions in the old loop's order (beds and shulker boxes shared a bucket there, as did banners and shields). */
    static final List<Identifier> MODEL_ATLASES = Stream.of("blocks", "signs", "banner_patterns", "shield_patterns", "chests", "beds", "shulker_boxes")
            .map(Identifier::withDefaultNamespace).toList();

    /** Sprites of the model atlases whose event ran in this reload and whose definition was not read yet. */
    private final Map<Identifier, Collection<Identifier>> ready = new HashMap<>();

    /**
     * The sprites mods add to the atlas of {@code definition}; {@code post} posts one atlas's event. A model atlas without a kept result starts a
     * new reload: each atlas reads its definition once per reload. Other atlases (particles, paintings, effects) stitched on their own.
     */
    synchronized Collection<Identifier> sprites(Identifier definition, Function<Identifier, Collection<Identifier>> post) {
        if (!MODEL_ATLASES.contains(definition)) return post.apply(definition);
        Collection<Identifier> kept = ready.remove(definition);
        if (kept != null) return kept;
        ready.clear();
        for (Identifier atlas : MODEL_ATLASES) ready.put(atlas, post.apply(atlas));
        return ready.remove(definition);
    }
}
