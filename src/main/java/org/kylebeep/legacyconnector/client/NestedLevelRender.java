package org.kylebeep.legacyconnector.client;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.util.ArrayList;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.culling.Frustum;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.kylebeep.legacyconnector.compat.IrisState;
import org.kylebeep.legacyconnector.compat.SodiumSecondView;
import org.kylebeep.legacyconnector.core.flags.Flags;
import org.kylebeep.legacyconnector.core.glsl.ClipMesh;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyGlState;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL32;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * {@code LevelRenderer.renderLevel} called by a mod with a camera of its own (1.15.2 to 1.20.1), usually in the middle of the frame's own level
 * render: the far side of a portal drawn inside the portal's stencil, a mirror drawn into the mod's target. The old game could do that because a level
 * render kept little between its steps. 1.21.1 keeps the section search of the frame, the cull frustum and the cameras of the two dispatchers in
 * fields, and the performance mods keep section lists of their own, so the call is made between saving and restoring all of that
 * ({@link SecondWorldView} does the same for a mod's own framebuffer from outside a frame, and its mixin keeps the player's section search still).
 *
 * <p>What the caller set stays in force, as in the old game: the bound target, the stencil test and the main camera
 * ({@code GameRenderer.getMainCamera} is the player's). A user clip plane that is on cuts the terrain too: the old fixed pipeline cut every draw, and
 * no 1.21.1 terrain shader knows such planes, so the plane becomes the near plane of the projection ({@link #clipped}).
 *
 * <p>Nothing here runs, and nothing is saved, in a frame without such a call. With a shader pack on nothing is drawn (the pack renders the level into
 * its own targets, once per frame). After a failure the calls draw nothing for the rest of the session.
 */
public final class NestedLevelRender {
    private NestedLevelRender() {}

    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/NestedLevel");
    /** Mods bound their own recursion; this only stops one that does not. */
    private static final int MAX_DEPTH = 8;

    private static boolean failed, packLogged, stencilLogged;
    private static long drawn;
    private static Frame current;
    private static String lastError;
    private static boolean probeAsked, layerReplaced;
    private static NestedLevelProbe probe;

    /** A nested render being drawn: {@code whole} is the projection the mod gave, {@code handed} the one its hooks inside the render see. */
    private record Frame(Camera camera, Frustum frustum, Matrix4f whole, Matrix4f handed, int depth) {}

    /** Nested level renders drawn so far (client scenarios). */
    public static long drawn() {
        return drawn;
    }

    /** Watches the next nested render that is not inside another one ({@link #stage}; client scenarios). */
    public static void probe() {
        probe = null;
        probeAsked = true;
    }

    /**
     * What became of the render {@link #probe} asked for, as the first stage that lost it: not called, failed, no sections, no terrain layers, no mask,
     * discarded (drawn, no pixel changed), overwritten (changed, gone at the end of the frame) or shown; then the numbers. On the render thread.
     */
    public static String stage() {
        if (probe != null) return probe.report();
        if (failed) return "off after a failure: " + lastError;
        return probeAsked ? "not called" : "not asked";
    }

    /**
     * The terrain layer drawn for {@code type} in a nested view. A mod may draw its views' translucent terrain with a layer of its own, for which it kept
     * buffers beside the game's in every section and sorted them for the view's camera (1.16's builder state, which 1.21.1 does not have). Such a
     * layer holds nothing here, Sodium knows only the game's layers, and Iris throws for any other: the game's translucent layer, sorted for the
     * player, stands in. A layer that is in the game's list has buffers of its own.
     */
    public static net.minecraft.client.renderer.rendertype.RenderType layer(net.minecraft.client.renderer.rendertype.RenderType type) {
        layerReplaced = false;
        if (current == null) return type;
        if (current.depth == 1 && probe != null) probe.layers++;
        if (!type.sortOnUpload || legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.chunkBufferLayers().contains(type)) return type;
        layerReplaced = true;
        if (current.depth == 1 && probe != null) probe.replaced++;
        return legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.translucent();
    }

    /** The game's layer stands in for a mod's in the layer being drawn ({@link #layer}). */
    public static boolean layerReplaced() {
        return layerReplaced;
    }

    public static void layerDone() {
        layerReplaced = false;
    }

    /** Whether a nested render failed and the calls are ignored since (client scenarios). */
    public static boolean failed() {
        return failed;
    }

    /**
     * Draws the client's level from {@code camera} with {@code view} (the camera's rotation, as the old {@code PoseStack} held it) and
     * {@code projection} into what is bound now. Answers whether it was drawn.
     */
    public static boolean render(LevelRenderer lr, Matrix4f view, DeltaTracker time, boolean blockOutline, Camera camera, GameRenderer game,
            LightTexture light, Matrix4f projection) {
        Minecraft mc = Minecraft.getInstance();
        if (failed || !Flags.NESTED_LEVEL.on() || !RenderSystem.isOnRenderThread() || lr == null || camera == null || mc.level == null
                || mc.player == null || lr.viewArea == null) return false;
        Frame outer = current;
        if (outer != null && outer.depth >= MAX_DEPTH) return false;
        if (Boolean.TRUE.equals(IrisState.shaderPackInUse())) {
            if (!packLogged) {
                packLogged = true;
                LOG.info("A shader pack is on: the level views a mod draws inside the frame (portals, mirrors) stay empty");
            }
            return false;
        }
        // what the frame batched so far belongs to its own camera
        mc.renderBuffers().bufferSource().endBatch();

        Matrix4f whole = new Matrix4f(outer != null && outer.handed.equals(projection) ? outer.whole : projection);
        float[][] planes = new float[6][4];
        Matrix4f used = ClipMesh.active(planes) > 0 ? clipped(whole, planes[0]) : whole;
        Matrix4f rotation = new Matrix4f(view);
        var position = camera.position();
        Frustum cull = frustum(rotation, forCulling(whole), position);

        if (!stencilLogged && outer == null) {
            stencilLogged = true;
            LOG.info("First level view a mod draws inside the frame: {}", NestedLevelProbe.stencil(mc));
        }
        Saved saved = new Saved(mc, lr);
        SodiumSecondView.Search sodium = null;
        NestedLevelProbe watched = null;
        if (probeAsked && outer == null) {
            probeAsked = false;
            watched = probe = new NestedLevelProbe();
            watched.clipped = used != whole;
        }
        boolean wasWholeView = SecondWorldView.wholeView(true);
        boolean ok = false;
        try {
            current = new Frame(camera, cull, whole, used, outer == null ? 1 : outer.depth + 1);
            RenderSystem.getModelViewStack().pushMatrix();
            saved.pushed = true;
            RenderSystem.getModelViewStack().identity();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.resetTextureMatrix();
            RenderSystem.setProjectionMatrix(used, VertexSorting.DISTANCE_TO_ORIGIN);
            // the game's level render counts on these; a mod's own draws right before the call may have left anything
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
            if (used != whole) GL11.glDisable(GL32.GL_DEPTH_CLAMP); // it would switch the near plane off
            lr.cullingFrustum = cull;
            if (SodiumSecondView.renders()) {
                lr.visibleSections.clear();
                sodium = SodiumSecondView.search(camera, cull);
                if (watched != null) watched.sections = SodiumSecondView.visibleSections();
            } else {
                int chunks = mc.options.getEffectiveRenderDistance();
                // a mod shortens its nested views through this field
                if (lr.lastViewDistance > 0) chunks = Math.min(chunks, lr.lastViewDistance);
                SecondWorldView.visibleFrom(lr, used == whole ? cull : frustum(rotation, used, position), position, chunks * 16.0);
                if (watched != null) watched.sections = lr.visibleSections.size();
            }
            // the frame's translucent sections keep their order: this view seems to stand where they were sorted from
            lr.xTransparentOld = position.x;
            lr.yTransparentOld = position.y;
            lr.zTransparentOld = position.z;
            lr.renderLevel(time, blockOutline, camera, game, light, rotation, used);
            mc.renderBuffers().bufferSource().endBatch();
            if (watched != null) watched.drawn();
            drawn++;
            ok = true;
        } catch (RuntimeException | LinkageError e) {
            failed = true;
            if (lastError == null) lastError = e.toString();
            if (watched != null) watched.error = lastError;
            LOG.error("A level view a mod draws inside the frame failed; such views stay empty from now on", e);
        } finally {
            current = outer;
            layerReplaced = false;
            SecondWorldView.wholeView(wasWholeView);
            saved.restore();
            if (!used.equals(projection)) farDepth();
            if (sodium != null) sodium.back(outer != null ? outer.camera : saved.blockEntityCamera, saved.frustum);
        }
        return ok;
    }

    private static com.mojang.blaze3d.vertex.VertexBuffer screen;

    /**
     * Empties the depth where the view was drawn (the caller's stencil and scissor test apply). {@link #clipped} spreads the depth anew from the clip
     * plane on, so everything in the view would count as nearer than the opening it is seen through, and what the mod draws on the opening next with
     * its own projection (a portal's rim, a mask) would fail the depth test. In the old game all of the view lay behind the opening, as far depth does.
     */
    private static void farDepth() {
        var shader = GameRenderer.getPositionShader();
        if (shader == null) return;
        LegacyGlState state = new LegacyGlState();
        state.save(LegacyGlState.DEPTH_TEST);
        state.save(LegacyGlState.DEPTH_MASK);
        state.save(LegacyGlState.DEPTH_FUNC);
        state.save(LegacyGlState.CULL);
        state.save(LegacyGlState.COLOR_MASK);
        state.save(LegacyGlState.STENCIL);
        try {
            if (screen == null) {
                var quad = com.mojang.blaze3d.vertex.Tesselator.getInstance().begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS,
                        com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION);
                quad.addVertex(-1, -1, 1).addVertex(1, -1, 1).addVertex(1, 1, 1).addVertex(-1, 1, 1);
                screen = new com.mojang.blaze3d.vertex.VertexBuffer(com.mojang.blaze3d.vertex.VertexBuffer.Usage.STATIC);
                screen.bind();
                screen.upload(quad.buildOrThrow());
            }
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_ALWAYS);
            RenderSystem.depthMask(true);
            RenderSystem.disableCull();
            RenderSystem.colorMask(false, false, false, false);
            RenderSystem.stencilMask(0);
            // not through BufferUploader: the layer cuts what goes there at the clip plane, which is still on
            screen.bind();
            screen.drawWithShader(new Matrix4f(), new Matrix4f(), shader);
        } finally {
            com.mojang.blaze3d.vertex.VertexBuffer.unbind();
            state.restore();
        }
    }

    private static boolean wholeFrame;

    /**
     * {@code GameRenderer.renderLevel} called by a mod after the frame (a camera feed, a photo): the game's own level pass for the camera entity, into the
     * main target the mod put in place. Such a mod may cancel {@code setupRender} and name the sections itself; Sodium draws from lists that only
     * that method builds, and would draw the player's ({@link #beforeSections}).
     */
    public static void wholeFrame(GameRenderer game, DeltaTracker time) {
        boolean was = wholeFrame;
        wholeFrame = true;
        try {
            game.renderLevel(time);
        } finally {
            wholeFrame = was;
        }
    }

    /** After {@code setupRender} of a level render: in a mod's own whole frame ({@link #wholeFrame}) Sodium searches for that frame's camera. */
    public static void beforeSections(Camera camera, Frustum frustum) {
        if (wholeFrame && current == null) SodiumSecondView.search(camera, frustum);
    }

    private static Frustum frustum(Matrix4f rotation, Matrix4f projection, net.minecraft.world.phys.Vec3 position) {
        Frustum f = new Frustum(rotation, projection);
        f.prepare(position.x, position.y, position.z);
        return f;
    }

    /**
     * The projection with {@code plane} (eye space; {@code plane . eye >= 0} is kept) as its near plane, in clip space {@code w + z = a (plane . eye)}
     * (Lengyel's oblique near plane): x, y and w stay, so everything lands on the same pixels, and only the depth is spread anew. {@code a} is chosen so
     * that the far plane still holds the view's far corner. The projection as it is when the eye is on the kept side (such a plane cannot be a near
     * plane) or the plane keeps nothing of the view.
     */
    static Matrix4f clipped(Matrix4f projection, float[] plane) {
        if (!(plane[3] < -1.0E-4F)) return projection;
        Matrix4f inverse = new Matrix4f(projection).invert();
        // the plane in clip space, and the clip space corner farthest on its kept side
        Vector4f c = inverse.transformTranspose(new Vector4f(plane[0], plane[1], plane[2], plane[3]), new Vector4f());
        float reach = Math.abs(c.x) + Math.abs(c.y) + c.z + c.w;
        if (!(reach > 1.0E-6F) || !Float.isFinite(reach)) return projection;
        float a = 2.0F / reach;
        return new Matrix4f(projection)
                .m02(a * plane[0] - projection.m03())
                .m12(a * plane[1] - projection.m13())
                .m22(a * plane[2] - projection.m23())
                .m32(a * plane[3] - projection.m33());
    }

    /**
     * The projection for culling: the sides of the view and "in front of the eye", without its near and far planes. A mod's projection may carry a
     * plane of its own as the near one (a mirror's), and a section search that starts at the eye would end at once behind it.
     */
    static Matrix4f forCulling(Matrix4f projection) {
        if (Math.abs(projection.m03()) + Math.abs(projection.m13()) + Math.abs(projection.m23()) < 1.0E-6F) return projection; // orthographic
        return new Matrix4f(projection).m02(projection.m03() * 0.5F).m12(projection.m13() * 0.5F).m22(projection.m23() * 0.5F).m32(projection.m33() * 0.5F);
    }

    /** Everything of the frame a level render changes. */
    private static final class Saved {
        private final Minecraft mc;
        private final LevelRenderer lr;
        private final Frustum frustum;
        private final ArrayList<net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection> sections;
        private final double tx, ty, tz;
        private final Camera blockEntityCamera, entityCamera;
        private final Quaternionf orientation;
        private final Matrix4f modelView, projection, texture;
        private final VertexSorting sorting;
        private final float fogStart, fogEnd;
        private final float[] fogColor, color;
        private final com.mojang.blaze3d.shaders.FogShape fogShape;
        private final Vector3f[] lights;
        private final LegacyGlState gl = new LegacyGlState();
        private final boolean depthClamp;
        private final int drawTarget, readTarget, vx, vy, vw, vh;
        private final Runnable iris;
        private boolean pushed;

        Saved(Minecraft mc, LevelRenderer lr) {
            this.mc = mc;
            this.lr = lr;
            frustum = lr.cullingFrustum;
            sections = new ArrayList<>(lr.visibleSections);
            tx = lr.xTransparentOld;
            ty = lr.yTransparentOld;
            tz = lr.zTransparentOld;
            blockEntityCamera = mc.getBlockEntityRenderDispatcher().camera;
            entityCamera = mc.getEntityRenderDispatcher().camera;
            Quaternionf q = mc.getEntityRenderDispatcher().cameraOrientation();
            orientation = q == null ? null : new Quaternionf(q);
            modelView = new Matrix4f(RenderSystem.getModelViewStack());
            projection = new Matrix4f(RenderSystem.getProjectionMatrix());
            texture = new Matrix4f(RenderSystem.getTextureMatrix());
            sorting = RenderSystem.getVertexSorting();
            fogStart = RenderSystem.getShaderFogStart();
            fogEnd = RenderSystem.getShaderFogEnd();
            fogColor = RenderSystem.getShaderFogColor().clone();
            fogShape = RenderSystem.getShaderFogShape();
            color = RenderSystem.getShaderColor().clone();
            lights = RenderSystem.shaderLightDirections.clone();
            gl.save(LegacyGlState.DEPTH_TEST);
            gl.save(LegacyGlState.DEPTH_MASK);
            gl.save(LegacyGlState.DEPTH_FUNC);
            gl.save(LegacyGlState.BLEND);
            gl.save(LegacyGlState.BLEND_FUNC);
            gl.save(LegacyGlState.CULL);
            gl.save(LegacyGlState.COLOR_MASK);
            gl.save(LegacyGlState.POLYGON_OFFSET);
            gl.save(LegacyGlState.STENCIL);
            depthClamp = GL11.glIsEnabled(GL32.GL_DEPTH_CLAMP);
            drawTarget = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
            readTarget = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
            vx = GlStateManager.Viewport.x();
            vy = GlStateManager.Viewport.y();
            vw = GlStateManager.Viewport.width();
            vh = GlStateManager.Viewport.height();
            iris = IrisState.keepLevelRender(lr);
        }

        void restore() {
            iris.run();
            // one matrix after a complete render; a render that broke off may have left its own on top
            var stack = RenderSystem.getModelViewStack();
            for (int i = 0; pushed && i < 4; i++) {
                try {
                    stack.popMatrix();
                } catch (IllegalStateException e) {
                    break;
                }
                if (stack.equals(modelView, 1.0E-6F)) break;
            }
            stack.set(modelView);
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setTextureMatrix(texture);
            RenderSystem.setProjectionMatrix(projection, sorting);
            RenderSystem.setShaderFogStart(fogStart);
            RenderSystem.setShaderFogEnd(fogEnd);
            RenderSystem.setShaderFogColor(fogColor[0], fogColor[1], fogColor[2], fogColor[3]);
            RenderSystem.setShaderFogShape(fogShape);
            RenderSystem.setShaderColor(color[0], color[1], color[2], color[3]);
            System.arraycopy(lights, 0, RenderSystem.shaderLightDirections, 0, lights.length);
            lr.cullingFrustum = frustum;
            lr.visibleSections.clear();
            lr.visibleSections.addAll(sections);
            lr.xTransparentOld = tx;
            lr.yTransparentOld = ty;
            lr.zTransparentOld = tz;
            mc.getBlockEntityRenderDispatcher().camera = blockEntityCamera;
            mc.getEntityRenderDispatcher().camera = entityCamera;
            if (orientation != null) mc.getEntityRenderDispatcher().overrideCameraOrientation(orientation);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawTarget);
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readTarget);
            RenderSystem.viewport(vx, vy, vw, vh);
            if (depthClamp) GL11.glEnable(GL32.GL_DEPTH_CLAMP);
            else GL11.glDisable(GL32.GL_DEPTH_CLAMP);
            gl.restore();
        }
    }
}
