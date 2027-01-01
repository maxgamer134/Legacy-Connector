package org.kylebeep.legacyconnector.v1_18_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Until 1.18.2 {@code PoiType.toString()} was the type's name, and mods register their types under it. 1.21.1's record answers its states, which is no id:
 * the mod's registration ended there and none of its point types existed.
 */
class PoiTypeName1182Test {
    @BeforeAll
    static void boot() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void aTypeAnswersTheNameItWasMadeWith() {
        PoiType portal = Villagers1182.newPoiType("sky_portal", Set.of(), 0, 1);
        PoiType smith = Villagers1182.newPoiType("sky_smith", Set.of(), 1, type -> true, 1);
        assertEquals("sky_portal", Villagers1182.name(portal));
        assertEquals("sky_smith", Villagers1182.name(smith));
        // where no call is redirected: a string builder, String.valueOf
        assertEquals("sky_portal", String.valueOf(portal));
        assertEquals(ResourceLocation.fromNamespaceAndPath("sky", "sky_smith"), ResourceLocation.fromNamespaceAndPath("sky", "" + smith));
    }

    @Test
    void theGamesTypesAnswerThePathOfTheirId() {
        assertEquals("butcher", Villagers1182.name(BuiltInRegistries.POINT_OF_INTEREST_TYPE.getOrThrow(PoiTypes.BUTCHER)));
        assertEquals("nether_portal", Villagers1182.name(BuiltInRegistries.POINT_OF_INTEREST_TYPE.getOrThrow(PoiTypes.NETHER_PORTAL)));
    }

    @Test
    void aTypeWithANameIsStillTheRecordOfItsStates() {
        PoiType named = Villagers1182.newPoiType("sky_portal", Set.of(), 3, 7);
        assertEquals(3, named.maxTickets());
        assertEquals(7, named.validRange());
        assertEquals(Set.of(), Set.copyOf(named.matchingStates()));
        // the game's record compares its set of states by identity: two types are never equal, named or not
        assertNotEquals(new PoiType(Set.of(), 3, 7), named);
        assertNotEquals(named, new PoiType(Set.of(), 3, 7));
    }

    /** A mod's subclass: its own text if it has one; without one the record's text is no name. */
    @Test
    void aModsSubclassAnswersItsOwnText() {
        PoiType own = new PoiType(Set.of(), 1, 1) {
            @Override
            public String toString() {
                return "mine";
            }
        };
        assertEquals("mine", Villagers1182.name(own));
    }
}
