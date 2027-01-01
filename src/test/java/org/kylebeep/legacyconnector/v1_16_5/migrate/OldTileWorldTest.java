package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.loader.transform.OldTileBlocks;

/** What a 1.16.5 mod's block is told when its block entity is made, and what Forge's defaults answer its super calls. */
class OldTileWorldTest {
    private static final BlockGetter WORLD = EmptyBlockGetter.INSTANCE;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        ((MappedRegistry<?>) BuiltInRegistries.BLOCK).unfreeze();
    }

    @BeforeEach
    void forget() {
        OldTileBlocks.WORLDS.clear();
    }

    private static BlockEntity made(Block block) {
        return ((EntityBlock) block).newBlockEntity(new BlockPos(1, 2, 3), block.defaultBlockState());
    }

    @Test
    void theBlockIsToldTheWorld() {
        for (Block block : List.of(OldTileBlocks.provider(), OldTileBlocks.superCreates(true))) {
            OldTileBlocks.WORLDS.clear();
            assertNotNull(BlockEntity1165.in(WORLD, () -> made(block)));
            assertEquals(List.of(WORLD), OldTileBlocks.WORLDS);
            assertNotNull(made(block));
            assertEquals(Arrays.asList(WORLD, null), OldTileBlocks.WORLDS, "nothing is left of the last one");
        }
    }

    @Test
    void oneMadeForAnotherWorldInBetweenChangesNothing() {
        BlockEntity1165.in(WORLD, () -> {
            BlockEntity1165.in(null, () -> null);
            assertEquals(WORLD, BlockEntity1165.world());
            return null;
        });
        assertNull(BlockEntity1165.world());
    }

    /** Forge 36's defaults: {@code this instanceof ITileEntityProvider}, and what the provider makes. */
    @Test
    void superCallsGetForgesAnswers() {
        Block provider = OldTileBlocks.superCreates(true), none = OldTileBlocks.superCreates(false);
        assertTrue(Misc1165.hasTileEntity(provider, provider.defaultBlockState()));
        assertFalse(Misc1165.hasTileEntity(none, none.defaultBlockState()));
        assertNull(Misc1165.createTileEntity(none, none.defaultBlockState(), WORLD));
        assertNotNull(Misc1165.createTileEntity(provider, provider.defaultBlockState(), WORLD));
        assertEquals(List.of(WORLD), OldTileBlocks.WORLDS);
    }

    /** A newer library's block a mod extends: its own {@code newBlockEntity(pos, state)} is what the super call reaches, once. */
    static class Library extends Block implements EntityBlock {
        int asked;

        Library() {
            super(Properties.of());
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            asked++;
            return OldTileBlocks.make(BlockEntity1165.world());
        }
    }

    static final class OnALibrary extends Library {
        public BlockEntity createTileEntity(BlockState state, BlockGetter world) {
            return Misc1165.baseCreateTileEntity(this, state, world);
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return createTileEntity(state, BlockEntity1165.world());
        }
    }

    @Test
    void aLibrarysOwnIsReached() {
        var block = new OnALibrary();
        assertNotNull(BlockEntity1165.in(WORLD, () -> made(block)));
        assertEquals(1, block.asked);
        assertEquals(List.of(WORLD), OldTileBlocks.WORLDS);
    }

    @Test
    void onlyABlockThatAnswersPerStateIsAsked() {
        assertTrue(OldTileBlocks.whenLit() instanceof Hooks1165.StateTile);
        assertFalse(OldTileBlocks.provider() instanceof Hooks1165.StateTile);
    }
}
