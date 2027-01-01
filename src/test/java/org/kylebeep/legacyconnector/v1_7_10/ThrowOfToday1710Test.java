package org.kylebeep.legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.dispenser.BehaviorDefaultDispenseItem;
import legacyconnector.v1_7_10.net.minecraft.dispenser.IBlockSource;
import legacyconnector.v1_7_10.net.minecraft.dispenser.PositionImpl;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.EnumFacing;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * A throw a 1.7.10 mod leaves to the game's dispenser behaviour goes by today's numbers (read in 1.21.1's bytecode); one the mod wrote itself stays as
 * written.
 */
class ThrowOfToday1710Test {
    private static final double SPREAD = 0.0172275D * 6;

    @BeforeAll
    static void boot() {
        GameForTests.entities();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    /** Answers the numbers given, then the middle. */
    private static final class Told extends Random {
        final ArrayDeque<Double> next = new ArrayDeque<>();

        @Override public double nextDouble() { return next == null || next.isEmpty() ? 0.5D : next.poll(); }
        @Override public synchronized double nextGaussian() { return 0; }
    }

    private static final class Room extends World {
        final List<EntityItem> thrown = new ArrayList<>();
        final Told told = new Told();

        Room() throws ReflectiveOperationException {
            super(BlocksLevel.of(Map.of()).withWorldData());
            rand = told;
        }

        @Override public boolean spawnEntityInWorld(Entity entity) { return thrown.add((EntityItem) entity); }
    }

    private static double lies(EntityItem item) {
        return item.mcc$entity != null ? item.mcc$entity.getY() : Entity.mcc$get$posY(item) - item.yOffset;
    }

    private static void moves(EntityItem item, double x, double y, double z) {
        assertEquals(x, Entity.mcc$get$motionX(item), 1.0E-9D, "x");
        assertEquals(y, Entity.mcc$get$motionY(item), 1.0E-9D, "y");
        assertEquals(z, Entity.mcc$get$motionZ(item), 1.0E-9D, "z");
    }

    @Test
    void theGamesThrowGoesByTodaysNumbers() throws Exception {
        var room = new Room();
        for (var facing : EnumFacing.values()) {
            room.thrown.clear();
            BehaviorDefaultDispenseItem.doDispense(room, new ItemStack(Items.stick), 6, facing, new PositionImpl(1.5D, 65.5D, 2.5D));
            assertEquals(1, room.thrown.size());
            var item = room.thrown.get(0);
            assertSame(Items.stick, item.getEntityItem().getItem());
            assertEquals(facing.getFrontOffsetY() != 0 ? 65.375D : 65.34375D, lies(item), 1.0E-9D, facing + "");
            assertEquals(1.5D, Entity.mcc$get$posX(item), 1.0E-9D);
            assertEquals(2.5D, Entity.mcc$get$posZ(item), 1.0E-9D);
            moves(item, facing.getFrontOffsetX() * 0.25D, 0.2D, facing.getFrontOffsetZ() * 0.25D);
        }
        room.thrown.clear();
        room.told.next.addAll(List.of(1.0D, 1.0D, 0.0D, 0.75D, 0.25D, 0.0D, 1.0D)); // the strength, then two for each direction
        BehaviorDefaultDispenseItem.doDispense(room, new ItemStack(Items.stick), 6, EnumFacing.EAST, new PositionImpl(1.5D, 65.5D, 2.5D));
        moves(room.thrown.get(0), 0.3D * EnumFacing.EAST.getFrontOffsetX() + SPREAD, 0.2D + SPREAD / 2, -SPREAD);
        assertTrue(room.told.next.isEmpty(), "each number is asked for once");
    }

    /** A dispenser at 1 64 2 that looks up. */
    private record Box(Room room) implements IBlockSource {
        @Override public double getX() { return 1.5D; }
        @Override public double getY() { return 64.5D; }
        @Override public double getZ() { return 2.5D; }
        @Override public int getXInt() { return 1; }
        @Override public int getYInt() { return 64; }
        @Override public int getZInt() { return 2; }
        @Override public int getBlockMetadata() { return 1; }
        @Override public legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity getBlockTileEntity() { return null; }
        @Override public World getWorld() { return room; }
    }

    private static class Left extends BehaviorDefaultDispenseItem {
        ItemStack use(IBlockSource source, ItemStack stack) { return dispenseStack(source, stack); }
    }

    private static final class OwnThrow extends Left {
        @Override
        public ItemStack dispenseStack(IBlockSource source, ItemStack stack) {
            var item = new EntityItem(source.getWorld(), source.getX(), source.getY() + 0.7D, source.getZ(), stack.splitStack(1));
            Entity.mcc$set$motionX(item, 0.0D);
            Entity.mcc$set$motionY(item, 1.5D);
            Entity.mcc$set$motionZ(item, 0.0D);
            source.getWorld().spawnEntityInWorld(item);
            return stack;
        }
    }

    @Test
    void aThrowOfTheModsOwnIsLeftAlone() throws Exception {
        var room = new Room();
        var rest = new Left().use(new Box(room), new ItemStack(Items.stick, 3));
        assertEquals(2, ItemStack.mcc$get$stackSize(rest));
        assertEquals(65.2D - 0.125D, lies(room.thrown.get(0)), 1.0E-9D, "the game's: out of the top");
        moves(room.thrown.get(0), 0, 0.2D, 0);
        new OwnThrow().use(new Box(room), rest);
        assertEquals(1, ItemStack.mcc$get$stackSize(rest));
        moves(room.thrown.get(1), 0, 1.5D, 0);
    }
}
