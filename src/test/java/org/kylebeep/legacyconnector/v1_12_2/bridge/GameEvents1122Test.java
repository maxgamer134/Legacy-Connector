package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.CommandEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.world.BlockEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** Drops a mod asks a block for itself, and commands of the game, reach 1.12.2's handlers. */
class GameEvents1122Test {
    private static final BlockPos AT = new BlockPos(1, 64, 2);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    public static class Listener {
        final List<BlockEvent.HarvestDropsEvent> drops = new ArrayList<>();
        final List<String> commands = new ArrayList<>();
        Float chance;
        ItemStack more;
        boolean cancel;
        String[] args;

        @SubscribeEvent
        public void drops(BlockEvent.HarvestDropsEvent event) {
            drops.add(event);
            if (chance != null) event.setDropChance(chance);
            if (more != null) event.getDrops().add(more);
        }

        @SubscribeEvent
        public void command(CommandEvent event) {
            commands.add(event.getCommand().getName() + " " + List.of(event.getParameters()));
            if (args != null) event.setParameters(args);
            if (cancel) event.setCanceled(true);
        }
    }

    static class Ore extends Block {
        Ore() {
            super(Material.ROCK);
        }

        @Override
        public Item getItemDropped(IBlockState state, java.util.Random rand, int fortune) {
            return Items.APPLE;
        }
    }

    private final Listener listener = new Listener();
    private final Ore ore = new Ore();
    private World world;

    @BeforeEach
    void listen() throws ReflectiveOperationException {
        MinecraftForge.EVENT_BUS.register(listener);
        world = Allocated.of(World.class);
        Allocated.set(world, World.class, "rand", new java.util.Random(1));
    }

    @AfterEach
    void leave() {
        MinecraftForge.EVENT_BUS.unregister(listener);
    }

    private List<Item> dropped() {
        return Block.mcc$captureSpawns(() -> ore.dropBlockAsItem(world, AT, ore.getDefaultState(), 2)).stream().map(ItemStack::getItem).toList();
    }

    @Test
    void theHandlersSeeAndChangeWhatAModDrops() {
        listener.more = new ItemStack(Items.DIAMOND);
        assertEquals(List.of(Items.APPLE, Items.DIAMOND), dropped());
        assertEquals(1, listener.drops.size());
        var event = listener.drops.get(0);
        assertEquals(2, event.getFortuneLevel());
        assertEquals(1.0F, event.getDropChance());
        assertFalse(event.isSilkTouching());
        assertSame(world, event.getWorld());
        assertEquals(AT, event.getPos());
        listener.chance = -1.0F;
        assertEquals(List.of(), dropped());
    }

    /** As Pam's HarvestCraft's crops: its own drop method posts the event itself. */
    static class Crop extends Ore {
        @Override
        public void dropBlockAsItemWithChance(World world, BlockPos pos, IBlockState state, float chance, int fortune) {
            List<ItemStack> drops = new ArrayList<>(List.of(new ItemStack(Items.WHEAT)));
            chance = legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory.fireBlockHarvesting(drops, world, pos, state, fortune, chance, false, null);
            for (ItemStack drop : drops) if (chance >= 1.0F) spawnAsEntity(world, pos, drop);
        }
    }

    @Test
    void aBlockThatPostsTheEventItselfIsHeardOnce() {
        var crop = new Crop();
        listener.more = new ItemStack(Items.DIAMOND);
        var listed = Block.mcc$captureSpawns(crop, () -> crop.dropBlockAsItemWithChance(world, AT, crop.getDefaultState(), 1.0F, 0));
        assertEquals(List.of(Items.WHEAT), listed.stream().map(ItemStack::getItem).toList(), "the game's event adds the rest");
        assertEquals(List.of(), listener.drops);
        var dropped = Block.mcc$captureSpawns(() -> crop.dropBlockAsItemWithChance(world, AT, crop.getDefaultState(), 1.0F, 0));
        assertEquals(List.of(Items.WHEAT, Items.DIAMOND), dropped.stream().map(ItemStack::getItem).toList());
        assertEquals(1, listener.drops.size());
    }

    @Test
    void aListForTheGameIsLeftToTheGamesEvent() {
        var drops = Block.mcc$captureSpawns(ore, () -> ore.dropBlockAsItemWithChance(world, AT, ore.getDefaultState(), 1.0F, 0));
        assertEquals(1, drops.size());
        assertEquals(List.of(), listener.drops);
        dropped();
        assertEquals(1, listener.drops.size(), "asked again afterwards");
    }

    @Test
    void aCommandOfTheGameIsAskedAndItsArgumentsMayChange() {
        assertEquals("gamerule keepInventory true", GameEvents1122.ask(null, null, "gamerule keepInventory true").line());
        assertEquals(List.of("gamerule [keepInventory, true]"), listener.commands);
        listener.args = new String[] {"keepInventory", "false"};
        assertEquals("gamerule keepInventory false", GameEvents1122.ask(null, null, "gamerule keepInventory true").line());
        listener.args = new String[0];
        assertEquals("seed", GameEvents1122.ask(null, null, "seed now").line());
        listener.cancel = true;
        assertTrue(GameEvents1122.ask(null, null, "seed").canceled());
    }
}
