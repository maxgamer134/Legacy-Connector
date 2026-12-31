package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.BreakExperience;
import org.kylebeep.legacyconnector.util.RegistryAsItWas;
import testmod1710.Asked1710;

/** What Forge 1.7.10 asked a mod's block at every break. */
class AskedEachTime1710Test {
    private static final BlockPos AT = new BlockPos(3, 70, -5);

    private static RegistryAsItWas blocks;

    @AfterAll
    static void close() throws Exception {
        if (blocks != null) blocks.restore();
    }

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        blocks = RegistryAsItWas.open(BuiltInRegistries.BLOCK);
    }

    private static BlockState host(Block legacy) {
        return LegacyBlockAdapter.create(legacy).block().defaultBlockState();
    }

    /** ItemInWorldManager.tryHarvestBlock: harvestBlock, then dropXpOnBlockBreak with the break event's experience. */
    @Test
    void aBlockThatHarvestsItselfGivesItsExperience() throws Exception {
        var payer = new Asked1710.Payer();
        var state = host(payer);
        var level = BlocksLevel.of(Map.of(AT, state)).withServer().withWorldData();
        var player = AServerPlayer.of(level, GameType.SURVIVAL);
        state.getBlock().playerDestroy(level, player, AT, state, null, ItemStack.EMPTY);
        assertEquals(1, payer.harvested);
        assertEquals(List.of(9), payer.paid);
        BreakExperience.set(level, AT, 20, null);
        state.getBlock().playerDestroy(level, player, AT, state, null, ItemStack.EMPTY);
        assertEquals(List.of(9, 20), payer.paid);
    }

    @Test
    void theToolIsAskedForEachTime() throws Exception {
        var tooled = new Asked1710.Tooled();
        var state = host(tooled);
        var level = BlocksLevel.of(Map.of(AT, state)).withServer();
        var player = AServerPlayer.of(level, GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
        tooled.level = 2;
        assertTrue(state.canHarvestBlock(level, AT, player));
        tooled.level = 3;
        assertFalse(state.canHarvestBlock(level, AT, player));
    }
}
