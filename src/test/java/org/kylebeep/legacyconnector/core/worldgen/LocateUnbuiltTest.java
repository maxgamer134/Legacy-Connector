package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.Lifecycle;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.HolderSet;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** {@code /locate structure} for what only a mod's code builds and has not built: answered at once, saying so, in every dimension. */
class LocateUnbuiltTest {
    private static final ResourceLocation HUT = ResourceLocation.fromNamespaceAndPath("mymod", "hut");

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void anUnbuiltGeneratorStructureSaysWhyNothingIsFound() {
        var structures = new MappedRegistry<Structure>(Registries.STRUCTURE, Lifecycle.stable());
        var hut = new LegacyGeneratorStructure(new Structure.StructureSettings(HolderSet.direct(), Map.of(),
                GenerationStep.Decoration.SURFACE_STRUCTURES, TerrainAdjustment.NONE), "mymod:legacy_worldgen/huts");
        structures.register(ResourceKey.create(Registries.STRUCTURE, HUT), hut, RegistrationInfo.BUILT_IN);
        for (boolean modDimension : new boolean[] {false, true}) {
            var answer = LegacyStructureIndex.unbuilt(structures, Set.of(HUT), "mymod:hut", modDimension);
            assertTrue(answer.getRawMessage().getString().startsWith("No mymod:hut has been built in this world yet"), answer.getRawMessage().getString());
        }
        // the game searches for what it can start itself, and when nothing was asked for by id
        assertNull(LegacyStructureIndex.unbuilt(structures, Set.of(HUT, ResourceLocation.withDefaultNamespace("igloo")), "#tag", false));
        assertNull(LegacyStructureIndex.unbuilt(structures, Set.of(), "#tag", false));
    }
}
