package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.Map;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.resources.model.Material;
import net.minecraft.world.level.block.state.properties.WoodType;
import org.kylebeep.legacyconnector.core.client.UnlistedWoodSigns;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** The sign textures of a wood type that is neither registered nor added to {@code Sheets}: by its name ({@link UnlistedWoodSigns}). */
@Mixin(Sheets.class)
public abstract class SheetsUnlistedWoodMixin {
    @Shadow
    @Final
    public static Map<WoodType, Material> SIGN_MATERIALS;
    @Shadow
    @Final
    public static Map<WoodType, Material> HANGING_SIGN_MATERIALS;

    @Shadow
    private static Material createSignMaterial(WoodType wood) {
        throw new AssertionError();
    }

    @Shadow
    private static Material createHangingSignMaterial(WoodType wood) {
        throw new AssertionError();
    }

    @ModifyReturnValue(method = "getSignMaterial", at = @At("RETURN"))
    private static Material legacyconnector$sign(Material found, WoodType wood) {
        return UnlistedWoodSigns.material(found, SIGN_MATERIALS, wood, w -> createSignMaterial(w));
    }

    @ModifyReturnValue(method = "getHangingSignMaterial", at = @At("RETURN"))
    private static Material legacyconnector$hangingSign(Material found, WoodType wood) {
        return UnlistedWoodSigns.material(found, HANGING_SIGN_MATERIALS, wood, w -> createHangingSignMaterial(w));
    }
}
