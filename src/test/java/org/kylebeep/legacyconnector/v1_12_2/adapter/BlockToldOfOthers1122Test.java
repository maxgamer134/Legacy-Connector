package org.kylebeep.legacyconnector.v1_12_2.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.BlockTNT;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.world.Explosion;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** What a 1.12.2 block hears of an explosion that took it, and of a tile behind a solid block (Block.onBlockExploded, World.updateComparatorOutputLevel). */
class BlockToldOfOthers1122Test {
    private static final BlockPos AT = new BlockPos(4, 70, 4);

    @BeforeAll
    static void boot() {
        GameForTests.entities();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    private static final List<Explosion> SEEN = new ArrayList<>();
    private static final List<String> HEARD = new ArrayList<>();

    static class Ritual extends Block {
        Ritual() { super(Material.ROCK); }
        @Override public void onExplosionDestroy(World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, Explosion explosion) {
            HEARD.add("gone " + world.isAirBlock(pos));
            SEEN.add(explosion);
        }
    }

    static class ModTnt extends BlockTNT {}

    static class Listener extends Block {
        private final boolean weak;
        Listener(boolean weak) { super(Material.ROCK); this.weak = weak; }
        @Override public void onNeighborChange(IBlockAccess world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
                legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos neighbor) {
            HEARD.add("tile " + (neighbor.getX() - pos.getX()));
        }
        @Override public void neighborChanged(IBlockState state, World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, Block block,
                legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos from) {
            HEARD.add("update");
        }
        @Override public boolean getWeakChanges(IBlockAccess world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) { return weak; }
    }

    private static BlocksLevel level(Map<BlockPos, BlockState> blocks) throws ReflectiveOperationException {
        HEARD.clear();
        SEEN.clear();
        BlocksLevel level = BlocksLevel.of(new HashMap<>(blocks)).withServer().withDamage().writable();
        level.added = new ArrayList<>();
        return level;
    }

    private static BlockState state(Block legacy, String name) {
        legacy.setRegistryName(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("told", name));
        var modern = new Legacy1122PlainBlock(legacy, BlockBehaviour.Properties.of());
        legacy.mcc$modern = modern;
        return modern.defaultBlockState();
    }

    private static net.minecraft.world.level.Explosion blast(BlocksLevel level, BlockPos... hit) {
        return new net.minecraft.world.level.Explosion(level, null, 1, 70, 1, 4.0F, false, net.minecraft.world.level.Explosion.BlockInteraction.DESTROY, List.of(hit));
    }

    @Test
    void anExplodedBlockIsToldOnceItIsGone() throws ReflectiveOperationException {
        BlockState ritual = state(new Ritual(), "ritual");
        BlocksLevel level = level(Map.of(AT, ritual, AT.above(), ritual));
        var blast = blast(level, AT, AT.above());
        ritual.onBlockExploded(level, AT, blast);
        ritual.onBlockExploded(level, AT.above(), blast);
        assertEquals(List.of("gone true", "gone true"), HEARD);
        assertSame(SEEN.get(0), SEEN.get(1), "one explosion for all its blocks");
        assertEquals(2, SEEN.get(0).getAffectedBlockPositions().size());
    }

    @Test
    void aModsTntLights() throws ReflectiveOperationException {
        BlockState tnt = state(new ModTnt(), "tnt");
        BlocksLevel level = level(Map.of(AT, tnt));
        tnt.onBlockExploded(level, AT, blast(level, AT));
        assertTrue(level.getBlockState(AT).isAir());
        assertEquals(1, level.added.size());
        int fuse = ((net.minecraft.world.entity.item.PrimedTnt) level.added.get(0)).getFuse();
        assertTrue(fuse >= 10 && fuse < 30, "80 / 8 + nextInt(80 / 4), read " + fuse);
    }

    @Test
    void aTileBehindASolidBlockIsNoNeighbourUpdate() throws ReflectiveOperationException {
        for (boolean weak : new boolean[] {false, true}) {
            BlockState listener = state(new Listener(weak), weak ? "weak" : "strong");
            BlocksLevel level = level(Map.of(AT, listener, AT.east(), Blocks.STONE.defaultBlockState(), AT.east(2), Blocks.CHEST.defaultBlockState()));
            listener.handleNeighborChanged(level, AT, Blocks.CHEST, AT.east(2), false);
            assertEquals(List.of(weak ? "tile 2" : "update"), HEARD);
        }
    }
}
