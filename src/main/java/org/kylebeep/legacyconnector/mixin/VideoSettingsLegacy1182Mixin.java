package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.network.chat.Component;
import org.kylebeep.legacyconnector.v1_18_2.client.VideoOptions1182;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.18.2's {@code VideoSettingsScreen} for mods that replace its options: the replaced entries show ({@link VideoOptions1182}), and a GUI scale a mod wrote
 * resizes the display where 1.18.2 did it, after the click ({@link #lc$clickResize}, the old call for mods' hooks) or in {@code mouseReleased}, which 1.21.1
 * only inherits. 1.21.1's own control resizes the display itself and passes both untouched. Merged before the mods' own mixins (priority).
 */
@Mixin(value = VideoSettingsScreen.class, priority = 100)
public abstract class VideoSettingsLegacy1182Mixin extends OptionsSubScreen {
    @Unique
    private int lc$scaleBefore;

    private VideoSettingsLegacy1182Mixin(Screen last, Options options, Component title) {
        super(last, options, title);
    }

    @WrapOperation(method = "addOptions", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/OptionsList;addSmall([Lnet/minecraft/client/OptionInstance;)V"))
    private void lc$replacedOptions(OptionsList list, OptionInstance<?>[] all, Operation<Void> original) {
        VideoOptions1182.addSmall(this.options, all, some -> original.call(list, some), list::addSmall);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"))
    private void lc$rememberScale(double x, double y, int button, CallbackInfoReturnable<Boolean> cir) {
        this.lc$scaleBefore = this.options.guiScale().get();
        VideoOptions1182.guiScaleToApply(this.options, this.lc$scaleBefore);
    }

    /** The place of 1.18.2's own call: after a control took the click, before the graphics warning is asked for. */
    @Inject(method = "mouseClicked", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GpuWarnlistManager;isShowingWarning()Z"))
    private void lc$applyScale(double x, double y, int button, CallbackInfoReturnable<Boolean> cir) {
        if (VideoOptions1182.guiScaleToApply(this.options, this.lc$scaleBefore)) this.lc$clickResize();
    }

    @Unique
    private void lc$clickResize() {
        this.minecraft.resizeGui();
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        int before = this.options.guiScale().get();
        if (super.mouseReleased(x, y, button)) return true;
        if (!this.list.mouseReleased(x, y, button)) return false;
        if (VideoOptions1182.guiScaleToApply(this.options, before)) this.minecraft.resizeGui();
        return true;
    }
}
