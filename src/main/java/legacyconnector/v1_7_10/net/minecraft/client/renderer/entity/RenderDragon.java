package legacyconnector.v1_7_10.net.minecraft.client.renderer.entity;

import legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderHelper;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;

/** 1.7.10's ender dragon renderer (also the base of mod dragons): the body follows the way it flew, the eyes glow, a dying one
 * is eaten away in beams of light, and a beam ties it to the crystal that heals it. */
public class RenderDragon extends RenderLiving {
    private static final ResourceLocation TEXTURE = new ResourceLocation("textures/entity/enderdragon/dragon.png");

    private static final ResourceLocation EXPLODING = new ResourceLocation("textures/entity/enderdragon/dragon_exploding.png");
    private static final ResourceLocation CRYSTAL_BEAM = new ResourceLocation("textures/entity/endercrystal/endercrystal_beam.png");
    private static final ResourceLocation EYES = new ResourceLocation("textures/entity/enderdragon/dragon_eyes.png");
    protected legacyconnector.v1_7_10.net.minecraft.client.model.ModelDragon modelDragon;

    public RenderDragon() {
        super(new legacyconnector.v1_7_10.net.minecraft.client.model.ModelDragon(0.0F), 0.5F);
        this.modelDragon = (legacyconnector.v1_7_10.net.minecraft.client.model.ModelDragon) mainModel;
        setRenderPassModel(mainModel);
    }

    /** 1.7.10's typed overload, the one a mod's subclass overrides to give its mob its own skin. */
    protected ResourceLocation getEntityTexture(legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon dragon) {
        return TEXTURE;
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon dragon ? getEntityTexture(dragon) : TEXTURE;
    }

    /**
     * Phantom: 1.2.5's static {@code RenderDragon.dragon}, the dragon drawn last, whose health the HUD showed as the boss bar before it set the field to null; see
     * {@link #mcc$get$mcc125$dragon}.
     */
    @Deprecated
    private static legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon mcc125$dragon;

    /** The dragon of the client world (the game draws its bar from the server's boss event and clears nothing), null when there is none. */
    public static legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon mcc$get$mcc125$dragon() {
        if (net.neoforged.fml.loading.FMLEnvironment.getDist() == net.neoforged.api.distmarker.Dist.DEDICATED_SERVER) return null;
        return Client.dragon();
    }

    /** A mod's renderer put its own dragon here to get the boss bar: the bar every mod boss has since 1.4 shows it. Null (the bar was drawn) changes nothing. */
    public static void mcc$set$mcc125$dragon(legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon dragon) {
        if (dragon == null || dragon.mcc$entity instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon) return; // the game's own has its bar
        legacyconnector.v1_7_10.net.minecraft.entity.boss.BossStatus.setBossStatus(dragon, false);
    }

    private static final class Client {
        static legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon dragon() {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc == null || mc.level == null) return null;
            for (var e : mc.level.entitiesForRendering()) {
                if (!e.isRemoved() && org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(e)
                        instanceof legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon dragon) return dragon;
            }
            return null;
        }
    }

    public void doRender(legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon dragon, double x, double y, double z, float yaw, float partialTicks) {
        if (!(dragon.mcc$entity instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon)) { // the game's own: its bar is the game's
            legacyconnector.v1_7_10.net.minecraft.entity.boss.BossStatus.setBossStatus(dragon, false);
        }
        super.doRender((legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving) dragon, x, y, z, yaw, partialTicks);
        var crystal = legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon.mcc$get$healingEnderCrystal(dragon);
        if (crystal != null) mcc$crystalBeam(dragon, crystal, x, y, z, partialTicks);
    }

    @Override
    public void doRender(legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving entity, double x, double y, double z, float yaw, float partialTicks) {
        if (entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon dragon) doRender(dragon, x, y, z, yaw, partialTicks);
        else super.doRender(entity, x, y, z, yaw, partialTicks);
    }

    /** An eight-sided tube of the beam's texture from the dragon to the bobbing crystal, moving with the ticks. */
    private void mcc$crystalBeam(legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon dragon, legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderCrystal crystal, double x, double y, double z, float partialTicks) {
        float turn = legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderCrystal.mcc$get$innerRotation(crystal) + partialTicks;
        float bob = MathHelper.sin(turn * 0.2F) / 2.0F + 0.5F;
        bob = (bob * bob + bob) * 0.2F;
        double back = 1.0F - partialTicks;
        double px = Entity.mcc$get$posX(dragon), py = Entity.mcc$get$posY(dragon), pz = Entity.mcc$get$posZ(dragon);
        float dx = (float) (Entity.mcc$get$posX(crystal) - px - (Entity.mcc$get$prevPosX(dragon) - px) * back);
        float dy = (float) (bob + Entity.mcc$get$posY(crystal) - 1.0D - py - (Entity.mcc$get$prevPosY(dragon) - py) * back);
        float dz = (float) (Entity.mcc$get$posZ(crystal) - pz - (Entity.mcc$get$prevPosZ(dragon) - pz) * back);
        float flat = MathHelper.sqrt_float(dx * dx + dz * dz);
        float length = MathHelper.sqrt_float(dx * dx + dy * dy + dz * dz);
        GL11.glPushMatrix();
        GL11.glTranslatef((float) x, (float) y + 2.0F, (float) z);
        GL11.glRotatef((float) -Math.atan2(dz, dx) * 180.0F / (float) Math.PI - 90.0F, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef((float) -Math.atan2(flat, dy) * 180.0F / (float) Math.PI - 90.0F, 1.0F, 0.0F, 0.0F);
        Tessellator tessellator = Tessellator.mcc$get$instance();
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL11.GL_CULL_FACE);
        bindTexture(CRYSTAL_BEAM);
        GL11.glShadeModel(GL11.GL_SMOOTH);
        float near = 0.0F - (Entity.mcc$get$ticksExisted(dragon) + partialTicks) * 0.01F;
        float far = length / 32.0F + near;
        tessellator.startDrawing(GL11.GL_TRIANGLE_STRIP);
        for (int i = 0; i <= 8; ++i) {
            float angle = i % 8 * (float) Math.PI * 2.0F / 8.0F;
            float sin = MathHelper.sin(angle) * 0.75F;
            float cos = MathHelper.cos(angle) * 0.75F;
            float u = i % 8 / 8.0F;
            tessellator.setColorOpaque_I(0);
            tessellator.addVertexWithUV(sin * 0.2F, cos * 0.2F, 0.0D, u, far);
            tessellator.setColorOpaque_I(0xFFFFFF);
            tessellator.addVertexWithUV(sin, cos, length, u, near);
        }
        tessellator.draw();
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glShadeModel(GL11.GL_FLAT);
        RenderHelper.enableStandardItemLighting();
        GL11.glPopMatrix();
    }

    /** The body turns to where the dragon flew seven ticks ago and tips as it climbs. */
    protected void rotateCorpse(legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon dragon, float age, float bodyYaw, float partialTicks) {
        float yaw = (float) dragon.getMovementOffsets(7, partialTicks)[0];
        float climb = (float) (dragon.getMovementOffsets(5, partialTicks)[1] - dragon.getMovementOffsets(10, partialTicks)[1]);
        GL11.glRotatef(-yaw, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(climb * 10.0F, 1.0F, 0.0F, 0.0F);
        GL11.glTranslatef(0.0F, 0.0F, 1.0F);
        int dead = dragon.mcc$entity instanceof net.minecraft.world.entity.LivingEntity living ? living.deathTime : 0;
        if (dead > 0) {
            float fallen = Math.min(1.0F, MathHelper.sqrt_float((dead + partialTicks - 1.0F) / 20.0F * 1.6F));
            GL11.glRotatef(fallen * getDeathMaxRotation(dragon), 0.0F, 0.0F, 1.0F);
        }
    }

    @Override
    protected void rotateCorpse(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity, float age, float bodyYaw, float partialTicks) {
        if (entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon dragon) rotateCorpse(dragon, age, bodyYaw, partialTicks);
        else super.rotateCorpse(entity, age, bodyYaw, partialTicks);
    }

    /** A dying dragon is eaten away along the alpha of its second texture. (The red of a hurt one is mixed in as the model is drawn.) */
    protected void renderModel(legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon dragon, float swing, float swingAmount, float age, float headYaw, float pitch, float scale) {
        if (legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon.mcc$get$deathTicks(dragon) > 0) {
            GL11.glDepthFunc(GL11.GL_LEQUAL);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon.mcc$get$deathTicks(dragon) / 200.0F);
            bindTexture(EXPLODING);
            mainModel.render(dragon, swing, swingAmount, age, headYaw, pitch, scale);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GL11.glDepthFunc(GL11.GL_EQUAL);
        }
        bindEntityTexture(dragon);
        mainModel.render(dragon, swing, swingAmount, age, headYaw, pitch, scale);
        GL11.glDepthFunc(GL11.GL_LEQUAL); // 1.7.10 left "equal" on after a dying dragon that was not hurt
    }

    @Override
    protected void renderModel(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity, float swing, float swingAmount, float age, float headYaw, float pitch, float scale) {
        if (entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon dragon) renderModel(dragon, swing, swingAmount, age, headYaw, pitch, scale);
        else super.renderModel(entity, swing, swingAmount, age, headYaw, pitch, scale);
    }

    /** Pass 0: the glowing eyes. */
    protected int shouldRenderPass(legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon dragon, int pass, float partialTicks) {
        if (pass == 1) GL11.glDepthFunc(GL11.GL_LEQUAL);
        if (pass != 0) return -1;
        bindTexture(EYES);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glBlendFunc(GL11.GL_ONE, GL11.GL_ONE);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDepthFunc(GL11.GL_EQUAL);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 61680 % 65536, 61680 / 65536);
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        return 1;
    }

    @Override
    protected int shouldRenderPass(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity, int pass, float partialTicks) {
        return entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon dragon ? shouldRenderPass(dragon, pass, partialTicks) : -1;
    }

    /** The beams of light out of a dying dragon, more and longer by the tick. */
    protected void renderEquippedItems(legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon dragon, float partialTicks) {
        super.renderEquippedItems(dragon, partialTicks);
        if (legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon.mcc$get$deathTicks(dragon) <= 0) return;
        Tessellator tessellator = Tessellator.mcc$get$instance();
        RenderHelper.disableStandardItemLighting();
        float dying = (legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon.mcc$get$deathTicks(dragon) + partialTicks) / 200.0F;
        float last = dying > 0.8F ? (dying - 0.8F) / 0.2F : 0.0F;
        java.util.Random random = new java.util.Random(432L);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glShadeModel(GL11.GL_SMOOTH);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glDepthMask(false);
        GL11.glPushMatrix();
        GL11.glTranslatef(0.0F, -1.0F, -2.0F);
        for (int i = 0; i < (dying + dying * dying) / 2.0F * 60.0F; ++i) {
            GL11.glRotatef(random.nextFloat() * 360.0F, 1.0F, 0.0F, 0.0F);
            GL11.glRotatef(random.nextFloat() * 360.0F, 0.0F, 1.0F, 0.0F);
            GL11.glRotatef(random.nextFloat() * 360.0F, 0.0F, 0.0F, 1.0F);
            GL11.glRotatef(random.nextFloat() * 360.0F, 1.0F, 0.0F, 0.0F);
            GL11.glRotatef(random.nextFloat() * 360.0F, 0.0F, 1.0F, 0.0F);
            GL11.glRotatef(random.nextFloat() * 360.0F + dying * 90.0F, 0.0F, 0.0F, 1.0F);
            tessellator.startDrawing(GL11.GL_TRIANGLE_FAN);
            float length = random.nextFloat() * 20.0F + 5.0F + last * 10.0F;
            float width = random.nextFloat() * 2.0F + 1.0F + last * 2.0F;
            tessellator.setColorRGBA_I(0xFFFFFF, (int) (255.0F * (1.0F - last)));
            tessellator.addVertex(0.0D, 0.0D, 0.0D);
            tessellator.setColorRGBA_I(0xFF00FF, 0);
            tessellator.addVertex(-0.866D * width, length, -0.5F * width);
            tessellator.addVertex(0.866D * width, length, -0.5F * width);
            tessellator.addVertex(0.0D, length, 1.0F * width);
            tessellator.addVertex(-0.866D * width, length, -0.5F * width);
            tessellator.draw();
        }
        GL11.glPopMatrix();
        GL11.glDepthMask(true);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glShadeModel(GL11.GL_FLAT);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        RenderHelper.enableStandardItemLighting();
    }

    @Override
    protected void renderEquippedItems(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity, float partialTicks) {
        if (entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon dragon) renderEquippedItems(dragon, partialTicks);
        else super.renderEquippedItems(entity, partialTicks);
    }
}
