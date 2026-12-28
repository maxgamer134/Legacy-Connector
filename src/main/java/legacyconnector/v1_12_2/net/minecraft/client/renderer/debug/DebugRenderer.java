package legacyconnector.v1_12_2.net.minecraft.client.renderer.debug;

import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import org.kylebeep.legacyconnector.v1_12_2.client.Fields1122;

/**
 * 1.12.2 debug overlays (path finding, water, height map, collision boxes, neighbour updates, solid faces, chunk borders). 1.12.2 has a switch for
 * each, off by default; only the chunk borders have a key (F3+G), the others are switched on by mods through the private fields. The modern game kept
 * every one of these renderers but only calls the chunk borders itself: {@code DebugRenderer1122Mixin} draws those a mod switched on, with the
 * modern renderer of the same name.
 */
public class DebugRenderer {
    public final IDebugRenderer pathfinding = Parts.pathfinding();
    public final IDebugRenderer water = Parts.water();
    public final IDebugRenderer chunkBorder = Parts.chunkBorder();
    public final IDebugRenderer heightMap = Parts.heightMap();
    public final IDebugRenderer collisionBox = Parts.collisionBox();
    public final IDebugRenderer neighborsUpdate = new DebugRendererNeighborsUpdate(null);
    public final IDebugRenderer solidFace = Parts.solidFace();
    private boolean chunkBorderEnabled;
    private boolean pathfindingEnabled;
    private boolean waterEnabled;
    private boolean heightMapEnabled;
    private boolean collisionBoxEnabled;
    private boolean neighborsUpdateEnabled;
    private boolean solidFaceEnabled;

    public DebugRenderer() {
    }

    public DebugRenderer(Minecraft clientIn) {
    }

    public boolean shouldRender() {
        return chunkBorderEnabled || pathfindingEnabled || waterEnabled || heightMapEnabled || collisionBoxEnabled || neighborsUpdateEnabled || solidFaceEnabled;
    }

    /** F3+G: the modern switch, so that the key and the mod turn the same overlay on and off. */
    public boolean toggleChunkBorders() {
        var modern = mcc$modern();
        if (modern == null) return chunkBorderEnabled = !chunkBorderEnabled;
        if (chunkBorderEnabled && !mcc$modernBorders(modern)) return chunkBorderEnabled = false; // a mod had switched the field on
        return chunkBorderEnabled = modern.switchRenderChunkborder();
    }

    public void renderDebug(float partialTicks, long finishTimeNano) {
        var modern = mcc$modern();
        if (pathfindingEnabled) pathfinding.render(partialTicks, finishTimeNano);
        // the game draws the borders itself while its own switch is on
        if (chunkBorderEnabled && !(modern != null && mcc$modernBorders(modern)) && !net.minecraft.client.Minecraft.getInstance().showOnlyReducedInfo()) {
            chunkBorder.render(partialTicks, finishTimeNano);
        }
        if (waterEnabled) water.render(partialTicks, finishTimeNano);
        if (heightMapEnabled) heightMap.render(partialTicks, finishTimeNano);
        if (collisionBoxEnabled) collisionBox.render(partialTicks, finishTimeNano);
        if (neighborsUpdateEnabled) neighborsUpdate.render(partialTicks, finishTimeNano);
        if (solidFaceEnabled) solidFace.render(partialTicks, finishTimeNano);
    }

    static net.minecraft.client.renderer.debug.DebugRenderer mcc$modern() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        return mc == null ? null : mc.debugRenderer;
    }

    private static boolean mcc$modernBorders(net.minecraft.client.renderer.debug.DebugRenderer modern) {
        return Fields1122.getBoolean(net.minecraft.client.renderer.debug.DebugRenderer.class, modern, "renderChunkborder");
    }

    /** The matrices and buffers of the frame being drawn, for the modern renderers behind the legacy ones; null outside of it. */
    private static Frame mcc$frame;

    private record Frame(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buffers, double x, double y, double z) {}

    /** Called where the modern game draws its debug renderers. */
    public void mcc$renderFrame(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buffers, double x, double y, double z) {
        if (!shouldRender()) return;
        mcc$frame = new Frame(pose, buffers, x, y, z);
        try {
            renderDebug(net.minecraft.client.Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true), System.nanoTime());
        } finally {
            mcc$frame = null;
        }
    }

    static void mcc$draw(java.util.function.Function<net.minecraft.client.renderer.debug.DebugRenderer, net.minecraft.client.renderer.debug.DebugRenderer.SimpleDebugRenderer> part) {
        var modern = mcc$modern();
        var f = mcc$frame;
        if (modern != null && f != null) part.apply(modern).render(f.pose, f.buffers, f.x, f.y, f.z);
    }

    /** One of the modern renderers; looked up when drawn, as this object is made before the game's. */
    private record Modern(java.util.function.Function<net.minecraft.client.renderer.debug.DebugRenderer, net.minecraft.client.renderer.debug.DebugRenderer.SimpleDebugRenderer> part)
            implements IDebugRenderer {
        @Override
        public void render(float partialTicks, long finishTimeNano) {
            mcc$draw(part);
        }
    }

    /** Apart: the modern renderers are client classes, and a server may look at this class. */
    @net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
    private static final class Parts {
        static IDebugRenderer pathfinding() {
            return new Modern(d -> d.pathfindingRenderer);
        }

        static IDebugRenderer water() {
            return new Modern(d -> d.waterDebugRenderer);
        }

        static IDebugRenderer chunkBorder() {
            return new Modern(d -> d.chunkBorderRenderer);
        }

        static IDebugRenderer heightMap() {
            return new Modern(d -> d.heightMapRenderer);
        }

        static IDebugRenderer collisionBox() {
            return new Modern(d -> d.collisionBoxRenderer);
        }

        static IDebugRenderer solidFace() {
            return new Modern(d -> d.solidFaceRenderer);
        }
    }

    public interface IDebugRenderer {
        void render(float partialTicks, long finishTimeNano);
    }
}
