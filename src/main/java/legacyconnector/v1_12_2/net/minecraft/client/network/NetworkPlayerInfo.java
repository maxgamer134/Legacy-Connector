package legacyconnector.v1_12_2.net.minecraft.client.network;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import java.util.EnumMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;

/**
 * A player in the tab list: profile, game mode, latency and skin textures, viewed from the game's own entry. The texture map
 * ({@code playerTextures}) follows the downloaded skin, cape and elytra; textures a mod puts in it (custom capes) stay until the player's
 * own texture of that kind changes.
 */
public class NetworkPlayerInfo {
    private static final Map<net.minecraft.client.multiplayer.PlayerInfo, NetworkPlayerInfo> VIEWS = new java.util.WeakHashMap<>();

    private final GameProfile gameProfile;
    /** The entry of a view, held weakly: a view that held its key kept every player of every connection. */
    private final java.lang.ref.WeakReference<net.minecraft.client.multiplayer.PlayerInfo> viewed;
    /** The entry of an object a mod made. */
    private net.minecraft.client.multiplayer.PlayerInfo modern;
    private legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent displayName;
    private final Map<MinecraftProfileTexture.Type, ResourceLocation> textures = new EnumMap<>(MinecraftProfileTexture.Type.class);
    private final Map<MinecraftProfileTexture.Type, ResourceLocation> lastModern = new EnumMap<>(MinecraftProfileTexture.Type.class);
    /** Phantom: the profile textures by kind (redirected to {@link #mcc$get$playerTextures}). */
    @Deprecated
    public Map<MinecraftProfileTexture.Type, ResourceLocation> playerTextures;

    public NetworkPlayerInfo(GameProfile profile) {
        this.gameProfile = profile;
        this.viewed = null;
    }

    private NetworkPlayerInfo(net.minecraft.client.multiplayer.PlayerInfo modern) {
        this.gameProfile = modern.getProfile();
        this.viewed = new java.lang.ref.WeakReference<>(modern);
    }

    /** An entry as a player list packet names it. */
    public NetworkPlayerInfo(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketPlayerListItem.AddPlayerData entry) {
        this.gameProfile = entry.getProfile();
        this.viewed = null;
        this.gameTypeOverride = entry.getGameMode();
        this.responseTimeOverride = entry.getPing();
        this.displayName = entry.getDisplayName();
    }

    /** The view of the game's entry (one per entry). */
    public static NetworkPlayerInfo mcc$of(net.minecraft.client.multiplayer.PlayerInfo modern) {
        if (modern == null) return null;
        synchronized (VIEWS) {
            return VIEWS.computeIfAbsent(modern, NetworkPlayerInfo::new);
        }
    }

    /** The game's entry: the connection's, or (for an entry a mod made) one of our own that loads the skin. */
    public net.minecraft.client.multiplayer.PlayerInfo mcc$modern() {
        var entry = viewed == null ? null : viewed.get();
        if (entry != null) return entry;
        if (modern == null) {
            var connection = net.minecraft.client.Minecraft.getInstance().getConnection();
            var listed = connection == null || gameProfile.getId() == null ? null : connection.getPlayerInfo(gameProfile.getId());
            modern = listed != null ? listed : new net.minecraft.client.multiplayer.PlayerInfo(gameProfile, false);
        }
        return modern;
    }

    private static ResourceLocation legacy(net.minecraft.resources.ResourceLocation id) {
        return id == null ? null : new ResourceLocation(id.getNamespace(), id.getPath());
    }

    private synchronized void refreshTextures() {
        var skin = mcc$modern().getSkin();
        refresh(MinecraftProfileTexture.Type.SKIN, skin.textureUrl() == null ? null : legacy(skin.texture()));
        refresh(MinecraftProfileTexture.Type.CAPE, legacy(skin.capeTexture()));
        refresh(MinecraftProfileTexture.Type.ELYTRA, legacy(skin.elytraTexture()));
    }

    private void refresh(MinecraftProfileTexture.Type type, ResourceLocation now) {
        ResourceLocation before = lastModern.get(type);
        if (java.util.Objects.equals(before, now)) return;
        if (java.util.Objects.equals(textures.get(type), before)) {
            if (now == null) textures.remove(type);
            else textures.put(type, now);
        }
        if (now == null) lastModern.remove(type);
        else lastModern.put(type, now);
    }

    public static Map<MinecraftProfileTexture.Type, ResourceLocation> mcc$get$playerTextures(NetworkPlayerInfo info) {
        info.refreshTextures();
        return info.textures;
    }

    public GameProfile getGameProfile() {
        return gameProfile;
    }

    private legacyconnector.v1_12_2.net.minecraft.world.GameType gameTypeOverride;
    private int responseTimeOverride = -1;

    /** Sets the game type this view reports (the game's own entry is updated by the server's packets, not through the view). */
    public void setGameType(legacyconnector.v1_12_2.net.minecraft.world.GameType gameType) {
        this.gameTypeOverride = gameType;
    }

    public void setResponseTime(int responseTime) {
        this.responseTimeOverride = responseTime;
    }

    /** Phantom: the latency in milliseconds ({@link #getResponseTime}). */
    @Deprecated
    public int responseTime;

    public static int mcc$get$responseTime(NetworkPlayerInfo info) {
        return info.getResponseTime();
    }

    public static void mcc$set$responseTime(NetworkPlayerInfo info, int value) {
        info.setResponseTime(value);
    }

    // the tab list's state of this player's hearts (a health objective); only who draws the list reads and writes it, and the modern list keeps its own
    private int lastHealth;
    private int displayHealth;
    private long lastHealthTime;
    private long healthBlinkTime;
    private long renderVisibilityId;

    public int getLastHealth() {
        return lastHealth;
    }

    public void setLastHealth(int health) {
        this.lastHealth = health;
    }

    public int getDisplayHealth() {
        return displayHealth;
    }

    public void setDisplayHealth(int health) {
        this.displayHealth = health;
    }

    public long getLastHealthTime() {
        return lastHealthTime;
    }

    public void setLastHealthTime(long time) {
        this.lastHealthTime = time;
    }

    public long getHealthBlinkTime() {
        return healthBlinkTime;
    }

    public void setHealthBlinkTime(long time) {
        this.healthBlinkTime = time;
    }

    public long getRenderVisibilityId() {
        return renderVisibilityId;
    }

    public void setRenderVisibilityId(long id) {
        this.renderVisibilityId = id;
    }

    /** Phantoms: 1.8.9's skin and cape fields, the entries of {@link #playerTextures}; null while there is none of the player's own. */
    @Deprecated
    public ResourceLocation locationSkin;
    @Deprecated
    public ResourceLocation locationCape;

    public static ResourceLocation mcc$get$locationSkin(NetworkPlayerInfo info) {
        return mcc$get$playerTextures(info).get(MinecraftProfileTexture.Type.SKIN);
    }

    public static void mcc$set$locationSkin(NetworkPlayerInfo info, ResourceLocation value) {
        setTexture(info, MinecraftProfileTexture.Type.SKIN, value);
    }

    public static ResourceLocation mcc$get$locationCape(NetworkPlayerInfo info) {
        return mcc$get$playerTextures(info).get(MinecraftProfileTexture.Type.CAPE);
    }

    public static void mcc$set$locationCape(NetworkPlayerInfo info, ResourceLocation value) {
        setTexture(info, MinecraftProfileTexture.Type.CAPE, value);
    }

    private static void setTexture(NetworkPlayerInfo info, MinecraftProfileTexture.Type type, ResourceLocation value) {
        var textures = mcc$get$playerTextures(info);
        if (value == null) textures.remove(type);
        else textures.put(type, value);
    }

    /** Phantom: "slim" or "default" (redirected to {@link #getSkinType()}). */
    @Deprecated
    public String skinType;

    public static String mcc$get$skinType(NetworkPlayerInfo info) {
        return info.getSkinType();
    }

    /** What a mod wrote; null: the skin's own. */
    private String mcc$skinType;

    public static void mcc$set$skinType(NetworkPlayerInfo info, String value) {
        info.mcc$skinType = value;
    }

    public legacyconnector.v1_12_2.net.minecraft.world.GameType getGameType() {
        if (gameTypeOverride != null) return gameTypeOverride;
        var mode = mcc$modern().getGameMode();
        return mode == null ? legacyconnector.v1_12_2.net.minecraft.world.GameType.NOT_SET : legacyconnector.v1_12_2.net.minecraft.world.GameType.mcc$of(mode);
    }

    public int getResponseTime() {
        if (responseTimeOverride >= 0) return responseTimeOverride;
        return mcc$modern().getLatency();
    }

    public boolean hasLocationSkin() {
        return getLocationSkin() != null;
    }

    /** "slim" or "default" (the arm width of the skin's model). */
    public String getSkinType() {
        if (mcc$skinType != null) return mcc$skinType;
        return mcc$modern().getSkin().model() == net.minecraft.client.resources.PlayerSkin.Model.SLIM ? "slim" : "default";
    }

    /** The player's skin (the default skin for its UUID while it downloads or when there is none). */
    public ResourceLocation getLocationSkin() {
        ResourceLocation skin = mcc$get$playerTextures(this).get(MinecraftProfileTexture.Type.SKIN);
        return skin != null ? skin : legacy(mcc$modern().getSkin().texture());
    }

    public ResourceLocation getLocationCape() {
        return mcc$get$playerTextures(this).get(MinecraftProfileTexture.Type.CAPE);
    }

    public ResourceLocation getLocationElytra() {
        return mcc$get$playerTextures(this).get(MinecraftProfileTexture.Type.ELYTRA);
    }

    public legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent getDisplayName() {
        if (displayName != null) return displayName;
        var name = mcc$modern().getTabListDisplayName();
        return name == null ? null : org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.legacy(name);
    }

    public void setDisplayName(legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent name) {
        this.displayName = name;
        mcc$modern().setTabListDisplayName(name == null ? null : name.mcc$modern());
    }

    /** The player's team on the client's scoreboard, or null. */
    public legacyconnector.v1_12_2.net.minecraft.scoreboard.ScorePlayerTeam getPlayerTeam() {
        var team = mcc$modern().getTeam();
        return team == null ? null : legacyconnector.v1_12_2.net.minecraft.scoreboard.ScorePlayerTeam.mcc$of(team);
    }
}
