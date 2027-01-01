package legacyconnector.v1_7_10.net.minecraft.server.management;

import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.core.Digging;
import org.kylebeep.legacyconnector.core.DiggingState;

/**
 * The per-player block breaking/interaction manager (1.7.10); modern code keeps this in the player's
 * {@link net.minecraft.server.level.ServerPlayerGameMode}, which every method here drives. Fake players (CoFH's
 * activator, Thaumcraft golems) break blocks by calling {@link #onBlockClicked} and then {@link #updateBlockRemoving}
 * every tick, exactly as the modern game mode is ticked.
 */
public class ItemInWorldManager {
    public World theWorld;
    private final ServerPlayer mcc$own;

    public ItemInWorldManager(World world) {
        this.theWorld = world;
        this.mcc$own = null;
    }

    public ItemInWorldManager(World world, ServerPlayer player) {
        this.theWorld = world;
        this.mcc$own = player;
    }

    /** Phantom: the player this manager belongs to (its live view). */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP thisPlayerMP;
    private legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP mcc$thisPlayer;

    /** The player everything here is done for: 1.7.10 went through {@link #thisPlayerMP}, which a player's constructor sets in the manager it is given. */
    private ServerPlayer mcc$player() {
        return mcc$thisPlayer != null && mcc$thisPlayer.mcc$entity instanceof ServerPlayer player ? player : mcc$own;
    }

    public static legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP mcc$get$thisPlayerMP(ItemInWorldManager m) {
        if (m.mcc$thisPlayer != null || m.mcc$own == null) return m.mcc$thisPlayer;
        return org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(m.mcc$own) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP p ? p : null;
    }

    public static void mcc$set$thisPlayerMP(ItemInWorldManager m, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP player) {
        m.mcc$thisPlayer = player;
    }

    /** What was set, without the modifiers of other mods: Forge 1.7.10 kept a plain field, and a mod that adds to it takes the same away again. */
    public double getBlockReachDistance() {
        var attribute = mcc$player() == null ? null : mcc$player().getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.BLOCK_INTERACTION_RANGE);
        return attribute != null ? attribute.getBaseValue() + MCC_REACH_AHEAD : 5.0D;
    }

    /** 1.7.10's server began at 5.0 for every player, the game's attribute at 4.5 (and a modifier of 0.5 for a creative one, which is not a mod's to see). */
    private static final double MCC_REACH_AHEAD = 0.5D;

    /** The player's block reach: the base of the host's block-interaction-range attribute, which also bounds what the server accepts. */
    public void setBlockReachDistance(double distance) {
        if (mcc$player() == null) return;
        var attribute = mcc$player().getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.BLOCK_INTERACTION_RANGE);
        if (attribute != null) org.kylebeep.legacyconnector.core.ModBaseValues.set(attribute, Math.max(0.0D, Math.min(distance - MCC_REACH_AHEAD, 1024.0D)));
    }

    /** Phantom: redirected to {@link #mcc$get$blockReachDistance} / {@link #mcc$set$blockReachDistance} (Forge made the field public). */
    @Deprecated
    public double blockReachDistance;

    public static double mcc$get$blockReachDistance(ItemInWorldManager m) {
        return m.getBlockReachDistance();
    }

    public static void mcc$set$blockReachDistance(ItemInWorldManager m, double distance) {
        m.setBlockReachDistance(distance);
    }

    public boolean isCreative() {
        // a spectator counts as creative for legacy code (1.7.10 had no spectator mode; see PlayerCapabilities.isCreativeMode)
        return mcc$player() != null && (mcc$player().isCreative() || mcc$player().isSpectator());
    }

    /** Breaks the block as the player would (events, tool damage, drops); false when it stands. */
    public boolean tryHarvestBlock(int x, int y, int z) {
        if (mcc$player() == null) return false;
        return org.kylebeep.legacyconnector.core.BlockBreaking.harvest(mcc$player().gameMode, new BlockPos(x, y, z));
    }

    public legacyconnector.v1_7_10.net.minecraft.world.WorldSettings.GameType getGameType() {
        if (mcc$player() == null) return legacyconnector.v1_7_10.net.minecraft.world.WorldSettings.GameType.SURVIVAL;
        var mode = mcc$player().gameMode.getGameModeForPlayer();
        if (mode == net.minecraft.world.level.GameType.SPECTATOR) return legacyconnector.v1_7_10.net.minecraft.world.WorldSettings.GameType.CREATIVE;
        return legacyconnector.v1_7_10.net.minecraft.world.WorldSettings.GameType.getByID(mode.getId());
    }

    /** Changes the player's game mode (and with it the capabilities the client is told about). */
    public void setGameType(legacyconnector.v1_7_10.net.minecraft.world.WorldSettings.GameType type) {
        if (mcc$player() == null || type == null || type.getID() < 0) return;
        mcc$player().setGameMode(net.minecraft.world.level.GameType.byId(type.getID()));
    }

    public void initializeGameType(legacyconnector.v1_7_10.net.minecraft.world.WorldSettings.GameType type) {
        if (type != null && type != legacyconnector.v1_7_10.net.minecraft.world.WorldSettings.GameType.NOT_SET) setGameType(type);
    }

    /** 1.2.5's getGameMode (the loader's name): 1 in creative, else 0. 1.2.5 has no third mode and its mods ask for "not 0", so adventure counts as survival. */
    public int mcc125$getGameMode() {
        return getGameType().isCreative() ? 1 : 0;
    }

    /** 1.2.5's setGameMode: 0 is survival, every other number gives creative's abilities. */
    public void mcc125$setGameMode(int mode) {
        setGameType(mode == 0 ? legacyconnector.v1_7_10.net.minecraft.world.WorldSettings.GameType.SURVIVAL
                : legacyconnector.v1_7_10.net.minecraft.world.WorldSettings.GameType.CREATIVE);
    }

    /** 1.2.5's setGameModeIfNotSet: takes the mode only while the player has none yet; here the game has always given one. */
    public void mcc125$setGameModeIfNotSet(int mode) {
    }

    public void setWorld(legacyconnector.v1_7_10.net.minecraft.world.WorldServer world) {
        this.theWorld = world;
    }

    // ------------------------------------------------------------------ the digging state (1.7.10 private fields, read by reflection or an access transformer)

    @Deprecated
    public boolean isDestroyingBlock;

    public static boolean mcc$get$isDestroyingBlock(ItemInWorldManager m) {
        return (Boolean) DiggingState.read(m.mcc$player(), DiggingState.DESTROYING, false);
    }

    public static void mcc$set$isDestroyingBlock(ItemInWorldManager m, boolean v) {
        DiggingState.write(m.mcc$player(), DiggingState.DESTROYING, v);
    }

    @Deprecated
    public int initialDamage;

    public static int mcc$get$initialDamage(ItemInWorldManager m) {
        return (Integer) DiggingState.read(m.mcc$player(), DiggingState.START_TICK, 0);
    }

    public static void mcc$set$initialDamage(ItemInWorldManager m, int v) {
        DiggingState.write(m.mcc$player(), DiggingState.START_TICK, v);
    }

    @Deprecated
    public int curblockDamage;

    public static int mcc$get$curblockDamage(ItemInWorldManager m) {
        return (Integer) DiggingState.read(m.mcc$player(), DiggingState.TICKS, 0);
    }

    public static void mcc$set$curblockDamage(ItemInWorldManager m, int v) {
        DiggingState.write(m.mcc$player(), DiggingState.TICKS, v);
    }

    @Deprecated
    public boolean receivedFinishDiggingPacket;

    public static boolean mcc$get$receivedFinishDiggingPacket(ItemInWorldManager m) {
        return (Boolean) DiggingState.read(m.mcc$player(), DiggingState.FINISHED, false);
    }

    public static void mcc$set$receivedFinishDiggingPacket(ItemInWorldManager m, boolean v) {
        DiggingState.write(m.mcc$player(), DiggingState.FINISHED, v);
    }

    @Deprecated
    public int initialBlockDamage;

    public static int mcc$get$initialBlockDamage(ItemInWorldManager m) {
        return (Integer) DiggingState.read(m.mcc$player(), DiggingState.FINISHED_TICK, 0);
    }

    public static void mcc$set$initialBlockDamage(ItemInWorldManager m, int v) {
        DiggingState.write(m.mcc$player(), DiggingState.FINISHED_TICK, v);
    }

    @Deprecated
    public int durabilityRemainingOnBlock;

    public static int mcc$get$durabilityRemainingOnBlock(ItemInWorldManager m) {
        return (Integer) DiggingState.read(m.mcc$player(), DiggingState.SENT_STAGE, -1);
    }

    public static void mcc$set$durabilityRemainingOnBlock(ItemInWorldManager m, int v) {
        DiggingState.write(m.mcc$player(), DiggingState.SENT_STAGE, v);
    }

    @Deprecated
    public int partiallyDestroyedBlockX;

    public static int mcc$get$partiallyDestroyedBlockX(ItemInWorldManager m) {
        return ((BlockPos) DiggingState.read(m.mcc$player(), DiggingState.POS, BlockPos.ZERO)).getX();
    }

    public static void mcc$set$partiallyDestroyedBlockX(ItemInWorldManager m, int v) {
        BlockPos p = (BlockPos) DiggingState.read(m.mcc$player(), DiggingState.POS, BlockPos.ZERO);
        DiggingState.write(m.mcc$player(), DiggingState.POS, new BlockPos(v, p.getY(), p.getZ()));
    }

    @Deprecated
    public int partiallyDestroyedBlockY;

    public static int mcc$get$partiallyDestroyedBlockY(ItemInWorldManager m) {
        return ((BlockPos) DiggingState.read(m.mcc$player(), DiggingState.POS, BlockPos.ZERO)).getY();
    }

    public static void mcc$set$partiallyDestroyedBlockY(ItemInWorldManager m, int v) {
        BlockPos p = (BlockPos) DiggingState.read(m.mcc$player(), DiggingState.POS, BlockPos.ZERO);
        DiggingState.write(m.mcc$player(), DiggingState.POS, new BlockPos(p.getX(), v, p.getZ()));
    }

    @Deprecated
    public int partiallyDestroyedBlockZ;

    public static int mcc$get$partiallyDestroyedBlockZ(ItemInWorldManager m) {
        return ((BlockPos) DiggingState.read(m.mcc$player(), DiggingState.POS, BlockPos.ZERO)).getZ();
    }

    public static void mcc$set$partiallyDestroyedBlockZ(ItemInWorldManager m, int v) {
        BlockPos p = (BlockPos) DiggingState.read(m.mcc$player(), DiggingState.POS, BlockPos.ZERO);
        DiggingState.write(m.mcc$player(), DiggingState.POS, new BlockPos(p.getX(), p.getY(), v));
    }

    @Deprecated
    public int posX;

    public static int mcc$get$posX(ItemInWorldManager m) {
        return ((BlockPos) DiggingState.read(m.mcc$player(), DiggingState.FINISHED_POS, BlockPos.ZERO)).getX();
    }

    public static void mcc$set$posX(ItemInWorldManager m, int v) {
        BlockPos p = (BlockPos) DiggingState.read(m.mcc$player(), DiggingState.FINISHED_POS, BlockPos.ZERO);
        DiggingState.write(m.mcc$player(), DiggingState.FINISHED_POS, new BlockPos(v, p.getY(), p.getZ()));
    }

    @Deprecated
    public int posY;

    public static int mcc$get$posY(ItemInWorldManager m) {
        return ((BlockPos) DiggingState.read(m.mcc$player(), DiggingState.FINISHED_POS, BlockPos.ZERO)).getY();
    }

    public static void mcc$set$posY(ItemInWorldManager m, int v) {
        BlockPos p = (BlockPos) DiggingState.read(m.mcc$player(), DiggingState.FINISHED_POS, BlockPos.ZERO);
        DiggingState.write(m.mcc$player(), DiggingState.FINISHED_POS, new BlockPos(p.getX(), v, p.getZ()));
    }

    @Deprecated
    public int posZ;

    public static int mcc$get$posZ(ItemInWorldManager m) {
        return ((BlockPos) DiggingState.read(m.mcc$player(), DiggingState.FINISHED_POS, BlockPos.ZERO)).getZ();
    }

    public static void mcc$set$posZ(ItemInWorldManager m, int v) {
        BlockPos p = (BlockPos) DiggingState.read(m.mcc$player(), DiggingState.FINISHED_POS, BlockPos.ZERO);
        DiggingState.write(m.mcc$player(), DiggingState.FINISHED_POS, new BlockPos(p.getX(), p.getY(), v));
    }

    /** Advances block breaking by one tick (the progress the player made since {@link #onBlockClicked}). */
    public void updateBlockRemoving() {
        if (mcc$player() != null) mcc$player().gameMode.tick();
    }

    /** The player starts hitting a block: creative players break it at once, others start breaking it. */
    public void onBlockClicked(int x, int y, int z, int side) {
        if (mcc$player() != null) mcc$player().gameMode.handleBlockBreakAction(new BlockPos(x, y, z), net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, Direction.from3DDataValue(side), mcc$player().level().getMaxBuildHeight(), 0);
    }

    /** Stops breaking the block and clears its crack overlay. */
    public void cancelDestroyingBlock(int x, int y, int z) {
        if (mcc$player() != null) Digging.cancel(mcc$player());
    }

    /** The end of the digging: harvests the block {@link #onBlockClicked} started on when enough work is done, else {@link #updateBlockRemoving} does later. */
    public void uncheckedTryHarvestBlock(int x, int y, int z) {
        if (mcc$player() != null) mcc$player().gameMode.handleBlockBreakAction(new BlockPos(x, y, z), net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK, Direction.UP, mcc$player().level().getMaxBuildHeight(), 0);
    }

    private static ServerPlayer mcc$serverPlayer(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, ServerPlayer fallback) {
        if (player != null && player.mcc$player() instanceof ServerPlayer sp) return sp;
        return fallback;
    }

    /**
     * Runs {@code use} with {@code stack} in the player's main hand (modern interaction reads the stack from the hand,
     * legacy callers pass it in); restores the hand afterwards when it held something else.
     */
    private static <T> T mcc$withHeld(ServerPlayer sp, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack, java.util.function.Supplier<T> use) {
        net.minecraft.world.item.ItemStack modern = stack == null ? net.minecraft.world.item.ItemStack.EMPTY : stack.mcc$modern();
        net.minecraft.world.item.ItemStack held = sp.getMainHandItem();
        if (held == modern) return use.get();
        sp.setItemInHand(InteractionHand.MAIN_HAND, modern);
        try {
            return use.get();
        } finally {
            sp.setItemInHand(InteractionHand.MAIN_HAND, held);
        }
    }

    /**
     * Right-click with an item in the air; true when the item did something. The stack it leaves then goes to the player's current slot, whichever slot
     * the one passed in came from; when nothing happened the slot is left alone.
     */
    public boolean tryUseItem(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, World world,
            legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
        ServerPlayer sp = mcc$serverPlayer(player, mcc$player());
        if (sp == null || stack == null) return false;
        net.minecraft.world.level.Level level = world == null ? sp.level() : world.mcc$liveLevel();
        if (level == null) return false; // no player acts in a chunk that is being generated
        net.minecraft.world.item.ItemStack modern = stack.mcc$modern(), held = sp.getMainHandItem();
        int size = modern.getCount(), damage = stack.getItemDamage();
        if (held != modern) sp.setItemInHand(InteractionHand.MAIN_HAND, modern);
        boolean used = false;
        try {
            sp.gameMode.useItem(sp, level, modern, InteractionHand.MAIN_HAND);
            net.minecraft.world.item.ItemStack result = sp.getMainHandItem();
            used = result != modern || modern.getCount() != size || modern.getUseDuration(sp) > 0 || stack.getItemDamage() != damage;
        } finally {
            if (held != modern) sp.setItemInHand(InteractionHand.MAIN_HAND, held);
        }
        return used;
    }

    /**
     * Right-click on a block: activates it, or uses the item on it when the block does nothing (placing blocks, using
     * hoes and buckets). True when either happened.
     */
    public boolean activateBlockOrUseItem(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, World world,
            legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack, int x, int y, int z, int side, float hitX, float hitY, float hitZ) {
        ServerPlayer sp = mcc$serverPlayer(player, mcc$player());
        if (sp == null) return false;
        net.minecraft.world.level.Level level = world == null ? sp.level() : world.mcc$liveLevel();
        if (level == null) return false;
        BlockPos pos = new BlockPos(x, y, z);
        BlockHitResult hit = new BlockHitResult(new Vec3(x + hitX, y + hitY, z + hitZ), Direction.from3DDataValue(side), pos, false);
        return mcc$withHeld(sp, stack, () -> org.kylebeep.legacyconnector.core.PlayerCalls.Asked.clicking(pos,
                () -> sp.gameMode.useItemOn(sp, level, sp.getMainHandItem(), InteractionHand.MAIN_HAND, hit).consumesAction()));
    }
}
