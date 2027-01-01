package org.kylebeep.legacyconnector.mixin;

import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import org.kylebeep.legacyconnector.v1_20_1.migrate.BridgeHelpers;
import org.kylebeep.legacyconnector.v1_20_1.migrate.CutGrid1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps where in its grid a crafting input lies, for recipes of 1.20.1 and older that look at the whole grid ({@link CutGrid1201}). Every lookup passes here: four
 * numbers are kept, nothing is made until a recipe of a hosted mod is asked.
 */
@Mixin(CraftingInput.class)
public abstract class CraftingInputPlace1201Mixin implements CutGrid1201 {
    @Unique
    private int legacyconnector$gridWidth;
    @Unique
    private int legacyconnector$gridHeight;
    @Unique
    private int legacyconnector$left;
    @Unique
    private int legacyconnector$top;
    @Unique
    private BridgeHelpers.GridContainer legacyconnector$shown;

    @Override
    public int legacyconnector$gridWidth() {
        return legacyconnector$gridWidth;
    }

    @Override
    public int legacyconnector$gridHeight() {
        return legacyconnector$gridHeight;
    }

    @Override
    public int legacyconnector$left() {
        return legacyconnector$left;
    }

    @Override
    public int legacyconnector$top() {
        return legacyconnector$top;
    }

    @Override
    public void legacyconnector$cutFrom(int width, int height, int left, int top) {
        legacyconnector$gridWidth = width;
        legacyconnector$gridHeight = height;
        legacyconnector$left = left;
        legacyconnector$top = top;
    }

    @Override
    public BridgeHelpers.GridContainer legacyconnector$shown() {
        return legacyconnector$shown;
    }

    @Override
    public void legacyconnector$shown(BridgeHelpers.GridContainer container) {
        legacyconnector$shown = container;
    }

    @Inject(method = "ofPositioned(IILjava/util/List;)Lnet/minecraft/world/item/crafting/CraftingInput$Positioned;", at = @At("RETURN"))
    private static void legacyconnector$cut(int width, int height, List<ItemStack> items, CallbackInfoReturnable<CraftingInput.Positioned> cir) {
        CraftingInput.Positioned cut = cir.getReturnValue();
        CraftingInput input = cut.input();
        if (input == CraftingInput.EMPTY || input.width() == width && input.height() == height) return;
        ((CutGrid1201) input).legacyconnector$cutFrom(width, height, cut.left(), cut.top());
    }
}
