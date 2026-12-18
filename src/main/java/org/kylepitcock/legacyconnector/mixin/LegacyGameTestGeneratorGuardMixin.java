package org.kylepitcock.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.List;
import net.minecraft.gametest.framework.GameTestRegistry;
import net.minecraft.gametest.framework.TestFunction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * Game tests are registered only outside production (a development launch, a game test server). A translated mod's own test generator runs against
 * 1.21.1 content it was not written for (a 1.19.2 generator reading the painting variants, a data-driven registry that is empty until a world loads)
 * and its exception stopped the game in {@code Minecraft.<init>}. A failing generator of a translated mod is reported once and adds no tests;
 * other generators fail as before.
 */
@Mixin(GameTestRegistry.class)
public abstract class LegacyGameTestGeneratorGuardMixin {
    @Unique
    private static final Logger LEGACYCONNECTOR$LOG = LoggerFactory.getLogger("LegacyConnector/LoadGuard");

    @WrapMethod(method = "useTestGeneratorMethod(Ljava/lang/reflect/Method;)Ljava/util/Collection;")
    private static Collection<TestFunction> legacyconnector$containLegacyGenerator(Method method, Operation<Collection<TestFunction>> original) {
        try {
            return original.call(method);
        } catch (RuntimeException e) {
            String module = method.getDeclaringClass().getModule().getName();
            if (module == null || !org.kylepitcock.legacyconnector.v1_20_1.Forge1201Runtime.modIds().contains(module)) throw e;
            Throwable cause = e.getCause() instanceof java.lang.reflect.InvocationTargetException ite && ite.getCause() != null ? ite.getCause() : e;
            LEGACYCONNECTOR$LOG.warn("Legacy mod {}: its game test generator {}.{} failed ({}); its tests are left out", module,
                    method.getDeclaringClass().getName(), method.getName(), cause.toString());
            return List.of();
        }
    }
}
