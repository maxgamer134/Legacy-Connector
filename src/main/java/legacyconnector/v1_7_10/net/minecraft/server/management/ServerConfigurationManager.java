package legacyconnector.v1_7_10.net.minecraft.server.management;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.server.MinecraftServer;
import legacyconnector.v1_7_10.net.minecraft.util.IChatComponent;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

public class ServerConfigurationManager {
    public MinecraftServer mcServer;
    /** Phantom: redirected to {@link #mcc$get$playerEntityList}. */
    @Deprecated
    public List playerEntityList;

    public ServerConfigurationManager(MinecraftServer server) {
        this.mcServer = server;
    }

    /**
     * The modern player list, or null before a server runs: mods read the manager of the stand-in server while they load (Player API lists the
     * server players when a mod registers a player base in init), and 1.7.10 had no players then.
     */
    private net.minecraft.server.players.PlayerList mcc$playerList() {
        var modern = mcServer.mcc$modern();
        return modern == null ? null : modern.getPlayerList();
    }

    /** The players online; none before a server runs. */
    private List<net.minecraft.server.level.ServerPlayer> mcc$players() {
        var list = mcc$playerList();
        return list == null ? List.of() : list.getPlayers();
    }

    /** The names of the operators (the ops list). */
    public String[] getOppedPlayerNames() {
        var list = mcc$playerList();
        return list == null ? new String[0] : list.getOpNames();
    }

    /** Whether the name is an operator. */
    /** Whether every player may use commands (a world opened to the local network with cheats). */
    public void setCommandsAllowedForAll(boolean allowed) {
        var list = mcc$playerList();
        if (list != null) list.setAllowCommandsForAllPlayers(allowed);
    }

    public boolean func_152596_g(com.mojang.authlib.GameProfile profile) {
        var list = mcc$playerList();
        return list != null && list.isOp(profile);
    }

    /** The one list object, which mods keep (see {@link org.kylebeep.legacyconnector.core.GameList}). */
    private org.kylebeep.legacyconnector.core.GameList<EntityPlayerMP> mcc$view;

    public static List mcc$get$playerEntityList(ServerConfigurationManager m) {
        if (m.mcc$view == null) {
            java.util.function.LongSupplier tick = () -> {
                var server = m.mcServer.mcc$modern();
                return server == null ? 0L : server.getTickCount();
            };
            m.mcc$view = new org.kylebeep.legacyconnector.core.GameList<>(new org.kylebeep.legacyconnector.core.Mirrored<>(
                    m::mcc$players, p -> (EntityPlayerMP) EntityBridge.wrap(p), tick), tick);
        }
        return m.mcc$view;
    }

    /** 1.2.5 {@code PlayerManager.sendPacket(name, packet)} (Feather name): sends the packet to the player of that name; false when nobody of that name is online. */
    public boolean mcc125$sendPacket(String name, legacyconnector.v1_7_10.net.minecraft.network.Packet packet) {
        EntityPlayerMP player = getPlayerByUsername(name);
        if (player == null) return false;
        legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP.mcc$get$playerNetServerHandler(player).sendPacket(packet);
        return true;
    }

    /** Minecraft 1.7.2 name of {@link #getPlayerByUsername} (1.7.6 renamed it when player identity moved to UUIDs). */
    public EntityPlayerMP getPlayerForUsername(String name) {
        return getPlayerByUsername(name);
    }

    /** Minecraft 1.7.2: whether the player of that name is an operator (1.7.6 asks with the {@code GameProfile}, {@link #func_152596_g}). */
    public boolean isPlayerOpped(String name) {
        if (name == null) return false;
        for (String op : getOppedPlayerNames()) if (op.equalsIgnoreCase(name)) return true;
        return false;
    }

    public EntityPlayerMP getPlayerByUsername(String name) {
        var list = mcc$playerList();
        var p = list == null ? null : list.getPlayerByName(name);
        return p == null ? null : (EntityPlayerMP) EntityBridge.wrap(p);
    }

    public void sendChatMsg(IChatComponent message) {
        var list = mcc$playerList();
        if (list != null) list.broadcastSystemMessage(message.mcc$toModern(), false);
    }

    public void sendChatMsgImpl(IChatComponent message, boolean system) {
        sendChatMsg(message);
    }

    /**
     * Moves a player to another dimension and lets the teleporter place them there. Coordinates are kept (1.7.10 scaled
     * them by the dimensions' move factors for the nether; mod dimensions do not).
     */
    public void transferPlayerToDimension(EntityPlayerMP player, int dimension) {
        var world = mcServer.worldServerForDimension(dimension);
        transferPlayerToDimension(player, dimension, world == null ? null : world.getDefaultTeleporter());
    }

    public void transferPlayerToDimension(EntityPlayerMP player, int dimension, legacyconnector.v1_7_10.net.minecraft.world.Teleporter teleporter) {
        var target = org.kylebeep.legacyconnector.v1_7_10.bridge.DimensionBridge.level(mcServer.mcc$modern(), dimension);
        if (target == null) return;
        var sp = player.mcc$serverPlayer();
        var from = sp.serverLevel();
        // the coordinates go by the two providers' movement factors, and the End has an entrance
        var entrance = EntityBridge.endEntrance(from, target);
        double x = entrance == null ? sp.getX() : entrance.getX() + 0.5D, z = entrance == null ? sp.getZ() : entrance.getZ() + 0.5D;
        // 1.7.10 had no positions below 0, and teleporters search a mod dimension's column for ground without a lower bound
        var arrival = entrance != null ? null : mcc$arrival(from, target, sp.position());
        double y = entrance != null ? entrance.getY() : target.dimension().location().getNamespace().equals("minecraft") ? sp.getY() : Math.max(sp.getY(), 1.0);
        float yaw = sp.getYRot();
        // FML posted PlayerChangedDimensionEvent at the end of the transfer, after the teleporter placed the player: handlers that send
        // the player elsewhere (back out of a dimension) must not be undone by the placement that follows
        java.util.List<Runnable> held = new java.util.ArrayList<>();
        var outer = MCC_HELD_EVENTS.get();
        try {
            org.kylebeep.legacyconnector.core.LegacyTravel.go(target, net.minecraft.server.level.ServerPlayer::serverLevel, () -> {
                MCC_HELD_EVENTS.set(held);
                try {
                    return org.kylebeep.legacyconnector.core.LegacyTravel.move(sp, target, arrival == null ? x : arrival.x, y, arrival == null ? z : arrival.z);
                } finally {
                    MCC_HELD_EVENTS.set(outer);
                }
            }, mcc$staysPut(teleporter, from) ? null : there -> mcc$place(teleporter, player, sp, from, x, y, z, yaw),
                    legacyconnector.v1_7_10.net.minecraft.server.management.ServerConfigurationManager::mcc$syncPosition);
        } finally {
            for (Runnable r : held) r.run();
        }
    }

    /** The game's own teleporter was not asked for a journey out of the End: the traveller keeps its place. */
    private static boolean mcc$staysPut(legacyconnector.v1_7_10.net.minecraft.world.Teleporter teleporter, net.minecraft.world.level.Level from) {
        return teleporter == null || teleporter.getClass() == legacyconnector.v1_7_10.net.minecraft.world.Teleporter.class && from.dimension() == net.minecraft.world.level.Level.END;
    }

    /** Where a traveller to a world without an entrance of its own arrives: for this class's transfers and {@code Entity.travelToDimension} alike. */
    public static net.minecraft.world.phys.Vec3 mcc$arrival(net.minecraft.world.level.Level from, net.minecraft.world.level.Level target, net.minecraft.world.phys.Vec3 at) {
        return org.kylebeep.legacyconnector.core.LegacyTravel.scaled(from, target, at, mcc$movementFactor(from), mcc$movementFactor(target));
    }

    private static double mcc$movementFactor(net.minecraft.world.level.Level level) {
        try {
            return legacyconnector.v1_7_10.net.minecraft.world.World.mcc$get$provider(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level)).getMovementFactor();
        } catch (RuntimeException | LinkageError e) {
            return 1.0D;
        }
    }

    /** Set while a legacy transfer runs: the dimension change events wait there until the player was placed. */
    public static final ThreadLocal<java.util.List<Runnable>> MCC_HELD_EVENTS = new ThreadLocal<>();

    private static void mcc$place(legacyconnector.v1_7_10.net.minecraft.world.Teleporter teleporter, EntityPlayerMP player,
            net.minecraft.server.level.ServerPlayer sp, net.minecraft.server.level.ServerLevel from, double x, double y, double z, float yaw) {
        if (legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(sp.serverLevel()) instanceof legacyconnector.v1_7_10.net.minecraft.world.WorldServer ws) ws.mcc$rememberTeleporter(teleporter);
        // the transfer called setWorld only after placeInPortal: during it the player's worldObj was still the world they left. A copied
        // teleporter raises the player until nothing in worldObj collides with them, which never ends inside the destination's rock (#388)
        var before = player.mcc$worldOverride;
        player.mcc$worldOverride = from;
        try {
            mcc$place(teleporter, player, x, y, z, yaw);
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Dimensions").error("The teleporter {} failed", teleporter.getClass().getName(), e);
        } finally {
            player.mcc$worldOverride = before;
        }
    }

    /** Runs the teleporter with block reads loading the chunks they touch (1.7.10 generated them on demand: portal searches scan 128 blocks). */
    private static void mcc$place(legacyconnector.v1_7_10.net.minecraft.world.Teleporter teleporter,
            legacyconnector.v1_7_10.net.minecraft.entity.Entity entity, double x, double y, double z, float yaw) {
        org.kylebeep.legacyconnector.core.worldgen.LegacySearches.action(
                org.kylebeep.legacyconnector.core.worldgen.LegacySearches.Action.ARRIVAL, () ->
                legacyconnector.v1_7_10.net.minecraft.world.World.mcc$loadingReads(() -> teleporter.placeInPortal(entity, x, y, z, yaw)));
    }

    /**
     * Sends the place the teleporter chose to the client, as 1.7.10's transfer ended with {@code setPlayerLocation}: the
     * teleporter only moves the player on the server, and the client's next movement put them back (Extra Utilities'
     * Deep Dark room was built, the player stayed in the rock).
     */
    private static void mcc$syncPosition(net.minecraft.server.level.ServerPlayer sp) {
        org.kylebeep.legacyconnector.core.LegacyTravel.tellPlace(sp);
    }

    public void transferEntityToWorld(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity, int fromDimension,
            legacyconnector.v1_7_10.net.minecraft.world.WorldServer from, legacyconnector.v1_7_10.net.minecraft.world.WorldServer to) {
        entity.travelToDimension(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$get$provider(to).dimensionId);
    }

    public int getMaxPlayers() {
        return mcServer.getMaxPlayers();
    }

    /** The statistics file of a player (a server player's own; any other gets a fresh one). */
    public legacyconnector.v1_7_10.net.minecraft.stats.StatisticsFile getPlayerStatsFile(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        if (player instanceof EntityPlayerMP mp) return mp.getStatFile();
        return new legacyconnector.v1_7_10.net.minecraft.stats.StatisticsFile(player == null ? null : player.mcc$player().getUUID());
    }

    /** Minecraft 1.7.2 (and 1.6.4): the names of the operators, in lower case. */
    public java.util.Set getOps() {
        java.util.Set<String> names = new java.util.HashSet<>();
        for (String op : getOppedPlayerNames()) names.add(op.toLowerCase(java.util.Locale.ROOT));
        return names;
    }

    /** Minecraft 1.7.2's statistics file by player name (1.7.6 asks with the player). */
    public legacyconnector.v1_7_10.net.minecraft.stats.StatisticsFile func_148538_i(String name) {
        return getPlayerStatsFile(getPlayerByUsername(name));
    }

    public int getCurrentPlayerCount() {
        return mcServer.getCurrentPlayerCount();
    }

    public String[] getAllUsernames() {
        return mcServer.getAllUsernames();
    }

    public boolean canSendCommands(com.mojang.authlib.GameProfile profile) {
        var list = mcc$playerList();
        return list != null && list.isOp(profile);
    }

    public void syncPlayerInventory(EntityPlayerMP player) {
        var p = player.mcc$serverPlayer();
        p.inventoryMenu.sendAllDataToRemote();
        p.resetSentInfo(); // the health goes out again with the next tick
        if (p.connection != null) p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(p.getInventory().selected));
    }

    public void updateTimeAndWeatherForPlayer(EntityPlayerMP player, legacyconnector.v1_7_10.net.minecraft.world.WorldServer world) {
        var sp = player == null ? null : player.mcc$serverPlayer();
        if (sp == null || sp.getServer() == null) return;
        var level = world != null && world.mcc$levelObject() instanceof net.minecraft.server.level.ServerLevel l ? l : sp.serverLevel();
        sp.getServer().getPlayerList().sendLevelInfo(sp, level);
    }

    /**
     * Prepares the player for the world it was moved to ({@code preparePlayer} from 1.8 on). The modern level tracks the arrival itself; what
     * is left is the chunk the player stands in, loaded and kept for the next ticks as a modern teleport does. {@code from} is the world left.
     */
    public void func_72375_a(EntityPlayerMP player, legacyconnector.v1_7_10.net.minecraft.world.WorldServer from) {
        var sp = player == null ? null : player.mcc$serverPlayer();
        if (sp == null) return;
        var level = sp.serverLevel();
        if (!level.getServer().isSameThread()) return;
        var chunk = sp.chunkPosition();
        level.getChunk(chunk.x, chunk.z);
        level.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.POST_TELEPORT, chunk, 1, sp.getId());
    }

    public MinecraftServer getServerInstance() {
        return mcServer;
    }

    public void sendPacketToAllPlayers(legacyconnector.v1_7_10.net.minecraft.network.Packet packet) {
        if (packet instanceof legacyconnector.v1_7_10.cpw.mods.fml.common.network.internal.FMLProxyPacket fml) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.FmlChannelBridge.send(fml,
                    legacyconnector.v1_7_10.cpw.mods.fml.common.network.FMLOutboundHandler.OutboundTarget.ALL, null);
        } else if (packet != null) {
            for (var p : mcc$players()) mcc$send(p, packet);
        }
    }

    public void sendPacketToAllPlayersInDimension(legacyconnector.v1_7_10.net.minecraft.network.Packet packet, int dimension) {
        if (packet instanceof legacyconnector.v1_7_10.cpw.mods.fml.common.network.internal.FMLProxyPacket fml) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.FmlChannelBridge.send(fml,
                    legacyconnector.v1_7_10.cpw.mods.fml.common.network.FMLOutboundHandler.OutboundTarget.DIMENSION, dimension);
        } else if (packet != null) {
            var level = org.kylebeep.legacyconnector.v1_7_10.bridge.DimensionBridge.loaded(mcServer.mcc$modern(), dimension);
            for (var p : mcc$players()) if (p.serverLevel() == level) mcc$send(p, packet);
        }
    }

    /** Sends a legacy packet to one player the way their connection would (tile entity data, FML channels, vanilla packets). */
    private static void mcc$send(net.minecraft.server.level.ServerPlayer player, legacyconnector.v1_7_10.net.minecraft.network.Packet packet) {
        if (player.connection == null) return;
        new legacyconnector.v1_7_10.net.minecraft.network.NetHandlerPlayServer((EntityPlayerMP) EntityBridge.wrap(player)).sendPacket(packet);
    }

    /** Sends the packet to every player in the dimension within {@code radius} blocks of the position. */
    public void sendToAllNear(double x, double y, double z, double radius, int dimension, legacyconnector.v1_7_10.net.minecraft.network.Packet packet) {
        sendToAllNearExcept(null, x, y, z, radius, dimension, packet);
    }

    /** As {@link #sendToAllNear}, skipping {@code except} (the player who caused the effect and shows it already). */
    public void sendToAllNearExcept(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer except, double x, double y, double z,
            double radius, int dimension, legacyconnector.v1_7_10.net.minecraft.network.Packet packet) {
        var level = org.kylebeep.legacyconnector.v1_7_10.bridge.DimensionBridge.loaded(mcServer.mcc$modern(), dimension);
        if (level == null || packet == null) return;
        var skip = except == null ? null : except.mcc$player();
        for (var p : mcc$players()) {
            if (p == skip || p.serverLevel() != level) continue;
            double dx = x - p.getX(), dy = y - p.getY(), dz = z - p.getZ();
            if (dx * dx + dy * dy + dz * dz < radius * radius) mcc$send(p, packet);
        }
    }

    /**
     * Moves an entity to another world and lets the teleporter place it (Forge's variant: mods pass their own
     * teleporter). Coordinates are scaled as in {@link #transferPlayerToDimension}. The mod's object is the entity
     * there, as in 1.7.10: what the mod does with it afterwards (a push, or {@code isDead} when it spawns a copy) counts.
     */
    public void transferEntityToWorld(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity, int fromDimension,
            legacyconnector.v1_7_10.net.minecraft.world.WorldServer from, legacyconnector.v1_7_10.net.minecraft.world.WorldServer to,
            legacyconnector.v1_7_10.net.minecraft.world.Teleporter teleporter) {
        mcc$transfer(entity, to, teleporter, true);
    }

    /** {@code same}: the object itself goes; else a copy arrives and the object is left behind dead, as {@code Entity.travelToDimension} did it. */
    public void mcc$transfer(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity, legacyconnector.v1_7_10.net.minecraft.world.WorldServer to,
            legacyconnector.v1_7_10.net.minecraft.world.Teleporter teleporter, boolean same) {
        if (entity == null || to == null || !(to.mcc$fullLevel() instanceof net.minecraft.server.level.ServerLevel target)) return;
        var m = entity.mcc$entity;
        if (m == null) return;
        var entrance = EntityBridge.endEntrance(m.level(), target);
        var at = entrance == null ? m.position() : entrance.getBottomCenter();
        double x = at.x, y = at.y, z = at.z;
        var arrival = entrance == null ? mcc$arrival(m.level(), target, at) : at;
        float yaw = m.getYRot();
        org.kylebeep.legacyconnector.core.LegacyTravel.<net.minecraft.world.entity.Entity, net.minecraft.world.level.Level>go(target,
                net.minecraft.world.entity.Entity::level, () -> {
            if (m instanceof net.minecraft.server.level.ServerPlayer sp) return org.kylebeep.legacyconnector.core.LegacyTravel.move(sp, target, arrival.x, y, arrival.z);
            if (m.level() == target) return m;
            if (same && entity.mcc$hosted()) return EntityBridge.followed(entity, org.kylebeep.legacyconnector.core.LevelMoves.carry(m, target, arrival));
            var copy = m.changeDimension(new net.minecraft.world.level.portal.DimensionTransition(target, arrival,
                    m.getDeltaMovement(), yaw, m.getXRot(), net.minecraft.world.level.portal.DimensionTransition.DO_NOTHING));
            return same ? EntityBridge.followed(entity, copy) : copy;
        }, mcc$staysPut(teleporter, m.level()) ? null : there -> {
            var moved = there == m ? entity : EntityBridge.wrap(there);
            if (moved == null) return;
            try {
                mcc$place(teleporter, moved, x, y, z, yaw);
            } catch (RuntimeException | LinkageError e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Dimensions").error("The teleporter {} failed", teleporter.getClass().getName(), e);
            }
        }, there -> {
            if (there instanceof net.minecraft.server.level.ServerPlayer sp) mcc$syncPosition(sp);
        });
    }

    // ------------------------------------------------------------------ user lists

    private UserListOps mcc$ops;
    private UserListBans mcc$bans;
    private UserListWhitelist mcc$whitelist;

    /** The operators (a view of the server's ops list). */
    public UserListOps getOppedPlayers() {
        if (mcc$ops == null) mcc$ops = new UserListOps(mcServer.mcc$modern().getPlayerList().getOps());
        return mcc$ops;
    }

    /** The banned players (a view of the server's ban list). */
    public UserListBans getBannedPlayers() {
        if (mcc$bans == null) mcc$bans = new UserListBans(mcServer.mcc$modern().getPlayerList().getBans());
        return mcc$bans;
    }

    /** The whitelisted players (a view of the server's whitelist). */
    public UserListWhitelist getWhitelistedPlayers() {
        if (mcc$whitelist == null) mcc$whitelist = new UserListWhitelist(mcServer.mcc$modern().getPlayerList().getWhiteList());
        return mcc$whitelist;
    }

    public String[] getWhitelistedPlayerNames() {
        return mcServer.mcc$modern().getPlayerList().getWhiteListNames();
    }

    public void addWhitelistedPlayer(com.mojang.authlib.GameProfile profile) {
        mcServer.mcc$modern().getPlayerList().getWhiteList().add(new net.minecraft.server.players.UserWhiteListEntry(profile));
    }

    public void removePlayerFromWhitelist(com.mojang.authlib.GameProfile profile) {
        mcServer.mcc$modern().getPlayerList().getWhiteList().remove(profile);
    }

    /** Makes the player an operator at the server's op permission level (an online player gets their new commands). */
    public void addOp(com.mojang.authlib.GameProfile profile) {
        mcServer.mcc$modern().getPlayerList().op(profile);
    }

    public void removeOp(com.mojang.authlib.GameProfile profile) {
        mcServer.mcc$modern().getPlayerList().deop(profile);
    }

    /** Reads the whitelist file again. */
    public void loadWhiteList() {
        mcServer.mcc$modern().getPlayerList().reloadWhiteList();
    }

    public void setWhiteListEnabled(boolean enabled) {
        mcServer.mcc$modern().getPlayerList().setUsingWhiteList(enabled);
    }

    /** Writes every online player's data file. */
    public void saveAllPlayerData() {
        mcServer.mcc$modern().getPlayerList().saveAll();
    }

    /** The online players connected from that IP address. */
    public List getPlayerList(String ip) {
        List<EntityPlayerMP> out = new ArrayList<>();
        var list = mcc$playerList();
        if (list != null) for (var p : list.getPlayersWithAddress(ip)) out.add((EntityPlayerMP) EntityBridge.wrap(p));
        return out;
    }

    /** The names (uuid file names) of the players with saved data. */
    public String[] getAvailablePlayerDat() {
        java.io.File[] files = mcServer.mcc$modern().getWorldPath(net.minecraft.world.level.storage.LevelResource.PLAYER_DATA_DIR).toFile().listFiles();
        List<String> names = new ArrayList<>();
        if (files != null) {
            for (java.io.File f : files) {
                String n = f.getName();
                if (n.endsWith(".dat")) names.add(n.substring(0, n.length() - 4));
            }
        }
        return names.toArray(new String[0]);
    }

    public boolean canJoin(com.mojang.authlib.GameProfile profile) {
        return mcServer.mcc$modern().getPlayerList().isWhiteListed(profile);
    }

    // ------------------------------------------------------------------ view distance

    /** The view distance in chunks. */
    public int getViewDistance() {
        return mcServer.mcc$modern().getPlayerList().getViewDistance();
    }

    /** How far (in blocks) entities are tracked: the view distance less one chunk. */
    public int getEntityViewDistance() {
        return getViewDistance() * 16 - 16;
    }

    public void setViewDistance(int distance) {
        mcServer.mcc$modern().getPlayerList().setViewDistance(distance);
    }

    /**
     * A player entity for a profile, not added to any world (1.7.10 made the one a logging-in player gets; here it serves
     * mods that want an entity for a profile). An online player is returned as is instead of being disconnected for
     * logging in twice, as no second login is taking place.
     */
    public EntityPlayerMP createPlayerForUser(com.mojang.authlib.GameProfile profile) {
        var server = mcServer.mcc$modern();
        var online = profile.getId() == null ? null : server.getPlayerList().getPlayer(profile.getId());
        if (online != null) return (EntityPlayerMP) EntityBridge.wrap(online);
        var player = new net.minecraft.server.level.ServerPlayer(server, server.overworld(), profile,
                net.minecraft.server.level.ClientInformation.createDefault());
        return (EntityPlayerMP) EntityBridge.wrap(player);
    }

    // ------------------------------------------------------------------ player selectors

    /**
     * The players a selector matches (1.7.10 rules): in {@code world} unless null, named {@code name} ("!" negates),
     * on {@code team} ("!" negates), between the ranges from {@code coords}, in {@code gameMode} (-1: any), within the
     * levels and scores; sorted nearest first, reversed for a negative {@code count}, at most |count| (0: all).
     */
    public List findPlayers(legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates coords, int minRange, int maxRange, int count, int gameMode,
            int minLevel, int maxLevel, java.util.Map scores, String name, String team, legacyconnector.v1_7_10.net.minecraft.world.World world) {
        var players = mcc$players();
        if (players.isEmpty()) return java.util.Collections.emptyList();
        List<EntityPlayerMP> result = new ArrayList<>();
        boolean reverse = count < 0;
        boolean nameNot = name != null && name.startsWith("!");
        boolean teamNot = team != null && team.startsWith("!");
        int minSq = minRange * minRange;
        int maxSq = maxRange * maxRange;
        count = Math.abs(count);
        if (nameNot) name = name.substring(1);
        if (teamNot) team = team.substring(1);
        var level = world == null ? null : world.mcc$fullLevel();
        for (var p : players) {
            if (level != null && p.level() != level) continue;
            if (name != null && nameNot == name.equalsIgnoreCase(p.getGameProfile().getName())) continue;
            if (team != null) {
                var t = p.getTeam();
                String teamName = t == null ? "" : t.getName();
                if (teamNot == team.equals(teamName)) continue;
            }
            if (coords != null && (minRange > 0 || maxRange > 0)) {
                float d = coords.getDistanceSquared(net.minecraft.util.Mth.floor(p.getX()), net.minecraft.util.Mth.floor(p.getY() + 0.5D),
                        net.minecraft.util.Mth.floor(p.getZ()));
                if (minRange > 0 && d < minSq || maxRange > 0 && d > maxSq) continue;
            }
            if (!mcc$matchesScores(p, scores)) continue;
            if (gameMode != -1 && gameMode != p.gameMode.getGameModeForPlayer().getId()) continue;
            if (minLevel > 0 && p.experienceLevel < minLevel || p.experienceLevel > maxLevel) continue;
            result.add((EntityPlayerMP) EntityBridge.wrap(p));
        }
        if (coords != null) {
            result.sort(java.util.Comparator.comparingDouble(p -> coords.getDistanceSquaredToChunkCoordinates(p.getPlayerCoordinates())));
        }
        if (reverse) java.util.Collections.reverse(result);
        if (count > 0) result = new ArrayList<>(result.subList(0, Math.min(count, result.size())));
        return result;
    }

    /** {@code score_<objective>} (at most) and {@code score_<objective>_min} (at least) of a selector. */
    private static boolean mcc$matchesScores(net.minecraft.server.level.ServerPlayer player, java.util.Map scores) {
        if (scores == null || scores.isEmpty()) return true;
        var scoreboard = player.getScoreboard();
        for (Object o : scores.entrySet()) {
            var e = (java.util.Map.Entry<?, ?>) o;
            String key = String.valueOf(e.getKey());
            boolean min = false;
            if (key.endsWith("_min") && key.length() > 4) {
                min = true;
                key = key.substring(0, key.length() - 4);
            }
            var objective = scoreboard.getObjective(key);
            if (objective == null) return false;
            var info = scoreboard.getPlayerScoreInfo(player, objective);
            int score = info == null ? 0 : info.value();
            int value = ((Number) e.getValue()).intValue();
            if (score < value && min) return false;
            if (score > value && !min) return false;
        }
        return true;
    }

    /**
     * Makes the player anew in {@code dimension} (1.7.10: after death, or when leaving the End, {@code conqueredEnd} keeps everything), at the bed they
     * have there or at its spawn, and returns the new player entity, which the connection serves from then on.
     */
    public EntityPlayerMP respawnPlayer(EntityPlayerMP player, int dimension, boolean conqueredEnd) {
        var modern = org.kylebeep.legacyconnector.v1_7_10.bridge.DimensionHooks1710.respawn(mcServer.mcc$modern(), player, dimension, conqueredEnd);
        return (EntityPlayerMP) EntityBridge.wrap(modern);
    }

    /**
     * The saved data of the player ({@code <uuid>.dat} of the world's player data folder), which is also loaded into the entity as
     * 1.7.10's login did; null when the player was never saved.
     */
    public legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound readPlayerDataFromFile(EntityPlayerMP player) {
        var handler = mcServer.worldServerForDimension(0).getSaveHandler().getSaveHandler();
        return handler == null ? null : handler.readPlayerData(player);
    }

    /** The profiles of the players that are online. */
    public com.mojang.authlib.GameProfile[] getAllProfiles() {
        return mcc$players().stream().map(p -> p.getGameProfile()).toArray(com.mojang.authlib.GameProfile[]::new);
    }

    /** Disconnects every player (the server is shutting down or a mod restarts the world). */
    public void removeAllPlayers() {
        net.minecraft.network.chat.Component reason = net.minecraft.network.chat.Component.translatable("multiplayer.disconnect.server_shutdown");
        for (var p : new ArrayList<>(mcc$players())) p.connection.disconnect(reason);
    }

    /** Sends the player the chunks around their position again (after a teleport the mod did itself). */
    public void updatePlayerPertinentChunks(EntityPlayerMP player) {
        var sp = player.mcc$serverPlayer();
        sp.serverLevel().getChunkSource().move(sp);
    }
}
