package legacyconnector.v1_7_10.net.minecraft.entity;

import java.util.Random;
import java.util.UUID;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.util.IChatComponent;
import legacyconnector.v1_7_10.net.minecraft.util.ChatComponentText;
import legacyconnector.v1_7_10.net.minecraft.util.Vec3;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.WorldProvider;
import legacyconnector.v1_7_10.net.minecraft.command.ICommandSender;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.SoundBridge;

/**
 * 1.7.10 Entity. For entities that exist in the modern world this is a view over the modern entity: every public
 * legacy field (posX, motionY, worldObj, ...) is a phantom whose accesses the loader redirects to the static
 * accessors below. Legacy entities constructed by mods before they are spawned keep their state in local storage.
 */
public abstract class Entity implements ICommandSender, org.kylebeep.legacyconnector.core.StoppedServerViews.Kept {
    /** Phantom field: accesses are redirected to {@code mcc$get$posX}. */
    @Deprecated
    public double posX;
    private double mcc$local_posX;
    /** Phantom field: accesses are redirected to {@code mcc$get$posY}. */
    @Deprecated
    public double posY;
    private double mcc$local_posY;
    /** Phantom field: accesses are redirected to {@code mcc$get$posZ}. */
    @Deprecated
    public double posZ;
    private double mcc$local_posZ;
    /** Phantom field: accesses are redirected to {@code mcc$get$prevPosX}. */
    @Deprecated
    public double prevPosX;
    private double mcc$local_prevPosX;
    /** Phantom field: the distance walked (limb swing of capes and bobbing), the modern {@code walkDist}. */
    @Deprecated
    public float distanceWalkedModified;
    private float mcc$local_distanceWalkedModified;
    /** Phantom field: the distance walked until the last tick, the modern {@code walkDistO}. */
    @Deprecated
    public float prevDistanceWalkedModified;
    private float mcc$local_prevDistanceWalkedModified;
    /** Phantom field: accesses are redirected to {@code mcc$get$prevPosY}. */
    @Deprecated
    public double prevPosY;
    private double mcc$local_prevPosY;
    /** Phantom field: accesses are redirected to {@code mcc$get$prevPosZ}. */
    @Deprecated
    public double prevPosZ;
    private double mcc$local_prevPosZ;
    /** Phantom field: accesses are redirected to {@code mcc$get$lastTickPosX}. */
    @Deprecated
    public double lastTickPosX;
    private double mcc$local_lastTickPosX;
    /** Phantom field: accesses are redirected to {@code mcc$get$lastTickPosY}. */
    @Deprecated
    public double lastTickPosY;
    private double mcc$local_lastTickPosY;
    /** Phantom field: accesses are redirected to {@code mcc$get$lastTickPosZ}. */
    @Deprecated
    public double lastTickPosZ;
    private double mcc$local_lastTickPosZ;
    /** Phantom field: accesses are redirected to {@code mcc$get$motionX}. */
    @Deprecated
    public double motionX;
    private double mcc$local_motionX;
    /** Phantom field: accesses are redirected to {@code mcc$get$motionY}. */
    @Deprecated
    public double motionY;
    private double mcc$local_motionY;
    /** Phantom field: accesses are redirected to {@code mcc$get$motionZ}. */
    @Deprecated
    public double motionZ;
    private double mcc$local_motionZ;
    /** Phantom field: accesses are redirected to {@code mcc$get$rotationYaw}. */
    @Deprecated
    public float rotationYaw;
    private float mcc$local_rotationYaw;
    /** Phantom field: accesses are redirected to {@code mcc$get$rotationPitch}. */
    @Deprecated
    public float rotationPitch;
    private float mcc$local_rotationPitch;
    /** Phantom field: accesses are redirected to {@code mcc$get$prevRotationYaw}. */
    @Deprecated
    public float prevRotationYaw;
    private float mcc$local_prevRotationYaw;
    /** Phantom field: accesses are redirected to {@code mcc$get$prevRotationPitch}. */
    @Deprecated
    public float prevRotationPitch;
    private float mcc$local_prevRotationPitch;
    /** Phantom field: accesses are redirected to {@code mcc$get$onGround}. */
    @Deprecated
    public boolean onGround;
    private boolean mcc$local_onGround;
    /** Phantom field: accesses are redirected to {@code mcc$get$isDead}. */
    @Deprecated
    public boolean isDead;
    private boolean mcc$local_isDead;
    /** Phantom field: accesses are redirected to {@code mcc$get$addedToChunk}. */
    @Deprecated
    public boolean addedToChunk;
    private boolean mcc$local_addedToChunk;
    /** Phantom field: accesses are redirected to {@code mcc$get$ticksExisted}. */
    @Deprecated
    public int ticksExisted;
    private int mcc$local_ticksExisted;
    /** Phantom field: accesses are redirected to {@code mcc$get$fallDistance}. */
    @Deprecated
    public float fallDistance;
    private float mcc$local_fallDistance;
    /** Phantom field: accesses are redirected to {@code mcc$get$fire} (the ticks left to burn; negative counts up while not burning). */
    @Deprecated
    public int fire;
    private int mcc$local_fire;
    /** Phantom field: accesses are redirected to {@code mcc$get$isAirBorne}. */
    @Deprecated
    public boolean isAirBorne;
    private boolean mcc$local_isAirBorne;
    /** Phantom field: accesses are redirected to {@code mcc$get$isCollidedHorizontally}. */
    @Deprecated
    public boolean isCollidedHorizontally;
    private boolean mcc$local_isCollidedHorizontally;
    /** Phantom field: accesses are redirected to {@code mcc$get$isCollidedVertically}. */
    @Deprecated
    public boolean isCollidedVertically;
    private boolean mcc$local_isCollidedVertically;
    /** Phantom field: accesses are redirected to {@code mcc$get$isCollided}. */
    @Deprecated
    public boolean isCollided;
    private boolean mcc$local_isCollided;
    /** Phantom field: accesses are redirected to {@code mcc$get$hurtResistantTime}. */
    @Deprecated
    public int hurtResistantTime;
    private int mcc$local_hurtResistantTime;
    /** Phantom field: accesses are redirected to {@code mcc$get$noClip}. */
    @Deprecated
    public boolean noClip;
    private boolean mcc$local_noClip;
    /**
     * Phantom field: accesses are redirected to {@code mcc$get$ignoreFrustumCheck}. The modern equivalent is {@code noCulling}, which
     * Sodium and Entity Culling read too (Entity Culling stops ticking a culled entity, so a mod's client-side effect entity that
     * is drawn around the player froze after a few ticks).
     */
    @Deprecated
    public boolean ignoreFrustumCheck;
    private boolean mcc$local_ignoreFrustumCheck;
    /** Vanilla 1.7.10 {@code field_70135_K}: allows sliding along remaining axes when another axis collides. */
    public boolean field_70135_K = true;
    /** Phantom field: accesses are redirected to {@code mcc$get$width}. */
    @Deprecated
    public float width;
    private float mcc$local_width;
    /** Phantom field: accesses are redirected to {@code mcc$get$height}. */
    @Deprecated
    public float height;
    private float mcc$local_height;
    /** Phantom field: accesses are redirected to {@code mcc$get$stepHeight}. */
    @Deprecated
    public float stepHeight;
    private float mcc$local_stepHeight;
    /** A step height written outside the attribute's range (a mod using the sign as a flag), or NaN. */
    private float mcc$oddStepHeight = Float.NaN;
    /** Phantom field: accesses are redirected to {@code mcc$get$timeUntilPortal}. */
    @Deprecated
    public int timeUntilPortal;
    private int mcc$local_timeUntilPortal;
    /** Phantom field: accesses are redirected to {@code mcc$get$inWater}. */
    @Deprecated
    public boolean inWater;
    private boolean mcc$local_inWater;
    /** Phantom field: accesses are redirected to {@code mcc$get$dimension}. */
    @Deprecated
    public int dimension;
    private int mcc$local_dimension;
    private org.kylebeep.legacyconnector.core.WrittenDimension mcc$writtenDimension;
    /** Phantom field: accesses are redirected to {@code mcc$get$velocityChanged}. */
    @Deprecated
    public boolean velocityChanged;
    private boolean mcc$local_velocityChanged;
    /** Phantom field: accesses are redirected to {@code mcc$get$worldObj}. */
    @Deprecated
    public World worldObj;
    /** Whether the entity, moved by (x, y, z), would stand in free space with liquid in its box (no block in the way). */
    public boolean isOffsetPositionInLiquid(double x, double y, double z) {
        var box = mcc$entity.getBoundingBox().move(x, y, z);
        var level = mcc$entity.level();
        return level.noCollision(mcc$entity, box) && !level.containsAnyLiquid(box);
    }

    /** Phantom field: accesses are redirected to {@code mcc$get$boundingBox}. */
    @Deprecated
    public AxisAlignedBB boundingBox;
    /** Phantom field: accesses are redirected to {@code mcc$get$riddenByEntity}. */
    @Deprecated
    public Entity riddenByEntity;
    /** Phantom field: accesses are redirected to {@code mcc$get$ridingEntity}. */
    @Deprecated
    public Entity ridingEntity;
    /** Phantom field: accesses are redirected to {@code mcc$get$entityUniqueID}. */
    @Deprecated
    public java.util.UUID entityUniqueID;

    public Random rand = new Random();
    public float yOffset;

    /**
     * Added to the modern y in {@code posY}/{@code prevPosY}/{@code lastTickPosY}: 1.62 for the local client player, whose posY
     * was at eye level in 1.7.10 (EntityPlayerSP's yOffset); renderers translate by {@code -player.posY} (Thaumcraft's nodes and
     * beams) and were drawn 1.62 blocks too high with a feet-level posY. 0 for every other entity.
     */
    protected double mcc$posYShift;

    /** Added to the modern yaw in {@code rotationYaw}/{@code prevRotationYaw}: -90 for a boat of the game, whose bow 1.7.10 had at its side; 0 for all others. */
    protected float mcc$yawShift;

    /** The old yaw this entity has when the game's entity is turned by {@code games}. */
    public float mcc$oldYaw(float games) {
        return games + mcc$yawShift;
    }

    /** The yaw the game's entity (or the one drawn in its place) has when this one is turned by {@code old}. */
    public float mcc$gamesYaw(float old) {
        return old - mcc$yawShift;
    }

    /** {@link #mcc$posYShift} for shim code outside the subclasses (renderers, hosts). */
    public double mcc$yShift() {
        if (mcc$posYShift != 0) return mcc$posYShift;
        double placed = mcc$shiftAtPosition;
        return placed == placed ? placed : mcc$offsetShift();
    }

    /**
     * 1.7.10: the bounding box starts at posY - yOffset (+ ySize), so a mod's own non-living entity that set yOffset
     * (primed explosives: height / 2, drawn centred on posY by the original renderer) has posY above its bottom.
     */
    private double mcc$offsetShift() {
        if (yOffset != 0 && !(this instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase)
                && (mcc$entity == null || mcc$hosted())) return yOffset;
        return 0;
    }

    /**
     * The yOffset shift as of the last {@link #setPosition} (NaN: none yet, the current yOffset counts). 1.7.10 placed the box at
     * {@code posY - yOffset} when the position was set; changing yOffset afterwards moved neither posY nor the box until the next
     * setPosition. A mod that sets a position in a base constructor and its own yOffset after it (then places the entity with
     * setPosition(posX, posY + offset, posZ)) kept its posY; reading the current yOffset instead moved posY with every change.
     */
    private double mcc$shiftAtPosition = Double.NaN;

    /** Records the shift a position written now is placed with, and answers it. */
    private double mcc$placeShift() {
        mcc$shiftAtPosition = Double.NaN;
        double shift = mcc$yShift();
        if (mcc$posYShift == 0) mcc$shiftAtPosition = shift;
        return shift;
    }
    /** How much less this entity is pushed by collisions (0: fully, 1: not at all). */
    public float entityCollisionReduction;
    public boolean forceSpawn;
    /** Phantom: blocks are not placed into this entity's box (boats, carts, living entities); the modern entity's {@code blocksBuilding}. */
    @Deprecated
    public boolean preventEntitySpawning;
    private boolean mcc$preventSpawning;

    public static boolean mcc$get$preventEntitySpawning(Entity e) {
        return e.mcc$entity != null ? e.mcc$entity.blocksBuilding : e.mcc$preventSpawning;
    }

    public static void mcc$set$preventEntitySpawning(Entity e, boolean value) {
        e.mcc$preventSpawning = value;
        if (e.mcc$entity != null) e.mcc$entity.blocksBuilding = value;
    }

    /** A host given to the entity after its constructor ran, in no world or in one a mod made itself: what the entity was until then goes along. */
    public final void mcc$hosted(net.minecraft.world.entity.Entity host) {
        this.mcc$entity = null; // the host's constructor has joined the two; what it knew by itself is read first
        Runnable carried = mcc$carried();
        byte flags = dataWatcher == null ? 0 : dataWatcher.getWatchableObjectByte(0);
        this.mcc$entity = host;
        if (mcc$preventSpawning) host.blocksBuilding = true;
        if (mcc$uuid != null) host.setUUID(mcc$uuid);
        if (mcc$local_width > 0.0F && mcc$host() != null) mcc$host().mcc$setSize(mcc$local_width, mcc$local_height);
        mcc$bbLive = null; // it was the box of the fields; the next one asked for is the host's
        host.moveTo(mcc$local_posX, mcc$local_posY - mcc$placeShift(), mcc$local_posZ, mcc$local_rotationYaw, mcc$local_rotationPitch);
        host.setYHeadRot(mcc$local_rotationYaw);
        if (Double.isFinite(mcc$local_motionX + mcc$local_motionY + mcc$local_motionZ)) host.setDeltaMovement(mcc$local_motionX, mcc$local_motionY, mcc$local_motionZ);
        host.tickCount = mcc$local_ticksExisted;
        host.setOnGround(mcc$local_onGround);
        host.fallDistance = mcc$local_fallDistance;
        if (mcc$local_fire != 0) host.setRemainingFireTicks(mcc$local_fire);
        if (mcc$local_timeUntilPortal != 0) host.setPortalCooldown(mcc$local_timeUntilPortal);
        if (mcc$local_noClip) host.noPhysics = true;
        if (mcc$local_invulnerable) host.setInvulnerable(true);
        if (mcc$local_stepHeight != 0.0F) mcc$set$stepHeight(this, mcc$local_stepHeight);
        if (mcc$local_air != 300) mcc$writeAir(mcc$local_air);
        if (mcc$local_hurtResistantTime != 0) host.invulnerableTime = mcc$local_hurtResistantTime;
        if (mcc$customData != null) host.getPersistentData().merge(mcc$customData.mcc$modern());
        if ((flags & ~1) != 0) dataWatcher.updateObject(0, flags); // not the flames: they follow the fire above
        carried.run();
    }

    /**
     * Into a world a mod made itself. What the real world does not have (any more) goes on there without the game's entity, which would move, burn and fall
     * in the real world still; all it knows comes along. An entity that is in the real world stays there, as 1.7.10 left it in both.
     */
    public final void mcc$toOwnWorld() {
        var host = mcc$entity;
        if (!mcc$hosted() || host.isAddedToLevel() || !mcc$knowsItself()) return;
        World world = mcc$worldProxy != null ? mcc$worldProxy : mcc$world != null && mcc$world.mcc$ownWorld() ? mcc$world : mcc$get$worldObj(this);
        double x = mcc$get$posX(this), y = mcc$get$posY(this), z = mcc$get$posZ(this);
        double beforeX = mcc$get$prevPosX(this), beforeY = mcc$get$prevPosY(this), beforeZ = mcc$get$prevPosZ(this);
        double lastX = mcc$get$lastTickPosX(this), lastY = mcc$get$lastTickPosY(this), lastZ = mcc$get$lastTickPosZ(this);
        float beforeYaw = mcc$get$prevRotationYaw(this), beforePitch = mcc$get$prevRotationPitch(this);
        float width = mcc$get$width(this), height = mcc$get$height(this), step = mcc$get$stepHeight(this);
        int air = getAir();
        byte flags = dataWatcher.getWatchableObjectByte(0);
        var speed = host.getDeltaMovement();
        mcc$uuid = host.getUUID();
        mcc$local_ticksExisted = mcc$get$ticksExisted(this);
        mcc$local_onGround = mcc$get$onGround(this);
        mcc$local_fallDistance = mcc$get$fallDistance(this);
        mcc$local_fire = mcc$get$fire(this);
        mcc$local_hurtResistantTime = mcc$get$hurtResistantTime(this);
        mcc$local_noClip = mcc$get$noClip(this);
        mcc$local_timeUntilPortal = mcc$get$timeUntilPortal(this);
        mcc$local_invulnerable = mcc$get$invulnerable(this);
        mcc$local_isInWeb = mcc$get$isInWeb(this);
        mcc$local_isDead = mcc$get$isDead(this);
        mcc$local_rotationYaw = mcc$get$rotationYaw(this);
        mcc$local_rotationPitch = mcc$get$rotationPitch(this);
        if (!host.getPersistentData().isEmpty()) mcc$customData = new NBTTagCompound(host.getPersistentData().copy());
        Runnable left = mcc$leaving();
        dataWatcher.mcc$keep();
        mcc$entity = null;
        mcc$worldProxy = null;
        mcc$worldOverride = null;
        mcc$world = world;
        mcc$bbLive = null;
        mcc$local_width = width;
        mcc$local_height = height;
        mcc$local_stepHeight = step;
        mcc$local_air = air;
        mcc$local_motionX = speed.x;
        mcc$local_motionY = speed.y;
        mcc$local_motionZ = speed.z;
        setPosition(x, y, z);
        mcc$local_prevPosX = beforeX;
        mcc$local_prevPosY = beforeY;
        mcc$local_prevPosZ = beforeZ;
        mcc$local_lastTickPosX = lastX;
        mcc$local_lastTickPosY = lastY;
        mcc$local_lastTickPosZ = lastZ;
        mcc$local_prevRotationYaw = beforeYaw;
        mcc$local_prevRotationPitch = beforePitch;
        dataWatcher.updateObject(0, (byte) (flags & ~1));
        left.run();
    }

    /** Whether nothing of it is known to the game's entity alone: a mod's plain entity, and every living one. An item or a shot keeps its entity of the game. */
    boolean mcc$knowsItself() {
        Class<?> own = getClass();
        while (!own.getName().startsWith("legacyconnector.")) own = own.getSuperclass();
        return own == Entity.class;
    }

    /** The way back of {@link #mcc$carried}: taken while the game's entity is there, run when it is gone. */
    Runnable mcc$leaving() {
        return () -> {};
    }

    /** Taken before the game's entity is there, run when it is: what a subclass kept itself goes over. */
    Runnable mcc$carried() {
        return () -> {};
    }

    private int mcc$local_air = 300;

    public boolean isImmuneToFire;

    /** Modern entity this view represents (null for a legacy entity that is not in a world yet). */
    public net.minecraft.world.entity.Entity mcc$entity;
    private World mcc$world;
    /** Only of an entity without a modern one, made when it is first asked for (a random UUID comes from the slow source every thread shares). */
    private UUID mcc$uuid;
    private NBTTagCompound mcc$customData;

    protected DataWatcher dataWatcher;

    public Entity(World world) {
        mcc$construct(world);
    }

    /**
     * For a vanilla class whose own instances are views of a modern entity made by {@code modern}, while a mod's subclass is an entity of its own:
     * {@code exact} is that class. A host that builds the exact class itself (the client, for an unregistered subclass) hosts it.
     */
    protected Entity(World world, Class<?> exact, java.util.function.Supplier<net.minecraft.world.entity.Entity> modern) {
        if (getClass() == exact && !org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.binding()) {
            this.mcc$entity = modern.get();
            org.kylebeep.legacyconnector.core.StoppedServerViews.keep(this);
            this.dataWatcher = new DataWatcher(this);
        } else {
            mcc$construct(world);
        }
    }

    /** Whether this object was made as a view of a modern entity that existed already (a class swap), not as a new entity. */
    private boolean mcc$existingNativeView;

    protected final boolean mcc$existingNativeView() {
        return mcc$existingNativeView;
    }

    private void mcc$construct(World world) {
        this.mcc$world = world;
        org.kylebeep.legacyconnector.core.StoppedServerViews.keep(this);
        this.dataWatcher = new DataWatcher(this);
        dataWatcher.addObject(0, Byte.valueOf((byte) 0));
        dataWatcher.addObject(1, Short.valueOf((short) 300));
        // a class swap's mod subclass of a vanilla entity class: a view of the existing modern entity
        var viewed = org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.takeViewBinding();
        if (viewed != null) {
            this.mcc$entity = viewed;
            this.mcc$existingNativeView = true;
            try {
                entityInit();
            } catch (RuntimeException | LinkageError e) {
                // a vanilla class's data keys are not needed by a view
            }
            return;
        }
        // A host constructing this legacy entity, or a new host for an entity a mod constructs itself.
        org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost host = org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.takeBinding();
        this.mcc$madeForHost = host != null;
        // An exact vanilla class (new EntityGhast(world)) is a view of the real modern entity.
        net.minecraft.world.entity.Entity vanilla = host == null ? org.kylebeep.legacyconnector.v1_7_10.entity.VanillaEntities.create(this, world) : null;
        if (vanilla != null) {
            EntityBridge.bind(this, vanilla);
            org.kylebeep.legacyconnector.core.EntityKinds.made(vanilla);
        }
        else if (host == null && world != null) host = org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.adopt(this, world);
        if (host != null) this.mcc$entity = host.mcc$self();
        entityInit();
        mcc$fireConstructing();
    }

    /** Forge's EntityConstructing (legacy fired it at the end of the base constructor). */
    public final void mcc$fireConstructing() {
        if (dataWatcher != null) dataWatcher.mcc$ownDone();
        try {
            legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                    new legacyconnector.v1_7_10.net.minecraftforge.event.entity.EntityEvent.EntityConstructing(this));
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Entities").warn("EntityConstructing handler failed for {}: {}", getClass().getName(), e.toString());
        }
        mcc$initExtended();
    }

    /** View constructor used by the bridge for existing modern entities. */
    protected Entity(net.minecraft.world.entity.Entity modern) {
        this.mcc$entity = modern;
        this.dataWatcher = new DataWatcher(this);
        org.kylebeep.legacyconnector.core.StoppedServerViews.keep(this);
    }

    /** The level the game's entity behind this object is in (StoppedServerViews). */
    @Override
    public final net.minecraft.world.level.LevelAccessor mcc$keptOn() {
        return mcc$entity == null ? null : mcc$entity.level();
    }

    /** The world was left: the object goes on without the game's entity, like one that was never spawned, where it was last. */
    @Override
    public void mcc$left() {
        World in = org.kylebeep.legacyconnector.core.StoppedServerViews.lastView(() -> World.mcc$wrap(mcc$entity.level()));
        int age = mcc$get$ticksExisted(this);
        boolean dead = mcc$get$isDead(this), ground = mcc$get$onGround(this);
        double[] places = {mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this), mcc$get$prevPosX(this), mcc$get$prevPosY(this), mcc$get$prevPosZ(this), mcc$get$lastTickPosX(this), mcc$get$lastTickPosY(this), mcc$get$lastTickPosZ(this), mcc$get$motionX(this), mcc$get$motionY(this), mcc$get$motionZ(this)};
        float[] shape = {mcc$get$rotationYaw(this), mcc$get$rotationPitch(this), mcc$get$prevRotationYaw(this), mcc$get$prevRotationPitch(this), mcc$get$width(this), mcc$get$height(this)};
        mcc$entity = null;
        mcc$worldOverride = null;
        mcc$world = in;
        mcc$set$ticksExisted(this, age);
        mcc$set$onGround(this, ground);
        mcc$set$posX(this, places[0]);
        mcc$set$posY(this, places[1]);
        mcc$set$posZ(this, places[2]);
        mcc$set$prevPosX(this, places[3]);
        mcc$set$prevPosY(this, places[4]);
        mcc$set$prevPosZ(this, places[5]);
        mcc$set$lastTickPosX(this, places[6]);
        mcc$set$lastTickPosY(this, places[7]);
        mcc$set$lastTickPosZ(this, places[8]);
        mcc$set$motionX(this, places[9]);
        mcc$set$motionY(this, places[10]);
        mcc$set$motionZ(this, places[11]);
        mcc$set$rotationYaw(this, shape[0]);
        mcc$set$rotationPitch(this, shape[1]);
        mcc$set$prevRotationYaw(this, shape[2]);
        mcc$set$prevRotationPitch(this, shape[3]);
        mcc$set$width(this, shape[4]);
        mcc$set$height(this, shape[5]);
        mcc$local_isDead = dead;
    }

    protected void entityInit() {
    }

    protected void readEntityFromNBT(NBTTagCompound tag) {
    }

    protected void writeEntityToNBT(NBTTagCompound tag) {
    }

    /** The tag of the layer's own save or load of this entity in progress: the modern entity writes and reads what the game's classes did. */
    private net.minecraft.nbt.CompoundTag mcc$ownTag;

    /**
     * Whether {@code tag} is that one; any other is a mod's, which called this entity's {@code writeEntityToNBT} or {@code readEntityFromNBT} itself.
     * Something without an entity of the game (in a world a mod made itself) has nobody else to write its keys.
     */
    protected final boolean mcc$ownTag(NBTTagCompound tag) {
        return mcc$entity != null && mcc$ownTag != null && tag.mcc$modern() == mcc$ownTag;
    }

    /** Whether a class of the game leaves its keys out of {@code tag}: the modern entity a view stands for has written them; a mod's own mob has no other place for them. */
    protected final boolean mcc$keepsOwn(NBTTagCompound tag) {
        return mcc$ownTag(tag) && !mcc$hosted();
    }

    /** The same for reading. A mod's own mob saved before the layer wrote these keys keeps what its constructor chose; {@code key} tells such a save. */
    protected final boolean mcc$keepsOwn(NBTTagCompound tag, String key) {
        return mcc$ownTag(tag) && (!mcc$hosted() || !tag.hasKey(key));
    }

    /**
     * Whether the game's mob has what 1.7.10 wrote under {@code old}, for one that reads a whole tag: today's save says it under {@code now}. Where only
     * the old key is there (a save of 1.7.10 itself, or of one in a world a mod made) nobody else reads it.
     */
    protected final boolean mcc$hasRead(NBTTagCompound tag, String old, String now) {
        return mcc$ownTag(tag) && (!tag.hasKey(old) || !mcc$hosted() && tag.hasKey(now));
    }

    /** One of the game's mobs is about to read {@code tag}: where 1.7.10 wrote a kind that is another entity today, or what comes before the rest, it becomes that. */
    protected void mcc$becomeSaved(NBTTagCompound tag) {
    }

    /**
     * The game's entity has read a tag 1.7.10 itself wrote: its height there is {@link #mcc$posYShift} above the bottom and its yaw the old one.
     * Not for a tag of today's save, which a key only today's game writes tells.
     */
    protected final void mcc$readOldPlace() {
        var e = mcc$entity;
        e.moveTo(e.getX(), e.getY() - mcc$posYShift, e.getZ(), e.getYRot() - mcc$yawShift, e.getXRot());
    }

    private void mcc$callWrite(NBTTagCompound tag) {
        var before = mcc$ownTag;
        mcc$ownTag = tag.mcc$modern();
        try {
            writeEntityToNBT(tag);
        } finally {
            mcc$ownTag = before;
        }
    }

    private void mcc$callRead(NBTTagCompound tag) {
        var before = mcc$ownTag;
        mcc$ownTag = tag.mcc$modern();
        try {
            readEntityFromNBT(tag);
        } finally {
            mcc$ownTag = before;
        }
    }

    // Bridges for the host (legacy protected methods, overridden by mods with protected access).

    public final void mcc$readEntityFromNBT(NBTTagCompound tag) {
        if (mcc$entity != null) mcc$rememberPrev(mcc$entity.getX(), mcc$entity.getY(), mcc$entity.getZ()); // readFromNBT set prevPos too
        net.minecraft.nbt.CompoundTag modern = tag.mcc$modern();
        if (modern.contains("CustomName", 8) && mcc$entity != null && !org.kylebeep.legacyconnector.core.SavedName.isOld(modern)) {
            net.minecraft.nbt.CompoundTag plain = modern.copy();
            mcc$plainName(plain);
            mcc$callRead(new NBTTagCompound(plain));
            return;
        }
        mcc$callRead(tag);
    }

    public final void mcc$writeEntityToNBT(NBTTagCompound tag) {
        mcc$callWrite(tag);
        // A mod that writes the plain name itself (1.7.10 format) would make the modern loader fail to parse it: write the JSON text
        // component, or nothing for an empty name.
        net.minecraft.nbt.CompoundTag modern = tag.mcc$modern();
        if (modern.contains("CustomName", 8)) {
            String s = modern.getString("CustomName");
            if (s.isEmpty()) modern.remove("CustomName");
            else if (s.charAt(0) != '"' && s.charAt(0) != '{' && s.charAt(0) != '[') {
                modern.putString("CustomName", net.minecraft.network.chat.Component.Serializer.toJson(
                        net.minecraft.network.chat.Component.literal(s), mcc$entity != null ? mcc$entity.registryAccess() : net.minecraft.core.RegistryAccess.EMPTY));
            }
        }
    }

    /**
     * The end of 1.7.10's {@code readFromNBT}, for a host whose modern class has read {@code saved}: the extended properties, then the entity's own
     * data, all from one tag, so that what a property puts into it reaches the entity. The tag has the old game's keys as well (a mob's {@code HealF},
     * {@code Attributes}, {@code Equipment}: a property of Gadomancy's golems reads the health there).
     */
    public final void mcc$loadHosted(net.minecraft.nbt.CompoundTag saved) {
        var modern = saved.copy();
        if (mcc$entity != null && modern.contains("CustomName", 8) && !org.kylebeep.legacyconnector.core.SavedName.isOld(modern)) mcc$plainName(modern);
        var tag = new NBTTagCompound(modern);
        try {
            mcc$addOldKeys(tag);
        } catch (RuntimeException | LinkageError e) {
            // a mod's getter that needs the data still to be read: the present keys alone, and the data is not lost
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Entities").debug("{} could not say what 1.7.10 saved while it is loaded", getClass().getName(), e);
        }
        mcc$loadExtended(tag);
        if (mcc$entity != null) mcc$rememberPrev(mcc$entity.getX(), mcc$entity.getY(), mcc$entity.getZ()); // readFromNBT set prevPos too
        mcc$callRead(tag); // this very tag: the name in it is plain already, and a copy would lose a property's own number tag
    }

    /** The end of 1.7.10's {@code writeToNBT}: the extended properties, the entity's own data, then what it rides. */
    public final void mcc$saveHosted(net.minecraft.nbt.CompoundTag modern) {
        var tag = new NBTTagCompound(modern);
        mcc$saveExtended(tag);
        mcc$writeEntityToNBT(tag);
        if (!mcc$outside(mcc$standIn)) return;
        var mount = new NBTTagCompound();
        if (mcc$standIn.writeMountToNBT(mount)) tag.setTag("Riding", mount);
    }

    /** The modern tag holds CustomName as a JSON text component; 1.7.10 mods read it as the plain name (Witchery's broom). */
    private void mcc$plainName(net.minecraft.nbt.CompoundTag tag) {
        try {
            var c = net.minecraft.network.chat.Component.Serializer.fromJson(tag.getString("CustomName"), mcc$entity.registryAccess());
            tag.putString("CustomName", c == null ? "" : c.getString());
        } catch (RuntimeException e) {
            // already plain text
        }
        org.kylebeep.legacyconnector.core.SavedName.plain(tag); // "[Guard]" is no text to read once more
    }

    public final DataWatcher mcc$dataWatcher() {
        return dataWatcher;
    }

    /** True when this legacy object is run by a host (rather than being a view of a vanilla entity). */
    public final boolean mcc$hosted() {
        return mcc$entity instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost h
                && (h.mcc$legacy() == this || mcc$madeForHost && h.mcc$legacy() == null);
    }

    /** Whether this object stands for an entity of the game (not for a mod's own one, nor for one that is in no world yet). */
    protected final boolean mcc$standsForGames() {
        return mcc$entity != null && !mcc$hosted();
    }

    /** A host is making this object: it stores the object only when the constructor is done, which calls setSize, setTamed... before that. */
    private boolean mcc$madeForHost;

    protected final org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost mcc$host() {
        return mcc$entity instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost h ? h : null;
    }

    public DataWatcher getDataWatcher() {
        return dataWatcher;
    }

    // ------------------------------------------------------------------ Forge extended properties

    private java.util.Map<String, legacyconnector.v1_7_10.net.minecraftforge.common.IExtendedEntityProperties> mcc$extended;

    public String registerExtendedProperties(String identifier, legacyconnector.v1_7_10.net.minecraftforge.common.IExtendedEntityProperties properties) {
        if (identifier == null || properties == null) return "";
        if (mcc$extended == null) mcc$extended = new java.util.LinkedHashMap<>();
        String id = identifier;
        for (int i = 1; mcc$extended.containsKey(id); i++) id = identifier + i;
        mcc$extended.put(id, properties);
        return id;
    }

    /** Forge: the properties registered during EntityConstructing are told their entity once, after all of them are registered; later ones are not. */
    private void mcc$initExtended() {
        if (mcc$extended == null) return;
        for (var e : new java.util.ArrayList<>(mcc$extended.entrySet())) {
            try {
                e.getValue().init(this, mcc$get$worldObj(this));
            } catch (RuntimeException | LinkageError x) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Entities").warn("Extended properties {} failed to initialize: {}", e.getKey(), x.toString());
            }
        }
    }

    public legacyconnector.v1_7_10.net.minecraftforge.common.IExtendedEntityProperties getExtendedProperties(String identifier) {
        return mcc$extended == null ? null : mcc$extended.get(identifier);
    }

    /** What a property could not read, saved again as it was. */
    private org.kylebeep.legacyconnector.core.UnreadData mcc$unread = new org.kylebeep.legacyconnector.core.UnreadData();

    /** Saves every extended property into its own compound under {@code tag} (legacy layout). */
    public final void mcc$saveExtended(NBTTagCompound tag) {
        if (mcc$extended == null) return;
        mcc$extended.forEach((id, p) -> {
            try {
                var before = new java.util.HashSet<>(tag.mcc$modern().getAllKeys());
                mcc$unread.writeShared(id, tag.mcc$modern(), t -> p.saveNBTData(t == tag.mcc$modern() ? tag : new NBTTagCompound(t)));
                // which keys are whose, so that they can be put aside when the mod is missing for a while
                if (mcc$entity != null && !mcc$hosted()) {
                    var wrote = new java.util.HashSet<>(tag.mcc$modern().getAllKeys());
                    wrote.removeAll(before);
                    org.kylebeep.legacyconnector.core.AbsentModData.wrote(mcc$entity.getPersistentData(), id, wrote);
                }
            } catch (RuntimeException | LinkageError e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Entities").warn("Extended properties {} failed to save: {}", id, e.toString());
            }
        });
    }

    public final void mcc$loadExtended(NBTTagCompound tag) {
        if (mcc$extended == null) return;
        mcc$extended.forEach((id, p) -> {
            Throwable e = mcc$unread.readShared(id, tag.mcc$modern(), t -> p.loadNBTData(t == tag.mcc$modern() ? tag : new NBTTagCompound(t)), t -> {
                // only asked which keys are its own, which 1.7.10 never did here: what it puts into ridingEntity for the end of a save is taken out again
                Entity mount = mcc$standIn;
                try {
                    p.saveNBTData(new NBTTagCompound(t));
                } finally {
                    mcc$standIn = mount;
                }
            });
            if (e != null) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Entities").warn("Extended properties {} failed to load: {}", id, e.toString());
        });
    }

    /**
     * A player back from the End goes on with the old player's properties, which are told their new entity (Forge's clonePlayer); after a death mods copy
     * them themselves in PlayerEvent.Clone.
     */
    public final void mcc$takeOverExtended(Entity old) {
        mcc$extended = old.mcc$extended;
        mcc$unread = old.mcc$unread;
        mcc$initExtended();
    }

    public final java.util.Set<String> mcc$extendedIds() {
        return mcc$extended == null ? java.util.Set.of() : mcc$extended.keySet();
    }

    public final boolean mcc$hasExtended() {
        return mcc$extended != null && !mcc$extended.isEmpty();
    }

    /**
     * Whether a write to {@code posX/posY/posZ} also moves {@code boundingBox}. In 1.7.10 it never did (only setPosition and
     * moveEntity moved the box): entities that override {@code moveEntity} offset {@code boundingBox} and then write
     * {@code posX}, {@code posY}, {@code posZ} from it, and a rail-following cart writes {@code posY} and then offsets the
     * box; the modern {@code setPos} would snap the box back to the old Y on the {@code posX} write before {@code posY}
     * is read, so those entities opt out ({@link #mcc$writePos}).
     */
    public boolean mcc$posWriteMovesBox() {
        return !org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.overrides(getClass(), "moveEntity", double.class, double.class, double.class);
    }

    /** Whether a coremod's hook that stands in for {@code moveEntity} is moving the entity now. */
    private boolean mcc$hookMoves;

    /**
     * Runs a coremod's hook that stands in for a part of {@code moveEntity}: like an entity's own {@code moveEntity} it moves the box and then writes
     * {@code posX}, {@code posY} and {@code posZ} from it, so none of the three may take the box back ({@link #mcc$posWriteMovesBox}).
     */
    public static boolean mcc$movedByHook(Entity e, java.util.function.BooleanSupplier hook) {
        boolean outer = e.mcc$hookMoves;
        e.mcc$hookMoves = true;
        try {
            return hook.getAsBoolean();
        } finally {
            e.mcc$hookMoves = outer;
        }
    }

    /** A position field write: the modern position, with the legacy box left where it was for entities that opt out. */
    private static void mcc$writePos(Entity e, net.minecraft.world.entity.Entity m, double x, double y, double z) {
        if (!e.mcc$hookMoves && e.mcc$posWriteMovesBox()) {
            m.setPos(x, y, z);
            return;
        }
        mcc$get$boundingBox(e); // changes the mod made to the box so far go to the modern entity first
        var box = m.getBoundingBox();
        m.setPos(x, y, z);
        m.setBoundingBox(box);
    }

    public static double mcc$get$posX(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.getX() : e.mcc$local_posX;
    }

    public static void mcc$set$posX(Entity e, double v) {
        var m = e.mcc$entity;
        if (m != null) {
            mcc$writePos(e, m, v, m.getY(), m.getZ());
        } else {
            e.mcc$local_posX = v;
        }
    }

    public static double mcc$get$posY(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.getY() + e.mcc$yShift() + e.mcc$posYOff() : e.mcc$local_posY;
    }

    /**
     * How far legacy code moved {@code posY} away from the box, on a player whose {@code moveEntity} a coremod took over
     * ({@link #mcc$posYFromBox}); it holds until the player is moved or placed.
     */
    private double mcc$posYOffset;
    /** The modern y {@link #mcc$posYOffset} was written at: 1.7.10's setPosition wrote posY, which ended it. */
    private double mcc$posYOffsetAt;
    /** The same while a frame is drawn, when posY stands at the camera's eye ({@code EntityPlayerSP.mcc$pinEye}). */
    protected double mcc$frameOffset;
    protected boolean mcc$inFrame;

    private double mcc$posYOff() {
        return mcc$inFrame ? mcc$frameOffset : mcc$gameOffset();
    }

    /** How far {@code posY} is from where the box puts it, outside a frame. */
    public final double mcc$gameOffset() {
        return mcc$posYOffset != 0 && mcc$entity != null && mcc$entity.getY() == mcc$posYOffsetAt ? mcc$posYOffset : 0;
    }

    /**
     * 1.7.10 derived {@code posY} from the bounding box at the end of every {@code moveEntity}: a {@code posY} field write moved neither the
     * box nor the player, it only held until the next move. A coremod that takes the player's movement over relies on that (Player API's
     * movement mods lower {@code posY} after each move while the box stays on the ground); the modern position is where the box comes
     * from, so on those players such a write is held for legacy reads and the eye only. {@link #setPosition} still moves the player.
     */
    protected static boolean mcc$posYFromBox(net.minecraft.world.entity.Entity m) {
        return m instanceof net.minecraft.world.entity.player.Player && org.kylebeep.legacyconnector.core.swap.ClassSwaps.ACTIVE
                && org.kylebeep.legacyconnector.core.swap.PlayerSwapRuntime.overridden(m, org.kylebeep.legacyconnector.core.swap.SwapSlot.MOVE);
    }

    /** Whether posY writes are held apart from the box on this entity. */
    protected boolean mcc$holdsPosY() {
        return mcc$entity != null && mcc$posYFromBox(mcc$entity);
    }

    /**
     * Whether a write to {@code width} or {@code height} leaves the box as it is, as in 1.7.10 (fields of their own). Only on the client's own player with
     * a coremod's movement: the box of any other modern entity follows its size.
     */
    protected boolean mcc$keepsBox() {
        return false;
    }

    /** {@link #mcc$positionFromBox} raised the modern position by {@code d}, which 1.7.10's posY and its previous values did not show. */
    protected void mcc$raised(double d) {
    }

    /** At the end of a player's tick: the modern eye stands where {@code posY} was left. */
    public void mcc$eyeFromPosY() {
    }

    /** Whether legacy code changed the box since the entity was moved last. */
    private boolean mcc$boxChanged;

    /**
     * 1.7.10's {@code moveEntity} moved the box and took the position from it (the middle of its sides, its bottom). When legacy code changed the box, the
     * modern position goes there before the modern move, which makes a new box from the position.
     */
    private void mcc$positionFromBox() {
        if (mcc$bbLive == null) return;
        mcc$get$boundingBox(this); // what was written since the last read
        if (!mcc$boxChanged) return;
        mcc$boxChanged = false;
        var m = mcc$entity;
        var box = m.getBoundingBox();
        double x = (box.minX + box.maxX) / 2.0D, y = box.minY, z = (box.minZ + box.maxZ) / 2.0D, up = y - m.getY();
        if (Math.abs(x - m.getX()) < 1.0E-7 && Math.abs(up) < 1.0E-7 && Math.abs(z - m.getZ()) < 1.0E-7) return;
        m.setPosRaw(x, y, z);
        mcc$raised(up);
    }

    public static void mcc$set$posY(Entity e, double v) {
        var m = e.mcc$entity;
        if (m != null && e.mcc$holdsPosY()) {
            double off = v - (m.getY() + e.mcc$yShift());
            if (e.mcc$inFrame) {
                e.mcc$frameOffset = off;
            } else {
                e.mcc$posYOffset = off;
                e.mcc$posYOffsetAt = m.getY();
            }
            return;
        }
        if (m != null) {
            mcc$writePos(e, m, m.getX(), v - e.mcc$yShift(), m.getZ());
        } else {
            e.mcc$local_posY = v;
        }
    }

    public static double mcc$get$posZ(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.getZ() : e.mcc$local_posZ;
    }

    public static void mcc$set$posZ(Entity e, double v) {
        var m = e.mcc$entity;
        if (m != null) {
            mcc$writePos(e, m, m.getX(), m.getY(), v);
        } else {
            e.mcc$local_posZ = v;
        }
    }

    public static float mcc$get$distanceWalkedModified(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.walkDist : e.mcc$local_distanceWalkedModified;
    }

    public static void mcc$set$distanceWalkedModified(Entity e, float v) {
        var m = e.mcc$entity;
        if (m != null) m.walkDist = v;
        else e.mcc$local_distanceWalkedModified = v;
    }

    public static float mcc$get$prevDistanceWalkedModified(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.walkDistO : e.mcc$local_prevDistanceWalkedModified;
    }

    public static void mcc$set$prevDistanceWalkedModified(Entity e, float v) {
        var m = e.mcc$entity;
        if (m != null) m.walkDistO = v;
        else e.mcc$local_prevDistanceWalkedModified = v;
    }

    /*
     * 1.7.10 set prevPos inside the base onEntityUpdate. Everything before it in a tick saw the start position of the previous tick, so
     * |pos - prevPos| was the last tick's move: the START of PlayerTickEvent, LivingUpdateEvent and an onUpdate override before its super
     * call. The modern level sets xo = x before the tick, so all of these saw an entity that never moves. The old value is remembered at
     * the end of each tick (modern coordinates) and answered until the base update runs.
     */
    private double mcc$tickPrevX, mcc$tickPrevY, mcc$tickPrevZ;
    private boolean mcc$beforeBase;
    /** Whether mcc$tickPrev* hold a position yet. */
    private boolean mcc$tickPrevKnown;

    /** Before an event that 1.7.10 posted ahead of the base update; nothing changes until one tick has been remembered. */
    public final void mcc$beginEventTick() {
        mcc$beforeBase = mcc$entity != null && mcc$tickPrevKnown;
    }

    /** After such an event: prevPos reads the modern xo again. */
    public final void mcc$endEventTick() {
        mcc$beforeBase = false;
    }

    /** The host calls this before the legacy onUpdate. An entity just placed with setPosition on the server had prevPos 0 in 1.7.10. */
    public final void mcc$beginTick() {
        var m = mcc$entity;
        if (m == null) return;
        if (!mcc$tickPrevKnown && m.level().isClientSide()) mcc$rememberPrev(m.xo, m.yo, m.zo); // the spawn packet set prevPos too
        mcc$beforeBase = true;
    }

    /** After a tick: its start position is what the next tick reads as prevPos before the base update. */
    public final void mcc$endTick() {
        mcc$beforeBase = false;
        var m = mcc$entity;
        if (m != null) mcc$rememberPrev(m.xo, m.yo, m.zo);
    }

    private void mcc$rememberPrev(double x, double y, double z) {
        mcc$tickPrevX = x;
        mcc$tickPrevY = y;
        mcc$tickPrevZ = z;
        mcc$tickPrevKnown = true;
    }

    /**
     * What {@code prevPos} held when a client-side write to {@code lastTickPos} went on to the modern {@code xo} as well (the modern camera follows that
     * one): the three values, then the three that were written over them. 1.7.10 had two fields; a mod that moves both by a step for one frame (Morph) read
     * its own first step back and moved the camera twice. Holds within one tick, while the modern field still has what was written.
     */
    private double[] mcc$prevKept;
    private int mcc$prevKeptTick;

    private static double mcc$ownPrev(Entity e, net.minecraft.world.entity.Entity m, int axis, double now) {
        double[] kept = e.mcc$prevKept;
        return kept != null && e.mcc$prevKeptTick == m.tickCount && kept[axis + 3] == now ? kept[axis] : now;
    }

    /** Remembers {@code now}, the modern field's value, before {@code next} goes over it; answers {@code next}. */
    private static double mcc$keepPrev(Entity e, net.minecraft.world.entity.Entity m, int axis, double now, double next) {
        double own = mcc$ownPrev(e, m, axis, now);
        if (e.mcc$prevKept == null || e.mcc$prevKeptTick != m.tickCount) {
            e.mcc$prevKept = new double[] {0, 0, 0, Double.NaN, Double.NaN, Double.NaN};
            e.mcc$prevKeptTick = m.tickCount;
        }
        e.mcc$prevKept[axis] = own;
        e.mcc$prevKept[axis + 3] = next;
        return next;
    }

    public static double mcc$get$prevPosX(Entity e) {
        var m = e.mcc$entity;
        return m != null ? (e.mcc$beforeBase ? e.mcc$tickPrevX : mcc$ownPrev(e, m, 0, m.xo)) : e.mcc$local_prevPosX;
    }

    public static void mcc$set$prevPosX(Entity e, double v) {
        var m = e.mcc$entity;
        if (m != null) {
            if (e.mcc$prevKept != null) e.mcc$prevKept[3] = Double.NaN;
            m.xo = v;
            e.mcc$tickPrevX = v;
        } else {
            e.mcc$local_prevPosX = v;
        }
    }

    public static double mcc$get$prevPosY(Entity e) {
        var m = e.mcc$entity;
        return m != null ? (e.mcc$beforeBase ? e.mcc$tickPrevY : mcc$ownPrev(e, m, 1, m.yo)) + e.mcc$yShift() + e.mcc$posYOff() : e.mcc$local_prevPosY;
    }

    public static void mcc$set$prevPosY(Entity e, double v) {
        var m = e.mcc$entity;
        if (m != null) {
            if (e.mcc$prevKept != null) e.mcc$prevKept[4] = Double.NaN;
            e.mcc$tickPrevY = m.yo = v - e.mcc$yShift() - e.mcc$posYOff();
        } else {
            e.mcc$local_prevPosY = v;
        }
    }

    public static double mcc$get$prevPosZ(Entity e) {
        var m = e.mcc$entity;
        return m != null ? (e.mcc$beforeBase ? e.mcc$tickPrevZ : mcc$ownPrev(e, m, 2, m.zo)) : e.mcc$local_prevPosZ;
    }

    public static void mcc$set$prevPosZ(Entity e, double v) {
        var m = e.mcc$entity;
        if (m != null) {
            if (e.mcc$prevKept != null) e.mcc$prevKept[5] = Double.NaN;
            m.zo = v;
            e.mcc$tickPrevZ = v;
        } else {
            e.mcc$local_prevPosZ = v;
        }
    }

    public static double mcc$get$lastTickPosX(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.xOld : e.mcc$local_lastTickPosX;
    }

    public static void mcc$set$lastTickPosX(Entity e, double v) {
        var m = e.mcc$entity;
        if (m != null) {
            m.xOld = v;
            if (m.level() != null && m.level().isClientSide()) m.xo = mcc$keepPrev(e, m, 0, m.xo, v);
        } else {
            e.mcc$local_lastTickPosX = v;
        }
    }

    public static double mcc$get$lastTickPosY(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.yOld + e.mcc$yShift() + e.mcc$posYOff() : e.mcc$local_lastTickPosY;
    }

    public static void mcc$set$lastTickPosY(Entity e, double v) {
        var m = e.mcc$entity;
        if (m != null) {
            double y = v - e.mcc$yShift() - e.mcc$posYOff();
            m.yOld = y;
            if (m.level() != null && m.level().isClientSide()) m.yo = mcc$keepPrev(e, m, 1, m.yo, y);
        } else {
            e.mcc$local_lastTickPosY = v;
        }
    }

    public static double mcc$get$lastTickPosZ(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.zOld : e.mcc$local_lastTickPosZ;
    }

    public static void mcc$set$lastTickPosZ(Entity e, double v) {
        var m = e.mcc$entity;
        if (m != null) {
            m.zOld = v;
            if (m.level() != null && m.level().isClientSide()) m.zo = mcc$keepPrev(e, m, 2, m.zo, v);
        } else {
            e.mcc$local_lastTickPosZ = v;
        }
    }

    /**
     * A legacy write to an entity's motion fields: other entities are re-synced to their trackers, as 1.7.10 code expects of what it
     * moves. A player's own motion is not sent: 1.7.10 never synced it (only velocityChanged, set explicitly, did), the client runs the
     * same block and item code itself, and the server's copy is not the player's real velocity (a cloud block slowing a fall
     * wrote the server's near-zero motion to the client every tick, which cancelled every jump).
     */
    private static void mcc$velocityChanged(net.minecraft.world.entity.Entity m) {
        if (m instanceof net.minecraft.server.level.ServerPlayer) return;
        // a mob's motion writes inside its own update are routine movement (Invasion's mobs wrote every tick: 150+ velocity packets a second)
        if (org.kylebeep.legacyconnector.v1_7_10.entity.LegacyMobHost.mcc$inOwnTick(m)) return;
        m.hurtMarked = true;
    }

    public static double mcc$get$motionX(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.getDeltaMovement().x : e.mcc$local_motionX;
    }

    public static void mcc$set$motionX(Entity e, double v) {
        var m = e.mcc$entity;
        if (m != null) {
            if (!Double.isFinite(v)) return; // a mod divided 0 by 0: the game would move the entity to nowhere
            m.setDeltaMovement(v, m.getDeltaMovement().y, m.getDeltaMovement().z); mcc$velocityChanged(m);
        } else {
            e.mcc$local_motionX = v;
        }
    }

    public static double mcc$get$motionY(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.getDeltaMovement().y : e.mcc$local_motionY;
    }

    public static void mcc$set$motionY(Entity e, double v) {
        var m = e.mcc$entity;
        if (m != null) {
            if (!Double.isFinite(v)) return; // a mod divided 0 by 0: the game would move the entity to nowhere
            m.setDeltaMovement(m.getDeltaMovement().x, v, m.getDeltaMovement().z); mcc$velocityChanged(m);
        } else {
            e.mcc$local_motionY = v;
        }
    }

    public static double mcc$get$motionZ(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.getDeltaMovement().z : e.mcc$local_motionZ;
    }

    public static void mcc$set$motionZ(Entity e, double v) {
        var m = e.mcc$entity;
        if (m != null) {
            if (!Double.isFinite(v)) return; // a mod divided 0 by 0: the game would move the entity to nowhere
            m.setDeltaMovement(m.getDeltaMovement().x, m.getDeltaMovement().y, v); mcc$velocityChanged(m);
        } else {
            e.mcc$local_motionZ = v;
        }
    }

    public static float mcc$get$rotationYaw(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.getYRot() + e.mcc$yawShift : e.mcc$local_rotationYaw;
    }

    public static void mcc$set$rotationYaw(Entity e, float v) {
        var m = e.mcc$entity;
        if (m != null) {
            m.setYRot(v - e.mcc$yawShift);
            if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) ClientYaw.syncHead(m, v);
        } else {
            e.mcc$local_rotationYaw = v;
        }
    }

    public static float mcc$get$rotationPitch(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.getXRot() : e.mcc$local_rotationPitch;
    }

    public static void mcc$set$rotationPitch(Entity e, float v) {
        var m = e.mcc$entity;
        if (m != null) {
            m.setXRot(v);
        } else {
            e.mcc$local_rotationPitch = v;
        }
    }

    public static float mcc$get$prevRotationYaw(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.yRotO + e.mcc$yawShift : e.mcc$local_prevRotationYaw;
    }

    public static void mcc$set$prevRotationYaw(Entity e, float v) {
        var m = e.mcc$entity;
        if (m != null) {
            m.yRotO = v - e.mcc$yawShift;
            if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) ClientYaw.syncPrevHead(m, v);
        } else {
            e.mcc$local_prevRotationYaw = v;
        }
    }

    /** Client-only head-yaw sync for camera stand-ins, isolated so dedicated servers never load {@code RemotePlayer}. */
    private static final class ClientYaw {
        static void syncHead(net.minecraft.world.entity.Entity m, float v) {
            if (m instanceof net.minecraft.client.player.RemotePlayer rp) rp.setYHeadRot(v);
        }

        static void syncPrevHead(net.minecraft.world.entity.Entity m, float v) {
            if (m instanceof net.minecraft.client.player.RemotePlayer rp) rp.yHeadRotO = v;
        }
    }

    public static float mcc$get$prevRotationPitch(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.xRotO : e.mcc$local_prevRotationPitch;
    }

    public static void mcc$set$prevRotationPitch(Entity e, float v) {
        var m = e.mcc$entity;
        if (m != null) {
            m.xRotO = v;
        } else {
            e.mcc$local_prevRotationPitch = v;
        }
    }

    public static int mcc$get$fire(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.getRemainingFireTicks() : e.mcc$local_fire;
    }

    public static void mcc$set$fire(Entity e, int value) {
        var m = e.mcc$entity;
        if (m != null) m.setRemainingFireTicks(value);
        else e.mcc$local_fire = value;
    }

    public static boolean mcc$get$onGround(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.onGround() : e.mcc$local_onGround;
    }

    public static void mcc$set$onGround(Entity e, boolean v) {
        var m = e.mcc$entity;
        if (m != null) {
            m.setOnGround(v);
        } else {
            e.mcc$local_onGround = v;
        }
    }

    public static boolean mcc$get$isDead(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.isRemoved() : e.mcc$local_isDead;
    }

    /** Whether the entity is in its world (JourneyMap maps only while the player is: the declared field stayed false). */
    public static boolean mcc$get$addedToChunk(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.isAddedToLevel() && !m.isRemoved() : e.mcc$local_addedToChunk;
    }

    /** Chunk bookkeeping of the legacy world: the modern entity keeps its own. */
    public static void mcc$set$addedToChunk(Entity e, boolean v) {
        e.mcc$local_addedToChunk = v;
    }

    public static void mcc$set$isDead(Entity e, boolean v) {
        var m = e.mcc$entity;
        if (m != null) {
            if (v) org.kylebeep.legacyconnector.core.entity.EffectsAfterRemoval.discard(m);
            // an entity the mod kept after its removal and spawns again; a player's return is the game's own matter
            else if (m.isRemoved() && !(m instanceof net.minecraft.world.entity.player.Player)) m.revive();
        } else {
            e.mcc$local_isDead = v;
        }
    }

    /** Phantom field: the chunk (section) the entity is in. */
    @Deprecated
    public int chunkCoordX;

    public static int mcc$get$chunkCoordX(Entity e) {
        return net.minecraft.util.Mth.floor(mcc$get$posX(e)) >> 4;
    }

    public static void mcc$set$chunkCoordX(Entity e, int v) {
        // follows the position
    }

    /** Phantom field: the chunk (section) the entity is in. */
    @Deprecated
    public int chunkCoordY;

    public static int mcc$get$chunkCoordY(Entity e) {
        return net.minecraft.util.Mth.clamp(net.minecraft.util.Mth.floor(mcc$get$posY(e)) >> 4, 0, 15);
    }

    public static void mcc$set$chunkCoordY(Entity e, int v) {
        // follows the position
    }

    /** Phantom field: the chunk (section) the entity is in. */
    @Deprecated
    public int chunkCoordZ;

    public static int mcc$get$chunkCoordZ(Entity e) {
        return net.minecraft.util.Mth.floor(mcc$get$posZ(e)) >> 4;
    }

    public static void mcc$set$chunkCoordZ(Entity e, int v) {
        // follows the position
    }

    public static int mcc$get$ticksExisted(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.tickCount : e.mcc$local_ticksExisted;
    }

    public static void mcc$set$ticksExisted(Entity e, int v) {
        var m = e.mcc$entity;
        if (m != null) {
            m.tickCount = v;
        } else {
            e.mcc$local_ticksExisted = v;
        }
    }

    public static float mcc$get$fallDistance(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.fallDistance : e.mcc$local_fallDistance;
    }

    public static void mcc$set$fallDistance(Entity e, float v) {
        var m = e.mcc$entity;
        if (m != null) {
            m.fallDistance = v;
        } else {
            e.mcc$local_fallDistance = v;
        }
    }

    public static boolean mcc$get$isAirBorne(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.hasImpulse : e.mcc$local_isAirBorne;
    }

    public static void mcc$set$isAirBorne(Entity e, boolean v) {
        var m = e.mcc$entity;
        if (m != null) {
            m.hasImpulse = v;
        } else {
            e.mcc$local_isAirBorne = v;
        }
    }

    public static boolean mcc$get$isCollidedHorizontally(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.horizontalCollision : e.mcc$local_isCollidedHorizontally;
    }

    public static void mcc$set$isCollidedHorizontally(Entity e, boolean v) {
        var m = e.mcc$entity;
        if (m != null) {
            m.horizontalCollision = v;
        } else {
            e.mcc$local_isCollidedHorizontally = v;
        }
    }

    public static boolean mcc$get$isCollidedVertically(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.verticalCollision : e.mcc$local_isCollidedVertically;
    }

    public static void mcc$set$isCollidedVertically(Entity e, boolean v) {
        var m = e.mcc$entity;
        if (m != null) {
            m.verticalCollision = v;
        } else {
            e.mcc$local_isCollidedVertically = v;
        }
    }

    public static boolean mcc$get$isCollided(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.horizontalCollision || m.verticalCollision : e.mcc$local_isCollided;
    }

    public static void mcc$set$isCollided(Entity e, boolean v) {
        var m = e.mcc$entity;
        if (m != null) {
            // read-only in modern Minecraft;
        } else {
            e.mcc$local_isCollided = v;
        }
    }

    public static int mcc$get$hurtResistantTime(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.invulnerableTime : e.mcc$local_hurtResistantTime;
    }

    public static void mcc$set$hurtResistantTime(Entity e, int v) {
        var m = e.mcc$entity;
        if (m != null) {
            m.invulnerableTime = v;
        } else {
            e.mcc$local_hurtResistantTime = v;
        }
    }

    public static boolean mcc$get$noClip(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.noPhysics : e.mcc$local_noClip;
    }

    public static void mcc$set$noClip(Entity e, boolean v) {
        var m = e.mcc$entity;
        e.mcc$local_noClip = v;
        if (m != null) {
            if (!v && m.isSpectator()) return;
            m.noPhysics = v;
        }
    }

    /** What legacy code last wrote as noClip. A player's own field is set to {@code isSpectator()} at the start of every tick now; 1.7.10 left it alone. */
    public static boolean mcc$heldNoClip(Entity e) {
        return e.mcc$local_noClip;
    }

    public static boolean mcc$get$ignoreFrustumCheck(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.noCulling : e.mcc$local_ignoreFrustumCheck;
    }

    public static void mcc$set$ignoreFrustumCheck(Entity e, boolean v) {
        var m = e.mcc$entity;
        if (m != null) {
            m.noCulling = v;
        } else {
            e.mcc$local_ignoreFrustumCheck = v;
        }
    }

    public static float mcc$get$width(Entity e) {
        var m = e.mcc$entity;
        if (m instanceof net.minecraft.world.entity.player.Player p) return mcc$legacyPlayerSize(p, false);
        return m != null ? m.getBbWidth() : e.mcc$local_width;
    }

    /**
     * A player's size as 1.7.10 code reads it: the same in every pose (1.7.10 had no crouching or swimming size), i.e. a legacy write's size
     * while one holds and the standing size otherwise, so a mod that adds to the height and later takes the same amount off writes the
     * default back (which ends its override).
     */
    private static float mcc$legacyPlayerSize(net.minecraft.world.entity.player.Player p, boolean height) {
        float set = height ? org.kylebeep.legacyconnector.core.LegacyEntitySizes.storedHeight(p) : org.kylebeep.legacyconnector.core.LegacyEntitySizes.storedWidth(p);
        if (set == set) return set;
        var standing = p.getDimensions(net.minecraft.world.entity.Pose.STANDING);
        return height ? standing.height() : standing.width();
    }

    public static void mcc$set$width(Entity e, float v) {
        var m = e.mcc$entity;
        if (m != null) {
            // the modern entity takes its size from its dimensions: a hosted legacy entity resizes its host, any other one gets a size override
            var host = e.mcc$host();
            if (host != null) host.mcc$setSize(v, m.getBbHeight());
            else if (e.mcc$keepsBox()) {
                mcc$get$boundingBox(e);
                var box = m.getBoundingBox();
                org.kylebeep.legacyconnector.core.LegacyEntitySizes.setWidth(m, v, true);
                m.setBoundingBox(box);
            } else org.kylebeep.legacyconnector.core.LegacyEntitySizes.setWidth(m, v, true);
        } else {
            e.mcc$local_width = v;
        }
    }

    public static float mcc$get$height(Entity e) {
        var m = e.mcc$entity;
        if (m instanceof net.minecraft.world.entity.player.Player p) return mcc$legacyPlayerSize(p, true);
        return m != null ? m.getBbHeight() : e.mcc$local_height;
    }

    public static void mcc$set$height(Entity e, float v) {
        var m = e.mcc$entity;
        if (m != null) {
            // the modern entity takes its size from its dimensions: a hosted legacy entity resizes its host, any other one gets a size override
            var host = e.mcc$host();
            if (host != null) host.mcc$setSize(m.getBbWidth(), v);
            else if (e.mcc$keepsBox()) {
                mcc$get$boundingBox(e); // what the mod changed so far
                var box = m.getBoundingBox();
                org.kylebeep.legacyconnector.core.LegacyEntitySizes.setHeight(m, v, true);
                m.setBoundingBox(box);
            } else org.kylebeep.legacyconnector.core.LegacyEntitySizes.setHeight(m, v, true);
        } else {
            e.mcc$local_height = v;
        }
    }

    public float mcc$localStepHeight() {
        return mcc$local_stepHeight;
    }

    public static float mcc$get$stepHeight(Entity e) {
        if (!Float.isNaN(e.mcc$oddStepHeight)) return e.mcc$oddStepHeight;
        var m = e.mcc$entity;
        return m instanceof net.minecraft.world.entity.LivingEntity ? m.maxUpStep() : e.mcc$local_stepHeight;
    }

    public static void mcc$set$stepHeight(Entity e, float v) {
        // the attribute clamps to 0..10: Advanced Lightsabers negates the field around its second draw of a mob and negates it back, which
        // left every highlighted mob with a step height of 0 and highlighted only once (force sight, battle meditation)
        var m = e.mcc$entity;
        e.mcc$oddStepHeight = m instanceof net.minecraft.world.entity.LivingEntity && (v < 0.0F || v > 10.0F) ? v : Float.NaN;
        if (m instanceof net.minecraft.world.entity.LivingEntity living) {
            // Modern step height is an attribute; a transient modifier makes the entity's value the assigned one (Gem boots, ...).
            var attr = living.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.STEP_HEIGHT);
            if (attr != null) {
                var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "legacy_step_height");
                double wanted = v - attr.getBaseValue();
                var old = attr.getModifier(id);
                if (old != null && old.amount() == wanted) return;
                attr.removeModifier(id);
                if (wanted != 0.0D) {
                    attr.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(id, wanted,
                            net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
                }
            }
        } else {
            e.mcc$local_stepHeight = v;
            if (m != null) org.kylebeep.legacyconnector.core.LegacyStepHeight.set(m, v);
        }
    }

    public static int mcc$get$timeUntilPortal(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.getPortalCooldown() : e.mcc$local_timeUntilPortal;
    }

    public static void mcc$set$timeUntilPortal(Entity e, int v) {
        var m = e.mcc$entity;
        if (m != null) {
            m.setPortalCooldown(v);
        } else {
            e.mcc$local_timeUntilPortal = v;
        }
    }

    public static boolean mcc$get$inWater(Entity e) {
        if (e.mcc$waterCall != null) return e.mcc$waterCall.inWater;
        var m = e.mcc$entity;
        return m != null ? m.isInWater() : e.mcc$local_inWater;
    }

    public static void mcc$set$inWater(Entity e, boolean v) {
        if (e.mcc$waterCall != null) e.mcc$waterCall.inWater = v;
        var m = e.mcc$entity;
        if (m != null) {
            // outside the water call read-only in modern Minecraft;
        } else {
            e.mcc$local_inWater = v;
        }
    }

    public static int mcc$get$dimension(Entity e) {
        var m = e.mcc$entity;
        return m != null ? org.kylebeep.legacyconnector.core.WrittenDimension.read(e.mcc$writtenDimension, m, WorldProvider.dimensionId(m.level().dimension())) : e.mcc$local_dimension;
    }

    public static void mcc$set$dimension(Entity e, int v) {
        var m = e.mcc$entity;
        if (m != null) {
            e.mcc$writtenDimension = org.kylebeep.legacyconnector.core.WrittenDimension.of(m, v);
        } else {
            e.mcc$local_dimension = v;
        }
    }

    public static boolean mcc$get$velocityChanged(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.hurtMarked : e.mcc$local_velocityChanged;
    }

    public static void mcc$set$velocityChanged(Entity e, boolean v) {
        var m = e.mcc$entity;
        if (m != null) {
            m.hurtMarked = v;
        } else {
            e.mcc$local_velocityChanged = v;
        }
    }

    /**
     * The level accessor to answer {@code worldObj} with instead of the entity's own level: spawn checks during chunk
     * generation run against the generation region (asking the real level for a chunk under generation deadlocks).
     */
    public net.minecraft.world.level.LevelAccessor mcc$worldOverride;

    /**
     * The generation region to read blocks, light and biomes through: {@link #mcc$worldOverride}, or the one this thread generates in the entity's level (a
     * mod's own spawner in its populate event makes mobs and asks them whether they may stand there); null: the entity's own level.
     */
    public final net.minecraft.world.level.LevelAccessor mcc$region() {
        if (mcc$worldOverride != null) return mcc$worldOverride;
        var m = mcc$entity;
        if (m == null || !World.mcc$inRegion()) return null;
        World world = World.mcc$wrap(m.level());
        var access = world == null ? null : world.mcc$access();
        return access instanceof net.minecraft.world.level.Level ? null : access;
    }

    /** {@link #mcc$region}, or the entity's own level. */
    protected final net.minecraft.world.level.LevelAccessor mcc$around() {
        var region = mcc$region();
        return region != null ? region : mcc$entity.level();
    }

    /**
     * A world object a mod assigned to {@code worldObj} that is not the entity's own world: a proxy world (MineFactory's grinder moves the mob
     * into its own WorldServer subclass so the drops and experience of its death arrive at the machine). Reads answer it, entity drops
     * go through it ({@link #entityDropItem}) and the modern death drops and experience of the entity are handed to it
     * ({@code EventBridge1710}).
     */
    public World mcc$worldProxy;

    public static void mcc$set$worldObj(Entity e, World w) {
        var m = e.mcc$entity;
        if (m == null) e.mcc$world = w; // nothing of the game stands for it: the field is all there is
        if (w == null || m == null) {
            e.mcc$worldProxy = null;
            return;
        }
        // the entity's own world (any view of its level) is no proxy
        World natural = World.mcc$wrap(m.level());
        e.mcc$worldProxy = natural != null && natural.getClass() == w.getClass() ? null : w;
    }

    public static World mcc$get$worldObj(Entity e) {
        if (e.mcc$worldProxy != null) return e.mcc$worldProxy;
        var override = e.mcc$worldOverride;
        if (override != null) return World.mcc$wrap(override);
        var m = e.mcc$entity;
        return m != null ? World.mcc$wrap(m.level()) : e.mcc$world;
    }

    /** The box {@code boundingBox} answers with, and its bounds when last synchronised with the modern entity. */
    private AxisAlignedBB mcc$bbLive;
    private final double[] mcc$bbSeen = new double[6];

    /**
     * 1.7.10's {@code boundingBox} was one final, mutable box: mods move entities by changing it in place
     * ({@code boundingBox.offset(...)}, {@code setBounds}, field writes) and derive the position from it (Traincraft rail
     * movement). The same box is answered every time; changes a mod made since the last read go to the modern entity, otherwise
     * it is refreshed from the modern entity's box.
     */
    public static AxisAlignedBB mcc$get$boundingBox(Entity e) {
        var m = e.mcc$entity;
        if (m == null) {
            if (e.mcc$bbLive == null) {
                double hw = (e.mcc$local_width > 0.0F ? e.mcc$local_width : 0.6F) * 0.5D;
                double h = e.mcc$local_height > 0.0F ? e.mcc$local_height : 1.8F;
                double minY = e.mcc$local_posY - e.yOffset;
                e.mcc$bbLive = AxisAlignedBB.getBoundingBox(
                        e.mcc$local_posX - hw, minY, e.mcc$local_posZ - hw,
                        e.mcc$local_posX + hw, minY + h, e.mcc$local_posZ + hw);
            }
            return e.mcc$bbLive;
        }
        var live = e.mcc$bbLive;
        double[] seen = e.mcc$bbSeen;
        if (live == null) {
            live = e.mcc$bbLive = AxisAlignedBB.mcc$of(m.getBoundingBox());
        } else if (live.minX != seen[0] || live.minY != seen[1] || live.minZ != seen[2]
                || live.maxX != seen[3] || live.maxY != seen[4] || live.maxZ != seen[5]) {
            // what the mod changed goes onto the modern box, which may have moved since the last read (a teleport, a new size)
            var box = m.getBoundingBox();
            live.minX = mcc$onto(box.minX, live.minX, seen[0]);
            live.minY = mcc$onto(box.minY, live.minY, seen[1]);
            live.minZ = mcc$onto(box.minZ, live.minZ, seen[2]);
            live.maxX = mcc$onto(box.maxX, live.maxX, seen[3]);
            live.maxY = mcc$onto(box.maxY, live.maxY, seen[4]);
            live.maxZ = mcc$onto(box.maxZ, live.maxZ, seen[5]);
            if (live.maxY < live.minY) live.maxY = live.minY + box.getYsize(); // the bottom was raised over a box that a new size made low
            m.setBoundingBox(new net.minecraft.world.phys.AABB(live.minX, live.minY, live.minZ, live.maxX, live.maxY, live.maxZ));
            e.mcc$boxChanged = true;
        } else {
            var box = m.getBoundingBox();
            live.minX = box.minX;
            live.minY = box.minY;
            live.minZ = box.minZ;
            live.maxX = box.maxX;
            live.maxY = box.maxY;
            live.maxZ = box.maxZ;
        }
        seen[0] = live.minX;
        seen[1] = live.minY;
        seen[2] = live.minZ;
        seen[3] = live.maxX;
        seen[4] = live.maxY;
        seen[5] = live.maxZ;
        return live;
    }

    /** One side of the box: the written value as it is while the modern side stands where the mod read it, else the mod's change of it. */
    private static double mcc$onto(double now, double written, double read) {
        return now == read ? written : now + (written - read);
    }

    public static Entity mcc$get$riddenByEntity(Entity e) {
        if (e.mcc$partOwner != null && e.mcc$partOwner.mcc$entity != null) {
            var rider = org.kylebeep.legacyconnector.core.host.PartRiding.riderOf(e.mcc$partOwner.mcc$entity, e.mcc$partIndex);
            if (rider != null) return EntityBridge.wrap(rider);
        }
        var m = e.mcc$entity;
        return m != null ? EntityBridge.wrap(org.kylebeep.legacyconnector.core.host.PartRiding.firstOwnRider(m)) : null;
    }

    /** What a mod put into {@code ridingEntity} that is in no level: an object of its own, to be asked when the game saves the field. */
    private Entity mcc$standIn;

    /**
     * Only such an object is kept (Gadomancy's golems put one there while they are saved and end their save in its {@code writeMountToNBT}), until the field
     * is written again. Getting on and off is {@link #mountEntity}'s: mods also empty the field for a moment and put the mount back.
     */
    public static void mcc$set$ridingEntity(Entity e, Entity vehicle) {
        e.mcc$standIn = mcc$outside(vehicle) ? vehicle : null;
    }

    /** Whether it is in no level: made by a mod and never spawned, and no part of an entity that is. */
    private static boolean mcc$outside(Entity vehicle) {
        return vehicle != null && vehicle.mcc$partOwner == null && (vehicle.mcc$entity == null || !vehicle.mcc$entity.isAddedToLevel());
    }

    public static Entity mcc$get$ridingEntity(Entity e) {
        if (mcc$outside(e.mcc$standIn)) return e.mcc$standIn;
        var m = e.mcc$entity;
        if (m == null) return null;
        Entity vehicle = EntityBridge.wrap(m.getVehicle());
        int seat = org.kylebeep.legacyconnector.core.host.PartRiding.seat(m);
        if (seat < 0 || vehicle == null) return vehicle;
        var parts = vehicle.mcc$boundParts();
        return seat < parts.size() ? parts.get(seat) : vehicle;
    }

    public static java.util.UUID mcc$get$entityUniqueID(Entity e) {
        var m = e.mcc$entity;
        if (m != null) return m.getUUID();
        if (e.mcc$uuid == null) e.mcc$uuid = UUID.randomUUID();
        return e.mcc$uuid;
    }

    // ------------------------------------------------------------------ shim-internal accessors

    public double mcc$x() {
        return mcc$get$posX(this);
    }

    public double mcc$y() {
        return mcc$get$posY(this);
    }

    public double mcc$z() {
        return mcc$get$posZ(this);
    }

    public net.minecraft.world.entity.Entity mcc$entity() {
        return mcc$entity;
    }

    public World mcc$world() {
        return mcc$get$worldObj(this);
    }

    // ------------------------------------------------------------------ API

    public int getEntityId() {
        // a part the mod did not put into the level (its own number would differ between client and server) has the number
        // today's game gives its hit box, the same on both sides (FML renumbered the client's parts to the server's)
        if (mcc$partOwner != null && mcc$partOwner.mcc$entity != null && (mcc$entity == null || !mcc$entity.isAddedToLevel()))
            return org.kylebeep.legacyconnector.core.host.LegacyPartEntity.partId(mcc$partOwner.mcc$entity.getId(), mcc$partIndex);
        return mcc$entity == null ? mcc$localId : mcc$entity.getId();
    }

    /** The multi-part entity this is a part of, once {@link #mcc$boundParts} has run for it. */
    public Entity mcc$partOwner;
    public int mcc$partIndex;

    /** {@link #getParts} without gaps and without this entity, in the order of the hosted hit boxes; each part learns its owner and number. */
    public java.util.List<Entity> mcc$boundParts() {
        Entity[] parts = getParts();
        if (parts == null || parts.length == 0) return java.util.List.of();
        java.util.List<Entity> out = new java.util.ArrayList<>(parts.length);
        for (Entity part : parts) {
            if (part == null || part == this) continue;
            part.mcc$partOwner = this;
            part.mcc$partIndex = out.size();
            out.add(part);
        }
        return out;
    }

    /** What the entity holds and wears (held item, boots, leggings, chestplate, helmet): none for entities that carry nothing (living ones override). */
    public legacyconnector.v1_7_10.net.minecraft.item.ItemStack[] getLastActiveItems() {
        return null;
    }

    /** Credits {@code score} points for killing {@code killed}; only players keep a score (living entities override). */
    public void addToPlayerScore(Entity killed, int score) {
    }

    /** Phantom field: accesses are redirected to {@code mcc$get$entityId} (mods put it in packets; the plain field stayed 0). */
    @Deprecated
    public int entityId;

    public static int mcc$get$entityId(Entity e) {
        return e.getEntityId();
    }

    public static void mcc$set$entityId(Entity e, int id) {
        if (e.mcc$entity == null) e.mcc$localId = id;
        else e.mcc$entity.setId(id);
    }

    /** What the game attacks and uses in place of this entity: its modern one, or its owner's hit box for a part that is no entity of the level itself. */
    public final net.minecraft.world.entity.Entity mcc$target() {
        if (mcc$partOwner == null || mcc$partOwner.mcc$entity == null || mcc$entity != null && mcc$entity.isAddedToLevel()) return mcc$entity;
        var box = org.kylebeep.legacyconnector.core.host.LegacyPartEntity.of(mcc$partOwner.mcc$entity, mcc$partIndex);
        return box != null ? box : mcc$entity;
    }

    private int mcc$localId = -1;

    /**
     * Mods number client-side entities they build from their own spawn packets before adding them. The id of a modern entity
     * already in a level is left alone: its level looks entities up by id and would lose it.
     */
    public void setEntityId(int id) {
        if (mcc$entity == null) mcc$localId = id;
        else if (!mcc$entity.isAddedToLevel()) mcc$entity.setId(id);
    }

    /** Forge: the id that persists across sessions (the player's profile id). */
    public UUID getPersistentID() {
        return getUniqueID();
    }

    public UUID getUniqueID() {
        return mcc$get$entityUniqueID(this);
    }

    public String getCommandSenderName() {
        if (mcc$entity instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost && !mcc$entity.hasCustomName()) {
            String inherited = mcc$inheritedVanillaName(getClass());
            if (inherited != null) return inherited;
        }
        return mcc$entity == null ? getClass().getSimpleName() : mcc$entity.getName().getString();
    }

    private static final java.util.Map<Class<?>, java.util.Optional<net.minecraft.world.entity.EntityType<?>>> INHERITED_NAMES = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The name of a legacy entity no one registered (a mod spawns a plain {@code EntityArrow}, or a subclass it never registered): 1.7.10
     * named it by its class's EntityList entry, so a vanilla class (or the nearest vanilla class it extends, before any registered mod class)
     * takes the modern vanilla type's name ("Arrow") instead of the Java class name ("EntityArrow"). Null for a registered entity or one
     * with no vanilla ancestor.
     */
    private static String mcc$inheritedVanillaName(Class<?> cls) {
        return INHERITED_NAMES.computeIfAbsent(cls, c -> {
            for (Class<?> k = c; k != null && Entity.class.isAssignableFrom(k); k = k.getSuperclass()) {
                if (legacyconnector.v1_7_10.cpw.mods.fml.common.registry.EntityRegistry.mcc$registered(k) != null) return java.util.Optional.empty();
                String legacyName = EntityList.classToStringMapping.get(k);
                if (legacyName == null) continue;
                var type = legacyconnector.v1_7_10.net.minecraft.tileentity.MobSpawnerBaseLogic.typeFor(legacyName);
                if (type == null || !"minecraft".equals(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type).getNamespace())) return java.util.Optional.empty();
                return java.util.Optional.<net.minecraft.world.entity.EntityType<?>>of(type);
            }
            return java.util.Optional.empty();
        }).map(t -> t.getDescription().getString()).orElse(null);
    }

    public IChatComponent getFormattedCommandSenderName() {
        return new ChatComponentText(getCommandSenderName());
    }

    @Override
    public void addChatMessage(IChatComponent message) {
        if (mcc$entity != null) mcc$entity.sendSystemMessage(message.mcc$toModern());
    }

    @Override
    public boolean canCommandSenderUseCommand(int level, String command) {
        return false;
    }

    @Override
    public ChunkCoordinates getPlayerCoordinates() {
        return new ChunkCoordinates((int) Math.floor(mcc$x()), (int) Math.floor(mcc$y() + 0.5), (int) Math.floor(mcc$z()));
    }

    @Override
    public World getEntityWorld() {
        return mcc$world();
    }

    public void setWorld(World world) {
        this.mcc$world = world;
    }

    /** Lifts the entity out of the blocks it stands in and stops it (a player at a new place). */
    protected void preparePlayerToSpawn() {
        org.kylebeep.legacyconnector.core.SpawnPlacement.liftToFreeSpace(mcc$entity);
    }

    /** Whether the class of the old game itself does something in this method that the modern base does not: a host asks it then, as it asks a mod's own. */
    public boolean mcc$answers(String method) {
        return false;
    }

    public void setDead() {
        if (mcc$entity != null) {
            if (!(mcc$entity instanceof net.minecraft.world.entity.player.Player)) org.kylebeep.legacyconnector.v1_6_4.bridge.OneWorld125.change(this, Entity::setDead);
            if (!mcc$entity.isRemoved()) org.kylebeep.legacyconnector.core.entity.EffectsAfterRemoval.discard(mcc$entity);
        } else mcc$set$isDead(this, true);
    }

    public boolean isEntityAlive() {
        return mcc$entity != null ? mcc$entity.isAlive() : !mcc$get$isDead(this);
    }

    /** Legacy y is {@code posY}: the modern feet y plus {@link #mcc$posYShift} (eye level for the local player, mid-height for carts). */
    public void setPosition(double x, double y, double z) {
        mcc$posYOffset = 0;
        if (mcc$entity != null) mcc$entity.setPos(x, y - mcc$placeShift(), z);
        else {
            mcc$set$posX(this, x);
            mcc$set$posY(this, y);
            mcc$set$posZ(this, z);
            if (mcc$bbLive != null) {
                double hw = (mcc$local_width > 0.0F ? mcc$local_width : 0.6F) * 0.5D;
                double h = mcc$local_height > 0.0F ? mcc$local_height : 1.8F;
                double minY = y - yOffset;
                mcc$bbLive.setBounds(x - hw, minY, z - hw, x + hw, minY + h, z + hw);
            }
        }
    }

    /** {@code y} is where the entity stands (the modern y): 1.7.10 added {@code yOffset} to it to get posY. */
    public void setLocationAndAngles(double x, double y, double z, float yaw, float pitch) {
        if (mcc$entity != null) {
            mcc$placeShift();
            mcc$entity.moveTo(x, y, z, yaw - mcc$yawShift, pitch);
            mcc$rememberPrev(x, y, z); // 1.7.10 set prevPos with the position here
        } else {
            setPosition(x, y + mcc$yShift(), z);
            mcc$local_prevPosX = mcc$local_lastTickPosX = mcc$local_posX;
            mcc$local_prevPosY = mcc$local_lastTickPosY = mcc$local_posY;
            mcc$local_prevPosZ = mcc$local_lastTickPosZ = mcc$local_posZ;
            mcc$set$rotationYaw(this, yaw);
            mcc$set$rotationPitch(this, pitch);
        }
    }

    /** Unlike {@link #setLocationAndAngles}, {@code y} is the legacy posY. */
    public void setPositionAndRotation(double x, double y, double z, float yaw, float pitch) {
        if (mcc$entity != null) {
            double feet = y - mcc$placeShift();
            mcc$entity.moveTo(x, feet, z, yaw - mcc$yawShift, pitch);
            mcc$rememberPrev(x, feet, z);
        } else {
            setPosition(x, y, z);
            mcc$local_prevPosX = mcc$local_posX;
            mcc$local_prevPosY = mcc$local_posY;
            mcc$local_prevPosZ = mcc$local_posZ;
            mcc$set$rotationYaw(this, yaw);
            mcc$set$rotationPitch(this, pitch);
            mcc$set$prevRotationYaw(this, yaw);
            mcc$set$prevRotationPitch(this, pitch);
        }
    }

    public void setRotation(float yaw, float pitch) {
        mcc$set$rotationYaw(this, yaw % 360.0F);
        mcc$set$rotationPitch(this, pitch % 360.0F);
    }

    public void setVelocity(double x, double y, double z) {
        if (mcc$entity != null) mcc$entity.setDeltaMovement(x, y, z);
        else {
            mcc$set$motionX(this, x);
            mcc$set$motionY(this, y);
            mcc$set$motionZ(this, z);
        }
    }

    public void addVelocity(double x, double y, double z) {
        if (mcc$entity != null) {
            if (Double.isFinite(x + y + z)) mcc$entity.push(x, y, z);
        } else {
            setVelocity(mcc$get$motionX(this) + x, mcc$get$motionY(this) + y, mcc$get$motionZ(this) + z);
        }
    }

    /** Speeds the entity up along its facing by the given input (1.7.10's movement and flight steering; Fisk's web swinging). */
    public void moveFlying(float strafe, float forward, float friction) {
        if (mcc$entity != null) mcc$entity.moveRelative(friction, new net.minecraft.world.phys.Vec3(strafe, 0, forward));
    }

    public void moveEntity(double dx, double dy, double dz) {
        if (mcc$entity != null) {
            mcc$positionFromBox();
            try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(mcc$entity, org.kylebeep.legacyconnector.core.swap.SwapSlot.MOVE)) {
                org.kylebeep.legacyconnector.v1_7_10.entity.HostForwards1710.baseMove(this, () ->
                        mcc$entity.move(net.minecraft.world.entity.MoverType.SELF, new net.minecraft.world.phys.Vec3(dx, dy, dz)));
            }
            mcc$posYOffset = 0; // 1.7.10 took posY from the moved box here
        } else if (mcc$inOwnWorld()) mcc$ownMove(dx, dy, dz);
        else setPosition(mcc$x() + dx, mcc$y() + dy, mcc$z() + dz);
    }

    public float getDistanceToEntity(Entity other) {
        return (float) Math.sqrt(getDistanceSqToEntity(other));
    }

    public double getDistanceSqToEntity(Entity other) {
        return getDistanceSq(other.mcc$x(), other.mcc$y(), other.mcc$z());
    }

    public double getDistanceSq(double x, double y, double z) {
        var m = mcc$entity;
        // Through the modern entity, which mods that move blocks elsewhere hook: Sable keeps a ship's blocks ~20 million blocks
        // away and maps distances to them, so a legacy container on a ship (Thaumcraft's arcane workbench) closed at once. The
        // target moves with the legacy y offset (the client player's eye-level posY), so plain worlds get the 1.7.10 result.
        // The point is projected first (WorldPositions): a point of a ship's plot measures from where the ship shows.
        if (m != null) {
            var p = org.kylebeep.legacyconnector.core.WorldPositions.project(m.level(), x, y - (mcc$y() - m.getY()), z);
            return m.distanceToSqr(p.x, p.y, p.z);
        }
        double dx = mcc$x() - x, dy = mcc$y() - y, dz = mcc$z() - z;
        return dx * dx + dy * dy + dz * dz;
    }

    public double getDistance(double x, double y, double z) {
        return Math.sqrt(getDistanceSq(x, y, z));
    }

    /** The position interpolated between the previous and the current tick ({@code 1.0F}: the current one). */
    public Vec3 getPosition(float partialTicks) {
        if (partialTicks == 1.0F) return Vec3.createVectorHelper(mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this));
        double px = mcc$get$prevPosX(this), py = mcc$get$prevPosY(this), pz = mcc$get$prevPosZ(this);
        return Vec3.createVectorHelper(px + (mcc$get$posX(this) - px) * partialTicks, py + (mcc$get$posY(this) - py) * partialTicks,
                pz + (mcc$get$posZ(this) - pz) * partialTicks);
    }

    /** Standing in a portal block; the modern portal blocks handle the entity themselves, so nothing is needed here. */
    /** How far away the entity is still drawn, relative to the default (arrows and other small projectiles use a larger value). */
    public double renderDistanceWeight = 1.0D;

    /** Whether the entity is near enough to the point (the camera) to be drawn (mods skip their own drawing on it). */
    public boolean isInRangeToRender3d(double x, double y, double z) {
        double dx = mcc$x() - x;
        double dy = mcc$y() - y;
        double dz = mcc$z() - z;
        return isInRangeToRenderDist(dx * dx + dy * dy + dz * dz);
    }

    public boolean isInRangeToRenderDist(double distanceSq) {
        double size = mcc$get$boundingBox(this).getAverageEdgeLength() * 64.0D * renderDistanceWeight;
        return distanceSq < size * size;
    }

    /**
     * Tells every block the entity's box touches ({@code onEntityCollidedWithBlock}, a modern block's {@code entityInside}). The modern game does this
     * in its own move; this runs for a mod that calls it or whose override calls super, and the hosts ask an override in the modern method's place.
     */
    public void doBlockCollisions() {
        var m = mcc$entity;
        if (m == null) {
            if (mcc$inOwnWorld()) mcc$ownTouches();
            return;
        }
        var level = m.level();
        var box = m.getBoundingBox();
        var min = net.minecraft.core.BlockPos.containing(box.minX + 0.001D, box.minY + 0.001D, box.minZ + 0.001D);
        var max = net.minecraft.core.BlockPos.containing(box.maxX - 0.001D, box.maxY - 0.001D, box.maxZ - 0.001D);
        if (!level.hasChunksAt(min, max)) return;
        for (var at : net.minecraft.core.BlockPos.betweenClosed(min, max)) {
            var pos = at.immutable();
            var state = level.getBlockState(pos);
            try {
                state.entityInside(level, pos, m);
            } catch (Throwable t) {
                var report = legacyconnector.v1_7_10.net.minecraft.crash.CrashReport.makeCrashReport(t, "Colliding entity with block");
                var world = mcc$get$worldObj(this);
                if (world != null) {
                    legacyconnector.v1_7_10.net.minecraft.crash.CrashReportCategory.addBlockInfo(report.makeCategory("Block being collided with"),
                            pos.getX(), pos.getY(), pos.getZ(), world.getBlock(pos.getX(), pos.getY(), pos.getZ()), world.getBlockMetadata(pos.getX(), pos.getY(), pos.getZ()));
                }
                throw new legacyconnector.v1_7_10.net.minecraft.util.ReportedException(report);
            }
        }
    }

    /** The entity was read from the save with its chunk and is about to join the world. */
    public void onChunkLoad() {
    }

    /** Stands in a nether portal: the game's own waiting time and journey (a mod's portal block calls this). */
    public void setInPortal() {
        // the class swap replays the game's portal call, with the arguments of the dispatch that reached the mod's override
        var pending = org.kylebeep.legacyconnector.core.swap.PlayerSwapRuntime.pending(mcc$entity, org.kylebeep.legacyconnector.core.swap.SwapSlot.PORTAL);
        var m = mcc$entity;
        if (m != null && !m.level().isClientSide() && !m.isOnPortalCooldown() && (m.portalProcess == null || !m.portalProcess.isInsidePortalThisTick())) {
            teleportDirection = legacyconnector.v1_7_10.net.minecraft.util.Direction.getMovementDirection(mcc$get$prevPosX(this) - mcc$get$posX(this),
                    mcc$get$prevPosZ(this) - mcc$get$posZ(this));
        }
        if (pending == null || !(pending[2] instanceof net.minecraft.world.level.block.Portal portal) || !(pending[3] instanceof net.minecraft.core.BlockPos pos)) {
            if (m == null) return;
            try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(m, org.kylebeep.legacyconnector.core.swap.SwapSlot.PORTAL)) {
                m.setAsInsidePortal((net.minecraft.world.level.block.Portal) net.minecraft.world.level.block.Blocks.NETHER_PORTAL, m.blockPosition());
            }
            return;
        }
        try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(mcc$entity, org.kylebeep.legacyconnector.core.swap.SwapSlot.PORTAL)) {
            mcc$entity.setAsInsidePortal(portal, pos);
        }
    }

    /** Caught in a web: the next move is slowed to a quarter (a twentieth up and down) and the fall ends, by the modern game's own means. */
    public void setInWeb() {
        if (mcc$entity != null) mcc$entity.makeStuckInBlock(net.minecraft.world.level.block.Blocks.COBWEB.defaultBlockState(), MCC_WEB);
        else mcc$local_isInWeb = true;
    }

    private static final net.minecraft.world.phys.Vec3 MCC_WEB = new net.minecraft.world.phys.Vec3(0.25D, 0.05D, 0.25D);

    /** Phantom field: whether a web slows the next move, the modern entity's {@code stuckSpeedMultiplier} (mods clear it to walk through webs). */
    @Deprecated
    protected boolean isInWeb;
    private boolean mcc$local_isInWeb;

    public static boolean mcc$get$isInWeb(Entity e) {
        return e.mcc$entity != null ? org.kylebeep.legacyconnector.v1_7_10.entity.ModernAccess.stuck(e.mcc$entity) : e.mcc$local_isInWeb;
    }

    public static void mcc$set$isInWeb(Entity e, boolean v) {
        e.mcc$local_isInWeb = v;
        if (e.mcc$entity != null) org.kylebeep.legacyconnector.v1_7_10.entity.ModernAccess.setStuck(e.mcc$entity, v ? MCC_WEB : net.minecraft.world.phys.Vec3.ZERO);
    }

    /** Phantom field: whether nothing but the void and creative players hurts the entity (the modern {@code Invulnerable} flag). */
    @Deprecated
    protected boolean invulnerable;
    private boolean mcc$local_invulnerable;

    public static boolean mcc$get$invulnerable(Entity e) {
        return e.mcc$entity != null ? e.mcc$entity.isInvulnerable() : e.mcc$local_invulnerable;
    }

    public static void mcc$set$invulnerable(Entity e, boolean v) {
        e.mcc$local_invulnerable = v;
        if (e.mcc$entity != null) e.mcc$entity.setInvulnerable(v);
    }

    /** Phantom field: the distance walked that steps are counted by, the modern {@code moveDist}. */
    @Deprecated
    public float distanceWalkedOnStepModified;
    private float mcc$local_distanceWalkedOnStepModified;

    public static float mcc$get$distanceWalkedOnStepModified(Entity e) {
        return e.mcc$entity != null ? e.mcc$entity.moveDist : e.mcc$local_distanceWalkedOnStepModified;
    }

    public static void mcc$set$distanceWalkedOnStepModified(Entity e, float v) {
        if (e.mcc$entity != null) e.mcc$entity.moveDist = v;
        else e.mcc$local_distanceWalkedOnStepModified = v;
    }

    /**
     * Phantom field: the walked distance at which the next step sounds, the modern {@code nextStep}. Private in 1.7.10; armour with a step sound of its own
     * reads it by reflection and plays when {@link #distanceWalkedOnStepModified} has passed it: without the field that was always so.
     */
    @Deprecated
    public int nextStepDistance;
    private int mcc$local_nextStepDistance = 1;

    public static int mcc$get$nextStepDistance(Entity e) {
        return e.mcc$entity instanceof org.kylebeep.legacyconnector.mixin.EntityNextStepAccess step ? (int) step.legacyconnector$nextStep() : e.mcc$local_nextStepDistance;
    }

    public static void mcc$set$nextStepDistance(Entity e, int v) {
        if (e.mcc$entity instanceof org.kylebeep.legacyconnector.mixin.EntityNextStepAccess step) step.legacyconnector$nextStep(v);
        else e.mcc$local_nextStepDistance = v;
    }

    /** Client: the shake of a hit; living entities, carts and boats have one. */
    public void performHurtAnimation() {
    }

    public float getShadowSize() {
        float size = mcc$get$height(this) / 2.0F;
        var hooks = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.SHADOW_SIZE;
        return hooks.active() && hooks.modify(0, size, this) instanceof Number n ? n.floatValue() : size;
    }

    public Vec3 getLookVec() {
        if (mcc$entity == null) return Vec3.createVectorHelper(0, 0, 1);
        var v = org.kylebeep.legacyconnector.core.ClickAim.look(mcc$entity);
        if (v == null) v = mcc$entity.getLookAngle();
        return Vec3.createVectorHelper(v.x, v.y, v.z);
    }

    /** The look direction, interpolated by the partial tick (1.0 = current). */
    public Vec3 getLook(float partialTick) {
        if (mcc$entity == null) return Vec3.createVectorHelper(0, 0, 1);
        var v = org.kylebeep.legacyconnector.core.ClickAim.look(mcc$entity);
        // where the body points: 1.7.10 did not ask the head
        if (v == null) v = partialTick == 1.0F ? mcc$entity.getLookAngle() : net.minecraft.world.phys.Vec3.directionFromRotation(
                net.minecraft.util.Mth.lerp(partialTick, mcc$entity.xRotO, mcc$entity.getXRot()), net.minecraft.util.Mth.lerp(partialTick, mcc$entity.yRotO, mcc$entity.getYRot()));
        return Vec3.createVectorHelper(v.x, v.y, v.z);
    }

    /**
     * Data 1.7.10's vanilla spawn packet carried for this entity besides FML's (a fireball's acceleration and shooter); read back on the client by
     * {@link #mcc$readSpawnExtra}. Nothing by default.
     */
    /**
     * A modern caller (another mod's shield or wall, through the host's {@code onHit}) reports that this projectile hit something: the
     * projectile's own impact code runs ({@code onImpact} of throwables and fireballs, an arrow's hit). False: this entity has no impact code.
     */
    public boolean mcc$impact(legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition hit) {
        return false;
    }

    public void mcc$writeSpawnExtra(io.netty.buffer.ByteBuf buf) {
    }

    public void mcc$readSpawnExtra(io.netty.buffer.ByteBuf buf) {
    }

    public float getCollisionBorderSize() {
        return 0.1F;
    }

    public boolean doesEntityNotTriggerPressurePlate() {
        return false;
    }

    public boolean hitByEntity(Entity attacker) {
        return false;
    }

    public void setBeenAttacked() {
        if (mcc$entity != null) mcc$entity.hurtMarked = true;
    }

    public boolean canAttackWithItem() {
        return true;
    }

    /** Ticks before the entity can use a portal again: 900 in 1.7.10 (the modern game's 300 came later), 10 for players. */
    public int getPortalCooldown() {
        return 300;
    }

    /** 1.7.10 asked blocks alone (World.func_147461_a): neither boats and shulkers nor the world border count. */
    static boolean mcc$meetsNoBlock(net.minecraft.world.level.CollisionGetter level, net.minecraft.world.phys.AABB box) {
        return level.noBlockCollision(null, box);
    }

    /** Pushes the entity out of the blocks it is stuck in; true when it moved (the base asks the modern game to do it for a hosted entity). */
    public boolean pushOutOfBlocks(double x, double y, double z) {
        var host = mcc$host();
        if (host == null || mcc$entity == null) return false;
        // 1.7.10 left an entity alone whose box meets no block and whose point is in no full cube; the modern moveTowardsClosestSpace always kicks it
        // (a projectile calling this every tick shook and crawled)
        var level = mcc$entity.level();
        var pos = net.minecraft.core.BlockPos.containing(x, y, z);
        if (mcc$meetsNoBlock(level, mcc$entity.getBoundingBox().deflate(1.0E-7D)) && !level.getBlockState(pos).isCollisionShapeFullBlock(level, pos)) return false;
        double px = mcc$entity.getX(), py = mcc$entity.getY(), pz = mcc$entity.getZ();
        host.mcc$superPushOut(x, y, z);
        return mcc$entity.getX() != px || mcc$entity.getY() != py || mcc$entity.getZ() != pz;
    }

    public float getEyeHeight() {
        if (mcc$entity == null) return 1.62F;
        if (mcc$hosted()) return this instanceof EntityLivingBase ? mcc$get$height(this) * 0.85F : 0.0F;
        try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(mcc$entity, org.kylebeep.legacyconnector.core.swap.SwapSlot.EYE_HEIGHT)) {
            return mcc$entity.getEyeHeight();
        }
    }

    public boolean isSneaking() {
        if (mcc$entity == null) return false;
        try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(mcc$entity, org.kylebeep.legacyconnector.core.swap.SwapSlot.SNEAKING)) {
            return mcc$entity.isShiftKeyDown();
        }
    }

    public void setSneaking(boolean sneaking) {
        if (mcc$entity != null) mcc$entity.setShiftKeyDown(sneaking);
    }

    public boolean isSprinting() {
        return mcc$entity != null && mcc$entity.isSprinting();
    }

    public void setSprinting(boolean sprinting) {
        if (mcc$entity != null) mcc$entity.setSprinting(sprinting);
    }

    public boolean isInvisible() {
        return mcc$entity != null && mcc$entity.isInvisible();
    }

    public void setInvisible(boolean invisible) {
        if (mcc$entity != null) mcc$entity.setInvisible(invisible);
    }

    /** Invisible to this player: teammates who may see friendly invisibles (and spectators) still see it. */
    public boolean isInvisibleToPlayer(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        if (mcc$entity == null || player == null || player.mcc$entity == null) return isInvisible();
        return player.mcc$entity instanceof net.minecraft.world.entity.player.Player p ? mcc$entity.isInvisibleTo(p) : isInvisible();
    }

    /** Bit {@code flag} of the shared flags byte (watcher slot 0: 0 burning, 1 sneaking, 3 sprinting, 4 eating, 5 invisible). */
    protected boolean getFlag(int flag) {
        return (dataWatcher.getWatchableObjectByte(0) & 1 << flag) != 0;
    }

    protected void setFlag(int flag, boolean value) {
        byte flags = dataWatcher.getWatchableObjectByte(0);
        dataWatcher.updateObject(0, Byte.valueOf((byte) (value ? flags | 1 << flag : flags & ~(1 << flag))));
    }

    /** Ticks the entity must stand in a portal before it travels (0; players override it). */
    public int getMaxInPortalTime() {
        return 0;
    }

    public boolean isBurning() {
        return mcc$entity != null ? mcc$entity.isOnFire() : mcc$inOwnWorld() && !isImmuneToFire() && mcc$get$fire(this) > 0;
    }

    public void setFire(int seconds) {
        if (mcc$entity == null) {
            if (mcc$inOwnWorld()) mcc$set$fire(this, Math.max(mcc$get$fire(this), legacyconnector.v1_7_10.net.minecraft.enchantment.EnchantmentProtection.getFireTimeForEntity(this, seconds * 20)));
            return;
        }
        org.kylebeep.legacyconnector.v1_6_4.bridge.OneWorld125.change(this, e -> e.setFire(seconds));
        mcc$entity.igniteForSeconds(seconds);
    }

    /** Lava contact: lava damage and ten more seconds of fire (1.7.10's Entity.setOnFireFromLava). */
    public void setOnFireFromLava() {
        if (!isImmuneToFire()) {
            attackEntityFrom(DamageSource.lava, 4.0F);
            setFire(15);
        }
    }

    /** Whether the renderer draws the fire overlay on a burning entity. */
    public boolean canRenderOnFire() {
        return isBurning();
    }

    public void extinguish() {
        if (mcc$entity == null) {
            if (mcc$inOwnWorld()) mcc$set$fire(this, 0);
            return;
        }
        org.kylebeep.legacyconnector.v1_6_4.bridge.OneWorld125.change(this, Entity::extinguish);
        mcc$entity.clearFire();
    }

    public boolean isImmuneToFire() {
        return mcc$entity != null ? mcc$entity.fireImmune() : isImmuneToFire;
    }

    /** Deals fire damage unless the entity is fire immune (1.7.10's Entity.dealFireDamage). */
    public void dealFireDamage(int amount) {
        if (!isImmuneToFire()) attackEntityFrom(DamageSource.inFire, (float) amount);
    }

    /** Whether this is the same entity as {@code other} (multi-part bosses compare their parts to the whole). */
    public boolean isEntityEqual(Entity other) {
        return this == other;
    }

    /** The extra hit boxes of a multi-part entity, or null. */
    public Entity[] getParts() {
        return null;
    }

    /** Forge: whether the entity counts as {@code type} for natural spawning limits. */
    /** Whether the entity is put at its position once more after its own data was read (the hanging ones place themselves while reading). */
    protected boolean shouldSetPosAfterLoading() {
        return true;
    }

    public final boolean mcc$setsPosAfterLoading() {
        return shouldSetPosAfterLoading();
    }

    public boolean isCreatureType(EnumCreatureType type, boolean forSpawnCount) {
        if (type == null) return false;
        // one of the game's four types (a type a mod added is told by its class alone)
        if (type.ordinal() < 4 && mcc$entity != null && org.kylebeep.legacyconnector.core.MobKinds.view(getClass())) {
            return org.kylebeep.legacyconnector.core.MobKinds.counts(type.mcc$modern(), mcc$entity.getClassification(forSpawnCount));
        }
        return type.getCreatureClass() != null && type.getCreatureClass().isAssignableFrom(getClass());
    }

    public boolean isInWater() {
        // the field, as in 1.7.10: a handleWaterMovement of a mod asks this while the game asks it
        if (mcc$waterCall != null) return mcc$waterCall.inWater;
        return mcc$entity != null ? mcc$entity.isInWater() : mcc$inOwnWorld() && mcc$get$inWater(this);
    }

    /** Set while the game asks {@link #handleWaterMovement} ({@link org.kylebeep.legacyconnector.core.WaterCall}). */
    private org.kylebeep.legacyconnector.core.WaterCall mcc$waterCall;

    /** {@code handleWaterMovement} as the game called it: whether the entity is in water afterwards by its {@code inWater} field, not by the method's answer. */
    public boolean mcc$handleWater(Runnable splash) {
        var outer = mcc$waterCall;
        var call = new org.kylebeep.legacyconnector.core.WaterCall(mcc$get$inWater(this), splash);
        mcc$waterCall = call;
        try {
            handleWaterMovement();
            return call.inWater;
        } finally {
            mcc$waterCall = outer;
        }
    }

    /**
     * Pushes the entity along flowing water and returns whether it is in water; in water it stops burning and its fall resets.
     * Legacy entities whose onUpdate does not chain to the base tick (TNT, projectiles) call this themselves. A mod's water counts for a mod's entity.
     */
    public boolean handleWaterMovement() {
        if (mcc$entity == null) return mcc$inOwnWorld() && mcc$ownWater();
        var call = mcc$waterCall;
        if (!mcc$inWaterBlocks()) {
            if (call != null) call.inWater = false;
            return false;
        }
        if (call != null) call.enter();
        mcc$entity.resetFallDistance();
        mcc$entity.clearFire();
        return true;
    }

    /** Whether the entity touches water, the game's or a mod's; the water carries it along by its flow. */
    protected final boolean mcc$inWaterBlocks() {
        boolean game = mcc$entity.updateFluidHeightAndDoFluidPushing(net.minecraft.tags.FluidTags.WATER, 0.014D);
        return mcc$hosted() && org.kylebeep.legacyconnector.v1_7_10.entity.ModWater1710.carries(this) || game;
    }

    public boolean isWet() {
        if (mcc$entity != null) return mcc$entity.isInWaterRainOrBubble();
        if (!mcc$inOwnWorld()) return false;
        int x = (int) Math.floor(mcc$get$posX(this)), z = (int) Math.floor(mcc$get$posZ(this));
        return mcc$get$inWater(this) || mcc$get$worldObj(this).canLightningStrikeAt(x, (int) Math.floor(mcc$get$posY(this)), z)
                || mcc$get$worldObj(this).canLightningStrikeAt(x, (int) Math.floor(mcc$get$posY(this) + mcc$get$height(this)), z);
    }

    public boolean handleLavaMovement() {
        if (mcc$entity != null) return mcc$entity.isInLava();
        return mcc$inOwnWorld() && mcc$get$worldObj(this).isMaterialInBB(mcc$get$boundingBox(this).expand(-0.10000000149011612D, -0.4000000059604645D, -0.10000000149011612D),
                legacyconnector.v1_7_10.net.minecraft.block.material.Material.lava);
    }

    public boolean isRiding() {
        return mcc$entity != null && mcc$entity.isPassenger();
    }

    public void mountEntity(Entity vehicle) {
        if (mcc$entity == null) return;
        if (vehicle == null) {
            try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(mcc$entity, org.kylebeep.legacyconnector.core.swap.SwapSlot.DISMOUNT)) {
                mcc$entity.stopRiding();
            }
            org.kylebeep.legacyconnector.core.host.PartRiding.unseat(mcc$entity);
        } else if (vehicle.mcc$partOwner != null && vehicle.mcc$partOwner.mcc$entity != null
                // a part the mod put into the level as an entity of its own is ridden as that entity; the client's copy of one is not
                && (vehicle.mcc$entity == null || !vehicle.mcc$entity.isAddedToLevel() || mcc$entity.level().isClientSide())) {
            try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(mcc$entity, org.kylebeep.legacyconnector.core.swap.SwapSlot.MOUNT)) {
                org.kylebeep.legacyconnector.core.host.PartRiding.mount(mcc$entity, vehicle.mcc$partOwner.mcc$entity, vehicle.mcc$partIndex);
            }
        } else if (vehicle.mcc$entity != null) {
            org.kylebeep.legacyconnector.core.host.PartRiding.unseat(mcc$entity);
            try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(mcc$entity, org.kylebeep.legacyconnector.core.swap.SwapSlot.MOUNT)) {
                mcc$entity.startRiding(vehicle.mcc$entity, true);
            }
        }
    }

    public boolean isEntityInvulnerable() {
        return mcc$entity != null && mcc$entity.isInvulnerable();
    }

    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (mcc$entity == null) return false;
        if (source == null) source = DamageSource.generic;
        DamageSource by = source;
        if (org.kylebeep.legacyconnector.v1_6_4.bridge.OneWorld125.hurt(this, by, e -> e.attackEntityFrom(by, amount))) return true;
        if (mcc$entity instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost h) {
            return h.mcc$superHurt(source.mcc$modern(mcc$entity.level()), amount);
        }
        try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(mcc$entity, org.kylebeep.legacyconnector.core.swap.SwapSlot.HURT)) {
            return mcc$entity.hurt(source.mcc$modern(mcc$entity.level()), amount);
        }
    }

    public void travelToDimension(int dimension) {
        EntityBridge.travelToDimension(this, dimension);
    }

    public void playSound(String name, float volume, float pitch) {
        if (mcc$entity == null) {
            if (mcc$inOwnWorld()) mcc$get$worldObj(this).playSoundAtEntity(this, name, volume, pitch);
            return;
        }
        if (mcc$entity instanceof net.minecraft.world.entity.player.Player p && p.isLocalPlayer()) { // EntityPlayerSP.playSound: heard on the client itself
            String heard = org.kylebeep.legacyconnector.v1_7_10.bridge.EntitySounds1710.asked(this, name, volume, pitch);
            if (heard != null) SoundBridge.play(mcc$entity.level(), null, mcc$x(), mcc$y(), mcc$z(), heard, volume, pitch, mcc$entity.getSoundSource());
        } else {
            mcc$world().playSoundAtEntity(this, name, volume, pitch); // silent on a client: the server sends it
        }
    }

    /** Forge: the stack middle-click picks for this entity: its spawn egg (damage = entity id) when it has one, else nothing. */
    public ItemStack getPickedResult(legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition target) {
        if (this instanceof legacyconnector.v1_7_10.net.minecraft.entity.item.EntityMinecart cart) return cart.getCartItem();
        Integer id = EntityList.classToIDMapping.get(getClass());
        if (id != null && EntityList.entityEggs.containsKey(id)) return new ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.spawn_egg, 1, id);
        return null;
    }

    public EntityItem dropItem(Item item, int count) {
        return dropItemWithOffset(item, count, 0.0F);
    }

    public EntityItem dropItemWithOffset(Item item, int count, float offset) {
        return entityDropItem(new ItemStack(item, count, 0), offset);
    }

    public EntityItem entityDropItem(ItemStack stack, float offsetY) {
        if (stack == null || stack.mcc$count() == 0) return null;
        var world = mcc$world();
        EntityItem item = new EntityItem(world, mcc$x(), mcc$y() + offsetY, mcc$z(), stack);
        EntityItem.mcc$set$delayBeforeCanPickup(item, 10); // 1.7.10: a dropped item waits, a player or hopper beside it did not take it at once
        if (captureDrops) capturedDrops.add(item);
        // the game is collecting what this entity drops at its death (one of its own mobs, dropping through its legacy view)
        else if (mcc$entity != null && mcc$entity.captureDrops() != null && item.mcc$entity instanceof net.minecraft.world.entity.item.ItemEntity drop) mcc$entity.captureDrops().add(drop);
        else if (world != null && !world.isRemote) world.spawnEntityInWorld(item);
        // a client gets the item too (mods push what they dropped), it only stays out of the world: the server's item is the one that is seen
        return item;
    }

    private boolean mcc$legacyConstructorArgsTaken;

    /**
     * The arguments of the 1.7.10 constructor this object stands for, once per object (null after the first call, and when the class gives none): a
     * coremod's code inserted at the end of that constructor runs with them at the end of the shim's constructors (loader
     * {@code CoremodConstructorTails}; Player API creates its per-player objects there).
     */
    public Object[] mcc$takeLegacyConstructorArgs() {
        if (mcc$legacyConstructorArgsTaken) return null;
        mcc$legacyConstructorArgsTaken = true;
        return mcc$legacyConstructorArgs();
    }

    /** {@link #mcc$takeLegacyConstructorArgs()} in the shape of the constructor {@code desc} (legacy names) the coremod changed: an older version's. */
    public Object[] mcc$takeLegacyConstructorArgs(String desc) {
        if (mcc$legacyConstructorArgsTaken) return null;
        mcc$legacyConstructorArgsTaken = true;
        return mcc$legacyConstructorArgs(desc);
    }

    /** The arguments for the constructor {@code desc}; the 1.7.10 constructor's unless a class knows an older shape. */
    protected Object[] mcc$legacyConstructorArgs(String desc) {
        return mcc$legacyConstructorArgs();
    }

    /** The arguments of the 1.7.10 constructor this object stands for; classes whose legacy constructor coremods change give them. */
    protected Object[] mcc$legacyConstructorArgs() {
        return null;
    }

    /**
     * The size a class of the game gives its entity in its constructor. An entity a mod (or a mod's host) made takes it; the game's own entity seen
     * through this class has its size already, which may be another one than its kind's smallest (a grown slime, a baby).
     */
    protected final void mcc$kindSize(float width, float height) {
        if (mcc$entity == null || mcc$entity instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost) setSize(width, height);
    }

    public void setSize(float width, float height) {
        // 1.7.10 leaves the box alone when the entity has this size already, also one the mod changed by hand
        net.minecraft.world.phys.AABB kept = null;
        if (mcc$entity != null && mcc$entity.getBbWidth() == width && mcc$entity.getBbHeight() == height) {
            if (mcc$bbLive != null) mcc$get$boundingBox(this);
            kept = mcc$entity.getBoundingBox();
        }
        var host = mcc$host();
        if (host != null) host.mcc$setSize(width, height);
        else if (mcc$entity == null) {
            boolean other = mcc$local_width != width || mcc$local_height != height;
            mcc$local_width = width;
            mcc$local_height = height;
            if (mcc$bbLive != null && other) {
                mcc$bbLive.maxX = mcc$bbLive.minX + width;
                mcc$bbLive.maxY = mcc$bbLive.minY + height;
                mcc$bbLive.maxZ = mcc$bbLive.minZ + width;
            }
        } else {
            // players, vanilla mobs and other modern entities: the modern entity takes its size from its type and pose, so the size is an override
            boolean own = mcc$keepsBox();
            if (own) mcc$get$boundingBox(this);
            var box = mcc$entity.getBoundingBox();
            org.kylebeep.legacyconnector.core.LegacyEntitySizes.setSize(mcc$entity, width, height, true);
            // 1.7.10 kept the lower corner
            if (own) mcc$entity.setBoundingBox(new net.minecraft.world.phys.AABB(box.minX, box.minY, box.minZ, box.minX + width, box.minY + height, box.minZ + width));
        }
        if (kept != null) mcc$entity.setBoundingBox(kept);
        // 1.7.10 picked the tracker's position rounding from the width (HBM's TrackerUtil reads it)
        mcc$set$myEntitySize(this, mcc$rounding(width));
    }

    private static EnumEntitySize mcc$rounding(float width) {
        float f = width % 2.0F;
        return f < 0.375D ? EnumEntitySize.SIZE_1 : f < 0.75D ? EnumEntitySize.SIZE_2 : f < 1.0D ? EnumEntitySize.SIZE_3
                : f < 1.375D ? EnumEntitySize.SIZE_4 : f < 1.75D ? EnumEntitySize.SIZE_5 : EnumEntitySize.SIZE_6;
    }

    /** Phantom: how the entity tracker rounds this entity's position to 1/32 block. */
    @Deprecated
    public EnumEntitySize myEntitySize;
    private EnumEntitySize mcc$local_myEntitySize = EnumEntitySize.SIZE_2;
    /** The width {@link #mcc$local_myEntitySize} was picked or written for; of a view only. */
    private float mcc$roundedWidth = Float.NaN;

    /** A view of a game entity follows its width, which 1.7.10's {@code setSize} did whenever the entity grew: a slime, a calf. */
    public static EnumEntitySize mcc$get$myEntitySize(Entity e) {
        if (e.mcc$entity == null || e.mcc$entity instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost) return e.mcc$local_myEntitySize;
        float width = mcc$get$width(e);
        if (e.mcc$roundedWidth != width) {
            e.mcc$roundedWidth = width;
            e.mcc$local_myEntitySize = mcc$rounding(width);
        }
        return e.mcc$local_myEntitySize;
    }

    public static void mcc$set$myEntitySize(Entity e, EnumEntitySize size) {
        e.mcc$local_myEntitySize = size;
        if (e.mcc$entity != null) e.mcc$roundedWidth = mcc$get$width(e);
    }

    /** 1.7.10's tracker rounding per entity size. */
    public static enum EnumEntitySize {
        SIZE_1, SIZE_2, SIZE_3, SIZE_4, SIZE_5, SIZE_6;

        public int multiplyBy32AndRound(double value) {
            double frac = value - (Math.floor(value) + 0.5D);
            int floor = (int) Math.floor(value * 32.0D), ceil = (int) Math.ceil(value * 32.0D);
            if (ordinal() > SIZE_6.ordinal()) return floor; // an added constant: a switch map made before it was added is too short for it
            return switch (this) {
                case SIZE_1 -> (frac < 0.0D ? frac < -0.3125D : frac < 0.3125D) ? ceil : floor;
                case SIZE_2 -> (frac < 0.0D ? frac < -0.3125D : frac < 0.3125D) ? floor : ceil;
                case SIZE_3 -> frac > 0.0D ? floor : ceil;
                case SIZE_4 -> (frac < 0.0D ? frac < -0.1875D : frac < 0.1875D) ? ceil : floor;
                case SIZE_5 -> (frac < 0.0D ? frac < -0.1875D : frac < 0.1875D) ? floor : ceil;
                case SIZE_6 -> frac > 0.0D ? ceil : floor;
            };
        }
    }

    protected boolean canTriggerWalking() {
        return true;
    }

    /** Host hook: a mod class's {@code canTriggerWalking} (protected in the legacy API). */
    public final boolean mcc$canTriggerWalking() {
        return canTriggerWalking();
    }

    /** How many spawn points a teleport or spawn search tries (3 for most entities). */
    public int getMaxSafePointTries() {
        return 3;
    }

    public boolean canBeCollidedWith() {
        return !mcc$hosted() && mcc$entity != null && mcc$entity.isPickable();
    }

    /** The head yaw of a living entity; other entities have no head to turn. */
    public void setRotationYawHead(float yaw) {
    }

    /** The sound of this entity swimming. */
    protected String getSwimSound() {
        return "game.neutral.swim";
    }

    public final String mcc$swimSound() {
        return getSwimSound();
    }

    public final String mcc$splashSound() {
        return getSplashSound();
    }

    /** The sound of this entity splashing into water. */
    protected String getSplashSound() {
        return "game.neutral.swim.splash";
    }

    public boolean canBePushed() {
        return !mcc$hosted() && mcc$entity != null && mcc$entity.isPushable();
    }

    public AxisAlignedBB getBoundingBox() {
        return null;
    }

    /** An entity of a world its mod made itself: nothing of the game moves it, 1.7.10's own code does. */
    private boolean mcc$inOwnWorld() {
        return mcc$entity == null && mcc$get$worldObj(this) != null && mcc$get$worldObj(this).mcc$ownWorld();
    }

    private int[] mcc$ownPlace;

    /** The chunk and the height section whose list holds the entity of a mod's own world. */
    public final int[] mcc$ownPlace() {
        return mcc$ownPlace;
    }

    public final void mcc$ownPlace(int x, int section, int z) {
        mcc$ownPlace = new int[] {x, section, z};
    }

    /** {@code onEntityUpdate} of an entity in a mod's own world. */
    private void mcc$ownBaseTick() {
        mcc$set$prevDistanceWalkedModified(this, mcc$get$distanceWalkedModified(this));
        mcc$set$prevPosX(this, mcc$get$posX(this));
        mcc$set$prevPosY(this, mcc$get$posY(this));
        mcc$set$prevPosZ(this, mcc$get$posZ(this));
        mcc$set$prevRotationPitch(this, mcc$get$rotationPitch(this));
        mcc$set$prevRotationYaw(this, mcc$get$rotationYaw(this));
        handleWaterMovement();
        int fire = mcc$get$fire(this);
        if (mcc$get$worldObj(this).isRemote) mcc$set$fire(this, 0);
        else if (fire > 0) {
            if (isImmuneToFire()) mcc$set$fire(this, Math.max(0, fire - 4));
            else {
                if (fire % 20 == 0) attackEntityFrom(DamageSource.onFire, 1.0F);
                mcc$set$fire(this, mcc$get$fire(this) - 1);
            }
        }
        if (handleLavaMovement()) {
            setOnFireFromLava();
            mcc$set$fallDistance(this, mcc$get$fallDistance(this) * 0.5F);
        }
        if (mcc$get$posY(this) < -64.0D) kill();
        mcc$set$firstUpdate(this, false);
    }

    private boolean mcc$ownWater() {
        var box = mcc$get$boundingBox(this).expand(0.0D, -0.4000000059604645D, 0.0D).contract(0.001D, 0.001D, 0.001D);
        if (!mcc$get$worldObj(this).handleMaterialAcceleration(box, legacyconnector.v1_7_10.net.minecraft.block.material.Material.water, this)) {
            mcc$set$inWater(this, false);
            return false;
        }
        if (!mcc$get$inWater(this) && !mcc$get$firstUpdate(this)) {
            double mx = mcc$get$motionX(this), my = mcc$get$motionY(this), mz = mcc$get$motionZ(this);
            float loud = Math.min(1.0F, legacyconnector.v1_7_10.net.minecraft.util.MathHelper.sqrt_double(mx * mx * 0.20000000298023224D + my * my + mz * mz * 0.20000000298023224D) * 0.2F);
            playSound(getSplashSound(), loud, 1.0F + (rand.nextFloat() - rand.nextFloat()) * 0.4F);
            double top = legacyconnector.v1_7_10.net.minecraft.util.MathHelper.floor_double(mcc$get$boundingBox(this).minY) + 1.0F;
            float width = mcc$get$width(this);
            for (int drop = 0; drop < 1.0F + width * 20.0F; drop++) {
                float ox = (rand.nextFloat() * 2.0F - 1.0F) * width, oz = (rand.nextFloat() * 2.0F - 1.0F) * width;
                mcc$get$worldObj(this).spawnParticle("bubble", mcc$get$posX(this) + ox, top, mcc$get$posZ(this) + oz, mx, my - rand.nextFloat() * 0.2F, mz);
            }
            for (int drop = 0; drop < 1.0F + width * 20.0F; drop++) {
                float ox = (rand.nextFloat() * 2.0F - 1.0F) * width, oz = (rand.nextFloat() * 2.0F - 1.0F) * width;
                mcc$get$worldObj(this).spawnParticle("splash", mcc$get$posX(this) + ox, top, mcc$get$posZ(this) + oz, mx, my, mz);
            }
        }
        mcc$set$fallDistance(this, 0.0F);
        mcc$set$inWater(this, true);
        mcc$set$fire(this, 0);
        return true;
    }

    private static double mcc$pastX(java.util.List<?> boxes, AxisAlignedBB box, double d) {
        for (Object o : boxes) d = ((AxisAlignedBB) o).calculateXOffset(box, d);
        return d;
    }

    private static double mcc$pastY(java.util.List<?> boxes, AxisAlignedBB box, double d) {
        for (Object o : boxes) d = ((AxisAlignedBB) o).calculateYOffset(box, d);
        return d;
    }

    private static double mcc$pastZ(java.util.List<?> boxes, AxisAlignedBB box, double d) {
        for (Object o : boxes) d = ((AxisAlignedBB) o).calculateZOffset(box, d);
        return d;
    }

    /** One way from {@code box}: up or down, along x, along z. {@code field_70135_K} false ends the whole way at the first thing it meets. */
    private double[] mcc$ownWay(AxisAlignedBB box, double x, double y, double z) {
        java.util.List<?> boxes = mcc$get$worldObj(this).getCollidingBoundingBoxes(this, box.addCoord(x, y, z));
        double wantX = x, wantY = y, wantZ = z;
        y = mcc$pastY(boxes, box, y);
        box.offset(0.0D, y, 0.0D);
        if (!field_70135_K && wantY != y) x = y = z = 0.0D;
        x = mcc$pastX(boxes, box, x);
        box.offset(x, 0.0D, 0.0D);
        if (!field_70135_K && wantX != x) x = y = z = 0.0D;
        z = mcc$pastZ(boxes, box, z);
        box.offset(0.0D, 0.0D, z);
        if (!field_70135_K && wantZ != z) x = y = z = 0.0D;
        return new double[] {x, y, z};
    }

    /** {@code moveEntity} of an entity in a mod's own world. */
    private void mcc$ownMove(double x, double y, double z) {
        var box = mcc$get$boundingBox(this);
        if (mcc$get$noClip(this)) {
            box.offset(x, y, z);
            mcc$ownAt(box);
            return;
        }
        double fromX = mcc$get$posX(this), fromY = mcc$get$posY(this), fromZ = mcc$get$posZ(this);
        if (mcc$get$isInWeb(this)) {
            mcc$set$isInWeb(this, false);
            x *= 0.25D;
            y *= 0.05000000074505806D;
            z *= 0.25D;
            mcc$set$motionX(this, 0.0D);
            mcc$set$motionY(this, 0.0D);
            mcc$set$motionZ(this, 0.0D);
        }
        double wantX = x, wantY = y, wantZ = z;
        var before = box.copy();
        double[] way = mcc$ownWay(box, x, y, z);
        float step = mcc$get$stepHeight(this);
        boolean stands = mcc$get$onGround(this) || wantY != way[1] && wantY < 0.0D;
        if (step > 0.0F && stands && (wantX != way[0] || wantZ != way[2])) {
            var flat = box.copy();
            box.setBB(before);
            java.util.List<?> boxes = mcc$get$worldObj(this).getCollidingBoundingBoxes(this, box.addCoord(wantX, step, wantZ));
            double up = mcc$pastY(boxes, box, step), overX = wantX, overZ = wantZ;
            box.offset(0.0D, up, 0.0D);
            if (!field_70135_K && wantY != up) overX = up = overZ = 0.0D;
            overX = mcc$pastX(boxes, box, overX);
            box.offset(overX, 0.0D, 0.0D);
            if (!field_70135_K && wantX != overX) overX = up = overZ = 0.0D;
            overZ = mcc$pastZ(boxes, box, overZ);
            box.offset(0.0D, 0.0D, overZ);
            if (!field_70135_K && wantZ != overZ) overX = up = overZ = 0.0D;
            if (!field_70135_K && wantY != up) overX = up = overZ = 0.0D;
            else {
                up = mcc$pastY(boxes, box, -step);
                box.offset(0.0D, up, 0.0D);
            }
            if (way[0] * way[0] + way[2] * way[2] >= overX * overX + overZ * overZ) box.setBB(flat);
            else way = new double[] {overX, up, overZ};
        }
        mcc$ownAt(box);
        boolean side = wantX != way[0] || wantZ != way[2], tall = wantY != way[1];
        mcc$set$isCollidedHorizontally(this, side);
        mcc$set$isCollidedVertically(this, tall);
        mcc$set$onGround(this, tall && wantY < 0.0D);
        mcc$set$isCollided(this, side || tall);
        updateFallState(way[1], mcc$get$onGround(this));
        if (wantX != way[0]) mcc$set$motionX(this, 0.0D);
        if (tall) mcc$set$motionY(this, 0.0D);
        if (wantZ != way[2]) mcc$set$motionZ(this, 0.0D);
        if (canTriggerWalking()) mcc$ownSteps(mcc$get$posX(this) - fromX, mcc$get$posY(this) - fromY, mcc$get$posZ(this) - fromZ);
        doBlockCollisions();
        boolean wet = isWet();
        if (mcc$get$worldObj(this).func_147470_e(box.contract(0.001D, 0.001D, 0.001D))) {
            dealFireDamage(1);
            if (!wet) {
                mcc$set$fire(this, mcc$get$fire(this) + 1);
                if (mcc$get$fire(this) == 0) setFire(8);
            }
        } else if (mcc$get$fire(this) <= 0) mcc$set$fire(this, -mcc$get$fireResistance(this));
        if (wet && mcc$get$fire(this) > 0) {
            playSound("random.fizz", 0.7F, 1.6F + (rand.nextFloat() - rand.nextFloat()) * 0.4F);
            mcc$set$fire(this, -mcc$get$fireResistance(this));
        }
    }

    private void mcc$ownAt(AxisAlignedBB box) {
        mcc$set$posX(this, (box.minX + box.maxX) / 2.0D);
        mcc$set$posY(this, box.minY + yOffset);
        mcc$set$posZ(this, (box.minZ + box.maxZ) / 2.0D);
    }

    /** The way walked, the sound of a step and the block under the feet hearing of it. */
    private void mcc$ownSteps(double x, double y, double z) {
        int bx = legacyconnector.v1_7_10.net.minecraft.util.MathHelper.floor_double(mcc$get$posX(this));
        int by = legacyconnector.v1_7_10.net.minecraft.util.MathHelper.floor_double(mcc$get$posY(this) - 0.20000000298023224D - yOffset);
        int bz = legacyconnector.v1_7_10.net.minecraft.util.MathHelper.floor_double(mcc$get$posZ(this));
        var block = mcc$get$worldObj(this).getBlock(bx, by, bz);
        int under = mcc$get$worldObj(this).getBlock(bx, by - 1, bz).getRenderType();
        if (under == 11 || under == 32 || under == 21) block = mcc$get$worldObj(this).getBlock(bx, by - 1, bz); // fences, walls and gates are taller than a block
        if (block != legacyconnector.v1_7_10.net.minecraft.init.Blocks.ladder) y = 0.0D;
        mcc$set$distanceWalkedModified(this, (float) (mcc$get$distanceWalkedModified(this) + legacyconnector.v1_7_10.net.minecraft.util.MathHelper.sqrt_double(x * x + z * z) * 0.6D));
        float walked = (float) (mcc$get$distanceWalkedOnStepModified(this) + legacyconnector.v1_7_10.net.minecraft.util.MathHelper.sqrt_double(x * x + y * y + z * z) * 0.6D);
        mcc$set$distanceWalkedOnStepModified(this, walked);
        if (walked <= mcc$get$nextStepDistance(this) || block.getMaterial() == legacyconnector.v1_7_10.net.minecraft.block.material.Material.air) return;
        mcc$set$nextStepDistance(this, (int) walked + 1);
        if (isInWater()) {
            double mx = mcc$get$motionX(this), my = mcc$get$motionY(this), mz = mcc$get$motionZ(this);
            float loud = Math.min(1.0F, legacyconnector.v1_7_10.net.minecraft.util.MathHelper.sqrt_double(mx * mx * 0.20000000298023224D + my * my + mz * mz * 0.20000000298023224D) * 0.35F);
            playSound(getSwimSound(), loud, 1.0F + (rand.nextFloat() - rand.nextFloat()) * 0.4F);
        }
        playStepSound(bx, by, bz, block);
        block.onEntityWalking(mcc$get$worldObj(this), bx, by, bz, this);
    }

    private void mcc$ownTouches() {
        var box = mcc$get$boundingBox(this);
        int x1 = legacyconnector.v1_7_10.net.minecraft.util.MathHelper.floor_double(box.minX + 0.001D), x2 = legacyconnector.v1_7_10.net.minecraft.util.MathHelper.floor_double(box.maxX - 0.001D);
        int y1 = legacyconnector.v1_7_10.net.minecraft.util.MathHelper.floor_double(box.minY + 0.001D), y2 = legacyconnector.v1_7_10.net.minecraft.util.MathHelper.floor_double(box.maxY - 0.001D);
        int z1 = legacyconnector.v1_7_10.net.minecraft.util.MathHelper.floor_double(box.minZ + 0.001D), z2 = legacyconnector.v1_7_10.net.minecraft.util.MathHelper.floor_double(box.maxZ - 0.001D);
        if (!mcc$get$worldObj(this).checkChunksExist(x1, y1, z1, x2, y2, z2)) return;
        for (int x = x1; x <= x2; x++)
            for (int y = y1; y <= y2; y++)
                for (int z = z1; z <= z2; z++) mcc$get$worldObj(this).getBlock(x, y, z).onEntityCollidedWithBlock(mcc$get$worldObj(this), x, y, z, this);
    }

    public void onUpdate() {
        // a coremod's swapped player class runs this override from the modern tick (PlayerSwapRuntime): its super call is the modern tick itself
        // a hosted mod entity (AE2 EntityChargedQuartz...) is driven by its host: its super call is the host's own super tick, never the modern tick again (StackOverflowError)
        if (!mcc$hosted() && mcc$entity != null && org.kylebeep.legacyconnector.core.swap.SwapGuard.inside(mcc$entity, org.kylebeep.legacyconnector.core.swap.SwapSlot.TICK)) {
            mcc$entity.tick();
            return;
        }
        var host = mcc$host();
        if (host != null) host.mcc$superTick();
        else if (mcc$inOwnWorld()) onEntityUpdate();
    }

    public void onEntityUpdate() {
        mcc$beforeBase = false; // here 1.7.10 set prevPos
        var host = mcc$host();
        if (host != null) host.mcc$superBaseTick();
        else if (mcc$inOwnWorld()) mcc$ownBaseTick();
    }

    public void onCollideWithPlayer(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
    }

    /** 1.5.2 {@code getTexture()}: the skin path of an entity that picks its own texture; null = the renderer's default. */
    public String getTexture() {
        return null;
    }

    public boolean interactFirst(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        // a vanilla entity (an item frame, a minecart, a boat) right-clicked by legacy code: the modern entity's interaction
        if (mcc$entity != null && !mcc$hosted() && player != null && player.mcc$entity instanceof net.minecraft.world.entity.player.Player p) {
            try {
                return mcc$entity.interact(p, net.minecraft.world.InteractionHand.MAIN_HAND).consumesAction();
            } catch (RuntimeException e) {
                return false;
            }
        }
        return false;
    }

    /** Forge persistent data compound (stored in the modern entity's persistent data). */
    public NBTTagCompound getEntityData() {
        if (mcc$entity != null) {
            NBTTagCompound view = new NBTTagCompound(mcc$entity.getPersistentData());
            return view;
        }
        if (mcc$customData == null) mcc$customData = new NBTTagCompound();
        return mcc$customData;
    }

    /** Keys both games write with another meaning: the frame's turn is an eighth now and was a quarter. The name is {@code SavedName}'s. */
    private static final java.util.Set<String> MCC$OTHER_MEANING = java.util.Set.of("ItemRotation");

    /** What only this game's living entities wrote, beside the present game's save, for a mod that reads the tag ({@code OldKeys}). */
    void mcc$addOldKeys(NBTTagCompound tag) {
    }

    /** {@code held}: what the mob that reads the tag holds, null for one still to be made. */
    public static net.minecraft.nbt.CompoundTag mcc$present(net.minecraft.nbt.CompoundTag tag, org.kylebeep.legacyconnector.core.OldKeys.Held held) {
        return org.kylebeep.legacyconnector.core.OldKeys.present(tag, name -> {
            var attribute = SharedMonsterAttributes.mcc$modern(new legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.RangedAttribute(name, 0.0D, 0.0D, Double.MAX_VALUE));
            return attribute == null ? null : attribute.unwrapKey().orElseThrow().location().toString();
        }, held);
    }

    /** For a mob: what it holds and how likely that drops. */
    org.kylebeep.legacyconnector.core.OldKeys.Held mcc$held() {
        return null;
    }

    /** The tag without what {@link #mcc$addOldKeys} added and nobody changed; the same one when there is nothing of it. */
    NBTTagCompound mcc$present(NBTTagCompound tag) {
        var out = mcc$present(tag.mcc$modern(), mcc$held());
        return out == tag.mcc$modern() ? tag : new NBTTagCompound(out);
    }

    public void writeToNBT(NBTTagCompound tag) {
        org.kylebeep.legacyconnector.core.OldKeys.forget(tag.mcc$modern());
        org.kylebeep.legacyconnector.core.SavedName.forget(tag.mcc$modern());
        org.kylebeep.legacyconnector.core.entity.SavedKind.forget(tag.mcc$modern());
        if (mcc$entity == null || mcc$hosted()) { // a host's save already includes the legacy data
            if (mcc$entity == null) {
                mcc$writeBase(tag);
                mcc$saveExtended(tag);
                mcc$callWrite(tag);
                if (mcc$kind != null) org.kylebeep.legacyconnector.core.entity.SavedKind.give(tag.mcc$modern(), mcc$kind);
                return;
            }
            mcc$entity.saveWithoutId(tag.mcc$modern());
            org.kylebeep.legacyconnector.core.SavedName.old(tag.mcc$modern(), mcc$entity.registryAccess());
            mcc$addOldKeys(tag);
            return;
        }
        // one of the game's own: what it saved stays, 1.7.10's other keys come beside it (a view's fields are not what the entity holds)
        var saved = new net.minecraft.nbt.CompoundTag();
        mcc$entity.saveWithoutId(saved);
        for (String key : saved.getAllKeys()) tag.mcc$modern().put(key, saved.get(key));
        if (mcc$hasExtended()) { // beside the entity's own keys, where mods read them; readFromNBT takes them from there
            var data = saved.getCompound("NeoForgeData");
            var own = data.getCompound(EntityBridge.EXTENDED_KEY); // written just now
            if (mcc$entity.level().isClientSide() || !data.contains(EntityBridge.EXTENDED_KEY, 10)) {
                var asked = new NBTTagCompound();
                mcc$saveExtended(asked);
                own = asked.mcc$modern();
            }
            for (String key : own.getAllKeys()) tag.mcc$modern().put(key, own.get(key).copy());
        }
        mcc$callWrite(tag);
        for (String key : saved.getAllKeys()) if (!MCC$OTHER_MEANING.contains(key)) tag.mcc$modern().put(key, saved.get(key));
        EntityList.mcc$noteKind(this, tag);
        org.kylebeep.legacyconnector.core.SavedName.old(tag.mcc$modern(), mcc$entity.registryAccess());
        mcc$addOldKeys(tag);
    }

    public void readFromNBT(NBTTagCompound saved) {
        NBTTagCompound tag = mcc$present(saved);
        if (mcc$entity == null) {
            org.kylebeep.legacyconnector.core.OldKeys.keepOwn(saved.mcc$modern(), tag.mcc$modern());
            mcc$readBase(tag);
            mcc$loadExtended(tag);
            mcc$kind = org.kylebeep.legacyconnector.core.entity.SavedKind.kept(saved.mcc$modern());
            mcc$callRead(tag);
            if (shouldSetPosAfterLoading()) setPosition(mcc$local_posX, mcc$local_posY, mcc$local_posZ);
            return;
        }
        if (!mcc$hosted()) mcc$becomeSaved(tag);
        // one that is being made reads them in the reading of its maker
        boolean own = !mcc$hosted() && mcc$hasExtended()
                && org.kylebeep.legacyconnector.core.EntityLegacyData.Reading.of(mcc$entity, EntityBridge.EXTENDED_KEY) == null;
        try (var reading = own ? new org.kylebeep.legacyconnector.core.EntityLegacyData.Reading(mcc$entity, EntityBridge.EXTENDED_KEY, tag.mcc$modern()) : null) {
            var present = org.kylebeep.legacyconnector.core.SavedName.present(org.kylebeep.legacyconnector.v1_7_10.bridge.PlayerTags1710.take(tag.mcc$modern()), mcc$entity.registryAccess());
            mcc$entity.load(mcc$hosted() ? present : org.kylebeep.legacyconnector.core.OldStackTags.present(mcc$entity, present,
                    old -> legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(legacyconnector.v1_7_10.net.minecraft.item.ItemStack.loadItemStackFromNBT(new NBTTagCompound(old))),
                    old -> org.kylebeep.legacyconnector.v1_7_10.bridge.MerchantBridge.offers(new legacyconnector.v1_7_10.net.minecraft.village.MerchantRecipeList(new NBTTagCompound(old)))));
            // EntityPlayerMP.readEntityFromNBT also applied the stored game mode, which 1.21.1's load leaves out
            org.kylebeep.legacyconnector.core.LegacyPlayerGameType.apply(mcc$entity, tag.mcc$modern());
            if (reading != null && !reading.done()) EntityBridge.readSaved(this, mcc$entity);
        }
        if (!mcc$hosted()) mcc$callRead(tag);
    }

    /** What one in a mod's own world was made from, where 1.7.10 had no kind of its own for it (a husk, a glowing frame). */
    private net.minecraft.nbt.CompoundTag mcc$kind;

    /** What 1.7.10's Entity wrote for every entity, for one with nothing of the game behind it. */
    private void mcc$writeBase(NBTTagCompound tag) {
        tag.setTag("Pos", newDoubleNBTList(mcc$local_posX, mcc$local_posY, mcc$local_posZ));
        tag.setTag("Motion", newDoubleNBTList(mcc$local_motionX, mcc$local_motionY, mcc$local_motionZ));
        tag.setTag("Rotation", newFloatNBTList(mcc$local_rotationYaw, mcc$local_rotationPitch));
        tag.setFloat("FallDistance", mcc$local_fallDistance);
        tag.setShort("Fire", (short) mcc$local_fire);
        tag.setShort("Air", (short) getAir());
        tag.setBoolean("OnGround", mcc$local_onGround);
        tag.setInteger("Dimension", mcc$local_dimension);
        tag.setBoolean("Invulnerable", mcc$local_invulnerable);
        tag.setInteger("PortalCooldown", mcc$local_timeUntilPortal);
        var id = mcc$get$entityUniqueID(this);
        tag.setLong("UUIDMost", id.getMostSignificantBits());
        tag.setLong("UUIDLeast", id.getLeastSignificantBits());
        if (mcc$customData != null) tag.setTag("ForgeData", mcc$customData);
    }

    private static double mcc$savedSpeed(double v) {
        return Math.abs(v) > 10.0D ? 0.0D : v;
    }

    private void mcc$readBase(NBTTagCompound tag) {
        var pos = tag.getTagList("Pos", 6);
        var motion = tag.getTagList("Motion", 6);
        var rotation = tag.getTagList("Rotation", 5);
        mcc$local_motionX = mcc$savedSpeed(motion.getDoubleAt(0));
        mcc$local_motionY = mcc$savedSpeed(motion.getDoubleAt(1));
        mcc$local_motionZ = mcc$savedSpeed(motion.getDoubleAt(2));
        double x = pos.getDoubleAt(0), y = pos.getDoubleAt(1), z = pos.getDoubleAt(2);
        mcc$local_prevPosX = mcc$local_lastTickPosX = x;
        mcc$local_prevPosY = mcc$local_lastTickPosY = y;
        mcc$local_prevPosZ = mcc$local_lastTickPosZ = z;
        mcc$local_rotationYaw = mcc$local_prevRotationYaw = rotation.getFloatAt(0);
        mcc$local_rotationPitch = mcc$local_prevRotationPitch = rotation.getFloatAt(1);
        mcc$local_fallDistance = tag.getFloat("FallDistance");
        mcc$local_fire = tag.getShort("Fire");
        setAir(tag.getShort("Air"));
        mcc$local_onGround = tag.getBoolean("OnGround");
        mcc$local_dimension = tag.getInteger("Dimension");
        mcc$local_invulnerable = tag.getBoolean("Invulnerable");
        mcc$local_timeUntilPortal = tag.getInteger("PortalCooldown");
        if (tag.hasKey("UUIDMost", 4) && tag.hasKey("UUIDLeast", 4)) mcc$uuid = new UUID(tag.getLong("UUIDMost"), tag.getLong("UUIDLeast"));
        if (tag.hasKey("PersistentIDMSB") && tag.hasKey("PersistentIDLSB")) mcc$uuid = new UUID(tag.getLong("PersistentIDMSB"), tag.getLong("PersistentIDLSB"));
        setPosition(x, y, z);
        setRotation(mcc$local_rotationYaw, mcc$local_rotationPitch);
        if (tag.hasKey("ForgeData")) mcc$customData = tag.getCompoundTag("ForgeData");
    }

    /** While the present game asks whether to save this one: it saves a mount with its riders, 1.7.10 a rider with its mount. */
    public boolean mcc$asksToSave;

    public boolean writeToNBTOptional(NBTTagCompound tag) {
        return (mcc$asksToSave || mcc$get$riddenByEntity(this) == null) && writeMountToNBT(tag); // one that is ridden is saved with its rider
    }

    public String getEntityString() {
        return legacyconnector.v1_7_10.net.minecraft.entity.EntityList.getEntityString(this);
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof Entity other)) return false;
        if (mcc$entity != null) return mcc$entity == other.mcc$entity;
        return this == o;
    }

    @Override
    public int hashCode() {
        return mcc$entity != null ? mcc$entity.hashCode() : System.identityHashCode(this);
    }

    @Override
    public String toString() {
        var info = mcc$get$worldObj(this) == null ? null : mcc$get$worldObj(this).getWorldInfo();
        return String.format("%s['%s'/%d, l='%s', x=%.2f, y=%.2f, z=%.2f]", getClass().getSimpleName(), getCommandSenderName(), getEntityId(),
                info == null ? "~NULL~" : info.getWorldName(), mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this));
    }

    public void handleHealthUpdate(byte state) {
    }

    private org.kylebeep.legacyconnector.core.LandBreath mcc$landBreath;

    public int getAir() {
        return mcc$readAir();
    }

    final int mcc$readAir() {
        return mcc$entity != null ? org.kylebeep.legacyconnector.core.LandBreath.read(mcc$landBreath, mcc$entity) : mcc$local_air;
    }

    public void setAir(int air) {
        org.kylebeep.legacyconnector.v1_6_4.bridge.OneWorld125.change(this, e -> e.setAir(air));
        mcc$writeAir(air);
    }

    final void mcc$writeAir(int air) {
        if (mcc$entity == null) mcc$local_air = air;
        if (mcc$entity != null) mcc$landBreath = org.kylebeep.legacyconnector.core.LandBreath.put(mcc$entity, air, () -> isInsideOfMaterial(legacyconnector.v1_7_10.net.minecraft.block.material.Material.water));
    }

    public boolean isInsideOfMaterial(legacyconnector.v1_7_10.net.minecraft.block.material.Material material) {
        if (mcc$entity == null || material == null) return false;
        if (material == legacyconnector.v1_7_10.net.minecraft.block.material.Material.water && mcc$entity.isEyeInFluid(net.minecraft.tags.FluidTags.WATER)) return true;
        if (material == legacyconnector.v1_7_10.net.minecraft.block.material.Material.lava && mcc$entity.isEyeInFluid(net.minecraft.tags.FluidTags.LAVA)) return true;
        // any other block by its material, a mod's fluid (of the water material, too) by how full it is
        World world = mcc$get$worldObj(this);
        if (world == null) return false;
        double eyes = mcc$entity.getEyeY();
        int x = (int) Math.floor(mcc$entity.getX()), y = (int) Math.floor(eyes), z = (int) Math.floor(mcc$entity.getZ());
        var block = world.getBlock(x, y, z);
        if (block == null || block.getMaterial() != material) return false;
        // the game's own liquids are answered above, with their surface
        var liquid = mcc$entity.level().getFluidState(new net.minecraft.core.BlockPos(x, y, z));
        if (liquid.is(net.minecraft.tags.FluidTags.WATER) || liquid.is(net.minecraft.tags.FluidTags.LAVA)) return false;
        return !(block instanceof legacyconnector.v1_7_10.net.minecraftforge.fluids.IFluidBlock fluid)
                || mcc$eyesInFluid(eyes, y, fluid.getFilledPercentage(world, x, y, z));
    }

    /** Forge's rule for a fluid block: filled from the bottom, or from the top when the share is negative (a gas). */
    static boolean mcc$eyesInFluid(double eyes, int y, float filled) {
        return filled < 0 ? eyes > y + (1 + filled) : eyes < y + filled;
    }

    public void copyDataFrom(Entity other, boolean full) {
        if (!mcc$dataCopied) {
            NBTTagCompound tag = new NBTTagCompound();
            other.writeToNBT(tag);
            tag.removeTag("Dimension");
            readFromNBT(tag);
        }
        mcc$set$timeUntilPortal(this, mcc$get$timeUntilPortal(other));
        mcc$copyPortal(other);
    }

    private boolean mcc$dataCopied;

    /**
     * The game has copied the stored data into this copy in another dimension: a mod's own {@code copyDataFrom}, which takes over what is not
     * stored, is still asked, and the copy it asks of this class does not read the data a second time.
     */
    public final void mcc$travelledFrom(Entity old) {
        if (!mcc$ownCopy(getClass())) {
            mcc$copyPortal(old);
            return;
        }
        mcc$dataCopied = true;
        try {
            copyDataFrom(old, true);
        } finally {
            mcc$dataCopied = false;
        }
    }

    /** Whether a mod's class between {@code type} and the shim's own declares {@code copyDataFrom}. */
    static boolean mcc$ownCopy(Class<?> type) {
        for (Class<?> c = type; c != null && !c.getName().startsWith("legacyconnector."); c = c.getSuperclass()) {
            try {
                c.getDeclaredMethod("copyDataFrom", Entity.class, boolean.class);
                return true;
            } catch (NoSuchMethodException e) {
                // the class above
            } catch (LinkageError e) {
                return false;
            }
        }
        return false;
    }

    /** Which way it went into a portal: the teleporter at the other end reads that from the copy that arrives. */
    public final void mcc$copyPortal(Entity old) {
        teleportDirection = old.teleportDirection;
    }

    public int getBrightnessForRender(float partial) {
        if (mcc$entity == null) {
            World world = mcc$world();
            if (world == null || !world.mcc$ownWorld()) return 0;
            int x = net.minecraft.util.Mth.floor(mcc$get$posX(this)), z = net.minecraft.util.Mth.floor(mcc$get$posZ(this));
            if (!world.blockExists(x, 0, z)) return 0;
            AxisAlignedBB box = mcc$get$boundingBox(this);
            return world.getLightBrightnessForSkyBlocks(x, net.minecraft.util.Mth.floor(mcc$get$posY(this) - mcc$yShift() + (box.maxY - box.minY) * 0.66D), z, 0);
        }
        var pos = net.minecraft.core.BlockPos.containing(mcc$entity.getX(), mcc$entity.getY() + mcc$entity.getBbHeight() * 0.66D, mcc$entity.getZ());
        int block = mcc$entity.level().getBrightness(net.minecraft.world.level.LightLayer.BLOCK, pos);
        int sky = mcc$entity.level().getBrightness(net.minecraft.world.level.LightLayer.SKY, pos);
        return sky << 20 | block << 4;
    }

    public void setCurrentItemOrArmor(int slot, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
    }

    /** Pushes this entity and {@code other} apart. Hosts route the modern push here when a mod changes it. */
    public void applyEntityCollision(Entity other) {
        if (mcc$entity == null || other == null || other.mcc$entity == null) return;
        var host = mcc$host();
        if (host != null) host.mcc$superPush(other.mcc$entity);
        else mcc$entity.push(other.mcc$entity);
    }

    public float getBrightness(float partial) {
        World world = mcc$world();
        if (world == null || mcc$entity == null && !world.mcc$ownWorld()) return 1.0F;
        int x = net.minecraft.util.Mth.floor(mcc$get$posX(this)), z = net.minecraft.util.Mth.floor(mcc$get$posZ(this));
        if (!world.blockExists(x, 0, z)) return 0.0F;
        // two thirds up its body, by the dimension's curve (level 12 is 0.5) and with the night's darkness
        AxisAlignedBB box = mcc$get$boundingBox(this);
        return world.getLightBrightness(x, net.minecraft.util.Mth.floor(mcc$get$posY(this) - mcc$yShift() + (box.maxY - box.minY) * 0.66D), z);
    }

    public double getYOffset() {
        return yOffset;
    }

    /** How well the block at the position resists this entity's explosion (Forge, func_145772_a in vanilla). */
    public float getExplosionResistance(legacyconnector.v1_7_10.net.minecraft.world.Explosion explosion, World world, int x, int y, int z,
            legacyconnector.v1_7_10.net.minecraft.block.Block block) {
        return block.getExplosionResistance(this);
    }

    /** Whether the explosion may destroy the block (Forge's shouldExplodeBlock). */
    public boolean func_145774_a(legacyconnector.v1_7_10.net.minecraft.world.Explosion explosion, World world, int x, int y, int z,
            legacyconnector.v1_7_10.net.minecraft.block.Block block, float power) {
        return true;
    }

    protected legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList newDoubleNBTList(double... values) {
        legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList list = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList();
        for (double v : values) list.appendTag(new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagDouble(v));
        return list;
    }

    /** The numbers as a tag list, for entities that save an angle or another set of floats. */
    protected legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList newFloatNBTList(float... values) {
        legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList list = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList();
        for (float v : values) list.appendTag(new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagFloat(v));
        return list;
    }


    /** The direction (0-3) the entity entered a portal from; portal blocks that set it through a teleporter read it back here. */
    protected int teleportDirection;

    public int getTeleportDirection() {
        return teleportDirection;
    }

    /**
     * 1.7.10's per-move fall bookkeeping ({@code moveEntity} called it with the vertical movement and the ground flag): a mod's override
     * runs from the host's {@code checkFallDamage}; the base hands the move back to the modern fall tracking.
     */
    protected void updateFallState(double y, boolean onGround) {
        var host = mcc$host();
        if (host != null) host.mcc$superFallState(y, onGround);
        else if (mcc$inOwnWorld()) {
            float fell = mcc$get$fallDistance(this);
            if (!onGround) mcc$set$fallDistance(this, y < 0.0D ? (float) (fell - y) : fell);
            else if (fell > 0.0F) {
                fall(fell);
                mcc$set$fallDistance(this, 0.0F);
            }
        }
    }

    public final void mcc$updateFallState(double y, boolean onGround) {
        updateFallState(y, onGround);
    }

    /**
     * Whether the entity's head is inside an opaque block (it suffocates): the modern {@code isInWall} tests the same eye-level
     * box. Mods unstick their mobs with it (Thaumcraft's golems teleport back to their home when they are stuck in a wall).
     */
    public boolean isEntityInsideOpaqueBlock() {
        if (mcc$entity == null) return false;
        try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(mcc$entity, org.kylebeep.legacyconnector.core.swap.SwapSlot.IN_WALL)) {
            return mcc$entity.isInWall();
        }
    }

    // ------------------------------------------------------------------ Forge drop capture

    /** Forge: while set, {@link #entityDropItem} collects the drops in {@link #capturedDrops} instead of spawning them. */
    public boolean captureDrops;
    public java.util.ArrayList<EntityItem> capturedDrops = new java.util.ArrayList<>();

    // ------------------------------------------------------------------ falling, the void, lightning

    /**
     * The entity landed after falling {@code distance} blocks: passes the fall on to the rider (living entities take damage).
     * Hosts route the modern causeFallDamage here so mods' overrides run; the base hands it back to the vanilla handling.
     */
    protected void fall(float distance) {
        var host = mcc$host();
        if (host != null) host.mcc$superFall(distance);
        else if (mcc$entity != null) mcc$entity.causeFallDamage(distance, 1.0F, mcc$entity.damageSources().fall());
    }

    public final void mcc$fall(float distance) {
        fall(distance);
    }

    /** Fell out of the world: removed (living entities take 4 void damage per tick instead). */
    protected void kill() {
        var host = mcc$host();
        if (host != null) {
            host.mcc$superKill();
        } else if (mcc$entity instanceof net.minecraft.world.entity.LivingEntity l) {
            l.hurt(l.damageSources().fellOutOfWorld(), 4.0F);
        } else {
            setDead();
        }
    }

    public final void mcc$kill() {
        kill();
    }

    /** Struck by lightning: set on fire and hurt (creepers become charged, pigs turn into zombie pigmen, ...). */
    public void onStruckByLightning(legacyconnector.v1_7_10.net.minecraft.entity.effect.EntityLightningBolt bolt) {
        if (mcc$entity == null || !(mcc$entity.level() instanceof net.minecraft.server.level.ServerLevel level)) return;
        net.minecraft.world.entity.LightningBolt modern = bolt != null && bolt.mcc$entity instanceof net.minecraft.world.entity.LightningBolt b ? b : null;
        if (modern == null) {
            modern = net.minecraft.world.entity.EntityType.LIGHTNING_BOLT.create(level);
            if (modern == null) return;
            if (bolt != null) modern.moveTo(mcc$get$posX(bolt), mcc$get$posY(bolt), mcc$get$posZ(bolt));
            else modern.moveTo(mcc$entity.position());
        }
        var host = mcc$host();
        if (host != null) {
            // 1.7.10 Entity.onStruckByLightning: fire damage (none for an isImmuneToFire entity: Witchery's Elle spawns inside a bolt and stays at full health),
            // one more tick of fire, and eight seconds of burning when it was not burning. The modern thunderHit hurts with the lightning source, which fire immunity does not stop.
            dealFireDamage(5);
            mcc$entity.setRemainingFireTicks(mcc$entity.getRemainingFireTicks() + 1);
            if (mcc$entity.getRemainingFireTicks() == 0) setFire(8);
        } else mcc$entity.thunderHit(level, modern);
    }

    // ------------------------------------------------------------------ riding

    /** How high above this entity's position a rider sits (three quarters of the height). */
    public double getMountedYOffset() {
        return mcc$get$height(this) * 0.75D;
    }

    /**
     * Places the rider on this entity. A class that changes {@link #getMountedYOffset} gets the 1.7.10 placement (rider's feet at
     * this entity's y plus the mounted offset plus the rider's own {@link #getYOffset}); otherwise the vanilla seat is used.
     */
    public void updateRiderPosition() {
        Entity rider = mcc$get$riddenByEntity(this);
        if (rider == null || rider.mcc$entity == null) return;
        if (mcc$partOwner != null) { // a part: 1.7.10's placement, no modern seat of its own
            rider.mcc$entity.setPos(mcc$get$posX(this), mcc$get$posY(this) + getMountedYOffset() + rider.getYOffset() - rider.mcc$yShift(), mcc$get$posZ(this));
            return;
        }
        if (mcc$entity == null) return;
        if (mcc$host() != null && this instanceof EntityLivingBase
                || org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.overrides(getClass(), "getMountedYOffset")) {
            rider.mcc$entity.setPos(mcc$entity.getX(), mcc$get$posY(this) + getMountedYOffset() + rider.getYOffset() - rider.mcc$yShift(), mcc$entity.getZ());
            return;
        }
        var host = mcc$host();
        if (host != null) host.mcc$superPositionRider(rider.mcc$entity);
        else mcc$entity.positionRider(rider.mcc$entity);
    }

    /** One tick while riding: the entity's own update, then its vehicle places it (the modern rideTick). */
    public void updateRidden() {
        var host = mcc$host();
        if (host != null) host.mcc$superRideTick();
        else if (mcc$entity != null) {
            try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(mcc$entity, org.kylebeep.legacyconnector.core.swap.SwapSlot.RIDE)) {
                mcc$entity.rideTick();
            }
        }
    }

    /** Forge: whether the rider is drawn sitting. */
    public boolean shouldRiderSit() {
        return true;
    }

    /** Forge: whether the rider is thrown off when its head is under water (living mounts, which vanilla asked by their class; not before 1.6). */
    public boolean shouldDismountInWater(Entity rider) {
        return this instanceof EntityLivingBase && org.kylebeep.legacyconnector.core.WaterMounts.letsGo(getClass());
    }

    /** Forge: whether the rider may interact with the world while riding (only through this entity otherwise). */
    public boolean canRiderInteract() {
        return false;
    }

    /** Moves an entity that is getting off {@code vehicle} to a free spot next to it. */
    public void dismountEntity(Entity vehicle) {
        if (mcc$entity == null) return;
        if (vehicle != null && vehicle.mcc$entity != null && mcc$entity instanceof net.minecraft.world.entity.LivingEntity l) {
            var spot = vehicle.mcc$entity.getDismountLocationForPassenger(l);
            mcc$entity.dismountTo(spot.x, spot.y, spot.z);
        } else if (vehicle != null) {
            setPosition(mcc$get$posX(vehicle), mcc$get$boundingBox(vehicle).maxY + 0.001D, mcc$get$posZ(vehicle));
        }
    }

    // ------------------------------------------------------------------ position and rotation

    /** Takes the position and rotation of {@code other}. */
    public void copyLocationAndAnglesFrom(Entity other) {
        setLocationAndAngles(mcc$get$posX(other), mcc$get$posY(other), mcc$get$posZ(other), mcc$get$rotationYaw(other), mcc$get$rotationPitch(other));
    }

    /**
     * Client: the position and rotation from the server, reached over {@code increments} ticks (the modern lerpTo). Hosts route
     * the modern lerpTo here so mods' overrides run ({@code y} is the legacy posY, so the modern y plus {@link #mcc$posYShift}).
     */
    public void setPositionAndRotation2(double x, double y, double z, float yaw, float pitch, int increments) {
        var host = mcc$host();
        if (host != null) {
            host.mcc$superLerpTo(x, y - mcc$yShift(), z, yaw, pitch, increments);
        } else if (mcc$entity != null) {
            mcc$entity.lerpTo(x, y - mcc$yShift(), z, yaw - mcc$yawShift, pitch, increments);
        } else {
            setPosition(x, y, z);
            setRotation(yaw, pitch);
        }
    }

    /** Turns the entity by mouse movement (0.15 degrees per unit; the pitch is clamped to +-90). */
    public void setAngles(float yaw, float pitch) {
        if (mcc$entity != null) {
            mcc$entity.turn(yaw, -pitch);
            return;
        }
        float oldPitch = mcc$local_rotationPitch, oldYaw = mcc$local_rotationYaw;
        mcc$local_rotationYaw = (float) (mcc$local_rotationYaw + yaw * 0.15D);
        mcc$local_rotationPitch = Math.max(-90.0F, Math.min(90.0F, (float) (mcc$local_rotationPitch - pitch * 0.15D)));
        mcc$local_prevRotationPitch += mcc$local_rotationPitch - oldPitch;
        mcc$local_prevRotationYaw += mcc$local_rotationYaw - oldYaw;
    }

    /** The head's yaw; only living entities turn their head (0 for everything else). */
    public float getRotationYawHead() {
        return 0.0F;
    }

    /** Box another entity collides with when it touches this one (boats and carts are solid), or null. */
    public AxisAlignedBB getCollisionBox(Entity other) {
        return null;
    }

    /** Forge: whether the entity is drawn in render pass {@code pass} (0 opaque, 1 translucent). */
    public boolean shouldRenderInPass(int pass) {
        return pass == 0;
    }

    /** Client: watcher slot {@code id} received a new value from the server. */
    public void func_145781_i(int id) {
    }

    /** Whether flowing water pushes the entity (flying players are not pushed). */
    public boolean isPushedByWater() {
        return true;
    }

    /** Saves this entity as a mount ("id" and its data); false when it is dead or has no name to be saved under. */
    public boolean writeMountToNBT(NBTTagCompound tag) {
        String id = getEntityString();
        if (mcc$get$isDead(this) || id == null) return false;
        tag.setString("id", id);
        writeToNBT(tag);
        return true;
    }

    private boolean mcc$eating;

    /** Eating flag (bit 4 of the shared flags: horses and mods' eating animations). */
    public boolean isEating() {
        return mcc$eating || getFlag(4);
    }

    public void setEating(boolean eating) {
        mcc$eating = eating;
        setFlag(4, eating);
    }

    /** Called after this entity killed {@code victim} (zombies infect villagers). */
    public void onKillEntity(EntityLivingBase victim) {
    }

    /** Plays the step sound of the block walked on (snow on top of it wins; liquids are silent). */
    protected void playStepSound(int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.block.Block block) {
        if (mcc$entity == null) {
            if (!mcc$inOwnWorld() || block == null) return;
            boolean covered = mcc$get$worldObj(this).getBlock(x, y + 1, z) == legacyconnector.v1_7_10.net.minecraft.init.Blocks.snow_layer;
            var step = covered ? legacyconnector.v1_7_10.net.minecraft.init.Blocks.snow_layer.stepSound : block.stepSound;
            if (step != null && (covered || !block.getMaterial().isLiquid())) playSound(step.getStepResourcePath(), step.getVolume() * 0.15F, step.getPitch());
            return;
        }
        var level = mcc$entity.level();
        var pos = new net.minecraft.core.BlockPos(x, y, z);
        var above = level.getBlockState(pos.above());
        boolean snow = above.is(net.minecraft.world.level.block.Blocks.SNOW);
        if (!snow && block != null && block.stepSound != null && mcc$world().getBlock(x, y, z) != block) {
            // a mod names another block than the one there: that one's sound
            if (!block.getMaterial().isLiquid()) playSound(block.stepSound.getStepResourcePath(), block.stepSound.getVolume() * 0.15F, block.stepSound.getPitch());
            return;
        }
        var state = snow ? above : level.getBlockState(pos);
        if (!state.liquid()) {
            var sound = state.getSoundType(level, pos, mcc$entity);
            mcc$entity.playSound(sound.getStepSound(), sound.getVolume() * 0.15F, sound.getPitch());
        }
    }

    public final void mcc$playStepSound(int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.block.Block block) {
        playStepSound(x, y, z, block);
    }

    /** Adds this entity's type, id, name, position and motion to a crash report section. */
    public void addEntityCrashInfo(legacyconnector.v1_7_10.net.minecraft.crash.CrashReportCategory category) {
        category.addCrashSection("Entity Type", EntityList.getEntityString(this) + " (" + getClass().getCanonicalName() + ")");
        category.addCrashSection("Entity ID", getEntityId());
        category.addCrashSection("Entity Name", getCommandSenderName());
        double x = mcc$get$posX(this), y = mcc$get$posY(this), z = mcc$get$posZ(this);
        category.addCrashSection("Entity's Exact location", String.format(java.util.Locale.ROOT, "%.2f, %.2f, %.2f", x, y, z));
        category.addCrashSection("Entity's Block location", legacyconnector.v1_7_10.net.minecraft.crash.CrashReportCategory.getCoordinateInfo(
                (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)));
        category.addCrashSection("Entity's Momentum", String.format(java.util.Locale.ROOT, "%.2f, %.2f, %.2f", mcc$get$motionX(this),
                mcc$get$motionY(this), mcc$get$motionZ(this)));
    }

    /** Phantom: whether the entity has not ticked yet. */
    @Deprecated
    public boolean firstUpdate;

    private boolean mcc$local_firstUpdate = true;

    public static boolean mcc$get$firstUpdate(Entity e) {
        return e.mcc$entity == null ? e.mcc$local_firstUpdate : org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.ENTITY_FIRST_TICK.getBoolean(e.mcc$entity);
    }

    public static void mcc$set$firstUpdate(Entity e, boolean v) {
        if (e.mcc$entity == null) e.mcc$local_firstUpdate = v;
        else org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.ENTITY_FIRST_TICK.setBoolean(e.mcc$entity, v);
    }

    /** Phantom: how many ticks the entity stands in fire before it burns: 20 for players, 1 for the others ({@link #mcc$get$fireResistance}). */
    @Deprecated
    public int fireResistance;
    private int mcc$fireResistance = -1;

    public static int mcc$get$fireResistance(Entity e) {
        if (e.mcc$fireResistance >= 0) return e.mcc$fireResistance;
        return e instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer ? 20 : 1;
    }

    public static void mcc$set$fireResistance(Entity e, int v) {
        e.mcc$fireResistance = v;
        if (mcc$get$fire(e) <= 0) mcc$set$fire(e, -v);
    }

    private boolean mcc$local_inPortal;
    private int mcc$local_portalCounter;

    /** Phantom: whether the entity stood in a portal this tick. */
    @Deprecated
    public boolean inPortal;

    public static boolean mcc$get$inPortal(Entity e) {
        var m = e.mcc$entity;
        if (m == null) return e.mcc$local_inPortal;
        return m.portalProcess != null && m.portalProcess.isInsidePortalThisTick();
    }

    public static void mcc$set$inPortal(Entity e, boolean v) {
        var m = e.mcc$entity;
        if (m != null && m.portalProcess != null) m.portalProcess.setAsInsidePortalThisTick(v);
        else e.mcc$local_inPortal = v;
    }

    /** Phantom: the ticks the entity has stood in a portal. */
    @Deprecated
    public int portalCounter;

    public static int mcc$get$portalCounter(Entity e) {
        var m = e.mcc$entity;
        if (m == null) return e.mcc$local_portalCounter;
        return m.portalProcess != null ? m.portalProcess.getPortalTime() : 0;
    }

    public static void mcc$set$portalCounter(Entity e, int v) {
        if (e.mcc$entity == null) e.mcc$local_portalCounter = v;
    }

    private long mcc$local_serverPosX, mcc$local_serverPosY, mcc$local_serverPosZ;

    /** Phantom: where the server last said the entity is, in 32nds of a block. */
    @Deprecated
    public int serverPosX;

    public static int mcc$get$serverPosX(Entity e) {
        return (int) (e.mcc$entity == null ? e.mcc$local_serverPosX : org.kylebeep.legacyconnector.core.SentPosition.get(e.mcc$entity, 0, 32));
    }

    public static void mcc$set$serverPosX(Entity e, int v) {
        if (e.mcc$entity == null) e.mcc$local_serverPosX = v;
        else org.kylebeep.legacyconnector.core.SentPosition.set(e.mcc$entity, 0, 32, v);
    }

    /** Phantom: where the server last said the entity is, in 32nds of a block. */
    @Deprecated
    public int serverPosY;

    public static int mcc$get$serverPosY(Entity e) {
        return (int) (e.mcc$entity == null ? e.mcc$local_serverPosY : org.kylebeep.legacyconnector.core.SentPosition.get(e.mcc$entity, 1, 32));
    }

    public static void mcc$set$serverPosY(Entity e, int v) {
        if (e.mcc$entity == null) e.mcc$local_serverPosY = v;
        else org.kylebeep.legacyconnector.core.SentPosition.set(e.mcc$entity, 1, 32, v);
    }

    /** Phantom: where the server last said the entity is, in 32nds of a block. */
    @Deprecated
    public int serverPosZ;

    public static int mcc$get$serverPosZ(Entity e) {
        return (int) (e.mcc$entity == null ? e.mcc$local_serverPosZ : org.kylebeep.legacyconnector.core.SentPosition.get(e.mcc$entity, 2, 32));
    }

    public static void mcc$set$serverPosZ(Entity e, int v) {
        if (e.mcc$entity == null) e.mcc$local_serverPosZ = v;
        else org.kylebeep.legacyconnector.core.SentPosition.set(e.mcc$entity, 2, 32, v);
    }

    /** Gives the entity a new number of its own. */
    public final void resetEntityId() {
        int id = org.kylebeep.legacyconnector.core.EntityNumbers.next();
        if (mcc$entity == null) mcc$localId = id;
        else mcc$entity.setId(id);
    }
}
