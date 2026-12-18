package org.kylepitcock.legacyconnector.v1_12_2.bridge;

import org.kylepitcock.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylepitcock.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/**
 * Places of Minecraft 1.12.2's code where coremods put hooks that change or watch vanilla behaviour, replayed at the 1.21 place (round 7 of
 * {@link CoremodSites1122}): the server's vehicle move checks and creative slot count, item pickup, and on the client ({@link Client}) the camera, the
 * crosshair target, the GUI pass, rain, the play connection's packet handlers and entity rendering. The mixins named {@code *HookModern1122Mixin} call
 * the methods here; every place is a no-op unless the loader listed a hook for its key. Nothing here knows a mod.
 */
public final class CoremodSitesModern1122 {
    /** Initialises the sites (so the start report sees their keys). */
    static void touch() {
    }

    private CoremodSitesModern1122() {}

    private static final Class<?> ENTITY_ITEM = legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem.class;
    private static final Class<?> PLAYER = legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.class;
    private static final Class<?> NET_SERVER = legacyconnector.v1_12_2.net.minecraft.network.NetHandlerPlayServer.class;

    private static final String MC = "net/minecraft/";
    private static final String VEHICLE_MOVE = MC + "network/NetHandlerPlayServer.func_184338_a(Lnet/minecraft/network/play/client/CPacketVehicleMove;)V#";

    // ---- server: vehicle movement checks (ServerGamePacketListenerImpl.handleMoveVehicle keeps 1.12.2's numbers)

    /** The squared distance a vehicle may move in one packet beyond its speed (100): the hook answers it. Value: the player's connection. */
    public static final Site VEHICLE_SPEED = CoremodSites.site("vehicle moved too quickly limit", new Class<?>[] {NET_SERVER},
            VEHICLE_MOVE + "const:100.0").returns(double.class).plain();
    /**
     * The 0.0625 of the vehicle move checks (the collision box shrink before and after the move, the "moved wrongly" distance, the floating check's
     * box growth): the hook answers it. Value: the player's connection.
     */
    public static final Site VEHICLE_THRESHOLD = CoremodSites.site("vehicle moved wrongly threshold", new Class<?>[] {NET_SERVER},
            VEHICLE_MOVE + "const:0.0625", VEHICLE_MOVE + "const:0.0625@2", VEHICLE_MOVE + "const:0.0625@3", VEHICLE_MOVE + "const:0.0625@4")
            .returns(double.class).plain();

    /** The hook's answer for a vehicle move constant of this player's connection, or the constant. */
    public static double vehicleConstant(Site site, net.minecraft.server.level.ServerPlayer player, double value) {
        if (!site.listed() || player == null || !site.active()) return value;
        try {
            if (!(EntityBridge1122.wrap(player) instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP mp)) return value;
            var handler = legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP.mcc$get$connection(mp);
            return handler != null && site.replace(null, handler) instanceof Number n ? n.doubleValue() : value;
        } catch (RuntimeException | LinkageError e) {
            return value;
        }
    }

    /** NetHandlerPlayServer.processCreativeInventoryAction, the 64 a creative slot's count may reach: the hook answers the limit (1.21 asks the item). */
    public static final Site CREATIVE_STACK_LIMIT = CoremodSites.site("creative slot stack size limit", new Class<?>[0],
            MC + "network/NetHandlerPlayServer.func_147344_a(Lnet/minecraft/network/play/client/CPacketCreativeInventoryAction;)V#const:64")
            .returns(int.class).plain();

    public static int creativeStackLimit(int value) {
        if (!CREATIVE_STACK_LIMIT.listed() || !CREATIVE_STACK_LIMIT.active()) return value;
        return CREATIVE_STACK_LIMIT.replace(null) instanceof Number n ? n.intValue() : value;
    }

    // ---- item entities

    /** EntityItem.onCollideWithPlayer, first thing: true leaves the pickup out. Values: the item entity, the player. */
    public static final Site ITEM_TOUCHED = CoremodSites.site("item entity touched by a player", new Class<?>[] {ENTITY_ITEM, PLAYER},
            MC + "entity/item/EntityItem.func_70100_b_(Lnet/minecraft/entity/player/EntityPlayer;)V#head-cancel").returns(boolean.class);

    public static boolean itemTouchCancelled(net.minecraft.world.entity.item.ItemEntity item, net.minecraft.world.entity.player.Player player) {
        if (!ITEM_TOUCHED.listed() || !ITEM_TOUCHED.active()) return false;
        try {
            Object legacyItem = EntityBridge1122.wrap(item), legacyPlayer = EntityBridge1122.wrap(player);
            return legacyItem != null && legacyPlayer != null && ITEM_TOUCHED.cancels(legacyItem, legacyPlayer);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** The client places (their class is initialised on the client only: it names client shim classes). */
    public static final class Client {
        /** Initialises the client sites (so the start report sees their keys). */
        static void touch() {
        }

        private Client() {}

        private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Coremods");
        private static final Class<?> ENTITY = legacyconnector.v1_12_2.net.minecraft.entity.Entity.class;
        private static final Class<?> WORLD = legacyconnector.v1_12_2.net.minecraft.world.World.class;
        private static final Class<?> BLOCK_POS = legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class;
        private static final Class<?> VEC3D = legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d.class;
        private static final Class<?> RAY_TRACE = legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult.class;
        private static final Class<?> CAMERA = legacyconnector.v1_12_2.net.minecraft.client.renderer.culling.ICamera.class;
        private static final Class<?> NET_CLIENT = legacyconnector.v1_12_2.net.minecraft.client.network.NetHandlerPlayClient.class;
        private static final String ER = MC + "client/renderer/EntityRenderer.";
        private static final String NH = MC + "client/network/NetHandlerPlayClient.";

        // ---- camera and crosshair target

        /** EntityRenderer.getMouseOver, at each return (GameRenderer.pick). Value: the partial tick. */
        public static final Site MOUSE_OVER_DONE = CoremodSites.site("crosshair target picked (end)", new Class<?>[] {float.class},
                ER + "func_78473_a(F)V#tail", ER + "func_78473_a(F)V#tail@2", ER + "func_78473_a(F)V#tail@3").returns(void.class);
        /** EntityRenderer.orientCamera, the third person distance (4.0): the hook answers it. Values: the view entity, the partial tick. */
        public static final Site VIEW_DISTANCE = CoremodSites.site("third person camera distance", new Class<?>[] {ENTITY, float.class},
                ER + "func_78467_g(F)V#const:4.0").returns(float.class).plain();
        /** EntityRenderer.orientCamera, the ray of the camera's wall check: the hook answers the hit. Values: world, start, end. */
        public static final Site CAMERA_CLIP = CoremodSites.site("third person camera wall check", new Class<?>[] {WORLD, VEC3D, VEC3D},
                ER + "func_78467_g(F)V#replace:func_72933_a(Lnet/minecraft/util/math/Vec3d;Lnet/minecraft/util/math/Vec3d;)Lnet/minecraft/util/math/RayTraceResult;")
                .returns(RAY_TRACE);

        public static void mouseOverDone(float partialTicks) {
            if (MOUSE_OVER_DONE.listed() && MOUSE_OVER_DONE.active()) MOUSE_OVER_DONE.fire(partialTicks);
        }

        public static float viewDistance(net.minecraft.world.entity.Entity entity, float partialTicks, float value) {
            if (!VIEW_DISTANCE.listed() || entity == null || !VIEW_DISTANCE.active()) return value;
            try {
                Object legacy = EntityBridge1122.wrap(entity);
                return legacy != null && VIEW_DISTANCE.replace(null, legacy, partialTicks) instanceof Number n ? n.floatValue() : value;
            } catch (RuntimeException | LinkageError e) {
                return value;
            }
        }

        /** The hook's hit for the camera's wall check, or null when no hook answered (the game's own clip then counts). */
        public static net.minecraft.world.phys.BlockHitResult cameraClip(net.minecraft.world.level.ClipContext context) {
            if (!CAMERA_CLIP.listed() || !CAMERA_CLIP.active()) return null;
            var level = net.minecraft.client.Minecraft.getInstance().level;
            if (level == null) return null;
            try {
                Object[] a = CAMERA_CLIP.answer(WorldBridge1122.wrap(level), legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d.mcc$of(context.getFrom()),
                        legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d.mcc$of(context.getTo()));
                if (a == null) return null;
                var end = context.getTo();
                if (!(a[0] instanceof legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult r)) {
                    return net.minecraft.world.phys.BlockHitResult.miss(end, net.minecraft.core.Direction.getNearest(end.x, end.y, end.z),
                            net.minecraft.core.BlockPos.containing(end));
                }
                if (r.mcc$modern() instanceof net.minecraft.world.phys.BlockHitResult hit) return hit;
                return net.minecraft.world.phys.BlockHitResult.miss(end, net.minecraft.core.Direction.getNearest(end.x, end.y, end.z), net.minecraft.core.BlockPos.containing(end));
            } catch (RuntimeException | LinkageError e) {
                return null;
            }
        }

        // ---- the frame (EntityRenderer.updateCameraAndRender, GameRenderer.render)

        private static final String FRAME = ER + "func_181560_a(FJ)V#";
        /** Before the in-game GUI is drawn. */
        public static final Site OVERLAY_START = CoremodSites.site("in-game GUI pass (start)", new Class<?>[0],
                FRAME + "after:invokevirtual net/minecraft/profiler/Profiler.func_76318_c(Ljava/lang/String;)V").returns(void.class);
        /** After the in-game GUI was drawn. */
        public static final Site OVERLAY_END = CoremodSites.site("in-game GUI pass (end)", new Class<?>[0],
                FRAME + "after:invokevirtual net/minecraft/client/gui/GuiIngame.func_175180_a(F)V").returns(void.class);
        /** After the world was drawn, before the entity outline pass. Value: the partial tick. */
        public static final Site WORLD_DRAWN = CoremodSites.site("world drawn, before the outline pass", new Class<?>[] {float.class},
                FRAME + "after:getfield net/minecraft/client/Minecraft.field_71438_f Lnet/minecraft/client/renderer/RenderGlobal;").returns(void.class);

        /** Calls a GUI pass place with the legacy GL state drawing into the frame's GUI. */
        public static void overlay(Site site, net.minecraft.client.gui.GuiGraphics graphics) {
            if (!site.listed() || !site.active()) return;
            org.kylepitcock.legacyconnector.v1_7_10.client.RenderContext.beginGui(graphics);
            try {
                site.fire();
            } finally {
                org.kylepitcock.legacyconnector.v1_7_10.client.RenderContext.end();
            }
        }

        /**
         * Calls the place after the world draw inside a screen render context. 1.12 got here in updateCameraAndRender right after renderWorld; the
         * hooks there are full-screen passes over the frame (post-processing) that load matrices of their own and draw plain textured quads (the
         * lightmap unit was off by then). Without a context those matrix calls went nowhere and a pass's quad was drawn with the world's
         * projection and an identity model-view (clipped away: the Betweenlands' world shader, its lights and gas, never reached the screen); a
         * world context drew its copy back through the dimension's lightmap (darker).
         */
        public static void worldDrawn(float partialTicks) {
            if (!WORLD_DRAWN.listed() || !WORLD_DRAWN.active()) return;
            var mc = net.minecraft.client.Minecraft.getInstance();
            var gui = new net.minecraft.client.gui.GuiGraphics(mc, mc.renderBuffers().bufferSource());
            org.kylepitcock.legacyconnector.v1_7_10.client.RenderContext.beginGui(gui);
            try {
                WORLD_DRAWN.fire(partialTicks);
            } finally {
                org.kylepitcock.legacyconnector.v1_7_10.client.RenderContext.end();
                gui.flush();
                // the passes leave the main target bound, as the outline pass and the GUI that follow expect; make sure of it
                mc.getMainRenderTarget().bindWrite(true);
            }
        }

        // ---- rain

        /** EntityRenderer.addRainParticles, first thing: true leaves the rain particles and sounds of this tick out. */
        public static final Site RAIN_TICK_CANCEL = CoremodSites.site("rain particles and sounds left out", new Class<?>[0],
                ER + "func_78484_h()V#head-cancel").returns(boolean.class);
        /** EntityRenderer.addRainParticles, per position: false keeps rain particles and sounds off it. Values: world, position. */
        public static final Site RAIN_PARTICLE_AT = CoremodSites.site("rain particles at a position", new Class<?>[] {WORLD, BLOCK_POS},
                ER + "func_78484_h()V#after:aload 15").returns(boolean.class);
        /** EntityRenderer.renderRainSnow, per column: false draws no rain or snow there. Values: world, position. */
        public static final Site RAIN_DRAWN_AT = CoremodSites.site("rain and snow drawn at a position", new Class<?>[] {WORLD, BLOCK_POS},
                ER + "func_78474_d(F)V#after:astore 28").returns(boolean.class);

        /**
         * EntityRenderer.addRainParticles, the test whether it rains at all ({@code rainStrength != 0}, as fcmpl's result): the hooks answer it, 0 for
         * no rain particles or sounds this tick (a hook that makes its own). Values: the test, the renderer's tick count, the rain strength.
         */
        public static final Site RAIN_STRENGTH_TEST = CoremodSites.site("rain particles test", new Class<?>[] {int.class, int.class, float.class},
                ER + "func_78484_h()V#after:fcmpl").returns(int.class).plain();

        /** {@link #RAIN_STRENGTH_TEST}: true when the hooks answered no rain this tick where vanilla would have rained. */
        public static boolean rainTestCancelled(int ticks) {
            if (!RAIN_STRENGTH_TEST.active()) return false;
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.level == null) return false;
            float strength = mc.level.getRainLevel(1.0F) / (net.minecraft.client.Minecraft.useFancyGraphics() ? 1.0F : 2.0F);
            int test = Float.compare(strength, 0.0F) == 0 ? 0 : strength > 0.0F ? 1 : -1;
            if (test == 0) return false;
            return RAIN_STRENGTH_TEST.modify(0, test, ticks, strength) instanceof Integer v && v == 0;
        }

        public static boolean rainTickCancelled() {
            return RAIN_TICK_CANCEL.listed() && RAIN_TICK_CANCEL.active() && RAIN_TICK_CANCEL.cancels();
        }

        /** {@code value}, or NONE when a hook of {@code site} keeps the rain off this position. */
        public static net.minecraft.world.level.biome.Biome.Precipitation rainAt(Site site, net.minecraft.core.BlockPos pos,
                net.minecraft.world.level.biome.Biome.Precipitation value) {
            if (value == net.minecraft.world.level.biome.Biome.Precipitation.NONE || !site.listed() || !site.active()) return value;
            var level = net.minecraft.client.Minecraft.getInstance().level;
            if (level == null) return value;
            try {
                Object[] a = site.answer(WorldBridge1122.wrap(level), legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos.immutable()));
                return a != null && Boolean.FALSE.equals(a[0]) ? net.minecraft.world.level.biome.Biome.Precipitation.NONE : value;
            } catch (RuntimeException | LinkageError e) {
                return value;
            }
        }

        // ---- the play connection (ClientPacketListener)

        private static final String PACKET_THREAD = "after:invokestatic net/minecraft/network/PacketThreadUtil.func_180031_a(Lnet/minecraft/network/Packet;"
                + "Lnet/minecraft/network/INetHandler;Lnet/minecraft/util/IThreadListener;)V";

        /** NetHandlerPlayClient.handleJoinGame, first thing (on the game thread). Value: the connection. */
        public static final Site JOIN_START = CoremodSites.site("joined a game (start)", new Class<?>[] {NET_CLIENT},
                NH + "func_147282_a(Lnet/minecraft/network/play/server/SPacketJoinGame;)V#after:aload 0").returns(void.class);
        /** NetHandlerPlayClient.handleJoinGame, last thing. */
        public static final Site JOIN_END = CoremodSites.site("joined a game (end)", new Class<?>[0],
                NH + "func_147282_a(Lnet/minecraft/network/play/server/SPacketJoinGame;)V#tail").returns(void.class);
        /** NetHandlerPlayClient.cleanup (the connection closes), first thing. Value: the connection. */
        public static final Site CONNECTION_CLOSED = CoremodSites.site("play connection closed", new Class<?>[] {NET_CLIENT},
                NH + "func_147296_c()V#after:aload 0").returns(void.class);
        /** NetHandlerPlayClient.handleBlockChange. Value: the packet (a view of the modern one). */
        public static final Site BLOCK_CHANGED = CoremodSites.site("block change packet", new Class<?>[] {legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketBlockChange.class},
                NH + "func_147234_a(Lnet/minecraft/network/play/server/SPacketBlockChange;)V#" + PACKET_THREAD).returns(void.class);
        /** NetHandlerPlayClient.handleChunkData. Value: the packet. */
        public static final Site CHUNK_DATA = CoremodSites.site("chunk data packet", new Class<?>[] {legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketChunkData.class},
                NH + "func_147263_a(Lnet/minecraft/network/play/server/SPacketChunkData;)V#after:aload 1").returns(void.class);
        /** NetHandlerPlayClient.handleMultiBlockChange. Value: the packet. */
        public static final Site MULTI_BLOCK_CHANGED = CoremodSites.site("multi block change packet",
                new Class<?>[] {legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketMultiBlockChange.class},
                NH + "func_147287_a(Lnet/minecraft/network/play/server/SPacketMultiBlockChange;)V#after:aload 1").returns(void.class);
        /** NetHandlerPlayClient.handleWorldBorder (each of 1.21's border packets). Value: the packet. */
        public static final Site WORLD_BORDER = CoremodSites.site("world border packet", new Class<?>[] {legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketWorldBorder.class},
                NH + "func_175093_a(Lnet/minecraft/network/play/server/SPacketWorldBorder;)V#after:aload 1").returns(void.class);

        private static legacyconnector.v1_12_2.net.minecraft.client.network.NetHandlerPlayClient connection() {
            return legacyconnector.v1_12_2.net.minecraft.client.network.NetHandlerPlayClient.mcc$INSTANCE;
        }

        private static legacyconnector.v1_12_2.net.minecraft.world.World world() {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            return level == null ? null : WorldBridge1122.wrap(level);
        }

        public static void joinStart() {
            if (JOIN_START.listed() && JOIN_START.active()) JOIN_START.fire(connection());
        }

        public static void joinEnd() {
            if (JOIN_END.listed() && JOIN_END.active()) JOIN_END.fire();
        }

        public static void connectionClosed() {
            if (CONNECTION_CLOSED.listed() && CONNECTION_CLOSED.active()) CONNECTION_CLOSED.fire(connection());
        }

        public static void blockChanged(net.minecraft.core.BlockPos pos) {
            if (!BLOCK_CHANGED.listed() || !BLOCK_CHANGED.active()) return;
            try {
                var world = world();
                if (world != null) BLOCK_CHANGED.fire(new legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketBlockChange(world,
                        legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos.immutable())));
            } catch (RuntimeException | LinkageError e) {
                LOG.debug("Block change packet view failed: {}", e.toString());
            }
        }

        public static void chunkData(int chunkX, int chunkZ) {
            if (!CHUNK_DATA.listed() || !CHUNK_DATA.active()) return;
            try {
                var world = world();
                var chunk = world == null ? null : world.getChunk(chunkX, chunkZ);
                if (chunk != null) CHUNK_DATA.fire(new legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketChunkData(chunk, 65535));
            } catch (RuntimeException | LinkageError e) {
                LOG.debug("Chunk data packet view failed: {}", e.toString());
            }
        }

        /** The changed positions of one section (1.21 sends a section, 1.12.2 a chunk column). */
        public static void multiBlockChanged(java.util.List<net.minecraft.core.BlockPos> changed) {
            if (!MULTI_BLOCK_CHANGED.listed() || changed.isEmpty() || !MULTI_BLOCK_CHANGED.active()) return;
            try {
                var world = world();
                var first = changed.get(0);
                var chunk = world == null ? null : world.getChunk(first.getX() >> 4, first.getZ() >> 4);
                if (chunk == null) return;
                short[] offsets = new short[changed.size()];
                for (int i = 0; i < offsets.length; i++) {
                    var p = changed.get(i);
                    // 1.12.2's packed chunk-local position: x << 12 | z << 8 | y (0-255)
                    offsets[i] = (short) ((p.getX() & 15) << 12 | (p.getZ() & 15) << 8 | (p.getY() & 255));
                }
                MULTI_BLOCK_CHANGED.fire(new legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketMultiBlockChange(offsets.length, offsets, chunk));
            } catch (RuntimeException | LinkageError e) {
                LOG.debug("Multi block change packet view failed: {}", e.toString());
            }
        }

        public static void worldBorder(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketWorldBorder.Action action) {
            if (!WORLD_BORDER.listed() || !WORLD_BORDER.active()) return;
            try {
                var world = world();
                if (world != null) WORLD_BORDER.fire(new legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketWorldBorder(world.getWorldBorder(), action));
            } catch (RuntimeException | LinkageError e) {
                LOG.debug("World border packet view failed: {}", e.toString());
            }
        }

        // ---- entity rendering (RenderGlobal.renderEntities, LevelRenderer.renderLevel)

        /**
         * RenderGlobal.renderEntities, after the entities and tile entities of the render pass were drawn (before the block breaking overlays). Values:
         * the frustum, the partial tick, the render pass (0: 1.21 draws the entities once).
         */
        public static final Site ENTITIES_DRAWN = CoremodSites.site("entities drawn", new Class<?>[] {CAMERA, float.class, int.class},
                MC + "client/renderer/RenderGlobal.func_180446_a(Lnet/minecraft/entity/Entity;Lnet/minecraft/client/renderer/culling/ICamera;F)V#after:aload 0")
                .returns(void.class);

        /**
         * Calls the hooks in 1.12.2's frame for world drawing: relative to the view entity's interpolated feet (the render manager's viewer position),
         * the model-view turned to the camera; what they draw goes through the legacy GL state of the render context.
         */
        public static void entitiesDrawn(net.minecraft.client.Camera camera, org.joml.Matrix4f modelView, float partial) {
            if (!ENTITIES_DRAWN.listed() || !ENTITIES_DRAWN.active()) return;
            inWorldFrame(camera, modelView, partial, () -> {
                var frustum = new legacyconnector.v1_12_2.net.minecraft.client.renderer.culling.Frustum();
                frustum.setPosition(legacyconnector.v1_12_2.net.minecraft.client.particle.Particle.interpPosX,
                        legacyconnector.v1_12_2.net.minecraft.client.particle.Particle.interpPosY, legacyconnector.v1_12_2.net.minecraft.client.particle.Particle.interpPosZ);
                ENTITIES_DRAWN.fire(frustum, partial, 0);
            });
        }

        /**
         * ParticleManager.renderLitParticles, first thing: the hooks draw in the world (1.12.2 drew the lit particles after the entities). 1.21: before
         * its particles. Values: the view entity, the partial tick.
         */
        public static final Site LIT_PARTICLES = CoremodSites.site("lit particles drawn", new Class<?>[] {ENTITY, float.class},
                MC + "client/particle/ParticleManager.func_78874_a(Lnet/minecraft/entity/Entity;F)V#head").returns(void.class);

        /** {@link #LIT_PARTICLES}, in the frame of {@link #entitiesDrawn}. */
        public static void particlesDrawn(net.minecraft.client.Camera camera, org.joml.Matrix4f modelView, float partial) {
            if (!LIT_PARTICLES.listed() || !LIT_PARTICLES.active() || camera.getEntity() == null) return;
            Object viewer = EntityBridge1122.wrap(camera.getEntity());
            if (viewer != null) inWorldFrame(camera, modelView, partial, () -> LIT_PARTICLES.fire(viewer, partial));
        }

        /** Runs {@code draw} in 1.12.2's frame for world drawing (see {@link #entitiesDrawn}). */
        private static void inWorldFrame(net.minecraft.client.Camera camera, org.joml.Matrix4f modelView, float partial, Runnable draw) {
            var mc = net.minecraft.client.Minecraft.getInstance();
            var cam = camera.getPosition();
            var origin = cam;
            var viewer = camera.getEntity();
            if (viewer != null) {
                origin = new net.minecraft.world.phys.Vec3(net.minecraft.util.Mth.lerp(partial, viewer.xOld, viewer.getX()),
                        net.minecraft.util.Mth.lerp(partial, viewer.yOld, viewer.getY()), net.minecraft.util.Mth.lerp(partial, viewer.zOld, viewer.getZ()));
            }
            var manager = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().getRenderManager();
            double[] saved = {legacyconnector.v1_12_2.net.minecraft.client.particle.Particle.interpPosX,
                    legacyconnector.v1_12_2.net.minecraft.client.particle.Particle.interpPosY, legacyconnector.v1_12_2.net.minecraft.client.particle.Particle.interpPosZ};
            setRenderPosition(manager, origin);
            var buffers = mc.renderBuffers().bufferSource();
            var pose = org.kylepitcock.legacyconnector.v1_7_10.client.RenderContext.stagePose(modelView);
            pose.translate(origin.x - cam.x, origin.y - cam.y, origin.z - cam.z);
            org.kylepitcock.legacyconnector.v1_7_10.client.RenderContext.beginWorld(pose, buffers, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT,
                    net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
            try {
                draw.run();
            } finally {
                org.kylepitcock.legacyconnector.v1_7_10.client.RenderContext.end();
                buffers.endBatch();
                setRenderPosition(manager, cam);
                legacyconnector.v1_12_2.net.minecraft.client.particle.Particle.interpPosX = saved[0];
                legacyconnector.v1_12_2.net.minecraft.client.particle.Particle.interpPosY = saved[1];
                legacyconnector.v1_12_2.net.minecraft.client.particle.Particle.interpPosZ = saved[2];
            }
        }

        private static void setRenderPosition(legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager manager, net.minecraft.world.phys.Vec3 at) {
            if (manager != null) {
                manager.setRenderPosition(at.x, at.y, at.z);
                manager.viewerPosX = at.x;
                manager.viewerPosY = at.y;
                manager.viewerPosZ = at.z;
            }
            legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher.staticPlayerX = at.x;
            legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher.staticPlayerY = at.y;
            legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher.staticPlayerZ = at.z;
            legacyconnector.v1_12_2.net.minecraft.client.particle.Particle.interpPosX = at.x;
            legacyconnector.v1_12_2.net.minecraft.client.particle.Particle.interpPosY = at.y;
            legacyconnector.v1_12_2.net.minecraft.client.particle.Particle.interpPosZ = at.z;
        }
    }
}
