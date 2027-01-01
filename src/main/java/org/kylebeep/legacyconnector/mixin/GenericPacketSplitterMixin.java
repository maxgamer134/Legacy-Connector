package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.network.FriendlyByteBuf;
import net.neoforged.neoforge.network.filters.GenericPacketSplitter;
import org.kylebeep.legacyconnector.core.PacketLimits;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * NeoForge splits a packet for a compressed connection from 8 MiB before compression on, so one that shrinks little made a frame longer than vanilla's 2 MiB.
 * Legacy content makes such packets (registries, tags, recipes). Those, and only those, are split early enough that every frame is one of vanilla's
 * ({@link PacketLimits}).
 * <p>
 * NeoForge cuts the parts from the buffer's whole array, which is larger than what was written: the last part carried up to a part's length of empty bytes,
 * which a packet that takes the rest of its buffer as its content (raw channel payloads) received as content. Only what was written is cut here.
 */
@Mixin(GenericPacketSplitter.class)
public abstract class GenericPacketSplitterMixin {
    private static final String ENCODE = "encode(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;Ljava/util/List;)V";

    @ModifyExpressionValue(method = ENCODE, at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/network/filters/GenericPacketSplitter$SizeLimits;packet()I"), require = 0)
    private int legacyconnector$splitAbove(int size, @Local FriendlyByteBuf buf) {
        return PacketLimits.splitAbove(size, buf.array(), buf.readableBytes());
    }

    @ModifyExpressionValue(method = ENCODE, at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/network/filters/GenericPacketSplitter$SizeLimits;part()I"), require = 0)
    private int legacyconnector$partSize(int size) {
        return PacketLimits.splitPart(size);
    }

    @ModifyExpressionValue(method = ENCODE, at = @At(value = "INVOKE", target = "Lnet/minecraft/network/FriendlyByteBuf;array()[B"), require = 0)
    private byte[] legacyconnector$onlyWhatWasWritten(byte[] array, @Local FriendlyByteBuf buf) {
        return PacketLimits.written(array, buf.readableBytes());
    }
}
