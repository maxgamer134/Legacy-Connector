package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.*;

import com.mojang.serialization.Lifecycle;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.world.gen.structure.MapGenStructureIO;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.worldgen.VillageBuildingMemory;
import testmod1122.VillageHouse1122;

/**
 * A village building of a 1.12.2 mod is one component for the whole village, as the old StructureStart kept it: what it marked in the first chunk it still
 * knows in the next one and after the world was saved, it is left out once it answered false, and each building draws its own look.
 */
class VillageBuildingMemory1122Test {
    private static final VillageHouse1122.Handler HOUSE = new VillageHouse1122.Handler(false), RUIN = new VillageHouse1122.Handler(true);
    private static final BlockPos PLOT = new BlockPos(10, 70, 2);
    private static ProtoChunk start;
    private static WorldGenLevel level;

    @BeforeAll
    static void game() throws ReflectiveOperationException {
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        handlers().add(HOUSE);
        handlers().add(RUIN);
        MapGenStructureIO.registerStructureComponent(VillageHouse1122.class, "testHouse1122");
        MapGenStructureIO.registerStructureComponent(VillageHouse1122.Ruin.class, "testRuin1122");
        var biomes = new MappedRegistry<Biome>(Registries.BIOME, Lifecycle.stable()) {
            @Override
            public net.minecraft.core.Holder.Reference<Biome> getOrThrow(net.minecraft.resources.ResourceKey<Biome> key) {
                return null;
            }
        };
        start = new ProtoChunk(new ChunkPos(3, -2), UpgradeData.EMPTY, LevelHeightAccessor.create(0, 256), biomes, null);
        level = (WorldGenLevel) java.lang.reflect.Proxy.newProxyInstance(VillageBuildingMemory1122Test.class.getClassLoader(), new Class<?>[] {WorldGenLevel.class},
                (self, m, a) -> switch (m.getName()) {
                    case "hasChunk" -> true;
                    case "getChunk" -> (int) a[0] == 3 && (int) a[1] == -2 ? start : fail("another chunk than the village's start");
                    case "hashCode" -> 1;
                    case "equals" -> self == a[0];
                    case "getMinBuildHeight" -> -64;
                    case "getHeight" -> 384;
                    default -> m.getReturnType() == boolean.class ? (Object) false : m.getReturnType() == int.class ? (Object) 0 : m.getReturnType() == long.class ? (Object) 0L : null;
                });
    }

    @SuppressWarnings("unchecked")
    private static List<Object> handlers() throws ReflectiveOperationException {
        var f = legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.class.getDeclaredField("villageCreationHandlers");
        f.setAccessible(true);
        return (List<Object>) f.get(legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.instance());
    }

    @AfterAll
    static void forget() throws ReflectiveOperationException {
        handlers().remove(HOUSE);
        handlers().remove(RUIN);
    }

    @BeforeEach
    void nothingDone() {
        VillageHouse1122.DONE.clear();
        start.setUnsaved(false);
    }

    private static LegacyVillagePoolElement1122 building(VillageHouse1122.Handler handler, long seed) {
        return new LegacyVillagePoolElement1122(LegacyVillagePoolElement1122.key(handler), "plains", StructureTemplatePool.Projection.RIGID)
                .with(new VillageBuildingMemory(seed, new ChunkPos(3, -2))).inVillage(List.of(), List.of());
    }

    private static void place(LegacyVillagePoolElement1122 building, BlockPos plot, int chunkX) {
        building.place(null, level, null, null, plot, plot, Rotation.NONE, new BoundingBox(chunkX * 16, -64, 0, chunkX * 16 + 15, 319, 15), RandomSource.create(chunkX),
                LiquidSettings.IGNORE_WATERLOGGING, false);
    }

    private static LegacyVillagePoolElement1122 savedAndRead(LegacyVillagePoolElement1122 building) {
        var codec = LegacyVillagePoolElement1122.CODEC.codec();
        var tag = (CompoundTag) codec.encodeStart(NbtOps.INSTANCE, building).getOrThrow();
        return codec.parse(NbtOps.INSTANCE, tag).getOrThrow();
    }

    private static String look() {
        return VillageHouse1122.DONE.get(0).replace(" chest", "");
    }

    @Test
    void theNextChunkMeetsTheSameBuilding() {
        var house = building(HOUSE, 5);
        place(house, PLOT, 0);
        assertTrue(start.isUnsaved(), "the village's start is written again, with what the building remembers");
        place(house, PLOT, 1);
        assertEquals(List.of(look() + " chest", look()), VillageHouse1122.DONE, "one look, one chest");
        assertTrue(look().endsWith(" at 70"), look());
    }

    @Test
    void aSavedVillageGoesOnWhereItStopped() {
        for (BlockPos plot : new BlockPos[] {PLOT, PLOT.atY(-60)}) { // over and below 0, where 1.x knew no ground
            VillageHouse1122.DONE.clear();
            var house = building(HOUSE, 6);
            place(house, plot, 0);
            place(savedAndRead(house), plot, 1);
            assertEquals(List.of(look() + " chest", look()), VillageHouse1122.DONE);
            assertTrue(look().endsWith(" at " + plot.getY()), look());
        }
    }

    @Test
    void aBuildingThatAnswersFalseIsLeftOut() {
        var ruin = building(RUIN, 7);
        place(ruin, PLOT, 0);
        place(ruin, PLOT, 1);
        place(savedAndRead(ruin), PLOT, 1);
        assertEquals(1, VillageHouse1122.DONE.size());
    }

    @Test
    void eachBuildingHasALookOfItsOwn() {
        for (long seed = 1; seed <= 2; seed++) place(building(HOUSE, seed), PLOT, 0);
        assertNotEquals(VillageHouse1122.DONE.get(0), VillageHouse1122.DONE.get(1));
        place(building(HOUSE, 1), PLOT, 0);
        assertEquals(VillageHouse1122.DONE.get(0), VillageHouse1122.DONE.get(2), "the same in every world of one seed");
    }

    /** A piece an older version saved has no memory: it is made as it was then. */
    @Test
    void anOlderPieceIsMadeAsBefore() {
        var old = new LegacyVillagePoolElement1122(LegacyVillagePoolElement1122.key(HOUSE), "plains", StructureTemplatePool.Projection.RIGID);
        var tag = (CompoundTag) LegacyVillagePoolElement1122.CODEC.codec().encodeStart(NbtOps.INSTANCE, old).getOrThrow();
        assertFalse(tag.contains("memory"));
        place(old, PLOT, 0);
        place(savedAndRead(old), PLOT, 0);
        assertEquals(VillageHouse1122.DONE.get(0), VillageHouse1122.DONE.get(1));
        assertFalse(start.isUnsaved());
    }
}
