package org.kylepitcock.legacyconnector.core;

/**
 * Network packet size limits with Legacy Connector installed on both sides. Legacy content makes the join-time packets (recipes, tags,
 * registries) much larger than a vanilla pack's, so the layer lifts the two limits vanilla 1.21.1 puts on them:
 * <ul>
 *   <li>the frame length prefix may be up to 5 VarInt bytes instead of 3 (vanilla: 2,097,151 bytes per frame after compression),
 *       {@code Varint21FrameDecoderMixin} and {@code Varint21LengthFieldPrependerMixin};</li>
 *   <li>a packet may be up to {@link #MAX_UNCOMPRESSED} bytes before compression instead of 8 MiB ({@code CompressionEncoder} refuses to
 *       send a larger one, {@code CompressionDecoder} to read it), {@code CompressionEncoderLimitMixin} and {@code CompressionDecoderLimitMixin}.</li>
 * </ul>
 * Both sides need the layer (a client without it cannot join a server with legacy content anyway). The join-size checks
 * ({@link JoinPayloadSizeTest}, {@link ConfigPacketSizes}) measure against these limits.
 */
public final class PacketLimits {
    /** Vanilla's limit on a packet's size before compression ({@code CompressionDecoder.MAXIMUM_UNCOMPRESSED_LENGTH}). */
    public static final int VANILLA_MAX_UNCOMPRESSED = 8 * 1024 * 1024;
    /** The limit with the layer: 64 MiB, eight times vanilla's, still a bound on what one packet may inflate to. */
    public static final int MAX_UNCOMPRESSED = 64 * 1024 * 1024;
    /** VarInt bytes a frame length may take: 5 holds any int, so the frame is bounded by {@link #MAX_UNCOMPRESSED}, not by its prefix. */
    public static final int FRAME_LENGTH_BYTES = 5;

    private PacketLimits() {}
}
