package legacyconnector.v1_12_2.net.minecraft.network.play.server;

import java.io.IOException;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.advancements.Advancement;
import legacyconnector.v1_12_2.net.minecraft.advancements.AdvancementProgress;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayClient;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;

/** Advancements the client gets to know or forgets, and the player's progress on them. The game sends its own updates as modern packets. */
public class SPacketAdvancementInfo implements Packet<INetHandlerPlayClient> {
    private boolean firstSync;
    private Map<ResourceLocation, Advancement.Builder> advancementsToAdd = new HashMap<>();
    private Set<ResourceLocation> advancementsToRemove = new LinkedHashSet<>();
    private Map<ResourceLocation, AdvancementProgress> progressUpdates = new HashMap<>();

    public SPacketAdvancementInfo() {
    }

    public SPacketAdvancementInfo(boolean firstSync) {
        this.firstSync = firstSync;
    }

    public SPacketAdvancementInfo(boolean firstSyncIn, Collection<Advancement> added, Set<ResourceLocation> removed, Map<ResourceLocation, AdvancementProgress> progress) {
        firstSync = firstSyncIn;
        for (Advancement a : added) advancementsToAdd.put(a.getId(), a.copy());
        advancementsToRemove = removed;
        progressUpdates.putAll(progress);
    }

    public Map<ResourceLocation, Advancement.Builder> getAdvancementsToAdd() {
        return advancementsToAdd;
    }

    public Set<ResourceLocation> getAdvancementsToRemove() {
        return advancementsToRemove;
    }

    public Map<ResourceLocation, AdvancementProgress> getProgressUpdates() {
        return progressUpdates;
    }

    public boolean isFirstSync() {
        return firstSync;
    }

    @Override
    public void readPacketData(PacketBuffer buf) throws IOException {
        firstSync = buf.readBoolean();
        advancementsToAdd = new HashMap<>();
        advancementsToRemove = new LinkedHashSet<>();
        progressUpdates = new HashMap<>();
        for (int left = buf.readVarInt(); left > 0; left--) advancementsToAdd.put(buf.readResourceLocation(), Advancement.Builder.readFrom(buf));
        for (int left = buf.readVarInt(); left > 0; left--) advancementsToRemove.add(buf.readResourceLocation());
        for (int left = buf.readVarInt(); left > 0; left--) progressUpdates.put(buf.readResourceLocation(), AdvancementProgress.fromNetwork(buf));
    }

    @Override
    public void writePacketData(PacketBuffer buf) throws IOException {
        buf.writeBoolean(firstSync);
        buf.writeVarInt(advancementsToAdd.size());
        for (var e : advancementsToAdd.entrySet()) {
            buf.writeResourceLocation(e.getKey());
            e.getValue().writeTo(buf);
        }
        buf.writeVarInt(advancementsToRemove.size());
        for (ResourceLocation id : advancementsToRemove) buf.writeResourceLocation(id);
        buf.writeVarInt(progressUpdates.size());
        for (var e : progressUpdates.entrySet()) {
            buf.writeResourceLocation(e.getKey());
            e.getValue().serializeToNetwork(buf);
        }
    }

    @Override
    public void processPacket(INetHandlerPlayClient handler) {
        handler.handleAdvancementInfo(this);
    }

    @Override
    public net.minecraft.network.protocol.Packet<?> mcc$modern() {
        var added = new java.util.ArrayList<net.minecraft.advancements.AdvancementHolder>();
        advancementsToAdd.forEach((id, builder) -> added.add(builder.mcc$modern(id)));
        var removed = new LinkedHashSet<net.minecraft.resources.Identifier>();
        for (ResourceLocation id : advancementsToRemove) removed.add(id.mcc$modern());
        var progress = new HashMap<net.minecraft.resources.Identifier, net.minecraft.advancements.AdvancementProgress>();
        progressUpdates.forEach((id, p) -> progress.put(id.mcc$modern(), p.mcc$modern()));
        return new net.minecraft.network.protocol.game.ClientboundUpdateAdvancementsPacket(firstSync, added, removed, progress);
    }
}
