package org.kylebeep.legacyconnector.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;

/**
 * Terrain for a second view of the world that legacy code draws itself: the far end of a portal drawn inside the portal's stencil
 * (iChunUtil's world portals, used by Portal Gun), a mirror, a camera screen. Such code calls the chunk passes of a world renderer of its
 * own (a 1.12 {@code RenderGlobal} subclass: {@code setupTerrain}, then {@code renderBlockLayer} per layer; 1.7.10's {@code sortAndRender})
 * after loading its own camera into the GL matrices. The chunks belong to the modern level renderer, so each pass draws that layer's
 * sections with the legacy camera: the model-view and projection the legacy code holds now, seen from the view entity's position.
 *
 * <p>Inside the frame only sections the frame's own camera found visible are drawn (the vanilla and Sodium visibility lists), so a view facing away
 * from the player can lack terrain outside the player's view; before or after it a view picks its own ({@link #terrainFor}). The game's own world
 * renderer instance draws here as well when a mod asks it for a pass outside the frame's world: an {@code EntityRenderer} of the mod's own draws
 * its view (a scope, a camera) with {@code Minecraft.renderGlobal}. While the game draws its own world ({@link #gameDraws}) that
 * instance draws nothing, because the modern renderer has drawn the passes already.
 */
public final class SecondWorldView {
    /** Block layers in 1.12's order ({@code BlockRenderLayer}): solid, cutout mipped, cutout, translucent. */
    public static final int SOLID = 0, CUTOUT_MIPPED = 1, CUTOUT = 2, TRANSLUCENT = 3;

    private static boolean drawing;
    /** How many of the game's own world renders are running (a hook that calls the legacy passes at their place counts too). */
    private static int gameWorld;

    /** Runs {@code world}, in which the modern renderer draws the passes of the world itself ({@link #gameDraws}). */
    public static void inGameWorld(Runnable world) {
        gameWorld++;
        try {
            world.run();
        } finally {
            gameWorld--;
        }
    }

    /**
     * Whether a pass asked of the game's own world renderer now is one the modern renderer draws itself: the frame's world, a whole second view, or the
     * frame a mod's copy of {@code updateCameraAndRender} draws into the window before the modern one.
     */
    public static boolean gameDraws() {
        return gameWorld > 0 || wholeView || drawing || (org.kylebeep.legacyconnector.v1_12_2.client.RendererOverrides1122.beforeFrame()
                || org.kylebeep.legacyconnector.v1_7_10.client.LegacyRendererOverrides.beforeFrame())
                && org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER_BINDING) == Minecraft.getInstance().getMainRenderTarget().frameBufferId;
    }

    /** The sections a view before or after the frame draws ({@link #terrainFor}). */
    public static final class Terrain {
        private final java.util.List<net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection> sections;

        private Terrain(java.util.List<net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection> sections) {
            this.sections = sections;
        }
    }

    private static long frames;

    /** Counts the frame's worlds: what a view chose before the last one is no longer what is visible. */
    public static long frames() {
        return frames;
    }

    /**
     * 1.12.2's {@code setupTerrain} for a view outside the frame's world: the compiled sections {@code camera} sees under the legacy matrices, within the
     * render distance, the changed ones rebuilt. Null inside the frame (its lists are still in use there), or with nothing to draw with: the
     * layers then show what the last frame saw, as they did when no {@code setupTerrain} was called.
     */
    public static Terrain terrainFor(Entity camera, double partialTicks) {
        if (!RenderSystem.isOnRenderThread() || gameDraws() || camera == null) return null;
        Minecraft mc = Minecraft.getInstance();
        var lr = mc.levelRenderer;
        if (mc.level == null || lr == null || lr.viewArea == null || camera.level() != mc.level) return null;
        Matrix4f modelView = new Matrix4f(), projection = new Matrix4f();
        if (!org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.legacyViewMatrices(modelView, projection)) return null;
        double x = Mth.lerp(partialTicks, camera.xOld, camera.getX());
        double y = Mth.lerp(partialTicks, camera.yOld, camera.getY());
        double z = Mth.lerp(partialTicks, camera.zOld, camera.getZ());
        var frustum = new net.minecraft.client.renderer.culling.Frustum(modelView, projection);
        frustum.prepare(x, y, z);
        var eyes = new net.minecraft.world.phys.Vec3(x, y + camera.getEyeHeight(), z);
        if (org.kylebeep.legacyconnector.compat.SodiumSecondView.renders()) {
            // its lists stay until the next frame, which searches again from the player's camera
            Runnable next = org.kylebeep.legacyconnector.compat.SodiumSecondView.begin(new LegacyViewCamera(camera, (float) partialTicks, eyes.x, eyes.y, eyes.z), frustum);
            if (next != null) next.run();
            return null;
        }
        var frame = new java.util.ArrayList<>(lr.visibleSections);
        try {
            visibleFrom(lr, frustum, eyes, mc.options.getEffectiveRenderDistance() * 16.0);
            return new Terrain(new java.util.ArrayList<>(lr.visibleSections));
        } finally {
            lr.visibleSections.clear();
            lr.visibleSections.addAll(frame);
        }
    }

    /** {@link #drawLayer(int, Entity, double)} with the sections {@link #terrainFor} chose; null: those of the frame. */
    public static int drawLayer(int layer, Entity camera, double partialTicks, Terrain terrain) {
        var lr = terrain == null ? null : Minecraft.getInstance().levelRenderer;
        if (lr == null || !RenderSystem.isOnRenderThread()) return drawLayer(layer, camera, partialTicks);
        var frame = new java.util.ArrayList<>(lr.visibleSections);
        lr.visibleSections.clear();
        lr.visibleSections.addAll(terrain.sections);
        try {
            return drawLayer(layer, camera, partialTicks);
        } finally {
            lr.visibleSections.clear();
            lr.visibleSections.addAll(frame);
        }
    }

    /** The world of the game's frame ({@code GameRenderer.renderLevel}). */
    public static void frameWorld(Runnable world) {
        frames++;
        inGameWorld(world);
    }
    private static boolean failureLogged;

    private SecondWorldView() {}

    /**
     * Draws one block layer of the client level as seen by {@code camera} (its position interpolated by {@code partialTicks}) under the
     * legacy matrices. Returns the number of layers drawn (0 when there is nothing to draw with: no level, another world, no legacy frame).
     */
    public static int drawLayer(int layer, Entity camera, double partialTicks) {
        if (!RenderSystem.isOnRenderThread() || drawing || camera == null) return 0;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.levelRenderer == null || camera.level() != mc.level) return 0;
        RenderType type = switch (layer) {
            case SOLID -> RenderType.solid();
            case CUTOUT_MIPPED -> RenderType.cutoutMipped();
            case CUTOUT -> RenderType.cutout();
            case TRANSLUCENT -> RenderType.translucent();
            default -> null;
        };
        if (type == null) return 0;
        // what the legacy code drew before this pass (the stencil mask of the portal) reaches the target first
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.flushPending();
        Matrix4f modelView = new Matrix4f(), projection = new Matrix4f();
        if (!org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.legacyViewMatrices(modelView, projection)) return 0;
        double x = Mth.lerp(partialTicks, camera.xOld, camera.getX());
        double y = Mth.lerp(partialTicks, camera.yOld, camera.getY());
        double z = Mth.lerp(partialTicks, camera.zOld, camera.getZ());
        drawing = true;
        try {
            // the chunks have the fog the legacy code set up for its view, as GL gave it to every draw
            org.kylebeep.legacyconnector.v1_7_10.client.LegacyFog.under(() -> mc.levelRenderer.renderSectionLayer(type, x, y, z, modelView, projection));
            return 1;
        } catch (RuntimeException e) {
            if (!failureLogged) {
                failureLogged = true;
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/SecondView").warn("A legacy second world view could not draw its terrain", e);
            }
            return 0;
        } finally {
            drawing = false;
        }
    }

    /**
     * The block entities around {@code camera} under the legacy matrices and fog, drawn by the game's own renderers, for a view the legacy code draws itself.
     * {@code drawnByMod} names those the caller draws with the mods' renderers.
     */
    public static void drawBlockEntities(Entity camera, double partialTicks, java.util.function.Predicate<net.minecraft.world.level.block.entity.BlockEntity> drawnByMod) {
        if (!RenderSystem.isOnRenderThread() || drawing || camera == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || camera.level() != mc.level) return;
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.flushPending();
        Matrix4f modelView = new Matrix4f(), projection = new Matrix4f();
        if (!org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.legacyViewMatrices(modelView, projection)) return;
        double x = Mth.lerp(partialTicks, camera.xOld, camera.getX());
        double y = Mth.lerp(partialTicks, camera.yOld, camera.getY());
        double z = Mth.lerp(partialTicks, camera.zOld, camera.getZ());
        var frustum = new net.minecraft.client.renderer.culling.Frustum(modelView, projection);
        frustum.prepare(x, y, z);
        var dispatcher = mc.getBlockEntityRenderDispatcher();
        var seen = new java.util.ArrayList<net.minecraft.world.level.block.entity.BlockEntity>();
        int cx = Mth.floor(x) >> 4, cz = Mth.floor(z) >> 4, reach = mc.options.getEffectiveRenderDistance();
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                var chunk = mc.level.getChunkSource().getChunk(cx + dx, cz + dz, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false);
                if (chunk == null) continue;
                for (var be : chunk.getBlockEntities().values()) {
                    if (be.isRemoved() || drawnByMod.test(be) || dispatcher.getRenderer(be) == null) continue;
                    if (net.neoforged.neoforge.client.ClientHooks.isBlockEntityRendererVisible(dispatcher, be, frustum)) seen.add(be);
                }
            }
        }
        if (seen.isEmpty()) return;
        var buffers = mc.renderBuffers().bufferSource();
        Matrix4f savedProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        var savedSorting = RenderSystem.getVertexSorting();
        float[] colour = RenderSystem.getShaderColor().clone();
        var savedCamera = dispatcher.camera;
        var savedView = viewCamera;
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix().set(modelView);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(projection, com.mojang.blaze3d.vertex.VertexSorting.DISTANCE_TO_ORIGIN);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        com.mojang.blaze3d.platform.Lighting.setupLevel();
        drawing = true;
        viewCamera = new LegacyViewCamera(camera, (float) partialTicks, x, y + camera.getEyeHeight(), z);
        dispatcher.camera = viewCamera; // what their range is measured from
        try {
            org.kylebeep.legacyconnector.v1_7_10.client.LegacyFog.under(() -> {
                var pose = new com.mojang.blaze3d.vertex.PoseStack();
                for (var be : seen) {
                    var at = be.getBlockPos();
                    pose.pushPose();
                    pose.translate(at.getX() - x, at.getY() - y, at.getZ() - z);
                    dispatcher.render(be, (float) partialTicks, pose, buffers);
                    pose.popPose();
                }
                buffers.endBatch();
            });
        } catch (RuntimeException e) {
            if (!failureLogged) {
                failureLogged = true;
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/SecondView").warn("A legacy second world view could not draw its block entities", e);
            }
        } finally {
            drawing = false;
            viewCamera = savedView;
            dispatcher.camera = savedCamera;
            stack.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(savedProjection, savedSorting);
            RenderSystem.setShaderColor(colour[0], colour[1], colour[2], colour[3]);
        }
    }

    private static java.lang.reflect.Method weather;

    /**
     * The game's rain and snow around {@code camera} under the legacy matrices and fog, for a view the legacy code draws itself (1.12.2's
     * {@code EntityRenderer.renderRainSnow}). A dimension's own weather renderer draws in its place, as Forge asked it first.
     */
    public static void drawWeather(Entity camera, float partialTicks) {
        if (!RenderSystem.isOnRenderThread() || drawing || camera == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.levelRenderer == null || camera.level() != mc.level) return;
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.flushPending();
        for (int state : new int[] {0x0B72, 3042, 0x0BE1, 2884, 2929}) { // what the weather changes: depth mask, blend, its factors, cull, depth test
            org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.mcc$beforeGlChange(state);
        }
        Matrix4f modelView = new Matrix4f(RenderSystem.getModelViewMatrix()), projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.legacyViewMatrices(modelView, projection);
        double x = Mth.lerp(partialTicks, camera.xOld, camera.getX());
        double y = Mth.lerp(partialTicks, camera.yOld, camera.getY());
        double z = Mth.lerp(partialTicks, camera.zOld, camera.getZ());
        Matrix4f savedProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        var savedSorting = RenderSystem.getVertexSorting();
        float[] colour = RenderSystem.getShaderColor().clone();
        boolean depthWrites = com.mojang.blaze3d.platform.GlStateManager.DEPTH.mask;
        var savedCamera = viewCamera;
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix().set(modelView);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(projection, savedSorting);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        drawing = true;
        // the legacy matrices look at the world from the entity's feet: a weather renderer of the dimension measures from there too
        viewCamera = new LegacyViewCamera(camera, partialTicks, x, y, z);
        try {
            if (weather == null) {
                var m = net.minecraft.client.renderer.LevelRenderer.class.getDeclaredMethod("renderSnowAndRain", net.minecraft.client.renderer.LightTexture.class,
                        float.class, double.class, double.class, double.class);
                m.setAccessible(true);
                weather = m;
            }
            org.kylebeep.legacyconnector.v1_7_10.client.LegacyFog.under(() -> {
                try {
                    weather.invoke(mc.levelRenderer, mc.gameRenderer.lightTexture(), partialTicks, x, y, z);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            });
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!failureLogged) {
                failureLogged = true;
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/SecondView").warn("A legacy second world view could not draw its weather", e);
            }
        } finally {
            drawing = false;
            viewCamera = savedCamera;
            stack.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(savedProjection, savedSorting);
            RenderSystem.depthMask(depthWrites); // the game's weather leaves it off, 1.12.2's did not touch it
            RenderSystem.setShaderColor(colour[0], colour[1], colour[2], colour[3]);
        }
    }

    // ------------------------------------------------------------------ a whole second view: renderWorld

    /** Whether a whole second view is being drawn (the level renderer then keeps its own view area and visibility, and skips its own compile pass). */
    private static boolean wholeView;

    public static boolean drawingWholeView() {
        return wholeView;
    }

    /** Sets {@link #drawingWholeView} for a level render nested in the frame ({@link NestedLevelRender}); answers what it was. */
    static boolean wholeView(boolean on) {
        boolean was = wholeView;
        wholeView = on;
        return was;
    }

    /** The camera of the whole second view being drawn, else null. */
    private static net.minecraft.client.Camera viewCamera;

    /**
     * The camera {@code GameRenderer.getMainCamera} answers with while a whole second view is drawn (null: the game's own). Code that draws the
     * level asks there where the frame is seen from: a shader pack's camera position and the centre of its shadow map come from it (Iris), and
     * with the main view's camera the view was lit as if it stood at the player.
     */
    public static net.minecraft.client.Camera viewCamera() {
        return viewCamera;
    }

    /**
     * The sections a legacy renderer chose for a second view itself (1.12's {@code renderInfos} as a mod filled it: SecurityCraft's camera
     * feeds search the chunks around the camera with their own render chunks). {@link #collect} adds the game's sections to draw to
     * {@code game} and the mod's own sections outside the game's grid to {@code own}; it returns false when the mod chose nothing, and the
     * view then picks its sections itself.
     */
    public interface ModView {
        boolean collect(net.minecraft.world.phys.Vec3 camera, net.minecraft.client.renderer.culling.Frustum frustum,
                java.util.List<net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection> game, java.util.List<DetachedSection> own);
    }

    /** Hears every section the game marks dirty (a block changed): legacy renderers that keep render chunks of their own mark theirs. */
    public interface SectionDirtyListener {
        void sectionDirty(int sectionX, int sectionY, int sectionZ, boolean immediate);
    }

    private static final java.util.List<SectionDirtyListener> DIRTY_LISTENERS = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void addSectionDirtyListener(SectionDirtyListener listener) {
        if (!DIRTY_LISTENERS.contains(listener)) DIRTY_LISTENERS.add(listener);
    }

    /** How many dirty sections reached {@link #sectionDirty}: [0] from the vanilla level renderer, [1] from Sodium's (diagnostics). */
    private static final long[] DIRTY_CALLS = new long[2];

    /** Dirty sections heard so far: from the vanilla level renderer, then from Sodium's renderer. */
    public static long[] sectionDirtyCalls() {
        return DIRTY_CALLS.clone();
    }

    /** Called when the game marks a section dirty ({@code LevelRenderer.setSectionDirty}). */
    public static void sectionDirty(int sectionX, int sectionY, int sectionZ, boolean immediate) {
        sectionDirty(sectionX, sectionY, sectionZ, immediate, false);
    }

    /**
     * Called when a section is marked dirty: by the level renderer, or ({@code fromSodium}) by Sodium's renderer, which replaces the level
     * renderer's dirty-marking methods (compat/SodiumSectionDirtyMixin). A section may be heard from both; marking twice is harmless.
     */
    public static void sectionDirty(int sectionX, int sectionY, int sectionZ, boolean immediate, boolean fromSodium) {
        DIRTY_CALLS[fromSodium ? 1 : 0]++;
        if (DIRTY_LISTENERS.isEmpty()) return;
        for (SectionDirtyListener l : DIRTY_LISTENERS) {
            try {
                l.sectionDirty(sectionX, sectionY, sectionZ, immediate);
            } catch (RuntimeException e) {
                if (!failureLogged) {
                    failureLogged = true;
                    org.slf4j.LoggerFactory.getLogger("LegacyConnector/SecondView").warn("A legacy renderer failed to hear a changed section", e);
                }
            }
        }
    }

    /**
     * Draws the client level as seen from {@code camera} into {@code target}, as legacy {@code EntityRenderer.renderWorld} drew it into the
     * bound framebuffer (a camera monitor, a mirror, a portal texture). The view uses the game's field of view and render distance and the
     * sections the level renderer has compiled: those in the view's frustum within the render distance, nearest first. Nothing of the main
     * view changes: its camera, cull frustum, visible sections, translucency sort position, projection, fog and target are restored after,
     * the view area does not move and no section is marked dirty. Sections this view shows that were already dirty are rebuilt as the main
     * view rebuilds its own (1.12 updated the chunks of the view it drew), so a change only this view looks at shows up in it; the main
     * view's own compile pass is skipped for the frame. One call draws one frame; how often is the
     * caller's choice. Returns false when nothing was drawn (no level, another world, or already inside a second view).
     */
    public static boolean renderWorld(Entity camera, float partialTick, com.mojang.blaze3d.pipeline.RenderTarget target) {
        return renderWorld(camera, partialTick, target, null);
    }

    /**
     * {@link #renderWorld(Entity, float, com.mojang.blaze3d.pipeline.RenderTarget)} with the sections a legacy renderer chose ({@code modView};
     * null: the view picks them). The game's sections the mod chose are drawn by the game's renderer (dirty ones rebuilt as above); the mod's
     * own sections outside the game's grid are compiled when dirty, within the frame's compile budget, and drawn after the level, block
     * layers and their block entities in the game's order.
     */
    public static boolean renderWorld(Entity camera, float partialTick, com.mojang.blaze3d.pipeline.RenderTarget target, ModView modView) {
        if (!RenderSystem.isOnRenderThread() || drawing || wholeView || camera == null || target == null) return false;
        Minecraft mc = Minecraft.getInstance();
        var lr = mc.levelRenderer;
        if (mc.level == null || lr == null || lr.viewArea == null || camera.level() != mc.level) return false;
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.flushPending();

        var view = new net.minecraft.client.Camera();
        // a new camera's eye height starts at 0 and only eases toward the entity's in Camera.tick: the view stands at the entity's eyes,
        // as 1.12's renderWorld put it (posY + getEyeHeight)
        view.eyeHeight = camera.getEyeHeight();
        view.eyeHeightOld = view.eyeHeight;
        view.setup(mc.level, camera, false, false, partialTick);
        double fov = mc.options.fov().get().intValue();
        float far = mc.options.getEffectiveRenderDistance() * 16.0F;
        Matrix4f projection = new Matrix4f().setPerspective((float) Math.toRadians(fov),
                (float) target.width / (float) Math.max(1, target.height), 0.05F, far * 4.0F);
        Matrix4f rotation = new Matrix4f().rotation(view.rotation().conjugate(new org.joml.Quaternionf()));
        var position = view.getPosition();

        // what the main view holds now
        var savedTarget = mc.getMainRenderTarget();
        var savedFrustum = lr.cullingFrustum;
        var savedSections = new java.util.ArrayList<>(lr.visibleSections);
        double tx = lr.xTransparentOld, ty = lr.yTransparentOld, tz = lr.zTransparentOld;
        Matrix4f savedProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        var savedSorting = RenderSystem.getVertexSorting();
        float fogStart = RenderSystem.getShaderFogStart(), fogEnd = RenderSystem.getShaderFogEnd();
        float[] fogColor = RenderSystem.getShaderFogColor().clone();
        var fogShape = RenderSystem.getShaderFogShape();
        // the level ends with depth writes off under a shader pack; a clear of a depth buffer does nothing then, and the next frame's shadow map
        // kept this view's
        boolean depthWrites = org.lwjgl.opengl.GL11.glGetBoolean(org.lwjgl.opengl.GL11.GL_DEPTH_WRITEMASK);
        // renderLevel prepares the block entity and entity dispatchers with this view's camera; anything drawn before the next frame reads them
        var beDispatcher = mc.getBlockEntityRenderDispatcher();
        var entityDispatcher = mc.getEntityRenderDispatcher();
        var savedBeCamera = beDispatcher.camera;
        var savedEntityCamera = entityDispatcher.camera;
        var savedOrientation = entityDispatcher.cameraOrientation() == null ? null : new org.joml.Quaternionf(entityDispatcher.cameraOrientation());

        // entities and block entities draw with RenderSystem's model-view and texture matrices (the terrain gets its matrices passed): the
        // game renders the level with both at identity, while a mod calling from its own drawing may have left anything there
        var modelView = RenderSystem.getModelViewStack();
        String entry = "modelViewIdentity " + isIdentity(modelView) + " textureIdentity " + isIdentity(RenderSystem.getTextureMatrix());
        Matrix4f savedTexture = new Matrix4f(RenderSystem.getTextureMatrix());
        modelView.pushMatrix();
        modelView.identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.resetTextureMatrix();

        Runnable sodiumRestore = null;
        // a view drawn inside the frame's own level: Iris forgets the pipeline of the level that runs when any level ends
        Runnable irisLevel = org.kylebeep.legacyconnector.compat.IrisState.keepLevelRender(lr);
        wholeView = true;
        viewCamera = view;
        try {
            mc.mainRenderTarget = target;
            target.bindWrite(true);
            RenderSystem.setProjectionMatrix(projection, com.mojang.blaze3d.vertex.VertexSorting.DISTANCE_TO_ORIGIN);
            lr.prepareCullFrustum(position, rotation, projection);
            java.util.List<DetachedSection> own = new java.util.ArrayList<>();
            var chosen = new java.util.ArrayList<net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection>();
            if (modView != null && modView.collect(position, lr.cullingFrustum, chosen, own)) adopt(lr, chosen, position);
            else visibleFrom(lr, lr.cullingFrustum, position, far);
            DetachedSection.compileDirty(own, position);
            // compiled for the mod's own search, but the ones Sodium has are drawn by it: a second time here they covered a shader pack's light
            own.removeIf(DetachedSection::drawnBySodium);
            // Sodium draws from its own section lists, which the skipped setupRender would have built: build them for this camera
            sodiumRestore = org.kylebeep.legacyconnector.compat.SodiumSecondView.begin(view, lr.cullingFrustum);
            // the main view's translucent sections keep their sort: the view seems to stand where they were sorted from
            lr.xTransparentOld = position.x;
            lr.yTransparentOld = position.y;
            lr.zTransparentOld = position.z;
            PROBE.setLength(0);
            probeFirst = null;
            probeRotation = probing ? rotation : null;
            probeProjection = projection;
            probeCamera = position;
            org.kylebeep.legacyconnector.compat.IrisState.newFrame();
            try {
                lr.renderLevel(fixedDelta(partialTick), false, view, mc.gameRenderer, mc.gameRenderer.lightTexture(), rotation, projection);
            } finally {
                probeRotation = null;
            }
            if (probing) lastFrame = frameReport(lr, view) + " entry " + entry + " after drawBuffer "
                    + (org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER_BINDING) == target.frameBufferId)
                    + " projection " + RenderSystem.getProjectionMatrix().equals(projection, 1.0E-5F)
                    + " modelViewIdentity " + isIdentity(RenderSystem.getModelViewMatrix())
                    + " camera " + position + " yaw " + view.getYRot() + " pitch " + view.getXRot()
                    + " entity " + camera.position() + " eye " + camera.getEyeHeight() + firstOnScreen(lr, position, rotation, projection, target) + " probe" + PROBE;
            if (!own.isEmpty()) {
                var frustum = lr.cullingFrustum;
                DetachedSection.drawLayer(own, RenderType.solid(), position, frustum, rotation, projection);
                DetachedSection.drawLayer(own, RenderType.cutoutMipped(), position, frustum, rotation, projection);
                DetachedSection.drawLayer(own, RenderType.cutout(), position, frustum, rotation, projection);
                DetachedSection.drawBlockEntities(own, position, frustum, rotation, partialTick);
                DetachedSection.drawLayer(own, RenderType.translucent(), position, frustum, rotation, projection);
            }
            return true;
        } catch (RuntimeException e) {
            if (!failureLogged) {
                failureLogged = true;
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/SecondView").warn("A legacy second world view could not be drawn", e);
            }
            return false;
        } finally {
            // first: whatever fails below, the player's own view must not stay at this camera
            wholeView = false;
            viewCamera = null;
            irisLevel.run();
            if (sodiumRestore != null) sodiumRestore.run();
            org.kylebeep.legacyconnector.compat.IrisState.newFrame();
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setTextureMatrix(savedTexture);
            mc.mainRenderTarget = savedTarget;
            lr.cullingFrustum = savedFrustum;
            lr.visibleSections.clear();
            lr.visibleSections.addAll(savedSections);
            lr.xTransparentOld = tx;
            lr.yTransparentOld = ty;
            lr.zTransparentOld = tz;
            RenderSystem.setProjectionMatrix(savedProjection, savedSorting);
            RenderSystem.setShaderFogStart(fogStart);
            RenderSystem.setShaderFogEnd(fogEnd);
            RenderSystem.setShaderFogColor(fogColor[0], fogColor[1], fogColor[2], fogColor[3]);
            RenderSystem.setShaderFogShape(fogShape);
            RenderSystem.depthMask(depthWrites);
            beDispatcher.camera = savedBeCamera;
            entityDispatcher.camera = savedEntityCamera;
            if (savedOrientation != null) entityDispatcher.overrideCameraOrientation(savedOrientation);
            target.bindWrite(true);
        }
    }

    /**
     * Diagnostics of whole second views for client scenarios ({@link #lastFrameReport}): off by default (the report reads the depth buffer back,
     * which stalls the frame); {@code -Dlegacyconnector.secondViewProbe=true} or {@link #setProbing} turns it on.
     */
    private static boolean probing = org.kylebeep.legacyconnector.core.flags.Flags.SECOND_VIEW_PROBE.on();

    public static void setProbing(boolean on) {
        probing = on;
    }

    /** Where the first block entity of the frame's sections (or, under a renderer with its own lists, the first one drawn) falls on screen (normalized device coordinates of its center). */
    private static String firstOnScreen(net.minecraft.client.renderer.LevelRenderer lr, net.minecraft.world.phys.Vec3 position, Matrix4f rotation,
            Matrix4f projection, com.mojang.blaze3d.pipeline.RenderTarget target) {
        net.minecraft.core.BlockPos p = null;
        for (var section : lr.visibleSections) {
            var bes = section.getCompiled().getRenderableBlockEntities();
            if (!bes.isEmpty()) {
                p = bes.get(0).getBlockPos();
                break;
            }
        }
        if (p == null) p = probeFirst; // a renderer with its own section lists (Sodium) leaves the level's visible list empty
        if (p == null) return " firstNdc none";
        var v = new org.joml.Vector4f((float) (p.getX() + 0.5 - position.x), (float) (p.getY() + 0.5 - position.y),
                (float) (p.getZ() + 0.5 - position.z), 1.0F);
        new Matrix4f(projection).mul(rotation).transform(v);
        float nx = v.x / v.w, ny = v.y / v.w, nz = v.z / v.w;
        double dx = p.getX() + 0.5 - position.x, dy = p.getY() + 0.5 - position.y, dz = p.getZ() + 0.5 - position.z;
        String depth = " depthAtPixel offscreen";
        int px = (int) ((nx * 0.5F + 0.5F) * target.width), py = (int) ((ny * 0.5F + 0.5F) * target.height);
        if (v.w > 0 && px >= 0 && py >= 0 && px < target.width && py < target.height) {
            // the target is still bound: the depth buffer at the block entity's pixel against its own depth (window space)
            float[] d = new float[1];
            org.lwjgl.opengl.GL11.glReadPixels(px, py, 1, 1, org.lwjgl.opengl.GL11.GL_DEPTH_COMPONENT, org.lwjgl.opengl.GL11.GL_FLOAT, d);
            depth = String.format(java.util.Locale.ROOT, " pixel %d %d depthAtPixel %.6f ownDepth %.6f", px, py, d[0], nz * 0.5F + 0.5F);
        }
        return String.format(java.util.Locale.ROOT, " firstNdc %.2f %.2f %.2f w %.2f distance %.2f direction %.2f %.2f %.2f", nx, ny, nz, v.w,
                Math.sqrt(dx * dx + dy * dy + dz * dz), dx, dy, dz) + depth;
    }

    private static boolean isIdentity(Matrix4f m) {
        return (m.properties() & Matrix4f.PROPERTY_IDENTITY) != 0 || m.equals(new Matrix4f(), 1.0E-6F);
    }

    // diagnostics of the frame being drawn: the matrices its batches and block entities were drawn with
    private static Matrix4f probeRotation, probeProjection;
    private static net.minecraft.world.phys.Vec3 probeCamera = net.minecraft.world.phys.Vec3.ZERO;
    private static net.minecraft.core.BlockPos probeFirst;
    private static final StringBuilder PROBE = new StringBuilder();

    /** A batch of the frame is being drawn: are RenderSystem's matrices the frame's? (Diagnostics; called only during a whole view.) */
    public static void probeFlush(RenderType type) {
        if (probeRotation == null || PROBE.length() > 900) return;
        boolean mv = RenderSystem.getModelViewMatrix().equals(probeRotation, 1.0E-4F);
        boolean pr = RenderSystem.getProjectionMatrix().equals(probeProjection, 1.0E-4F);
        if (mv && pr) return;
        PROBE.append(" flush ").append(type).append(" modelView ").append(mv ? "frame" : RenderSystem.getModelViewMatrix().toString(new java.text.DecimalFormat("0.##")))
                .append(" projection ").append(pr ? "frame" : "other");
    }

    /** A block entity of the frame is drawn with this pose (before its translation): diagnostics. */
    public static void probeBlockEntity(net.minecraft.world.level.block.entity.BlockEntity be, com.mojang.blaze3d.vertex.PoseStack pose) {
        if (probeRotation == null) return;
        var p = be.getBlockPos();
        if (probeFirst == null) probeFirst = p.immutable(); // also when the batches' notes have filled the text
        if (PROBE.length() > 900) return;
        var m = pose.last().pose();
        // renderLevel translated the pose by (pos - camera position): the camera position it used, against this frame's camera
        PROBE.append(String.format(java.util.Locale.ROOT, " be %s translate %.3f %.3f %.3f usedCamera %.3f %.3f %.3f frameCamera %.3f %.3f %.3f rotation %.2f %.2f %.2f / %.2f %.2f %.2f / %.2f %.2f %.2f",
                p.toShortString(), m.m30(), m.m31(), m.m32(), p.getX() - m.m30(), p.getY() - m.m31(), p.getZ() - m.m32(),
                probeCamera.x, probeCamera.y, probeCamera.z, m.m00(), m.m01(), m.m02(), m.m10(), m.m11(), m.m12(), m.m20(), m.m21(), m.m22()))
                .append(" modelView ").append(RenderSystem.getModelViewMatrix().equals(probeRotation, 1.0E-4F) ? "frame" : "other");
    }

    /** What the last whole second view drew (diagnostics for client scenarios). */
    private static String lastFrame = "none";

    public static String lastFrameReport() {
        return lastFrame;
    }

    /** Sections drawn, their block entities, and how many of those pass the frame's frustum and the dispatcher's distance check. */
    private static String frameReport(net.minecraft.client.renderer.LevelRenderer lr, net.minecraft.client.Camera view) {
        int sections = lr.visibleSections.size(), bes = 0, inFrustum = 0, inRange = 0;
        var dispatcher = Minecraft.getInstance().getBlockEntityRenderDispatcher();
        StringBuilder names = new StringBuilder();
        for (var section : lr.visibleSections) {
            for (var be : section.getCompiled().getRenderableBlockEntities()) {
                bes++;
                if (net.neoforged.neoforge.client.ClientHooks.isBlockEntityRendererVisible(dispatcher, be, lr.cullingFrustum)) inFrustum++;
                var renderer = dispatcher.getRenderer(be);
                if (renderer != null && renderer.shouldRender(be, view.getPosition())) inRange++;
                if (names.length() < 120) names.append(' ').append(be.getBlockPos().toShortString());
            }
        }
        return "sections " + sections + " blockEntities " + bes + " inFrustum " + inFrustum + " inRange " + inRange
                + " dispatcherCamera " + (dispatcher.camera == view) + " at" + names;
    }

    /** The sections in the frustum within {@code range} blocks of the position, as the level's visible list ({@link #adopt}). */
    static void visibleFrom(net.minecraft.client.renderer.LevelRenderer lr, net.minecraft.client.renderer.culling.Frustum frustum,
            net.minecraft.world.phys.Vec3 position, double range) {
        var picked = new java.util.ArrayList<net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection>();
        double max = (range + 16.0) * (range + 16.0);
        for (var section : lr.viewArea.sections) {
            if (section == null) continue;
            var o = section.getOrigin();
            double dx = o.getX() + 8 - position.x, dy = o.getY() + 8 - position.y, dz = o.getZ() + 8 - position.z;
            if (dx * dx + dy * dy + dz * dz > max) continue;
            if (!frustum.isVisible(section.getBoundingBox())) continue;
            picked.add(section);
        }
        adopt(lr, picked, position);
    }

    /**
     * {@code sections}, nearest first, as the level's visible list: the compiled ones with blocks or block entities. A dirty section among
     * them (changed since it was compiled, e.g. a block placed where only this view looks) is rebuilt the way the main view rebuilds its own
     * (asynchronously; it keeps its old compiled state until the new one is uploaded), as 1.12's renderWorld updated the chunks of the view
     * it drew. Nothing is marked dirty here: the frame costs at most its own sections.
     */
    private static void adopt(net.minecraft.client.renderer.LevelRenderer lr,
            java.util.List<net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection> sections, net.minecraft.world.phys.Vec3 position) {
        var out = new java.util.ArrayList<net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection>();
        var rebuild = new java.util.ArrayList<net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection>();
        var light = Minecraft.getInstance().level.getLightEngine();
        var seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Object, Boolean>());
        for (var section : sections) {
            if (section == null || !seen.add(section)) continue;
            var o = section.getOrigin();
            // a section at the edge of the loaded chunks would cancel its rebuild and be dirty again, every frame
            if (section.isDirty() && light.lightOnInSection(net.minecraft.core.SectionPos.of(o)) && section.hasAllNeighbors()) rebuild.add(section);
            var compiled = section.getCompiled();
            if (compiled == net.minecraft.client.renderer.chunk.SectionRenderDispatcher.CompiledSection.UNCOMPILED) continue;
            if (compiled.hasNoRenderableLayers() && compiled.getRenderableBlockEntities().isEmpty()) continue;
            out.add(section);
        }
        if (!rebuild.isEmpty()) {
            var cache = new net.minecraft.client.renderer.chunk.RenderRegionCache();
            var dispatcher = lr.getSectionRenderDispatcher();
            for (var section : rebuild) {
                section.rebuildSectionAsync(dispatcher, cache);
                section.setNotDirty();
            }
        }
        out.sort(java.util.Comparator.comparingDouble(s -> s.getOrigin().distToCenterSqr(position)));
        lr.visibleSections.clear();
        lr.visibleSections.addAll(out);
    }

    /** The game's section at the block origin {@code (x, y, z)}, or null when that place is outside the game's section grid now. */
    public static net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection gameSectionAt(int x, int y, int z) {
        var mc = Minecraft.getInstance();
        var lr = mc == null ? null : mc.levelRenderer;
        if (lr == null || lr.viewArea == null) return null;
        var section = lr.viewArea.getRenderSectionAt(new net.minecraft.core.BlockPos(x, y, z));
        if (section == null) return null;
        var o = section.getOrigin();
        return o.getX() == x && o.getY() == y && o.getZ() == z ? section : null;
    }

    /**
     * The game's compiled section at the block origin {@code (x, y, z)}, or null: outside the grid, not compiled yet, or Sodium renders (the game's own
     * sections are then not compiled, and Sodium searches a second view's sections itself).
     */
    public static net.minecraft.client.renderer.chunk.SectionRenderDispatcher.CompiledSection gameCompiledAt(int x, int y, int z) {
        if (Minecraft.getInstance() == null || org.kylebeep.legacyconnector.compat.SodiumSecondView.renders()) return null;
        var section = gameSectionAt(x, y, z);
        var compiled = section == null ? null : section.getCompiled();
        return compiled == net.minecraft.client.renderer.chunk.SectionRenderDispatcher.CompiledSection.UNCOMPILED ? null : compiled;
    }

    /** A delta tracker at one partial tick (the frame of the caller). */
    private static net.minecraft.client.DeltaTracker fixedDelta(float partialTick) {
        return new net.minecraft.client.DeltaTracker() {
            @Override
            public float getGameTimeDeltaTicks() {
                return partialTick;
            }

            @Override
            public float getGameTimeDeltaPartialTick(boolean runsNormally) {
                return partialTick;
            }

            @Override
            public float getRealtimeDeltaTicks() {
                return partialTick;
            }
        };
    }
}
