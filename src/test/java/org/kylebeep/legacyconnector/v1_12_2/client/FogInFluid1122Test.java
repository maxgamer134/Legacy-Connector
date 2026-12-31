package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import org.junit.jupiter.api.Test;

/** 1.12.2's setupFog posted RenderFogEvent in its last branch only: not inside water or lava material. */
class FogInFluid1122Test {
    @Test
    void waterAndLavaHaveTheirOwnFog() {
        assertTrue(ClientEvents1122.inLiquid(of(Material.WATER)));
        assertTrue(ClientEvents1122.inLiquid(of(Material.LAVA)));
        assertFalse(ClientEvents1122.inLiquid(of(Material.AIR)));
        assertFalse(ClientEvents1122.inLiquid(null));
    }

    private static IBlockState of(Material material) {
        return (IBlockState) Proxy.newProxyInstance(IBlockState.class.getClassLoader(), new Class<?>[] {IBlockState.class}, (p, m, a) -> material);
    }
}
