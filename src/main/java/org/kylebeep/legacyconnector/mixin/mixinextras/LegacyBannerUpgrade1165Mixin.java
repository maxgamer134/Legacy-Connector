package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Map;
import org.kylebeep.legacyconnector.v1_16_5.migrate.BannerData1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A banner saved by 1.16 names each layer's pattern by its short code ({@code "Pattern": "cre"}); the world upgrade to 1.20.5's ids
 * ({@code BannerPatternFormatFix}) maps vanilla's codes and leaves any other code as it was, which names no pattern, so the layer is dropped. A
 * code a 1.16 mod gave its pattern with {@code BannerPattern.create} ({@link BannerData1165}), or a 1.19 to 1.20.1 one with the constructor
 * ({@code BannerCodes1201}), is mapped to that pattern's id as well.
 */
@Mixin(targets = "net.minecraft.util.datafix.fixes.BannerPatternFormatFix")
public abstract class LegacyBannerUpgrade1165Mixin {
    @WrapOperation(method = "lambda$fixLayer$1", at = @At(value = "INVOKE", target = "Ljava/util/Map;getOrDefault(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"),
            require = 0)
    private static Object legacyconnector$modPatternCode(Map<Object, Object> vanilla, Object code, Object fallback, Operation<Object> original) {
        if (!vanilla.containsKey(code) && code instanceof String hash) {
            String id = BannerData1165.idOfHash(hash);
            if (id != null) return id;
            var named = org.kylebeep.legacyconnector.v1_20_1.migrate.BannerCodes1201.id(hash);
            if (named != null) return named.toString();
        }
        return original.call(vanilla, code, fallback);
    }
}
