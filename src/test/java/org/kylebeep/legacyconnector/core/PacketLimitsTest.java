package org.kylebeep.legacyconnector.core;

import net.minecraft.network.CompressionDecoder;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The packet limits the layer lifts must match the host's constants, or the mixins (ModifyExpressionValue on the constant, require = 0) silently stop applying. */
class PacketLimitsTest {
    @Test
    void vanillaConstantMatchesTheHost() {
        assertEquals(CompressionDecoder.MAXIMUM_UNCOMPRESSED_LENGTH, PacketLimits.VANILLA_MAX_UNCOMPRESSED,
                "CompressionDecoder.MAXIMUM_UNCOMPRESSED_LENGTH changed: update PacketLimits and the Compression*LimitMixin constants");
    }

    @Test
    void liftedLimitIsLargerAndFitsTheFramePrefix() {
        assertTrue(PacketLimits.MAX_UNCOMPRESSED > PacketLimits.VANILLA_MAX_UNCOMPRESSED);
        // a VarInt of n bytes carries 7n bits: the widened frame prefix must hold the largest packet the compression limit lets through
        long framePrefixMax = (1L << (7 * PacketLimits.FRAME_LENGTH_BYTES)) - 1;
        assertTrue(framePrefixMax >= PacketLimits.MAX_UNCOMPRESSED);
    }
}
