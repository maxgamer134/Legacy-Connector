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

    /** 1.7.10's chunk section renderers: the modern renderer has its own, so this is empty. */
    private WorldRenderer[] worldRenderers = new WorldRenderer[0];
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
     * 1.7.10's chunk pass: sorts the visible chunks and draws their lists of {@code pass} (0: solid and cutout, 1: translucent). The game's
     * own instance draws nothing (the modern renderer has drawn the frame). A mod's own instance bound to the client's world (a second view
     * of the world: a portal, a mirror, a camera screen) draws those layers under the camera the mod loaded, from the viewer's position
     * (see client/SecondWorldView).
     */
    /** 1.7.10 bound the renderer to a world and rebuilt its lists; the modern renderer's chunks follow the client level. */
    public void setWorldAndLoadRenderers(legacyconnector.v1_7_10.net.minecraft.client.multiplayer.WorldClient world) {
        mcc$set$theWorld(this, world);
    }

    public int sortAndRender(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase viewer, int pass, double partialTicks) {
        var mc = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
        if (viewer == null || mc == null || this == mc.renderGlobal) return 0;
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
     * The range is taken as given: 1.7.10's callers widened a changed block by one themselves.
     */
    private static void mcc$setDirty(int x1, int y1, int z1, int x2, int y2, int z2) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        var renderer = mc.levelRenderer;
        if (renderer == null) return;
        var level = mc.level;
        int[] asked = {x1, y1, z1, x2, y2, z2};
        if (level != null) {
            var cam = mc.gameRenderer.getMainCamera().blockPosition();
            int reach = (mc.options.getEffectiveRenderDistance() + 1) * 16;
            x1 = Math.max(x1, cam.getX() - reach);
            x2 = Math.min(x2, cam.getX() + reach);
            z1 = Math.max(z1, cam.getZ() - reach);
            z2 = Math.min(z2, cam.getZ() + reach);
            y1 = Math.max(y1, level.getMinY());
            y2 = Math.min(y2, (level.getMaxY() + 1) - 1);
            if (x1 > x2 || y1 > y2 || z1 > z2) return;
        }
        if (!mc.isSameThread() || org.kylebeep.legacyconnector.core.client.DirtySections.wide(x1, y1, z1, x2, y2, z2)) {
            org.kylebeep.legacyconnector.core.client.DirtySections.mark(renderer, x1, y1, z1, x2, y2, z2);
            return;
        }
        // section by section, as 1.7.10 did: the modern setBlocksDirty widens the range once more and marks a section for every single block of it
        // (a column of a world 256 high: 6,525 calls for at most 4 chunks)
        var hook = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesRender.SECTIONS_DIRTY;
        if (hook.listed()) org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesRender.sectionsDirty(asked[0], asked[1], asked[2], asked[3], asked[4], asked[5]);
        org.kylebeep.legacyconnector.core.client.DirtySections.forEach(x1, y1, z1, x2, y2, z2, renderer::setSectionDirty);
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
            if (setting == 1 && modern.level.getRandom().nextInt(3) == 0) setting = 2;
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
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glColor4f(0.0F, 0.0F, 0.0F, 0.4F);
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
}
