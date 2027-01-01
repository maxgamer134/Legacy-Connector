package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.serialization.Dynamic;
import org.kylebeep.legacyconnector.core.OldForgeStacks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Every stack the game's upgrade finds in an old world (chunks, players, entities, stacks in stacks) keeps its capability data ({@link OldForgeStacks}). */
@Mixin(targets = "net.minecraft.util.datafix.fixes.ItemStackComponentizationFix$ItemStackData")
public abstract class OldForgeStackCapsMixin {
    @ModifyReturnValue(method = "write", at = @At("RETURN"))
    private Dynamic<?> legacyconnector$keepCaps(Dynamic<?> stack) {
        return OldForgeStacks.upgraded(stack);
    }
}
