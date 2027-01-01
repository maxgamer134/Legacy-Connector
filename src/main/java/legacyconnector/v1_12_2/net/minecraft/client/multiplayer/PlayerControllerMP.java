package legacyconnector.v1_12_2.net.minecraft.client.multiplayer;

import legacyconnector.v1_12_2.net.minecraft.client.entity.EntityPlayerSP;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;

/**
 * The client's game mode handler ({@code Minecraft.playerController}) as a view over the modern one: reach, block breaking state,
 * container button and slot packets, right clicks.
 */
public class PlayerControllerMP {
    public static final PlayerControllerMP mcc$INSTANCE = new PlayerControllerMP();

    public PlayerControllerMP() {
    }

    /** 1.12's constructor (the client and its connection): the view answers from the running game instead. */
    public PlayerControllerMP(legacyconnector.v1_12_2.net.minecraft.client.Minecraft client,
            legacyconnector.v1_12_2.net.minecraft.client.network.NetHandlerPlayClient netHandler) {
    }
    /** Phantom: how far the block being broken is (0-1). */
    @Deprecated
    public float curBlockDamageMP;
    /** Phantom: whether a block is being broken. */
    @Deprecated
    public boolean isHittingBlock;
    /** Phantom: the block being broken. */
    @Deprecated
    public BlockPos currentBlock;

    private static net.minecraft.client.multiplayer.MultiPlayerGameMode mode() {
        return net.minecraft.client.Minecraft.getInstance().gameMode;
    }

    /** The recipe book's click: the server lays the recipe out in the window's grid, the whole stack of it with shift. */
    public void func_194338_a(int windowId, legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe recipe, boolean shift,
            legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        var mode = mode();
        var holder = mode == null ? null : legacyconnector.v1_12_2.net.minecraft.stats.RecipeBook.mcc$holder(recipe);
        if (holder != null) mode.handlePlaceRecipe(windowId, holder, shift);
    }

    private static <T> T field(String name, T fallback) {
        var m = mode();
        if (m == null) return fallback;
        try {
            var f = net.minecraft.client.multiplayer.MultiPlayerGameMode.class.getDeclaredField(name);
            f.setAccessible(true);
            @SuppressWarnings("unchecked")
            T v = (T) f.get(m);
            return v;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return fallback;
        }
    }

    /** Phantom: the hotbar slot the server was last told about. */
    @Deprecated
    private int currentPlayerItem;

    public static int mcc$get$currentPlayerItem(PlayerControllerMP c) {
        return field("carriedIndex", 0);
    }

    /** A mod setting it (often to -1) makes the next sync send the held slot again. */
    public static void mcc$set$currentPlayerItem(PlayerControllerMP c, int v) {
        var m = mode();
        if (m == null) return;
        try {
            var f = net.minecraft.client.multiplayer.MultiPlayerGameMode.class.getDeclaredField("carriedIndex");
            f.setAccessible(true);
            f.setInt(m, v);
        } catch (ReflectiveOperationException | RuntimeException e) {
            // the slot is synced as usual
        }
    }

    /** Phantom: the stack the block being broken was hit with ({@link #mcc$get$currentItemHittingBlock}); another one starts it over. */
    @Deprecated
    public ItemStack currentItemHittingBlock;

    public static ItemStack mcc$get$currentItemHittingBlock(PlayerControllerMP c) {
        net.minecraft.world.item.ItemStack stack = field("destroyingItem", net.minecraft.world.item.ItemStack.EMPTY);
        return org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(stack);
    }

    public static void mcc$set$currentItemHittingBlock(PlayerControllerMP c, ItemStack stack) {
        setField("destroyingItem", stack == null ? net.minecraft.world.item.ItemStack.EMPTY
                : org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(stack));
    }

    /** Phantom: the game mode ({@link #getCurrentGameType}). Written, only the mode changes, without what {@link #setGameType} does besides. */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.world.GameType currentGameType;

    public static legacyconnector.v1_12_2.net.minecraft.world.GameType mcc$get$currentGameType(PlayerControllerMP c) {
        return c.getCurrentGameType();
    }

    public static void mcc$set$currentGameType(PlayerControllerMP c, legacyconnector.v1_12_2.net.minecraft.world.GameType type) {
        if (type != null) setField("localPlayerMode", type.mcc$modern());
    }

    private static void setField(String name, Object value) {
        var m = mode();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.set(net.minecraft.client.multiplayer.MultiPlayerGameMode.class, m, name, value);
    }

    /** 1.12's private sync of the held hotbar slot to the server (mods call it by reflection after changing the slot). */
    private void syncCurrentPlayItem() {
        var m = mode();
        if (m != null) m.ensureHasSentCarriedItem();
    }

    public static float mcc$get$curBlockDamageMP(PlayerControllerMP c) {
        return field("destroyProgress", 0.0F);
    }

    public static void mcc$set$curBlockDamageMP(PlayerControllerMP c, float v) {
    }

    public static boolean mcc$get$isHittingBlock(PlayerControllerMP c) {
        var m = mode();
        return m != null && m.isDestroying();
    }

    public static void mcc$set$isHittingBlock(PlayerControllerMP c, boolean v) {
    }

    public static BlockPos mcc$get$currentBlock(PlayerControllerMP c) {
        net.minecraft.core.BlockPos p = field("destroyBlockPos", null);
        return p == null ? new BlockPos(-1, -1, -1) : new BlockPos(p.getX(), p.getY(), p.getZ());
    }

    public static void mcc$set$currentBlock(PlayerControllerMP c, BlockPos v) {
    }

    public float getBlockReachDistance() {
        var p = net.minecraft.client.Minecraft.getInstance().player;
        return p == null ? 4.5F : (float) p.blockInteractionRange();
    }

    public boolean getIsHittingBlock() {
        return mcc$get$isHittingBlock(this);
    }

    /** Releases the item in use (a drawn bow fires). */
    public void onStoppedUsingItem(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        var m = mode();
        net.minecraft.world.entity.player.Player user = player != null && player.mcc$entity instanceof net.minecraft.world.entity.player.Player given
                ? given : net.minecraft.client.Minecraft.getInstance().player;
        if (m != null && user != null) m.releaseUsingItem(user);
    }

    /** Whether the player sits on a horse, donkey, mule or llama, tamed and saddled or not. */
    public boolean isRidingHorse() {
        var local = net.minecraft.client.Minecraft.getInstance().player;
        if (local == null || !local.isPassenger()) return false;
        // a mod's own horse is hosted by a creature that is none of the game's horses
        return local.getVehicle() instanceof net.minecraft.world.entity.animal.horse.AbstractHorse
                || local.getVehicle() instanceof org.kylebeep.legacyconnector.v1_12_2.entity.Host1122 host
                        && host.mcc$legacy() instanceof legacyconnector.v1_12_2.net.minecraft.entity.passive.AbstractHorse;
    }

    /** A click on a container button (enchanting table slots, mod GUIs' buttons): the server container's enchantItem. */
    public void sendEnchantPacket(int windowID, int button) {
        var m = mode();
        if (m != null) m.handleInventoryButtonClick(windowID, button);
    }

    /** Creative mode: puts a stack into a slot of the player's inventory container. */
    public void sendSlotPacket(ItemStack itemStackIn, int slotId) {
        var m = mode();
        if (m != null) m.handleCreativeModeItemAdd(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(itemStackIn), slotId);
    }

    /** Creative mode: throws a stack out of the inventory screen. */
    public void sendPacketDropItem(ItemStack itemStackIn) {
        var m = mode();
        if (m != null) m.handleCreativeModeItemDrop(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(itemStackIn));
    }

    public void pickItem(int index) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.getConnection() != null) mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundPickItemPacket(index));
    }

    public boolean isInCreativeMode() {
        var m = mode();
        return m != null && m.hasInfiniteItems();
    }

    public boolean isSpectator() {
        var m = mode();
        return m != null && m.getPlayerMode() == net.minecraft.world.level.GameType.SPECTATOR;
    }

    public boolean gameIsSurvivalOrAdventure() {
        var m = mode();
        return m != null && m.getPlayerMode().isSurvival();
    }

    public boolean shouldDrawHUD() {
        var m = mode();
        return m != null && m.canHurtPlayer();
    }

    public boolean isNotCreative() {
        return !isInCreativeMode();
    }

    public boolean extendedReach() {
        return isInCreativeMode();
    }

    public void resetBlockRemoving() {
        var m = mode();
        if (m != null) m.stopDestroyBlock();
    }

    public boolean onPlayerDestroyBlock(BlockPos pos) {
        var m = mode();
        return m != null && m.destroyBlock(new net.minecraft.core.BlockPos(pos.getX(), pos.getY(), pos.getZ()));
    }

    /** Keeps breaking a block while the attack key is held. */
    public boolean onPlayerDamageBlock(BlockPos posBlock, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing directionFacing) {
        var m = mode();
        return m != null && m.continueDestroyBlock(new net.minecraft.core.BlockPos(posBlock.getX(), posBlock.getY(), posBlock.getZ()), directionFacing.mcc$modern());
    }

    /** Sets the player's game mode on the client side only. */
    public void setGameType(legacyconnector.v1_12_2.net.minecraft.world.GameType type) {
        var m = mode();
        if (m != null && type != null) m.setLocalMode(type.mcc$modern());
    }

    public boolean clickBlock(BlockPos loc, EnumFacing face) {
        var m = mode();
        return m != null && m.startDestroyBlock(new net.minecraft.core.BlockPos(loc.getX(), loc.getY(), loc.getZ()), face.mcc$modern());
    }

    public EnumActionResult processRightClickBlock(EntityPlayerSP player, WorldClient worldIn, BlockPos pos, EnumFacing direction, Vec3d vec, EnumHand hand) {
        var m = mode();
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (m == null || mc.player == null) return EnumActionResult.PASS;
        var hit = new net.minecraft.world.phys.BlockHitResult(new net.minecraft.world.phys.Vec3(vec.x, vec.y, vec.z), direction.mcc$modern(),
                new net.minecraft.core.BlockPos(pos.getX(), pos.getY(), pos.getZ()), false);
        var result = m.useItemOn(mc.player, hand == EnumHand.OFF_HAND ? net.minecraft.world.InteractionHand.OFF_HAND : net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        return result.consumesAction() ? EnumActionResult.SUCCESS : result == net.minecraft.world.InteractionResult.FAIL ? EnumActionResult.FAIL : EnumActionResult.PASS;
    }

    public EnumActionResult processRightClick(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.world.World worldIn, EnumHand hand) {
        var m = mode();
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (m == null || mc.player == null) return EnumActionResult.PASS;
        var result = m.useItem(mc.player, hand == EnumHand.OFF_HAND ? net.minecraft.world.InteractionHand.OFF_HAND : net.minecraft.world.InteractionHand.MAIN_HAND);
        return result.consumesAction() ? EnumActionResult.SUCCESS : result == net.minecraft.world.InteractionResult.FAIL ? EnumActionResult.FAIL : EnumActionResult.PASS;
    }

    /** Attacks an entity with the held item (the game's attack, sent to the server). */
    public void attackEntity(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.entity.Entity target) {
        var m = mode();
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (m == null || mc.player == null || target == null || target.mcc$target() == null) return;
        m.attack(mc.player, target.mcc$target());
    }

    /** Uses the held item on an entity. */
    public EnumActionResult interactWithEntity(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player,
            legacyconnector.v1_12_2.net.minecraft.entity.Entity target, EnumHand hand) {
        var m = mode();
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (m == null || mc.player == null || target == null || target.mcc$target() == null) return EnumActionResult.PASS;
        var result = m.interact(mc.player, target.mcc$target(), hand == EnumHand.OFF_HAND ? net.minecraft.world.InteractionHand.OFF_HAND
                : net.minecraft.world.InteractionHand.MAIN_HAND);
        return result.consumesAction() ? EnumActionResult.SUCCESS : result == net.minecraft.world.InteractionResult.FAIL ? EnumActionResult.FAIL : EnumActionResult.PASS;
    }

    /** Uses the held item on an entity at the point the ray hit it. */
    public EnumActionResult interactWithEntity(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player,
            legacyconnector.v1_12_2.net.minecraft.entity.Entity target, legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult ray, EnumHand hand) {
        var m = mode();
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (m == null || mc.player == null || target == null || target.mcc$target() == null) return EnumActionResult.PASS;
        var h = hand == EnumHand.OFF_HAND ? net.minecraft.world.InteractionHand.OFF_HAND : net.minecraft.world.InteractionHand.MAIN_HAND;
        if (ray == null || ray.hitVec == null) return interactWithEntity(player, target, hand);
        var hit = new net.minecraft.world.phys.EntityHitResult(target.mcc$target(),
                new net.minecraft.world.phys.Vec3(ray.hitVec.x, ray.hitVec.y, ray.hitVec.z));
        var result = m.interactAt(mc.player, target.mcc$target(), hit, h);
        if (!result.consumesAction()) result = m.interact(mc.player, target.mcc$target(), h);
        return result.consumesAction() ? EnumActionResult.SUCCESS : result == net.minecraft.world.InteractionResult.FAIL ? EnumActionResult.FAIL : EnumActionResult.PASS;
    }

    public void updateController() {
        var m = mode();
        if (m != null) m.tick();
    }

    // ------------------------------------------------------------------ area R2b

    /** The player's game mode. */
    public legacyconnector.v1_12_2.net.minecraft.world.GameType getCurrentGameType() {
        var m = mode();
        return m == null ? legacyconnector.v1_12_2.net.minecraft.world.GameType.NOT_SET : legacyconnector.v1_12_2.net.minecraft.world.GameType.mcc$of(m.getPlayerMode());
    }

    /** Sets what the current game type allows (flying, building, no damage) on that player. */
    public void setPlayerCapabilities(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        getCurrentGameType().configurePlayerCapabilities(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.mcc$get$capabilities(player));
    }

    /** Turns the player around: a new player looks along the negative z axis. */
    public void flipPlayer(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.mcc$set$rotationYaw(player, -180.0F);
    }

    public boolean isSpectatorMode() {
        var m = mode();
        return m != null && m.getPlayerMode() == net.minecraft.world.level.GameType.SPECTATOR;
    }

    /** Clicks a slot of the open container (sent to the server, applied here at once); returns the stack the cursor holds afterwards. */
    public ItemStack windowClick(int windowId, int slotId, int mouseButton, legacyconnector.v1_12_2.net.minecraft.inventory.ClickType type,
            legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        var m = mode();
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (m == null || mc.player == null || type == null) return ItemStack.EMPTY;
        m.handleInventoryMouseClick(windowId, slotId, mouseButton, type.mcc$modern(), mc.player);
        return org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(mc.player.containerMenu.getCarried());
    }

    // ---- gap batch: the controller's private state (kept together at the end)

    /** Phantom: ticks until the next block can be broken in creative (the modern game mode's own delay). */
    @Deprecated
    public int blockHitDelay;
    /** Phantom: the client the controller belongs to. */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.client.Minecraft mc;
    /** Phantom: the connection the controller sends its packets on. */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.client.network.NetHandlerPlayClient connection;

    public static int mcc$get$blockHitDelay(PlayerControllerMP c) {
        return field("destroyDelay", 0);
    }

    public static void mcc$set$blockHitDelay(PlayerControllerMP c, int v) {
        var m = mode();
        if (m == null) return;
        try {
            var f = net.minecraft.client.multiplayer.MultiPlayerGameMode.class.getDeclaredField("destroyDelay");
            f.setAccessible(true);
            f.setInt(m, v);
        } catch (ReflectiveOperationException | RuntimeException e) {
            // the field is the modern game's own; a failed write leaves the delay as it was
        }
    }

    public static legacyconnector.v1_12_2.net.minecraft.client.Minecraft mcc$get$mc(PlayerControllerMP c) {
        return legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft();
    }

    public static legacyconnector.v1_12_2.net.minecraft.client.network.NetHandlerPlayClient mcc$get$connection(PlayerControllerMP c) {
        return legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().getConnection();
    }
}
