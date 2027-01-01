package org.kylebeep.legacyconnector.v1_12_2.client;

import org.kylebeep.legacyconnector.client.LatePasses;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.Render;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.entity.Host1122;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;
import org.slf4j.LoggerFactory;

/**
 * Modern renderer of the 1.12.2 host entity types: runs the legacy {@link Render} the mod registered for the entity's class (through
 * {@link RenderManager}). Legacy renderers take camera-relative coordinates and translate by them, so the pose (at the entity) is moved
 * back to the camera first. The modern renderer draws the shadow (the legacy shadow size) and fire, unless the legacy one does or leaves them out; name tags are the legacy renderer's.
 */
public class LegacyEntityRenderer1122 extends EntityRenderer<Entity> implements org.kylebeep.legacyconnector.client.ReplacedLivingRenderer.Old {
    private static final ResourceLocation NONE = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    private static final Map<Class<?>, Integer> FAILURES = new ConcurrentHashMap<>();
    private static final int MAX_FAILURES = 20;
    private static final ThreadLocal<Entity> DRAWING = new ThreadLocal<>();
    /** The manager asked the renderer that runs now, and draws the shadow and the flames after it (render thread only). */
    private static boolean managerAsks;
    /** Another one in tests. */
    static java.util.function.Supplier<net.minecraft.client.renderer.entity.EntityRenderDispatcher> dispatcher = () -> Minecraft.getInstance().getEntityRenderDispatcher();

    public LegacyEntityRenderer1122(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(Entity entity) {
        return NONE;
    }

    /**
     * Sodium (and Embeddium) and Entity Culling cull entities by their bounding box against the sections they consider visible, and
     * Entity Culling also by occlusion queries. A legacy entity's box is the 1.12 collision size, often much smaller than what its
     * model draws (parasites, bosses), so with those mods installed legacy mobs were culled or half-drawn (#110). Their own
     * opt-out is the vanilla {@code noCulling} flag, which both read (Sodium's hook sits inside the frustum test that
     * {@code noCulling} skips; Entity Culling's {@code ignoresCulling} returns the flag). It skips the game's frustum test too, so
     * 1.12's is made here first ({@link EntityView1122}).
     */
    @Override
    public boolean shouldRender(Entity entity, net.minecraft.client.renderer.culling.Frustum frustum, double camX, double camY, double camZ) {
        if (entity instanceof Host1122 host) {
            var legacy = host.mcc$legacy();
            if (legacy != null && org.kylebeep.legacyconnector.v1_12_2.compat.OrbBoomPasses1122.needed(RenderManager.mcc$instance().getEntityRenderObject(legacy))) return true;
            // isInRangeToRender3d is how a 1.12 entity hides itself (an invisible light helper answers false): without the question
            // its default renderer drew a white box, in front of the camera for one kept at the player's eyes
            if (legacy != null && org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.overrides(legacy.getClass(), "isInRangeToRender3d",
                    double.class, double.class, double.class) && !legacy.isInRangeToRender3d(camX, camY, camZ)) return false;
            if (legacy != null && !inView(legacy, frustum, camX, camY, camZ)) return false;
            entity.noCulling = true;
        }
        return super.shouldRender(entity, frustum, camX, camY, camZ);
    }

    private static boolean inView(legacyconnector.v1_12_2.net.minecraft.entity.Entity legacy, net.minecraft.client.renderer.culling.Frustum frustum,
            double camX, double camY, double camZ) {
        try {
            return EntityView1122.inView(legacy, RenderManager.mcc$instance().getEntityRenderObject(legacy), frustum::isVisible, camX, camY, camZ);
        } catch (RuntimeException | LinkageError e) {
            RenderErrors1122.report("asking whether " + legacy.getClass().getName() + " is in view", e);
            return true;
        }
    }

    /** Name tags are drawn by the legacy renderer (Render.renderName). */
    @Override
    protected boolean shouldShowName(Entity entity) {
        return false;
    }

    @Override
    public void render(Entity entity, float yaw, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light) {
        var legacy = entity instanceof Host1122 h ? h.mcc$legacy() : null;
        boolean drawn = drawLegacy(legacy, entity, partialTicks, pose, buffers, light);
        leadTaken = drawn;
        try {
            org.kylebeep.legacyconnector.client.HostedNames.afterwards(names, () -> super.render(entity, yaw, partialTicks, pose, buffers, light));
        } finally {
            leadTaken = false;
        }
    }

    @Override
    public float mcc$shadowRadius(Entity entity) {
        return getShadowRadius(entity);
    }

    @Override
    public float mcc$shadowStrength() {
        return shadowStrength;
    }

    /** What the mods said to the name in the last {@link #drawLegacy}; null when no legacy renderer ran. */
    protected org.kylebeep.legacyconnector.client.HostedNames names;

    /** The legacy renderer drew the entity, and with it the lead if 1.12.2 had one ({@code RenderLiving.renderLeash}). */
    private boolean leadTaken;

    /** Whether the game leaves the lead of the entity being drawn to the legacy renderer ({@code EntityRendererOneLead1122Mixin}). */
    public boolean mcc$leadTaken() {
        return leadTaken;
    }

    /**
     * 1.12's RenderManager lit an entity with its {@code getBrightnessForRender} (full when burning): glowing entities, and ones inside a
     * wall that sample the light in front of it. The packing (sky << 20 | block << 4) is the modern one.
     */
    private static int ownLight(legacyconnector.v1_12_2.net.minecraft.entity.Entity legacy, int light) {
        Integer own = org.kylebeep.legacyconnector.v1_12_2.entity.HostForwards1122.brightness(legacy);
        return own == null ? light : own;
    }

    /**
     * 1.12 drew entities in two passes, the solid one (0) and, for those whose shouldRenderInPass(1) asked for it, the translucent one, and renderers ask
     * MinecraftForgeClient.getRenderPass() which one it is: one draws its body in pass 0 and its glow in pass 1, a boat its water mask in pass 0 of
     * renderMultipass, which RenderGlobal.renderEntities ran inside the same passes. While the kept passes are drawn ({@link LatePasses#running}) only
     * pass 1 is; {@code defer} leaves it out for them. True when it was left out.
     */
    static boolean inEachPass(legacyconnector.v1_12_2.net.minecraft.entity.Entity legacy, boolean defer, java.util.function.IntConsumer draw) {
        boolean later = false;
        try {
            for (int pass = LatePasses.running() ? 1 : 0; pass < 2; pass++) {
                boolean inPass;
                try {
                    inPass = legacy.shouldRenderInPass(pass);
                } catch (RuntimeException | LinkageError e) {
                    inPass = pass == 0;
                }
                if (!inPass) continue;
                if (pass == 1 && defer) {
                    later = true;
                    continue;
                }
                legacyconnector.v1_12_2.net.minecraftforge.client.ForgeHooksClient.setRenderPass(pass);
                draw.accept(pass);
            }
        } finally {
            legacyconnector.v1_12_2.net.minecraftforge.client.ForgeHooksClient.setRenderPass(-1);
        }
        return later;
    }

    /** {@code renderMultipass} in the passes that are drawn now: a pass 1 put off ({@code defer}) comes with the kept passes, as the entity's own does. */
    static void multipass(Render<legacyconnector.v1_12_2.net.minecraft.entity.Entity> renderer, legacyconnector.v1_12_2.net.minecraft.entity.Entity legacy, boolean defer,
            double x, double y, double z, float yaw, float partialTicks) {
        inEachPass(legacy, defer, pass -> {
            if (pass > 0) legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.mcc$reset();
            if (LatePasses.running()) LatePasses.state(true);
            renderer.renderMultipass(legacy, x, y, z, yaw, partialTicks);
        });
    }

    /** The shadow the game draws under the entity is the legacy renderer's, in its size and its darkness. */
    final void takeShadow(Render<?> renderer, legacyconnector.v1_12_2.net.minecraft.entity.Entity legacy) {
        this.shadowRadius = renderer.mcc$shadowSize(legacy);
        this.shadowStrength = renderer.mcc$shadowOpaque();
    }

    /** Runs the legacy renderer of {@code legacy} (the view of {@code entity}); false when there is none or it failed (or is disabled). */
    protected boolean drawLegacy(legacyconnector.v1_12_2.net.minecraft.entity.Entity legacy, Entity entity, float partialTicks, PoseStack pose,
            MultiBufferSource given, int light) {
        boolean drawn = false;
        names = null;
        MultiBufferSource buffers = OutlinePass1122.picture(given);
        if (legacy != null) {
            RenderManager manager = RenderManager.mcc$instance();
            Render<legacyconnector.v1_12_2.net.minecraft.entity.Entity> renderer = manager.getEntityRenderObject(legacy);
            if (renderer != null && FAILURES.getOrDefault(renderer.getClass(), 0) < MAX_FAILURES) {
                takeShadow(renderer, legacy);
                light = ownLight(legacy, light);
                Vec3 origin = WorldFrame1122.origin(partialTicks); // not the camera: see WorldFrame1122
                updateView(manager, partialTicks);
                double x = Mth.lerp(partialTicks, entity.xOld, entity.getX()) - origin.x;
                double y = Mth.lerp(partialTicks, entity.yOld, entity.getY()) - origin.y;
                double z = Mth.lerp(partialTicks, entity.zOld, entity.getZ()) - origin.z;
                // 1.12 tinted a hurt entity only in RenderLivingBase, between setBrightness and unsetBrightness, by the entity that renderer draws
                int overlay = OverlayTexture.NO_OVERLAY;
                boolean later = false, defer = LatePasses.defers(buffers);
                int ownLight = light;
                RenderContext.beginWorld(pose, buffers, light, overlay, RenderContext.KIND_WORLD, org.kylebeep.legacyconnector.v1_12_2.compat.OrbBoomPasses1122.needed(renderer));
                RenderContext.startCulled(); // a living entity's renderer switches it off
                var asked = org.kylebeep.legacyconnector.client.HostedNames.of(entity, this, pose, buffers, light, partialTicks);
                var outerNames = asked.open();
                boolean outerAsks = managerAsks(false);
                pose.pushPose();
                try {
                    legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.mcc$reset();
                    pose.translate(-x, -y, -z);
                    renderer.setRenderOutlines(false);
                    float entityYaw = Mth.lerp(partialTicks, entity.yRotO, entity.getYRot());
                    later = inEachPass(legacy, defer, pass -> {
                        if (pass > 0) legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.mcc$reset();
                        if (LatePasses.running()) LatePasses.state(true);
                        renderer.doRender(legacy, x, y, z, entityYaw, partialTicks);
                    });
                    takeShadow(renderer, legacy); // again: 1.12 drew it afterwards, and a slime's renderer sets it for each one it draws
                    FAILURES.remove(renderer.getClass());
                    drawn = true;
                } catch (RuntimeException | LinkageError e) {
                    RenderContext.failed();
                    int n = FAILURES.merge(renderer.getClass(), 1, Integer::sum);
                    RenderErrors1122.report("running the entity renderer " + renderer.getClass().getName(), e);
                    if (n == MAX_FAILURES) LoggerFactory.getLogger("LegacyConnector/Render1122").error("Legacy entity renderer {} keeps failing and is disabled", renderer.getClass().getName());
                } finally {
                    managerAsks(outerAsks);
                    org.kylebeep.legacyconnector.client.HostedNames.close(outerNames);
                    names = asked;
                    legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.mcc$reset();
                    pose.popPose();
                    RenderContext.end();
                }
                if (later) LatePasses.add(entity, pose, (p, b) -> org.kylebeep.legacyconnector.client.HostedNames.again(asked, () -> drawLegacy(legacy, entity, partialTicks, p, b, ownLight)));
                if (drawn && given instanceof net.minecraft.client.renderer.OutlineBufferSource outline) {
                    outlined(outline, manager, renderer, legacy, entity, partialTicks, pose, light, x, y, z);
                }
                if (drawn && renderer.isMultipass()) {
                    int passLight = light;
                    boolean putOff = later;
                    if (LatePasses.running()) secondPass(renderer, legacy, entity, partialTicks, pose, buffers, passLight, overlay, false);
                    else org.kylebeep.legacyconnector.client.SecondPasses.add(entity, pose,
                            (p, b) -> secondPass(renderer, legacy, entity, partialTicks, p, b, passLight, overlay, putOff));
                }
            }
        }
        return drawn;
    }

    /** A glowing entity once more, for its outline ({@link OutlinePass1122}): one call of its renderer, in the first pass and without fog, as RenderGlobal made it. */
    private static void outlined(net.minecraft.client.renderer.OutlineBufferSource outline, RenderManager manager, Render<legacyconnector.v1_12_2.net.minecraft.entity.Entity> renderer,
            legacyconnector.v1_12_2.net.minecraft.entity.Entity legacy, Entity entity, float partialTicks, PoseStack pose, int light, double x, double y, double z) {
        OutlinePass1122.draw(outline, entity.getTeamColor(), manager, renderer, shape -> {
            RenderContext.beginWorld(pose, shape, light, OverlayTexture.NO_OVERLAY);
            RenderContext.startCulled();
            RenderContext.setFog(false);
            boolean outerAsks = managerAsks(false);
            pose.pushPose();
            try {
                legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.mcc$reset();
                pose.translate(-x, -y, -z);
                legacyconnector.v1_12_2.net.minecraftforge.client.ForgeHooksClient.setRenderPass(0);
                renderer.doRender(legacy, x, y, z, Mth.lerp(partialTicks, entity.yRotO, entity.getYRot()), partialTicks);
            } catch (RuntimeException | LinkageError e) {
                RenderContext.failed();
                RenderErrors1122.report("drawing the outline with the entity renderer " + renderer.getClass().getName(), e);
            } finally {
                legacyconnector.v1_12_2.net.minecraftforge.client.ForgeHooksClient.setRenderPass(-1);
                managerAsks(outerAsks);
                legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.mcc$reset();
                pose.popPose();
                RenderContext.end();
            }
        });
    }

    @Override
    public boolean mcc$shadowAndFire(Entity entity, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light) {
        var legacy = entity instanceof Host1122 h ? h.mcc$legacy() : null;
        RenderManager manager = RenderManager.mcc$instance();
        Render<legacyconnector.v1_12_2.net.minecraft.entity.Entity> renderer = legacy == null ? null : manager.getEntityRenderObject(legacy);
        if (renderer == null || !Render.mcc$ownShadowAndFire(renderer) || FAILURES.getOrDefault(renderer.getClass(), 0) >= MAX_FAILURES) return true;
        Vec3 origin = WorldFrame1122.origin(partialTicks); // not the camera: see WorldFrame1122
        updateView(manager, partialTicks);
        double x = Mth.lerp(partialTicks, entity.xOld, entity.getX()) - origin.x;
        double y = Mth.lerp(partialTicks, entity.yOld, entity.getY()) - origin.y;
        double z = Mth.lerp(partialTicks, entity.zOld, entity.getZ()) - origin.z;
        RenderContext.beginWorld(pose, buffers, ownLight(legacy, light), OverlayTexture.NO_OVERLAY);
        RenderContext.startCulled();
        pose.pushPose();
        try {
            legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.mcc$reset();
            pose.translate(-x, -y, -z);
            return Render.mcc$shadowAndFire(renderer, legacy, x, y, z, Mth.lerp(partialTicks, entity.yRotO, entity.getYRot()), partialTicks);
        } catch (RuntimeException | LinkageError e) {
            RenderContext.failed();
            RenderErrors1122.report("drawing the shadow and flames of the entity renderer " + renderer.getClass().getName(), e);
            return true;
        } finally {
            legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.mcc$reset();
            pose.popPose();
            RenderContext.end();
        }
    }

    /** {@code renderMultipass}, where 1.12's boats keep the water out and other mods draw see-through parts. */
    private static void secondPass(Render<legacyconnector.v1_12_2.net.minecraft.entity.Entity> renderer, legacyconnector.v1_12_2.net.minecraft.entity.Entity legacy, Entity entity,
            float partialTicks, PoseStack pose, MultiBufferSource buffers, int light, int overlay, boolean defer) {
        Vec3 origin = WorldFrame1122.origin(partialTicks); // not the camera: see WorldFrame1122
        double x = Mth.lerp(partialTicks, entity.xOld, entity.getX()) - origin.x;
        double y = Mth.lerp(partialTicks, entity.yOld, entity.getY()) - origin.y;
        double z = Mth.lerp(partialTicks, entity.zOld, entity.getZ()) - origin.z;
        // the exact depth state: a pass that writes depth alone (colorMask off) is flushed with it
        RenderContext.beginWorld(pose, buffers, light, overlay, RenderContext.KIND_WORLD, true);
        RenderContext.startCulled();
        pose.pushPose();
        try {
            legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.mcc$reset();
            pose.translate(-x, -y, -z);
            multipass(renderer, legacy, defer, x, y, z, Mth.lerp(partialTicks, entity.yRotO, entity.getYRot()), partialTicks);
        } catch (RuntimeException | LinkageError e) {
            RenderContext.failed();
            RenderErrors1122.report("running the second pass of the entity renderer " + renderer.getClass().getName(), e);
        } finally {
            legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.mcc$reset();
            pose.popPose();
            RenderContext.end();
        }
    }

    /**
     * playerViewX for a camera's pitch. The camera seen from the front has both its angles turned already (Camera.setup). 1.12's yaw was turned as well,
     * its pitch was still the player's: the code that draws a name tag turns that itself for the front view.
     */
    static float viewPitch(float cameraPitch, boolean front) {
        return front ? -cameraPitch : cameraPitch;
    }

    /** RenderManager's view of the frame (1.12 cached it in cacheActiveRenderInfo): origin, angles, viewer, pointed entity, world. */
    public static void updateView(RenderManager manager, float partialTicks) {
        var mc = Minecraft.getInstance();
        var camera = mc.gameRenderer.getMainCamera();
        manager.playerViewY = camera.getYRot();
        manager.playerViewX = viewPitch(camera.getXRot(), mc.options.getCameraType() == net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
        WorldFrame1122.tell(manager, WorldFrame1122.origin(camera, partialTicks));
        if (mc.level != null && (manager.world == null || manager.world.mcc$level() != mc.level)) manager.world = WorldBridge1122.wrap(mc.level);
        manager.renderViewEntity = camera.getEntity() == null ? null : EntityBridge1122.wrap(camera.getEntity());
        manager.pointedEntity = mc.crosshairPickEntity == null ? null : EntityBridge1122.wrap(mc.crosshairPickEntity);
        if (manager.options == null) {
            manager.options = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.mcc$get$gameSettings(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft());
        }
    }

    /** Whether the modern renderer was asked for this very entity ({@link #drawModern}); a mod's renderer that wraps it then has its turn behind it. */
    protected static boolean drawingModern(Entity modern) {
        return DRAWING.get() == modern;
    }

    /** {@code RenderManager.renderEntity} runs a renderer (true) or a renderer runs without it (false); the answer from before goes back afterwards. */
    public static boolean managerAsks(boolean now) {
        boolean before = managerAsks;
        managerAsks = now;
        return before;
    }

    /**
     * Draws a modern entity with its modern renderer at (x, y, z) of the legacy matrix (a vanilla entity, or an item a mod draws as an
     * EntityItem), with the light and buffers of the render context. {@code doRender} drew the entity alone: its shadow and flames come with it only
     * where the manager asked, which drew them behind it, and only once.
     */
    public static void drawModern(Entity modern, double x, double y, double z, float yaw, float partialTicks) {
        PoseStack pose = RenderContext.pose();
        MultiBufferSource buffers = RenderContext.buffers();
        if (pose == null || buffers == null || modern == null) return;
        // An entity whose modern renderer is this legacy renderer (a host drawn as its own "EntityItem", e.g. CodeChickenLib's
        // WrappedEntityItemRenderer) would re-enter doRender without end: StackOverflowError, then a client crash in the crash handler.
        Entity outer = DRAWING.get();
        if (outer == modern) return;
        DRAWING.set(modern);
        try {
            if (managerAsks(false)) dispatcher.get().render(modern, x, y, z, yaw, partialTicks, pose, buffers, RenderContext.vertexLight());
            else drawAlone(modern, x, y, z, yaw, partialTicks, pose, buffers);
        } catch (RuntimeException | LinkageError | StackOverflowError e) {
            RenderErrors1122.report("drawing the modern entity " + modern.getType(), e);
        } finally {
            if (outer == null) DRAWING.remove();
            else DRAWING.set(outer);
        }
    }

    private static void drawAlone(Entity modern, double x, double y, double z, float yaw, float partialTicks, PoseStack pose, MultiBufferSource buffers) {
        var renderer = dispatcher.get().getRenderer(modern);
        Vec3 moved = renderer.getRenderOffset(modern, partialTicks);
        pose.pushPose();
        try {
            pose.translate(x + moved.x, y + moved.y, z + moved.z);
            renderer.render(modern, yaw, partialTicks, pose, buffers, RenderContext.vertexLight());
        } finally {
            pose.popPose();
        }
    }
}
