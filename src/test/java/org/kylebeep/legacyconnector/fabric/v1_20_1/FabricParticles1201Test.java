package org.kylebeep.legacyconnector.fabric.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.brigadier.StringReader;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyParticleDeserializer;

class FabricParticles1201Test {
    @Test
    void aTypeMadeWithADeserializerHasBothCodecs() {
        LegacyParticleDeserializer<DustParticleOptions> deserializer = new LegacyParticleDeserializer<>() {
            @Override
            public DustParticleOptions fromCommand(ParticleType<DustParticleOptions> type, StringReader reader) {
                return null;
            }

            @Override
            public DustParticleOptions fromNetwork(ParticleType<DustParticleOptions> type, FriendlyByteBuf buffer) {
                return null;
            }
        };
        ParticleType<DustParticleOptions> type = FabricObjects.complexParticle(true, deserializer);
        assertTrue(type.getOverrideLimiter());
        assertNotNull(type.codec());
        assertSame(type.codec(), type.codec());
        assertNotNull(type.streamCodec());
    }
}
