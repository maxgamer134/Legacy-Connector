package legacyconnector.v1_12_2.net.minecraft.entity.player;

import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2 server player: a view over a modern server player. */
public class EntityPlayerMP extends EntityPlayer implements legacyconnector.v1_12_2.net.minecraft.inventory.IContainerListener {
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.network.NetHandlerPlayServer connection;
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer server;
    @Deprecated
    public int currentWindowId;
    @Deprecated
    public boolean isChangingQuantityOnly;
    @Deprecated
    public boolean invulnerableDimensionChange;
    @Deprecated
    public int ping;
    private legacyconnector.v1_12_2.net.minecraft.network.NetHandlerPlayServer mcc$connection;
    /** The window id {@link #getNextWindowId} last counted to (1..100, as 1.12's), 0 before the first; a container a mod opens by hand gets it. */
    public int mcc$windowCounter;
    /** The container a mod gave a fake player, which no window hosts: it is the open one until the mod closes or replaces it. */
    legacyconnector.v1_12_2.net.minecraft.inventory.Container mcc$unhostedContainer;

    /** Closes the container only a fake player has open; false when there is none. */
    final boolean mcc$closeUnhosted() {
        var open = mcc$unhostedContainer;
        if (open == null) return false;
        mcc$unhostedContainer = null;
        open.onContainerClosed(this);
        return true;
    }

    public EntityPlayerMP(World world) {
        super(world, null);
    }

    /** 1.12's constructor of a server player (mods build fake players with it); the modern fake player is bound to the world and profile. */
    public EntityPlayerMP(legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer server,
            legacyconnector.v1_12_2.net.minecraft.world.WorldServer world, com.mojang.authlib.GameProfile profile,
            legacyconnector.v1_12_2.net.minecraft.server.management.PlayerInteractionManager manager) {
        super(world, profile);
        if (manager != null) mcc$set$interactionManager(this, manager);
        mcc$set$stepHeight(this, 1.0F);
    }

    public EntityPlayerMP(net.minecraft.server.level.ServerPlayer modern) {
        super(modern);
    }

    public void setGameType(legacyconnector.v1_12_2.net.minecraft.world.GameType type) {
        var player = mcc$serverPlayer();
        if (player != null && type != null) player.setGameMode(type.mcc$modern());
    }

    /** Tells the client the command block's data; the game's command block sends its own, a mod's tile entity its update packet. */
    @Override
    public void displayGuiCommandBlock(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityCommandBlock commandBlock) {
        if (commandBlock == null) return;
        commandBlock.setSendToClient(true);
        if (commandBlock.mcc$commandBlock() != null) {
            super.displayGuiCommandBlock(commandBlock);
            commandBlock.setSendToClient(false);
            return;
        }
        var packet = commandBlock.getUpdatePacket();
        var net = mcc$get$connection(this);
        if (packet != null && net != null) net.sendPacket(packet);
    }

    /**
     * Opens the horse's inventory window. The game's window works on the horse's own inventory and closes itself over any other, so the inventory that is
     * given only says that one is wanted. Whether the horse is tamed or ridden is the caller's question, as in 1.12.2 ({@code AbstractHorse.openGUI} asks
     * it). A mod's own horse opens 1.12's.
     */
    @Override
    public void openGuiHorseInventory(legacyconnector.v1_12_2.net.minecraft.entity.passive.AbstractHorse horse,
            legacyconnector.v1_12_2.net.minecraft.inventory.IInventory inventoryIn) {
        var p = mcc$serverPlayer();
        if (p != null && horse != null && horse.mcc$modern() instanceof net.minecraft.world.entity.animal.horse.AbstractHorse h) {
            mcc$own(org.kylebeep.legacyconnector.core.PlayerCalls.Asked.HORSE, () -> p.openHorseInventory(h, h.getInventory()));
        }
        else if (p != null && horse != null && inventoryIn != null) org.kylebeep.legacyconnector.v1_12_2.gui.HorseWindow1122.open(p, this, horse, inventoryIn);
    }

    /** The settings a client sent: language, chat, skin parts and main hand. */
    public void handleClientSettings(legacyconnector.v1_12_2.net.minecraft.network.play.client.CPacketClientSettings packetIn) {
        var p = mcc$serverPlayer();
        if (p != null && packetIn != null && packetIn.getLang() != null) p.updateOptions(packetIn.mcc$settings(p.clientInformation()));
    }

    /** The chat messages the player's client wants (its chat visibility setting). */
    public EntityPlayer.EnumChatVisibility getChatVisibility() {
        var p = mcc$serverPlayer();
        return p == null ? EntityPlayer.EnumChatVisibility.FULL : EntityPlayer.EnumChatVisibility.getEnumChatVisibility(p.getChatVisibility().getId());
    }

    /** Clock time (ms, like {@code MinecraftServer.getCurrentTimeMillis()}) of the player's last action, for the idle kick. */
    public long getLastActiveTime() {
        return mcc$get$playerLastActiveTime(this);
    }

    /** What the clock time is ahead of the timer the game measures a player's last action with. */
    private static long mcc$clockOffset() {
        return System.currentTimeMillis() - net.minecraft.Util.getMillis();
    }

    /** Phantom: {@link #getLastActiveTime}. */
    @Deprecated
    public long playerLastActiveTime;
    private long mcc$local_playerLastActiveTime = System.currentTimeMillis();

    public static long mcc$get$playerLastActiveTime(EntityPlayerMP e) {
        var m = e.mcc$serverPlayer();
        return m != null ? m.getLastActionTime() + mcc$clockOffset() : e.mcc$local_playerLastActiveTime;
    }

    public static void mcc$set$playerLastActiveTime(EntityPlayerMP e, long v) {
        var m = e.mcc$serverPlayer();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.PLAYER_MP_LAST_ACTIVE.set(m, v - mcc$clockOffset());
        else e.mcc$local_playerLastActiveTime = v;
    }

    /** Phantom: the ticks a player who just joined or respawned cannot be hurt. */
    @Deprecated
    public int respawnInvulnerabilityTicks;
    private int mcc$local_respawnInvulnerabilityTicks = 60;

    public static int mcc$get$respawnInvulnerabilityTicks(EntityPlayerMP e) {
        var m = e.mcc$serverPlayer();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.PLAYER_MP_RESPAWN_INVULNERABILITY.getInt(m) : e.mcc$local_respawnInvulnerabilityTicks;
    }

    public static void mcc$set$respawnInvulnerabilityTicks(EntityPlayerMP e, int v) {
        var m = e.mcc$serverPlayer();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.PLAYER_MP_RESPAWN_INVULNERABILITY.set(m, v);
        else e.mcc$local_respawnInvulnerabilityTicks = v;
    }

    /** Phantom: the values the scoreboard last heard of. */
    @Deprecated
    public float lastHealthScore;
    private float mcc$local_lastHealthScore = Float.MIN_VALUE;

    public static float mcc$get$lastHealthScore(EntityPlayerMP e) {
        var m = e.mcc$serverPlayer();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.PLAYER_MP_HEALTH_SCORE.getFloat(m) : e.mcc$local_lastHealthScore;
    }

    public static void mcc$set$lastHealthScore(EntityPlayerMP e, float v) {
        var m = e.mcc$serverPlayer();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.PLAYER_MP_HEALTH_SCORE.set(m, v);
        else e.mcc$local_lastHealthScore = v;
    }

    @Deprecated
    public int lastFoodScore;
    private int mcc$local_lastFoodScore = Integer.MIN_VALUE;

    public static int mcc$get$lastFoodScore(EntityPlayerMP e) {
        var m = e.mcc$serverPlayer();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.PLAYER_MP_FOOD_SCORE.getInt(m) : e.mcc$local_lastFoodScore;
    }

    public static void mcc$set$lastFoodScore(EntityPlayerMP e, int v) {
        var m = e.mcc$serverPlayer();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.PLAYER_MP_FOOD_SCORE.set(m, v);
        else e.mcc$local_lastFoodScore = v;
    }

    @Deprecated
    public int lastAirScore;
    private int mcc$local_lastAirScore = Integer.MIN_VALUE;

    public static int mcc$get$lastAirScore(EntityPlayerMP e) {
        var m = e.mcc$serverPlayer();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.PLAYER_MP_AIR_SCORE.getInt(m) : e.mcc$local_lastAirScore;
    }

    public static void mcc$set$lastAirScore(EntityPlayerMP e, int v) {
        var m = e.mcc$serverPlayer();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.PLAYER_MP_AIR_SCORE.set(m, v);
        else e.mcc$local_lastAirScore = v;
    }

    @Deprecated
    public int lastArmorScore;
    private int mcc$local_lastArmorScore = Integer.MIN_VALUE;

    public static int mcc$get$lastArmorScore(EntityPlayerMP e) {
        var m = e.mcc$serverPlayer();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.PLAYER_MP_ARMOR_SCORE.getInt(m) : e.mcc$local_lastArmorScore;
    }

    public static void mcc$set$lastArmorScore(EntityPlayerMP e, int v) {
        var m = e.mcc$serverPlayer();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.PLAYER_MP_ARMOR_SCORE.set(m, v);
        else e.mcc$local_lastArmorScore = v;
    }

    @Deprecated
    public int lastLevelScore;
    private int mcc$local_lastLevelScore = Integer.MIN_VALUE;

    public static int mcc$get$lastLevelScore(EntityPlayerMP e) {
        var m = e.mcc$serverPlayer();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.PLAYER_MP_LEVEL_SCORE.getInt(m) : e.mcc$local_lastLevelScore;
    }

    public static void mcc$set$lastLevelScore(EntityPlayerMP e, int v) {
        var m = e.mcc$serverPlayer();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.PLAYER_MP_LEVEL_SCORE.set(m, v);
        else e.mcc$local_lastLevelScore = v;
    }

    @Deprecated
    public int lastExperienceScore;
    private int mcc$local_lastExperienceScore = Integer.MIN_VALUE;

    public static int mcc$get$lastExperienceScore(EntityPlayerMP e) {
        var m = e.mcc$serverPlayer();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.PLAYER_MP_EXPERIENCE_SCORE.getInt(m) : e.mcc$local_lastExperienceScore;
    }

    public static void mcc$set$lastExperienceScore(EntityPlayerMP e, int v) {
        var m = e.mcc$serverPlayer();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.PLAYER_MP_EXPERIENCE_SCORE.set(m, v);
        else e.mcc$local_lastExperienceScore = v;
    }

    /** Phantom: the tick the levitation effect began. */
    @Deprecated
    public int levitatingSince;
    private int mcc$local_levitatingSince;

    public static int mcc$get$levitatingSince(EntityPlayerMP e) {
        var m = e.mcc$serverPlayer();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.PLAYER_MP_LEVITATING_SINCE.getInt(m) : e.mcc$local_levitatingSince;
    }

    public static void mcc$set$levitatingSince(EntityPlayerMP e, int v) {
        var m = e.mcc$serverPlayer();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.PLAYER_MP_LEVITATING_SINCE.set(m, v);
        else e.mcc$local_levitatingSince = v;
    }

    /** 1.12 tells the client an entity started being tracked; the game's own tracker does that, so there is nothing to do. */
    public void addEntity(legacyconnector.v1_12_2.net.minecraft.entity.Entity entityIn) {
    }

    /** 1.12 tells the client an entity stopped being tracked; the game's own tracker does that. */
    public void removeEntity(legacyconnector.v1_12_2.net.minecraft.entity.Entity entityIn) {
    }

    /** Ends the invulnerability a dimension change gives. */
    public void clearInvulnerableDimensionChange() {
        mcc$set$invulnerableDimensionChange(this, false);
    }

    /** The server's fall bookkeeping for a move the client reported (landing hands the fall to the block below). */
    public void handleFalling(double y, boolean onGroundIn) {
        legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos below = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(mcc$x(), mcc$y() - 0.20000000298023224D, mcc$z());
        legacyconnector.v1_12_2.net.minecraft.world.World world = mcc$world();
        legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state = world == null ? null : world.getBlockState(below);
        if (state != null && state.getBlock().isAir(state, world, below)) {
            // a fence, wall or fence gate reaches half a block into the air above it
            legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState under = world.getBlockState(below.down());
            var block = under.getBlock();
            if (block instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockFence || block instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockWall
                    || block instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockFenceGate) {
                below = below.down();
                state = under;
            }
        }
        updateFallState(y, onGroundIn, state, below);
    }

    @Override
    public void mcc$left() {
        super.mcc$left();
        mcc$connection = null; // both are made again when asked for, without the player who left
        mcc$interactionManager = null;
    }

    public net.minecraft.server.level.ServerPlayer mcc$serverPlayer() {
        return (net.minecraft.server.level.ServerPlayer) mcc$entity;
    }

    /** Null for a player without a client until a mod makes a handler for it, as in 1.12.2: mods tell fake players by it. */
    public static legacyconnector.v1_12_2.net.minecraft.network.NetHandlerPlayServer mcc$get$connection(EntityPlayerMP p) {
        if (p.mcc$connection == null && !p.mcc$noClient()) p.mcc$connection = new legacyconnector.v1_12_2.net.minecraft.network.NetHandlerPlayServer(p);
        return p.mcc$connection;
    }

    private boolean mcc$noClient() {
        return mcc$entity instanceof net.neoforged.neoforge.common.util.FakePlayer;
    }

    /** The handler a mod gave to a player without a client: nobody else hears what the game would send. */
    public legacyconnector.v1_12_2.net.minecraft.network.NetHandlerPlayServer mcc$ownHandler() {
        return mcc$noClient() ? mcc$connection : null;
    }

    public static legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer mcc$get$server(EntityPlayerMP p) {
        return legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer.mcc$instance();
    }

    public static int mcc$get$currentWindowId(EntityPlayerMP p) {
        var player = p.mcc$serverPlayer();
        if (player == null) return 0;
        return p.mcc$windowCounter > 0 ? p.mcc$windowCounter : player.containerMenu.containerId;
    }

    public static boolean mcc$get$invulnerableDimensionChange(EntityPlayerMP p) {
        var player = p.mcc$serverPlayer();
        return player != null && player.isChangingDimension();
    }

    /** 1.12's meaning: movement checks and fall damage leave a player alone while it is set (a mod's own teleports set it). */
    public static void mcc$set$invulnerableDimensionChange(EntityPlayerMP p, boolean v) {
        if (p.mcc$serverPlayer() instanceof org.kylebeep.legacyconnector.mixin.ServerPlayerDimensionChangeAccess a) a.legacyconnector$setChangingDimension(v);
    }

    public static int mcc$get$ping(EntityPlayerMP p) {
        var player = p.mcc$serverPlayer();
        return player == null || player.connection == null ? 0 : player.connection.latency();
    }

    /** Whether a command is one 1.12.2 let every player use, operator or not. */
    public static boolean mcc$everyonesCommand(String command, boolean dedicated) {
        return "tell".equals(command) || "help".equals(command) || "me".equals(command) || "trigger".equals(command) || "seed".equals(command) && !dedicated;
    }

    /** Operators of the needed level may use a command (single player's host and cheats-enabled worlds included), and everyone a few by name. */
    @Override
    public boolean canUseCommand(int permLevel, String commandName) {
        var player = mcc$serverPlayer();
        if (player == null) return false;
        var server = player.getServer();
        return mcc$everyonesCommand(commandName, server != null && server.isDedicatedServer()) || player.hasPermissions(permLevel);
    }

    @Override
    public void sendMessage(legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent component) {
        var player = mcc$serverPlayer();
        if (player != null && component != null) player.sendSystemMessage(component.mcc$modern());
    }

    @Override
    public boolean isSpectator() {
        try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(mcc$serverPlayer(), org.kylebeep.legacyconnector.core.swap.SwapSlot.SPECTATOR)) {
            return mcc$serverPlayer().isSpectator();
        }
    }

    @Override
    public boolean isCreative() {
        return mcc$serverPlayer().isCreative();
    }

    public String getPlayerIP() {
        return mcc$serverPlayer().getIpAddress();
    }

    public boolean hasDisconnected() {
        return mcc$serverPlayer().hasDisconnected();
    }

    public void closeContainer() {
        if (!mcc$closeUnhosted()) mcc$serverPlayer().doCloseContainer();
    }

    public void getNextWindowId() {
        // the modern player numbers its containers when it opens them; a container the mod opens by hand ({@code openContainer = ...}) uses this count
        mcc$windowCounter = mcc$windowCounter % 100 + 1;
    }

    public void updateHeldItem() {
        var player = mcc$serverPlayer();
        player.containerMenu.broadcastChanges();
    }

    public void setPlayerHealthUpdated() {
        mcc$serverPlayer().resetSentInfo();
    }

    public void mountEntityAndWakeUp() {
        var player = mcc$serverPlayer();
        player.ejectPassengers();
        if (player.isSleeping()) player.stopSleepInBed(true, false);
    }

    @Override
    public void setPositionAndUpdate(double x, double y, double z) {
        var player = mcc$serverPlayer();
        player.connection.teleport(x, y, z, player.getYRot(), player.getXRot());
    }

    public int getPing() {
        return mcc$get$ping(this);
    }

    // the player as a listener of the container it has open (progress bars, forced slot updates)

    @Override
    public void sendAllContents(legacyconnector.v1_12_2.net.minecraft.inventory.Container container,
            legacyconnector.v1_12_2.net.minecraft.util.NonNullList<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> items) {
        var own = mcc$ownHandler();
        if (own != null) {
            own.sendPacket(new legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketWindowItems(container.windowId, items));
            own.sendPacket(new legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketSetSlot(-1, -1, EntityPlayer.mcc$get$inventory(this).getItemStack()));
            return;
        }
        org.kylebeep.legacyconnector.v1_12_2.bridge.GuiBridge1122.sendAllContents(mcc$serverPlayer(), container);
    }

    @Override
    public void sendSlotContents(legacyconnector.v1_12_2.net.minecraft.inventory.Container container, int slot,
            legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        org.kylebeep.legacyconnector.v1_12_2.bridge.GuiBridge1122.sendSlotContents(mcc$serverPlayer(), container, slot, stack);
    }

    @Override
    public void sendWindowProperty(legacyconnector.v1_12_2.net.minecraft.inventory.Container container, int id, int value) {
        org.kylebeep.legacyconnector.v1_12_2.bridge.GuiBridge1122.sendWindowProperty(mcc$serverPlayer(), container, id, value);
    }

    @Override
    public void sendAllWindowProperties(legacyconnector.v1_12_2.net.minecraft.inventory.Container container,
            legacyconnector.v1_12_2.net.minecraft.inventory.IInventory inventory) {
        for (int i = 0; i < inventory.getFieldCount(); ++i) sendWindowProperty(container, i, inventory.getField(i));
    }

    /** A handler a mod built for this player (fake players get theirs from the handler's constructor). */
    public static void mcc$set$connection(EntityPlayerMP p, legacyconnector.v1_12_2.net.minecraft.network.NetHandlerPlayServer handler) {
        p.mcc$connection = handler;
    }


    /** The player's advancements (area F; a view over the modern player's). */
    public legacyconnector.v1_12_2.net.minecraft.advancements.PlayerAdvancements getAdvancements() {
        return new legacyconnector.v1_12_2.net.minecraft.advancements.PlayerAdvancements(this);
    }

    /** Phantom field (area F): accesses are redirected to {@code mcc$get$interactionManager}, a view over the modern game mode. */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.server.management.PlayerInteractionManager interactionManager;
    private legacyconnector.v1_12_2.net.minecraft.server.management.PlayerInteractionManager mcc$interactionManager;

    public static legacyconnector.v1_12_2.net.minecraft.server.management.PlayerInteractionManager mcc$get$interactionManager(EntityPlayerMP p) {
        if (p.mcc$interactionManager == null) p.mcc$interactionManager = new legacyconnector.v1_12_2.net.minecraft.server.management.PlayerInteractionManager(p);
        return p.mcc$interactionManager;
    }

    public static void mcc$set$interactionManager(EntityPlayerMP p, legacyconnector.v1_12_2.net.minecraft.server.management.PlayerInteractionManager manager) {
        if (manager != null) manager.player = p;
        p.mcc$interactionManager = manager;
    }

    public static legacyconnector.v1_12_2.net.minecraft.entity.Entity mcc$get$spectatingEntity(EntityPlayerMP p) {
        return p.getSpectatingEntity();
    }

    /** The field alone, as in 1.12.2: {@link #setSpectatingEntity} also tells the client and moves the player to what it looks through. */
    public static void mcc$set$spectatingEntity(EntityPlayerMP p, legacyconnector.v1_12_2.net.minecraft.entity.Entity v) {
        p.mcc$serverPlayer().camera = v == null ? null : v.mcc$entity;
    }

    public static String mcc$get$language(EntityPlayerMP p) {
        var sp = p.mcc$serverPlayer();
        return sp == null ? "en_us" : sp.clientInformation().language();
    }

    public static void mcc$set$language(EntityPlayerMP p, String v) {
        // reported by the client
    }

    public legacyconnector.v1_12_2.net.minecraft.world.WorldServer getServerWorld() {
        return (legacyconnector.v1_12_2.net.minecraft.world.WorldServer) org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(mcc$serverPlayer().serverLevel());
    }

    /** Resends the whole container (slots, carried stack and properties) to the client. */
    public void sendContainerToPlayer(legacyconnector.v1_12_2.net.minecraft.inventory.Container container) {
        if (container != null && mcc$ownHandler() != null) {
            sendAllContents(container, container.getInventory());
            return;
        }
        var menu = org.kylebeep.legacyconnector.v1_12_2.entity.MenuView1122.modern(container);
        if (menu != null) menu.sendAllDataToRemote();
        else if (container != null) mcc$serverPlayer().containerMenu.sendAllDataToRemote();
    }

    public legacyconnector.v1_12_2.net.minecraft.entity.Entity getSpectatingEntity() {
        var camera = mcc$serverPlayer().getCamera();
        return org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(camera);
    }

    public void setSpectatingEntity(legacyconnector.v1_12_2.net.minecraft.entity.Entity entity) {
        mcc$serverPlayer().setCamera(entity == null ? null : entity.mcc$entity);
    }

    /** Whether the player is mid dimension change (takes no damage from it). */
    public boolean isInvulnerableDimensionChange() {
        return mcc$get$invulnerableDimensionChange(this);
    }

    /** Ends elytra flight. */
    public void clearElytraFlying() {
        var p = mcc$player();
        if (p != null && p.isFallFlying()) p.stopFallFlying();
    }

    /** Starts elytra flight (the player glides until they land). */
    public void setElytraFlying() {
        var p = mcc$player();
        if (p != null && !p.isFallFlying()) p.startFallFlying();
    }

    public void markPlayerActive() {
        mcc$serverPlayer().resetLastActionTime();
    }

    /** Forge: moves the player to another dimension; the teleporter places it (or the same position when it is a vanilla teleporter). */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.entity.Entity changeDimension(int dimension,
            legacyconnector.v1_12_2.net.minecraftforge.common.util.ITeleporter teleporter) {
        return super.changeDimension(dimension, teleporter);
    }

    /** The player's recipe book (the modern server book: unlocking there also tells the client). */
    public legacyconnector.v1_12_2.net.minecraft.stats.RecipeBookServer getRecipeBook() {
        var sp = mcc$serverPlayer();
        return sp == null ? new legacyconnector.v1_12_2.net.minecraft.stats.RecipeBookServer()
                : legacyconnector.v1_12_2.net.minecraft.stats.RecipeBookServer.mcc$of(sp.getRecipeBook());
    }

    /** The player's statistics. */
    public legacyconnector.v1_12_2.net.minecraft.stats.StatisticsManagerServer getStatFile() {
        var sp = mcc$serverPlayer();
        if (sp == null) return null;
        var stats = legacyconnector.v1_12_2.net.minecraft.stats.StatisticsManagerServer.mcc$of(sp.getStats());
        if (stats != null) stats.mcc$owner(sp);
        return stats;
    }

    /** The values last sent to the client (1.12's change detection of the player list); -99999999 forces the first send. */
    public float lastHealth = -1.0E8F;
    public int lastFoodLevel = -99999999;
    public int lastExperience = -99999999;
    public double managedPosX;
    public double managedPosZ;

    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer mcServer;
    @Deprecated
    public boolean queuedEndExit;
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.stats.RecipeBookServer recipeBook;

    public static legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer mcc$get$mcServer(EntityPlayerMP p) {
        return mcc$get$server(p);
    }

    public static void mcc$set$mcServer(EntityPlayerMP p, legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer v) {
        // the one server of the game
    }

    /** Whether the player left the End by its exit portal and has the credits (and the dimension change) pending. */
    public static boolean mcc$get$queuedEndExit(EntityPlayerMP p) {
        var sp = p.mcc$serverPlayer();
        return sp != null && sp.wonGame;
    }

    public static void mcc$set$queuedEndExit(EntityPlayerMP p, boolean v) {
        var sp = p.mcc$serverPlayer();
        if (sp != null) sp.wonGame = v;
    }

    public static legacyconnector.v1_12_2.net.minecraft.stats.RecipeBookServer mcc$get$recipeBook(EntityPlayerMP p) {
        return p.getRecipeBook();
    }

    public static void mcc$set$recipeBook(EntityPlayerMP p, legacyconnector.v1_12_2.net.minecraft.stats.RecipeBookServer v) {
        // the recipe book belongs to the modern player
    }

    /** Takes over everything of the player this one replaces (a respawn or a return from the End); the inventory only when it is the same life. */
    public void copyFrom(EntityPlayerMP old, boolean keepEverything) {
        var sp = mcc$serverPlayer();
        if (sp != null && old != null && old.mcc$serverPlayer() != null && sp != old.mcc$serverPlayer()) {
            try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(sp, org.kylebeep.legacyconnector.core.swap.SwapSlot.CLONE)) {
                sp.restoreFrom(old.mcc$serverPlayer(), keepEverything);
            }
        }
    }

    /** Where the player entered the Nether (the portal link of the way back), or null. */
    public legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d getEnteredNetherPosition() {
        var sp = mcc$serverPlayer();
        net.minecraft.world.phys.Vec3 v = null;
        try {
            if (sp != null) v = net.neoforged.fml.util.ObfuscationReflectionHelper.getPrivateValue(net.minecraft.server.level.ServerPlayer.class, sp, "enteredNetherPosition");
        } catch (RuntimeException e) {
            v = null;
        }
        return v == null ? null : new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d(v.x, v.y, v.z);
    }

    /** The name shown in the player list (text styles are not carried back from the modern component). */
    public legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent getTabListDisplayName() {
        var sp = mcc$serverPlayer();
        var name = sp == null ? null : sp.getTabListDisplayName();
        return name == null ? null : new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString(name.getString());
    }

    /** Asks the client to download and use a resource pack. */
    public void loadResourcePack(String url, String hash) {
        var sp = mcc$serverPlayer();
        if (sp == null || sp.connection == null || url == null) return;
        sp.connection.send(new net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket(
                java.util.UUID.nameUUIDFromBytes(url.getBytes(java.nio.charset.StandardCharsets.UTF_8)), url, hash == null ? "" : hash, false,
                java.util.Optional.empty()));
    }

    /** The player's whole tick, which its connection ran in 1.12 (sleep, food, effects, the health and experience sent): a mod runs it for a player it made. */
    public void onUpdateEntity() {
        var sp = mcc$serverPlayer();
        if (sp != null) sp.doTick();
    }

    /** Sets the movement the player's client asked for (strafe, forward, jump, sneak). */
    public void setEntityActionState(float strafe, float forward, boolean jumping, boolean sneaking) {
        var sp = mcc$serverPlayer();
        if (sp != null) sp.setPlayerInput(strafe, forward, jumping, sneaking);
    }

    /** Makes the player a listener of the open container (the own inventory when nothing else is open). */
    public void addSelfToInternalCraftingInventory() {
        var sp = mcc$serverPlayer();
        if (sp != null) sp.initMenu(sp.containerMenu);
    }

    private static final org.kylebeep.legacyconnector.v1_12_2.entity.ModernField1122 mcc$SEEN_CREDITS =
            new org.kylebeep.legacyconnector.v1_12_2.entity.ModernField1122(net.minecraft.server.level.ServerPlayer.class, "seenCredits");

    /**
     * The server player's own keys beside those of every player; the layer's own save leaves them to the modern player. {@code RootVehicle}, which only
     * the login read, is not among them.
     */
    @Override
    public void writeEntityToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        var sp = mcc$serverPlayer();
        if (sp == null || mcc$ownTag(tag)) return;
        tag.setInteger("playerGameType", sp.gameMode.getGameModeForPlayer().getId());
        tag.setBoolean("seenCredits", mcc$SEEN_CREDITS.getBoolean(sp));
        var entered = getEnteredNetherPosition();
        if (entered != null) {
            var at = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
            at.setDouble("x", entered.x);
            at.setDouble("y", entered.y);
            at.setDouble("z", entered.z);
            tag.setTag("enteredNetherPosition", at);
        }
        var book = getRecipeBook();
        if (book != null) tag.setTag("recipeBook", book.write());
    }

    @Override
    public void readEntityFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        var sp = mcc$serverPlayer();
        if (sp == null || mcc$ownTag(tag)) return; // the layer's own load applies the game mode itself
        org.kylebeep.legacyconnector.core.LegacyPlayerGameType.apply(sp, tag.mcc$modern());
        if (tag.hasKey("enteredNetherPosition", 10)) {
            var at = tag.getCompoundTag("enteredNetherPosition");
            net.neoforged.fml.util.ObfuscationReflectionHelper.setPrivateValue(net.minecraft.server.level.ServerPlayer.class, sp,
                    new net.minecraft.world.phys.Vec3(at.getDouble("x"), at.getDouble("y"), at.getDouble("z")), "enteredNetherPosition");
        }
        mcc$SEEN_CREDITS.setBoolean(sp, tag.getBoolean("seenCredits"));
        var book = getRecipeBook();
        if (book != null && tag.hasKey("recipeBook", 10)) book.read(tag.getCompoundTag("recipeBook"));
    }
}
