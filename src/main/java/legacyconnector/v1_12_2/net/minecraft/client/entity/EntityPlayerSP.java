package legacyconnector.v1_12_2.net.minecraft.client.entity;

/** The local player: a view of the modern local player. */
public class EntityPlayerSP extends AbstractClientPlayer {
    public EntityPlayerSP(net.minecraft.world.entity.player.Player modern) {
        super(modern);
    }

    private legacyconnector.v1_12_2.net.minecraft.stats.StatisticsManager mcc$stats;
    private legacyconnector.v1_12_2.net.minecraft.stats.RecipeBook mcc$recipeBook;

    /**
     * A client player a mod makes (a free camera, a replay viewer): an entity of the signed-in profile in the world given, with the
     * statistics and recipe book given.
     */
    public EntityPlayerSP(legacyconnector.v1_12_2.net.minecraft.client.Minecraft p_i47378_1_, legacyconnector.v1_12_2.net.minecraft.world.World p_i47378_2_,
            legacyconnector.v1_12_2.net.minecraft.client.network.NetHandlerPlayClient p_i47378_3_, legacyconnector.v1_12_2.net.minecraft.stats.StatisticsManager p_i47378_4_,
            legacyconnector.v1_12_2.net.minecraft.stats.RecipeBook p_i47378_5_) {
        super(p_i47378_2_, (p_i47378_1_ != null ? p_i47378_1_ : legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft()).getSession().getProfile());
        this.mcc$stats = p_i47378_4_;
        this.mcc$recipeBook = p_i47378_5_;
    }

    /** 1.9 to 1.11's constructor: there was no recipe book yet. */
    public EntityPlayerSP(legacyconnector.v1_12_2.net.minecraft.client.Minecraft mc, legacyconnector.v1_12_2.net.minecraft.world.World world,
            legacyconnector.v1_12_2.net.minecraft.client.network.NetHandlerPlayClient connection, legacyconnector.v1_12_2.net.minecraft.stats.StatisticsManager stats) {
        this(mc, world, connection, stats, null);
    }

    /** The recipe book: the local player's modern one, or the one a mod-made player was given. */
    public legacyconnector.v1_12_2.net.minecraft.stats.RecipeBook getRecipeBook() {
        if (mcc$entity instanceof net.minecraft.client.player.LocalPlayer lp) return legacyconnector.v1_12_2.net.minecraft.stats.RecipeBook.mcc$of(lp.getRecipeBook());
        return mcc$recipeBook;
    }

    /** The statistics: the local player's (as the server last sent them), or the ones a mod-made player was given. */
    public legacyconnector.v1_12_2.net.minecraft.stats.StatisticsManager getStatFileWriter() {
        if (mcc$entity instanceof net.minecraft.client.player.LocalPlayer lp) return legacyconnector.v1_12_2.net.minecraft.stats.StatisticsManager.mcc$of(lp.getStats());
        return mcc$stats;
    }

    @Override
    public boolean isUser() {
        return true;
    }

    @Override
    public void sendMessage(legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent component) {
        if (component != null) mcc$player().displayClientMessage(component.mcc$modern(), false);
    }

    private String mcc$serverBrand;

    /** Stores a server name in this player: {@link #getServerBrand()} answers it from then on. */
    public void setServerBrand(String brand) {
        this.mcc$serverBrand = brand;
    }

    /** The software name the server announced ("vanilla", "forge", a proxy's), null until it has; a name a mod stored in this player comes first. */
    public String getServerBrand() {
        if (mcc$serverBrand != null) return mcc$serverBrand;
        var connection = net.minecraft.client.Minecraft.getInstance().getConnection();
        return connection == null ? null : connection.serverBrand();
    }

    // ------------------------------------------------------------------ area R2b: the local player's client side

    /** Phantom: the connection to the server. */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.client.network.NetHandlerPlayClient connection;
    /** Phantom: the movement keys read this tick (a live view of the game's input). */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.util.MovementInput movementInput;
    /** Phantom: the client. */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.client.Minecraft mc;
    /** Phantoms: the nether portal's screen effect (0-1) now and last tick. */
    @Deprecated
    public float timeInPortal;
    @Deprecated
    public float prevTimeInPortal;
    /** Phantoms: the hand sway following the camera. */
    @Deprecated
    public float renderArmYaw;
    @Deprecated
    public float renderArmPitch;
    @Deprecated
    public float prevRenderArmYaw;
    @Deprecated
    public float prevRenderArmPitch;
    /** Phantoms: the rotation last sent to the server, and the double-tap sprint timer. */
    @Deprecated
    public float lastReportedYaw;
    @Deprecated
    public float lastReportedPitch;
    @Deprecated
    public int sprintToggleTimer;
    /** Phantoms: the place last sent to the server and the ticks since (at 20 it is sent again, moved or not). */
    @Deprecated
    private double lastReportedPosX;
    @Deprecated
    private double lastReportedPosY;
    @Deprecated
    private double lastReportedPosZ;
    @Deprecated
    private int positionUpdateTicks;
    /** Phantoms: the ticks of an automatic jump that are left, and the operator level the server told. */
    @Deprecated
    private int autoJumpTime;
    @Deprecated
    private int permissionLevel;

    /** How far the jump bar of a mount is charged (0 to 1). */
    public float getHorseJumpPower() {
        return mcc$get$horseJumpPower(this);
    }

    /** Asks the server to open the inventory of the horse the player rides. */
    public void sendHorseInventory() {
        var p = mcc$local();
        p.connection.send(new net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket(p,
                net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket.Action.OPEN_INVENTORY));
    }

    /** Asks the server to respawn the (dead) player. */
    @Override
    public void respawnPlayer() {
        if (mcc$entity instanceof net.minecraft.client.player.LocalPlayer local) local.respawn();
    }

    private net.minecraft.client.player.LocalPlayer mcc$local() {
        return (net.minecraft.client.player.LocalPlayer) mcc$player();
    }

    public static legacyconnector.v1_12_2.net.minecraft.client.network.NetHandlerPlayClient mcc$get$connection(EntityPlayerSP p) {
        return legacyconnector.v1_12_2.net.minecraft.client.network.NetHandlerPlayClient.mcc$INSTANCE;
    }

    public static legacyconnector.v1_12_2.net.minecraft.util.MovementInput mcc$get$movementInput(EntityPlayerSP p) {
        return p.mcc$ownInput != null ? p.mcc$ownInput : p.mcc$gamesInput(p.mcc$local().input);
    }

    private legacyconnector.v1_12_2.net.minecraft.util.MovementInput mcc$ownInput;
    private legacyconnector.v1_12_2.net.minecraft.util.MovementInput mcc$gamesInput;

    /** The view of the game's input: one object for as long as the game keeps that input, as mods remember it to put it back or compare it. */
    public legacyconnector.v1_12_2.net.minecraft.util.MovementInput mcc$gamesInput(net.minecraft.client.player.Input now) {
        if (mcc$gamesInput == null || !mcc$gamesInput.mcc$views(now)) mcc$gamesInput = legacyconnector.v1_12_2.net.minecraft.util.MovementInput.mcc$of(now);
        return mcc$gamesInput;
    }

    /** A mod's own input steers the player from now on ({@link #mcc$steered}); the game's, or one that reads the keys as the game does, gives it back. */
    public static void mcc$set$movementInput(EntityPlayerSP p, legacyconnector.v1_12_2.net.minecraft.util.MovementInput v) {
        p.mcc$ownInput = v == null || v.mcc$isView() || v.getClass() == legacyconnector.v1_12_2.net.minecraft.util.MovementInputFromOptions.class ? null : v;
    }

    /** The input a mod put in the place of the game's, or null. */
    public legacyconnector.v1_12_2.net.minecraft.util.MovementInput mcc$steered() {
        return mcc$ownInput;
    }

    public static legacyconnector.v1_12_2.net.minecraft.client.Minecraft mcc$get$mc(EntityPlayerSP p) {
        return legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft();
    }

    public static float mcc$get$timeInPortal(EntityPlayerSP p) {
        return p.mcc$local().spinningEffectIntensity;
    }

    public static void mcc$set$timeInPortal(EntityPlayerSP p, float v) {
        p.mcc$local().spinningEffectIntensity = v;
    }

    public static float mcc$get$prevTimeInPortal(EntityPlayerSP p) {
        return p.mcc$local().oSpinningEffectIntensity;
    }

    public static void mcc$set$prevTimeInPortal(EntityPlayerSP p, float v) {
        p.mcc$local().oSpinningEffectIntensity = v;
    }

    public static float mcc$get$renderArmYaw(EntityPlayerSP p) {
        return p.mcc$local().yBob;
    }

    public static void mcc$set$renderArmYaw(EntityPlayerSP p, float v) {
        p.mcc$local().yBob = v;
    }

    public static float mcc$get$renderArmPitch(EntityPlayerSP p) {
        return p.mcc$local().xBob;
    }

    public static void mcc$set$renderArmPitch(EntityPlayerSP p, float v) {
        p.mcc$local().xBob = v;
    }

    public static float mcc$get$prevRenderArmYaw(EntityPlayerSP p) {
        return p.mcc$local().yBobO;
    }

    public static void mcc$set$prevRenderArmYaw(EntityPlayerSP p, float v) {
        p.mcc$local().yBobO = v;
    }

    public static float mcc$get$prevRenderArmPitch(EntityPlayerSP p) {
        return p.mcc$local().xBobO;
    }

    public static void mcc$set$prevRenderArmPitch(EntityPlayerSP p, float v) {
        p.mcc$local().xBobO = v;
    }

    private static final java.util.Map<String, java.lang.reflect.Field> LOCAL_FIELDS = new java.util.concurrent.ConcurrentHashMap<>();

    /** A non-public field of the game's local player (mojmap names at run time). */
    private static java.lang.reflect.Field localField(String name) {
        return LOCAL_FIELDS.computeIfAbsent(name, n -> {
            try {
                var f = net.minecraft.client.player.LocalPlayer.class.getDeclaredField(n);
                f.setAccessible(true);
                return f;
            } catch (ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        });
    }

    /** The same values of a player a mod made (it is no local player of the game). */
    private final java.util.Map<String, Object> mcc$ownValues = new java.util.HashMap<>();

    private Object mcc$read(String name, Object fallback) {
        if (!(mcc$entity instanceof net.minecraft.client.player.LocalPlayer)) return mcc$ownValues.getOrDefault(name, fallback);
        var f = localField(name);
        try {
            return f == null ? fallback : f.get(mcc$local());
        } catch (ReflectiveOperationException e) {
            return fallback;
        }
    }

    private void mcc$write(String name, Object value) {
        if (!(mcc$entity instanceof net.minecraft.client.player.LocalPlayer)) {
            mcc$ownValues.put(name, value);
            return;
        }
        var f = localField(name);
        try {
            if (f != null) f.set(mcc$local(), value);
        } catch (ReflectiveOperationException e) {
            // not writable: the value is lost
        }
    }

    public static float mcc$get$lastReportedYaw(EntityPlayerSP p) {
        return (Float) p.mcc$read("yRotLast", 0.0F);
    }

    public static void mcc$set$lastReportedYaw(EntityPlayerSP p, float v) {
        p.mcc$write("yRotLast", v);
    }

    public static float mcc$get$lastReportedPitch(EntityPlayerSP p) {
        return (Float) p.mcc$read("xRotLast", 0.0F);
    }

    public static void mcc$set$lastReportedPitch(EntityPlayerSP p, float v) {
        p.mcc$write("xRotLast", v);
    }

    public static int mcc$get$sprintToggleTimer(EntityPlayerSP p) {
        return (Integer) p.mcc$read("sprintTriggerTime", 0);
    }

    public static void mcc$set$sprintToggleTimer(EntityPlayerSP p, int v) {
        p.mcc$write("sprintTriggerTime", v);
    }

    public static double mcc$get$lastReportedPosX(EntityPlayerSP p) {
        return (Double) p.mcc$read("xLast", 0.0D);
    }

    public static void mcc$set$lastReportedPosX(EntityPlayerSP p, double v) {
        p.mcc$write("xLast", v);
    }

    public static double mcc$get$lastReportedPosY(EntityPlayerSP p) {
        return (Double) p.mcc$read("yLast1", 0.0D);
    }

    public static void mcc$set$lastReportedPosY(EntityPlayerSP p, double v) {
        p.mcc$write("yLast1", v);
    }

    public static double mcc$get$lastReportedPosZ(EntityPlayerSP p) {
        return (Double) p.mcc$read("zLast", 0.0D);
    }

    public static void mcc$set$lastReportedPosZ(EntityPlayerSP p, double v) {
        p.mcc$write("zLast", v);
    }

    public static int mcc$get$positionUpdateTicks(EntityPlayerSP p) {
        return (Integer) p.mcc$read("positionReminder", 0);
    }

    public static void mcc$set$positionUpdateTicks(EntityPlayerSP p, int v) {
        p.mcc$write("positionReminder", v);
    }

    public static int mcc$get$autoJumpTime(EntityPlayerSP p) {
        return (Integer) p.mcc$read("autoJumpTime", 0);
    }

    public static void mcc$set$autoJumpTime(EntityPlayerSP p, int v) {
        p.mcc$write("autoJumpTime", v);
    }

    public static int mcc$get$permissionLevel(EntityPlayerSP p) {
        return (Integer) p.mcc$read("permissionLevel", 0);
    }

    public static void mcc$set$permissionLevel(EntityPlayerSP p, int v) {
        p.mcc$write("permissionLevel", v);
    }

    /** Closes the open container and screen without telling the server; what the cursor held is gone. */
    public void closeScreenAndDropStack() {
        var p = mcc$player();
        p.containerMenu.setCarried(net.minecraft.world.item.ItemStack.EMPTY);
        if (p instanceof net.minecraft.client.player.LocalPlayer local) {
            local.clientSideCloseContainer();
        } else {
            p.containerMenu = p.inventoryMenu;
            net.minecraft.client.Minecraft.getInstance().setScreen(null);
        }
    }

    /** Whether the camera follows this player (only then does the client send its movement). */
    protected boolean isCurrentViewEntity() {
        return mcc$entity != null && net.minecraft.client.Minecraft.getInstance().getCameraEntity() == mcc$entity;
    }

    /** Sends a chat line to the server ("/..." as a command). */
    public void sendChatMessage(String message) {
        org.kylebeep.legacyconnector.v1_12_2.client.ChatLines1122.send(message, false);
    }

    /** The player's operator level (what commands the client may suggest). */
    /** The level the client shows commands for; the server keeps its own. */
    public void setPermissionLevel(int level) {
        mcc$set$permissionLevel(this, level);
    }

    public int getPermissionLevel() {
        return mcc$get$permissionLevel(this);
    }

    /** What the server told this client the player may use. */
    @Override
    public boolean canUseCommand(int permLevel, String commandName) {
        return permLevel <= getPermissionLevel();
    }

    /** 1.8: whether the player is using an item (a flag 1.9 replaced by {@code isHandActive}). */
    public boolean isEating() {
        return mcc$player() != null && mcc$player().isUsingItem();
    }

    /**
     * The local player's own rule (1.12.2's {@code EntityPlayerSP}): 0.1 towards the nearest side that is open for the whole player, and only when solid blocks fill
     * the place it stands in. {@code Entity}'s version, a push of random strength at any contact, set a player class that calls this from its own living update
     * adrift where nothing brakes (Galacticraft's space station).
     */
    @Override
    public boolean pushOutOfBlocks(double x, double y, double z) {
        var m = mcc$player();
        if (m == null || m.noPhysics) return false;
        var level = m.level();
        var pos = net.minecraft.core.BlockPos.containing(x, y, z);
        var side = mcc$wayOut(p -> level.getBlockState(p).isRedstoneConductor(level, p), pos, x - pos.getX(), z - pos.getZ(), Math.max((int) Math.ceil(m.getBbHeight()), 1));
        if (side == null) return false;
        var v = m.getDeltaMovement();
        if (side.getAxis() == net.minecraft.core.Direction.Axis.X) m.setDeltaMovement(0.1F * side.getStepX(), v.y, v.z);
        else m.setDeltaMovement(v.x, v.y, 0.1F * side.getStepZ());
        return false;
    }

    /** The nearest side with {@code height} blocks of room, null when the place itself has room or no side has. */
    static net.minecraft.core.Direction mcc$wayOut(java.util.function.Predicate<net.minecraft.core.BlockPos> solid, net.minecraft.core.BlockPos pos, double inX, double inZ, int height) {
        if (mcc$room(solid, pos, height)) return null;
        net.minecraft.core.Direction best = null;
        double nearest = 9999.0D;
        for (var side : new net.minecraft.core.Direction[] {net.minecraft.core.Direction.WEST, net.minecraft.core.Direction.EAST, net.minecraft.core.Direction.NORTH,
                net.minecraft.core.Direction.SOUTH}) {
            double along = side.getAxis() == net.minecraft.core.Direction.Axis.X ? inX : inZ;
            double distance = side.getAxisDirection() == net.minecraft.core.Direction.AxisDirection.POSITIVE ? 1.0D - along : along;
            if (distance < nearest && mcc$room(solid, pos.relative(side), height)) {
                nearest = distance;
                best = side;
            }
        }
        return best;
    }

    private static boolean mcc$room(java.util.function.Predicate<net.minecraft.core.BlockPos> solid, net.minecraft.core.BlockPos pos, int height) {
        for (int up = 0; up < height; up++) if (solid.test(pos.above(up))) return false;
        return true;
    }

    /** Whether the player rides something they can make jump (a horse). */
    public boolean isRidingHorse() {
        return mcc$local().jumpableVehicle() != null;
    }

    /** What the player looks at within the distance (blocks only, as 1.12's rayTrace). */
    public legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult rayTrace(double blockReachDistance, float partialTicks) {
        return legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult.mcc$of(mcc$player().pick(blockReachDistance, partialTicks, false));
    }

    /** Whether the player is paddling the boat they ride (steering it, which keeps the hands busy). */
    public boolean isRowingBoat() {
        var p = mcc$local();
        return (p.getControlledVehicle() instanceof net.minecraft.world.entity.vehicle.Boat
                || p.getVehicle() instanceof org.kylebeep.legacyconnector.v1_12_2.entity.Host1122 host
                && host.mcc$legacy() instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat) && p.isHandsBusy();
    }

    // ------------------------------------------------------------------ the charge of a mount's jump, and the sprint count

    /** Phantoms: the ticks the jump key was held on a mount (-10 after it was let go) and the charge from 0 to 1. A player a mod made keeps its own. */
    @Deprecated
    protected int horseJumpPowerCounter;
    @Deprecated
    protected float horseJumpPower;
    private int mcc$ownJumpCounter;
    private float mcc$ownJumpPower;
    /** Phantom: the ticks since {@link #setSprinting} was last called (every living update adds one). */
    @Deprecated
    public int sprintingTicksLeft;
    private int mcc$sprintZero;
    private int mcc$ownSprintTicks;

    public static int mcc$get$horseJumpPowerCounter(EntityPlayerSP p) {
        return p.mcc$entity instanceof net.minecraft.client.player.LocalPlayer ? (Integer) p.mcc$read("jumpRidingTicks", 0) : p.mcc$ownJumpCounter;
    }

    public static void mcc$set$horseJumpPowerCounter(EntityPlayerSP p, int v) {
        if (p.mcc$entity instanceof net.minecraft.client.player.LocalPlayer) p.mcc$write("jumpRidingTicks", v);
        else p.mcc$ownJumpCounter = v;
    }

    public static float mcc$get$horseJumpPower(EntityPlayerSP p) {
        return p.mcc$entity instanceof net.minecraft.client.player.LocalPlayer local ? local.getJumpRidingScale() : p.mcc$ownJumpPower;
    }

    public static void mcc$set$horseJumpPower(EntityPlayerSP p, float v) {
        if (p.mcc$entity instanceof net.minecraft.client.player.LocalPlayer) p.mcc$write("jumpRidingScale", v);
        else p.mcc$ownJumpPower = v;
    }

    /** The game keeps no such count: it is the player's age since the last call here, so a change the game itself makes does not start it anew. */
    public static int mcc$get$sprintingTicksLeft(EntityPlayerSP p) {
        return p.mcc$entity == null ? p.mcc$ownSprintTicks : p.mcc$entity.tickCount - p.mcc$sprintZero;
    }

    public static void mcc$set$sprintingTicksLeft(EntityPlayerSP p, int v) {
        if (p.mcc$entity == null) p.mcc$ownSprintTicks = v;
        else p.mcc$sprintZero = p.mcc$entity.tickCount - v;
    }

    @Override
    public void setSprinting(boolean value) {
        super.setSprinting(value);
        mcc$set$sprintingTicksLeft(this, 0);
    }

    /** Moves the arm and tells the server, which shows it to the others. */
    @Override
    public void swingArm(legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        if (mcc$entity instanceof net.minecraft.client.player.LocalPlayer local) {
            local.swing(hand == legacyconnector.v1_12_2.net.minecraft.util.EnumHand.OFF_HAND ? net.minecraft.world.InteractionHand.OFF_HAND : net.minecraft.world.InteractionHand.MAIN_HAND);
        } else super.swingArm(hand);
    }

    /** Asks the server to drop one of the held item, or all; the entity is the server's, so null. */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem dropItem(boolean dropAll) {
        if (!(mcc$entity instanceof net.minecraft.client.player.LocalPlayer local)) return super.dropItem(dropAll);
        local.drop(dropAll);
        return null;
    }
}
