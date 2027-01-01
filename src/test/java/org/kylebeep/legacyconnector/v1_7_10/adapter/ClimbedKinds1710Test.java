package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.BlockLadder;
import legacyconnector.v1_7_10.net.minecraft.block.BlockVine;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.util.RegistryAsItWas;

/** Forge 1.7.10's BlockVine and BlockLadder answer isLadder with yes, and every block built on them inherits it. */
class ClimbedKinds1710Test {
    private static final BlockPos AT = new BlockPos(3, 70, -5);

    private static RegistryAsItWas blocks;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.entities();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        blocks = RegistryAsItWas.open(BuiltInRegistries.BLOCK);
    }

    @AfterAll
    static void close() throws Exception {
        if (blocks != null) blocks.restore();
    }

    static class Vine extends BlockVine {}

    static class Ladder extends BlockLadder {}

    static class SlipperyVine extends BlockVine {
        @Override
        public boolean isLadder(IBlockAccess world, int x, int y, int z, EntityLivingBase entity) {
            return false;
        }
    }

    static class Stone extends Block {
        Stone() {
            super(Material.rock);
        }
    }

    private static boolean climbed(Block legacy) throws Exception {
        BlockState state = LegacyBlockAdapter.create(legacy).block().defaultBlockState();
        var level = BlocksLevel.of(Map.of(AT, state)).withWorldData().withServer();
        return state.isLadder(level, AT, AServerPlayer.of(level, GameType.SURVIVAL));
    }

    @Test
    void aModsVineAndLadderAreClimbed() throws Exception {
        assertTrue(climbed(new Vine()), "vine");
        assertTrue(climbed(new Ladder()), "ladder");
    }

    @Test
    void aModsOwnNoStays() throws Exception {
        assertFalse(climbed(new SlipperyVine()));
        assertFalse(climbed(new Stone()));
    }
}
