package org.kylebeep.legacyconnector.mixinplugin.late;

import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** The shape of Sodium 0.8.15's {@code ChunkBuilderMeshingTask.execute} around a block's model; {@code Hook1122PlacesMixinTest} gives the classes Sodium's names. */
public final class SodiumStandIns {
    private SodiumStandIns() {}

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

    public static class Renderer {
        public final Output out = new Output();

        public void renderModel(BakedModel model, BlockState state, BlockPos pos, BlockPos origin) {
            out.model = model;
            out.state = state;
        }
    }

    public static class Task {
        public Output execute(Context context, Token token) {
            Renderer renderer = new Renderer();
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(0, 0, 0);
            BlockPos.MutableBlockPos offset = new BlockPos.MutableBlockPos();
            BlockState state = context.state;
            pos.set(1, context.y, 1);
            offset.set(1, context.y & 15, 1);
            BakedModel model = context.models.getBlockModel(state);
            renderer.renderModel(model, state, pos, offset);
            renderer.out.loop = state;
            return renderer.out;
        }
    }
}
