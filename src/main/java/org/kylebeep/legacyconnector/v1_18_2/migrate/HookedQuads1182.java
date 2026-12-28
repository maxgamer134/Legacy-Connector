package org.kylebeep.legacyconnector.v1_18_2.migrate;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.model.data.ModelData;

/**
 * What old mods' hooks of the block renderer's {@code model.getQuads} call ({@link Render1182#layered}) answer for a block, for a chunk builder that
 * asks the model itself and never calls the game's block renderer: the game's own method runs once per block, its hooks' answers are kept and nothing is
 * drawn. The first block shows for both methods whether there is such a hook at all; without one nobody is asked again.
 */
public final class HookedQuads1182 {
    /** Runs the block renderer's method (with or without ambient occlusion) for the block. */
    interface Renderer {
        void run(boolean smooth);
    }

    private static final int UNKNOWN = 0, NONE = 1, HOOKED = 2;
    /** Per method (0 without, 1 with ambient occlusion): whether a hook answered there. Mixins are in place before the class is first used. */
    private static final int[] KNOWN = new int[2];

    private static final class Block {
        /** By {@code Direction.ordinal()}, the quads of no side last; null: no hook answered for it. */
        final List<?>[] sides = new List<?>[7];
        boolean asked, asking, answered;
    }

    private static final ThreadLocal<Block> BLOCK = ThreadLocal.withInitial(Block::new);

    private HookedQuads1182() {}

    /** A builder begins with a block's model. */
    public static void begin() {
        if (KNOWN[0] == NONE && KNOWN[1] == NONE) return;
        BLOCK.get().asked = false;
    }

    /** The quads of a side as the hooks leave them, or null where no hook answers: the model's own are drawn then. */
    public static List<BakedQuad> quads(BlockAndTintGetter level, BlockPos pos, BakedModel model, BlockState state, Direction side, RenderType layer, Object data) {
        if (KNOWN[0] == NONE && KNOWN[1] == NONE) return null;
        ModelData modelData = data instanceof ModelData d ? d : ModelData.EMPTY;
        return quads(side, () -> smooth(level, pos, model, state, layer, modelData), smooth -> {
            var renderer = Minecraft.getInstance().getBlockRenderer().getModelRenderer();
            RandomSource random = RandomSource.create();
            long seed = state.getSeed(pos);
            if (smooth) renderer.tesselateWithAO(level, model, state, pos, new PoseStack(), NOTHING, false, random, seed, OverlayTexture.NO_OVERLAY, modelData, layer);
            else renderer.tesselateWithoutAO(level, model, state, pos, new PoseStack(), NOTHING, false, random, seed, OverlayTexture.NO_OVERLAY, modelData, layer);
        });
    }

    @SuppressWarnings("unchecked")
    static List<BakedQuad> quads(Direction side, java.util.function.BooleanSupplier smooth, Renderer renderer) {
        Block block = BLOCK.get();
        if (!block.asked) {
            block.asked = true;
            boolean ao = smooth.getAsBoolean();
            if (KNOWN[ao ? 0 : 1] == UNKNOWN) run(block, !ao, renderer);
            Arrays.fill(block.sides, null);
            if (KNOWN[ao ? 1 : 0] != NONE) run(block, ao, renderer);
        }
        return (List<BakedQuad>) block.sides[index(side)];
    }

    private static void run(Block block, boolean smooth, Renderer renderer) {
        block.answered = false;
        block.asking = true;
        try {
            renderer.run(smooth);
        } finally {
            block.asking = false;
        }
        KNOWN[smooth ? 1 : 0] = block.answered ? HOOKED : NONE;
    }

    /** A hook's answer for a side: kept (and nothing left to draw) while a builder asks, else simply the answer. */
    static List<BakedQuad> answered(Direction side, List<BakedQuad> quads) {
        if (KNOWN[0] == NONE && KNOWN[1] == NONE) return quads;
        Block block = BLOCK.get();
        if (!block.asking) return quads;
        block.answered = true;
        block.sides[index(side)] = quads;
        return List.of();
    }

    private static int index(Direction side) {
        return side == null ? 6 : side.ordinal();
    }

    /** The game's own choice of the method (ModelBlockRenderer.tesselateBlock). */
    private static boolean smooth(BlockAndTintGetter level, BlockPos pos, BakedModel model, BlockState state, RenderType layer, ModelData data) {
        if (!Minecraft.useAmbientOcclusion()) return false;
        return switch (model.useAmbientOcclusion(state, data, layer)) {
            case TRUE -> true;
            case DEFAULT -> state.getLightEmission(level, pos) == 0;
            case FALSE -> false;
        };
    }

    /** For the tests: as before the first block. */
    static void forget() {
        Arrays.fill(KNOWN, UNKNOWN);
        BLOCK.remove();
    }

    /** Where the quads of a method without a hook go when it is asked the first time. */
    private static final VertexConsumer NOTHING = new VertexConsumer() {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    };
}
