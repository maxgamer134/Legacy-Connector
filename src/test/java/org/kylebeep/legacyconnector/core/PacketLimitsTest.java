package org.kylebeep.legacyconnector.core;

import java.util.Random;
import java.util.zip.Deflater;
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

    /** A part that does not compress at all, with the header of its packet and the size in front of the compressed data. */
    @Test
    void everyPartFitsAVanillaFrame() {
        int packet = PacketLimits.splitAbove(PacketLimits.VANILLA_MAX_UNCOMPRESSED);
        byte[] noise = new byte[packet];
        new Random(1).nextBytes(noise);
        Deflater deflater = new Deflater();
        deflater.setInput(noise);
        deflater.finish();
        byte[] buffer = new byte[8192];
        int compressed = 5;
        while (!deflater.finished()) compressed += deflater.deflate(buffer);
        deflater.end();
        assertTrue(compressed <= PacketLimits.VANILLA_MAX_FRAME, compressed + " bytes");
        assertTrue(PacketLimits.splitPart(PacketLimits.VANILLA_MAX_UNCOMPRESSED) < packet);
    }

    @Test
    void aSmallerLimitOfNeoForgeStays() {
        assertEquals(1000, PacketLimits.splitAbove(1000));
        assertEquals(900, PacketLimits.splitPart(900));
    }
}
