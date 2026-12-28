package legacyconnector.v1_12_2.com.mojang.realmsclient.dto;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** A Realm as the Realms service describes it, read from the game's own Realms client ({@link #mcc$of}). */
public class RealmsServer extends ValueObject {
    public long id;
    public String remoteSubscriptionId;
    public String name;
    public String motd;
    public State state;
    public String owner;
    /** The owner's id as the service writes it, without dashes; empty when it is not known. */
    public String ownerUUID;
    public List<PlayerInfo> players;
    public boolean expired;
    public boolean expiredTrial;
    public int daysLeft;
    public WorldType worldType;
    public int activeSlot;
    public String minigameName;
    public int minigameId;
    public String minigameImage;

    public static RealmsServer mcc$of(com.mojang.realmsclient.dto.RealmsServer modern) {
        RealmsServer server = new RealmsServer();
        server.id = modern.id;
        server.remoteSubscriptionId = modern.remoteSubscriptionId;
        server.name = modern.name;
        server.motd = modern.motd;
        server.state = named(State.values(), modern.state == null ? null : modern.state.name(), State.CLOSED);
        server.owner = modern.owner;
        server.ownerUUID = mcc$id(modern.ownerUUID);
        server.players = new ArrayList<>();
        if (modern.players != null) for (var player : modern.players) server.players.add(PlayerInfo.mcc$of(player));
        server.expired = modern.expired;
        server.expiredTrial = modern.expiredTrial;
        server.daysLeft = modern.daysLeft;
        server.worldType = named(WorldType.values(), modern.worldType == null ? null : modern.worldType.name(), WorldType.NORMAL);
        server.activeSlot = modern.activeSlot;
        server.minigameName = modern.minigameName;
        server.minigameId = modern.minigameId;
        server.minigameImage = modern.minigameImage;
        return server;
    }

    // the modern constants are asked for their names here: handing them on as Enum makes the verifier load the client-only classes
    /** The constant of the same name; a kind 1.12.2 did not have reads as {@code other}, as its parser did it. */
    private static <T extends Enum<T>> T named(T[] values, String modern, T other) {
        for (T value : values) if (value.name().equals(modern)) return value;
        return other;
    }

    static String mcc$id(java.util.UUID id) {
        return id == null || id.equals(net.minecraft.util.Util.NIL_UUID) ? "" : com.mojang.util.UndashedUuid.toString(id);
    }

    public static RealmsServer parse(com.google.gson.JsonObject json) {
        return mcc$of(com.mojang.realmsclient.dto.RealmsServer.parse(json));
    }

    public static RealmsServer parse(String json) {
        return mcc$of(com.mojang.realmsclient.dto.RealmsServer.parse(json));
    }

    public String getDescription() {
        return motd;
    }

    public String getName() {
        return name;
    }

    public String getMinigameName() {
        return minigameName;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setDescription(String motd) {
        this.motd = motd;
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, name, motd, state, owner, expired);
    }

    @Override
    public boolean equals(Object o) {
        return o == this || o != null && o.getClass() == getClass() && o instanceof RealmsServer s && s.id == id && Objects.equals(s.name, name) && Objects.equals(s.motd, motd)
                && s.state == state && Objects.equals(s.owner, owner) && s.expired == expired;
    }

    public enum State {
        CLOSED, OPEN, UNINITIALIZED
    }

    public enum WorldType {
        NORMAL, MINIGAME, ADVENTUREMAP, EXPERIENCE, INSPIRATION
    }
}
