package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.minecraft.world.ticks.LevelTicks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
import testmod1710.HostBlocks1710;

/**
 * Redstone mods tell the blocks around a wire themselves ({@code Block.blocksList[id].onNeighborBlockChange(...)}), without the world: the game's lamp
 * beside a mod's source goes on and off by that call alone.
 */
class ToldLamps1710Test {
    private static final BlockPos LAMP = new BlockPos(5, 70, 5);
    private static final BlockPos SOURCE = LAMP.east();

    /** A mod's wire or receiver: gives its signal to every side while it is on. */
    public static class Source extends HostBlocks1710.Plain {
        boolean on;

        @Override
        public boolean isOpaqueCube() {
            return false;
        }

        @Override
        public boolean renderAsNormalBlock() {
            return false;
        }

        @Override
        public boolean canProvidePower() {
            return true;
        }

        @Override
        public int isProvidingWeakPower(IBlockAccess world, int x, int y, int z, int side) {
            return on ? 15 : 0;
        }
    }

    private final LevelTicks<Block> ticks = new LevelTicks<>(chunk -> true, () -> net.minecraft.util.profiling.InactiveProfiler.INSTANCE);
    private BlocksLevel level;
    private World world;
    private Source source;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    @BeforeEach
    void place() throws ReflectiveOperationException {
        source = new Source();
        level = BlocksLevel.of(Map.of(LAMP, Blocks.REDSTONE_LAMP.defaultBlockState(), SOURCE, LegacyBlockAdapter.create(source).block().defaultBlockState()))
                .withWorldData().withServer().writable();
        ticks.addContainer(ChunkPos.containing(LAMP), new LevelChunkTicks<>());
        Allocated.set(level, ServerLevel.class, "blockTicks", ticks);
        world = World.mcc$wrap(level);
    }

    private void tell(BlockPos pos) {
        world.getBlock(pos.getX(), pos.getY(), pos.getZ()).onNeighborBlockChange(world, pos.getX(), pos.getY(), pos.getZ(), source);
    }

    private boolean lit() {
        return level.getBlockState(LAMP).getValue(RedstoneLampBlock.LIT);
    }

    @Test
    void aLampFollowsTheSourceBesideIt() {
        source.on = true;
        assertFalse(lit(), "nobody told it yet");
        tell(LAMP);
        assertTrue(lit());
        assertEquals(0, ticks.count());
        source.on = false;
        tell(LAMP);
        assertTrue(lit(), "it goes out four ticks later");
        assertEquals(1, ticks.count());
        ticks.tick(4, 100, (pos, block) -> level.getBlockState(pos).tick(level, pos, level.random));
        assertFalse(lit());
    }

    /** A button lit it while the wire was on too: the button's end leaves it lit, the wire's own end does not. */
    @Test
    void aLampThatTheWireHeldGoesOutWhenTheWireDoes() {
        level.put(LAMP, Blocks.REDSTONE_LAMP.defaultBlockState().setValue(RedstoneLampBlock.LIT, true));
        source.on = true;
        tell(LAMP);
        assertEquals(0, ticks.count());
        source.on = false;
        tell(LAMP);
        assertEquals(1, ticks.count());
    }

    /** The game's trapdoors hang free: the 1.7.10 rule, which dropped one without a block behind it, is not run on them. */
    @Test
    void aTrapdoorInTheAirStays() {
        var pos = LAMP.above(5);
        level.put(pos, Blocks.OAK_TRAPDOOR.defaultBlockState());
        tell(pos);
        assertTrue(level.getBlockState(pos).getBlock() instanceof TrapDoorBlock);
    }
}
