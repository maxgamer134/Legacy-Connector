package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedPlayerList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;

/** What 1.7.10's ItemInWorldManager and 1.12.2's PlayerInteractionManager do for a mod that calls them; the expected values are those of their bytecode. */
class PlayerManagersTest {
    private static final BlockPos DIRT = new BlockPos(40, 5, 0), OTHER = new BlockPos(41, 5, 0);

    @BeforeAll
    static void game() {
        GameForTests.living();
        TestComponents.bindLegacyMeta();
    }

    /** Notes what is broken and lets a test say what a right click does. */
    public static class Mode extends ServerPlayerGameMode {
        List<BlockPos> broken;
        java.util.function.Consumer<ServerPlayer> click;

        public Mode() {
            super(null);
        }

        @Override
        public boolean destroyBlock(BlockPos pos) {
            broken.add(pos);
            return true;
        }

        @Override
        public InteractionResult useItem(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand) {
            click.accept(player);
            return InteractionResult.PASS;
        }

        @Override
        public void handleBlockBreakAction(BlockPos pos, ServerboundPlayerActionPacket.Action action, Direction face, int height, int sequence) {
            throw new AssertionError("the game mode refuses a block out of reach");
        }
    }

    /** A player at 0, 0, 0 with dirt forty blocks away. */
    private static AServerPlayer player(GameType type) throws Exception {
        BlocksLevel level = BlocksLevel.of(Map.of(DIRT, Blocks.DIRT.defaultBlockState(), OTHER, Blocks.DIRT.defaultBlockState())).withWorldData().withServer();
        var list = Allocated.of(DedicatedPlayerList.class);
        Allocated.set(list, PlayerList.class, "players", new ArrayList<>());
        Allocated.set(list, PlayerList.class, "playersView", List.of());
        Allocated.set(level.getServer(), MinecraftServer.class, "playerList", list);
        AServerPlayer player = AServerPlayer.of(level, type);
        Mode mode = Allocated.of(Mode.class);
        mode.broken = new ArrayList<>();
        Allocated.set(mode, ServerPlayerGameMode.class, "gameModeForPlayer", type);
        Allocated.set(player, ServerPlayer.class, "gameMode", mode);
        return player;
    }

    private static Object digging(ServerPlayer player, java.lang.invoke.VarHandle what) {
        return DiggingState.read(player, what, null);
    }

    private static legacyconnector.v1_7_10.net.minecraft.server.management.ItemInWorldManager old(ServerPlayer player) {
        return new legacyconnector.v1_7_10.net.minecraft.server.management.ItemInWorldManager(null, player);
    }

    @Test
    void aBlockOutOfReachIsDugAllTheSame() throws Exception {
        AServerPlayer player = player(GameType.SURVIVAL);
        DiggingState.write(player, DiggingState.TICKS, 100);
        old(player).onBlockClicked(40, 5, 0, 1);
        assertEquals(true, digging(player, DiggingState.DESTROYING));
        assertEquals(DIRT, digging(player, DiggingState.POS));
        assertEquals(100, digging(player, DiggingState.START_TICK));
        assertTrue(((Mode) player.gameMode).broken.isEmpty());
        old(player).cancelDestroyingBlock(40, 5, 0);
        assertEquals(false, digging(player, DiggingState.DESTROYING));
    }

    @Test
    void aCreativePlayerBreaksItAtOnce() throws Exception {
        AServerPlayer player = player(GameType.CREATIVE);
        old(player).onBlockClicked(40, 5, 0, 1);
        assertEquals(List.of(DIRT), ((Mode) player.gameMode).broken);
    }

    @Test
    void theEndOfTheDiggingAsksForTheBlockAndTheWork() throws Exception {
        AServerPlayer player = player(GameType.SURVIVAL);
        Mode mode = (Mode) player.gameMode;
        DiggingState.write(player, DiggingState.TICKS, 100);
        old(player).onBlockClicked(40, 5, 0, 1);
        old(player).uncheckedTryHarvestBlock(41, 5, 0);
        assertTrue(mode.broken.isEmpty(), "another block than the one it started on");
        assertEquals(false, digging(player, DiggingState.FINISHED));
        old(player).uncheckedTryHarvestBlock(40, 5, 0);
        assertTrue(mode.broken.isEmpty(), "no work done yet: left to the ticks");
        assertEquals(true, digging(player, DiggingState.FINISHED));
        assertEquals(DIRT, digging(player, DiggingState.FINISHED_POS));
        assertEquals(100, digging(player, DiggingState.FINISHED_TICK));
        DiggingState.write(player, DiggingState.TICKS, 1100);
        old(player).uncheckedTryHarvestBlock(40, 5, 0);
        assertEquals(List.of(DIRT), mode.broken);
    }

    /** 1.7.10's tryUseItem: a stack that did nothing leaves the slot alone, any other goes to the current slot, whichever slot it came from. */
    @Test
    void theStackUsedGoesToTheCurrentSlot() throws Exception {
        AServerPlayer player = player(GameType.SURVIVAL);
        Mode mode = (Mode) player.gameMode;
        ItemStack held = new ItemStack(Items.STICK, 5), passed = new ItemStack(Items.BOWL, 3), made = new ItemStack(Items.APPLE);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        var stack = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(passed);
        mode.click = p -> assertSame(passed, p.getMainHandItem());
        assertFalse(old(player).tryUseItem(null, null, stack));
        assertSame(held, player.getMainHandItem());
        mode.click = p -> passed.shrink(1);
        assertTrue(old(player).tryUseItem(null, null, stack));
        assertSame(passed, player.getMainHandItem());
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        mode.click = p -> p.setItemInHand(InteractionHand.MAIN_HAND, made);
        assertTrue(old(player).tryUseItem(null, null, stack));
        assertSame(made, player.getMainHandItem());
    }

    /** A click that throws leaves the player what was held. */
    @Test
    void theHeldStackSurvivesAnError() throws Exception {
        AServerPlayer player = player(GameType.SURVIVAL);
        ItemStack held = new ItemStack(Items.STICK, 5);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        ((Mode) player.gameMode).click = p -> { throw new IllegalStateException("the mod's"); };
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> old(player).tryUseItem(null, null, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(new ItemStack(Items.BOWL))));
        assertSame(held, player.getMainHandItem());
    }

    @Test
    void theSameIn1122() throws Exception {
        AServerPlayer player = player(GameType.SURVIVAL);
        var view = Allocated.of(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP.class);
        view.mcc$entity = player;
        var manager = new legacyconnector.v1_12_2.net.minecraft.server.management.PlayerInteractionManager((legacyconnector.v1_12_2.net.minecraft.world.World) null);
        manager.player = view;
        var at = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(40, 5, 0);
        manager.onBlockClicked(at, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.UP);
        assertEquals(true, digging(player, DiggingState.DESTROYING));
        assertEquals(DIRT, digging(player, DiggingState.POS));
        manager.blockRemoving(at);
        assertEquals(true, digging(player, DiggingState.FINISHED));
        DiggingState.write(player, DiggingState.TICKS, 1000);
        manager.blockRemoving(at);
        assertEquals(List.of(DIRT), ((Mode) player.gameMode).broken);
        DiggingState.write(player, DiggingState.DESTROYING, true);
        manager.cancelDestroyingBlock();
        assertEquals(false, digging(player, DiggingState.DESTROYING));
    }

    /** 1.7.10's class is EntityAIWatchClosest with another choice of whom to watch: it looks on for a while when the trade ends. */
    @Test
    void theTraderWatchesItsCustomer() {
        var task = legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAILookAtTradePlayer.class;
        assertSame(legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIWatchClosest.class, task.getSuperclass());
        assertEquals(List.of("shouldExecute"), java.util.Arrays.stream(task.getDeclaredMethods()).filter(m -> !m.isSynthetic()).map(m -> m.getName()).toList());
    }
}
