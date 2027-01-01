package org.kylebeep.legacyconnector.v1_12_2.client;

import java.util.Iterator;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderGlobal;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.RenderChunk;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.kylebeep.legacyconnector.client.DetachedSection;
import org.kylebeep.legacyconnector.client.SecondWorldView;

/**
 * 1.12.2's {@code EntityRenderer.renderWorld} as a second view: the render view entity's view into the framebuffer legacy code bound
 * ({@link SecondWorldView#renderWorld}). Like 1.12's frame it first runs the game's {@code RenderGlobal.setupTerrain}, so a mod that hooks it
 * for its own view (SecurityCraft's camera feeds) does its part there. When the mod has filled {@code renderInfos} with the chunks it chose,
 * the view draws those: the game's sections for chunks of the game's grid and for the mod's own chunks at places inside it, and the mod's
 * own chunks outside the grid compiled and drawn for the view ({@link DetachedSection}). The chunks the mod queued in {@code chunksToUpdate}
 * are compiled for the frame (within its budget) and leave the queue, as 1.12's {@code updateChunks} took them; a chunk of the mod's own then answers
 * with the compiled section of its place, so a mod that searches from chunk to chunk through the faces that see each other gets past the first.
 */
public final class SecondView1122 {
    private static int frame;
    private static boolean failureLogged;

    private SecondView1122() {}

    public static void renderWorld(float partialTicks) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        var camera = mc.getCameraEntity();
        if (camera == null) camera = mc.player;
        RenderGlobal global = RenderGlobal.mcc$instance();
        try {
            var viewEntity = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().getRenderViewEntity();
            var frustum = new legacyconnector.v1_12_2.net.minecraft.client.renderer.culling.Frustum();
            var origin = WorldFrame1122.origin(partialTicks);
            frustum.setPosition(origin.x, origin.y, origin.z);
            if (viewEntity != null) global.setupTerrain(viewEntity, partialTicks, frustum, frame++, mc.player != null && mc.player.isSpectator());
        } catch (RuntimeException e) {
            if (!failureLogged) {
                failureLogged = true;
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/SecondView").warn("A mod's terrain setup for a second view failed", e);
            }
        }
        org.kylebeep.legacyconnector.client.LegacyDisplaySize.renderWorld(camera, partialTicks, legacyconnector.v1_12_2.net.minecraft.client.shader.Framebuffer.mcc$boundTarget(),
                (position, cull, game, own) -> chosen(global, game, own));
    }

    /** The zoom after a tick with a 1.12.2 mod's entity as the view: what 1.12's renderer makes of {@code before}, or the game's own when a mod's hook fails. */
    public static float tickFov(float before, float games) {
        try {
            var mc = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft();
            return legacyconnector.v1_12_2.net.minecraft.client.Minecraft.mcc$get$entityRenderer(mc).mcc$tickFov(before);
        } catch (RuntimeException e) {
            RenderErrors1122.report("the zoom of a mod's view", e);
            return games;
        }
    }

    /** The chunks the mod chose ({@code renderInfos}) as the view's sections; false when it chose none. */
    static boolean chosen(RenderGlobal global, List<SectionRenderDispatcher.RenderSection> game, List<DetachedSection> own) {
        java.util.Set<Object> placed = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (Iterator<Object> it = global.chunksToUpdate.iterator(); it.hasNext(); ) {
            Object o = it.next();
            it.remove();
            if (o instanceof RenderChunk chunk) {
                DetachedSection section = chunk.mcc$ownIfAny();
                if (section != null) section.markDirty();
                chunk.clearNeedsUpdate();
                chunk.mcc$takenForCompile();
                // compiled for the frame whether the view shows it or not
                if (placed.add(chunk)) place(chunk, game, own);
            }
        }
        if (global.renderInfos.isEmpty()) return false;
        for (Object o : global.renderInfos) {
            if (!(o instanceof RenderGlobal.ContainerLocalRenderInformation info) || info.renderChunk == null) continue;
            if (placed.add(info.renderChunk)) place(info.renderChunk, game, own);
        }
        return true;
    }

    private static void place(RenderChunk chunk, List<SectionRenderDispatcher.RenderSection> game, List<DetachedSection> own) {
        SectionRenderDispatcher.RenderSection section = chunk.mcc$section();
        if (section != null) {
            game.add(section);
            return;
        }
        BlockPos pos = chunk.getPosition();
        SectionRenderDispatcher.RenderSection inGrid = SecondWorldView.gameSectionAt(pos.getX(), pos.getY(), pos.getZ());
        if (inGrid != null) {
            // the game's section at that place serves it (and is rebuilt when dirty)
            chunk.mcc$releaseOwn();
            game.add(inGrid);
        } else {
            own.add(chunk.mcc$own());
        }
    }
}
