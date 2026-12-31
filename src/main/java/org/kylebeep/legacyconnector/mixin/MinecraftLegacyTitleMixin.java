package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Minecraft;
import org.kylebeep.legacyconnector.core.client.OldWindow;
import org.kylebeep.legacyconnector.mixinplugin.ReportUnapplied;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The game writes its title anew with every screen; the old ones never did, so the title a legacy mod gave the window stays. */
@ReportUnapplied
@Mixin(Minecraft.class)
public abstract class MinecraftLegacyTitleMixin {
    @ModifyReturnValue(method = "createTitle", at = @At("RETURN"), require = 0)
    private String legacyconnector$titleOfAMod(String title) {
        String set = OldWindow.title();
        return set == null ? title : set;
    }
}
