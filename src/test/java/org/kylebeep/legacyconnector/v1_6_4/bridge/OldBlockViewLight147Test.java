package org.kylebeep.legacyconnector.v1_6_4.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Proxy;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A block drawn with a mod's own view of blocks that answered numbers (up to 1.6.4): beside it there is air, whose number has no block. */
class OldBlockViewLight147Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** The view as its bridge answers: nothing but air in it, and the light asked for is the light of the block handed in. */
    private static IBlockAccess empty() {
        return (IBlockAccess) Proxy.newProxyInstance(IBlockAccess.class.getClassLoader(), new Class<?>[] {IBlockAccess.class}, (self, method, args) -> switch (method.getName()) {
            case "getBlock" -> Redirects147.blockOrAir(null);
            case "getLightBrightnessForSkyBlocks" -> 1000 + (int) args[3];
            default -> throw new AssertionError(method.getName());
        });
    }

    @Test
    void theLightBesideTheBlockIsAsked() {
        assertEquals(1000, new Block(Material.rock) {}.getMixedBrightnessForBlock(empty(), 4, 70, 4));
    }

    @Test
    void aBlockThatIsThereIsAnsweredItself() {
        assertSame(Blocks.stone, Redirects147.blockOrAir(Blocks.stone));
        assertSame(Blocks.air, Redirects147.blockOrAir(null));
    }
}
