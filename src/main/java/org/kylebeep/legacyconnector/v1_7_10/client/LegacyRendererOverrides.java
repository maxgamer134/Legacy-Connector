package org.kylebeep.legacyconnector.v1_7_10.client;

import legacyconnector.v1_7_10.net.minecraft.client.multiplayer.PlayerControllerMP;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.EntityRenderer;
import org.kylebeep.legacyconnector.core.LegacyMods;

/**
 * Legacy mods that REPLACED the game's objects with subclasses of their own ({@code mc.entityRenderer = new MyEntityRenderer(mc)},
 * {@code mc.playerController = new MyPlayerControllerMP(...)}): the modern game draws and picks with its own classes, so the overridden methods never ran.
 * This runs them where 1.7.10 called them, with the modern code as their {@code super} call:
 * <ul>
 * <li>{@code updateCameraAndRender(partial)}: runs once per frame around the whole modern frame ({@link #frame}); the shim's own method is the "super" call and
 * yields into the modern frame, so everything the override sets up before {@code super} (the eye height of the player, field of view...) holds while it is
 * drawn and what it undoes after is undone after;</li>
 * <li>{@code renderRainSnow(partial)}: runs where the modern game draws rain and snow; its {@code super} call is that weather ({@link #rain});</li>
 * <li>{@code getMouseOver(partial)}: runs where the modern game looks for what the crosshair is on; its {@code super} call is that search ({@link #pick});</li>
 * <li>{@code getBlockReachDistance()}: the client reach of the player ({@link #blockReach});</li>
 * <li>the eye height ({@code yOffset} over 1.62) and {@code thirdPersonDistance} the override left in the legacy objects shift and move the camera
 * ({@link #cameraRaise}, {@link #thirdPersonDistance}).</li>
 * </ul>
 * Without a subclass of those classes nothing here does anything.
 */
public final class LegacyRendererOverrides {
    private static volatile Boolean legacyPresent;
    private static int failures;
    private static final ThreadLocal<Runnable> CONTINUATION = new ThreadLocal<>();
    private static Runnable modernRain;
    private static int rainFailures;
    private static final ThreadLocal<Boolean> IN_REACH = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> IN_PICK = new ThreadLocal<>();

    private LegacyRendererOverrides() {}

    private static boolean present() {
        Boolean p = legacyPresent;
        if (p == null) {
            boolean any = false;
            for (var mod : LegacyMods.all()) any |= "1.7.10".equals(LegacyMods.family(mod.version));
            legacyPresent = p = any;
        }
        return p;
    }

    private static legacyconnector.v1_7_10.net.minecraft.client.Minecraft legacyMc() {
        return legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
    }

    /** The renderer a mod put in the place of the game's, or null. */
    public static Object replacedRenderer() {
        return overriddenRenderer();
    }

    /** Whether the renderer object is a mod's subclass (it replaced the game's). */
    private static EntityRenderer overriddenRenderer() {
        if (!present()) return null;
        var mc = legacyMc();
        var renderer = mc == null ? null : mc.entityRenderer;
        return renderer != null && renderer.getClass() != EntityRenderer.class ? renderer : null;
    }

    /**
     * One frame of the modern game, wrapped by a mod's {@code updateCameraAndRender} override. Returns false when there is none (the caller then draws the
     * frame itself); true when the frame was drawn through it (once, even if the override never reached its {@code super} call).
     */
    public static boolean frame(float partialTick, Runnable modernFrame) {
        var renderer = overriddenRenderer();
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (renderer == null || mc.level == null || mc.player == null || failures > 5) return false;
        boolean[] drawn = new boolean[1];
        Runnable once = () -> {
            if (drawn[0]) return;
            drawn[0] = true;
            modernFrame.run();
        };
        CONTINUATION.set(once);
        try {
            renderer.updateCameraAndRender(partialTick);
        } catch (RuntimeException | LinkageError e) {
            if (failures++ < 3) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Render").warn("A mod's EntityRenderer.updateCameraAndRender failed", e);
        } finally {
            CONTINUATION.remove();
        }
        once.run();
        return true;
    }

    /** The shim's {@code EntityRenderer.updateCameraAndRender}: the modern frame, when a mod's override is running. */
    public static void yieldToModernFrame() {
        Runnable r = CONTINUATION.get();
        if (r != null) r.run();
    }

    private static final ClassValue<Boolean> DRAWS_RAIN = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return overridesRain(type);
        }
    };

    /** Whether a class between this one and the game's renderer has a {@code renderRainSnow} of its own. */
    static boolean overridesRain(Class<?> type) {
        var found = org.kylebeep.legacyconnector.util.OwnMethods.find(type, "renderRainSnow", java.lang.invoke.MethodType.methodType(void.class, float.class));
        return found != null && found.declaredBy() != EntityRenderer.class;
    }

    /**
     * The rain and snow of one frame through a mod's {@code renderRainSnow} override; {@code modern} draws the modern weather and runs where the override calls
     * {@code super} (not at all when it does not: a mod with rain of its own). False when there is no such override (the caller draws the weather itself). Called on
     * the render thread, from {@code LevelRenderer.renderSnowAndRain}.
     */
    public static boolean rain(float partialTick, Runnable modern) {
        var renderer = overriddenRenderer();
        if (renderer == null || rainFailures > 5 || modernRain != null || !DRAWS_RAIN.get(renderer.getClass())) return false;
        var mc = net.minecraft.client.Minecraft.getInstance();
        var buffers = mc.renderBuffers().bufferSource();
        boolean[] drawn = new boolean[1];
        modernRain = () -> {
            if (drawn[0]) return;
            drawn[0] = true;
            RenderContext.flushPending(); // what the override drew before super lies under the modern weather
            buffers.endBatch();
            modern.run();
        };
        boolean failed = false;
        // the game's own matrix holds the camera's turn here
        var pose = LegacyDimensionEffects.handlerPose(new org.joml.Matrix4f(), RenderEvents1710.legacyOrigin(partialTick), mc.gameRenderer.getMainCamera().getPosition());
        RenderContext.beginWorld(pose, buffers, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT,
                net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, RenderContext.KIND_WORLD);
        try {
            renderer.mcc$renderRainSnow(partialTick);
        } catch (RuntimeException | LinkageError e) {
            failed = true;
            if (rainFailures++ < 3) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Render").warn("A mod's EntityRenderer.renderRainSnow failed", e);
        } finally {
            modernRain = null;
            RenderContext.end();
            buffers.endBatch();
        }
        if (failed && !drawn[0]) modern.run();
        return true;
    }

    /** The shim's {@code EntityRenderer.renderRainSnow}: the modern weather, when a mod's override is running. */
    public static void yieldToModernRain() {
        Runnable r = modernRain;
        if (r != null) r.run();
    }

    /** How far a mod's {@code eyeHeight} moved the modern eye of the own player; 0 for every other entity. */
    public static float eyeChange(net.minecraft.world.entity.Entity entity) {
        if (entity == null || !present()) return 0.0F; // asked with every camera tick and frame: nothing is looked up without a mod of this version
        return entity == net.minecraft.client.Minecraft.getInstance().player
                && org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(entity) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player
                ? player.mcc$appliedEyeChange() : 0.0F;
    }

    /** {@link #eyeChange} as far as the view of {@code camera} holds it in this frame ({@link EasedEye}). */
    public static float heldEyeChange(net.minecraft.client.Camera camera, net.minecraft.world.entity.Entity entity, float partialTick) {
        float change = eyeChange(entity);
        if (!(camera instanceof EasedEye.Holder holder)) return change;
        EasedEye eased = holder.legacyconnector$easedEye();
        float held = eased.held(partialTick, change);
        return placesCamera() ? held : held - eased.lag(partialTick, change); // the lag is off the view already
    }

    /** {@link #cameraRaise(net.minecraft.world.entity.Entity, double)} over the player's own eye, which holds all of the mod's change. */
    public static double cameraRaise(net.minecraft.world.entity.Entity entity) {
        return cameraRaise(entity, eyeChange(entity));
    }

    /**
     * How far the eyes of the camera entity sit above the modern eye position, from the player's {@code yOffset} the mod set for the frame (1.62 is the
     * normal one). {@code held}: what that eye position holds of the mod's {@code eyeHeight} change.
     */
    public static double cameraRaise(net.minecraft.world.entity.Entity entity, double held) {
        if (entity != net.minecraft.client.Minecraft.getInstance().player || overriddenRenderer() == null) return 0.0;
        var legacy = org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(entity);
        // 1.7.10's orientCamera translated by yOffset - 1.62 and read the eye position as posY - that: a smaller yOffset (Legends' giants subtract their size) lifts the eyes
        if (legacy == null) return 0.0;
        double raise = 1.62F - legacy.yOffset;
        // 1.7.10's camera read posY and yOffset only, never Forge's eyeHeight field; the modern camera starts at the modern eye, which the size bridge
        // already moved for a mod's eyeHeight. A mod that sizes the player through both (eyeHeight for the game, yOffset for the camera) would lift
        // the camera twice: the change already in the modern eye is taken out again.
        return raise - held;
    }

    /** What a render tick handler changed of the own player's eye height for this frame, which the modern camera's smoothed eye does not know. */
    public static double frameEye(net.minecraft.world.entity.Entity entity) {
        return entity != null && entity == net.minecraft.client.Minecraft.getInstance().player ? org.kylebeep.legacyconnector.v1_7_10.bridge.EventBridge1710.frameEye() : 0.0;
    }

    /** How far the camera stands above the modern eye in this frame: the mod's renderer and its render tick together. */
    public static double eyeRaise(net.minecraft.world.entity.Entity entity) {
        return cameraRaise(entity) + frameEye(entity);
    }

    /** Whether a mod's own renderer places the camera now. */
    public static boolean placesCamera() {
        return overriddenRenderer() != null;
    }

    /** {@link #eyeRaise(net.minecraft.world.entity.Entity)} above the eye {@code camera} follows softly. */
    public static double eyeRaise(net.minecraft.client.Camera camera, net.minecraft.world.entity.Entity entity, float partialTick) {
        if (camera instanceof EasedEye.Holder holder && !placesCamera()) {
            return entity != null && entity == net.minecraft.client.Minecraft.getInstance().player
                    ? frameEye(entity) - holder.legacyconnector$easedEye().lag(partialTick, eyeChange(entity)) : frameEye(entity);
        }
        return cameraRaise(entity, heldEyeChange(camera, entity, partialTick)) + frameEye(entity);
    }

    /**
     * The block (and its position) that fills the screen when the eye is inside it ({@code ScreenEffectRenderer.getOverlayBlock}), sampled at the camera the mod lifted by
     * {@code raise} instead of at the player's own eye: eight points around the camera, 0.1 apart vertically (1.7.10's {@code isEntityInsideOpaqueBlock}).
     */
    public static org.apache.commons.lang3.tuple.Pair<net.minecraft.world.level.block.state.BlockState, net.minecraft.core.BlockPos> overlayBlock(net.minecraft.world.entity.player.Player player, double raise) {
        var level = player.level();
        var pos = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int i = 0; i < 8; i++) {
            double x = player.getX() + ((i >> 0) % 2 - 0.5F) * player.getBbWidth() * 0.8F;
            double y = player.getEyeY() + raise + ((i >> 1) % 2 - 0.5F) * 0.1F;
            double z = player.getZ() + ((i >> 2) % 2 - 0.5F) * player.getBbWidth() * 0.8F;
            pos.set(x, y, z);
            var state = level.getBlockState(pos);
            if (state.getRenderShape() != net.minecraft.world.level.block.RenderShape.INVISIBLE && state.isViewBlocking(level, pos)) return org.apache.commons.lang3.tuple.Pair.of(state, pos.immutable());
        }
        return null;
    }

    /** The distance of the third person camera the mod set ({@code EntityRenderer.thirdPersonDistance}), or the normal 4. */
    public static float thirdPersonDistance(float normal) {
        var renderer = overriddenRenderer();
        if (renderer != null) return resolveThirdPersonDistance(normal, renderer.thirdPersonDistance, true);
        if (!present()) return normal;
        var mc = legacyMc();
        var er = mc == null ? null : mc.entityRenderer;
        return er == null ? normal : resolveThirdPersonDistance(normal, er.thirdPersonDistance, false);
    }

    /**
     * {@link #thirdPersonDistance(float)} in a frame: on the way from the distance of the last tick ({@code thirdPersonDistanceTemp}) to the one set since, as
     * {@code orientCamera} had it. A mod that moved the distance a step a tick otherwise moved the view in jerks.
     */
    public static float thirdPersonDistance(float normal, float partialTick) {
        float now = thirdPersonDistance(normal);
        var mc = present() ? legacyMc() : null;
        var renderer = mc == null ? null : mc.entityRenderer;
        return renderer == null ? now : betweenTicks(resolveThirdPersonDistance(normal, renderer.thirdPersonDistanceTemp, overriddenRenderer() != null), now, partialTick);
    }

    static float betweenTicks(float before, float now, float partialTick) {
        return Float.isFinite(before) ? before + (now - before) * partialTick : now;
    }

    static float resolveThirdPersonDistance(float normal, float configured, boolean overridden) {
        if (overridden) return configured > 0.0F ? configured : normal;
        return configured > 0.0F && Math.abs(configured - 4.0F) > 1e-4F ? configured : normal;
    }

    /** The client reach of a mod's {@code PlayerControllerMP} subclass, or {@code normal}. */
    public static double blockReach(double normal) {
        if (!present()) return normal;
        var mc = legacyMc();
        PlayerControllerMP controller = mc == null ? null : mc.playerController;
        if (controller == null || controller.getClass() == PlayerControllerMP.class) return normal;
        if (IN_REACH.get() != null) return normal; // the override's own super call asks the game for the plain reach
        IN_REACH.set(Boolean.TRUE);
        try {
            return controller.getBlockReachDistance();
        } catch (RuntimeException | LinkageError e) {
            if (failures++ < 3) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Render").warn("A mod's PlayerControllerMP.getBlockReachDistance failed", e);
            return normal;
        } finally {
            IN_REACH.remove();
        }
    }

    /** Whether the running {@code getMouseOver} override made the modern search or wrote a target of its own. */
    private static boolean picked;

    /** A mod wrote {@code Minecraft.objectMouseOver}. */
    public static void target(legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition value) {
        picked = true;
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc == null) return;
        var hit = modern(value);
        mc.hitResult = hit != null ? hit : nothing(mc);
    }

    /**
     * Nothing under the crosshair, as the modern game says it. A mod's own search writes null there (1.7.10 swung the arm before it looked at the
     * target, so that was harmless); the modern click stops at a null result without swinging. Mods still read null: {@link LegacyHits#of}.
     */
    private static net.minecraft.world.phys.HitResult nothing(net.minecraft.client.Minecraft mc) {
        var camera = mc.getCameraEntity();
        if (camera == null) return net.minecraft.world.phys.BlockHitResult.miss(net.minecraft.world.phys.Vec3.ZERO, net.minecraft.core.Direction.UP, net.minecraft.core.BlockPos.ZERO);
        var look = camera.getViewVector(1.0F);
        var at = camera.getEyePosition().add(look.scale(5));
        return net.minecraft.world.phys.BlockHitResult.miss(at, net.minecraft.core.Direction.getNearest(look.x, look.y, look.z).getOpposite(), net.minecraft.core.BlockPos.containing(at));
    }

    /** The modern form of a 1.7.10 target; null stays null, as nothing was under the crosshair then. */
    static net.minecraft.world.phys.HitResult modern(legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition value) {
        if (value == null) return null;
        var at = value.hitVec == null ? net.minecraft.world.phys.Vec3.ZERO : new net.minecraft.world.phys.Vec3(value.hitVec.xCoord, value.hitVec.yCoord, value.hitVec.zCoord);
        var type = value.typeOfHit;
        if (type == legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition.MovingObjectType.ENTITY)
            return value.entityHit == null || value.entityHit.mcc$entity == null ? null : new net.minecraft.world.phys.EntityHitResult(value.entityHit.mcc$entity, at);
        var pos = new net.minecraft.core.BlockPos(value.blockX, value.blockY, value.blockZ);
        var side = net.minecraft.core.Direction.from3DDataValue(Math.max(0, value.sideHit));
        return type == legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition.MovingObjectType.MISS ? net.minecraft.world.phys.BlockHitResult.miss(at, side, pos)
                : new net.minecraft.world.phys.BlockHitResult(at, side, pos, false);
    }

    /**
     * The search for what the crosshair is on, through a mod's {@code getMouseOver} override; its {@code super} call is the modern pick. False when there is none, or when
     * the override neither called {@code super} nor wrote a target (the caller then picks itself).
     */
    public static boolean pick(float partialTick) {
        if (IN_PICK.get() != null) return false; // the override's super call
        var renderer = overriddenRenderer();
        return renderer != null && failures <= 5 && pick(renderer, partialTick);
    }

    static boolean pick(EntityRenderer renderer, float partialTick) {
        IN_PICK.set(Boolean.TRUE);
        picked = false;
        try {
            renderer.getMouseOver(partialTick);
            return picked;
        } catch (RuntimeException | LinkageError e) {
            if (failures++ < 3) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Render").warn("A mod's EntityRenderer.getMouseOver failed", e);
            return false;
        } finally {
            IN_PICK.remove();
        }
    }

    /** The modern pick for the shim's {@code getMouseOver}: whoever called it (a mod's override or a mod directly), the override is not entered again. */
    public static void modernPick(float partialTick) {
        Boolean before = IN_PICK.get();
        IN_PICK.set(Boolean.TRUE);
        picked = true;
        try {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc != null) mc.gameRenderer.pick(partialTick);
        } finally {
            if (before == null) IN_PICK.remove();
        }
    }
}
