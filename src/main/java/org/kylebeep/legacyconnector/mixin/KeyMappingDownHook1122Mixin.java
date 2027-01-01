package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.KeyMapping;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodEnds1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Coremod hook site (generic, {@code CoremodEnds1122.Client.KEY_DOWN}): 1.12.2 coremods change whether a key counts as held. Applied only when one hooks that method. */
@CoremodHook
// sneak and sprint are toggle keys, which answer without asking the class above
@Mixin({KeyMapping.class, net.minecraft.client.ToggleKeyMapping.class})
public abstract class KeyMappingDownHook1122Mixin {
    @ModifyReturnValue(method = "isDown", at = @At("RETURN"), require = 0)
    private boolean legacyconnector$coremodKeyDown(boolean own) {
        return CoremodEnds1122.Client.keyDown(this, own);
    }
}
