package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import org.joml.Vector2ic;
import org.kylebeep.legacyconnector.mixinplugin.LegacyHookTargets;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Tooltip1192;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Asks the screen's put-back {@code renderTooltipInternal} where 1.21.1 draws the tooltip's box and images, only when a translated mixin hooks it. */
@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiGraphicsTooltipLegacy1192Mixin {
    @Unique
    private static byte legacyconnector$path;

    @Unique
    private static Tooltip1192.Host legacyconnector$screen() {
        // the target class must be prepared before the question is final: a screen exists
        if (!(Minecraft.getInstance().screen instanceof Tooltip1192.Host h)) return null;
        byte b = legacyconnector$path;
        if (b == 0) legacyconnector$path = b = LegacyHookTargets.hooked("net/minecraft/client/gui/screens/Screen", "renderTooltipInternal",
                "(Lcom/mojang/blaze3d/vertex/PoseStack;Ljava/util/List;II)V") ? (byte) 2 : (byte) 1;
        return b == 2 ? h : null;
    }

    @WrapOperation(method = "renderTooltipInternal", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;drawManaged(Ljava/lang/Runnable;)V"),
            require = 0)
    private void legacyconnector$box(GuiGraphicsExtractor self, Runnable draw, Operation<Void> original, @Local(argsOnly = true) List<ClientTooltipComponent> components,
            @Local(argsOnly = true, ordinal = 0) int mouseX, @Local(argsOnly = true, ordinal = 1) int mouseY, @Local Vector2ic at,
            @Local RenderTooltipEvent.Color c) {
        Tooltip1192.Host screen = legacyconnector$screen();
        if (screen == null || Tooltip1192.box(screen, self, components, mouseX, mouseY, Tooltip1192.rects(at.x(), at.y(),
                Tooltip1192.width(components, c.getFont()), Tooltip1192.height(components), 400,
                c.getBackgroundStart(), c.getBackgroundEnd(), c.getBorderStart(), c.getBorderEnd()))) original.call(self, draw);
    }

    @WrapOperation(method = "renderTooltipInternal", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipComponent;renderImage(Lnet/minecraft/client/gui/Font;IILnet/minecraft/client/gui/GuiGraphics;)V"),
            require = 0)
    private void legacyconnector$image(ClientTooltipComponent component, Font font, int x, int y, GuiGraphicsExtractor g, Operation<Void> original,
            @Local(argsOnly = true) List<ClientTooltipComponent> components, @Local(argsOnly = true, ordinal = 0) int mouseX, @Local(argsOnly = true, ordinal = 1) int mouseY) {
        Tooltip1192.Host screen = legacyconnector$screen();
        if (screen == null) original.call(component, font, x, y, g);
        else Tooltip1192.image(screen, g, component, font, x, y, components, mouseX, mouseY);
    }
}
