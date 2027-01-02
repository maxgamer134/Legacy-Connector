package org.kylebeep.legacyconnector.v1_7_10.client;

import org.kylebeep.legacyconnector.client.LatePasses;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.Render;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderManager;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost;
import org.slf4j.LoggerFactory;

/**
 * Renderer of legacy mod entities: runs the legacy {@code Render} registered for the entity's class. Legacy
 * renderers get camera-relative coordinates and translate by them themselves, so the pose (already at the entity)
 * is pre-translated by the inverse. Name tags, shadows and flames are drawn by the modern renderer,
 * unless the legacy one draws them or leaves them out.
 */
public class LegacyEntityRenderer extends EntityRenderer<Entity> implements org.kylebeep.legacyconnector.client.ReplacedLivingRenderer.Old {
    private static final ResourceLocation NONE = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    private static final java.util.Map<Class<?>, Integer> FAILURES = new ConcurrentHashMap<>();
    private static final int MAX_FAILURES = 20;
    /** All failures per renderer class, only for logging (a renderer that works for some entities must not log every frame). */
    private static final java.util.Map<Class<?>, Integer> TOTAL = new java.util.concurrent.ConcurrentHashMap<>();

    /** Diagnostics: draws logged per renderer class (the first few show what each legacy renderer actually emitted) and entity classes without a renderer. */
    private static final java.util.Map<Class<?>, Integer> LOGGED = new ConcurrentHashMap<>();
    private static final java.util.Set<Class<?>> NO_RENDERER = ConcurrentHashMap.newKeySet();
    private static final int MAX_DRAW_LOGS = 3;

    public LegacyEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(Entity entity) {
        return NONE;
    }

    /** Whether the entity class answers {@code isInRangeToRender3d} itself. */
    private static final ClassValue<Boolean> OWN_RANGE = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> c) {
            for (Class<?> k = c; k != null && k != legacyconnector.v1_7_10.net.minecraft.entity.Entity.class; k = k.getSuperclass()) {
                try {
                    k.getDeclaredMethod("isInRangeToRender3d", double.class, double.class, double.class);
                    return true;
                } catch (NoSuchMethodException e) {
                    // look further up
                } catch (RuntimeException | LinkageError e) {
                    return false;
                }
            }
            return false;
        }
    };

    /** {@code isInRangeToRender3d} is how a legacy entity hides itself (invisible helper entities answer false). */
    @Override
    public boolean shouldRender(Entity entity, net.minecraft.client.renderer.culling.Frustum frustum, double camX, double camY, double camZ) {
        var legacy = legacy(entity);
        if (legacy != null && OWN_RANGE.get(legacy.getClass()) && !legacy.isInRangeToRender3d(camX, camY, camZ)) return false;
        return super.shouldRender(entity, frustum, camX, camY, camZ);
    }

    /** The 1.7.10 entity that is drawn for this one, or null. */
    protected legacyconnector.v1_7_10.net.minecraft.entity.Entity legacy(Entity entity) {
        return entity instanceof LegacyHost h ? h.mcc$legacy() : null;
    }

    /** Runs the 1.7.10 renderer. */
    protected void draw(Entity entity, Runnable doRender) {
        doRender.run();
    }

    /** Whether the renderer kept failing and is not asked again. */
    static boolean disabled(Render renderer) {
        return FAILURES.getOrDefault(renderer.getClass(), 0) >= MAX_FAILURES;
    }

    private static final java.util.Set<Class<?>> SIZE_FAILED = ConcurrentHashMap.newKeySet();

    private static float legacyShadowRadius(float size, legacyconnector.v1_7_10.net.minecraft.entity.Entity legacy) {
        if (size <= 0.0F || !(legacy instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving living) || SIZE_FAILED.contains(legacy.getClass())) return size;
        try {
            float scaled = size * living.getRenderSizeModifier();
            if (living.isChild()) scaled *= 0.5F;
            return Float.isFinite(scaled) && scaled >= 0.0F ? scaled : size;
        } catch (RuntimeException | LinkageError e) {
            if (SIZE_FAILED.add(legacy.getClass())) {
                LoggerFactory.getLogger("LegacyConnector/Render").warn("The shadow size of {} could not be read: {}", legacy.getClass().getName(), e.toString());
            }
            return size;
        }
    }

    /** 1.7.10 Render.renderShadow: shadowSize, times an EntityLiving's getRenderSizeModifier(), halved for a child; shadowOpaque. */
    private void takeShadow(Render renderer, legacyconnector.v1_7_10.net.minecraft.entity.Entity legacy) {
        this.shadowRadius = legacyShadowRadius(renderer.mcc$shadowSize(), legacy);
        this.shadowStrength = renderer.mcc$shadowOpaque();
    }

    @Override
    public void render(Entity entity, float yaw, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light) {
        boolean ownTag = false, ownLead = false;
        boolean[] later = {false};
        org.kylebeep.legacyconnector.client.HostedNames names = null;
        var legacy = legacy(entity);
        Render renderer = legacy == null ? null : RenderManager.instance.mcc$drawing(legacy);
        if (renderer instanceof legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderModernEntity) renderer = null;
        if (renderer == null && legacy != null && NO_RENDERER.add(legacy.getClass())) {
            LoggerFactory.getLogger("LegacyConnector/Render").info("{} (legacy entity {}) has no legacy renderer registered: nothing is drawn for it", entity.getType(), legacy.getClass().getName());
        }
        if (renderer != null && !disabled(renderer)) {
            takeShadow(renderer, legacy);
            Vec3 origin = RenderEvents1710.legacyOrigin(partialTicks); // in third person not the camera
            updateRenderManager(origin, entity);
            double x = Mth.lerp(partialTicks, entity.xOld, entity.getX()) - origin.x;
            // the legacy posY (mid-height for carts: 1.7.10 renderers draw the cart around it)
            double yShift = legacy.mcc$yShift();
            double yFeet = Mth.lerp(partialTicks, entity.yOld, entity.getY()) - origin.y;
            double y = yFeet + yShift;
            double z = Mth.lerp(partialTicks, entity.zOld, entity.getZ()) - origin.z;
            // 1.7.10 flashed red only in RendererLivingEntity, the model and its passes of the entity it draws (RenderContext.beginTint); a living entity
            // drawn by its own Render (an additive glow sprite) never flashed
            int overlay = OverlayTexture.NO_OVERLAY;
            Integer own = org.kylebeep.legacyconnector.v1_7_10.entity.HostForwards1710.brightness(legacy, partialTicks);
            RenderContext.beginWorld(pose, buffers, own == null ? light : own, overlay);
            RenderContext.startCulled(); // a living entity's renderer switches it off
            names = org.kylebeep.legacyconnector.client.HostedNames.of(entity, this, pose, buffers, light, partialTicks);
            pose.pushPose();
            // 1.7.10 drew entities inside RenderGlobal.renderEntities' passes: MinecraftForgeClient.getRenderPass() answered 0, or 1 (inPasses)
            int previousPass = legacyconnector.v1_7_10.net.minecraftforge.client.ForgeHooksClient.mcc$swapRenderPass(0);
            var outerNames = names.open();
            double[] shift = legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator.mcc$shift();
            try {
                // the pose is at the entity's feet (modern y), not at the legacy posY: undoing only the feet position lets the
                // renderer's own translate(x, y, z) put the model at the legacy posY (feet + yShift). Undoing the shifted y too drew
                // every entity with a posY shift (carts: mid-height, 0.65 for Traincraft's stock) yShift too low, wheels in the ground.
                pose.translate(-x, -yFeet, -z);
                long quadsBefore = RenderContext.quadCount(), drawsBefore = RenderContext.drawCount();
                float legacyYaw = oldYaw(legacy, entity, partialTicks);
                // a coremod hook may stand in for this call (RenderManager.renderEntityWithPosYaw's renderer call)
                if (!org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesRender.ENTITY_RENDER.listed()
                        || !org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesRender.legacyEntity(renderer, legacy, x, y, z, legacyYaw, partialTicks)) {
                    Render drawing = renderer;
                    ownTag = Render.mcc$drawsOwnTag(legacy, () -> later[0] = inPasses(legacy, LatePasses.defers(buffers),
                            () -> draw(entity, () -> drawing.doRender(legacy, x, y, z, legacyYaw, partialTicks))));
                    ownLead = Render.mcc$takeOwnLead();
                }
                takeShadow(renderer, legacy); // again: 1.7.10 drew it afterwards, and a renderer may set it while it draws
                if (org.kylebeep.legacyconnector.core.degraded.RenderAudit.sampling(renderer.getClass())) org.kylebeep.legacyconnector.core.degraded.RenderAudit.sampled("entity", renderer.getClass(), RenderContext.quadCount() - quadsBefore, RenderContext.drawCount() - drawsBefore, RenderContext.texture());
                int logged = LOGGED.merge(renderer.getClass(), 1, Integer::sum);
                if (logged <= MAX_DRAW_LOGS) {
                    LoggerFactory.getLogger("LegacyConnector/Render").info("Legacy renderer {} drew {} ({}) at {}, {}, {} relative to the camera: {} quads/lines emitted, texture {}",
                            renderer.getClass().getName(), legacy.getClass().getName(), entity.getType(), (int) x, (int) y, (int) z,
                            RenderContext.quadCount() - quadsBefore, RenderContext.texture());
                }
                if (FAILURES.containsKey(renderer.getClass())) FAILURES.remove(renderer.getClass());
            } catch (RuntimeException | LinkageError e) {
                legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator.mcc$takeBack(shift);
                int n = FAILURES.merge(renderer.getClass(), 1, Integer::sum);
                int total = TOTAL.merge(renderer.getClass(), 1, Integer::sum);
                boolean power = total == 1 || total == 10 || total == 100 || total == 1000 || total == 10000 || total == 100000;
                if (power || n == MAX_FAILURES) {
                    LoggerFactory.getLogger("LegacyConnector/Render").error("Legacy entity renderer {} failed ({} times so far{}){}", renderer.getClass().getName(), total,
                            total > 1 ? ", later failures are not logged" : "", n >= MAX_FAILURES ? "; it keeps failing and is disabled" : "", total == 1 ? e : null);
                }
            } finally {
                org.kylebeep.legacyconnector.client.HostedNames.close(outerNames);
                legacyconnector.v1_7_10.net.minecraftforge.client.ForgeHooksClient.mcc$set$renderPass(previousPass);
                pose.popPose();
                RenderContext.end();
            }
        } else if (renderer != null && NO_RENDERER.add(renderer.getClass())) {
            LoggerFactory.getLogger("LegacyConnector/Render").warn("Legacy entity renderer {} is disabled after repeated failures", renderer.getClass().getName());
        }
        var asked = names;
        if (later[0]) LatePasses.add(entity, pose, (p, b) -> org.kylebeep.legacyconnector.client.HostedNames.again(asked, () -> render(entity, yaw, partialTicks, p, b, light)));
        if (LatePasses.running()) return; // the name tag and the lead were drawn with the first pass
        // a mod's own lead takes the place of the game's (and nothing is left to do: the name was the renderer's too)
        if (ownLead && ownTag && entity instanceof net.minecraft.world.entity.Leashable held && held.getLeashHolder() != null) {
            names.ask(); // unless the name step did
            return;
        }
        tagTaken = ownTag || asked != null && asked.asked();
        try {
            org.kylebeep.legacyconnector.client.HostedNames.afterwards(asked, () -> super.render(entity, yaw, partialTicks, pose, buffers, light));
        } finally {
            tagTaken = false;
        }
    }

    /** The yaw a mod's renderer is given: the {@code rotationYaw} it reads of the entity itself (a boat's bow was at its side). */
    static float oldYaw(legacyconnector.v1_7_10.net.minecraft.entity.Entity legacy, Entity entity, float partialTicks) {
        return legacy.mcc$oldYaw(Mth.lerp(partialTicks, entity.yRotO, entity.getYRot()));
    }

    @Override
    public boolean mcc$shadowAndFire(Entity entity, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light) {
        var legacy = legacy(entity);
        Render renderer = legacy == null ? null : RenderManager.instance.mcc$drawing(legacy);
        if (renderer == null || renderer instanceof legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderModernEntity
                || !Render.mcc$ownShadowAndFire(renderer) || disabled(renderer)) return true;
        Vec3 origin = RenderEvents1710.legacyOrigin(partialTicks);
        updateRenderManager(origin, entity);
        double x = Mth.lerp(partialTicks, entity.xOld, entity.getX()) - origin.x;
        double yFeet = Mth.lerp(partialTicks, entity.yOld, entity.getY()) - origin.y;
        double z = Mth.lerp(partialTicks, entity.zOld, entity.getZ()) - origin.z;
        Integer own = org.kylebeep.legacyconnector.v1_7_10.entity.HostForwards1710.brightness(legacy, partialTicks);
        RenderContext.beginWorld(pose, buffers, own == null ? light : own, OverlayTexture.NO_OVERLAY);
        RenderContext.startCulled();
        pose.pushPose();
        try {
            pose.translate(-x, -yFeet, -z); // the feet: see render
            return Render.mcc$shadowAndFire(renderer, legacy, x, yFeet + legacy.mcc$yShift(), z, oldYaw(legacy, entity, partialTicks), partialTicks);
        } catch (RuntimeException | LinkageError e) {
            if (TOTAL.merge(renderer.getClass(), 1, Integer::sum) == 1) {
                LoggerFactory.getLogger("LegacyConnector/Render").error("Legacy entity renderer {} failed at the shadow and flames (logged once)", renderer.getClass().getName(), e);
            }
            return true;
        } finally {
            pose.popPose();
            RenderContext.end();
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

    /** The legacy renderer drew a label of its own over the entity being drawn. */
    private boolean tagTaken;

    @Override
    protected boolean shouldShowName(Entity entity) {
        // F1 hid every name in 1.7.10; the game's renderer of a living entity asks that, its base renderer, behind this one, does not
        return !tagTaken && Minecraft.renderNames() && super.shouldShowName(entity);
    }

    /**
     * The renderer manager's view of the frame, as 1.7.10 cached it every frame (RenderEvents1710 calls it at the start of each level
     * render): code drawing entities itself reads {@code livingPlayer}/{@code renderEngine} before it does (Morph's ModelInfo.forceRender
     * draws nothing while {@code livingPlayer} is null, which it stayed in a pack without a legacy entity renderer).
     */
    public static void updateRenderManager(Vec3 origin, Entity entity) {
        RenderManager rm = RenderManager.instance;
        var mc = Minecraft.getInstance();
        var camera = mc.gameRenderer.getMainCamera();
        rm.playerViewY = camera.getYRot();
        rm.playerViewX = camera.getXRot();
        rm.viewerPosX = origin.x;
        rm.viewerPosY = origin.y;
        rm.viewerPosZ = origin.z;
        RenderManager.renderPosX = origin.x;
        RenderManager.renderPosY = origin.y;
        RenderManager.renderPosZ = origin.z;
        rm.field_147941_i = mc.crosshairPickEntity == null ? null : EntityBridge.wrap(mc.crosshairPickEntity);
        if (mc.level != null) rm.worldObj = World.mcc$wrap(mc.level);
        if (mc.player != null && EntityBridge.wrap(mc.player) instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase p) rm.livingPlayer = p;
        // renderers read the view settings through it (Fisk's Heroes' web lines start at the hand in first person)
        if (rm.options == null) {
            var legacy = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
            rm.options = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$gameSettings(legacy);
        }
    }

    /**
     * 1.7.10 drew the entities twice a frame, solid (pass 0) and translucent (pass 1), each time those whose Forge {@code shouldRenderInPass(pass)} is true; by
     * default the first only. An aura or a lightning bolt asks for the second, a train for both and draws other parts in each, a seat for none.
     */
    static void inPasses(legacyconnector.v1_7_10.net.minecraft.entity.Entity legacy, Runnable draw) {
        inPasses(legacy, false, draw);
    }

    /** {@code defer}: pass 1 is not drawn now; true when it is wanted, for {@link LatePasses}. */
    static boolean inPasses(legacyconnector.v1_7_10.net.minecraft.entity.Entity legacy, boolean defer, Runnable draw) {
        boolean later = false;
        for (int pass = LatePasses.running() ? 1 : 0; pass < 2; pass++) {
            boolean wanted;
            try {
                wanted = legacy.shouldRenderInPass(pass);
            } catch (RuntimeException | LinkageError e) {
                wanted = pass == 0;
            }
            if (!wanted) continue;
            if (pass == 1 && defer) {
                later = true;
                continue;
            }
            legacyconnector.v1_7_10.net.minecraftforge.client.ForgeHooksClient.mcc$set$renderPass(pass);
            if (LatePasses.running()) LatePasses.state(LatePasses.fastGraphics());
            draw.run();
        }
        return later;
    }
}
