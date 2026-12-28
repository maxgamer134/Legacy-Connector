package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.entity.player.PlayerSkin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** A renderer a 1.20.1 mod's mixin adds under a name leaves the game's map, whose keys every mod's layer listener casts to the skin model. */
class NamedPlayerRenderersTest {
    @AfterEach
    void reset() {
        NamedPlayerRenderers.split(Map.of());
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void namedRenderersAreKeptApart() {
        Map built = new LinkedHashMap();
        built.put(PlayerSkin.Model.WIDE, "wide");
        built.put("mod:ghost", "ghost");
        built.put(PlayerSkin.Model.SLIM, "slim");
        Map<PlayerSkin.Model, String> now = NamedPlayerRenderers.split((Map<PlayerSkin.Model, String>) built);
        int seen = 0;
        for (PlayerSkin.Model model : now.keySet()) if (model != null) seen++;   // the loop of a layer listener
        assertEquals(2, seen);
        assertEquals("slim", now.get(PlayerSkin.Model.SLIM));
        assertEquals(Map.of("mod:ghost", "ghost"), NamedPlayerRenderers.all());
        assertEquals(List.of("default", "slim", "mod:ghost"), List.copyOf(ClientCompat.skinNames(now.keySet())));
    }

    @Test
    void aMapOfModelsIsLeftAloneAndForgetsTheLastNames() {
        NamedPlayerRenderers.split(Map.of("mod:ghost", "ghost"));
        Map<PlayerSkin.Model, String> built = Map.of(PlayerSkin.Model.WIDE, "wide");
        assertSame(built, NamedPlayerRenderers.split(built));
        assertEquals(Set.of("default"), ClientCompat.skinNames(built.keySet()));
    }
}
