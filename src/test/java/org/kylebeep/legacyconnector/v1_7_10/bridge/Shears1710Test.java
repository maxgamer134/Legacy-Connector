package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.authlib.GameProfile;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;

/** Forge 1.7.10's shears gave what an IShearable block says before anyone asked for the game mode. */
class Shears1710Test {
    private static final BlockPos AT = new BlockPos(3, 70, -5);
    private OpenItemRegistry items;

    @BeforeEach
    void open() throws Exception {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
        items = OpenItemRegistry.open();
    }

    @AfterEach
    void close() throws Exception {
        items.restore();
    }

    private static class Creative extends Player implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
        private Object view;

        Creative(Level level) {
            super(level, BlockPos.ZERO, 0.0F, new GameProfile(new UUID(5, 6), "Builder"));
        }

        @Override
        public boolean isSpectator() {
            return false;
        }

        @Override
        public boolean isCreative() {
            return true;
        }

        @Override
        public Object legacyconnector$slot1710() {
            return view;
        }

        @Override
        public void legacyconnector$setSlot1710(Object value) {
            view = value;
        }
    }

    private static final class Survivor extends Creative {
        Survivor(Level level) {
            super(level);
        }

        @Override
        public boolean isCreative() {
            return false;
        }
    }

    private static final class View extends legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer {
        View(Player modern) {
            super(modern);
        }
    }

    /** A mod's shears that take the block beside the broken one along, asking the game's shears for each. */
    public static class Wide extends legacyconnector.v1_7_10.net.minecraft.item.ItemShears {
        @Override
        public boolean onBlockStartBreak(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack, int x, int y, int z,
                legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
            super.onBlockStartBreak(stack, x + 1, y, z, player);
            return super.onBlockStartBreak(stack, x, y, z, player);
        }
    }

    @Test
    void cancelledAndFailedBreaksDoNotLeaveAWorldInTheHandoff() throws Exception {
        var level = BlocksLevel.of(Map.of());
        var field = Shears1710.class.getDeclaredField("ASKED");
        field.setAccessible(true);
        var asked = (ThreadLocal<?>) field.get(null);
        assertTrue(Shears1710.asking(level, AT, () -> {
            Shears1710.asked();
            assertNotNull(asked.get());
            return true;
        }));
        assertNull(asked.get());
        assertThrows(IllegalStateException.class, () -> Shears1710.asking(level, AT, () -> {
            Shears1710.asked();
            throw new IllegalStateException("failed callback");
        }));
        assertNull(asked.get());
    }

    @Test
    void wideShearsTakeOneDropFromEachBlock() throws Exception {
        var state = LegacyBlockAdapter.create(new testmod1710.Hedge1710()).block().defaultBlockState();
        var level = BlocksLevel.of(Map.of(AT, state, AT.east(), state)).withServer();
        var player = new Creative(level);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHEARS));
        var tool = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(player.getMainHandItem());
        var shears = Allocated.of(Wide.class);
        var user = new View(player);
        assertFalse(Shears1710.asking(level, AT, () -> shears.onBlockStartBreak(tool, AT.getX(), AT.getY(), AT.getZ(), user)));
        assertEquals(1, level.added.size(), "the neighbour; the block being broken comes with the break");
        assertEquals(AT.east(), level.added.get(0).blockPosition());
        Shears1710.beforeBreak(new BlockEvent.BreakEvent(level, AT, state, player));
        assertEquals(2, level.added.size());
        assertEquals(AT, level.added.get(1).blockPosition());
        for (var drop : level.added) assertEquals("2 minecraft:stick", ((ItemEntity) drop).getItem().toString());
    }

    private static BlocksLevel broken(ItemStack tool) throws Exception {
        var state = LegacyBlockAdapter.create(new testmod1710.Hedge1710()).block().defaultBlockState();
        var level = BlocksLevel.of(Map.of(AT, state));
        Allocated.set(level, Level.class, "random", RandomSource.create(1));
        var player = new Creative(level);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        Shears1710.beforeBreak(new BlockEvent.BreakEvent(level, AT, state, player));
        return level;
    }

    @Test
    void aCreativePlayersShearsTakeItToo() throws Exception {
        var level = broken(new ItemStack(Items.SHEARS));
        assertEquals(1, level.added.size());
        var item = (ItemEntity) level.added.get(0);
        assertEquals("2 minecraft:stick", item.getItem().toString());
        assertTrue(item.hasPickUpDelay());
        assertTrue(item.getX() >= 3.15 && item.getX() < 3.85 && item.getY() >= 70.15 && item.getZ() < -4.15, item.position().toString());
    }

    /** A tall flower of a mod drops nothing of its own when shears break it: no drop event follows, and what it gives to shears is there all the same. */
    @Test
    void survivalShearsTakeItWithoutWaitingForTheBlocksOwnDrops() throws Exception {
        var state = LegacyBlockAdapter.create(new testmod1710.Hedge1710()).block().defaultBlockState();
        var level = BlocksLevel.of(Map.of(AT, state));
        var player = new Survivor(level);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHEARS));
        Shears1710.beforeBreak(new BlockEvent.BreakEvent(level, AT, state, player));
        assertEquals(1, level.added.size());
        assertEquals("2 minecraft:stick", ((ItemEntity) level.added.get(0)).getItem().toString());
    }

    @Test
    void anotherToolTakesNothing() throws Exception {
        assertTrue(broken(new ItemStack(Items.DIAMOND_AXE)).added.isEmpty());
    }

    /** ForgeHooks.onBlockBreakEvent only posted the event: a mod that asks with it breaks nothing yet. */
    @Test
    void aModThatOnlyAsksGetsNoDrops() throws Exception {
        var f = legacyconnector.v1_7_10.net.minecraftforge.common.ForgeHooks.class.getDeclaredField("mcc$legacyBreakDepth");
        f.setAccessible(true);
        @SuppressWarnings("unchecked")
        var depth = (ThreadLocal<Integer>) f.get(null);
        depth.set(1);
        try {
            assertTrue(broken(new ItemStack(Items.SHEARS)).added.isEmpty());
        } finally {
            depth.set(0);
        }
    }

    private static final class OwnShears extends legacyconnector.v1_7_10.net.minecraft.item.ItemShears {
        @Override
        public boolean onBlockStartBreak(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack, int x, int y, int z,
                legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
            return false;
        }
    }

    private static final class OwnShearsItem extends net.minecraft.world.item.Item implements org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemHolder {
        private final Object legacy = new OwnShears();

        OwnShearsItem() {
            super(new Properties());
        }

        @Override
        public Object legacyItem() {
            return legacy;
        }

        @Override
        public int legacyMeta() {
            return 0;
        }
    }

    /** Shears with an onBlockStartBreak of their own shear only when that calls the game's. */
    @Test
    void shearsThatDoNotCallTheGamesTakeNothing() throws Exception {
        assertTrue(broken(new ItemStack(new OwnShearsItem())).added.isEmpty());
    }
}
