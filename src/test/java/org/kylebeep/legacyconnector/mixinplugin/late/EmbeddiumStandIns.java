package org.kylebeep.legacyconnector.mixinplugin.late;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;

/** The shape of Embeddium 1.0.15's {@code ChunkBuilderMeshingTask.execute} around a block's model; {@code Hook1122PlacesMixinTest} gives the classes Embeddium's names. */
public final class EmbeddiumStandIns {
    private EmbeddiumStandIns() {}

    public static class Context {
        public BlockModelShaper models;
        public BlockState state;
        public int y;
    }

    public static class Token {}

    public static class Output {
        public BakedModel model;
        public BlockState state, loop;
    }

    public static class Place {
        public final Output out = new Output();

        public void update(BlockPos pos, BlockPos origin, BlockState state, BakedModel model, long seed, ModelData data, RenderType layer) {
            out.model = model;
            out.state = state;
        }
    }

    public static class Task {
        public Output execute(Context context, Token token) {
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(0, 0, 0);
            BlockPos.MutableBlockPos offset = new BlockPos.MutableBlockPos();
            Place place = new Place();
            RandomSource random = RandomSource.create(42L);
            BlockState state = context.state;
            pos.set(1, context.y, 1);
            offset.set(1, context.y & 15, 1);
            BakedModel model = context.models.getBlockModel(state);
            long seed = state.getSeed(pos);
            model.getRenderTypes(state, random, ModelData.EMPTY);
            place.update(pos, offset, state, model, seed, ModelData.EMPTY, null);
            place.out.loop = state;
            return place.out;
        }
    }
}
