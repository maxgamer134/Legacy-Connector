package org.kylebeep.legacyconnector.v1_7_10.block;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The game's blocks set their box from a mod's own view of blocks that stand nowhere, as 1.7.10's classes did, not from the last place they were asked about. */
class GamesBlocksInAView1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** A view that holds this block everywhere the key names ("x y z"), with the metadata given there. */
    private static IBlockAccess view(Block block, Map<String, Integer> metas) {
        InvocationHandler answers = (self, method, args) -> method.getName().equals("getBlock") ? metas.containsKey(args[0] + " " + args[1] + " " + args[2]) ? block : Blocks.air
                : method.getName().equals("getBlockMetadata") ? (Object) metas.getOrDefault(args[0] + " " + args[1] + " " + args[2], 0)
                : method.isDefault() ? InvocationHandler.invokeDefault(self, method, args) : null;
        return (IBlockAccess) Proxy.newProxyInstance(IBlockAccess.class.getClassLoader(), new Class<?>[] {IBlockAccess.class}, answers);
    }

    private static String box(Block block, Map<String, Integer> metas) {
        double[] was = {block.getBlockBoundsMinX(), block.getBlockBoundsMinY(), block.getBlockBoundsMinZ(), block.getBlockBoundsMaxX(), block.getBlockBoundsMaxY(),
                block.getBlockBoundsMaxZ()};
        try {
            block.setBlockBounds(0.3F, 0.3F, 0.3F, 0.4F, 0.4F, 0.4F); // what some other place left behind
            block.setBlockBoundsBasedOnState(view(block, metas), 0, 64, 0);
            return block.getBlockBoundsMinX() + ".." + block.getBlockBoundsMaxX() + " " + block.getBlockBoundsMinY() + ".." + block.getBlockBoundsMaxY() + " "
                    + block.getBlockBoundsMinZ() + ".." + block.getBlockBoundsMaxZ();
        } finally {
            block.setBlockBounds((float) was[0], (float) was[1], (float) was[2], (float) was[3], (float) was[4], (float) was[5]);
        }
    }

    @Test
    void aCakeByItsBites() {
        assertEquals("0.3125..0.9375 0.0..0.5 0.0625..0.9375", box(Blocks.cake, Map.of("0 64 0", 2)));
    }

    @Test
    void aDoorByBothHalves() {
        assertEquals("0.0..0.1875 0.0..1.0 0.0..1.0", box(Blocks.wooden_door, Map.of("0 64 0", 0, "0 65 0", 8)));
        assertEquals("0.0..1.0 0.0..1.0 0.0..0.1875", box(Blocks.wooden_door, Map.of("0 64 0", 4, "0 65 0", 8)), "open");
        assertEquals("0.0..1.0 0.0..1.0 0.8125..1.0", box(Blocks.iron_door, Map.of("0 64 0", 4, "0 65 0", 9)), "open, hinge on the other side");
    }

    @Test
    void aChestReachesToItsOtherHalf() {
        assertEquals("0.0625..0.9375 0.0..0.875 0.0625..0.9375", box(Blocks.chest, Map.of("0 64 0", 2)));
        assertEquals("0.0625..1.0 0.0..0.875 0.0625..0.9375", box(Blocks.chest, Map.of("0 64 0", 2, "1 64 0", 2)));
    }

    @Test
    void aSlabByItsHalf() {
        assertEquals("0.0..1.0 0.0..0.5 0.0..1.0", box(Blocks.stone_slab, Map.of("0 64 0", 0)));
        assertEquals("0.0..1.0 0.5..1.0 0.0..1.0", box(Blocks.stone_slab, Map.of("0 64 0", 8)));
        assertEquals("0.0..1.0 0.0..1.0 0.0..1.0", box(Blocks.double_stone_slab, Map.of("0 64 0", 0)));
    }

    @Test
    void anExtendedPistonIsThreeQuartersHigh() {
        assertEquals("0.0..1.0 0.0..0.75 0.0..1.0", box(Blocks.piston, Map.of("0 64 0", 9)));
        assertEquals("0.0..1.0 0.0..1.0 0.0..1.0", box(Blocks.piston, Map.of("0 64 0", 1)));
    }

    @Test
    void aHookAgainstItsWall() {
        assertEquals("0.3125..0.6875 " + 0.2F * 1.0D + ".." + 0.8F * 1.0D + " 0.0..0.375", box(Blocks.tripwire_hook, Map.of("0 64 0", 0)));
    }
}
