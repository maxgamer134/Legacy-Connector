package legacyconnector.v1_12_2.net.minecraft.entity.item;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.EntityDataManager;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/**
 * 1.12.2 boat. A view (and {@code new EntityBoat(world, x, y, z)}) is a modern boat: type, damage, hurt time and direction, paddles read
 * and change the modern one, which floats and steers as usual. A mod's subclass keeps the 1.12 state and gets the parts of the 1.12 boat it
 * inherits: boarding, a solid hull, floating, gliding and the rider's paddling. Its damage, rocking, wood and paddles are synced data, as in 1.12.2.
 */
public class EntityBoat extends Entity {
    private static final DataParameter<Integer> TIME_SINCE_HIT =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityBoat.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.vehicle.VehicleEntity.class, "DATA_ID_HURT");
    private static final DataParameter<Integer> FORWARD_DIRECTION =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityBoat.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.vehicle.VehicleEntity.class, "DATA_ID_HURTDIR");
    private static final DataParameter<Float> DAMAGE_TAKEN =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityBoat.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.FLOAT, net.minecraft.world.entity.vehicle.VehicleEntity.class, "DATA_ID_DAMAGE");
    private static final DataParameter<Integer> BOAT_TYPE =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.game(EntityBoat.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.vehicle.Boat.class,
                    (v, m) -> v.getBoatType().ordinal(),
                    (v, m, value) -> v.setBoatType(Type.byId(value)));
    @SuppressWarnings("unchecked")
    private static final DataParameter<Boolean>[] DATA_ID_PADDLE = new DataParameter[] {
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityBoat.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BOOLEAN, net.minecraft.world.entity.vehicle.Boat.class, "DATA_ID_PADDLE_LEFT"),
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityBoat.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BOOLEAN, net.minecraft.world.entity.vehicle.Boat.class, "DATA_ID_PADDLE_RIGHT")};
    @Deprecated
    public Status status;
    @Deprecated
    public Status previousStatus;
    /** The status of this tick and of the one before, for a mod's boat ({@link #mcc$get$status}). */
    private Status mcc$now;
    private Status mcc$before;
    public float outOfControlTicks;
    public float[] paddlePositions = new float[2];
    // the 1.12 boat's private state: subclasses that tune the boat (IC2's) reach it by reflection and need the fields to exist
    private float momentum;
    private double lastYd;
    private double waterLevel;
    private float boatGlide;
    private float deltaRotation;
    private boolean leftInputDown;
    private boolean rightInputDown;
    private boolean forwardInputDown;
    private boolean backInputDown;
    private int lerpSteps;
    private double lerpX;
    private double lerpY;
    private double lerpZ;
    private double lerpYaw;
    private double lerpPitch;

    public EntityBoat(World world) {
        super(world);
        mcc$set$preventEntitySpawning(this, true);
        mcc$kindSize(1.375F, 0.5625F);
    }

    public EntityBoat(World world, double x, double y, double z) {
        this(world);
        setPosition(x, y, z);
        mcc$set$motionX(this, 0.0D);
        mcc$set$motionY(this, 0.0D);
        mcc$set$motionZ(this, 0.0D);
        mcc$set$prevPosX(this, x);
        mcc$set$prevPosY(this, y);
        mcc$set$prevPosZ(this, z);
    }

    protected EntityBoat(net.minecraft.world.entity.Entity modern) {
        super(modern);
    }

    private static final java.lang.reflect.Method MCC$TICK_LERP = mcc$method(net.minecraft.world.entity.vehicle.Boat.class, "tickLerp");
    private static final java.lang.reflect.Method MCC$CONTROL = mcc$method(net.minecraft.world.entity.vehicle.Boat.class, "controlBoat");
    private static final java.lang.reflect.Method MCC$FLOAT = mcc$method(net.minecraft.world.entity.vehicle.Boat.class, "floatBoat");

    private boolean mcc$invoke(java.lang.reflect.Method method) {
        var b = mcc$boat();
        if (b == null || method == null) return false;
        try {
            method.invoke(b);
            return true;
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    /** Steps towards the position and rotation the server sent, in ten ticks. */
    protected void tickLerp() {
        if (mcc$invoke(MCC$TICK_LERP) || !mcc$hosted() || lerpSteps <= 0 || canPassengerSteer()) return;
        double x = mcc$x() + (lerpX - mcc$x()) / lerpSteps;
        double y = mcc$y() + (lerpY - mcc$y()) / lerpSteps;
        double z = mcc$z() + (lerpZ - mcc$z()) / lerpSteps;
        float yaw = mcc$get$rotationYaw(this), pitch = mcc$get$rotationPitch(this);
        yaw = (float) (yaw + legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.wrapDegrees(lerpYaw - yaw) / lerpSteps);
        pitch = (float) (pitch + (lerpPitch - pitch) / lerpSteps);
        --lerpSteps;
        setPosition(x, y, z);
        setRotation(yaw, pitch);
    }

    @Override
    public void setPositionAndRotationDirect(double x, double y, double z, float yaw, float pitch, int increments, boolean teleport) {
        if (!mcc$hosted()) {
            super.setPositionAndRotationDirect(x, y, z, yaw, pitch, increments, teleport);
            return;
        }
        lerpX = x;
        lerpY = y;
        lerpZ = z;
        lerpYaw = yaw;
        lerpPitch = pitch;
        lerpSteps = 10;
    }

    /** What the boat is on its way to (x, y, z, yaw, pitch), or where it is when it has arrived. */
    public final double mcc$bound(int which, double now) {
        if (lerpSteps <= 0) return now;
        return switch (which) {
            case 0 -> lerpX;
            case 1 -> lerpY;
            case 2 -> lerpZ;
            case 3 -> lerpYaw;
            default -> lerpPitch;
        };
    }

    /** The keys of the player aboard, told each tick by the client. */
    public void updateInputs(boolean left, boolean right, boolean forward, boolean back) {
        var b = mcc$boat();
        if (b != null) b.setInput(left, right, forward, back);
        leftInputDown = left;
        rightInputDown = right;
        forwardInputDown = forward;
        backInputDown = back;
    }

    /** Applies the paddling input of the controlling passenger (the modern boat's controls). */
    protected void controlBoat() {
        if (mcc$invoke(MCC$CONTROL) || !mcc$hosted() || !isBeingRidden()) return;
        float thrust = 0.0F;
        if (leftInputDown) deltaRotation -= 1.0F;
        if (rightInputDown) deltaRotation += 1.0F;
        if (rightInputDown != leftInputDown && !forwardInputDown && !backInputDown) thrust += 0.005F;
        float yaw = mcc$get$rotationYaw(this) + deltaRotation;
        mcc$set$rotationYaw(this, yaw);
        if (forwardInputDown) thrust += 0.04F;
        if (backInputDown) thrust -= 0.005F;
        mcc$set$motionX(this, mcc$get$motionX(this) + legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sin(-yaw * 0.017453292F) * thrust);
        mcc$set$motionZ(this, mcc$get$motionZ(this) + legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.cos(yaw * 0.017453292F) * thrust);
        setPaddleState(rightInputDown && !leftInputDown || forwardInputDown, leftInputDown && !rightInputDown || forwardInputDown);
    }

    /** Buoyancy, gravity and drag of the boat for its status (in water, under water, on land, in air). */
    protected void updateMotion() {
        if (mcc$invoke(MCC$FLOAT) || !mcc$hosted()) return;
        double gravity = hasNoGravity() ? 0.0D : -0.03999999910593033D;
        double lift = 0.0D;
        float height = mcc$get$height(this);
        momentum = 0.05F;
        if (mcc$before == Status.IN_AIR && mcc$now != Status.IN_AIR && mcc$now != Status.ON_LAND) { // it lands in water: on the surface at once
            waterLevel = getEntityBoundingBox().minY + height;
            setPosition(mcc$x(), getWaterLevelAbove() - height + 0.101D, mcc$z());
            mcc$set$motionY(this, 0.0D);
            lastYd = 0.0D;
            mcc$now = Status.IN_WATER;
            return;
        }
        if (mcc$now == Status.IN_WATER) {
            lift = (waterLevel - getEntityBoundingBox().minY) / height;
            momentum = 0.9F;
        } else if (mcc$now == Status.UNDER_FLOWING_WATER) {
            gravity = -7.0E-4D;
            momentum = 0.9F;
        } else if (mcc$now == Status.UNDER_WATER) {
            lift = 0.009999999776482582D;
            momentum = 0.45F;
        } else if (mcc$now == Status.IN_AIR) {
            momentum = 0.9F;
        } else if (mcc$now == Status.ON_LAND) {
            momentum = boatGlide;
            if (getControllingPassenger() instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer) boatGlide /= 2.0F;
        }
        mcc$set$motionX(this, mcc$get$motionX(this) * momentum);
        mcc$set$motionZ(this, mcc$get$motionZ(this) * momentum);
        deltaRotation *= momentum;
        double motionY = mcc$get$motionY(this) + gravity;
        if (lift > 0.0D) motionY = (motionY + lift * 0.06153846016296973D) * 0.75D;
        mcc$set$motionY(this, motionY);
    }

    private net.minecraft.world.entity.vehicle.Boat mcc$boat() {
        return !mcc$hosted() && mcc$entity instanceof net.minecraft.world.entity.vehicle.Boat b ? b : null;
    }

    public static Status mcc$get$status(EntityBoat e) {
        return e.mcc$hosted() && e.mcc$now != null ? e.mcc$now : e.mcc$base$getBoatStatus();
    }

    public static void mcc$set$status(EntityBoat e, Status v) {
        if (e.mcc$hosted()) e.mcc$now = v;
    }

    public static Status mcc$get$previousStatus(EntityBoat e) {
        return e.mcc$hosted() ? e.mcc$before : e.mcc$base$getBoatStatus();
    }

    public static void mcc$set$previousStatus(EntityBoat e, Status v) {
        if (e.mcc$hosted()) e.mcc$before = v;
    }

    @Override
    protected void entityInit() {
        var data = getDataManager();
        data.register(TIME_SINCE_HIT, 0);
        data.register(FORWARD_DIRECTION, 1);
        data.register(DAMAGE_TAKEN, 0.0F);
        data.register(BOAT_TYPE, Type.OAK.ordinal());
        for (var paddle : DATA_ID_PADDLE) data.register(paddle, false);
    }

    @Override
    public void onUpdate() {
        var m = mcc$entity;
        if (!mcc$hosted() || m == null) {
            super.onUpdate();
            return;
        }
        World world = mcc$get$world(this);
        mcc$before = mcc$now;
        mcc$now = getBoatStatus();
        outOfControlTicks = mcc$now == Status.UNDER_WATER || mcc$now == Status.UNDER_FLOWING_WATER ? outOfControlTicks + 1.0F : 0.0F;
        if (!world.isRemote && outOfControlTicks >= org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesLimits1122.boatLimit(org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesLimits1122.BOAT_THROWS_OUT, this, 60.0F)) removePassengers();
        if (getTimeSinceHit() > 0) setTimeSinceHit(getTimeSinceHit() - 1);
        if (getDamageTaken() > 0.0F) setDamageTaken(getDamageTaken() - 1.0F);
        super.onUpdate();
        tickLerp();
        // the side that steers it (the rider's client, else the server) moves it, the other follows
        if (canPassengerSteer()) {
            var aboard = getPassengers();
            if (aboard.isEmpty() || !(aboard.get(0) instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer)) setPaddleState(false, false);
            updateMotion();
            if (world.isRemote) {
                controlBoat();
                world.sendPacketToServer(new legacyconnector.v1_12_2.net.minecraft.network.play.client.CPacketSteerBoat(getPaddleState(0), getPaddleState(1)));
            }
            move(legacyconnector.v1_12_2.net.minecraft.entity.MoverType.SELF, mcc$get$motionX(this), mcc$get$motionY(this), mcc$get$motionZ(this));
        } else {
            mcc$set$motionX(this, 0.0D);
            mcc$set$motionY(this, 0.0D);
            mcc$set$motionZ(this, 0.0D);
        }
        mcc$turnPaddles();
        doBlockCollisions();
        mcc$meet();
    }

    /** What it touches: a small mob gets in while there is room and no player steers, everything else is pushed. */
    private void mcc$meet() {
        var world = mcc$get$world(this);
        java.util.List<?> near = world.getEntitiesInAABBexcluding(this, getEntityBoundingBox().grow(0.20000000298023224D, -0.009999999776482582D, 0.20000000298023224D),
                legacyconnector.v1_12_2.net.minecraft.util.EntitySelectors.getTeamCollisionPredicate(this));
        if (near.isEmpty()) return;
        boolean takes = !world.isRemote && !(getControllingPassenger() instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer);
        for (Object o : near) {
            Entity other = (Entity) o;
            if (other.isPassenger(this)) continue;
            if (takes && getPassengers().size() < 2 && !other.isRiding() && mcc$get$width(other) < mcc$get$width(this)
                    && other instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase
                    && !(other instanceof legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityWaterMob)
                    && !(other instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer)) other.startRiding(this);
            else applyEntityCollision(other);
        }
    }

    /** A boat has two seats. */
    @Override
    protected boolean canFitPassenger(Entity passenger) {
        return getPassengers().size() < 2;
    }

    /** What stands on the boat is not pushed off it, and another boat only from the side. */
    @Override
    public void applyEntityCollision(Entity other) {
        if (!mcc$hosted() || other == null) {
            super.applyEntityCollision(other);
            return;
        }
        var its = other.getEntityBoundingBox();
        var own = getEntityBoundingBox();
        if (other instanceof EntityBoat ? its.minY < own.maxY : its.minY <= own.minY) super.applyEntityCollision(other);
    }

    /**
     * The last part of 1.12's update: a rowing paddle goes round in 16 ticks and is heard once a round, one at rest starts anew. Without it the renderer went
     * over the same sixteenth every tick, a paddle that trembles.
     */
    private void mcc$turnPaddles() {
        for (int side = 0; side < 2; side++) {
            float now = mcc$turned(paddlePositions[side], getPaddleState(side));
            if (now != 0.0F && !isSilent() && mcc$dips(paddlePositions[side])) mcc$paddleSound(side);
            paddlePositions[side] = now;
        }
    }

    static float mcc$turned(float position, boolean rowing) {
        return rowing ? (float) (position + Math.PI / 8.0D) : 0.0F;
    }

    static boolean mcc$dips(float position) {
        return position % (2.0D * Math.PI) <= Math.PI / 4.0D && (position + Math.PI / 8.0D) % (2.0D * Math.PI) >= Math.PI / 4.0D;
    }

    private void mcc$paddleSound(int side) {
        var level = mcc$entity.level();
        var sound = getPaddleSound();
        if (sound == null || !level.isClientSide) return;
        var look = mcc$entity.getViewVector(1.0F);
        double x = side == 1 ? -look.z : look.z, z = side == 1 ? look.x : -look.x;
        level.playLocalSound(mcc$entity.getX() + x, mcc$entity.getY(), mcc$entity.getZ() + z, sound.mcc$event(), mcc$entity.getSoundSource(), 1.0F,
                0.8F + 0.4F * level.random.nextFloat(), false);
    }

    @Override
    public boolean processInitialInteract(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player,
            legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        if (!mcc$hosted() || player == null || player.isSneaking()) return false;
        if (!mcc$entity.level().isClientSide && outOfControlTicks < org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesLimits1122.boatLimit(org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesLimits1122.BOAT_TAKES_NOBODY, this, 60.0F)) player.startRiding(this);
        return true;
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB getCollisionBoundingBox() {
        return getEntityBoundingBox();
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB getCollisionBox(Entity other) {
        return other != null && other.canBePushed() ? other.getEntityBoundingBox() : null;
    }

    @Override
    public void updatePassenger(Entity passenger) {
        if (!mcc$hosted() || passenger == null || passenger.mcc$entity == null) {
            super.updatePassenger(passenger);
            return;
        }
        // with two aboard the first sits in front, the other behind; an animal a little further on
        var aboard = getPassengers();
        boolean animal = passenger instanceof legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityAnimal;
        float ahead = 0.0F;
        if (aboard.size() > 1) {
            ahead = aboard.indexOf(passenger) == 0 ? 0.2F : -0.6F;
            if (animal) ahead = (float) (ahead + 0.2D);
        }
        double height = (float) ((mcc$get$isDead(this) ? 0.009999999776482582D : getMountedYOffset()) + passenger.getYOffset());
        var seat = new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d(ahead, 0.0D, 0.0D).rotateYaw(-mcc$get$rotationYaw(this) * 0.017453292F - 1.5707964F);
        passenger.mcc$entity.setPos(mcc$entity.getX() + seat.x, mcc$entity.getY() + height, mcc$entity.getZ() + seat.z);
        passenger.mcc$entity.setYRot(passenger.mcc$entity.getYRot() + deltaRotation);
        passenger.setRotationYawHead(passenger.getRotationYawHead() + deltaRotation);
        applyYawToEntity(passenger);
        if (animal && aboard.size() > 1) {
            int across = passenger.getEntityId() % 2 == 0 ? 90 : 270;
            passenger.setRenderYawOffset(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.mcc$get$renderYawOffset(
                    (legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase) passenger) + across);
            passenger.setRotationYawHead(passenger.getRotationYawHead() + across);
        }
    }

    /** Whether a mod's block says itself that the box is in its water (Forge's {@code isAABBInsideMaterial}). */
    private boolean mcc$ownWater(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos at, legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB box) {
        return level.getBlockState(at).getBlock() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block own
                && Boolean.TRUE.equals(own.legacy().isAABBInsideMaterial(mcc$get$world(this), new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(at.getX(), at.getY(), at.getZ()),
                        box, legacyconnector.v1_12_2.net.minecraft.block.material.Material.WATER));
    }

    /** The surface of the water in a block, or NaN when none is there that carries boats: a mod's block may say so itself (Forge). */
    private double mcc$surface(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos at, legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB box) {
        var state = level.getBlockState(at);
        if (state.getBlock() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block own) {
            var water = legacyconnector.v1_12_2.net.minecraft.block.material.Material.WATER;
            var pos = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(at.getX(), at.getY(), at.getZ());
            World world = mcc$get$world(this);
            Boolean inside = own.legacy().isAABBInsideMaterial(world, pos, box, water);
            if (inside != null) {
                return inside ? at.getY() + own.legacy().getBlockLiquidHeight(world, pos, org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(state), water) : Double.NaN;
            }
        }
        var fluid = mcc$water(level, at);
        if (!fluid.is(net.minecraft.tags.FluidTags.WATER) && !org.kylebeep.legacyconnector.v1_12_2.bridge.FluidBridge1122.carriesBoats(fluid)) return Double.NaN;
        // a 1.7.10 mod's liquid holds no fluid of the game, so the game does not know that one lies on another (getBlockLiquidHeight: then it is full)
        if (state.getFluidState().isEmpty()) return at.getY() + (mcc$water(level, at.above()).isEmpty() ? fluid.getOwnHeight() : 1.0F);
        return at.getY() + fluid.getHeight(level, at);
    }

    /** What a boat finds in a block: 1.12.2 went by the material, so a 1.7.10 mod's liquid of the water material is water as well. */
    private static net.minecraft.world.level.material.FluidState mcc$water(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos at) {
        var state = level.getBlockState(at);
        return org.kylebeep.legacyconnector.v1_7_10.bridge.BoatWater1710.seen(state, state.getFluidState());
    }

    /** The surface above the hull, up to where it fell from in this tick: the first layer that is not full. */
    public float getWaterLevelAbove() {
        var level = mcc$entity.level();
        var box = getEntityBoundingBox();
        int top = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.ceil(box.maxY - lastYd);
        var at = new net.minecraft.core.BlockPos.MutableBlockPos();
        layers:
        for (int y = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(box.maxY); y < top; ++y) {
            float highest = 0.0F;
            for (int x = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(box.minX); x < legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.ceil(box.maxX); ++x) {
                for (int z = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(box.minZ); z < legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.ceil(box.maxZ); ++z) {
                    double surface = mcc$surface(level, at.set(x, y, z), new legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB(x, y, z, x + 1.0D, y + 1.0D, z + 1.0D));
                    if (surface == surface) highest = Math.max(highest, (float) (surface - y));
                    if (highest >= 1.0F) continue layers;
                }
            }
            return y + highest;
        }
        return top + 1;
    }

    /** Whether the bottom of the hull is in water; {@link #waterLevel} is then its surface. */
    private boolean checkInWater() {
        var level = mcc$entity.level();
        var box = getEntityBoundingBox();
        waterLevel = -Double.MAX_VALUE; // 1.12.2 had the smallest number above zero here: no water lay below its world
        boolean in = false;
        var at = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int x = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(box.minX); x < legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.ceil(box.maxX); ++x) {
            for (int y = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(box.minY); y < legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.ceil(box.minY + 0.001D); ++y) {
                for (int z = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(box.minZ); z < legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.ceil(box.maxZ); ++z) {
                    double surface = mcc$surface(level, at.set(x, y, z), box);
                    if (surface != surface) continue;
                    surface = (float) surface;
                    waterLevel = Math.max(surface, waterLevel);
                    in |= box.minY < surface;
                }
            }
        }
        return in;
    }

    /** Under water when the top of the hull is, null when it is not. */
    private Status getUnderwaterStatus() {
        var level = mcc$entity.level();
        var box = getEntityBoundingBox();
        double top = box.maxY + 0.001D;
        boolean under = false;
        var at = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int x = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(box.minX); x < legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.ceil(box.maxX); ++x) {
            for (int y = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(box.maxY); y < legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.ceil(top); ++y) {
                for (int z = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(box.minZ); z < legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.ceil(box.maxZ); ++z) {
                    double surface = mcc$surface(level, at.set(x, y, z), box);
                    // a mod's block that says the hull is in its water counts with any height, and as flowing water
                    if (mcc$ownWater(level, at, box) && surface - y > 0.0D) return Status.UNDER_FLOWING_WATER;
                    if (!(top < (float) surface)) continue;
                    if (!mcc$water(level, at).isSource()) return Status.UNDER_FLOWING_WATER;
                    under = true;
                }
            }
        }
        return under ? Status.UNDER_WATER : null;
    }

    @Override
    protected boolean canTriggerWalking() {
        return false;
    }

    @Override
    public boolean canBeCollidedWith() {
        return !mcc$get$isDead(this);
    }

    /**
     * A hit on a mod's boat: it rocks and takes ten times the damage; past 40 (at once for a creative player) it breaks and drops
     * {@link #getItemBoat} (nothing for a creative player). A shot fired by one of its riders passes. A game boat takes the hit itself.
     */
    @Override
    public boolean attackEntityFrom(legacyconnector.v1_12_2.net.minecraft.util.DamageSource source, float amount) {
        if (!mcc$hosted()) return super.attackEntityFrom(source, amount);
        if (isEntityInvulnerable(source)) return false;
        if (mcc$entity.level().isClientSide || mcc$get$isDead(this)) return true;
        Entity attacker = source == null ? null : source.getTrueSource();
        if (attacker != null && source.getImmediateSource() != attacker && isPassenger(attacker)) return false;
        setForwardDirection(-getForwardDirection());
        setTimeSinceHit(10);
        markVelocityChanged();
        setDamageTaken(getDamageTaken() + amount * 10.0F);
        boolean creative = attacker instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer p && p.isCreative();
        if (!creative && getDamageTaken() <= 40.0F) return true;
        if (!creative && mcc$entity.level().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOENTITYDROPS)) {
            var item = getItemBoat();
            if (item != null) entityDropItem(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(item), 0.0F);
        }
        setDead();
        return true;
    }

    @Override
    public boolean canBePushed() {
        return true;
    }

    @Override
    public double getMountedYOffset() {
        return -0.1D;
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.SoundCategory getSoundCategory() {
        return legacyconnector.v1_12_2.net.minecraft.util.SoundCategory.NEUTRAL;
    }

    public void setDamageTaken(float damage) {
        var b = mcc$boat();
        if (b != null) b.setDamage(damage);
        else getDataManager().set(DAMAGE_TAKEN, damage);
    }

    public float getDamageTaken() {
        var b = mcc$boat();
        return b != null ? b.getDamage() : getDataManager().get(DAMAGE_TAKEN);
    }

    public void setTimeSinceHit(int time) {
        var b = mcc$boat();
        if (b != null) b.setHurtTime(time);
        else getDataManager().set(TIME_SINCE_HIT, time);
    }

    public int getTimeSinceHit() {
        var b = mcc$boat();
        return b != null ? b.getHurtTime() : getDataManager().get(TIME_SINCE_HIT);
    }

    public void setForwardDirection(int direction) {
        var b = mcc$boat();
        if (b != null) b.setHurtDir(direction);
        else getDataManager().set(FORWARD_DIRECTION, direction);
    }

    public int getForwardDirection() {
        var b = mcc$boat();
        return b != null ? b.getHurtDir() : getDataManager().get(FORWARD_DIRECTION);
    }

    public void setBoatType(Type type) {
        if (type == null) return;
        var b = mcc$boat();
        if (b != null && type == getBoatType()) return; // a boat of a wood 1.12.2 did not know reads as one it did
        if (b != null) b.setVariant(type.mcc$modern());
        else getDataManager().set(BOAT_TYPE, type.ordinal());
    }

    public Type getBoatType() {
        var b = mcc$boat();
        return b != null ? Type.mcc$of(b.getVariant()) : Type.byId(getDataManager().get(BOAT_TYPE));
    }

    public void setPaddleState(boolean left, boolean right) {
        var b = mcc$boat();
        if (b != null) {
            b.setPaddleState(left, right);
            return;
        }
        getDataManager().set(DATA_ID_PADDLE[0], left);
        getDataManager().set(DATA_ID_PADDLE[1], right);
    }

    /** How far a paddle has turned, interpolated between ticks (0 when it is not rowing). */
    public float getRowingTime(int paddle, float partialTicks) {
        return getPaddleState(paddle)
                ? (float) legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.clampedLerp(paddlePositions[paddle] - 0.39269909262657166D, paddlePositions[paddle], partialTicks)
                : 0.0F;
    }

    public boolean getPaddleState(int side) {
        var b = mcc$boat();
        return b != null ? b.getPaddleState(side) : getDataManager().get(DATA_ID_PADDLE[side]) && getControllingPassenger() != null;
    }

    public Status getBoatStatus() {
        return mcc$base$getBoatStatus();
    }

    /** The value of {@link #getBoatStatus()}, for the phantom field accessor (mods override the getter to read the field). */
    private Status mcc$base$getBoatStatus() {
        var m = mcc$entity;
        if (m == null) return Status.ON_LAND;
        if (mcc$hosted()) {
            Status under = getUnderwaterStatus();
            if (under != null) {
                waterLevel = getEntityBoundingBox().maxY;
                return under;
            }
            if (checkInWater()) return Status.IN_WATER;
            float glide = getBoatGlide();
            if (glide <= 0.0F) return Status.IN_AIR;
            boatGlide = glide;
            return Status.ON_LAND;
        }
        if (m.isUnderWater()) return m.level().getFluidState(m.blockPosition().above()).isSource() ? Status.UNDER_WATER : Status.UNDER_FLOWING_WATER;
        if (m.isInWater()) return Status.IN_WATER;
        return m.onGround() ? Status.ON_LAND : Status.IN_AIR;
    }


    /** The boat item of its wood. */
    public legacyconnector.v1_12_2.net.minecraft.item.Item getItemBoat() {
        String name = switch (getBoatType()) {
            case SPRUCE -> "spruce_boat";
            case BIRCH -> "birch_boat";
            case JUNGLE -> "jungle_boat";
            case ACACIA -> "acacia_boat";
            case DARK_OAK -> "dark_oak_boat";
            default -> "boat";
        };
        return legacyconnector.v1_12_2.net.minecraft.item.Item.getByNameOrId("minecraft:" + name);
    }

    protected legacyconnector.v1_12_2.net.minecraft.util.SoundEvent getPaddleSound() {
        Status s = getBoatStatus();
        var sound = s == Status.IN_WATER || s == Status.UNDER_WATER || s == Status.UNDER_FLOWING_WATER ? net.minecraft.sounds.SoundEvents.BOAT_PADDLE_WATER
                : s == Status.ON_LAND ? net.minecraft.sounds.SoundEvents.BOAT_PADDLE_LAND : null;
        return org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy(sound);
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        if (mcc$boat() == null) tag.setString("Type", getBoatType().getName());
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        if (mcc$boat() == null && tag.hasKey("Type", 8)) setBoatType(Type.getTypeFromString(tag.getString("Type")));
    }

    /** Where the boat is: in or under water, on land, in the air. */
    public enum Status {
        IN_WATER, UNDER_WATER, UNDER_FLOWING_WATER, ON_LAND, IN_AIR
    }

    /** The 1.12 boat woods (metadata = the planks' metadata). */
    public enum Type {
        OAK(0, "oak"), SPRUCE(1, "spruce"), BIRCH(2, "birch"), JUNGLE(3, "jungle"), ACACIA(4, "acacia"), DARK_OAK(5, "dark_oak");

        private final int metadata;
        private final String name;

        Type(int metadata, String name) {
            this.metadata = metadata;
            this.name = name;
        }

        public String getName() {
            return name;
        }

        public int getMetadata() {
            return metadata;
        }

        @Override
        public String toString() {
            return name;
        }

        public static Type byId(int id) {
            return id < 0 || id >= values().length ? OAK : values()[id];
        }

        public static Type getTypeFromString(String name) {
            for (Type t : values()) if (t.name.equals(name)) return t;
            return OAK;
        }

        public net.minecraft.world.entity.vehicle.Boat.Type mcc$modern() {
            return net.minecraft.world.entity.vehicle.Boat.Type.byName(name);
        }

        public static Type mcc$of(net.minecraft.world.entity.vehicle.Boat.Type modern) {
            return modern == null ? OAK : getTypeFromString(modern.getName());
        }
    }

    /** The average slipperiness of the blocks the boat's underside touches (how far it glides on ice and land). */
    public float getBoatGlide() {
        var m = mcc$entity;
        var level = m == null ? null : m.level();
        if (level == null) return 0.0F;
        var box = m.getBoundingBox();
        var lower = new net.minecraft.world.phys.AABB(box.minX, box.minY - 0.001D, box.minZ, box.maxX, box.minY, box.maxZ);
        int x0 = net.minecraft.util.Mth.floor(lower.minX) - 1;
        int x1 = net.minecraft.util.Mth.ceil(lower.maxX) + 1;
        int y0 = net.minecraft.util.Mth.floor(lower.minY) - 1;
        int y1 = net.minecraft.util.Mth.ceil(lower.maxY) + 1;
        int z0 = net.minecraft.util.Mth.floor(lower.minZ) - 1;
        int z1 = net.minecraft.util.Mth.ceil(lower.maxZ) + 1;
        float sum = 0.0F;
        int n = 0;
        var pos = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int x = x0; x < x1; ++x) {
            for (int z = z0; z < z1; ++z) {
                for (int y = y0; y < y1; ++y) {
                    pos.set(x, y, z);
                    var state = level.getBlockState(pos);
                    if (state.isAir() || !net.minecraft.world.phys.shapes.Shapes.joinIsNotEmpty(state.getCollisionShape(level, pos).move(x, y, z),
                            net.minecraft.world.phys.shapes.Shapes.create(lower), net.minecraft.world.phys.shapes.BooleanOp.AND)) continue;
                    sum += state.getFriction(level, pos, m);
                    ++n;
                }
            }
        }
        return n == 0 ? 0.0F : sum / n;
    }

    @Override
    public void applyOrientationToEntity(Entity entityToUpdate) {
        applyYawToEntity(entityToUpdate);
    }

    /** Turns a passenger the way the boat turns (a rider cannot swing further than 105 degrees from the bow). */
    protected void applyYawToEntity(Entity entityToUpdate) {
        if (entityToUpdate == null) return;
        entityToUpdate.setRenderYawOffset(mcc$get$rotationYaw(this));
        float yaw = mcc$get$rotationYaw(this);
        float diff = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.wrapDegrees(mcc$get$rotationYaw(entityToUpdate) - yaw);
        float clamped = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.clamp(diff, -105.0F, 105.0F);
        float change = clamped - diff;
        mcc$set$prevRotationYaw(entityToUpdate, mcc$get$prevRotationYaw(entityToUpdate) + change);
        mcc$set$rotationYaw(entityToUpdate, mcc$get$rotationYaw(entityToUpdate) + change);
        entityToUpdate.setRotationYawHead(mcc$get$rotationYaw(entityToUpdate));
    }

    /** The client's part of a hit. */
    @Override
    public void performHurtAnimation() {
        if (!mcc$hosted()) {
            super.performHurtAnimation();
            return;
        }
        setForwardDirection(-getForwardDirection());
        setTimeSinceHit(10);
        setDamageTaken(getDamageTaken() * 11.0F);
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.EnumFacing getAdjustedHorizontalFacing() {
        return getHorizontalFacing().rotateY();
    }

    @Override
    public Entity getControllingPassenger() {
        if (!mcc$hosted()) return super.getControllingPassenger();
        var riders = getPassengers();
        return riders.isEmpty() ? null : (Entity) riders.get(0);
    }

    /** One that was on land already when it comes down more than three blocks breaks into planks and sticks; above water it does not count as falling. */
    @Override
    protected void updateFallState(double y, boolean onGroundIn, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        if (!mcc$hosted()) {
            super.updateFallState(y, onGroundIn, state, pos);
            return;
        }
        lastYd = mcc$get$motionY(this);
        if (isRiding()) return;
        World world = mcc$get$world(this);
        float fallen = mcc$get$fallDistance(this);
        if (onGroundIn) {
            if (fallen > 3.0F && mcc$now == Status.ON_LAND) {
                fall(fallen, 1.0F);
                if (!world.isRemote && !mcc$get$isDead(this)) {
                    setDead();
                    if (mcc$entity.level().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOENTITYDROPS)) {
                        for (int i = 0; i < 3; i++) {
                            entityDropItem(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.item.Item.getItemFromBlock(
                                    legacyconnector.v1_12_2.net.minecraft.init.Blocks.PLANKS), 1, getBoatType().getMetadata()), 0.0F);
                        }
                        for (int i = 0; i < 2; i++) dropItemWithOffset(legacyconnector.v1_12_2.net.minecraft.init.Items.STICK, 1, 0.0F);
                    }
                }
            }
            mcc$set$fallDistance(this, 0.0F);
        } else if (y < 0.0D && world.getBlockState(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(this).down()).getMaterial()
                != legacyconnector.v1_12_2.net.minecraft.block.material.Material.WATER) {
            mcc$set$fallDistance(this, (float) (fallen - y));
        }
    }
}
