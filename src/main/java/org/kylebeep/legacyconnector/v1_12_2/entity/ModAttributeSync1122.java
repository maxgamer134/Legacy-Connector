package org.kylebeep.legacyconnector.v1_12_2.entity;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AbstractAttributeMap;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeMap;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.IAttributeInstance;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.RangedAttribute;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.kylebeep.legacyconnector.core.network.LegacyNetwork;
import org.kylebeep.legacyconnector.core.network.LegacyPayload;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 1.12.2's SPacketEntityProperties for mod attributes. A mod attribute marked to be watched ({@code setShouldWatch(true)}) has no modern
 * counterpart, so its instance lives in the legacy attribute map and the modern entity never sends it. 1.12 sent every watched attribute of a
 * living entity to the players tracking it (and to the player itself): when it started tracking, and each tick for the instances whose value
 * changed. Mods rely on reading the server's value on the client: LucraftCore adds its sprint speed modifiers on the server and turns them
 * into a movement speed modifier on both sides each tick, so without them the client moved at the plain sprint speed while the server moved
 * it at the power's, and the view jumped back and forth.
 * <p>
 * The client applies a snapshot as 1.12's NetHandlerPlayClient.handleEntityProperties did: an attribute it does not know is registered as a
 * ranged attribute by name, then the base value is set and the modifiers replaced.
 */
public final class ModAttributeSync1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Attributes1122");
    private static final String FAMILY = "attributes-1.12.2";
    private static final Set<AttributeMap> PENDING = ConcurrentHashMap.newKeySet();
    private static volatile boolean installed;

    private ModAttributeSync1122() {}

    public static synchronized void install() {
        if (installed) return;
        installed = true;
        LegacyNetwork.registerReceiver(FAMILY, (payload, context) -> {
            if (!context.flow().isClientbound()) return;
            byte[] data = payload.data();
            context.enqueueWork(() -> apply(context.player().level(), data));
        });
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> flush());
        NeoForge.EVENT_BUS.addListener(PlayerEvent.StartTracking.class, e -> {
            if (e.getEntity() instanceof ServerPlayer player) sendAll(e.getTarget(), player);
        });
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer player) sendAll(player, player);
        });
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerRespawnEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer player) sendAll(player, player);
        });
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerChangedDimensionEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer player) sendAll(player, player);
        });
    }

    /** A watched instance of {@code map} changed; sent at the end of the server tick when the map belongs to a server entity. */
    public static void changed(AttributeMap map) {
        if (!installed) return;
        LivingEntity entity = map.mcc$living();
        if (entity != null && !entity.level().isClientSide()) PENDING.add(map);
    }

    private static void flush() {
        if (PENDING.isEmpty()) return;
        List<AttributeMap> maps = new ArrayList<>(PENDING);
        PENDING.removeAll(maps);
        for (AttributeMap map : maps) {
            List<IAttributeInstance> dirty;
            Set<IAttributeInstance> set = map.getDirtyInstances();
            synchronized (set) {
                dirty = new ArrayList<>(set);
                set.clear();
            }
            LivingEntity entity = map.mcc$living();
            if (dirty.isEmpty() || entity == null || entity.isRemoved()) continue;
            send(entity, dirty, null);
        }
    }

    /** Every watched mod attribute of {@code entity}, to {@code player} (1.12 sent them when a player started tracking an entity). */
    private static void sendAll(Entity entity, ServerPlayer player) {
        if (!(entity instanceof LivingEntity living) || !(EntityBridge1122.existing(living) instanceof EntityLivingBase legacy)) return;
        AbstractAttributeMap map = legacy.mcc$attributeMapIfMade();
        if (!(map instanceof AttributeMap attributes)) return;
        List<IAttributeInstance> watched = new ArrayList<>();
        for (IAttributeInstance i : attributes.getWatchedAttributes()) if (i.getAttribute().mcc$modern() == null) watched.add(i);
        if (!watched.isEmpty()) send(living, watched, player);
    }

    private static void send(LivingEntity entity, Collection<IAttributeInstance> instances, ServerPlayer only) {
        byte[] data;
        try {
            data = encode(entity.getId(), instances);
        } catch (IOException | RuntimeException e) {
            LOG.debug("Could not encode the mod attributes of {}: {}", entity, e.toString());
            return;
        }
        var payload = new LegacyPayload(FAMILY, "", 0, data);
        if (only != null) {
            if (only.connection != null && only.connection.hasChannel(LegacyPayload.TYPE)) PacketDistributor.sendToPlayer(only, payload);
        } else {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, payload);
        }
    }

    static byte[] encode(int entityId, Collection<IAttributeInstance> instances) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeInt(entityId);
        out.writeInt(instances.size());
        for (IAttributeInstance i : instances) {
            out.writeUTF(i.getAttribute().getName());
            out.writeDouble(i.getBaseValue());
            Collection<AttributeModifier> modifiers = i.getModifiers();
            out.writeInt(modifiers.size());
            for (AttributeModifier m : modifiers) {
                out.writeLong(m.getID().getMostSignificantBits());
                out.writeLong(m.getID().getLeastSignificantBits());
                out.writeUTF(m.getName() == null ? "" : m.getName());
                out.writeDouble(m.getAmount());
                out.writeByte(m.getOperation());
            }
        }
        out.flush();
        return bytes.toByteArray();
    }

    /** One decoded snapshot: an attribute's name, base value and modifiers. */
    record Snapshot(String name, double base, List<AttributeModifier> modifiers) {}

    static int decode(byte[] data, List<Snapshot> into) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
        int entityId = in.readInt();
        int count = in.readInt();
        for (int n = 0; n < count; n++) {
            String name = in.readUTF();
            double base = in.readDouble();
            int size = in.readInt();
            List<AttributeModifier> modifiers = new ArrayList<>(size);
            for (int k = 0; k < size; k++) {
                UUID id = new UUID(in.readLong(), in.readLong());
                String modifierName = in.readUTF();
                double amount = in.readDouble();
                int operation = in.readByte();
                modifiers.add(new AttributeModifier(id, modifierName, amount, operation));
            }
            into.add(new Snapshot(name, base, modifiers));
        }
        return entityId;
    }

    private static void apply(Level level, byte[] data) {
        if (level == null) return;
        List<Snapshot> snapshots = new ArrayList<>();
        int entityId;
        try {
            entityId = decode(data, snapshots);
        } catch (IOException | RuntimeException e) {
            LOG.debug("Dropping a malformed mod attribute update: {}", e.toString());
            return;
        }
        if (!(level.getEntity(entityId) instanceof LivingEntity living) || !(EntityBridge1122.wrap(living) instanceof EntityLivingBase legacy)) return;
        applyTo(legacy.getAttributeMap(), snapshots);
    }

    /** 1.12's handleEntityProperties: unknown attributes are registered by name, then base value and modifiers are replaced. */
    static void applyTo(AbstractAttributeMap map, List<Snapshot> snapshots) {
        for (Snapshot s : snapshots) {
            IAttributeInstance instance = map.getAttributeInstanceByName(s.name());
            if (instance == null) {
                instance = map.registerAttribute(new RangedAttribute(null, s.name(), 0.0D, -Double.MAX_VALUE, Double.MAX_VALUE));
            }
            if (instance == null) continue;
            instance.setBaseValue(s.base());
            instance.removeAllModifiers();
            for (AttributeModifier m : s.modifiers()) instance.applyModifier(m);
        }
    }

    static {
        // attribute maps reach their entity and its level
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(() -> {
            PENDING.clear();
        });
    }
}
