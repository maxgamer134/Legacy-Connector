package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.serialization.Dynamic;
import java.util.stream.Stream;
import net.minecraft.util.datafix.fixes.AttributeModifierIdFix;
import org.kylebeep.legacyconnector.core.OldModifierIds;
import org.spongepowered.asm.mixin.Mixin;

/** The modifiers of a mod's effect that was active when the old world was saved go with the effect ({@link OldModifierIds#upgrade}). */
@Mixin(AttributeModifierIdFix.class)
public abstract class OldEffectModifiersMixin {
    @WrapMethod(method = "fixModifiers")
    private static Stream<Dynamic<?>> legacyconnector$keepEffects(Stream<Dynamic<?>> modifiers, Operation<Stream<Dynamic<?>>> original) {
        return OldModifierIds.upgrade(modifiers, rest -> original.call(rest));
    }
}
