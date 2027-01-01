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
        int packet = PacketLimits.SPLIT_ABOVE;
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

    /** What the game sends by itself stays one packet: a split one is put together on the game's thread, where a later one can pass it. */
    @Test
    void whatFitsAFrameIsNotSplit() {
        int size = PacketLimits.VANILLA_MAX_UNCOMPRESSED;
        byte[] text = new byte[size];
        for (int i = 0; i < size; i++) text[i] = (byte) ("minecraft:stone".charAt(i % 15));
        for (int length : new int[] {1000, PacketLimits.SPLIT_ABOVE, PacketLimits.SPLIT_ABOVE + 1, 5_000_000, size}) {
            assertEquals(size, PacketLimits.splitAbove(size, text, length), length + " bytes");
        }
    }

    @Test
    void whatDoesNotFitAFrameIsSplit() {
        int size = PacketLimits.VANILLA_MAX_UNCOMPRESSED;
        byte[] noise = new byte[size];
        new Random(2).nextBytes(noise);
        assertEquals(size, PacketLimits.splitAbove(size, noise, PacketLimits.SPLIT_ABOVE), "still fits");
        for (int length : new int[] {PacketLimits.SPLIT_ABOVE + 1, 3_000_000, size}) {
            assertEquals(PacketLimits.SPLIT_ABOVE, PacketLimits.splitAbove(size, noise, length), length + " bytes");
        }
    }

    /** Only the written bytes are asked, not the empty rest of the buffer's array. */
    @Test
    void theRestOfTheBufferIsNotAsked() {
        int size = PacketLimits.VANILLA_MAX_UNCOMPRESSED;
        byte[] array = new byte[size];
        new Random(3).nextBytes(array);
        java.util.Arrays.fill(array, 0, 2_500_000, (byte) 7);
        assertEquals(size, PacketLimits.splitAbove(size, array, 2_500_000));
    }

    /** Without compression the frame is as long as the packet; NeoForge splits above 2 MiB there, one byte more than a frame holds. */
    @Test
    void withoutCompressionTheFrameDecides() {
        byte[] any = new byte[16];
        assertEquals(PacketLimits.VANILLA_MAX_FRAME, PacketLimits.splitAbove(2 * 1024 * 1024, any, 2 * 1024 * 1024));
    }

    @Test
    void aSmallerLimitOfNeoForgeStays() {
        assertEquals(1000, PacketLimits.splitAbove(1000, new byte[2000], 2000));
        assertEquals(900, PacketLimits.splitPart(900));
    }
}
