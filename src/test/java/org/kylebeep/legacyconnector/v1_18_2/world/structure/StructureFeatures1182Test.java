package org.kylebeep.legacyconnector.v1_18_2.world.structure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.levelgen.structure.StructureType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Forge 1.18.2's {@code STRUCTURE_FEATURES} listed vanilla's structure features next to the mods' ones; a mod listing it casts every entry to
 * {@code StructureFeature}. 1.21.1's own structure types are served as one view each.
 */
class StructureFeatures1182Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @SuppressWarnings("unchecked")
    private static IForgeRegistry<Object> registry() {
        return Structures1182.structureFeatures();
    }

    @Test
    void vanillaTypesAreStructureFeaturesUnderTheirOwnIds() {
        Identifier mineshaft = Identifier.withDefaultNamespace("mineshaft");
        Object feature = registry().getValue(mineshaft);
        assertInstanceOf(StructureFeature1182.class, feature);
        assertSame(feature, registry().getValue(mineshaft), "one view per type");
        assertSame(feature, Structures1182.feature(StructureType.MINESHAFT));
        assertSame(StructureType.MINESHAFT, ((VanillaStructureFeature1182) feature).type());
        assertEquals(mineshaft, ((VanillaStructureFeature1182) feature).getRegistryName());
        assertEquals(mineshaft, org.kylebeep.legacyconnector.v1_18_2.migrate.RegistryNames1182.getRegistryName(feature));
        assertEquals(mineshaft, registry().getKey(feature));
        assertTrue(registry().containsKey(mineshaft));
        assertTrue(registry().containsValue(feature));
        assertEquals(BuiltInRegistries.STRUCTURE_TYPE.getId(StructureType.MINESHAFT), ((legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistry<Object>) registry()).getID(feature));
        assertSame(StructureType.MINESHAFT.codec(), ((VanillaStructureFeature1182) feature).codec());
        assertNull(registry().getValue(Identifier.fromNamespaceAndPath("sf1182test", "absent")));
    }

    @Test
    void listingAnswersEveryTypeAsAFeature() {
        Collection<Object> values = registry().getValues();
        assertEquals(BuiltInRegistries.STRUCTURE_TYPE.size(), values.size());
        for (Object v : values) assertInstanceOf(StructureFeature1182.class, v);
        assertTrue(values.contains(Structures1182.feature(StructureType.JIGSAW)));
        assertEquals(BuiltInRegistries.STRUCTURE_TYPE.keySet(), registry().getKeys());
        for (var e : registry().getEntries()) assertSame(Structures1182.feature(BuiltInRegistries.STRUCTURE_TYPE.getValue(e.getKey().identifier())), e.getValue());
    }

    @Test
    void aLegacyFeatureIsItsOwnEntry() {
        assertSame(StructureFeature1182.VILLAGE, Structures1182.feature(StructureFeature1182.VILLAGE));
        assertNull(Structures1182.feature(null));
    }

    @Test
    void theCodecRoundTripsTheViews() {
        var codec = registry().getCodec();
        Object feature = Structures1182.feature(StructureType.STRONGHOLD);
        var encoded = codec.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, feature).getOrThrow();
        assertEquals("minecraft:stronghold", encoded.getAsString());
        assertSame(feature, codec.parse(com.mojang.serialization.JsonOps.INSTANCE, encoded).getOrThrow());
    }
}
