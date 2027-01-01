package org.kylebeep.legacyconnector.v1_7_10.client;

import org.kylebeep.legacyconnector.core.client.PendingBatches;
import org.kylebeep.legacyconnector.core.flags.Flags;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.kylebeep.legacyconnector.compat.IrisState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Quaternionf;

/**
 * The "OpenGL state" legacy rendering code believes it is manipulating.
 *
 * <p>1.7.10 renderers drew with immediate-mode OpenGL: push a matrix, translate/rotate, bind a texture, set a color,
 * draw. Minecraft 1.21 renders with a core-profile pipeline where those calls do not exist. While a legacy
 * renderer runs, this context points at the modern target (a {@link GuiGraphics} for screens, or a
 * {@link PoseStack} plus {@link MultiBufferSource} for tile entity/item rendering) and the shim's GL11, texture
 * manager and model classes translate each legacy call into operations on it.</p>
 *
 * <p>The emulated state is per thread ({@link State}): the render thread draws while chunk-meshing threads capture legacy block
 * renderers into baked quads, and each sees only its own frames, colour, texture, enables, matrix modes and immediate-mode
 * vertices (the Tessellator is per thread too, {@code Tessellator.mcc$get$instance}). The render thread therefore never waits for a
 * chunk thread. Captures still run one at a time ({@link #CAPTURE_LOCK}): legacy block renderers were written for 1.7.10's single
 * chunk-rendering thread and keep scratch state in static fields of their own. Contexts nest (a TESR may render an item that uses
 * another renderer).</p>
 */
public final class RenderContext {
    /** The local player (client only; kept here so the common event bridge never links the LocalPlayer class). */
    public static net.minecraft.world.entity.Entity localPlayer() {
        return net.minecraft.client.Minecraft.getInstance().player;
    }

    /** {@code open}: the matrices this frame's legacy code pushed and has not popped yet (what the frame may still pop at its end). */
    record Frame(GuiGraphics gui, PoseStack pose, MultiBufferSource buffers, int light, int overlay, PoseStack.Pose base, boolean locked,
            int kind, boolean exactDepthState, int[] open, boolean isolated, DrawOrder order, Mark began) {
        Frame(GuiGraphics gui, PoseStack pose, MultiBufferSource buffers, int light, int overlay, PoseStack.Pose base, boolean locked, int kind) {
            this(gui, pose, buffers, light, overlay, base, locked, kind, false, new int[1], false);
        }
        Frame(GuiGraphics gui, PoseStack pose, MultiBufferSource buffers, int light, int overlay, PoseStack.Pose base, boolean locked, int kind, boolean exactDepthState,
                int[] open, boolean isolated) {
            this(gui, pose, buffers, light, overlay, base, locked, kind, exactDepthState, open, isolated, new DrawOrder(), mark());
        }
        Frame(GuiGraphics gui, PoseStack pose, MultiBufferSource buffers, int light, int overlay, PoseStack.Pose base, boolean locked, int kind, boolean exactDepthState) {
            this(gui, pose, buffers, light, overlay, base, locked, kind, exactDepthState, new int[1], false);
        }
    }

    /**
     * How drawing stood at one moment. Old mods' renderers put back what they change, except when they throw: 1.7.10 and 1.12.2 ended there, here the game goes
     * on, and whatever is drawn next would have the translation, matrices, texture and switches the renderer left. Used only where this layer catches the
     * error ({@link #back}, {@link #failed}); what a renderer that ends well leaves, and what a mod does after an error it catches itself, is the mod's.
     *
     * <p>Taken for every frame, so it only holds depths, references and the switches this class keeps anyway: nothing is asked of GL and nothing is copied.
     */
    public static final class Mark {
        private final double[][] tessellators = org.kylebeep.legacyconnector.core.client.SharedTessellators.now();
        private final Frame frame;
        private final int open, attribs, textures, switches;
        private final ResourceLocation texture;
        private final String sheet;
        private final Object list = DisplayLists.open();

        private Mark(State s) {
            frame = s.frames.peek();
            open = frame == null ? 0 : frame.open[0];
            attribs = s.attribs.size();
            textures = s.textureStack.size();
            switches = switches(s);
            texture = s.texture;
            sheet = s.sheet;
        }
    }

    private static final int TEXTURED = 1, BLEND = 2, OLD_DEPTH_TEST = 4, DEPTH_TEST = 8, DEPTH_WRITE = 16, LIGHTING = 32, ALPHA_TEST = 64, LIGHTMAP = 128,
            PLAIN_TEXTURE_MATRIX = 256, CULL_SHIFT = 9, COLOUR_MASK_SHIFT = 12;

    private static int switches(State s) {
        return (s.texture2d ? TEXTURED : 0) | (s.blend ? BLEND : 0) | (s.legacyDepthTest ? OLD_DEPTH_TEST : 0) | (s.depthTest ? DEPTH_TEST : 0)
                | (s.depthWrite ? DEPTH_WRITE : 0) | (s.lighting ? LIGHTING : 0) | (s.alphaTest ? ALPHA_TEST : 0) | (s.lightmap ? LIGHTMAP : 0)
                | (s.textureMatrix == null ? PLAIN_TEXTURE_MATRIX : 0) | saveCull() << CULL_SHIFT | (s.colorWrite & 15) << COLOUR_MASK_SHIFT;
    }

    /** How drawing stands now: to be taken before a renderer that may fail runs inside a frame others draw in too, for {@link #back}. */
    public static Mark mark() {
        return new Mark(st());
    }

    /** The renderer of the innermost frame failed: drawing stands again as it did when that frame began. Called where the failure is caught, before the frame ends. */
    public static void failed() {
        Frame f = st().frames.peek();
        if (f != null) back(f.began, f, 0);
    }

    /** A renderer failed: drawing stands again as it did at the mark. */
    public static void back(Mark was) {
        back(was, was.frame, was.open);
    }

    /** The factors and functions of blending, depth and alpha test, and the colour are not in the mark: they are again what the old game drew with. */
    private static void back(Mark was, Frame frame, int open) {
        DisplayLists.dropOpened(was.list); // first: what is switched below would go into that list
        org.kylebeep.legacyconnector.core.client.SharedTessellators.back(was.tessellators);
        State s = st();
        while (s.attribs.size() > was.attribs) popAttrib();
        while (s.textureStack.size() > was.textures) s.textureMatrix = unlessIdentity(s.textureStack.pop());
        int then = was.switches;
        if ((then & PLAIN_TEXTURE_MATRIX) != 0) s.textureMatrix = null;
        if (frame != null && s.frames.peek() == frame) {
            while (frame.open[0] > open && !frame.pose.clear() && frame.pose.last() != frame.base) {
                frame.pose.popPose();
                frame.open[0]--;
            }
        }
        s.matrixMode = 5888; // GL_MODELVIEW
        s.activeUnit = 0;
        int now = switches(s);
        // through GL as well, for what the renderer switched there itself; GL is left alone on other threads
        if (((now ^ then) & TEXTURED) != 0) enable(3553, (then & TEXTURED) != 0);
        s.texture2d = (then & TEXTURED) != 0;
        if (((now ^ then) & BLEND) != 0) enable(3042, (then & BLEND) != 0);
        setBlend((then & BLEND) != 0);
        setBlendFunc(770, 771);
        if (((now ^ then) & OLD_DEPTH_TEST) != 0) enable(2929, (then & OLD_DEPTH_TEST) != 0);
        s.legacyDepthTest = (then & OLD_DEPTH_TEST) != 0;
        s.depthTest = (then & DEPTH_TEST) != 0;
        if (s.depthFunc != 515) legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDepthFunc(515);
        if (((now ^ then) & DEPTH_WRITE) != 0) legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDepthMask((then & DEPTH_WRITE) != 0);
        setDepthWrite((then & DEPTH_WRITE) != 0);
        if (((now ^ then) & LIGHTING) != 0) enable(2896, (then & LIGHTING) != 0);
        s.lighting = (then & LIGHTING) != 0;
        if (((now ^ then) & ALPHA_TEST) != 0) enable(3008, (then & ALPHA_TEST) != 0);
        setAlphaTest((then & ALPHA_TEST) != 0);
        setAlphaFunc(516, 0.1F);
        int mask = then >> COLOUR_MASK_SHIFT & 15;
        if (s.colorWrite != mask) {
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glColorMask((mask & 1) != 0, (mask & 2) != 0, (mask & 4) != 0, (mask & 8) != 0);
        }
        restoreCull(then >> CULL_SHIFT & 7);
        s.lightmap = (then & LIGHTMAP) != 0;
        color(1, 1, 1, 1);
        if (was.texture != null && !was.texture.equals(s.texture)) bindTexture(was.texture);
        s.sheet = was.sheet;
    }

    /** For event handlers and coremod hooks: each that draws is one renderer, see {@link #back}. */
    private static final class ListenerDraws implements org.kylebeep.legacyconnector.core.event.ReflectiveEventBus.DrawGuard {
        /** Most of them draw nothing: outside every frame nothing is noted, and a failed one leaves the tessellators at rest. */
        @Override
        public Object before() {
            if (net.minecraft.client.Minecraft.getInstance() != null && !RenderSystem.isOnRenderThread()) return null;
            return active() || DisplayLists.recording() ? mark() : org.kylebeep.legacyconnector.core.client.SharedTessellators.AT_REST;
        }

        @Override
        public void failed(Object before) {
            if (before instanceof Mark mark) back(mark);
            else {
                DisplayLists.dropOpened(null);
                org.kylebeep.legacyconnector.core.client.SharedTessellators.back((double[][]) before);
            }
        }
    }

    /** From the client's start on, what a failed event handler left of its drawing is taken back. */
    public static void guardListeners() {
        org.kylebeep.legacyconnector.core.event.ReflectiveEventBus.drawGuard = new ListenerDraws();
    }

    /** Matrix state owned by the caller of a GUI frame, including a surrounding legacy projection. */
    private record GuiMatrices(int mode, org.joml.Matrix4f projection, java.util.List<org.joml.Matrix4f> projectionStack,
            org.joml.Matrix4f texture, java.util.List<org.joml.Matrix4f> textureStack, org.joml.Matrix4f basePose, org.joml.Matrix3f baseNormal) {}

    private static void beginMatrixScope(State s, PoseStack pose) {
        s.guiMatrices.push(new GuiMatrices(s.matrixMode, s.projection == null ? null : new org.joml.Matrix4f(s.projection),
                copyMatrices(s.projectionStack), s.textureMatrix == null ? null : new org.joml.Matrix4f(s.textureMatrix), copyMatrices(s.textureStack),
                new org.joml.Matrix4f(pose.last().pose()), new org.joml.Matrix3f(pose.last().normal())));
        pose.pushPose();
    }

    private static java.util.List<org.joml.Matrix4f> copyMatrices(Deque<org.joml.Matrix4f> stack) {
        return stack.stream().map(org.joml.Matrix4f::new).toList();
    }

    /** What a world context draws: objects (tile entities, entities, overlays), a sky, or particles (see {@link #geometryBuffer}). */
    public static final int KIND_WORLD = 0, KIND_SKY = 1, KIND_PARTICLES = 2;

    /** Swallows geometry that must not be drawn (overlays and glows in Iris's shadow pass). */
    private static final VertexConsumer DISCARD = new VertexConsumer() {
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

    private static final ResourceLocation UNKNOWN_TEXTURE = ResourceLocation.withDefaultNamespace("textures/misc/unknown_pack.png");
    private static final int GL_MODELVIEW = 5888, GL_PROJECTION = 5889, GL_TEXTURE = 5890;

    /** Everything a legacy renderer can change, for one thread. */
    static final class State {
        /** Whether the draw call in progress is in Iris's shadow pass: 0 not asked yet, 1 yes, 2 no (see line()). */
        byte shadowCache;
        VertexConsumer lineBuffer;
        boolean lineBufferDepth;
        float lineBufferWidth;
        boolean lineBufferAdditive;
        boolean lineBufferWrites;
        int lineBufferProgram;
        /** glLineWidth as the mod last set it, 0 if it set none. */
        float lineWidth;
        /** GL_LINE_STIPPLE with glLineStipple's factor and pattern, and the fragments counted along the running line (see LineStrip.stipple). */
        boolean lineStipple;
        int stippleFactor = 1, stipplePattern = 0xFFFF;
        final int[] stippleCount = new int[1];
        /** GL_COLOR_LOGIC_OP with glLogicOp's operation (GL_COPY): a text box's selection inverts what is behind it with it. */
        boolean logic;
        int logicOp = 5379;
        /** glPointSize, in window pixels (GL_POINTS draw as squares that wide, see LegacyVertices.Points). */
        float pointSize = 1.0F;
        final Deque<Frame> frames = new ArrayDeque<>();
        final Deque<GuiMatrices> guiMatrices = new ArrayDeque<>();
        Capture capture;
        /** The render type the draw being emitted went to, when {@link #holdable} (see GuiHold). */
        RenderType drawType;
        final Deque<float[]> itemBrightness = new ArrayDeque<>();
        /** The slot's own pose while an item renderer draws a flat slot icon, else null (see {@link #setFlatSlot}). */
        PoseStack.Pose flatSlot;
        /** The 1.4.7 sprite sheet path last bound by string (null when a texture was bound by location). */
        String sheet;
        /** 1.4.7: the sheet of the block being captured, which Forge had bound before its renderer ran (see {@link #setDefaultSheet}). */
        String defaultSheet;
        /**
         * Vertices still to be tagged as carrying atlas UVs after an atlas icon's UVs were read (see {@link #noteAtlasUv}). Tagged per vertex, not per
         * captured quad: the Tessellator emits a block's quads only at draw(), after all its faces read their icons.
         */
        int atlasUvLeft;
        /** glBegin/glEnd geometry (GL11's immediate mode). */
        final LegacyVertices immediate = new LegacyVertices();
        /** {@code glPolygonMode} of the front and the back faces: filled primitives, their edges (CustomOreGen's wireframes) or their corners. */
        int polygonFront = GL_FILL, polygonBack = GL_FILL;
        ResourceLocation texture = UNKNOWN_TEXTURE;
        float r = 1, g = 1, b = 1, a = 1;
        /** While a display list is baked: 1 until the list sets a colour itself, 2 after; 0 when none is. {@link #bakeColorDep}: it read the colour it was called with first. */
        int bakeColor;
        /** While a list is baked: something was turned towards the camera, which is another one at the next call. */
        boolean bakeFacing;
        /** While a list is baked: it set something of its own that no {@link BakeState} holds (see {@link #unkept}). */
        boolean bakeOwn;
        /** While a list is baked: 1 the caller's texture is bound, 2 the list bound one. */
        int bakeTexture;
        /** Whether something of the list being baked was drawn with the caller's texture. */
        boolean bakeTextureDep;
        boolean bakeColorDep;
        /** While a display list is baked: the light directions in the list's own space, and whether a colour was made for them ({@link LitTint}). */
        org.joml.Vector3f[] bakeLights;
        boolean bakeLit;
        /** While a list called under a projective texture is baked: the projection at its start, and whether a draw used another or none that can be moved. */
        LegacyFixedFunction.TexProj bakeProj;
        boolean bakeProjLost;
        /** Matrices pushed by legacy code outside any context (should be rare): count only, so pops stay balanced. */
        int strayPushes;
        boolean texture2d = true;
        boolean alphaTest = true;
        /** GL_FOG: sky geometry fogs by it, world geometry through LegacyFixedFunction (on: the frame's or the legacy code's own fog; off: none). */
        boolean fog = true;
        /**
         * GL_CULL_FACE as legacy code set it in this context, with glCullFace and glFrontFace: carried by the render types (see stated), of raw
         * geometry and of model boxes. Off when a
         * world context starts, as the emulation always drew legacy geometry from both sides; a hosted screen starts with it on; an item drawn by an item renderer or a block handler starts with
         * 1.7.10's value (LegacyItemRenderer.culls).
         */
        boolean cull;
        /** The old game had GL_CULL_FACE on where this context starts and legacy code has not set it since: see {@link #startCulled}. */
        boolean startCulled;
        /** Legacy code (or the renderer that called it) switched GL_CULL_FACE in this context; until then the old game's value, on, is what a query answers. */
        boolean cullSet;
        int cullFace = 1029; // GL_BACK
        int frontFace = 2305; // GL_CCW
        /** Set while what is drawn is a mirror image ({@link RenderContext#mirror}): frontFace is the other way round than the legacy code set it. */
        boolean mirrored;
        /** glShadeModel(GL_FLAT): every corner of a primitive takes its provoking vertex's colour (see quad). */
        boolean flat;
        /**
         * glShadeModel(GL_SMOOTH) was asked for. The original game had GL flat whenever a mod drew: RenderHelper.enableStandardItemLighting ends with
         * GL_FLAT, and what turns smooth on (terrain, water, a gradient) turns it off again. So the light is blended over a face only for a renderer
         * that asks. Colours are still blended unless flat is asked for ({@link #flat}).
         */
        boolean smooth;
        /** The corner (0-3) of the quads being emitted whose colour flat shading uses: the GL provoking vertex of the draw's primitive mode. */
        int provoking = 3;
        /** The provoking corner's colour while a quad is emitted with flat shading. */
        long flatColor;
        /**
         * The draw being emitted set a normal per face or vertex: GL lit each corner by its own normal and blended the light over the primitive
         * (GL_SMOOTH), or lit all of it as its provoking corner (GL_FLAT). One normal for all corners showed every triangle of a round model
         * as a facet of its own.
         */
        boolean cornerNormals;
        /** The corner whose normal lights the whole quad being emitted (flat shading), or null when each corner has its own light. */
        double[] litBy;
        int alphaFunc = 516; // Vanilla Minecraft enables GL_GREATER, 0.1 during client startup.
        float alphaRef = 0.1f;
        boolean blend;
        boolean depthTest = true;
        boolean additive;
        /** Additive with the source weighted by alpha (GL_SRC_ALPHA, GL_ONE) rather than GL_ONE, GL_ONE. */
        boolean additiveAlpha;
        boolean lighting = true;
        /** GL_RESCALE_NORMAL, and a glNormal shorter than one set while it is on (x, y, z, length 0..1), else null: see {@link #currentNormal}. */
        boolean rescaleNormal;
        /** A slot icon is being drawn in the world ({@link #guiItemInWorld}). */
        boolean guiItemInWorld;
        float[] shortNormal;
        /** GL_NORMALIZE. */
        boolean normalizeNormals;
        /** The last matrix a corner was lit under by {@link #placedLights}, kept for the next corner. */
        GlNormals glNormals;
        /** Legacy code set the GUI lights while drawing in the world (a slot icon on a block's face): {@link #oldLights} holds them. */
        boolean worldGuiLights;
        /** In a slot: the lights it is drawn with (see {@link #beginSlotItem}), else null. */
        SlotLight slotLight;
        /** The old lights as RenderHelper set them under a matrix of the item or screen being drawn; null: those of the item's slot, in the world the level's. */
        SlotLight.Lights oldLights;
        /** Legacy code switched GL lighting on or off in this screen; until then the flag says nothing (screens began with it off). */
        boolean guiLighting;
        int forcedLight = -1;
        /** The overlay (hurt red, flash white) of the living model being drawn in place of the frame's, or -1 ({@link #beginTint}). */
        int tintOverlay = -1;
        final ConstantMix constantMix = new ConstantMix();
        /** The emulated active texture unit, relative to GL_TEXTURE0. */
        int activeUnit;
        /** GL textures legacy code bound on units 1-31 (index = unit; 0 for none): what a bound legacy program's samplers read (see LegacyProgramDraw). */
        final int[] unitTextures = new int[32];
        /** GL_TEXTURE_2D on the lightmap unit: off, the lightmap was not applied and legacy geometry drew full bright. */
        boolean lightmap = true;
        boolean legacyDepthTest = true;
        int blendSrc = 770, blendDst = 771; // GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA
        int depthFunc = 515; // GL_LEQUAL
        boolean depthWrite = true;
        int colorWrite = 0xF; // r, g, b, a bits
        long quadCount, gameDraws;
        /** While the box of a list is found ({@link #measure}): it, and what takes corners back to the space the list was called in. */
        float[] box;
        org.joml.Matrix4f boxSpace;
        boolean boxLost;
        double[] bounds;
        boolean flatGuiQuad;
        /** Set while a quad the legacy code gave no normal is emitted (LegacyVertices). */
        boolean noOwnNormal;
        /** How long the current quad's normal is in a slot where the mod wrote its bytes itself; 1 for all others. */
        float normalLength = 1.0F;
        /** Set while a quad of a draw the legacy code gave a normal is emitted (LegacyVertices). */
        boolean ownNormal;
        /** Set while RenderBlocks draws a standard block's faces (see {@link Capture#smooth}). */
        boolean armorLayering, cullBeforeArmor;
        /** Set while legacy code draws on a player ({@link RenderContext#setOverSkin}). */
        boolean overSkin;
        /** The buffers of the glint pass over a piece of legacy armor ({@link #drawArmorGlint}), else null. */
        MultiBufferSource armorGlint;
        /** Set while a model is drawn whose layers are known to lie on each other ({@link #setLayersMatch}). */
        boolean layersMatch;
        final PartLayers.Watch layers = new PartLayers.Watch();
        final ArrayDeque<Attribs> attribs = new ArrayDeque<>();
        int matrixMode = GL_MODELVIEW;
        /** The emulated texture matrix applied to legacy texture coordinates; null is the identity. */
        org.joml.Matrix4f textureMatrix;
        /** A player skin of the modern square layout that legacy 64x32 model boxes are drawn with ({@link #bindModernSkin}). */
        ResourceLocation squareSkin;
        final Deque<org.joml.Matrix4f> textureStack = new ArrayDeque<>();
        /** Emulated glTexGen per texture coordinate S, T, R, Q (end-portal style effects): enabled, mode, object and eye planes. */
        final boolean[] texGenOn = new boolean[4];
        final int[] texGenMode = {0x2400, 0x2400, 0x2400, 0x2400};
        final float[][] texGenObjPlane = {{1, 0, 0, 0}, {0, 1, 0, 0}, {0, 0, 0, 0}, {0, 0, 0, 0}};
        final float[][] texGenEyePlane = {{1, 0, 0, 0}, {0, 1, 0, 0}, {0, 0, 0, 0}, {0, 0, 0, 0}};
        int texGenMask;
        boolean texGenSub;
        /** User clip planes (glClipPlane) in eye space, and which of GL_CLIP_PLANE0..5 are on; {@link #clip} is the render types' view of both. */
        final float[][] clipPlanes = new float[6][4];
        int clipMask;
        boolean colorSum, polygonStipple, fogCoord;
        float fogAt;
        final float[] secondary = new float[3];
        /** glPolygonStipple's rows from the bottom up, the left pixel in the highest bit; every pixel to begin with. */
        final int[] stippleRows = allOnes();
        LegacyFixedFunction.Clip clip;
        /** The projective texture coordinates of the quads being emitted, while geometryBuffer picks their type (see LegacyFixedFunction.TexProj). */
        LegacyFixedFunction.TexProj texProj;
        /** The legacy projection while legacy code has replaced the modern one; null while it has not. */
        org.joml.Matrix4f projection;
        final Deque<org.joml.Matrix4f> projectionStack = new ArrayDeque<>();
        org.joml.Matrix4f savedProjection;
        com.mojang.blaze3d.vertex.VertexSorting savedSorting;
        org.joml.Matrix4f savedModelView;
        PoseStack.Pose foldedPose;
        /** How far the folded base was moved to the old GUI depth ({@link LegacyGuiDepth}); taken back when the projection ends. */
        float guiDepthShift;
        /** The depth of {@link #foldedPose} when the projection began; NaN when the code had loaded the identity (see {@link LegacyGuiDepth#untouched}). */
        float foldedDepth = Float.NaN;
        /** The legacy code loaded the identity into the model-view before starting its own projection (a HUD that draws in normalised coordinates). */
        boolean modelIdentityPending;
        /** The identity the code loaded into the model-view under the modern projection, while the matrix it was loaded into is there; null without one. */
        LoadedIdentity loadedIdentity;
        /** Scratch for {@link #quad}: the corners with the texture matrix applied. */
        final double[][] uvScratch = {new double[8], new double[8], new double[8], new double[8]};
        final org.joml.Vector4f uv = new org.joml.Vector4f();
        final org.joml.Vector3f normal = new org.joml.Vector3f();
        /** Scratch for {@link #rotate} (PoseStack.mulPose does not keep it). */
        final Quaternionf rotation = new Quaternionf();
        /** Set while LegacyVertices emits a draw: the state is fixed for its quads, so their buffer is looked up once ({@link #drawBuffer}). */
        boolean inDraw;
        VertexConsumer drawBuffer;
        /** While a draw is emitted: the colour its corners without a colour of their own take ({@link #color(State, double[])}). */
        boolean drawColorSet;
        long drawColor;
        /** While a kept draw is emitted: the light current at the call, for corners without their own (-1 otherwise). */
        int drawLight = -1;
        /** The real GL state legacy code changed in this thread's outermost context, put back when it ends. */
        final LegacyGlState gl = new LegacyGlState();
        /** What may stay batched over a change of the depth mask. */
        final HeldBatch held = new HeldBatch();
        /** The buffer picked last for raw geometry takes texture coordinates though GL_TEXTURE_2D is off (see {@link #packItem}). */
        boolean whiteTextured;
        /** The type picked last carries its masks, and batches of it can be one ({@link HeldBatch}). */
        boolean carriesMasks;
        /** glBlendColor: all zero, as GL starts. */
        boolean blendConstantZero = true;
    }

    private static final ThreadLocal<State> STATE = ThreadLocal.withInitial(State::new);

    private record Cached(Thread thread, State state) {}

    private static volatile Cached cached;

    /**
     * This thread's state. The render thread asks for it several times per emulated GL call (a wireframe is thousands of calls per frame) and a
     * ThreadLocal lookup in a crowded thread map was the biggest single cost of drawing one: the last thread's state is kept beside it.
     */
    static State st() {
        Thread t = Thread.currentThread();
        Cached c = cached;
        if (c != null && c.thread == t) return c.state;
        State s = STATE.get();
        cached = new Cached(t, s);
        return s;
    }

    /**
     * Captures (chunk-meshing threads, and the render thread's own synchronous rebuilds) run one at a time, as legacy block renderers
     * did on 1.7.10's single chunk thread. Reentrant for nested frames on one thread.
     */
    /** {@code -Dlegacyconnector.itemLock=false} turns off the lock {@link #beginItem} forces (measurement A/B for #293). */
    private static final boolean ITEM_LOCK = !"false".equals(Flags.ITEM_LOCK.get());
    private static final boolean RENDER_LOCK =Flags.RENDER_LOCK.on();
    /** Chunk threads re-taking it back to back must not starve the frame, nor may the frame wait for all of them. */
    private static final CaptureTurns CAPTURE_LOCK = new CaptureTurns(RenderSystem::isOnRenderThread);
    /**
     * {@code -Dlegacyconnector.renderLock=true}: the render thread takes {@link #CAPTURE_LOCK} for every legacy render too, as
     * before the state was made per thread (a mod whose block renderer and tile/item renderer share static scratch state).
     */

    /** Geometry drawn while capturing: quads of {x, y, z, u, v, argb, light, own colour, own light} corners (flat) and their face normals. */
    public static final class Capture {
        /** Doubles per corner, corners per quad. */
        public static final int STRIDE = LegacyVertices.STRIDE, CORNERS = 4;
        private double[] corners = new double[STRIDE * CORNERS * 16];
        private float[] normals = new float[3 * 16];
        private int quads;
        /** The texture bound when each quad was drawn (null: the block atlas). */
        private ResourceLocation[] textures = new ResourceLocation[16];
        /** The 1.4.7 sprite sheet path bound when each quad was drawn (null: none; the quad's UVs are atlas UVs). */
        private String[] sheets = new String[16];
        /** Whether each quad was drawn by RenderBlocks' standard block (the faces 1.7.10 lit with smooth lighting; see {@link #smooth}). */
        private boolean[] smooth = new boolean[16];

        /**
         * Whether quad {@code q} came from {@code RenderBlocks.renderStandardBlock}, the only faces 1.7.10 lit with smooth lighting (ambient
         * occlusion). A face a renderer drew itself ({@code renderFaceYPos} and the like, or raw vertices) was lit flat, by the brightness it
         * set: Thaumcraft's warded glass drew its faces so, and under modern AO a wall of it showed each block as a shaded square.
         */
        public boolean smooth(int q) {
            return smooth[q];
        }

        public String sheet(int q) {
            return sheets[q];
        }

        /** The texture the renderer had bound when quad {@code q} was drawn. */
        public ResourceLocation texture(int q) {
            return textures[q];
        }

        public int size() {
            return quads;
        }

        public boolean isEmpty() {
            return quads == 0;
        }

        /** Component {@code k} of corner {@code i} of quad {@code q}. */
        public double get(int q, int i, int k) {
            return corners[(q * CORNERS + i) * STRIDE + k];
        }

        public float normal(int q, int k) {
            return normals[q * 3 + k];
        }

        /** Whether corner {@code i} of quad {@code q} carries its own colour. */
        public boolean ownColor(int q, int i) {
            return corners[(q * CORNERS + i) * STRIDE + 7] != 0.0D;
        }

        private int add() {
            if ((quads + 1) * STRIDE * CORNERS > corners.length) corners = java.util.Arrays.copyOf(corners, corners.length * 2);
            if ((quads + 1) * 3 > normals.length) normals = java.util.Arrays.copyOf(normals, normals.length * 2);
            if (quads + 1 > textures.length) {
                textures = java.util.Arrays.copyOf(textures, textures.length * 2);
                sheets = java.util.Arrays.copyOf(sheets, sheets.length * 2);
                smooth = java.util.Arrays.copyOf(smooth, smooth.length * 2);
            }
            return quads++;
        }
    }

    static State state() {
        return st();
    }

    /**
     * Draws the geometry batched so far into the render target bound now. A legacy renderer that draws into its own framebuffer and
     * then binds another one (1.12.2 Betweenlands' sky rift draws the Overworld sky into an offscreen target) must not have that
     * geometry land in the next target when the batch is drawn at the end of the frame.
     */
    public static void flushPending() {
        if (!RenderSystem.isOnRenderThread()) return;
        State s = st();
        if (s != null && s.frames != null && !s.frames.isEmpty()) flushBatch(s, "a program or target change");
    }

    private static Deque<Frame> frames() {
        return st().frames;
    }

    private RenderContext() {}

    /**
     * Takes the capture lock an item frame would take ({@link #beginItem}), before the caller locks a legacy renderer's own monitor. Every
     * thread takes the two in this order, capture lock first: a GUI item drawn inside another legacy frame already held the capture lock
     * and then waited for a ChromatiCraft rune handler's monitor that a chunk mesher held while waiting for the capture lock (the client
     * froze on the ChromatiCraft progress overlay). Returns whether it was taken; pass that to {@link #releaseItemLock}.
     */
    public static boolean holdItemLock() {
        return lockRender(ITEM_LOCK);
    }

    public static void releaseItemLock(boolean held) {
        if (held) CAPTURE_LOCK.unlock();
    }

    /** The chunk mesher's side of {@link #holdItemLock}: the capture lock before a handler's monitor. */
    public static void holdCaptureLock() {
        CAPTURE_LOCK.lock();
    }

    public static void releaseCaptureLock() {
        CAPTURE_LOCK.unlock();
    }

    private static boolean lockRender() {
        return lockRender(false);
    }

    private static boolean lockRender(boolean force) {
        if (!RENDER_LOCK && !force) return false;
        CAPTURE_LOCK.lock();
        return true;
    }

    public static void beginGui(GuiGraphics gui) {
        GuiHold.settle();
        boolean locked = lockRender();
        State s = st();
        if (s.frames.isEmpty()) legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator.mcc$get$instance().mcc$reset();
        // Isolate both the model-view pose and any surrounding legacy projection from this callback.
        beginMatrixScope(s, gui.pose());
        if (s.frames.isEmpty()) s.activeUnit = 0; // 1.7.10's renderer selected the default texture unit again every frame: a mod that left the lightmap unit active must not drop later binds (DragonAPI binds its GUI art by raw id)
        s.frames.push(new Frame(gui, gui.pose(), gui.bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, gui.pose().last(), locked,
                KIND_WORLD, false, new int[1], true));
        resetColor(s);
    }

    public static void beginWorld(PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        beginWorld(pose, buffers, light, overlay, KIND_WORLD);
    }

    /**
     * An item drawn by a legacy renderer: holds the capture lock even without {@code legacyconnector.renderLock}. Legacy item renderers and
     * block handlers share static state (CodeChickenLib's CCRenderState: colour, brightness, normals, the vertex buffer); a chunk
     * mesh thread capturing a handler at the same moment changed it under the item being drawn, so items turned white, black or dark
     * from one frame to the next (Thermal Expansion in slots, #293). The light the item is drawn with is also what
     * {@code OpenGlHelper.lastBrightnessX/Y} holds for the draw, nested in another legacy frame or not, and is restored afterwards.
     */
    /** An item renderer is drawing a flat (not block-like) slot icon, lit from the front; {@code front} is the slot's pose, null to end. */
    static void setFlatSlot(PoseStack.Pose front) {
        st().flatSlot = front;
    }

    public static void beginItem(PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        GuiHold.settle();
        float[] saved = {legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.lastBrightnessX,
                legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.lastBrightnessY};
        boolean locked = lockRender(ITEM_LOCK);
        State s = st();
        if (s.frames.isEmpty()) legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator.mcc$get$instance().mcc$reset();
        legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.lastBrightnessX = light & 0xFFFF;
        legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.lastBrightnessY = (light >>> 16) & 0xFFFF;
        s.itemBrightness.push(saved);
        boolean isolated = !s.guiMatrices.isEmpty();
        if (isolated) beginMatrixScope(s, pose);
        if (s.frames.isEmpty()) s.activeUnit = 0; // 1.7.10's renderer selected the default texture unit again every frame: a mod that left the lightmap unit active must not drop later binds (DragonAPI binds its GUI art by raw id)
        s.frames.push(new Frame(null, pose, plain(buffers), light, overlay, pose.last(), locked, KIND_WORLD, false, new int[1], isolated));
        resetColor(s);
    }

    /** Ends {@link #beginItem}. */
    public static void endItem() {
        State s = st();
        float[] saved = s.itemBrightness.isEmpty() ? null : s.itemBrightness.pop();
        try {
            end();
        } finally {
            if (saved != null) {
                legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.lastBrightnessX = saved[0];
                legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.lastBrightnessY = saved[1];
            }
        }
    }

    /** A world context for sky renderers ({@link #KIND_SKY}) or particles ({@link #KIND_PARTICLES}): see {@link #geometryBuffer}. */
    public static void beginWorld(PoseStack pose, MultiBufferSource buffers, int light, int overlay, int kind) {
        beginWorld(pose, buffers, light, overlay, kind, false);
    }

    /** Opt in when original multipass world rendering requires its precise depth and alpha-blend state. */
    public static void beginWorld(PoseStack pose, MultiBufferSource buffers, int light, int overlay, int kind, boolean exactDepthState) {
        GuiHold.settle();
        boolean locked = lockRender();
        State s = st();
        if (s.frames.isEmpty()) {
            legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator.mcc$get$instance().mcc$reset();
            // 1.7.10's "last lightmap coordinates" (OpenGlHelper.lastBrightnessX/Y) always held the light of whatever was drawn last; renderers
            // that start with CCRenderState.pullLightmap() (CoFH's RenderUtils.preItemRender: Thermal Expansion's cells, tesseracts, dynamos
            // and lamps in slots) read it and drew black when it was never set.
            legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.lastBrightnessX = light & 0xFFFF;
            legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.lastBrightnessY = (light >>> 16) & 0xFFFF;
        }
        boolean isolated = !s.guiMatrices.isEmpty();
        if (isolated) beginMatrixScope(s, pose);
        if (s.frames.isEmpty()) s.activeUnit = 0; // 1.7.10's renderer selected the default texture unit again every frame: a mod that left the lightmap unit active must not drop later binds (DragonAPI binds its GUI art by raw id)
        s.frames.push(new Frame(null, pose, plain(buffers), light, overlay, pose.last(), locked, kind, exactDepthState, new int[1], isolated));
        // 1.12.2 entered renderSky with the sky fog on; a sky renderer turns it off for its sun, moon and stars (1.7.10's had it off: enterOldState)
        if (kind == KIND_SKY) {
            s.fog = true;
            LegacyFog.beginSkyPass();
        }
        resetColor(s);
    }

    public static void end() {
        GuiHold.settle();
        State s = st();
        if (s.held.held()) drawHeld(s);
        Frame f = s.frames.pop();
        f.order.end();
        if (s.frames.isEmpty()) s.layers.end();
        GuiMatrices guiMatrices = f.isolated ? s.guiMatrices.pop() : null;
        try {
            try {
                if (s.frames.isEmpty()) {
                    // Restore the projection while this frame's draw target is still current.
                    try {
                        s.frames.push(f);
                        try {
                            // A failing callback may leave geometry queued while its stencil is active.
                            // Draw it on this target before restoring the caller's stencil state.
                            try {
                                if (s.gl.saved(LegacyGlState.STENCIL) && gui(s) != null) flushBatch(s, "the end of a stencil screen");
                            } finally {
                                resetMatrixModes(s);
                            }
                        } finally {
                            s.frames.pop();
                        }
                    } finally {
                        try {
                            legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator.mcc$get$instance().mcc$reset();
                        } finally {
                            try {
                                resetState();
                            } finally {
                                if (com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) {
                                    try {
                                        com.mojang.blaze3d.systems.RenderSystem.depthFunc(515);
                                    } finally {
                                        s.gl.restore();
                                    }
                                } else {
                                    s.gl.clear();
                                }
                            }
                        }
                    }
                }
                if (guiMatrices != null && !s.frames.isEmpty()) {
                    // Flush and restore a nested callback's projection on its own target.
                    s.frames.push(f);
                    try {
                        if (guiMatrices.projection == null && s.projection != null) endProjection(s);
                        else if (guiMatrices.projection != null && s.projection != null) setProjection(s, guiMatrices.projection);
                    } finally {
                        s.frames.pop();
                    }
                }
            } finally {
                if (guiMatrices != null) {
                    s.matrixMode = guiMatrices.mode;
                    s.projectionStack.clear();
                    for (int i = guiMatrices.projectionStack.size() - 1; i >= 0; i--) s.projectionStack.push(guiMatrices.projectionStack.get(i));
                    s.textureMatrix = guiMatrices.texture;
                    s.textureStack.clear();
                    for (int i = guiMatrices.textureStack.size() - 1; i >= 0; i--) s.textureStack.push(guiMatrices.textureStack.get(i));
                }
            }
        } finally {
            try {
                // open counts successful pushes owned by this frame. Unwind all of them, including after an exception.
                while (f.open[0] > 0 && !f.pose.clear() && f.pose.last() != f.base) {
                    f.pose.popPose();
                    f.open[0]--;
                }
                if (f.isolated && !f.pose.clear() && f.pose.last() == f.base) f.pose.popPose();
            } finally {
                try {
                    if (f.gui != null) f.gui.setColor(1, 1, 1, 1);
                    resetColor(s);
                } finally {
                    if (f.locked) CAPTURE_LOCK.unlock();
                }
            }
        }
    }

    /**
     * Starts capturing geometry instead of drawing it (a block rendered into a baked model). Positions come out in
     * the space of the emulated matrix stack, which starts as the identity.
     */
    public static Capture beginCapture() {
        CAPTURE_LOCK.lock();
        // a chunk-meshing thread draws into a Tessellator of its own (the render thread keeps the shared instance)
        if (!RenderSystem.isOnRenderThread()) legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator.mcc$bindThread();
        State s = st();
        PoseStack pose = new PoseStack();
        s.frames.push(new Frame(null, pose, null, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, pose.last(), true, KIND_WORLD));
        resetColor(s);
        Capture c = new Capture();
        s.capture = c;
        s.sheet = null;
        s.defaultSheet = null;
        s.atlasUvLeft = 0;
        return c;
    }

    /** Set once any capture had a default sheet: until then {@link #noteAtlasUv} costs nothing. */
    private static volatile boolean defaultSheets;

    /**
     * Minecraft 1.4.7: the block's own sprite sheet, which Forge bound before the chunk renderer called the block's renderer. A renderer that draws
     * raw sheet UVs with the Tessellator and binds nothing (Forestry's saplings: the tile of the tree's germling on /gfx/forestry/items/germlings.png)
     * has its quads mapped onto that sheet's cut tiles; quads whose UVs came from an atlas icon (the shim's RenderBlocks faces) are left alone.
     */
    public static void setDefaultSheet(String sheet) {
        if (sheet != null) defaultSheets = true;
        st().defaultSheet = sheet;
    }

    /** Whether an atlas icon was read outside a capture while a sheet's positions were expected (a 1.4.7 mod's renderer drawing with {@code /terrain.png} bound). */
    private static volatile boolean directAtlasUvs;

    /**
     * An atlas icon's UVs were read (TextureAtlasSprite): the next vertices (one quad) carry atlas UVs. Outside a capture this matters while quads are
     * mapped from a sheet's positions: a block no old sheet has a tile for (a modern one an entity holds) is drawn with its own sprite then.
     */
    public static void noteAtlasUv() {
        if (!defaultSheets && !has147Mods()) return;
        State s = st();
        if (s.capture != null) {
            if (defaultSheets) s.atlasUvLeft = 4;
        } else if (s.sheet != null && sheetMapped()) {
            directAtlasUvs = true;
            s.atlasUvLeft = 4;
        }
    }

    /**
     * Whether the vertex being added carries atlas UVs (an atlas icon's UVs were read for it), as {@link LegacyVertices} tags it: a block's
     * quads reach {@link #quad} only when its draw ends, so a per-quad flag read there would see only the last face's reads (Forestry's leaves
     * kept their texture on the bottom face only, the other faces' atlas UVs were taken as positions in the block's sheet).
     */
    static boolean takeAtlasUv() {
        if (!defaultSheets && !directAtlasUvs) return false;
        State s = st();
        if (s.atlasUvLeft <= 0) return false;
        s.atlasUvLeft--;
        return true;
    }

    private static boolean atlasUv(double[] v) {
        return v.length > LegacyVertices.ATLAS_UV && v[LegacyVertices.ATLAS_UV] != 0.0D;
    }

    public static void endCapture() {
        st().defaultSheet = null;
        st().capture = null;
        end();
    }

    /** Whether this thread has the turn of the legacy renderers, which it can have without an open frame ({@link #holdItemLock}). */
    public static boolean holdsTurn() {
        return CAPTURE_LOCK.held();
    }

    public static boolean active() {
        return !frames().isEmpty();
    }

    /**
     * Before legacy code changes the real GL state: {@code what} is the capability (GL_DEPTH_TEST, GL_BLEND, GL_CULL_FACE,
     * GL_POLYGON_OFFSET_FILL, GL_COLOR_LOGIC_OP, GL_SCISSOR_TEST) or GL_DEPTH_WRITEMASK, GL_COLOR_WRITEMASK, GL_BLEND_SRC,
     * GL_DEPTH_FUNC or GL_BLEND_EQUATION. The value found is put back when the outermost context ends; outside a context nothing is saved.
     */
    public static void mcc$beforeGlChange(int what) {
        State s = st();
        if (s.frames.isEmpty()) {
            // Legacy drawing outside any frame (a sky renderer drawing into its own framebuffer from a render event: the Betweenlands'
            // rift) is batched too. A change the batch's render types do not carry (colour or depth mask, culling...) must draw what was
            // batched first: the rift's sky was flushed by its next clear under colorMask(false, false, false, true) and lost its colour.
            if (what == 0x0C23 || what == 0x0B72 || what == 0x8009 || what == 0x0B45 || what == 0x0B46 || what == 32823 || what == 3058
                    || what == 3089 || what == 2960 || what == 2884) mcc$flushIfRenderThread(s, DrawStats.ON ? LegacyGlState.name(what) : null);
            if (DrawStats.ON) DrawStats.asks(false);
            return;
        }
        int part = switch (what) {
            case 2929 -> LegacyGlState.DEPTH_TEST;
            case 3042 -> LegacyGlState.BLEND;
            case 2884 -> LegacyGlState.CULL;
            case 32823 -> LegacyGlState.POLYGON_OFFSET;
            case 3058 -> LegacyGlState.LOGIC_OP;
            case 3089 -> LegacyGlState.SCISSOR;
            case 2960 -> LegacyGlState.STENCIL;
            case 0x0B72 -> LegacyGlState.DEPTH_MASK;
            case 0x0C23 -> LegacyGlState.COLOR_MASK;
            case 0x0BE1 -> LegacyGlState.BLEND_FUNC;
            case 0x0B74 -> LegacyGlState.DEPTH_FUNC;
            case 0x8009 -> LegacyGlState.BLEND_EQUATION;
            case 0x0B45 -> LegacyGlState.CULL_FACE; // GL_CULL_FACE_MODE
            case 0x0B46 -> LegacyGlState.FRONT_FACE;
            default -> 0;
        };
        if (part == 0) return;
        beforeChange(s, part, what, false);
    }

    /** {@code glDepthMask(on)}: {@link #mcc$beforeGlChange}, without drawing what a depth mask set now cannot change. */
    public static void mcc$beforeDepthMask(boolean on) {
        State s = st();
        if (s.frames.isEmpty()) {
            mcc$beforeGlChange(0x0B72);
            return;
        }
        // writes are on and stay on: every type leaves them on after its draw, so what is batched can be drawn later as well
        beforeChange(s, LegacyGlState.DEPTH_MASK, 0x0B72, on && RenderSystem.isOnRenderThread() && com.mojang.blaze3d.platform.GlStateManager.DEPTH.mask || holds(s));
    }

    /** {@code glColorMask}: {@link #mcc$beforeGlChange}, without drawing what is batched when all channels are written and stay so. */
    public static void mcc$beforeColorMask(boolean r, boolean g, boolean b, boolean a) {
        State s = st();
        if (s.frames.isEmpty()) {
            mcc$beforeGlChange(0x0C23);
            return;
        }
        var now = com.mojang.blaze3d.platform.GlStateManager.COLOR_MASK;
        beforeChange(s, LegacyGlState.COLOR_MASK, 0x0C23, r && g && b && a && RenderSystem.isOnRenderThread() && now.red && now.green && now.blue && now.alpha);
    }

    /** {@code glDisable(cap)}: {@link #mcc$beforeGlChange}, without drawing what is batched when the capability is off already (types that use one switch it off again). */
    public static void mcc$beforeDisable(int cap) {
        State s = st();
        int part = s.frames.isEmpty() || !RenderSystem.isOnRenderThread() ? 0 : switch (cap) {
            case 32823 -> com.mojang.blaze3d.platform.GlStateManager.POLY_OFFSET.fill.enabled ? 0 : LegacyGlState.POLYGON_OFFSET;
            case 3058 -> com.mojang.blaze3d.platform.GlStateManager.COLOR_LOGIC.enable.enabled ? 0 : LegacyGlState.LOGIC_OP;
            case 3089 -> com.mojang.blaze3d.platform.GlStateManager.SCISSOR.mode.enabled ? 0 : LegacyGlState.SCISSOR;
            default -> 0;
        };
        if (part == 0) mcc$beforeGlChange(cap);
        else beforeChange(s, part, cap, true);
    }

    /** {@code glPolygonOffset}: what is batched keeps the offset it was drawn with. While the offset is off there is nothing to keep. */
    public static void mcc$beforePolygonOffset() {
        if (RenderSystem.isOnRenderThread() && com.mojang.blaze3d.platform.GlStateManager.POLY_OFFSET.fill.enabled) mcc$beforeGlChange(32823);
    }

    /** glBlendColor: a blend function with the constant adds light only while the constant is zero. */
    public static void mcc$blendConstant(float r, float g, float b, float a) {
        mcc$beforeGlChange(0x8009);
        st().blendConstantZero = r == 0 && g == 0 && b == 0 && a == 0;
    }

    /** Whether the world's batch can wait over a change of the depth mask ({@link HeldBatch}); the next quads look their buffer up again then. */
    private static boolean holds(State s) {
        if (!RenderSystem.isOnRenderThread() || gui(s) != null) return false;
        MultiBufferSource.BufferSource source = batched(s.frames.peek().buffers);
        if (source == null || source.getClass() != MultiBufferSource.BufferSource.class) return false;
        if (!s.held.hold(PendingBatches.sharedType(source), PendingBatches.onlySharedStarted(source))) return false;
        s.drawBuffer = null;
        s.lineBuffer = null;
        return true;
    }

    /** The renderer is done: what waited over its last change of the mask is drawn while its other state is still set, as it was at that change. */
    private static void drawHeld(State s) {
        Frame f = s.frames.peek();
        MultiBufferSource.BufferSource source = f == null ? null : batched(f.buffers);
        s.drawBuffer = null;
        s.lineBuffer = null;
        if (source != null && RenderSystem.isOnRenderThread()) source.endLastBatch();
    }

    /** {@code same}: what is batched is drawn the same after the change. */
    private static void beforeChange(State s, int part, int what, boolean same) {
        if (!same && LegacyGlState.keptByRenderTypes(part)) drawPendingWorldBatch(s, part, DrawStats.ON ? LegacyGlState.name(what) : null);
        if (DrawStats.ON) DrawStats.asks(false);
        s.gl.save(part);
    }

    /** The sheets items and blocks are drawn into, solid ones first, each with its glint after it. */
    private static final java.util.function.Supplier<java.util.List<RenderType>> FIXED_SHEETS = com.google.common.base.Suppliers.memoize(() -> java.util.List.of(
            net.minecraft.client.renderer.Sheets.solidBlockSheet(), net.minecraft.client.renderer.Sheets.cutoutBlockSheet(),
            net.minecraft.client.renderer.Sheets.bannerSheet(), net.minecraft.client.renderer.Sheets.shieldSheet(),
            net.minecraft.client.renderer.Sheets.bedSheet(), net.minecraft.client.renderer.Sheets.shulkerBoxSheet(),
            net.minecraft.client.renderer.Sheets.signSheet(), net.minecraft.client.renderer.Sheets.hangingSignSheet(),
            net.minecraft.client.renderer.Sheets.chestSheet(), net.minecraft.client.renderer.Sheets.translucentItemSheet(),
            net.minecraft.client.renderer.Sheets.translucentCullBlockSheet(), RenderType.armorEntityGlint(), RenderType.glint(),
            RenderType.glintTranslucent(), RenderType.entityGlint(), RenderType.entityGlintDirect()))::get;

    /**
     * Draws what the world's shared buffer still holds before a real GL state change that render types do not set themselves. A modern
     * block entity or entity batch stays pending until another render type is asked for; asked for by legacy code (a block highlight's lines
     * after glDepthMask(false)) it was drawn with that code's state: chests with their own render type lost their depth writes and looked
     * inside out for as long as a duct attachment was held. Legacy GL drew immediately, so what came before keeps the old state.
     */
    private static void drawPendingWorldBatch(State s, int part, String reason) {
        if (!RenderSystem.isOnRenderThread() || gui(s) != null) return;
        MultiBufferSource.BufferSource source = batched(s.frames.peek().buffers);
        if (source != null) {
            s.drawBuffer = null;
            s.lineBuffer = null;
            if (!DrawStats.ON && PendingBatches.nothingStarted(source)) return;
            Object outer = DrawStats.ON ? DrawStats.begin(reason, PendingBatches.sharedType(source)) : null;
            try {
                drawBefore(source, part);
            } finally {
                if (DrawStats.ON) DrawStats.end(outer);
            }
        }
    }

    /**
     * The block, item, shield, chest and glint sheets have buffers of their own, which endLastBatch never ends: an item or block drawn inside a
     * legacy stencil pass came out later, outside it (the sword, stone and glass held before a mod's mirror). endBatch() ends the shared one and
     * then all of those, in the game's order. A subclass has its own idea of endBatch(): Iris's source, in place of the game's while the level is
     * drawn (with or without a shader pack), keeps everything for one ordered draw and answers the two smaller calls with nothing. It is asked for
     * that draw only before a change no render type carries; the others travel in the layer's types and leave its batching alone.
     */
    static void drawBefore(MultiBufferSource.BufferSource source, int part) {
        if (source.getClass() == MultiBufferSource.BufferSource.class || LegacyGlState.carriedByNoType(part)) {
            source.endBatch();
        } else {
            source.endLastBatch();
            for (var sheet : FIXED_SHEETS.get()) source.endBatch(sheet);
        }
    }

    public static GuiGraphics gui() {
        Frame f = frames().peek();
        return f == null ? null : f.gui;
    }

    static GuiGraphics gui(State s) {
        Frame f = s.frames.peek();
        return f == null ? null : f.gui;
    }

    public static PoseStack pose() {
        Frame f = frames().peek();
        return f == null ? null : f.pose;
    }

    /**
     * glGetFloat(GL_MODELVIEW_MATRIX): in 1.7.10 the matrix includes the camera rotation, the modern entity pose does not (it lives in
     * the render system's model-view). Legacy code that divides two reads (a scale ratio taken from a matrix element) got 0/0 without it.
     * Under a legacy projection the camera is already folded into the pose.
     */
    /**
     * GL_PROJECTION_MATRIX as legacy code set it: the projection it loaded (glOrtho, gluPerspective, a loaded matrix), else the modern renderer's,
     * which is what legacy geometry is drawn with then. The program draw path uses the same choice, so a matrix read back for a shader
     * (an inverse view-projection to rebuild positions from depth) matches the one its geometry was drawn with.
     */
    public static void readProjection(java.nio.FloatBuffer out) {
        State s = st();
        org.joml.Matrix4f m = s.projection != null ? s.projection : RenderSystem.isOnRenderThread() ? RenderSystem.getProjectionMatrix() : null;
        if (m != null) org.kylebeep.legacyconnector.core.glsl.MatrixBuffers.put(m, out);
    }

    /** Whether legacy code has replaced the game's projection by its own: the camera is then not in the game's model-view, which is empty, but in the pose. */
    public static boolean ownProjection() {
        return st().projection != null;
    }

    /**
     * The legacy camera as GL holds it now: the model-view (the pose, with the modern camera rotation when no legacy projection replaced
     * the modern one, as {@link #readModelView}) and the projection (as {@link #readProjection}). False outside a legacy frame. Used to
     * draw the level's sections from a second view the legacy code set up (client/SecondWorldView).
     */
    public static boolean legacyViewMatrices(org.joml.Matrix4f modelView, org.joml.Matrix4f projection) {
        if (!RenderSystem.isOnRenderThread()) return false;
        State s = st();
        PoseStack p = pose();
        if (s == null || p == null) return false;
        modelView.set(p.last().pose());
        if (s.projection != null) {
            projection.set(s.projection);
        } else {
            modelView.mulLocal(RenderSystem.getModelViewMatrix());
            projection.set(RenderSystem.getProjectionMatrix());
        }
        return true;
    }

    /**
     * glClipPlane: the plane (a, b, c, d) in the coordinates of the current model-view, kept in eye space as GL does (multiplied by the inverse
     * of the model-view at the call), so later matrix changes do not move it. Drawn by the fixed-function programs (LegacyFixedFunction.Clip).
     */
    public static void mcc$clipPlane(int index, double a, double b, double c, double d) {
        if (index < 0 || index >= 6) return;
        State s = st();
        s.bakeOwn = true;
        PoseStack p = pose();
        org.joml.Matrix4f m = p == null ? new org.joml.Matrix4f() : new org.joml.Matrix4f(p.last().pose());
        if (p != null && s.projection == null && RenderSystem.isOnRenderThread()) m.mulLocal(RenderSystem.getModelViewMatrix());
        org.joml.Vector4f plane = new org.joml.Vector4f((float) a, (float) b, (float) c, (float) d);
        if (Math.abs(m.determinant()) > 1e-20) m.invert().transformTranspose(plane);
        float[] dst = s.clipPlanes[index];
        if (dst[0] == plane.x && dst[1] == plane.y && dst[2] == plane.z && dst[3] == plane.w) return;
        dst[0] = plane.x;
        dst[1] = plane.y;
        dst[2] = plane.z;
        dst[3] = plane.w;
        if ((s.clipMask & (1 << index)) != 0) clipChanged(s);
    }

    /** {@code glGetClipPlane}: the plane in eye space, as GL answers. */
    public static float[] mcc$getClipPlane(int index) {
        return index < 0 || index >= 6 ? new float[0] : st().clipPlanes[index].clone();
    }

    /** glEnable / glDisable of GL_CLIP_PLANE0..5. */
    public static void mcc$clipEnable(int index, boolean on) {
        State s = st();
        int mask = on ? s.clipMask | (1 << index) : s.clipMask & ~(1 << index);
        if (mask == s.clipMask) return;
        s.bakeOwn = true;
        s.clipMask = mask;
        clipChanged(s);
    }

    public static boolean mcc$clipEnabled(int index) {
        return (st().clipMask & (1 << index)) != 0;
    }

    private static int[] allOnes() {
        int[] rows = new int[32];
        java.util.Arrays.fill(rows, -1);
        return rows;
    }

    /** glEnable / glDisable of GL_COLOR_SUM. */
    public static void mcc$colorSum(boolean on) {
        State s = st();
        if (s.colorSum == on) return;
        s.bakeOwn = true;
        s.colorSum = on;
        clipChanged(s);
    }

    public static boolean mcc$colorSum() {
        return st().colorSum;
    }

    /** {@code glSecondaryColor3}: added to what is drawn while GL_COLOR_SUM is on; one colour for a draw, the one set last. */
    public static void mcc$secondaryColor(float r, float g, float b) {
        State s = st();
        s.bakeOwn = true;
        r = Math.max(0, Math.min(1, r));
        g = Math.max(0, Math.min(1, g));
        b = Math.max(0, Math.min(1, b));
        if (s.secondary[0] == r && s.secondary[1] == g && s.secondary[2] == b) return;
        s.secondary[0] = r;
        s.secondary[1] = g;
        s.secondary[2] = b;
        if (s.colorSum) clipChanged(s);
    }

    private static final int GL_FOG_COORD_SRC = 0x8450, GL_FOG_COORD = 0x8451;

    /** {@code glFogi(GL_FOG_COORDINATE_SOURCE, ...)}: the fog of what is drawn goes by the coordinate the code gives, not by the distance. */
    public static void mcc$fogSource(int source) {
        State s = st();
        if (s.fogCoord == (source == GL_FOG_COORD)) return;
        s.bakeOwn = true;
        s.fogCoord = source == GL_FOG_COORD;
        clipChanged(s);
    }

    /** {@code glFogCoord}: one for a draw, the one set last. */
    public static void mcc$fogCoord(float at) {
        State s = st();
        s.bakeOwn = true;
        if (s.fogAt == at) return;
        s.fogAt = at;
        if (s.fogCoord) clipChanged(s);
    }

    /** glEnable / glDisable of GL_POLYGON_STIPPLE. */
    public static void mcc$polygonStipple(boolean on) {
        State s = st();
        if (s.polygonStipple == on) return;
        s.bakeOwn = true;
        s.polygonStipple = on;
        clipChanged(s);
    }

    public static boolean mcc$polygonStipple() {
        return st().polygonStipple;
    }

    /** {@code glPolygonStipple}: 32 rows from the bottom up, the left pixel in the highest bit. */
    public static void mcc$stipplePattern(int[] rows) {
        State s = st();
        s.bakeOwn = true;
        if (java.util.Arrays.equals(s.stippleRows, rows)) return;
        System.arraycopy(rows, 0, s.stippleRows, 0, 32);
        if (s.polygonStipple) clipChanged(s);
    }

    public static int[] mcc$stipplePattern() {
        return st().stippleRows.clone();
    }

    private static void clipChanged(State s) {
        float[] sum = s.colorSum && (s.secondary[0] != 0 || s.secondary[1] != 0 || s.secondary[2] != 0) ? s.secondary : null;
        s.clip = s.clipMask == 0 && sum == null && !s.polygonStipple && !s.fogCoord ? null
                : new LegacyFixedFunction.Clip(s.clipPlanes, s.clipMask, sum, s.polygonStipple ? s.stippleRows : null, s.fogCoord ? Math.max(0, s.fogAt) : -1);
        s.drawBuffer = null; // the next quads pick their type again: it carries the planes
        if (gui(s) != null) flushBatch(s, "a clip plane");
    }

    /**
     * Where the code loaded the identity into the model-view. What it draws there keeps the place the modern renderer gives it, but a matrix it reads
     * holds only what it multiplied since: old animation code makes its matrices that way (push, identity, turn and move, read, pop) and multiplies them
     * onto the one it draws with, which was in them twice when the read one still held it. {@code below}: one loaded before, into a matrix further down.
     */
    private record LoadedIdentity(Frame frame, int open, PoseStack.Pose pose, org.joml.Matrix4f undo, LoadedIdentity below) {
        static LoadedIdentity of(State s) {
            Frame f = s.frames.peek();
            if (f == null || f.pose != pose(s)) return null;
            org.joml.Matrix4f undo = new org.joml.Matrix4f(f.pose.last().pose()).invert();
            if (!undo.isFinite()) return null;
            LoadedIdentity below = s.loadedIdentity;
            if (below != null && below.pose == f.pose.last()) below = below.below;
            return new LoadedIdentity(f, f.open[0], f.pose.last(), undo, below != null && below.holds(s) ? below : null);
        }

        /** The current matrix is set to a whole one (glLoadMatrix): it is read as it stands, an identity loaded into a matrix further down stays. */
        static LoadedIdentity replaced(State s) {
            LoadedIdentity below = s.loadedIdentity;
            Frame f = s.frames.peek();
            if (below != null && f != null && below.pose == f.pose.last()) below = below.below;
            if (below == null || !below.holds(s)) return null;
            return new LoadedIdentity(f, f.open[0], f.pose.last(), new org.joml.Matrix4f(RenderSystem.getModelViewMatrix()), below);
        }

        /** Whether the current matrix is still the one the identity was loaded into, or one pushed on top of it. */
        boolean holds(State s) {
            return s.projection == null && s.frames.peek() == frame && (frame.open[0] > open || frame.open[0] == open && frame.pose.last() == pose);
        }
    }

    public static void readModelView(java.nio.FloatBuffer out) {
        PoseStack p = pose();
        if (p == null) return;
        org.joml.Matrix4f m = new org.joml.Matrix4f(p.last().pose());
        State s = st();
        if (s.loadedIdentity != null && s.loadedIdentity.holds(s)) m.mulLocal(s.loadedIdentity.undo);
        else if (s.projection == null && RenderSystem.isOnRenderThread()) m.mulLocal(RenderSystem.getModelViewMatrix());
        // GL's matrices come out of float sin/cos, so a rotation by a multiple of 90 degrees leaves an element like -8.7e-8, never an exact 0. Legacy
        // code that derives a scale from the ratio of two reads of one element (m[8] before/after a pre-render callback) works on that noise; with an
        // exact 0 it divides 0/0 and gets NaN. Emulate the noise on the elements such ratios use, proportional to the column length so the ratio is the scale.
        float c0 = (float) Math.sqrt(m.m00() * m.m00() + m.m01() * m.m01() + m.m02() * m.m02());
        float c1 = (float) Math.sqrt(m.m10() * m.m10() + m.m11() * m.m11() + m.m12() * m.m12());
        float c2 = (float) Math.sqrt(m.m20() * m.m20() + m.m21() * m.m21() + m.m22() * m.m22());
        if (Math.abs(m.m00()) < c0 * 1e-6f) m.m00(m.m00() + c0 * 1.2e-7f);
        if (Math.abs(m.m11()) < c1 * 1e-6f) m.m11(m.m11() + c1 * 1.2e-7f);
        if (Math.abs(m.m20()) < c2 * 1e-6f) m.m20(m.m20() + c2 * 1.2e-7f);
        org.kylebeep.legacyconnector.core.glsl.MatrixBuffers.put(m, out);
    }

    /**
     * The pose a legacy world drawing gets at a {@code RenderLevelStageEvent} stage: the event's model-view (the camera rotation) minus what
     * RenderSystem's model-view already holds, since every shader multiplies that in too. At AFTER_LEVEL the render system holds no rotation
     * and this is the event's matrix; between LevelRenderer's push of the frustum matrix and its pop (AFTER_ENTITIES, AFTER_BLOCK_ENTITIES,
     * the block layers) it holds the rotation already, and taking the event's matrix again turned drawings twice: they drifted with every
     * look and step (ChromatiCraft's Artificial Sky box).
     */
    public static PoseStack stagePose(org.joml.Matrix4f eventModelView) {
        org.joml.Matrix4f m = new org.joml.Matrix4f(eventModelView);
        org.joml.Matrix4f system = new org.joml.Matrix4f(RenderSystem.getModelViewMatrix());
        if (Math.abs(system.determinant()) > 1e-6f) m.mulLocal(system.invert());
        PoseStack pose = new PoseStack();
        pose.last().pose().set(m);
        pose.last().normal().set(new org.joml.Matrix3f(m));
        return pose;
    }

    /** glLoadMatrix of a matrix read with {@link #readModelView}: strips the camera part again. */
    public static void loadModelViewMatrix(org.joml.Matrix4f m) {
        State s = st();
        if (s.matrixMode == GL_MODELVIEW) s.loadedIdentity = LoadedIdentity.replaced(s);
        if (s.matrixMode == GL_MODELVIEW && s.projection == null && pose(s) != null && RenderSystem.isOnRenderThread()) {
            org.joml.Matrix4f v = new org.joml.Matrix4f(RenderSystem.getModelViewMatrix());
            if (Math.abs(v.determinant()) > 1e-6f) {
                pose(s).last().pose().set(v.invert().mul(m));
                pose(s).last().normal().identity();
                return;
            }
        }
        loadMatrix(m);
    }

    private static PoseStack pose(State s) {
        Frame f = s.frames.peek();
        if (f == null && TickDrawing.begins()) f = s.frames.peek();
        return f == null ? null : f.pose;
    }

    /** The buffers for one of the game's own renderers to draw into, for legacy code that asked for an item, a text or an entity ({@link #drawCount}). */
    public static MultiBufferSource buffers() {
        State s = st();
        s.gameDraws++;
        return buffers(s);
    }

    private static MultiBufferSource buffers(State s) {
        Frame f = s.frames.peek();
        if (f != null) return f.buffers;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.renderBuffers() == null) return null;
        return mc.renderBuffers().bufferSource();
    }

    /** {@link #buffers(State)} for the geometry of a renderer in the world: its solid and blended types keep the order it draws them in ({@link DrawOrder}). */
    private static MultiBufferSource orderedBuffers(State s) {
        MultiBufferSource buffers = buffers(s);
        Frame f = s.frames.peek();
        if (f == null || f.gui != null || f.kind != KIND_WORLD || !RenderSystem.isOnRenderThread() || IrisState.compatShadowPass()) return buffers;
        MultiBufferSource.BufferSource source = batched(buffers);
        return source == null ? buffers : type -> {
            RenderType given = f.order.next(type, s.blend, buffers, source, held -> {
                s.drawBuffer = null;
                s.lineBuffer = null;
                held.endLastBatch();
            });
            VertexConsumer buffer = buffers.getBuffer(given); // draws a held batch of another type first, which still has to know it was held
            s.held.given(given, s.carriesMasks);
            return buffer;
        };
    }

    public static int light() {
        Frame f = frames().peek();
        return f == null ? LightTexture.FULL_BRIGHT : f.light;
    }

    /** The context light, or the light a mod forced with OpenGlHelper.setLightmapTextureCoords / Tessellator.setBrightness (glow parts of a model). */
    public static int lightOrForced() {
        State s = st();
        if (!s.lightmap) return LightTexture.FULL_BRIGHT; // lightmap unit off: no brightness is applied
        return s.forcedLight >= 0 ? s.forcedLight : light();
    }

    public static int overlay() {
        Frame f = frames().peek();
        return f == null ? OverlayTexture.NO_OVERLAY : overlay(st(), f);
    }

    private static int overlay(State s, Frame f) {
        return s.tintOverlay >= 0 ? s.tintOverlay : f.overlay;
    }

    /**
     * Lays the red of a hurt entity and the ARGB colour of a living renderer's {@code getColorMultiplier} over whatever is drawn until {@link #endTint};
     * false (nothing to end) when there is neither. The entity is the one the renderer draws, which need not be the one the game asked to draw (a
     * multipart boss drawn by one of its parts). A hurt model keeps its red, which the overlay texture cannot mix with white;
     * any other colour is mixed over the model and its red ({@link HitTint#over}).
     */
    public static boolean beginTint(int argb, boolean hurt) {
        var tint = org.kylebeep.legacyconnector.core.client.LivingTint.of(argb);
        if (tint == null && !hurt) return false;
        float[] mix = HitTint.over(argb, hurt);
        int texel = mix == null ? -1 : HitTint.coords(mix[0], mix[1], mix[2], mix[3]);
        if (texel >= 0) return beginOverlay(texel);
        st().tintOverlay = OverlayTexture.pack(tint == null ? 0 : tint.white(), OverlayTexture.v(hurt));
        if (tint != null && tint.coloured()) color(tint.r(), tint.g(), tint.b(), 1.0F);
        return true;
    }

    /** What is drawn until {@link #endTint} takes these overlay coordinates ({@link HitTint#coords}). */
    static boolean beginOverlay(int coords) {
        st().tintOverlay = coords;
        return true;
    }

    public static void endTint() {
        st().tintOverlay = -1;
        color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    static ConstantMix constantMix() {
        return st().constantMix;
    }

    /** This thread's glBegin/glEnd vertices (GL11's immediate mode). */
    public static LegacyVertices immediate() {
        return st().immediate;
    }

    static final int GL_POINT = 0x1B00, GL_LINE = 0x1B01, GL_FILL = 0x1B02;
    private static final int GL_FRONT = 1028, GL_BACK = 1029;

    /** {@code glPolygonMode} on this thread. */
    public static void mcc$polygonMode(int face, int mode) {
        if (mode < GL_POINT || mode > GL_FILL) return; // GL_INVALID_ENUM: nothing changes
        State s = st();
        if (face != GL_BACK) s.polygonFront = mode;
        if (face != GL_FRONT) s.polygonBack = mode;
    }

    /** How filled primitives are drawn now: as the back faces are when the front ones are culled (outlines around a model), else as the front ones. */
    static int polygonMode(State s) {
        return s.cull && s.cullFace == GL_FRONT ? s.polygonBack : s.polygonFront;
    }

    // ------------------------------------------------------------------ texture and color

    private static final java.util.Set<ResourceLocation> CHECKED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Logs (once) a texture a legacy renderer binds that no resource pack has: it draws as the missing texture. */
    private static void checkExists(ResourceLocation rl) {
        if (CHECKED.contains(rl) || !CHECKED.add(rl) || rl.getPath().startsWith("textures/atlas/") || rl.getPath().startsWith("dynamic/")) return;
        try {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.getResourceManager().getResource(rl).isEmpty() && mc.getTextureManager().getTexture(rl, null) == null) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Textures").warn("A legacy renderer binds the texture {}, which does not exist", rl);
            }
        } catch (RuntimeException | LinkageError e) {
            // not checkable now
        }
    }

    public static void bindTexture(ResourceLocation rl) {
        // while a display list is compiled the bind is part of the list: every way a mod binds a texture ended in glBindTexture
        if (DisplayLists.recording() && DisplayLists.recordBind(rl, false, () -> bindTexture(rl))) return;
        bindUnkept(rl);
    }

    /** {@link #bindTexture} for a caller that has kept the bind in the list being compiled itself. */
    public static void bindUnkept(ResourceLocation rl) {
        // the resources being reloaded are not visible yet while the pack is built (mods bind textures in TextureStitchEvent.Pre)
        if (org.kylebeep.legacyconnector.core.pack.GeneratedPack.building()) return;
        bindNow(rl);
    }

    /**
     * Binds a GL texture the mod made itself. It needs no resources, so it is never put off: a mod that binds its new texture, sets its
     * parameters and uploads the image would otherwise write into the texture bound before (the block atlas, whose animated sprites then
     * failed to upload every tick).
     */
    public static void bindRawTexture(int glId) {
        bindNow(RawGlTextures.location(glId));
    }

    private static final ResourceLocation INVENTORY = ResourceLocation.withDefaultNamespace("textures/gui/container/inventory.png");

    private static void bindNow(ResourceLocation rl) {
        // the vanilla sheets 1.20.2 split into sprites, composed the first time they are bound by any path (1.12's GuiUtils binds the button
        // sheet here directly: Techguns' redstone and security buttons drew the missing texture as their frame)
        if (rl != null && "minecraft".equals(rl.getNamespace())) {
            if (rl.equals(LegacyWidgets.LOCATION)) LegacyWidgets.ensure();
            else if (rl.equals(LegacyCreativeTabs.LOCATION)) LegacyCreativeTabs.ensure();
            else if (rl.equals(LegacyIcons.LOCATION)) LegacyIcons.ensure();
            else if (rl.equals(INVENTORY)) rl = org.kylebeep.legacyconnector.core.client.LegacySplitSheets.LEGACY_INVENTORY; // with the effects' icons
        }
        checkExists(rl);
        State st = st();
        if (st.activeUnit != 0) uncomparedWhileBaking(st);
        if (st.activeUnit != 0 && st.capture == null && rl != null && RenderSystem.isOnRenderThread()) {
            // bound on another unit (a pass's sampler input, through the texture manager): that unit's texture, not the one geometry draws with
            var manager = Minecraft.getInstance().getTextureManager();
            if (manager != null) {
                int id = manager.getTexture(rl).getId();
                noteUnitTexture(id);
                com.mojang.blaze3d.platform.GlStateManager._bindTexture(id);
                return;
            }
        }
        // a bind on another texture unit while mod shader programs exist feeds their samplers, not the texture legacy geometry draws with
        if (st.activeUnit != 0 && org.kylebeep.legacyconnector.core.glsl.LegacyPrograms.hasPrograms()) {
            org.kylebeep.legacyconnector.core.glsl.LegacyPrograms.bindUnit(st.activeUnit, rl);
            return;
        }
        if (st.bakeTexture == 1) st.bakeTexture = 2;
        st.texture = rl;
        st.sheet = null;
        if (RenderSystem.isOnRenderThread()) boundById = -1;
        if(st.capture!=null)return;
        // a mod may draw while it initialises, before the game has a texture manager: nothing to bind it in yet
        var game = Minecraft.getInstance(); // none in unit tests, which watch the binding
        if (game != null && game.getTextureManager() == null) return;
        RenderSystem.setShaderTexture(0, rl);
    }

    /**
     * Makes the texture legacy code bound (a binding that only lives in this context, see {@link #bindTexture}) the real GL
     * 2D binding, for GL calls that change the bound texture itself: glCopyTexSubImage2D (a legacy title screen that blurs its panorama
     * through one) acts on whatever GL has bound, which is otherwise texture 0 or a texture the modern renderer used last.
     */
    public static net.minecraft.client.renderer.texture.AbstractTexture bindCurrentTextureToGl() {
        State st = st();
        if (st.activeUnit != 0) {
            // the texture of the active unit (glTexParameter / glCopyTexImage2D act on it): a raw GL texture of the mod's, no AbstractTexture
            int t = st.unitTextures[st.activeUnit];
            if (t != 0) com.mojang.blaze3d.platform.GlStateManager._bindTexture(t);
            return null;
        }
        if (boundById >= 0) {
            com.mojang.blaze3d.platform.GlStateManager._bindTexture(boundById);
            // a dynamic texture stays bound by its number after an update: a filter set now is that texture's, and its draws have to keep it
            return org.kylebeep.legacyconnector.core.client.PatientDynamicTexture.byNumber(boundById);
        }
        return bindMainTextureToGl();
    }

    /** The texture legacy code bound by its number after the last one it bound by name, without drawing with it (an upload); -1 when the name came last. */
    private static int boundById = -1;

    public static int mcc$boundById() {
        return boundById;
    }

    /** Legacy code bound this GL texture and no location stands for it (render thread). */
    public static void mcc$boundById(int id) {
        uncomparedWhileBaking(st()); // a baked list leaves only a texture that has a name
        boundById = id;
    }

    /**
     * Before a GL call that reads or changes the bound texture itself (glGetTexImage, glTexSubImage2D, glGetTexParameter ...): the texture legacy code bound,
     * which {@link #bindTexture} only noted. The tiles of a 1.4.7 sheet stand in the block atlas, which is not the texture the mod means.
     */
    public static void mcc$bindForGl(int target) {
        if (target != org.lwjgl.opengl.GL11.GL_TEXTURE_2D) return;
        State st = st();
        if (st.activeUnit == 0 && boundById < 0 && st.sheet != null && net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS.equals(st.texture)) return;
        bindCurrentTextureToGl();
    }

    /** {@link #bindCurrentTextureToGl} for the main unit's texture whatever unit is active (the texture legacy geometry draws with). */
    public static net.minecraft.client.renderer.texture.AbstractTexture bindMainTextureToGl() {
        State st = st();
        if (st.texture == null || st.texture == UNKNOWN_TEXTURE) return null;
        var manager = Minecraft.getInstance().getTextureManager();
        if (manager == null) return null;
        var tex = manager.getTexture(st.texture);
        if (tex != null) com.mojang.blaze3d.platform.GlStateManager._bindTexture(tex.getId());
        return tex;
    }

    /** Minecraft 1.4.7: the sprite sheet path ({@code /eloraam/base/base1.png}) just bound, whose tiles the pack cut into the atlas (see IsbrhQuads). */
    /** Whether this thread is capturing a block's geometry into a model. */
    public static boolean capturing() {
        return st().capture != null;
    }

    /** The 1.4.7 sprite sheet path last bound by string, or null. */
    public static String sheet() {
        return st().sheet;
    }

    /** Whether quads drawn now have their UVs read as positions in {@link #sheet()} and mapped onto the cut tiles (see {@code quad}). */
    public static boolean sheetMapped() {
        State s = st();
        return s.capture == null && s.sheet != null && net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS.equals(s.texture) && has147Mods();
    }

    public static void setSheet(String path) {
        if (DisplayLists.recording() && DisplayLists.record(() -> setSheet(path))) return; // goes with the bind before it
        st().sheet = path;
    }

    public static ResourceLocation texture() {
        return st().texture;
    }

    /**
     * GL id of the texture legacy code bound last (what glGetInteger(GL_TEXTURE_BINDING_2D) answered in 1.7.10), 0 when none is known. The id is
     * remembered so that binding it back by id returns to this very location.
     */
    public static int currentTextureGlId() {
        ResourceLocation rl = st().texture;
        if (rl == null) return 0;
        try {
            int id = net.minecraft.client.Minecraft.getInstance().getTextureManager().getTexture(rl).getId();
            if (id > 0) RawGlTextures.remember(id, rl);
            return id;
        } catch (RuntimeException | LinkageError e) {
            return 0;
        }
    }

    /** glColor4f: components are clamped to [0, 1] as GL did (Thaumcraft's crystals pass 255 / 220; unclamped they wrapped dark). */
    public static void color(float red, float green, float blue, float alpha) {
        red = Math.max(0.0F, Math.min(1.0F, red));
        green = Math.max(0.0F, Math.min(1.0F, green));
        blue = Math.max(0.0F, Math.min(1.0F, blue));
        alpha = Math.max(0.0F, Math.min(1.0F, alpha));
        State s = st();
        if (s.bakeColor == 1) s.bakeColor = 2;
        s.r = red;
        s.g = green;
        s.b = blue;
        s.a = alpha;
        GuiGraphics gui = gui(s);
        if (gui != null) gui.setColor(red, green, blue, alpha);
    }

    /** glGetFloat(GL_CURRENT_COLOR): the colour the legacy code last set (a model that multiplies its own colour by the current one reads it). */
    public static void currentColor(java.nio.FloatBuffer out) {
        State s = st();
        s.bakeColorDep |= s.bakeColor == 1;
        int p = out.position();
        if (out.remaining() < 4) return;
        out.put(p, s.r).put(p + 1, s.g).put(p + 2, s.b).put(p + 3, s.a);
    }

    private static void resetColor(State s) {
        s.r = s.g = s.b = s.a = 1;
    }

    /** glEnable/glDisable(GL_TEXTURE_2D) as the legacy code left it. */
    public static boolean texture2dEnabled() {
        return st().texture2d;
    }

    public static int argb() {
        return argb(st());
    }

    static int argb(State s) {
        if (s.bakeColor == 1) s.bakeColorDep = true;
        return argbQuiet(s);
    }

    /** The current colour without noting that a baked list read it (a draw takes it only for corners without a colour of their own: {@link #color(State, double[])}). */
    static int argbQuiet(State s) {
        return ((int) (s.a * 255) & 255) << 24 | ((int) (s.r * 255) & 255) << 16 | ((int) (s.g * 255) & 255) << 8 | ((int) (s.b * 255) & 255);
    }

    // ------------------------------------------------------------------ emulated GL state and raw geometry

    public static void setTexture2d(boolean on) {
        st().texture2d = on;
    }

    // Texture units. 1.7.10 drew with two: GL_TEXTURE0 (the bound texture) and GL_TEXTURE1 (the lightmap), and legacy code
    // selects one with OpenGlHelper.setActiveTexture / GL13.glActiveTexture before switching GL_TEXTURE_2D or binding. The
    // vanilla idiom (EntityRenderer.disableLightmap, DragonAPI's ReikaRenderHelper.disableEntityLighting) is "lightmap unit,
    // glDisable(GL_TEXTURE_2D), default unit": full-bright drawing. Without units it switched texturing off on the main
    // texture, and ChromatiCraft's Crystal Pylon halo (atlas sprite, additive) drew as an untextured opaque white square.

    /** glActiveTexture(GL_TEXTURE0 + n): later GL_TEXTURE_2D switches and binds apply to that unit. */
    public static void setActiveTexture(int unit) {
        st().activeUnit = Math.max(0, Math.min(31, unit - 33984)); // GL_TEXTURE0
    }

    /** The active texture unit index (0 = GL_TEXTURE0). */
    public static int activeUnit() {
        return st().activeUnit;
    }

    /**
     * A texture legacy code bound on a unit other than the main one: the modern renderer binds its own textures there for its draws (the lightmap),
     * so nothing is bound now; a legacy program's draw binds it on that unit (LegacyProgramShader: its sampler uniforms name the unit). 0 unbinds.
     */
    public static void noteUnitTexture(int texture) {
        State s = st();
        if (s.activeUnit <= 0) return;
        s.unitTextures[s.activeUnit] = texture;
        org.kylebeep.legacyconnector.core.glsl.LegacyPrograms.bindUnit(s.activeUnit, texture == 0 ? null : (Object) texture);
    }

    /** The GL texture legacy code bound on unit {@code unit} (1-31), 0 for none. */
    public static int unitTexture(int unit) {
        return unit > 0 && unit < 32 ? st().unitTextures[unit] : 0;
    }

    /** Whether the active unit is the main texture's (binds and GL_TEXTURE_2D act on the drawn texture). */
    public static boolean onDefaultTextureUnit() {
        return st().activeUnit == 0;
    }

    /** GL_TEXTURE_2D switched on the active unit: the main texture on unit 0, the lightmap on unit 1, ignored elsewhere. */
    public static void setUnitTexture2d(boolean on) {
        State s = st();
        if (s.activeUnit == 0) s.texture2d = on;
        else if (s.activeUnit == 1) s.lightmap = on;
    }

    /**
     * The lightmap unit off, as 1.7.10's EntityRenderer left it for the block outline and RenderWorldLastEvent
     * ({@code disableLightmap} runs before both): Tessellator.setBrightness and the light of a lit draw have no effect there, so
     * overlays such as Thaumcraft's aspect icons (setBrightness(220) over an aura node) stay at full brightness.
     */
    public static void disableLightmap() {
        State s = st();
        s.lightmap = false;
        s.lighting = false; // RenderHelper.disableStandardItemLighting ran there too
    }

    /**
     * The switches as 1.7.10 and 1.12.2 had them when a tick event came. Framebuffer.framebufferRender, the end of every frame, left depth test, lighting, alpha
     * test and blending off, the materials following the colour, and white; EntityRenderer.renderWorld had switched fog and the lightmap off and culling on. After
     * a world that legacy code has drawn inside the event, depth and alpha test are on: renderWorld starts with both and leaves them. {@link #resetState} ends it.
     */
    static void tickState(boolean afterWorld) {
        State s = st();
        s.texture2d = true;
        s.depthTest = s.legacyDepthTest = s.alphaTest = afterWorld;
        s.depthWrite = true;
        s.lighting = s.lightmap = s.blend = s.fog = s.cull = s.cullSet = false;
        s.startCulled = true;
        if (RenderSystem.isOnRenderThread()) org.kylebeep.legacyconnector.core.glsl.LegacyFixedState.glColorMaterial(true);
        resetColor(s);
    }

    /** Begins a tick's own drawing, which may come after the legacy code has chosen its colour and texture unit. */
    static void beginTick() {
        State s = st();
        float r = s.r, g = s.g, b = s.b, a = s.a;
        int unit = s.activeUnit;
        beginWorld(new PoseStack(), Minecraft.getInstance().renderBuffers().bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, KIND_WORLD, true);
        s.activeUnit = unit;
        s.r = r;
        s.g = g;
        s.b = b;
        s.a = a;
    }

    /**
     * The state both old games posted RenderHandEvent in: lightmap, GL lighting and fog off, face culling on. A handler that draws the hand
     * itself switches on what it wants; {@code renderHand} and {@code renderItemInFirstPerson} do so for the game's own hand.
     */
    public static void startHandEvent() {
        disableLightmap();
        setFog(false);
        setCull(true);
    }

    /** The state of DrawBlockHighlightEvent: as for the outline drawn after it, lightmap, GL lighting and alpha test off, face culling on. */
    public static void startHighlightEvent() {
        disableLightmap();
        setAlphaTest(false);
        setCull(true);
    }

    /** glIsEnabled(GL_TEXTURE_2D) for the active unit. */
    public static boolean unitTexture2d() {
        State s = st();
        return s.activeUnit == 0 ? s.texture2d : s.activeUnit == 1 && s.lightmap;
    }

    public static void setBlend(boolean on) {
        State s = st();
        if (on == s.blend) return;
        if (gui(s) != null && (s.blendSrc != 770 || s.blendDst != 771)) flushBatch(s, "blending on or off");
        s.blend = on;
    }

    public static boolean cull() {
        return st().cull;
    }

    /** The culling state for {@link #restoreCull}: {@link #setCull} would turn "as the old game had it" into "switched off by the renderer". */
    public static int saveCull() {
        State s = st();
        return (s.cull ? 1 : 0) | (s.startCulled ? 2 : 0) | (s.cullSet ? 4 : 0);
    }

    /** Puts back what {@link #saveCull} answered. */
    public static void restoreCull(int saved) {
        setCull((saved & 1) != 0);
        State s = st();
        s.startCulled = (saved & 2) != 0;
        s.cullSet = (saved & 4) != 0;
    }

    /**
     * Flushes a screen's batched geometry and puts the emulated depth test back: modern render types switch depth testing
     * on while they draw, and a legacy screen that runs with it off (1.7.10's default) must stay that way. Blending is put
     * back too: the render types switch it off when done, and a blit after them lost its alpha (Thaumonomicon tab shadows
     * drew solid black).
     */
    public static void mcc$flushGui(GuiGraphics gui) {
        State s = st();
        GuiHold.settle();
        gui.flush();
        if (!s.frames.isEmpty()) {
            s.gl.save(LegacyGlState.DEPTH_TEST);
            s.gl.save(LegacyGlState.DEPTH_MASK);
            s.gl.save(LegacyGlState.DEPTH_FUNC);
        }
        if (!s.legacyDepthTest) {
            com.mojang.blaze3d.systems.RenderSystem.disableDepthTest();
            org.lwjgl.opengl.GL11.glDisable(org.lwjgl.opengl.GL11.GL_DEPTH_TEST);
        } else {
            com.mojang.blaze3d.systems.RenderSystem.enableDepthTest();
        }
        // the render types just drawn put the depth function and writes back to theirs: the immediate draw that follows (a blit)
        // runs with the legacy ones (the Thaumonomicon draws its map tiles with GL_GEQUAL; with LEQUAL they failed against the backdrop)
        com.mojang.blaze3d.systems.RenderSystem.depthFunc(s.depthFunc);
        com.mojang.blaze3d.systems.RenderSystem.depthMask(s.depthWrite);
        if (s.blend) {
            if (!s.frames.isEmpty()) {
                s.gl.save(LegacyGlState.BLEND);
                s.gl.save(LegacyGlState.BLEND_FUNC);
            }
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            applyBlend(s.blendSrc, s.blendDst);
        }
    }

    public static boolean depthTest() {
        return st().depthTest;
    }

    /** glEnable(GL_BLEND) as the legacy code left it. */
    public static boolean blendEnabled() {
        return st().blend;
    }

    /** The alpha of the current colour (glColor), 0 to 1. */
    public static float colorAlpha() {
        return st().a;
    }

    /**
     * A screen's legacy code switched the depth test off (glDisable(GL_DEPTH_TEST)): what it draws next goes over everything drawn before,
     * items included. The modern GUI fill and text types depth test whatever the GL state says, so those draws need the no-depth type:
     * Applied Energistics' terminal counts and Forestry's tooltips lay behind the item icons (#359, #382).
     */
    public static boolean mcc$guiDepthOff() {
        State s = st();
        return gui(s) != null && !s.depthTest;
    }

    /** gui.fill in exactly this colour, over everything already drawn when the legacy code runs without depth testing. */
    public static void mcc$fill(GuiGraphics gui, int x1, int y1, int x2, int y2, int color) {
        mcc$unmodulated(gui, () -> {
            if (mcc$guiDepthOff()) gui.fill(net.minecraft.client.renderer.RenderType.guiOverlay(), x1, y1, x2, y2, color);
            else gui.fill(x1, y1, x2, y2, color);
        });
    }

    /**
     * 1.7.10's and 1.12.2's drawRect/drawGradientRect set their own colour, so a glColor4f left behind by earlier drawing never touched them.
     * The modern fill is multiplied by the shader colour at flush time: a pulsing panel (glColor4f(.5,.5,.5,alpha)) turned the
     * black name field of a book binder translucent. The fill is drawn with a white shader colour and flushed before the colour returns.
     */
    public static void mcc$unmodulated(GuiGraphics gui, Runnable draw) {
        float[] before = mcc$beginText(gui);
        try {
            draw.run();
        } finally {
            mcc$endText(gui, before);
        }
    }

    /**
     * A textured rectangle drawn while GL_TEXTURE_2D is off is a flat one in the current colour (a translucent background behind a line of text).
     * True when it was drawn here; false when the texture is on and the caller draws it.
     */
    public static boolean mcc$flat(GuiGraphics gui, float x, float y, float z, int width, int height) {
        if (texture2dEnabled()) return false;
        var pose = gui.pose();
        pose.pushPose();
        pose.translate(x, y, z);
        mcc$fill(gui, 0, 0, width, height, argb());
        pose.popPose();
        return true;
    }

    /**
     * 1.7.10's and 1.12.2's font renderers set glColor to the text's own colour before each string, so a colour left over from earlier drawing never
     * reached the text. The modern text is multiplied by the shader colour, which glColor sets in a screen: a text box's grey made the titles after it
     * dark (Fisk's suit database, #151). Text is drawn with a white shader colour, and the colour set before comes back after it. Null: nothing to undo.
     */
    private static float[] mcc$beginText(GuiGraphics gui) {
        float[] c = com.mojang.blaze3d.systems.RenderSystem.getShaderColor();
        if (c[0] == 1.0F && c[1] == 1.0F && c[2] == 1.0F && c[3] == 1.0F) return null;
        float[] before = c.clone();
        gui.flush();
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        return before;
    }

    private static void mcc$endText(GuiGraphics gui, float[] before) {
        if (before == null) return;
        gui.flush();
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(before[0], before[1], before[2], before[3]);
    }

    /** gui.drawString (same return value), see-through when the legacy code runs without depth testing. */
    /**
     * The modern font draws a text 0.03 above its shadow, and both write depth. 1.7.10 and 1.12.2 drew them at one depth, so a rectangle drawn at the same depth
     * afterwards covered the text; with the letters above it only the shadow was (the mark of a selected text left its letters out). The step is made too
     * small for the depth buffer here, unless the text is tilted: its shadow and letters would fight for the pixels they share.
     */
    private static int mcc$drawLevel(GuiGraphics gui, boolean shadow, java.util.function.IntSupplier text) {
        if (!shadow || !mcc$level(gui.pose().last().pose())) return text.getAsInt();
        gui.pose().pushPose();
        try {
            gui.pose().last().pose().scale(1.0F, 1.0F, LEVEL);
            return text.getAsInt();
        } finally {
            gui.pose().popPose();
        }
    }

    /** What the depth of a level text is scaled by: 0.03 of it is far below a step of the depth buffer of a screen (20000 deep in 24 bits). */
    static final float LEVEL = 1.0F / 1024.0F;

    /** Every point of a text drawn with the matrix has the same depth. */
    static boolean mcc$level(org.joml.Matrix4f pose) {
        return pose.m02() == 0.0F && pose.m12() == 0.0F;
    }

    /** {@link #mcc$drawString(GuiGraphics, net.minecraft.client.gui.Font, String, int, int, int, boolean)} for styled text (a legacy font renderer's unicode flag). */
    public static int mcc$drawString(GuiGraphics gui, net.minecraft.client.gui.Font font, net.minecraft.util.FormattedCharSequence text, int x, int y, int argb, boolean shadow) {
        float[] tint = mcc$beginText(gui);
        try {
        if (!mcc$guiDepthOff()) return mcc$drawLevel(gui, shadow, () -> gui.drawString(font, text, x, y, argb, shadow));
        if (org.kylebeep.legacyconnector.client.hud.HudLayout.measuring) {
            org.kylebeep.legacyconnector.client.hud.HudLayout.mark(gui.pose().last().pose(), x, y, x + font.width(text), y + 9);
        }
        int end = font.drawInBatch(text, x, y, argb, shadow, gui.pose().last().pose(), gui.bufferSource(),
                net.minecraft.client.gui.Font.DisplayMode.SEE_THROUGH, 0, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT);
        gui.flush();
        return end;
        } finally {
            mcc$endText(gui, tint);
        }
    }

    public static int mcc$drawString(GuiGraphics gui, net.minecraft.client.gui.Font font, String text, int x, int y, int argb, boolean shadow) {
        float[] tint = mcc$beginText(gui);
        try {
        if (!mcc$guiDepthOff()) return mcc$drawLevel(gui, shadow, () -> gui.drawString(font, text, x, y, argb, shadow));
        if (org.kylebeep.legacyconnector.client.hud.HudLayout.measuring) {
            org.kylebeep.legacyconnector.client.hud.HudLayout.mark(gui.pose().last().pose(), x, y, x + font.width(text), y + 9);
        }
        int end = font.drawInBatch(text, x, y, argb, shadow, gui.pose().last().pose(), gui.bufferSource(),
                net.minecraft.client.gui.Font.DisplayMode.SEE_THROUGH, 0, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT);
        gui.flush();
        return end;
        } finally {
            mcc$endText(gui, tint);
        }
    }

    /** gui.drawString of a visual-order text (same return value), see-through when the legacy code runs without depth testing. */
    public static int mcc$drawString(GuiGraphics gui, net.minecraft.client.gui.Font font, net.minecraft.util.FormattedCharSequence text, float x, float y,
            int argb, boolean shadow) {
        float[] tint = mcc$beginText(gui);
        try {
        if (!mcc$guiDepthOff()) return mcc$drawLevel(gui, shadow, () -> gui.drawString(font, text, x, y, argb, shadow));
        int end = font.drawInBatch(text, x, y, argb, shadow, gui.pose().last().pose(), gui.bufferSource(),
                net.minecraft.client.gui.Font.DisplayMode.SEE_THROUGH, 0, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT);
        gui.flush();
        return end;
        } finally {
            mcc$endText(gui, tint);
        }
    }

    /** gui.drawString of a plain text at float coordinates, see-through when the legacy code runs without depth testing. */
    public static int mcc$drawString(GuiGraphics gui, net.minecraft.client.gui.Font font, String text, float x, float y, int argb, boolean shadow) {
        float[] tint = mcc$beginText(gui);
        try {
        if (!mcc$guiDepthOff()) return mcc$drawLevel(gui, shadow, () -> gui.drawString(font, text, x, y, argb, shadow));
        int end = font.drawInBatch(text, x, y, argb, shadow, gui.pose().last().pose(), gui.bufferSource(),
                net.minecraft.client.gui.Font.DisplayMode.SEE_THROUGH, 0, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT);
        gui.flush();
        return end;
        } finally {
            mcc$endText(gui, tint);
        }
    }

    /**
     * The depth state a legacy screen starts with, as 1.7.10's EntityRenderer handed it to drawScreen: a cleared depth buffer (the held
     * item's depth must not keep the backdrop off it) and the depth test on with GL_LEQUAL and depth writes. Screens rely on it: the
     * achievement-style maps (vanilla's, the Thaumonomicon's) draw the backdrop at z=0, their map tiles behind it at z=-200 with GL_GEQUAL
     * (so tiles write depth only inside the map), then the connection lines and nodes with GL_LEQUAL, which clips them to the map; with
     * the test off nothing wrote depth and the lines ran out of the book frame over the whole screen. GL_CULL_FACE is on as well: renderWorld
     * switched it on again at its end (a machine drawn in a handbook showed the inside of its rear walls, cut off by the page).
     */
    public static void mcc$beginScreenDepth() {
        State s = st();
        com.mojang.blaze3d.systems.RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, net.minecraft.client.Minecraft.ON_OSX);
        s.legacyDepthTest = true;
        s.depthTest = true;
        s.depthFunc = 515; // GL_LEQUAL
        s.depthWrite = true;
        s.cull = true;
        s.cullFace = 1029; // GL_BACK
        s.frontFace = 2305; // GL_CCW
        s.mirrored = false;
        com.mojang.blaze3d.systems.RenderSystem.enableDepthTest();
        org.lwjgl.opengl.GL11.glEnable(org.lwjgl.opengl.GL11.GL_DEPTH_TEST); // the state cache can be out of step with GL
        com.mojang.blaze3d.systems.RenderSystem.depthFunc(515);
        com.mojang.blaze3d.systems.RenderSystem.depthMask(true);
    }

    /**
     * The depth test legacy code has asked for, as the real GL state immediate draws (blits) run with: a legacy screen starts
     * with it off as in 1.7.10, while batched legacy geometry keeps the depth-tested GUI types it always drew with.
     */
    public static boolean mcc$legacyDepthTest() {
        return st().legacyDepthTest;
    }

    public static void mcc$setLegacyDepthTest(boolean on) {
        st().legacyDepthTest = on;
    }

    public static void setDepthTest(boolean on) {
        State s = st();
        s.legacyDepthTest = on;
        s.depthTest = on;
    }

    /**
     * A blend factor with a separate alpha factor (glBlendFuncSeparate): the colour factor in the low 16 bits, the alpha factor + 1 above,
     * so every place that carries the emulated blend function (render type keys, baked lists, pushed attributes) carries both. Without
     * the alpha factors, a mask drawn to carve a framebuffer's alpha while keeping its colour (ZERO, ONE / ZERO, ONE_MINUS_SRC_ALPHA:
     * The Betweenlands' sky rifts) was alpha blended into the colour and the alpha never changed.
     */
    /**
     * The blend part of a stated render type key that carries no blend function. Not "negative": a packed function whose alpha factor is a
     * constant one (GL_CONSTANT_ALPHA 0x8003 and up) has bit 31 set, and was taken for "no blend function", so it drew with alpha blending.
     */
    private static final int NO_BLEND = -1;

    public static int packBlend(int rgb, int alpha) {
        return rgb == alpha ? rgb : rgb & 0xFFFF | alpha + 1 << 16;
    }

    public static int blendRgb(int packed) {
        return packed & 0xFFFF;
    }

    public static int blendAlpha(int packed) {
        return packed >>> 16 == 0 ? packed & 0xFFFF : (packed >>> 16) - 1;
    }

    /** Sets a (possibly packed, see {@link #packBlend}) blend function on the host. */
    public static void applyBlend(int src, int dst) {
        if ((src | dst) >>> 16 == 0) RenderSystem.blendFunc(src, dst);
        else RenderSystem.blendFuncSeparate(blendRgb(src), blendRgb(dst), blendAlpha(src), blendAlpha(dst));
    }

    public static void setBlendFunc(int src, int dst) {
        State s = st();
        if (src == s.blendSrc && dst == s.blendDst) return;
        // what a screen batched was drawn with the previous function (the function travels with the render type, see stated)
        if (s.blend && gui(s) != null) flushBatch(s, "the blend function");
        s.blendSrc = src;
        s.blendDst = dst;
        // GL_ONE; with the default constant colour (0) one minus that constant is one too (Advanced Lightsabers' blade glow and lightning)
        int rgbDst = blendRgb(dst);
        s.additive = rgbDst == 1 || rgbDst == 32770 || rgbDst == 32772;
        s.additiveAlpha = s.additive && blendRgb(src) == 770; // GL_SRC_ALPHA
    }

    /** glBlendFuncSeparate: the alpha channel takes its own factors (packed, see {@link #packBlend}). */
    public static void setBlendFunc(int src, int dst, int srcA, int dstA) {
        setBlendFunc(packBlend(src, srcA), packBlend(dst, dstA));
    }

    /** GL_BLEND_SRC: the colour factor. */
    public static int blendSrc() {
        return blendRgb(st().blendSrc);
    }

    /** GL_BLEND_DST: the colour factor. */
    public static int blendDst() {
        return blendRgb(st().blendDst);
    }

    public static void setPointSize(float size) {
        if (size > 0.0F) st().pointSize = size;
    }

    public static float pointSize() {
        return st().pointSize;
    }

    /** A list being replayed changes state that {@link BakeState} does not compare (fog, lights, materials): it is not baked, or its later calls would lose the change. */
    public static void mcc$changesUncompared() {
        st().gl.changes++;
    }

    /** {@link #mcc$changesUncompared} for state whose change matters to nobody but a list being baked now. */
    private static void uncomparedWhileBaking(State s) {
        if (s.bakeColor != 0) s.gl.changes++;
    }

    /** {@code glEnable(GL_LINE_STIPPLE)}: the dots are window pixels, so a display list that switches it on is not baked. */
    public static void setLineStipple(boolean on) {
        State s = st();
        if (on) s.gl.changes++;
        s.lineStipple = on;
    }

    /** {@code glLineStipple}: GL keeps the factor within 1 to 256 and 16 bits of the pattern. */
    public static void setLineStipple(int factor, int pattern) {
        State s = st();
        s.stippleFactor = Math.max(1, Math.min(256, factor));
        s.stipplePattern = pattern & 0xFFFF;
    }

    /** {@code glEnable(GL_COLOR_LOGIC_OP)}: the render types switch the logic op off when they are set up, so the type of the draw carries it. */
    public static void setLogic(boolean on) {
        State s = st();
        if (on) s.gl.changes++;
        s.logic = on;
    }

    public static void setLogicOp(int op) {
        if (op >= 5376 && op <= 5391) st().logicOp = op;
    }

    public static boolean logic() {
        return st().logic;
    }

    public static boolean lineStipple() {
        return st().lineStipple;
    }

    /** What GL answers for GL_LINE_WIDTH: the width the mod set last, 1 where it set none. */
    public static float lineWidth() {
        float width = st().lineWidth;
        return width <= 0.0F ? LineStrip.LEFT_BY_THE_GAME : width;
    }

    public static void setLineWidth(float width) {
        st().lineWidth = width;
        if (RenderSystem.isOnRenderThread()) RenderSystem.lineWidth(width);
    }

    private record Slot(SlotLight light, SlotLight.Lights old, boolean lighting, boolean lightmap) {}

    /**
     * An item starts drawing in a slot: its surfaces get the brightness the old slot lights gave them ({@link SlotLight}). GL lighting is on for a
     * block-like item and off for a flat one ({@code lit}), and the lightmap unit is off, as in every screen and the hotbar: the brightness a renderer
     * gives its vertices for the world (setBrightness, setLightmapTextureCoords) has no effect. Returns what {@link #endSlotItem} puts back (an item
     * renderer may draw another slot item).
     */
    public static Object beginSlotItem(boolean lit) {
        State s = st();
        Slot before = new Slot(s.slotLight, s.oldLights, s.lighting, s.lightmap);
        s.slotLight = s.slotLight != null ? s.slotLight : SlotLight.current();
        s.oldLights = null;
        s.lighting = lit;
        s.lightmap = false;
        return before;
    }

    public static void endSlotItem(Object before) {
        State s = st();
        Slot b = (Slot) before;
        s.slotLight = b.light;
        s.oldLights = b.old;
        s.lighting = b.lighting;
        s.lightmap = b.lightmap;
    }

    /** The lights of the slot a legacy renderer is drawing now, or null. */
    static SlotLight slotLight() {
        return st().slotLight;
    }

    /** The old lights lit surfaces are drawn with now. */
    static SlotLight.Lights oldLights() {
        return oldLights(st());
    }

    private static SlotLight.Lights oldLights(State s) {
        return s.oldLights != null ? s.oldLights : SlotLight.itemLights();
    }

    /** The lights the shader has where the old game had others: in slots, and in screens whose code set the lighting; else null. */
    private static SlotLight shaderLight(State s) {
        return shaderLight(s, placedLights(s));
    }

    /** Whether lights a mod set itself light what it draws now, as GL did; else the shader's own lights do. */
    static boolean followsOwnLights(State s) {
        return s.oldLights != null && shaderLight(s) != null;
    }

    private static SlotLight shaderLight(State s, SlotLight.Lights placed) {
        if (gui(s) == null) return s.slotLight != null || placed == null ? s.slotLight : SlotLight.inWorld();
        return s.guiLighting && RenderSystem.isOnRenderThread() ? SlotLight.current() : null;
    }

    /**
     * The lights a lit surface of a world draw takes as GL gave them ({@link GlNormals}), not as the level's shader does: the GUI lights legacy code set, under
     * any matrix; and for a slot icon under a flattened matrix those the mod set there, else the level's. Null for all other draws.
     */
    private static SlotLight.Lights placedLights(State s) {
        if (!s.lighting || !s.worldGuiLights && !s.guiItemInWorld || s.capture != null || gui(s) != null || s.slotLight != null) return null;
        if (s.worldGuiLights) return oldLights(s);
        PoseStack p = pose(s);
        if (p == null || !GlNormals.stretched(p.last())) return null;
        return s.oldLights != null ? s.oldLights : SlotLight.WORLD;
    }

    /** In the world under {@link #placedLights} GL lit by normals of the matrix's own length: the consumer works them out from the matrix. */
    private static VertexConsumer slotNormals(State s, VertexConsumer buffer, SlotLight slot) {
        SlotLight.Lights placed = placedLights(s);
        return placed == null ? new SlotNormalConsumer(buffer, slot, s.lighting, oldLights(s))
                : new SlotNormalConsumer(buffer, slot, placed, pose(s), s.rescaleNormal, s.normalizeNormals);
    }

    /**
     * A buffer the game's own code draws block or item quads to, for legacy code in the middle of a drawing of its own: the quads take the old light, as
     * the legacy vertices beside them do (in a slot or screen the old lights', with GL lighting off the full light).
     */
    public static VertexConsumer legacyLit(VertexConsumer buffer) {
        State s = st();
        if (s.frames.isEmpty() || s.capture != null || !RenderSystem.isOnRenderThread()) return buffer;
        // a buffer of modelBuffer() has it already
        if (buffer instanceof SlotNormalConsumer || buffer instanceof UnlitNormalConsumer || buffer instanceof TextureMatrixConsumer) return buffer;
        SlotLight slot = shaderLight(s);
        if (slot != null) return slotNormals(s, buffer, slot);
        return s.lighting || gui(s) != null ? buffer : new UnlitNormalConsumer(buffer, unlitNormal(s));
    }

    /** Draws a slot icon with the world's renderer ({@code RenderItem.renderItemIntoGUI} outside a screen): under a flattened matrix it is lit as GL lit it. */
    public static void guiItemInWorld(Runnable item) {
        State s = st();
        boolean before = s.guiItemInWorld;
        s.guiItemInWorld = true;
        try {
            item.run();
        } finally {
            s.guiItemInWorld = before;
        }
    }

    /** {@link #buffers} through {@link #legacyLit}. */
    public static MultiBufferSource legacyLitBuffers() {
        return legacyLit(buffers());
    }

    /** Buffers whose quads take the old light. A legacy renderer that is handed them draws to the plain ones, its vertices have it already. */
    private record LitBuffers(MultiBufferSource plain) implements MultiBufferSource {
        @Override
        public VertexConsumer getBuffer(RenderType type) {
            return legacyLit(plain.getBuffer(type));
        }
    }

    static MultiBufferSource legacyLit(MultiBufferSource buffers) {
        return buffers == null || buffers instanceof LitBuffers ? buffers : new LitBuffers(buffers);
    }

    private static MultiBufferSource plain(MultiBufferSource buffers) {
        return buffers instanceof LitBuffers lit ? lit.plain : buffers;
    }

    /**
     * RenderHelper's lights switched on: GL turned them by the model-view matrix of the call and kept them there. Followed in slots and screens, and
     * in the world for the GUI lights; the standard lights there are the level's own, where the old game had them.
     */
    public static void standardLights(boolean slotLights) {
        setLighting(true);
        State s = st();
        s.smooth = false; // the original ends with glShadeModel(GL_FLAT)
        PoseStack p = pose(s);
        if (gui(s) == null && s.slotLight == null) {
            s.worldGuiLights = slotLights && p != null;
            // the standard lights are the level's own, but under a flattened matrix a mod puts them where they suit the icon it draws next
            s.oldLights = p == null ? null : slotLights ? SlotLight.Lights.underGui(p.last().pose())
                    : GlNormals.stretched(p.last()) ? SlotLight.Lights.under(p.last().pose()) : null;
            return;
        }
        if (p == null) return;
        org.joml.Matrix4f m = p.last().pose();
        s.oldLights = slotLights ? SlotLight.Lights.underGui(m) : SlotLight.Lights.under(m);
    }

    /** GL_RESCALE_NORMAL. */
    public static void setRescaleNormal(boolean on) {
        State s = st();
        s.rescaleNormal = on;
        s.shortNormal = null;
    }

    /** GL_NORMALIZE. */
    public static void setNormalizeNormals(boolean on) {
        st().normalizeNormals = on;
    }

    public static boolean normalizeNormals() {
        return st().normalizeNormals;
    }

    /**
     * GL's current normal, which lights a draw that brings none. Only one shorter than one under GL_RESCALE_NORMAL is kept: the arrow renderer and
     * all that copy it (IC2 Classic's laser) scale by 0.05625 and set a normal of that length, which rescaling leaves as short as it is, so the
     * arrow took the ambient light only, the same on every side. By its faces' own normals one side came out bright, and its two crossed sheets,
     * each drawn from both sides, flickered between bright and dark (#233).
     */
    public static void currentNormal(float x, float y, float z) {
        State s = st();
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        s.shortNormal = s.rescaleNormal && length > 1.0E-4F && length < 0.95F ? new float[] {x / length, y / length, z / length, length} : null;
    }

    /** Whether a draw without a normal of its own is lit by a current one that a copy would not hold (see {@link #currentNormal}). */
    static boolean litByCurrentNormal() {
        return st().shortNormal != null;
    }

    /** The normal, as long as GL had it, of a draw without one of its own; null for the usual way. */
    static org.joml.Vector3f shortNormal(State s, PoseStack.Pose pose) {
        float[] n = s.shortNormal;
        // a baked list is drawn again under another normal
        if (n == null || !s.noOwnNormal || s.bakeColor != 0) return null;
        return pose.transformNormal(n[0], n[1], n[2], new org.joml.Vector3f()).normalize(n[3]);
    }

    public static void setLighting(boolean on) {
        State s = st();
        s.lighting = on;
        if (gui(s) != null) s.guiLighting = true;
    }

    /**
     * The vertical field of view in degrees of the game's own world projection (the one in force before legacy code replaced it), NaN when that
     * is not a perspective projection. A legacy renderer that sets up its own projection (LOTR's cloud renderer: glLoadIdentity, then
     * gluPerspective with {@code EntityRenderer.getFOVModifier}) must get the angle the world is drawn with this frame, including the
     * game's smoothing of sprint/speed changes; a separately computed value made the clouds slide against the terrain while the FOV changed.
     */
    public static float worldFovDegrees() {
        if (!RenderSystem.isOnRenderThread()) return Float.NaN;
        State s = st();
        org.joml.Matrix4f p = s.projection != null ? s.savedProjection : RenderSystem.getProjectionMatrix();
        if (p == null || Math.abs(p.m23() + 1.0F) > 1.0E-3F || Math.abs(p.m33()) > 1.0E-3F || !(p.m11() > 0.0F)) return Float.NaN;
        return (float) Math.toDegrees(2.0D * Math.atan(1.0D / p.m11()));
    }

    /**
     * The old ItemRenderer.renderItemInFirstPerson switched the standard lights on itself and set a white colour, whatever was drawn before it: a hand drawn
     * a second time in a frame (by a mod that draws something over it) is lit like the first, also after another mod's drawing left the lights off.
     */
    public static void beginHeldItems() {
        standardLights(false);
        color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** It switched them off at its end. */
    public static void endHeldItems() {
        setLighting(false);
    }

    /** The legacy GL_LIGHTING state, including screen renderers that deliberately disable item shading. */
    public static boolean isLightingEnabled() {
        return st().lighting;
    }

    /**
     * A mod's own font starts drawing a text of the game (an item's tooltip or count). The old game had switched GL lighting off for those; the letters are
     * geometry here, and lit they took the brightness of a face of the last block drawn (tooltips at 55 %, #293). {@link #endFont} ends it
     * with what this returns.
     */
    public static boolean beginFont(PoseStack pose, MultiBufferSource buffers, int light) {
        beginWorld(pose, buffers, light, OverlayTexture.NO_OVERLAY);
        boolean before = isLightingEnabled();
        setLighting(false);
        return before;
    }

    public static void endFont(boolean lighting) {
        setLighting(lighting);
        end();
    }

    /**
     * What {@code glIsEnabled} answers for GL_LIGHTING, GL_FOG and GL_ALPHA_TEST: renderers ask, switch it off for an effect and switch it back
     * on only if it was on. Screens began with lighting and fog off in the old game.
     */
    public static boolean fixedFunctionEnabled(int cap) {
        State s = st();
        return switch (cap) {
            case 2896 -> s.lighting && (gui(s) == null || s.guiLighting);
            case 2912 -> s.fog && gui(s) == null;
            case 3008 -> s.alphaTest;
            default -> false;
        };
    }

    /**
     * What {@code glGet} answers for state legacy code set here, NaN for state this layer does not hold. A renderer reads the value, sets its own and
     * writes the old one back: answered with 0, the alpha function was no function when it came back and the renderer's own test stayed on for
     * everything after it. Blend and depth state exist in the real context too, but the render types change it there as they draw; that context is
     * asked outside a legacy frame only.
     */
    public static float tracked(int pname) {
        State s = st();
        switch (pname) {
            case 0x0BC1: return s.alphaFunc; // GL_ALPHA_TEST_FUNC
            case 0x0BC2: return s.alphaRef; // GL_ALPHA_TEST_REF
            case 0x0B54: return s.smooth ? 0x1D01 : 0x1D00; // GL_SHADE_MODEL
            case 0x0BA0: return s.matrixMode; // GL_MATRIX_MODE
            case 0x0B40: return s.polygonFront; // GL_POLYGON_MODE
            case 0x0C40: return org.kylebeep.legacyconnector.core.glsl.RenderModes.mode(); // GL_RENDER_MODE
            case 0x0D70: return org.kylebeep.legacyconnector.core.glsl.RenderModes.nameDepth(); // GL_NAME_STACK_DEPTH
            case 0x0D37: return 64; // GL_MAX_NAME_STACK_DEPTH
            case GL_FOG_COORD_SRC: return s.fogCoord ? GL_FOG_COORD : 0x8452; // GL_FRAGMENT_DEPTH
            case LegacyFog.GL_FOG_START, LegacyFog.GL_FOG_END, LegacyFog.GL_FOG_DENSITY, LegacyFog.GL_FOG_MODE: return LegacyFog.current(pname);
            default:
        }
        float pixels = PixelTransfer.get(pname);
        if (Float.isNaN(pixels)) pixels = PixelDraws.get(pname);
        if (!Float.isNaN(pixels)) return pixels;
        if (s.frames.isEmpty()) return Float.NaN;
        return switch (pname) {
            case 0x0BE2 -> s.blend ? 1 : 0; // GL_BLEND
            case 0x0B71 -> s.legacyDepthTest ? 1 : 0; // GL_DEPTH_TEST
            case 0x0B72 -> s.depthWrite ? 1 : 0; // GL_DEPTH_WRITEMASK
            case 0x0B74 -> s.depthFunc; // GL_DEPTH_FUNC
            // the old game drew with it on; that this layer draws a context's model boxes from both sides until told otherwise is not the mod's business
            case 0x0B44 -> s.cull || !s.cullSet ? 1 : 0; // GL_CULL_FACE
            case 0x0B45 -> s.cullFace; // GL_CULL_FACE_MODE
            case 0x0B46 -> frontFaceSet(s); // GL_FRONT_FACE
            default -> Float.NaN;
        };
    }

    /** Light set through OpenGlHelper.setLightmapTextureCoords / Tessellator.setBrightness (-1 = context light). */
    public static void setForcedLight(int packed) {
        st().forcedLight = packed;
    }

    /** The lightmap coordinates of the next vertex of an array draw (0 to 240 each); they last until the draw ends. */
    public static void arrayLight(float block, float sky) {
        State s = st();
        if (!s.lightmap) return; // the unit's texture is off: drawn fully lit
        s.immediate.light(Math.max(0, Math.min(240, (int) block)) | Math.max(0, Math.min(240, (int) sky)) << 16);
    }

    public static int vertexLight() {
        return vertexLight(st());
    }

    static int vertexLight(State s) {
        if (!s.lightmap) return LightTexture.FULL_BRIGHT;
        if (s.forcedLight >= 0) return s.forcedLight;
        Frame f = s.frames.peek();
        return f == null ? LightTexture.FULL_BRIGHT : f.light;
    }

    /** Buffer for raw legacy geometry (Tessellator, glBegin), chosen from the emulated texture and blend state. */
    public static VertexConsumer geometryBuffer() {
        return geometryBuffer(st());
    }

    /**
     * Geometry a screen draws into the depth buffer only (colour writes off, depth writes on): a clip frame as OpenComputers' manual
     * and JourneyMap's minimap draw. When the legacy alpha test is disabled the full primitive must write depth even for transparent
     * texels; when it uses the usual vanilla alpha cutoff, the bound texture determines which fragments enter the depth buffer.
     */
    private static boolean depthOnlyMask(State s) {
        return s.colorWrite == 0 && s.depthWrite && s.depthTest && gui(s) != null;
    }

    // The dedicated shader implements the usual GL_GREATER, 0.1 alpha test; any other comparison is drawn by LegacyFixedFunction.
    private static boolean texturedDepthMask(State s) {
        return LegacyDepthMaskShader.available() && depthOnlyMask(s) && s.texture2d && s.alphaTest && s.alphaFunc != 519;
    }

    public static void setFog(boolean enabled) {
        st().fog = enabled;
    }

    public static boolean rescaleNormal() {
        return st().rescaleNormal;
    }

    public static boolean mcc$texGenEnabled(int coord) {
        return st().texGenOn[coord];
    }

    public static void setAlphaTest(boolean enabled) {
        State s = st();
        if (s.alphaTest == enabled) return;
        if (gui(s) != null) flushBatch(s, "the alpha test");
        s.alphaTest = enabled;
    }

    public static void setAlphaFunc(int func, float ref) {
        State s = st();
        if (s.alphaFunc == func && s.alphaRef == ref) return;
        if (gui(s) != null) flushBatch(s, "the alpha test");
        s.alphaFunc = func;
        s.alphaRef = Math.max(0.0f, Math.min(1.0f, ref));
    }

    private static final boolean SKY_DEBUG = System.getenv("LC_DEBUG") != null;
    private static final java.util.Set<String> SKY_SEEN = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static VertexConsumer geometryBuffer(State s) {
        s.carriesMasks = false;
        s.whiteTextured = false;
        boolean gui = gui(s) != null;
        if (depthOnlyMask(s)) return buffers(s).getBuffer(texturedDepthMask(s)
                ? stated(s, LegacyRenderTypes.guiDepthMask(s.texture), LegacyFixedFunction.Kind.LIT) : stated(s, RenderType.debugQuads()));
        ResourceLocation texture = s.texture;
        MultiBufferSource buffers = orderedBuffers(s);
        if (SKY_DEBUG) {
            Frame sf = s.frames.peek();
            if (sf != null && sf.kind == KIND_SKY && SKY_SEEN.add(texture + "|" + s.blend + s.additive + s.additiveAlpha + s.depthTest + s.fog + s.texture2d + "|" + (int) (s.a * 10)))
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/SkyDebug").info("sky geometry: texture {} blend {} additive {} additiveAlpha {} depthTest {} depthWrite {} fog {} tex2d {} colour {} {} {} {}",
                        texture, s.blend, s.additive, s.additiveAlpha, s.depthTest, s.depthWrite, s.fog, s.texture2d, s.r, s.g, s.b, s.a);
        }
        if (!gui && IrisState.overridingShaders()) {
            VertexConsumer shaderPack = shaderPackBuffer(s, buffers, texture);
            if (shaderPack != null) return shaderPack;
        }
        // Legacy sky geometry (a mod's sky renderer: End-style sky cubes, void/horizon boxes, celestials) never wrote depth in 1.7.10
        // (renderSky ran with glDepthMask(false)) and is unlit. The object types below write depth: a sky cube of radius 100 then hid
        // all terrain beyond 100 blocks (Mystcraft's End-sky ages looked like a small box). Same as the shader-pack path.
        // A GL_ONE blend function blends only while GL_BLEND is on: a sky renderer that drew its sun additively and then switched
        // blending off for its below-horizon box kept the function, and that box (untextured, "additive") went to the lightning type,
        // which writes depth: under the horizon everything more than a few blocks below the eye vanished behind it (caves showed sky).
        // Additive sky geometry with blending on gets an additive sky type, also without depth writes.
        Frame skyFrame = gui ? null : s.frames.peek();
        if (skyFrame != null && skyFrame.kind == KIND_SKY) {
            if (!(s.additive && s.blend)) {
                return buffers.getBuffer(s.texture2d ? skyStated(s, LegacyRenderTypes.skyTextured(texture, s.blend))
                        : stated(s, s.fog ? LegacyRenderTypes.skyUntexturedFogged(LegacyFog.skyFog()) : LegacyRenderTypes.skyUntextured()));
            }
            if (!s.texture2d) return buffers.getBuffer(stated(s, LegacyRenderTypes.skyUntexturedAdditive(s.additiveAlpha)));
            // a moon or star box drawn with GL_ONE: the world's additive types fogged it away at night
            return buffers.getBuffer(skyStated(s, LegacyRenderTypes.skyTexturedAdditive(texture, s.additiveAlpha)));
        }
        // GL_BLEND off: no blending whatever the function or the alpha (an additive function or a translucent colour drew solid in GL 1.x)
        boolean additive = s.additive && s.blend;
        if (gui && additive && s.texture2d) return buffers.getBuffer(stated(s, LegacyRenderTypes.guiAdditive(texture), LegacyFixedFunction.Kind.TEX));
        // a screen drawing with GL lighting off (Thaumcraft's aspect icons): the lit entity shader dimmed it
        // and a flat screen quad without a normal of its own, lighting or not: GUI item lighting left on by drawing items (the
        // Thaumonomicon's frame after its research icons) made the lit shader draw it black
        if (gui && (!s.lighting || s.flatGuiQuad) && s.texture2d && s.depthTest)
            return buffers.getBuffer(stated(s, s.blend ? LegacyRenderTypes.guiUnlit(texture) : LegacyRenderTypes.guiUnlitSolid(texture), LegacyFixedFunction.Kind.TEX));
        // Match the unlit GUI path with depth disabled as well, while preserving the blend mode and existing additive paths.
        if (gui && (!s.lighting || s.flatGuiQuad) && s.texture2d && !s.depthTest && !additive)
            return buffers.getBuffer(stated(s, LegacyRenderTypes.guiUnlitNoDepth(texture, s.blend), LegacyFixedFunction.Kind.TEX));
        if (s.blend && s.additiveAlpha && s.texture2d)
            return buffers.getBuffer(stated(s, LegacyRenderTypes.additiveAlpha(texture, s.depthTest), LegacyFixedFunction.Kind.EYES));
        if (!s.depthTest && !additive) {
            if (!s.texture2d) return buffers.getBuffer(stated(s, s.blend ? LegacyRenderTypes.untexturedNoDepth() : LegacyRenderTypes.untexturedSolidNoDepth(),
                    LegacyFixedFunction.Kind.COLOR));
            if (s.blend && !s.lighting && !s.lightmap)
                return buffers.getBuffer(stated(s, LegacyRenderTypes.translucentUnlitNoDepth(texture), LegacyFixedFunction.Kind.EYES));
            return buffers.getBuffer(stated(s, s.blend ? LegacyRenderTypes.translucentNoDepth(texture) : LegacyRenderTypes.cutoutNoDepth(texture),
                    LegacyFixedFunction.Kind.LIT));
        }
        if (!s.texture2d) {
            if (additive) return buffers.getBuffer(stated(s, RenderType.lightning(), LegacyFixedFunction.Kind.LIGHTNING));
            // GL lit faces without a texture like any other: the plain colour types have no normal and no light, and every side of a model came out the
            // same flat colour (#787). As model boxes do; a draw that sets no normal keeps the plain colour, and a mod's own program does its own lighting
            if (!gui && s.lighting && s.ownNormal && org.kylebeep.legacyconnector.core.glsl.LegacyPrograms.currentUsable() == null) {
                s.whiteTextured = true;
                return buffers.getBuffer(stated(s, s.blend ? LegacyRenderTypes.translucent(WHITE_TEXTURE, false) : RenderType.entityCutoutNoCull(WHITE_TEXTURE),
                        LegacyFixedFunction.Kind.LIT));
            }
            return buffers.getBuffer(stated(s, s.blend ? LegacyRenderTypes.untextured() : LegacyRenderTypes.untexturedSolid(), LegacyFixedFunction.Kind.COLOR));
        }
        if (additive) return buffers.getBuffer(stated(s, LegacyRenderTypes.additiveCutout(texture), LegacyFixedFunction.Kind.LIT));
        return buffers.getBuffer(stated(s, s.blend ? LegacyRenderTypes.translucent(texture, false) : RenderType.entityCutoutNoCull(texture), LegacyFixedFunction.Kind.LIT));
    }

    /**
     * World geometry while an Iris shader pack is in use ({@code render.irisCompat}), or null for the normal choice. In the shadow
     * pass (legacy tile entity and entity renderers run again, drawn from the sun) geometry drawn without a depth test (overlays
     * through walls) and additive light (glows, beams, halos) is left out: it is no surface, and in the shadow map it cast
     * shadows over everything. Sky renderers draw with the sky shaders, particles with the particle shader and additive light
     * with the beacon beam shader, which Iris maps to the gbuffers programs a pack has for them (see LegacyRenderTypes).
     */
    private static VertexConsumer shaderPackBuffer(State s, MultiBufferSource buffers, ResourceLocation texture) {
        if (IrisState.compatShadowPass() && (!s.depthTest || s.additive)) return DISCARD;
        Frame f = s.frames.peek();
        int kind = f == null ? KIND_WORLD : f.kind;
        if (kind == KIND_SKY) {
            RenderType sky = packSky(texture, s.texture2d, s.blend, s.additive, s.additiveAlpha);
            return buffers.getBuffer(s.texture2d ? packStated(s, sky) : stated(s, sky));
        }
        if (s.additive && s.blend && packItem(s) && !IrisState.blockEntityPhase()) {
            s.whiteTextured = !s.texture2d;
            return itemGlow(s, buffers, statedState(s, LegacyRenderTypes.itemGlow(s.texture2d ? texture : WHITE_TEXTURE, s.additiveAlpha,
                    !s.additiveAlpha || s.depthTest), true));
        }
        if (s.texture2d && s.additive && s.blend) return packGlow(s, buffers, texture, true);
        if (kind == KIND_PARTICLES && s.texture2d && s.depthTest) return buffers.getBuffer(packStated(s, LegacyRenderTypes.particle(texture, s.blend)));
        return null;
    }

    /** Sky geometry under a shader pack blends as without one: a sun on a black picture, added with GL_ONE, was a black square when blended by its alpha. */
    static RenderType packSky(ResourceLocation texture, boolean textured, boolean blend, boolean additive, boolean alphaWeighted) {
        if (blend && additive) return textured ? LegacyRenderTypes.skyTexturedAdditive(texture, alphaWeighted) : LegacyRenderTypes.skyUntexturedAdditive(alphaWeighted);
        return textured ? LegacyRenderTypes.skyTextured(texture, blend) : LegacyRenderTypes.skyUntextured();
    }

    /**
     * Textured additive light of mobs, block entities and particles under a shader pack: as an item's ({@link #packItem}), to the pack's program for
     * glowing eyes, after its deferred passes. Complementary's beacon beam program turns all light fainter than half into a tenth and squares its
     * colour away: a red halo at 0.2 alpha came out twenty times too faint. A mod's own program stays, and so does the beam's where the eyes' cannot
     * be had: Iris gives the eyes shader the lit block program while it draws block entities, and light in a picture of its own cannot wait.
     */
    private static VertexConsumer packGlow(State s, MultiBufferSource buffers, ResourceLocation texture, boolean cullable) {
        // as without a pack: GL_SRC_ALPHA, GL_ONE keeps the legacy depth test, GL_ONE, GL_ONE (the eyes type) always tests
        boolean weighted = s.additiveAlpha, depthTest = !weighted || s.depthTest;
        RenderType beam = statedState(s, LegacyRenderTypes.glow(texture, weighted, depthTest), cullable), own = programmed(s, beam);
        if (own != beam) return buffers.getBuffer(own);
        boolean late = LateItemGlow.waits();
        if (!eyesProgram(late, IrisState.blockEntityPhase()))
            return buffers.getBuffer(LegacyFixedFunction.packAlpha(beam, s.alphaTest, s.alphaFunc, s.alphaRef));
        RenderType light = LegacyFixedFunction.packAlpha(statedState(s, LegacyRenderTypes.itemGlow(texture, weighted, depthTest), cullable), false,
                s.alphaTest, s.alphaFunc, s.alphaRef);
        return late ? LateItemGlow.buffer(buffers, light) : buffers.getBuffer(light);
    }

    /**
     * A blended layer of a model that shines under a shader pack: the glow of a suit's eyes, the lit windows of a machine's model. The pack's entity
     * program shades it as a surface however bright its light is; the one for glowing eyes does not, and the game's own see-through glowing layers
     * (the warden's) go there too. Not while block entities are drawn, where Iris gives that shader the lit block program.
     */
    private static boolean packShining(State s) {
        return s.texture2d && shines(s.blend, s.lighting, s.lightmap, s.forcedLight) && gui(s) == null && IrisState.overridingShaders()
                && !IrisState.compatShadowPass() && !IrisState.blockEntityPhase();
    }

    /** GL lighting off, and the lightmap off or held at full block light by the mod. */
    static boolean shines(boolean blend, boolean lighting, boolean lightmap, int forcedLight) {
        return blend && !lighting && (!lightmap || forcedLight >= 0 && (forcedLight & 0xFFFF) >= 240);
    }

    /** Whether light drawn now reaches the pack's program for glowing eyes: what waits is drawn when no block entities are. */
    static boolean eyesProgram(boolean late, boolean blockEntities) {
        return late || !blockEntities;
    }

    /**
     * What is drawn belongs to an item in the world (held, dropped, framed) and a shader pack draws it. Its light and its unlit parts then keep the look
     * they have without a pack: additive light goes to the pack's program for glowing eyes, untextured parts drawn without GL lighting to its program for
     * plain colours, model boxes and raw geometry alike. The beacon beam program, which other light uses, is made for a beam: Complementary's cuts light
     * fainter than 0.2 alpha into a dither pattern (a lightsaber's glow was a few red dots), and the hand and entity programs shade both as a lit
     * surface (its white blade was beige, with white patches where raw quads lay at the same depth). 1.7.10's shader mods sent all of an item to the
     * hand or entity program and lost the glow; that is not followed on purpose.
     */
    private static boolean packItem(State s) {
        Frame f = s.frames.peek();
        return (f == null || f.kind == KIND_WORLD) && drawingItem() && gui(s) == null && IrisState.overridingShaders();
    }

    /** Light of an item in the world: with a mod's own program (its uniforms hold now) at once, otherwise after the pack's deferred passes. */
    private static VertexConsumer itemGlow(State s, MultiBufferSource buffers, RenderType type) {
        RenderType own = programmed(s, type);
        if (own != type) return buffers.getBuffer(own);
        return LateItemGlow.buffer(buffers, LegacyFixedFunction.packAlpha(type, s.alphaTest, s.alphaFunc, s.alphaRef));
    }

    /** Between {@link #beginItem} and {@link #endItem}. */
    static boolean drawingItem() {
        return !st().itemBrightness.isEmpty();
    }

    // Depth function, depth writes and colour writes. Batched legacy geometry draws through modern render types, which set
    // their own (LEQUAL, both writes on) when the batch is drawn, so a screen that masks with the depth buffer lost the mask:
    // JourneyMap draws its minimap shape into depth only (colour writes off) and then the map with GL_GREATER, and the map
    // covered the screen around the minimap instead. In a screen the legacy values travel with the render type, and a
    // change or a depth clear first draws what was batched under the previous state.

    private record Stated(RenderType base, int depthFunc, boolean depthWrite, int colorWrite, int blendSrc, int blendDst, int worldDepthFunc,
            int cullFace, int frontFace, int logicOp, boolean overSkin) {}
    /** Bounded: a sky with its own fog has a new base type for every fog colour. A type dropped here is made again with the same state. */
    private static final java.util.Map<Stated, RenderType> STATED = java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<Stated, RenderType> eldest) {
            return size() > 512;
        }
    });

    public static void setDepthFunc(int func) {
        State s = st();
        if (func == s.depthFunc) return;
        Frame frame=s.frames.peek();
        // An EQUAL overlay needs the body in depth first, even when its texture uses a fixed buffer.
        if (gui(s) != null || frame!=null&&frame.exactDepthState || itemMask(s, func)) flushBatch(s, "the depth function");
        s.depthFunc = func;
    }

    public static void setDepthWrite(boolean on) {
        State s = st();
        if (on == s.depthWrite) return;
        Frame frame = s.frames.peek();
        // outside any frame (a sky renderer drawing into its own framebuffer) the batch carries no mask: draw it first
        if (gui(s) != null || frame == null || frame.exactDepthState || itemMask(s, s.depthFunc)) mcc$flushIfRenderThread(s, "the depth mask");
        s.depthWrite = on;
    }

    /**
     * An item renderer's depth mask: it draws a cut-out shape and then fills it with {@code GL_EQUAL} (CoFH's {@code renderMask}: florbs,
     * fluid containers). Without the legacy depth function the fill covered the whole slot as a square.
     */
    private static boolean itemMask(State s, int func) {
        return !s.itemBrightness.isEmpty() && (func == 514 || s.depthFunc == 514);
    }

    private static void mcc$flushIfRenderThread(State s, String reason) {
        if (RenderSystem.isOnRenderThread()) flushBatch(s, reason);
    }

    public static void setColorWrite(boolean r, boolean g, boolean b, boolean a) {
        State s = st();
        int bits = (r ? 1 : 0) | (g ? 2 : 0) | (b ? 4 : 0) | (a ? 8 : 0);
        if (bits == s.colorWrite) return;
        // GL 1.x drew immediately, under the mask current then: what was batched is drawn first, in every frame (the render types of world
        // and sky geometry carry no mask). The Betweenlands rift drew its overworld sky in a sky frame and then masked the colour off for
        // an alpha clear: the batched sky was drawn by that clear under colorMask(false, false, false, true) and kept only its alpha.
        // Mask changes are rare, so the full flush costs little.
        mcc$flushIfRenderThread(s, "the colour mask");
        s.colorWrite = bits;
    }

    /** glEnable / glDisable(GL_CULL_FACE): carried by the render types (see stated); a screen draws what it batched first, in order. */
    public static void setCull(boolean on) {
        State s = st();
        s.startCulled = false;
        s.cullSet = true;
        if (on == s.cull) return;
        if (gui(s) != null) mcc$flushIfRenderThread(s, "culling");
        s.cull = on;
    }

    /**
     * A tile entity's or entity's own renderer starts: the old game had GL_CULL_FACE on there. Raw geometry (Tessellator, glBegin, display lists) is
     * culled until the renderer sets the state itself: doors made of two cubes showed the inner sides of both through their see-through parts, and the
     * two faces between the cubes flickered through each other (#667). Model boxes are drawn from both sides, but for those without thickness: their two
     * faces lie in one plane with different parts of the texture, and only culling decides which one is seen. Blended model boxes are culled too: their
     * far sides would shine through the near ones (The Betweenlands' fortress turret, a head added to what is behind it, was a white block without a face).
     */
    public static void startCulled() {
        State s = st();
        if (s.frames.size() == 1 && !s.cull) s.startCulled = true;
    }

    /** Whether raw geometry is drawn from its front only: GL_CULL_FACE as legacy code set it, or as the old game had it where the context started. */
    private static boolean culled(State s) {
        return s.cull || s.startCulled && gui(s) == null;
    }

    /** GL culls filled polygons only: the quads {@code draw} makes for a line or a point are drawn whichever way they are wound. */
    static void unculled(Runnable draw) {
        State s = st();
        boolean cull = s.cull, started = s.startCulled;
        s.cull = false;
        s.startCulled = false;
        try {
            draw.run();
        } finally {
            s.cull = cull;
            s.startCulled = started;
        }
    }

    /** Whether boxes without thickness are drawn apart from the others, through {@link #flatModelBuffer}. */
    public static boolean flatBoxesApart() {
        State s = st();
        return s.startCulled && !s.cull && gui(s) == null;
    }

    /** {@link #modelBuffer} for boxes without thickness and blended ones: only the faces turned to the viewer are drawn. Ends the use of a buffer taken before. */
    public static VertexConsumer flatModelBuffer(PartLayers part, PoseStack.Pose pose) {
        State s = st();
        boolean cull = s.cull;
        s.cull = true;
        try {
            return modelBuffer(part, pose);
        } finally {
            s.cull = cull;
        }
    }

    /** glCullFace: carried by the render types while culling is on (see stated); the real call follows as before. */
    public static void mcc$cullFace(int mode) {
        State s = st();
        if (mode != s.cullFace) {
            if (s.cull && gui(s) != null) mcc$flushIfRenderThread(s, "culling");
            s.cullFace = mode;
        }
        mcc$beforeGlChange(0x0B45); // GL_CULL_FACE_MODE
        org.lwjgl.opengl.GL11.glCullFace(mode);
    }

    /**
     * Begins (true) and ends a mirror image: an item of the left hand, which 1.7.10 did not have. Its corners run the other way round on the screen, so the other
     * side is the front, or a renderer that culls shows the inside of its model.
     */
    static void mirror(boolean on) {
        State s = st();
        if (s.mirrored == on) return;
        s.mirrored = on;
        s.frontFace = GL_CW + GL_CCW - s.frontFace;
    }

    static boolean mirrored() {
        return st().mirrored;
    }

    private static final int GL_CW = 2304, GL_CCW = 2305;

    /** glFrontFace as the legacy code knows it. */
    private static int frontFaceSet(State s) {
        return s.mirrored ? GL_CW + GL_CCW - s.frontFace : s.frontFace;
    }

    /** glFrontFace: carried by the render types while culling is on (see stated); the real call follows as before. */
    public static void mcc$frontFace(int mode) {
        State s = st();
        if (s.mirrored) mode = GL_CW + GL_CCW - mode;
        if (mode != s.frontFace) {
            if (s.cull && gui(s) != null) mcc$flushIfRenderThread(s, "culling");
            s.frontFace = mode;
        }
        mcc$beforeGlChange(0x0B46); // GL_FRONT_FACE
        org.lwjgl.opengl.GL11.glFrontFace(mode);
    }

    /** glShadeModel: GL_FLAT (0x1D00) gives every corner of a primitive its provoking vertex's colour as it is emitted (see quad). */
    public static void setShadeModel(int mode) {
        State s = st();
        s.flat = mode == 0x1D00;
        s.smooth = mode == 0x1D01;
    }

    /** Before a legacy stencil change: what a screen batched was drawn under the previous stencil state in 1.7.10. */
    public static void beforeClear() {
        State s = st();
        if (gui(s) != null && RenderSystem.isOnRenderThread()) flushBatch(s, "the stencil");
    }

    /**
     * Before a legacy framebuffer bind: the geometry batched so far was drawn into the framebuffer bound when it was drawn. Without this the
     * batch was flushed later into whichever target was bound then (The Betweenlands' sky rift mask, drawn into its offscreen sky buffer,
     * landed on the screen and the buffer's alpha was never carved, so the overworld sky showed across the whole sky).
     */
    public static void mcc$beforeTargetChange() {
        GuiHold.settle();
        if (RenderSystem.isOnRenderThread()) flushBatch(st(), "a target, clear or texture change");
    }

    /** Force the host stencil cache to the requested values despite its 1.21.1 argument-comparison bug. */
    public static void mcc$stencilFunc(int func, int ref, int mask) {
        if (func >= 512 && func <= 519) {
            // Both are valid comparison functions. The alternating function makes the final cache update unavoidable.
            com.mojang.blaze3d.platform.GlStateManager._stencilFunc(func ^ 1, ref, mask);
            com.mojang.blaze3d.platform.GlStateManager._stencilFunc(func, ref, mask);
        }
        org.lwjgl.opengl.GL11.glStencilFunc(func, ref, mask);
    }

    /**
     * The render type, drawing with the legacy depth function and write masks when a screen changed them, and with the legacy
     * blend function wherever blending is on with one other than alpha blending: the types only know alpha blending and
     * additive light, so DragonAPI's other modes drew as alpha blending. ChromatiCraft draws its glows, halos and rune icons
     * (Crystal Repeater and the other network tiles, in the world and as items in slots) with BlendMode.ADDITIVEDARK,
     * glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_COLOR), on textures with an opaque black background: black adds nothing there,
     * alpha blended it covered the slot and its neighbours with black squares and starbursts.
     */
    private static RenderType stated(State s, RenderType base) {
        return programmed(s, statedState(s, base, true));
    }

    /**
     * The type drawing with the mod's own shader program when one is bound (GL20.glUseProgram; docs/wiki/Rendering.md, "Legacy shader
     * programs"), with the legacy alpha test the program's output still went through; else the type itself.
     */
    private static RenderType programmed(State s, RenderType type) {
        RenderType wrapped = org.kylebeep.legacyconnector.core.glsl.LegacyProgramTypes.wrap(type, programAlphaRef(s.alphaTest, s.alphaFunc, s.alphaRef));
        if (wrapped != type) s.carriesMasks = false; // the program's uniforms are read when the batch is drawn
        return wrapped;
    }

    /**
     * The reference below or at which a mod's own program drops a fragment, negative for no test. GL_GEQUAL r is GL_GREATER of half an alpha step
     * less, so GL_GEQUAL 0 passes everything; the functions that keep the faint fragments (GL_LESS, GL_EQUAL...) have no form there: drawn as off.
     */
    static float programAlphaRef(boolean test, int func, float ref) {
        if (!test) return -1.0F;
        return func == 516 ? ref : func == 518 ? ref - 0.5F / 255.0F : -1.0F;
    }

    /** {@link #stated(State, RenderType)} for a type a shader pack draws with a program of its own: with the legacy alpha test. */
    private static RenderType packStated(State s, RenderType base) {
        RenderType type = statedState(s, base, true), programmed = programmed(s, type);
        return programmed != type ? programmed : LegacyFixedFunction.packAlpha(type, s.alphaTest, s.alphaFunc, s.alphaRef);
    }

    /**
     * A textured sky type (position / texture / colour), with projective texture coordinates when the quads have them and the legacy code's
     * own fog when it left GL_FOG on (see LegacyFixedFunction.applySky).
     */
    private static RenderType skyStated(State s, RenderType base) {
        RenderType type = statedState(s, base, true), programmed = programmed(s, type);
        if (programmed != type) return programmed;
        return LegacyFixedFunction.applySky(type, s.alphaTest, s.alphaFunc, s.alphaRef, s.fog, s.texProj, s.clip);
    }

    /**
     * {@link #stated(State, RenderType)} for a type whose shader is {@code kind}: drawn with the legacy alpha test and (in the world) the
     * legacy fog by a fixed-function shader where its own shader would draw them differently (see LegacyFixedFunction).
     */
    private static RenderType stated(State s, RenderType base, LegacyFixedFunction.Kind kind) {
        RenderType type = statedState(s, base, true), programmed = programmed(s, type);
        if (programmed != type) return programmed;
        return s.drawType = LegacyFixedFunction.apply(type, kind, gui(s) == null, s.alphaTest, s.alphaFunc, s.alphaRef, s.fog, s.texProj, s.clip);
    }

    /** Whether the draw is an untextured one of a screen whose whole state its render type and corners carry ({@link GuiHold}). */
    static boolean holdable(State s) {
        return !s.texture2d && !s.flat && !s.logic && s.capture == null && s.clip == null && gui(s) != null && RenderSystem.isOnRenderThread() && !depthOnlyMask(s)
                && !org.kylebeep.legacyconnector.core.glsl.LegacyPrograms.anyCurrent() && !org.kylebeep.legacyconnector.client.hud.HudLayout.measuring;
    }

    /** The one depth the corners are drawn at, or NaN. */
    static float depthOf(State s, java.util.List<double[]> corners) {
        PoseStack p = pose(s);
        if (p == null) return Float.NaN;
        var m = p.last().pose();
        return GuiHold.depth(corners, m.m02(), m.m12(), m.m22(), m.m32());
    }

    /**
     * The render type for geometry that user vertex attributes feed (core/glsl/UserAttributes: glVertexAttribPointer draws straight to a mesh of
     * its own format): the type the current state would pick for textured entity-style geometry, with the program wrapper {@code program} applied.
     * Flushes the batched geometry first so the draw keeps its order.
     */
    public static RenderType userAttributeType(java.util.function.UnaryOperator<RenderType> program) {
        flushPending();
        State s = st();
        var bound = org.kylebeep.legacyconnector.core.glsl.LegacyPrograms.currentUsable();
        // the texture switch is for the fixed fragment stage: a mod's own reads what is bound
        ResourceLocation texture = s.texture2d || bound != null && !bound.fixedFragment() ? s.texture : WHITE_TEXTURE;
        RenderType base;
        if (s.blend && s.additiveAlpha) base = LegacyRenderTypes.additiveAlpha(texture, s.depthTest);
        else if (s.blend && s.additive) base = LegacyRenderTypes.additiveCutout(texture);
        else if (s.blend) base = LegacyRenderTypes.translucent(texture, culled(s));
        else base = culled(s) ? RenderType.entityCutout(texture) : RenderType.entityCutoutNoCull(texture);
        return program.apply(statedState(s, base, true));
    }

    /** The colour legacy code set last (glColor): the default of a vertex colour the arrays do not carry. */
    public static void colorNow(float[] out) {
        State s = st();
        out[0] = s.r;
        out[1] = s.g;
        out[2] = s.b;
        out[3] = s.a;
    }

    /** {@code cullable}: legacy culling applies. */
    private static RenderType statedState(State s, RenderType base, boolean cullable) {
        Frame frame=s.frames.peek();boolean exactDepthState=frame!=null&&frame.exactDepthState;
        // Geometry drawn with glDepthMask(false) must not hide what is drawn behind it later: the game's own entity types write depth
        // (armour behind the see-through body of an invisible teammate, AM2's lectern rays). Opaque geometry too: a screen's black board
        // is drawn so and the text a hundredth of a block behind its face, which the board hid.
        boolean depthState = (gui(s) != null || exactDepthState || itemMask(s, s.depthFunc)) && !(s.depthFunc == 515 && s.depthWrite && s.colorWrite == 0xF)
                || !s.depthWrite
                // a colour mask is carried wherever it is set: a type that carries one puts the host's mask back to all channels after
                // it draws, so the next draw of a type that carried none wrote the masked channels (glPopAttrib(GL_ENABLE_BIT) between)
                || s.colorWrite != 0xF;
        boolean blendState = s.blend && (exactDepthState || s.blendSrc != 770 || s.blendDst != 771);
        int logicOp = s.logic ? s.logicOp : -1;
        s.carriesMasks = depthState && logicOp < 0 && HeldBatch.mergeable(base.sortOnUpload(), s.depthWrite, s.blendSrc, s.blendDst, s.blendConstantZero);
        // the depth function alone, where the write masks are not carried (the world): GL_GREATER, GL_EQUAL... were drawn as GL_LEQUAL
        int worldDepthFunc = !depthState && s.depthTest && s.depthFunc != 515 ? s.depthFunc : -1;
        // GL_CULL_FACE on: the types draw both sides
        int cullFace = cullable && culled(s) ? s.cullFace : -1;
        boolean overSkin = s.overSkin && !s.armorLayering;
        if (!depthState && !blendState && worldDepthFunc < 0 && cullFace < 0 && logicOp < 0 && !overSkin) return base;
        // -1: the part is not carried, the base type's own state stays
        Stated key = new Stated(base, depthState ? s.depthFunc : -1, !depthState || s.depthWrite, depthState ? s.colorWrite : 0xF,
                blendState ? s.blendSrc : NO_BLEND, blendState ? s.blendDst : NO_BLEND, worldDepthFunc, cullFace, cullFace < 0 ? 2305 : s.frontFace, logicOp, overSkin);
        RenderType known = STATED.get(key);
        if (known != null) return known;
        return STATED.computeIfAbsent(key, k -> withBatchingClass(base, new RenderType(
                base + (k.depthFunc() < 0 ? "" : "/legacy_depth_" + k.depthFunc() + (k.depthWrite() ? "w" : "") + "_c" + k.colorWrite())
                        + (k.blendSrc() == NO_BLEND ? "" : "/legacy_blend_" + k.blendSrc() + "_" + k.blendDst())
                        + (k.worldDepthFunc() < 0 ? "" : "/legacy_depthfunc_" + k.worldDepthFunc())
                        + (k.cullFace() < 0 ? "" : "/legacy_cull_" + k.cullFace() + "_" + k.frontFace())
                        + (k.logicOp() < 0 ? "" : "/legacy_logic_" + k.logicOp()) + (k.overSkin() ? "/legacy_over_skin" : ""), base.format(), base.mode(),
                base.bufferSize(), base.affectsCrumbling(), base.sortOnUpload(), () -> {
                    if (k.depthFunc() >= 0) st().held.drawing(com.mojang.blaze3d.platform.GlStateManager.DEPTH.mask);
                    base.setupRenderState();
                    if (k.overSkin()) LegacyRenderTypes.nearer(true);
                    if (k.depthFunc() >= 0) {
                        RenderSystem.depthFunc(k.depthFunc());
                        RenderSystem.depthMask(k.depthWrite());
                        RenderSystem.colorMask((k.colorWrite() & 1) != 0, (k.colorWrite() & 2) != 0, (k.colorWrite() & 4) != 0, (k.colorWrite() & 8) != 0);
                    }
                    if (k.worldDepthFunc() >= 0) RenderSystem.depthFunc(k.worldDepthFunc());
                    if (k.cullFace() >= 0) {
                        RenderSystem.enableCull();
                        org.lwjgl.opengl.GL11.glCullFace(k.cullFace());
                        org.lwjgl.opengl.GL11.glFrontFace(k.frontFace());
                    }
                    if (k.blendSrc() != NO_BLEND) {
                        RenderSystem.enableBlend();
                        applyBlend(k.blendSrc(), k.blendDst());
                    }
                    if (k.logicOp() >= 0) {
                        RenderSystem.enableColorLogicOp();
                        com.mojang.blaze3d.platform.GlStateManager._logicOp(k.logicOp());
                    }
                }, () -> {
                    if (k.overSkin()) LegacyRenderTypes.nearer(false);
                    base.clearRenderState();
                    if (k.logicOp() >= 0) RenderSystem.disableColorLogicOp();
                    if (k.depthFunc() >= 0) {
                        RenderSystem.depthFunc(515);
                        RenderSystem.depthMask(st().held.maskAfter());
                        RenderSystem.colorMask(true, true, true, true);
                    }
                    if (k.worldDepthFunc() >= 0) RenderSystem.depthFunc(515);
                    if (k.cullFace() >= 0) {
                        // modern drawing culls back faces of counter-clockwise geometry (culling itself stays on, the modern default)
                        org.lwjgl.opengl.GL11.glCullFace(1029);
                        org.lwjgl.opengl.GL11.glFrontFace(2305);
                    }
                    if (k.blendSrc() != NO_BLEND) {
                        RenderSystem.disableBlend();
                        RenderSystem.defaultBlendFunc();
                    }
                }) {}));
    }

    /** A wrapper is drawn when Iris's batched rendering would draw the type it wraps (see LegacyRenderTypes.batchingClass). */
    private static RenderType withBatchingClass(RenderType base, RenderType wrapper) {
        IrisState.copyBatchingClass(base, wrapper);
        return wrapper;
    }

    /** Whether the current geometry buffer takes the full entity vertex format (uv, overlay, light, normal). */
    public static boolean geometryHasEntityFormat() {
        State s = st();
        return entityFormat(s);
    }

    private static boolean entityFormat(State s) {
        return s.texture2d ? !depthOnlyMask(s) || texturedDepthMask(s) : s.whiteTextured;
    }

    /** Quads handed to quad() on this thread so far (diagnostics: did a legacy renderer draw anything). */
    public static long quadCount() {
        return st().quadCount;
    }

    /** {@link #quadCount} and what was handed to the game's own renderers: whether a legacy renderer drew at all, an item through RenderItem included. */
    public static long drawCount() {
        State s = st();
        return s.quadCount + s.gameDraws;
    }

    /** Diagnostics: min x,y,z / max x,y,z of the quads this thread draws while non-null. */
    public static double[] bounds() {
        return st().bounds;
    }

    public static void setBounds(double[] bounds) {
        st().bounds = bounds;
    }

    /** Set while LegacyVertices emits a screen quad the legacy code gave no normal (see geometryBuffer). */
    static void setFlatGuiQuad(boolean on) {
        st().flatGuiQuad = on;
    }

    /**
     * Emits one quad of legacy geometry (positions in the current matrix space). Corners are x, y, z, u, v, argb, light (and
     * optionally the own-colour flag); normal is the face normal. The corner arrays are only read.
     */
    public static void quad(double[][] v, float nx, float ny, float nz) {
        quad(st(), v[0], v[1], v[2], v[3], nx, ny, nz);
    }

    static void quad(State s, double[] v0, double[] v1, double[] v2, double[] v3, float nx, float ny, float nz) {
        if (!s.texture2d && s.capture == null) {
            var program = org.kylebeep.legacyconnector.core.glsl.LegacyPrograms.currentReadingTexture();
            if (program != null) {
                programQuad(s, program.fixedFragment(), v0, v1, v2, v3, nx, ny, nz);
                return;
            }
        }
        if (s.texture2d && s.texGenMask == 0 && ownQ(v0, v1, v2, v3)) {
            int n = Q_GRID;
            for (int i = 0; i < n; i++) {
                double a = i / (double) n, b = (i + 1) / (double) n;
                for (int j = 0; j < n; j++) {
                    double c = j / (double) n, d = (j + 1) / (double) n;
                    quad(s, divided(v0, v1, v2, v3, a, c), divided(v0, v1, v2, v3, b, c), divided(v0, v1, v2, v3, b, d), divided(v0, v1, v2, v3, a, d), nx, ny, nz);
                }
            }
            return;
        }
        s.quadCount++;
        if (s.box != null) grow(s, v0, v1, v2, v3);
        // glShadeModel(GL_FLAT): the primitive's provoking vertex colours all of it (taken before a texgen grid cuts the quad up)
        if (s.flat && !s.texGenSub) s.flatColor = color(s, s.provoking == 0 ? v0 : s.provoking == 1 ? v1 : s.provoking == 2 ? v2 : v3);
        if (s.cornerNormals && !s.texGenSub) s.litBy = s.smooth ? null : s.provoking == 0 ? v0 : s.provoking == 1 ? v1 : s.provoking == 2 ? v2 : v3;
        // projective texture coordinates divided per fragment by the fixed-function programs, as GL does: the corners keep their own UVs
        boolean gpuTex = !s.texGenSub && s.capture == null && projectiveTexture(s) && !depthOnlyMask(s)
                && LegacyFixedFunction.projectiveAvailable(gui(s) == null);
        if (!gpuTex && s.texture2d && s.texGenMask != 0 && s.texGenOn[3] && !s.texGenSub) {
            // GL divides the generated coordinates per pixel; here it happens per vertex, so a big quad is cut into a grid first
            s.texGenSub = true;
            try {
                int n = TEXGEN_GRID;
                for (int i = 0; i < n; i++) {
                    for (int j = 0; j < n; j++) {
                        quad(s, lerp4(v0, v1, v2, v3, i / (double) n, j / (double) n), lerp4(v0, v1, v2, v3, (i + 1) / (double) n, j / (double) n),
                                lerp4(v0, v1, v2, v3, (i + 1) / (double) n, (j + 1) / (double) n), lerp4(v0, v1, v2, v3, i / (double) n, (j + 1) / (double) n), nx, ny, nz);
                    }
                }
            } finally {
                s.texGenSub = false;
            }
            return;
        }
        if (s.bakeProj != null && !gpuTex && s.texture2d) s.bakeProjLost = true; // the caller's camera would be in the corners
        if (gpuTex) {
            // UVs stay the corners' own: LegacyFixedFunction applies the planes and the texture matrix per fragment
        } else if (s.texture2d && s.texGenMask != 0) {
            v0 = texGenerated(s, v0, 0);
            v1 = texGenerated(s, v1, 1);
            v2 = texGenerated(s, v2, 2);
            v3 = texGenerated(s, v3, 3);
        } else if (s.textureMatrix != null && s.texture2d) {
            v0 = textured(s, v0, 0);
            v1 = textured(s, v1, 1);
            v2 = textured(s, v2, 2);
            v3 = textured(s, v3, 3);
        }
        if (s.bounds != null) {
            bound(s.bounds, v0);
            bound(s.bounds, v1);
            bound(s.bounds, v2);
            bound(s.bounds, v3);
        }
        PoseStack p = pose(s);
        if (p == null) return;
        // a legacy HUD handler runs: where it draws (client HudLayout keeps such overlays apart)
        if (org.kylebeep.legacyconnector.client.hud.HudLayout.measuring && s.capture == null && gui(s) != null) {
            org.kylebeep.legacyconnector.client.hud.HudLayout.markQuad(p.last().pose(), v0, v1, v2, v3);
            if (s.texture2d) org.kylebeep.legacyconnector.client.hud.HudLayout.markTexture(p.last().pose(), s.texture, v0, v2);
        }
        Capture capture = s.capture;
        if (capture != null) {
            org.joml.Matrix4f m = p.last().pose();
            int q = capture.add();
            capture.textures[q] = s.texture;
            capture.smooth[q] = LegacyVertices.standard(v0) && LegacyVertices.standard(v1) && LegacyVertices.standard(v2) && LegacyVertices.standard(v3);
            // a quad whose UVs came from an atlas icon is drawn against the atlas whatever sheet is bound by name: mapping its UVs as positions in the
            // sheet lands on a wrong tile (leaves drawn by renderStandardBlock next to a fruit overlay drawn by tile index of the block's sheet)
            boolean atlas = defaultSheets && (atlasUv(v0) || atlasUv(v1) || atlasUv(v2) || atlasUv(v3));
            capture.sheets[q] = atlas ? null : s.sheet != null ? s.sheet : s.defaultSheet;
            // In double: captured positions are absolute block coordinates, made block-relative only when baked. Through a
            // float they were snapped to a float's step, 2 blocks at a Sable / Create Aeronautics plot (~20 million blocks
            // out): ChromatiCraft's crystals came out as skewed triangles and Thaumcraft's jar glass vanished on ships.
            int o = q * Capture.STRIDE * Capture.CORNERS;
            o = captureCorner(s, capture.corners, o, m, v0);
            o = captureCorner(s, capture.corners, o, m, v1);
            o = captureCorner(s, capture.corners, o, m, v2);
            captureCorner(s, capture.corners, o, m, v3);
            org.joml.Vector3f tmp = s.normal.set(nx, ny, nz);
            p.last().normal().transform(tmp);
            capture.normals[q * 3] = tmp.x;
            capture.normals[q * 3 + 1] = tmp.y;
            capture.normals[q * 3 + 2] = tmp.z;
            return;
        }
        if (s.sheet != null && net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS.equals(s.texture) && has147Mods()
                && !(directAtlasUvs && (atlasUv(v0) || atlasUv(v1) || atlasUv(v2) || atlasUv(v3)))) {
            // 1.4.7 index sheet bound as the block atlas (a renderer that draws part of its model from /terrain.png: RedPower's gates in a slot): the
            // UVs are positions in the 256x256 sheet, which the atlas does not have; they go to the tile the pack cut from it, as IsbrhQuads does for chunks
            double[][] mapped = mapSheetUv(s.sheet, v0, v1, v2, v3);
            if (mapped != null) {
                v0 = mapped[0];
                v1 = mapped[1];
                v2 = mapped[2];
                v3 = mapped[3];
            }
        }
        // one buffer lookup per draw: the emulated state cannot change while a draw's quads are emitted
        VertexConsumer buffer = s.drawBuffer;
        if (buffer == null) {
            s.texProj = gpuTex ? texProj(s, p) : null;
            if (s.bakeProj != null && gpuTex && !s.bakeProj.equals(s.texProj)) s.bakeProjLost = true;
            try {
                buffer = geometryBuffer(s);
            } finally {
                s.texProj = null;
            }
            if (s.inDraw) s.drawBuffer = buffer;
        }
        PoseStack.Pose last = p.last();
        boolean entity = entityFormat(s);
        int overlay = overlay(s, s.frames.peek());
        if (entity && s.cornerNormals) {
            emitOwnNormal(s, buffer, last, overlay, v0, s.litBy, nx, ny, nz);
            emitOwnNormal(s, buffer, last, overlay, v1, s.litBy, nx, ny, nz);
            emitOwnNormal(s, buffer, last, overlay, v2, s.litBy, nx, ny, nz);
            emitOwnNormal(s, buffer, last, overlay, v3, s.litBy, nx, ny, nz);
            return;
        }
        emitCorner(s, buffer, last, entity, overlay, v0, nx, ny, nz);
        emitCorner(s, buffer, last, entity, overlay, v1, nx, ny, nz);
        emitCorner(s, buffer, last, entity, overlay, v2, nx, ny, nz);
        emitCorner(s, buffer, last, entity, overlay, v3, nx, ny, nz);
    }

    /**
     * A quad drawn with GL_TEXTURE_2D off by a mod's program that reads coordinates or a texture: GL gave it both all the same. Untextured types have no
     * room for them, so the quad is drawn as with the switch on, from the texture that is bound; from a white one for the fixed fragment stage, which
     * leaves the texture out.
     */
    private static void programQuad(State s, boolean white, double[] v0, double[] v1, double[] v2, double[] v3, float nx, float ny, float nz) {
        ResourceLocation bound = s.texture;
        s.texture2d = true;
        if (white) s.texture = WHITE_TEXTURE;
        try {
            quad(s, v0, v1, v2, v3, nx, ny, nz);
        } finally {
            s.texture2d = false;
            s.texture = bound;
        }
    }

    /** A corner lit by the normal of {@code lit} (null: its own), or by the quad's where that corner has none. */
    private static void emitOwnNormal(State s, VertexConsumer buffer, PoseStack.Pose last, int overlay, double[] corner, double[] lit, float nx, float ny,
            float nz) {
        double[] from = lit == null ? corner : lit;
        int p = from.length > 9 ? (int) from[9] : 0;
        if ((p & 0x1000000) != 0) {
            float x = (byte) p, y = (byte) (p >> 8), z = (byte) (p >> 16);
            float length = (float) Math.sqrt(x * x + y * y + z * z);
            if (length > 0.0F) {
                emitCorner(s, buffer, last, true, overlay, corner, x / length, y / length, z / length);
                return;
            }
        }
        emitCorner(s, buffer, last, true, overlay, corner, nx, ny, nz);
    }

    private static volatile Boolean any147;

    /** Whether a 1.4.7 mod is loaded (only their renderers address the vanilla atlas by sheet positions). */
    private static boolean has147Mods() {
        Boolean known = any147;
        if (known == null) {
            var mods = org.kylebeep.legacyconnector.core.LegacyMods.ordered();
            known = mods.stream().anyMatch(m -> "1.4.7".equals(m.version));
            if (!mods.isEmpty()) any147 = known; // asked before the mods are found: ask again
        }
        return known;
    }

    /** The corners with their UVs moved from a 1.4.7 sheet's positions into the atlas sprite of the tile the quad lies on; null when the pack has no such tile. */
    private static double[][] mapSheetUv(String sheet, double[] v0, double[] v1, double[] v2, double[] v3) {
        double cu = (v0[3] + v1[3] + v2[3] + v3[3]) / 4, cv = (v0[4] + v1[4] + v2[4] + v3[4]) / 4;
        int index = org.kylebeep.legacyconnector.v1_6_4.bridge.SpriteSheets147.tileAt(sheet, cu, cv), col = index % 16, row = index / 16;
        var tile = IsbrhQuads.sheetTile(sheet, index);
        if (tile == null) return null;
        double[][] out = {v0.clone(), v1.clone(), v2.clone(), v3.clone()};
        for (double[] c : out) {
            double lu = net.minecraft.util.Mth.clamp(c[3] * 16.0 - col, 0.0, 1.0), lv = net.minecraft.util.Mth.clamp(c[4] * 16.0 - row, 0.0, 1.0);
            c[3] = tile.getU0() + lu * (tile.getU1() - tile.getU0());
            c[4] = tile.getV0() + lv * (tile.getV1() - tile.getV0());
        }
        return out;
    }

    private static void bound(double[] bounds, double[] p) {
        for (int i = 0; i < 3; i++) {
            bounds[i] = Math.min(bounds[i], p[i]);
            bounds[3 + i] = Math.max(bounds[3 + i], p[i]);
        }
    }

    private static int captureCorner(State s, double[] out, int o, org.joml.Matrix4f m, double[] c) {
        double x = c[0], y = c[1], z = c[2];
        out[o] = m.m00() * x + m.m10() * y + m.m20() * z + m.m30();
        out[o + 1] = m.m01() * x + m.m11() * y + m.m21() * z + m.m31();
        out[o + 2] = m.m02() * x + m.m12() * y + m.m22() * z + m.m32();
        int n = Math.min(c.length, Capture.STRIDE);
        for (int k = 3; k < n; k++) out[o + k] = c[k];
        for (int k = n; k < Capture.STRIDE; k++) out[o + k] = 0.0D;
        if (n > 5) out[o + 5] = s.flat ? s.flatColor : color(s, c);
        return o + Capture.STRIDE;
    }

    /**
     * A corner's colour (ARGB): its own, or while a draw is emitted for a corner without one ({@code [7] == 0}) the colour current at
     * the draw (a display list replays its draws under the caller's glColor). The corner arrays are not changed, so a compiled list can
     * be called by several threads.
     */
    static long color(State s, double[] x) {
        if (s.drawColorSet && x.length > 7 && x[7] == 0.0D) {
            if (s.bakeColor == 1) s.bakeColorDep = true;
            return s.drawColor;
        }
        return (long) x[5];
    }

    private static boolean inSky(State s) {
        Frame f = s.frames.peek();
        return f != null && f.kind == KIND_SKY;
    }

    private static void emitCorner(State s, VertexConsumer buffer, PoseStack.Pose last, boolean entity, int overlay, double[] x, float nx, float ny, float nz) {
        int argb = (int) (s.flat ? s.flatColor : color(s, x));
        // a mod's own vertex stage does the lighting itself: it gets the colour and the normal as they were given
        boolean program = entity && org.kylebeep.legacyconnector.core.glsl.LegacyPrograms.ownVertexStage();
        // the sky types have the entity format but no light: nothing was cut off that the colour would have to make up for
        SlotLight.Lights placed = entity && !program ? placedLights(s) : null;
        if (entity && !program && s.lighting && !inSky(s) && LitTint.tinted(argb) && gui(s) == null && s.slotLight == null && !s.worldGuiLights && placed == null) {
            org.joml.Vector3f[] lights = tintLights(s);
            if (lights != null) {
                org.joml.Vector3f n = last.transformNormal(nx, ny, nz, new org.joml.Vector3f());
                argb = LitTint.apply(argb, n.x, n.y, n.z, lights);
            }
        }
        var vc = buffer.addVertex(last, (float) x[0], (float) x[1], (float) x[2]).setColor(argb);
        if (entity) {
            vc.setUv((float) x[3], (float) x[4]);
            vc.setOverlay(overlay);
            int light = s.drawLight >= 0 && x.length > 8 && x[8] == 0.0D ? s.drawLight : (int) x[6];
            vc.setLight(s.lightmap ? light : LightTexture.FULL_BRIGHT); // lightmap unit off: its brightness was not applied
            // GL lighting off in the world: no directional shading (the lit entity shader dimmed Thaumcraft's aspect icons above a node,
            // #152). A normal straight up, not turned by the pose, takes the full diffuse light; the lightmap above still applies.
            // In a slot the item lights (flat or 3D) are neither the world's nor 1.7.10's: SlotLight finds the normal that takes the old
            // brightness, full for an unlit draw (straight up it took only the ambient light: Reika's sprite-sheet items at 40 %).
            // Lit without a normal of its own: GL's current normal, facing the viewer (0.84; ChromatiCraft's info fragments).
            SlotLight slot = program ? null : shaderLight(s, placed);
            if (program) vc.setNormal(last, nx, ny, nz);
            else if (slot != null) {
                if (!s.lighting) slot.unlit(vc);
                else if (placed != null) {
                    if (s.glNormals == null || !s.glNormals.fits(last, placed, s.rescaleNormal, s.normalizeNormals)) {
                        s.glNormals = GlNormals.of(last, placed, s.rescaleNormal, s.normalizeNormals);
                    }
                    // without a normal of its own: GL's current normal at its start, (0, 0, 1)
                    slot.put(vc, s.noOwnNormal ? s.glNormals.ofModel(0.0F, 0.0F, 1.0F) : s.glNormals.ofModel(nx, ny, nz));
                }
                else if (s.noOwnNormal) slot.lit(vc, oldLights(s), 0.0F, 0.0F, 1.0F);
                else {
                    org.joml.Vector3f n = last.transformNormal(nx, ny, nz, new org.joml.Vector3f());
                    if (s.normalLength == 1.0F) slot.lit(vc, oldLights(s), n.x, n.y, n.z);
                    else slot.put(vc, oldLights(s).brightness(n.x, n.y, n.z, s.normalLength));
                }
            } else if (!s.lighting && gui(s) == null) {
                // in a flat slot the full light comes from the front
                if (s.flatSlot != null) vc.setNormal(s.flatSlot, 0.0F, 0.0F, 1.0F);
                else {
                    float[] n = unlitNormal(s);
                    vc.setNormal(n[0], n[1], n[2]);
                }
            }
            else {
                org.joml.Vector3f n = shortNormal(s, last);
                if (n != null) vc.setNormal(n.x, n.y, n.z);
                else vc.setNormal(last, nx, ny, nz);
            }
        }
    }

    public static void resetState() {
        State s = st();
        if (s.frames.size() <= 1) {   // a draw inside a tinted one leaves its tint
            s.constantMix.clear();
            s.tintOverlay = -1;
        }
        s.lineWidth = 0;
        s.lineStipple = false;
        s.stippleFactor = 1;
        s.stipplePattern = 0xFFFF;
        s.logic = false;
        s.logicOp = 5379;
        s.legacyDepthTest = true;
        s.alphaTest = true;
        s.alphaFunc = 516;
        s.alphaRef = 0.1f;
        s.texture2d = true;
        s.blend = false;
        s.cull = false;
        s.startCulled = false;
        s.cullSet = false;
        s.blendSrc = 770;
        s.blendDst = 771;
        s.depthTest = true;
        s.depthFunc = 515;
        s.depthWrite = true;
        s.colorWrite = 0xF;
        s.additive = false;
        s.additiveAlpha = false;
        s.lighting = true;
        s.rescaleNormal = false;
        s.normalizeNormals = false;
        s.shortNormal = null;
        s.guiLighting = false;
        s.worldGuiLights = false;
        s.oldLights = null;
        s.forcedLight = -1;
        s.activeUnit = 0;
        ClientArrays.clientUnit(0x84C0); // 1.7.10's Tessellator selected the default unit after every lit draw
        s.lightmap = true;
        // 1.7.10's renderer had GL_FOG on for world drawing and set its own fog again before the next pass
        s.fog = true;
        s.cull = false;
        s.cullFace = 1029;
        s.frontFace = 2305;
        s.mirrored = false;
        s.flat = false;
        s.smooth = false;
        s.provoking = 3;
        if (RenderSystem.isOnRenderThread()) LegacyFog.resetWorld();
        s.clipMask = 0;
        s.colorSum = false;
        if (RenderSystem.isOnRenderThread()) org.kylebeep.legacyconnector.core.glsl.LegacyFixedState.glColorMaterial(false);
        s.polygonStipple = false;
        s.fogCoord = false;
        s.clip = null;
        s.pointSize = 1.0F;
        s.attribs.clear();
    }

    // glPushAttrib / glPopAttrib over the emulated state. Without them a state change made between the two outlived the
    // pop: ChromatiCraft's tile renderers (drawn for its items in slots too) push all attributes, switch to
    // BlendMode.ADDITIVEDARK with depth writes off and pop, and the block drawn after them took the leftover blending.

    private record Attribs(int mask, boolean texture2d, boolean blend, int blendSrc, int blendDst, boolean legacyDepthTest,
            boolean depthTest, int depthFunc, boolean depthWrite, int colorWrite, boolean lighting, boolean alphaTest, int alphaFunc, float alphaRef, float r, float g, float b, float a,
            int activeUnit, boolean lightmap, ResourceLocation texture, String sheet, boolean fog, boolean cull, boolean startCulled, boolean cullSet, int cullFace, int frontFace, boolean flat, boolean smooth,
            boolean scissor, int[] scissorBox, int[] viewport, int clipMask, float[][] clipPlanes, float lineWidth,
            boolean lineStipple, int stippleFactor, int stipplePattern, boolean logic, int logicOp, boolean worldGuiLights, SlotLight.Lights oldLights, boolean rescaleNormal, boolean normalizeNormals,
            boolean colorSum, float[] secondary, boolean polygonStipple, int[] stippleRows, float[] rasterAt, float[] rasterColour,
            boolean rasterValid, float zoomX, float zoomY, boolean fogCoord, boolean colorMaterial, int colorMaterialMode,
            PixelTransfer.Modes pixels, Evaluators.Saved evaluators, float fogAt, boolean edge, Buffers buffers,
            int polygonFront, int polygonBack, int boundById) {}

    /**
     * The buffers read from (GL_PIXEL_MODE_BIT) and drawn to (GL_COLOR_BUFFER_BIT) as they were before the code after a push chose others. They are asked for only
     * then, so that a push costs no question to the driver, and belong to the framebuffer bound at that time.
     */
    static final class Buffers {
        private int readOf = -1, drawOf = -1;
        private int[] read, draw;

        void keep(boolean drawn, int framebuffer, int... was) {
            if (drawn && drawOf < 0) {
                drawOf = framebuffer;
                draw = was;
            } else if (!drawn && readOf < 0) {
                readOf = framebuffer;
                read = was;
            }
        }

        /** The buffers to choose again in this framebuffer, or null when they were not changed. */
        int[] was(boolean drawn, int framebuffer) {
            return drawn ? drawOf == framebuffer ? draw : null : readOf == framebuffer ? read : null;
        }

        boolean changed(boolean drawn) {
            return (drawn ? drawOf : readOf) >= 0;
        }
    }

    /** The innermost push that saves this choice; null without one. */
    static Buffers mcc$savedBuffers(boolean drawn) {
        for (Attribs a : st().attribs) if ((a.mask() & (drawn ? GL_COLOR_BUFFER_BIT : GL_PIXEL_MODE_BIT)) != 0) return a.buffers();
        return null;
    }

    private static int bound(boolean drawn) {
        return org.lwjgl.opengl.GL11.glGetInteger(drawn ? org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER_BINDING : org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER_BINDING);
    }

    /** What {@code glDrawBuffer}, {@code glDrawBuffers} or {@code glReadBuffer} chose last; without the outputs at the end that go nowhere. */
    private static int[] chosen(boolean drawn) {
        if (!drawn) return new int[] {org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL11.GL_READ_BUFFER)};
        int[] out = new int[Math.max(1, org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL20.GL_MAX_DRAW_BUFFERS))];
        for (int i = 0; i < out.length; i++) out[i] = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL20.GL_DRAW_BUFFER0 + i);
        return withoutUnusedEnd(out);
    }

    static int[] withoutUnusedEnd(int[] buffers) {
        int used = buffers.length;
        while (used > 1 && buffers[used - 1] == org.lwjgl.opengl.GL11.GL_NONE) used--;
        return java.util.Arrays.copyOf(buffers, used);
    }

    /** {@code glDrawBuffers} of GL20 and its extensions. */
    public static void mcc$drawBuffers(int... buffers) {
        if (!RenderSystem.isOnRenderThread()) return;
        GuiHold.settle();
        mcc$bufferChange(true);
        org.lwjgl.opengl.GL20.glDrawBuffers(buffers);
    }

    /** Before {@code glDrawBuffer}, {@code glDrawBuffers} or {@code glReadBuffer}. */
    public static void mcc$bufferChange(boolean drawn) {
        if (!RenderSystem.isOnRenderThread()) return;
        if (drawn) mcc$beforeTargetChange();
        Buffers saved = mcc$savedBuffers(drawn);
        if (saved != null && !saved.changed(drawn))
            saved.keep(drawn, bound(drawn), chosen(drawn));
    }

    private static void restoreBuffers(Buffers saved) {
        if (!RenderSystem.isOnRenderThread()) return;
        if (saved.changed(true)) {
            int[] was = saved.was(true, bound(true));
            if (was != null) {
                mcc$beforeTargetChange();
                if (was.length == 1) org.lwjgl.opengl.GL11.glDrawBuffer(was[0]); // the window's own names are not for glDrawBuffers
                else org.lwjgl.opengl.GL20.glDrawBuffers(was);
            }
        }
        if (saved.changed(false)) {
            int[] was = saved.was(false, bound(false));
            if (was != null) org.lwjgl.opengl.GL11.glReadBuffer(was[0]);
        }
    }

    private static final int GL_CURRENT_BIT = 0x1, GL_LINE_BIT = 0x4, GL_POLYGON_BIT = 0x8, GL_POLYGON_STIPPLE_BIT = 0x10, GL_FOG_BIT = 0x80, GL_LIGHTING_BIT = 0x40, GL_DEPTH_BUFFER_BIT = 0x100, GL_ENABLE_BIT = 0x2000,
            GL_COLOR_BUFFER_BIT = 0x4000, GL_TEXTURE_BIT = 0x40000, GL_SCISSOR_BIT = 0x80000, GL_VIEWPORT_BIT = 0x800, GL_TRANSFORM_BIT = 0x1000, GL_PIXEL_MODE_BIT = 0x20, GL_EVAL_BIT = 0x10000;

    public static void pushAttrib(int mask) {
        State s = st();
        if (s.attribs.size() >= 16) return; // GL's own limit (GL_STACK_OVERFLOW): a renderer that never pops must not grow it
        boolean gl = RenderSystem.isOnRenderThread();
        s.attribs.push(new Attribs(mask, s.texture2d, s.blend, s.blendSrc, s.blendDst, s.legacyDepthTest, s.depthTest, s.depthFunc, s.depthWrite,
                s.colorWrite, s.lighting, s.alphaTest, s.alphaFunc, s.alphaRef, s.r, s.g, s.b, s.a, s.activeUnit, s.lightmap, s.texture, s.sheet,
                s.fog, s.cull, s.startCulled, s.cullSet, s.cullFace, frontFaceSet(s), s.flat, s.smooth,
                // the scissor test, its box and the viewport go to GL at once (not batched): read back from GL, only when the mask saves them
                // and only on the render thread (the one with a GL context)
                gl && (mask & (GL_ENABLE_BIT | GL_SCISSOR_BIT)) != 0 && org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_SCISSOR_TEST),
                gl && (mask & GL_SCISSOR_BIT) != 0 ? scissorBox() : null,
                gl && (mask & GL_VIEWPORT_BIT) != 0 ? viewport() : null,
                // user clip planes: their enables are GL_ENABLE_BIT and GL_TRANSFORM_BIT state, the planes GL_TRANSFORM_BIT state
                s.clipMask, (mask & GL_TRANSFORM_BIT) != 0 ? copyPlanes(s.clipPlanes) : null, s.lineWidth,
                s.lineStipple, s.stippleFactor, s.stipplePattern, s.logic, s.logicOp, s.worldGuiLights, s.oldLights, s.rescaleNormal, s.normalizeNormals,
                s.colorSum, (mask & GL_CURRENT_BIT) != 0 ? s.secondary.clone() : null, s.polygonStipple, (mask & GL_POLYGON_STIPPLE_BIT) != 0 ? s.stippleRows.clone() : null,
                (mask & GL_CURRENT_BIT) != 0 ? PixelDraws.position() : null, (mask & GL_CURRENT_BIT) != 0 ? PixelDraws.colour() : null, PixelDraws.get(0x0B08) != 0, PixelDraws.get(0x0D16), PixelDraws.get(0x0D17), s.fogCoord,
                org.kylebeep.legacyconnector.core.glsl.LegacyFixedState.current().colorMaterial(), org.kylebeep.legacyconnector.core.glsl.LegacyFixedState.current().colorMaterialMode(),
                (mask & GL_PIXEL_MODE_BIT) != 0 ? PixelTransfer.modes() : null,
                (mask & (GL_ENABLE_BIT | GL_EVAL_BIT)) != 0 ? Evaluators.modes() : null, s.fogAt, s.immediate.edge(),
                (mask & (GL_COLOR_BUFFER_BIT | GL_PIXEL_MODE_BIT)) != 0 ? new Buffers() : null, s.polygonFront, s.polygonBack, boundById));
    }

    private static float[][] copyPlanes(float[][] planes) {
        float[][] copy = new float[planes.length][];
        for (int i = 0; i < planes.length; i++) copy[i] = planes[i].clone();
        return copy;
    }

    private static int[] viewport() {
        int[] box = new int[4];
        org.lwjgl.opengl.GL11.glGetIntegerv(org.lwjgl.opengl.GL11.GL_VIEWPORT, box);
        return box;
    }

    private static int[] scissorBox() {
        int[] box = new int[4];
        org.lwjgl.opengl.GL11.glGetIntegerv(org.lwjgl.opengl.GL11.GL_SCISSOR_BOX, box);
        return box;
    }

    /** Puts the saved values back through the legacy GL calls, so the real GL state follows the emulated one. */
    public static void popAttrib() {
        State st = st();
        Attribs s = st.attribs.poll();
        if (s == null) return;
        int m = s.mask();
        int current = st.activeUnit;
        boolean own = st.bakeOwn; // what is put back below is the caller's
        st.activeUnit = 0; // GL_TEXTURE_2D below is the main texture's
        if ((m & (GL_ENABLE_BIT | GL_TEXTURE_BIT)) != 0) {
            enable(3553, s.texture2d()); // GL_TEXTURE_2D
            st.lightmap = s.lightmap(); // DragonAPI's disableEntityLighting between push and pop must not leave everything full bright
        }
        if ((m & (GL_ENABLE_BIT | GL_COLOR_BUFFER_BIT)) != 0) enable(3042, s.blend()); // GL_BLEND
        if ((m & (GL_ENABLE_BIT | GL_COLOR_BUFFER_BIT)) != 0 && st.logic != s.logic()) enable(3058, s.logic()); // GL_COLOR_LOGIC_OP
        if ((m & GL_COLOR_BUFFER_BIT) != 0) st.logicOp = s.logicOp();
        if ((m & (GL_ENABLE_BIT | GL_POLYGON_BIT)) != 0) enable(2884, s.cull()); // GL_CULL_FACE
        if ((m & (GL_ENABLE_BIT | GL_DEPTH_BUFFER_BIT)) != 0) {
            enable(2929, s.legacyDepthTest()); // GL_DEPTH_TEST
            st.depthTest = s.depthTest(); // a screen's batched geometry depth-tests while its blits do not (see legacyDepthTest)
        }
        if ((m & (GL_ENABLE_BIT | GL_LIGHTING_BIT)) != 0) enable(2896, s.lighting()); // GL_LIGHTING
        if ((m & GL_LIGHTING_BIT) != 0 && org.kylebeep.legacyconnector.core.glsl.LegacyFixedState.current().colorMaterialMode() != s.colorMaterialMode())
            org.kylebeep.legacyconnector.core.glsl.LegacyFixedState.glColorMaterial(s.colorMaterialMode() == 0 ? 0x0405 : 0x0408, s.colorMaterialMode()); // GL_BACK, GL_FRONT_AND_BACK
        if ((m & (GL_ENABLE_BIT | GL_LIGHTING_BIT)) != 0) org.kylebeep.legacyconnector.core.glsl.LegacyFixedState.glColorMaterial(s.colorMaterial());
        if ((m & (GL_ENABLE_BIT | GL_SCISSOR_BIT)) != 0 && RenderSystem.isOnRenderThread()) enable(3089, s.scissor()); // GL_SCISSOR_TEST
        if (s.viewport() != null) {
            int[] v = s.viewport();
            org.kylebeep.legacyconnector.compat.nei.PageWindow.asIs(() -> legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glViewport(v[0], v[1], v[2], v[3]));
        }
        if (s.scissorBox() != null) {
            int[] b = s.scissorBox();
            org.kylebeep.legacyconnector.compat.nei.PageWindow.asIs(() -> legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glScissor(b[0], b[1], b[2], b[3]));
        }
        if ((m & (GL_ENABLE_BIT | GL_FOG_BIT)) != 0) enable(2912, s.fog()); // GL_FOG
        if ((m & (GL_ENABLE_BIT | GL_POLYGON_BIT)) != 0) enable(2884, s.cull()); // GL_CULL_FACE
        if ((m & (GL_ENABLE_BIT | GL_POLYGON_BIT)) != 0) {
            st.startCulled = s.startCulled();
            st.cullSet = s.cullSet();
        }
        if ((m & GL_POLYGON_BIT) != 0) {
            st.polygonFront = s.polygonFront();
            st.polygonBack = s.polygonBack();
            if (s.cullFace() != st.cullFace) legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glCullFace(s.cullFace());
            if (s.frontFace() != frontFaceSet(st)) legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glFrontFace(s.frontFace());
        }
        if ((m & GL_LIGHTING_BIT) != 0) { // glShadeModel, and where the lights stand
            st.flat = s.flat();
            st.smooth = s.smooth();
            st.worldGuiLights = s.worldGuiLights();
            st.oldLights = s.oldLights();
        }
        if ((m & (GL_ENABLE_BIT | GL_TRANSFORM_BIT)) != 0) { // GL_RESCALE_NORMAL, GL_NORMALIZE
            if (st.rescaleNormal != s.rescaleNormal()) setRescaleNormal(s.rescaleNormal());
            st.normalizeNormals = s.normalizeNormals();
        }
        if ((m & GL_LINE_BIT) != 0) st.lineWidth = s.lineWidth();
        if ((m & (GL_ENABLE_BIT | GL_LINE_BIT)) != 0) st.lineStipple = s.lineStipple();
        if ((m & GL_LINE_BIT) != 0) {
            st.stippleFactor = s.stippleFactor();
            st.stipplePattern = s.stipplePattern();
        }
        if (s.stippleRows() != null) mcc$stipplePattern(s.stippleRows());
        if ((m & (GL_ENABLE_BIT | GL_POLYGON_BIT)) != 0) mcc$polygonStipple(s.polygonStipple());
        if ((m & GL_CURRENT_BIT) != 0) {
            mcc$secondaryColor(s.secondary()[0], s.secondary()[1], s.secondary()[2]);
            mcc$fogCoord(s.fogAt());
            st.immediate.edge(s.edge());
        }
        if (s.buffers() != null) restoreBuffers(s.buffers());
        if (s.evaluators() != null) Evaluators.restore(s.evaluators(), (m & GL_EVAL_BIT) != 0);
        if ((m & (GL_ENABLE_BIT | GL_FOG_BIT)) != 0) mcc$colorSum(s.colorSum());
        if ((m & GL_FOG_BIT) != 0) mcc$fogSource(s.fogCoord() ? GL_FOG_COORD : 0);
        if ((m & GL_CURRENT_BIT) != 0) PixelDraws.restore(s.rasterAt(), s.rasterColour(), s.rasterValid());
        if ((m & GL_PIXEL_MODE_BIT) != 0) {
            PixelDraws.zoom(s.zoomX(), s.zoomY());
            PixelTransfer.restore(s.pixels());
        }
        if ((m & (GL_ENABLE_BIT | GL_TRANSFORM_BIT)) != 0) {
            boolean changed = st.clipMask != s.clipMask();
            if (s.clipPlanes() != null) {
                for (int i = 0; i < 6; i++) {
                    if (!java.util.Arrays.equals(st.clipPlanes[i], s.clipPlanes()[i])) changed = true;
                    System.arraycopy(s.clipPlanes()[i], 0, st.clipPlanes[i], 0, 4);
                }
            }
            st.clipMask = s.clipMask();
            if (changed) clipChanged(st);
        }
        if ((m & (GL_ENABLE_BIT | GL_COLOR_BUFFER_BIT)) != 0) enable(3008, s.alphaTest()); // GL_ALPHA_TEST
        if ((m & GL_COLOR_BUFFER_BIT) != 0) legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glAlphaFunc(s.alphaFunc(), s.alphaRef());
        if ((m & GL_COLOR_BUFFER_BIT) != 0) {
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glBlendFunc(s.blendSrc(), s.blendDst());
            int c = s.colorWrite();
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glColorMask((c & 1) != 0, (c & 2) != 0, (c & 4) != 0, (c & 8) != 0);
        }
        if ((m & GL_DEPTH_BUFFER_BIT) != 0) {
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDepthFunc(s.depthFunc());
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDepthMask(s.depthWrite());
        }
        if ((m & GL_CURRENT_BIT) != 0) {
            st.bakeColorDep |= st.bakeColor != 0; // the colour goes back to what it was: what the list drew in between depends on it
            color(s.r(), s.g(), s.b(), s.a());
        }
        // GL_TEXTURE_BIT also saves the bound texture: DragonAPI's tooltip pushes every attribute, draws its text (binding the font sheet)
        // and pops, and ChromatiCraft's Lexicon then drew its book art without binding it again, as the font atlas (a wall of characters)
        if ((m & GL_TEXTURE_BIT) != 0) st.bakeTextureDep |= st.bakeTexture != 0; // back to what it was: maybe the caller's
        if ((m & GL_TEXTURE_BIT) != 0 && s.texture() != null && !s.texture().equals(st.texture)) {
            bindTexture(s.texture());
            st.sheet = s.sheet();
        }
        if ((m & GL_TEXTURE_BIT) != 0 && RenderSystem.isOnRenderThread()) boundById = s.boundById();
        st.activeUnit = (m & GL_TEXTURE_BIT) != 0 ? s.activeUnit() : current;
        st.bakeOwn = own;
    }

    private static void enable(int cap, boolean on) {
        if (on) legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glEnable(cap);
        else legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDisable(cap);
    }

    /**
     * A GL_LINES segment in the world through the line pipeline (screen-space width); false when there is nowhere to draw it
     * (chunk capture), and the caller draws a thin quad instead.
     */
    public static boolean line(double[] a, double[] b) {
        State s = st();
        PoseStack p = pose(s);
        if (p == null || s.capture != null) return false;
        s.quadCount++;
        if (s.box != null) grow(s, a, b);
        if (gui(s) == null) {
            // asked through a method handle: once per draw call (a wireframe display list is thousands of lines), not per line
            boolean shadow;
            if (s.inDraw) {
                if (s.shadowCache == 0) s.shadowCache = IrisState.compatShadowPass() ? (byte) 1 : (byte) 2;
                shadow = s.shadowCache == 1;
            } else shadow = IrisState.compatShadowPass();
            if (shadow) return true; // lines are overlays: none in Iris's shadow map
        }
        VertexConsumer buffer;
        // a mod's shader program bound (docs/wiki/Rendering.md, "Legacy shader programs"): the lines draw through it too
        final boolean additive = s.blend && s.additive;
        final int lineProgram = org.kylebeep.legacyconnector.core.glsl.LegacyPrograms.currentId();
        if (s.inDraw && s.lineBuffer != null && s.lineBufferDepth == s.depthTest && s.lineBufferWidth == s.lineWidth && s.lineBufferProgram == lineProgram
                && s.lineBufferAdditive == additive && s.lineBufferWrites == s.depthWrite) {
            buffer = s.lineBuffer; // the lines of one draw call share their buffer (a lookup per line was the cost of a wireframe)
        } else {
            s.drawBuffer = null; // another render type: the quads' buffer may be ended by this lookup
            buffer = buffers(s).getBuffer(programmed(s, LegacyRenderTypes.lines(s.depthTest, s.depthWrite, s.lineWidth, additive, s.additiveAlpha)));
            s.lineBufferProgram = lineProgram;
            if (s.inDraw) {
                s.lineBuffer = buffer;
                s.lineBufferDepth = s.depthTest;
                s.lineBufferWidth = s.lineWidth;
                s.lineBufferAdditive = additive;
                s.lineBufferWrites = s.depthWrite;
            }
        }
        PoseStack.Pose last = p.last();
        float nx = (float) (b[0] - a[0]), ny = (float) (b[1] - a[1]), nz = (float) (b[2] - a[2]);
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        nx /= len;
        ny /= len;
        nz /= len;
        buffer.addVertex(last, (float) a[0], (float) a[1], (float) a[2]).setColor((int) color(s, a)).setNormal(last, nx, ny, nz);
        buffer.addVertex(last, (float) b[0], (float) b[1], (float) b[2]).setColor((int) color(s, b)).setNormal(last, nx, ny, nz);
        return true;
    }

    private static final ResourceLocation WHITE_TEXTURE = ResourceLocation.withDefaultNamespace("textures/misc/white.png");

    /** Entity-style buffer for the bound texture, used by legacy models. */
    public static VertexConsumer modelBuffer() {
        return modelBuffer(null, null);
    }

    /** {@link #modelBuffer()} for the boxes of a part drawn at {@code pose}: they take the way of the layers that lie on them ({@link PartLayers}). */
    public static VertexConsumer modelBuffer(PartLayers part, PoseStack.Pose pose) {
        State s = st();
        if (s.armorGlint != null) return CornerByCorner.of(s.armorGlint.getBuffer(RenderType.armorEntityGlint()));
        var program = s.texture2d ? null : org.kylebeep.legacyconnector.core.glsl.LegacyPrograms.currentReadingTexture();
        if (program != null) { // see programQuad
            ResourceLocation bound = s.texture;
            s.texture2d = true;
            if (program.fixedFragment()) s.texture = WHITE_TEXTURE;
            try {
                return modelBuffer(part, pose);
            } finally {
                s.texture2d = false;
                s.texture = bound;
            }
        }
        if (s.startCulled && !s.cull && s.blend && gui(s) == null) return flatModelBuffer(part, pose); // see startCulled
        VertexConsumer drawn = modelBuffer(s), buffer = drawn;
        if (buffer == DISCARD) return buffer;
        // GL_LIGHTING off in the world: the boxes take the unlit normal raw geometry takes there (vertex emission above), not their face
        // normals, which the entity shader shaded (a blade core drawn white with lighting off showed a grey side)
        // a mod's own vertex stage gets the normals and the colour as they were given
        SlotLight slot = shaderLight(s);
        boolean own = org.kylebeep.legacyconnector.core.glsl.LegacyPrograms.ownVertexStage();
        if (own) buffer = drawn;
        else if (slot != null) buffer = slotNormals(s, buffer, slot);
        else if (!s.lighting && gui(s) == null) buffer = new UnlitNormalConsumer(buffer, unlitNormal(s));
        else if (gui(s) == null && (s.r < 0.999F || s.g < 0.999F || s.b < 0.999F)) {
            org.joml.Vector3f[] lights = tintLights(s);
            if (lights != null) buffer = new LitTint.Consumer(buffer, lights);
        }
        // while the square skin itself is bound: 64x32 boxes find their parts in its upper half (a part that binds a texture of its own keeps its UVs)
        if (s.squareSkin != null && s.squareSkin.equals(s.texture)) buffer = new TextureMatrixConsumer(buffer, UPPER_HALF);
        // a legacy texture matrix (a model's 0-1 UVs mapped onto an atlas sprite by translate and scale in GL_TEXTURE mode) moves the UVs of the boxes
        if (s.bakeProj != null) s.bakeProjLost = true; // a model's boxes take the matrix per corner
        if (s.textureMatrix != null && s.texture2d) buffer = new TextureMatrixConsumer(buffer, s.textureMatrix);
        if (part == null || !s.layers.ownWay(drawn)) return buffer;
        if (s.layersMatch) return CornerByCorner.of(buffer);
        if (!part.cornerByCorner()) s.layers.drawn(part, pose.pose(), buffer == drawn);
        return part.cornerByCorner() ? CornerByCorner.of(buffer) : buffer;
    }

    /** The V of a 64x32 sheet on a 64x64 one whose upper half has the same layout. */
    static final org.joml.Matrix4f UPPER_HALF = new org.joml.Matrix4f().scaling(1.0F, 0.5F, 1.0F);

    /**
     * Binds the game's own skin texture for legacy model parts. Skins were 64x32 in 1.7.10 and their boxes' UVs say so; the modern texture is 64x64 with the
     * old layout in its upper half, so the V of the boxes is halved for as long as this texture is the bound one. {@link #endModernSkin} ends it.
     */
    public static void bindModernSkin(ResourceLocation skin) {
        bindTexture(skin);
        st().squareSkin = skin;
    }

    public static void endModernSkin() {
        st().squareSkin = null;
    }

    /**
     * The normal of what is drawn with GL_LIGHTING off outside a screen, as vertex emission sets it: the front of a
     * flat slot, else straight up, not turned by the pose, which takes the full diffuse light of the level; under other lights (the figure in the
     * inventory) the normal that takes it there ({@link UnlitNormal}). A list that is baked is drawn under other lights later and keeps straight up.
     */
    private static float[] unlitNormal(State s) {
        if (s.flatSlot != null) {
            org.joml.Vector3f n = s.flatSlot.normal().transform(new org.joml.Vector3f(0.0F, 0.0F, 1.0F)).normalize();
            return new float[] {n.x, n.y, n.z};
        }
        if (s.bakeColor != 0 || !RenderSystem.isOnRenderThread()) return UnlitNormal.UP;
        org.joml.Vector3f[] lights = BakedLists.lights();
        return lights == null ? UnlitNormal.UP : UnlitNormal.of(lights[0], lights[1]);
    }

    /** The light directions for {@link LitTint} in the space the normals are written in, or null. */
    private static org.joml.Vector3f[] tintLights(State s) {
        if (!RenderSystem.isOnRenderThread()) return null;
        if (s.bakeColor == 0) return BakedLists.lights();
        s.bakeLit = true;
        return s.bakeLights;
    }

    /** The lights as the caller's pose sees them: a baked list whose colours were made for them is only good under the same ones. */
    static org.joml.Vector3f[] callerLights() {
        org.joml.Vector3f[] lights = BakedLists.lights();
        PoseStack.Pose caller = lights == null ? null : callerPose();
        if (caller == null) return null;
        return new org.joml.Vector3f[] {caller.normal().transformTranspose(new org.joml.Vector3f(lights[0])), caller.normal().transformTranspose(new org.joml.Vector3f(lights[1]))};
    }

    /** The lights the list's colours were made for, null when they do not depend on them. */
    static org.joml.Vector3f[] bakeLights(BakeRun run) {
        return run.s.bakeLit ? run.s.bakeLights : null;
    }

    private static VertexConsumer modelBuffer(State s) {
        s.carriesMasks = false; // not every type below asks statedState: one that sets no mask must not wait over glDepthMask like the one before it
        // model boxes count as drawn geometry too (an inventory block handler drawing a TESR model: Thaumcraft's crystals)
        s.quadCount++;
        s.boxLost = true;
        MultiBufferSource ordered = orderedBuffers(s);
        // Boxes follow GL_CULL_FACE like raw geometry. In the world they were always drawn from both sides, so a model of boxes without thickness whose
        // renderer switched culling on around it showed both faces of each box in one plane (Fisk's pizza box, #151). Off is still two-sided.
        boolean cullable = gui(s) != null || s.cull;
        MultiBufferSource buffers = gui(s) == null ? ordered : type -> {
            VertexConsumer buffer = ordered.getBuffer(type);
            GuiHold.boxes(type); // after: getting the buffer can end a batch of the same type
            return buffer;
        };
        // GL_TEXTURE_2D off: the boxes are drawn in the current colour alone. Left on the bound texture they showed whatever was
        // bound last (Advanced Lightsabers' crystals, coloured but with another block's pixels)
        ResourceLocation texture = s.texture2d ? s.texture : WHITE_TEXTURE;
        if (s.armorLayering) return buffers.getBuffer(armorType(s, texture));
        // untextured and unlit under a shader pack: the program raw geometry of that state takes, or one white blade is lit in some places only
        if (!s.texture2d && !s.lighting && !(s.blend && s.additive) && s.depthTest && packItem(s)) {
            return buffers.getBuffer(stated(s, s.blend ? LegacyRenderTypes.untextured() : LegacyRenderTypes.untexturedSolid(), LegacyFixedFunction.Kind.COLOR));
        }
        // blended models keep their blending, as raw geometry does: Thaumcraft's infusion matrix draws its glowing runes as
        // a second additive cube over the stone one, which drew opaque
        if (s.blend && (!s.texture2d || gui(s) == null)) {
            if (s.additive && IrisState.overridingShaders()) {
                if (IrisState.compatShadowPass()) return DISCARD;
                boolean depthTest = !s.additiveAlpha || s.depthTest;
                if (packItem(s) && !IrisState.blockEntityPhase())
                    return itemGlow(s, buffers, statedState(s, LegacyRenderTypes.itemGlow(texture, s.additiveAlpha, depthTest), false));
                return packGlow(s, buffers, texture, false);
            }
            if (packShining(s)) return buffers.getBuffer(fixed(s, statedState(s, LegacyRenderTypes.shining(texture, false), cullable), LegacyFixedFunction.Kind.EYES));
            if (s.additiveAlpha) return buffers.getBuffer(fixed(s, statedState(s, LegacyRenderTypes.additiveAlpha(texture, s.depthTest), cullable), LegacyFixedFunction.Kind.EYES));
            if (s.additive) return buffers.getBuffer(fixed(s, statedState(s, LegacyRenderTypes.additiveCutout(texture), cullable), LegacyFixedFunction.Kind.LIT));
            if (IrisState.overridingShaders() && binaryAlphaOverlay(s)) {
                // a lamp layer of a few texels drawn as plain alpha shows nothing in vanilla rendering (Doctor Octopus's claw lights:
                // the eye cube sits inside the claw), but a shader pack's entity pass showed it as a solid red cube on every claw
                if (TextureAlpha.sparse(texture)) return DISCARD;
                RenderType cutout = RenderType.entityCutoutNoCull(texture);
                return buffers.getBuffer(programmed(s, statedState(s, cutout, cullable)));
            }
            return buffers.getBuffer(fixed(s, statedState(s, LegacyRenderTypes.translucent(texture, false), cullable), LegacyFixedFunction.Kind.LIT));
        }
        RenderType solid = RenderType.entityCutoutNoCull(texture);
        // two-sided boxes keep the depth function too: a dying dragon's tail, drawn "equal" over what its second picture left, was solid
        return buffers.getBuffer(fixed(s, statedState(s, solid, cullable), LegacyFixedFunction.Kind.LIT));
    }

    /**
     * What a box of a worn piece is drawn with. The armour type knows no blending: with GL_BLEND on, a suit whose texture has half see-through pixels, a
     * faded part ({@code glColor4f} with less alpha) or additive light on it was solid. It stays where blending would give the same picture, so such a suit is
     * still in the depth buffer of a shader pack. The depth mask goes along in both cases: a see-through suit hid what was drawn behind it later.
     */
    static RenderType armorType(ResourceLocation texture) {
        return armorType(st(), texture);
    }

    private static RenderType armorType(State s, ResourceLocation texture) {
        if (packShining(s)) return fixed(s, statedState(s, LegacyRenderTypes.shining(texture, true), s.cull), LegacyFixedFunction.Kind.EYES);
        if (s.blend && !binaryAlphaOverlay(s)) return fixed(s, statedState(s, LegacyRenderTypes.armorTranslucent(texture), s.cull), LegacyFixedFunction.Kind.LIT);
        return fixed(s, statedState(s, RenderType.armorCutoutNoCull(texture), s.cull), LegacyFixedFunction.Kind.ARMOR);
    }

    /** Model boxes: the legacy alpha test and fog (see LegacyFixedFunction). */
    private static RenderType fixed(State s, RenderType type, LegacyFixedFunction.Kind kind) {
        RenderType programmed = programmed(s, type);
        if (programmed != type) return programmed;
        return LegacyFixedFunction.apply(type, kind, gui(s) == null, s.alphaTest, s.alphaFunc, s.alphaRef, s.fog, s.clip);
    }

    /**
     * An alpha-blended model that looks the same drawn as a cutout: plain alpha blending, full colour alpha, depth writes on and
     * a texture of only opaque and clear texels (TextureAlpha). With a shader pack it is drawn as one: Iris draws the translucent
     * entity type in its translucent batch and that did not stay behind the opaque models drawn with it. Fisk's Heroes redraws
     * Doctor Octopus's claws with a lamp texture (clear but for the red eye cube, which sits inside the claw with only its face
     * showing), and the whole eye cube drew over the claw as a solid red cube.
     */
    private static boolean binaryAlphaOverlay(State s) {
        if (s.bakeColor == 1) s.bakeColorDep = true;
        return s.blendSrc == 770 && s.blendDst == 771 && s.a >= 0.999F && s.depthWrite && s.depthTest && TextureAlpha.binary(s.texture);
    }

    /**
     * Drawing legacy armor: models go in front of the body they lie on, as modern armor does (Fisk's Heroes' suits use the
     * body's own boxes and lost to the skin at the same depth). 1.7.10's RendererLivingEntity had GL_CULL_FACE off around all of a living thing, also in
     * the figure of a screen, which has it on.
     */
    public static void setArmorLayering(boolean on) {
        State s = st();
        if (on == s.armorLayering) return;
        s.armorLayering = on;
        if (on) s.cullBeforeArmor = s.cull;
        s.cull = !on && s.cullBeforeArmor;
    }

    /**
     * Legacy code draws on a player, from an event of its renderer: nearer to the viewer, as the game draws armour. A 1.7.10 skin was the bare body; today's
     * has sleeves, jacket and trousers a quarter pixel above it, which is where such code puts a glove, and the two showed in stripes. Returns what it was.
     */
    static boolean setOverSkin(boolean on) {
        State s = st();
        boolean before = s.overSkin;
        s.overSkin = on;
        return before;
    }

    /**
     * For a model that is drawn in several layers at the same place, known before the first is drawn: a dyed piece of armor with its overlay, the
     * enchantment glint. All of them are computed alike, or they flicker through each other ({@link CornerByCorner}).
     */
    public static void setLayersMatch(boolean on) {
        st().layersMatch = on;
    }

    /**
     * Runs {@code model} once more as the enchantment glint over the legacy armor just drawn: its boxes go to the game's own armor glint, whatever texture
     * and blending the model sets. That type draws at equal depth with the armor type's offset, so what a model draws without boxes, which has no such
     * offset, is left out instead of being drawn a second time.
     */
    static void drawArmorGlint(PoseStack pose, MultiBufferSource buffers, int light, int overlay, Runnable model) {
        beginWorld(pose, type -> DISCARD, light, overlay);
        State s = st();
        s.armorGlint = buffers;
        try {
            model.run();
        } finally {
            s.armorGlint = null;
            end();
        }
    }

    // ------------------------------------------------------------------ baked display lists (see BakedLists)

    /** Everything a display list's output depends on that it does not set itself: the emulated state at the call and the frame's light. */
    record BakeState(ResourceLocation texture, String sheet, boolean texture2d, boolean blend, boolean depthTest, boolean additive,
            boolean additiveAlpha, boolean lighting, boolean lightmap, boolean legacyDepthTest, boolean depthWrite, int polygonFront, int polygonBack, float lineWidth,
            boolean armorLayering, boolean overSkin, boolean exactDepthState, boolean compatPack, int forcedLight, int blendSrc, int blendDst, int depthFunc,
            int colorWrite, int light, int overlay, int kind, float r, float g, float b, float a, boolean alphaTest, int alphaFunc, float alphaRef,
            boolean fog, boolean cull, boolean startCulled, int cullFace, int frontFace, boolean flat, boolean smooth, LegacyFog.WorldFog worldFog,
            LegacyFog.SkyFog skyFog, boolean projected) {}

    /** Calls that could not be baked by reason (1 no frame, 2 screen, 3 no buffers, 4 capture, 5 projection, 6 texture matrix, 7 texgen, 8 bounds, 9 matrix mode, 10 texture unit, 11 glBegin open, 12 item, 13 nested frames, 14 shadow pass, 15 see unkept); racy counts for logs. */
    static final int[] NOT_ELIGIBLE = new int[16];

    /** A baking run: the frame the list's draws go to, instead of the caller's. */
    static final class BakeRun {
        final State s;
        final PoseStack pose;
        private final Frame frame;
        private final int glChanges, attribs;
        private final boolean cullSet, ownBefore, colorSum;
        private final float[][] clipPlanes = new float[6][];
        private final float[] secondary;
        private final int[] stippleRows;
        private final float fogAt;

        private final org.joml.Matrix4f startPose;
        private final org.joml.Matrix3f startNormal;
        private final int boundBefore;

        private BakeRun(State s, PoseStack pose, Frame frame) {
            this.startPose = new org.joml.Matrix4f(pose.last().pose());
            this.startNormal = new org.joml.Matrix3f(pose.last().normal());
            this.s = s;
            this.pose = pose;
            this.frame = frame;
            this.glChanges = s.gl.changes;
            this.attribs = s.attribs.size();
            this.cullSet = s.cullSet;
            this.ownBefore = s.bakeOwn;
            this.boundBefore = boundById;
            this.colorSum = s.colorSum;
            for (int i = 0; i < 6; i++) clipPlanes[i] = s.clipPlanes[i].clone();
            this.secondary = s.secondary.clone();
            this.stippleRows = s.stippleRows.clone();
            this.fogAt = s.fogAt;
        }

        /** Whether the list set a clip plane, the secondary colour, the stipple, the fog coordinate or the edge flag, which no {@link BakeState} holds. */
        boolean ownState() {
            return s.bakeOwn || !s.immediate.edge();
        }

        /** Puts back what {@link #ownState} is about; all of it was off at the call ({@link RenderContext#unkept}). */
        private void restoreOwn() {
            boundById = boundBefore;
            for (int i = 0; i < 6; i++) System.arraycopy(clipPlanes[i], 0, s.clipPlanes[i], 0, 4);
            System.arraycopy(secondary, 0, s.secondary, 0, 3);
            System.arraycopy(stippleRows, 0, s.stippleRows, 0, 32);
            s.fogAt = fogAt;
            s.immediate.edge(true);
            if (s.clip != null || s.clipMask != 0 || s.polygonStipple || s.fogCoord || s.colorSum != colorSum) {
                s.clipMask = 0;
                s.polygonStipple = s.fogCoord = false;
                s.colorSum = colorSum;
                clipChanged(s);
            }
            s.bakeOwn = ownBefore;
        }

        /** Whether every draw used the texture projection the list was called under, and the list left it as it was. */
        boolean projectionKept() {
            return s.bakeProj == null || !s.bakeProjLost && s.bakeProj.equals(texProj(s, pose));
        }

        /** Whether the list left the caller's GL as it found it: no real GL change, attribute stack balanced. */
        boolean clean() {
            return s.gl.changes == glChanges && s.attribs.size() == attribs;
        }

        /** Whether the list left the matrix as it found it. */
        boolean poseBack() {
            return pose.clear() && pose.last().pose().equals(startPose, 1.0E-5F) && pose.last().normal().equals(startNormal, 1.0E-5F);
        }
    }

    /**
     * The state a display list call would draw under, or null when the call is not one that may be baked: not on the render thread, in a
     * screen, in a capture, under a legacy projection or texture matrix, in Iris's shadow pass, or with legacy code in the middle of a
     * draw. The geometry of a baked list is drawn at the call, not batched with the caller's, so only world frames qualify.
     */
    static BakeState bakeState() {
        if (!RenderSystem.isOnRenderThread() || org.kylebeep.legacyconnector.core.glsl.RenderModes.collecting()) return null;
        State s = st();
        Frame f = s.frames.peek();
        int no = f == null ? 1 : f.gui != null ? 2 : f.buffers == null || s.armorGlint != null ? 3 : s.capture != null ? 4 : s.projection != null ? 5
                : s.textureMatrix != null && !projected(s) ? 6 : s.texGenMask != 0 && !projected(s) || s.lineStipple || s.logic ? 7 : s.bounds != null ? 8 : s.matrixMode != GL_MODELVIEW ? 9
                : s.activeUnit != 0 ? 10 : s.immediate.isDrawing() ? 11 : !s.itemBrightness.isEmpty() || s.slotLight != null || s.worldGuiLights || s.guiItemInWorld && f.pose != null && GlNormals.stretched(f.pose.last()) ? 12 : s.frames.size() > 4 ? 13
                : IrisState.compatShadowPass() ? 14 : unkept() ? 15 : 0;
        if (no != 0) {
            NOT_ELIGIBLE[no]++;
            return null;
        }
        return new BakeState(s.texture, s.sheet, s.texture2d, s.blend, s.depthTest, s.additive, s.additiveAlpha, s.lighting, s.lightmap,
                s.legacyDepthTest, s.depthWrite, s.polygonFront, s.polygonBack, s.lineWidth, s.armorLayering, s.overSkin, f.exactDepthState, IrisState.overridingShaders(), s.forcedLight,
                s.blendSrc, s.blendDst, s.depthFunc, s.colorWrite, f.light, overlay(s, f), f.kind, s.r, s.g, s.b, s.a, s.alphaTest, s.alphaFunc, s.alphaRef,
                s.fog, s.cull, s.startCulled, s.cullFace, s.frontFace, s.flat, s.smooth, LegacyFog.worldFog(), bakeSkyFog(s, f), projected(s));
    }

    /**
     * Whether the draws of a world frame now take projective texture coordinates that the fixed-function program works out ({@link #texProj}): a baked list then
     * leaves them to the draw, which hands the program the projection of that call. A mask projected from the camera is another one in every frame.
     */
    private static boolean projected(State s) {
        return projectiveTexture(s) && s.capture == null && LegacyFixedFunction.projectiveAvailable(true);
    }

    /**
     * The texture projection of a call for geometry in the called list's own space: {@link #texProj} takes positions the caller's pose has been
     * applied to, so the pose goes into its position part.
     */
    static LegacyFixedFunction.TexProj callerProjection() {
        State s = st();
        PoseStack p = pose(s);
        return p == null ? null : texProj(s, p).under(p.last().pose());
    }

    /** What an item in a slot is drawn under: the state, the slot's light and how the item is turned and sized (not where it is). */
    record SlotState(BakeState state, SlotLight light, SlotLight.Lights old, boolean noOwnNormal, org.joml.Matrix3f turned, org.joml.Matrix3f normal,
            org.joml.Matrix3f flat) {
        boolean sameView(SlotState o) {
            return SlotLight.same(light, o.light) && old.equals(o.old) && noOwnNormal == o.noOwnNormal && turned.equals(o.turned, 1.0E-4F)
                    && normal.equals(o.normal, 1.0E-4F) && (flat == null ? o.flat == null : o.flat != null && flat.equals(o.flat, 1.0E-4F));
        }
    }

    /** The state a slot item's list or kept draw would draw under, or null when it cannot be drawn from a copy: as {@link #bakeState}, and only to plain buffers. */
    static SlotState slotState() {
        if (!RenderSystem.isOnRenderThread() || org.kylebeep.legacyconnector.core.glsl.RenderModes.collecting()) return null;
        State s = st();
        Frame f = s.frames.peek();
        if (f == null || f.gui != null || s.slotLight == null || s.capture != null || s.projection != null || s.textureMatrix != null || s.texGenMask != 0
                || s.bounds != null || s.matrixMode != GL_MODELVIEW || s.activeUnit != 0 || s.immediate.isDrawing() || s.frames.size() > 4
                || f.buffers == null || f.buffers.getClass() != MultiBufferSource.BufferSource.class) return null; // a subclass may draw later than it is told to
        PoseStack.Pose p = f.pose.last();
        org.joml.Matrix4f m = p.pose();
        if (m.m03() != 0.0F || m.m13() != 0.0F || m.m23() != 0.0F || m.m33() != 1.0F) return null;
        return new SlotState(bakeStateNow(s, f), s.slotLight, oldLights(s), s.noOwnNormal, new org.joml.Matrix3f(m), new org.joml.Matrix3f(p.normal()),
                s.flatSlot == null ? null : new org.joml.Matrix3f(s.flatSlot.normal()));
    }

    /** Whether a draw now lies in the world and is held against the depth there, as a further pass over an earlier draw is; nothing is kept in a shadow map. */
    static boolean depthTestedPass() {
        if (!RenderSystem.isOnRenderThread() || IrisState.compatShadowPass()) return false;
        State s = st();
        Frame f = s.frames.peek();
        return f != null && f.gui == null && f.buffers != null && s.capture == null && s.projection == null && s.bakeColor == 0 && s.depthTest;
    }

    static float[] emptyBox() {
        return new float[] {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
    }

    static void grow(float[] box, float x, float y, float z) {
        box[0] = Math.min(box[0], x);
        box[1] = Math.min(box[1], y);
        box[2] = Math.min(box[2], z);
        box[3] = Math.max(box[3], x);
        box[4] = Math.max(box[4], y);
        box[5] = Math.max(box[5], z);
    }

    private static void grow(State s, double[]... corners) {
        PoseStack p = pose(s);
        if (p == null) {
            s.boxLost = true;
            return;
        }
        org.joml.Matrix4f to = new org.joml.Matrix4f(s.boxSpace).mul(p.last().pose());
        org.joml.Vector3f at = new org.joml.Vector3f();
        for (double[] c : corners) {
            to.transformPosition((float) c[0], (float) c[1], (float) c[2], at);
            grow(s.box, at.x, at.y, at.z);
        }
    }

    /** Starts to find the box of what is drawn from here to {@link #measured}, in the space of the pose now; false when there is no pose. */
    static boolean measure() {
        PoseStack.Pose pose = callerPose();
        if (pose == null) return false;
        State s = st();
        s.boxSpace = new org.joml.Matrix4f(pose.pose()).invert();
        s.box = emptyBox();
        s.boxLost = false;
        return true;
    }

    /** The box since {@link #measure}, or null when nothing was seen or something was drawn that it does not hold (model boxes). */
    static float[] measured() {
        State s = st();
        float[] box = s.box;
        s.box = null;
        s.boxSpace = null;
        return s.boxLost || box == null || !(box[0] <= box[3] && box[1] <= box[4] && box[2] <= box[5]) ? null : box;
    }

    static boolean writesDepth() {
        return st().depthWrite;
    }

    /**
     * Whether a draw is one see-through flat particle that writes depth: a blended quad with a colour below full strength or a soft texture. 1.7.10 left
     * depth writing on for the lit layer (3), so such smoke cut squares out of the smoke behind it. Here it is drawn without, on purpose unlike the old
     * game. Solid particles and those made of more than one quad (models) keep it, they would show their far sides.
     */
    public static boolean seeThroughParticle(int mode, java.util.List<double[]> corners) {
        State s = st();
        Frame frame = s.frames.peek();
        if (frame == null || frame.kind != KIND_PARTICLES || !s.depthWrite || !s.blend || mode != 7 || corners.size() != 4) return false;
        for (double[] corner : corners) if ((corner[7] != 0.0D ? (int) (long) corner[5] : argbQuiet(s)) >>> 24 != 255) return true;
        // the block sheet is not scanned: what it shows is taken as solid
        return s.texture2d && !net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS.equals(s.texture) && !TextureAlpha.binary(s.texture);
    }

    /** The caller's pose as a number: the same for two draws that put the same corners in the same places. */
    static int poseKey() {
        PoseStack.Pose pose = callerPose();
        return pose == null ? 0 : pose.pose().hashCode();
    }

    /**
     * Whether something is on that a baked list or kept draw cannot follow, as no {@link BakeState} holds it: a clip plane, the secondary colour, the polygon
     * stipple or a fog coordinate ({@link State#clip}), corners without their edge, or a mod's own shader program, which draws no kept mesh.
     */
    static boolean unkept() {
        State s = st();
        return s.clip != null || !s.immediate.edge() || org.kylebeep.legacyconnector.core.glsl.LegacyPrograms.anyCurrent();
    }

    /** The caller's current pose (positions of a baked list are placed with it). */
    static PoseStack.Pose callerPose() {
        PoseStack p = pose(st());
        return p == null ? null : p.last();
    }

    /** {@code slot}: for an item in a slot, whose geometry is recorded turned and sized as there; else in the list's own space. */
    static BakeRun beginBake(MultiBufferSource recorder, SlotState slot) {
        State s = st();
        Frame top = s.frames.peek();
        PoseStack pose = new PoseStack();
        if (slot != null) {
            pose.last().pose().set(slot.turned);
            pose.last().normal().set(slot.normal);
        }
        Frame f = new Frame(null, pose, recorder, top.light, overlay(s, top), pose.last(), false, top.kind, top.exactDepthState);
        BakeRun r = new BakeRun(s, pose, f);
        s.bakeLights = callerLights();
        s.bakeLit = false;
        s.frames.push(f);
        s.bakeColor = 1;
        s.bakeFacing = false;
        s.bakeOwn = false;
        s.bakeColorDep = false;
        s.bakeTexture = 1;
        s.bakeTextureDep = false;
        s.bakeProj = slot == null && projected(s) ? texProj(s, pose) : null;
        s.bakeProjLost = false;
        return r;
    }

    /** Whether what the list drew depends on the colour it was called with. */
    static boolean bakeColorDependent(BakeRun run) {
        return run.s.bakeColorDep;
    }

    /** The colour after the list when it set one itself (r, g, b, a), else null. */
    static float[] bakeColorSet(BakeRun run) {
        State s = run.s;
        return s.bakeColor == 2 ? new float[] {s.r, s.g, s.b, s.a} : null;
    }

    /** Puts the colour a baked list leaves behind (what its replay would have set last). */
    static void setColorAfterBake(float[] c) {
        State s = st();
        s.r = c[0];
        s.g = c[1];
        s.b = c[2];
        s.a = c[3];
    }

    /** A texture as {@link #bindTexture} and {@link #setSheet} leave it. */
    record BoundTexture(ResourceLocation texture, String sheet) {}

    /** The recorder of a baking run takes geometry now. */
    static void bakeDraws() {
        State s = st();
        if (s.bakeTexture == 1) s.bakeTextureDep = true;
    }

    /** Whether what the list drew, or the texture it leaves, depends on the texture it was called with. */
    static boolean bakeTextureDependent(BakeRun run) {
        return run.s.bakeTextureDep;
    }

    /** The texture bound after the list when it bound one itself, else null. */
    static BoundTexture bakeTextureSet(BakeRun run, BakeState before) {
        State s = run.s;
        return s.bakeTexture == 2 || !java.util.Objects.equals(s.sheet, before.sheet()) ? new BoundTexture(s.texture, s.sheet) : null;
    }

    /** Binds the texture a baked list leaves bound (what its replay would have bound last). */
    static void setTextureAfterBake(BoundTexture left) {
        State s = st();
        s.texture = left.texture();
        s.sheet = left.sheet();
        boundById = -1;
        shaderTexture(left.texture());
    }

    private static void shaderTexture(ResourceLocation rl) {
        var game = Minecraft.getInstance(); // none in unit tests
        if (rl != null && rl != UNKNOWN_TEXTURE && game != null && game.getTextureManager() != null) RenderSystem.setShaderTexture(0, rl);
    }

    /** The same state with the colour left out of the comparison. */
    static BakeState withoutColor(BakeState k) {
        return without(k, true, false);
    }

    /** The same state with the colour or the texture left out of the comparison. */
    static BakeState without(BakeState k, boolean color, boolean texture) {
        if (!color && !texture) return k;
        return new BakeState(texture ? null : k.texture(), texture ? null : k.sheet(), k.texture2d(), k.blend(), k.depthTest(), k.additive(), k.additiveAlpha(), k.lighting(), k.lightmap(),
                k.legacyDepthTest(), k.depthWrite(), k.polygonFront(), k.polygonBack(), k.lineWidth(), k.armorLayering(), k.overSkin(), k.exactDepthState(), k.compatPack(), k.forcedLight(), k.blendSrc(),
                k.blendDst(), k.depthFunc(), k.colorWrite(), k.light(), k.overlay(), k.kind(), color ? 0 : k.r(), color ? 0 : k.g(), color ? 0 : k.b(), color ? 0 : k.a(), k.alphaTest(), k.alphaFunc(), k.alphaRef(),
                k.fog(), k.cull(), k.startCulled(), k.cullFace(), k.frontFace(), k.flat(), k.smooth(), k.worldFog(), k.skyFog(), k.projected());
    }

    /** Ends a baking run and puts the emulated state back as it was at the call (the list ran against it only to be recorded). */
    static void endBake(BakeRun run, BakeState before) {
        State s = run.s;
        Frame f = s.frames.peek();
        if (f == run.frame) s.frames.pop();
        run.restoreOwn();
        s.bakeColor = 0;
        s.bakeTexture = 0;
        s.bakeLights = null;
        s.bakeProj = null;
        if (!java.util.Objects.equals(s.texture, before.texture())) shaderTexture(before.texture());
        s.texture = before.texture();
        s.sheet = before.sheet();
        s.texture2d = before.texture2d();
        s.blend = before.blend();
        s.cull = before.cull();
        s.depthTest = before.depthTest();
        s.additive = before.additive();
        s.additiveAlpha = before.additiveAlpha();
        s.lighting = before.lighting();
        s.lightmap = before.lightmap();
        s.legacyDepthTest = before.legacyDepthTest();
        s.depthWrite = before.depthWrite();
        s.polygonFront = before.polygonFront();
        s.polygonBack = before.polygonBack();
        s.armorLayering = before.armorLayering();
        s.overSkin = before.overSkin();
        s.forcedLight = before.forcedLight();
        s.blendSrc = before.blendSrc();
        s.blendDst = before.blendDst();
        s.depthFunc = before.depthFunc();
        s.colorWrite = before.colorWrite();
        s.alphaTest = before.alphaTest();
        s.alphaFunc = before.alphaFunc();
        s.alphaRef = before.alphaRef();
        s.fog = before.fog();
        s.cull = before.cull();
        s.startCulled = before.startCulled();
        s.cullSet = run.cullSet;
        s.cullFace = before.cullFace();
        s.frontFace = before.frontFace();
        s.flat = before.flat();
        s.smooth = before.smooth();
        s.r = before.r();
        s.g = before.g();
        s.b = before.b();
        s.a = before.a();
    }

    /** Whether the emulated state is what {@code before} says (a list that changes the state for its caller cannot be baked). */
    static boolean bakeStateIs(BakeState before, boolean ignoreColor, boolean inSlot) {
        State st = st();
        ResourceLocation texture = st.texture;
        String sheet = st.sheet;
        // another texture left bound is no obstacle: the baked list binds it (bakeTextureSet)
        st.texture = before.texture();
        st.sheet = before.sheet();
        try {
            return bakeStateIsButTexture(before, ignoreColor, inSlot);
        } finally {
            st.texture = texture;
            st.sheet = sheet;
        }
    }

    private static boolean bakeStateIsButTexture(BakeState before, boolean ignoreColor, boolean inSlot) {
        State s = st();
        Frame f = s.frames.peek();
        if (f == null || s.matrixMode != GL_MODELVIEW || s.activeUnit != 0 || !inSlot && !s.itemBrightness.isEmpty()) return false;
        // a list that only switches culling off leaves the state as it was: where the context started with it is no GL state
        boolean started = s.startCulled;
        s.startCulled = before.startCulled();
        BakeState now = bakeStateNow(s, f);
        s.startCulled = started;
        return ignoreColor ? withoutColor(now).equals(withoutColor(before)) : now.equals(before);
    }

    /** Which parts of the emulated state differ from {@code before} (log text for a list that cannot be baked). */
    static String bakeStateDiff(BakeState before) {
        State s = st();
        Frame f = s.frames.peek();
        if (f == null) return "no frame";
        BakeState now = bakeStateNow(s, f);
        StringBuilder out = new StringBuilder();
        try {
            for (var c : BakeState.class.getRecordComponents()) {
                Object a = c.getAccessor().invoke(before), b = c.getAccessor().invoke(now);
                if (!java.util.Objects.equals(a, b)) out.append(c.getName()).append(' ').append(a).append("->").append(b).append("; ");
            }
        } catch (ReflectiveOperationException e) {
            out.append(e);
        }
        if (s.matrixMode != GL_MODELVIEW) out.append("matrixMode; ");
        if (s.activeUnit != 0) out.append("activeUnit; ");
        return out.toString();
    }

    static long quads() {
        return st().quadCount;
    }

    /** The fog a sky renderer set, for the untextured sky geometry that is drawn with it (it is part of the render type). */
    private static LegacyFog.SkyFog bakeSkyFog(State s, Frame f) {
        return f.kind == KIND_SKY && s.fog && !s.texture2d ? LegacyFog.skyFog() : null;
    }

    static BakeState bakeStateNow(State s, Frame f) {
        return new BakeState(s.texture, s.sheet, s.texture2d, s.blend, s.depthTest, s.additive, s.additiveAlpha, s.lighting, s.lightmap,
                s.legacyDepthTest, s.depthWrite, s.polygonFront, s.polygonBack, s.lineWidth, s.armorLayering, s.overSkin, f.exactDepthState, IrisState.overridingShaders(), s.forcedLight,
                s.blendSrc, s.blendDst, s.depthFunc, s.colorWrite, f.light, overlay(s, f), f.kind, s.r, s.g, s.b, s.a, s.alphaTest, s.alphaFunc, s.alphaRef,
                s.fog, s.cull, s.startCulled, s.cullFace, s.frontFace, s.flat, s.smooth, LegacyFog.worldFog(), bakeSkyFog(s, f), projected(s));
    }

    // ------------------------------------------------------------------ matrix stack

    public static void push() {
        State s = st();
        if (s.matrixMode == GL_TEXTURE) {
            if (s.activeUnit != 0) return;
            s.textureStack.push(s.textureMatrix == null ? new org.joml.Matrix4f() : new org.joml.Matrix4f(s.textureMatrix));
            return;
        }
        if (s.matrixMode == GL_PROJECTION) {
            if (beginProjection(s)) s.projectionStack.push(new org.joml.Matrix4f(s.projection));
            return;
        }
        s.modelIdentityPending = false;
        PoseStack p = pose(s);
        if (p != null) {
            p.pushPose();
            Frame top = s.frames.peek();
            if (top != null && top.pose == p) top.open[0]++;
        } else s.strayPushes++;
    }

    public static void pop() {
        State s = st();
        if (s.matrixMode == GL_TEXTURE) {
            if (s.activeUnit != 0) return;
            GuiMatrices scope = s.guiMatrices.peek();
            int floor = scope == null ? 0 : scope.textureStack.size();
            if (s.textureStack.size() > floor) s.textureMatrix = unlessIdentity(s.textureStack.pop());
            return;
        }
        if (s.matrixMode == GL_PROJECTION) {
            GuiMatrices scope = s.guiMatrices.peek();
            int floor = scope == null ? 0 : scope.projectionStack.size();
            if (s.projection == null || s.projectionStack.size() <= floor) return;
            org.joml.Matrix4f previous = s.projectionStack.pop();
            if (s.projectionStack.isEmpty() && previous.equals(s.savedProjection) && (scope == null || scope.projection == null)) endProjection(s);
            else setProjection(s, previous);
            return;
        }
        s.modelIdentityPending = false;
        Frame f = s.frames.peek();
        PoseStack p = f == null ? null : f.pose;
        // A pop with nothing pushed (legacy code is sloppy) must not remove the caller's base matrix: the caller's own pushes are
        // below it, and once the base is gone end() pops the whole stack looking for it (an item drawn in FTB Quests then failed
        // with an empty PoseStack in ItemRenderer.render).
        if (p != null) {
            if (!p.clear() && p.last() != f.base && f.open[0] > 0) {
                PoseStack.Pose popped = p.last();
                p.popPose();
                f.open[0]--;
                if (s.loadedIdentity != null && popped == s.loadedIdentity.pose) s.loadedIdentity = s.loadedIdentity.below;
                if (popped == s.foldedPose && s.projection != null) foldBase(s, p.last());
            }
        } else if (s.strayPushes > 0) {
            s.strayPushes--;
        }
    }

    public static void translate(double x, double y, double z) {
        State s = st();
        if (s.matrixMode != GL_MODELVIEW && multMatrix(s, new org.joml.Matrix4f().translation((float) x, (float) y, (float) z))) return;
        PoseStack p = pose(s);
        if (p != null) p.translate(x, y, z);
    }

    public static void rotate(float degrees, float x, float y, float z) {
        float len = (float) Math.sqrt(x * x + y * y + z * z);
        if (len == 0) return;
        State s = st();
        if (s.matrixMode != GL_MODELVIEW && multMatrix(s, new org.joml.Matrix4f().rotation((float) Math.toRadians(degrees), x / len, y / len, z / len))) return;
        PoseStack p = pose(s);
        if (p == null) return;
        p.mulPose(s.rotation.rotationAxis((float) Math.toRadians(degrees), x / len, y / len, z / len));
    }

    public static void scale(float x, float y, float z) {
        State s = st();
        if (s.matrixMode != GL_MODELVIEW && multMatrix(s, new org.joml.Matrix4f().scaling(x, y, z))) return;
        PoseStack p = pose(s);
        if (p != null) p.scale(x, y, z);
    }

    // ------------------------------------------------------------------ matrix modes (glMatrixMode)
    //
    // 1.7.10 code switches to GL_TEXTURE to scroll or scale texture coordinates (glints, energy fields) and to GL_PROJECTION
    // to draw its own perspective or orthographic view (Galacticraft's galaxy map, 3D previews in screens). Without the modes
    // those calls landed on the model-view matrix and moved the geometry instead.
    // Each texture unit has a texture matrix of its own; s.textureMatrix is the main unit's. The lightmap unit's (scale 1/256, translate 8 in
    // EntityRenderer.enableLightmap, which mods copy) is part of how lightmap coordinates are packed, so the calls on another unit change nothing here:
    // on the main unit's matrix they shrank every texture drawn afterwards to a single texel.

    public static void matrixMode(int mode) {
        st().matrixMode = mode;
    }

    /** Sets the legacy matrix mode to the model view and returns the mode before (for {@link #restoreMatrixMode}). */
    public static int modelViewMode() {
        State s = st();
        int before = s.matrixMode;
        s.matrixMode = GL_MODELVIEW;
        return before;
    }

    public static void restoreMatrixMode(int mode) {
        st().matrixMode = mode;
    }

    /** glLoadIdentity: the texture or legacy projection matrix, or the model-view while a legacy projection is in use. */
    public static void loadIdentity() {
        loadMatrix(new org.joml.Matrix4f());
    }

    /** No texture matrix at all for one that changes nothing: a list called after glPopMatrix or glLoadIdentity is one without, which is drawn from its mesh. */
    static org.joml.Matrix4f unlessIdentity(org.joml.Matrix4f m) {
        return m.equals(new org.joml.Matrix4f()) ? null : m;
    }

    public static void loadMatrix(org.joml.Matrix4f m) {
        State s = st();
        if (s.matrixMode == GL_TEXTURE) {
            if (s.activeUnit != 0) return;
            s.textureMatrix = unlessIdentity(new org.joml.Matrix4f(m));
        } else if (s.matrixMode == GL_PROJECTION) {
            if (!beginProjection(s)) return;
            // also after glPushMatrix, which begins the projection without replacing it; not once the code has set up a model-view of its own
            if (s.guiDepthShift == 0 && gui(s) != null && !m.equals(s.savedProjection) && s.foldedPose != null && pose(s).last() == s.foldedPose
                    && LegacyGuiDepth.untouched(s.foldedPose.pose(), s.foldedDepth)) {
                s.guiDepthShift = LegacyGuiDepth.shift(s.foldedPose.pose());
                s.foldedPose.pose().translateLocal(0, 0, s.guiDepthShift);
            }
            setProjection(s, m);
        } else if (s.projection == null && pose(s) != null && m.equals(new org.joml.Matrix4f())) {
            // glPushMatrix, glLoadIdentity, then glMatrixMode(GL_PROJECTION): the identity belongs to the projection the code is about to
            // start; beginProjection puts it into the pose (the HUD pass sits at a raised depth that a projection of its own would clip)
            s.modelIdentityPending = true;
            s.loadedIdentity = LoadedIdentity.of(s);
        } else if (s.projection != null && pose(s) != null) {
            // the model-view: only once the legacy code has its own projection (1.7.10's identity then means "no camera");
            // under the modern projection an identity would drop the screen or world transform the legacy code never set up
            pose(s).last().pose().set(m);
            pose(s).last().normal().identity();
        }
    }

    /**
     * {@code EntityRenderer.setupOverlayRendering}: the GUI's projection and model-view again, over a cleared depth buffer, whatever the code did to
     * the matrices before (a HUD that scaled its own part, or projected with a matrix of its own). As glLoadIdentity did, it replaces the matrices in
     * place: a later glPopMatrix still pops. Outside a GUI frame there is no GUI pass to return to, and nothing changes.
     */
    public static void mcc$setupOverlay() {
        State s = st();
        Frame f = s.frames.peek();
        if (f == null || f.gui == null || !f.isolated || !RenderSystem.isOnRenderThread()) return;
        GuiMatrices scope = s.guiMatrices.peek();
        if (scope == null) return;
        flushBatch(s, "the screen projection again");
        if (s.projection != null) setProjection(s, s.savedProjection);
        PoseStack.Pose top = f.pose.last();
        top.pose().set(scope.basePose);
        top.normal().set(scope.baseNormal);
        // a projection still emulated keeps the modern model-view in the pose; one that was already in force around this frame is in the base pose
        if (s.projection != null && scope.projection == null) top.pose().mulLocal(s.savedModelView);
        s.modelIdentityPending = false;
        s.matrixMode = GL_MODELVIEW;
        RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, net.minecraft.client.Minecraft.ON_OSX);
    }

    /** glMultMatrix, glOrtho and glFrustum (and translate/rotate/scale) in the texture or projection mode; false in the model-view mode. */
    public static boolean multMatrix(org.joml.Matrix4f m) {
        return multMatrix(st(), m);
    }

    private static boolean multMatrix(State s, org.joml.Matrix4f m) {
        if (s.matrixMode == GL_TEXTURE) {
            if (s.activeUnit != 0) return true;
            if (s.textureMatrix == null) s.textureMatrix = new org.joml.Matrix4f();
            s.textureMatrix.mul(m);
            return true;
        }
        if (s.matrixMode == GL_PROJECTION) {
            if (beginProjection(s)) setProjection(s, new org.joml.Matrix4f(s.projection).mul(m));
            return true;
        }
        return false;
    }

    /**
     * Starts emulating the projection: the modern one is saved, and the modern base model-view (the screen's depth offset)
     * moves into the current pose so that it can be identity while legacy code projects with its own matrix. False without a
     * legacy frame or off the render thread (then the calls are ignored as before).
     */
    private static boolean beginProjection(State s) {
        if (s.projection != null) return true;
        PoseStack p = pose(s);
        if (p == null || !RenderSystem.isOnRenderThread()) return false;
        flushBatch(s, "the projection");
        s.savedProjection = new org.joml.Matrix4f(RenderSystem.getProjectionMatrix());
        s.savedSorting = RenderSystem.getVertexSorting();
        s.savedModelView = new org.joml.Matrix4f(RenderSystem.getModelViewMatrix());
        s.projection = new org.joml.Matrix4f(s.savedProjection);
        s.loadedIdentity = null; // from here on the identity is a real one
        s.foldedPose = p.last();
        s.foldedPose.pose().mulLocal(s.savedModelView);
        if (s.modelIdentityPending) {
            s.foldedPose.pose().identity();
            s.foldedPose.normal().identity();
        }
        s.foldedDepth = s.modelIdentityPending ? Float.NaN : s.foldedPose.pose().m32();
        s.modelIdentityPending = false;
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.identity();
        RenderSystem.applyModelViewMatrix();
        return true;
    }

    /**
     * The pose that carried the modern base model-view was popped while the legacy projection is still in force (a portal or mirror that sets a camera of
     * its own between glPushMatrix and glPopMatrix): the matrix that comes back held the camera in 1.7.10, so the base goes into it now.
     */
    private static void foldBase(State s, PoseStack.Pose pose) {
        s.foldedPose = pose;
        pose.pose().mulLocal(s.savedModelView);
        s.foldedDepth = pose.pose().m32();
        if (s.guiDepthShift != 0) pose.pose().translateLocal(0, 0, s.guiDepthShift);
    }

    private static void setProjection(State s, org.joml.Matrix4f m) {
        try {
            flushBatch(s, "the projection");
        } finally {
            s.projection = new org.joml.Matrix4f(m);
            RenderSystem.setProjectionMatrix(s.projection, s.savedSorting);
            if (s.guiDepthShift != 0 && s.foldedPose != null && m.equals(s.savedProjection)) {
                // the game's own projection again (an inner glPopMatrix): what is drawn now belongs at the game's depth
                s.foldedPose.pose().translateLocal(0, 0, -s.guiDepthShift);
                s.guiDepthShift = 0;
            }
        }
    }

    /** The current pose as the modern renderer sees it: without the base model-view a legacy projection still in force put into it. */
    static org.joml.Matrix4f modernPose() {
        State s = st();
        org.joml.Matrix4f m = new org.joml.Matrix4f(pose(s).last().pose());
        return s.projection == null ? m : LegacyGuiDepth.unfold(m, s.savedModelView, s.guiDepthShift);
    }

    /** Puts the modern projection and model-view back (the legacy code popped its projection, or the frame ended). */
    private static void endProjection(State s) {
        if (s.projection == null) return;
        try {
            flushBatch(s, "the projection");
        } finally {
            try {
                RenderSystem.setProjectionMatrix(s.savedProjection, s.savedSorting);
            } finally {
                try {
                    RenderSystem.getModelViewStack().popMatrix();
                    RenderSystem.applyModelViewMatrix();
                } finally {
                    // The folded base may sit below the top pose when legacy code pops projection first.
                    if (s.foldedPose != null) LegacyGuiDepth.unfold(s.foldedPose.pose(), s.savedModelView, s.guiDepthShift);
                    s.projection = null;
                    s.projectionStack.clear();
                    s.foldedPose = null;
                    s.guiDepthShift = 0;
                    s.foldedDepth = Float.NaN;
                }
            }
        }
    }

    /** Draws the geometry batched so far, before the projection it was meant for changes. */
    private static void flushBatch(State s, String reason) {
        if (!DrawStats.ON) {
            flushBatch(s);
            return;
        }
        GuiGraphics gui = gui(s);
        MultiBufferSource.BufferSource source = gui != null ? gui.bufferSource() : batched(buffers(s));
        Object outer = DrawStats.begin(gui != null ? reason + " (screen)" : reason, source == null ? null : PendingBatches.sharedType(source));
        try {
            flushBatch(s);
        } finally {
            DrawStats.end(outer);
        }
    }

    /**
     * Whether a flush would certainly draw nothing and change nothing: no screen (its flush also puts the legacy GL state back) and the game's own
     * buffer source without a batch begun. A caller that would ask GL whether the flush is needed can skip the question then.
     */
    public static boolean mcc$nothingBatched() {
        State s = st();
        if (gui(s) != null) return false;
        MultiBufferSource.BufferSource source = batched(buffers(s));
        return source != null && PendingBatches.nothingStarted(source);
    }

    private static void flushBatch(State s) {
        GuiHold.settle();
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.event("RC.flushBatch");
        GuiGraphics gui = gui(s);
        if (gui != null) {
            mcc$flushGui(gui);
        } else {
            MultiBufferSource.BufferSource source = batched(buffers(s));
            if (source != null) source.endBatch();
        }
    }

    private static final java.lang.reflect.Field OUTLINE_SOURCE = outlineSourceField();

    private static java.lang.reflect.Field outlineSourceField() {
        try {
            return net.neoforged.fml.util.ObfuscationReflectionHelper.findField(net.minecraft.client.renderer.OutlineBufferSource.class, "bufferSource");
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * The shared buffer behind a frame's buffers, or null when there is none to draw early. A glowing entity is drawn through an
     * {@code OutlineBufferSource}, which wraps that buffer: left unflushed, its layers were drawn later with whatever GL state came
     * after, so a glowing legacy mob drew its layers in the wrong order and behind translucent blocks. Under a shader pack every entity and block
     * entity renderer gets a wrapper of Iris's around it: not looked behind, a mirror's stencil passes were drawn after the stencil test was off again.
     */
    static MultiBufferSource.BufferSource batched(MultiBufferSource buffers) {
        if (buffers instanceof MultiBufferSource.BufferSource source) return source;
        buffers = IrisState.unwrapped(buffers);
        if (buffers instanceof MultiBufferSource.BufferSource source) return source;
        if (buffers instanceof net.minecraft.client.renderer.OutlineBufferSource && OUTLINE_SOURCE != null) {
            try {
                return (MultiBufferSource.BufferSource) OUTLINE_SOURCE.get(buffers);
            } catch (IllegalAccessException e) {
                return null;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ glTexGen

    public static void mcc$texGenEnable(int coord, boolean on) {
        if (coord < 0 || coord > 3) return;
        State s = st();
        s.texGenOn[coord] = on;
        int mask = 0;
        for (int i = 0; i < 4; i++) if (s.texGenOn[i]) mask |= 1 << i;
        s.texGenMask = mask;
    }

    /** {@code glTexGeni(GL_S..GL_Q, GL_TEXTURE_GEN_MODE, mode)}. */
    public static void mcc$texGeni(int coord, int pname, int param) {
        coord -= 0x2000;
        if (coord < 0 || coord > 3 || pname != 0x2500) return;
        State s = st();
        uncomparedWhileBaking(s);
        s.texGenMode[coord] = param;
    }

    /** {@code glGetTexGen}: the mode or a plane (an eye plane as GL keeps it, in eye space); empty for anything else. */
    public static float[] mcc$getTexGen(int coord, int pname) {
        coord -= 0x2000;
        if (coord < 0 || coord > 3) return new float[0];
        State s = st();
        return switch (pname) {
            case 0x2500 -> new float[] {s.texGenMode[coord]};
            case 0x2501 -> s.texGenObjPlane[coord].clone();
            case 0x2502 -> s.texGenEyePlane[coord].clone();
            default -> new float[0];
        };
    }

    /** {@code glTexGen(GL_S..GL_Q, GL_OBJECT_PLANE | GL_EYE_PLANE, plane)}; an eye plane is taken through the inverse of the current modelview matrix, as GL does. */
    public static void mcc$texGenPlane(int coord, int pname, float x, float y, float z, float w) {
        coord -= 0x2000;
        if (coord < 0 || coord > 3) return;
        State s = st();
        uncomparedWhileBaking(s);
        if (pname == 0x2501) {
            s.texGenObjPlane[coord] = new float[] {x, y, z, w};
        } else if (pname == 0x2502) {
            org.joml.Vector4f v = new org.joml.Vector4f(x, y, z, w);
            PoseStack p = pose(s);
            if (p != null) new org.joml.Matrix4f(p.last().pose()).invert().transpose().transform(v);
            s.texGenEyePlane[coord] = new float[] {v.x, v.y, v.z, v.w};
        }
    }

    /**
     * Texture coordinates of a corner generated from its position (object or eye linear planes, the others keep the corner's own), then through the
     * emulated texture matrix with the perspective divide: the end-portal style effect of Thaumcraft's eldritch obelisk panel and other legacy
     * renderers.
     */
    private static final int TEXGEN_GRID = 8;

    private static final int Q_GRID = 16;

    /** Whether the corners gave a q of their own each ({@code glTexCoord4}): what lies between them is divided by theirs, not by one q. */
    private static boolean ownQ(double[] v0, double[] v1, double[] v2, double[] v3) {
        int at = LegacyVertices.Q;
        if (v0.length <= at || v1.length <= at || v2.length <= at || v3.length <= at) return false;
        double q = v0[at];
        return (v1[at] != q || v2[at] != q || v3[at] != q) && q > 0 && v1[at] > 0 && v2[at] > 0 && v3[at] > 0;
    }

    /** A point of a quad with a q per corner: position and colour between the corners', the texture coordinates divided by the q there. */
    static double[] divided(double[] v0, double[] v1, double[] v2, double[] v3, double u, double w) {
        double[][] v = {v0, v1, v2, v3};
        double[] share = {(1 - u) * (1 - w), u * (1 - w), u * w, (1 - u) * w}, r = v0.clone();
        java.util.Arrays.fill(r, 0, 6, 0);
        int at = LegacyVertices.Q;
        double q = 0;
        double[] channels = new double[4];
        for (int i = 0; i < 4; i++) {
            for (int k = 0; k < 3; k++) r[k] += share[i] * v[i][k];
            r[3] += share[i] * v[i][at] * v[i][3];
            r[4] += share[i] * v[i][at] * v[i][4];
            q += share[i] * v[i][at];
            for (int c = 0; c < 4; c++) channels[c] += share[i] * ((long) v[i][5] >> c * 8 & 255);
        }
        r[3] /= q;
        r[4] /= q;
        long argb = 0;
        for (int c = 0; c < 4; c++) argb |= Math.round(channels[c]) << c * 8;
        r[5] = argb;
        r[at] = 1;
        return r;
    }

    /** Bilinear point of a corner quad: position and texture coordinates interpolated (indices 0 to 4), colour and light taken from the first corner. */
    private static double[] lerp4(double[] v0, double[] v1, double[] v2, double[] v3, double u, double w) {
        double[] r = v0.clone();
        for (int k = 0; k < Math.min(5, v0.length); k++) {
            r[k] = (1 - u) * (1 - w) * v0[k] + u * (1 - w) * v1[k] + u * w * v2[k] + (1 - u) * w * v3[k];
        }
        return r;
    }

    private static double[] texGenerated(State s, double[] v, int slot) {
        double[] out = s.uvScratch[slot];
        if (out.length < v.length) out = s.uvScratch[slot] = new double[v.length];
        System.arraycopy(v, 0, out, 0, v.length);
        for (int k = v.length; k < out.length; k++) out[k] = 0.0D;
        float x = (float) v[0], y = (float) v[1], z = (float) v[2];
        float[] c = {(float) v[3], (float) v[4], 0F, 1F};
        org.joml.Vector4f eye = null;
        for (int i = 0; i < 4; i++) {
            if (!s.texGenOn[i]) continue;
            int mode = s.texGenMode[i];
            if (mode == 0x2401) {
                float[] pl = s.texGenObjPlane[i];
                c[i] = pl[0] * x + pl[1] * y + pl[2] * z + pl[3];
            } else if (mode == 0x2400) {
                if (eye == null) {
                    eye = new org.joml.Vector4f(x, y, z, 1F);
                    PoseStack p = pose(s);
                    if (p != null) p.last().pose().transform(eye);
                }
                float[] pl = s.texGenEyePlane[i];
                c[i] = pl[0] * eye.x + pl[1] * eye.y + pl[2] * eye.z + pl[3] * eye.w;
            }
        }
        org.joml.Vector4f tc = new org.joml.Vector4f(c[0], c[1], c[2], c[3]);
        if (s.textureMatrix != null) s.textureMatrix.transform(tc);
        float w = tc.w;
        if (Math.abs(w) > 1.0E-6F && w != 1F) {
            tc.x /= w;
            tc.y /= w;
        }
        out[3] = tc.x;
        out[4] = tc.y;
        return out;
    }

    /**
     * Whether the texture coordinates of the quads drawn now are projective: their w after the texture matrix varies (a generated q, or a
     * texture matrix whose last row is not (0, 0, 0, 1)). Per-vertex division (texGenerated) is exact only for affine coordinates.
     */
    private static boolean projectiveTexture(State s) {
        if (!s.texture2d) return false;
        if (s.texGenMask != 0 && s.texGenOn[3]) return true;
        org.joml.Matrix4f t = s.textureMatrix;
        return t != null && (t.m03() != 0.0F || t.m13() != 0.0F || t.m23() != 0.0F || t.m33() != 1.0F);
    }

    /**
     * The quads' texture coordinates as LegacyFixedFunction computes them per vertex: (s, t, r, q) = A (u, v, 0, 1) + B (position, 1) with
     * the position as emitted (through {@code p}'s pose, the space texGenerated takes eye positions in). Coordinates GL generates come from
     * the planes (an object plane through the inverse pose), the others from the corner's own (u, v, 0, 1); then the texture matrix.
     */
    private static LegacyFixedFunction.TexProj texProj(State s, PoseStack p) {
        org.joml.Matrix4f d = new org.joml.Matrix4f().zero(), g = new org.joml.Matrix4f().zero();
        org.joml.Matrix4f inverse = null;
        for (int i = 0; i < 4; i++) {
            int mode = s.texGenOn[i] ? s.texGenMode[i] : 0;
            if (mode == 0x2400) {
                float[] pl = s.texGenEyePlane[i];
                g.setRow(i, new org.joml.Vector4f(pl[0], pl[1], pl[2], pl[3]));
            } else if (mode == 0x2401) {
                if (inverse == null) inverse = new org.joml.Matrix4f(p.last().pose()).invert();
                float[] pl = s.texGenObjPlane[i];
                g.setRow(i, inverse.transformTranspose(new org.joml.Vector4f(pl[0], pl[1], pl[2], pl[3])));
            } else {
                org.joml.Vector4f unit = new org.joml.Vector4f();
                unit.setComponent(i, 1.0F);
                d.setRow(i, unit);
            }
        }
        org.joml.Matrix4f t = s.textureMatrix;
        if (t != null) {
            d = new org.joml.Matrix4f(t).mul(d);
            g = new org.joml.Matrix4f(t).mul(g);
        }
        return new LegacyFixedFunction.TexProj(d, g);
    }

    /** Texture coordinates of a corner through the emulated texture matrix, into the scratch corner {@code slot}. */
    private static double[] textured(State s, double[] v, int slot) {
        double[] out = s.uvScratch[slot];
        if (out.length < v.length) out = s.uvScratch[slot] = new double[v.length];
        System.arraycopy(v, 0, out, 0, v.length);
        for (int k = v.length; k < out.length; k++) out[k] = 0.0D;
        s.textureMatrix.transform(s.uv.set((float) v[3], (float) v[4], 0F, 1F));
        out[3] = s.uv.x;
        out[4] = s.uv.y;
        return out;
    }

    private static void resetMatrixModes(State s) {
        endProjection(s);
        s.matrixMode = GL_MODELVIEW;
        s.textureMatrix = null;
        s.textureStack.clear();
        java.util.Arrays.fill(s.texGenOn, false);
        s.texGenMask = 0;
    }
}
