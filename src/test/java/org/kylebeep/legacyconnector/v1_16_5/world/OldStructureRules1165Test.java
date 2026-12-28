package org.kylebeep.legacyconnector.v1_16_5.world;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_18_2.migrate.RegistryNames1182;
import org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192;

/** What the structures of 1.14 to 1.17 mods rely on: a piece made from an empty tag, and biomes that answer their name before a world, in the old spelling. */
class OldStructureRules1165Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        }
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final class Piece extends StructurePiece {
        Piece(CompoundTag tag) {
            super(StructurePieceType.JIGSAW, tag);
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox box, ChunkPos chunk,
                BlockPos pos) {
        }
    }

    @Test
    void aPieceIsMadeFromATagWithoutABox() {
        CompoundTag empty = new CompoundTag();
        assertNotNull(new Piece(Structures1165.withBox(empty)).getBoundingBox());
        assertFalse(empty.contains("BB"), "the mod's own (shared) tag stays as it is");
        CompoundTag saved = new CompoundTag();
        saved.putIntArray("BB", new int[] {1, 2, 3, 4, 5, 6});
        assertSame(saved, Structures1165.withBox(saved));
        assertArrayEquals(new int[] {1, 2, 3, 4, 5, 6}, Structures1165.createTag(new Piece(saved).getBoundingBox()).getAsIntArray());
    }

    @Test
    void aBiomeOfTheGameAnswersItsNameBeforeAWorld() {
        Identifier id = Identifier.withDefaultNamespace("windswept_hills");
        Object biome = BuiltinRegistries1192.vanillaValue(Registries.BIOME, id);
        assertNotNull(biome);
        assertEquals(id, RegistryNames1182.getRegistryName(biome));
    }

    @Test
    void theExplorableBiomesAreTheOverworlds() {
        java.util.Set<String> names = new java.util.HashSet<>();
        for (Object biome : org.kylebeep.legacyconnector.v1_15_2.migrate.Biomes1152.explorable()) names.add(RegistryNames1182.getRegistryName(biome).getPath());
        org.junit.jupiter.api.Assertions.assertTrue(names.containsAll(List.of("plains", "desert", "windswept_hills", "ocean")), names.toString());
        assertFalse(names.contains("nether_wastes") || names.contains("the_end"));
    }

    @Test
    void theTextOfABiomesNameIsTheOldOne() {
        Identifier id = Identifier.withDefaultNamespace("old_growth_pine_taiga");
        assertEquals("giant_tree_taiga", BiomeNames1165.oldPath(id));
        assertEquals("minecraft:giant_tree_taiga", BiomeNames1165.oldString(id));
        assertEquals("nether", BiomeNames1165.oldPath1152(Identifier.withDefaultNamespace("nether_wastes")));
        assertEquals("nether_wastes", BiomeNames1165.oldPath(Identifier.withDefaultNamespace("nether_wastes")));
        assertEquals("windswept_hills", BiomeNames1165.oldPath(Identifier.fromNamespaceAndPath("m", "windswept_hills")));
    }
}
