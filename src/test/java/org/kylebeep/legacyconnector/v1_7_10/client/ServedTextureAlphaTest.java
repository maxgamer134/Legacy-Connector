package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * A texture that a mod's own pack serves is known to have only full and empty pixels, as one in the game's packs is: a worn piece with it is cut out,
 * so a shader pack draws the see-through layer over it after it. Both were see-through, and the order of the two was anyone's guess.
 */
class ServedTextureAlphaTest {
    private static final ResourceLocation SUIT = ResourceLocation.fromNamespaceAndPath("legacyconnector", "domain/servedalpha/textures/suit.png");

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @AfterEach
    void forget() {
        TextureAlpha.served(SUIT, null);
        TextureAlpha.clear();
        RenderContext.setArmorLayering(false);
        RenderContext.resetState();
    }

    private static void read(int... alphas) {
        try (NativeImage image = new NativeImage(NativeImage.Format.RGBA, alphas.length, 1, true)) {
            for (int x = 0; x < alphas.length; x++) image.setPixelRGBA(x, 0, alphas[x] << 24 | 0x336699);
            TextureAlpha.served(SUIT, image);
        }
    }

    private static boolean wornBlended() {
        RenderContext.resetState();
        RenderContext.color(1, 1, 1, 1);
        RenderContext.setArmorLayering(true);
        RenderContext.setBlend(true);
        RenderContext.bindTexture(SUIT);
        return RenderContext.armorType(SUIT).toString().contains("legacyconnector_armor_translucent");
    }

    @Test
    void aServedSuitOfFullAndEmptyPixelsIsCutOut() {
        read(255, 0, 255);
        assertTrue(TextureAlpha.binary(SUIT));
        assertFalse(wornBlended());
    }

    @Test
    void aServedSuitWithHalfSeeThroughPixelsBlends() {
        read(255, 128, 0);
        assertFalse(TextureAlpha.binary(SUIT));
        assertTrue(wornBlended());
    }

    @Test
    void theTextureReadAgainCounts() {
        read(255, 128);
        read(255, 255);
        assertTrue(TextureAlpha.binary(SUIT));
        read(255, 128);
        assertFalse(TextureAlpha.binary(SUIT));
    }

    @Test
    void aReloadThatKeepsTheTextureKeepsTheAnswer() {
        read(255, 0);
        TextureAlpha.clear();
        assertTrue(TextureAlpha.binary(SUIT));
    }
}
