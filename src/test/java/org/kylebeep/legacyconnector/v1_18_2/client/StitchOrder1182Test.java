package org.kylebeep.legacyconnector.v1_18_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** The legacy stitch events come in the old model bakery's order, whatever order the atlases are read in. */
class StitchOrder1182Test {
    private static final Identifier BLOCKS = Identifier.withDefaultNamespace("blocks");
    private static final Identifier BANNERS = Identifier.withDefaultNamespace("banner_patterns");
    private static final Identifier PARTICLES = Identifier.withDefaultNamespace("particles");
    private static final Identifier FLAG = Identifier.fromNamespaceAndPath("test", "entity/flag");

    private final List<Identifier> posted = new ArrayList<>();
    /** What a mod fills in the block atlas's event and reads in the banner atlas's. */
    private final Map<String, Identifier> table = new HashMap<>();

    private Collection<Identifier> post(Identifier atlas) {
        posted.add(atlas);
        if (atlas.equals(BLOCKS)) table.put("flag", FLAG);
        return atlas.equals(BANNERS) ? List.copyOf(table.values()) : List.of();
    }

    @Test
    void theBlockAtlasComesFirstWhenAnotherIsReadFirst() {
        StitchOrder1182 order = new StitchOrder1182();
        assertEquals(List.of(FLAG), List.copyOf(order.sprites(BANNERS, this::post)));
        assertEquals(StitchOrder1182.MODEL_ATLASES, posted);
        assertEquals(List.of(), List.copyOf(order.sprites(BLOCKS, this::post)));
        assertEquals(StitchOrder1182.MODEL_ATLASES.size(), posted.size(), "one event per atlas and reload");
    }

    @Test
    void everyReloadPostsTheEventsAgain() {
        StitchOrder1182 order = new StitchOrder1182();
        for (Identifier atlas : StitchOrder1182.MODEL_ATLASES.reversed()) order.sprites(atlas, this::post);
        assertEquals(StitchOrder1182.MODEL_ATLASES, posted);
        order.sprites(BANNERS, this::post);
        assertEquals(2 * StitchOrder1182.MODEL_ATLASES.size(), posted.size());
    }

    @Test
    void otherAtlasesAreStitchedOnTheirOwn() {
        new StitchOrder1182().sprites(PARTICLES, this::post);
        assertEquals(List.of(PARTICLES), posted);
    }
}
