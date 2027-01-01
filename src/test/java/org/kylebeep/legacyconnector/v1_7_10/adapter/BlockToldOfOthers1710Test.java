package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.BlockTNT;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.world.Explosion;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** What a 1.7.10 block hears of an explosion that took it and of a block entity beside it (read in Forge's Block.onBlockExploded and World.func_147453_f). */
class BlockToldOfOthers1710Test {
    private static final BlockPos AT = new BlockPos(4, 70, 4);

    @BeforeAll
    static void boot() {
        GameForTests.entities();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    private static final List<Explosion> SEEN = new ArrayList<>();
    private static final List<String> HEARD = new ArrayList<>();

    /** Reacts only in the game's own method, as an altar whose parts come apart. */
    static class Altar extends Block {
        Altar() { super(Material.rock); }
        @Override public void onBlockDestroyedByExplosion(World world, int x, int y, int z, Explosion explosion) {
            HEARD.add("gone " + world.isAirBlock(x, y, z));
            SEEN.add(explosion);
        }
    }

    static class ModTnt extends BlockTNT {}

    static class Listener extends Block {
        private final boolean weak;
        Listener(boolean weak) { super(Material.rock); this.weak = weak; }
        @Override public void onNeighborChange(IBlockAccess world, int x, int y, int z, int tileX, int tileY, int tileZ) {
            HEARD.add("tile " + (tileX - x) + " " + (tileY - y) + " " + (tileZ - z));
        }
        @Override public void onNeighborBlockChange(World world, int x, int y, int z, Block block) { HEARD.add("update"); }
        @Override public boolean getWeakChanges(IBlockAccess world, int x, int y, int z) { return weak; }
    }

    private static BlocksLevel level(Map<BlockPos, BlockState> blocks) throws ReflectiveOperationException {
        HEARD.clear();
        SEEN.clear();
        BlocksLevel level = BlocksLevel.of(new HashMap<>(blocks)).withServer().withDamage().writable();
        level.writes = true; // as a chunk does, with no block entities of its own
        level.added = new ArrayList<>();
        return level;
    }

    private static BlockState state(Block legacy) {
        return LegacyBlockAdapter.create(legacy).block().defaultBlockState();
    }

    private static net.minecraft.world.level.Explosion blast(BlocksLevel level, BlockPos... hit) {
        return new net.minecraft.world.level.Explosion(level, null, 1, 70, 1, 4.0F, false, net.minecraft.world.level.Explosion.BlockInteraction.DESTROY, List.of(hit));
    }

    @Test
    void anExplodedBlockIsToldOnceItIsGone() throws ReflectiveOperationException {
        BlockState altar = state(new Altar());
        BlocksLevel level = level(Map.of(AT, altar, AT.above(), altar));
        var blast = blast(level, AT, AT.above());
        altar.onBlockExploded(level, AT, blast);
        altar.onBlockExploded(level, AT.above(), blast);
        assertEquals(List.of("gone true", "gone true"), HEARD);
        assertSame(SEEN.get(0), SEEN.get(1), "one explosion for all its blocks");
        assertEquals(2, SEEN.get(0).affectedBlockPositions.size());
    }

    @Test
    void aModsTntLights() throws ReflectiveOperationException {
        BlockState tnt = state(new ModTnt());
        BlocksLevel level = level(Map.of(AT, tnt));
        tnt.onBlockExploded(level, AT, blast(level, AT));
        assertTrue(level.getBlockState(AT).isAir());
        assertEquals(1, level.added.size());
        int fuse = ((net.minecraft.world.entity.item.PrimedTnt) level.added.get(0)).getFuse();
        assertTrue(fuse >= 10 && fuse < 30, "80 / 8 + nextInt(80 / 4), read " + fuse);
    }

    @Test
    void aChestsContentsAreHeardBesideIt() throws ReflectiveOperationException {
        BlockState listener = state(new Listener(false));
        BlocksLevel level = level(Map.of(AT, listener, AT.east(), Blocks.CHEST.defaultBlockState()));
        level.updateNeighbourForOutputSignal(AT.east(), Blocks.CHEST);
        assertEquals(List.of("tile 1 0 0"), HEARD);
    }

    @Test
    void throughASolidBlockOnlyWithWeakChanges() throws ReflectiveOperationException {
        for (boolean weak : new boolean[] {false, true}) {
            BlocksLevel level = level(Map.of(AT, state(new Listener(weak)), AT.east(), Blocks.STONE.defaultBlockState(), AT.east(2), Blocks.CHEST.defaultBlockState()));
            level.getBlockState(AT).handleNeighborChanged(level, AT, Blocks.CHEST, AT.east(2), false);
            assertEquals(List.of(weak ? "tile 2 0 0" : "update"), HEARD);
        }
    }

    /** setTileEntity told of every new one; the modern game tells of those a comparator reads. */
    @Test
    void aPlacedSignIsHeardAsATile() throws ReflectiveOperationException {
        BlockState listener = state(new Listener(false));
        BlocksLevel level = level(Map.of(AT, listener, AT.east(), Blocks.OAK_SIGN.defaultBlockState()));
        listener.handleNeighborChanged(level, AT, Blocks.AIR, AT.east(), false);
        assertEquals(List.of("tile 1 0 0", "update"), HEARD);
        HEARD.clear();
        listener.handleNeighborChanged(level, AT, Blocks.OAK_SIGN, AT.east(), false); // an update by the sign itself
        assertEquals(List.of("update"), HEARD);
    }
}
