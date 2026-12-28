package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook sites (generic, {@code CoremodSitesRender1122}): 1.12.2 coremods drew under and over GUI items (RenderItem.renderItemAndEffectIntoGUI,
 * renderItemModelIntoGUI, renderItemOverlayIntoGUI) and drew the stack count text themselves. Here the same hooks reach the screen's item drawing.
 * A no-op without such hooks.
 */
@CoremodHook
@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiGraphicsRender1122Mixin {
    private static final String DECORATIONS = "renderItemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V";

    @Inject(method = "renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;IIII)V",
            at = @At("HEAD"), require = 0)
    private void legacyconnector$coremodRender1122GuiItem(LivingEntity holder, Level level, ItemStack stack, int x, int y, int seed, int guiOffset,
            CallbackInfo ci) {
        if (CoremodSitesRender1122.GUI_ITEM.listed() || CoremodSitesRender1122.GUI_ITEM_MODEL.listed()) {
            CoremodSitesRender1122.guiItem((GuiGraphicsExtractor) (Object) this, holder, level, stack, x, y, seed);
        }
    }

    @Inject(method = DECORATIONS, at = @At("HEAD"), require = 0)
    private void legacyconnector$coremodRender1122SlotOverlay(Font font, ItemStack stack, int x, int y, String text, CallbackInfo ci) {
        if (CoremodSitesRender1122.SLOT_OVERLAY.listed()) CoremodSitesRender1122.slotOverlay((GuiGraphicsExtractor) (Object) this, stack, x, y, text);
    }

    @Inject(method = DECORATIONS, at = @At(value = "FIELD", target = "Lnet/minecraft/client/Minecraft;player:Lnet/minecraft/client/player/LocalPlayer;",
            opcode = org.objectweb.asm.Opcodes.GETFIELD), require = 0)
    private void legacyconnector$coremodRender1122AfterBar(Font font, ItemStack stack, int x, int y, String text, CallbackInfo ci) {
        if (CoremodSitesRender1122.SLOT_AFTER_BAR.listed()) CoremodSitesRender1122.slotAfterBar((GuiGraphicsExtractor) (Object) this, stack, x, y);
    }

    @WrapOperation(method = DECORATIONS, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)I"), require = 0)
    private int legacyconnector$coremodRender1122CountText(GuiGraphicsExtractor gui, Font font, String text, int x, int y, int color, boolean shadow,
            Operation<Integer> original) {
        if (CoremodSitesRender1122.SLOT_COUNT_TEXT.listed()) {
            Integer width = CoremodSitesRender1122.slotCountText(gui, text, x, y, color);
            if (width != null) return width;
        }
        return original.call(gui, font, text, x, y, color, shadow);
    }
}
