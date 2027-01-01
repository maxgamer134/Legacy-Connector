package legacyconnector.v1_12_2.net.minecraft.client.renderer.entity;

import com.google.common.collect.Lists;
import java.nio.FloatBuffer;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.model.ModelBase;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.GLAllocation;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.OpenGlHelper;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerRenderer;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.DynamicTexture;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextFormatting;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122;

/**
 * 1.12.2 living-entity renderer: sets up the model space (position, body rotation and death tilt, the -1 flip and the 1.501 model
 * offset), feeds the model the interpolated animation values and draws it, then its layers. The red hurt tint 1.12 made with a texture
 * combiner ({@link #setBrightness}) is the modern overlay texture here.
 */
public abstract class RenderLivingBase<T extends EntityLivingBase> extends Render<T> {
    private static final Logger LOGGER = LogManager.getLogger();
    private static final DynamicTexture TEXTURE_BRIGHTNESS = null;
    /** Forge: how far away name tags show (blocks), and while the entity sneaks. */
    public static float NAME_TAG_RANGE = 64.0F;
    public static float NAME_TAG_RANGE_SNEAK = 32.0F;
    protected ModelBase mainModel;
    protected FloatBuffer brightnessBuffer = GLAllocation.createDirectFloatBuffer(4);
    protected List<LayerRenderer<T>> layerRenderers = Lists.newArrayList();
    protected boolean renderMarker;

    public RenderLivingBase(RenderManager renderManagerIn, ModelBase modelBaseIn, float shadowSizeIn) {
        super(renderManagerIn);
        this.mainModel = modelBaseIn;
        this.shadowSize = shadowSizeIn;
    }

    public <V extends EntityLivingBase, U extends LayerRenderer<V>> boolean addLayer(U layer) {
        @SuppressWarnings("unchecked")
        LayerRenderer<T> cast = (LayerRenderer<T>) layer;
        return layerRenderers.add(cast);
    }

    /** 1.8.9 (gone in 1.9): takes a layer off the renderer. */
    public <V extends EntityLivingBase, U extends LayerRenderer<V>> boolean removeLayer(U layer) {
        int at = layerRenderers.indexOf(layer);
        if (at < 0) return false;
        layerRenderers.remove(at);
        if (at < mcc$builtInLayers) mcc$builtInLayers--;
        return true;
    }

    public ModelBase getMainModel() {
        return mainModel;
    }

    /** How many layers the renderer had when it was made (vanilla's own); -1 when never marked. */
    private int mcc$builtInLayers = -1;

    /** Marks the layers present now as the renderer's own (called when the layer makes a vanilla renderer). */
    public void mcc$markBuiltIn() {
        mcc$builtInLayers = layerRenderers.size();
    }

    /** The layers mods added to a vanilla renderer after it was made (drawn over the modern entity, see LegacyMobLayer1122). */
    public List<LayerRenderer<T>> mcc$addedLayers() {
        int from = Math.max(mcc$builtInLayers, 0);
        return layerRenderers.size() <= from ? List.of() : layerRenderers.subList(from, layerRenderers.size());
    }

    /** The armour layer the renderer had when it was made, or null (drawn over the modern entity, see MobArmor1122). */
    public LayerRenderer<T> mcc$armorLayer() {
        for (int i = 0; i < Math.min(mcc$builtInLayers, layerRenderers.size()); i++) {
            if (layerRenderers.get(i) instanceof legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerArmorBase<?>) return layerRenderers.get(i);
        }
        return null;
    }

    /** The shortest turn from one angle to the next, interpolated. */
    protected float interpolateRotation(float prevYawOffset, float yawOffset, float partialTicks) {
        float f = yawOffset - prevYawOffset;
        while (f < -180.0F) f += 360.0F;
        while (f >= 180.0F) f -= 360.0F;
        return prevYawOffset + partialTicks * f;
    }

    public void transformHeldFull3DItemLayer() {
    }

    @Override
    public void doRender(T entity, double x, double y, double z, float entityYaw, float partialTicks) {
        // 1.12 posted RenderLivingEvent around every living render; a mod's own mobs are drawn here (their modern renderer is no living
        // renderer, so the modern event is not posted): Techguns cancels it for a mob dying a gore, bio or laser death and draws that itself
        var bus = legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
        if (bus.mcc$hasListeners(legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderLivingEvent.Pre.class)
                && bus.post(new legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderLivingEvent.Pre<>(entity, this, partialTicks, x, y, z))) return;
        mcc$doRender(entity, x, y, z, entityYaw, partialTicks);
        if (bus.mcc$hasListeners(legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderLivingEvent.Post.class)) {
            bus.post(new legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderLivingEvent.Post<>(entity, this, partialTicks, x, y, z));
        }
    }

    private void mcc$doRender(T entity, double x, double y, double z, float entityYaw, float partialTicks) {
        if (mainModel == null) return;
        GlStateManager.pushMatrix();
        GlStateManager.disableCull();
        mainModel.swingProgress = getSwingProgress(entity, partialTicks);
        Entity ridden = entity.getRidingEntity();
        boolean shouldSit = entity.isRiding() && ridden != null && ridden.shouldRiderSit();
        mainModel.isRiding = shouldSit;
        mainModel.isChild = entity.isChild();
        try {
            float bodyYaw = interpolateRotation(EntityLivingBase.mcc$get$prevRenderYawOffset(entity), EntityLivingBase.mcc$get$renderYawOffset(entity), partialTicks);
            float headYaw = interpolateRotation(EntityLivingBase.mcc$get$prevRotationYawHead(entity), EntityLivingBase.mcc$get$rotationYawHead(entity), partialTicks);
            float netHeadYaw = headYaw - bodyYaw;
            if (shouldSit && ridden instanceof EntityLivingBase mount) {
                bodyYaw = interpolateRotation(EntityLivingBase.mcc$get$prevRenderYawOffset(mount), EntityLivingBase.mcc$get$renderYawOffset(mount), partialTicks);
                netHeadYaw = headYaw - bodyYaw;
                float wrapped = MathHelper.wrapDegrees(netHeadYaw);
                if (wrapped < -85.0F) wrapped = -85.0F;
                if (wrapped >= 85.0F) wrapped = 85.0F;
                bodyYaw = headYaw - wrapped;
                if (wrapped * wrapped > 2500.0F) bodyYaw += wrapped * 0.2F;
                netHeadYaw = headYaw - bodyYaw;
            }
            float pitch = Entity.mcc$get$prevRotationPitch(entity) + (Entity.mcc$get$rotationPitch(entity) - Entity.mcc$get$prevRotationPitch(entity)) * partialTicks;
            renderLivingAt(entity, x, y, z);
            float age = handleRotationFloat(entity, partialTicks);
            applyRotations(entity, age, bodyYaw, partialTicks);
            float scale = prepareScale(entity, partialTicks);
            float swingAmount = 0.0F;
            float swing = 0.0F;
            if (!entity.isRiding()) {
                float prev = EntityLivingBase.mcc$get$prevLimbSwingAmount(entity);
                float amount = EntityLivingBase.mcc$get$limbSwingAmount(entity);
                swingAmount = prev + (amount - prev) * partialTicks;
                swing = EntityLivingBase.mcc$get$limbSwing(entity) - amount * (1.0F - partialTicks);
                if (entity.isChild()) swing *= 3.0F;
                if (swingAmount > 1.0F) swingAmount = 1.0F;
            }
            GlStateManager.enableAlpha();
            mainModel.setLivingAnimations(entity, swing, swingAmount, partialTicks);
            mainModel.setRotationAngles(swing, swingAmount, age, netHeadYaw, pitch, scale, entity);
            if (renderOutlines) {
                boolean team = setScoreTeamColor(entity);
                GlStateManager.enableColorMaterial();
                GlStateManager.enableOutlineMode(getTeamColor(entity));
                if (!renderMarker) renderModel(entity, swing, swingAmount, age, netHeadYaw, pitch, scale);
                if (!(entity instanceof EntityPlayer) || !((EntityPlayer) entity).isSpectator()) renderLayers(entity, swing, swingAmount, partialTicks, age, netHeadYaw, pitch, scale);
                GlStateManager.disableOutlineMode();
                GlStateManager.disableColorMaterial();
                if (team) unsetScoreTeamColor();
            } else {
                boolean bright = setDoRenderBrightness(entity, partialTicks);
                try {
                    renderModel(entity, swing, swingAmount, age, netHeadYaw, pitch, scale);
                } finally {
                    if (bright) unsetBrightness();
                }
                GlStateManager.depthMask(true);
                if (!(entity instanceof EntityPlayer) || !((EntityPlayer) entity).isSpectator()) renderLayers(entity, swing, swingAmount, partialTicks, age, netHeadYaw, pitch, scale);
            }
            GlStateManager.disableRescaleNormal();
        } catch (RuntimeException | LinkageError e) {
            RenderErrors1122.report("rendering the living entity " + entity.getClass().getName() + " with " + getClass().getName(), e);
        }
        GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
        GlStateManager.enableTexture2D();
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GlStateManager.enableCull();
        GlStateManager.popMatrix();
        super.doRender(entity, x, y, z, entityYaw, partialTicks);
    }

    /** Model space: the -1 flip, the renderer's own scaling, then up by the 24 model pixels (+0.001) the feet stand below the origin. */
    public float prepareScale(T entitylivingbaseIn, float partialTicks) {
        GlStateManager.enableRescaleNormal();
        GlStateManager.scale(-1.0F, -1.0F, 1.0F);
        var scaleSite = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122.PREPARE_SCALE; // coremod hook site (no-op unless listed)
        if (scaleSite.listed() && scaleSite.active()) scaleSite.fire(this, entitylivingbaseIn);
        preRenderCallback(entitylivingbaseIn, partialTicks);
        GlStateManager.translate(0.0F, -1.501F, 0.0F);
        return 0.0625F;
    }

    protected boolean setScoreTeamColor(T entityLivingBaseIn) {
        int color = 16777215;
        GlStateManager.disableLighting();
        GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
        GlStateManager.color((float) (color >> 16 & 255) / 255.0F, (float) (color >> 8 & 255) / 255.0F, (float) (color & 255) / 255.0F, 1.0F);
        GlStateManager.disableTexture2D();
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GlStateManager.disableTexture2D();
        GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
        return true;
    }

    protected void unsetScoreTeamColor() {
        GlStateManager.enableLighting();
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GlStateManager.enableTexture2D();
        GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
        GlStateManager.enableTexture2D();
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
    }

    protected void renderModel(T entitylivingbaseIn, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch, float scaleFactor) {
        boolean visible = isVisible(entitylivingbaseIn);
        var viewer = Minecraft.mcc$get$player(Minecraft.getMinecraft());
        boolean translucent = !visible && viewer != null && !entitylivingbaseIn.isInvisibleToPlayer(viewer);
        if (!visible && !translucent) return;
        if (!bindEntityTexture(entitylivingbaseIn)) return;
        if (translucent) GlStateManager.enableBlendProfile(GlStateManager.Profile.TRANSPARENT_MODEL);
        mainModel.render(entitylivingbaseIn, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scaleFactor);
        if (translucent) GlStateManager.disableBlendProfile(GlStateManager.Profile.TRANSPARENT_MODEL);
    }

    protected boolean isVisible(T entitylivingbaseIn) {
        return !entitylivingbaseIn.isInvisible() || renderOutlines;
    }

    protected boolean setDoRenderBrightness(T entityLivingBaseIn, float partialTicks) {
        return setBrightness(entityLivingBaseIn, partialTicks, true);
    }

    /**
     * 1.12 tinted what was drawn until {@link #unsetBrightness} with a texture combiner, whatever drew it: three tenths red while the entity it was
     * called with was hurt or dying, else toward {@link #getColorMultiplier} by one minus that colour's alpha. The red is the modern overlay texture's;
     * a colour is mixed in as white of the same texture and the current colour.
     */
    protected boolean setBrightness(T entitylivingbaseIn, float partialTicks, boolean combineTextures) {
        float brightness = entitylivingbaseIn.getBrightness();
        int color = getColorMultiplier(entitylivingbaseIn, brightness, partialTicks);
        boolean hurt = EntityLivingBase.mcc$get$hurtTime(entitylivingbaseIn) > 0 || EntityLivingBase.mcc$get$deathTime(entitylivingbaseIn) > 0;
        if ((color >>> 24) == 0 && !(hurt && combineTextures)) return false;
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.beginTint(hurt ? 0 : mcc$share(color), hurt);
        return true;
    }

    /** The combiner's constant had the alpha 1 - a, and that alpha was the constant's share of the mix: the colour with its share as its alpha. */
    static int mcc$share(int color) {
        return 255 - (color >>> 24) << 24 | color & 0xFFFFFF;
    }

    protected void unsetBrightness() {
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.endTint();
    }

    /** {@link #setBrightness} for a layer drawn over the game's own entity; true when {@link #mcc$endLayer} must follow. */
    public boolean mcc$beginLayer(T entity, float partialTicks, LayerRenderer<T> layer) {
        return setBrightness(entity, partialTicks, layer.shouldCombineTextures());
    }

    public void mcc$endLayer() {
        unsetBrightness();
    }

    protected void renderLivingAt(T entityLivingBaseIn, double x, double y, double z) {
        GlStateManager.translate((float) x, (float) y, (float) z);
    }

    protected void applyRotations(T entityLiving, float ageInTicks, float rotationYaw, float partialTicks) {
        var startSite = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122.ROTATIONS_START; // coremod hook site (no-op unless listed)
        if (startSite.listed() && startSite.active()) startSite.fire(this, entityLiving, partialTicks);
        mcc$applyRotations(entityLiving, rotationYaw, partialTicks);
        var endSite = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122.ROTATIONS_END; // coremod hook site (no-op unless listed)
        if (endSite.listed() && endSite.active()) endSite.fire(this, entityLiving, partialTicks);
    }

    private void mcc$applyRotations(T entityLiving, float rotationYaw, float partialTicks) {
        GlStateManager.rotate(180.0F - rotationYaw, 0.0F, 1.0F, 0.0F);
        int deathTime = EntityLivingBase.mcc$get$deathTime(entityLiving);
        if (deathTime > 0) {
            float f = ((float) deathTime + partialTicks - 1.0F) / 20.0F * 1.6F;
            f = MathHelper.sqrt(f);
            if (f > 1.0F) f = 1.0F;
            GlStateManager.rotate(f * getDeathMaxRotation(entityLiving), 0.0F, 0.0F, 1.0F);
        } else {
            String name = TextFormatting.getTextWithoutFormattingCodes(entityLiving.getName());
            if (name != null && ("Dinnerbone".equals(name) || "Grumm".equals(name))) {
                GlStateManager.translate(0.0F, Entity.mcc$get$height(entityLiving) + 0.1F, 0.0F);
                GlStateManager.rotate(180.0F, 0.0F, 0.0F, 1.0F);
            }
        }
    }

    protected float getSwingProgress(T livingBase, float partialTickTime) {
        return livingBase.getSwingProgress(partialTickTime);
    }

    protected float handleRotationFloat(T livingBase, float partialTicks) {
        return (float) Entity.mcc$get$ticksExisted(livingBase) + partialTicks;
    }

    protected void renderLayers(T entitylivingbaseIn, float limbSwing, float limbSwingAmount, float partialTicks, float ageInTicks, float netHeadYaw, float headPitchIn, float scaleIn) {
        for (LayerRenderer<T> layer : layerRenderers) {
            boolean bright = setBrightness(entitylivingbaseIn, partialTicks, layer.shouldCombineTextures());
            double[] shift = legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.mcc$shift();
            try {
                layer.doRenderLayer(entitylivingbaseIn, limbSwing, limbSwingAmount, partialTicks, ageInTicks, netHeadYaw, headPitchIn, scaleIn);
            } catch (RuntimeException | LinkageError e) {
                legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.mcc$takeBack(shift);
                RenderErrors1122.report("rendering the layer " + layer.getClass().getName(), e);
            }
            if (bright) unsetBrightness();
        }
    }

    protected float getDeathMaxRotation(T entityLivingBaseIn) {
        return 90.0F;
    }

    protected int getColorMultiplier(T entitylivingbaseIn, float lightBrightness, float partialTickTime) {
        return 0;
    }

    protected void preRenderCallback(T entitylivingbaseIn, float partialTickTime) {
    }

    @Override
    public void renderName(T entity, double x, double y, double z) {
        mcc$betweenSpecials(this, entity, x, y, z, () -> mcc$drawName(entity, x, y, z));
    }

    /** Forge posted RenderLivingEvent.Specials around the name tag, whether or not there was one to show; cancelling Pre leaves tag and Post out. */
    static void mcc$betweenSpecials(RenderLivingBase<?> renderer, EntityLivingBase entity, double x, double y, double z, Runnable tag) {
        var bus = legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
        if (bus.mcc$hasListeners(legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderLivingEvent.Specials.Pre.class)
                && bus.post(new legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderLivingEvent.Specials.Pre<>(entity, renderer, x, y, z))) {
            if (entity != null) org.kylebeep.legacyconnector.client.HostedNames.shown(entity.mcc$entity, false); // the modern mods hear of the name all the same
            return;
        }
        tag.run();
        if (bus.mcc$hasListeners(legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderLivingEvent.Specials.Post.class)) {
            bus.post(new legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderLivingEvent.Specials.Post<>(entity, renderer, x, y, z));
        }
    }

    private void mcc$drawName(T entity, double x, double y, double z) {
        if (!org.kylebeep.legacyconnector.client.HostedNames.shown(entity.mcc$entity, canRenderName(entity))) return;
        double distance = renderManager.renderViewEntity == null ? 0.0D : entity.getDistanceSq(renderManager.renderViewEntity);
        float range = entity.isSneaking() ? NAME_TAG_RANGE_SNEAK : NAME_TAG_RANGE;
        if (distance >= (double) (range * range)) return;
        String name = org.kylebeep.legacyconnector.client.HostedNames.text(entity.mcc$entity, entity.getDisplayName().getFormattedText());
        GlStateManager.alphaFunc(516, 0.1F);
        renderEntityName(entity, x, y, z, name, distance);
    }

    @Override
    protected boolean canRenderName(T entity) {
        var viewer = Minecraft.mcc$get$player(Minecraft.getMinecraft());
        if (viewer != null && entity.mcc$entity instanceof net.minecraft.world.entity.LivingEntity living
                && viewer.mcc$entity instanceof net.minecraft.world.entity.player.Player player) {
            var team = living.getTeam();
            var own = player.getTeam();
            if (team != null) {
                switch (team.getNameTagVisibility()) {
                    case NEVER:
                        return false;
                    case HIDE_FOR_OTHER_TEAMS:
                        if (own != null && !team.isAlliedTo(own)) return false;
                        break;
                    case HIDE_FOR_OWN_TEAM:
                        if (own != null && team.isAlliedTo(own)) return false;
                        break;
                    default:
                        break;
                }
            }
        }
        return Minecraft.isGuiEnabled() && entity != renderManager.renderViewEntity && (viewer == null || !entity.isInvisibleToPlayer(viewer))
                && !entity.isBeingRidden();
    }
}
