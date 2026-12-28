package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_20_1.client.SheetIds1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * {@code Sheets} holds the very id objects a translated mod reads from {@link SheetIds1201}: mods compare {@code atlas.location() == Sheets.CHEST_SHEET},
 * and the game makes its atlases with the objects of {@code Sheets}. The ids stay equal, so nothing changes for the game and for other mods.
 */
@Mixin(Sheets.class)
public abstract class SheetsIds1201Mixin {
    @ModifyExpressionValue(method = "<clinit>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/resources/Identifier;withDefaultNamespace(Ljava/lang/String;)Lnet/minecraft/resources/Identifier;"), require = 0)
    private static Identifier legacyconnector$sharedId(Identifier id) {
        return SheetIds1201.shared(id);
    }
}
