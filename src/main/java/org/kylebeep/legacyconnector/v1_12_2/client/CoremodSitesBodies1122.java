package org.kylebeep.legacyconnector.v1_12_2.client;

import com.mojang.blaze3d.vertex.PoseStack;
import legacyconnector.v1_12_2.net.minecraft.client.entity.AbstractClientPlayer;
import legacyconnector.v1_12_2.net.minecraft.client.model.ModelBiped;
import legacyconnector.v1_12_2.net.minecraft.client.model.ModelRenderer;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.Render;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderLivingBase;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderPlayer;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodAsked1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * More places of 1.12.2 coremods in what is drawn of bodies, blocks and the HUD (the first ones are in {@link CoremodSitesRender1122}): the ends of methods
 * whose starts had a place, the biped model of mobs, and the pictures of armour and wings. The legacy classes run the same hooks where a mod's own renderer
 * or model uses them ({@link Site#besideShim}). Nothing is done without such a hook.
 */
public final class CoremodSitesBodies1122 {
    private static final String MC = "net/minecraft/";
    private static final String ENTITIES = MC + "client/renderer/entity/";
    private static final String LAYERS = ENTITIES + "layers/";
    private static final String GUI = MC + "client/gui/GuiIngame.";
    private static final Class<?> RESOURCE = legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation.class;
    private static final Class<?> STACK = legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class;
    private static final Class<?> SLOT = legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.class;
    private static final Class<?> STATE = legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState.class;
    private static final Class<?> BLOCK_POS = legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class;
    private static final Class<?> RESOLUTION = legacyconnector.v1_12_2.net.minecraft.client.gui.ScaledResolution.class;

    private CoremodSitesBodies1122() {}

    private static Site site(String label, Class<?>[] offered, String... keys) {
        return CoremodSites.site(label + " (1.12.2)", offered, keys).besideShim();
    }

    private static final String SCALE = ENTITIES + "RenderLivingBase.func_188322_c(Lnet/minecraft/entity/EntityLivingBase;F)F";
    /** RenderLivingBase.prepareScale, end: the hook answers the model's scale or moves what is drawn. Values: scale, entity. */
    public static final Site SCALED = site("living model scale (end)", new Class<?>[] {float.class, EntityLivingBase.class}, SCALE + "#tail").returns(float.class);
    /** As {@link #SCALED} for hooks that answer nothing. Values: renderer, entity. */
    public static final Site SCALED_SEEN = site("living model scaled (end)", new Class<?>[] {RenderLivingBase.class, EntityLivingBase.class}, SCALE + "#tail").returns(void.class);

    private static final String PLAYER = "(Lnet/minecraft/client/entity/AbstractClientPlayer;";
    /** RenderPlayer.applyRotations, end. Values: renderer, player, partial tick. */
    public static final Site PLAYER_TURNED = site("player model rotations (end)", new Class<?>[] {RenderPlayer.class, AbstractClientPlayer.class, float.class},
            ENTITIES + "RenderPlayer.func_77043_a" + PLAYER + "FFF)V#tail");
    /** RenderPlayer.setModelVisibilities, end: the hooks change which parts are shown and how the arms are held. Values: renderer, player. */
    public static final Site PLAYER_PARTS = site("player model parts (end)", new Class<?>[] {RenderPlayer.class, AbstractClientPlayer.class},
            ENTITIES + "RenderPlayer.func_177137_d" + PLAYER + ")V#tail");
    private static final String WHITE = ")V#after:invokestatic net/minecraft/client/renderer/GlStateManager.func_179124_c(FFF)V";
    /** RenderPlayer.renderRightArm, after its colour call: the hooks set their own. Values: renderer, player. */
    public static final Site RIGHT_ARM_COLOR = site("first person right arm colour", new Class<?>[] {RenderPlayer.class, AbstractClientPlayer.class},
            ENTITIES + "RenderPlayer.func_177138_b" + PLAYER + WHITE);
    /** RenderPlayer.renderLeftArm, as {@link #RIGHT_ARM_COLOR}. */
    public static final Site LEFT_ARM_COLOR = site("first person left arm colour", new Class<?>[] {RenderPlayer.class, AbstractClientPlayer.class},
            ENTITIES + "RenderPlayer.func_177139_c" + PLAYER + WHITE);

    /** ModelBiped.render, start: the hooks move what is drawn. Values: model, entity. */
    public static final Site BIPED_START = site("biped model render (start)", new Class<?>[] {ModelBiped.class, Entity.class},
            MC + "client/model/ModelBiped.func_78088_a(Lnet/minecraft/entity/Entity;FFFFFF)V#head");

    /** RenderManager.renderEntity, start: true from a hook leaves the entity undrawn. Values: entity, x, y, z, yaw, partial tick, false (boxes are drawn apart), the manager. */
    public static final Site ENTITY_HIDDEN = site("entity not drawn",
            new Class<?>[] {Entity.class, double.class, double.class, double.class, float.class, float.class, boolean.class, RenderManager.class},
            ENTITIES + "RenderManager.func_188391_a(Lnet/minecraft/entity/Entity;DDDFFZ)V#head-cancel").returns(boolean.class);
    /** RenderManager.getEntityRenderObject, end: the hook answers the renderer. Values: renderer, entity. */
    public static final Site RENDERER = site("entity renderer", new Class<?>[] {Render.class, Entity.class},
            ENTITIES + "RenderManager.func_78713_a(Lnet/minecraft/entity/Entity;)Lnet/minecraft/client/renderer/entity/Render;#tail").returns(Render.class);

    private static final String WINGS = LAYERS + "LayerElytra.func_177141_a(Lnet/minecraft/entity/EntityLivingBase;FFFFFFF)V#after:getstatic "
            + LAYERS + "LayerElytra.field_188355_a Lnet/minecraft/util/ResourceLocation;";
    /** LayerElytra.doRenderLayer, where it takes its own picture (not a player's cape): the hook answers the picture. Values: picture, entity. */
    public static final Site WING_PICTURE = site("elytra picture", new Class<?>[] {RESOURCE, EntityLivingBase.class}, WINGS).returns(RESOURCE);

    private static final String ARMOR = LAYERS + "LayerArmorBase.func_188361_a(Lnet/minecraft/entity/EntityLivingBase;FFFFFFFLnet/minecraft/inventory/EntityEquipmentSlot;)V";
    /** LayerArmorBase.renderArmorLayer, the picture of a piece: the hook answers it. Values: picture, entity, stack, slot. */
    public static final Site ARMOR_PICTURE = site("armour picture", new Class<?>[] {RESOURCE, EntityLivingBase.class, STACK, SLOT},
            ARMOR + "#after:invokevirtual " + LAYERS + "LayerArmorBase.getArmorResource(Lnet/minecraft/entity/Entity;Lnet/minecraft/item/ItemStack;"
                    + "Lnet/minecraft/inventory/EntityEquipmentSlot;Ljava/lang/String;)Lnet/minecraft/util/ResourceLocation;").returns(RESOURCE);
    /** LayerArmorBase.renderArmorLayer, start: true from a hook leaves the piece undrawn. Values: entity, slot, then limb swing and its amount, partial tick, age, head yaw and pitch, scale. */
    public static final Site ARMOR_LEFT = site("armour slot not drawn", new Class<?>[] {EntityLivingBase.class, SLOT,
            float.class, float.class, float.class, float.class, float.class, float.class, float.class}, ARMOR + "#head-cancel",
            ARMOR + "#cancel-after:aload 9").returns(boolean.class);

    /** BlockRendererDispatcher.renderBlock, start: the hook answers the state whose model is drawn. Values: state, position. */
    public static final Site BLOCK_STATE = site("block drawn as another", new Class<?>[] {STATE, BLOCK_POS},
            MC + "client/renderer/BlockRendererDispatcher.func_175018_a(Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/util/math/BlockPos;"
                    + "Lnet/minecraft/world/IBlockAccess;Lnet/minecraft/client/renderer/BufferBuilder;)Z#after:aload 1").returns(STATE);

    /** GuiIngame.renderHotbar, end. Values: resolution, partial tick. */
    public static final Site HOTBAR = site("hotbar (end)", new Class<?>[] {RESOLUTION, float.class},
            GUI + "func_180479_a(Lnet/minecraft/client/gui/ScaledResolution;F)V#tail");
    /** GuiIngame.renderAttackIndicator, start: true from a hook leaves the crosshair undrawn. Values: partial tick, resolution. */
    public static final Site CROSSHAIR_LEFT = site("crosshair not drawn", new Class<?>[] {float.class, RESOLUTION},
            GUI + "func_184045_a(FLnet/minecraft/client/gui/ScaledResolution;)V#head-cancel").returns(boolean.class);

    /** Loads the class, so its sites are registered. */
    public static void touch() {}

    private static boolean wanted(Site site) {
        return site.listed() && site.active();
    }

    private static void failed(String what, Throwable t) {
        CoremodSitesRender1122.failed(what, t);
    }

    // ------------------------------------------------------------------ living models

    /** LivingEntityRenderer.render, after the renderer's own scale and the step down to the model's feet. */
    public static void scaled(net.minecraft.world.entity.LivingEntity entity, PoseStack pose, MultiBufferSource buffers, int light) {
        boolean answers = wanted(SCALED), sees = wanted(SCALED_SEEN);
        if (!answers && !sees || !(EntityBridge1122.wrap(entity) instanceof EntityLivingBase view)) return;
        float scale = 0.0625F;
        RenderContext.beginWorld(pose, buffers, light, OverlayTexture.NO_OVERLAY);
        try {
            if (answers && SCALED.modify(0, scale, view) instanceof Float f) scale = f;
            if (sees) SCALED_SEEN.fire(ClientEvents1122.livingRenderer(entity, view), view);
        } catch (RuntimeException | LinkageError e) {
            failed("living model scale", e);
        } finally {
            RenderContext.end();
        }
        // 1.12.2 drew the model with that number, a sixteenth for its usual size
        if (scale != 0.0625F && Float.isFinite(scale)) pose.scale(scale * 16, scale * 16, scale * 16);
    }

    /** PlayerRenderer.setupRotations, end. */
    public static void playerTurned(net.minecraft.client.player.AbstractClientPlayer player, PoseStack pose, float partialTick) {
        if (!wanted(PLAYER_TURNED) || !(EntityBridge1122.wrap(player) instanceof AbstractClientPlayer view)) return;
        RenderContext.beginWorld(pose, net.minecraft.client.Minecraft.getInstance().renderBuffers().bufferSource(),
                net.minecraft.client.renderer.LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        try {
            PLAYER_TURNED.fire(ClientEvents1122.playerRenderer(player), view, partialTick);
        } catch (RuntimeException | LinkageError e) {
            failed("player model rotations", e);
        } finally {
            RenderContext.end();
        }
    }

    private static ModelRenderer[] parts(ModelBiped m) {
        return new ModelRenderer[] {m.bipedHead, m.bipedHeadwear, m.bipedBody, m.bipedRightArm, m.bipedLeftArm, m.bipedRightLeg, m.bipedLeftLeg};
    }

    private static ModelPart[] parts(HumanoidModel<?> m) {
        return new ModelPart[] {m.head, m.hat, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg};
    }

    /** PlayerRenderer.setModelProperties, end: the shown parts and the arms' poses the hooks change reach the modern model. */
    public static void playerParts(PlayerModel<?> modern, net.minecraft.client.player.AbstractClientPlayer player) {
        if (!wanted(PLAYER_PARTS) || !(EntityBridge1122.wrap(player) instanceof AbstractClientPlayer view)) return;
        try {
            if (!(ClientEvents1122.playerRenderer(player) instanceof RenderPlayer renderer)) return;
            var legacy = renderer.getMainModel();
            ModelRenderer[] to = {legacy.bipedHead, legacy.bipedHeadwear, legacy.bipedBody, legacy.bipedRightArm, legacy.bipedLeftArm, legacy.bipedRightLeg,
                    legacy.bipedLeftLeg, legacy.bipedBodyWear, legacy.bipedRightArmwear, legacy.bipedLeftArmwear, legacy.bipedRightLegwear, legacy.bipedLeftLegwear};
            ModelPart[] from = {modern.head, modern.hat, modern.body, modern.rightArm, modern.leftArm, modern.rightLeg, modern.leftLeg, modern.jacket,
                    modern.rightSleeve, modern.leftSleeve, modern.rightPants, modern.leftPants};
            for (int i = 0; i < to.length; i++) if (to[i] != null) to[i].showModel = from[i].visible;
            legacy.isSneak = modern.crouching;
            var right = legacy.rightArmPose = ClientEvents1122.legacyPose(modern.rightArmPose);
            var left = legacy.leftArmPose = ClientEvents1122.legacyPose(modern.leftArmPose);
            PLAYER_PARTS.fire(renderer, view);
            for (int i = 0; i < to.length; i++) if (to[i] != null) from[i].visible = to[i].showModel;
            modern.crouching = legacy.isSneak;
            if (legacy.rightArmPose != right) modern.rightArmPose = ClientEvents1122.modernPose(legacy.rightArmPose);
            if (legacy.leftArmPose != left) modern.leftArmPose = ClientEvents1122.modernPose(legacy.leftArmPose);
        } catch (RuntimeException | LinkageError e) {
            failed("player model parts", e);
        }
    }

    /** The legacy biped model that stands for the modern one of a vanilla mob, or null (also for an armour stand's, which has a pose of its own in 1.12.2). */
    private static ModelBiped bipedOf(net.minecraft.world.entity.LivingEntity entity, EntityLivingBase view, boolean posed) {
        var renderer = ClientEvents1122.livingRenderer(entity, view);
        if (renderer == null || !(renderer.getMainModel() instanceof ModelBiped biped)) return null;
        return posed && biped instanceof legacyconnector.v1_12_2.net.minecraft.client.model.ModelArmorStandArmor ? null : biped;
    }

    /** Whether a coremod has code at the end of ModelBiped.setRotationAngles. */
    public static boolean posesMobs() {
        return CoremodSitesRender1122.BIPED_ANGLES.listed();
    }

    /**
     * At the end of the game's own humanoid pose: ModelBiped.setRotationAngles' end hooks ({@code CoremodSitesRender1122.BIPED_ANGLES}) on the legacy model
     * posed like it; what they turn or move is copied back. Zombies, skeletons and endermen set their arms after that, as in 1.12.2.
     */
    public static void mobPosed(HumanoidModel<?> modern, net.minecraft.world.entity.LivingEntity entity, float swing, float amount, float age, float yaw, float pitch) {
        if (!wanted(CoremodSitesRender1122.BIPED_ANGLES) || !(EntityBridge1122.wrap(entity) instanceof EntityLivingBase view)) return;
        try {
            ModelBiped legacy = bipedOf(entity, view, true);
            if (legacy == null) return;
            ModelRenderer[] to = parts(legacy);
            ModelPart[] from = parts(modern);
            pose(from, to);
            legacy.isSneak = modern.crouching;
            legacy.leftArmPose = ClientEvents1122.legacyPose(modern.leftArmPose);
            legacy.rightArmPose = ClientEvents1122.legacyPose(modern.rightArmPose);
            fireAngles(legacy, modern, view, swing, amount, age, yaw, pitch);
            take(to, from);
        } catch (RuntimeException | LinkageError e) {
            failed("mob model pose", e);
        }
    }

    private static void fireAngles(ModelBiped legacy, net.minecraft.client.model.EntityModel<?> modern, EntityLivingBase view, float swing, float amount, float age,
            float yaw, float pitch) {
        legacy.isChild = modern.young;
        legacy.isRiding = modern.riding;
        legacy.swingProgress = modern.attackTime;
        CoremodSitesRender1122.BIPED_ANGLES.fire(legacy, view, swing, amount, age, yaw, pitch, 0.0625F);
    }

    /** At the end of the vex's pose: the same hooks. Its model was a biped in 1.12.2, today it has parts of its own. */
    public static void vexPosed(net.minecraft.client.model.VexModel modern, net.minecraft.world.entity.monster.Vex vex, ModelPart head, ModelPart body, ModelPart rightArm,
            ModelPart leftArm, float swing, float amount, float age, float yaw, float pitch) {
        if (!wanted(CoremodSitesRender1122.BIPED_ANGLES) || !(EntityBridge1122.wrap(vex) instanceof EntityLivingBase view)) return;
        try {
            ModelBiped legacy = bipedOf(vex, view, true);
            if (legacy == null) return;
            ModelPart raised = !vex.isCharging() ? null : vex.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? rightArm : leftArm;
            vexParts(legacy, head, body, rightArm, leftArm, raised, () -> fireAngles(legacy, modern, view, swing, amount, age, yaw, pitch));
        } catch (RuntimeException | LinkageError e) {
            failed("vex model pose", e);
        }
    }

    /**
     * {@code raised} is the arm a charging vex lifts: ModelVex.setRotationAngles turned it after the hooks, so they see it at rest and its turn stays the vex's.
     * The parts hang on other points than the biped's: of a point only what the hooks moved is taken.
     */
    static void vexParts(ModelBiped legacy, ModelPart head, ModelPart body, ModelPart rightArm, ModelPart leftArm, ModelPart raised, Runnable hooks) {
        ModelRenderer[] old = {legacy.bipedHead, legacy.bipedBody, legacy.bipedRightArm, legacy.bipedLeftArm};
        ModelPart[] own = {head, body, rightArm, leftArm};
        float turn = raised == null ? 0 : raised.xRot;
        float[] points = new float[old.length * 3];
        for (int i = 0; i < old.length; i++) {
            points[i * 3] = old[i].rotationPointX;
            points[i * 3 + 1] = old[i].rotationPointY;
            points[i * 3 + 2] = old[i].rotationPointZ;
            old[i].rotateAngleX = own[i] == raised ? own[i].getInitialPose().xRot : own[i].xRot;
            old[i].rotateAngleY = own[i].yRot;
            old[i].rotateAngleZ = own[i].zRot;
        }
        try {
            hooks.run();
            for (int i = 0; i < old.length; i++) {
                own[i].x += old[i].rotationPointX - points[i * 3];
                own[i].y += old[i].rotationPointY - points[i * 3 + 1];
                own[i].z += old[i].rotationPointZ - points[i * 3 + 2];
                own[i].xRot = own[i] == raised ? turn : old[i].rotateAngleX;
                own[i].yRot = old[i].rotateAngleY;
                own[i].zRot = old[i].rotateAngleZ;
            }
        } finally {
            for (int i = 0; i < old.length; i++) old[i].setRotationPoint(points[i * 3], points[i * 3 + 1], points[i * 3 + 2]);
        }
    }

    static void pose(ModelPart[] from, ModelRenderer[] to) {
        for (int i = 0; i < to.length; i++) {
            if (to[i] == null || from[i] == null) continue;
            to[i].rotationPointX = from[i].x;
            to[i].rotationPointY = from[i].y;
            to[i].rotationPointZ = from[i].z;
            to[i].rotateAngleX = from[i].xRot;
            to[i].rotateAngleY = from[i].yRot;
            to[i].rotateAngleZ = from[i].zRot;
        }
    }

    static void take(ModelRenderer[] from, ModelPart[] to) {
        for (int i = 0; i < from.length; i++) {
            if (to[i] == null || from[i] == null) continue;
            to[i].x = from[i].rotationPointX;
            to[i].y = from[i].rotationPointY;
            to[i].z = from[i].rotationPointZ;
            to[i].xRot = from[i].rotateAngleX;
            to[i].yRot = from[i].rotateAngleY;
            to[i].zRot = from[i].rotateAngleZ;
        }
    }

    /** LivingEntityRenderer.render, before a humanoid model is drawn: where the hooks move it, the layers go too, as in 1.12.2. */
    public static void bipedStart(net.minecraft.world.entity.LivingEntity entity, PoseStack pose, MultiBufferSource buffers, int light) {
        if (!wanted(BIPED_START) || !(EntityBridge1122.wrap(entity) instanceof EntityLivingBase view)) return;
        ModelBiped legacy = bipedOf(entity, view, false);
        if (legacy == null) return;
        RenderContext.beginWorld(pose, buffers, light, OverlayTexture.NO_OVERLAY);
        try {
            BIPED_START.fire(legacy, view);
        } catch (RuntimeException | LinkageError e) {
            failed("biped model render", e);
        } finally {
            RenderContext.end();
        }
    }

    // ------------------------------------------------------------------ the arm in first person

    private static int armColor = -1;

    /** PlayerRenderer.renderHand, before the arm is drawn: the colour the hooks set for the arm and its sleeve. */
    public static void armColored(net.minecraft.client.player.AbstractClientPlayer player, PoseStack pose, MultiBufferSource buffers, int light, boolean right) {
        armColor = -1;
        Site site = right ? RIGHT_ARM_COLOR : LEFT_ARM_COLOR;
        if (!wanted(site) || !(EntityBridge1122.wrap(player) instanceof AbstractClientPlayer view)) return;
        float[] c = {1, 1, 1, 1};
        RenderContext.beginWorld(pose, buffers, light, OverlayTexture.NO_OVERLAY);
        try {
            RenderContext.color(1, 1, 1, 1);
            site.fire(ClientEvents1122.playerRenderer(player), view);
            RenderContext.colorNow(c);
        } catch (RuntimeException | LinkageError e) {
            failed("first person arm colour", e);
            return;
        } finally {
            RenderContext.end();
        }
        armColor = net.minecraft.util.FastColor.ARGB32.colorFromFloat(unit(c[3]), unit(c[0]), unit(c[1]), unit(c[2]));
    }

    private static float unit(float v) {
        return Math.max(0, Math.min(1, v));
    }

    public static int armColor() {
        return armColor;
    }

    // ------------------------------------------------------------------ who is drawn, and by whom

    /** EntityRenderDispatcher.render, start: whether the hooks leave the entity out, or had it drawn by another renderer than the game's. */
    public static boolean entityTaken(net.minecraft.world.entity.Entity entity, double x, double y, double z, float yaw, float partialTick, PoseStack pose,
            MultiBufferSource buffers, int light) {
        // the legacy manager draws it now and has asked
        if (entity == CoremodSitesRender1122.announcedEntity) return false;
        boolean hides = wanted(ENTITY_HIDDEN), chooses = wanted(RENDERER);
        if (!hides && !chooses || !(EntityBridge1122.wrap(entity) instanceof Entity view)) return false;
        Render<Entity> other;
        try {
            if (hides && ENTITY_HIDDEN.cancels(view, x, y, z, yaw, partialTick, false, RenderManager.mcc$instance())) return true;
            if (!chooses) return false;
            Render<?> usual = RenderManager.mcc$instance().mcc$rendererOf(view);
            Object answer = RENDERER.modify(0, usual, view);
            if (answer == usual || !(answer instanceof Render<?> r)) return false;
            @SuppressWarnings("unchecked")
            Render<Entity> chosen = (Render<Entity>) r;
            other = chosen;
        } catch (RuntimeException | LinkageError e) {
            failed("entity renderer", e);
            return false;
        }
        var announced = CoremodSitesRender1122.announcedEntity;
        CoremodSitesRender1122.announcedEntity = entity;
        RenderContext.beginWorld(pose, buffers, light, OverlayTexture.NO_OVERLAY);
        try {
            other.doRender(view, x, y, z, yaw, partialTick);
        } catch (RuntimeException | LinkageError e) {
            failed("entity drawn by a coremod's renderer", e);
        } finally {
            RenderContext.end();
            CoremodSitesRender1122.announcedEntity = announced;
        }
        return true;
    }

    // ------------------------------------------------------------------ what they wear

    private static final ResourceLocation ELYTRA = ResourceLocation.withDefaultNamespace("textures/entity/elytra.png");

    /** ElytraLayer.render, the picture of the wings. */
    public static ResourceLocation wings(net.minecraft.world.entity.LivingEntity entity, ResourceLocation own) {
        if (!ELYTRA.equals(own) || !wanted(WING_PICTURE) || !(EntityBridge1122.wrap(entity) instanceof EntityLivingBase view)) return own;
        return picture(WING_PICTURE, own, view);
    }

    /** HumanoidArmorLayer.renderArmorPiece, the picture of a piece. */
    public static ResourceLocation armor(net.minecraft.world.entity.Entity entity, net.minecraft.world.item.ItemStack stack, net.minecraft.world.entity.EquipmentSlot slot,
            ResourceLocation own) {
        if (!wanted(ARMOR_PICTURE) || !(EntityBridge1122.wrap(entity) instanceof EntityLivingBase view)) return own;
        return picture(ARMOR_PICTURE, own, view, Stacks1122.view(stack), slot(slot));
    }

    private static ResourceLocation picture(Site site, ResourceLocation own, Object... rest) {
        try {
            var before = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(own.getNamespace(), own.getPath());
            Object[] all = new Object[rest.length + 1];
            all[0] = before;
            System.arraycopy(rest, 0, all, 1, rest.length);
            Object answer = site.modify(0, all);
            return answer == before || !(answer instanceof legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation location) ? own
                    : CoremodAsked1122.Client.modern(location, own);
        } catch (RuntimeException | LinkageError e) {
            failed("picture of armour or wings", e);
            return own;
        }
    }

    /** HumanoidArmorLayer.renderArmorPiece, start: whether the hooks leave this slot out. */
    public static boolean armorLeft(net.minecraft.world.entity.LivingEntity entity, net.minecraft.world.entity.EquipmentSlot slot, float limbSwing, float limbSwingAmount,
            float partialTick, float age, float headYaw, float headPitch) {
        if (!wanted(ARMOR_LEFT) || !(EntityBridge1122.wrap(entity) instanceof EntityLivingBase view)) return false;
        try {
            return ARMOR_LEFT.cancels(view, slot(slot), limbSwing, limbSwingAmount, partialTick, age, headYaw, headPitch, 0.0625F);
        } catch (RuntimeException | LinkageError e) {
            failed("armour slot", e);
            return false;
        }
    }

    static legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot slot(net.minecraft.world.entity.EquipmentSlot slot) {
        return switch (slot) {
            case MAINHAND -> legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.MAINHAND;
            case OFFHAND -> legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.OFFHAND;
            case FEET -> legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.FEET;
            case LEGS -> legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.LEGS;
            case HEAD -> legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.HEAD;
            default -> legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.CHEST;
        };
    }

    // ------------------------------------------------------------------ blocks and the HUD

    /** BlockRenderDispatcher.renderBatched and Sodium's mesher, on the threads that build the chunks: the state whose model is drawn. */
    public static net.minecraft.world.level.block.state.BlockState drawnAs(net.minecraft.world.level.block.state.BlockState state, net.minecraft.core.BlockPos pos) {
        if (!BLOCK_STATE.active()) return state;
        try {
            var own = StatesBridge1122.toLegacy(state);
            if (own == null) return state;
            Object answer = BLOCK_STATE.modify(0, own, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos));
            if (answer == own || !(answer instanceof legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState other)) return state;
            var modern = StatesBridge1122.toModern(other);
            return modern == null ? state : modern;
        } catch (RuntimeException | LinkageError e) {
            failed("block drawn as another", e);
            return state;
        }
    }

    private static legacyconnector.v1_12_2.net.minecraft.client.gui.ScaledResolution resolution() {
        return new legacyconnector.v1_12_2.net.minecraft.client.gui.ScaledResolution(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft());
    }

    /** Gui.renderItemHotbar, end. */
    public static void hotbar(GuiGraphics graphics, float partialTick) {
        if (!HOTBAR.active()) return;
        RenderContext.beginGui(graphics);
        try {
            HOTBAR.fire(resolution(), partialTick);
        } catch (RuntimeException | LinkageError e) {
            failed("hotbar", e);
        } finally {
            RenderContext.end();
        }
    }

    /** Gui.renderCrosshair, start: whether the hooks leave it out. */
    public static boolean crosshairLeft(GuiGraphics graphics, float partialTick) {
        if (!CROSSHAIR_LEFT.active()) return false;
        RenderContext.beginGui(graphics);
        try {
            return CROSSHAIR_LEFT.cancels(partialTick, resolution());
        } catch (RuntimeException | LinkageError e) {
            failed("crosshair", e);
            return false;
        } finally {
            RenderContext.end();
        }
    }
}
