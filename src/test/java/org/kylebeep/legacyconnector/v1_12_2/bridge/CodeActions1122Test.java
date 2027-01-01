package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameEvents;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * What a mod does with a player in its code posts Forge 1.12.2's events as the player's own action does: each once, and a canceled one is undone. The
 * events counted here are the game's, each of which the bridge hands on as one legacy event.
 */
class CodeActions1122Test {
    private static final net.minecraft.core.BlockPos AT = new net.minecraft.core.BlockPos(3, 70, -5);

    /** Sets a block above the clicked one and uses up one of the stack in the hand, as 1.12.2's items do. */
    public static class Placer extends Item {
        int blocks = 1;
        EnumActionResult answer = EnumActionResult.SUCCESS;

        @Override
        public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing facing, float hitX, float hitY, float hitZ) {
            for (int i = 0; i < blocks; i++) world.setBlockState(pos.up(1 + i), Blocks.STONE.getDefaultState(), 2 | 16);
            stack.shrink(1);
            return answer;
        }

        ItemStack stack;
    }

    private final List<Object> seen = new ArrayList<>();
    private final List<Integer> sizes = new ArrayList<>();
    private ItemStack used;
    private boolean cancel;
    private GameEvents events;
    private BlocksLevel level;
    private World world;
    private Player modern;
    private EntityPlayer player;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private void saw(ICancellableEvent e) {
        seen.add(e);
        if (used != null) sizes.add(used.getCount());
        if (cancel) e.setCanceled(true);
    }

    @BeforeEach
    void listen() throws Exception {
        level = BlocksLevel.of(Map.of(AT, net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState())).withServer().withWorldData().writable();
        world = WorldBridge1122.wrap(level);
        modern = AServerPlayer.source(level);
        player = (EntityPlayer) EntityBridge1122.wrap(modern);
        events = new GameEvents().on(BlockEvent.EntityPlaceEvent.class, this::saw).on(ItemTossEvent.class, this::saw).on(ItemEntityPickupEvent.Pre.class, e -> {
            seen.add(e);
            if (cancel) e.setCanPickup(TriState.FALSE);
        });
    }

    @AfterEach
    void stop() throws Exception {
        events.close();
    }

    private boolean stoneAt(int above) {
        return level.getBlockState(AT.above(above)).is(net.minecraft.world.level.block.Blocks.STONE);
    }

    private long lying() {
        return level.entities.stream().filter(ItemEntity.class::isInstance).count();
    }

    private EnumActionResult place(Placer item, ItemStack stack) {
        used = item.stack = stack;
        return ItemUse1122.onBlock(stack, item, player, world, BlockPos.mcc$of(AT), EnumHand.MAIN_HAND, EnumFacing.UP, 0.5F, 1.0F, 0.5F);
    }

    /** The way mods come: the stack's own method. The game's stone in the player's hand. */
    @Test
    void theStacksOwnUsePostsOnePlaceEvent() {
        var held = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE, 3);
        modern.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, held);
        var stack = player.getHeldItem(EnumHand.MAIN_HAND);
        assertEquals(EnumActionResult.SUCCESS, stack.onItemUse(player, world, BlockPos.mcc$of(AT), EnumHand.MAIN_HAND, EnumFacing.UP, 0.5F, 1.0F, 0.5F));
        assertEquals(1, seen.size());
        assertTrue(stoneAt(1));
        assertEquals(2, stack.getCount());
        assertFalse(level.captureBlockSnapshots);
        cancel = true;
        assertEquals(EnumActionResult.FAIL, stack.onItemUse(player, world, BlockPos.mcc$of(AT.above()), EnumHand.MAIN_HAND, EnumFacing.UP, 0.5F, 1.0F, 0.5F));
        assertEquals(2, seen.size());
        assertFalse(stoneAt(2));
        assertEquals(2, stack.getCount(), "nothing is used up");
        assertEquals(2, modern.getMainHandItem().getCount(), "in the hand neither");
    }

    /** The first use of a stack just taken from the hand is the canceled one. */
    @Test
    void aCanceledFirstUseTakesNothingFromTheHand() {
        cancel = true;
        modern.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE, 3));
        var stack = player.getHeldItem(EnumHand.MAIN_HAND);
        assertEquals(EnumActionResult.FAIL, stack.onItemUse(player, world, BlockPos.mcc$of(AT), EnumHand.MAIN_HAND, EnumFacing.UP, 0.5F, 1.0F, 0.5F));
        assertEquals(1, seen.size());
        assertFalse(stoneAt(1));
        assertEquals(3, stack.getCount());
        assertEquals(3, modern.getMainHandItem().getCount());
        assertEquals(3, player.getHeldItem(EnumHand.MAIN_HAND).getCount());
    }

    @Test
    void aCanceledPlacementIsUndone() {
        cancel = true;
        var item = new Placer();
        item.blocks = 2;
        var stack = new ItemStack(Items.STICK, 1);
        assertEquals(EnumActionResult.FAIL, place(item, stack));
        assertEquals(1, seen.size(), "one event for both blocks");
        assertTrue(seen.get(0) instanceof BlockEvent.EntityMultiPlaceEvent);
        assertEquals(List.of(1), sizes, "the stack as it was");
        assertFalse(stoneAt(1));
        assertFalse(stoneAt(2));
        assertEquals(1, stack.getCount());
        cancel = false;
        assertEquals(EnumActionResult.SUCCESS, place(item, stack));
        assertTrue(stack.isEmpty());
        assertTrue(stoneAt(2));
    }

    @Test
    void aUseThatPlacedNothingPostsNothing() {
        var item = new Placer();
        item.answer = EnumActionResult.PASS;
        assertEquals(EnumActionResult.PASS, place(item, new ItemStack(Items.STICK, 2)));
        item.answer = EnumActionResult.SUCCESS;
        item.blocks = 0;
        assertEquals(EnumActionResult.SUCCESS, place(item, new ItemStack(Items.STICK, 2)));
        assertEquals(0, seen.size());
        assertTrue(level.capturedBlockSnapshots.isEmpty());
    }

    @Test
    void aThrownStackPostsOneTossEvent() {
        assertNotNull(player.dropItem(new ItemStack(Items.BONE, 3), false));
        assertEquals(1, seen.size());
        assertEquals(1, lying());
        cancel = true;
        assertNull(player.dropItem(new ItemStack(Items.BONE, 3), false));
        assertEquals(2, seen.size());
        assertEquals(1, lying());
        assertNull(player.dropItem(ItemStack.EMPTY, false));
        player.dropItem(new ItemStack(Items.BONE, 1), false, false);
        assertEquals(2, seen.size(), "the inner drop has no event");
    }

    @Test
    void theHeldStackIsThrown() {
        assertNull(player.dropItem(false), "an empty hand");
        modern.getInventory().setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BONE, 5));
        assertNotNull(player.dropItem(false));
        assertEquals(1, seen.size());
        assertEquals(4, modern.getInventory().getItem(0).getCount());
    }

    @Test
    void aMagnetPicksAnItemUp() {
        var item = new ItemEntity(level, 0, 70, 0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BONE, 3));
        var view = (EntityItem) EntityBridge1122.wrap(item);
        cancel = true;
        view.onCollideWithPlayer(player);
        assertEquals(1, seen.size());
        assertFalse(item.isRemoved());
        cancel = false;
        view.onCollideWithPlayer(player);
        assertEquals(2, seen.size());
        assertTrue(item.isRemoved());
        assertEquals(3, modern.getInventory().countItem(net.minecraft.world.item.Items.BONE));
        view.onCollideWithPlayer(player);
        assertEquals(2, seen.size(), "it is gone");
    }
}
