package legacyconnector.v1_12_2.net.minecraft.client.renderer;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelManager;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.statemap.IStateMapper;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.client.Models1122;

/** The model of each block state: the game's model of the modern state. */
public class BlockModelShapes {
    private final ModelManager modelManager;

    public BlockModelShapes(ModelManager manager) {
        modelManager = manager;
    }

    public TextureAtlasSprite getTexture(IBlockState state) {
        // before the game has baked its models (a mod's init asking for a particle texture) 1.12 had the missing sprite
        if (net.minecraft.client.Minecraft.getInstance().getBlockRenderer() == null) {
            return legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().getTextureMapBlocks().getMissingSprite();
        }
        return getModelForState(state).getParticleTexture();
    }

    public IBakedModel getModelForState(IBlockState state) {
        IBakedModel placed = org.kylebeep.legacyconnector.v1_12_2.client.PlacedModels1122.get(state);
        if (placed != null) return placed;
        return org.kylebeep.legacyconnector.v1_12_2.client.AnimatedVariants1122.of(state, stillModel(state));
    }

    private static IBakedModel stillModel(IBlockState state) {
        boolean metaHolds = StatesBridge1122.metaHolds(state);
        if (!metaHolds) {
            // a state beyond the metadata (a render part a smart model collects): the model of its own variant, as 1.12 baked it
            IBakedModel own = Models1122.stateModel(state);
            if (own != null) return own;
        }
        var renderer = net.minecraft.client.Minecraft.getInstance().getBlockRenderer();
        if (renderer == null) return org.kylebeep.legacyconnector.v1_12_2.client.Models1122.unbaked();
        var shaper = renderer.getBlockModelShaper();
        var modern = shaper.getBlockModel(StatesBridge1122.toModern(state));
        IBakedModel model = Models1122.legacy(modern == null ? shaper.getModelManager().getMissingModel() : modern);
        // without a model of its own such a state gets the whole block's model: without its item overrides (see Models1122.withoutOverrides)
        return metaHolds ? model : Models1122.withoutOverrides(model);
    }

    public ModelManager getModelManager() {
        return modelManager;
    }

    /** Every state's model anew from the manager's registry: a mod that changed the registry later calls this to have it drawn. */
    public void reloadModels() {
        Models1122.invalidate();
        org.kylebeep.legacyconnector.v1_12_2.client.PlacedModels1122.reload();
    }

    public void registerBlockWithStateMapper(Block assoc, IStateMapper stateMapper) {
        legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.setCustomStateMapper(assoc, stateMapper);
    }

    /** Blocks drawn by code only (no model): their states show what their renderers draw. */
    public void registerBuiltInBlocks(Block... builtIns) {
    }

    private final legacyconnector.v1_12_2.net.minecraft.client.renderer.block.statemap.BlockStateMapper blockStateMapper =
            new legacyconnector.v1_12_2.net.minecraft.client.renderer.block.statemap.BlockStateMapper();
    /** Vanilla's state-to-model cache: answers the game's models, and draws what a mod puts ({@link org.kylebeep.legacyconnector.v1_12_2.client.PlacedModels1122}). */
    public final java.util.Map<IBlockState, IBakedModel> bakedModelStore = new java.util.AbstractMap<>() {
        @Override
        public IBakedModel get(Object key) {
            return key instanceof IBlockState state ? getModelForState(state) : null;
        }

        @Override
        public IBakedModel put(IBlockState state, IBakedModel model) {
            IBakedModel before = get(state);
            org.kylebeep.legacyconnector.v1_12_2.client.PlacedModels1122.put(state, model);
            return before;
        }

        @Override
        public java.util.Set<java.util.Map.Entry<IBlockState, IBakedModel>> entrySet() {
            return java.util.Collections.emptySet();
        }
    };

    public legacyconnector.v1_12_2.net.minecraft.client.renderer.block.statemap.BlockStateMapper getBlockStateMapper() {
        return blockStateMapper;
    }
}
