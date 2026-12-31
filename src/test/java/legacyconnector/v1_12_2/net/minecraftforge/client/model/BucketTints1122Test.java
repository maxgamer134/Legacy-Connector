package legacyconnector.v1_12_2.net.minecraftforge.client.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.awt.Color;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BakedQuad;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.Fluid;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * The parts of Forge's dynamic bucket ask for their colour by tint index, so an item colour of the mod (FluidContainerColorer) can colour a fluid whose colour is
 * in the stack: the container 0, the fluid 1, the cover 2 (ModelDynBucket.bake of Forge 1.12.2: an ItemLayerModel of one layer, 1 for convertTexture, 2 for genQuad).
 */
class BucketTints1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static TextureAtlasSprite sprite(String name) {
        var sprite = new TextureAtlasSprite(name) {};
        sprite.initSprite(16, 16, 0, 0, false);
        sprite.setIconWidth(16);
        sprite.setIconHeight(16);
        int[] pixels = new int[256];
        java.util.Arrays.fill(pixels, 0xFFFFFFFF);
        sprite.setFramesTextureData(List.<int[][]>of(new int[][] {pixels}));
        return sprite;
    }

    @Test
    void theContainerAsksForTintZeroTheFluidForOneTheCoverForTwo() {
        ResourceLocation base = new ResourceLocation("test", "base"), mask = new ResourceLocation("test", "mask"), cover = new ResourceLocation("test", "cover"),
                still = new ResourceLocation("test", "still");
        var sprites = Map.of(base, sprite("test:base"), mask, sprite("test:mask"), cover, sprite("test:cover"), still, sprite("test:still"));
        var fluid = new Fluid("bucket_tints_test", still, still, new Color(0x336699));
        var bucket = new ModelDynBucket(base, mask, cover, fluid, false);
        var baked = bucket.bake(bucket.getDefaultState(), DefaultVertexFormats.ITEM, sprites::get);
        Map<String, List<Integer>> tints = baked.getQuads(null, null, 0).stream()
                .collect(Collectors.groupingBy(q -> q.getSprite().getIconName(), Collectors.mapping(BakedQuad::getTintIndex, Collectors.toList())));
        assertEquals(java.util.Set.of(0), java.util.Set.copyOf(tints.get("test:base")), "the container");
        assertEquals(java.util.Set.of(1), java.util.Set.copyOf(tints.get("test:still")), "the fluid");
        assertEquals(java.util.Set.of(2), java.util.Set.copyOf(tints.get("test:cover")), "the cover");
    }
}
