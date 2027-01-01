package legacyconnector.v1_7_10.net.minecraft.entity.player;

import legacyconnector.v1_7_10.net.minecraft.server.MinecraftServer;
import legacyconnector.v1_7_10.net.minecraft.util.IChatComponent;
import legacyconnector.v1_7_10.net.minecraft.world.WorldServer;
import net.minecraft.server.level.ServerPlayer;

public class EntityPlayerMP extends EntityPlayer implements legacyconnector.v1_7_10.net.minecraft.inventory.ICrafting,
        legacyconnector.v1_7_10.api.player.server.IServerPlayerAPI {
    /** The chat setting the player's client reported (full, commands only, hidden). */
    public EntityPlayer.EnumChatVisibility func_147096_v() {
        var info = mcc$serverPlayer().clientInformation();
        return EntityPlayer.EnumChatVisibility.mcc$of(info == null ? null : info.chatVisibility());
    }

    /** Resets the idle timer. */
    public void markPlayerActive() {
        var player = mcc$serverPlayer();
        if (player != null) player.resetLastActionTime();
    }

    public MinecraftServer mcServer;
    /** Phantom: the player's latency in milliseconds ({@link #mcc$get$ping}). */
    @Deprecated
    public int ping;
    private legacyconnector.v1_7_10.net.minecraft.server.management.ItemInWorldManager mcc$manager;

    /** Phantom: the block interaction manager (redirected to {@code mcc$get$theItemInWorldManager}). */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.server.management.ItemInWorldManager theItemInWorldManager;

    public static legacyconnector.v1_7_10.net.minecraft.server.management.ItemInWorldManager mcc$get$theItemInWorldManager(EntityPlayerMP p) {
        if (p.mcc$manager == null && p.mcc$entity == null) { // its world was left
            p.mcc$manager = new legacyconnector.v1_7_10.net.minecraft.server.management.ItemInWorldManager(mcc$get$worldObj(p));
        }
        if (p.mcc$manager == null) {
            p.mcc$manager = new legacyconnector.v1_7_10.net.minecraft.server.management.ItemInWorldManager(
                    legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(p.mcc$serverPlayer().serverLevel()), p.mcc$serverPlayer());
        }
        return p.mcc$manager;
    }

    private legacyconnector.v1_7_10.net.minecraft.stats.StatisticsFile mcc$stats;

    /** The player's statistics and achievements (its achievements are the player's own, see {@code addStat}). */
    public legacyconnector.v1_7_10.net.minecraft.stats.StatisticsFile getStatFile() {
        if (mcc$stats == null) mcc$stats = new legacyconnector.v1_7_10.net.minecraft.stats.StatisticsFile(mcc$serverPlayer().getUUID());
        return mcc$stats;
    }

    public EntityPlayerMP(ServerPlayer modern) {
        super(modern);
        this.mcServer = MinecraftServer.mcc$wrap(modern.server);
    }

    /**
     * A server player no client is connected to, as mods built with {@code new EntityPlayerMP(server, world, profile,
     * new ItemInWorldManager(world))} (Thaumcraft reading offline research): one of its own each time, which can be hurt and die.
     */
    public EntityPlayerMP(MinecraftServer server, WorldServer world, com.mojang.authlib.GameProfile profile,
            legacyconnector.v1_7_10.net.minecraft.server.management.ItemInWorldManager manager) {
        this(mcc$boundOrFake(world, profile));
        if (manager != null) {
            mcc$manager = manager;
            legacyconnector.v1_7_10.net.minecraft.server.management.ItemInWorldManager.mcc$set$thisPlayerMP(manager, this);
        }
        mcc$madeByMod();
    }

    /** The server player a coremod's class swap is constructing this class as a view of, else a new player of the profile. */
    private static ServerPlayer mcc$boundOrFake(WorldServer world, com.mojang.authlib.GameProfile profile) {
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.takeViewBinding() instanceof ServerPlayer bound) return bound;
        return org.kylebeep.legacyconnector.core.LegacyFakePlayers.own((net.minecraft.server.level.ServerLevel) world.mcc$fullLevel(), profile);
    }

    /** 1.6.4 shape {@code new EntityPlayerMP(server, world, name, manager)}: an offline profile of that name. */
    public EntityPlayerMP(MinecraftServer server, legacyconnector.v1_7_10.net.minecraft.world.World world, String name,
            legacyconnector.v1_7_10.net.minecraft.server.management.ItemInWorldManager manager) {
        this(server, (WorldServer) world, org.kylebeep.legacyconnector.core.PlayerNames.offline(name), manager);
    }

    /** {@code (MinecraftServer, WorldServer, GameProfile, ItemInWorldManager)}: the server, the player's world, profile and interaction manager. */
    @Override
    protected Object[] mcc$legacyConstructorArgs() {
        return new Object[] {mcServer, mcc$get$worldObj(this), getGameProfile(), mcc$get$theItemInWorldManager(this)};
    }

    /** 1.6.4 and older: {@code (MinecraftServer, World, String name, ItemInWorldManager)} (Player API 1.6.4 creates its server player state there). */
    @Override
    protected Object[] mcc$legacyConstructorArgs(String desc) {
        Object[] args = mcc$legacyConstructorArgs();
        // 1.7.10's constructor takes a GameProfile there and no String at all
        if (desc != null && desc.contains("Ljava/lang/String;")) args[2] = getGameProfile().getName();
        return args;
    }

    /** 1.62 above posY, the feet here. With the client's 0.12 a mod's {@code eyeHeight -= x} on the server lifted the eye by 1.5 blocks. */
    @Override
    public float getDefaultEyeHeight() {
        return 1.62F;
    }

    @Override
    public void mcc$left() {
        super.mcc$left();
        mcServer = MinecraftServer.mcc$stopped();
        mcc$netHandler = null; // both are made again when asked for, without the player who left
        mcc$manager = null;
    }

    @Override
    protected void mcc$entered(net.minecraft.world.entity.Entity modern) {
        super.mcc$entered(modern);
        mcServer = MinecraftServer.mcc$wrap(((ServerPlayer) modern).server);
    }

    public ServerPlayer mcc$serverPlayer() {
        return (ServerPlayer) mcc$entity;
    }

    @Override
    public void addChatMessage(IChatComponent message) {
        mcc$serverPlayer().sendSystemMessage(message.mcc$toModern());
    }

    /** Whether a command is one 1.7.10 let every player use, operator or not. */
    public static boolean mcc$everyonesCommand(String command, boolean dedicated) {
        return "tell".equals(command) || "help".equals(command) || "me".equals(command) || "seed".equals(command) && !dedicated;
    }

    @Override
    public boolean canCommandSenderUseCommand(int level, String command) {
        var server = mcc$serverPlayer().getServer();
        return mcc$everyonesCommand(command, server != null && server.isDedicatedServer()) || super.canCommandSenderUseCommand(level, command);
    }

    public WorldServer getServerForPlayer() {
        return (WorldServer) WorldServer.mcc$wrap(mcc$serverPlayer().serverLevel());
    }

    public String getPlayerIP() {
        return mcc$serverPlayer().getIpAddress();
    }

    /** Has health, food and experience sent again. */
    public void setPlayerHealthUpdated() {
        mcc$serverPlayer().resetSentInfo();
    }

    public void mountEntityAndWakeUp() {
        mcc$serverPlayer().stopSleeping();
    }

    public void closeContainer() {
        mcc$serverPlayer().closeContainer();
    }

    public void sendContainerToPlayer(Object container) {
        sendContainerToPlayer(container instanceof legacyconnector.v1_7_10.net.minecraft.inventory.Container c ? c : null);
    }

    // ICrafting: mods cast the entries of Container.crafters to EntityPlayerMP, so the player is its own container listener.
    /**
     * Sends the open container's contents and the stack on the cursor again, with the given stacks where they are not what the slots hold. A
     * container that is only being opened is not the player's yet: its menu sends everything itself.
     */
    @Override
    public void sendContainerAndContentsToPlayer(legacyconnector.v1_7_10.net.minecraft.inventory.Container container, java.util.List items) {
        if (container == null || !(mcc$entity instanceof ServerPlayer sp) || sp.connection == null) return;
        if (!(container.mcc$menu instanceof net.minecraft.world.inventory.AbstractContainerMenu menu) || sp.containerMenu != menu) return;
        menu.sendAllDataToRemote();
        if (items == null) return;
        for (int i = 0; i < items.size(); i++) sendSlotContents(container, i, (legacyconnector.v1_7_10.net.minecraft.item.ItemStack) items.get(i));
    }

    /** A slot shown with something other than what it holds (the menu itself sends what the slots hold). */
    @Override
    public void sendSlotContents(legacyconnector.v1_7_10.net.minecraft.inventory.Container container, int slot, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
        if (container == null || !(mcc$entity instanceof ServerPlayer sp) || sp.connection == null) return;
        if (slot < 0 || slot >= container.inventorySlots.size()) return;
        if (legacyconnector.v1_7_10.net.minecraft.item.ItemStack.areItemStacksEqual(stack, ((legacyconnector.v1_7_10.net.minecraft.inventory.Slot) container.inventorySlots.get(slot)).getStack())) return;
        if (!(container.mcc$menu instanceof net.minecraft.world.inventory.AbstractContainerMenu menu) || sp.containerMenu != menu) return;
        sp.connection.send(new net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket(menu.containerId, menu.incrementStateId(), slot,
                org.kylebeep.legacyconnector.v1_7_10.gui.LegacySlot.forSync(stack)));
    }

    @Override
    public void sendProgressBarUpdate(legacyconnector.v1_7_10.net.minecraft.inventory.Container container, int id, int value) {
        if (mcc$entity() instanceof net.minecraft.server.level.ServerPlayer sp) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.GuiBridge.sendProgressBar(sp, container.windowId, id, value);
        }
    }

    /**
     * Sends every slot of the container again: mods call it when the client predicted something the server refused (an item that seems used up, a
     * block placed for a moment), which a send of the changes alone does not put right, as nothing changed on the server.
     */
    public void sendContainerToPlayer(legacyconnector.v1_7_10.net.minecraft.inventory.Container container) {
        ServerPlayer player = mcc$serverPlayer();
        if (container != null && container.mcc$menu instanceof net.minecraft.world.inventory.AbstractContainerMenu menu && menu == player.containerMenu) menu.sendAllDataToRemote();
        else player.containerMenu.sendAllDataToRemote();
    }

    public void updateHeldItem() {
        mcc$serverPlayer().containerMenu.broadcastChanges();
    }

    public java.util.List loadedChunks = new java.util.ArrayList();

    /**
     * The window id of the container opened last (1-100). 1.7.10 mods that open containers themselves (IndustrialCraft 2's
     * {@code Platform.launchGui}, Forestry, EnderIO) bump it by hand or through {@link #getNextWindowId}, tell the client the number
     * and put it on {@code openContainer.windowId}.
     */
    public int currentWindowId;

    public void getNextWindowId() {
        currentWindowId = currentWindowId % 100 + 1;
    }

    private legacyconnector.v1_7_10.net.minecraft.network.NetHandlerPlayServer mcc$netHandler;

    /**
     * The player's connection handler, made on first use (nothing declared it, so it read as null: every mod sending a packet
     * through {@code player.playerNetServerHandler} failed, the CodeChicken mods' and EnderIO's login packets among them).
     * A player without a client has none until a mod makes one for it, as in 1.7.10: mods tell fake players by it.
     */
    public static legacyconnector.v1_7_10.net.minecraft.network.NetHandlerPlayServer mcc$get$playerNetServerHandler(EntityPlayerMP p) {
        if (p.mcc$netHandler == null && !(p.mcc$entity instanceof net.neoforged.neoforge.common.util.FakePlayer)) p.mcc$netHandler = new legacyconnector.v1_7_10.net.minecraft.network.NetHandlerPlayServer(p);
        return p.mcc$netHandler;
    }

    public static void mcc$set$playerNetServerHandler(EntityPlayerMP p, legacyconnector.v1_7_10.net.minecraft.network.NetHandlerPlayServer handler) {
        p.mcc$netHandler = handler;
        // a mod's handler subclass that overrides a packet method gets the host's packets (HandlerOverrides164, HandlerOverrides1710)
        org.kylebeep.legacyconnector.v1_6_4.bridge.HandlerOverrides164.track(p.mcc$serverPlayer(), handler);
    }

    /**
     * A respawn made a new player for the same connection: 1.7.10's {@code respawnPlayer} gave it the old player's handler (whatever mods and coremods
     * kept on the handler stays), now pointing at the new player.
     */
    public static void mcc$keepHandler(EntityPlayerMP before, EntityPlayerMP now) {
        if (before == null || now == null || before == now || before.mcc$netHandler == null) return;
        before.mcc$netHandler.playerEntity = now;
        now.mcc$netHandler = before.mcc$netHandler;
        org.kylebeep.legacyconnector.v1_6_4.bridge.HandlerOverrides164.track(now.mcc$serverPlayer(), now.mcc$netHandler);
    }

    /** Whether the player respawns at their spawn point even without a bed or anchor there (the point was set by a command). */
    public boolean isSpawnForced(int dimension) {
        return super.isSpawnForced(dimension);
    }

    /** The per-tick update of the player (the host's: containers, health, experience and chunk data are sent). */
    public void onUpdateEntity() {
        mcc$serverPlayer().doTick();
    }

    /** Counts the distance moved into the walking, swimming, climbing and flying statistics. */
    public void addMovementStat(double dx, double dy, double dz) {
        try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(mcc$serverPlayer(), org.kylebeep.legacyconnector.core.swap.SwapSlot.MOVEMENT_STAT)) {
            mcc$serverPlayer().checkMovementStatistics(dx, dy, dz);
        }
    }

    /** The time (milliseconds, game clock) of the player's last action, which the idle kick counts from. */
    public long getLastActiveTime() {
        return mcc$serverPlayer().getLastActionTime();
    }

    /** The server player's own key beside those of every player; the layer's own save leaves it to the modern player, its load applies it itself. */
    @Override
    public void writeEntityToNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$ownTag(tag) || !(mcc$entity instanceof ServerPlayer sp)) return;
        tag.setInteger("playerGameType", sp.gameMode.getGameModeForPlayer().getId());
    }

    @Override
    public void readEntityFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$ownTag(tag)) return;
        org.kylebeep.legacyconnector.core.LegacyPlayerGameType.apply(mcc$entity, tag.mcc$modern());
    }

    /** The player listens to the container it has open (a mod that opens a container of its own by hand calls it; the game's menu host may have done it). */
    public void addSelfToInternalCraftingInventory() {
        var open = mcc$get$openContainer(this);
        if (open != null && !open.mcc$hasCrafter(this)) open.addCraftingToCrafters(this);
    }

    public static int mcc$get$ping(EntityPlayerMP e) {
        var m = e.mcc$serverPlayer();
        return m == null || m.connection == null ? 0 : m.connection.latency();
    }

    /** Phantom: whether the player left the End through its portal and sees the credits. */
    @Deprecated
    public boolean playerConqueredTheEnd;

    public static boolean mcc$get$playerConqueredTheEnd(EntityPlayerMP e) {
        var m = e.mcc$serverPlayer();
        return m != null && m.wonGame;
    }

    public static void mcc$set$playerConqueredTheEnd(EntityPlayerMP e, boolean v) {
        var m = e.mcc$serverPlayer();
        if (m != null) m.wonGame = v;
    }

    /** Phantom: the ticks nothing hurts the player after joining. */
    @Deprecated
    public int field_147101_bU;

    public static int mcc$get$field_147101_bU(EntityPlayerMP e) {
        var m = e.mcc$serverPlayer();
        return m == null ? 0 : org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.PLAYER_MP_RESPAWN_INVULNERABILITY.getInt(m);
    }

    public static void mcc$set$field_147101_bU(EntityPlayerMP e, int v) {
        var m = e.mcc$serverPlayer();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.PLAYER_MP_RESPAWN_INVULNERABILITY.set(m, v);
    }

    /** The fall bookkeeping of a move the client reported ({@code NetHandlerPlayServer} called it with the vertical movement). */
    public void handleFalling(double y, boolean onGround) {
        ServerPlayer player = mcc$serverPlayer();
        if (player != null) player.doCheckFallDamage(0, y, 0, onGround);
    }

    /** Ids of entities the client is to forget: what is added goes out in one packet on the next tick. */
    private final java.util.List destroyedItemsNetCache = new org.kylebeep.legacyconnector.v1_7_10.entity.ForgottenEntities1710(this::mcc$afterThisTick, this::mcc$sendForgotten);

    private boolean mcc$afterThisTick(Runnable task) {
        ServerPlayer player = mcc$serverPlayer();
        var server = player == null ? null : player.getServer();
        if (server == null || player.connection == null) return false;
        server.tell(new net.minecraft.server.TickTask(server.getTickCount(), task));
        return true;
    }

    private void mcc$sendForgotten(int[] ids) {
        ServerPlayer player = mcc$serverPlayer();
        if (player != null && player.connection != null) player.connection.send(new net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket(ids));
    }

    /** Tells the client to forget an entity: a player at once, others with the next tick's packet. */
    public void func_152339_d(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity) {
        if (entity instanceof EntityPlayer) mcc$sendForgotten(new int[] {entity.getEntityId()});
        else destroyedItemsNetCache.add(entity.getEntityId());
    }

    /** The steering a riding player's client sent; on foot it changes nothing. */
    public void setEntityActionState(float strafe, float forward, boolean jump, boolean sneak) {
        if (mcc$get$ridingEntity(this) == null) return;
        if (strafe >= -1.0F && strafe <= 1.0F) mcc$set$moveStrafing(this, strafe);
        if (forward >= -1.0F && forward <= 1.0F) mcc$set$moveForward(this, forward);
        mcc$set$isJumping(this, jump);
        setSneaking(sneak);
    }
}
