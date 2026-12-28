package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The game takes an effect off the entity before its changes are removed; the potion is still told the amplifier it had. */
class PotionRemoval1710Test {
    @BeforeAll static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void theAmplifierOfTheLeavingEffectIsKept() {
        var map = new AttributeMap(AttributeSupplier.builder().build());
        var effect = MobEffects.SPEED;
        assertEquals(0, PotionBridge.amplifierAtRemoval(map, effect.value()));
        PotionBridge.record(map, null, new MobEffectInstance(effect, 100, 3), true);
        assertEquals(3, PotionBridge.amplifierAtRemoval(map, effect.value()));
    }
}
