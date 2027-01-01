package legacyconnector.v1_12_2.net.minecraft.client.renderer;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.VertexBuffer;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldClient1122;

/**
 * 1.12.2 {@code Minecraft.renderGlobal}. The world, sky and chunks are the modern level renderer's: block updates mark its sections
 * dirty, and the box helpers mods use for outlines draw lines through the emulated GL. The meshes of vanilla's sky are built as 1.12.2 built them,
 * for mods' own sky renderers. Chunk internals (display lists, VBOs) have no modern counterpart and stay empty.
 */
public class RenderGlobal implements legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManagerReloadListener,
        legacyconnector.v1_12_2.net.minecraft.world.IWorldEventListener {
    private static final org.apache.logging.log4j.Logger LOGGER = org.apache.logging.log4j.LogManager.getLogger();
    private static final legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation MOON_PHASES_TEXTURES =
            new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("textures/environment/moon_phases.png");
    private static final legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation SUN_TEXTURES =
            new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("textures/environment/sun.png");
    private static RenderGlobal instance;
    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(() -> {
            var renderer = instance;
            if (renderer != null) renderer.mcc$discardWorldWork();
        });
    }

    public void mcc$discardWorldWork() {
        mcc$boundWorld = null;
        if (renderDispatcher != null) renderDispatcher.mcc$discardWorldWork();
    }
    private final Minecraft mc;
    /** The sky's stars, the plane above and the plane below ({@link org.kylebeep.legacyconnector.client.LegacySkyParts}): as buffers when {@link #vboEnabled}, else as lists. */
    public int starGLCallList = -1;
    public int glSkyList = -1;
    public int glSkyList2 = -1;
    public VertexBuffer starVBO;
    public VertexBuffer skyVBO;
    public VertexBuffer sky2VBO;
    private final legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.VertexFormat vertexBufferFormat =
            new legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.VertexFormat();
    private boolean vboEnabled;
    /** What makes the render chunks of {@link #viewFrustum}; one a mod puts here is asked for the whole grid ({@link #mcc$gridOfFactory}). */
    private legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.IRenderChunkFactory renderChunkFactory = new legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.VboChunkFactory();
    /** The renderer's age in ticks (cloud drift, animated skies). Brought up to date whenever the game's renderer is fetched, so reflective reads see it too. */
    public int cloudTickCounter;

    // Bookkeeping of 1.12's chunk search, with the values a renderer starts with. The modern renderer searches its sections itself and keeps
    // books of its own, so these only say what a mod that searches in its place has written.
    private double frustumUpdatePosX = Double.MIN_VALUE;
    private double frustumUpdatePosY = Double.MIN_VALUE;
    private double frustumUpdatePosZ = Double.MIN_VALUE;
    private int frustumUpdatePosChunkX = Integer.MIN_VALUE;
    private int frustumUpdatePosChunkY = Integer.MIN_VALUE;
    private int frustumUpdatePosChunkZ = Integer.MIN_VALUE;
    private int renderDistanceChunks = -1;
    private legacyconnector.v1_12_2.net.minecraft.client.renderer.culling.ClippingHelper debugFixedClippingHelper;
    private final Vector3d debugTerrainFrustumPosition = new Vector3d();

    public final Set<Object> chunksToUpdate = new java.util.LinkedHashSet<>();
    public final List<Object> renderInfos = new java.util.ArrayList<>();
    public final Map<BlockPos, Object> mapSoundPositions = new java.util.HashMap<>();
    /** The chunks queued per block layer for drawing ({@link ChunkRenderContainer}); a mod resets it for a view of its own. */
    public ChunkRenderContainer renderContainer = new VboRenderList();
    /** The grid of render chunks (the game's: a view of its sections, see {@link ViewFrustum}). */
    public ViewFrustum viewFrustum;
    /** The chunk builder (a view of the game's section dispatcher; mods build chunks at once through it). */
    public legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.ChunkRenderDispatcher renderDispatcher =
            new legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.ChunkRenderDispatcher();

    /**
     * 1.12.2's entry of the visible-chunk search ({@code renderInfos}): a chunk, the side it was reached from, the sides already crossed
     * and its step count from the camera. Mods that search the chunks around a camera of their own build these.
     */
    public class ContainerLocalRenderInformation {
        public final legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.RenderChunk renderChunk;
        public final legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing;
        public byte setFacing;
        public final int counter;

        public ContainerLocalRenderInformation(legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.RenderChunk renderChunkIn,
                legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facingIn, int counterIn) {
            this.renderChunk = renderChunkIn;
            this.facing = facingIn;
            this.counter = counterIn;
        }

        public void setDirection(byte dir, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facingIn) {
            this.setFacing = (byte) (this.setFacing | dir | 1 << facingIn.ordinal());
        }

        public boolean hasDirection(legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facingIn) {
            return (this.setFacing & 1 << facingIn.ordinal()) > 0;
        }
    }

    /** Whether glowing entities are drawn with an outline this frame (the modern level renderer's own outline pass). */
    public boolean isRenderEntityOutlines() {
        var renderer = net.minecraft.client.Minecraft.getInstance().levelRenderer;
        return renderer != null && renderer.shouldShowEntityOutlines();
    }

    /** Phantom: the target the outlines of glowing entities are drawn into (redirected to {@link #mcc$get$entityOutlineFramebuffer}). */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.client.shader.Framebuffer entityOutlineFramebuffer;
    /** Phantom: the outline post shader (redirected to {@link #mcc$get$entityOutlineShader}). */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.client.shader.ShaderGroup entityOutlineShader;
    /** Whether outlines were drawn last frame, so an empty frame clears them once; for legacy code that draws outlines (the modern renderer has its own). */
    private boolean entityOutlinesRendered;
    /** Frames 1.12 still waited before it drew entities after a renderer reload; nothing waits here, and what a mod writes changes nothing. */
    private int renderEntitiesStartupCounter;

    public static legacyconnector.v1_12_2.net.minecraft.client.shader.Framebuffer mcc$get$entityOutlineFramebuffer(RenderGlobal r) {
        var renderer = net.minecraft.client.Minecraft.getInstance().levelRenderer;
        return renderer == null ? null : legacyconnector.v1_12_2.net.minecraft.client.shader.Framebuffer.mcc$wrap(renderer.entityTarget());
    }

    /** The game keeps its own target. */
    public static void mcc$set$entityOutlineFramebuffer(RenderGlobal r, legacyconnector.v1_12_2.net.minecraft.client.shader.Framebuffer value) {
    }

    public static legacyconnector.v1_12_2.net.minecraft.client.shader.ShaderGroup mcc$get$entityOutlineShader(RenderGlobal r) {
        return Outlines.shader();
    }

    /** The game keeps its own shader. */
    public static void mcc$set$entityOutlineShader(RenderGlobal r, legacyconnector.v1_12_2.net.minecraft.client.shader.ShaderGroup value) {
    }

    /** Client-only types, out of the renderer's own signatures. */
    @net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
    private static final class Outlines {
        private static net.minecraft.client.renderer.PostChain chain;
        private static legacyconnector.v1_12_2.net.minecraft.client.shader.ShaderGroup view;

        /** The view of the outline chain, kept while the game keeps the chain ({@code ShaderGroup.mcc$of} remembers only the last one asked for). */
        static synchronized legacyconnector.v1_12_2.net.minecraft.client.shader.ShaderGroup shader() {
            var renderer = net.minecraft.client.Minecraft.getInstance().levelRenderer;
            var now = renderer == null ? null : (net.minecraft.client.renderer.PostChain) org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.get(
                    net.minecraft.client.renderer.LevelRenderer.class, renderer, "entityEffect");
            if (now != chain) {
                chain = now;
                view = legacyconnector.v1_12_2.net.minecraft.client.shader.ShaderGroup.mcc$of(now);
            }
            return view;
        }
    }

    /** Fits the outline targets to the size. */
    public void createBindEntityOutlineFbs(int width, int height) {
        var shader = Outlines.shader();
        if (shader != null) shader.createBindFramebuffers(width, height);
    }

    /** Draws the outline target over the bound framebuffer. */
    public void renderEntityOutlineFramebuffer() {
        if (isRenderEntityOutlines() && com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) net.minecraft.client.Minecraft.getInstance().levelRenderer.doEntityOutline();
    }

    /** Whether every visible chunk is built. */
    public boolean hasNoChunkUpdates() {
        return chunksToUpdate.isEmpty() && (renderDispatcher == null || renderDispatcher.hasNoChunkUpdates());
    }

    /** 1.12's entity and texture managers, as its constructor filled them: mods' own RenderGlobal subclasses (a second world view drawn
     * through a portal, a world drawn into a framebuffer) read them. A subclass that moves the camera or player for its pass and puts them
     * back afterwards must not throw in between (iChunUtil's world portals left the player at the portal's other end). */
    public legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager renderManager;
    public legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureManager renderEngine;

    public RenderGlobal(Minecraft mcIn) {
        this.mc = mcIn;
        if (mcIn != null) {
            this.renderManager = mcIn.getRenderManager();
            this.renderEngine = mcIn.getTextureManager();
        }
        vboEnabled = OpenGlHelper.useVbo();
        vertexBufferFormat.addElement(DefaultVertexFormats.POSITION_3F);
        generateStars();
        generateSky();
        generateSky2();
    }

    private void generateStars() {
        if (starVBO != null) starVBO.deleteGlBuffers();
        if (starGLCallList >= 0) GLAllocation.deleteDisplayLists(starGLCallList);
        starGLCallList = -1;
        BufferBuilder buffer = mcc$skyPart(org.kylebeep.legacyconnector.client.LegacySkyParts::stars);
        if (vboEnabled) starVBO = mcc$buffer(buffer);
        else starGLCallList = mcc$list(buffer);
    }

    private void generateSky() {
        if (skyVBO != null) skyVBO.deleteGlBuffers();
        if (glSkyList >= 0) GLAllocation.deleteDisplayLists(glSkyList);
        glSkyList = -1;
        BufferBuilder buffer = mcc$skyPart(v -> org.kylebeep.legacyconnector.client.LegacySkyParts.plane(16.0F, false, v));
        if (vboEnabled) skyVBO = mcc$buffer(buffer);
        else glSkyList = mcc$list(buffer);
    }

    private void generateSky2() {
        if (sky2VBO != null) sky2VBO.deleteGlBuffers();
        if (glSkyList2 >= 0) GLAllocation.deleteDisplayLists(glSkyList2);
        glSkyList2 = -1;
        BufferBuilder buffer = mcc$skyPart(v -> org.kylebeep.legacyconnector.client.LegacySkyParts.plane(-16.0F, true, v));
        if (vboEnabled) sky2VBO = mcc$buffer(buffer);
        else glSkyList2 = mcc$list(buffer);
    }

    /** In a builder of its own: the renderer is made when a mod first asks for it, which may be in the middle of a draw with the shared one. */
    private static BufferBuilder mcc$skyPart(java.util.function.Consumer<org.kylebeep.legacyconnector.client.LegacySkyParts.Vertices> part) {
        BufferBuilder buffer = new BufferBuilder(16384);
        buffer.begin(7, DefaultVertexFormats.POSITION);
        part.accept((x, y, z) -> buffer.pos(x, y, z).endVertex());
        buffer.finishDrawing();
        return buffer;
    }

    private VertexBuffer mcc$buffer(BufferBuilder buffer) {
        VertexBuffer vbo = new VertexBuffer(vertexBufferFormat);
        vbo.bufferData(buffer.getByteBuffer());
        return vbo;
    }

    private static int mcc$list(BufferBuilder buffer) {
        int list = GLAllocation.generateDisplayLists(1);
        GlStateManager.glNewList(list, 4864);
        new WorldVertexBufferUploader().draw(buffer);
        GlStateManager.glEndList();
        return list;
    }

    // The pass entry points of 1.12's chunk renderer. The modern level renderer owns these passes, so while it draws the frame's world they draw
    // nothing on the game's own instance. Asked at any other time the game's instance draws them where the mod is drawing (a gun's scope: an
    // EntityRenderer of the mod's own draws the world into a framebuffer with Minecraft.renderGlobal). A mod's own instance bound to the client's world
    // always draws under the mod's camera (a second view: iChunUtil's world portals in Portal Gun, see client/SecondWorldView); one bound to a
    // world of its own (a world drawn into a framebuffer, as NTM's FakeWorldRenderer does) gets no output, but links and runs.

    /** The world a mod bound to its own instance ({@link #setWorldAndLoadRenderers}); null: the client's world. */
    private legacyconnector.v1_12_2.net.minecraft.client.multiplayer.WorldClient mcc$boundWorld;

    /** Whether a pass asked for now is drawn for a view of a mod's own of the client's world. */
    private boolean mcc$secondView() {
        var world = Minecraft.mcc$get$world(mc);
        if (this == instance) return world != null && com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread() && !org.kylebeep.legacyconnector.client.SecondWorldView.gameDraws();
        if (mcc$boundWorld == null || mcc$boundWorld == world) return world != null;
        try {
            return world != null && mcc$boundWorld.mcc$level() == world.mcc$level();
        } catch (RuntimeException e) {
            return false; // a world of the mod's own without a level
        }
    }

    /** 1.12 bound the renderer to a world and rebuilt its chunks; the modern renderer's chunks follow the client level. */
    public void setWorldAndLoadRenderers(legacyconnector.v1_12_2.net.minecraft.client.multiplayer.WorldClient worldClientIn) {
        if (this == instance) return;
        mcc$boundWorld = worldClientIn;
        if (worldClientIn != null) {
            // loadRenderers made a new one when the old was gone with the last world
            if (renderDispatcher == null) renderDispatcher = new legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.ChunkRenderDispatcher();
            return;
        }
        chunksToUpdate.clear();
        renderInfos.clear();
        if (viewFrustum != null) viewFrustum.deleteGlResources();
        viewFrustum = null;
        if (renderDispatcher != null) renderDispatcher.stopWorkerThreads();
        renderDispatcher = null;
    }

    /** Tile entities drawn outside their chunks (the modern renderer tracks block entities itself). */
    public Set<Object> setTileEntities = new java.util.HashSet<>();

    /** What {@link #setupTerrain} found for a view outside the frame, and the frame it was found after; 1.12.2 kept such a choice until the next one too. */
    private Object mcc$terrain;
    private long mcc$terrainFrame;

    /** Chooses the sections the next block layers of a view outside the frame show; the frame's own are the modern renderer's. */
    public void setupTerrain(Entity viewEntity, double partialTicks, legacyconnector.v1_12_2.net.minecraft.client.renderer.culling.ICamera camera, int frameCount,
            boolean playerSpectator) {
        if (viewEntity == null || !mcc$secondView()) return;
        mcc$terrain = org.kylebeep.legacyconnector.client.SecondWorldView.terrainFor(viewEntity.mcc$entity, partialTicks);
        mcc$terrainFrame = org.kylebeep.legacyconnector.client.SecondWorldView.frames();
    }

    public void updateChunks(long finishTimeNano) {
    }

    /**
     * Draws a chunk layer under the camera the mod loaded, from {@code entityIn}'s position (see client/SecondWorldView). In the frame's own world the
     * game's instance draws nothing: the modern renderer has drawn the layers.
     */
    public int renderBlockLayer(legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer blockLayerIn, double partialTicks, int pass, Entity entityIn) {
        if (blockLayerIn == null || entityIn == null || !mcc$secondView()) return 0;
        var terrain = mcc$terrainFrame == org.kylebeep.legacyconnector.client.SecondWorldView.frames() ? mcc$terrain : null;
        return org.kylebeep.legacyconnector.client.SecondWorldView.drawLayer(blockLayerIn.ordinal(), entityIn.mcc$entity, partialTicks,
                (org.kylebeep.legacyconnector.client.SecondWorldView.Terrain) terrain);
    }

    /**
     * The entities and tile entities {@code camera} sees, drawn from the render view entity's place for the current render pass: for a view of a mod's
     * own. In the frame's own world the game's instance draws nothing itself (the modern renderer has drawn the entities); for mods' mixins it runs at
     * its place of the frame ({@code WorldPasses1122}), with the tile entity batch 1.12.2 opened and closed here, where they inject.
     *
     * <p>1.12.2 went through the entities and tile entities of the visible chunks; the modern renderer keeps no such lists for a view of the mod's, so the
     * world's own are asked, and the same questions leave out what is out of range or sight. The coloured outline of glowing entities is not
     * drawn: 1.12.2 went on with the window's framebuffer after it, so the rest of a view in a framebuffer of the mod's own landed in the window.
     */
    public void renderEntities(Entity renderViewEntity, legacyconnector.v1_12_2.net.minecraft.client.renderer.culling.ICamera camera, float partialTicks) {
        var tiles = legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher.instance;
        int pass = legacyconnector.v1_12_2.net.minecraftforge.client.MinecraftForgeClient.getRenderPass();
        World world = renderViewEntity == null || camera == null || !mcc$secondView() ? null : Minecraft.mcc$get$world(mc);
        Entity eye = world == null ? null : mc.getRenderViewEntity();
        if (eye == null) {
            tiles.preDrawBatch();
            tiles.drawBatch(pass);
            return;
        }
        double x = mcc$between(Entity.mcc$get$prevPosX(renderViewEntity), Entity.mcc$get$posX(renderViewEntity), partialTicks);
        double y = mcc$between(Entity.mcc$get$prevPosY(renderViewEntity), Entity.mcc$get$posY(renderViewEntity), partialTicks);
        double z = mcc$between(Entity.mcc$get$prevPosZ(renderViewEntity), Entity.mcc$get$posZ(renderViewEntity), partialTicks);
        var settings = Minecraft.mcc$get$gameSettings(mc);
        double px = mcc$between(Entity.mcc$get$lastTickPosX(eye), Entity.mcc$get$posX(eye), partialTicks);
        double py = mcc$between(Entity.mcc$get$lastTickPosY(eye), Entity.mcc$get$posY(eye), partialTicks);
        double pz = mcc$between(Entity.mcc$get$lastTickPosZ(eye), Entity.mcc$get$posZ(eye), partialTicks);
        double tileX = tiles.staticPlayerX, tileY = tiles.staticPlayerY, tileZ = tiles.staticPlayerZ;
        double oldX = renderManager.renderPosX, oldY = renderManager.renderPosY, oldZ = renderManager.renderPosZ;
        try {
            tiles.prepare(world, mc.getTextureManager(), mc.fontRenderer, eye, Minecraft.mcc$get$objectMouseOver(mc), partialTicks);
            renderManager.cacheActiveRenderInfo(world, mc.fontRenderer, eye, Minecraft.mcc$get$pointedEntity(mc), settings, partialTicks);
            tiles.staticPlayerX = px;
            tiles.staticPlayerY = py;
            tiles.staticPlayerZ = pz;
            renderManager.setRenderPosition(px, py, pz);
            var renderer = Minecraft.mcc$get$entityRenderer(mc);
            renderer.enableLightmap();
            for (Object o : world.weatherEffects.toArray()) {
                Entity e = (Entity) o;
                if (e.shouldRenderInPass(pass) && e.isInRangeToRender3d(x, y, z)) renderManager.renderEntityStatic(e, partialTicks, false);
            }
            boolean sleeping = eye instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living && living.isPlayerSleeping();
            boolean eyeShown = sleeping || legacyconnector.v1_12_2.net.minecraft.client.settings.GameSettings.mcc$get$thirdPersonView(settings) != 0;
            Entity player = Minecraft.mcc$get$player(mc);
            List<Entity> again = new java.util.ArrayList<>();
            for (Object o : world.getLoadedEntityList().toArray()) {
                Entity e = (Entity) o;
                if (e == null || !e.shouldRenderInPass(pass) || e == eye && !eyeShown) continue;
                if (!renderManager.shouldRender(e, camera, x, y, z) && !e.isRidingOrBeingRiddenBy(player)) continue;
                if (!world.isBlockLoaded(new BlockPos(e))) continue;
                renderManager.renderEntityStatic(e, partialTicks, false);
                if (renderManager.isRenderMultipass(e)) again.add(e);
            }
            for (Entity e : again) renderManager.renderMultipass(e, partialTicks);
            RenderHelper.enableStandardItemLighting();
            tiles.preDrawBatch();
            for (Object o : World.mcc$get$loadedTileEntityList(world).toArray()) {
                var tile = (legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity) o;
                if (tile != null && tiles.getRenderer(tile) != null && tile.shouldRenderInPass(pass) && camera.isBoundingBoxInFrustum(tile.getRenderBoundingBox()))
                    tiles.render(tile, partialTicks, -1);
            }
            tiles.drawBatch(pass);
            // the game's own and newer mods' have no view in that list; the modern renderers draw both kinds of pass at once
            if (pass <= 0) org.kylebeep.legacyconnector.client.SecondWorldView.drawBlockEntities(renderViewEntity.mcc$entity, partialTicks,
                    be -> be instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity);
            mcc$brokenTiles(world, tiles, partialTicks);
            renderer.disableLightmap();
        } finally {
            tiles.staticPlayerX = tileX;
            tiles.staticPlayerY = tileY;
            tiles.staticPlayerZ = tileZ;
            renderManager.setRenderPosition(oldX, oldY, oldZ);
        }
    }

    /** The cracks on tile entities that draw them with their own renderer (chests: the half that draws both). */
    private void mcc$brokenTiles(World world, legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher tiles, float partialTicks) {
        if (damagedBlocks.isEmpty()) return;
        preRenderDamagedBlocks();
        for (DestroyBlockProgress cracks : damagedBlocks.values()) {
            BlockPos pos = cracks.getPosition();
            if (!world.getBlockState(pos).getBlock().hasTileEntity()) continue;
            var tile = world.getTileEntity(pos);
            if (tile instanceof legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityChest chest) {
                if (chest.adjacentChestXNeg != null) pos = pos.offset(legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.WEST);
                else if (chest.adjacentChestZNeg != null) pos = pos.offset(legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.NORTH);
                tile = world.getTileEntity(pos);
            }
            if (tile != null && world.getBlockState(pos).hasCustomBreakingProgress()) tiles.render(tile, partialTicks, cracks.getPartialBlockDamage());
        }
        postRenderDamagedBlocks();
    }

    private static double mcc$between(double before, double now, float partialTicks) {
        return before + (now - before) * partialTicks;
    }

    public void renderWorldBorder(Entity entityIn, float partialTicks) {
    }

    /** Private in 1.12.2: read when the resources load. A mod that builds a RenderGlobal of its own for a second view calls it. */
    public void updateDestroyBlockIcons() {
        var map = Minecraft.getMinecraft().getTextureMapBlocks();
        var icons = mcc$get$destroyBlockIcons(this);
        for (int i = 0; i < icons.length; i++) icons[i] = map.getAtlasSprite("minecraft:blocks/destroy_stage_" + i);
    }

    /**
     * Draws the cracks of the blocks being broken where the caller is drawing, relative to {@code entityIn}. The game draws them in its own view itself; a
     * mod calls this for a view of its own.
     */
    public void drawBlockDamageTexture(Tessellator tessellatorIn, BufferBuilder bufferBuilderIn, Entity entityIn, float partialTicks) {
        double lastX = Entity.mcc$get$lastTickPosX(entityIn), lastY = Entity.mcc$get$lastTickPosY(entityIn), lastZ = Entity.mcc$get$lastTickPosZ(entityIn);
        double x = lastX + (Entity.mcc$get$posX(entityIn) - lastX) * partialTicks;
        double y = lastY + (Entity.mcc$get$posY(entityIn) - lastY) * partialTicks;
        double z = lastZ + (Entity.mcc$get$posZ(entityIn) - lastZ) * partialTicks;
        if (damagedBlocks.isEmpty()) return;
        var world = mcc$get$world(this);
        if (world == null) return;
        renderEngine.bindTexture(legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureMap.LOCATION_BLOCKS_TEXTURE);
        preRenderDamagedBlocks();
        bufferBuilderIn.begin(7, DefaultVertexFormats.BLOCK);
        bufferBuilderIn.setTranslation(-x, -y, -z);
        bufferBuilderIn.noColor();
        var icons = mcc$get$destroyBlockIcons(this);
        for (DestroyBlockProgress cracks : damagedBlocks.values()) {
            BlockPos pos = cracks.getPosition();
            var block = world.getBlockState(pos).getBlock();
            var tile = world.getTileEntity(pos);
            boolean drawnByTile = block instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockChest
                    || block instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockEnderChest
                    || block instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockSign
                    || block instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockSkull;
            if (!drawnByTile) drawnByTile = tile != null && tile.canRenderBreaking();
            double dx = pos.getX() - x, dy = pos.getY() - y, dz = pos.getZ() - z;
            // 1.12 dropped an entry over 32 blocks away here; the entries are the game's, which drops its own
            if (drawnByTile || dx * dx + dy * dy + dz * dz > 1024.0D) continue;
            IBlockState state = world.getBlockState(pos);
            if (state.getMaterial() != legacyconnector.v1_12_2.net.minecraft.block.material.Material.AIR) {
                mc.getBlockRendererDispatcher().renderBlockDamage(state, pos, icons[cracks.getPartialBlockDamage()], world);
            }
        }
        tessellatorIn.draw();
        bufferBuilderIn.setTranslation(0.0D, 0.0D, 0.0D);
        postRenderDamagedBlocks();
    }

    public boolean hasCloudFog(double x, double y, double z, float partialTicks) {
        return false;
    }

    /** The game's ({@code Minecraft.renderGlobal}). */
    public static synchronized RenderGlobal mcc$instance() {
        if (instance == null) {
            RenderGlobal created = new RenderGlobal(Minecraft.getMinecraft());
            ViewFrustum frustum = new ViewFrustum(null, net.minecraft.client.Minecraft.getInstance().options.getEffectiveRenderDistance(), created, null);
            created.viewFrustum = created.mcc$gameGrid = frustum;
            // 1.12 passed every block change through the frustum: mods that hook it mark render chunks of their own
            org.kylebeep.legacyconnector.client.SecondWorldView.addSectionDirtyListener((x, y, z, now) -> {
                ViewFrustum grid = created.viewFrustum;
                (grid == null ? frustum : grid).mcc$gameMarked(x, y, z, now);
            });
            instance = created;
        }
        mcc$countClouds();
        return instance;
    }

    /** Every client tick, as 1.12 counted: a mod may keep the object and read the field from it. */
    public static void mcc$countClouds() {
        RenderGlobal global = instance;
        var renderer = global == null ? null : net.minecraft.client.Minecraft.getInstance().levelRenderer;
        if (renderer != null) global.cloudTickCounter = renderer.getTicks();
        if (global != null && (global.mcc$madeBy != null || !ViewFrustum.mcc$gamesOwn(global.renderChunkFactory))) global.mcc$followFactory();
    }

    /** The game's grid ({@link ViewFrustum}: a view of its sections); {@link #viewFrustum} is another one while a mod's factory makes the chunks. */
    private ViewFrustum mcc$gameGrid;
    /** The factory that made the grid in use, null for the game's grid. */
    private legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.IRenderChunkFactory mcc$madeBy;
    private int mcc$madeDistance;
    private World mcc$madeWorld;

    /** With a mod's factory in place: 1.12.2 loaded its renderers anew for each world and view distance; between them the grid follows the viewer. */
    private void mcc$followFactory() {
        World world = Minecraft.mcc$get$world(mc);
        if (world == null) return;
        int distance = net.minecraft.client.Minecraft.getInstance().options.getEffectiveRenderDistance();
        if (mcc$madeBy != renderChunkFactory && (mcc$madeBy != null || !ViewFrustum.mcc$gamesOwn(renderChunkFactory))
                || mcc$madeBy != null && (mcc$madeDistance != distance || mcc$madeWorld != world)) mcc$gridOfFactory(world, distance);
        Entity viewer = mc.getRenderViewEntity();
        if (mcc$madeBy != null && viewer != null && viewFrustum != null) viewFrustum.updateChunkPositions(Entity.mcc$get$posX(viewer), Entity.mcc$get$posZ(viewer));
    }

    /**
     * The grid as 1.12.2's loadRenderers made it: every render chunk from the factory a mod put in {@link #renderChunkFactory}, each at its place. The
     * terrain itself is still built by the game's section compiler (or Sodium's), which knows no such chunk: a chunk class that builds its place
     * in another way is asked when legacy code compiles it ({@link legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.RenderChunk#mcc$compilesItself}), not for the game's picture.
     */
    void mcc$gridOfFactory(World world, int distance) {
        boolean game = ViewFrustum.mcc$gamesOwn(renderChunkFactory);
        if (game && mcc$madeBy == null) return;
        if (mcc$madeBy != null && viewFrustum != null) viewFrustum.deleteGlResources();
        mcc$madeBy = game ? null : renderChunkFactory;
        mcc$madeDistance = distance;
        mcc$madeWorld = world;
        viewFrustum = game ? mcc$gameGrid : new ViewFrustum(world, distance, this, renderChunkFactory);
    }

    @Override
    public void onResourceManagerReload(legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager resourceManager) {
    }

    /** Rebuilds every chunk (the modern renderer's allChanged). */
    public void loadRenderers() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.level == null) return;
        if (mcc$madeBy != null || !ViewFrustum.mcc$gamesOwn(renderChunkFactory)) {
            World world = Minecraft.mcc$get$world(this.mc);
            if (world != null) mcc$gridOfFactory(world, mc.options.getEffectiveRenderDistance());
            mcc$followFactory();
        }
        org.kylebeep.legacyconnector.client.RendererReload.request();
    }

    public void setDisplayListEntitiesDirty() {
    }

    public void markBlockRangeForRenderUpdate(int x1, int y1, int z1, int x2, int y2, int z2) {
        WorldClient1122.markRenderRange(x1, y1, z1, x2, y2, z2); // takes the one block more on every side itself
    }

    /** Marks the chunks of a range of blocks for a rebuild; unlike {@link #markBlockRangeForRenderUpdate} the range is not widened. */
    private void markBlocksForUpdate(int minX, int minY, int minZ, int maxX, int maxY, int maxZ, boolean updateImmediately) {
        if (viewFrustum != null) viewFrustum.markBlocksForUpdate(minX, minY, minZ, maxX, maxY, maxZ, updateImmediately);
    }

    public void notifyBlockUpdate(World worldIn, BlockPos pos, IBlockState oldState, IBlockState newState, int flags) {
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        WorldClient1122.markRenderRange(x, y, z, x, y, z);
    }

    public void notifyLightSet(BlockPos pos) {
        if (World.mcc$dispatching()) return;
        notifyBlockUpdate(null, pos, null, null, 0);
    }

    /** The tile entities that are drawn although their chunk is not in sight ({@code GlobalTiles1122} tells); the modern renderer draws them. */
    public void updateTileEntities(Collection<?> tileEntitiesToRemove, Collection<?> tileEntitiesToAdd) {
        synchronized (setTileEntities) {
            setTileEntities.removeAll(tileEntitiesToRemove);
            setTileEntities.addAll(tileEntitiesToAdd);
        }
    }

    public void spawnParticle(EnumParticleTypes particleIn, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed, int... parameters) {
        if (particleIn != null) Minecraft.getMinecraft().effectRenderer.spawnEffectParticle(particleIn.getParticleID(), x, y, z, xSpeed, ySpeed, zSpeed, parameters);
    }

    private legacyconnector.v1_12_2.net.minecraft.client.particle.Particle spawnParticle0(int particleID, boolean ignoreRange, double x, double y,
            double z, double xSpeed, double ySpeed, double zSpeed, int... parameters) {
        return spawnParticle0(particleID, ignoreRange, false, x, y, z, xSpeed, ySpeed, zSpeed, parameters);
    }

    private legacyconnector.v1_12_2.net.minecraft.client.particle.Particle spawnParticle0(int particleID, boolean ignoreRange, boolean minParticles,
            double x, double y, double z, double xSpeed, double ySpeed, double zSpeed, int... parameters) {
        return mcc$spawnWithin(1024.0D, particleID, ignoreRange, minParticles, x, y, z, xSpeed, ySpeed, zSpeed, parameters);
    }

    /**
     * Spawns a particle under the particle setting and within a range of the viewer, given as its square (1.8 had a shorter one), and answers it.
     * The game's own particles are made by the modern particle engine: they appear, but there is no legacy object for them and null is answered.
     */
    public legacyconnector.v1_12_2.net.minecraft.client.particle.Particle mcc$spawnWithin(double rangeSq, int particleID, boolean ignoreRange,
            boolean minParticles, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed, int... parameters) {
        Entity viewer = mc == null ? null : mc.getRenderViewEntity();
        if (viewer == null || mc.effectRenderer == null) return null;
        var random = mcc$get$world(this).rand;
        int setting = legacyconnector.v1_12_2.net.minecraft.client.settings.GameSettings.mcc$get$particleSetting(Minecraft.mcc$get$gameSettings(mc));
        if (minParticles && setting == 2 && random.nextInt(10) == 0) setting = 1;
        if (setting == 1 && random.nextInt(3) == 0) setting = 2;
        if (!ignoreRange) {
            double dx = Entity.mcc$get$posX(viewer) - x, dy = Entity.mcc$get$posY(viewer) - y, dz = Entity.mcc$get$posZ(viewer) - z;
            if (dx * dx + dy * dy + dz * dz > rangeSq || setting > 1) return null;
        }
        return mc.effectRenderer.spawnEffectParticle(particleID, x, y, z, xSpeed, ySpeed, zSpeed, parameters);
    }

    // ------------------------------------------------------------------ 1.12's IWorldEventListener side of the renderer
    // The world plays its events on the modern level itself; the modern renderer is not in the legacy listener list. A mod listener that
    // passes an event on to this renderer (a wrapper put in its place) must not play it twice: World.mcc$dispatching() tells. Called
    // directly by a mod (outside a world's event), these play the event on the client as 1.12's renderer did.

    /** 1.12's renderer played no sound here: the client world plays sounds itself. */
    @Override
    public void playSoundToAllNearExcept(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player,
            legacyconnector.v1_12_2.net.minecraft.util.SoundEvent sound, legacyconnector.v1_12_2.net.minecraft.util.SoundCategory category,
            double x, double y, double z, float volume, float pitch) {
    }

    /** Starts the record at the position (null stops it): no world plays it otherwise, so this acts inside a world's event too. */
    @Override
    public void playRecord(legacyconnector.v1_12_2.net.minecraft.util.SoundEvent sound, BlockPos pos) {
        if (pos != null) Records.play(mcc$records, sound, pos);
    }

    /** Stops the record this renderer itself started there. */
    public void mcc$stopRecord(BlockPos pos) {
        if (!mcc$records.isEmpty()) Records.play(mcc$records, null, pos);
    }

    /** The records this renderer started, by position (a new one or null stops the old one, as 1.12's mapSoundPositions did). */
    private final java.util.Map<net.minecraft.core.BlockPos, Object> mcc$records = new java.util.HashMap<>();

    /** Client-only sound types, out of the renderer's own signature (a dedicated server verifies this class). */
    @net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
    private static final class Records {
        static void play(java.util.Map<net.minecraft.core.BlockPos, Object> records, legacyconnector.v1_12_2.net.minecraft.util.SoundEvent sound, BlockPos pos) {
            var mc = net.minecraft.client.Minecraft.getInstance();
            var at = new net.minecraft.core.BlockPos(pos.getX(), pos.getY(), pos.getZ());
            if (records.remove(at) instanceof net.minecraft.client.resources.sounds.SoundInstance playing) mc.getSoundManager().stop(playing);
            var modern = sound == null ? null : sound.mcc$event();
            if (modern == null) return;
            var disc = legacyconnector.v1_12_2.net.minecraft.item.ItemRecord.getBySound(sound);
            if (disc != null) mc.gui.setNowPlaying(net.minecraft.network.chat.Component.literal(disc.getRecordNameLocal()));
            var instance = net.minecraft.client.resources.sounds.SimpleSoundInstance.forJukeboxSong(modern, net.minecraft.world.phys.Vec3.atCenterOf(at));
            records.put(at, instance);
            mc.getSoundManager().play(instance);
        }
    }

    @Override
    public void spawnParticle(int particleID, boolean ignoreRange, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed,
            int... parameters) {
        if (World.mcc$dispatching()) return;
        spawnParticle(EnumParticleTypes.getParticleFromId(particleID), x, y, z, xSpeed, ySpeed, zSpeed, parameters);
    }

    @Override
    public void spawnParticle(int id, boolean ignoreRange, boolean minimiseParticleLevel, double x, double y, double z, double xSpeed,
            double ySpeed, double zSpeed, int... parameters) {
        spawnParticle(id, ignoreRange, x, y, z, xSpeed, ySpeed, zSpeed, parameters);
    }

    /** Empty in 1.12's renderer too. */
    @Override
    public void onEntityAdded(legacyconnector.v1_12_2.net.minecraft.entity.Entity entity) {
    }

    /** Empty in 1.12's renderer too. */
    @Override
    public void onEntityRemoved(legacyconnector.v1_12_2.net.minecraft.entity.Entity entity) {
    }

    @Override
    public void broadcastSound(int soundID, BlockPos pos, int data) {
        if (World.mcc$dispatching()) return;
        var world = Minecraft.mcc$get$world(Minecraft.getMinecraft());
        if (world != null) world.playBroadcastSound(soundID, pos, data);
    }

    @Override
    public void playEvent(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, int type, BlockPos pos, int data) {
        if (World.mcc$dispatching()) return;
        var world = Minecraft.mcc$get$world(Minecraft.getMinecraft());
        if (world != null) world.playEvent(player, type, pos, data);
    }

    public String getDebugInfoRenders() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        return mc.levelRenderer == null ? "" : mc.levelRenderer.getSectionStatistics();
    }

    public String getDebugInfoEntities() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        return mc.levelRenderer == null ? "" : mc.levelRenderer.getEntityStatistics();
    }

    /** The outline of the block under the crosshair, as 1.12 drew it (grown by 0.002, black at 40%). */
    public void drawSelectionBox(EntityPlayer player, RayTraceResult movingObjectPositionIn, int execute, float partialTicks) {
        if (execute != 0 || movingObjectPositionIn == null || movingObjectPositionIn.typeOfHit != RayTraceResult.Type.BLOCK) return;
        BlockPos pos = movingObjectPositionIn.getBlockPos();
        World world = Minecraft.mcc$get$world(Minecraft.getMinecraft());
        if (world == null || pos == null) return;
        IBlockState state = world.getBlockState(pos);
        if (state.getMaterial() == legacyconnector.v1_12_2.net.minecraft.block.material.Material.AIR) return;
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ZERO);
        GlStateManager.glLineWidth(2.0F);
        GlStateManager.disableTexture2D();
        GlStateManager.depthMask(false);
        double x = Entity.mcc$get$lastTickPosX(player) + (Entity.mcc$get$posX(player) - Entity.mcc$get$lastTickPosX(player)) * (double) partialTicks;
        double y = Entity.mcc$get$lastTickPosY(player) + (Entity.mcc$get$posY(player) - Entity.mcc$get$lastTickPosY(player)) * (double) partialTicks;
        double z = Entity.mcc$get$lastTickPosZ(player) + (Entity.mcc$get$posZ(player) - Entity.mcc$get$lastTickPosZ(player)) * (double) partialTicks;
        // the block's outline shape (its selected bounding box) from the modern level
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (level == null) return;
        var mp = new net.minecraft.core.BlockPos(pos.getX(), pos.getY(), pos.getZ());
        var shape = level.getBlockState(mp).getShape(level, mp);
        if (shape.isEmpty()) return;
        var b = shape.bounds().move(mp);
        AxisAlignedBB box = new AxisAlignedBB(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ);
        drawSelectionBoundingBox(box.grow(0.0020000000949949026D).offset(-x, -y, -z), 0.0F, 0.0F, 0.0F, 0.4F);
        GlStateManager.depthMask(true);
        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
    }

    public static void drawSelectionBoundingBox(AxisAlignedBB box, float red, float green, float blue, float alpha) {
        drawBoundingBox(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, red, green, blue, alpha);
    }

    public static void drawBoundingBox(double minX, double minY, double minZ, double maxX, double maxY, double maxZ, float red, float green, float blue, float alpha) {
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        // 1.12 drew a line strip; separate segments draw the same twelve edges through the line pipeline
        buffer.begin(1, DefaultVertexFormats.POSITION_COLOR);
        drawBoundingBox(buffer, minX, minY, minZ, maxX, maxY, maxZ, red, green, blue, alpha);
        tessellator.draw();
    }

    /** Adds the twelve edges of the box to a buffer begun in GL_LINES mode. */
    public static void drawBoundingBox(BufferBuilder buffer, double minX, double minY, double minZ, double maxX, double maxY, double maxZ, float red, float green, float blue,
            float alpha) {
        double[][] corners = {{minX, minY, minZ}, {maxX, minY, minZ}, {maxX, minY, maxZ}, {minX, minY, maxZ}, {minX, maxY, minZ}, {maxX, maxY, minZ}, {maxX, maxY, maxZ},
            {minX, maxY, maxZ}};
        int[][] edges = {{0, 1}, {1, 2}, {2, 3}, {3, 0}, {4, 5}, {5, 6}, {6, 7}, {7, 4}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
        for (int[] e : edges) {
            double[] a = corners[e[0]], b = corners[e[1]];
            buffer.pos(a[0], a[1], a[2]).color(red, green, blue, alpha).endVertex();
            buffer.pos(b[0], b[1], b[2]).color(red, green, blue, alpha).endVertex();
        }
    }

    /** The corners of {@link #addChainedFilledBoxVertices} in order: 4 is the greater x, 2 the greater y, 1 the greater z. */
    private static final int[] BOX_STRIP = {0, 0, 0, 1, 2, 3, 3, 1, 7, 5, 5, 4, 7, 6, 6, 4, 2, 0, 0, 4, 1, 5, 5, 2, 2, 3, 6, 7, 7, 7};

    /** Adds a solid box to a buffer begun as a triangle strip; the doubled corners at both ends let boxes follow each other in one strip. */
    public static void addChainedFilledBoxVertices(BufferBuilder builder, double minX, double minY, double minZ, double maxX, double maxY, double maxZ, float red,
            float green, float blue, float alpha) {
        for (int corner : BOX_STRIP) {
            builder.pos((corner & 4) != 0 ? maxX : minX, (corner & 2) != 0 ? maxY : minY, (corner & 1) != 0 ? maxZ : minZ).color(red, green, blue, alpha).endVertex();
        }
    }

    public static void renderFilledBox(double minX, double minY, double minZ, double maxX, double maxY, double maxZ, float red, float green, float blue, float alpha) {
        renderFilledBox(new AxisAlignedBB(minX, minY, minZ, maxX, maxY, maxZ), red, green, blue, alpha);
    }

    /** A solid box (six quads) in one colour. */
    public static void renderFilledBox(AxisAlignedBB box, float red, float green, float blue, float alpha) {
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(7, DefaultVertexFormats.POSITION_COLOR);
        double x0 = box.minX, y0 = box.minY, z0 = box.minZ, x1 = box.maxX, y1 = box.maxY, z1 = box.maxZ;
        double[][] faces = {
            {x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1}, {x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0},
            {x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0}, {x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1},
            {x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0}, {x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1}};
        for (double[] f : faces) {
            for (int i = 0; i < 12; i += 3) buffer.pos(f[i], f[i + 1], f[i + 2]).color(red, green, blue, alpha).endVertex();
        }
        tessellator.draw();
    }

    // ------------------------------------------------------------------ block breaking, sky and statistics (runtime list, client)

    /**
     * Block-breaking progress by breaker id: a live view of the modern renderer's (mods read the cracking blocks from it to draw cracks
     * on their own models); putting or removing an entry starts or stops the cracks.
     */
    public final Map<Integer, DestroyBlockProgress> damagedBlocks = new DamagedBlocks();

    /** Phantom: the ten crack stages of the block atlas ({@code blocks/destroy_stage_0..9}). */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite[] destroyBlockIcons;
    private final legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite[] mcc$destroyIcons =
            new legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite[10];

    public static legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite[] mcc$get$destroyBlockIcons(RenderGlobal r) {
        var icons = r.mcc$destroyIcons;
        if (icons[9] == null) {
            var mc = Minecraft.getMinecraft();
            var map = mc == null ? null : mc.getTextureMapBlocks();
            if (map != null) for (int i = 0; i < icons.length; ++i) icons[i] = map.getAtlasSprite("minecraft:blocks/destroy_stage_" + i);
        }
        return icons;
    }

    public static void mcc$set$destroyBlockIcons(RenderGlobal r, legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite[] value) {
        if (value != null) System.arraycopy(value, 0, r.mcc$destroyIcons, 0, Math.min(value.length, r.mcc$destroyIcons.length));
    }

    /** Shows (stage 0-9) or clears (any other stage) the cracks of a block being broken by {@code breakerId}. */
    public void sendBlockBreakProgress(int breakerId, BlockPos pos, int progress) {
        var renderer = net.minecraft.client.Minecraft.getInstance().levelRenderer;
        if (renderer != null && pos != null) renderer.destroyBlockProgress(breakerId, new net.minecraft.core.BlockPos(pos.getX(), pos.getY(), pos.getZ()), progress);
    }

    /** The chunk sections drawn last frame (the F3 "C:" count). */
    public int getRenderedChunks() {
        var renderer = net.minecraft.client.Minecraft.getInstance().levelRenderer;
        return renderer == null ? 0 : renderer.countRenderedSections();
    }

    /**
     * Draws the vanilla sky: mods' sky renderers call it before or after their own layers, with their renderer taken off the provider.
     */
    public void renderSky(float partialTicks, int pass) {
        org.kylebeep.legacyconnector.v1_7_10.client.VanillaSky.draw(partialTicks);
    }

    /** The End's sky box. */
    public void renderSkyEnd() {
        org.kylebeep.legacyconnector.v1_7_10.client.VanillaSky.drawEnd();
    }

    private static final legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation CLOUDS_TEXTURES =
            new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("textures/environment/clouds.png");

    /** Where the render view entity is between its last two ticks, or null without one. */
    static double[] mcc$viewPosition(float partialTicks) {
        var game = net.minecraft.client.Minecraft.getInstance();
        var entity = game == null ? null : game.getCameraEntity();
        return entity == null ? null : new double[] {net.minecraft.util.Mth.lerp(partialTicks, entity.xOld, entity.getX()),
                net.minecraft.util.Mth.lerp(partialTicks, entity.yOld, entity.getY()), net.minecraft.util.Mth.lerp(partialTicks, entity.zOld, entity.getZ())};
    }

    /** The form of 1.8.9 to 1.10.2, which looked up the view entity's position itself. */
    public void renderClouds(float partialTicks, int pass) {
        double[] at = mcc$viewPosition(partialTicks);
        if (at != null) renderClouds(partialTicks, pass, at[0], at[1], at[2]);
    }

    /**
     * 1.12.2's clouds, drawn where the caller is drawing. The game's own are the modern level renderer's, so only a mod asks for these: for a sky of its
     * own seen through something. Like there, a dimension with a cloud renderer gets that one's and one that is no surface world none. {@code pass}: 2, or
     * the half of a picture for red and cyan glasses.
     */
    public void renderClouds(float partialTicks, int pass, double x, double y, double z) {
        if (legacyconnector.v1_12_2.net.minecraftforge.fml.client.FMLClientHandler.instance().renderClouds(cloudTickCounter, partialTicks)) return;
        World world = Minecraft.mcc$get$world(mc);
        if (world == null || !World.mcc$get$provider(world).isSurfaceWorld()) return;
        boolean fancy = Minecraft.mcc$get$gameSettings(mc).shouldRenderClouds() == 2;
        GlStateManager.disableCull();
        mc.getTextureManager().bindTexture(CLOUDS_TEXTURES);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        var colour = world.getCloudColour(partialTicks);
        float r = (float) colour.x, g = (float) colour.y, b = (float) colour.z;
        if (pass != 2) {
            float red = (r * 30.0F + g * 59.0F + b * 11.0F) / 100.0F, green = (r * 30.0F + g * 70.0F) / 100.0F, blue = (r * 30.0F + b * 70.0F) / 100.0F;
            r = red;
            g = green;
            b = blue;
        }
        float height = World.mcc$get$provider(world).getCloudHeight() - (float) y + 0.33F;
        double drift = (float) cloudTickCounter + partialTicks;
        if (fancy) {
            GlStateManager.scale(12.0F, 1.0F, 12.0F);
            var place = org.kylebeep.legacyconnector.v1_12_2.client.CloudMesh1122.Place.of(x, z, drift, height);
            var mesh = org.kylebeep.legacyconnector.v1_12_2.client.KeptClouds1122.get(place, r, g, b, 0.8F);
            if (mesh != null) {
                GlStateManager.pushMatrix();
                GlStateManager.translate(-place.partX(), height, -place.partZ());
            }
            // their depth first: of clouds behind clouds only the nearest is mixed with the sky
            GlStateManager.colorMask(false, false, false, false);
            boolean written = mesh != null && mesh.draw(false);
            if (mesh == null) mcc$clouds(true, x, z, drift, height, r, g, b);
            GlStateManager.colorMask(pass != 0, pass != 1, pass != 1, true);
            if (mesh == null) mcc$clouds(true, x, z, drift, height, r, g, b);
            else {
                mesh.draw(written);
                GlStateManager.popMatrix();
            }
        } else {
            mcc$clouds(false, x, z, drift, height, r, g, b);
        }
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.disableBlend();
        GlStateManager.enableCull();
    }

    private static void mcc$clouds(boolean fancy, double x, double z, double drift, float height, float r, float g, float b) {
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(7, DefaultVertexFormats.POSITION_TEX_COLOR);
        org.kylebeep.legacyconnector.v1_12_2.client.CloudMesh1122.Corners out =
                (px, py, pz, u, v, cr, cg, cb) -> buffer.pos(px, py, pz).tex(u, v).color(cr, cg, cb, 0.8F).endVertex();
        if (fancy) org.kylebeep.legacyconnector.v1_12_2.client.CloudMesh1122.fancy(out, x, z, drift, height, r, g, b);
        else org.kylebeep.legacyconnector.v1_12_2.client.CloudMesh1122.fast(out, x, z, drift, height, r, g, b);
        tessellator.draw();
    }

    /**
     * One tick of the renderer's age. 1.12 also dropped old entries of {@link #damagedBlocks} here; those are the modern renderer's own, and it
     * drops them itself.
     */
    public void updateClouds() {
        ++cloudTickCounter;
    }

    /** The direction the entity looks in, turned round for the view from the front. */
    protected legacyconnector.v1_12_2.org.lwjgl.util.vector.Vector3f getViewVector(Entity entityIn, double partialTicks) {
        float prevPitch = Entity.mcc$get$prevRotationPitch(entityIn), prevYaw = Entity.mcc$get$prevRotationYaw(entityIn);
        float pitch = (float) (prevPitch + (Entity.mcc$get$rotationPitch(entityIn) - prevPitch) * partialTicks);
        float yaw = (float) (prevYaw + (Entity.mcc$get$rotationYaw(entityIn) - prevYaw) * partialTicks);
        if (legacyconnector.v1_12_2.net.minecraft.client.settings.GameSettings.mcc$get$thirdPersonView(
                Minecraft.mcc$get$gameSettings(Minecraft.getMinecraft())) == 2) {
            pitch += 180.0F;
        }
        return mcc$viewVector(pitch, yaw);
    }

    public static legacyconnector.v1_12_2.org.lwjgl.util.vector.Vector3f mcc$viewVector(float pitch, float yaw) {
        float radians = (float) Math.PI / 180.0F;
        float cosYaw = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.cos(-yaw * radians - (float) Math.PI);
        float sinYaw = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sin(-yaw * radians - (float) Math.PI);
        float cosPitch = -legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.cos(-pitch * radians);
        float sinPitch = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sin(-pitch * radians);
        return new legacyconnector.v1_12_2.org.lwjgl.util.vector.Vector3f(sinYaw * cosPitch, sinPitch, cosYaw * cosPitch);
    }

    /** {@link #damagedBlocks}: the modern renderer's blocks being broken, as 1.12 progress entries. */
    private static final class DamagedBlocks extends java.util.AbstractMap<Integer, DestroyBlockProgress> {
        private static java.lang.reflect.Field field;
        private static boolean failed;

        @SuppressWarnings("unchecked")
        private static it.unimi.dsi.fastutil.ints.Int2ObjectMap<net.minecraft.server.level.BlockDestructionProgress> modern() {
            var renderer = net.minecraft.client.Minecraft.getInstance().levelRenderer;
            if (renderer == null || failed) return null;
            try {
                if (field == null) {
                    field = net.minecraft.client.renderer.LevelRenderer.class.getDeclaredField("destroyingBlocks");
                    field.setAccessible(true);
                }
                return (it.unimi.dsi.fastutil.ints.Int2ObjectMap<net.minecraft.server.level.BlockDestructionProgress>) field.get(renderer);
            } catch (ReflectiveOperationException | RuntimeException e) {
                failed = true;
                return null;
            }
        }

        private static DestroyBlockProgress legacy(net.minecraft.server.level.BlockDestructionProgress p) {
            var pos = p.getPos();
            DestroyBlockProgress out = new DestroyBlockProgress(p.getId(), new BlockPos(pos.getX(), pos.getY(), pos.getZ()));
            out.setPartialBlockDamage(p.getProgress());
            out.setCloudUpdateTick(p.getUpdatedRenderTick());
            return out;
        }

        @Override
        public Set<Entry<Integer, DestroyBlockProgress>> entrySet() {
            var modern = modern();
            Map<Integer, DestroyBlockProgress> out = new java.util.LinkedHashMap<>();
            if (modern != null) {
                for (var p : new java.util.ArrayList<>(modern.values())) out.put(p.getId(), legacy(p));
            }
            return out.entrySet();
        }

        @Override
        public DestroyBlockProgress get(Object key) {
            var modern = modern();
            if (modern == null || !(key instanceof Integer id)) return null;
            var p = modern.get(id.intValue());
            return p == null ? null : legacy(p);
        }

        @Override
        public DestroyBlockProgress put(Integer key, DestroyBlockProgress value) {
            var renderer = net.minecraft.client.Minecraft.getInstance().levelRenderer;
            if (value != null && renderer != null && value.getPosition() != null) {
                BlockPos pos = value.getPosition();
                renderer.destroyBlockProgress(key, new net.minecraft.core.BlockPos(pos.getX(), pos.getY(), pos.getZ()), value.getPartialBlockDamage());
            }
            return null;
        }

        @Override
        public DestroyBlockProgress remove(Object key) {
            var renderer = net.minecraft.client.Minecraft.getInstance().levelRenderer;
            if (renderer != null && key instanceof Integer id) renderer.destroyBlockProgress(id, net.minecraft.core.BlockPos.ZERO, -1);
            return null;
        }
    }

    // ---- gap batch (kept together at the end)

    /** Phantom: the world being drawn (redirected to {@link #mcc$get$world}). */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.client.multiplayer.WorldClient world;
    /** Phantom: whether the entity display lists need rebuilding (the modern renderer has none; always false). */
    @Deprecated
    public boolean displayListEntitiesDirty;

    public static legacyconnector.v1_12_2.net.minecraft.client.multiplayer.WorldClient mcc$get$world(RenderGlobal r) {
        return r.mcc$boundWorld != null ? r.mcc$boundWorld : Minecraft.mcc$get$world(r.mc);
    }

    public static void mcc$set$world(RenderGlobal r, legacyconnector.v1_12_2.net.minecraft.client.multiplayer.WorldClient w) {
        if (r != instance) r.mcc$boundWorld = w;
    }

    public static boolean mcc$get$displayListEntitiesDirty(RenderGlobal r) {
        return false;
    }

    public static void mcc$set$displayListEntitiesDirty(RenderGlobal r, boolean v) {
        if (v) r.setDisplayListEntitiesDirty();
    }

    /** 1.12's GL state for drawing block-breaking cracks over blocks (mods draw their own cracks between these two). */
    public void preRenderDamagedBlocks() {
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.DST_COLOR, GlStateManager.DestFactor.SRC_COLOR, GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ZERO);
        GlStateManager.enableBlend();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 0.5F);
        GlStateManager.doPolygonOffset(-1.0F, -10.0F);
        GlStateManager.enablePolygonOffset();
        GlStateManager.alphaFunc(516, 0.1F);
        GlStateManager.enableAlpha();
        GlStateManager.pushMatrix();
    }

    /** Undoes {@link #preRenderDamagedBlocks}, as 1.12 did. */
    public void postRenderDamagedBlocks() {
        GlStateManager.disableAlpha();
        GlStateManager.doPolygonOffset(0.0F, 0.0F);
        GlStateManager.disablePolygonOffset();
        GlStateManager.enableAlpha();
        GlStateManager.depthMask(true);
        GlStateManager.popMatrix();
    }

    /**
     * Phantom: the direction the view was last set up for ({@link #mcc$get$lastViewEntityYaw}): the modern renderer sets its view up for the camera of every
     * frame. A write, with which a mod asked for a new setup, has the modern renderer look for the visible sections again.
     */
    @Deprecated
    private double lastViewEntityYaw;

    public static double mcc$get$lastViewEntityYaw(RenderGlobal r) {
        var renderer = net.minecraft.client.Minecraft.getInstance().gameRenderer;
        return renderer == null || !renderer.getMainCamera().isInitialized() ? Double.MIN_VALUE : renderer.getMainCamera().getYRot();
    }

    public static void mcc$set$lastViewEntityYaw(RenderGlobal r, double value) {
        var renderer = net.minecraft.client.Minecraft.getInstance().levelRenderer;
        if (renderer != null) renderer.needsUpdate();
    }
}
