package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.core.BlockPos;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.modprobes.ModProbes;

/** Forge 28 to 36's {@code ForgeHooks.canHarvestBlock}: the tool and the level of the state that is broken, not of the block's default one. */
class HarvestByState1165Test {
    private static BlockState state, lit;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        ((MappedRegistry<?>) BuiltInRegistries.BLOCK).unfreeze();
        state = new ModProbes.Asked().defaultBlockState();
        lit = state.setValue(ModProbes.Asked.LIT, true);
    }

    /** The answer after the layer's listener, where the game (its tags know the default state only) says {@code game}. */
    private static boolean harvests(Item tool, BlockState state, boolean game) throws ReflectiveOperationException {
        Player player = Allocated.of(ServerPlayer.class);
        Inventory inventory = new Inventory(player);
        Allocated.set(player, Player.class, "inventory", inventory);
        inventory.setItem(0, new ItemStack(tool));
        var event = new PlayerEvent.HarvestCheck(player, state, null, BlockPos.ZERO, game);
        Harvest1165.onHarvestCheck(event);
        return event.canHarvest();
    }

    @Test
    void theStateDecides() throws Exception {
        assertEquals(true, harvests(Items.STONE_SHOVEL, lit, false), "a shovel's state");
        assertEquals(false, harvests(Items.STONE_SHOVEL, state, false), "a pickaxe's state");
        assertEquals(false, harvests(Items.IRON_PICKAXE, state, true), "level 2 for a block of level 3");
        assertEquals(true, harvests(Items.DIAMOND_PICKAXE, state, false));
        assertEquals(false, harvests(Items.AIR, lit, false), "the bare hand");
    }

    @Test
    void otherBlocksAndToolsKeepTheirAnswer() throws Exception {
        for (boolean game : new boolean[] {true, false}) {
            assertEquals(game, harvests(Items.STONE_SHOVEL, Blocks.STONE.defaultBlockState(), game));
            assertEquals(game, harvests(Items.STICK, lit, game), "an item without a tool type");
        }
    }
}
