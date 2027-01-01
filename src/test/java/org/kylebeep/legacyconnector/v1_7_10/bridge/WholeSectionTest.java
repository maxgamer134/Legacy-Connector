package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.mojang.serialization.Lifecycle;
import java.util.ArrayList;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod that puts a section of its own into a loaded chunk. */
class WholeSectionTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @AfterEach
    void forget() throws ReflectiveOperationException {
        for (String name : new String[] {"LIGHT", "CHANGES", "BLOCK_ENTITIES"}) ((Map<?, ?>) field(name)).clear();
        ((java.util.Set<?>) field("SKY")).clear();
    }

    private static Object field(String name) throws ReflectiveOperationException {
        var field = RawStorageWrites.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(null);
    }

    @Test
    void aSpawnerInItHoldsAPig() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withServer().withWorldData();
        var biomes = new MappedRegistry<Biome>(Registries.BIOME, Lifecycle.stable());
        biomes.register(Biomes.PLAINS, Allocated.of(Biome.class), RegistrationInfo.BUILT_IN);
        var all = new ArrayList<Registry<?>>();
        BuiltInRegistries.REGISTRY.forEach(all::add);
        all.add(biomes.freeze());
        Allocated.set(level, BlocksLevel.class, "registries", new RegistryAccess.ImmutableRegistryAccess(all));
        Allocated.set(level, net.minecraft.server.level.ServerLevel.class, "capListenerHolder", new net.neoforged.neoforge.capabilities.CapabilityListenerHolder());
        var chunk = new LevelChunk(level, new ChunkPos(0, 0));
        var stone = Blocks.STONE.defaultBlockState();
        chunk.getSection(chunk.getSectionIndex(64)).setBlockState(0, 0, 0, stone, false); // no change of an empty section, which the light would hear of
        var at = new BlockPos(3, 70, 5);
        int index = 6 << 8 | 5 << 4 | 3;
        RawStorageWrites.writeSection(level, chunk, 64, i -> i == 0 ? stone : i == index ? Blocks.SPAWNER.defaultBlockState() : Blocks.AIR.defaultBlockState());
        assertNull(chunk.getBlockEntities().get(at), "it comes at the end of the tick");
        var flush = RawStorageWrites.class.getDeclaredMethod("flushBlockEntities");
        flush.setAccessible(true);
        flush.invoke(null);
        assertEquals("minecraft:pig", ((SpawnerBlockEntity) chunk.getBlockEntity(at)).getSpawner().nextSpawnData.entityToSpawn().getString("id"));
    }
}
