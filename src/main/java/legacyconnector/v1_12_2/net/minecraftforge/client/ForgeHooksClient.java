package legacyconnector.v1_12_2.net.minecraftforge.client;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.vecmath.Matrix4f;
import javax.vecmath.Vector3f;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.BufferBuilder;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.GLAllocation;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.OpenGlHelper;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BakedQuad;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.VertexFormat;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.VertexFormatElement;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation;
import org.apache.commons.lang3.tuple.Pair;
import org.kylebeep.legacyconnector.util.Declared;

/** Forge's client hooks that rendering code calls directly. */
public class ForgeHooksClient {
    private static final FloatBuffer MATRIX_BUF = GLAllocation.createDirectFloatBuffer(16);
    /** Items drawn by a tile entity renderer (registerTESRItemStack): item -> meta -> tile entity class. */
    private static final Map<Item, Map<Integer, Class<?>>> TESR_ITEMS = new ConcurrentHashMap<>();

    /** Forge's hook at the end of {@code BlockColors.init}: every mod registers its block tints into the colours given. */
    public static void onBlockColorsInit(legacyconnector.v1_12_2.net.minecraft.client.renderer.color.BlockColors blockColors) {
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new legacyconnector.v1_12_2.net.minecraftforge.client.event.ColorHandlerEvent.Block(blockColors));
    }

    /** The same at the end of {@code ItemColors.init}. */
    public static void onItemColorsInit(legacyconnector.v1_12_2.net.minecraft.client.renderer.color.ItemColors itemColors,
            legacyconnector.v1_12_2.net.minecraft.client.renderer.color.BlockColors blockColors) {
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new legacyconnector.v1_12_2.net.minecraftforge.client.event.ColorHandlerEvent.Item(itemColors, blockColors));
    }

    /** The end of the world pass: mods' RenderWorldLastEvent listeners draw. */
    public static void dispatchRenderLast(legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderGlobal context, float partialTicks) {
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderWorldLastEvent(context, partialTicks));
    }

    /** Turns the camera to the bed's direction while the player sleeps in a bed the block says is one. */
    public static void orientBedCamera(legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
            legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, legacyconnector.v1_12_2.net.minecraft.entity.Entity entity) {
        legacyconnector.v1_12_2.net.minecraft.block.Block block = state.getBlock();
        if (block != null && block.isBed(state, world, pos, entity)) {
            legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.rotate(
                    (float) (block.getBedDirection(state, world, pos).getHorizontalIndex() * 90), 0.0F, 1.0F, 0.0F);
        }
    }

    /** The field of view after mods' {@code EntityViewRenderEvent.FOVModifier} listeners had their say. */
    public static float getFOVModifier(legacyconnector.v1_12_2.net.minecraft.client.renderer.EntityRenderer renderer,
            legacyconnector.v1_12_2.net.minecraft.entity.Entity entity, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, double renderPartialTicks,
            float fov) {
        legacyconnector.v1_12_2.net.minecraftforge.client.event.EntityViewRenderEvent.FOVModifier event =
                new legacyconnector.v1_12_2.net.minecraftforge.client.event.EntityViewRenderEvent.FOVModifier(renderer, entity, state, renderPartialTicks, fov);
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
        return event.getFOV();
    }

    /** Posts FogDensity; the density a handler that cancelled it chose, else -1. */
    public static float getFogDensity(legacyconnector.v1_12_2.net.minecraft.client.renderer.EntityRenderer renderer,
            legacyconnector.v1_12_2.net.minecraft.entity.Entity entity, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, float partial, float density) {
        var event = new legacyconnector.v1_12_2.net.minecraftforge.client.event.EntityViewRenderEvent.FogDensity(renderer, entity, state, partial, density);
        return legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event) ? event.getDensity() : -1.0F;
    }

    /** Posts RenderFogEvent after the fog was set up. */
    public static void onFogRender(legacyconnector.v1_12_2.net.minecraft.client.renderer.EntityRenderer renderer, legacyconnector.v1_12_2.net.minecraft.entity.Entity entity,
            legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, float partial, int mode, float distance) {
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new legacyconnector.v1_12_2.net.minecraftforge.client.event.EntityViewRenderEvent.RenderFogEvent(renderer, entity, state, partial, mode, distance));
    }

    /** Loads the post shader registered for the class of the entity being viewed through. */
    public static void loadEntityShader(legacyconnector.v1_12_2.net.minecraft.entity.Entity entity,
            legacyconnector.v1_12_2.net.minecraft.client.renderer.EntityRenderer entityRenderer) {
        var shader = entity == null ? null : legacyconnector.v1_12_2.net.minecraftforge.fml.client.registry.ClientRegistry.getEntityShader(entity.getClass());
        if (shader != null) entityRenderer.loadShader(shader);
    }

    /** Posts DrawBlockHighlightEvent; true when a handler cancelled the outline. */
    public static boolean onDrawBlockHighlight(legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderGlobal context,
            legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult target, int subID,
            float partialTicks) {
        return legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new legacyconnector.v1_12_2.net.minecraftforge.client.event.DrawBlockHighlightEvent(context, player, target, subID, partialTicks));
    }

    /** A block's model with every face showing the crack texture, for drawing the block being broken. */
    public static IBakedModel getDamageModel(IBakedModel model, legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite cracks,
            legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        var extended = state.getBlock().getExtendedState(state, world, pos);
        return new legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.SimpleBakedModel.Builder(extended, model, cracks, pos).makeBakedModel();
    }

    public static void setRenderLayer(BlockRenderLayer layer) {
        if (layer == null) MinecraftForgeClient.RENDER_LAYER.remove();
        else MinecraftForgeClient.RENDER_LAYER.set(layer);
    }

    public static void setRenderPass(int pass) {
        MinecraftForgeClient.RENDER_PASS.set(pass);
    }

    @Deprecated
    public static Pair<? extends IBakedModel, Matrix4f> handlePerspective(IBakedModel model, ItemCameraTransforms.TransformType type) {
        TRSRTransformation tr = org.kylebeep.legacyconnector.v1_12_2.client.CodeModels18.transform(model, model.getItemCameraTransforms().getTransform(type));
        Matrix4f mat = null;
        if (!tr.equals(TRSRTransformation.identity())) mat = tr.getMatrix();
        return Pair.of(model, mat);
    }

    /** Applies a model's display transform to the GL matrix (mirrored in x for the left hand) and returns the model to draw. */
    public static IBakedModel handleCameraTransforms(IBakedModel model, ItemCameraTransforms.TransformType cameraTransformType, boolean leftHandHackery) {
        Pair<? extends IBakedModel, Matrix4f> pair = model.handlePerspective(cameraTransformType);
        if (pair.getRight() != null) {
            Matrix4f matrix = new Matrix4f(pair.getRight());
            if (leftHandHackery) {
                Matrix4f flip = new Matrix4f();
                flip.setIdentity();
                flip.m00 = -1;
                matrix.mul(flip, matrix);
                matrix.mul(flip);
            }
            multiplyCurrentGlMatrix(matrix);
        }
        return pair.getLeft();
    }

    public static void multiplyCurrentGlMatrix(Matrix4f matrix) {
        synchronized (MATRIX_BUF) {
            MATRIX_BUF.clear();
            float[] t = new float[4];
            for (int i = 0; i < 4; i++) {
                matrix.getColumn(i, t);
                MATRIX_BUF.put(t);
            }
            MATRIX_BUF.flip();
            legacyconnector.v1_12_2.org.lwjgl.opengl.GL11.glMultMatrix(MATRIX_BUF);
        }
    }

    /** 1.8: the matrix of an item transform. The three turns are taken as radians, although a model file gives degrees: that is how Forge had it. */
    public static Matrix4f getMatrix(legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemTransformVec3f transform) {
        Matrix4f out = new Matrix4f();
        out.setIdentity();
        out.setTranslation(new Vector3f(transform.translation.x, transform.translation.y, transform.translation.z));
        Matrix4f step = new Matrix4f();
        step.rotY(transform.rotation.y);
        out.mul(step);
        step.rotX(transform.rotation.x);
        out.mul(step);
        step.rotZ(transform.rotation.z);
        out.mul(step);
        step.setIdentity();
        step.m00 = transform.scale.x;
        step.m11 = transform.scale.y;
        step.m22 = transform.scale.z;
        out.mul(step);
        return out;
    }

    /** 1.8: a model rotation's matrix, about the middle of the block. */
    public static Matrix4f getMatrix(legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelRotation modelRotation) {
        return modelRotation.getMatrix();
    }

    /** 1.8: asks the handlers of the block outline; true when one of them took it over. */
    public static boolean onDrawBlockHighlight(legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderGlobal context,
            legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult target,
            int subID, legacyconnector.v1_12_2.net.minecraft.item.ItemStack currentItem, float partialTicks) {
        return legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new legacyconnector.v1_12_2.net.minecraftforge.client.event.DrawBlockHighlightEvent(context, player, target, subID, currentItem, partialTicks));
    }

    /** Points the fixed-function array of one vertex element at the buffer and switches it on (what drawing a vertex buffer did for each element). */
    public static void preDraw(VertexFormatElement.EnumUsage attrType, VertexFormat format, int element, int stride, java.nio.ByteBuffer buffer) {
        VertexFormatElement attr = format.getElement(element);
        int count = attr.getElementCount();
        int constant = attr.getType().getGlConstant();
        buffer.position(format.getOffset(element));
        switch (attrType) {
            case POSITION -> {
                GlStateManager.glVertexPointer(count, constant, stride, buffer);
                GlStateManager.glEnableClientState(0x8074);
            }
            case NORMAL -> {
                if (count != 3) throw new IllegalArgumentException("Normal attribute should have the size 3: " + attr);
                GlStateManager.glNormalPointer(constant, stride, buffer);
                GlStateManager.glEnableClientState(0x8075);
            }
            case COLOR -> {
                GlStateManager.glColorPointer(count, constant, stride, buffer);
                GlStateManager.glEnableClientState(0x8076);
            }
            case UV -> {
                OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit + attr.getIndex());
                GlStateManager.glTexCoordPointer(count, constant, stride, buffer);
                GlStateManager.glEnableClientState(0x8078);
                OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
            }
            case GENERIC -> {
                // recorded as a mod's own GL20 calls are: switched on in the bound array they stayed in one of the game's
                org.kylebeep.legacyconnector.compat.jdk.GlCompat.glEnableVertexAttribArray(attr.getIndex());
                org.kylebeep.legacyconnector.compat.jdk.GlCompat.glVertexAttribPointerBuffer(attr.getIndex(), count, constant, false, stride, buffer);
            }
            default -> {
            }
        }
    }

    /** Switches the array of {@link #preDraw} off again. */
    public static void postDraw(VertexFormatElement.EnumUsage attrType, VertexFormat format, int element, int stride, java.nio.ByteBuffer buffer) {
        VertexFormatElement attr = format.getElement(element);
        switch (attrType) {
            case POSITION -> GlStateManager.glDisableClientState(0x8074);
            case NORMAL -> GlStateManager.glDisableClientState(0x8075);
            case COLOR -> {
                GlStateManager.glDisableClientState(0x8076);
                GlStateManager.resetColor();
            }
            case UV -> {
                OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit + attr.getIndex());
                GlStateManager.glDisableClientState(0x8078);
                OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
            }
            case GENERIC -> org.kylebeep.legacyconnector.compat.jdk.GlCompat.glDisableVertexAttribArray(attr.getIndex());
            default -> {
            }
        }
    }

    /** Colours the quad added last: its own vertex colours times the ARGB colour. */
    public static void putQuadColor(BufferBuilder renderer, BakedQuad quad, int color) {
        VertexFormat format = quad.getFormat();
        int size = format.getIntegerSize();
        int offset = format.hasColor() ? format.getColorOffset() / 4 : -1;
        for (int i = 0; i < 4; i++) {
            int own = offset < 0 ? -1 : quad.getVertexData()[offset + size * i]; // ABGR
            renderer.putColorRGBA(renderer.getColorIndex(4 - i), times(color >>> 16, own), times(color >>> 8, own >>> 8), times(color, own >>> 16),
                    times(color >>> 24, own >>> 24));
        }
    }

    private static int times(int a, int b) {
        return Math.min(255, (int) ((float) (a & 255) * (float) (b & 255) / 255.0F));
    }

    /**
     * Draws an item model whose quads carry light of their own or are not shaded: runs of quads alike in both are drawn together, each with the lightmap
     * raised to its light and the lighting on or off.
     */
    public static void renderLitItem(legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderItem ri, IBakedModel model, int color,
            legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        List<BakedQuad> quads = new ArrayList<>();
        for (EnumFacing side : EnumFacing.values()) quads.addAll(model.getQuads(null, side, 0L));
        quads.addAll(model.getQuads(null, null, 0L));
        if (quads.isEmpty()) return;
        List<BakedQuad> run = new ArrayList<>();
        int block = 0, sky = 0;
        boolean shade = true;
        boolean newLight = false, newShade = false; // what changed where the run began
        boolean special = false; // the run has light of its own or is not shaded
        for (int i = 0; i < quads.size(); i++) {
            BakedQuad quad = quads.get(i);
            int ownBlock = 0, ownSky = 0;
            if (quad.getFormat() != DefaultVertexFormats.ITEM && quad.getFormat().hasUvOffset(1)) {
                LightGatherer light = LightGatherer.INSTANCE;
                light.reset();
                quad.pipe(light);
                ownBlock = light.block;
                ownSky = light.sky;
            }
            boolean ownShade = quad.shouldApplyDiffuseLighting();
            boolean otherLight = ownBlock != block || ownSky != sky;
            boolean otherShade = ownShade != shade;
            if (otherLight || otherShade) {
                // plain quads before the first special one keep the light the caller set
                if (i > 0) drawRun(ri, color, stack, run, block, sky, shade, newLight && (special || run.size() < i), newShade);
                block = ownBlock;
                sky = ownSky;
                shade = ownShade;
                newLight = otherLight;
                newShade = otherShade;
                special = block > 0 || sky > 0 || !shade;
            }
            run.add(quad);
        }
        drawRun(ri, color, stack, run, block, sky, shade, newLight && (special || run.size() < quads.size()), newShade);
        if (special) {
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, OpenGlHelper.lastBrightnessX, OpenGlHelper.lastBrightnessY);
            GlStateManager.enableLighting();
        }
    }

    /** Draws and empties the run, after setting the lighting and the light where they changed. */
    private static void drawRun(legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderItem ri, int color, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack,
            List<BakedQuad> run, int block, int sky, boolean shade, boolean setLight, boolean setShade) {
        BufferBuilder buffer = Tessellator.getInstance().getBuffer();
        buffer.begin(7, DefaultVertexFormats.ITEM);
        float lastBlock = OpenGlHelper.lastBrightnessX, lastSky = OpenGlHelper.lastBrightnessY;
        if (setShade) {
            if (shade) GlStateManager.enableLighting();
            else GlStateManager.disableLighting();
        }
        if (setLight) OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, Math.max(block, lastBlock), Math.max(sky, lastSky));
        ri.renderQuads(buffer, run, color, stack);
        Tessellator.getInstance().draw();
        OpenGlHelper.lastBrightnessX = lastBlock;
        OpenGlHelper.lastBrightnessY = lastSky;
        run.clear();
    }

    /** The light a quad's second texture coordinates hold, in lightmap units (16 a level): the mean of its corners. */
    private static final class LightGatherer extends legacyconnector.v1_12_2.net.minecraftforge.client.model.pipeline.QuadGatheringTransformer {
        private static final VertexFormat FORMAT = new VertexFormat().addElement(DefaultVertexFormats.TEX_2F).addElement(DefaultVertexFormats.TEX_2S);
        static final LightGatherer INSTANCE = new LightGatherer();
        int block;
        int sky;

        LightGatherer() {
            setVertexFormat(FORMAT);
        }

        /** Forgets the last quad: one without the second coordinates has no light. */
        void reset() {
            block = 0;
            sky = 0;
            java.util.Arrays.fill(dataLength, (byte) 0);
        }

        @Override
        protected void processQuad() {
            if (dataLength[1] < 2) return;
            for (int i = 0; i < 4; i++) {
                block += (int) (quadData[1][i][0] * 0xFFFF / 0x20) * 4;
                sky += (int) (quadData[1][i][1] * 0xFFFF / 0x20) * 4;
            }
        }

        @Override
        public void setQuadTint(int tint) {
        }

        @Override
        public void setQuadOrientation(EnumFacing orientation) {
        }

        @Override
        public void setApplyDiffuseLighting(boolean diffuse) {
        }

        @Override
        public void setTexture(legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite texture) {
        }
    }

    /** Writes the face normal of an item-format quad (from its corner positions) into each vertex. */
    public static void fillNormal(int[] faceData, EnumFacing facing) {
        Vector3f v1 = getVertexPos(faceData, 3);
        Vector3f t = getVertexPos(faceData, 1);
        Vector3f v2 = getVertexPos(faceData, 2);
        v1.sub(t);
        t.set(getVertexPos(faceData, 0));
        v2.sub(t);
        v1.cross(v2, v1);
        v1.normalize();
        int x = ((byte) Math.round(v1.x * 127)) & 0xFF;
        int y = ((byte) Math.round(v1.y * 127)) & 0xFF;
        int z = ((byte) Math.round(v1.z * 127)) & 0xFF;
        int normal = x | (y << 0x08) | (z << 0x10);
        for (int i = 0; i < 4; i++) faceData[i * 7 + 6] = normal;
    }

    private static Vector3f getVertexPos(int[] data, int vertex) {
        int idx = vertex * 7;
        return new Vector3f(Float.intBitsToFloat(data[idx]), Float.intBitsToFloat(data[idx + 1]), Float.intBitsToFloat(data[idx + 2]));
    }

    /** Forge's item rendering through a tile entity renderer; remembered for the item renderer (see mcc$tesrItem). */
    @Deprecated
    public static void registerTESRItemStack(Item item, int metadata, Class<?> tileEntityClass) {
        if (item != null && tileEntityClass != null) TESR_ITEMS.computeIfAbsent(item, k -> new ConcurrentHashMap<>()).put(metadata, tileEntityClass);
    }

    public static Class<?> mcc$tesrItem(Item item, int metadata) {
        Map<Integer, Class<?>> m = TESR_ITEMS.get(item);
        return m == null ? null : m.get(metadata);
    }

    public static boolean shouldCauseBlockBreakReset(legacyconnector.v1_12_2.net.minecraft.item.ItemStack from, legacyconnector.v1_12_2.net.minecraft.item.ItemStack to) {
        return from.getItem().shouldCauseBlockBreakReset(from, to);
    }

    /** Whether the first person hand goes down for a changed stack ({@code slot} -1: the off hand): the question the game's own hand renderer asks. */
    public static boolean shouldCauseReequipAnimation(legacyconnector.v1_12_2.net.minecraft.item.ItemStack from, legacyconnector.v1_12_2.net.minecraft.item.ItemStack to, int slot) {
        var shown = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModernLive(from);
        var held = from == to ? shown : org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModernLive(to);
        Boolean said = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesR8A1122.REEQUIP.listed()
                ? org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesR8A1122.reequip(shown, held, slot) : null;
        return said != null ? said : net.neoforged.neoforge.client.ClientHooks.shouldCauseReequipAnimation(shown, held, slot);
    }

    // ------------------------------------------------------------------ area R2b: hooks that post Forge's client events

    /** Draws a screen between its DrawScreenEvent Pre (cancelling skips the drawing) and Post. */
    public static void drawScreen(legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen screen, int mouseX, int mouseY, float partialTicks) {
        var bus = legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
        if (!bus.post(new legacyconnector.v1_12_2.net.minecraftforge.client.event.GuiScreenEvent.DrawScreenEvent.Pre(screen, mouseX, mouseY, partialTicks))) {
            screen.drawScreen(mouseX, mouseY, partialTicks);
        }
        bus.post(new legacyconnector.v1_12_2.net.minecraftforge.client.event.GuiScreenEvent.DrawScreenEvent.Post(screen, mouseX, mouseY, partialTicks));
    }

    /** Posts ScreenshotEvent for an image about to be saved and returns it (cancelled, or with a changed file or message). */
    public static legacyconnector.v1_12_2.net.minecraftforge.client.event.ScreenshotEvent onScreenshot(java.awt.image.BufferedImage image, java.io.File file) {
        var event = new legacyconnector.v1_12_2.net.minecraftforge.client.event.ScreenshotEvent(image, file);
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
        return event;
    }

    /** Posts PlaySoundEvent; returns the sound to play instead (null: nothing). */
    public static legacyconnector.v1_12_2.net.minecraft.client.audio.ISound playSound(legacyconnector.v1_12_2.net.minecraft.client.audio.SoundManager manager,
            legacyconnector.v1_12_2.net.minecraft.client.audio.ISound sound) {
        var event = new legacyconnector.v1_12_2.net.minecraftforge.client.event.sound.PlaySoundEvent(manager, sound);
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
        return event.getResultSound();
    }

    /** Posts RenderHandEvent; true when a handler cancelled the hands. */
    public static boolean renderFirstPersonHand(legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderGlobal context, float partialTicks, int renderPass) {
        return legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderHandEvent(context, partialTicks, renderPass));
    }

    /** Posts RenderSpecificHandEvent for one hand; true when a handler drew the hand itself (cancelled it). */
    public static boolean renderSpecificFirstPersonHand(legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand, float partialTicks, float interpPitch,
            float swingProgress, float equipProgress, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        return legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderSpecificHandEvent(hand, partialTicks, interpPitch, swingProgress, equipProgress, stack));
    }

    /** The biome sky colour at a position, averaged over the biome blend radius of the video settings (RGB). */
    public static int getSkyBlendColour(legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos center) {
        var level = world == null ? null : world.mcc$level();
        if (level == null || center == null) return 0x78A7FF;
        var options = net.minecraft.client.Minecraft.getInstance().options;
        int radius = options == null ? 2 : options.biomeBlendRadius().get();
        int r = 0, g = 0, b = 0, n = 0;
        var pos = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int x = -radius; x <= radius; ++x) {
            for (int z = -radius; z <= radius; ++z) {
                pos.set(center.getX() + x, center.getY(), center.getZ() + z);
                int c = level.getBiome(pos).value().getSkyColor();
                r += (c & 0xFF0000) >> 16;
                g += (c & 0x00FF00) >> 8;
                b += c & 0x0000FF;
                ++n;
            }
        }
        return (r / n & 0xFF) << 16 | (g / n & 0xFF) << 8 | b / n & 0xFF;
    }

    /** Forge drew its version lines on the title screen here; the game's title screen shows NeoForge's. Returns the splash text. */
    public static String renderMainMenu(legacyconnector.v1_12_2.net.minecraft.client.gui.GuiMainMenu gui, legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer font,
            int width, int height, String splashText) {
        return splashText;
    }

    /** Item class -> its {@code getArmorModel(EntityLivingBase, ItemStack, EntityEquipmentSlot, ModelBiped)}, if it declares one. */
    private static final Map<Class<?>, java.util.Optional<java.lang.reflect.Method>> ARMOR_MODEL_HOOKS = new ConcurrentHashMap<>();

    /**
     * The item's own armour model (Forge's client-only {@code Item.getArmorModel}, found on the mod's item class), or the default.
     */
    public static legacyconnector.v1_12_2.net.minecraft.client.model.ModelBiped getArmorModel(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entityLiving,
            legacyconnector.v1_12_2.net.minecraft.item.ItemStack itemStack, legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot slot,
            legacyconnector.v1_12_2.net.minecraft.client.model.ModelBiped _default) {
        if (itemStack == null || itemStack.isEmpty()) return _default;
        Object item = itemStack.getItem();
        if (item == null) return _default;
        var hook = ARMOR_MODEL_HOOKS.computeIfAbsent(item.getClass(), c -> {
            try {
                return java.util.Optional.of(Declared.publicMethod(c, "getArmorModel", legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.class,
                        legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class, legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.class,
                        legacyconnector.v1_12_2.net.minecraft.client.model.ModelBiped.class));
            } catch (NoSuchMethodException | LinkageError e) {
                return java.util.Optional.empty();
            }
        });
        if (hook.isEmpty()) return _default;
        try {
            return hook.get().invoke(item, entityLiving, itemStack, slot, _default) instanceof legacyconnector.v1_12_2.net.minecraft.client.model.ModelBiped m ? m : _default;
        } catch (java.lang.reflect.InvocationTargetException e) {
            org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122.report("asking " + item.getClass().getName() + " for its armour model",
                    e.getCause() == null ? e : e.getCause());
            return _default;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return _default;
        }
    }

    /** 1.8's form: the equipment number (1 feet to 4 head) in place of the slot. */
    public static legacyconnector.v1_12_2.net.minecraft.client.model.ModelBiped getArmorModel(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entityLiving,
            legacyconnector.v1_12_2.net.minecraft.item.ItemStack itemStack, int slot, legacyconnector.v1_12_2.net.minecraft.client.model.ModelBiped _default) {
        return getArmorModel(entityLiving, itemStack, mcc$slot(slot), _default);
    }

    /** 1.8's form: the equipment number (1 feet to 4 head) in place of the slot. */
    public static String getArmorTexture(legacyconnector.v1_12_2.net.minecraft.entity.Entity entity, legacyconnector.v1_12_2.net.minecraft.item.ItemStack armor,
            String _default, int slot, String type) {
        return getArmorTexture(entity, armor, _default, mcc$slot(slot), type);
    }

    private static legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot mcc$slot(int slot) {
        return (legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot) org.kylebeep.legacyconnector.v1_8_9.bridge.Redirects189.slotOfIndex(slot);
    }

    /** 1.8 to 1.10's form, without the off hand's mirroring. */
    public static IBakedModel handleCameraTransforms(IBakedModel model, ItemCameraTransforms.TransformType cameraTransformType) {
        return handleCameraTransforms(model, cameraTransformType, false);
    }

    /** The item's armour texture ({@code Item.getArmorTexture}), or the default. */
    public static String getArmorTexture(legacyconnector.v1_12_2.net.minecraft.entity.Entity entity, legacyconnector.v1_12_2.net.minecraft.item.ItemStack armor,
            String _default, legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot slot, String type) {
        if (armor == null || armor.isEmpty() || armor.getItem() == null) return _default;
        String result = armor.getItem().getArmorTexture(armor, entity, slot, type);
        return result != null ? result : _default;
    }
}
