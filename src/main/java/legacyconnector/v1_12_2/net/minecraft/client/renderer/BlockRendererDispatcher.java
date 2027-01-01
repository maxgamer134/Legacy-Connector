package legacyconnector.v1_12_2.net.minecraft.client.renderer;

import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelManager;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.color.BlockColors;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * 1.12.2's block renderer. Meshing into a legacy buffer goes through {@link BlockModelRenderer}; drawing one block with a brightness
 * (TESRs drawing a block) draws the modern block into the render context, model and all.
 */
public class BlockRendererDispatcher {
    private static BlockRendererDispatcher instance;
    private final BlockModelShapes blockModelShapes;
    private final BlockModelRenderer blockModelRenderer;
    private final BlockFluidRenderer fluidRenderer;

    public BlockRendererDispatcher(BlockModelShapes shapes, BlockColors colors) {
        blockModelShapes = shapes;
        blockModelRenderer = new legacyconnector.v1_12_2.net.minecraftforge.client.model.pipeline.ForgeBlockModelRenderer(colors); // as Forge's did
        fluidRenderer = new BlockFluidRenderer(colors);
    }

    /** The game's block renderer (Minecraft.getBlockRendererDispatcher()). */
    public static synchronized BlockRendererDispatcher mcc$instance() {
        if (instance == null) instance = new BlockRendererDispatcher(ModelManager.mcc$instance().getBlockModelShapes(), BlockColors.mcc$instance());
        return instance;
    }

    public BlockModelShapes getBlockModelShapes() {
        return blockModelShapes;
    }

    /**
     * The cracks of a block being broken, meshed into the tessellator's buffer (1.12.2: the block's model with every face retextured to the stage's
     * sprite). Hooks at the start draw them themselves (CoremodSitesR8A1122.BLOCK_DAMAGE); 1.21's own crack pass calls the same hooks.
     */
    public void renderBlockDamage(IBlockState state, BlockPos pos, TextureAtlasSprite texture, IBlockAccess blockAccess) {
        if (state == null || pos == null || blockAccess == null) return;
        try {
            var damageSite = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesR8A1122.BLOCK_DAMAGE; // coremod hook site (no-op unless listed)
            if (damageSite.listed() && damageSite.active() && damageSite.cancels(state, pos, texture, blockAccess)) return;
            if (texture == null || state.getRenderType() != legacyconnector.v1_12_2.net.minecraft.util.EnumBlockRenderType.MODEL) return;
            IBlockState actual = state.getActualState(blockAccess, pos);
            IBakedModel model = blockModelShapes.getModelForState(actual);
            if (model == null) return;
            IBlockState extended = actual.getBlock().getExtendedState(actual, blockAccess, pos);
            IBakedModel damage = new legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.SimpleBakedModel.Builder(extended, model, texture, pos)
                    .makeBakedModel();
            blockModelRenderer.renderModel(blockAccess, damage, extended, pos, Tessellator.getInstance().getBuffer(), true);
        } catch (RuntimeException e) {
            org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122.report("drawing block cracks", e);
        }
    }

    public boolean renderBlock(IBlockState state, BlockPos pos, IBlockAccess blockAccess, BufferBuilder bufferBuilderIn) {
        if (org.kylebeep.legacyconnector.v1_12_2.client.MeshReplaced1122.handedOn(state, pos, bufferBuilderIn)) return true;
        try {
            var redirectSite = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122.BLOCK_MESH_REDIRECT; // coremod hook site (no-op unless listed)
            if (redirectSite.listed() && redirectSite.active()) {
                Object[] answer = redirectSite.answer(this, state, pos, blockAccess, bufferBuilderIn);
                if (answer != null && answer[0] instanceof Integer result && (result == 0 || result == 1)) return result == 1;
            }
            var specialSite = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122.BLOCK_MESH_SPECIAL; // coremod hook site (no-op unless listed)
            if (specialSite.listed() && specialSite.active() && specialSite.cancels(this, state, pos, blockAccess, bufferBuilderIn)) return true;
            legacyconnector.v1_12_2.net.minecraft.util.EnumBlockRenderType type = state.getRenderType();
            if (type == legacyconnector.v1_12_2.net.minecraft.util.EnumBlockRenderType.INVISIBLE) return false;
            // the look that depends on the neighbours (fences, connected textures), except in the world that shows every state
            if (blockAccess.getWorldType() != legacyconnector.v1_12_2.net.minecraft.world.WorldType.DEBUG_ALL_BLOCK_STATES) {
                try {
                    state = state.getActualState(blockAccess, pos);
                } catch (Exception e) {
                    // 1.12.2 ignored it and drew the state it had
                }
            }
            var fluidSite = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesR8A1122.FLUID_MESHED; // coremod hook site (no-op unless listed)
            if (type == legacyconnector.v1_12_2.net.minecraft.util.EnumBlockRenderType.LIQUID) {
                // 1.12.2's fluid branch: the fluid renderer meshes the liquid, then the hooks at its end run
                boolean fluidDrawn = fluidRenderer.renderFluid(blockAccess, state, pos, bufferBuilderIn);
                if (fluidSite.listed() && fluidSite.active()) fluidSite.fire(fluidRenderer, blockAccess, state, pos, bufferBuilderIn);
                return fluidDrawn;
            }
            if (type != legacyconnector.v1_12_2.net.minecraft.util.EnumBlockRenderType.MODEL) return false;
            IBakedModel model = getModelForState(state);
            state = state.getBlock().getExtendedState(state, blockAccess, pos);
            boolean drawn = blockModelRenderer.renderModel(blockAccess, model, state, pos, bufferBuilderIn, true);
            var meshedSite = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122.BLOCK_MESH_MODEL; // coremod hook site (no-op unless listed)
            if (meshedSite.listed() && meshedSite.active()) meshedSite.fire(blockModelRenderer, blockAccess, model, state, pos, bufferBuilderIn);
            return drawn;
        } catch (RuntimeException e) {
            org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122.report("meshing a block", e);
            return false;
        }
    }

    public BlockModelRenderer getBlockModelRenderer() {
        return blockModelRenderer;
    }

    /** 1.8: the model of a state at a position (the 1.8 blocks' state is already the actual one). */
    public IBakedModel getModelFromBlockState(IBlockState state, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world, BlockPos pos) {
        return getModelForState(state);
    }

    public IBakedModel getModelForState(IBlockState state) {
        return blockModelShapes.getModelForState(state);
    }

    /**
     * Whether the caller's GL state is one the modern block renderer cannot reproduce: a legacy shader program bound, the depth test off,
     * or blending with a translucent colour or in another way than the plain one (a ghost block by the blend colour's alpha, a glow added on top). Such a
     * model block takes 1.12.2's own path ({@link BlockModelRenderer#renderModelBrightness}),
     * which draws through the tessellator with that state; any other block keeps the modern renderer (its lighting and render types).
     */
    private static boolean mcc$underLegacyState(IBlockState state) {
        if (state.getRenderType() != legacyconnector.v1_12_2.net.minecraft.util.EnumBlockRenderType.MODEL) return false;
        return org.kylebeep.legacyconnector.core.glsl.LegacyPrograms.currentUsable() != null || !RenderContext.depthTest()
                || RenderContext.blendEnabled() && (RenderContext.colorAlpha() < 1.0F || mcc$ownBlend(RenderContext.blendSrc(), RenderContext.blendDst()));
    }

    /** Neither GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA nor GL_ONE, GL_ZERO: the modern block types draw with those. */
    static boolean mcc$ownBlend(int src, int dst) {
        return !(src == 770 && dst == 771 || src == 1 && dst == 0);
    }

    /** Draws a block at the current matrix (corner at the origin, turned a quarter as vanilla did) with the game's block renderer. */
    @SuppressWarnings("deprecation")
    public void renderBlockBrightness(IBlockState state, float brightness) {
        if (state != null && mcc$underLegacyState(state)) {
            // 1.12.2 drew a model block through the tessellator, under the caller's GL state: a structure preview drawn see-through
            // (a bound shader program fading it, depth test off so it shows over the real blocks) stayed see-through and on top
            try {
                IBakedModel model = getModelForState(state);
                if (model != null) blockModelRenderer.renderModelBrightness(model, state, brightness, true);
            } catch (RuntimeException e) {
                org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122.report("drawing a block", e);
            }
            return;
        }
        if (state != null && state.getRenderType() == legacyconnector.v1_12_2.net.minecraft.util.EnumBlockRenderType.MODEL) {
            // a state the metadata does not hold (IC2's ITNT and Nuke are ic2:te states by type, all meta 0) has no modern state of its own:
            // the modern renderer would draw meta 0's model, so draw the state's own model the 1.12 way
            IBakedModel own = org.kylebeep.legacyconnector.v1_12_2.client.Models1122.stateModel(state);
            if (own != null) {
                try {
                    blockModelRenderer.renderModelBrightness(own, state, brightness, true);
                } catch (RuntimeException e) {
                    org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122.report("drawing a block", e);
                }
                return;
            }
        }
        var pose = RenderContext.pose();
        if (pose == null || state == null) return;
        // vanilla turned the model a quarter about y WITHOUT undoing it (callers offset for it, and a renderer that draws the block twice, as
        // vanilla TNT does for its flash after a translate(0, 0, 1), relies on the second quarter turn): the turn stays on the matrix
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(90.0F));
        pose.pushPose();
        try {
            var modern = StatesBridge1122.toModern(state);
            net.minecraft.client.Minecraft.getInstance().getBlockRenderer().renderSingleBlock(modern, pose, RenderContext.legacyLitBuffers(), RenderContext.vertexLight(),
                    RenderContext.overlay());
        } catch (RuntimeException e) {
            org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122.report("drawing a block", e);
        } finally {
            pose.popPose();
        }
    }
}
