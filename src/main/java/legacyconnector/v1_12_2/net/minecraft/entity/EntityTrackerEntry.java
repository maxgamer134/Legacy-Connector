package legacyconnector.v1_12_2.net.minecraft.entity;

import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;

/** 1.12.2 tracking entry of one entity: the players that see it (those the modern tracker sends it to). */
public class EntityTrackerEntry {
    private final Entity trackedEntity;
    @Deprecated
    public Set<EntityPlayerMP> trackingPlayers;

    public EntityTrackerEntry(Entity entity, int range, int maxRange, int updateFrequency, boolean sendVelocityUpdates) {
        this.trackedEntity = entity;
        this.updateFrequency = updateFrequency;
        this.sendVelocityUpdates = sendVelocityUpdates;
        mcc$init(range, maxRange);
    }

    public EntityTrackerEntry(Entity entity, int range, int updateFrequency, boolean sendVelocityUpdates) {
        this(entity, range, range, updateFrequency, sendVelocityUpdates);
    }

    public static Set<EntityPlayerMP> mcc$get$trackingPlayers(EntityTrackerEntry e) {
        return org.kylebeep.legacyconnector.core.Watchers.of(e::mcc$watching,
                c -> org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(c.getPlayer()) instanceof EntityPlayerMP mp ? mp : null,
                o -> o instanceof EntityPlayerMP mp && mp.mcc$serverPlayer() != null ? mp.mcc$serverPlayer().connection : null);
    }

    /** The connections the modern tracker sends the entity to: its own set, or an empty one when it does not track the entity (here). */
    private Set<net.minecraft.server.network.ServerPlayerConnection> mcc$watching() {
        var m = trackedEntity == null ? null : trackedEntity.mcc$entity;
        if (m != null && m.level() instanceof net.minecraft.server.level.ServerLevel level && level.getServer().isSameThread()) {
            var tracked = level.getChunkSource().chunkMap.entityMap.get(m.getId());
            if (tracked != null) return tracked.seenBy;
        }
        return new java.util.HashSet<>();
    }

    public static void mcc$set$trackingPlayers(EntityTrackerEntry e, Set<EntityPlayerMP> v) {
    }

    /** Ticks since the entry was made (1.12 counted them; mods reset it to force a position resend). */
    public int updateCounter;
    /** The yaw last sent to the clients, in 256ths of a turn (the modern tracker sends rotation itself; kept for mods that read it). */
    public int encodedRotationYaw;
    private int mcc$maxRange;

    /** Sends the packet to the players that see the entity. */
    public void sendPacketToTrackedPlayers(legacyconnector.v1_12_2.net.minecraft.network.Packet<?> packet) {
        var m = trackedEntity == null ? null : trackedEntity.mcc$entity;
        var modern = packet == null ? null : packet.mcc$modern();
        if (modern != null && m != null && m.level() instanceof net.minecraft.server.level.ServerLevel level) level.getChunkSource().broadcast(m, modern);
    }

    /** Sends the packet to the players that see the entity, and to the entity when it is a player. */
    public void sendToTrackingAndSelf(legacyconnector.v1_12_2.net.minecraft.network.Packet<?> packet) {
        var m = trackedEntity == null ? null : trackedEntity.mcc$entity;
        var modern = packet == null ? null : packet.mcc$modern();
        if (modern != null && m != null && m.level() instanceof net.minecraft.server.level.ServerLevel level) level.getChunkSource().broadcastAndSend(m, modern);
    }

    /** The modern game decides who sees an entity; the range is only recorded. */
    public void setMaxRange(int maxRange) {
        this.mcc$maxRange = maxRange;
        this.maxRange = maxRange;
    }

    public Entity getTrackedEntity() {
        return trackedEntity;
    }

    /** The modern tracker's own answer while a hook is asked in its place (server thread), else null. */
    public Boolean mcc$visible;

    public boolean isVisibleTo(EntityPlayerMP player) {
        if (mcc$visible != null) return mcc$visible;
        return player != null && mcc$get$trackingPlayers(this).contains(player);
    }

    /** Checks anew whether the player sees the entity: it appears for the player or goes away. The modern tracker decides it, by its own range. */
    public void updatePlayerEntity(EntityPlayerMP player) {
        var m = trackedEntity == null ? null : trackedEntity.mcc$entity;
        var sp = player == null ? null : player.mcc$serverPlayer();
        if (m == null || sp == null || sp.connection == null || sp == m || !(m.level() instanceof net.minecraft.server.level.ServerLevel level) || sp.level() != level
                || !level.getServer().isSameThread()) return;
        var tracked = level.getChunkSource().chunkMap.entityMap.get(m.getId());
        if (tracked != null) tracked.updatePlayer(sp);
    }

    public void updatePlayerEntities(java.util.List<legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer> players) {
        for (int i = 0; i < players.size(); i++) updatePlayerEntity((EntityPlayerMP) players.get(i));
    }

    public void updatePlayerList(java.util.List<legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer> players) {
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof EntityTrackerEntry e && e.trackedEntity == trackedEntity;
    }

    @Override
    public int hashCode() {
        return trackedEntity == null ? 0 : trackedEntity.getEntityId();
    }

    // ---- gap batch: 1.12's tracking state (the modern tracker decides who sees an entity; these are what mods read)

    /** How far (in blocks) players see the entity, as the entry was made. */
    public int range;
    /** The largest range the entry may grow to. */
    public int maxRange;
    /** Every how many ticks the entity's position went out, as the entry was made. */
    private final int updateFrequency;
    /** Whether the entity's motion goes out too, as the entry was made. */
    private final boolean sendVelocityUpdates;
    /** The position last sent to the clients, in 1/4096 blocks ({@code EntityTracker.getPositionLong} units). */
    public long encodedPosX;
    public long encodedPosY;
    public long encodedPosZ;

    private void mcc$init(int range, int maxRange) {
        this.range = range;
        this.maxRange = maxRange;
        if (trackedEntity != null) {
            encodedPosX = (long) Math.floor(Entity.mcc$get$posX(trackedEntity) * 4096.0D);
            encodedPosY = (long) Math.floor(Entity.mcc$get$posY(trackedEntity) * 4096.0D);
            encodedPosZ = (long) Math.floor(Entity.mcc$get$posZ(trackedEntity) * 4096.0D);
        }
    }
}
