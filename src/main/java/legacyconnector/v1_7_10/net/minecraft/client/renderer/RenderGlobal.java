package legacyconnector.v1_7_10.net.minecraft.client.renderer;

/** The world renderer; mods only ask it to redraw blocks after their tile entities changed. */
public class RenderGlobal implements legacyconnector.v1_7_10.net.minecraft.world.IWorldAccess {
    /** The sky's stars, the plane above and the plane below ({@link org.kylebeep.legacyconnector.client.LegacySkyParts}), compiled as 1.7.10's constructor did. */
    private int starGLCallList;
    private int glSkyList;
    private int glSkyList2;

    public RenderGlobal() {
        starGLCallList = GLAllocation.generateDisplayLists(3);
        glSkyList = starGLCallList + 1;
        glSkyList2 = starGLCallList + 2;
        mcc$compile(starGLCallList, org.kylebeep.legacyconnector.client.LegacySkyParts::stars);
        mcc$compile(glSkyList, v -> org.kylebeep.legacyconnector.client.LegacySkyParts.plane(16.0F, false, v));
        mcc$compile(glSkyList2, v -> org.kylebeep.legacyconnector.client.LegacySkyParts.plane(-16.0F, true, v));
    }

    /** With a tessellator of its own: the shared one may be drawing. A list that is being compiled at the moment goes on afterwards. */
    private static void mcc$compile(int list, java.util.function.Consumer<org.kylebeep.legacyconnector.client.LegacySkyParts.Vertices> part) {
        org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.compile(list, () -> {
            Tessellator tessellator = new Tessellator();
            tessellator.startDrawingQuads();
            part.accept(tessellator::addVertex);
            tessellator.draw();
        });
    }

    /** 1.6.4 shape {@code new RenderGlobal(mc)}: the modern renderer is the game's own. */
    public RenderGlobal(legacyconnector.v1_7_10.net.minecraft.client.Minecraft mc) {
        this();
    }

    /** 1.5.2 shape {@code new RenderGlobal(mc, textureManager)}. */
    public RenderGlobal(legacyconnector.v1_7_10.net.minecraft.client.Minecraft mc, legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager textures) {
        this();
    }

    /**
     * Block-breaking progress by breaker id: a live view of the modern renderer's (mods find the 1.7.10 field by reflection and
     * read the cracking blocks from it).
     */
    private final java.util.Map damagedBlocks = new DamagedBlocks();
    /** Tile entities 1.7.10 rendered this frame (its chunk renderers filled it); the modern renderer keeps its own. */
    public java.util.List tileEntities = new java.util.ArrayList();

    /** The jukebox sounds playing, by position (1.7.10's {@code mapSoundPositions}; mods that play records of their own put theirs in). */
    public java.util.Map mapSoundPositions = new java.util.HashMap();
    /** The block renderer of the world renderer (1.4.7 {@code globalRenderBlocks}): tile entity renderers draw whole blocks with it (Xycraft's iron plate); its world is the tile entity's. */
    public RenderBlocks renderBlocksRg = new RenderBlocks();
    /**
     * Phantom field: the renderer's age in ticks (cloud drift; mods' sky and cloud renderers read it by reflection or an access transformer). It is the
     * modern renderer's own counter.
     */
    @Deprecated
    private int cloudTickCounter;

    public static int mcc$get$cloudTickCounter(RenderGlobal self) {
        var renderer = net.minecraft.client.Minecraft.getInstance().levelRenderer;
        return renderer == null ? 0 : renderer.getTicks();
    }

    public static void mcc$set$cloudTickCounter(RenderGlobal self, int value) {
        Clouds.set(value);
    }

    /**
     * 1.7.10's chunk section renderers, (z * tall + y) * wide + x. The modern renderer has its own, so the places are empty until a mod fills them; there
     * are as many as {@code loadRenderers} made for the render distance, since mods count a section's place in the array out of the three sizes.
     */
    @Deprecated
    private WorldRenderer[] worldRenderers;
    /** The same sections, the near ones first. */
    @Deprecated
    private WorldRenderer[] sortedWorldRenderers;
    private WorldRenderer[] mcc$renderers;
    private WorldRenderer[] mcc$sortedRenderers;
    /** The {@link #mcc$wide} each array was made or assigned at. */
    private int mcc$renderersWide, mcc$sortedWide;

    private static int mcc$wide() {
        return legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings.mcc$get$renderDistanceChunks(null) * 2 + 1;
    }

    /** The array, also one a mod assigned whatever its length, until the render distance changes and {@code loadRenderers} makes new ones. */
    private static WorldRenderer[] mcc$kept(WorldRenderer[] now, int madeAt, int wide) {
        return now != null && madeAt == wide ? now : new WorldRenderer[wide * 16 * wide];
    }

    public static WorldRenderer[] mcc$get$worldRenderers(RenderGlobal self) {
        int wide = mcc$wide();
        WorldRenderer[] kept = mcc$kept(self.mcc$renderers, self.mcc$renderersWide, wide);
        self.mcc$renderersWide = wide;
        return self.mcc$renderers = kept;
    }

    public static void mcc$set$worldRenderers(RenderGlobal self, WorldRenderer[] value) {
        self.mcc$renderers = value;
        self.mcc$renderersWide = mcc$wide();
    }

    public static WorldRenderer[] mcc$get$sortedWorldRenderers(RenderGlobal self) {
        int wide = mcc$wide();
        WorldRenderer[] kept = mcc$kept(self.mcc$sortedRenderers, self.mcc$sortedWide, wide);
        self.mcc$sortedWide = wide;
        return self.mcc$sortedRenderers = kept;
    }

    public static void mcc$set$sortedWorldRenderers(RenderGlobal self, WorldRenderer[] value) {
        self.mcc$sortedRenderers = value;
        self.mcc$sortedWide = mcc$wide();
    }

    /** Phantom: how many sections the renderer holds this way. */
    @Deprecated
    private int renderChunksWide;

    public static int mcc$get$renderChunksWide(RenderGlobal self) {
        return mcc$wide();
    }

    /** Phantom: how many sections the renderer holds this way. */
    @Deprecated
    private int renderChunksTall;

    public static int mcc$get$renderChunksTall(RenderGlobal self) {
        return 16;
    }

    /** Phantom: how many sections the renderer holds this way. */
    @Deprecated
    private int renderChunksDeep;

    public static int mcc$get$renderChunksDeep(RenderGlobal self) {
        return mcc$wide();
    }

    private java.util.List worldRenderersToUpdate = new java.util.ArrayList();
    /** The client world the renderer draws ({@code RenderGlobal.theWorld}): a phantom field read through the game's current level, so a {@code DrawBlockHighlightEvent} handler can use {@code event.context.theWorld}. */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.client.multiplayer.WorldClient theWorld;
    /** {@code RenderGlobal.mc}: the game instance, as with {@code Minecraft.getMinecraft()}. */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.client.Minecraft mc;

    /**
     * 1.7.10 drew the chunk display lists of a render pass here; the modern level renderer draws the sections itself, so nothing is left to do (a
     * coremod hook that stands in for this call runs at the modern pass, CoremodSitesRender.CHUNK_PASS, and then calls it).
     */
    public void renderAllRenderLists(int pass, double partialTicks) {
    }

    /** The world a mod bound to its own instance ({@code setWorldAndLoadRenderers}); null: the client's world. */
    private legacyconnector.v1_7_10.net.minecraft.client.multiplayer.WorldClient mcc$boundWorld;

    /**
     * 1.7.10's chunk pass: sorts the visible chunks and draws their lists of {@code pass} (0: solid and cutout, 1: translucent). In the frame's own
     * world the game's instance draws nothing (the modern renderer has drawn it). At any other time it, and always a mod's own instance bound to
     * the client's world (a second view of the world: a portal, a mirror, a camera screen), draws those layers under the camera the mod loaded,
     * from the viewer's position (see client/SecondWorldView).
     */
    /** 1.7.10 bound the renderer to a world and rebuilt its lists; the modern renderer's chunks follow the client level. */
    public void setWorldAndLoadRenderers(legacyconnector.v1_7_10.net.minecraft.client.multiplayer.WorldClient world) {
        mcc$set$theWorld(this, world);
    }

    public int sortAndRender(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase viewer, int pass, double partialTicks) {
        var mc = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
        if (viewer == null || mc == null || this == mc.renderGlobal && org.kylebeep.legacyconnector.client.SecondWorldView.gameDraws()) return 0;
        var world = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$theWorld(mc);
        if (world == null || mcc$boundWorld != null && mcc$boundWorld != world) return 0;
        var camera = viewer.mcc$entity;
        if (pass == 0) {
            int n = org.kylebeep.legacyconnector.client.SecondWorldView.drawLayer(org.kylebeep.legacyconnector.client.SecondWorldView.SOLID, camera, partialTicks);
            n += org.kylebeep.legacyconnector.client.SecondWorldView.drawLayer(org.kylebeep.legacyconnector.client.SecondWorldView.CUTOUT_MIPPED, camera, partialTicks);
            return n + org.kylebeep.legacyconnector.client.SecondWorldView.drawLayer(org.kylebeep.legacyconnector.client.SecondWorldView.CUTOUT, camera, partialTicks);
        }
        return pass == 1 ? org.kylebeep.legacyconnector.client.SecondWorldView.drawLayer(org.kylebeep.legacyconnector.client.SecondWorldView.TRANSLUCENT, camera, partialTicks) : 0;
    }

    public static legacyconnector.v1_7_10.net.minecraft.client.multiplayer.WorldClient mcc$get$theWorld(RenderGlobal self) {
        return legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$theWorld(legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft());
    }

    public static void mcc$set$theWorld(RenderGlobal self, legacyconnector.v1_7_10.net.minecraft.client.multiplayer.WorldClient world) {
        // the game's instance draws the current level; a mod's own instance remembers its world (see sortAndRender)
        var mc = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
        if (mc == null || self != mc.renderGlobal) self.mcc$boundWorld = world;
    }

    /**
     * Phantom field: {@code renderEntitiesStartupCounter}, 2 when the renderer got a world, one less per frame of entity rendering, then 0 (mods read
     * it by field position to do a step during a world's first frames). Counted in ticks of the client player, which the game makes anew for every
     * level it loads: 2 for a new player, 0 two ticks later. A write sets the counter for the current player.
     */
    @Deprecated
    private int renderEntitiesStartupCounter;

    private static java.lang.ref.WeakReference<net.minecraft.client.player.LocalPlayer> mcc$startupPlayer = new java.lang.ref.WeakReference<>(null);
    private static int mcc$startupTick;

    public static int mcc$get$renderEntitiesStartupCounter(RenderGlobal self) {
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (player == null) return 0;
        int start = mcc$startupPlayer.get() == player ? mcc$startupTick : 0;
        return Math.max(0, Math.min(2, 2 - (player.tickCount - start)));
    }

    public static void mcc$set$renderEntitiesStartupCounter(RenderGlobal self, int value) {
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (player == null) return;
        mcc$startupPlayer = new java.lang.ref.WeakReference<>(player);
        mcc$startupTick = player.tickCount - (2 - Math.max(0, Math.min(2, value)));
    }

    public static legacyconnector.v1_7_10.net.minecraft.client.Minecraft mcc$get$mc(RenderGlobal self) {
        return legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
    }

    public static void mcc$set$mc(RenderGlobal self, legacyconnector.v1_7_10.net.minecraft.client.Minecraft mc) {
    }

    public void markBlockForUpdate(int x, int y, int z) {
        markBlocksForUpdate(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1);
    }

    public void markBlockForRenderUpdate(int x, int y, int z) {
        markBlockForUpdate(x, y, z);
    }

    public void markBlockRangeForRenderUpdate(int x1, int y1, int z1, int x2, int y2, int z2) {
        markBlocksForUpdate(x1 - 1, y1 - 1, z1 - 1, x2 + 1, y2 + 1, z2 + 1);
    }

    /** Client side of World.markBlockForUpdate / markBlockRangeForRenderUpdate. */
    public static void mcc$dirty(int x1, int y1, int z1, int x2, int y2, int z2) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        // the integrated server's thread runs legacy code that marks blocks too: the renderer is for the render thread
        if (!mc.isSameThread()) {
            mc.execute(() -> mcc$dirty(x1, y1, z1, x2, y2, z2));
            return;
        }
        mcc$setDirty(x1, y1, z1, x2, y2, z2);
    }

    public void markBlocksForUpdate(int x1, int y1, int z1, int x2, int y2, int z2) {
        mcc$setDirty(x1, y1, z1, x2, y2, z2);
    }

    /**
     * Marks the range dirty, cut to the rendered area: 1.7.10 only had renderers inside the view distance, so a range wider than that
     * (DragonAPI's rerenderAllChunksLazily marks 512 blocks around the player, about 65,000 sections, on every ChromatiCraft progression
     * packet) touched only those. The modern view area wraps coordinates outside it onto the same sections, so the whole range froze the
     * client for seconds while dirtying the same sections again and again; the cut range rebuilds exactly the sections that change.
     * The range is taken as given: 1.7.10's callers widened a changed block by one themselves. A coremod's hook gets it uncut ({@code DirtySections.legacy}).
     */
    private static void mcc$setDirty(int x1, int y1, int z1, int x2, int y2, int z2) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (!mc.isSameThread()) {
            mc.execute(() -> mcc$setDirty(x1, y1, z1, x2, y2, z2));
            return;
        }
        var renderer = mc.levelRenderer;
        if (renderer == null) return;
        var level = mc.level;
        int[] view = null;
        if (level != null) {
            var cam = mc.gameRenderer.getMainCamera().getBlockPosition();
            int reach = (mc.options.getEffectiveRenderDistance() + 1) * 16;
            view = new int[] {cam.getX() - reach, level.getMinBuildHeight(), cam.getZ() - reach,
                    cam.getX() + reach, level.getMaxBuildHeight() - 1, cam.getZ() + reach};
        }
        org.kylebeep.legacyconnector.core.client.DirtySections.legacy(new int[] {x1, y1, z1, x2, y2, z2}, view, (ax, ay, az, bx, by, bz) -> {
            // section by section, as 1.7.10 did: the modern setBlocksDirty widens the range once more and marks a section for every single block of it
            // (a column of a world 256 high: 6,525 calls for at most 4 chunks)
            if (org.kylebeep.legacyconnector.core.client.DirtySections.wide(ax, ay, az, bx, by, bz)) {
                org.kylebeep.legacyconnector.core.client.DirtySections.mark(renderer, ax, ay, az, bx, by, bz);
            } else {
                org.kylebeep.legacyconnector.core.client.DirtySections.forEach(ax, ay, az, bx, by, bz, renderer::setSectionDirty);
            }
        });
    }

    /** Rebuilds every chunk's geometry (mods call it after changing how their blocks draw, e.g. a config toggle). */
    public void loadRenderers() {
        org.kylebeep.legacyconnector.client.RendererReload.request();
    }

    /**
     * Makes the 1.7.10 particle of that name, hands it to the effect renderer and returns it (mods colour or resize it). Null, as in 1.7.10, for
     * an unknown name, more than 16 blocks from the viewer (explosions and firework sparks excepted) or with the particle setting turned down.
     */
    public legacyconnector.v1_7_10.net.minecraft.client.particle.EntityFX doSpawnParticle(String name, double x, double y, double z, double vx, double vy, double vz) {
        var modern = net.minecraft.client.Minecraft.getInstance();
        var mc = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
        var world = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$theWorld(mc);
        var viewer = modern.getCameraEntity();
        if (name == null || world == null || viewer == null || mc.effectRenderer == null) return null;
        var fx = org.kylebeep.legacyconnector.v1_7_10.client.Particles1710.far(name, world, mc.effectRenderer, x, y, z, vx, vy, vz);
        if (fx == null) {
            int setting = modern.options.particles().get().getId();
            if (setting == 1 && modern.level.random.nextInt(3) == 0) setting = 2;
            if (viewer.distanceToSqr(x, y, z) > 256.0D || setting > 1) return null;
            fx = org.kylebeep.legacyconnector.v1_7_10.client.Particles1710.near(name, world, x, y, z, vx, vy, vz);
        }
        if (fx != null) mc.effectRenderer.addEffect(fx);
        return fx;
    }

    public void spawnParticle(String name, double x, double y, double z, double vx, double vy, double vz) {
        // a world listener that hands the particle on to the renderer: the world has drawn it already
        if (legacyconnector.v1_7_10.net.minecraft.world.World.mcc$telling()) return;
        doSpawnParticle(name, x, y, z, vx, vy, vz);
    }

    /** Shows (stage 0-9) or clears (any other stage) the cracks of a block being broken by {@code breakerId}. */
    public void destroyBlockPartially(int breakerId, int x, int y, int z, int stage) {
        var renderer = net.minecraft.client.Minecraft.getInstance().levelRenderer;
        if (renderer != null) renderer.destroyBlockProgress(breakerId, new net.minecraft.core.BlockPos(x, y, z), stage);
    }

    /**
     * 1.2.5 {@code RenderGlobal.updateClouds()}: one tick of cloud drift ({@code cloudTickCounter++}). The modern renderer drifts its clouds with its own tick counter, which is advanced
     * here, so a mod that ticks the world faster (sleeping) moves the clouds with it.
     */
    public void updateClouds() {
        Clouds.advance();
    }

    private static final class Clouds {
        private static final java.lang.reflect.Field TICKS = find();

        private static java.lang.reflect.Field find() {
            try {
                return net.neoforged.fml.util.ObfuscationReflectionHelper.findField(net.minecraft.client.renderer.LevelRenderer.class, "ticks");
            } catch (RuntimeException e) {
                return null;
            }
        }

        static void advance() {
            var renderer = net.minecraft.client.Minecraft.getInstance().levelRenderer;
            if (renderer != null) set(renderer.getTicks() + 1);
        }

        static void set(int value) {
            var renderer = net.minecraft.client.Minecraft.getInstance().levelRenderer;
            if (renderer == null || TICKS == null) return;
            try {
                TICKS.setInt(renderer, value);
            } catch (IllegalAccessException ignored) {
                // the cloud drift stays as it was
            }
        }
    }

    /** The modern renderer tracks block entities and entities itself. */
    @Override
    public void onStaticEntitiesChanged() {
    }

    /** Chunk sections are rebuilt by the modern renderer; nothing is left waiting here. */
    public boolean updateRenderers(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase viewer, boolean force) {
        return true;
    }

    /**
     * Draws the vanilla sky: mods' sky renderers call it before or after their own layers, with their renderer taken off the provider.
     */
    public void renderSky(float partialTicks) {
        org.kylebeep.legacyconnector.v1_7_10.client.VanillaSky.draw(partialTicks);
    }

    /** Draws the 12 edges of a box with the Tessellator ({@code color} RGB, or -1 to keep the current colour). */
    public static void drawOutlinedBoundingBox(legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB box, int color) {
        Tessellator t = Tessellator.mcc$get$instance();
        t.startDrawing(3);
        if (color != -1) t.setColorOpaque_I(color);
        t.addVertex(box.minX, box.minY, box.minZ);
        t.addVertex(box.maxX, box.minY, box.minZ);
        t.addVertex(box.maxX, box.minY, box.maxZ);
        t.addVertex(box.minX, box.minY, box.maxZ);
        t.addVertex(box.minX, box.minY, box.minZ);
        t.draw();
        t.startDrawing(3);
        if (color != -1) t.setColorOpaque_I(color);
        t.addVertex(box.minX, box.maxY, box.minZ);
        t.addVertex(box.maxX, box.maxY, box.minZ);
        t.addVertex(box.maxX, box.maxY, box.maxZ);
        t.addVertex(box.minX, box.maxY, box.maxZ);
        t.addVertex(box.minX, box.maxY, box.minZ);
        t.draw();
        t.startDrawing(1);
        if (color != -1) t.setColorOpaque_I(color);
        t.addVertex(box.minX, box.minY, box.minZ);
        t.addVertex(box.minX, box.maxY, box.minZ);
        t.addVertex(box.maxX, box.minY, box.minZ);
        t.addVertex(box.maxX, box.maxY, box.minZ);
        t.addVertex(box.maxX, box.minY, box.maxZ);
        t.addVertex(box.maxX, box.maxY, box.maxZ);
        t.addVertex(box.minX, box.minY, box.maxZ);
        t.addVertex(box.minX, box.maxY, box.maxZ);
        t.draw();
    }

    /** The outline of the block the player looks at (pass 0 only), in translucent black, relative to the player's eye position. */
    public void drawSelectionBox(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player,
            legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition hit, int pass, float partialTicks) {
        if (pass != 0 || hit == null || hit.typeOfHit != legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition.MovingObjectType.BLOCK) return;
        var world = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$theWorld(legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft());
        if (world == null) return;
        var block = world.getBlock(hit.blockX, hit.blockY, hit.blockZ);
        if (block.getMaterial() == legacyconnector.v1_7_10.net.minecraft.block.material.Material.air) return;
        // 1.7.10 drew it see-through, two pixels wide, without a texture and without writing depth, and left blending off
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glEnable(legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.GL_BLEND);
        OpenGlHelper.glBlendFunc(770, 771, 1, 0);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glColor4f(0.0F, 0.0F, 0.0F, 0.4F);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glLineWidth(2.0F);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDisable(legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.GL_TEXTURE_2D);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDepthMask(false);
        try {
            block.setBlockBoundsBasedOnState(world, hit.blockX, hit.blockY, hit.blockZ);
            var e = (legacyconnector.v1_7_10.net.minecraft.entity.Entity) player;
            double x = legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$lastTickPosX(e)
                    + (legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posX(e) - legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$lastTickPosX(e)) * partialTicks;
            double y = legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$lastTickPosY(e)
                    + (legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posY(e) - legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$lastTickPosY(e)) * partialTicks;
            double z = legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$lastTickPosZ(e)
                    + (legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posZ(e) - legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$lastTickPosZ(e)) * partialTicks;
            var box = block.getSelectedBoundingBoxFromPool(world, hit.blockX, hit.blockY, hit.blockZ);
            if (box != null) drawOutlinedBoundingBox(box.expand(0.002D, 0.002D, 0.002D).getOffsetBoundingBox(-x, -y, -z), -1);
        } finally {
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDepthMask(true);
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glEnable(legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.GL_TEXTURE_2D);
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDisable(legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.GL_BLEND);
        }
    }

    /** {@link #damagedBlocks}: the modern renderer's blocks being broken, as 1.7.10 progress entries (read only). */
    private static final class DamagedBlocks extends java.util.HashMap<Integer, DestroyBlockProgress> {  // a HashMap: mods cast the field to one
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
            DestroyBlockProgress out = new DestroyBlockProgress(p.getId(), pos.getX(), pos.getY(), pos.getZ());
            out.setPartialBlockDamage(p.getProgress());
            out.setCloudUpdateTick(p.getUpdatedRenderTick());
            return out;
        }

        @Override
        public java.util.Set<Entry<Integer, DestroyBlockProgress>> entrySet() {
            var modern = modern();
            java.util.Map<Integer, DestroyBlockProgress> out = new java.util.LinkedHashMap<>();
            if (modern != null) {
                for (var p : new java.util.ArrayList<>(modern.values())) out.put(p.getId(), legacy(p));
            }
            return out.entrySet();
        }

        @Override
        public java.util.Collection<DestroyBlockProgress> values() {
            return new java.util.ArrayList<>(entrySet().stream().map(Entry::getValue).toList());
        }

        @Override
        public java.util.Set<Integer> keySet() {
            return new java.util.LinkedHashSet<>(entrySet().stream().map(Entry::getKey).toList());
        }

        @Override
        public int size() {
            return entrySet().size();
        }

        @Override
        public boolean isEmpty() {
            return entrySet().isEmpty();
        }

        @Override
        public boolean containsKey(Object key) {
            return get(key) != null;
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
            if (value != null) {
                var renderer = net.minecraft.client.Minecraft.getInstance().levelRenderer;
                if (renderer != null) {
                    renderer.destroyBlockProgress(key, new net.minecraft.core.BlockPos(value.getPartialBlockX(), value.getPartialBlockY(), value.getPartialBlockZ()),
                            value.getPartialBlockDamage());
                }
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

    private static final legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation locationMoonPhasesPng = new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation("textures/environment/moon_phases.png");
    private static final legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation locationSunPng = new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation("textures/environment/sun.png");
    private static final legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation locationCloudsPng = new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation("textures/environment/clouds.png");
    private static final legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation locationEndSkyPng = new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation("textures/environment/end_sky.png");

    private legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager renderEngine = legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager.INSTANCE;

    /** Phantom: the ten crack stages of the block atlas ({@code destroy_stage_0..9}). */
    @Deprecated
    private legacyconnector.v1_7_10.net.minecraft.util.IIcon[] destroyBlockIcons;
    private legacyconnector.v1_7_10.net.minecraft.util.IIcon[] mcc$destroyIcons;

    public static legacyconnector.v1_7_10.net.minecraft.util.IIcon[] mcc$get$destroyBlockIcons(RenderGlobal self) {
        if (self.mcc$destroyIcons == null) self.registerDestroyBlockIcons(org.kylebeep.legacyconnector.v1_7_10.Assets1710.blockAtlas());
        return self.mcc$destroyIcons;
    }

    public static void mcc$set$destroyBlockIcons(RenderGlobal self, legacyconnector.v1_7_10.net.minecraft.util.IIcon[] value) {
        self.mcc$destroyIcons = value;
    }

    public void registerDestroyBlockIcons(legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister register) {
        var icons = new legacyconnector.v1_7_10.net.minecraft.util.IIcon[10];
        for (int i = 0; i < icons.length; i++) icons[i] = register.registerIcon("destroy_stage_" + i);
        mcc$destroyIcons = icons;
    }

    /** The picture of the cracks over the block at {@code pos}, the furthest where several break it; null where nobody does. */
    public static legacyconnector.v1_7_10.net.minecraft.util.IIcon mcc$cracksAt(net.minecraft.core.BlockPos pos) {
        var modern = DamagedBlocks.modern();
        if (modern == null || modern.isEmpty()) return null;
        int furthest = -1;
        for (var progress : modern.values()) if (progress.getPos().equals(pos)) furthest = Math.max(furthest, progress.getProgress());
        if (furthest < 0) return null;
        RenderGlobal game = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().renderGlobal;
        return game == null ? null : mcc$get$destroyBlockIcons(game)[Math.min(furthest, 9)];
    }

    private static double mcc$between(double from, double to, float partialTicks) {
        return from + (to - from) * partialTicks;
    }

    /**
     * Draws the cracks of the blocks being broken where the caller is drawing, relative to {@code viewer}. The game draws them in its own view itself; a mod calls
     * this for a view of its own.
     */
    public void drawBlockDamageTexture(Tessellator tessellator, legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase viewer, float partialTicks) {
        legacyconnector.v1_7_10.net.minecraft.entity.Entity e = viewer;
        double x = mcc$between(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$lastTickPosX(e), legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posX(e), partialTicks);
        double y = mcc$between(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$lastTickPosY(e), legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posY(e), partialTicks);
        double z = mcc$between(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$lastTickPosZ(e), legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posZ(e), partialTicks);
        if (damagedBlocks.isEmpty()) return;
        var world = mcc$get$theWorld(this);
        if (world == null) return;
        OpenGlHelper.glBlendFunc(774, 768, 1, 0);
        renderEngine.bindTexture(legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap.locationBlocksTexture);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glColor4f(1.0F, 1.0F, 1.0F, 0.5F);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glPushMatrix();
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glPolygonOffset(-3.0F, -3.0F);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glEnable(legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.GL_POLYGON_OFFSET_FILL);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glAlphaFunc(legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.GL_GREATER, 0.1F);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glEnable(legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.GL_ALPHA_TEST);
        tessellator.startDrawingQuads();
        tessellator.setTranslation(-x, -y, -z);
        tessellator.disableColor();
        var icons = mcc$get$destroyBlockIcons(this);
        var before = renderBlocksRg.blockAccess;
        if (before == null) renderBlocksRg.blockAccess = world;
        for (Object o : damagedBlocks.values().toArray()) {
            var cracks = (DestroyBlockProgress) o;
            int bx = cracks.getPartialBlockX(), by = cracks.getPartialBlockY(), bz = cracks.getPartialBlockZ();
            double dx = bx - x, dy = by - y, dz = bz - z;
            if (dx * dx + dy * dy + dz * dz > 1024.0D) continue; // the game drops its far ones itself
            var block = world.getBlock(bx, by, bz);
            if (block.getMaterial() != legacyconnector.v1_7_10.net.minecraft.block.material.Material.air)
                renderBlocksRg.renderBlockUsingTexture(block, bx, by, bz, icons[cracks.getPartialBlockDamage()]);
        }
        renderBlocksRg.blockAccess = before;
        tessellator.draw();
        tessellator.setTranslation(0.0D, 0.0D, 0.0D);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDisable(legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.GL_ALPHA_TEST);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glPolygonOffset(0.0F, 0.0F);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDisable(legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.GL_POLYGON_OFFSET_FILL);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glEnable(legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.GL_ALPHA_TEST);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDepthMask(true);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glPopMatrix();
    }

    /**
     * 1.7.10's clouds, drawn where the caller is drawing. The game's own are the modern level renderer's, so only a mod asks for these: for a sky of its own
     * seen through something. A dimension with a cloud renderer gets that one's, and one that is no surface world none.
     */
    public void renderClouds(float partialTicks) {
        var world = mcc$get$theWorld(this);
        var game = mcc$get$mc(this);
        if (world == null) return;
        var provider = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$get$provider(world);
        var own = provider.getCloudRenderer();
        if (own != null) {
            own.render(partialTicks, world, game);
            return;
        }
        if (!provider.isSurfaceWorld()) return;
        legacyconnector.v1_7_10.net.minecraft.entity.Entity e = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$renderViewEntity(game);
        if (e == null) return;
        boolean fancy = legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings.mcc$get$fancyGraphics(legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$gameSettings(game));
        double x = mcc$between(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$prevPosX(e), legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posX(e), partialTicks);
        double y = mcc$between(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$lastTickPosY(e), legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posY(e), partialTicks);
        double z = mcc$between(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$prevPosZ(e), legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posZ(e), partialTicks);
        double drift = mcc$get$cloudTickCounter(this) + partialTicks;
        float height = provider.getCloudHeight() - (float) y + 0.33F;
        var colour = world.getCloudColour(partialTicks);
        float r = (float) colour.xCoord, g = (float) colour.yCoord, b = (float) colour.zCoord;
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDisable(legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.GL_CULL_FACE);
        renderEngine.bindTexture(locationCloudsPng);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glEnable(legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.GL_BLEND);
        OpenGlHelper.glBlendFunc(770, 771, 1, 0);
        if (fancy) {
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glPushMatrix();
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glScalef(12.0F, 1.0F, 12.0F);
            // their depth first: of clouds behind clouds only the nearest is mixed with the sky
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glColorMask(false, false, false, false);
            mcc$clouds(true, x, z, drift, height, r, g, b);
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glColorMask(true, true, true, true);
            mcc$clouds(true, x, z, drift, height, r, g, b);
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glPopMatrix();
        } else {
            mcc$clouds(false, x, z, drift, height, r, g, b);
        }
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDisable(legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.GL_BLEND);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glEnable(legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.GL_CULL_FACE);
    }

    private static void mcc$clouds(boolean fancy, double x, double z, double drift, float height, float r, float g, float b) {
        Tessellator t = Tessellator.mcc$get$instance();
        t.startDrawingQuads();
        org.kylebeep.legacyconnector.v1_12_2.client.CloudMesh1122.Corners out = (px, py, pz, u, v, cr, cg, cb) -> {
            t.setColorRGBA_F(cr, cg, cb, 0.8F);
            t.addVertexWithUV(px, py, pz, u, v);
        };
        if (fancy) org.kylebeep.legacyconnector.v1_12_2.client.CloudMesh1122.fancy(out, x, z, drift, height, r, g, b);
        else org.kylebeep.legacyconnector.v1_12_2.client.CloudMesh1122.fast(out, x, z, drift, height, r, g, b);
        t.draw();
    }

    private int frustumCheckOffset;

    /** Asks the camera which of the {@link #worldRenderers} can be seen: those seen last time only every sixteenth call, in turn. The modern renderer culls its own sections. */
    public void clipRenderersByFrustum(legacyconnector.v1_7_10.net.minecraft.client.renderer.culling.ICamera camera, float partialTicks) {
        WorldRenderer[] sections = mcc$get$worldRenderers(this);
        for (int i = 0; i < sections.length; i++) {
            WorldRenderer w = sections[i];
            if (w == null || w.skipAllRenderPasses() || w.isInFrustum && (i + frustumCheckOffset & 15) != 0) continue;
            w.updateInFrustum(camera);
        }
        frustumCheckOffset++;
    }

    /** Frees the display lists of the chunks. The modern renderer draws from buffers of its own, and this one never made any. */
    public void deleteAllDisplayLists() {}

    private int countEntitiesTotal, countEntitiesRendered, countEntitiesHidden;
    private static final java.util.regex.Pattern MCC_COUNTS = java.util.regex.Pattern.compile("E: (\\d+)/(\\d+), B: (\\d+)");

    /** The entity line of the debug screen; the game's own instance answers with the modern renderer's counts of the last frame. */
    public String getDebugInfoEntities() {
        var modern = net.minecraft.client.Minecraft.getInstance();
        if (this == mcc$get$mc(this).renderGlobal && modern != null && modern.levelRenderer != null && modern.level != null) {
            var m = MCC_COUNTS.matcher(modern.levelRenderer.getEntityStatistics());
            if (m.find()) mcc$counts(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
        }
        return "E: " + countEntitiesRendered + "/" + countEntitiesTotal + ". B: " + countEntitiesHidden + ", I: "
                + (countEntitiesTotal - countEntitiesHidden - countEntitiesRendered);
    }

    void mcc$counts(int rendered, int total, int hidden) {
        countEntitiesRendered = rendered;
        countEntitiesTotal = total;
        countEntitiesHidden = hidden;
    }

    /**
     * The entities and tile entities {@code camera} can see, drawn from {@code viewer}'s place for the current render pass. The game draws the frame's
     * own world itself, so there its own instance has nothing to do; at any other time it, and always an instance a mod made (a second view of the
     * world: a portal, a camera screen), draws them where the mod is drawing.
     */
    public void renderEntities(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase viewer, legacyconnector.v1_7_10.net.minecraft.client.renderer.culling.ICamera camera, float partialTicks) {
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.Client.WORLD_ENTITIES.listed() && org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.Client.worldEntities(this, viewer, camera, partialTicks)) return; // coremod place at its head
        var game = mcc$get$mc(this);
        var world = mcc$get$theWorld(this);
        if (viewer == null || world == null || game == null || this == game.renderGlobal && org.kylebeep.legacyconnector.client.SecondWorldView.gameDraws() || mcc$boundWorld != null && mcc$boundWorld != world) return;
        int pass = legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient.getRenderPass();
        legacyconnector.v1_7_10.net.minecraft.entity.Entity v = viewer;
        double x = mcc$between(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$prevPosX(v), legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posX(v), partialTicks);
        double y = mcc$between(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$prevPosY(v), legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posY(v), partialTicks);
        double z = mcc$between(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$prevPosZ(v), legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posZ(v), partialTicks);
        var eye = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$renderViewEntity(game);
        var tiles = legacyconnector.v1_7_10.net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher.instance;
        var entities = legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderManager.instance;
        tiles.cacheActiveRenderInfo(world, game.getTextureManager(), game.fontRenderer, eye, partialTicks);
        entities.cacheActiveRenderInfo(world, game.getTextureManager(), game.fontRenderer, eye, legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$pointedEntity(game), legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$gameSettings(game), partialTicks);
        legacyconnector.v1_7_10.net.minecraft.entity.Entity from = eye == null ? viewer : eye;
        double px = mcc$between(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$lastTickPosX(from), legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posX(from), partialTicks);
        double py = mcc$between(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$lastTickPosY(from), legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posY(from), partialTicks);
        double pz = mcc$between(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$lastTickPosZ(from), legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posZ(from), partialTicks);
        double oldX = entities.renderPosX, oldY = entities.renderPosY, oldZ = entities.renderPosZ;
        double tileX = tiles.staticPlayerX, tileY = tiles.staticPlayerY, tileZ = tiles.staticPlayerZ;
        try {
            tiles.staticPlayerX = entities.renderPosX = px;
            tiles.staticPlayerY = entities.renderPosY = py;
            tiles.staticPlayerZ = entities.renderPosZ = pz;
            game.entityRenderer.enableLightmap(partialTicks);
            java.util.List all = world.getLoadedEntityList();
            if (pass == 0) mcc$counts(0, all.size(), 0);
            for (Object o : legacyconnector.v1_7_10.net.minecraft.world.World.mcc$get$weatherEffects(world).toArray()) {
                legacyconnector.v1_7_10.net.minecraft.entity.Entity e = (legacyconnector.v1_7_10.net.minecraft.entity.Entity) o;
                if (!e.shouldRenderInPass(pass)) continue;
                countEntitiesRendered++;
                if (e.isInRangeToRender3d(x, y, z)) entities.renderEntitySimple(e, partialTicks);
            }
            for (Object o : all.toArray()) {
                legacyconnector.v1_7_10.net.minecraft.entity.Entity e = (legacyconnector.v1_7_10.net.minecraft.entity.Entity) o;
                if (!e.shouldRenderInPass(pass)) continue;
                boolean seen = e.isInRangeToRender3d(x, y, z) && (legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$ignoreFrustumCheck(e) || camera.isBoundingBoxInFrustum(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$boundingBox(e))
                        || legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$riddenByEntity(e) != null && legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$riddenByEntity(e) == legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$thePlayer(game));
                if (!seen && e instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving living && living.getLeashed() && living.getLeashedToEntity() != null)
                    seen = camera.isBoundingBoxInFrustum(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$boundingBox(living.getLeashedToEntity()));
                if (!seen) continue;
                if (e == eye && legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings.mcc$get$thirdPersonView(legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$gameSettings(game)) == 0 && !eye.isPlayerSleeping()) continue;
                if (!world.blockExists(legacyconnector.v1_7_10.net.minecraft.util.MathHelper.floor_double(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posX(e)), 0,
                        legacyconnector.v1_7_10.net.minecraft.util.MathHelper.floor_double(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posZ(e)))) continue;
                countEntitiesRendered++;
                entities.renderEntitySimple(e, partialTicks);
            }
            RenderHelper.enableStandardItemLighting();
            // 1.7.10's chunk renderers put the tile entities with a renderer in the list; without them the world's own are asked
            java.util.List shown = tileEntities.isEmpty() ? legacyconnector.v1_7_10.net.minecraft.world.World.mcc$get$loadedTileEntityList(world) : tileEntities;
            for (Object o : shown.toArray()) {
                var tile = (legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity) o;
                if (tiles.hasSpecialRenderer(tile) && tile.shouldRenderInPass(pass) && camera.isBoundingBoxInFrustum(tile.getRenderBoundingBox())) tiles.renderTileEntity(tile, partialTicks);
            }
            game.entityRenderer.disableLightmap(partialTicks);
        } finally {
            entities.renderPosX = oldX;
            entities.renderPosY = oldY;
            entities.renderPosZ = oldZ;
            tiles.staticPlayerX = tileX;
            tiles.staticPlayerY = tileY;
            tiles.staticPlayerZ = tileZ;
        }
    }
}
