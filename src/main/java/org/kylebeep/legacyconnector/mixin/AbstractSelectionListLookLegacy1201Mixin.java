package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSelectionList;
import org.kylebeep.legacyconnector.v1_15_2.migrate.Gui1152;
import org.kylebeep.legacyconnector.v1_15_2.migrate.LegacyListBackground1152;
import org.kylebeep.legacyconnector.v1_15_2.migrate.LegacyListHoles1152;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyListBackground1192;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyListBackground1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyListDirt1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyListLook;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MenuDirt1192;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Up to 1.20.4 a list's render (read in 1.14.4 to 1.20.1) called the empty hook {@code renderBackground}, then drew the dirt unless
 * {@code setRenderBackground(false)}, the bars and shades above and below unless {@code setRenderTopAndBottom(false)}, and the box around the chosen row
 * unless {@code setRenderSelection(false)}. An old mod's list is drawn so again ({@link LegacyListDirt1201}), its scroll bar where it was. The switches
 * start as true, so a list no old mod made or touched is drawn as before.
 */
@Mixin(AbstractSelectionList.class)
public abstract class AbstractSelectionListLookLegacy1201Mixin implements LegacyListLook {
    @Unique
    private boolean legacyconnector$noBackground, legacyconnector$noTopAndBottom, legacyconnector$noSelection, legacyconnector$unclipped;
    /** The size the old constructor or {@code updateSize} was given, or -1; the era of a list the layer built, else 0. */
    @Unique
    private int legacyconnector$width = -1, legacyconnector$height = -1, legacyconnector$era;

    @Override
    public void legacyconnector$renderBackground(boolean render) {
        legacyconnector$noBackground = !render;
    }

    @Override
    public void legacyconnector$renderTopAndBottom(boolean render) {
        legacyconnector$noTopAndBottom = !render;
    }

    @Override
    public void legacyconnector$renderSelection(boolean render) {
        legacyconnector$noSelection = !render;
    }

    @Override
    public void legacyconnector$size(int width, int height) {
        legacyconnector$width = width;
        legacyconnector$height = height;
    }

    @Override
    public void legacyconnector$era(int era) {
        legacyconnector$era = era;
    }

    @Shadow
    protected abstract int getScrollbarPosition();

    @Unique
    private AbstractSelectionList<?> legacyconnector$self() {
        return (AbstractSelectionList<?>) (Object) this;
    }

    @Override
    public int legacyconnector$look() {
        return legacyconnector$era != LegacyListDirt1201.NONE ? legacyconnector$era : LegacyListDirt1201.era(getClass());
    }

    @Override
    public int legacyconnector$oldWidth() {
        return legacyconnector$width >= 0 ? legacyconnector$width : legacyconnector$self().getWidth();
    }

    @Override
    public int legacyconnector$oldHeight() {
        return legacyconnector$height >= 0 ? legacyconnector$height : legacyconnector$self().getHeight();
    }

    @Override
    public boolean legacyconnector$hasOldSize() {
        return legacyconnector$width >= 0;
    }

    /** The rows and the box around the chosen one stood, and rows were found under the mouse, from the middle of the width the list was built with, whatever its right edge (1.14.4 to 1.20.1). */
    @ModifyExpressionValue(method = {"getRowLeft", "getEntryAtPosition", "renderSelection"}, at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/gui/components/AbstractSelectionList;width:I"))
    private int legacyconnector$rowMiddle(int width) {
        return legacyconnector$width >= 0 ? legacyconnector$width : width;
    }

    /** A row took the mouse only left of the scroll bar ({@code getEntryAtPosition} of 1.14.4 to 1.20.1): rows can reach under it. */
    @ModifyReturnValue(method = "getEntryAtPosition", at = @At("RETURN"))
    private AbstractSelectionList.Entry<?> legacyconnector$leftOfTheBar(AbstractSelectionList.Entry<?> entry, double mouseX, double mouseY) {
        return entry != null && legacyconnector$look() != LegacyListDirt1201.NONE && mouseX >= getScrollbarPosition() ? null : entry;
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void legacyconnector$built(net.minecraft.client.Minecraft minecraft, int width, int height, int top, int itemHeight, CallbackInfo ci) {
        int screen = LegacyListDirt1201.takeHeight();
        if (screen >= 0) legacyconnector$size(width, screen);
    }

    @Inject(method = "renderListBackground", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$background(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (this instanceof LegacyListBackground1201 own) own.renderBackground(graphics);
        if (this instanceof LegacyListBackground1192 own) own.renderBackground(graphics.pose());
        if (this instanceof LegacyListBackground1152 own) own.renderBackground();
        int era = legacyconnector$look();
        if (!legacyconnector$noBackground && era == LegacyListDirt1201.NONE) return;
        ci.cancel();
        if (legacyconnector$noBackground) return;
        AbstractSelectionList<?> list = legacyconnector$self();
        LegacyListDirt1201.drawBehind(graphics, era, LegacyListDirt1201.behind(era, list.getX(), list.getY(), list.getRight(), list.getBottom(),
                (int) list.getScrollAmount()), MenuDirt1192.of(this));
    }

    @Inject(method = "renderListSeparators", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$topAndBottom(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        int era = legacyconnector$look();
        if (!legacyconnector$noTopAndBottom && era == LegacyListDirt1201.NONE) return;
        ci.cancel();
        if (legacyconnector$noTopAndBottom) return;
        AbstractSelectionList<?> list = legacyconnector$self();
        int left = list.getX(), top = list.getY(), bottom = list.getBottom(), width = legacyconnector$oldWidth();
        int height = legacyconnector$height >= 0 ? legacyconnector$height : graphics.guiHeight();
        if (era == LegacyListDirt1201.HOLES) {
            Gui1152.renderHoles(list, top, bottom, height);
        } else {
            LegacyListDirt1201.drawStrips(graphics, era, LegacyListDirt1201.above(left, top, width), LegacyListDirt1201.below(left, bottom, width, height),
                    MenuDirt1192.of(this));
        }
        LegacyListDirt1201.drawShades(graphics, left, top, list.getRight(), bottom);
    }

    /**
     * Up to 1.19 the rows were not clipped: with the strips left out, or replaced by the list's own, a half scrolled row stuck out. Under the layer's own
     * strips clipping looks the same.
     */
    @WrapWithCondition(method = "renderWidget", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/AbstractSelectionList;enableScissor(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"))
    private boolean legacyconnector$clip(AbstractSelectionList<?> list, GuiGraphicsExtractor graphics) {
        int era = legacyconnector$look();
        legacyconnector$unclipped = era == LegacyListDirt1201.SWITCHES && legacyconnector$noTopAndBottom
                || era == LegacyListDirt1201.HOLES && this instanceof LegacyListHoles1152;
        return !legacyconnector$unclipped;
    }

    @WrapWithCondition(method = "renderWidget", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;disableScissor()V"))
    private boolean legacyconnector$unclip(GuiGraphicsExtractor graphics) {
        return !legacyconnector$unclipped;
    }

    @Inject(method = "getDefaultScrollbarPosition", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$scrollbar(CallbackInfoReturnable<Integer> cir) {
        if (legacyconnector$look() == LegacyListDirt1201.NONE) return;
        int shift = LegacyListDirt1201.scrollbarShift(getClass());
        if (shift >= 0) cir.setReturnValue(LegacyListDirt1201.scrollbar(legacyconnector$oldWidth(), shift));
    }

    @Inject(method = "renderSelection", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$selection(GuiGraphicsExtractor graphics, int top, int width, int height, int outer, int inner, CallbackInfo ci) {
        if (legacyconnector$noSelection) ci.cancel();
    }
}
