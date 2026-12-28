package org.kylebeep.legacyconnector.v1_16_5.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.RandomSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.AddSectionGeometryEvent;
import net.neoforged.neoforge.model.data.ModelData;
import net.neoforged.neoforge.common.NeoForge;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ClientCalls1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165;

/**
 * A mod's own block renderer dispatcher (a Forge 36 {@code BlockRendererDispatcher} subclass put into {@code Minecraft}, overriding 1.16's
 * {@code renderModel(..., Random, IModelData)} to draw some blocks itself) under a section mesher that never asks the game's dispatcher: 1.16's chunk
 * rebuild called the dispatcher for every block, and the vanilla section compiler still does ({@code renderBatched}, bridged to the override), but a
 * mesher that tesselates block models itself (Sodium) skips it, so those blocks were not drawn in chunks.
 *
 * <p>Such a mesher runs NeoForge's {@link AddSectionGeometryEvent} renderers, the native place for extra section geometry. While a dispatcher with
 * its own 1.16 {@code renderModel} is installed, each section built outside the vanilla compile gets a renderer that walks the section as the vanilla
 * compile does (blocks of the MODEL shape, the model's render types, the model data, the seeded random, the block's offset in the section) and calls
 * the dispatcher's {@code renderBatched} with the layer set, which reaches the mod's override. Where the override hands a block to Minecraft's own
 * draw (its parent dispatcher, a {@code super} call), that draw is left out ({@link #inPass}): the mesher drew the block's model already. The vanilla
 * compile gathers its renderers inside {@code RenderSection.createCompileTask}, marked by {@code SectionTask1165Mixin}; those sections get none, so
 * nothing is drawn twice and empty sections keep skipping their region.
 */
public final class DispatcherSections1165 {
    private DispatcherSections1165() {}

    private static boolean installed;
    private static final ThreadLocal<Boolean> VANILLA_GATHER = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final ThreadLocal<Boolean> PASS = ThreadLocal.withInitial(() -> Boolean.FALSE);

    public static synchronized void install() {
        if (installed) return;
        installed = true;
        NeoForge.EVENT_BUS.addListener(AddSectionGeometryEvent.class, DispatcherSections1165::gather);
    }

    /** Set around the vanilla compile's gathering of section renderers (the vanilla compile calls the dispatcher for every block itself). */
    public static boolean enterVanillaGather() {
        boolean before = VANILLA_GATHER.get();
        VANILLA_GATHER.set(Boolean.TRUE);
        return before;
    }

    public static void exitVanillaGather(boolean before) {
        VANILLA_GATHER.set(before);
    }

    /** Whether this thread runs the pass: a draw a mod's dispatcher hands to Minecraft's own is left out (the mesher drew it). */
    public static boolean inPass() {
        return PASS.get();
    }

    private static void gather(AddSectionGeometryEvent event) {
        if (VANILLA_GATHER.get()) return;
        BlockRenderDispatcher dispatcher = Minecraft.getInstance().getBlockRenderer();
        if (dispatcher == null || !ClientCalls1165.ownsRenderModel(dispatcher)) return;
        BlockPos origin = event.getSectionOrigin().immutable();
        event.addRenderer(context -> draw(dispatcher, origin, context));
    }

    private static void draw(BlockRenderDispatcher dispatcher, BlockPos origin, AddSectionGeometryEvent.SectionRenderingContext context) {
        BlockAndTintGetter region = context.getRegion();
        PoseStack pose = context.getPoseStack();
        RandomSource random = RandomSource.create();
        boolean before = PASS.get();
        PASS.set(Boolean.TRUE);
        try {
            for (BlockPos pos : BlockPos.betweenClosed(origin, origin.offset(15, 15, 15))) {
                BlockState state = region.getBlockState(pos);
                if (state.getRenderShape() != RenderShape.MODEL) continue;
                BakedModel model = dispatcher.getBlockModel(state);
                ModelData data = model.getModelData(region, pos, state, region.getModelData(pos));
                random.setSeed(state.getSeed(pos));
                for (RenderType type : model.getRenderTypes(state, random, data)) {
                    pose.pushPose();
                    pose.translate((float) SectionPos.sectionRelative(pos.getX()), (float) SectionPos.sectionRelative(pos.getY()),
                            (float) SectionPos.sectionRelative(pos.getZ()));
                    RenderType layer = Render1165.enterRenderLayer(type);
                    try {
                        dispatcher.renderBatched(state, pos, region, pose, context.getOrCreateChunkBuffer(type), true, random, data, type);
                    } finally {
                        Render1165.setRenderLayer(layer);
                        pose.popPose();
                    }
                }
            }
        } finally {
            PASS.set(before);
        }
    }
}
