package org.kylebeep.legacyconnector.v1_12_2.client;

import com.mojang.blaze3d.vertex.PoseStack;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderLivingBase;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerArmorBase;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerRenderer;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.entity.VanillaEntities1122;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * Runs the layers 1.12.2 mods added to a vanilla renderer ({@code renderManager.entityRenderMap.get(EntityWolf.class).addLayer(...)}: Wolf
 * Armor and Storage's armour and backpack on wolves) on the modern renderer of that vanilla mob, in the same model space as a 1.12 layer
 * (after the body rotation, the -1 flip and the 1.501 offset). Mobs whose vanilla renderer got no layers cost one list check per frame.
 * A mob the game draws armour on also gets 1.12.2's armour layer for the legacy armour it wears ({@link MobArmor1122}).
 */
public class LegacyMobLayer1122<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
    private final String legacyName;
    private final boolean armored, armorOnly;
    private RenderLivingBase<?> legacy;
    private boolean resolved;

    /**
     * {@code legacyName}: the mob's 1.12 class, null for one 1.12 did not have; {@code armored}: the game draws armour on it; {@code armorOnly}: this one
     * draws the legacy armour, else the layers mods added.
     */
    public LegacyMobLayer1122(RenderLayerParent<T, M> parent, String legacyName, boolean armored, boolean armorOnly) {
        super(parent);
        this.legacyName = legacyName;
        this.armored = armored;
        this.armorOnly = armorOnly;
    }

    /** The port of the vanilla renderer mods add layers to (made with the manager), or null. */
    private RenderLivingBase<?> legacy() {
        if (!resolved) {
            resolved = true;
            Class<?> cls = legacyName == null ? null : VanillaEntities1122.mcc$legacyClass(legacyName);
            if (cls != null && RenderManager.mcc$instance().mcc$vanillaExact(cls) instanceof RenderLivingBase<?> r) legacy = r;
        }
        return legacy;
    }

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbSwingAmount, float partialTicks,
            float ageInTicks, float netHeadYaw, float headPitch) {
        RenderLivingBase renderer = legacy();
        if (armorOnly ? !MobArmor1122.worn(entity) : renderer == null || renderer.mcc$addedLayers().isEmpty()) return;
        var layers = new java.util.ArrayList<Object>(armorOnly ? java.util.List.of() : renderer.mcc$addedLayers());
        if (armorOnly) {
            layers.add(MobArmor1122.layer(legacyName, renderer));
            state(MobArmor1122.body(renderer), entity, partialTicks);
        }
        if (!(EntityBridge1122.wrap(entity) instanceof EntityLivingBase view)) return;
        LegacyEntityRenderer1122.updateView(RenderManager.mcc$instance(), partialTicks);
        if (renderer != null) state(renderer, entity, partialTicks);
        // whose hurt flash the layers have: a mob without a 1.12 renderer that wears legacy armour has the armour's
        RenderLivingBase host = renderer != null ? renderer : MobArmor1122.body(null);
        RenderContext.beginWorld(pose, buffers, light, OverlayTexture.NO_OVERLAY);
        var outer = LayerArmorBase.mcc$armoredByTheGame;
        LayerArmorBase.mcc$armoredByTheGame = armored ? view : null;
        try {
            for (Object o : layers) {
                LayerRenderer layer = (LayerRenderer) o;
                boolean bright = false;
                var before = RenderContext.mark();
                try {
                    legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.mcc$reset();
                    bright = host.mcc$beginLayer(view, partialTicks, layer);
                    layer.doRenderLayer(view, limbSwing, limbSwingAmount, partialTicks, ageInTicks, netHeadYaw, headPitch, 0.0625F);
                } catch (RuntimeException | LinkageError e) {
                    RenderContext.back(before);
                    RenderErrors1122.report("running the layer " + layer.getClass().getName() + " on " + legacyName, e);
                } finally {
                    if (bright) host.mcc$endLayer();
                }
            }
        } finally {
            LayerArmorBase.mcc$armoredByTheGame = outer;
            legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.mcc$reset();
            RenderContext.resetState();
            RenderContext.end();
        }
    }

    /** The wearer's state on the renderer's model, where the layers read it. */
    private static void state(RenderLivingBase<?> renderer, LivingEntity entity, float partialTicks) {
        var model = renderer.getMainModel();
        if (model == null) return;
        model.isChild = entity.isBaby();
        model.isRiding = entity.isPassenger();
        model.swingProgress = entity.getAttackAnim(partialTicks);
    }

    /** Adds the layer to the modern renderer of every vanilla mob that has a 1.12 class and of every mob the game draws armour on. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void addTo(net.neoforged.neoforge.client.event.EntityRenderersEvent.AddLayers event) {
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            if (type == EntityType.PLAYER) continue;
            String name = VanillaEntities1122.mcc$legacyNameOf(type);
            try {
                var r = event.getRenderer((EntityType) type);
                if (!(r instanceof LivingEntityRenderer living)) continue;
                boolean armored = MobArmor1122.drawsArmor(living);
                if (armored) org.kylebeep.legacyconnector.client.ArmorLayerPlace.besideTheGames(living.layers, new LegacyMobLayer1122(living, name, true, true));
                if (name != null) living.addLayer(new LegacyMobLayer1122(living, name, armored, false));
            } catch (RuntimeException | LinkageError e) {
                // a renderer that is not a living one, or a type without a renderer
            }
        }
    }
}
