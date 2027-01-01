package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.numbers.NumbersSync;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldNotes1122;

/** Who plays already is told the numbers again when a dimension is made. */
class DimensionsResentTest {
    private final Supplier<Set<ResourceLocation>> levels = DimensionManager.mcc$levels;
    private final Predicate<String> installed = WorldNotes.installed;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @AfterEach
    void end() {
        DimensionManager.mcc$levels = levels;
        WorldNotes.installed = installed;
        WorldStateReset.serverStopped();
        WorldNotes.clear();
    }

    private static final class Wire extends Connection {
        private boolean memory;

        private Wire() {
            super(null);
        }

        @Override
        public boolean isMemoryConnection() {
            return memory;
        }
    }

    private static final class Line extends ServerGamePacketListenerImpl {
        private List<Packet<?>> sent;
        private boolean layer;
        private Wire wire;

        private Line() {
            super(null, null, null, null);
        }

        @Override
        public Connection getConnection() {
            return wire;
        }

        @Override
        public boolean hasChannel(CustomPacketPayload.Type<?> type) {
            return layer && type.equals(NumbersSync.Dimensions.TYPE);
        }

        @Override
        public void send(Packet<?> packet) {
            sent.add(packet);
        }
    }

    private static Line line(boolean memory, boolean layer) throws ReflectiveOperationException {
        var line = Allocated.of(Line.class);
        line.sent = new ArrayList<>();
        line.layer = layer;
        line.wire = Allocated.of(Wire.class);
        line.wire.memory = memory;
        return line;
    }

    private static ServerPlayer player(Line line) throws ReflectiveOperationException {
        var player = Allocated.of(AServerPlayer.class);
        player.connection = line;
        return player;
    }

    @Test
    void aClientElsewhereGetsTheNewDimensionsNumber() throws ReflectiveOperationException {
        WorldNotes.clear();
        WorldNotes.installed = version -> true;
        WorldNotes.lane("1.12.2", new WorldNotes1122());
        WorldStateReset.serverStopped();
        DimensionManager.mcc$levels = () -> Set.of(ResourceLocation.parse("mod:mars"), ResourceLocation.parse("mod:made_later"));
        Line away = line(false, true), host = line(true, true), without = line(false, false);
        NumbersSync.sendDimensions(List.of(player(host), player(without), player(away)));
        assertEquals(1, away.sent.size());
        var payload = (NumbersSync.Dimensions) ((ClientboundCustomPayloadPacket) away.sent.get(0)).payload();
        assertEquals(Set.of("mod:mars", "mod:made_later"), payload.numbers().getCompound("1.12.2").getAllKeys());
        assertTrue(host.sent.isEmpty(), "reads the same tables");
        assertTrue(without.sent.isEmpty(), "has no layer");
    }
}
