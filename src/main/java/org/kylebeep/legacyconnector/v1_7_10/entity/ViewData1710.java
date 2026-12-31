package org.kylebeep.legacyconnector.v1_7_10.entity;

import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import org.kylebeep.legacyconnector.core.ForeignData;
import org.kylebeep.legacyconnector.core.network.LegacyNetwork;
import org.kylebeep.legacyconnector.core.network.LegacyPayload;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/** The data watcher values a 1.7.10 mod keeps on a player or on one of the game's mobs, on their way to the clients. */
public final class ViewData1710 implements ForeignData.Kind {
    private static final String FAMILY = "1.7.10-viewdata";

    ViewData1710() {}

    public static void register() {
        ForeignData.add(new ViewData1710());
        LegacyNetwork.registerReceiver(FAMILY, (payload, context) -> context.enqueueWork(() -> {
            var level = context.player() == null ? null : context.player().level();
            if (level != null && level.isClientSide()) receive(level.getEntity(payload.discriminator()), payload);
        }));
    }

    @Override
    public LegacyPayload changed(net.minecraft.world.entity.Entity modern) {
        Entity view = EntityBridge.existing(modern);
        return view == null || view.mcc$hosted() ? null : payload(modern, view.mcc$dataWatcher().mcc$takeUnsent());
    }

    @Override
    public LegacyPayload all(net.minecraft.world.entity.Entity modern) {
        Entity view = EntityBridge.existing(modern);
        return view == null || view.mcc$hosted() ? null : payload(modern, view.mcc$dataWatcher().mcc$foreignValues());
    }

    private static LegacyPayload payload(net.minecraft.world.entity.Entity modern, CompoundTag values) {
        if (values == null) return null;
        var raw = new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            raw.writeNbt(values);
            byte[] bytes = new byte[raw.readableBytes()];
            raw.readBytes(bytes);
            return new LegacyPayload(FAMILY, "", modern.getId(), bytes);
        } finally {
            raw.release();
        }
    }

    static void receive(net.minecraft.world.entity.Entity modern, LegacyPayload payload) {
        Entity view = EntityBridge.wrap(modern);
        if (view == null || view.mcc$hosted()) return;
        var raw = new FriendlyByteBuf(io.netty.buffer.Unpooled.wrappedBuffer(payload.data()));
        try {
            CompoundTag values = raw.readNbt();
            if (values != null) view.mcc$dataWatcher().mcc$receive(values);
        } finally {
            raw.release();
        }
    }
}
