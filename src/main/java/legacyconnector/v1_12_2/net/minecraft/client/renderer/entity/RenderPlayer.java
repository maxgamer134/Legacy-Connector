package legacyconnector.v1_12_2.net.minecraft.client.renderer.entity;

import legacyconnector.v1_12_2.net.minecraft.client.entity.AbstractClientPlayer;
import legacyconnector.v1_12_2.net.minecraft.client.model.ModelBiped;
import legacyconnector.v1_12_2.net.minecraft.client.model.ModelPlayer;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerArrow;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerBipedArmor;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerCape;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerCustomHead;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerDeadmau5Head;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerElytra;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerEntityOnShoulder;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerHeldItem;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EnumPlayerModelParts;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHandSide;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;

/**
 * 1.12.2 player renderer ({@code RenderManager.getSkinMap()}: "default" and "slim"). Players are drawn by the modern player renderer;
 * the layers mods add to these renderers are run on top of it ({@code LegacyPlayerLayer1122}), with this renderer's model posed as the
 * modern one. {@link #doRender} draws a player the legacy way for mods that call it themselves.
 */
public class RenderPlayer extends RenderLivingBase<AbstractClientPlayer> {
    private final boolean smallArms;
    /** The layers vanilla added (the modern renderer draws those itself; every other one is a mod's, wherever the mod put it in the list). */
    private final java.util.Set<Object> mcc$builtInLayers = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    public RenderPlayer(RenderManager renderManager) {
        this(renderManager, false);
    }

    public RenderPlayer(RenderManager renderManager, boolean useSmallArms) {
        super(renderManager, new ModelPlayer(0.0F, useSmallArms), 0.5F);
        var modelSite = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122.PLAYER_MODEL; // coremod hook site (no-op unless listed)
        if (modelSite.listed() && modelSite.active()) {
            // only a player model fits this renderer (getMainModel, the arms and the legacy player layers read one)
            Object model = modelSite.modify(1, this, mainModel, useSmallArms);
            if (model instanceof ModelPlayer player) mainModel = player;
        }
        this.mcc$ownModel = mainModel;
        this.smallArms = useSmallArms;
        addLayer(new LayerBipedArmor(this));
        addLayer(new LayerHeldItem(this));
        addLayer(new LayerArrow(this));
        addLayer(new LayerDeadmau5Head(this));
        addLayer(new LayerCape(this));
        LayerCustomHead onHead = new LayerCustomHead(getMainModel().bipedHead);
        onHead.mcc$player = this;
        addLayer(onHead);
        addLayer(new LayerElytra(this));
        LayerEntityOnShoulder onShoulder = new LayerEntityOnShoulder(renderManager);
        onShoulder.mcc$player = this;
        addLayer(onShoulder);
        mcc$builtInLayers.addAll(layerRenderers);
        // after the built-in layers are noted: layers the hooks add are mod layers, drawn over modern players too
        var layersSite = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122.PLAYER_LAYERS; // coremod hook site (no-op unless listed)
        if (layersSite.listed() && layersSite.active()) layersSite.fire(this, renderManager, useSmallArms);
    }

    /** The model this renderer was made with, which the modern player model stands for. */
    private final legacyconnector.v1_12_2.net.minecraft.client.model.ModelBase mcc$ownModel;

    /** Whether a mod put another model in its place, which 1.12.2 then drew. */
    public boolean mcc$modelReplaced() {
        return mainModel != mcc$ownModel;
    }

    /**
     * Whether a mod put parts of its own into the player's model (a {@code RenderPlayerEvent.Pre} handler, until the post event, or a hook of the first person arm):
     * 1.12.2 drew the player through them, the modern model does not have them. The hat layer alone does not count, as in 1.7.10's renderer.
     */
    public static boolean mcc$partsReplaced(ModelBiped model) {
        return model != null && (mcc$replaced(model.bipedHead) || mcc$replaced(model.bipedBody) || mcc$replaced(model.bipedRightArm) || mcc$replaced(model.bipedLeftArm)
                || mcc$replaced(model.bipedRightLeg) || mcc$replaced(model.bipedLeftLeg));
    }

    private static boolean mcc$replaced(legacyconnector.v1_12_2.net.minecraft.client.model.ModelRenderer part) {
        return part != null && part.getClass() != legacyconnector.v1_12_2.net.minecraft.client.model.ModelRenderer.class;
    }

    /** The player this renderer draws, else null: the modern player model is not posed for it (render thread). */
    public static AbstractClientPlayer mcc$drawing;

    @Override
    protected void renderModel(AbstractClientPlayer player, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch, float scaleFactor) {
        var site = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesPlayer1122.MODEL_RENDER; // coremod hook site (no-op unless listed)
        if (site.listed() && site.active() && site.cancels(this, player, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scaleFactor)) return;
        super.renderModel(player, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scaleFactor);
    }

    @Override
    public ModelPlayer getMainModel() {
        return (ModelPlayer) super.getMainModel();
    }

    /**
     * The armour layer, run on modern players for legacy armour only (the modern renderer draws vanilla armour; its armour layer
     * skips every item that is no vanilla {@code ArmorItem}, which all legacy armour is).
     */
    public legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerRenderer<AbstractClientPlayer> mcc$armorLayer() {
        for (var layer : layerRenderers) if (layer.getClass() == LayerBipedArmor.class && mcc$builtIn(layer)) return layer;
        return null; // a mod took it out, or put its own there
    }

    /** The layers mods added (drawn over modern players). */
    public java.util.List<legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerRenderer<AbstractClientPlayer>> mcc$modLayers() {
        // by identity, not position: mods insert their layers among vanilla's (Techguns puts its jetpack and back items right after the armour
        // layer; counted by position it was taken for a vanilla layer and never drawn, and the last vanilla layer was drawn twice)
        java.util.List<legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerRenderer<AbstractClientPlayer>> mods = new java.util.ArrayList<>();
        for (var layer : layerRenderers) if (!mcc$builtIn(layer)) mods.add(layer);
        return mods;
    }

    /** The listed layer of exactly this class, or null. */
    public Object mcc$layer(Class<?> type) {
        for (var layer : layerRenderers) if (layer.getClass() == type) return layer;
        return null;
    }

    /** One of vanilla's layers, or one of the same class that a mod made anew and put in its place. */
    private boolean mcc$builtIn(Object layer) {
        if (mcc$builtInLayers.contains(layer)) return true;
        boolean likeOne = false;
        for (Object own : mcc$builtInLayers) {
            if (own.getClass() != layer.getClass()) continue;
            for (Object listed : layerRenderers) if (listed == own) return false; // vanilla's is still there: this one is drawn besides it
            likeOne = true;
        }
        if (!likeOne) return false;
        for (Object listed : layerRenderers) if (listed.getClass() == layer.getClass()) return listed == layer; // of several the first
        return false;
    }

    /**
     * Whether the list still has vanilla's layer of this class, which the modern renderer then draws. An empty list is that of a renderer that
     * keeps its layers elsewhere, and says nothing.
     */
    public boolean mcc$keeps(Class<?> vanillaLayer) {
        if (layerRenderers.isEmpty()) return true;
        for (var layer : layerRenderers) if (layer.getClass() == vanillaLayer && mcc$builtIn(layer)) return true;
        return false;
    }

    @Override
    public void doRender(AbstractClientPlayer entity, double x, double y, double z, float entityYaw, float partialTicks) {
        var bus = legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
        if (bus.post(new legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderPlayerEvent.Pre(entity, this, partialTicks, x, y, z))) return;
        mcc$drawAfterPre(entity, x, y, z, entityYaw, partialTicks);
    }

    /** What {@link #doRender} did once {@code RenderPlayerEvent.Pre} had been posted and not cancelled. */
    public void mcc$drawAfterPre(AbstractClientPlayer entity, double x, double y, double z, float entityYaw, float partialTicks) {
        if (!entity.isUser() || renderManager.renderViewEntity == entity) {
            double yOffset = y;
            if (entity.isSneaking()) yOffset = y - 0.125D;
            setModelVisibilities(entity);
            GlStateManager.enableBlendProfile(GlStateManager.Profile.PLAYER_SKIN);
            AbstractClientPlayer outer = mcc$drawing;
            mcc$drawing = entity;
            try {
                super.doRender(entity, x, yOffset, z, entityYaw, partialTicks);
            } finally {
                mcc$drawing = outer;
            }
            GlStateManager.disableBlendProfile(GlStateManager.Profile.PLAYER_SKIN);
        }
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderPlayerEvent.Post(entity, this, partialTicks, x, y, z));
    }

    /** As 1.12.2 (with Forge, for either hand): an item in use that blocks or is drawn like a bow poses its arm so. */
    public static ModelBiped.ArmPose mcc$armPose(boolean holds, legacyconnector.v1_12_2.net.minecraft.item.EnumAction used) {
        if (!holds) return ModelBiped.ArmPose.EMPTY;
        if (used == legacyconnector.v1_12_2.net.minecraft.item.EnumAction.BLOCK) return ModelBiped.ArmPose.BLOCK;
        return used == legacyconnector.v1_12_2.net.minecraft.item.EnumAction.BOW ? ModelBiped.ArmPose.BOW_AND_ARROW : ModelBiped.ArmPose.ITEM;
    }

    private static ModelBiped.ArmPose mcc$armPose(AbstractClientPlayer player, ItemStack held) {
        return mcc$armPose(!held.isEmpty(), !held.isEmpty() && player.getItemInUseCount() > 0 ? held.getItemUseAction() : null);
    }

    /** The skin's second layer, each part as the player set it in the skin options. */
    public static void mcc$outerLayer(ModelPlayer model, java.util.function.Predicate<EnumPlayerModelParts> worn) {
        model.bipedHeadwear.showModel = worn.test(EnumPlayerModelParts.HAT);
        model.bipedBodyWear.showModel = worn.test(EnumPlayerModelParts.JACKET);
        model.bipedLeftLegwear.showModel = worn.test(EnumPlayerModelParts.LEFT_PANTS_LEG);
        model.bipedRightLegwear.showModel = worn.test(EnumPlayerModelParts.RIGHT_PANTS_LEG);
        model.bipedLeftArmwear.showModel = worn.test(EnumPlayerModelParts.LEFT_SLEEVE);
        model.bipedRightArmwear.showModel = worn.test(EnumPlayerModelParts.RIGHT_SLEEVE);
    }

    private void setModelVisibilities(AbstractClientPlayer clientPlayer) {
        ModelPlayer model = getMainModel();
        if (clientPlayer.isSpectator()) {
            model.setVisible(false);
            model.bipedHead.showModel = true;
            model.bipedHeadwear.showModel = true;
            return;
        }
        ItemStack main = clientPlayer.getHeldItemMainhand();
        ItemStack off = clientPlayer.getHeldItemOffhand();
        model.setVisible(true);
        mcc$outerLayer(model, clientPlayer::isWearing);
        model.isSneak = clientPlayer.isSneaking();
        ModelBiped.ArmPose mainPose = mcc$armPose(clientPlayer, main);
        ModelBiped.ArmPose offPose = mcc$armPose(clientPlayer, off);
        if (clientPlayer.getPrimaryHand() == EnumHandSide.RIGHT) {
            model.rightArmPose = mainPose;
            model.leftArmPose = offPose;
        } else {
            model.rightArmPose = offPose;
            model.leftArmPose = mainPose;
        }
    }

    @Override
    public ResourceLocation getEntityTexture(AbstractClientPlayer entity) {
        return entity.getLocationSkin();
    }

    @Override
    public void transformHeldFull3DItemLayer() {
        GlStateManager.translate(0.0F, 0.1875F, 0.0F);
    }

    @Override
    protected void preRenderCallback(AbstractClientPlayer entitylivingbaseIn, float partialTickTime) {
        GlStateManager.scale(0.9375F, 0.9375F, 0.9375F);
    }

    @Override
    protected void renderEntityName(AbstractClientPlayer entityIn, double x, double y, double z, String name, double distanceSq) {
        if (distanceSq < 100.0D) {
            var scoreboard = entityIn.getWorldScoreboard();
            var objective = scoreboard.getObjectiveInDisplaySlot(2);
            if (objective != null) {
                var score = scoreboard.getOrCreateScore(entityIn.getName(), objective);
                renderLivingLabel(entityIn, score.getScorePoints() + " " + objective.getDisplayName(), x, y, z, 64);
                y += (double) ((float) getFontRendererFromRenderManager().FONT_HEIGHT * 1.15F * 0.025F);
            }
        }
        super.renderEntityName(entityIn, x, y, z, name, distanceSq);
    }

    public void renderRightArm(AbstractClientPlayer clientPlayer) {
        org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesPlayer1122.tell(org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesPlayer1122.RIGHT_ARM_START, this, clientPlayer);
        mcc$drawArm(clientPlayer, true);
    }

    /** The arm after the hooks at its start ran. */
    public void mcc$drawArm(AbstractClientPlayer clientPlayer, boolean right) {
        if (right) mcc$rightArm(clientPlayer);
        else mcc$leftArm(clientPlayer);
    }

    private void mcc$rightArm(AbstractClientPlayer clientPlayer) {
        renderArm(clientPlayer, getMainModel().bipedRightArm, getMainModel().bipedRightArmwear, true);
        var drawnSite = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122.RIGHT_ARM_DRAWN; // coremod hook site (no-op unless listed)
        if (drawnSite.listed() && drawnSite.active()) drawnSite.fire(this, clientPlayer, EnumHandSide.RIGHT);
    }

    public void renderLeftArm(AbstractClientPlayer clientPlayer) {
        org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesPlayer1122.tell(org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesPlayer1122.LEFT_ARM_START, this, clientPlayer);
        mcc$drawArm(clientPlayer, false);
    }

    private void mcc$leftArm(AbstractClientPlayer clientPlayer) {
        renderArm(clientPlayer, getMainModel().bipedLeftArm, getMainModel().bipedLeftArmwear, false);
        var drawnSite = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122.LEFT_ARM_DRAWN; // coremod hook site (no-op unless listed)
        if (drawnSite.listed() && drawnSite.active()) drawnSite.fire(this, clientPlayer, EnumHandSide.LEFT);
    }

    private void renderArm(AbstractClientPlayer clientPlayer, legacyconnector.v1_12_2.net.minecraft.client.model.ModelRenderer arm,
            legacyconnector.v1_12_2.net.minecraft.client.model.ModelRenderer wear, boolean right) {
        GlStateManager.color(1.0F, 1.0F, 1.0F);
        ModelPlayer model = getMainModel();
        setModelVisibilities(clientPlayer); // no texture is bound here: 1.12.2 drew the arm with what the caller (ItemRenderer, a mod) had bound
        GlStateManager.enableBlend();
        model.swingProgress = 0.0F;
        model.isSneak = false;
        model.setRotationAngles(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0625F, clientPlayer);
        var posedSite = right ? org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122.RIGHT_ARM_POSED : org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122.LEFT_ARM_POSED; // coremod hook site (no-op unless listed)
        if (posedSite.listed() && posedSite.active()) posedSite.fire(this, clientPlayer, right ? EnumHandSide.RIGHT : EnumHandSide.LEFT);
        arm.rotateAngleX = 0.0F;
        arm.render(0.0625F);
        wear.rotateAngleX = 0.0F;
        wear.render(0.0625F);
        GlStateManager.disableBlend();
    }

    @Override
    protected void renderLivingAt(AbstractClientPlayer entityLivingBaseIn, double x, double y, double z) {
        super.renderLivingAt(entityLivingBaseIn, x, y, z);
    }

    @Override
    protected void applyRotations(AbstractClientPlayer entityLiving, float ageInTicks, float rotationYaw, float partialTicks) {
        if (entityLiving.isEntityAlive() && entityLiving.isPlayerSleeping()) {
            GlStateManager.rotate(mcc$bedYaw(entityLiving), 0.0F, 1.0F, 0.0F);
            GlStateManager.rotate(getDeathMaxRotation(entityLiving), 0.0F, 0.0F, 1.0F);
            GlStateManager.rotate(270.0F, 0.0F, 1.0F, 0.0F);
        } else if (entityLiving.isElytraFlying()) {
            super.applyRotations(entityLiving, ageInTicks, rotationYaw, partialTicks);
            float ticks = (float) entityLiving.getTicksElytraFlying() + partialTicks;
            float tilt = Math.min(1.0F, ticks * ticks / 100.0F);
            float pitch = Entity.mcc$get$rotationPitch(entityLiving);
            GlStateManager.rotate(tilt * (-90.0F - pitch), 1.0F, 0.0F, 0.0F);
            var look = entityLiving.getLook(partialTicks);
            float yaw = mcc$elytraYaw(Entity.mcc$get$motionX(entityLiving), Entity.mcc$get$motionZ(entityLiving), look.x, look.z);
            if (yaw != 0.0F) GlStateManager.rotate(yaw, 0.0F, 1.0F, 0.0F);
        } else {
            super.applyRotations(entityLiving, ageInTicks, rotationYaw, partialTicks);
        }
    }

    /** How far 1.12.2 turned a gliding player's body from where it looks towards where it moves (degrees); 0 without motion or a level look. */
    static float mcc$elytraYaw(double motionX, double motionZ, double lookX, double lookZ) {
        double moved = motionX * motionX + motionZ * motionZ;
        double looked = lookX * lookX + lookZ * lookZ;
        if (!(moved > 0.0D && looked > 0.0D)) return 0.0F;
        // held to [-1, 1]: rounding can leave a parallel look and motion just outside, where 1.12.2's acos gave no number
        double cos = Math.max(-1.0D, Math.min(1.0D, (motionX * lookX + motionZ * lookZ) / (Math.sqrt(moved) * Math.sqrt(looked))));
        return (float) (Math.signum(motionX * lookZ - motionZ * lookX) * Math.acos(cos)) * 180.0F / 3.1415927F;
    }

    /** EntityPlayer.getBedOrientationInDegrees: the yaw of the bed the player sleeps in. */
    private static float mcc$bedYaw(AbstractClientPlayer player) {
        if (!(player.mcc$entity instanceof net.minecraft.world.entity.LivingEntity l)) return 0.0F;
        var dir = l.getBedOrientation();
        if (dir == null) return 0.0F;
        return switch (dir) {
            case SOUTH -> 90.0F;
            case NORTH -> 270.0F;
            case EAST -> 180.0F;
            default -> 0.0F;
        };
    }
}
