package org.kylepitcock.legacyconnector.mixin;

import java.util.List;
import net.minecraft.core.NonNullList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Empties a growable {@code NonNullList} in one step. Vanilla's {@code clear()} falls back to {@code AbstractList.clear}, which removes the
 * first element over and over, and each removal moves the rest of the array: time grows with the square of the size. The creative search
 * clears its list of every item on each key press and window resize; with the items of a large pack (legacy subtypes add many) one key
 * press held the game for more than a second. The result is the same empty list.
 */
@Mixin(NonNullList.class)
public abstract class NonNullListClearMixin {
    @Shadow @Final private List<?> list;
    @Shadow @Final private Object defaultValue;

    @Inject(method = "clear()V", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$clearAtOnce(CallbackInfo ci) {
        if (defaultValue != null) return; // a fixed-size list is filled with its default instead; vanilla's loop is already linear
        list.clear();
        ci.cancel();
    }
}
