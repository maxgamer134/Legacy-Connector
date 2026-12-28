package org.kylebeep.legacyconnector.v1_18_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries;
import legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistry;
import net.minecraft.core.DefaultedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The point of interest types had the default {@code unemployed} until 1.18.2, for vanilla's registry and Forge's; 1.19.2 and 1.20.1 had none. */
class PoiRegistryDefault1182Test {
    private static final Identifier UNEMPLOYED = Identifier.withDefaultNamespace("unemployed"), UNKNOWN = Identifier.fromNamespaceAndPath("m", "none");

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static PoiType butcher() {
        return BuiltInRegistries.POINT_OF_INTEREST_TYPE.getValueOrThrow(PoiTypes.BUTCHER);
    }

    @Test
    void forgesRegistryNamesTheDefaultForAnUnknownType() {
        ForgeRegistry<PoiType> types = (ForgeRegistry<PoiType>) PoiTypes1182.forgeRegistry();
        assertEquals(UNEMPLOYED, types.getDefaultKey());
        assertEquals(UNEMPLOYED, types.getKey(PoiTypes1182.none()));
        assertEquals(UNEMPLOYED, types.getKey(new PoiType(Set.of(), 7, 7)));
        assertSame(PoiTypes1182.none(), types.getValue(UNKNOWN));
        assertSame(PoiTypes1182.none(), types.getValue(UNEMPLOYED));
        assertSame(PoiTypes1182.none(), types.getValue(types.getID(PoiTypes1182.none())), "its number reads back as itself");
        assertEquals(PoiTypes.BUTCHER.identifier(), types.getKey(butcher()));
        assertSame(butcher(), types.getValue(types.getID(butcher())));
    }

    @Test
    @SuppressWarnings("unchecked")
    void soDoesTheGamesRegistry() {
        DefaultedRegistry<PoiType> types = (DefaultedRegistry<PoiType>) PoiTypes1182.registry();
        assertEquals(UNEMPLOYED, types.getDefaultKey());
        assertEquals(UNEMPLOYED, types.getKey(null));
        assertNull(types.getValue(UNKNOWN));
        assertEquals(PoiTypes.BUTCHER.identifier(), types.getKey(butcher()));
        assertSame(butcher(), types.getValue(PoiTypes.BUTCHER));
        assertEquals("unemployed", Members1182.poiName(PoiTypes1182.none()));
    }

    @Test
    void laterForgeHadNone() {
        assertNotNull(ForgeRegistries.POI_TYPES);
        assertNull(((ForgeRegistry<PoiType>) ForgeRegistries.POI_TYPES).getDefaultKey());
        assertNull(ForgeRegistries.POI_TYPES.getKey(null));
    }
}
