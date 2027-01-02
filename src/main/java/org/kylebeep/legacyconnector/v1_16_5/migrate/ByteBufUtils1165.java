package org.kylebeep.legacyconnector.v1_16_5.migrate;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;

/** What Forge 36's {@code net.minecraftforge.fml.common.network.ByteBufUtils} still had: a readable dump of a buffer, which leaves the buffer unread. */
public final class ByteBufUtils1165 {
    private ByteBufUtils1165() {}

    public static String getContentDump(ByteBuf buffer) {
        return ByteBufUtil.prettyHexDump(buffer);
    }
}
