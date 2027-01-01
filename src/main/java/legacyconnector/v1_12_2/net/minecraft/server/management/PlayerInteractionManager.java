package legacyconnector.v1_12_2.net.minecraft.server.management;

import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraft.world.WorldServer;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.GameType;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/**
 * A player's game mode and block breaking on the server: a view over the modern player's {@code ServerPlayerGameMode}. One made
 * by a mod for a fake player ({@code new PlayerInteractionManager(world)}) keeps its own game mode until a player is attached.
 */
public class PlayerInteractionManager {
    public World world;
    public EntityPlayerMP player;
    private GameType mcc$gameType = GameType.NOT_SET;
    /** Phantom field: the player's game mode ({@link #getGameType}). */
    @Deprecated
    private GameType gameType;
    private double mcc$reach = 5.0D;

    public PlayerInteractionManager(World world) {
        this.world = world;
    }

    public PlayerInteractionManager(EntityPlayerMP player) {
        this.player = player;
        this.world = player == null ? null : player.getEntityWorld();
    }

    private net.minecraft.server.level.ServerPlayer mcc$player() {
        return player == null ? null : player.mcc$serverPlayer();
    }

    public void setGameType(GameType type) {
        var sp = mcc$player();
        if (sp != null && type != null && type != GameType.NOT_SET) sp.setGameMode(type.mcc$modern());
        else mcc$gameType = type;
    }

    public GameType getGameType() {
        var sp = mcc$player();
        return sp != null ? GameType.mcc$of(sp.gameMode.getGameModeForPlayer()) : mcc$gameType;
    }

    public static GameType mcc$get$gameType(PlayerInteractionManager m) {
        var sp = m.mcc$player();
        return sp != null ? GameType.mcc$of(sp.gameMode.getGameModeForPlayer()) : m.mcc$gameType;
    }

    /**
     * The bare field: 1.12.2 told nobody. The game keeps the mode private to its own player, whose abilities follow it, so an attached player changes as
     * through {@link #setGameType}; NOT_SET, which the game does not have, stays with this object.
     */
    public static void mcc$set$gameType(PlayerInteractionManager m, GameType type) {
        var sp = m.mcc$player();
        if (sp != null && sp.connection != null && type != null && type != GameType.NOT_SET) sp.setGameMode(type.mcc$modern());
        else m.mcc$gameType = type;
    }

    public boolean survivalOrAdventure() {
        GameType t = getGameType();
        return t == GameType.SURVIVAL || t == GameType.ADVENTURE;
    }

    public boolean isCreative() {
        return getGameType() == GameType.CREATIVE;
    }

    public void initializeGameType(GameType type) {
        if (getGameType() == GameType.NOT_SET) setGameType(type);
    }

    public void setWorld(legacyconnector.v1_12_2.net.minecraft.world.WorldServer serverWorld) {
        this.world = serverWorld;
        var sp = mcc$player();
        if (sp != null && serverWorld != null && serverWorld.mcc$level() instanceof net.minecraft.server.level.ServerLevel level) sp.gameMode.setLevel(level);
    }

    /** The player's block reach as Forge counted it: 5 in every game mode until a mod changes it, also for a detached manager. */
    public double getBlockReachDistance() {
        var sp = mcc$player();
        return sp != null ? org.kylebeep.legacyconnector.core.host.BlockReach.of(sp) : mcc$reach;
    }

    public void setBlockReachDistance(double distance) {
        var sp = mcc$player();
        if (sp != null) org.kylebeep.legacyconnector.core.host.BlockReach.set(sp, distance);
        else mcc$reach = distance;
    }

    /** Breaks the block as the player would (events, tool damage, drops); false when it stands. */
    public boolean tryHarvestBlock(BlockPos pos) {
        var sp = mcc$player();
        return sp != null && pos != null && org.kylebeep.legacyconnector.core.BlockBreaking.harvest(sp.gameMode, pos.mcc$modern());
    }

    /** Starts breaking the block (as a left click on it). */
    public void onBlockClicked(BlockPos pos, EnumFacing side) {
        var sp = mcc$player();
        if (sp == null || pos == null) return;
        sp.gameMode.handleBlockBreakAction(pos.mcc$modern(), net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, side == null ? net.minecraft.core.Direction.UP : side.mcc$modern(), sp.level().getMaxBuildHeight(), 0);
    }

    public void blockRemoving(BlockPos pos) {
        var sp = mcc$player();
        if (sp == null || pos == null) return;
        sp.gameMode.handleBlockBreakAction(pos.mcc$modern(), net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK, net.minecraft.core.Direction.UP, sp.level().getMaxBuildHeight(), 0);
    }

    public void cancelDestroyingBlock() {
        var sp = mcc$player();
        if (sp != null) org.kylebeep.legacyconnector.core.Digging.cancel(sp);
    }

    /**
     * The digging progress of one tick. A real player's game mode ticks with the player; a fake player is never ticked, so the machine that digs with it
     * calls this every tick, and without it the progress stood still and the block never broke.
     */
    public void updateBlockRemoving() {
        if (mcc$player() instanceof net.neoforged.neoforge.common.util.FakePlayer fake) fake.gameMode.tick();
    }

    // ------------------------------------------------------------------ the digging state (1.12 private fields, read by reflection or an access transformer)

    @Deprecated
    public boolean isDestroyingBlock;

    public static boolean mcc$get$isDestroyingBlock(PlayerInteractionManager m) {
        return (Boolean) org.kylebeep.legacyconnector.core.DiggingState.read(m.mcc$player(), org.kylebeep.legacyconnector.core.DiggingState.DESTROYING, false);
    }

    public static void mcc$set$isDestroyingBlock(PlayerInteractionManager m, boolean v) {
        org.kylebeep.legacyconnector.core.DiggingState.write(m.mcc$player(), org.kylebeep.legacyconnector.core.DiggingState.DESTROYING, v);
    }

    @Deprecated
    public int initialDamage;

    public static int mcc$get$initialDamage(PlayerInteractionManager m) {
        return (Integer) org.kylebeep.legacyconnector.core.DiggingState.read(m.mcc$player(), org.kylebeep.legacyconnector.core.DiggingState.START_TICK, 0);
    }

    public static void mcc$set$initialDamage(PlayerInteractionManager m, int v) {
        org.kylebeep.legacyconnector.core.DiggingState.write(m.mcc$player(), org.kylebeep.legacyconnector.core.DiggingState.START_TICK, v);
    }

    @Deprecated
    public int curblockDamage;

    public static int mcc$get$curblockDamage(PlayerInteractionManager m) {
        return (Integer) org.kylebeep.legacyconnector.core.DiggingState.read(m.mcc$player(), org.kylebeep.legacyconnector.core.DiggingState.TICKS, 0);
    }

    public static void mcc$set$curblockDamage(PlayerInteractionManager m, int v) {
        org.kylebeep.legacyconnector.core.DiggingState.write(m.mcc$player(), org.kylebeep.legacyconnector.core.DiggingState.TICKS, v);
    }

    @Deprecated
    public boolean receivedFinishDiggingPacket;

    public static boolean mcc$get$receivedFinishDiggingPacket(PlayerInteractionManager m) {
        return (Boolean) org.kylebeep.legacyconnector.core.DiggingState.read(m.mcc$player(), org.kylebeep.legacyconnector.core.DiggingState.FINISHED, false);
    }

    public static void mcc$set$receivedFinishDiggingPacket(PlayerInteractionManager m, boolean v) {
        org.kylebeep.legacyconnector.core.DiggingState.write(m.mcc$player(), org.kylebeep.legacyconnector.core.DiggingState.FINISHED, v);
    }

    @Deprecated
    public int initialBlockDamage;

    public static int mcc$get$initialBlockDamage(PlayerInteractionManager m) {
        return (Integer) org.kylebeep.legacyconnector.core.DiggingState.read(m.mcc$player(), org.kylebeep.legacyconnector.core.DiggingState.FINISHED_TICK, 0);
    }

    public static void mcc$set$initialBlockDamage(PlayerInteractionManager m, int v) {
        org.kylebeep.legacyconnector.core.DiggingState.write(m.mcc$player(), org.kylebeep.legacyconnector.core.DiggingState.FINISHED_TICK, v);
    }

    @Deprecated
    public int durabilityRemainingOnBlock;

    public static int mcc$get$durabilityRemainingOnBlock(PlayerInteractionManager m) {
        return (Integer) org.kylebeep.legacyconnector.core.DiggingState.read(m.mcc$player(), org.kylebeep.legacyconnector.core.DiggingState.SENT_STAGE, -1);
    }

    public static void mcc$set$durabilityRemainingOnBlock(PlayerInteractionManager m, int v) {
        org.kylebeep.legacyconnector.core.DiggingState.write(m.mcc$player(), org.kylebeep.legacyconnector.core.DiggingState.SENT_STAGE, v);
    }

    @Deprecated
    public BlockPos destroyPos;

    public static BlockPos mcc$get$destroyPos(PlayerInteractionManager m) {
        return BlockPos.mcc$of((net.minecraft.core.BlockPos) org.kylebeep.legacyconnector.core.DiggingState.read(m.mcc$player(), org.kylebeep.legacyconnector.core.DiggingState.POS, net.minecraft.core.BlockPos.ZERO));
    }

    public static void mcc$set$destroyPos(PlayerInteractionManager m, BlockPos v) {
        if (v != null) org.kylebeep.legacyconnector.core.DiggingState.write(m.mcc$player(), org.kylebeep.legacyconnector.core.DiggingState.POS, v.mcc$modern());
    }

    @Deprecated
    public BlockPos delayedDestroyPos;

    public static BlockPos mcc$get$delayedDestroyPos(PlayerInteractionManager m) {
        return BlockPos.mcc$of((net.minecraft.core.BlockPos) org.kylebeep.legacyconnector.core.DiggingState.read(m.mcc$player(), org.kylebeep.legacyconnector.core.DiggingState.FINISHED_POS, net.minecraft.core.BlockPos.ZERO));
    }

    public static void mcc$set$delayedDestroyPos(PlayerInteractionManager m, BlockPos v) {
        if (v != null) org.kylebeep.legacyconnector.core.DiggingState.write(m.mcc$player(), org.kylebeep.legacyconnector.core.DiggingState.FINISHED_POS, v.mcc$modern());
    }

    /** Uses the stack on a block as the player (right click), returning 1.12's result. */
    public legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult processRightClickBlock(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player,
            World worldIn, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand, BlockPos pos,
            EnumFacing facing, float hitX, float hitY, float hitZ) {
        var sp = player instanceof EntityPlayerMP mp ? mp.mcc$serverPlayer() : mcc$player();
        if (sp == null || pos == null) return legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.PASS;
        var interaction = hand == legacyconnector.v1_12_2.net.minecraft.util.EnumHand.OFF_HAND ? net.minecraft.world.InteractionHand.OFF_HAND
                : net.minecraft.world.InteractionHand.MAIN_HAND;
        var hit = new net.minecraft.world.phys.BlockHitResult(new net.minecraft.world.phys.Vec3(pos.getX() + hitX, pos.getY() + hitY, pos.getZ() + hitZ),
                facing == null ? net.minecraft.core.Direction.UP : facing.mcc$modern(), pos.mcc$modern(), false);
        var result = org.kylebeep.legacyconnector.core.PlayerCalls.Asked.clicking(hit.getBlockPos(),
                () -> sp.gameMode.useItemOn(sp, sp.level(), sp.getItemInHand(interaction), interaction, hit));
        return result.consumesAction() ? legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.SUCCESS
                : result == net.minecraft.world.InteractionResult.FAIL ? legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.FAIL
                : legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.PASS;
    }

    /** The view for a server player. */
    public static PlayerInteractionManager mcc$of(EntityPlayerMP player) {
        PlayerInteractionManager m = new PlayerInteractionManager(player.getEntityWorld());
        m.player = player;
        return m;
    }

    public EnumActionResult processRightClick(EntityPlayer player, World world, ItemStack stack, EnumHand hand) {
        var sp = player != null && player.mcc$entity instanceof net.minecraft.server.level.ServerPlayer p ? p : mcc$player();
        if (sp == null || world == null || world.mcc$level() == null) return EnumActionResult.PASS;
        var item = stack.getItem();
        int count = stack.getCount(), damage = stack.getMetadata();
        var result = EnumActionResult.mcc$of(sp.gameMode.useItem(sp, world.mcc$level(), Stacks1122.toModernLive(stack), hand == EnumHand.OFF_HAND
                ? net.minecraft.world.InteractionHand.OFF_HAND : net.minecraft.world.InteractionHand.MAIN_HAND));
        // the game told a client; a handler a mod gave to a player without one hears of a changed stack here, as 1.12.2 ended the use
        if (player instanceof EntityPlayerMP mp && mp.mcc$ownHandler() != null && !mp.isHandActive()) {
            ItemStack held = mp.getHeldItem(hand);
            if (held.getItem() != item || held.getCount() != count || held.getMetadata() != damage) mp.sendContainerToPlayer(EntityPlayer.mcc$get$inventoryContainer(mp));
        }
        return result;
    }

}
