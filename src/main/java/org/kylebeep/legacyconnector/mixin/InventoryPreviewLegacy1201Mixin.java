package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.LivingEntity;
import org.kylebeep.legacyconnector.v1_20_1.migrate.InventoryPreview1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Hooks of 1.20.1's draw of the inventory's player ({@code E} and {@code S} rows of {@code mixin-targets.tsv}): the old call is made in
 * {@code lc$legacyPreview} with the old arguments, and 1.21.1's box moves by what the hooks changed there ({@link InventoryPreview1201}).
 */
@Mixin(value = InventoryScreen.class, priority = 100)
public abstract class InventoryPreviewLegacy1201Mixin {
    public void lc$legacyPreview(GuiGraphicsExtractor graphics, int x, int y, int scale, float angleX, float angleY, LivingEntity entity) {
        InventoryPreview1201.draw(graphics, x, y, scale, angleX, angleY, entity);
    }

    @WrapOperation(method = "renderBg", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/InventoryScreen;"
            + "renderEntityInInventoryFollowsMouse(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIIIIFFFLnet/minecraft/world/entity/LivingEntity;)V"))
    private void legacyconnector$preview(GuiGraphicsExtractor graphics, int x1, int y1, int x2, int y2, int scale, float yOffset, float mouseX, float mouseY,
            LivingEntity entity, Operation<Void> original) {
        // 1.21.1 draws in (left + 26, top + 8, left + 75, top + 78), 1.20.1 drew at (left + 51, top + 75), looking from (left + 51, top + 25)
        int x = x1 + 25, y = y1 + 67;
        InventoryPreview1201.Drawn before = new InventoryPreview1201.Drawn(x, y, scale, x - mouseX, y - 50 - mouseY, entity);
        InventoryPreview1201.take();
        lc$legacyPreview(graphics, x, y, scale, before.angleX(), before.angleY(), entity);
        InventoryPreview1201.Drawn after = InventoryPreview1201.take();
        if (after == null) return;
        if (after.equals(before) || after.entity() == null) {
            original.call(graphics, x1, y1, x2, y2, scale, yOffset, mouseX, mouseY, after.entity());
            return;
        }
        InventoryPreview1201.Box b = InventoryPreview1201.move(new InventoryPreview1201.Box(x1, y1, x2, y2, scale, mouseX, mouseY), before, after, yOffset,
                after.entity().getBbHeight(), after.entity().getScale());
        original.call(graphics, b.x1(), b.y1(), b.x2(), b.y2(), b.scale(), yOffset, b.mouseX(), b.mouseY(), after.entity());
    }
}
