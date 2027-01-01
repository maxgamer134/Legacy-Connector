package org.kylebeep.legacyconnector.v1_6_4.compat.craftingdead;

import java.lang.reflect.Method;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.EventPriority;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.net.minecraft.client.model.ModelBiped;
import legacyconnector.v1_7_10.net.minecraft.client.model.ModelRenderer;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderPlayerEvent;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields;
import org.kylebeep.legacyconnector.v1_7_10.client.CoremodClientSites;
import org.kylebeep.legacyconnector.v1_7_10.client.PlayerExtras;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * MOD-SPECIFIC COMPAT (mod id "craftingdead", 1.6.4): its coremod put whole copies of the game's {@code ModelBiped} and {@code RenderPlayer} in the place of the
 * originals. Against the originals they differ in calls to the mod's {@code RenderPlayerEvents}, in two poses at the end of {@code setRotationAngles}
 * (hands tied, minigun) and in the cape. The mod's own methods run here, from the places those calls stood at:
 * <ul>
 * <li>{@code onPreRender}, {@code onPostRender}: after RenderPlayerEvent.Pre and Post;</li>
 * <li>{@code renderPlayerModel} (clothing and karma over the skin): it drew the skin and then the model once more for each layer. The game has drawn the skin, so
 * the model it gets ({@link Clothes}) leaves out that first draw;</li>
 * <li>{@code onRenderSpecials} (weapons on the back, vest, backpack, hat, handcuffs), then the mod's cape; the game's capes were never drawn with the mod;</li>
 * <li>{@code onPostFirstPersonRender} (the sleeve): after the first-person arm.</li>
 * </ul>
 * Without the mod nothing is registered.
 */
public final class CraftingDeadPlayers implements PlayerExtras {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/CraftingDead");
    private static final String HOOKS = "com.craftingdead.client.render.RenderPlayerEvents";
    static final String RESTRAINED = "ModelBiped.isRestrained", MINIGUN = "ModelBiped.isMinigunHeld";
    /** Just over the second layer of a modern skin (a quarter pixel), which 1.6.4 did not have and which would lie over the clothes. */
    private static final float OVER_SKIN = 0.27F;
    private static final float SCALE = 0.0625F;
    private static boolean looked;

    private final Object hooks;
    private final Method pre, post, specials, model, arm;
    private final java.lang.reflect.Field drawsCape, cape;
    private final Clothes clothes = new Clothes(OVER_SKIN);
    private final ModelBiped sleeve = new ModelBiped(OVER_SKIN);
    /** The player between the two events, whose flags stand on the renderer's models. */
    private EntityPlayer shown;
    private ModelBiped shownModel;
    /** Per method, so one that keeps failing is left out alone. */
    private final java.util.Map<Method, Integer> failures = new java.util.HashMap<>();

    CraftingDeadPlayers(Object hooks) throws ReflectiveOperationException {
        this.hooks = hooks;
        pre = method("onPreRender");
        post = method("onPostRender");
        specials = method("onRenderSpecials");
        model = method("renderPlayerModel");
        arm = method("onPostFirstPersonRender");
        drawsCape = org.kylebeep.legacyconnector.util.Declared.publicField(hooks.getClass(), "renderCDCape");
        cape = org.kylebeep.legacyconnector.util.Declared.publicField(hooks.getClass(), "capeTexture");
    }

    private Method method(String name) throws NoSuchMethodException {
        for (Method m : org.kylebeep.legacyconnector.util.Declared.publicMethods(hooks.getClass())) if (m.getName().equals(name)) return m;
        throw new NoSuchMethodException(hooks.getClass().getName() + "." + name);
    }

    /** Looks for the mod on the first client tick, when every mod is constructed. */
    public static void register(IEventBus gameBus) {
        gameBus.addListener((ClientTickEvent.Post e) -> {
            if (looked) return;
            looked = true;
            LegacyModRecord mod = LegacyMods.byLegacyId("craftingdead");
            if (mod == null || mod.mainClass == null) return;
            try {
                Class<?> type = Class.forName(HOOKS, true, mod.mainClass.getClassLoader());
                var players = new CraftingDeadPlayers(type.getMethod("instance").invoke(null));
                MinecraftForge.EVENT_BUS.register(players);
                PlayerExtras.set(players);
                CoremodClientSites.watchArm(gameBus);
                LOG.info("Crafting Dead's own drawing of players runs from the places its copy of the game's player renderer called it");
            } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) {
                LOG.warn("Crafting Dead's drawing of players is not available", ex);
            }
        });
    }

    private void call(Method hook, Object... args) {
        if (failures.getOrDefault(hook, 0) > 20) return;
        try {
            hook.invoke(hooks, args);
        } catch (java.lang.reflect.InvocationTargetException e) {
            failed(hook, e.getCause());
        } catch (IllegalAccessException | IllegalArgumentException e) {
            failed(hook, e);
        }
    }

    private void failed(Method hook, Throwable cause) {
        if (cause instanceof VirtualMachineError error) throw error;
        if (failures.merge(hook, 1, Integer::sum) <= 3) LOG.warn("Crafting Dead's {} failed", hook.getName(), cause);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onPre(RenderPlayerEvent.Pre e) {
        shown = e.entityPlayer;
        shownModel = e.renderer.modelBipedMain;
        call(pre, e.entityPlayer, e.renderer.modelArmorChestplate, e.renderer.modelArmor, e.renderer.modelBipedMain, e.renderer);
        // the mod's gate for its own cape stood where the game's was
        if (e.entityPlayer.mcc$entity instanceof net.minecraft.client.player.AbstractClientPlayer modern
                && net.minecraft.client.Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(modern)
                        instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer renderer) {
            renderer.getModel().cloak.visible = false;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onPost(RenderPlayerEvent.Post e) {
        call(post, e.entityPlayer, e.renderer.modelArmorChestplate, e.renderer.modelArmor, e.renderer.modelBipedMain, e.renderer);
        shown = null;
        shownModel = null;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onSpecials(RenderPlayerEvent.Specials.Post e) {
        if (RenderContext.pose() == null || e.renderer.modelBipedMain == null) return;
        // the red of a hit lay over the clothes too, not over what the player carries
        int overlay = e.entityPlayer.mcc$entity instanceof LivingEntity living ? LivingEntityRenderer.getOverlayCoords(living, 0) : RenderContext.overlay();
        RenderContext.beginWorld(RenderContext.pose(), RenderContext.buffers(), RenderContext.light(), overlay);
        try {
            clothes.begin(e.renderer.modelBipedMain);
            call(model, e.renderer, clothes, e.entityPlayer, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, SCALE);
        } finally {
            RenderContext.end();
        }
        call(specials, e.entityPlayer, e.renderer.modelArmorChestplate, e.renderer.modelArmor, e.renderer.modelBipedMain, e.renderer);
        try {
            if (!drawsCape.getBoolean(hooks)) return;
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            RenderContext.bindTexture(new ResourceLocation("craftingdead", "textures/models/cape/" + cape.get(hooks) + ".png").mcc$modern());
            e.renderer.mcc$drawCape(e.entityPlayer, e.partialRenderTick);
        } catch (ReflectiveOperationException ex) {
            failed(specials, ex);
        }
    }

    @Override
    public void armDrawn(RenderPlayer renderer, EntityPlayer player) {
        call(arm, player, renderer, sleeve);
    }

    /** What the mod's ModelBiped had after the game's own pose. The flags are on the renderer's models; the player the game draws is posed through another one. */
    @Override
    public void posed(ModelBiped posed, Entity entity) {
        ModelBiped flags = entity != null && entity == shown && shownModel != null ? shownModel : posed;
        if (CoremodFields.getInt(flags, RESTRAINED) != 0) {
            posed.bipedRightArm.rotateAngleX = 0.5F;
            posed.bipedRightArm.rotateAngleZ = -0.25F;
            posed.bipedLeftArm.rotateAngleX = 0.5F;
            posed.bipedLeftArm.rotateAngleZ = 0.25F;
        }
        if (CoremodFields.getInt(flags, MINIGUN) != 0) {
            posed.bipedRightArm.rotateAngleX = 31.0F;
            posed.bipedLeftArm.rotateAngleX = 30.5F;
        }
    }

    /** The model for {@code renderPlayerModel}: it stands as the player does, and the skin, which the mod draws first unless it only poses the model, is left out. */
    static class Clothes extends ModelBiped {
        private boolean skinDone;

        Clothes(float grow) {
            super(grow);
        }

        void begin(ModelBiped player) {
            skinDone = false;
            ModelRenderer[] from = {player.bipedHead, player.bipedHeadwear, player.bipedBody, player.bipedRightArm, player.bipedLeftArm, player.bipedRightLeg, player.bipedLeftLeg};
            ModelRenderer[] to = {bipedHead, bipedHeadwear, bipedBody, bipedRightArm, bipedLeftArm, bipedRightLeg, bipedLeftLeg};
            for (int i = 0; i < to.length; i++) {
                if (from[i] == null) continue;
                to[i].rotationPointX = from[i].rotationPointX;
                to[i].rotationPointY = from[i].rotationPointY;
                to[i].rotationPointZ = from[i].rotationPointZ;
                to[i].rotateAngleX = from[i].rotateAngleX;
                to[i].rotateAngleY = from[i].rotateAngleY;
                to[i].rotateAngleZ = from[i].rotateAngleZ;
            }
        }

        @Override
        public void setRotationAngles(float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch, float scale, Entity entity) {
            skinDone = true;
        }

        @Override
        public void render(Entity entity, float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch, float scale) {
            if (skinDone) draw(scale);
            skinDone = true;
        }

        void draw(float scale) {
            for (ModelRenderer part : new ModelRenderer[] {bipedHead, bipedBody, bipedRightArm, bipedLeftArm, bipedRightLeg, bipedLeftLeg, bipedHeadwear}) part.render(scale);
        }
    }
}
