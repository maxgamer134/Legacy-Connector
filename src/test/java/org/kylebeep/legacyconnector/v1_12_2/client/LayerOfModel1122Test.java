package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.client.ForgeHooksClient;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.BlockBridge1122;
import testmod1122.LayeredCube1122;

/** A mod that draws a model itself gets the layer it draws, or all without one (read from MultiLayerBakedModel.getQuads of Forge 1.12.2). */
class LayerOfModel1122Test {
    private static LayeredCube1122 cube, cutCube, mippedCube;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
        cube = new LayeredCube1122();
        cube.setRegistryName(new ResourceLocation("layerofmodel", "cube"));
        var register = BlockBridge1122.class.getDeclaredMethod("register", legacyconnector.v1_12_2.net.minecraft.block.Block.class);
        register.setAccessible(true);
        register.invoke(null, cube);
        cutCube = also(BlockRenderLayer.CUTOUT, "cut_cube");
        register.invoke(null, cutCube);
        mippedCube = also(BlockRenderLayer.CUTOUT_MIPPED, "mipped_cube");
        register.invoke(null, mippedCube);
    }

    private static LayeredCube1122 also(BlockRenderLayer more, String name) {
        var block = new LayeredCube1122() {
            @Override
            public boolean canRenderInLayer(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, BlockRenderLayer layer) {
                return layer == more || super.canRenderInLayer(state, layer);
            }
        };
        block.setRegistryName(new ResourceLocation("layerofmodel", name));
        return block;
    }

    @AfterEach
    void noLayer() {
        ForgeHooksClient.setRenderLayer(null);
    }

    /** One quad for each layer; the tint number says which. {@code sorted}: it answers by layer. */
    private record Pieces(Map<RenderType, Integer> pieces, boolean sorted) implements BakedModel {
        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource rand) {
            return getQuads(state, side, rand, ModelData.EMPTY, null);
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource rand, ModelData data, RenderType type) {
            List<BakedQuad> out = new ArrayList<>();
            pieces.forEach((t, tint) -> {
                if (!sorted || type == null || type == t) out.add(new BakedQuad(new int[32], tint, Direction.UP, null, true));
            });
            out.sort(java.util.Comparator.comparingInt(BakedQuad::getTintIndex));
            return out;
        }

        @Override
        public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
            return ChunkRenderTypeSet.of(pieces.keySet());
        }

        @Override public boolean useAmbientOcclusion() { return true; }
        @Override public boolean isGui3d() { return true; }
        @Override public boolean usesBlockLight() { return true; }
        @Override public boolean isCustomRenderer() { return false; }
        @Override public TextureAtlasSprite getParticleIcon() { return null; }
        @Override public ItemOverrides getOverrides() { return ItemOverrides.EMPTY; }
    }

    private static List<Integer> drawn(BakedModel model, BlockRenderLayer layer) {
        return drawn(cube, model, layer);
    }

    private static List<Integer> drawn(LayeredCube1122 block, BakedModel model, BlockRenderLayer layer) {
        ForgeHooksClient.setRenderLayer(layer);
        return new Models1122.LegacyView(model).getQuads(block.getDefaultState(), null, 0L).stream().map(q -> q.getTintIndex()).toList();
    }

    @Test
    void eachLayerItsOwn() {
        var model = new Pieces(Map.of(RenderType.solid(), 1, RenderType.translucent(), 2), true);
        assertEquals(List.of(1, 2), drawn(model, null));
        assertEquals(List.of(1), drawn(model, BlockRenderLayer.SOLID));
        assertEquals(List.of(2), drawn(model, BlockRenderLayer.TRANSLUCENT));
        assertEquals(List.of(), drawn(model, BlockRenderLayer.CUTOUT));
    }

    /** The layer draws the solid piece of a layered model cut out; the block says it has no such layer. */
    @Test
    void theSolidPieceThatIsCutOut() {
        var model = new Pieces(Map.of(RenderType.cutout(), 1, RenderType.translucent(), 2), true);
        assertEquals(List.of(1), drawn(model, BlockRenderLayer.SOLID));
        assertEquals(List.of(2), drawn(model, BlockRenderLayer.TRANSLUCENT));
    }

    @Test
    void aModelOfOneLayerIsDrawnInEvery() {
        for (boolean sorted : new boolean[] {true, false}) {
            var model = new Pieces(Map.of(RenderType.cutout(), 1), sorted);
            for (var layer : BlockRenderLayer.values()) assertEquals(List.of(1), drawn(model, layer));
        }
    }

    /** A block that asks for the cut-out layer as well: the solid piece is drawn with it (Assets1122.renderTypeOf), and the solid layer still has it. */
    @Test
    void theSolidPieceOfABlockThatIsAlsoCutOut() {
        var cut = new Pieces(Map.of(RenderType.cutout(), 1, RenderType.translucent(), 2), true);
        assertEquals(List.of(1), drawn(cutCube, cut, BlockRenderLayer.SOLID));
        assertEquals(List.of(1), drawn(cutCube, cut, BlockRenderLayer.CUTOUT));
        assertEquals(List.of(2), drawn(cutCube, cut, BlockRenderLayer.TRANSLUCENT));
        var mipped = new Pieces(Map.of(RenderType.cutoutMipped(), 1, RenderType.translucent(), 2), true);
        assertEquals(List.of(1), drawn(mippedCube, mipped, BlockRenderLayer.SOLID));
        assertEquals(List.of(2), drawn(mippedCube, mipped, BlockRenderLayer.TRANSLUCENT));
    }
}
