package legacyconnector.v1_12_2.net.minecraft.server.management;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer;
import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;
import org.kylebeep.legacyconnector.core.LegacyTravel;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/** The server's online players: a view over the modern player list. */
public class PlayerList {
    private final MinecraftServer server;

    /** Phantom field: reads go to {@link #mcc$get$playerDataManager}. */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.world.storage.IPlayerFileData playerDataManager;

    public PlayerList(MinecraftServer server) {
        this.server = server;
    }

    /** The players' saved data ({@code playerdata/} of the world). */
    public static legacyconnector.v1_12_2.net.minecraft.world.storage.IPlayerFileData mcc$get$playerDataManager(PlayerList list) {
        return legacyconnector.v1_12_2.net.minecraft.world.storage.IPlayerFileData.mcc$server();
    }

    /** Phantom field: whether every player may use commands; reads go to {@link #mcc$get$commandsAllowedForAll}. */
    @Deprecated
    public boolean commandsAllowedForAll;

    private static final java.lang.reflect.Field MCC$ALLOW_COMMANDS = mcc$allowCommandsField();

    private static java.lang.reflect.Field mcc$allowCommandsField() {
        try {
            return net.neoforged.fml.util.ObfuscationReflectionHelper.findField(net.minecraft.server.players.PlayerList.class, "allowCommandsForAllPlayers");
        } catch (RuntimeException e) {
            return null;
        }
    }

    public static boolean mcc$get$commandsAllowedForAll(PlayerList list) {
        var m = modern();
        if (m == null || MCC$ALLOW_COMMANDS == null) return false;
        try {
            return MCC$ALLOW_COMMANDS.getBoolean(m);
        } catch (IllegalAccessException e) {
            return false;
        }
    }

    public static void mcc$set$commandsAllowedForAll(PlayerList list, boolean allowed) {
        list.setCommandsAllowedForAll(allowed);
    }

    /** The game mode {@link #setGameType} asked for and the server it was asked for (every list is a view of the running one). */
    private static volatile java.util.Map.Entry<java.lang.ref.WeakReference<net.minecraft.server.MinecraftServer>, legacyconnector.v1_12_2.net.minecraft.world.GameType> mcc$joinType;
    private static boolean mcc$joinListener;

    /**
     * The game mode every player gets who joins from now on, whatever they had when they left; null leaves the players theirs. The game asks its own
     * setting for this only on a world opened through its LAN button, so the mode is set when the player has joined.
     */
    public void setGameType(legacyconnector.v1_12_2.net.minecraft.world.GameType type) {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (type == null || server == null) {
            mcc$joinType = null;
            return;
        }
        synchronized (PlayerList.class) {
            mcc$joinType = java.util.Map.entry(new java.lang.ref.WeakReference<>(server), type);
            if (mcc$joinListener) return;
            mcc$joinListener = true;
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,
                    net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent.class, PlayerList::mcc$joined);
        }
    }

    private static void mcc$joined(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) {
        var wanted = mcc$joinType;
        if (wanted == null || !(event.getEntity() instanceof net.minecraft.server.level.ServerPlayer p) || wanted.getKey().get() != p.server) return;
        var mode = wanted.getValue().mcc$modern();
        // NOT_SET: the original then gave the world's own mode
        p.setGameMode(mode != null && wanted.getValue().getID() >= 0 ? mode : p.server.getDefaultGameType());
    }

    /**
     * 1.12.2 took the saved players' folder from the first world here and told every player when that world's border changed. The game does both for its own
     * worlds when it makes them, so there is nothing left to connect.
     */
    public void setPlayerManager(legacyconnector.v1_12_2.net.minecraft.world.WorldServer[] worlds) {
    }

    /** Whether the player may join: no whitelist in use, or the player is an operator or on it. */
    public boolean canJoin(GameProfile profile) {
        var m = modern();
        return m == null || m.isWhiteListed(profile);
    }

    /** Lets every player use commands (the "cheats" switch of a LAN world). */
    public void setCommandsAllowedForAll(boolean allowed) {
        var m = modern();
        if (m != null) m.setAllowCommandsForAllPlayers(allowed);
    }

    private static net.minecraft.server.players.PlayerList modern() {
        var s = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return s == null ? null : s.getPlayerList();
    }

    private static EntityPlayerMP view(net.minecraft.server.level.ServerPlayer p) {
        return p != null && EntityBridge1122.wrap(p) instanceof EntityPlayerMP mp ? mp : null;
    }

    private static net.minecraft.network.protocol.Packet<?> packet(Packet<?> packetIn) {
        return packetIn == null ? null : packetIn.mcc$modern();
    }

    /**
     * Sends a mod's packet to one player. The packet of a tile entity does not know its level, so it is made for the one the player is in
     * (see {@code NetHandlerPlayServer.sendPacket}); mods send it to everybody too, such as The Aether when a treasure chest is unlocked.
     */
    private static void send(net.minecraft.server.level.ServerPlayer player, Packet<?> legacy, net.minecraft.network.protocol.Packet<?> modern) {
        if (modern == null && legacy instanceof legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateTileEntity tile) modern = tile.mcc$modern(player.level());
        if (modern != null) player.connection.send(modern);
    }

    public MinecraftServer getServerInstance() {
        return server;
    }

    /** The one list object, which mods keep (see {@link org.kylebeep.legacyconnector.core.GameList}). */
    private org.kylebeep.legacyconnector.core.GameList<EntityPlayerMP> mcc$view;

    /** 1.12.2 handed out its own list: who joins or leaves later shows in what a mod kept. */
    public List<EntityPlayerMP> getPlayers() {
        if (mcc$view == null) {
            java.util.function.LongSupplier tick = () -> {
                var s = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
                return s == null ? 0L : s.getTickCount();
            };
            mcc$view = new org.kylebeep.legacyconnector.core.GameList<>(new org.kylebeep.legacyconnector.core.Mirrored<>(() -> {
                var m = modern();
                return m == null ? List.<net.minecraft.server.level.ServerPlayer>of() : m.getPlayers();
            }, PlayerList::view, tick), tick);
        }
        return mcc$view;
    }

    public EntityPlayerMP getPlayerByUUID(UUID playerUUID) {
        var m = modern();
        return m == null ? null : view(m.getPlayer(playerUUID));
    }

    public EntityPlayerMP getPlayerByUsername(String username) {
        var m = modern();
        return m == null ? null : view(m.getPlayerByName(username));
    }

    public int getCurrentPlayerCount() {
        var m = modern();
        return m == null ? 0 : m.getPlayerCount();
    }

    public int getMaxPlayers() {
        var m = modern();
        return m == null ? 0 : m.getMaxPlayers();
    }

    public String[] getOnlinePlayerNames() {
        var m = modern();
        return m == null ? new String[0] : m.getPlayerNamesArray();
    }

    public GameProfile[] getOnlinePlayerProfiles() {
        var m = modern();
        if (m == null) return new GameProfile[0];
        return m.getPlayers().stream().map(net.minecraft.world.entity.player.Player::getGameProfile).toArray(GameProfile[]::new);
    }

    public int getViewDistance() {
        var m = modern();
        return m == null ? 10 : m.getViewDistance();
    }

    public boolean canSendCommands(GameProfile profile) {
        var m = modern();
        return m != null && m.isOp(profile);
    }

    /** Makes the profile an operator at the server's op level. */
    public void addOp(GameProfile profile) {
        var m = modern();
        if (m != null && profile != null) m.op(profile);
    }

    public void removeOp(GameProfile profile) {
        var m = modern();
        if (m != null && profile != null) m.deop(profile);
    }

    public UserListOps getOppedPlayers() {
        var m = modern();
        return new UserListOps(m == null ? null : m.getOps());
    }

    public UserListBans getBannedPlayers() {
        var m = modern();
        return m == null ? new UserListBans((java.io.File) null) : new UserListBans(m.getBans());
    }

    public UserListIPBans getBannedIPs() {
        var m = modern();
        return m == null ? new UserListIPBans((java.io.File) null) : new UserListIPBans(m.getIpBans());
    }

    /** Phantom: the player limit, read from the server's list. */
    @Deprecated protected int maxPlayers;
    /** Phantom: the view distance in chunks. */
    @Deprecated private int viewDistance;
    /** Phantom: the whitelist. */
    @Deprecated private UserListWhitelist whiteListedPlayers;

    public static int mcc$get$maxPlayers(PlayerList list) {
        return list.getMaxPlayers();
    }

    public static int mcc$get$viewDistance(PlayerList list) {
        return list.getViewDistance();
    }

    public static UserListWhitelist mcc$get$whiteListedPlayers(PlayerList list) {
        return list.getWhitelistedPlayers();
    }

    public UserListWhitelist getWhitelistedPlayers() {
        var m = modern();
        return m == null ? new UserListWhitelist((java.io.File) null) : new UserListWhitelist(m.getWhiteList());
    }

    /**
     * A player entity for a profile that is not (necessarily) online, in the overworld, as login made one (mods use it to read and
     * edit offline players' data). Its saved data is not loaded: {@code readPlayerDataFromFile} does that.
     */
    public EntityPlayerMP createPlayerForUser(GameProfile profile) {
        var s = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (s == null || profile == null) return null;
        var sp = new net.minecraft.server.level.ServerPlayer(s, s.overworld(), profile, net.minecraft.server.level.ClientInformation.createDefault());
        return view(sp);
    }

    /** Loads the player's saved data (playerdata of the world) into the player; the data, or null when the player has none. */
    public legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound readPlayerDataFromFile(EntityPlayerMP playerIn) {
        return playerIn == null ? null
                : legacyconnector.v1_12_2.net.minecraft.world.storage.IPlayerFileData.mcc$server().readPlayerData(playerIn);
    }

    /** The login is done by the game; a mod's list overrides this to add its own steps and calls it first. */
    public void initializeConnectionToPlayer(legacyconnector.v1_12_2.net.minecraft.network.NetworkManager netManager, EntityPlayerMP playerIn,
            legacyconnector.v1_12_2.net.minecraft.network.NetHandlerPlayServer nethandlerplayserver) {
    }

    public String[] getOppedPlayerNames() {
        var m = modern();
        return m == null ? new String[0] : m.getOpNames();
    }

    public void updatePermissionLevel(EntityPlayerMP player) {
        var m = modern();
        if (m != null && player.mcc$serverPlayer() != null) m.sendPlayerPermissionLevel(player.mcc$serverPlayer());
    }

    public void syncPlayerInventory(EntityPlayerMP playerIn) {
        var p = playerIn.mcc$serverPlayer();
        if (p == null) return;
        p.inventoryMenu.sendAllDataToRemote();
        p.resetSentInfo(); // the health goes out again with the next tick
        if (p.connection != null) p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(p.getInventory().selected));
    }

    public void saveAllPlayerData() {
        var m = modern();
        if (m != null) m.saveAll();
    }

    public void sendMessage(ITextComponent component) {
        sendMessage(component, true);
    }

    public void sendMessage(ITextComponent component, boolean isSystem) {
        var m = modern();
        if (m != null && component != null) m.broadcastSystemMessage(component.mcc$modern(), false);
    }

    /** To the player's team (or nobody when the player has none). */
    public void sendMessageToAllTeamMembers(EntityPlayer player, ITextComponent message) {
        var m = modern();
        var p = player == null ? null : player.mcc$player();
        if (m == null || p == null || p.getTeam() == null || message == null) return;
        for (var other : m.getPlayers()) {
            if (other != p && other.getTeam() == p.getTeam()) other.sendSystemMessage(message.mcc$modern());
        }
    }

    /** To everyone but the player's team (everyone when the player has none). */
    public void sendMessageToTeamOrAllPlayers(EntityPlayer player, ITextComponent message) {
        var m = modern();
        var p = player == null ? null : player.mcc$player();
        if (m == null || message == null) return;
        for (var other : m.getPlayers()) {
            if (p == null || p.getTeam() == null || other.getTeam() != p.getTeam()) other.sendSystemMessage(message.mcc$modern());
        }
    }

    public void sendPacketToAllPlayers(Packet<?> packetIn) {
        var m = modern();
        var packet = packet(packetIn);
        if (m == null || packetIn == null) return;
        for (var p : m.getPlayers()) send(p, packetIn, packet);
    }

    public void sendPacketToAllPlayersInDimension(Packet<?> packetIn, int dimension) {
        var m = modern();
        var packet = packet(packetIn);
        if (m == null || packetIn == null) return;
        for (var p : m.getPlayers()) {
            if (org.kylebeep.legacyconnector.v1_12_2.bridge.EventBridge1122.dimensionId(p.level().dimension()) == dimension) send(p, packetIn, packet);
        }
    }

    public void sendToAllNearExcept(EntityPlayer except, double x, double y, double z, double radius, int dimension, Packet<?> packetIn) {
        var m = modern();
        var packet = packet(packetIn);
        if (m == null || packetIn == null) return;
        var skip = except == null ? null : except.mcc$player();
        for (var p : m.getPlayers()) {
            if (p == skip || org.kylebeep.legacyconnector.v1_12_2.bridge.EventBridge1122.dimensionId(p.level().dimension()) != dimension) continue;
            if (p.distanceToSqr(x, y, z) < radius * radius) send(p, packetIn, packet);
        }
    }


    // ---- area F

    public legacyconnector.v1_12_2.net.minecraft.advancements.PlayerAdvancements getPlayerAdvancements(EntityPlayerMP player) {
        return new legacyconnector.v1_12_2.net.minecraft.advancements.PlayerAdvancements(player);
    }

    // ---- area F: dimension travel and per-player updates

    /** Moves the player to the dimension, then lets the teleporter place it (mods' teleporters build their own arrival spots). */
    public void transferPlayerToDimension(EntityPlayerMP player, int dimensionIn, legacyconnector.v1_12_2.net.minecraft.world.Teleporter teleporter) {
        transferPlayerToDimension(player, dimensionIn, (legacyconnector.v1_12_2.net.minecraftforge.common.util.ITeleporter) teleporter);
    }

    public void transferPlayerToDimension(EntityPlayerMP player, int dimensionIn, legacyconnector.v1_12_2.net.minecraftforge.common.util.ITeleporter teleporter) {
        var sp = player == null ? null : player.mcc$serverPlayer();
        if (sp == null) return;
        var target = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.levelOf(sp.server, dimensionIn);
        if (target == null) return;
        org.kylebeep.legacyconnector.v1_12_2.bridge.Travel1122.run(() -> mcc$transfer(player, sp, target, teleporter));
    }

    private static void mcc$transfer(EntityPlayerMP player, net.minecraft.server.level.ServerPlayer sp, net.minecraft.server.level.ServerLevel target,
            legacyconnector.v1_12_2.net.minecraftforge.common.util.ITeleporter teleporter) {
        var entrance = org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.endEntrance(sp.serverLevel(), target);
        var at = entrance == null ? mcc$arrival(sp.serverLevel(), target, sp.position()) : entrance.getBottomCenter();
        var asked = mcc$staysPut(teleporter, sp.serverLevel(), target) ? null : teleporter;
        LegacyTravel.go(target, net.minecraft.server.level.ServerPlayer::serverLevel,
                () -> target == sp.serverLevel() ? sp : LegacyTravel.move(sp, target, at.x, at.y, at.z), asked == null ? null : there -> {
            if (org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(target) instanceof legacyconnector.v1_12_2.net.minecraft.world.WorldServer ws) ws.mcc$rememberTeleporter(teleporter);
            legacyconnector.v1_12_2.net.minecraft.world.Teleporter.mcc$place(teleporter, org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(target), player, sp.getYRot());
        }, org.kylebeep.legacyconnector.v1_12_2.bridge.Travel1122::syncPosition);
    }

    /** The game's own teleporter was not asked for a journey out of the End, nor for one within a world: the traveller keeps its place. */
    private static boolean mcc$staysPut(legacyconnector.v1_12_2.net.minecraftforge.common.util.ITeleporter teleporter, net.minecraft.world.level.Level from,
            net.minecraft.world.level.Level target) {
        return teleporter != null && teleporter.isVanilla() && (from.dimension() == net.minecraft.world.level.Level.END || from == target);
    }

    /** Where a traveller to a world without an entrance of its own arrives: for this class's transfers and {@code Entity.changeDimension} alike. */
    public static net.minecraft.world.phys.Vec3 mcc$arrival(net.minecraft.world.level.Level from, net.minecraft.world.level.Level target,
            net.minecraft.world.phys.Vec3 at) {
        return LegacyTravel.inside(target.getWorldBorder(), LegacyTravel.scaled(from, target, at, mcc$movementFactor(from), mcc$movementFactor(target)));
    }

    private static double mcc$movementFactor(net.minecraft.world.level.Level level) {
        try {
            return legacyconnector.v1_12_2.net.minecraft.world.World.mcc$get$provider(org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level)).getMovementFactor();
        } catch (RuntimeException | LinkageError e) {
            return 1.0D;
        }
    }

    /** Moves a (non-player) entity between the worlds, then lets the teleporter place it. */
    public void transferEntityToWorld(legacyconnector.v1_12_2.net.minecraft.entity.Entity entityIn, int lastDimension,
            legacyconnector.v1_12_2.net.minecraft.world.WorldServer oldWorldIn, legacyconnector.v1_12_2.net.minecraft.world.WorldServer toWorldIn,
            legacyconnector.v1_12_2.net.minecraft.world.Teleporter teleporter) {
        transferEntityToWorld(entityIn, lastDimension, oldWorldIn, toWorldIn, (legacyconnector.v1_12_2.net.minecraftforge.common.util.ITeleporter) teleporter);
    }

    /** Forge's form for any teleporter. A modern non-player entity is copied into the other level, so the teleporter places the copy. */
    public void transferEntityToWorld(legacyconnector.v1_12_2.net.minecraft.entity.Entity entityIn, int lastDimension,
            legacyconnector.v1_12_2.net.minecraft.world.WorldServer oldWorldIn, legacyconnector.v1_12_2.net.minecraft.world.WorldServer toWorldIn,
            legacyconnector.v1_12_2.net.minecraftforge.common.util.ITeleporter teleporter) {
        if (entityIn == null || toWorldIn == null || !(toWorldIn.mcc$level() instanceof net.minecraft.server.level.ServerLevel target)) return;
        var m = entityIn.mcc$modern();
        if (m == null) return;
        var entrance = org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.endEntrance(m.level(), target);
        boolean staysPut = teleporter == null || mcc$staysPut(teleporter, m.level(), target);
        org.kylebeep.legacyconnector.v1_12_2.bridge.Travel1122.run(() -> LegacyTravel.<net.minecraft.world.entity.Entity, net.minecraft.world.level.Level>go(target,
                net.minecraft.world.entity.Entity::level, () -> m.level() == target ? m
                    : m.changeDimension(new net.minecraft.world.level.portal.DimensionTransition(target, entrance == null ? mcc$arrival(m.level(), target, m.position()) : entrance.getBottomCenter(), m.getDeltaMovement(), m.getYRot(),
                            m.getXRot(), net.minecraft.world.level.portal.DimensionTransition.DO_NOTHING)), staysPut ? null : arrived -> {
            legacyconnector.v1_12_2.net.minecraft.world.Teleporter.mcc$place(teleporter, toWorldIn, arrived == m ? entityIn : org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(arrived),
                    arrived.getYRot());
        }, org.kylebeep.legacyconnector.v1_12_2.bridge.Travel1122::syncPosition));
    }

    /**
     * The modern level adds an arriving player to its chunk tracking itself; what is left of 1.12.2's body is loading the chunk the
     * player stands in, in the world it is in now, and keeping it loaded for the next ticks as a modern teleport does.
     */
    public void preparePlayer(EntityPlayerMP playerIn, legacyconnector.v1_12_2.net.minecraft.world.WorldServer worldIn) {
        var sp = playerIn == null ? null : playerIn.mcc$serverPlayer();
        if (sp == null || worldIn == null || !(worldIn.mcc$level() instanceof net.minecraft.server.level.ServerLevel target)) return;
        if (sp.serverLevel() != target || !target.getServer().isSameThread()) return;
        legacyconnector.v1_12_2.net.minecraft.world.Teleporter.mcc$loadDestination(target, sp.getX(), sp.getZ());
        target.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.POST_TELEPORT,
                new net.minecraft.world.level.ChunkPos(sp.blockPosition()), 1, sp.getId());
    }

    /** Sends the world's border, time, spawn and weather to the player. */
    public void updateTimeAndWeatherForPlayer(EntityPlayerMP playerIn, legacyconnector.v1_12_2.net.minecraft.world.WorldServer worldIn) {
        var sp = playerIn == null ? null : playerIn.mcc$serverPlayer();
        var m = modern();
        if (sp == null || m == null) return;
        var level = worldIn != null && worldIn.mcc$level() instanceof net.minecraft.server.level.ServerLevel l ? l : sp.serverLevel();
        m.sendLevelInfo(sp, level);
    }

    /** How far away entities are tracked, in blocks (1.12: the view distance in chunks, less one, times 16). */
    public int getEntityViewDistance() {
        var m = modern();
        return m == null ? 144 : m.getViewDistance() * 16 - 16;
    }

    /** The player's saved data, as written to its player file. */
    public legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound getPlayerNBT(EntityPlayerMP player) {
        var sp = player == null ? null : player.mcc$serverPlayer();
        if (sp == null) return null;
        return new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound(sp.saveWithoutId(new net.minecraft.nbt.CompoundTag()));
    }

    /** The player's statistics (the modern counter, loaded from the world's stats folder). */
    public legacyconnector.v1_12_2.net.minecraft.stats.StatisticsManagerServer getPlayerStatsFile(EntityPlayer playerIn) {
        var m = modern();
        if (m == null || playerIn == null || playerIn.mcc$player() == null) return null;
        var stats = legacyconnector.v1_12_2.net.minecraft.stats.StatisticsManagerServer.mcc$of(m.getPlayerStats(playerIn.mcc$player()));
        if (stats != null) stats.mcc$owner(playerIn.mcc$player());
        return stats;
    }

    /**
     * Makes the player anew in {@code dimension} (1.12: after death or when leaving the End, {@code conqueredEnd} keeps everything), at the bed they have
     * there or at its spawn; the connection serves the new player from then on.
     */
    public EntityPlayerMP recreatePlayerEntity(EntityPlayerMP playerIn, int dimension, boolean conqueredEnd) {
        var m = modern();
        var sp = playerIn == null ? null : playerIn.mcc$serverPlayer();
        if (m == null || sp == null) return playerIn;
        var fresh = org.kylebeep.legacyconnector.v1_12_2.bridge.DimensionHooks1122.respawn(sp.server, playerIn, dimension, conqueredEnd);
        EntityPlayerMP v = view(fresh);
        return v != null ? v : playerIn;
    }

    public void addWhitelistedPlayer(GameProfile profile) {
        var m = modern();
        if (m != null) m.getWhiteList().add(new net.minecraft.server.players.UserWhiteListEntry(profile));
    }

    public void removePlayerFromWhitelist(GameProfile profile) {
        var m = modern();
        if (m != null) m.getWhiteList().remove(profile);
    }

    /** 1.8: whether only listed players may join. */
    public boolean isWhiteListEnabled() {
        var list = mcc$list();
        return list != null && list.isUsingWhitelist();
    }

    public void setWhiteListEnabled(boolean enabled) {
        var list = mcc$list();
        if (list != null) list.setUsingWhiteList(enabled);
    }

    /** The saved data of a single player world's owner; null on a dedicated server and for a world the owner has not left yet. */
    public legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound getHostPlayerData() {
        var list = mcc$list();
        var tag = list == null ? null : list.getSingleplayerData();
        return tag == null ? null : new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound(tag);
    }

    private static net.minecraft.server.players.PlayerList mcc$list() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server == null ? null : server.getPlayerList();
    }

    /** Reads the whitelist file again. */
    public void reloadWhitelist() {
        var m = modern();
        if (m != null) m.reloadWhiteList();
    }

    public String[] getWhitelistedPlayerNames() {
        var m = modern();
        return m == null ? new String[0] : m.getWhiteListNames();
    }

    /** The names (uuid file names) of the players with saved data. */
    public String[] getAvailablePlayerDat() {
        return legacyconnector.v1_12_2.net.minecraft.world.storage.IPlayerFileData.mcc$server().getAvailablePlayerDat();
    }

    /** Moves the player to the dimension through that world's own teleporter (nether and end portals did this). */
    public void changePlayerDimension(EntityPlayerMP player, int dimensionIn) {
        var sp = player == null ? null : player.mcc$serverPlayer();
        if (sp == null) return;
        var target = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.levelOf(sp.server, dimensionIn);
        if (target == null) return;
        transferPlayerToDimension(player, dimensionIn,
                org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(target) instanceof legacyconnector.v1_12_2.net.minecraft.world.WorldServer world
                        ? world.getDefaultTeleporter() : null);
    }

    /** The online players' names in one line, with their ids when asked for. */
    public String getFormattedListOfPlayers(boolean includeUUIDs) {
        StringBuilder names = new StringBuilder();
        for (EntityPlayerMP player : getPlayers()) {
            if (names.length() > 0) names.append(", ");
            names.append(player.getName());
            if (includeUUIDs) names.append(" (").append(player.getCachedUniqueIdString()).append(")");
        }
        return names.toString();
    }

    public List<EntityPlayerMP> getPlayersMatchingAddress(String address) {
        List<EntityPlayerMP> out = new ArrayList<>();
        for (EntityPlayerMP player : getPlayers()) if (player.getPlayerIP().equals(address)) out.add(player);
        return out;
    }

    public boolean bypassesPlayerLimit(GameProfile profile) {
        var m = modern();
        return m != null && m.canBypassPlayerLimit(profile);
    }

    /** Why the player may not join, null when it may. */
    public String allowUserToConnect(java.net.SocketAddress address, GameProfile profile) {
        var m = modern();
        var reason = m == null ? null : m.canPlayerLogin(address, profile);
        return reason == null ? null : reason.getString();
    }

    public void setViewDistance(int distance) {
        var m = modern();
        if (m != null) m.setViewDistance(distance);
    }
}
