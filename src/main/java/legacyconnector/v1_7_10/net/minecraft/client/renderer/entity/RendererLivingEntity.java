package legacyconnector.v1_7_10.net.minecraft.client.renderer.entity;

import legacyconnector.v1_7_10.net.minecraft.client.model.ModelBase;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * Legacy living-entity renderer: sets up the 1.7.10 model space (body rotation, the -1 scale flip, the 1.5 block
 * model offset), feeds the model the interpolated animation values and renders it plus its render passes.
 */
public abstract class RendererLivingEntity extends Render {
    /** Forge 1.7.10: how far name tags show (mods hide or extend them). */
    public static float NAME_TAG_RANGE = 64.0F;
    public static float NAME_TAG_RANGE_SNEAK = 32.0F;
    private static final legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation RES_ITEM_GLINT = new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation("textures/misc/enchanted_item_glint.png");
    private static final java.util.Set<String> WARNED = java.util.concurrent.ConcurrentHashMap.newKeySet();
    protected ModelBase mainModel;
    protected ModelBase renderPassModel;

    public RendererLivingEntity(ModelBase model, float shadowSize) {
        this.mainModel = model;
        this.shadowSize = shadowSize;
    }

    public void setRenderPassModel(ModelBase model) {
        this.renderPassModel = model;
    }

    public ModelBase mcc$renderPassModel() {
        return renderPassModel;
    }

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        doRender((EntityLivingBase) entity, x, y, z, yaw, partialTicks);
    }

    public void doRender(EntityLivingBase entity, double x, double y, double z, float yaw, float partialTicks) {
        var start = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.LIVING_RENDER_START;
        if (start.active()) start.fire(this, entity, x, y, z, yaw, partialTicks);
        LivingEntity m = entity.mcc$entity instanceof LivingEntity l ? l : null;
        if (m == null) {
            // made without a world, only to be drawn: what this renderer would show is what the game's shows
            if (entity.mcc$entity == null && mcc$stock()) RenderModernEntity.INSTANCE.doRender(entity, x, y, z, yaw, partialTicks);
            return;
        }
        if (mcc$postsLivingEvents()) mcc$betweenLivingEvents(this, entity, x, y, z, () -> mcc$drawLiving(entity, m, x, y, z, partialTicks));
        else mcc$drawLiving(entity, m, x, y, z, partialTicks);
    }

    /** Whether this draw posts RenderLivingEvent (false when the game's own renderer draws the entity too and its event is passed on). */
    protected boolean mcc$postsLivingEvents() {
        return true;
    }

    /**
     * Forge 1.7.10 posted RenderLivingEvent around every draw of this method, also for one a mod asks for itself (a player in a GUI, on a block).
     * No modern living renderer runs here, so no modern event stands for it. Handlers pair the two (state pushed in Pre, popped in Post): Forge caught
     * a failing draw before it posted Post, so Post follows every draw that Pre did not cancel.
     */
    static void mcc$betweenLivingEvents(RendererLivingEntity renderer, EntityLivingBase entity, double x, double y, double z, Runnable draw) {
        var bus = legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
        if (bus.mcc$hasListeners(legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderLivingEvent.Pre.class)
                && bus.post(new legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderLivingEvent.Pre(entity, renderer, x, y, z))) return;
        try {
            draw.run();
        } finally {
            if (bus.mcc$hasListeners(legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderLivingEvent.Post.class)) {
                bus.post(new legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderLivingEvent.Post(entity, renderer, x, y, z));
            }
        }
    }

    private void mcc$drawLiving(EntityLivingBase entity, LivingEntity m, double x, double y, double z, float partialTicks) {
        if (mainModel == null) {
            // A vanilla renderer the shim has no model for (a mod extends it): nothing can be drawn, but the game goes on.
            if (WARNED.add(getClass().getName())) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Render").warn("The entity renderer {} has no model (its vanilla base class is not ported)", getClass().getName());
            return;
        }
        int cull = RenderContext.saveCull();
        RenderContext.setCull(false); // doRender switched culling off around the entity and what it holds (an item that draws an entity culls)
        RenderContext.push();
        try {
            mainModel.onGround = renderSwingProgress(entity, partialTicks);
            if (renderPassModel != null) renderPassModel.onGround = mainModel.onGround;
            mainModel.isRiding = m.isPassenger() && (m.getVehicle() == null || m.getVehicle().shouldRiderSit());
            mainModel.isChild = m.isBaby();
            if (renderPassModel != null) {
                renderPassModel.isRiding = mainModel.isRiding;
                renderPassModel.isChild = mainModel.isChild;
            }
            float bodyYaw = Mth.rotLerp(partialTicks, m.yBodyRotO, m.yBodyRot);
            float headYaw = Mth.rotLerp(partialTicks, m.yHeadRotO, m.yHeadRot);
            float pitch = Mth.lerp(partialTicks, m.xRotO, m.getXRot());
            // 1.7.10: a seated rider's body follows its mount's, never more than 85 degrees from its head
            if (mainModel.isRiding && m.getVehicle() instanceof LivingEntity mount) {
                float turn = Mth.clamp(Mth.wrapDegrees(headYaw - Mth.rotLerp(partialTicks, mount.yBodyRotO, mount.yBodyRot)), -85.0F, 85.0F);
                bodyYaw = headYaw - turn;
                if (turn * turn > 2500.0F) bodyYaw += turn * 0.2F;
            }
            renderLivingAt(entity, x, y, z);
            var placed = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.LIVING_PLACED;
            if (placed.active()) placed.fire(entity);
            float age = handleRotationFloat(entity, partialTicks);
            rotateCorpse(entity, age, bodyYaw, partialTicks);
            float scale = 0.0625F;
            RenderContext.scale(-1.0F, -1.0F, 1.0F);
            preRenderCallback(entity, partialTicks);
            RenderContext.translate(0.0F, -24.0F * scale - 0.0078125F, 0.0F);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            float swingAmount = m.walkAnimation.speed(partialTicks);
            float swing = m.walkAnimation.position(partialTicks);
            if (m.isBaby()) swing *= 3.0F;
            if (swingAmount > 1.0F) swingAmount = 1.0F;
            mainModel.setLivingAnimations(entity, swing, swingAmount, partialTicks);
            // the old game drew the model and the tinted passes once more in red while the entity was hurt, and in the colour; here both are mixed in as they are drawn
            int tint = getColorMultiplier(entity, m.getLightLevelDependentMagicValue(), partialTicks);
            boolean hurt = m.hurtTime > 0 || m.deathTime > 0;
            boolean tinted = RenderContext.beginTint(tint, hurt);
            try {
                renderModel(entity, swing, swingAmount, age, headYaw - bodyYaw, pitch, scale);
            } finally {
                if (tinted) RenderContext.endTint();
            }
            for (int pass = 0; pass < 4; pass++) {
                boolean passTinted = tinted && inheritRenderPass(entity, pass, partialTicks) >= 0 && RenderContext.beginTint(tint, hurt);
                int result;
                try {
                    result = shouldRenderPass(entity, pass, partialTicks);
                    if (result > 0 && renderPassModel != null) {
                        renderPassModel.setLivingAnimations(entity, swing, swingAmount, partialTicks);
                        mcc$passRender(0, entity, swing, swingAmount, age, headYaw - bodyYaw, pitch, scale);
                    }
                } finally {
                    if (passTinted) RenderContext.endTint();
                }
                if (result > 0 && renderPassModel != null) {
                    mcc$finishPass(result, entity, pass, swing, swingAmount, age, headYaw - bodyYaw, pitch, scale, partialTicks);
                }
            }
            GL11.glDepthMask(true);
            renderEquippedItems(entity, partialTicks);
        } finally {
            RenderContext.pop();
            RenderContext.restoreCull(cull);
        }
        mcc$specials = false;
        passSpecialRender(entity, x, y, z);
        if (!mcc$specials) mcc$ownTag(entity); // the renderer replaced the step that drew the name tag
    }

    /**
     * What 1.7.10 did after the first draw of a render pass. It reads the result as flags: 16 in the high nibble = func_82408_c (colour/overlay
     * hook) and one more draw, 15 in the low bits = the pass again with the enchantment glint. Whatever blending the pass asked for ends here:
     * the next pass and the held item are solid again.
     */
    void mcc$finishPass(int result, EntityLivingBase entity, int pass, float swing, float swingAmount, float age, float headYaw, float pitch, float scale,
            float partialTicks) {
        if ((result & 240) == 16) {
            func_82408_c(entity, pass, partialTicks);
            mcc$passRender(1, entity, swing, swingAmount, age, headYaw, pitch, scale);
        }
        if ((result & 15) == 15) renderPassGlint(entity, swing, swingAmount, age, headYaw, pitch, scale, partialTicks);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
    }

    /** Whether the game's own {@code passSpecialRender} ran in the draw that is under way (render thread only). */
    private static boolean mcc$specials;

    /** 1.7.10's glint: the pass model drawn twice more with the scrolling enchantment texture, additive, depth EQUAL. */
    private void renderPassGlint(EntityLivingBase entity, float swing, float swingAmount, float age, float headYaw, float pitch, float scale, float partialTicks) {
        float t = (entity.mcc$entity == null ? 0 : entity.mcc$entity.tickCount) + partialTicks; // every frame, not 20 steps a second
        bindTexture(RES_ITEM_GLINT);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glEnable(3042);
        org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.color4(org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.LIVING_COLOR[0],
                0.5F, 0.5F, 0.5F, 1.0F);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDepthFunc(514);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDepthMask(false);
        for (int k = 0; k < 2; k++) {
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDisable(2896);
            // 1.7.10's glint layer colour: (0.5, 0.25, 0.8) times 0.76
            org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.color4(org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.LIVING_COLOR[1],
                    0.38F, 0.19F, 0.608F, 1.0F);
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glBlendFunc(768, 1);
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glMatrixMode(5890);
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glLoadIdentity();
            RenderContext.scale(0.33333334F, 0.33333334F, 0.33333334F);
            RenderContext.rotate(30.0F - k * 60.0F, 0.0F, 0.0F, 1.0F);
            RenderContext.translate(0.0F, t * (0.001F + k * 0.003F) * 20.0F, 0.0F);
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glMatrixMode(5888);
            mcc$passRender(2, entity, swing, swingAmount, age, headYaw, pitch, scale);
        }
        org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.color4(org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.LIVING_COLOR[2],
                1.0F, 1.0F, 1.0F, 1.0F);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glMatrixMode(5890);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glLoadIdentity();
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glMatrixMode(5888);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glEnable(2896);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glBlendFunc(770, 771);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDepthMask(true);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDepthFunc(515);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDisable(3042);
    }

    /**
     * One of 1.7.10's render pass model draws ({@code call}: 0 the pass, 1 its second layer, 2 the glint), or the coremod hooks that stand in for it
     * ({@code CoremodSites.Client.PASS_MODEL_RENDER}).
     */
    private void mcc$passRender(int call, EntityLivingBase entity, float swing, float swingAmount, float age, float headYaw, float pitch, float scale) {
        var site = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.PASS_MODEL_RENDER[call];
        if (site.active() && site.stands(renderPassModel, entity, swing, swingAmount, age, headYaw, pitch, scale, this, call)) return;
        renderPassModel.render(entity, swing, swingAmount, age, headYaw, pitch, scale);
    }

    /**
     * 1.7.10's model draw: a visible entity is drawn; an invisible one the viewing player may still see (a teammate who sees friendly
     * invisibles) is drawn see-through (alpha 0.15, blended, no depth writes); for anyone else only the model's pose is set.
     */
    /** How many see-through draws {@link #renderModel} made (diagnostics; scenarios read it). */
    public static int mcc$seeThroughDraws;

    protected void renderModel(EntityLivingBase entity, float swing, float swingAmount, float age, float headYaw, float pitch, float scale) {
        bindEntityTexture(entity);
        if (!entity.isInvisible()) {
            mainModel.render(entity, swing, swingAmount, age, headYaw, pitch, scale);
            return;
        }
        var viewer = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$thePlayer(legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft());
        if (viewer == null || entity.isInvisibleToPlayer(viewer)) {
            mainModel.setRotationAngles(swing, swingAmount, age, headYaw, pitch, scale, entity);
            return;
        }
        mcc$seeThroughDraws++;
        RenderContext.push();
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glColor4f(1.0F, 1.0F, 1.0F, 0.15F);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDepthMask(false);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glEnable(3042);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glBlendFunc(770, 771);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glAlphaFunc(516, 0.003921569F);
        try {
            mainModel.render(entity, swing, swingAmount, age, headYaw, pitch, scale);
        } finally {
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDisable(3042);
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glAlphaFunc(516, 0.1F);
            RenderContext.pop();
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDepthMask(true);
        }
    }

    protected void renderLivingAt(EntityLivingBase entity, double x, double y, double z) {
        RenderContext.translate(x, y, z);
    }

    /** The name over an entity that does not sneak ({@code func_96449_a}): lower over one that sleeps. The player renderer puts a score below it. */
    protected void renderOffsetLivingLabel(EntityLivingBase entity, double x, double y, double z, String text, float scale, double distance) {
        renderLivingLabel(entity, text, x, entity.isPlayerSleeping() ? y - 1.5D : y, z, 64);
    }

    protected void rotateCorpse(EntityLivingBase entity, float age, float bodyYaw, float partialTicks) {
        RenderContext.rotate(180.0F - bodyYaw, 0.0F, 1.0F, 0.0F);
        int deathTime = entity.mcc$entity instanceof LivingEntity l ? l.deathTime : 0;
        if (deathTime > 0) {
            float f = (deathTime + partialTicks - 1.0F) / 20.0F * 1.6F;
            f = Math.min(1.0F, (float) Math.sqrt(f));
            RenderContext.rotate(f * getDeathMaxRotation(entity), 0.0F, 0.0F, 1.0F);
        } else {
            // 1.7.10's name joke: upside down (a player only while showing the cape)
            String name = legacyconnector.v1_7_10.net.minecraft.util.EnumChatFormatting.getTextWithoutFormattingCodes(entity.getCommandSenderName());
            if (("Dinnerbone".equals(name) || "Grumm".equals(name))
                    && !(entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player && player.getHideCape())) {
                GL11.glTranslatef(0.0F, legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$height(entity) + 0.1F, 0.0F);
                GL11.glRotatef(180.0F, 0.0F, 0.0F, 1.0F);
            }
        }
    }

    protected float renderSwingProgress(EntityLivingBase entity, float partialTicks) {
        return entity.mcc$entity instanceof LivingEntity l ? l.getAttackAnim(partialTicks) : 0.0F;
    }

    protected float handleRotationFloat(EntityLivingBase entity, float partialTicks) {
        return (entity.mcc$entity == null ? 0 : entity.mcc$entity.tickCount) + partialTicks;
    }

    protected void renderEquippedItems(EntityLivingBase entity, float partialTicks) {
    }

    /**
     * Draws the arrows stuck in the entity (players call it from their equipped items): each at a random point of a random
     * box of the main model, pointing out of it (the same points every frame, seeded by the entity id).
     */
    protected void renderArrowsStuckInEntity(EntityLivingBase entity, float partialTicks) {
        int count = entity.getArrowCountInEntity();
        if (count <= 0 || mainModel == null || mainModel.boxList.isEmpty()) return;
        java.util.Random random = new java.util.Random(entity.getEntityId());
        bindTexture(RenderArrow.arrowTextures);
        for (int i = 0; i < count; ++i) {
            RenderContext.push();
            try {
                legacyconnector.v1_7_10.net.minecraft.client.model.ModelRenderer part = mainModel.getRandomModelBox(random);
                if (part.cubeList.isEmpty()) continue;
                var box = (legacyconnector.v1_7_10.net.minecraft.client.model.ModelBox) part.cubeList.get(random.nextInt(part.cubeList.size()));
                part.postRender(0.0625F);
                float fx = random.nextFloat(), fy = random.nextFloat(), fz = random.nextFloat();
                RenderContext.translate((box.posX1 + (box.posX2 - box.posX1) * fx) / 16.0F, (box.posY1 + (box.posY2 - box.posY1) * fy) / 16.0F,
                        (box.posZ1 + (box.posZ2 - box.posZ1) * fz) / 16.0F);
                fx = -(fx * 2.0F - 1.0F);
                fy = -(fy * 2.0F - 1.0F);
                fz = -(fz * 2.0F - 1.0F);
                float horizontal = (float) Math.sqrt(fx * fx + fz * fz);
                float yaw = (float) (Math.atan2(fx, fz) * 180.0D / Math.PI);
                float pitch = (float) (Math.atan2(fy, horizontal) * 180.0D / Math.PI);
                // as RenderArrow places an arrow with these angles at the box point
                RenderContext.rotate(yaw - 90.0F, 0.0F, 1.0F, 0.0F);
                RenderContext.rotate(pitch, 0.0F, 0.0F, 1.0F);
                RenderArrow.mcc$drawArrow();
            } finally {
                RenderContext.pop();
            }
        }
    }

    /** Whether a tinted entity's pass is tinted too (0 or more). */
    protected int inheritRenderPass(EntityLivingBase entity, int pass, float partialTicks) {
        return shouldRenderPass(entity, pass, partialTicks);
    }

    protected int shouldRenderPass(EntityLivingBase entity, int pass, float partialTicks) {
        return -1;
    }

    protected void func_82408_c(EntityLivingBase entity, int pass, float partialTicks) {
    }

    protected float getDeathMaxRotation(EntityLivingBase entity) {
        return 90.0F;
    }

    /** An ARGB colour laid over the model (a creeper's flash); without alpha none. */
    protected int getColorMultiplier(EntityLivingBase entity, float brightness, float partialTicks) {
        return 0;
    }

    protected void preRenderCallback(EntityLivingBase entity, float partialTicks) {
    }

    /**
     * The step after the model: the name over the entity, between its events (neither when the game draws the entity too, with its own tag and events). The
     * game adds no tag of its own to what is drawn here, whether {@link #canRenderName} said yes or no.
     */
    protected void passSpecialRender(EntityLivingBase entity, double x, double y, double z) {
        mcc$specials = true;
        if (!mcc$postsLivingEvents()) return;
        mcc$ownTag(entity);
        mcc$tagHidden = mcc$specialsRefused(this, entity, x, y, z) ? entity : null;
        if (mcc$tagHidden != null) return;
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        // the calls stand in this method, as in 1.7.10: a mod's mixin looks for them here
        if (mcc$namesHere(entity) && org.kylebeep.legacyconnector.client.HostedNames.shown(entity.mcc$entity, canRenderName(entity))) {
            RenderManager manager = renderManager != null ? renderManager : RenderManager.instance;
            float scale = 0.016666668F * 1.6F;
            double distance = manager.livingPlayer == null ? 0.0D : entity.getDistanceSqToEntity(manager.livingPlayer);
            float range = entity.isSneaking() ? NAME_TAG_RANGE_SNEAK : NAME_TAG_RANGE;
            if (distance < range * range) {
                String name = org.kylebeep.legacyconnector.client.HostedNames.text(entity.mcc$entity, entity.getFormattedCommandSenderName().getFormattedText());
                if (entity.isSneaking()) mcc$faintName(manager, entity, x, y, z, name, scale);
                else renderOffsetLivingLabel(entity, x, y, z, name, scale, distance);
            }
        }
        mcc$specialsDone(this, entity, x, y, z);
    }

    /** Whether the name is drawn in this step (older player renderers had a step of its own for it). */
    protected boolean mcc$namesHere(EntityLivingBase entity) {
        return true;
    }

    /** Who sneaks has a faint name, a little lower and not through walls. */
    private void mcc$faintName(RenderManager manager, EntityLivingBase entity, double x, double y, double z, String name, float scale) {
        var font = getFontRendererFromRenderManager();
        GL11.glPushMatrix();
        GL11.glTranslatef((float) x, (float) y + Entity.mcc$get$height(entity) + 0.5F, (float) z);
        GL11.glNormal3f(0.0F, 1.0F, 0.0F);
        GL11.glRotatef(-manager.playerViewY, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(manager.playerViewX, 1.0F, 0.0F, 0.0F);
        GL11.glScalef(-scale, -scale, scale);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glTranslatef(0.0F, 0.25F / scale, 0.0F);
        GL11.glDepthMask(false);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        var plate = legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator.mcc$get$instance();
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        plate.startDrawingQuads();
        int half = font.getStringWidth(name) / 2;
        plate.setColorRGBA_F(0.0F, 0.0F, 0.0F, 0.25F);
        plate.addVertex(-half - 1, -1.0D, 0.0D);
        plate.addVertex(-half - 1, 8.0D, 0.0D);
        plate.addVertex(half + 1, 8.0D, 0.0D);
        plate.addVertex(half + 1, -1.0D, 0.0D);
        plate.draw();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDepthMask(true);
        font.drawString(name, -half, 0, 0x20FFFFFF);
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glPopMatrix();
    }

    /** One of 1.7.10's own renderers with models of its own: it shows what the game's shows. */
    @Override
    public boolean mcc$stock() {
        return super.mcc$stock() && mcc$stock(mainModel) && mcc$stock(renderPassModel);
    }

    private static boolean mcc$stock(ModelBase model) {
        return model == null || model.getClass().getName().startsWith("legacyconnector.");
    }

    /** The entity last drawn here whose name tag a RenderLivingEvent.Specials.Pre handler took over (render thread only). */
    private static EntityLivingBase mcc$tagHidden;
    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(() -> mcc$tagHidden = null);
    }

    /** Whether a handler hid the name tag in the draw of the entity that is under way (for the player renderer that draws its own). */
    static boolean mcc$isTagHidden(EntityLivingBase entity) {
        return mcc$tagHidden != null && mcc$tagHidden == entity;
    }

    /** RenderLivingEvent.Specials.Pre; returns whether it was cancelled, which leaves out the step and Post. */
    static boolean mcc$specialsRefused(RendererLivingEntity renderer, EntityLivingBase entity, double x, double y, double z) {
        var bus = legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
        return bus.mcc$hasListeners(legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderLivingEvent.Specials.Pre.class)
                && bus.post(new legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderLivingEvent.Specials.Pre(entity, renderer, x, y, z));
    }

    /** RenderLivingEvent.Specials.Post. */
    private static void mcc$specialsDone(RendererLivingEntity renderer, EntityLivingBase entity, double x, double y, double z) {
        var bus = legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
        if (bus.mcc$hasListeners(legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderLivingEvent.Specials.Post.class)) {
            bus.post(new legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderLivingEvent.Specials.Post(entity, renderer, x, y, z));
        }
    }

    /** Whether a handler hid the name tag in the draw of this entity that just ended; asked once per draw. */
    public static boolean mcc$takeTagHidden(LivingEntity entity) {
        EntityLivingBase hidden = mcc$tagHidden;
        mcc$tagHidden = null;
        return hidden != null && hidden.mcc$entity == entity;
    }

    /** 1.7.10 {@code func_110813_b}/{@code canRenderName}: whether the entity's name tag is drawn (HUD on, not the camera player, visible, not ridden). */
    protected boolean canRenderName(EntityLivingBase entity) {
        return entity != null && entity.mcc$entity != null && ClientView.canRenderName(entity.mcc$entity);
    }

    /** Whether the crosshair is on the entity (1.7.10 kept it in {@code RenderManager.field_147941_i}). */
    static boolean mcc$lookedAt(EntityLivingBase entity) {
        return entity.mcc$entity != null && ClientView.lookedAt(entity.mcc$entity);
    }

    /**
     * Client-only code in its own class: passing {@code mc.player} (a LocalPlayer) as a Player makes the verifier load LocalPlayer with this
     * class, and 1.6.4 mods construct their renderers in preInit on dedicated servers too (Michael's World was skipped there).
     */
    @net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
    private static final class ClientView {
        static boolean lookedAt(net.minecraft.world.entity.Entity e) {
            return e == net.minecraft.client.Minecraft.getInstance().crosshairPickEntity;
        }

        static boolean canRenderName(net.minecraft.world.entity.Entity e) {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.options.hideGui) return false;
            return e != mc.getCameraEntity() && !e.isInvisibleTo(mc.player) && !e.isVehicle();
        }
    }
}
