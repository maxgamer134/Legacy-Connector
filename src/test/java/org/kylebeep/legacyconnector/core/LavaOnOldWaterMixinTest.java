package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import net.minecraft.world.level.material.LavaFluid;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.mixin.LavaOnOldWaterMixin;
import org.spongepowered.asm.mixin.injection.Inject;

/** The mixin sits on a method the game's lava has itself, with the values that method is given. */
class LavaOnOldWaterMixinTest {
    @Test
    void itsMethodIsTheLavas() {
        var handler = Arrays.stream(LavaOnOldWaterMixin.class.getDeclaredMethods()).filter(m -> m.isAnnotationPresent(Inject.class)).findFirst().orElseThrow();
        var name = handler.getAnnotation(Inject.class).method()[0];
        var given = Arrays.asList(handler.getParameterTypes());
        assertEquals(1, Arrays.stream(LavaFluid.class.getDeclaredMethods()).filter(m -> m.getName().equals(name)
                && Arrays.asList(m.getParameterTypes()).equals(given.subList(0, given.size() - 1))).count());
    }
}
