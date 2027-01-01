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

/** BlockFence.func_149719_a asks the view it is handed for its four neighbours: a mod's own view of blocks that stand nowhere (a blueprint, a cover). */
class FenceInAView1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** A mod's view: planks where the key names them ("x z"), else air. */
    private static IBlockAccess view(Map<String, Block> blocks) {
        InvocationHandler answers = (self, method, args) -> method.getName().equals("getBlock") ? blocks.getOrDefault(args[0] + " " + args[2], Blocks.air)
                : method.getName().equals("getBlockMetadata") ? (Object) 0 : method.isDefault() ? InvocationHandler.invokeDefault(self, method, args) : null;
        return (IBlockAccess) Proxy.newProxyInstance(IBlockAccess.class.getClassLoader(), new Class<?>[] {IBlockAccess.class}, answers);
    }

    private static String bounds(Map<String, Block> blocks) {
        Block fence = Blocks.fence;
        fence.setBlockBoundsBasedOnState(view(blocks), 0, 64, 0);
        return fence.getBlockBoundsMinX() + ".." + fence.getBlockBoundsMaxX() + " " + fence.getBlockBoundsMinY() + ".." + fence.getBlockBoundsMaxY() + " "
                + fence.getBlockBoundsMinZ() + ".." + fence.getBlockBoundsMaxZ();
    }

    @Test
    void theGamesFenceReachesToTheNeighboursOfTheView() {
        Block fence = Blocks.fence;
        double[] was = {fence.getBlockBoundsMinX(), fence.getBlockBoundsMinY(), fence.getBlockBoundsMinZ(), fence.getBlockBoundsMaxX(), fence.getBlockBoundsMaxY(),
                fence.getBlockBoundsMaxZ()};
        try {
            assertEquals("0.0..0.625 0.0..1.0 0.375..0.625", bounds(Map.of("-1 0", Blocks.planks)));
            assertEquals("0.375..1.0 0.0..1.0 0.375..1.0", bounds(Map.of("1 0", Blocks.planks, "0 1", Blocks.fence)));
            assertEquals("0.375..0.625 0.0..1.0 0.375..0.625", bounds(Map.of()));
        } finally {
            fence.setBlockBounds((float) was[0], (float) was[1], (float) was[2], (float) was[3], (float) was[4], (float) was[5]);
        }
    }
}
