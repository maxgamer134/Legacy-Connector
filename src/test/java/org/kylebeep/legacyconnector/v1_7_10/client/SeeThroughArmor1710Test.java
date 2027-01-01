package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Worn pieces follow GL_BLEND, the blend function and glDepthMask like all other boxes; textures of full and empty pixels alone stay cut out. */
class SeeThroughArmor1710Test {
    private static final ResourceLocation HALF = ResourceLocation.parse("test:half.png"), CUT = ResourceLocation.parse("test:cut.png");

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var binary = TextureAlpha.class.getDeclaredField("BINARY");
        binary.setAccessible(true);
        ((Map<ResourceLocation, Boolean>) binary.get(null)).putAll(Map.of(HALF, false, CUT, true));
    }

    @BeforeEach
    void start() {
        RenderContext.resetState();
        RenderContext.color(1, 1, 1, 1);
        RenderContext.setArmorLayering(true);
    }

    @AfterEach
    void reset() {
        RenderContext.setArmorLayering(false);
        RenderContext.resetState();
    }

    private static String type(ResourceLocation texture) {
        RenderContext.bindTexture(texture);
        return RenderContext.armorType(texture).toString();
    }

    private static boolean blended(String type) {
        return type.contains("legacyconnector_armor_translucent");
    }

    @Test
    void halfSeeThroughPixelsBlendAtFullColour() {
        assertFalse(blended(type(HALF)), "GL_BLEND is off");
        RenderContext.setBlend(true);
        assertTrue(blended(type(HALF)), type(HALF));
    }

    @Test
    void fullAndEmptyPixelsStayCutOut() {
        RenderContext.setBlend(true);
        assertFalse(blended(type(CUT)), type(CUT));
        RenderContext.color(1, 1, 1, 0.5F);
        assertTrue(blended(type(CUT)), "faded by the colour");
    }

    @Test
    void lightIsAddedNotPainted() {
        RenderContext.setBlend(true);
        RenderContext.setBlendFunc(770, 1);
        assertTrue(blended(type(CUT)) && type(CUT).contains("legacy_blend_770_1"), type(CUT));
    }

    @Test
    void withoutDepthWritesNothingIsHidden() {
        RenderContext.setDepthWrite(false);
        assertTrue(type(CUT).contains("legacy_depth_515_c15"), type(CUT));
        RenderContext.setBlend(true);
        assertTrue(type(HALF).contains("legacy_depth_515_c15"), type(HALF));
        assertTrue(blended(type(CUT)) && type(CUT).contains("legacy_depth_515_c15"), "full and empty pixels too: " + type(CUT));
    }

    @Test
    void hardEdgesFollowEveryOtherBlendFunction() {
        RenderContext.setBlend(true);
        for (int[] f : new int[][] {{1, 1}, {770, 1}, {1, 769}, {774, 768}}) {
            RenderContext.setBlendFunc(f[0], f[1]);
            assertTrue(blended(type(CUT)) && type(CUT).contains("legacy_blend_" + f[0] + "_" + f[1]), type(CUT));
        }
    }

    /** A screen has culling on, the figure in it had it off; a mod that switches it on in between gets it. */
    @Test
    void theFigureInAScreenHasBothSides() {
        RenderContext.setArmorLayering(false);
        RenderContext.setCull(true);
        RenderContext.setArmorLayering(true);
        assertFalse(type(HALF).contains("legacy_cull"), type(HALF));
        RenderContext.setCull(true);
        assertTrue(type(HALF).contains("legacy_cull"), type(HALF));
        RenderContext.setCull(false);
        RenderContext.setArmorLayering(false);
        assertTrue(RenderContext.cull(), "the screen has its own again");
    }
}
