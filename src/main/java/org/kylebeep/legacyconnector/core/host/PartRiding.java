package org.kylebeep.legacyconnector.core.host;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.kylebeep.legacyconnector.core.network.LegacyNetwork;
import org.kylebeep.legacyconnector.core.network.LegacyPayload;
import org.kylebeep.legacyconnector.core.network.LegacyServerSends;

/**
 * Riding a part of a multi-part legacy entity (the seats of a machine). The old games let an entity ride a part; a part of today's game is not
 * in the level, is never ticked and its passengers never placed. So the rider rides the part's host, which part it sits on is kept on the rider
 * (told to the clients), and the legacy view answers with the part.
 */
public final class PartRiding {
    private static final String KEY = "legacyconnector.partSeat";
    private static final String FAMILY = "mcc_partseat";

    private PartRiding() {}

    /** Before the first message can arrive; idempotent. */
    static void register() {
        LegacyNetwork.registerReceiver(FAMILY, PartRiding::receive);
    }

    static {
        register();
    }

    /** {@code rider} sits on part {@code index} of {@code host}; false when the game refuses the ride. */
    public static boolean mount(Entity rider, Entity host, int index) {
        if (rider == host) return false;
        record(rider, host.getUUID(), index);
        if (rider.getVehicle() != host && !rider.startRiding(host, true)) {
            unseat(rider);
            return false;
        }
        send(rider, host.getUUID(), index);
        return true;
    }

    /** {@code rider} sits on no part any more. */
    public static void unseat(Entity rider) {
        if (!rider.getPersistentData().contains(KEY)) return;
        rider.getPersistentData().remove(KEY);
        send(rider, new UUID(0, 0), -1);
    }

    /** The number of the part {@code rider} sits on, of the entity it rides now; -1 for none. */
    public static int seat(Entity rider) {
        Entity vehicle = rider.getVehicle();
        if (vehicle == null) return -1;
        CompoundTag data = rider.getPersistentData();
        if (!org.kylebeep.legacyconnector.core.OldNbt.contains(data, KEY, 10)) return -1;
        CompoundTag seat = data.getCompoundOrEmpty(KEY);
        return org.kylebeep.legacyconnector.core.OldNbt.hasUuid(seat, "host") && org.kylebeep.legacyconnector.core.OldNbt.uuid(seat, "host").equals(vehicle.getUUID()) ? seat.getIntOr("part", 0) : -1;
    }

    /** Who sits on part {@code index} of {@code host}, or null. */
    public static Entity riderOf(Entity host, int index) {
        for (Entity passenger : host.getPassengers()) if (seat(passenger) == index) return passenger;
        return null;
    }

    /** The first passenger that rides the entity itself, not one of its parts. */
    public static Entity firstOwnRider(Entity host) {
        for (Entity passenger : host.getPassengers()) if (seat(passenger) < 0) return passenger;
        return null;
    }

    /** A host placing a passenger: true when the passenger sits on one of its parts, which then placed it. */
    public static boolean place(Entity host, Entity passenger) {
        int index = seat(passenger);
        if (index < 0) return false;
        var parts = host.getParts();
        if (parts == null || index >= parts.length || !(parts[index] instanceof LegacyPartEntity part)) return false;
        // again from time to time: a client that joined, or started seeing the pair later, has not heard of it
        if (passenger.tickCount % 20 == 0) send(passenger, host.getUUID(), index);
        part.place(passenger);
        return true;
    }

    private static void record(Entity rider, UUID host, int index) {
        CompoundTag seat = new CompoundTag();
        org.kylebeep.legacyconnector.core.OldNbt.putUuid(seat, "host", host);
        seat.putInt("part", index);
        rider.getPersistentData().put(KEY, seat);
    }

    private static void send(Entity rider, UUID host, int index) {
        if (rider.level().isClientSide()) return;
        ByteBuf data = Unpooled.buffer(20);
        data.writeLong(host.getMostSignificantBits()).writeLong(host.getLeastSignificantBits()).writeInt(index);
        byte[] bytes = new byte[data.readableBytes()];
        data.readBytes(bytes);
        LegacyServerSends.toTracking(rider, new LegacyPayload(FAMILY, "", rider.getId(), bytes), true);
    }

    private static void receive(LegacyPayload payload, IPayloadContext context) {
        if (context.flow().isServerbound() || payload.data().length != 20) return;
        context.enqueueWork(() -> {
            Entity rider = context.player().level().getEntity(payload.discriminator());
            if (rider == null) return;
            ByteBuf data = Unpooled.wrappedBuffer(payload.data());
            UUID host = new UUID(data.readLong(), data.readLong());
            int index = data.readInt();
            if (index < 0) rider.getPersistentData().remove(KEY);
            else record(rider, host, index);
        });
    }
}
