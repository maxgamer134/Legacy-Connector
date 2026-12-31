package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer;
import legacyconnector.v1_12_2.net.minecraftforge.common.util.EnumHelper;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.LegacyEnums;
import org.kylebeep.legacyconnector.util.RegistryAsItWas;
import org.kylebeep.legacyconnector.v1_12_2.Assets1122;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122PlainBlock;

/** A block of a mod that added a render layer, once the four places that ask a block for its layers have worked without that layer. */
class AddedLayer1122Test {
    private static RegistryAsItWas blocks;
    private static BlockRenderLayer added;
    private static Object before;

    private static class In extends Block {
        Set<BlockRenderLayer> layers;

        In(BlockRenderLayer... layers) {
            super(Material.ROCK);
            this.layers = Set.of(layers);
        }

        @Override
        public boolean canRenderInLayer(IBlockState state, BlockRenderLayer layer) {
            return layers != null && layers.contains(layer);
        }
    }

    private record Plain() implements BakedModel {
        @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource rand) { return List.of(); }
        @Override public boolean useAmbientOcclusion() { return true; }
        @Override public boolean isGui3d() { return true; }
        @Override public boolean usesBlockLight() { return true; }
        @Override public boolean isCustomRenderer() { return false; }
        @Override public TextureAtlasSprite getParticleIcon() { return null; }
        @Override public ItemOverrides getOverrides() { return ItemOverrides.EMPTY; }
        @Override public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) { return ChunkRenderTypeSet.of(RenderType.solid()); }
    }

    private static Field values() throws Exception {
        Field field = BlockRenderLayer.class.getDeclaredField("$VALUES");
        field.setAccessible(true);
        return field;
    }

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        blocks = RegistryAsItWas.open(BuiltInRegistries.BLOCK);
        assertEquals("minecraft:cutout", written(new In(BlockRenderLayer.CUTOUT)));
        assertEquals(List.of(RenderType.cutout()), perMesh(BlockRenderLayer.CUTOUT));
        assertEquals(List.of(RenderType.cutout()), ownRenderer(BlockRenderLayer.CUTOUT));
        assertEquals(List.of(RenderType.cutout()), loaderModel(BlockRenderLayer.CUTOUT));
        before = values().get(null);
        added = EnumHelper.addEnum(BlockRenderLayer.class, "LCTEST_GLOW", new Class<?>[] {String.class}, "Glow");
        assertNotNull(added);
    }

    @AfterAll
    static void close() throws Exception {
        if (before != null) LegacyEnums.setFailsafeFieldValue(values(), null, before);
        if (blocks != null) blocks.restore();
    }

    private static BlockState host(In block) {
        var modern = new Legacy1122PlainBlock(block, BlockBehaviour.Properties.of());
        block.mcc$modern = modern;
        return modern.defaultBlockState();
    }

    /** The render type written into the block's model file. */
    private static String written(In block) throws Exception {
        for (Method m : Assets1122.class.getDeclaredMethods()) {
            if (!m.getName().equals("renderTypeOf")) continue;
            m.setAccessible(true);
            return (String) m.invoke(null, block, block.getDefaultState(), null, null);
        }
        throw new AssertionError("Assets1122.renderTypeOf");
    }

    /** A plain model whose block may change its answer; it was solid when the model was made. */
    private static List<RenderType> perMesh(BlockRenderLayer... layers) {
        In block = new In(BlockRenderLayer.SOLID);
        BlockState state = host(block);
        BakedModel model = AskedPerMesh1122.of(new Plain(), block, state, true, false, false);
        block.layers = Set.of(layers);
        return model.getRenderTypes(state, RandomSource.create(0), ModelData.EMPTY).asList();
    }

    /** A block with a render type of its mod. */
    private static List<RenderType> ownRenderer(BlockRenderLayer... layers) {
        In block = new In(layers);
        BlockState state = host(block);
        return new CustomRenderTypeModels1122.View(new Plain(), block).getRenderTypes(state, RandomSource.create(0), ModelData.EMPTY).asList();
    }

    /** A model of a mod's own loader. */
    private static List<RenderType> loaderModel(BlockRenderLayer... layers) {
        BlockState state = host(new In(layers));
        return Models1122.ofBlock(new Plain(), new HashMap<>(Map.of())).getRenderTypes(state, RandomSource.create(0), ModelData.EMPTY).asList();
    }

    @Test
    void theModelFileKeepsTheGamesLayer() throws Exception {
        assertEquals("minecraft:cutout", written(new In(BlockRenderLayer.CUTOUT, added)));
        assertEquals("minecraft:translucent", written(new In(BlockRenderLayer.TRANSLUCENT, added)));
        assertEquals("minecraft:cutout", written(new In(added)));
    }

    @Test
    void aBlockAskedForEachMeshKeepsTheGamesLayer() {
        assertEquals(List.of(RenderType.cutout()), perMesh(BlockRenderLayer.CUTOUT, added));
        assertEquals(List.of(RenderType.translucent()), perMesh(BlockRenderLayer.TRANSLUCENT, added));
        assertEquals(List.of(RenderType.cutout()), perMesh(added));
        assertEquals(List.of(), perMesh(), "in no layer: not drawn");
    }

    @Test
    void aBlockWithItsModsRendererKeepsTheGamesLayer() {
        assertEquals(List.of(RenderType.cutout()), ownRenderer(BlockRenderLayer.CUTOUT, added));
        assertEquals(List.of(RenderType.translucent()), ownRenderer(BlockRenderLayer.TRANSLUCENT, added));
        assertEquals(List.of(RenderType.cutout()), ownRenderer(added));
    }

    @Test
    void aModelOfAModsLoaderKeepsTheGamesLayer() {
        assertEquals(List.of(RenderType.cutout()), loaderModel(BlockRenderLayer.CUTOUT, added));
        assertEquals(List.of(RenderType.translucent()), loaderModel(BlockRenderLayer.TRANSLUCENT, added));
        assertEquals(List.of(RenderType.cutout()), loaderModel(added));
    }
}
