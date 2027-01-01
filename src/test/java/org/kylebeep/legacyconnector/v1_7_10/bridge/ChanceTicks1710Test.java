package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.*;

import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A pressed button a 1.7.10 or older mod put down comes out with a random tick, as 1.4.7 to 1.7.10 let it (the constructors and updateTick read in their bytecode). */
class ChanceTicks1710Test {
    private static final BlockPos AT = new BlockPos(3, 70, 5);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static BlockState in(Block block) {
        return block.defaultBlockState().setValue(BlockStateProperties.POWERED, true);
    }

    private static final class Land implements ChanceTicks1710.World {
        final Map<BlockPos, BlockState> blocks = new HashMap<>();
        final List<BlockPos> scheduled = new ArrayList<>(), updated = new ArrayList<>();

        @Override
        public BlockState at(BlockPos pos) {
            return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState());
        }

        @Override
        public boolean scheduled(BlockPos pos, Block block) {
            return scheduled.contains(pos);
        }

        @Override
        public void update(BlockPos pos, BlockState state) {
            updated.add(pos);
        }
    }

    private static LongLinkedOpenHashSet places(BlockPos... at) {
        var out = new LongLinkedOpenHashSet();
        for (BlockPos p : at) out.add(p.asLong());
        return out;
    }

    @Test
    void theBlocksThatAskedForRandomTicksWaitWhileTheyAreIn() {
        for (Block b : List.of(Blocks.STONE_BUTTON, Blocks.OAK_BUTTON, Blocks.STONE_PRESSURE_PLATE, Blocks.OAK_PRESSURE_PLATE, Blocks.TRIPWIRE, Blocks.TRIPWIRE_HOOK, Blocks.DETECTOR_RAIL)) {
            assertTrue(ChanceTicks1710.waits(in(b)), b.toString());
            assertFalse(ChanceTicks1710.waits(b.defaultBlockState()), b.toString());
        }
        assertTrue(ChanceTicks1710.waits(Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE.defaultBlockState().setValue(BlockStateProperties.POWER, 4)));
        assertFalse(ChanceTicks1710.waits(Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE.defaultBlockState()));
        assertTrue(ChanceTicks1710.waits(Blocks.REDSTONE_TORCH.defaultBlockState()));
        assertTrue(ChanceTicks1710.waits(Blocks.REDSTONE_WALL_TORCH.defaultBlockState()));
        // a lever stays where it was put, and a repeater never asked for random ticks
        assertFalse(ChanceTicks1710.waits(in(Blocks.LEVER)));
        assertFalse(ChanceTicks1710.waits(in(Blocks.REPEATER)));
        assertFalse(ChanceTicks1710.waits(Blocks.STONE.defaultBlockState()));
    }

    @Test
    void theChanceIsThatOfARandomTick() {
        assertEquals(0, ChanceTicks1710.chance(0));
        assertEquals(1 / 4096D, ChanceTicks1710.chance(1), 1e-12);
        assertEquals(1 - Math.pow(4095 / 4096D, 3), ChanceTicks1710.chance(3), 1e-12);
    }

    @Test
    void aButtonIsLetOutOnceWhenItsChanceComes() {
        Land land = new Land();
        land.blocks.put(AT, in(Blocks.STONE_BUTTON));
        var at = places(AT);
        double chance = ChanceTicks1710.chance(3);
        assertFalse(ChanceTicks1710.pass(at, c -> true, () -> chance, chance, land));
        assertFalse(ChanceTicks1710.pass(at, c -> false, () -> 0, chance, land), "its chunk stands still");
        assertEquals(List.of(), land.updated);
        assertTrue(ChanceTicks1710.pass(at, c -> c == ChunkPos.asLong(AT), () -> 0, chance, land));
        assertEquals(List.of(AT), land.updated);
        assertTrue(at.isEmpty());
    }

    @Test
    void whatSettledItselfIsForgotten() {
        Land land = new Land();
        BlockPos out = AT, own = AT.above(), gone = AT.below();
        land.blocks.put(out, Blocks.STONE_BUTTON.defaultBlockState());
        land.blocks.put(own, in(Blocks.STONE_BUTTON));
        land.scheduled.add(own);
        var at = places(out, own, gone);
        assertTrue(ChanceTicks1710.pass(at, c -> true, () -> 0, 1, land));
        assertEquals(List.of(), land.updated);
        assertTrue(at.isEmpty());
    }

    @Test
    void thePlacesAreSavedWithTheLevel() {
        var places = new ChanceTicks1710.Places();
        places.at.add(AT.asLong());
        places.at.add(new BlockPos(-40, -60, 1_000_000).asLong());
        var back = ChanceTicks1710.Places.read(places.save(new CompoundTag(), RegistryAccess.EMPTY), RegistryAccess.EMPTY);
        assertEquals(places.at, back.at);
    }
}
