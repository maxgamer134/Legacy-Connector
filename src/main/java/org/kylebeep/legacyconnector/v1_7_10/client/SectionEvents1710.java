package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.WorldRenderer;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.client.ForgeHooksClient;
import legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderWorldEvent;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import net.minecraft.client.Minecraft;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.AddSectionGeometryEvent;
import org.kylebeep.legacyconnector.core.client.ConsecutiveFailures;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forge 1.7.10's {@link RenderWorldEvent}: posted before and after each pass of a section's rebuild, with the section's display list open, so that what a
 * handler drew stayed in the section. NeoForge's place for more geometry in a section is {@link AddSectionGeometryEvent}; the handler's quads are caught
 * there, as a block renderer's are, and lit by the modern lighting. As in the original an empty section posts nothing, and the second pass comes only
 * where the section holds something translucent.
 */
final class SectionEvents1710 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/ClientEvents");
    private static final ConsecutiveFailures<String> BROKEN = new ConsecutiveFailures<>(20);
    private static final String KEY = "RenderWorldEvent";

    private SectionEvents1710() {}

    static void register(IEventBus bus) {
        MinecraftForge.EVENT_BUS.mcc$whenListened(RenderWorldEvent.Pre.class, () -> listen(bus));
        MinecraftForge.EVENT_BUS.mcc$whenListened(RenderWorldEvent.Post.class, () -> listen(bus));
    }

    private static boolean listening;

    private static synchronized void listen(IEventBus bus) {
        if (listening) return;
        listening = true;
        bus.addListener(AddSectionGeometryEvent.class, SectionEvents1710::gather);
    }

    private static void gather(AddSectionGeometryEvent event) {
        if (BROKEN.givenUp(KEY)) return;
        BlockPos origin = event.getSectionOrigin().immutable();
        Level level = event.getLevel();
        int index = level.getSectionIndex(origin.getY());
        if (index < 0 || index >= level.getSectionsCount()) return;
        var section = level.getChunk(SectionPos.blockToSectionCoord(origin.getX()), SectionPos.blockToSectionCoord(origin.getZ())).getSection(index);
        if (section.hasOnlyAir()) return;
        boolean translucent = section.maybeHas(SectionEvents1710::translucent);
        World world = World.mcc$wrap(level);
        event.addRenderer(context -> {
            pass(world, origin, 0, legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.cutout(), context);
            if (translucent) pass(world, origin, 1, legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.translucent(), context);
        });
    }

    private static boolean translucent(BlockState state) {
        return ItemBlockRenderTypes.getRenderLayers(state).contains(legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.translucent())
                || !state.getFluidState().isEmpty() && ItemBlockRenderTypes.getRenderLayer(state.getFluidState()) == legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.translucent();
    }

    private static void pass(World world, BlockPos origin, int pass, RenderType layer, AddSectionGeometryEvent.SectionRenderingContext context) {
        BlockAndTintGetter region = context.getRegion();
        RenderContext.Capture capture = post(world, origin, pass, region);
        if (capture == null) return;
        var missing = Minecraft.getInstance().getModelManager().getMissingModel().getParticleIcon();
        PoseStack pose = context.getPoseStack();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int q = 0; q < capture.size(); q++) {
            // the block a face belongs to: the one behind it. The lighting and the face's own light ask for it
            int bx = owner(capture, q, 0), by = owner(capture, q, 1), bz = owner(capture, q, 2);
            List<BakedQuad> quads = IsbrhQuads.bake(capture, q, q + 1, bx, by, bz, missing);
            if (quads.isEmpty()) continue;
            pos.set(origin.getX() + bx, origin.getY() + by, origin.getZ() + bz);
            BlockState state = region.getBlockState(pos);
            pose.pushPose();
            pose.translate(bx, by, bz);
            for (BakedQuad quad : quads) {
                var lighter = context.getQuadLighter(quad.materialInfo().ambientOcclusion());
                lighter.setup(region, pos.immutable(), state);
                lighter.process(context.getOrCreateChunkBuffer(layer), pose.last(), quad, OverlayTexture.NO_OVERLAY);
            }
            pose.popPose();
        }
    }

    static int owner(RenderContext.Capture capture, int q, int axis) {
        double middle = 0;
        for (int i = 0; i < 4; i++) middle += capture.get(q, i, axis) / 4;
        return Mth.floor(middle - capture.normal(q, axis) * 0.01);
    }

    /** What the handlers drew, in the section's own coordinates; null for nothing. */
    private static RenderContext.Capture post(World world, BlockPos origin, int pass, BlockAndTintGetter region) {
        int x = origin.getX(), y = origin.getY(), z = origin.getZ();
        RenderContext.Capture capture = RenderContext.beginCapture();
        Tessellator tessellator = Tessellator.mcc$get$instance();
        try {
            var renderer = WorldRenderer.mcc$building(world, x, y, z);
            var blocks = new RegionChunkCache(world, region, x, y, z);
            var renderBlocks = new RenderBlocks(blocks);
            ForgeHooksClient.mcc$set$worldRenderPass(pass);
            tessellator.setTranslation(0, 0, 0);
            MinecraftForge.EVENT_BUS.post(new RenderWorldEvent.Pre(renderer, blocks, renderBlocks, pass));
            // the original closed its own drawing just before: a handler starts one itself, with the section's translation still set
            tessellator.setTranslation(-x, -y, -z);
            MinecraftForge.EVENT_BUS.post(new RenderWorldEvent.Post(renderer, blocks, renderBlocks, pass));
            BROKEN.succeeded(KEY);
        } catch (RuntimeException | LinkageError e) {
            if (BROKEN.failed(KEY)) LOG.error("A mod's handler of a section's rebuild (at {} {} {}) failed; what it drew there is missing", x, y, z, e);
            return null;
        } finally {
            ForgeHooksClient.mcc$set$worldRenderPass(-1);
            tessellator.setTranslation(0, 0, 0);
            try {
                if (tessellator.isDrawing) tessellator.draw();
            } finally {
                RenderContext.endCapture();
            }
        }
        return capture.size() == 0 ? null : capture;
    }
}
