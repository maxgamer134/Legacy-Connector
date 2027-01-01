package legacyconnector.v1_7_10.net.minecraft.client.entity;

import legacyconnector.v1_7_10.net.minecraft.util.MovementInput;
import net.minecraft.world.entity.player.Player;

public class EntityPlayerSP extends AbstractClientPlayer {
    /** The field-of-view multiplier of the player's speed and effects (1 when standing still). */
    public float getFOVMultiplier() {
        return mcc$entity instanceof net.minecraft.client.player.LocalPlayer p ? p.getFieldOfViewModifier() : 1.0F;
    }

    public MovementInput movementInput = new MovementInput();

    public EntityPlayerSP(Player modern) {
        super(modern);
        mcc$takeKeys();
        // 1.7.10's client player stood at eye level: posY = feet + yOffset, and its eye height above posY was 0.12
        this.yOffset = (float) mcc$EYE;
        this.mcc$posYShift = mcc$EYE;
    }

    /** 1.7.10's constructor of the client player: mods subclass it for camera stand-ins (MCHeli's view entity); a remote player is the host. */
    public EntityPlayerSP(legacyconnector.v1_7_10.net.minecraft.client.Minecraft mc, legacyconnector.v1_7_10.net.minecraft.world.World world,
            legacyconnector.v1_7_10.net.minecraft.util.Session session, int dimension) {
        super(world, session != null && session.getProfile() != null ? session.getProfile()
                : new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("legacy-view-entity".getBytes()), "ViewEntity"));
        this.yOffset = (float) mcc$EYE;
        this.mcc$posYShift = mcc$EYE;
        this.mcc$constructedWith = new Object[] {mc, world, session, dimension};
        mcc$takeKeys();
    }

    /**
     * 1.7.10's {@code Minecraft} gave the player it had just made an input that reads the keys (in {@code loadWorld} and {@code setDimensionAndSpawnPlayer}),
     * whichever class a coremod had made it of. Such a class comes through the constructor above; a mod's stand-in, which is not the game's player, gets none.
     */
    private void mcc$takeKeys() {
        if (mcc$entity instanceof net.minecraft.client.player.LocalPlayer) movementInput = new legacyconnector.v1_7_10.net.minecraft.util.MovementInputFromOptions(null);
    }

    private Object[] mcc$constructedWith;

    /** {@code (Minecraft, World, Session, int dimension)}: the arguments given, or for a view of the game's player the game, its world and session. */
    @Override
    protected Object[] mcc$legacyConstructorArgs() {
        if (mcc$constructedWith != null) return mcc$constructedWith;
        var mc = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
        return new Object[] {mc, mcc$get$worldObj(this), mc == null ? null : mc.getSession(), mcc$get$dimension(this)};
    }

    /** 1.7.10's eye level above the feet: posY of the client player outside a frame's world render. */
    public static final double mcc$EYE = 1.62;

    /**
     * During a frame's world render: posY (and yOffset, so posY - yOffset is still the feet) at the eye height the camera really has. The
     * modern camera lowers the eye when the player sneaks (1.27), swims or crawls (0.4) or sleeps, where 1.7.10's view stayed at 1.62; legacy
     * renderers that place things relative to the player's interpolated posY (particle renderers that set their own camera offset,
     * world-space effects translated by -posY) drew everything that much too low. {@link #mcc$unpinEye} puts 1.62 back for game logic.
     */
    public void mcc$pinEye(double eye) {
        this.mcc$posYShift = eye;
        this.yOffset = (float) eye;
        this.mcc$inFrame = true;
        this.mcc$frameOffset = 0;
    }

    @Override
    protected boolean mcc$keepsBox() {
        return mcc$holdsPosY();
    }

    @Override
    protected void mcc$raised(double d) {
        mcc$entity.yo += d;
        mcc$entity.yOld += d;
        // the modern camera eases the eye height in: the view stands still, as posY did
        var mc = net.minecraft.client.Minecraft.getInstance();
        var camera = mc == null || mc.gameRenderer == null ? null : mc.gameRenderer.getMainCamera();
        if (camera == null || camera.getEntity() != mcc$entity) return;
        camera.eyeHeight -= (float) d;
        camera.eyeHeightOld -= (float) d;
    }

    private boolean mcc$eyeMoved;

    /** 1.7.10's camera stood at posY: a mod that lowered posY after the move (a flying or crawling player's low box) moved the eye over the box with it. */
    @Override
    public void mcc$eyeFromPosY() {
        if (mcc$entity == null) return;
        double off = mcc$gameOffset();
        boolean moved = Math.abs(off) > 1.0E-4;
        if (!moved && !mcc$eyeMoved) return;
        mcc$eyeMoved = moved;
        float eye = (float) (mcc$EYE + off) + mcc$appliedEyeChange();
        float set = org.kylebeep.legacyconnector.core.LegacyEntitySizes.storedEyeHeight(mcc$entity);
        if (Math.abs(set - eye) <= 1.0E-4F) return;
        org.kylebeep.legacyconnector.core.LegacyEntitySizes.setEyeHeight(mcc$entity, eye, true);
    }

    public void mcc$unpinEye() {
        this.mcc$inFrame = false;
        if (this.mcc$posYShift == mcc$EYE) return;
        this.mcc$posYShift = mcc$EYE;
        this.yOffset = (float) mcc$EYE;
    }

    @Override
    public float getEyeHeight() {
        return Float.isNaN(mcc$eyeHeightOverride) ? 0.12F : mcc$eyeHeightOverride;
    }

    /** Phantom: the game (1.7.10 set it in the constructor; Player API's {@code getMcField} and its mods read it every tick). */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.client.Minecraft mc;

    public static legacyconnector.v1_7_10.net.minecraft.client.Minecraft mcc$get$mc(EntityPlayerSP p) {
        return legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
    }

    public static void mcc$set$mc(EntityPlayerSP p, legacyconnector.v1_7_10.net.minecraft.client.Minecraft v) {
        // there is one game
    }

    /** Phantom: the nether portal's screen effect, the modern spinning effect. */
    @Deprecated
    public float timeInPortal;
    /** Phantom: the last tick's {@link #timeInPortal}. */
    @Deprecated
    public float prevTimeInPortal;

    public static float mcc$get$timeInPortal(EntityPlayerSP p) {
        return p.mcc$player() instanceof net.minecraft.client.player.LocalPlayer l ? l.spinningEffectIntensity : 0.0F;
    }

    public static void mcc$set$timeInPortal(EntityPlayerSP p, float v) {
        if (p.mcc$player() instanceof net.minecraft.client.player.LocalPlayer l) l.spinningEffectIntensity = v;
    }

    public static float mcc$get$prevTimeInPortal(EntityPlayerSP p) {
        return p.mcc$player() instanceof net.minecraft.client.player.LocalPlayer l ? l.oSpinningEffectIntensity : 0.0F;
    }

    public static void mcc$set$prevTimeInPortal(EntityPlayerSP p, float v) {
        if (p.mcc$player() instanceof net.minecraft.client.player.LocalPlayer l) l.oSpinningEffectIntensity = v;
    }

    /** Phantom: how far the horse jump bar is charged (read only in the modern player; a write is dropped). */
    @Deprecated
    public float horseJumpPower;

    public static float mcc$get$horseJumpPower(EntityPlayerSP p) {
        return p.mcc$player() instanceof net.minecraft.client.player.LocalPlayer l ? l.getJumpRidingScale() : 0.0F;
    }

    public static void mcc$set$horseJumpPower(EntityPlayerSP p, float v) {
        // the modern player charges it from the jump key itself
    }

    // 1.7.10's first-person arm sway (the lagging copy of the view angles the held item swings by), read from the modern
    // player's xBob/yBob: Thaumcraft's Thaumometer undoes the sway with them, and with zeros it tilted by a tenth of the
    // player's pitch and yaw
    public static float mcc$get$renderArmPitch(EntityPlayerSP p) {
        return p.mcc$player() instanceof net.minecraft.client.player.LocalPlayer l ? l.xBob : 0.0F;
    }

    public static void mcc$set$renderArmPitch(EntityPlayerSP p, float v) {
        if (p.mcc$player() instanceof net.minecraft.client.player.LocalPlayer l) l.xBob = v;
    }

    public static float mcc$get$prevRenderArmPitch(EntityPlayerSP p) {
        return p.mcc$player() instanceof net.minecraft.client.player.LocalPlayer l ? l.xBobO : 0.0F;
    }

    public static void mcc$set$prevRenderArmPitch(EntityPlayerSP p, float v) {
        if (p.mcc$player() instanceof net.minecraft.client.player.LocalPlayer l) l.xBobO = v;
    }

    public static float mcc$get$renderArmYaw(EntityPlayerSP p) {
        return p.mcc$player() instanceof net.minecraft.client.player.LocalPlayer l ? l.yBob : 0.0F;
    }

    public static void mcc$set$renderArmYaw(EntityPlayerSP p, float v) {
        if (p.mcc$player() instanceof net.minecraft.client.player.LocalPlayer l) l.yBob = v;
    }

    public static float mcc$get$prevRenderArmYaw(EntityPlayerSP p) {
        return p.mcc$player() instanceof net.minecraft.client.player.LocalPlayer l ? l.yBobO : 0.0F;
    }

    public static void mcc$set$prevRenderArmYaw(EntityPlayerSP p, float v) {
        if (p.mcc$player() instanceof net.minecraft.client.player.LocalPlayer l) l.yBobO = v;
    }

    /** As in 1.7.10 the client shows the given stack, whatever hand or slot it came from. */
    @Override
    public void displayGUIBook(legacyconnector.v1_7_10.net.minecraft.item.ItemStack book) {
        if (book == null) return;
        var item = book.getItem();
        boolean unsigned = item == legacyconnector.v1_7_10.net.minecraft.init.Items.writable_book;
        if (unsigned || item == legacyconnector.v1_7_10.net.minecraft.init.Items.written_book) {
            legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().displayGuiScreen(
                    new legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreenBook(this, book, unsigned));
        }
    }

    @Override
    public void closeScreen() {
        mcc$player().closeContainer();
    }

    /**
     * 1.7.10 turned the keyboard input into the living entity's movement here every tick. The modern player already moves
     * by its input; a mod calling it (a player subclass chaining to super) gets the input copied over again.
     */
    public void updateEntityActionState() {
        // inside a coremod's override (swap slot): the modern serverAiStep copies the input into the move fields and the jump flag first
        if (mcc$forwardActionState()) mcc$syncInput();
        else if (mcc$player() instanceof net.minecraft.client.player.LocalPlayer local && GameInput.there(local)) {
            // a mod's own onLivingUpdate that never calls the game's: what it made of the input counts, and the game's step does the rest (jump flag, arm sway)
            GameInput.write(movementInput, local);
            try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(local, org.kylebeep.legacyconnector.core.swap.SwapSlot.ACTION_STATE)) {
                ((org.kylebeep.legacyconnector.mixin.LivingEntityServerAiStepInvoker) local).legacyconnector$serverAiStep();
            }
            return;
        }
        mcc$set$moveStrafing(this, movementInput.moveStrafe);
        mcc$set$moveForward(this, movementInput.moveForward);
    }

<<<<<<< ours
=======
    private boolean mcc$sneakRead;

    /** 1.7.10 answered what {@link #movementInput} says: what a mod wrote there counts at once, not only when the game takes the keys over. */
    @Override
    public boolean isSneaking() {
        if (movementInput != null && movementInput.sneak != mcc$sneakRead) return movementInput.sneak && !isPlayerSleeping();
        return super.isSneaking();
    }

    /**
     * The client player's own rule (1.7.10's {@code EntityPlayerSP}): 0.1 a tick towards the nearest side with room, and only when full blocks fill the whole
     * place it stands in. The game does this inside its own living update; a mod's player class that runs a copy of that calls it here (Galacticraft's
     * where there is no gravity). Always false, as there. One difference on purpose: 1.7.10 looked at the blocks one further south and took a side that was
     * blocked; 1.12.2 and today's game take an open one, and so does this.
     */
    @Override
    public boolean pushOutOfBlocks(double x, double y, double z) {
        var m = mcc$player();
        if (m == null || m.noPhysics) return false;
        var level = m.level();
        var at = net.minecraft.core.BlockPos.containing(x, y, z);
        var side = mcc$wayOut(p -> level.getBlockState(p).isRedstoneConductor(level, p), at, x - at.getX(), z - at.getZ(), Math.max(Math.round(m.getBbHeight()), 1));
        if (side == null) return false;
        if (side.getAxis() == net.minecraft.core.Direction.Axis.X) mcc$set$motionX(this, 0.1F * side.getStepX());
        else mcc$set$motionZ(this, 0.1F * side.getStepZ());
        return false;
    }

    /** The nearest of the four sides that is open over {@code height} blocks; null when the place itself has room, or no side has. */
    static net.minecraft.core.Direction mcc$wayOut(java.util.function.Predicate<net.minecraft.core.BlockPos> full, net.minecraft.core.BlockPos at, double inX, double inZ, int height) {
        for (int up = 0; up < height; up++) if (!full.test(at.above(up))) return null;
        net.minecraft.core.Direction best = null;
        double nearest = 9999.0D;
        for (var side : new net.minecraft.core.Direction[] {net.minecraft.core.Direction.WEST, net.minecraft.core.Direction.EAST, net.minecraft.core.Direction.NORTH,
                net.minecraft.core.Direction.SOUTH}) {
            double along = side.getAxis() == net.minecraft.core.Direction.Axis.X ? inX : inZ;
            double way = side.getAxisDirection() == net.minecraft.core.Direction.AxisDirection.POSITIVE ? 1.0D - along : along;
            if (way < nearest && mcc$open(full, at.relative(side), height)) {
                nearest = way;
                best = side;
            }
        }
        return best;
    }

    private static boolean mcc$open(java.util.function.Predicate<net.minecraft.core.BlockPos> full, net.minecraft.core.BlockPos at, int height) {
        for (int up = 0; up < height; up++) if (full.test(at.above(up))) return false;
        return true;
    }

>>>>>>> theirs
    /** Copies the modern keyboard input into {@link #movementInput}, which legacy code reads as plain fields. */
    public void mcc$syncInput() {
        if (mcc$player() instanceof net.minecraft.client.player.LocalPlayer local) GameInput.read(local, movementInput);
    }

    /**
     * The game's input, in a class of its own: a dedicated server loads this player class too (the bridge names it), and when a coremod of the pack changes it
     * its frames are computed anew, which asked for the client's {@code Input} there and failed for every player.
     */
    private static final class GameInput {
        static boolean there(net.minecraft.client.player.LocalPlayer player) {
            return player.input != null;
        }

        static void read(net.minecraft.client.player.LocalPlayer player, legacyconnector.v1_7_10.net.minecraft.util.MovementInput to) {
            var in = player.input;
            to.moveForward = in.forwardImpulse;
            to.moveStrafe = in.leftImpulse;
            to.jump = in.jumping;
            to.sneak = org.kylebeep.legacyconnector.core.client.RidersSneak.held(in);
        }

        /** The other way round: {@link #movementInput} into the game's input. */
        static void write(legacyconnector.v1_7_10.net.minecraft.util.MovementInput from, net.minecraft.client.player.LocalPlayer player) {
            var in = player.input;
            in.forwardImpulse = from.moveForward;
            in.leftImpulse = from.moveStrafe;
            in.jumping = from.jump;
            org.kylebeep.legacyconnector.core.client.RidersSneak.set(in, from.sneak);
        }
    }

    /**
     * Has a mod's own {@link #movementInput} read the keys, as {@code onLivingUpdate} did, and gives the game what it decided. {@code slow}: the game slows
     * the player to {@code speed} (sneaking, crawling, by an attribute); an input of 1.7.10 slowed itself to 0.3 while its sneak key was down. False when
     * the input is the game's.
     */
    public boolean mcc$steer(net.minecraft.client.player.Input in, boolean slow, float speed) {
        MovementInput own = movementInput;
        if (own == null || own.getClass() == MovementInput.class || own.getClass() == legacyconnector.v1_7_10.net.minecraft.util.MovementInputFromOptions.class) return false;
        own.updatePlayerMoveState();
        float share = !slow ? 1.0F : own.sneak ? speed / 0.3F : speed;
        in.forwardImpulse = own.moveForward * share;
        in.leftImpulse = own.moveStrafe * share;
        in.jumping = own.jump;
        in.shiftKeyDown = own.sneak;
        return true;
    }

    // Members125 batch 1

    /** 1.2.5 {@code ClientPlayerEntity.sendChat(text)}: sends a chat line (or, starting with a slash, a command) to the server. */
    public void mcc125$sendChat(String text) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientNetwork1710.chat(text);
    }

    /** 1.0 {@code getPlayerArmorValue()}: the armour the bar above the hearts shows (0 to 20). */
    public int mcc125$getDisplayArmorProtection() {
        return getTotalArmorValue();
    }

    /** The health the server told: less than before shows as a hit of that much, more is taken over. */
    public void setPlayerSPHealth(float health) {
        float lost = getHealth() - health;
        if (lost <= 0.0F) {
            setHealth(health);
            if (lost < 0.0F) mcc$set$hurtResistantTime(this, mcc$get$maxHurtResistantTime(this) / 2);
        } else {
            mcc$set$lastDamage(this, lost);
            setHealth(getHealth());
            mcc$set$hurtResistantTime(this, mcc$get$maxHurtResistantTime(this));
            damageEntity(legacyconnector.v1_7_10.net.minecraft.util.DamageSource.generic, lost);
            mcc$set$maxHurtTime(this, 10);
            mcc$set$hurtTime(this, 10);
        }
    }
}
