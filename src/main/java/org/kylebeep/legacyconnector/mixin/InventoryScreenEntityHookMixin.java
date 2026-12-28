package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook sites (generic, {@code CoremodSites.Client.INVENTORY_ENTITY_SCALE}, {@code INVENTORY_ENTITY_X}, {@code INVENTORY_ENTITY_LIFT}): 1.7.10
 * coremods passed the size and x of the entity drawn in the inventory (GuiInventory.drawEntityOnScreen) through hooks, and moved the model right after
 * the scale. 1.21's {@code renderEntityInInventoryFollowsAngle} draws it the same way (position, scale, model translation, rotation). The scale hook gets
 * the legacy scale before 1.21 divides it by the entity's own scale; the feet y offered is where the model's feet are drawn; the lift is added to the
 * model translation (applied after the scale, before the rotation, as the legacy glTranslatef). A no-op without such hooks.
 */
@CoremodHook
@Mixin(InventoryScreen.class)
public abstract class InventoryScreenEntityHookMixin {
    @WrapOperation(method = "renderEntityInInventoryFollowsAngle", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/InventoryScreen;"
            + "renderEntityInInventory(Lnet/minecraft/client/gui/GuiGraphicsExtractor;FFFLorg/joml/Vector3f;Lorg/joml/Quaternionf;Lorg/joml/Quaternionf;"
            + "Lnet/minecraft/world/entity/LivingEntity;)V"), require = 0)
    private static void legacyconnector$coremodInventoryEntity(GuiGraphicsExtractor graphics, float x, float y, float scale, Vector3f translation, Quaternionf pose,
            Quaternionf camera, LivingEntity entity, Operation<Void> original, @Local(argsOnly = true, ordinal = 4) int legacyScale) {
        if (CoremodSites.Client.INVENTORY_ENTITY_SCALE.listed() || CoremodSites.Client.INVENTORY_ENTITY_X.listed()
                || CoremodSites.Client.INVENTORY_ENTITY_LIFT.listed()) {
            float feetY = y + translation.y * scale;
            if (CoremodSites.Client.INVENTORY_ENTITY_LIFT.listed()) {
                float lift = CoremodSites.Client.inventoryLift(entity, x, feetY);
                if (lift != 0.0F) translation = new Vector3f(translation.x, translation.y + lift, translation.z);
            }
            if (CoremodSites.Client.INVENTORY_ENTITY_SCALE.listed()) scale = CoremodSites.Client.inventoryScale(entity, legacyScale) / entity.getScale();
            if (CoremodSites.Client.INVENTORY_ENTITY_X.listed()) x = CoremodSites.Client.inventoryX(entity, x, feetY);
        }
        original.call(graphics, x, y, scale, translation, pose, camera, entity);
    }
}
