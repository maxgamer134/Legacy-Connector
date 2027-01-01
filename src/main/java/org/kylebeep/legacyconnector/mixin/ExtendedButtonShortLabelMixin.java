package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.FormattedText;
import net.neoforged.neoforge.client.gui.widget.ExtendedButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Forge's {@code ExtendedButton} up to 1.20.1 shortened a label only when it was wider than the dots themselves, so a one letter button 10 pixels wide
 * showed its letter. 1.21.1's shortens whatever is wider than the button less 6 and such a button shows "..." instead (IC2 Classic's comparator and
 * slot filter buttons).
 */
@Mixin(ExtendedButton.class)
public abstract class ExtendedButtonShortLabelMixin {
    @WrapOperation(method = "renderWidget", at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraft/client/gui/Font;ellipsize(Lnet/minecraft/network/chat/FormattedText;I)Lnet/minecraft/network/chat/FormattedText;"))
    private FormattedText lc$shortLabelWhole(Font font, FormattedText label, int room, Operation<FormattedText> ellipsize) {
        return font.width(label) <= font.width("...") ? label : ellipsize.call(font, label, room);
    }
}
