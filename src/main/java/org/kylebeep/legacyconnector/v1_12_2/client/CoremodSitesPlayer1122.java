package org.kylebeep.legacyconnector.v1_12_2.client;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import legacyconnector.v1_12_2.net.minecraft.client.entity.AbstractClientPlayer;
import legacyconnector.v1_12_2.net.minecraft.client.model.ModelBase;
import legacyconnector.v1_12_2.net.minecraft.client.model.ModelBiped;
import legacyconnector.v1_12_2.net.minecraft.client.model.ModelRenderer;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderLivingBase;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderPlayer;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerArmorBase;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerCape;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerElytra;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * Coremod hooks in 1.12.2's drawing of a player and what it wears, for mods that put parts of their own into the player's model ({@link RenderPlayer#mcc$partsReplaced}):
 * such a player is drawn by the legacy renderer and its layers, which ask these places. 1.7.10's are in {@code CoremodSites.Client}.
 */
public final class CoremodSitesPlayer1122 {
    private CoremodSitesPlayer1122() {}

    private static final String MC = "net/minecraft/client/", RP = MC + "renderer/entity/RenderPlayer.", LAYERS = MC + "renderer/entity/layers/";
    private static final String LAYER = "func_177141_a(Lnet/minecraft/entity/EntityLivingBase;FFFFFFF)V";
    private static final String DRAWN = "#replace:func_78088_a(Lnet/minecraft/entity/Entity;FFFFFF)V";

    private static Class<?>[] model(Class<?>... more) {
        Class<?>[] out = java.util.Arrays.copyOf(new Class<?>[] {ModelBase.class, Entity.class, float.class, float.class, float.class, float.class, float.class, float.class}, 8 + more.length);
        System.arraycopy(more, 0, out, 8, more.length);
        return out;
    }

    /** RenderPlayer.renderModel, an override a transformer adds: true has drawn the body. Values: renderer, player, the six render arguments. */
    public static final Site MODEL_RENDER = CoremodSites.site("player model render (1.12.2)", new Class<?>[] {RenderPlayer.class, EntityLivingBase.class, float.class,
            float.class, float.class, float.class, float.class, float.class}, RP + "func_77036_a(Lnet/minecraft/entity/EntityLivingBase;FFFFFF)V#head-cancel",
            RP + "func_77036_a(Lnet/minecraft/entity/EntityLivingBase;FFFFFF)V#head").returns(boolean.class);
    /** ModelBiped.setRotationAngles, first thing: true leaves the pose as it is. Values: model, entity. */
    public static final Site ANGLES_KEPT = CoremodSites.site("biped model pose kept (1.12.2)", new Class<?>[] {ModelBiped.class, Entity.class},
            MC + "model/ModelBiped.func_78087_a(FFFFFFLnet/minecraft/entity/Entity;)V#head-cancel").returns(boolean.class);

    /** RenderPlayer.renderRightArm / renderLeftArm, first thing. Values: renderer, player. */
    public static final Site RIGHT_ARM_START = arm("right", RP + "func_177138_b(Lnet/minecraft/client/entity/AbstractClientPlayer;)V#head"),
            LEFT_ARM_START = arm("left", RP + "func_177139_c(Lnet/minecraft/client/entity/AbstractClientPlayer;)V#head");

    private static Site arm(String side, String key) {
        return CoremodSites.site("first person " + side + " arm (start, 1.12.2)", new Class<?>[] {RenderPlayer.class, AbstractClientPlayer.class},
                key).returns(void.class);
    }

    /** LayerArmorBase.doRenderLayer, before and after the four pieces. Values: layer, wearer. */
    public static final Site ARMOR_START = CoremodSites.site("armour layer (start, 1.12.2)", new Class<?>[] {LayerArmorBase.class, EntityLivingBase.class},
            LAYERS + "LayerArmorBase." + LAYER + "#after:aload 1", LAYERS + "LayerArmorBase." + LAYER + "#head").returns(void.class);
    public static final Site ARMOR_END = CoremodSites.site("armour layer (end, 1.12.2)", new Class<?>[] {LayerArmorBase.class, EntityLivingBase.class},
            LAYERS + "LayerArmorBase." + LAYER + "#tail").returns(void.class);
    private static final String PIECE = LAYERS + "LayerArmorBase.func_188361_a(Lnet/minecraft/entity/EntityLivingBase;FFFFFFFLnet/minecraft/inventory/EntityEquipmentSlot;)V" + DRAWN;
    /** The two model draws of an armour piece (the dyed one, then the plain one or the overlay): a hook stands in for them, each for its own ({@code =}). Values: model, entity, the six arguments, renderer. */
    public static final Site ARMOR_DYED = CoremodSites.site("dyed armour draw (1.12.2)", model(RenderLivingBase.class), "=" + PIECE);
    public static final Site ARMOR_DRAW = CoremodSites.site("armour draw (1.12.2)", model(RenderLivingBase.class), "=" + PIECE + "@2");
    /** The model draw of the armour's glint. Values: model, entity, the six arguments. */
    public static final Site GLINT_DRAW = CoremodSites.site("armour glint draw (1.12.2)", model(), LAYERS + "LayerArmorBase.func_188364_a(Lnet/minecraft/client/renderer/entity/RenderLivingBase;"
            + "Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/client/model/ModelBase;FFFFFFF)V" + DRAWN);

    /** LayerCape.doRenderLayer, first thing: true has drawn the cape. Values: layer, player, partial tick. */
    public static final Site CAPE_TAKEN = CoremodSites.site("cape drawn by a hook (1.12.2)", new Class<?>[] {LayerCape.class, AbstractClientPlayer.class, float.class},
            LAYERS + "LayerCape." + LAYER + "#cancel-after:aload 1", LAYERS + "LayerCape." + LAYER + "#head-cancel",
            LAYERS + "LayerCape.func_177141_a(Lnet/minecraft/client/entity/AbstractClientPlayer;FFFFFFF)V#head-cancel").returns(boolean.class);
    /** LayerElytra.doRenderLayer, right before the wings are posed, and after they were drawn. Values: layer, wearer. */
    public static final Site ELYTRA_START = CoremodSites.site("elytra drawn (start, 1.12.2)", new Class<?>[] {LayerElytra.class, EntityLivingBase.class},
            LAYERS + "LayerElytra." + LAYER + "#after:invokestatic net/minecraft/client/renderer/GlStateManager.func_179094_E()V").returns(void.class);
    public static final Site ELYTRA_END = CoremodSites.site("elytra drawn (end, 1.12.2)", new Class<?>[] {LayerElytra.class, EntityLivingBase.class},
            LAYERS + "LayerElytra." + LAYER + "#tail").returns(void.class);
    /** LayerCustomHead.doRenderLayer, moving to the head: a hook stands in for it. Values: the head part, the scale, the player renderer of this layer. */
    public static final Site HEAD_TURNED = CoremodSites.site("item on the head placed (1.12.2)", new Class<?>[] {ModelRenderer.class, float.class, RenderPlayer.class},
            LAYERS + "LayerCustomHead." + LAYER + "#replace:func_78794_c(F)V").returns(void.class);
    /** LayerEntityOnShoulder.renderEntityOnShoulder, before the parrot is placed. Values: the player renderer of this layer, player, left shoulder. */
    public static final Site PARROT = CoremodSites.site("parrot on the shoulder (1.12.2)", new Class<?>[] {RenderPlayer.class, EntityPlayer.class, boolean.class},
            LAYERS + "LayerEntityOnShoulder.func_192864_a(Lnet/minecraft/entity/player/EntityPlayer;Ljava/util/UUID;Lnet/minecraft/nbt/NBTTagCompound;"
                    + "Lnet/minecraft/client/renderer/entity/RenderLivingBase;Lnet/minecraft/client/model/ModelBase;Lnet/minecraft/util/ResourceLocation;Ljava/lang/Class;FFFFFFFZ)"
                    + "Lnet/minecraft/client/renderer/entity/layers/LayerEntityOnShoulder$DataHolder;#after:aload 1").returns(void.class);

    private static final String SKULL = MC + "renderer/tileentity/TileEntitySkullRenderer.func_188190_a(FFFLnet/minecraft/util/EnumFacing;FILcom/mojang/authlib/GameProfile;IF)V";
    /** TileEntitySkullRenderer.renderSkull, right before and after the head model is drawn. Values: the model, the owner. */
    public static final Site SKULL_START = CoremodSites.site("skull model (before it is drawn, 1.12.2)", new Class<?>[] {ModelBase.class, GameProfile.class}, SKULL + "#after:aload 10").returns(void.class);
    public static final Site SKULL_END = CoremodSites.site("skull drawn (1.12.2)", new Class<?>[] {ModelBase.class, GameProfile.class}, SKULL + "#tail").returns(void.class);

    public static void touch() {}

    /** Calls the hooks of a place that only tells. */
    public static void tell(Site site, Object... values) {
        if (site.listed() && site.active()) site.fire(values);
    }

    /** Whether a hook stood in for the draw. */
    public static boolean stands(Site site, Object... values) {
        return site.listed() && site.active() && site.stands(values);
    }

    /**
     * PlayerRenderer.renderRightHand / renderLeftHand, first thing: the hooks at the start run, and when one put its own parts into the model the arm is drawn
     * through them, which is answered with true. Otherwise the game draws its arm, with the other places of the arm.
     */
    public static boolean arm(net.minecraft.client.player.AbstractClientPlayer player, PoseStack pose, MultiBufferSource buffers, int light, boolean right) {
        Site start = right ? RIGHT_ARM_START : LEFT_ARM_START;
        if (!start.active()) return false;
        RenderPlayer renderer = ClientEvents1122.playerRenderer(player);
        if (renderer == null || !(EntityBridge1122.wrap(player) instanceof AbstractClientPlayer view)) return false;
        RenderContext.beginWorld(pose, buffers, light, OverlayTexture.NO_OVERLAY);
        RenderContext.bindTexture(player.getSkin().texture());
        try {
            start.fire(renderer, view);
            if (!RenderPlayer.mcc$partsReplaced(renderer.getMainModel())) return false;
            renderer.mcc$drawArm(view, right);
            return true;
        } catch (RuntimeException | LinkageError e) {
            CoremodSitesRender1122.failed("first person arm start", e);
            return false;
        } finally {
            RenderContext.end();
        }
    }
}
