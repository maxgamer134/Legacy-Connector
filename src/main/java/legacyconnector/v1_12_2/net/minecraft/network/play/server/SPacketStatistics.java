package legacyconnector.v1_12_2.net.minecraft.network.play.server;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayClient;
import legacyconnector.v1_12_2.net.minecraft.stats.StatBase;
import legacyconnector.v1_12_2.net.minecraft.stats.StatList;

/** The player's statistics with their values. */
public class SPacketStatistics implements Packet<INetHandlerPlayClient> {
    private Map<StatBase, Integer> statisticMap;

    public SPacketStatistics() {
    }

    public SPacketStatistics(Map<StatBase, Integer> statisticMapIn) {
        this.statisticMap = statisticMapIn;
    }

    public Map<StatBase, Integer> getStatisticMap() {
        return statisticMap;
    }

    @Override
    public void readPacketData(PacketBuffer buf) throws IOException {
        int count = buf.readVarInt();
        statisticMap = new HashMap<>();
        for (int i = 0; i < count; i++) {
            StatBase stat = StatList.getOneShotStat(buf.readString(32767));
            int value = buf.readVarInt();
            if (stat != null) statisticMap.put(stat, value);
        }
    }

    @Override
    public void writePacketData(PacketBuffer buf) throws IOException {
        buf.writeVarInt(statisticMap.size());
        for (Map.Entry<StatBase, Integer> e : statisticMap.entrySet()) {
            buf.writeString(e.getKey().statId);
            buf.writeVarInt(e.getValue());
        }
    }

    @Override
    public net.minecraft.network.protocol.Packet<?> mcc$modern() {
        if (statisticMap == null) return null;
        var stats = new it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap<net.minecraft.stats.Stat<?>>();
        // a mod's own statistic has no modern one: the client never showed it either
        statisticMap.forEach((stat, value) -> {
            var modern = stat.mcc$modern();
            if (modern != null) stats.put(modern, value.intValue());
        });
        return new net.minecraft.network.protocol.game.ClientboundAwardStatsPacket(stats);
    }

    @Override
    public void processPacket(INetHandlerPlayClient handler) {
        handler.handleStatistics(this);
    }
}
