package legacyconnector.v1_7_10.net.minecraft.client.renderer.entity;

import legacyconnector.v1_7_10.net.minecraft.client.model.ModelBiped;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;

/**
 * The player renderer. The modern game draws players itself; this object is what legacy render handlers receive in
 * {@code RenderPlayerEvent} so they can reach the player models ({@link #modelBipedMain} and the two armour models) and pose them.
 */
public class RenderPlayer extends RendererLivingEntity {
    private static final ResourceLocation STEVE = new ResourceLocation("textures/entity/steve.png");

    public ModelBiped modelBipedMain;
    public ModelBiped modelArmorChestplate;
    public ModelBiped modelArmor;

    /** The objects of the 1.3 to 1.4.7 player renderer hook API ({@code RenderPlayerHooks}). */
    public Object mcc$hookBases;

    public RenderPlayer() {
        super(new ModelBiped(0.0F), 0.5F);
        this.modelBipedMain = (ModelBiped) this.mainModel;
        this.modelArmorChestplate = new ModelBiped(1.0F);
        this.modelArmor = new ModelBiped(0.5F);
    }

    /**
     * While true the game's own player renderer has drawn the player and this renderer runs only for what a mod's subclass adds (see
     * {@code LegacyPlayerRendererOverride}): the skin pass and the armour passes of the base class draw nothing, a subclass's own drawing
     * (DragonAPI's glow over the model) still does. Render thread only.
     */
    public static boolean mcc$additionsOnly;

    /**
     * Whether a mod put parts of its own into the player model ({@code RenderPlayerEvent.Pre} handlers that bind a custom player model swap the biped's
     * parts for their own {@code ModelRenderer} subclasses until the post event): such a player is drawn through this renderer, as in 1.7.10, since
     * the modern model does not have those parts.
     */
    public static boolean mcc$partsReplaced(ModelBiped model) {
        // The hat layer alone does not count: a mod that swaps only it (a suit mod's own overlay layer, FiskHeroes' ModelRendererHatLayer) keeps the
        // stock body, and drawing such a player through the legacy renderer lost the suits (torso and arms only, wrong texture, #151)
        return model != null && (mcc$replaced(model.bipedHead) || mcc$replaced(model.bipedBody)
                || mcc$replaced(model.bipedRightArm) || mcc$replaced(model.bipedLeftArm) || mcc$replaced(model.bipedRightLeg) || mcc$replaced(model.bipedLeftLeg));
    }

    /**
     * Whether a mod put a part of its own in the hat layer's place (a suit with a helmet draws a smaller hat so it does not poke through the helmet). The player stays on the modern model; the modern hat is hidden and this part drawn in its place.
     */
    public static boolean mcc$hatReplaced(ModelBiped model) {
        return model != null && mcc$replaced(model.bipedHeadwear);
    }

    private static boolean mcc$replaced(legacyconnector.v1_7_10.net.minecraft.client.model.ModelRenderer part) {
        return part != null && part.getClass() != legacyconnector.v1_7_10.net.minecraft.client.model.ModelRenderer.class;
    }

    /** Whether this renderer still draws the stock player model it was built with (a mod's subclass that only adds to the player). */
    public boolean mcc$stockModel() {
        return mainModel == modelBipedMain && modelBipedMain != null && modelBipedMain.getClass() == ModelBiped.class;
    }

    @Override
    protected void renderModel(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity, float swing, float swingAmount, float age, float headYaw,
            float pitch, float scale) {
        if (mcc$additionsOnly) return;
        var hooks = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.PLAYER_MODEL_RENDER;
        if (hooks.active() && hooks.cancels(this, entity, swing, swingAmount, age, headYaw, pitch, scale)) return;
        super.renderModel(entity, swing, swingAmount, age, headYaw, pitch, scale);
    }

    /**
     * Draws the player's right arm in the current pose, as item renderers that hold their item in first person expect
     * (Thaumcraft's Thaumometer): the modern player renderer's own arm, with the player's skin.
     */
    public void renderFirstPersonArm(EntityPlayer player) {
        if (org.kylebeep.legacyconnector.v1_6_4.bridge.RenderPlayerHooks.takesHand(this)) org.kylebeep.legacyconnector.v1_6_4.bridge.RenderPlayerHooks.hand(this, player);
        else mcc$ownHand(player);
    }

    /** The arm without the player renderer hook API's add-ons. */
    public void mcc$ownHand(EntityPlayer player) {
        var pose = org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.pose();
        if (pose == null || player == null || !(player.mcc$entity instanceof net.minecraft.client.player.AbstractClientPlayer modern)) return;
        if (modelBipedMain != null && mcc$replaced(modelBipedMain.bipedRightArm)) {
            // a mod put its own part in the arm's place: 1.7.10's arm, drawn through the model's parts
            org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.color3(org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.ARM_COLOR, 1.0F, 1.0F, 1.0F);
            modelBipedMain.onGround = 0.0F;
            modelBipedMain.setRotationAngles(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0625F, player);
            modelBipedMain.bipedRightArm.render(0.0625F);
            return;
        }
        if (net.minecraft.client.Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(modern)
                instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer renderer) {
            boolean before = mcc$drawingGameArm;
            mcc$drawingGameArm = true;
            try {
                renderer.renderRightHand(pose, org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.buffers(),
                        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.light(), modern);
            } finally {
                mcc$drawingGameArm = before;
            }
        }
    }

    /**
     * Set while a legacy renderer's own arm is the game's: the event that drawing posts must not hand the arm to the registered
     * renderer again (1.7.10's renderFirstPersonArm drew it, once). Render thread only.
     */
    public static boolean mcc$drawingGameArm;

    /** Name tag with a scoreboard line under it: 1.7.10's overload for players (the one mods override). */
    protected void renderOffsetLivingLabel(legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer player, double x, double y, double z,
            String text, float scale, double distance) {
        if (distance < 100.0D) {
            var scoreboard = player.getWorldScoreboard();
            var objective = scoreboard.getObjectiveInDisplaySlot(2);
            if (objective != null) {
                var score = scoreboard.getValueFromObjective(player.getCommandSenderName(), objective);
                renderLivingLabel(player, score.getScorePoints() + " " + objective.getDisplayName(), x, player.isPlayerSleeping() ? y - 1.5D : y, z, 64);
                y += (double) ((float) getFontRendererFromRenderManager().FONT_HEIGHT * 1.15F * scale);
            }
        }
        super.renderOffsetLivingLabel(player, x, y, z, text, scale, distance);
    }

    @Override
    protected void renderOffsetLivingLabel(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity, double x, double y, double z,
            String text, float scale, double distance) {
        if (entity instanceof legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer p) renderOffsetLivingLabel(p, x, y, z, text, scale, distance);
        else super.renderOffsetLivingLabel(entity, x, y, z, text, scale, distance);
    }

    public static boolean mcc$inRenderPlayerEvent;

    /** The game draws the player as well when this renderer only adds to it, and posts the event for that draw. */
    @Override
    protected boolean mcc$postsLivingEvents() {
        return !mcc$additionsOnly;
    }

    /**
     * Draws the player at (x, y, z) relative to the current matrix through this renderer's models ({@link #modelBipedMain} and the armour
     * models), with the player's own skin: what 1.7.10 mods call to draw a player or fake player somewhere (GUI previews, NPC and morph
     * renderers) and override to pose the models first. It runs the legacy model path rather than the modern PlayerRenderer so that a
     * subclass's changes to the models and its own texture and scale callbacks are honoured.
     */
    public void doRender(legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer player, double x, double y, double z, float yaw,
            float partialTicks) {
        if (org.kylebeep.legacyconnector.v1_6_4.bridge.RenderPlayerHooks.takes(this, org.kylebeep.legacyconnector.v1_6_4.bridge.RenderPlayerHooks.Step.DRAW)) org.kylebeep.legacyconnector.v1_6_4.bridge.RenderPlayerHooks.player(this, player, x, y, z, yaw, partialTicks);
        else mcc$ownPlayer(player, x, y, z, yaw, partialTicks);
    }

    /** The player's drawing without the player renderer hook API's add-ons (they come back here through {@code super}). */
    public void mcc$ownPlayer(EntityPlayer entity, double x, double y, double z, float yaw, float partialTicks) {
        if (!(entity instanceof legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer player)) return;
        // 1.7.10 took the client player's eye-level posY back down to the feet here (0 for other players); mods drawing a
        // player into a GUI translate up by yOffset first (Galacticraft's extended inventory)
        double feet = y - player.yOffset;
        if (player.isSneaking() && !(player instanceof legacyconnector.v1_7_10.net.minecraft.client.entity.EntityPlayerSP)) feet -= 0.125;
        if (mcc$inRenderPlayerEvent) {
            mcc$drawPosed(player, x, feet, z, yaw, partialTicks);
            return;
        }
        boolean prev = mcc$inRenderPlayerEvent;
        mcc$inRenderPlayerEvent = true;
        try {
            var bus = legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
            if (bus.mcc$hasListeners(legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderPlayerEvent.Pre.class)) {
                if (bus.post(new legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderPlayerEvent.Pre(player, this, partialTicks, x, y, z))) {
                    return;
                }
            }
            mcc$drawPosed(player, x, feet, z, yaw, partialTicks);
            if (bus.mcc$hasListeners(legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderPlayerEvent.Post.class)) {
                bus.post(new legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderPlayerEvent.Post(player, this, partialTicks, x, y, z));
            }
        } finally {
            mcc$inRenderPlayerEvent = prev;
        }
    }

    /** The bow is only ever raised here: a {@code RenderPlayerEvent.Pre} handler that aims a gun with it is not undone. */
    static void mcc$hold(ModelBiped model, int heldPose, boolean bow, boolean sneak) {
        model.heldItemRight = heldPose;
        if (bow) model.aimedBow = true;
        model.isSneak = sneak;
    }

    /**
     * 1.7.10's {@code RenderPlayer.doRender} between its events: the main and armour models learn what the player holds (the arm is raised for
     * an item, further when blocking, both for a drawn bow) and whether it sneaks before they are posed, and the flags are cleared afterwards.
     */
    private void mcc$drawPosed(legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer player, double x, double feet, double z, float yaw,
            float partialTicks) {
        legacyconnector.v1_7_10.net.minecraft.item.ItemStack held = player.inventory == null ? null : player.inventory.getCurrentItem();
        int heldPose = held != null ? 1 : 0;
        boolean bow = false;
        if (held != null && player.getItemInUseCount() > 0) {
            legacyconnector.v1_7_10.net.minecraft.item.EnumAction action = held.getItemUseAction();
            if (action == legacyconnector.v1_7_10.net.minecraft.item.EnumAction.block) heldPose = 3;
            else if (action == legacyconnector.v1_7_10.net.minecraft.item.EnumAction.bow) bow = true;
        }
        boolean sneak = player.isSneaking();
        ModelBiped[] models = {modelArmorChestplate, modelArmor, modelBipedMain};
        var offHand = org.kylebeep.legacyconnector.v1_7_10.client.OffHand1710.raise(player.mcc$entity, models);
        for (ModelBiped m : models) {
            if (m == null) continue;
            mcc$hold(m, heldPose, bow, sneak);
        }
        org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.color3(org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.PLAYER_COLOR, 1.0F, 1.0F, 1.0F);
        try {
            super.doRender((legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase) player, x, feet, z, yaw, partialTicks);
        } finally {
            for (ModelBiped m : offHand) m.heldItemLeft = 0;
            for (ModelBiped m : models) {
                if (m == null) continue;
                m.aimedBow = false;
                m.isSneak = false;
                m.heldItemRight = 0;
            }
        }
    }

    @Override
    public void doRender(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity, double x, double y, double z, float yaw, float partialTicks) {
        if (entity instanceof legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer p) doRender(p, x, y, z, yaw, partialTicks);
        else super.doRender(entity, x, y, z, yaw, partialTicks);
    }

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        // reached by legacy code drawing a player through the renderer table; routed like javac's bridge methods so overrides of the typed overload run
        if (entity instanceof legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer p) doRender(p, x, y, z, yaw, partialTicks);
        else super.doRender(entity, x, y, z, yaw, partialTicks);
    }

    /** The player's position setup (a subclass moves the model here). */
    protected void renderLivingAt(legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer player, double x, double y, double z) {
        if (org.kylebeep.legacyconnector.v1_6_4.bridge.RenderPlayerHooks.takes(this, org.kylebeep.legacyconnector.v1_6_4.bridge.RenderPlayerHooks.Step.PLACE)) org.kylebeep.legacyconnector.v1_6_4.bridge.RenderPlayerHooks.place(this, player, x, y, z);
        else super.renderLivingAt(player, x, y, z);
    }

    public void mcc$ownPlace(EntityPlayer player, double x, double y, double z) {
        super.renderLivingAt(player, x, y, z);
    }

    @Override
    protected void renderLivingAt(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity, double x, double y, double z) {
        if (entity instanceof legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer p) renderLivingAt(p, x, y, z);
        else super.renderLivingAt(entity, x, y, z);
    }

    /**
     * The head item, the cape and the held item, as 1.7.10 drew them here (a subclass adds its own and calls this). When a mod draws the player
     * itself through this renderer (its own player renderer replacing the player draw, a status effect that cancels the player's draw and draws
     * it again tinted, a GUI preview) the modern layers do not run, so they are drawn here; while the game's renderer has drawn the player
     * ({@link #mcc$additionsOnly}) its own layers drew them.
     */
    protected void renderEquippedItems(legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer player, float partialTicks) {
        if (mcc$additionsOnly) {
            super.renderEquippedItems(player, partialTicks);
            return;
        }
        if (org.kylebeep.legacyconnector.v1_6_4.bridge.RenderPlayerHooks.active()) org.kylebeep.legacyconnector.v1_6_4.bridge.RenderPlayerHooks.renderSpecials(this, player, partialTicks, () -> mcc$ownSpecials(player, partialTicks));
        else mcc$ownSpecials(player, partialTicks);
    }

    private void mcc$ownSpecials(legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer player, float partialTicks) {
        // 1.7.10: the specials events around the specials (the modern specials layer posts them for players the game draws)
        var bus = legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
        var pre = new legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderPlayerEvent.Specials.Pre(player, this, partialTicks);
        if (bus.mcc$hasListeners(legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderPlayerEvent.Specials.Pre.class) && bus.post(pre)) return;
        org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.color3(org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.SPECIALS_COLOR, 1.0F, 1.0F, 1.0F);
        super.renderEquippedItems(player, partialTicks);
        renderArrowsStuckInEntity(player, partialTicks); // 1.7.10 drew the arrows stuck in a player here
        if (pre.renderHelmet) RenderBiped.mcc$renderHeadItem(modelBipedMain, player);
        if ("deadmau5".equals(player.getCommandSenderName()) && player.hasSkin()) mcc$renderEars(player, partialTicks);
        boolean cape = pre.renderCape;
        var capeFlag = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.CAPE_FLAG;
        if (capeFlag.active() && capeFlag.modify(0, cape, this, player, partialTicks) instanceof Boolean answer) cape = answer;
        if (cape) mcc$renderCape(player, partialTicks);
        if (pre.renderItem && modelBipedMain != null) RenderBiped.mcc$renderHeldItem(player, modelBipedMain.bipedRightArm, null);
        if (pre.renderItem && modelBipedMain != null) org.kylebeep.legacyconnector.v1_7_10.client.OffHand1710.render(player.mcc$entity, modelBipedMain.bipedLeftArm);
        if (bus.mcc$hasListeners(legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderPlayerEvent.Specials.Post.class)) {
            bus.post(new legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderPlayerEvent.Specials.Post(player, this, partialTicks));
        }
    }

    /** The ears of the player deadmau5, turned with the head: two copies of the model's ear. */
    void mcc$renderEars(legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer player, float partialTicks) {
        // no matrix is needed: a mod may ask its renderer between two frames, and the model's own steps are asked then too
        if (modelBipedMain == null) return;
        bindTexture(player.getLocationSkin());
        float yaw = EntityPlayer.mcc$get$prevRotationYaw(player) + (EntityPlayer.mcc$get$rotationYaw(player) - EntityPlayer.mcc$get$prevRotationYaw(player)) * partialTicks
                - (EntityPlayer.mcc$get$prevRenderYawOffset(player)
                + (EntityPlayer.mcc$get$renderYawOffset(player) - EntityPlayer.mcc$get$prevRenderYawOffset(player)) * partialTicks);
        float pitch = EntityPlayer.mcc$get$prevRotationPitch(player)
                + (EntityPlayer.mcc$get$rotationPitch(player) - EntityPlayer.mcc$get$prevRotationPitch(player)) * partialTicks;
        for (int side = -1; side <= 1; side += 2) {
            org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.push();
            try {
                org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.rotate(yaw, 0.0F, 1.0F, 0.0F);
                org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.rotate(pitch, 1.0F, 0.0F, 0.0F);
                org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.translate(0.375F * side, 0.0F, 0.0F);
                org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.translate(0.0F, -0.375F, 0.0F);
                org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.rotate(-pitch, 1.0F, 0.0F, 0.0F);
                org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.rotate(-yaw, 0.0F, 1.0F, 0.0F);
                org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.scale(1.3333334F, 1.3333334F, 1.3333334F);
                modelBipedMain.renderEars(0.0625F);
            } finally {
                org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.pop();
            }
        }
    }

    /** How far the cloak lags behind in height: both heights are the player's, whatever 1.7.10 counted them from. */
    private static double mcc$cloakFall(EntityPlayer player, float pt) {
        if (player.mcc$entity instanceof net.minecraft.world.entity.player.Player p) return p.yCloakO + (p.yCloak - p.yCloakO) * pt - (p.yo + (p.getY() - p.yo) * pt);
        double from = EntityPlayer.mcc$get$field_71096_bN(player), before = EntityPlayer.mcc$get$prevPosY(player);
        return from + (EntityPlayer.mcc$get$field_71095_bQ(player) - from) * pt - (before + (EntityPlayer.mcc$get$posY(player) - before) * pt);
    }

    /**
     * 1.7.10's cape: the player's cape texture on the model's cloak, lifted by how far the cloak lags behind the player (its chasing position,
     * the modern xCloak/yCloak/zCloak), swung by walking (camera bob) and by sneaking. Not drawn for an invisible player or one who hides it.
     */
    void mcc$renderCape(legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer player, float partialTicks) {
        if (modelBipedMain == null) return;
        if (!player.hasCape() || player.isInvisible() || player.getHideCape()) return;
        bindTexture(player.getLocationCape());
        mcc$drawCape(player, partialTicks);
    }

    /** The cape alone, with the texture that is bound. */
    public void mcc$drawCape(EntityPlayer player, float partialTicks) {
        if (modelBipedMain == null) return;
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.push();
        try {
            float pt = partialTicks;
            org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.translate(0.0F, 0.0F, 0.125F);
            double dx = EntityPlayer.mcc$get$field_71091_bM(player) + (EntityPlayer.mcc$get$field_71094_bP(player) - EntityPlayer.mcc$get$field_71091_bM(player)) * pt
                    - (EntityPlayer.mcc$get$prevPosX(player) + (EntityPlayer.mcc$get$posX(player) - EntityPlayer.mcc$get$prevPosX(player)) * pt);
            double dy = mcc$cloakFall(player, pt);
            double dz = EntityPlayer.mcc$get$field_71097_bO(player) + (EntityPlayer.mcc$get$field_71085_bR(player) - EntityPlayer.mcc$get$field_71097_bO(player)) * pt
                    - (EntityPlayer.mcc$get$prevPosZ(player) + (EntityPlayer.mcc$get$posZ(player) - EntityPlayer.mcc$get$prevPosZ(player)) * pt);
            float yaw = EntityPlayer.mcc$get$prevRenderYawOffset(player) + (EntityPlayer.mcc$get$renderYawOffset(player) - EntityPlayer.mcc$get$prevRenderYawOffset(player)) * pt;
            double sin = net.minecraft.util.Mth.sin(yaw * (float) Math.PI / 180.0F);
            double cos = -net.minecraft.util.Mth.cos(yaw * (float) Math.PI / 180.0F);
            float lift = (float) dy * 10.0F;
            if (lift < -6.0F) lift = -6.0F;
            if (lift > 32.0F) lift = 32.0F;
            float swing = (float) (dx * sin + dz * cos) * 100.0F;
            float side = (float) (dx * cos - dz * sin) * 100.0F;
            if (swing < 0.0F) swing = 0.0F;
            float bob = EntityPlayer.mcc$get$prevCameraYaw(player) + (EntityPlayer.mcc$get$cameraYaw(player) - EntityPlayer.mcc$get$prevCameraYaw(player)) * pt;
            lift += net.minecraft.util.Mth.sin((EntityPlayer.mcc$get$prevDistanceWalkedModified(player)
                    + (EntityPlayer.mcc$get$distanceWalkedModified(player) - EntityPlayer.mcc$get$prevDistanceWalkedModified(player)) * pt) * 6.0F) * 32.0F * bob;
            if (player.mcc$entity instanceof net.minecraft.world.entity.player.Player p ? p.isCrouching() : player.isSneaking()) lift += 25.0F;
            org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.rotate(6.0F + swing / 2.0F + lift, 1.0F, 0.0F, 0.0F);
            org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.rotate(side / 2.0F, 0.0F, 0.0F, 1.0F);
            org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.rotate(-side / 2.0F, 0.0F, 1.0F, 0.0F);
            org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.rotate(180.0F, 0.0F, 1.0F, 0.0F);
            modelBipedMain.renderCloak(0.0625F);
        } finally {
            org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.pop();
        }
    }

    @Override
    protected void renderEquippedItems(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity, float partialTicks) {
        if (entity instanceof legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer p) renderEquippedItems(p, partialTicks);
        else super.renderEquippedItems(entity, partialTicks);
    }

    protected ResourceLocation getEntityTexture(legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer player) {
        return player.getLocationSkin();
    }

    /**
     * The armour passes (0 helmet .. 3 boots): binds the worn piece's texture and shows the matching parts of the armour
     * model (leggings use the thinner one). 15 for an enchanted piece (1.7.10 drew the glint then), 1 otherwise, -1 for none.
     */
    protected int shouldRenderPass(legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer player, int pass, float partialTicks) {
        if (mcc$additionsOnly) return -1;  // the game's armour layer drew it
        legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack = player.inventory.armorItemInSlot(3 - pass);
        // Forge: a SetArmorModel handler may answer for the whole pass (0: nothing is drawn for the piece), an empty one too
        int answer = org.kylebeep.legacyconnector.v1_7_10.client.ClientEvents1710.armorPass(player, this, 3 - pass, partialTicks, stack);
        if (answer != -1) return answer;
        if (stack == null || !(stack.getItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemArmor)) return -1;
        bindTexture(RenderBiped.getArmorResource(player, stack, pass, null));
        ModelBiped model = pass == 2 ? modelArmor : modelArmorChestplate;
        model.bipedHead.showModel = pass == 0;
        model.bipedHeadwear.showModel = pass == 0;
        model.bipedBody.showModel = pass == 1 || pass == 2;
        model.bipedRightArm.showModel = pass == 1;
        model.bipedLeftArm.showModel = pass == 1;
        model.bipedRightLeg.showModel = pass == 2 || pass == 3;
        model.bipedLeftLeg.showModel = pass == 2 || pass == 3;
        // Forge: the item's own armour model replaces the vanilla one; its texture (64x64 for many) only fits that model
        model = legacyconnector.v1_7_10.net.minecraftforge.client.ForgeHooksClient.getArmorModel(player, stack, pass, model);
        model.onGround = mainModel.onGround;
        model.isRiding = mainModel.isRiding;
        model.isChild = mainModel.isChild;
        model.heldItemRight = modelBipedMain.heldItemRight;
        model.heldItemLeft = modelBipedMain.heldItemLeft;
        model.isSneak = modelBipedMain.isSneak;
        model.aimedBow = modelBipedMain.aimedBow;
        setRenderPassModel(model);
        int color = ((legacyconnector.v1_7_10.net.minecraft.item.ItemArmor) stack.getItem()).getColor(stack);
        if (color != -1) {
            // dyed (leather) armour: tinted, and its undyed overlay drawn over it (func_82408_c)
            org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.color3(org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.ARMOR_COLOR[0], (color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F);
            return stack.isItemEnchanted() ? 31 : 16;
        }
        org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.color3(org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.ARMOR_COLOR[1], 1.0F, 1.0F, 1.0F);
        return stack.isItemEnchanted() ? 15 : 1;
    }

    @Override
    protected int shouldRenderPass(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity, int pass, float partialTicks) {
        return entity instanceof legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer p ? shouldRenderPass(p, pass, partialTicks) : -1;
    }

    /** The second layer of an armour pass: the undyed overlay of dyed (leather) armour. */
    protected void func_82408_c(legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer player, int pass, float partialTicks) {
        legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack = player.inventory.armorItemInSlot(3 - pass);
        if (stack != null && stack.getItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemArmor) {
            bindTexture(RenderBiped.getArmorResource(player, stack, pass, "overlay"));
            org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.color3(org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.ARMOR_OVERLAY_COLOR, 1.0F, 1.0F, 1.0F);
        }
    }

    @Override
    protected void func_82408_c(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity, int pass, float partialTicks) {
        if (entity instanceof legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer p) func_82408_c(p, pass, partialTicks);
    }

    /** {@link #func_82408_c} for the armour passes of a player the game's own renderer draws. */
    public final void mcc$secondLayer(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase player, int pass, float partialTicks) {
        func_82408_c(player, pass, partialTicks);
    }

    /** Players are drawn at 15/16 of the model size. */
    protected void preRenderCallback(legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer player, float partialTicks) {
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glScalef(0.9375F, 0.9375F, 0.9375F);
    }

    @Override
    protected void preRenderCallback(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity, float partialTicks) {
        if (entity instanceof legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer p) preRenderCallback(p, partialTicks);
    }

    /** A sleeping player lies along its bed; otherwise the living rotation (body yaw, death roll). */
    protected void rotateCorpse(legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer player, float age, float bodyYaw, float partialTicks) {
        if (org.kylebeep.legacyconnector.v1_6_4.bridge.RenderPlayerHooks.takes(this, org.kylebeep.legacyconnector.v1_6_4.bridge.RenderPlayerHooks.Step.ROTATE)) org.kylebeep.legacyconnector.v1_6_4.bridge.RenderPlayerHooks.rotate(this, player, age, bodyYaw, partialTicks);
        else mcc$ownRotate(player, age, bodyYaw, partialTicks);
    }

    public void mcc$ownRotate(EntityPlayer player, float age, float bodyYaw, float partialTicks) {
        var modern = player.mcc$entity instanceof net.minecraft.world.entity.LivingEntity l ? l : null;
        var bed = modern == null ? null : modern.getBedOrientation();
        if (player.isEntityAlive() && player.isPlayerSleeping() && bed != null) {
            float degrees = switch (bed) {
                case SOUTH -> 90.0F;
                case NORTH -> 270.0F;
                case EAST -> 180.0F;
                default -> 0.0F;
            };
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glRotatef(degrees, 0.0F, 1.0F, 0.0F);
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glRotatef(getDeathMaxRotation(player), 0.0F, 0.0F, 1.0F);
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glRotatef(270.0F, 0.0F, 1.0F, 0.0F);
        } else {
            super.rotateCorpse(player, age, bodyYaw, partialTicks);
        }
    }

    @Override
    protected void rotateCorpse(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity, float age, float bodyYaw, float partialTicks) {
        if (entity instanceof legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer p) rotateCorpse(p, age, bodyYaw, partialTicks);
        else super.rotateCorpse(entity, age, bodyYaw, partialTicks);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return entity instanceof legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer p ? getEntityTexture(p) : STEVE;
    }

    // Members125 batch 3

    /** 1.2.5 {@code renderSpecials(player, partialTicks)}: the cape, helmet and held item (1.3: {@code renderEquippedItems}). */
    public void renderSpecials(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, float partialTicks) {
        renderEquippedItems(player, partialTicks);
    }

    /** 1.2.5 {@code rotatePlayer(player, age, bodyYaw, partialTicks)} (1.3: {@code rotateCorpse}). */
    public void rotatePlayer(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, float age, float bodyYaw, float partialTicks) {
        rotateCorpse(player, age, bodyYaw, partialTicks);
    }

    /** 1.2.5 {@code renderPlayer(player, x, y, z, yaw, partialTicks)} (1.3: {@code doRender}). */
    public void renderPlayer(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, double x, double y, double z, float yaw, float partialTicks) {
        doRender(player, x, y, z, yaw, partialTicks);
    }

    /** 1.2.5 {@code renderPlayerSleep(player, x, y, z)}: moves the model to where the player lies in a bed (the bed offset is part of the modern pose). */
    public void renderPlayerSleep(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, double x, double y, double z) {
        renderLivingAt(player, x, y, z);
    }

    /** For the 1.6.4 facade: the inherited protected fields. */
    public RenderManager mcc$renderManager() {
        return renderManager;
    }

    public void mcc$setMainModel(legacyconnector.v1_7_10.net.minecraft.client.model.ModelBase model) {
        mainModel = model;
    }

    public void mcc$setShadowSize(float size) {
        shadowSize = size;
    }

    /**
     * The game's modern renderer draws the name over a player it draws, this one over a player it draws instead: as for every living entity, or with
     * {@link #renderName} for the hook API's add-ons and a mod's subclass that has a {@code renderName} of its own.
     */
    @Override
    protected void passSpecialRender(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity, double x, double y, double z) {
        super.passSpecialRender(entity, x, y, z);
        if (mcc$namesHere(entity) || mcc$isTagHidden(entity)) return;
        if (!mcc$additionsOnly) mcc$ownTag(entity);
        renderName((EntityPlayer) entity, x, y, z);
    }

    @Override
    protected boolean mcc$namesHere(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity) {
        return !(entity instanceof EntityPlayer) || !OWN_NAME.get(getClass()) && !org.kylebeep.legacyconnector.v1_6_4.bridge.RenderPlayerHooks.drawsPlayers(this);
    }

    /** Subclasses with a {@code renderName(player, x, y, z)} of their own. */
    private static final ClassValue<Boolean> OWN_NAME = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            var found = org.kylebeep.legacyconnector.util.OwnMethods.find(type, "renderName",
                    java.lang.invoke.MethodType.methodType(void.class, EntityPlayer.class, double.class, double.class, double.class));
            return found != null && found.declaredBy() != RenderPlayer.class;
        }
    };

    /** Until 1.4.7: the name over the player's head (1.5 made it a step of every living entity's renderer). */
    protected void renderName(EntityPlayer player, double x, double y, double z) {
        if (org.kylebeep.legacyconnector.v1_6_4.bridge.RenderPlayerHooks.takes(this, org.kylebeep.legacyconnector.v1_6_4.bridge.RenderPlayerHooks.Step.NAME)) org.kylebeep.legacyconnector.v1_6_4.bridge.RenderPlayerHooks.name(this, player, x, y, z);
        else mcc$ownName(player, x, y, z);
    }

    /**
     * 1.4.7's name tag: none with the HUD off, over the camera's own player or an invisible one; in sight for 64 blocks. A sneaking player's is seen for 32, only
     * faint and not through walls; a sleeping one's lies lower. Nothing while the game draws the player and its tag.
     */
    public void mcc$ownName(EntityPlayer player, double x, double y, double z) {
        if (mcc$additionsOnly || player == null || !legacyconnector.v1_7_10.net.minecraft.client.Minecraft.isGuiEnabled()) return;
        RenderManager manager = renderManager != null ? renderManager : RenderManager.instance;
        if (player == manager.livingPlayer || player.isInvisible()) return;
        double range = player.isSneaking() ? NAME_TAG_RANGE_SNEAK : NAME_TAG_RANGE; // Forge's, which mods change
        if (manager.livingPlayer != null && player.getDistanceSqToEntity(manager.livingPlayer) >= range * range) return;
        String name = player.getCommandSenderName();
        if (!player.isSneaking()) {
            renderLivingLabel(player, name, x, player.isPlayerSleeping() ? y - 1.5 : y, z, 64);
            return;
        }
        var font = getFontRendererFromRenderManager();
        int half = font.getStringWidth(name) / 2;
        float scale = 0.016666668F * 1.6F;
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glPushMatrix();
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glTranslatef((float) x, (float) y + 2.3F, (float) z);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glNormal3f(0.0F, 1.0F, 0.0F);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glRotatef(-manager.playerViewY, 0.0F, 1.0F, 0.0F);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glRotatef(manager.playerViewX, 1.0F, 0.0F, 0.0F);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glScalef(-scale, -scale, scale);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDisable(2896);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glTranslatef(0.0F, 0.25F / scale, 0.0F);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDepthMask(false);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glEnable(3042);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glBlendFunc(770, 771);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDisable(3553);
        var plate = legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator.mcc$get$instance();
        plate.startDrawingQuads();
        plate.setColorRGBA_F(0.0F, 0.0F, 0.0F, 0.25F);
        plate.addVertex(-half - 1, -1.0, 0.0);
        plate.addVertex(-half - 1, 8.0, 0.0);
        plate.addVertex(half + 1, 8.0, 0.0);
        plate.addVertex(half + 1, -1.0, 0.0);
        plate.draw();
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glEnable(3553);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDepthMask(true);
        font.drawString(name, -half, 0, 0x20FFFFFF);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glEnable(2896);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDisable(3042);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glPopMatrix();
    }
}
