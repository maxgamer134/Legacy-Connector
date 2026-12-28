package org.kylebeep.legacyconnector.v1_18_2.world.structure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.serialization.Lifecycle;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderSet;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 1.18.2's {@code StructureStart.feature} of a structure of 1.21.1: a mod asks the structure registry for its id (Quark's village chests). */
class StructureView1182Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** A structure as the game has it: no 1.18.2 one. */
    private static final class Plain extends Structure {
        Plain() {
            super(new StructureSettings(HolderSet.direct()));
        }

        @Override
        protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
            return Optional.empty();
        }

        @Override
        public StructureType<?> type() {
            return StructureType.STRONGHOLD;
        }
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void theRegistryKnowsTheStructureOfAStartByItsView() {
        Plain structure = new Plain();
        MappedRegistry<Structure> registry = new MappedRegistry<>(Registries.STRUCTURE, Lifecycle.stable());
        ResourceKey<Structure> key = ResourceKey.create(Registries.STRUCTURE, Identifier.fromNamespaceAndPath("view1182test", "village"));
        registry.register(key, structure, RegistrationInfo.BUILT_IN);

        StructureStart start = new StructureStart(structure, new ChunkPos(0, 0), 0, new PiecesContainer(List.of()));
        ConfiguredStructureFeature1182<?> seen = Structures1182.getFeature(start);
        assertSame(seen, Structures1182.getFeature(start), "one view while it is held");
        assertEquals(key.identifier(), Structures1182.registryKey((net.minecraft.core.Registry) registry, seen));
        assertEquals(Optional.of(key), Structures1182.registryResourceKey((net.minecraft.core.Registry) registry, seen));
        assertEquals(key.identifier(), Structures1182.registryKey((net.minecraft.core.Registry) registry, structure));
        assertSame(Structures1182.feature(StructureType.STRONGHOLD), seen.feature);
        assertSame(StructureType.STRONGHOLD, seen.type());
        assertSame(Structures1182.configOf(structure), seen.config);
        assertEquals("start", new java.util.HashMap<Structure, String>(Map.of(structure, "start")).get(seen));
        assertNull(Structures1182.configured(null));
    }

    /** A mod takes a structure of the game from the registry and replaces its spawn overrides (Alex's Mobs): the structure itself has them, before and after modifiers ran. */
    @Test
    void spawnOverridesWrittenToAViewReachTheStructure() throws Exception {
        Plain structure = new Plain();
        ConfiguredStructureFeature1182<?> seen = Structures1182.cast(structure);
        assertSame(Structures1182.configured(structure), seen);
        assertSame(seen, Structures1182.cast(seen));
        assertNull(Structures1182.cast(null));
        org.junit.jupiter.api.Assertions.assertThrows(ClassCastException.class, () -> Structures1182.cast("no structure"));
        assertEquals(Map.of(), Structures1182.spawnOverrides(seen));

        var pieces = net.minecraft.world.level.levelgen.structure.StructureSpawnOverride.BoundingBoxType.PIECE;
        var first = Map.of(net.minecraft.world.entity.MobCategory.MONSTER,
                new net.minecraft.world.level.levelgen.structure.StructureSpawnOverride(pieces, net.minecraft.util.random.WeightedRandomList.create()));
        Structures1182.setSpawnOverrides(seen, first);
        assertEquals(first, structure.getModifiedStructureSettings().spawnOverrides());
        assertEquals(first, structure.modifiableStructureInfo().getOriginalStructureInfo().structureSettings().spawnOverrides());

        // structure modifiers start from it; a write after them changes what they made
        structure.modifiableStructureInfo().applyStructureModifiers(net.minecraft.core.Holder.direct(structure), List.of());
        assertEquals(first, structure.getModifiedStructureSettings().spawnOverrides());
        var second = Map.of(net.minecraft.world.entity.MobCategory.CREATURE,
                new net.minecraft.world.level.levelgen.structure.StructureSpawnOverride(pieces, net.minecraft.util.random.WeightedRandomList.create()));
        Structures1182.setSpawnOverrides(seen, second);
        assertEquals(second, structure.getModifiedStructureSettings().spawnOverrides());
        assertEquals(structure.step(), structure.getModifiedStructureSettings().step());
        assertSame(structure.biomes(), structure.getModifiedStructureSettings().biomes());
    }
}
