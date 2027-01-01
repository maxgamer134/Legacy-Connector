package legacyconnector.v1_7_10.cpw.mods.fml.common.network.internal;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.FMLIndexedMessageToMessageCodec;

/** Turns {@link FMLMessage}s into packets of FML's own channel and back: one byte for the kind, then the message's own bytes. */
@io.netty.channel.ChannelHandler.Sharable
public class FMLRuntimeCodec extends FMLIndexedMessageToMessageCodec<FMLMessage> {
    public FMLRuntimeCodec() {
        addDiscriminator(0, FMLMessage.CompleteHandshake.class);
        addDiscriminator(1, FMLMessage.OpenGui.class);
        addDiscriminator(2, FMLMessage.EntitySpawnMessage.class);
        addDiscriminator(3, FMLMessage.EntityAdjustMessage.class);
    }

    @Override
    public void encodeInto(ChannelHandlerContext ctx, FMLMessage msg, ByteBuf target) throws Exception {
        msg.toBytes(target);
    }

    @Override
    public void decodeInto(ChannelHandlerContext ctx, ByteBuf source, FMLMessage msg) {
        msg.fromBytes(source);
    }
}
