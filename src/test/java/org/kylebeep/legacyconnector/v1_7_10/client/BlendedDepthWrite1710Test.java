package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** {@code glDepthMask(false)} on world geometry travels with its render type, textured or not, blended or not: the game's entity types write depth. */
class BlendedDepthWrite1710Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @AfterEach
    void reset() {
        RenderContext.resetState();
    }

    private static String type(boolean blend, boolean depthWrite) {
        RenderContext.resetState();
        RenderContext.setBlend(blend);
        RenderContext.setDepthWrite(depthWrite);
        return RenderContext.userAttributeType(t -> t).toString();
    }

    @Test
    void aSeeThroughBodyWritesNoDepth() {
        assertTrue(type(true, false).contains("legacy_depth_515_c15"), type(true, false));
    }

    @Test
    void anOpaqueBoardDrawnWithoutDepthWritesNone() {
        assertTrue(type(false, false).contains("legacy_depth_515_c15"), type(false, false));
    }

    /** A solid core that writes depth, then an added-light shell without: the core keeps the game's type, the shell carries mask and blend. */
    @Test
    void aShellAddedOverASolidCoreCarriesItsMaskAndBlend() {
        String core = type(false, true);
        RenderContext.resetState();
        RenderContext.setBlend(true);
        RenderContext.setBlendFunc(1, 1);
        RenderContext.setDepthWrite(false);
        String shell = RenderContext.userAttributeType(t -> t).toString();
        assertFalse(core.contains("legacy_depth"), core);
        assertTrue(shell.contains("legacy_depth_515_c15") && shell.contains("legacy_blend_1_1"), shell);
    }

    @Test
    void otherWorldGeometryKeepsTheGamesType() {
        assertFalse(type(true, true).contains("legacy_depth"), type(true, true));
        assertFalse(type(false, true).contains("legacy_depth"), type(false, true));
    }
}
