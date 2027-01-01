package org.kylebeep.legacyconnector.mixin;

import com.electronwill.nightconfig.core.UnmodifiableCommentedConfig;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A config value that is not in the file has no comment there either. A mod whose own check accepts a missing value (Better Sprinting 1.13.2:
 * {@code defineEnum(path, supplier, o -> true, type)}) never gets it written, but NeoForge compares its comment ("Allowed Values: ...", which Forge 1.13.2
 * did not add) and calls the file incorrect: it was corrected, saved and read again every half second for as long as the game ran.
 */
@Mixin(ModConfigSpec.class)
public abstract class ConfigAbsentValueCommentMixin {
    @ModifyExpressionValue(method = "correct(Lcom/electronwill/nightconfig/core/UnmodifiableConfig;Lcom/electronwill/nightconfig/core/UnmodifiableCommentedConfig;"
            + "Ljava/util/LinkedList;Ljava/util/List;Lcom/electronwill/nightconfig/core/ConfigSpec$CorrectionListener;"
            + "Lcom/electronwill/nightconfig/core/ConfigSpec$CorrectionListener;Z)I",
            at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/common/ModConfigSpec;stringsMatchNormalizingNewLines(Ljava/lang/String;Ljava/lang/String;)Z",
                    ordinal = 1), require = 0)
    private boolean legacyconnector$absentValueHasNoComment(boolean same, @Local(argsOnly = true) UnmodifiableCommentedConfig config,
            @Local(ordinal = 0) String key) {
        return same || !config.valueMap().containsKey(key);
    }
}
