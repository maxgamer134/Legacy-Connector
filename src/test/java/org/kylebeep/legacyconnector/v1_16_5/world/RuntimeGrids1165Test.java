package org.kylebeep.legacyconnector.v1_16_5.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.serialization.Lifecycle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeatureConfiguration1171;

/** What a mod writes into a generator's structure settings while a world loads reaches that level's structure sets. */
class RuntimeGrids1165Test {
    @BeforeAll
    static void boot() {
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final StructureSpacing1165.Parts PARTS = new StructureSpacing1165.Parts(Vec3i.ZERO,
            StructurePlacement.FrequencyReductionMethod.DEFAULT, 1.0F, 5, Optional.empty());

    private final MappedRegistry<StructureSet> registry = new MappedRegistry<>(Registries.STRUCTURE_SET, Lifecycle.stable());

    private Holder<StructureSet> set(String path, int spacing, int separation) {
        return registry.register(ResourceKey.create(Registries.STRUCTURE_SET, ResourceLocation.withDefaultNamespace(path)), new StructureSet(List.of(),
                new RandomSpreadStructurePlacement(Vec3i.ZERO, StructurePlacement.FrequencyReductionMethod.DEFAULT, 1.0F, 5, Optional.empty(), spacing, separation,
                        RandomSpreadType.LINEAR)), RegistrationInfo.BUILT_IN);
    }

    @Test
    void aWrittenGridIsTheSetsAndATakenOutStructureHasNone() {
        Holder<StructureSet> villages = set("villages", 34, 8);
        Holder<StructureSet> temples = set("jungle_temples", 32, 8);
        Holder<StructureSet> nether = set("nether_complexes", 27, 4);
        Map<String, List<StructureFeature1171<?>>> features = Map.of("minecraft:villages", List.of(StructureFeature1171.VILLAGE),
                "minecraft:jungle_temples", List.of(StructureFeature1171.JUNGLE_TEMPLE),
                "minecraft:nether_complexes", List.of(StructureFeature1171.NETHER_BRIDGE, StructureFeature1171.BASTION_REMNANT));
        Map<StructureFeature1171<?>, StructureFeatureConfiguration1171> written = new HashMap<>();
        written.put(StructureFeature1171.VILLAGE, new StructureFeatureConfiguration1171(12, 3, 5));
        written.put(StructureFeature1171.JUNGLE_TEMPLE, null);
        written.put(StructureFeature1171.BASTION_REMNANT, null);
        List<Holder<StructureSet>> out = RuntimeGrids1165.changed(List.of(villages, temples, nether), written,
                s -> features.get(s.unwrapKey().orElseThrow().location().toString()), p -> PARTS);
        assertEquals(2, out.size(), "the temples are gone; the fortress keeps the nether's set");
        assertEquals(12, ((RandomSpreadStructurePlacement) out.get(0).value().placement()).spacing());
        assertSame(nether, out.get(1));

        StructurePlacement temple = temples.value().placement();
        Map<net.minecraft.world.level.levelgen.structure.Structure, List<StructurePlacement>> placements = new HashMap<>();
        placements.put(null, new ArrayList<>(List.of(villages.value().placement(), temple, nether.value().placement())));
        RuntimeGrids1165.replacePlacements(placements, List.of(villages, temples, nether), out);
        assertEquals(List.of(out.get(0).value().placement(), nether.value().placement()), placements.get(null));
    }
}
