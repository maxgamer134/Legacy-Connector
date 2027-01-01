package org.kylebeep.legacyconnector.mixinplugin.late.tags;

import com.google.common.collect.ImmutableSet;
import java.util.List;
import java.util.function.Function;
import org.kylebeep.legacyconnector.v1_18_2.migrate.TagBuilder1182;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

/** What a translated 1.18.2 mod has in {@code Tag.Builder.build}: it forgets the entries that are missing, so the tag is built of the others. */
@Mixin(TagBuilder1182.class)
public abstract class BuilderHook {
    @SuppressWarnings("rawtypes")
    @Inject(method = "build", at = @At(value = "INVOKE", target = "Ljava/util/List;isEmpty()Z"), locals = LocalCapture.CAPTURE_FAILHARD)
    private void mod$forgetMissing(Function tags, Function elements, CallbackInfoReturnable cir, ImmutableSet.Builder values, List missing) {
        System.out.println("TAG missing " + missing);
        missing.clear();
    }
}
