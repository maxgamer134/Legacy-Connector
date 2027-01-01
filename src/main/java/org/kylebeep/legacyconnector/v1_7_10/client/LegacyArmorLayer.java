package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.vertex.PoseStack;
import legacyconnector.v1_7_10.net.minecraft.client.model.ModelBiped;
import legacyconnector.v1_7_10.net.minecraft.item.ItemArmor;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemAdapter;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EventBridge1710;
import org.slf4j.LoggerFactory;

/**
 * Draws legacy armor: 1.7.10 armor is a texture on a ModelBiped (the item's own {@code getArmorModel} when it has one), which modern
 * armor rendering knows nothing about because legacy armor items are not modern armor items.
 */
public class LegacyArmorLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static ModelBiped outer;
    private static ModelBiped inner;
    private static ModelBiped posed;
    private static int failures;
    private static int passFailures;

    public LegacyArmorLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    /**
     * 1.7.10 skins had no outer layer, so legacy armor was made to cover only the body: where a player wears it, the skin's
     * outer layer (hat, jacket and sleeves, trousers) is hidden instead of poking through it (Fisk's Heroes' suits).
     */
    public static void registerOverlayHiding() {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderPlayerEvent.Pre e) -> {
            var player = e.getEntity();
            var model = e.getRenderer().getModel();
            if (legacyArmor(player, EquipmentSlot.HEAD)) model.hat.visible = false;
            if (hidesSleeves(player)) {
                model.jacket.visible = false;
                model.leftSleeve.visible = false;
                model.rightSleeve.visible = false;
            }
            if (legacyArmor(player, EquipmentSlot.LEGS)) {
                model.leftPants.visible = false;
                model.rightPants.visible = false;
            }
        });
    }

    /** Whether the skin's sleeves are hidden: a legacy chestplate is worn (both views; first person: {@code PlayerRendererLegacySleeveMixin}). */
    public static boolean hidesSleeves(LivingEntity entity) {
        return legacyArmor(entity, EquipmentSlot.CHEST);
    }

    static boolean legacyArmor(LivingEntity entity, EquipmentSlot slot) {
        var stack = entity.getItemBySlot(slot);
        return !stack.isEmpty() && stack.getItem() instanceof LegacyItemAdapter adapter && adapter.legacyItem() instanceof ItemArmor;
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
            float netHeadYaw, float headPitch) {
        if (failures > 20) return;
        var handled = entity instanceof net.minecraft.world.entity.player.Player && passFailures <= 20 && ClientEvents1710.wantsArmorPasses()
                && EntityBridge.wrap(entity) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer p ? p : null;
        pose.pushPose();
        org.kylebeep.legacyconnector.client.ScreenLayering.armor(pose.last().pose(), com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrix());
        for (int slot = 0; slot < 4; slot++) {
            var stack = entity.getItemBySlot(SLOTS[slot]);
            if (handled != null && passAnswered(handled, slot, stack, entity, pose, buffers, light,
                    new ArmorPasses1710.Walk(limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, partialTick))) continue;
            if (stack.isEmpty() || !(stack.getItem() instanceof LegacyItemAdapter adapter) || !(adapter.legacyItem() instanceof ItemArmor armor)) continue; // 1.7.10 drew it as the slot it is in, whatever slot it is made for
            RenderContext.beginWorld(pose, buffers, light, LivingEntityRenderer.getOverlayCoords(entity, 0.0F));
            try {
                var legacyEntity = EntityBridge.wrap(entity);
                var legacyStack = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack);
                // Armor made for players answers texture and model per wearer, and a mod that only knows players and its own humanoids answers null for
                // anything else (Legends' suits: LegendsRenderHelper.canRenderArmor): a vanilla armor stand then showed the default (leather) texture on the
                // default model. 1.7.10 had no armor stands, so the stand is asked with the viewing player as the wearer, which is who put the suit on it.
                Object asker = legacyEntity;
                String path = armor.getArmorTexture(legacyStack, legacyEntity, slot, null);
                if (path == null && entity instanceof net.minecraft.world.entity.decoration.ArmorStand) {
                    var viewer = net.minecraft.client.Minecraft.getInstance().player;
                    if (viewer != null) {
                        Object viewerView = EntityBridge.wrap(viewer);
                        String viaViewer = armor.getArmorTexture(legacyStack, (legacyconnector.v1_7_10.net.minecraft.entity.Entity) viewerView, slot, null);
                        if (viaViewer != null) {
                            path = viaViewer;
                            asker = viewerView;
                        }
                    }
                }
                ModelBiped model = armor.getArmorModel((legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase) asker, legacyStack, slot);
                if (model == null) {
                    if (outer == null) {
                        outer = new ModelBiped(1.0F);
                        inner = new ModelBiped(0.5F);
                    }
                    model = slot == 2 ? inner : outer;
                    // 1.7.10's RenderPlayer picked the parts per slot on the vanilla model only, before ForgeHooksClient.getArmorModel: a model the
                    // item supplies keeps the visibility it set itself (Fisk's suit model draws the whole body from the chest piece)
                    model.bipedHead.showModel = slot == 0;
                    model.bipedHeadwear.showModel = slot == 0;
                    model.bipedBody.showModel = slot == 1 || slot == 2;
                    model.bipedRightArm.showModel = slot == 1;
                    model.bipedLeftArm.showModel = slot == 1;
                    model.bipedRightLeg.showModel = slot == 2 || slot == 3;
                    model.bipedLeftLeg.showModel = slot == 2 || slot == 3;
                }
                ResourceLocation texture = path != null ? textureOf(path) : defaultTexture(armor, slot, "");
                model.isSneak = entity.isCrouching();
                model.isRiding = entity.isPassenger() && (entity.getVehicle() == null || entity.getVehicle().shouldRiderSit());
                model.isChild = entity.isBaby();
                model.onGround = entity.getAttackAnim(partialTick);
                HeldPose1710.apply(model, entity);
                RenderContext.bindTexture(texture);
                RenderContext.setArmorLayering(true);
                // 1.7.10 tinted dyeable armor (leather, and a mod's own: any item whose getColor answers) and drew its overlay on top.
                // An item that answers the same texture for the overlay pass (IC2's quantum suit) painted over the tint with it
                int color = armor.getColor(legacyStack);
                ResourceLocation top = null;
                if (color != -1) {
                    String overlay = armor.getArmorTexture(legacyStack, legacyEntity, slot, "overlay");
                    top = overlay != null ? textureOf(overlay) : defaultTexture(armor, slot, "_overlay");
                    if (!top.equals(texture)) RenderContext.color((color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F, 1.0F);
                }
                boolean overlaid = top != null && !top.equals(texture) && exists(top), glint = glints(legacyStack);
                RenderContext.setLayersMatch(overlaid || glint);
                // the armor takes the wearer's modern pose: animation mods, modern crouching, slim arms (LegacyArmorPose)
                org.kylebeep.legacyconnector.client.LegacyArmorPose.begin(entity, org.kylebeep.legacyconnector.client.LegacyArmorPose.modelOf(entity), model.bipedHead, model.bipedBody, model.bipedRightArm,
                        model.bipedLeftArm, model.bipedRightLeg, model.bipedLeftLeg);
                model.render(legacyEntity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, 0.0625F);
                if (overlaid) {
                    RenderContext.bindTexture(top);
                    RenderContext.color(1.0F, 1.0F, 1.0F, 1.0F);
                    model.render(legacyEntity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, 0.0625F);
                }
                if (glint) {
                    ModelBiped worn = model;
                    RenderContext.drawArmorGlint(pose, buffers, light, LivingEntityRenderer.getOverlayCoords(entity, 0.0F),
                            () -> worn.render(legacyEntity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, 0.0625F));
                }
            } catch (RuntimeException | LinkageError e) {
                RenderContext.failed();
                if (failures++ < 3) LoggerFactory.getLogger("LegacyConnector/Render").error("Legacy armor {} failed to render", armor.getClass().getName(), e);
            } finally {
                org.kylebeep.legacyconnector.client.LegacyArmorPose.end();
                RenderContext.setArmorLayering(false);
                RenderContext.setLayersMatch(false);
                RenderContext.end();
            }
        }
        pose.popPose();
    }

    private boolean passAnswered(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, int slot, net.minecraft.world.item.ItemStack stack, T entity,
            PoseStack pose, MultiBufferSource buffers, int light, ArmorPasses1710.Walk walk) {
        try {
            if (posed == null) posed = new ModelBiped(0.0F);
            posed.isSneak = entity.isCrouching();
            posed.isRiding = entity.isPassenger() && (entity.getVehicle() == null || entity.getVehicle().shouldRiderSit());
            posed.onGround = entity.getAttackAnim(walk.partial());
            HeldPose1710.apply(posed, entity);
            return ArmorPasses1710.answered(player, EventBridge1710.playerRenderer(), slot,
                    stack.isEmpty() ? null : legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack), getParentModel(), posed, walk,
                    pose, buffers, light, LivingEntityRenderer.getOverlayCoords(entity, 0.0F));
        } catch (RuntimeException | LinkageError e) {
            if (passFailures++ < 3) LoggerFactory.getLogger("LegacyConnector/Render").error("A legacy armor pass failed to render", e);
            return false;
        }
    }

    /**
     * 1.7.10's RenderPlayer and RenderBiped asked {@code isItemEnchanted} for worn armor, not {@code hasEffect}: an item that only shines in the
     * inventory does not shine when worn. The modern component that switches the glint off is heeded.
     */
    static boolean glints(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
        return stack.isItemEnchanted()
                && !Boolean.FALSE.equals(stack.mcc$modern().get(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE));
    }

    /**
     * True when the entity wears legacy armor on its head: {@code CustomHeadLayerLegacyArmorMixin} then skips the vanilla head layer, which
     * would draw the non-armor item as a floating 3D item on top of the armor this layer draws.
     */
    public static boolean drawsHead(LivingEntity entity) {
        var item = entity.getItemBySlot(EquipmentSlot.HEAD).getItem();
        if (item instanceof LegacyItemAdapter a && a.legacyItem() instanceof ItemArmor) return true;
        // 1.12.2: LayerCustomHead skipped an ItemArmor of the head slot too (Thaumcraft's goggles and crimson hoods floated as items on the head)
        return item instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item l
                && l.legacy() instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemArmor armor
                && armor.armorType == legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.HEAD;
    }

    /** A 1.7.10 item that is no block: on a head that game drew only blocks, skulls and armor. */
    public static boolean notOnHeads(net.minecraft.world.item.Item item) {
        return item instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemHolder holder && holder.legacyItem() != null
                && !(holder.legacyItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemBlock);
    }

    private static ResourceLocation defaultTexture(ItemArmor armor, int slot, String suffix) {
        String prefix = OwnArmorNames.prefix(armor);
        int layer = slot == 2 ? 2 : 1;
        ResourceLocation texture = textureOf("textures/models/armor/" + prefix + "_layer_" + layer + suffix + ".png");
        if (armor.renderIndex < 5 || exists(texture)) return texture;
        // a mod's own prefix up to Minecraft 1.5.2 names a file of its jar, /armor/<prefix>_1.png
        return textureOf("/armor/" + prefix + "_" + layer + (suffix.isEmpty() ? "" : "_b") + ".png");
    }

    private static boolean exists(ResourceLocation texture) {
        return net.minecraft.client.Minecraft.getInstance().getResourceManager().getResource(texture).isPresent();
    }

    private static ResourceLocation textureOf(String path) {
        int colon = path.indexOf(':');
        return colon < 0 ? TextureLocations.modern("minecraft", path) : TextureLocations.modern(path.substring(0, colon), path.substring(colon + 1));
    }
}
