package legacyconnector.v1_12_2.net.minecraft.entity;

import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilityProvider;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/**
 * 1.12.2 entity. For an entity in the modern world this is a view over the modern entity: the public legacy fields (posX, motionY,
 * world, ...) are phantoms whose accesses in mod code the loader redirects to the {@code mcc$get$}/{@code mcc$set$} accessors below,
 * which read and write the modern entity, or a local copy while the entity is not bound yet (a mod entity built before it spawns).
 *
 * <p>Mod entity classes are run by a modern host ({@link org.kylebeep.legacyconnector.v1_12_2.entity.Host1122}): the host calls
 * the legacy hooks (onUpdate, attackEntityFrom, ...), and the base implementations here hand the call back to the host's vanilla
 * behaviour. Exact vanilla classes a mod constructs ({@code new EntityItem(world, x, y, z, stack)}) are views of a new modern entity
 * of that type.</p>
 */
public abstract class Entity implements legacyconnector.v1_12_2.net.minecraft.command.ICommandSender,
        legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilitySerializable<NBTTagCompound>,
        org.kylebeep.legacyconnector.core.StoppedServerViews.Kept {
    /** Vanilla's shared data keys (ids 0-5); their values are the modern entity's, see {@link org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122}. */
    public static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Byte> FLAGS = org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.of(0,
            legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BYTE, Entity.class, (byte) 0, e -> {
                int bits = 0;
                for (int flag : new int[] {0, 1, 3, 5, 6, 7}) if (e.getFlag(flag)) bits |= 1 << flag;
                return (byte) bits;
            }, (e, v) -> {
                for (int flag : new int[] {1, 3, 5, 6}) e.setFlag(flag, (v & (1 << flag)) != 0);
            });
    public static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Integer> AIR = org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.of(1,
            legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, Entity.class, 300, Entity::getAir, (e, v) -> e.setAir(v));
    public static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<String> CUSTOM_NAME = org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.of(2,
            legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.STRING, Entity.class, "", Entity::getCustomNameTag, (e, v) -> e.setCustomNameTag(v));
    public static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Boolean> CUSTOM_NAME_VISIBLE = org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.of(3,
            legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BOOLEAN, Entity.class, false, Entity::getAlwaysRenderNameTag,
            (e, v) -> e.setAlwaysRenderNameTag(v));
    public static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Boolean> SILENT = org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.of(4,
            legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BOOLEAN, Entity.class, false, Entity::isSilent, (e, v) -> e.setSilent(v));
    public static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Boolean> NO_GRAVITY = org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.of(5,
            legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BOOLEAN, Entity.class, false, Entity::hasNoGravity, (e, v) -> e.setNoGravity(v));

    /** Phantom field: {@link #mcc$get$world}. */
    @Deprecated
    public World world;
    private World mcc$local_world;
    @Deprecated
    public double posX;
    private double mcc$local_posX;
    @Deprecated
    public double posY;
    private double mcc$local_posY;
    @Deprecated
    public double posZ;
    private double mcc$local_posZ;
    @Deprecated
    public double prevPosX;
    private double mcc$local_prevPosX;
    @Deprecated
    public double prevPosY;
    private double mcc$local_prevPosY;
    @Deprecated
    public double prevPosZ;
    private double mcc$local_prevPosZ;
    @Deprecated
    public double lastTickPosX;
    private double mcc$local_lastTickPosX;
    @Deprecated
    public double lastTickPosY;
    private double mcc$local_lastTickPosY;
    @Deprecated
    public double lastTickPosZ;
    private double mcc$local_lastTickPosZ;
    @Deprecated
    public double motionX;
    private double mcc$local_motionX;
    @Deprecated
    public double motionY;
    private double mcc$local_motionY;
    @Deprecated
    public double motionZ;
    private double mcc$local_motionZ;
    @Deprecated
    public float rotationYaw;
    private float mcc$local_rotationYaw;
    @Deprecated
    public float rotationPitch;
    private float mcc$local_rotationPitch;
    @Deprecated
    public float prevRotationYaw;
    private float mcc$local_prevRotationYaw;
    @Deprecated
    public float prevRotationPitch;
    private float mcc$local_prevRotationPitch;
    @Deprecated
    public boolean onGround;
    private boolean mcc$local_onGround;
    @Deprecated
    public boolean isDead;
    private boolean mcc$local_isDead;
    @Deprecated
    public float width;
    private float mcc$local_width = 0.6F;
    @Deprecated
    public float height;
    private float mcc$local_height = 1.8F;
    @Deprecated
    public int ticksExisted;
    private int mcc$local_ticksExisted;
    @Deprecated
    public float fallDistance;
    private float mcc$local_fallDistance;
    @Deprecated
    public int dimension;
    private int mcc$local_dimension;
    private org.kylebeep.legacyconnector.core.WrittenDimension mcc$writtenDimension;
    @Deprecated
    public int hurtResistantTime;
    private int mcc$local_hurtResistantTime;
    @Deprecated
    public boolean noClip;
    private boolean mcc$local_noClip;
    @Deprecated
    public float stepHeight;
    private float mcc$local_stepHeight = 0.6F;
    @Deprecated
    public boolean collidedHorizontally;
    private boolean mcc$local_collidedHorizontally;
    @Deprecated
    public boolean collidedVertically;
    private boolean mcc$local_collidedVertically;
    @Deprecated
    public boolean collided;
    @Deprecated
    public boolean velocityChanged;
    private boolean mcc$local_velocityChanged;
    @Deprecated
    public boolean isAirBorne;
    private boolean mcc$local_isAirBorne;
    @Deprecated
    public int timeUntilPortal;
    private int mcc$local_timeUntilPortal;
    /** Phantom ({@link #mcc$set$updateBlocked}): Forge's switch that keeps the entity from updating; its age and a ride go on. */
    @Deprecated
    public boolean updateBlocked;
    private boolean mcc$local_updateBlocked;

    public static boolean mcc$get$updateBlocked(Entity e) {
        return e.mcc$local_updateBlocked;
    }

    public static void mcc$set$updateBlocked(Entity e, boolean blocked) {
        e.mcc$local_updateBlocked = blocked;
        if (blocked && !e.mcc$hosted()) org.kylebeep.legacyconnector.v1_12_2.entity.BlockedUpdates1122.listen(net.neoforged.neoforge.common.NeoForge.EVENT_BUS);
    }
    @Deprecated
    public int fire;
    private int mcc$local_fire;
    @Deprecated
    public boolean inPortal;
    private boolean mcc$local_inPortal;
    @Deprecated
    public int portalCounter;
    private int mcc$local_portalCounter;
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos lastPortalPos;
    private legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos mcc$local_lastPortalPos;
    @Deprecated
    public int rideCooldown;
    private int mcc$local_rideCooldown;
    @Deprecated
    public double[] pistonDeltas;
    private final double[] mcc$local_pistonDeltas = new double[3];
    @Deprecated
    public long pistonDeltasGameTime;
    private long mcc$local_pistonDeltasGameTime;
    @Deprecated
    public boolean glowing;
    private boolean mcc$local_glowing;
    @Deprecated
    public float distanceWalkedOnStepModified;
    /** Phantom field: 1.12's walked distance of the next step sound, the modern {@code nextStep} (private there; mods use reflection or accessor mixins). */
    @Deprecated
    public int nextStepDistance;
    private int mcc$local_nextStepDistance = 1;
    @Deprecated
    public boolean inWater;
    private boolean mcc$local_inWater;
    @Deprecated
    public boolean isImmuneToFire;
    private boolean mcc$local_isImmuneToFire;
    @Deprecated
    public float distanceWalkedModified;
    private float mcc$local_distanceWalkedModified;
    @Deprecated
    public float prevDistanceWalkedModified;
    private float mcc$local_prevDistanceWalkedModified;
    @Deprecated
    public java.util.UUID entityUniqueID;
    /** Only of an entity without a modern one, made when it is first asked for (a random UUID comes from the slow source every thread shares). */
    private java.util.UUID mcc$local_entityUniqueID;

    /** Phantom field: {@link #mcc$get$invulnerable}. */
    @Deprecated
    public boolean invulnerable;
    private boolean mcc$local_invulnerable;
    /** Phantom field: {@link #mcc$get$cachedUniqueIdString}. */
    @Deprecated
    protected String cachedUniqueIdString;

    /** Every entity's own random, as in 1.12 (mods roll it for particles and drops). */
    protected java.util.Random rand = new java.util.Random();
    /** Whether the renderer skips the view-frustum check (big entities). */
    public boolean ignoreFrustumCheck;
    /** True until the first tick ran. */
    protected boolean firstUpdate = true;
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
    /** Spawns even outside the players' loaded area. */
    public boolean forceSpawn;
    public float entityCollisionReduction;
    /** Phantom field: whether a web slows the next move, the modern entity's {@code stuckSpeedMultiplier} (mods clear it to walk through webs). */
    @Deprecated
    protected boolean isInWeb;
    private boolean mcc$local_isInWeb;
    private static final net.minecraft.world.phys.Vec3 MCC_WEB = new net.minecraft.world.phys.Vec3(0.25D, 0.05D, 0.25D);

    public static boolean mcc$get$isInWeb(Entity e) {
        return e.mcc$entity != null ? org.kylebeep.legacyconnector.v1_7_10.entity.ModernAccess.stuck(e.mcc$entity) : e.mcc$local_isInWeb;
    }

    public static void mcc$set$isInWeb(Entity e, boolean v) {
        e.mcc$local_isInWeb = v;
        if (e.mcc$entity != null) org.kylebeep.legacyconnector.v1_7_10.entity.ModernAccess.setStuck(e.mcc$entity, v ? MCC_WEB : net.minecraft.world.phys.Vec3.ZERO);
    }

    public boolean addedToChunk;
    @Deprecated
    public int chunkCoordX;
    @Deprecated
    public int chunkCoordY;
    @Deprecated
    public int chunkCoordZ;
    private int mcc$local_chunkCoordX, mcc$local_chunkCoordY, mcc$local_chunkCoordZ;
    /** Phantom: where the server last said the entity is, in 4096ths of a block ({@link #mcc$get$serverPosX} and the two others). */
    @Deprecated
    public long serverPosX;
    @Deprecated
    public long serverPosY;
    @Deprecated
    public long serverPosZ;
    /** Forge: while set, dropped items are collected in {@link #capturedDrops} instead of being spawned. */
    public boolean captureDrops;
    public java.util.ArrayList<legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem> capturedDrops = new java.util.ArrayList<>();

    /** The modern entity this one stands for. */
    public net.minecraft.world.entity.Entity mcc$entity;
    /** The 1.8.9 {@code dataWatcher}, made when first read ({@code Redirects189.dataWatcher}); held here, as it refers to its entity. */
    public volatile DataWatcher mcc$dataWatcher;
    /** This constructor is a view of an entity that already owns its native attributes and state. */
    private boolean mcc$existingNativeView;
    protected final boolean mcc$existingNativeView(){return mcc$existingNativeView;}
    /**
     * The level accessor to answer {@code world} with instead of the entity's own level: spawn checks during chunk generation run
     * against the generation region (asking the real level for a chunk under generation deadlocks).
     */
    public net.minecraft.world.level.LevelAccessor mcc$worldOverride;
    /**
     * The generation region a generator made this entity in. Held weakly: the entity is remembered until its chunk joins the level (or kept by its mod), the
     * region only lives for one generation step and holds every chunk around it.
     */
    private org.kylebeep.legacyconnector.core.worldgen.RegionRef mcc$madeIn;

    /** The generation region to read blocks through ({@link #mcc$worldOverride}, the one this thread generates in the entity's level, or the one the entity was made in while it exists); null: its own level. */
    public final net.minecraft.world.level.LevelAccessor mcc$region() {
        if (mcc$worldOverride != null) return mcc$worldOverride;
        // the step that runs now comes first: a mob a mod's spawner keeps and asks again was made in an earlier one, whose region is there only until it is collected
        if (!World.mcc$notGenerating()) {
            var running = World.mcc$regionIn(mcc$entity != null ? mcc$entity.level() : mcc$local_world == null ? null : mcc$local_world.mcc$levelObject());
            if (running != null) return running;
        }
        var in = mcc$madeIn == null ? null : mcc$madeIn.get();
        return in instanceof net.minecraft.world.level.Level ? null : in;
    }

    /** This very object, not a saved copy, goes on in the level: that is its world from now on. */
    public final void mcc$leavesRegion() {
        mcc$madeIn = null;
    }

    private static final java.util.concurrent.atomic.AtomicInteger MCC_INIT_FAILS = new java.util.concurrent.atomic.AtomicInteger();

    protected legacyconnector.v1_12_2.net.minecraft.network.datasync.EntityDataManager dataManager;

    public Entity(World world) {
        this.mcc$local_world = world;
        org.kylebeep.legacyconnector.core.StoppedServerViews.keep(this);
        // made by a world generator (1.12's world-gen mob spawning): blocks are read through the generation region, never the level,
        // which would wait for the chunk being generated
        if (world != null && world.mcc$access() != null && !(world.mcc$access() instanceof net.minecraft.world.level.Level)) {
            this.mcc$madeIn = new org.kylebeep.legacyconnector.core.worldgen.RegionRef(world.mcc$access());
        }
        this.dataManager = new legacyconnector.v1_12_2.net.minecraft.network.datasync.EntityDataManager(this);
        // a view of an existing modern entity (the bridge constructing a vanilla class through its World constructor)
        var viewed = EntityBridge1122.takeViewBinding();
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
        // a host constructing this legacy entity, or a new host for an entity a mod constructs itself
        var host = org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.takeBinding();
        // an exact vanilla class (new EntityItem(world, ...)) is a view of a real modern entity
        net.minecraft.world.entity.Entity vanilla = host == null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaEntities1122.create(this, world) : null;
        if (vanilla != null) {
            EntityBridge1122.bind(this, vanilla);
            org.kylebeep.legacyconnector.core.EntityKinds.made(vanilla);
        }
        else if (host == null && world != null && !mcc$isView()) host = org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.adopt(this, world);
        if (host != null) {
            this.mcc$entity = host.mcc$self();
            this.mcc$hostedFlag = true;
        }
        try {
            entityInit();
        } catch (RuntimeException | LinkageError e) {
            // a mod's data registration reaching an API the layer lacks must not stop the entity from being made
            mcc$halfMade = true;
            if (MCC_INIT_FAILS.incrementAndGet() <= 5) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Entity").warn("entityInit of {} failed", getClass().getName(), e);
        }
        mcc$fireConstructing();
    }

    /** {@code entityInit} threw: some of the mod's data has no place to be read into ({@link org.kylebeep.legacyconnector.core.UnreadEntityNbt}). */
    public boolean mcc$halfMade;

    /** View constructor: the legacy face of an existing modern entity. */
    protected Entity(net.minecraft.world.entity.Entity modern) {
        var viewed = EntityBridge1122.takeViewBinding();
        this.mcc$entity = modern != null ? modern : viewed;
        this.mcc$existingNativeView = this.mcc$entity != null;
        this.dataManager = new legacyconnector.v1_12_2.net.minecraft.network.datasync.EntityDataManager(this);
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
        World in = org.kylebeep.legacyconnector.core.StoppedServerViews.lastView(() -> org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(mcc$entity.level()));
        int age = mcc$get$ticksExisted(this);
        boolean dead = mcc$get$isDead(this), ground = mcc$get$onGround(this);
        double[] places = {mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this), mcc$get$prevPosX(this), mcc$get$prevPosY(this), mcc$get$prevPosZ(this), mcc$get$lastTickPosX(this), mcc$get$lastTickPosY(this), mcc$get$lastTickPosZ(this), mcc$get$motionX(this), mcc$get$motionY(this), mcc$get$motionZ(this)};
        float[] shape = {mcc$get$rotationYaw(this), mcc$get$rotationPitch(this), mcc$get$prevRotationYaw(this), mcc$get$prevRotationPitch(this), mcc$get$width(this), mcc$get$height(this)};
        mcc$entity = null;
        mcc$worldOverride = null;
        mcc$madeIn = null;
        mcc$local_world = in;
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

    /** Views of vanilla classes made through their World constructor bind to a vanilla entity, never to a host. */
    protected boolean mcc$isView() {
        return false;
    }

    private boolean mcc$constructingFired;

    /** Forge's EntityConstructing, then AttachCapabilitiesEvent (fired at the end of the base constructor). */
    public final void mcc$fireConstructing() {
        // once per entity: a hosted entity's constructor fires it, and the bridge's wrap of the same entity fired it again (handlers registering
        // data keys then failed with "Duplicate id value")
        if (mcc$constructingFired) return;
        mcc$constructingFired = true;
        if (getDataManager() != null) getDataManager().mcc$ownDone();
        try {
            legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                    new legacyconnector.v1_12_2.net.minecraftforge.event.entity.EntityEvent.EntityConstructing(this));
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Entities").warn("EntityConstructing handler failed for {}: {}", getClass().getName(), e.toString());
        }
        mcc$initExtended();
        mcc$attachCapabilities();
    }

    /** Forge 1.8: the properties registered during EntityConstructing are told their entity once, after all of them are registered. */
    private void mcc$initExtended() {
        if (mcc$extended == null) return;
        for (var e : new java.util.ArrayList<>(mcc$extended.entrySet())) {
            try {
                e.getValue().init(this, mcc$get$world(this));
            } catch (RuntimeException | LinkageError x) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Entities").warn("Extended properties {} failed to initialize: {}", e.getKey(), x.toString());
            }
        }
    }

    // ------------------------------------------------------------------ phantom field accessors

    public static World mcc$get$world(Entity e) {
        var override = e.mcc$region();
        if (override != null) return org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(override);
        var m = e.mcc$entity;
        if (e.mcc$ownPlace != null && e.mcc$local_world != null && e.mcc$local_world.mcc$ownWorld()) return e.mcc$local_world;
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(m.level()) : e.mcc$local_world;
    }

    /** Its chunk and the 16 blocks of height it is listed in while it is in a world a mod made itself (no level holds it there), else null. */
    private int[] mcc$ownPlace;

    public final void mcc$ownPlace(int[] place) {
        mcc$ownPlace = place;
    }

    /**
     * An entity made in a world of a mod's own has nothing of the game behind it; spawned into a level it gets its host, and keeps its place, speed and
     * number; a living one its health, gear, effects and attributes too.
     */
    public final void mcc$hostIn(World world) {
        if (mcc$entity != null || mcc$isView() || this instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer) return;
        var id = mcc$get$entityUniqueID(this); // before the host is there: from then on its own number is the answer
        var host = org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.adopt(this, world);
        if (host == null) return;
        var modern = host.mcc$self();
        int age = mcc$local_ticksExisted;
        boolean ground = mcc$local_onGround;
        float fallen = mcc$local_fallDistance, width = mcc$local_width, height = mcc$local_height;
        modern.setUUID(id);
        modern.moveTo(mcc$local_posX, mcc$local_posY, mcc$local_posZ, mcc$local_rotationYaw, mcc$local_rotationPitch);
        modern.setDeltaMovement(mcc$local_motionX, mcc$local_motionY, mcc$local_motionZ);
        mcc$entity = modern;
        mcc$hostedFlag = true;
        setSize(width, height);
        modern.tickCount = age;
        modern.setOnGround(ground);
        modern.fallDistance = fallen;
        if (mcc$local_air != 300) setAir(mcc$local_air);
        if (mcc$local_fire != 0) modern.setRemainingFireTicks(mcc$local_fire);
        if (mcc$local_timeUntilPortal != 0) modern.setPortalCooldown(mcc$local_timeUntilPortal);
        if (mcc$local_hurtResistantTime != 0) modern.invulnerableTime = mcc$local_hurtResistantTime;
        if (mcc$local_noClip) modern.noPhysics = true;
        if (mcc$local_invulnerable) modern.setInvulnerable(true);
        if (mcc$local_glowing) modern.setGlowingTag(true);
        if (mcc$local_silent) modern.setSilent(true);
        if (mcc$local_noGravity) modern.setNoGravity(true);
        if (!mcc$local_name.isEmpty()) modern.setCustomName(net.minecraft.network.chat.Component.literal(mcc$local_name));
        if (mcc$local_nameShown) modern.setCustomNameVisible(true);
        if (mcc$local_tags != null) for (String tag : mcc$local_tags) modern.addTag(tag);
        mcc$carried();
    }

    /** The game's entity has come, with what every entity has: a class that kept more itself until now hands it over. */
    protected void mcc$carried() {}

    /** What one without an entity of the game was told. */
    private String mcc$local_name = "";
    private boolean mcc$local_nameShown, mcc$local_silent, mcc$local_noGravity;

    public static void mcc$set$world(Entity e, World v) {
        e.mcc$local_world = v;
        e.mcc$moveToWorld(v);
    }

    public static double mcc$get$posX(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.getX() : e.mcc$local_posX;
    }

    public static void mcc$set$posX(Entity e, double v) {
        if (mcc$ignoreFieldMoves.get() == e) return;
        var m = e.mcc$entity;
        if (m != null) m.setPos(v, m.getY(), m.getZ());
        else e.mcc$local_posX = v;
    }

    /**
     * The entity whose plain position-field writes are dropped on this thread. 1.12 recomputed posX/posY/posZ from the bounding box in every
     * move(), so a mod's {@code player.posY += x} in an armor or item tick (Erebus' Water Striders) never moved anyone; here the field is
     * the real position. Only the bridge that calls such ticks sets this; setPosition and the motion fields are unaffected.
     */
    public static final ThreadLocal<Entity> mcc$ignoreFieldMoves = new ThreadLocal<>();

    public static double mcc$get$posY(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.getY() : e.mcc$local_posY;
    }

    public static void mcc$set$posY(Entity e, double v) {
        if (mcc$ignoreFieldMoves.get() == e) return;
        var m = e.mcc$entity;
        if (m != null) m.setPos(m.getX(), v, m.getZ());
        else e.mcc$local_posY = v;
    }

    public static double mcc$get$posZ(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.getZ() : e.mcc$local_posZ;
    }

    public static void mcc$set$posZ(Entity e, double v) {
        if (mcc$ignoreFieldMoves.get() == e) return;
        var m = e.mcc$entity;
        if (m != null) m.setPos(m.getX(), m.getY(), v);
        else e.mcc$local_posZ = v;
    }

    /*
     * 1.12 set prevPos inside the base onEntityUpdate, so an override that reads it before calling super saw the position of the
     * previous tick's update (0 on an entity's first tick after setPosition). The modern level sets xo = x before every tick, so a
     * hosted entity remembers the 1.12 value here and answers it until the base update runs (projectiles that remove themselves
     * when |pos - prevPos| is tiny would otherwise die on their first tick).
     */
    private double mcc$tickPrevX, mcc$tickPrevY, mcc$tickPrevZ;
    private boolean mcc$beforeBase;
    /** Whether mcc$tickPrev* hold a position yet (a view of a modern entity starts without one). */
    private boolean mcc$tickPrevKnown;

    /**
     * Around LivingUpdateEvent of a view of a modern entity (the player, vanilla mobs). 1.12 posted it first thing in
     * EntityLivingBase.onUpdate, before onEntityUpdate set prevPos, so handlers saw the previous tick's start position: speed abilities
     * measure |pos - prevPos| there. The modern level sets xo = x before EntityTickEvent.Pre, which made every such distance 0.
     */
    public final void mcc$beginEventTick() {
        var m = mcc$entity;
        if (m == null) return;
        if (!mcc$tickPrevKnown) {
            if (mcc$hosted()) return; // its first tick: the host decides
            mcc$rememberPrev(m.xo, m.yo, m.zo);
        }
        mcc$beforeBase = true;
    }

    /** After LivingUpdateEvent: prevPos reads the modern xo again (1.12's onEntityUpdate had set it by then). */
    public final void mcc$endEventTick() {
        mcc$beforeBase = false;
    }

    /** The host calls this before the legacy onUpdate: prevPos reads the remembered 1.12 value until the base update runs. */
    public final void mcc$beginTick() {
        var m = mcc$entity;
        if (!mcc$tickPrevKnown && m != null && m.level().isClientSide()) mcc$rememberPrev(m.xo, m.yo, m.zo); // the spawn packet set prevPos too
        mcc$beforeBase = true;
    }

    /** The host calls this after the legacy onUpdate: the start position of this tick is the next tick's 1.12 prevPos. */
    public final void mcc$endTick() {
        mcc$beforeBase = false;
        var m = mcc$entity;
        if (m != null) {
            mcc$tickPrevX = m.xo;
            mcc$tickPrevY = m.yo;
            mcc$tickPrevZ = m.zo;
            mcc$tickPrevKnown = true;
        }
    }

    private void mcc$rememberPrev(double x, double y, double z) {
        mcc$tickPrevX = x;
        mcc$tickPrevY = y;
        mcc$tickPrevZ = z;
        mcc$tickPrevKnown = true;
    }

    public static double mcc$get$prevPosX(Entity e) {
        var m = e.mcc$entity;
        return m != null ? (e.mcc$beforeBase ? e.mcc$tickPrevX : m.xo) : e.mcc$local_prevPosX;
    }

    public static void mcc$set$prevPosX(Entity e, double v) {
        var m = e.mcc$entity;
        if (m != null) {
            m.xo = v;
            e.mcc$tickPrevX = v;
        } else e.mcc$local_prevPosX = v;
    }

    public static double mcc$get$prevPosY(Entity e) {
        var m = e.mcc$entity;
        return m != null ? (e.mcc$beforeBase ? e.mcc$tickPrevY : m.yo) : e.mcc$local_prevPosY;
    }

    public static void mcc$set$prevPosY(Entity e, double v) {
        var m = e.mcc$entity;
        if (m != null) {
            m.yo = v;
            e.mcc$tickPrevY = v;
        } else e.mcc$local_prevPosY = v;
    }

    public static double mcc$get$prevPosZ(Entity e) {
        var m = e.mcc$entity;
        return m != null ? (e.mcc$beforeBase ? e.mcc$tickPrevZ : m.zo) : e.mcc$local_prevPosZ;
    }

    public static void mcc$set$prevPosZ(Entity e, double v) {
        var m = e.mcc$entity;
        if (m != null) {
            m.zo = v;
            e.mcc$tickPrevZ = v;
        } else e.mcc$local_prevPosZ = v;
    }

    public static double mcc$get$lastTickPosX(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.xOld : e.mcc$local_lastTickPosX;
    }

    public static void mcc$set$lastTickPosX(Entity e, double v) {
        var m = e.mcc$entity;
        if (m != null) m.xOld = v;
        else e.mcc$local_lastTickPosX = v;
    }

    public static double mcc$get$lastTickPosY(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.yOld : e.mcc$local_lastTickPosY;
    }

    public static void mcc$set$lastTickPosY(Entity e, double v) {
        var m = e.mcc$entity;
        if (m != null) m.yOld = v;
        else e.mcc$local_lastTickPosY = v;
    }

    public static double mcc$get$lastTickPosZ(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.zOld : e.mcc$local_lastTickPosZ;
    }

    public static void mcc$set$lastTickPosZ(Entity e, double v) {
        var m = e.mcc$entity;
        if (m != null) m.zOld = v;
        else e.mcc$local_lastTickPosZ = v;
    }

    public static double mcc$get$motionX(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.getDeltaMovement().x : e.mcc$local_motionX;
    }

    public static void mcc$set$motionX(Entity e, double v) {
        var m = e.mcc$entity;
        if (m != null) {
            if (!Double.isFinite(v)) return; // a mod divided 0 by 0: the game would move the entity to nowhere
            var d = m.getDeltaMovement();
            m.setDeltaMovement(v, d.y, d.z);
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
            var d = m.getDeltaMovement();
            m.setDeltaMovement(d.x, v, d.z);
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
            var d = m.getDeltaMovement();
            m.setDeltaMovement(d.x, d.y, v);
        } else {
            e.mcc$local_motionZ = v;
        }
    }

    public static float mcc$get$rotationYaw(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.getYRot() : e.mcc$local_rotationYaw;
    }

    public static void mcc$set$rotationYaw(Entity e, float v) {
        var m = e.mcc$entity;
        if (m != null) m.setYRot(v);
        else e.mcc$local_rotationYaw = v;
    }

    public static float mcc$get$rotationPitch(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.getXRot() : e.mcc$local_rotationPitch;
    }

    public static void mcc$set$rotationPitch(Entity e, float v) {
        var m = e.mcc$entity;
        if (m != null) m.setXRot(v);
        else e.mcc$local_rotationPitch = v;
    }

    public static float mcc$get$prevRotationYaw(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.yRotO : e.mcc$local_prevRotationYaw;
    }

    public static void mcc$set$prevRotationYaw(Entity e, float v) {
        var m = e.mcc$entity;
        if (m != null) m.yRotO = v;
        else e.mcc$local_prevRotationYaw = v;
    }

    public static float mcc$get$prevRotationPitch(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.xRotO : e.mcc$local_prevRotationPitch;
    }

    public static void mcc$set$prevRotationPitch(Entity e, float v) {
        var m = e.mcc$entity;
        if (m != null) m.xRotO = v;
        else e.mcc$local_prevRotationPitch = v;
    }

    /**
     * 1.12 updates this field during the world's entity tick, when it moves the entity between chunk sections. Modern levels
     * track entities separately, so a native-backed view answers from level membership and a non-loading chunk-presence check.
     * This reflects movement immediately rather than waiting for the old tick's section update.
     */
    public static boolean mcc$get$addedToChunk(Entity e) {
        var nativeEntity = e.mcc$entity;
        if (nativeEntity == null || e.mcc$ownPlace != null) return e.addedToChunk;
        var pos = nativeEntity.chunkPosition();
        return nativeEntity.isAddedToLevel() && !nativeEntity.isRemoved()
                && nativeEntity.level().getChunkSource().hasChunk(pos.x, pos.z);
    }

    /** Detached legacy entities keep their directly assigned field until a native entity owns their lifecycle. */
    public static void mcc$set$addedToChunk(Entity e, boolean value) {
        e.addedToChunk = value;
    }

    public static boolean mcc$get$onGround(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.onGround() : e.mcc$local_onGround;
    }

    public static void mcc$set$onGround(Entity e, boolean v) {
        var m = e.mcc$entity;
        if (m != null) m.setOnGround(v);
        else e.mcc$local_onGround = v;
    }

    /** Removed from the world (or, for players, dead: 1.12 set it when a player died). */
    public static boolean mcc$get$isDead(Entity e) {
        var m = e.mcc$entity;
        if (m == null) return e.mcc$local_isDead;
        // setDead() defers the modern discard to the end of the tick, but a mod reads isDead right after it (NTM's MIRV checks it before
        // killMissile(); the explosion hurts the MIRV again and it recursed until the stack overflowed)
        return e.mcc$local_isDead && !mcc$inGame(m) || m.isRemoved() || m instanceof net.minecraft.world.entity.player.Player p && p.isDeadOrDying();
    }

    /** A player someone plays: only the game ends it. A mod's own (a machine's, a target of its making) is dead when the mod said so. */
    protected static boolean mcc$inGame(net.minecraft.world.entity.Entity m) {
        return m instanceof net.minecraft.world.entity.player.Player && !(m instanceof net.neoforged.neoforge.common.util.FakePlayer);
    }

    public static void mcc$set$isDead(Entity e, boolean v) {
        // never the virtual setDead(): a mod's setDead() override ends with `isDead = true` (vanilla's own body), which would recurse forever
        if (v) {
            e.mcc$markDead();
            return;
        }
        e.mcc$local_isDead = false;
        // an entity the mod kept after its removal and spawns again; a player's return is the game's own matter
        var m = e.mcc$entity;
        if (m != null && m.isRemoved() && !(m instanceof net.minecraft.world.entity.player.Player)) m.revive();
    }

    public static float mcc$get$width(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.getBbWidth() : e.mcc$local_width;
    }

    /** Writes resize the host (or a modern entity through NeoForge's EntityEvent.Size). */
    public static void mcc$set$width(Entity e, float v) {
        e.mcc$local_width = v;
        var host = e.mcc$host();
        if (host != null) host.mcc$setSize(v, mcc$get$height(e));
        else if (e.mcc$entity != null) org.kylebeep.legacyconnector.core.LegacyEntitySizes.setWidth(e.mcc$entity, v);
    }

    public static float mcc$get$height(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.getBbHeight() : e.mcc$local_height;
    }

    public static void mcc$set$height(Entity e, float v) {
        e.mcc$local_height = v;
        var host = e.mcc$host();
        if (host != null) host.mcc$setSize(mcc$get$width(e), v);
        else if (e.mcc$entity != null) org.kylebeep.legacyconnector.core.LegacyEntitySizes.setHeight(e.mcc$entity, v);
    }

    /** The chunk the entity stands in, from its position (1.12 updated these fields as the entity moved; mods read them, Erebus' spawner). */
    public static int mcc$get$chunkCoordX(Entity e) {
        if (e.mcc$ownPlace != null) return e.mcc$ownPlace[0];
        return net.minecraft.util.Mth.floor(mcc$get$posX(e)) >> 4;
    }

    public static void mcc$set$chunkCoordX(Entity e, int v) {
        e.mcc$local_chunkCoordX = v;
    }

    public static int mcc$get$chunkCoordY(Entity e) {
        if (e.mcc$ownPlace != null) return e.mcc$ownPlace[1];
        return net.minecraft.util.Mth.clamp(net.minecraft.util.Mth.floor(mcc$get$posY(e)) >> 4, 0, 15);
    }

    public static void mcc$set$chunkCoordY(Entity e, int v) {
        e.mcc$local_chunkCoordY = v;
    }

    public static int mcc$get$chunkCoordZ(Entity e) {
        if (e.mcc$ownPlace != null) return e.mcc$ownPlace[2];
        return net.minecraft.util.Mth.floor(mcc$get$posZ(e)) >> 4;
    }

    public static void mcc$set$chunkCoordZ(Entity e, int v) {
        e.mcc$local_chunkCoordZ = v;
    }

    public static int mcc$get$ticksExisted(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.tickCount : e.mcc$local_ticksExisted;
    }

    public static void mcc$set$ticksExisted(Entity e, int v) {
        var m = e.mcc$entity;
        if (m != null) m.tickCount = v;
        else e.mcc$local_ticksExisted = v;
    }

    /** invulnerable: the modern entity's invulnerable flag (the {@code Invulnerable} tag). */
    public static boolean mcc$get$invulnerable(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.isInvulnerable() : e.mcc$local_invulnerable;
    }

    public static void mcc$set$invulnerable(Entity e, boolean v) {
        var m = e.mcc$entity;
        if (m != null) m.setInvulnerable(v);
        else e.mcc$local_invulnerable = v;
    }

    /** cachedUniqueIdString: the entity's id as text (kept by the modern entity; writes are ignored, as the id is the entity's own). */
    public static String mcc$get$cachedUniqueIdString(Entity e) {
        return e.mcc$base$getCachedUniqueIdString();
    }

    public static void mcc$set$cachedUniqueIdString(Entity e, String v) {
        // derived from the id
    }

    public static float mcc$get$fallDistance(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.fallDistance : e.mcc$local_fallDistance;
    }

    public static void mcc$set$fallDistance(Entity e, float v) {
        var m = e.mcc$entity;
        if (m != null) m.fallDistance = v;
        else e.mcc$local_fallDistance = v;
    }

    public static int mcc$get$dimension(Entity e) {
        var m = e.mcc$entity;
        return m != null ? org.kylebeep.legacyconnector.core.WrittenDimension.read(e.mcc$writtenDimension, m, EntityBridge1122.dimensionId(m.level())) : e.mcc$local_dimension;
    }

    public static void mcc$set$dimension(Entity e, int v) {
        e.mcc$local_dimension = v;
        if (e.mcc$entity != null) e.mcc$writtenDimension = org.kylebeep.legacyconnector.core.WrittenDimension.of(e.mcc$entity, v);
    }

    public static int mcc$get$hurtResistantTime(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.invulnerableTime : e.mcc$local_hurtResistantTime;
    }

    public static void mcc$set$hurtResistantTime(Entity e, int v) {
        var m = e.mcc$entity;
        if (m != null) m.invulnerableTime = v;
        else e.mcc$local_hurtResistantTime = v;
    }

    public static boolean mcc$get$noClip(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.noPhysics : e.mcc$local_noClip;
    }

    public static void mcc$set$noClip(Entity e, boolean v) {
        var m = e.mcc$entity;
        if (m != null) m.noPhysics = v;
        else e.mcc$local_noClip = v;
    }

    public static float mcc$get$stepHeight(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.maxUpStep() : e.mcc$local_stepHeight;
    }

    /** The modern step height is an attribute of living entities: a mod's value becomes its base. */
    public static void mcc$set$stepHeight(Entity e, float v) {
        e.mcc$local_stepHeight = v;
        if (e.mcc$entity instanceof net.minecraft.world.entity.LivingEntity l) {
            var a = l.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.STEP_HEIGHT);
            if (a != null) org.kylebeep.legacyconnector.core.ModBaseValues.set(a, v);
        } else if (e.mcc$entity != null) {
            org.kylebeep.legacyconnector.core.LegacyStepHeight.set(e.mcc$entity, v);
        }
    }

    public static boolean mcc$get$collidedHorizontally(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.horizontalCollision : e.mcc$local_collidedHorizontally;
    }

    public static void mcc$set$collidedHorizontally(Entity e, boolean v) {
        var m = e.mcc$entity;
        if (m != null) m.horizontalCollision = v;
        else e.mcc$local_collidedHorizontally = v;
    }

    public static boolean mcc$get$collidedVertically(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.verticalCollision : e.mcc$local_collidedVertically;
    }

    public static void mcc$set$collidedVertically(Entity e, boolean v) {
        var m = e.mcc$entity;
        if (m != null) m.verticalCollision = v;
        else e.mcc$local_collidedVertically = v;
    }

    public static boolean mcc$get$collided(Entity e) {
        return mcc$get$collidedHorizontally(e) || mcc$get$collidedVertically(e);
    }

    /** 1.12 recomputed the flag on every move from the two collision flags; a write lasts until the next move, as there. */
    public static void mcc$set$collided(Entity e, boolean v) {
        var m = e.mcc$entity;
        if (m == null) return;
        if (!v) {
            m.horizontalCollision = false;
            m.verticalCollision = false;
        } else if (!m.horizontalCollision && !m.verticalCollision) {
            m.horizontalCollision = true;
        }
    }

    /** Set after changing a player's motion so the server sends it (the modern hurtMarked). */
    public static boolean mcc$get$velocityChanged(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.hurtMarked : e.mcc$local_velocityChanged;
    }

    public static void mcc$set$velocityChanged(Entity e, boolean v) {
        var m = e.mcc$entity;
        if (m != null) m.hurtMarked = v;
        else e.mcc$local_velocityChanged = v;
    }

    public static boolean mcc$get$isAirBorne(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.hasImpulse : e.mcc$local_isAirBorne;
    }

    public static void mcc$set$isAirBorne(Entity e, boolean v) {
        var m = e.mcc$entity;
        if (m != null) m.hasImpulse = v;
        else e.mcc$local_isAirBorne = v;
    }

    public static int mcc$get$fire(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.getRemainingFireTicks() : e.mcc$local_fire;
    }

    public static void mcc$set$fire(Entity e, int v) {
        var m = e.mcc$entity;
        if (m != null) m.setRemainingFireTicks(v);
        else e.mcc$local_fire = v;
    }

    /**
     * 1.8: how many ticks an entity resists fire. While it does not burn, {@code fire} is minus this number and counts up in the fire. The modern game asks
     * the entity ({@code getFireImmuneTicks}); the number a mod sets is put into the counter at once and answered from then on.
     */
    @Deprecated
    public int fireResistance;
    private int mcc$fireResistance = -1;

    public static int mcc$get$fireResistance(Entity e) {
        if (e.mcc$fireResistance >= 0) return e.mcc$fireResistance;
        return e instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer ? 20 : 1;
    }

    public static void mcc$set$fireResistance(Entity e, int v) {
        e.mcc$fireResistance = v;
        if (mcc$get$fire(e) <= 0) mcc$set$fire(e, -v);
    }

    /** inPortal / portalCounter / lastPortalPos: the modern portal process (entered this tick, ticks inside, entry block). */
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

    public static int mcc$get$portalCounter(Entity e) {
        var m = e.mcc$entity;
        if (m == null) return e.mcc$local_portalCounter;
        return m.portalProcess != null ? m.portalProcess.getPortalTime() : 0;
    }

    public static void mcc$set$portalCounter(Entity e, int v) {
        if (e.mcc$entity == null) e.mcc$local_portalCounter = v;
    }

    public static legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos mcc$get$lastPortalPos(Entity e) {
        var m = e.mcc$entity;
        if (m == null || m.portalProcess == null) return e.mcc$local_lastPortalPos;
        return legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(m.portalProcess.getEntryPosition());
    }

    public static void mcc$set$lastPortalPos(Entity e, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos v) {
        var m = e.mcc$entity;
        if (m != null && m.portalProcess != null && v != null) m.portalProcess.updateEntryPosition(v.mcc$modern());
        else e.mcc$local_lastPortalPos = v;
    }

    public static int mcc$get$rideCooldown(Entity e) {
        var m = e.mcc$entity;
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.boardingCooldown(m) : e.mcc$local_rideCooldown;
    }

    public static void mcc$set$rideCooldown(Entity e, int v) {
        var m = e.mcc$entity;
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.setBoardingCooldown(m, v);
        else e.mcc$local_rideCooldown = v;
    }

    public static double[] mcc$get$pistonDeltas(Entity e) {
        var m = e.mcc$entity;
        double[] live = m == null ? null : org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.pistonDeltas(m);
        return live != null ? live : e.mcc$local_pistonDeltas;
    }

    public static void mcc$set$pistonDeltas(Entity e, double[] v) {
        double[] target = mcc$get$pistonDeltas(e);
        if (v != null && target != v) System.arraycopy(v, 0, target, 0, Math.min(v.length, target.length));
    }

    public static long mcc$get$pistonDeltasGameTime(Entity e) {
        var m = e.mcc$entity;
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.pistonDeltasGameTime(m) : e.mcc$local_pistonDeltasGameTime;
    }

    public static void mcc$set$pistonDeltasGameTime(Entity e, long v) {
        var m = e.mcc$entity;
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.setPistonDeltasGameTime(m, v);
        else e.mcc$local_pistonDeltasGameTime = v;
    }

    public static boolean mcc$get$glowing(Entity e) {
        var m = e.mcc$entity;
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.glowing(m) : e.mcc$local_glowing;
    }

    public static void mcc$set$glowing(Entity e, boolean v) {
        var m = e.mcc$entity;
        if (m != null) m.setGlowingTag(v);
        else e.mcc$local_glowing = v;
    }

    public static int mcc$get$timeUntilPortal(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.getPortalCooldown() : e.mcc$local_timeUntilPortal;
    }

    public static void mcc$set$timeUntilPortal(Entity e, int v) {
        var m = e.mcc$entity;
        if (m != null) m.setPortalCooldown(v);
        else e.mcc$local_timeUntilPortal = v;
    }

    public static boolean mcc$get$inWater(Entity e) {
        if (e.mcc$waterCall != null) return e.mcc$waterCall.inWater;
        var m = e.mcc$entity;
        // a mod's own water fluid counts, as 1.12 went by the material (see FluidBridge1122.takeOut)
        return m != null ? m.isInWater() : e.mcc$local_inWater;
    }

    public static void mcc$set$inWater(Entity e, boolean v) {
        if (e.mcc$waterCall != null) e.mcc$waterCall.inWater = v;
        e.mcc$local_inWater = v;
    }

    public static boolean mcc$get$isImmuneToFire(Entity e) {
        var m = e.mcc$entity;
        if (e.mcc$local_isImmuneToFire) return true;
        return m != null && !e.mcc$hosted() && m.fireImmune();
    }

    /** Hosts answer fireImmune() from this flag. */
    public static void mcc$set$isImmuneToFire(Entity e, boolean v) {
        e.mcc$local_isImmuneToFire = v;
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

    public static java.util.UUID mcc$get$entityUniqueID(Entity e) {
        var m = e.mcc$entity;
        if (m != null) return m.getUUID();
        if (e.mcc$local_entityUniqueID == null) e.mcc$local_entityUniqueID = java.util.UUID.randomUUID();
        return e.mcc$local_entityUniqueID;
    }

    public static void mcc$set$entityUniqueID(Entity e, java.util.UUID v) {
        if (v == null) return;
        var m = e.mcc$entity;
        if (m != null && !m.isAddedToLevel()) m.setUUID(v);
        e.mcc$local_entityUniqueID = v;
    }

    // ------------------------------------------------------------------ shim helpers

    public double mcc$x() {
        return mcc$get$posX(this);
    }

    public double mcc$y() {
        return mcc$get$posY(this);
    }

    public double mcc$z() {
        return mcc$get$posZ(this);
    }

    public World mcc$world() {
        return mcc$get$world(this);
    }

    public net.minecraft.world.entity.Entity mcc$modern() {
        return mcc$entity;
    }

    /** Set when a host runs this object (known in the constructor already, before the host stored its legacy object). */
    private boolean mcc$hostedFlag;

    /** True when this legacy object is run by a host (rather than being a view of a vanilla entity). */
    public final boolean mcc$hosted() {
        return mcc$hostedFlag && mcc$entity instanceof org.kylebeep.legacyconnector.v1_12_2.entity.Host1122;
    }

    /** Marks a legacy object bound to a host later (spawnEntity adopting one constructed without a world). */
    public final void mcc$markHosted() {
        mcc$hostedFlag = true;
        mcc$hostBound();
    }

    /** This object, made without a world, got its host: what it kept itself until now can move there. */
    protected void mcc$hostBound() {}

    protected final org.kylebeep.legacyconnector.v1_12_2.entity.Host1122 mcc$host() {
        return mcc$hosted() ? (org.kylebeep.legacyconnector.v1_12_2.entity.Host1122) mcc$entity : null;
    }

    /** Whether the host should be immune to fire (set by the mod through isImmuneToFire, or isImmuneToFire() overridden). */
    public final boolean mcc$fireImmune() {
        return mcc$local_isImmuneToFire || org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.overrides(getClass(), "isImmuneToFire") && isImmuneToFire();
    }

    private net.minecraft.world.level.Level mcc$level() {
        if (mcc$entity != null) return mcc$entity.level();
        World w = mcc$local_world;
        return w == null ? null : w.mcc$level();
    }

    // ------------------------------------------------------------------ data, NBT, identity

    /** Registers the entity's data keys (vanilla's are not kept; mods register theirs here). */
    protected void entityInit() {
    }

    public legacyconnector.v1_12_2.net.minecraft.network.datasync.EntityDataManager getDataManager() {
        return dataManager;
    }

    /** Client: a data value arrived from the server. */
    public void notifyDataManagerChange(legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<?> key) {
    }

    /** 1.8's form of {@link #notifyDataManagerChange}, for the values a mod added to the entity's {@code dataWatcher}. */
    public void onDataWatcherUpdate(int id) {
    }

    protected void readEntityFromNBT(NBTTagCompound tag) {
    }

    protected void writeEntityToNBT(NBTTagCompound tag) {
    }

    /** The tag of the layer's own save or load of this entity in progress: the modern entity writes and reads what the game's classes did. */
    private net.minecraft.nbt.CompoundTag mcc$ownTag;

    /**
     * Whether {@code tag} is that one; any other is a mod's (or {@link #mcc$addOldKeys}'s, for a mod), which called this entity's {@code writeEntityToNBT} or {@code readEntityFromNBT} itself.
     * Something without an entity of the game (in a world a mod made itself) has nobody else to write its keys.
     */
    protected final boolean mcc$ownTag(NBTTagCompound tag) {
        return mcc$entity != null && mcc$ownTag != null && tag.mcc$modern() == mcc$ownTag;
    }

    /**
     * Whether the game's entity has what 1.12.2 wrote under {@code old}, for one that reads a whole tag: today's save says it under {@code now}. Where only
     * the old key is there (a save of 1.12.2 itself, or of one in a world a mod made) nobody else reads it.
     */
    protected final boolean mcc$hasRead(NBTTagCompound tag, String old, String now) {
        return mcc$ownTag(tag) && (!tag.hasKey(old) || tag.hasKey(now));
    }

    /** The modern entity's save, for a mod's tag: many keys kept 1.12.2's name and meaning. */
    protected final net.minecraft.nbt.CompoundTag mcc$saved() {
        var saved = new net.minecraft.nbt.CompoundTag();
        mcc$entity.saveWithoutId(saved);
        return saved;
    }

    /** Loads the modern entity from its own save with a change in it. */
    protected final void mcc$reload(java.util.function.Consumer<net.minecraft.nbt.CompoundTag> change) {
        var saved = mcc$saved();
        change.accept(saved);
        // a save names the shooter only: one the level does not hold (a machine's stand-in player) would be forgotten
        var shooter = mcc$entity instanceof net.minecraft.world.entity.projectile.Projectile p ? p.cachedOwner : null;
        mcc$entity.load(saved);
        if (shooter != null && mcc$entity instanceof net.minecraft.world.entity.projectile.Projectile p && p.cachedOwner == null
                && shooter.getUUID().equals(p.ownerUUID)) p.cachedOwner = shooter;
    }

    /** Copies keys the modern save has under the same name into a mod's tag. */
    protected final void mcc$writeKept(NBTTagCompound tag, String... keys) {
        var saved = mcc$saved();
        for (String key : keys) {
            var value = saved.get(key);
            if (value != null) tag.mcc$modern().put(key, value.copy());
        }
    }

    /** Reads them back; one the tag has not is read as absent, as the old game did. */
    protected final void mcc$readKept(NBTTagCompound tag, String... keys) {
        mcc$reload(saved -> {
            for (String key : keys) {
                var value = tag.mcc$modern().get(key);
                if (value == null) saved.remove(key);
                else saved.put(key, value.copy());
            }
        });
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

    private static final ThreadLocal<java.util.ArrayDeque<EntityNbtContext>> MCC_NBT_CONTEXT = new ThreadLocal<>();

    /** A nested legacy API call on this thread, not an ordinary modern entity save/load. */
    private static final class EntityNbtContext {
        final Entity owner;
        final NBTTagCompound readTag;
        final net.minecraft.nbt.CompoundTag nativeTag;
        final net.minecraft.nbt.Tag previousName;
        boolean writeCallback;
        EntityNbtContext(Entity owner, NBTTagCompound readTag, net.minecraft.nbt.CompoundTag nativeTag) {
            this.owner = owner;
            this.readTag = readTag;
            this.nativeTag = nativeTag;
            var oldName = readTag == null ? nativeTag.get("CustomName") : null;
            this.previousName = oldName == null ? null : oldName.copy();
        }
    }

    private EntityNbtContext mcc$nbtContext(boolean reading, NBTTagCompound tag) {
        var stack = MCC_NBT_CONTEXT.get();
        if (stack == null) return null;
        for (var context : stack) {
            if (context.owner == this) return (context.readTag != null) == reading && context.nativeTag == tag.mcc$modern() ? context : null;
        }
        return null;
    }

    private static java.util.ArrayDeque<EntityNbtContext> mcc$nbtStack() {
        var stack = MCC_NBT_CONTEXT.get();
        if (stack == null) {
            stack = new java.util.ArrayDeque<>();
            MCC_NBT_CONTEXT.set(stack);
        }
        return stack;
    }

    private static void mcc$popNbtContext(java.util.ArrayDeque<EntityNbtContext> stack) {
        stack.pop();
        if (stack.isEmpty()) MCC_NBT_CONTEXT.remove();
    }

    public final void mcc$readEntityFromNBT(NBTTagCompound tag) {
        if (mcc$entity != null) mcc$rememberPrev(mcc$entity.getX(), mcc$entity.getY(), mcc$entity.getZ()); // readFromNBT set prevPos too
        // The native host calls back synchronously during load; give the legacy entity the original tag.
        var context = mcc$nbtContext(true, tag);
        // The saved tag holds the name as a JSON text component; the mod reads it as the bare name.
        if (context == null) {
            var bare = org.kylebeep.legacyconnector.v1_12_2.entity.SavedName1122.bare(tag.mcc$modern(), mcc$registries());
            mcc$callRead(bare == tag.mcc$modern() ? tag : new NBTTagCompound(bare));
        } else {
            mcc$callRead(context.readTag);
        }
    }

    public final void mcc$writeEntityToNBT(NBTTagCompound tag) {
        var context = mcc$nbtContext(false, tag);
        if (context != null && !context.writeCallback) {
            context.writeCallback = true;
            mcc$writeLegacyName(tag, context);
        }
        String name = org.kylebeep.legacyconnector.core.SavedName.saved(tag.mcc$modern());
        mcc$callWrite(tag);
        // for the game's own save: a mod that wrote the bare name itself would make the game fail to read it
        if (context == null) org.kylebeep.legacyconnector.core.SavedName.written(tag.mcc$modern(), name, mcc$registries());
    }

    private net.minecraft.core.HolderLookup.Provider mcc$registries() {
        return mcc$entity == null || mcc$entity.level() == null ? net.minecraft.core.RegistryAccess.EMPTY : mcc$entity.registryAccess();
    }

    private void mcc$writeLegacyName(NBTTagCompound tag, EntityNbtContext context) {
        var name = mcc$entity.getCustomName();
        if (name == null) return;
        var plain = name.getString();
        if (!plain.isEmpty()) tag.setString("CustomName", plain);
        else if (context.previousName == null) tag.mcc$modern().remove("CustomName");
        else tag.mcc$modern().put("CustomName", context.previousName.copy());
    }

    /** The whole entity as NBT (the modern save of the entity, plus the legacy data of a view). */
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        // coremod hook site (no-op unless listed)
        org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.entityNbt(org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.ENTITY_WRITE, this, tag);
        org.kylebeep.legacyconnector.core.OldKeys.forget(tag.mcc$modern());
        if (mcc$entity != null) {
            var stack = mcc$nbtStack();
            var context = new EntityNbtContext(this, null, tag.mcc$modern());
            stack.push(context);
            try {
                mcc$entity.saveWithoutId(tag.mcc$modern());
            } finally {
                mcc$popNbtContext(stack);
            }
            // Hosted callbacks already received the 1.12 name before they wrote their own NBT.
            if (!context.writeCallback) mcc$writeLegacyName(tag, context);
        }
        if (mcc$entity == null) mcc$writeBase(tag);
        if (!mcc$hosted()) {
            mcc$saveExtended(tag);
            mcc$callWrite(tag);
            if (mcc$entity != null) mcc$addOldKeys(tag);
            mcc$writeCaps(tag);
        }
        return tag;
    }

    /**
     * For a mod that asks one of the game's own entities for its tag: the keys 1.12.2's classes wrote and the modern save does not have (a villager's
     * {@code ProfessionName}), beside those. What the modern save has under the same name stays: it is what the entity is loaded from again, and of the
     * others only what the mod changed ({@link #mcc$changed}).
     */
    private void mcc$addOldKeys(NBTTagCompound tag) {
        var old = new NBTTagCompound();
        try {
            writeEntityToNBT(old);
        } catch (RuntimeException | LinkageError e) {
            org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("1.12.2 keys of " + getClass().getSimpleName(), null, e); // the save itself is complete
        }
        old.setInteger("Dimension", mcc$get$dimension(this));
        old.setUniqueId("UUID", mcc$entity.getUUID());
        org.kylebeep.legacyconnector.core.OldKeys.add(tag.mcc$modern(), old.mcc$modern(), null);
    }

    /** A tag of {@link #mcc$addOldKeys} (or any other) for the modern game: an old key counts where the mod changed it, before the modern one of the same thing. */
    private static net.minecraft.nbt.CompoundTag mcc$changed(net.minecraft.nbt.CompoundTag tag) {
        var changed = org.kylebeep.legacyconnector.core.OldKeys.present(tag, name -> {
            var attribute = legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.IAttribute.mcc$modernByName(name);
            return attribute == null ? null : attribute.unwrapKey().map(k -> k.location().toString()).orElse(null);
        }, null);
        if (changed == tag) return org.kylebeep.legacyconnector.v1_20_1.migrate.OldEntityTags.present(tag);
        if (!org.kylebeep.legacyconnector.core.OldKeys.unchanged(tag, "UUIDMost") || !org.kylebeep.legacyconnector.core.OldKeys.unchanged(tag, "UUIDLeast")) {
            // another one, or none: the entity keeps the one it was made with, as in 1.12.2
            if (tag.contains("UUIDMost", 99) && tag.contains("UUIDLeast", 99)) changed.putUUID("UUID", new java.util.UUID(tag.getLong("UUIDMost"), tag.getLong("UUIDLeast")));
            else changed.remove("UUID");
        }
        var kept = changed.contains("Attributes") ? changed.getList("attributes", 10) : new net.minecraft.nbt.ListTag();
        var out = org.kylebeep.legacyconnector.v1_20_1.migrate.OldEntityTags.present(changed);
        // the attributes the mod left alone, beside those it changed
        if (out != changed && !kept.isEmpty() && out.get("attributes") instanceof net.minecraft.nbt.ListTag now && now != kept) now.addAll(kept);
        return out;
    }

    private static net.minecraft.world.item.ItemStack mcc$readStack(net.minecraft.nbt.CompoundTag old) {
        return org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(new NBTTagCompound(old)));
    }

    public void readFromNBT(NBTTagCompound tag) {
        if (mcc$entity != null) try (var reading = mcc$hosted() || !mcc$hasExtended() && !mcc$hasCaps() ? null
                : new org.kylebeep.legacyconnector.core.EntityLegacyData.Reading(mcc$entity, EntityBridge1122.CAPS_KEY, tag.mcc$modern())) {
            // converted here, so that load passes this very tag on (the host's callback is known by it)
            var modernTag = mcc$changed(org.kylebeep.legacyconnector.v1_12_2.bridge.PlayerTags1122.take(tag.mcc$modern()).copy());
            if (modernTag.contains("attributes")) modernTag.remove("Attributes");
            if (!mcc$hosted()) modernTag = org.kylebeep.legacyconnector.core.OldStackTags.present(mcc$entity, modernTag, Entity::mcc$readStack,
                    old -> new legacyconnector.v1_12_2.net.minecraft.village.MerchantRecipeList(new NBTTagCompound(old)).mcc$toModern());
            boolean emptyName = tag.hasKey("CustomName", 8) && tag.getString("CustomName").isEmpty();
            if (emptyName) {
                modernTag.remove("CustomName");
                mcc$entity.setCustomName(null);
            } else if (tag.hasKey("CustomName", 8)) {
                // A JSON-looking legacy name is still literal text. Never modify the caller's tag.
                modernTag.putString("CustomName", new com.google.gson.JsonPrimitive(tag.getString("CustomName")).toString());
            }
            var stack = mcc$nbtStack();
            stack.push(new EntityNbtContext(this, tag, modernTag));
            try {
                mcc$entity.load(modernTag);
            } finally {
                mcc$popNbtContext(stack);
            }
            // EntityPlayerMP.readEntityFromNBT also applied the stored game mode, which 1.21.1's load leaves out
            org.kylebeep.legacyconnector.core.LegacyPlayerGameType.apply(mcc$entity, modernTag);
            if (reading != null && !reading.done()) EntityBridge1122.readSaved(this, mcc$entity);
        }
        // coremod hook site (no-op unless listed): after the position was set
        org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.entityNbt(org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.ENTITY_READ, this, tag);
        if (!mcc$hosted()) {
            // a modern entity's were read with its load
            if (mcc$entity == null) {
                mcc$readBase(tag);
                mcc$loadExtended(tag);
            }
            mcc$callRead(tag);
            if (mcc$entity == null) mcc$readCaps(tag);
        }
    }

    /** What 1.12.2's Entity wrote for every entity, for one with nothing of the game behind it (made in a world of a mod's own). */
    private void mcc$writeBase(NBTTagCompound tag) {
        tag.setTag("Pos", newDoubleNBTList(mcc$local_posX, mcc$local_posY, mcc$local_posZ));
        tag.setTag("Motion", newDoubleNBTList(mcc$local_motionX, mcc$local_motionY, mcc$local_motionZ));
        tag.setTag("Rotation", newFloatNBTList(mcc$local_rotationYaw, mcc$local_rotationPitch));
        tag.setFloat("FallDistance", mcc$local_fallDistance);
        tag.setShort("Fire", (short) mcc$local_fire);
        tag.setShort("Air", (short) getAir());
        tag.setBoolean("OnGround", mcc$local_onGround);
        tag.setInteger("Dimension", mcc$get$dimension(this));
        tag.setBoolean("Invulnerable", mcc$local_invulnerable);
        tag.setInteger("PortalCooldown", mcc$local_timeUntilPortal);
        tag.setUniqueId("UUID", mcc$get$entityUniqueID(this));
        if (hasCustomName()) tag.setString("CustomName", getCustomNameTag());
        if (getAlwaysRenderNameTag()) tag.setBoolean("CustomNameVisible", true);
        if (isSilent()) tag.setBoolean("Silent", true);
        if (hasNoGravity()) tag.setBoolean("NoGravity", true);
        if (mcc$local_glowing) tag.setBoolean("Glowing", true);
        tag.setBoolean("UpdateBlocked", mcc$local_updateBlocked);
        if (mcc$local_tags == null || mcc$local_tags.isEmpty()) return;
        var names = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList();
        for (String name : mcc$local_tags) names.appendTag(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagString(name));
        tag.setTag("Tags", names);
    }

    private static double mcc$speed(double v) {
        return Math.abs(v) > 10.0D ? 0.0D : v;
    }

    private void mcc$readBase(NBTTagCompound tag) {
        var pos = tag.getTagList("Pos", 6);
        var motion = tag.getTagList("Motion", 6);
        var rotation = tag.getTagList("Rotation", 5);
        mcc$local_motionX = mcc$speed(motion.getDoubleAt(0));
        mcc$local_motionY = mcc$speed(motion.getDoubleAt(1));
        mcc$local_motionZ = mcc$speed(motion.getDoubleAt(2));
        double x = pos.getDoubleAt(0), y = pos.getDoubleAt(1), z = pos.getDoubleAt(2);
        mcc$local_prevPosX = mcc$local_lastTickPosX = x;
        mcc$local_prevPosY = mcc$local_lastTickPosY = y;
        mcc$local_prevPosZ = mcc$local_lastTickPosZ = z;
        mcc$local_rotationYaw = mcc$local_prevRotationYaw = rotation.getFloatAt(0);
        mcc$local_rotationPitch = mcc$local_prevRotationPitch = rotation.getFloatAt(1);
        mcc$local_fallDistance = tag.getFloat("FallDistance");
        mcc$local_fire = tag.getShort("Fire");
        mcc$local_air = tag.getShort("Air");
        mcc$local_onGround = tag.getBoolean("OnGround");
        if (tag.hasKey("Dimension")) mcc$local_dimension = tag.getInteger("Dimension");
        mcc$local_invulnerable = tag.getBoolean("Invulnerable");
        mcc$local_timeUntilPortal = tag.getInteger("PortalCooldown");
        if (tag.hasUniqueId("UUID")) mcc$local_entityUniqueID = tag.getUniqueId("UUID");
        setPosition(x, y, z);
        if (tag.hasKey("CustomName", 8)) setCustomNameTag(tag.getString("CustomName"));
        setAlwaysRenderNameTag(tag.getBoolean("CustomNameVisible"));
        setSilent(tag.getBoolean("Silent"));
        setNoGravity(tag.getBoolean("NoGravity"));
        mcc$local_glowing = tag.getBoolean("Glowing");
        mcc$local_updateBlocked = tag.getBoolean("UpdateBlocked");
        if (!tag.hasKey("Tags", 9)) return;
        var names = tag.getTagList("Tags", 8);
        mcc$local_tags = new java.util.HashSet<>();
        for (int i = 0; i < Math.min(names.tagCount(), 1024); i++) mcc$local_tags.add(names.getStringTagAt(i));
    }

    public boolean writeToNBTOptional(NBTTagCompound tag) {
        String id = getEntityString();
        if (mcc$get$isDead(this) || id == null || isRiding()) return false; // a rider is saved with what it rides
        tag.setString("id", id);
        writeToNBT(tag);
        return true;
    }

    /** As a rider of the one that is saved. */
    public boolean writeToNBTAtomically(NBTTagCompound tag) {
        String id = getEntityString();
        if (mcc$get$isDead(this) || id == null) return false;
        tag.setString("id", id);
        writeToNBT(tag);
        return true;
    }

    /** Forge: the entity as NBT (with its id). */
    @Override
    public NBTTagCompound serializeNBT() {
        NBTTagCompound tag = new NBTTagCompound();
        String id = getEntityString();
        if (id != null) tag.setString("id", id);
        return writeToNBT(tag);
    }

    @Override
    public void deserializeNBT(NBTTagCompound tag) {
        readFromNBT(tag);
    }

    /** The modern type's id ("minecraft:pig", "mod:thing"), or null when the entity is never saved. */
    public String getEntityString() {
        if (mcc$entity == null) {
            var key = legacyconnector.v1_12_2.net.minecraft.entity.EntityList.getKey(this);
            return key == null ? null : key.toString();
        }
        if (!mcc$entity.getType().canSerialize()) return null;
        return net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(mcc$entity.getType()).toString();
    }

    protected legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList newDoubleNBTList(double... values) {
        var list = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList();
        for (double v : values) list.appendTag(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagDouble(v));
        return list;
    }

    protected legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList newFloatNBTList(float... values) {
        var list = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList();
        for (float v : values) list.appendTag(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagFloat(v));
        return list;
    }

    /** Forge's persistent data of the entity (kept across saves; players keep it through death under "PlayerPersisted"). */
    public NBTTagCompound getEntityData() {
        var m = mcc$entity;
        if (m == null) {
            if (mcc$localData == null) mcc$localData = new NBTTagCompound();
            return mcc$localData;
        }
        return mcc$entityData = NBTTagCompound.mcc$wrapPersistentData(m.getPersistentData(), mcc$entityData);
    }

    private NBTTagCompound mcc$localData;
    private NBTTagCompound mcc$entityData;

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

    /** Whether a ride on {@code vehicle} is a ride on a part of another entity (see PartRiding). */
    private boolean mcc$ridesAsPart(Entity vehicle) {
        return vehicle.mcc$partOwner != null && vehicle.mcc$partOwner.mcc$entity != null
                // a part the mod put into the level as an entity of its own is ridden as that entity; the client's copy of one is not
                && (vehicle.mcc$entity == null || !vehicle.mcc$entity.isAddedToLevel() || mcc$entity.level().isClientSide());
    }

    /** What the game attacks and uses in place of this entity: its modern one, or its owner's hit box for a part that is no entity of the level itself. */
    public final net.minecraft.world.entity.Entity mcc$target() {
        if (mcc$partOwner == null || mcc$partOwner.mcc$entity == null || mcc$entity != null && mcc$entity.isAddedToLevel()) return mcc$entity;
        var box = org.kylebeep.legacyconnector.core.host.LegacyPartEntity.of(mcc$partOwner.mcc$entity, mcc$partIndex);
        return box != null ? box : mcc$entity;
    }

    private int mcc$localId = -1;

    /** Mods number client-side entities they build from their own packets; the id of an entity already in a level is left alone. */
    public void setEntityId(int id) {
        if (mcc$entity == null) mcc$localId = id;
        else if (!mcc$entity.isAddedToLevel()) mcc$entity.setId(id);
    }

    /** Phantom: the entity's number ({@link #getEntityId}). */
    @Deprecated
    public int entityId;

    public static int mcc$get$entityId(Entity e) {
        return e.getEntityId();
    }

    public static void mcc$set$entityId(Entity e, int v) {
        e.setEntityId(v);
    }

    public java.util.UUID getUniqueID() {
        return mcc$get$entityUniqueID(this);
    }

    public void setUniqueId(java.util.UUID id) {
        mcc$set$entityUniqueID(this, id);
    }

    /** Forge: the id kept across sessions. */
    public java.util.UUID getPersistentID() {
        return getUniqueID();
    }

    public String getCachedUniqueIdString() {
        return mcc$base$getCachedUniqueIdString();
    }

    /** The value of {@link #getCachedUniqueIdString()}, for the phantom field accessor (mods override the getter to read the field). */
    private String mcc$base$getCachedUniqueIdString() {
        return getUniqueID().toString();
    }


    public String getName() {
        if (mcc$entity == null) {
            String s = legacyconnector.v1_12_2.net.minecraft.entity.EntityList.getEntityString(this);
            return legacyconnector.v1_12_2.net.minecraft.util.text.translation.I18n.translateToLocal("entity." + (s == null ? "generic" : s) + ".name");
        }
        return mcc$entity.getName().getString();
    }

    /** Phantom: the live set of the entity's scoreboard tags. */
    @Deprecated
    public java.util.Set<String> tags;
    private java.util.Set<String> mcc$local_tags;

    public static java.util.Set<String> mcc$get$tags(Entity e) {
        if (e.mcc$entity != null) return e.mcc$entity.getTags();
        if (e.mcc$local_tags == null) e.mcc$local_tags = new java.util.HashSet<>();
        return e.mcc$local_tags;
    }

    public static void mcc$set$tags(Entity e, java.util.Set<String> v) {
        java.util.Set<String> tags = mcc$get$tags(e);
        if (tags == v) return;
        tags.clear();
        if (v != null) tags.addAll(v);
    }

    public java.util.Set<String> getTags() {
        return mcc$get$tags(this);
    }

    public boolean addTag(String tag) {
        java.util.Set<String> tags = mcc$get$tags(this);
        if (tags.size() >= 1024) return false;
        // 1.12.2 says yes for a tag the entity already has
        if (mcc$entity != null) mcc$entity.addTag(tag);
        else tags.add(tag);
        return true;
    }

    public boolean removeTag(String tag) {
        return mcc$entity != null ? mcc$entity.removeTag(tag) : mcc$get$tags(this).remove(tag);
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof Entity other)) return false;
        if (mcc$entity != null) return mcc$entity == other.mcc$entity;
        return this == o;
    }

    @Override
    public int hashCode() {
        return mcc$entity != null ? System.identityHashCode(mcc$entity) : System.identityHashCode(this);
    }

    @Override
    public String toString() {
        return getClass().getSimpleName() + "['" + getName() + "'/" + getEntityId() + ", x=" + mcc$x() + ", y=" + mcc$y() + ", z=" + mcc$z() + "]";
    }

    // ------------------------------------------------------------------ capabilities

    private java.util.Map<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation, ICapabilityProvider> mcc$caps;
    private static final java.util.concurrent.atomic.AtomicBoolean MCC_CAP_SIDE_REPORTED = new java.util.concurrent.atomic.AtomicBoolean();
    private static final java.util.concurrent.atomic.AtomicBoolean MCC_PLAYER_CAP_SIDE_REPORTED = new java.util.concurrent.atomic.AtomicBoolean();

    /** Posts AttachCapabilitiesEvent for this entity (once). */
    public final void mcc$attachCapabilities() {
        if (mcc$caps != null) return;
        mcc$caps = new java.util.LinkedHashMap<>();
        var bus = legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
        if (!bus.mcc$hasListeners(legacyconnector.v1_12_2.net.minecraftforge.event.AttachCapabilitiesEvent.Entity.class)) return;
        if (mcc$entity != null && mcc$entity.level() != null) {
            var actualSide = legacyconnector.v1_12_2.net.minecraftforge.fml.common.FMLCommonHandler.instance().getEffectiveSide();
            var reported = mcc$entity instanceof net.minecraft.world.entity.player.Player ? MCC_PLAYER_CAP_SIDE_REPORTED : MCC_CAP_SIDE_REPORTED;
            // a vanilla worker thread (Worker-Main-N) loads the entities of a chunk off the game's threads and has no side of its own: it falls back
            // to the game's distribution (client in single player), which is no sign of a wrong-side query; the event below is scoped to the entity's own level
            boolean workerThread = Thread.currentThread().getName().startsWith("Worker-");
            if (!workerThread && actualSide.isClient() != mcc$entity.level().isClientSide() && reported.compareAndSet(false, true)) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Entities").warn(
                        "Capability attachment side mismatch: {} on thread {} reports {} for {} world",
                        getClass().getName(), Thread.currentThread().getName(), actualSide,
                        mcc$entity.level().isClientSide() ? "client" : "server", new Throwable("Attachment origin"));
            }
        }
        legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side side = mcc$entity == null || mcc$entity.level() == null ? null
                : mcc$entity.level().isClientSide() ? legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side.CLIENT
                : legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side.SERVER;
        var previousSide = legacyconnector.v1_12_2.net.minecraftforge.fml.common.FMLCommonHandler.mcc$enterEffectiveSide(side);
        try {
            var event = new legacyconnector.v1_12_2.net.minecraftforge.event.AttachCapabilitiesEvent.Entity(this);
            bus.post(event);
            mcc$caps.putAll(event.getCapabilities());
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Entities").warn("Attaching capabilities to {} failed: {}", getClass().getName(), e.toString());
        } finally {
            legacyconnector.v1_12_2.net.minecraftforge.fml.common.FMLCommonHandler.mcc$restoreEffectiveSide(previousSide);
        }
    }

    public final boolean mcc$hasCaps() {
        return mcc$caps != null && !mcc$caps.isEmpty();
    }

    // Forge 1.8's extended properties, the capabilities' predecessor. As in Forge they read and write the entity's own tag, before the entity does

    private java.util.Map<String, legacyconnector.v1_12_2.net.minecraftforge.common.IExtendedEntityProperties> mcc$extended;

    /** 1.8.9 Forge: returns the id the properties were registered under (a taken id gets a number). */
    public String registerExtendedProperties(String identifier, legacyconnector.v1_12_2.net.minecraftforge.common.IExtendedEntityProperties properties) {
        if (identifier == null || properties == null) return "";
        if (mcc$extended == null) mcc$extended = new java.util.LinkedHashMap<>();
        String id = identifier;
        for (int i = 1; mcc$extended.containsKey(id); i++) id = identifier + i;
        mcc$extended.put(id, properties);
        return id;
    }

    public legacyconnector.v1_12_2.net.minecraftforge.common.IExtendedEntityProperties getExtendedProperties(String identifier) {
        return mcc$extended == null ? null : mcc$extended.get(identifier);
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

    /** The names of the capability providers attached to this entity (the keys of its {@code ForgeCaps}). */
    public final java.util.Set<String> mcc$capNames() {
        var names = new java.util.HashSet<String>();
        if (mcc$caps != null) mcc$caps.keySet().forEach(key -> names.add(key.toString()));
        return names;
    }

    public final boolean mcc$hasExtended() {
        return mcc$extended != null;
    }

    /** Each property writes into {@code tag}, the entity's own. */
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

    /** Every load asks every property, also when it saved nothing (mods set their defaults there). */
    public final void mcc$loadExtended(NBTTagCompound tag) {
        if (mcc$extended == null) return;
        mcc$extended.forEach((id, p) -> {
            Throwable e = mcc$unread.readShared(id, tag.mcc$modern(), t -> p.loadNBTData(t == tag.mcc$modern() ? tag : new NBTTagCompound(t)), t -> p.saveNBTData(new NBTTagCompound(t)));
            if (e != null) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Entities").warn("Extended properties {} failed to load: {}", id, e.toString());
        });
    }

    @Override
    public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
        // a null capability (an inject field nobody registered a capability for) is asked like any other, as in Forge: providers compare it with ==
        if (mcc$caps == null) return false;
        for (ICapabilityProvider p : mcc$caps.values()) {
            if (p.hasCapability(capability, facing)) return true;
        }
        return false;
    }

    @Override
    public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
        if (mcc$caps == null) return null;
        for (ICapabilityProvider p : mcc$caps.values()) {
            T t = p.getCapability(capability, facing);
            if (t != null) return t;
        }
        return null;
    }

    /** What a capability or property could not read, saved again as it was. */
    private org.kylebeep.legacyconnector.core.UnreadData mcc$unread = new org.kylebeep.legacyconnector.core.UnreadData();

    private static net.minecraft.nbt.Tag mcc$saved(legacyconnector.v1_12_2.net.minecraftforge.common.util.INBTSerializable<?> s) {
        var nbt = s.serializeNBT();
        return nbt == null ? null : nbt.mcc$modern();
    }

    /** Writes the serializable capabilities under "ForgeCaps" (1.12 layout). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public final void mcc$writeCaps(NBTTagCompound tag) {
        if (!mcc$hasCaps()) return;
        NBTTagCompound caps = new NBTTagCompound();
        mcc$caps.forEach((key, p) -> {
            if (!(p instanceof legacyconnector.v1_12_2.net.minecraftforge.common.util.INBTSerializable s)) return;
            try {
                var nbt = mcc$unread.write(key.toString(), () -> mcc$saved(s));
                if (nbt != null) caps.setTag(key.toString(), legacyconnector.v1_12_2.net.minecraft.nbt.NBTBase.mcc$wrap(nbt, null));
            } catch (RuntimeException | LinkageError e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Entities").warn("Capability {} failed to save: {}", key, e.toString());
            }
        });
        if (!caps.getKeySet().isEmpty()) tag.setTag("ForgeCaps", caps);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public final void mcc$readCaps(NBTTagCompound tag) {
        if (!mcc$hasCaps() || !tag.hasKey("ForgeCaps", 10)) return;
        NBTTagCompound caps = tag.getCompoundTag("ForgeCaps");
        mcc$caps.forEach((key, p) -> {
            if (!(p instanceof legacyconnector.v1_12_2.net.minecraftforge.common.util.INBTSerializable s)) return;
            if (!caps.hasKey(key.toString())) {
                mcc$unread.forget(key.toString());
                return;
            }
            var saved = caps.getTag(key.toString());
            Throwable e = mcc$unread.read(key.toString(), saved.mcc$modern(), () -> s.deserializeNBT(saved), () -> mcc$saved(s));
            if (e != null) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Entities").warn("Capability {} failed to load: {}", key, e.toString());
        });
    }

    // ------------------------------------------------------------------ ticking (hosts hand these back to vanilla)

    public void onUpdate() {
        // a coremod's swapped player class runs this override from the modern tick (PlayerSwapRuntime): its super call is the modern tick itself
        if (mcc$entity != null && org.kylebeep.legacyconnector.core.swap.SwapGuard.inside(mcc$entity, org.kylebeep.legacyconnector.core.swap.SwapSlot.TICK)) {
            mcc$entity.tick();
            firstUpdate = false;
            return;
        }
        var host = mcc$host();
        if (host != null) host.mcc$superTick();
        else if (!mcc$entity()) onEntityUpdate();
        firstUpdate = false;
    }

    private boolean mcc$entity() {
        return mcc$entity != null;
    }

    public void onEntityUpdate() {
        mcc$beforeBase = false;
        var host = mcc$host();
        if (host != null) host.mcc$superBaseTick();
    }

    /** Fell out of the world: removed (living entities take void damage instead). */
    protected void outOfWorld() {
        var host = mcc$host();
        if (host != null) host.mcc$superOutOfWorld();
        else setDead();
    }

    public final void mcc$outOfWorld() {
        outOfWorld();
    }

    public void onKillCommand() {
        setDead();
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
        mcc$markDead();
    }

    /** What the base setDead() does, callable without dispatching to an override. */
    public final void mcc$markDead() {
        mcc$local_isDead = true;
        var m = mcc$entity;
        if (m == null || m instanceof net.minecraft.world.entity.player.Player || m.isRemoved()) return;
        // 1.12 removes a dead entity at the end of the tick, so a mod may send its status event (setEntityState) AFTER setDead(); a modern
        // discard is immediate and drops such an event. A mod-defined projectile-like entity therefore leaves at the end of the tick.
        if (!(m instanceof net.minecraft.world.entity.LivingEntity) && !getClass().getName().startsWith("legacyconnector.")
                && m.level() instanceof net.minecraft.server.level.ServerLevel sl && !m.isRemoved()) {
            var server = sl.getServer();
            if (server != null) {
                server.tell(new net.minecraft.server.TickTask(server.getTickCount(), () -> {
                    if (mcc$local_isDead) m.discard(); // a mod may have taken it back until then
                }));
                return;
            }
        }
        org.kylebeep.legacyconnector.core.entity.EffectsAfterRemoval.discard(m);
    }

    public void setDropItemsWhenDead(boolean drop) {
    }

    public boolean isEntityAlive() {
        var m = mcc$entity;
        return m != null ? m.isAlive() && !(mcc$local_isDead && !mcc$inGame(m)) : !mcc$local_isDead;
    }

    public boolean isServerWorld() {
        return mcc$entity != null && !mcc$entity.level().isClientSide();
    }

    // ------------------------------------------------------------------ position, size and movement

    /**
     * A modern caller (another mod's shield or wall, through the projectile host's {@code onHit}) reports that this projectile hit something:
     * its own impact code runs ({@code onImpact} of throwables and fireballs, an arrow's hit). False: this entity has no impact code.
     */
    public boolean mcc$impact(legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult hit) {
        return false;
    }

    public void setPosition(double x, double y, double z) {
        var m = mcc$entity;
        if (m != null) {
            m.setPos(x, y, z);
        } else {
            mcc$local_posX = x;
            mcc$local_posY = y;
            mcc$local_posZ = z;
        }
    }

    public void setLocationAndAngles(double x, double y, double z, float yaw, float pitch) {
        var m = mcc$entity;
        if (m != null) {
            m.moveTo(x, y, z, yaw, pitch);
            mcc$rememberPrev(x, y, z);
        } else {
            mcc$local_posX = mcc$local_prevPosX = mcc$local_lastTickPosX = x;
            mcc$local_posY = mcc$local_prevPosY = mcc$local_lastTickPosY = y;
            mcc$local_posZ = mcc$local_prevPosZ = mcc$local_lastTickPosZ = z;
            mcc$local_rotationYaw = mcc$local_prevRotationYaw = yaw;
            mcc$local_rotationPitch = mcc$local_prevRotationPitch = pitch;
        }
    }

    public void moveToBlockPosAndAngles(BlockPos pos, float yaw, float pitch) {
        setLocationAndAngles(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, yaw, pitch);
    }

    public void setPositionAndRotation(double x, double y, double z, float yaw, float pitch) {
        var m = mcc$entity;
        if (m != null) {
            m.absMoveTo(x, y, z, yaw, pitch);
            mcc$rememberPrev(x, y, z);
        } else setLocationAndAngles(x, y, z, yaw, pitch);
    }

    /** Client: the position and rotation from the server, reached over {@code increments} ticks (the modern lerpTo). */
    public void setPositionAndRotationDirect(double x, double y, double z, float yaw, float pitch, int increments, boolean teleport) {
        var host = mcc$host();
        if (host != null) {
            host.mcc$superLerpTo(x, y, z, yaw, pitch, increments);
        } else if (mcc$entity != null) {
            mcc$entity.lerpTo(x, y, z, yaw, pitch, increments);
        } else {
            setPosition(x, y, z);
            setRotation(yaw, pitch);
        }
    }

    /** Moves the entity and tells the clients (players: a teleport). */
    public void setPositionAndUpdate(double x, double y, double z) {
        mcc$positionDirty = true;
        var m = mcc$entity;
        if (m != null) m.teleportTo(x, y, z);
        else setPosition(x, y, z);
    }

    public void setRotation(float yaw, float pitch) {
        mcc$set$rotationYaw(this, yaw % 360.0F);
        mcc$set$rotationPitch(this, pitch % 360.0F);
    }

    /** Turns the entity by mouse movement (0.15 degrees per unit; the pitch is clamped to +-90). */
    public void turn(float yaw, float pitch) {
        if (mcc$entity != null) {
            mcc$entity.turn(yaw, pitch);
            return;
        }
        mcc$local_rotationYaw = (float) (mcc$local_rotationYaw + yaw * 0.15D);
        mcc$local_rotationPitch = Math.max(-90.0F, Math.min(90.0F, (float) (mcc$local_rotationPitch - pitch * 0.15D)));
    }

    public void copyLocationAndAnglesFrom(Entity other) {
        setLocationAndAngles(other.mcc$x(), other.mcc$y(), other.mcc$z(), mcc$get$rotationYaw(other), mcc$get$rotationPitch(other));
    }

    /**
     * The size a class of the game gives its entity in its constructor. An entity a mod (or a mod's host) made takes it; the game's own entity seen
     * through this class has its size already, which may be another one than its kind's smallest (a grown slime, a baby).
     */
    protected final void mcc$kindSize(float width, float height) {
        if (mcc$entity == null || mcc$entity instanceof org.kylebeep.legacyconnector.v1_12_2.entity.Host1122) setSize(width, height);
    }

    public void setSize(float width, float height) {
        // coremod hook site (no-op unless listed)
        org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.entitySize(this, width, height);
        mcc$local_width = width;
        mcc$local_height = height;
        // 1.12.2 leaves the box alone when the entity has this size already, also one the mod gave it
        var kept = mcc$entity != null && mcc$entity.getBbWidth() == width && mcc$entity.getBbHeight() == height ? mcc$entity.getBoundingBox() : null;
        var host = mcc$host();
        if (host != null) host.mcc$setSize(width, height);
        else if (mcc$entity != null) org.kylebeep.legacyconnector.core.LegacyEntitySizes.setSize(mcc$entity, width, height);
        if (kept != null) mcc$entity.setBoundingBox(kept);
    }

    public AxisAlignedBB getEntityBoundingBox() {
        var m = mcc$entity;
        if (m != null) return AxisAlignedBB.mcc$of(m.getBoundingBox());
        double w = mcc$local_width / 2.0D;
        return new AxisAlignedBB(mcc$local_posX - w, mcc$local_posY, mcc$local_posZ - w, mcc$local_posX + w, mcc$local_posY + mcc$local_height,
                mcc$local_posZ + w);
    }

    public void setEntityBoundingBox(AxisAlignedBB box) {
        if (mcc$entity == null || box == null) return;
        mcc$entity.setBoundingBox(box.mcc$modern());
        mcc$boxSet = true;
    }

    /** Whether legacy code gave the entity a box since it was moved last. */
    private boolean mcc$boxSet;

    /**
     * 1.12.2's {@code move} moved the box and then took the position from it ({@link #resetPositionToBB}). The modern move makes a new box from the
     * position, so a box that legacy code set gives the position first.
     */
    private void mcc$positionFromBox() {
        if (!mcc$boxSet) return;
        mcc$boxSet = false;
        var m = mcc$entity;
        var box = m.getBoundingBox();
        if (org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.overrides(getClass(), "resetPositionToBB")) {
            // the mod's box is not centred on its position (a rocket's, in one flight mode): only its own method knows where that is
            resetPositionToBB();
            m.setBoundingBox(box);
            mcc$boxSet = false;
            return;
        }
        double x = (box.minX + box.maxX) / 2.0D, z = (box.minZ + box.maxZ) / 2.0D;
        if (Math.abs(x - m.getX()) < 1.0E-7 && Math.abs(box.minY - m.getY()) < 1.0E-7 && Math.abs(z - m.getZ()) < 1.0E-7) return;
        m.setPosRaw(x, box.minY, z);
    }

    /** Moves the position to the bottom centre of the box (after setEntityBoundingBox). */
    public void resetPositionToBB() {
        AxisAlignedBB box = getEntityBoundingBox();
        double x = (box.minX + box.maxX) / 2.0D, z = (box.minZ + box.maxZ) / 2.0D;
        // 1.12 wrote the fields: a mod's setPosition, which gives the entity its box, is not asked and the box stays
        if (mcc$entity != null) {
            mcc$entity.setPosRaw(x, box.minY, z);
        } else {
            setPosition(x, box.minY, z);
        }
    }

    public AxisAlignedBB getRenderBoundingBox() {
        return getEntityBoundingBox();
    }

    /** The box other entities collide with (boats, shulkers), or null when nothing collides with it. */
    public AxisAlignedBB getCollisionBoundingBox() {
        return null;
    }

    /** The box this entity collides with when it touches {@code other} (boats and carts are solid), or null. */
    public AxisAlignedBB getCollisionBox(Entity other) {
        return null;
    }

    public void addVelocity(double x, double y, double z) {
        var m = mcc$entity;
        if (m != null) {
            if (Double.isFinite(x + y + z)) m.push(x, y, z);
        } else {
            mcc$local_motionX += x;
            mcc$local_motionY += y;
            mcc$local_motionZ += z;
            mcc$local_isAirBorne = true;
        }
    }

    /** Client: the velocity from the server. */
    public void setVelocity(double x, double y, double z) {
        var m = mcc$entity;
        if (m != null) {
            // the host's lerpMotion calls a mod's override of this method, whose super call ends here: the vanilla part, not the host again
            var host = mcc$host();
            if (host != null) host.mcc$superLerpMotion(x, y, z);
            else m.lerpMotion(x, y, z);
        } else {
            mcc$local_motionX = x;
            mcc$local_motionY = y;
            mcc$local_motionZ = z;
        }
    }

    public void markVelocityChanged() {
        if (mcc$entity != null) mcc$entity.hurtMarked = true;
        else mcc$local_velocityChanged = true;
    }

    /** Moves by the given amounts with collisions (the modern move). */
    public void move(MoverType type, double x, double y, double z) {
        var m = mcc$entity;
        if (m != null) {
            mcc$positionFromBox();
            try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(m, org.kylebeep.legacyconnector.core.swap.SwapSlot.MOVE)) {
                org.kylebeep.legacyconnector.v1_12_2.entity.HostForwards1122.baseMove(this, () ->
                        m.move(type == null ? net.minecraft.world.entity.MoverType.SELF : type.mcc$modern(), new net.minecraft.world.phys.Vec3(x, y, z)));
            }
            // 1.21's move drops a move of length² <= 1e-7 (about 3e-4 blocks); 1.12 had no such cutoff. Move helpers that ease into their
            // target (speed in proportion to the distance left) never arrive without the last tiny steps and hover forever: apply them
            double lengthSqr = x * x + y * y + z * z;
            if (lengthSqr > 0.0 && lengthSqr <= 1.0E-7 && !m.noPhysics
                    && m.level().noCollision(m, m.getBoundingBox().move(x, y, z))) {
                m.setPos(m.getX() + x, m.getY() + y, m.getZ() + z);
            }
        } else {
            setPosition(mcc$local_posX + x, mcc$local_posY + y, mcc$local_posZ + z);
        }
    }

    /** Speeds the entity up along its facing by the given input. */
    public void moveRelative(float strafe, float up, float forward, float friction) {
        if (mcc$entity != null) mcc$entity.moveRelative(friction, new net.minecraft.world.phys.Vec3(strafe, up, forward));
    }

    public float getEyeHeight() {
        var m = mcc$entity;
        if (m == null) return mcc$local_height * 0.85F;
        if (mcc$hosted()) return mcc$get$height(this) * 0.85F;
        try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(m, org.kylebeep.legacyconnector.core.swap.SwapSlot.EYE_HEIGHT)) {
            return m.getEyeHeight();
        }
    }

    public double getYOffset() {
        return 0.0D;
    }

    public double getMountedYOffset() {
        return mcc$get$height(this) * 0.75D;
    }

    public float getCollisionBorderSize() {
        return 0.0F;
    }

    public EnumFacing getHorizontalFacing() {
        return EnumFacing.byHorizontalIndex(legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(mcc$get$rotationYaw(this) * 4.0F / 360.0F + 0.5D) & 3);
    }

    public EnumFacing getAdjustedHorizontalFacing() {
        return getHorizontalFacing();
    }

    public Vec3d getLookVec() {
        return getLook(1.0F);
    }

    public Vec3d getLook(float partialTicks) {
        var m = mcc$entity;
        if (m != null) {
            var aimed = org.kylebeep.legacyconnector.core.ClickAim.look(m);
            return Vec3d.mcc$of(aimed != null ? aimed : m.getViewVector(partialTicks));
        }
        return getVectorForRotation(mcc$local_rotationPitch, mcc$local_rotationYaw);
    }

    protected final Vec3d getVectorForRotation(float pitch, float yaw) {
        float f = (float) Math.cos(-yaw * 0.017453292F - (float) Math.PI);
        float f1 = (float) Math.sin(-yaw * 0.017453292F - (float) Math.PI);
        float f2 = (float) -Math.cos(-pitch * 0.017453292F);
        float f3 = (float) Math.sin(-pitch * 0.017453292F);
        return new Vec3d(f1 * f2, f3, f * f2);
    }

    public Vec3d getForward() {
        return getVectorForRotation(mcc$get$rotationPitch(this), mcc$get$rotationYaw(this));
    }

    public Vec3d getPositionEyes(float partialTicks) {
        var m = mcc$entity;
        if (m != null) return Vec3d.mcc$of(m.getEyePosition(partialTicks));
        return new Vec3d(mcc$local_posX, mcc$local_posY + getEyeHeight(), mcc$local_posZ);
    }

    /** Traces blocks along the look vector (the client's helper, also used by mods on the server). */
    public legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult rayTrace(double blockReachDistance, float partialTicks) {
        var m = mcc$entity;
        if (m == null) return null;
        var hit = m.pick(blockReachDistance, partialTicks, false);
        return legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult.mcc$of(hit);
    }

    public float getDistance(Entity other) {
        return (float) Math.sqrt(getDistanceSq(other));
    }

    public double getDistance(double x, double y, double z) {
        return Math.sqrt(getDistanceSq(x, y, z));
    }

    public double getDistanceSq(Entity other) {
        return getDistanceSq(other.mcc$x(), other.mcc$y(), other.mcc$z());
    }

    public double getDistanceSq(double x, double y, double z) {
        var m = mcc$entity;
        // through the modern entity, which Sable hooks for blocks on its ships (see the 1.7.10 Entity)
        if (m != null) {
            var p = org.kylebeep.legacyconnector.core.WorldPositions.project(m.level(), x, y - (mcc$y() - m.getY()), z);
            return m.distanceToSqr(p.x, p.y, p.z);
        }
        double dx = mcc$x() - x, dy = mcc$y() - y, dz = mcc$z() - z;
        return dx * dx + dy * dy + dz * dz;
    }

    public double getDistanceSq(BlockPos pos) {
        return getDistanceSq(pos.getX(), pos.getY(), pos.getZ());
    }

    public double getDistanceSqToCenter(BlockPos pos) {
        var m = mcc$entity;
        if (m != null && org.kylebeep.legacyconnector.core.WorldPositions.active()) return getDistanceSq(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);
        return pos.distanceSqToCenter(mcc$x(), mcc$y(), mcc$z());
    }

    public boolean isEntityEqual(Entity other) {
        return this == other || other != null && mcc$entity != null && mcc$entity == other.mcc$entity;
    }

    /** The extra hit boxes of a multi-part entity, or null. */
    public Entity[] getParts() {
        return null;
    }

    public boolean isInRangeToRender3d(double x, double y, double z) {
        double dx = mcc$x() - x, dy = mcc$y() - y, dz = mcc$z() - z;
        return isInRangeToRenderDist(dx * dx + dy * dy + dz * dz);
    }

    public boolean isInRangeToRenderDist(double distanceSq) {
        double size = getEntityBoundingBox().getAverageEdgeLength();
        if (Double.isNaN(size)) size = 1.0D;
        size = size * 64.0D * getRenderDistanceWeight();
        return distanceSq < size * size;
    }

    /** The factor the render distance puts on how far entities are drawn (1 to 2.5, from 8 chunks on); the modern game keeps it too, with the entity distance setting in it. */
    public static double getRenderDistanceWeight() {
        return net.minecraft.world.entity.Entity.getViewScale();
    }

    public static void setRenderDistanceWeight(double weight) {
        net.minecraft.world.entity.Entity.setViewScale(weight);
    }

    public int getBrightnessForRender() {
        if (mcc$entity == null) return 0;
        var pos = net.minecraft.core.BlockPos.containing(mcc$entity.getX(), mcc$entity.getY() + getEyeHeight(), mcc$entity.getZ());
        var level = mcc$entity.level();
        int block = level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, pos);
        int sky = level.getBrightness(net.minecraft.world.level.LightLayer.SKY, pos);
        return sky << 20 | block << 4;
    }

    public float getBrightness() {
        World world = mcc$get$world(this);
        if (world == null) return 1.0F;
        int x = net.minecraft.util.Mth.floor(mcc$get$posX(this)), z = net.minecraft.util.Mth.floor(mcc$get$posZ(this));
        if (!world.isBlockLoaded(new BlockPos(x, 0, z))) return 0.0F;
        // at the eyes, by the dimension's curve (level 12 is 0.5)
        return world.getLightBrightness(new BlockPos(x, net.minecraft.util.Mth.floor(mcc$get$posY(this) + getEyeHeight()), z));
    }

    public void setWorld(World world) {
        this.mcc$local_world = world;
        mcc$moveToWorld(world);
    }

    /**
     * 1.12 mods moved a player between worlds by hand (Galacticraft: location, {@code entity.world = new}, {@code setWorld}); the modern player is
     * teleported to its position in the level of that world.
     */
    private void mcc$moveToWorld(World world) {
        if (world == null || !(mcc$entity instanceof net.minecraft.server.level.ServerPlayer sp) || !(world.mcc$liveLevel() instanceof net.minecraft.server.level.ServerLevel target)
                || sp.level() == target) return;
        sp.teleportTo(target, sp.getX(), sp.getY(), sp.getZ(), sp.getYRot(), sp.getXRot());
    }

    // ------------------------------------------------------------------ state

    public boolean attackEntityFrom(legacyconnector.v1_12_2.net.minecraft.util.DamageSource source, float amount) {
        var m = mcc$entity;
        if (m == null || source == null) return false;
        var modern = source.mcc$modern(m.level());
        var host = mcc$host();
        if (host != null) return host.mcc$superHurt(modern, amount);
        try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(m, org.kylebeep.legacyconnector.core.swap.SwapSlot.HURT)) {
            return m.hurt(modern, amount);
        }
    }

    public boolean isEntityInvulnerable(legacyconnector.v1_12_2.net.minecraft.util.DamageSource source) {
        var m = mcc$entity;
        if (m == null || source == null) return false;
        return m.isInvulnerable() && !source.canHarmInCreative() && !source.isCreativePlayer();
    }

    public boolean getIsInvulnerable() {
        return mcc$entity != null && mcc$entity.isInvulnerable();
    }

    public void setEntityInvulnerable(boolean value) {
        if (mcc$entity != null) mcc$entity.setInvulnerable(value);
    }

    public boolean hitByEntity(Entity attacker) {
        return false;
    }

    public boolean canBeAttackedWithItem() {
        return mcc$entity == null || mcc$entity.isAttackable();
    }

    public void performHurtAnimation() {
        if (mcc$entity != null) mcc$entity.animateHurt(0.0F);
    }

    public void handleStatusUpdate(byte id) {
        var host = mcc$host();
        if (host != null) host.mcc$superHandleEntityEvent(id);
        else if (mcc$entity != null) mcc$entity.handleEntityEvent(id);
    }

    /** Burns the entity for {@code amount} damage unless it is immune to fire. */
    protected void dealFireDamage(int amount) {
        if (!mcc$get$isImmuneToFire(this)) attackEntityFrom(legacyconnector.v1_12_2.net.minecraft.util.DamageSource.IN_FIRE, amount);
    }

    public final void mcc$dealFireDamage(int amount) {
        dealFireDamage(amount);
    }

    public final void mcc$setOnFireFromLava() {
        setOnFireFromLava();
    }

    /** Lava burns: 4 damage and 15 seconds of fire unless the entity is immune to fire (1.12.2 protected hook, called by entities that walk through lava themselves). */
    protected void setOnFireFromLava() {
        if (!mcc$get$isImmuneToFire(this)) {
            attackEntityFrom(legacyconnector.v1_12_2.net.minecraft.util.DamageSource.LAVA, 4.0F);
            setFire(15);
        }
    }

    public void setFire(int seconds) {
        if (mcc$entity != null) mcc$entity.igniteForSeconds(seconds);
    }

    public void extinguish() {
        if (mcc$entity != null) mcc$entity.clearFire();
    }

    public boolean isBurning() {
        return mcc$entity != null && mcc$entity.isOnFire();
    }

    public boolean canRenderOnFire() {
        return isBurning();
    }

    /** The hosts of legacy entities ask this: a number a mod set ({@link #fireResistance}, 1.8) counts, else the original's 1 and the player's 20. */
    public int getFireImmuneTicks() {
        return mcc$get$fireResistance(this);
    }

    public boolean isImmuneToFire() {
        return mcc$get$isImmuneToFire(this);
    }

    /** The modern entity's own answer (armour stands in marker mode, ...); a legacy entity overrides this. */
    public boolean isImmuneToExplosions() {
        var m = mcc$modern();
        if (m == null) return false;
        try {
            return m.ignoreExplosion(null);
        } catch (RuntimeException e) {
            return false;
        }
    }

    public boolean isSneaking() {
        if (mcc$entity == null) return false;
        try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(mcc$entity, org.kylebeep.legacyconnector.core.swap.SwapSlot.SNEAKING)) {
            return mcc$entity.isShiftKeyDown();
        }
    }

    public void setSneaking(boolean value) {
        if (mcc$entity != null) mcc$entity.setShiftKeyDown(value);
    }

    public boolean isSprinting() {
        return mcc$entity != null && mcc$entity.isSprinting();
    }

    public void setSprinting(boolean value) {
        if (mcc$entity != null) mcc$entity.setSprinting(value);
    }

    public boolean isInvisible() {
        return mcc$entity != null && mcc$entity.isInvisible();
    }

    public void setInvisible(boolean value) {
        if (mcc$entity != null) mcc$entity.setInvisible(value);
    }

    public boolean isInvisibleToPlayer(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        if (mcc$entity == null || player == null || !(player.mcc$entity instanceof net.minecraft.world.entity.player.Player p)) return isInvisible();
        // 1.12: asks the entity's own getTeam() (mods override it for mobs that name a team without joining the scoreboard one)
        var team = getTeam();
        if (team != null) {
            var other = player.getTeam();
            if (other != null && other.getName().equals(team.getName()) && team.getSeeFriendlyInvisiblesEnabled()) return false;
            return isInvisible();
        }
        return mcc$entity.isInvisibleTo(p);
    }

    public boolean isGlowing() {
        return mcc$entity != null && mcc$entity.isCurrentlyGlowing();
    }

    public void setGlowing(boolean value) {
        if (mcc$entity != null) mcc$entity.setGlowingTag(value);
    }

    public boolean isSilent() {
        return mcc$entity != null ? mcc$entity.isSilent() : mcc$local_silent;
    }

    public void setSilent(boolean value) {
        if (mcc$entity != null) mcc$entity.setSilent(value);
        else mcc$local_silent = value;
    }

    public boolean hasNoGravity() {
        return mcc$entity != null ? mcc$entity.isNoGravity() : mcc$local_noGravity;
    }

    public void setNoGravity(boolean value) {
        if (mcc$entity != null) mcc$entity.setNoGravity(value);
        else mcc$local_noGravity = value;
    }

    /** Bit {@code flag} of the shared flags (0 burning, 1 sneaking, 3 sprinting, 5 invisible, 6 glowing, 7 elytra). */
    protected boolean getFlag(int flag) {
        // the modern state itself, never the legacy accessors: 1.12's isBurning()/isInvisible()... read this flag, and a mod that overrides them
        // by calling getFlag (Electroblob's lightning wraith) would recurse forever
        var m = mcc$entity;
        return m != null && switch (flag) {
            case 0 -> m.isOnFire();
            case 1 -> m.isShiftKeyDown();
            case 3 -> m.isSprinting();
            case 5 -> m.isInvisible();
            case 6 -> m.isCurrentlyGlowing();
            case 7 -> m instanceof net.minecraft.world.entity.LivingEntity l && l.isFallFlying();
            default -> false;
        };
    }

    protected void setFlag(int flag, boolean value) {
        switch (flag) {
            case 1 -> setSneaking(value);
            case 3 -> setSprinting(value);
            case 5 -> setInvisible(value);
            case 6 -> setGlowing(value);
            case 7 -> org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.setSharedFlag(mcc$entity, 7, value); // elytra flight
            default -> {
            }
        }
    }

    /** 1.8: whether the entity is using an item (flag 4 of the shared flags; 1.9 has {@code isHandActive}). */
    public boolean isEating() {
        return mcc$entity instanceof net.minecraft.world.entity.LivingEntity l && l.isUsingItem();
    }

    /** 1.8: shows the entity as using an item, or no longer; what it really does with one is started and stopped elsewhere. */
    public void setEating(boolean eating) {
        if (!(mcc$entity instanceof net.minecraft.world.entity.LivingEntity l) || l.isUsingItem() == eating) return;
        // the flag the clients see is also the server's own mark for a use that runs: that one is not taken away
        if (!eating && !l.getUseItem().isEmpty()) return;
        org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.setUsingItemFlag(l, eating);
    }

    /** 1.8: the stacks an entity wears, null for one that cannot. */
    public legacyconnector.v1_12_2.net.minecraft.item.ItemStack[] getInventory() {
        return null;
    }

    private org.kylebeep.legacyconnector.core.LandBreath mcc$landBreath;

    private int mcc$local_air = 300;

    public int getAir() {
        return mcc$entity != null ? org.kylebeep.legacyconnector.core.LandBreath.read(mcc$landBreath, mcc$entity) : mcc$local_air;
    }

    public void setAir(int air) {
        if (mcc$entity == null) mcc$local_air = air;
        if (mcc$entity != null) mcc$landBreath = org.kylebeep.legacyconnector.core.LandBreath.put(mcc$entity, air, () -> isInsideOfMaterial(legacyconnector.v1_12_2.net.minecraft.block.material.Material.WATER));
    }

    public boolean isInWater() {
        return mcc$get$inWater(this);
    }

    public boolean isInLava() {
        return mcc$entity != null && mcc$entity.isInLava();
    }

    public boolean isWet() {
        return mcc$entity != null && mcc$entity.isInWaterRainOrBubble();
    }

    public boolean isOverWater() {
        return isInWater();
    }

    /** The splash of an entity falling into water: sound by speed, bubble and splash particles (client) where it lands. */
    protected void doWaterSplashEffect() {
        org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.waterSplash(mcc$entity);
    }

    /**
     * Forge: whether this entity tramples farmland it falls on: by chance growing with the fall, only living entities, mobs only with
     * mob griefing allowed, and not tiny ones (the modern Forge hook, which keeps the same rule).
     */
    public boolean canTrample(World world, legacyconnector.v1_12_2.net.minecraft.block.Block block, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, float fallDistance) {
        var m = mcc$entity;
        if (m == null || pos == null) return false;
        try {
            var p = pos.mcc$modern();
            return m.canTrample(m.level().getBlockState(p), p, fallDistance);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Forge: whether the entity renders in this pass (0 opaque, 1 translucent); entities render in the first. */
    public boolean shouldRenderInPass(int pass) {
        return pass == 0;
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

    /** Pushes the entity along flowing water and returns whether it is in water (it stops burning; its fall resets). */
    public boolean handleWaterMovement() {
        if (mcc$entity == null) return false;
        var call = mcc$waterCall;
        // 1.12 went by the water material: a mod's own water fluid counts (FluidBridge1122.takeOut); nobody in a boat is in water
        if (mcc$entity.getVehicle() instanceof net.minecraft.world.entity.vehicle.Boat
                || !mcc$entity.updateFluidHeightAndDoFluidPushing(net.minecraft.tags.FluidTags.WATER, 0.014D)) {
            if (call != null) call.inWater = false;
            return false;
        }
        if (call != null) call.enter();
        mcc$entity.resetFallDistance();
        mcc$entity.clearFire();
        return true;
    }

    public boolean isInsideOfMaterial(legacyconnector.v1_12_2.net.minecraft.block.material.Material material) {
        if (mcc$entity == null || material == null) return false;
        if (mcc$entity.getVehicle() instanceof net.minecraft.world.entity.vehicle.Boat) return false; // as 1.12.2: the first thing it asks
        World world = mcc$get$world(this);
        double eyes = mcc$get$posY(this) + getEyeHeight();
        var state = world == null ? null : world.getBlockState(new BlockPos(mcc$get$posX(this), eyes, mcc$get$posZ(this)));
        if (state != null) {
            // Forge: the block may decide (a mod's fluid by its surface, a fluid that is water to breathe in but not to swim)
            Boolean own = state.getBlock().isEntityInsideMaterial(world, new BlockPos(mcc$get$posX(this), eyes, mcc$get$posZ(this)), state, this, eyes, material, true);
            if (own != null) return own;
        }
        if (material == legacyconnector.v1_12_2.net.minecraft.block.material.Material.WATER) return mcc$entity.isEyeInFluid(net.minecraft.tags.FluidTags.WATER);
        if (material == legacyconnector.v1_12_2.net.minecraft.block.material.Material.LAVA) return mcc$entity.isEyeInFluid(net.minecraft.tags.FluidTags.LAVA);
        return state != null && state.getMaterial() == material;
    }

    public boolean isEntityInsideOpaqueBlock() {
        World world = mcc$get$world(this);
        if (world != null && world.mcc$access() instanceof net.minecraft.server.level.WorldGenRegion) {
            // 1.12 sampled the eight corners around the entity's eye through its World. Calling the
            // native host's isInWall here instead reads the real ServerLevel and waits for the chunk
            // whose generation is currently running on this thread.
            return mcc$sampleOpaque(mcc$get$noClip(this), mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this),
                    mcc$get$width(this), getEyeHeight(), pos -> world.getBlockState(pos).causesSuffocation());
        }
        if (mcc$entity == null) return false;
        try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(mcc$entity, org.kylebeep.legacyconnector.core.swap.SwapSlot.IN_WALL)) {
            return mcc$entity.isInWall();
        }
    }

    /** 1.12's eye-level corner samples, supplied with the caller's world-specific block lookup. */
    static boolean mcc$sampleOpaque(boolean noClip, double x, double y, double z, float width, float eyeHeight,
                                    java.util.function.Predicate<legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos> suffocates) {
        if (noClip) return false;
        for (int i = 0; i < 8; i++) {
            int by = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(y + (((i >> 0) % 2) - 0.5F) * 0.1F + eyeHeight);
            int bx = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(x + (((i >> 1) % 2) - 0.5F) * width * 0.8F);
            int bz = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(z + (((i >> 2) % 2) - 0.5F) * width * 0.8F);
            if (suffocates.test(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(bx, by, bz))) return true;
        }
        return false;
    }

    public boolean isPushedByWater() {
        return true;
    }

    public boolean isNonBoss() {
        // a boss is what modern mods tag as one (c:bosses: the wither, the dragon, mods' bosses). canUsePortal answered false for every dead
        // entity, so drop handlers asking during death (boss-only drops) saw every mob as a boss
        return mcc$entity == null || !mcc$entity.getType().is(net.neoforged.neoforge.common.Tags.EntityTypes.BOSSES);
    }

    public boolean doesEntityNotTriggerPressurePlate() {
        return false;
    }

    public void setInWeb() {
        var m = mcc$entity;
        if (m != null) m.makeStuckInBlock(net.minecraft.world.level.block.Blocks.COBWEB.defaultBlockState(), MCC_WEB);
        else mcc$local_isInWeb = true;
    }

    public boolean canBeCollidedWith() {
        return !mcc$hosted() && mcc$entity != null && mcc$entity.isPickable();
    }

    public boolean canBePushed() {
        return !mcc$hosted() && mcc$entity != null && mcc$entity.isPushable();
    }

    public void applyEntityCollision(Entity other) {
        if (mcc$entity == null || other == null || other.mcc$entity == null) return;
        var host = mcc$host();
        if (host != null) host.mcc$superPush(other.mcc$entity);
        else mcc$entity.push(other.mcc$entity);
    }

    public void onCollideWithPlayer(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
    }

    /** Right-clicking the entity; true when it used the click. */
    public boolean processInitialInteract(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        return false;
    }

    /** The click at a point of the entity, relative to it: an entity of the game answers for itself (an armour stand takes or gives the piece there). */
    public legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult applyPlayerInteraction(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player,
            Vec3d vec, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        if (mcc$entity == null || mcc$host() != null || player == null || player.mcc$player() == null) return legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.PASS;
        var r = mcc$entity.interactAt(player.mcc$player(), new net.minecraft.world.phys.Vec3(vec.x, vec.y, vec.z),
                hand == legacyconnector.v1_12_2.net.minecraft.util.EnumHand.OFF_HAND ? net.minecraft.world.InteractionHand.OFF_HAND : net.minecraft.world.InteractionHand.MAIN_HAND);
        return r.consumesAction() ? legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.SUCCESS
                : r == net.minecraft.world.InteractionResult.FAIL ? legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.FAIL
                : legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.PASS;
    }

    /** The landing after a fall: living entities take damage. Hosts route the modern causeFallDamage here. */
    public void fall(float distance, float damageMultiplier) {
        var host = mcc$host();
        if (host != null) host.mcc$superFall(distance, damageMultiplier);
        else if (mcc$entity != null) mcc$entity.causeFallDamage(distance, damageMultiplier, mcc$entity.damageSources().fall());
    }

    public void onStruckByLightning(legacyconnector.v1_12_2.net.minecraft.entity.effect.EntityLightningBolt bolt) {
        if (mcc$entity == null || !(mcc$entity.level() instanceof net.minecraft.server.level.ServerLevel level)) return;
        net.minecraft.world.entity.LightningBolt modern = bolt != null && bolt.mcc$entity instanceof net.minecraft.world.entity.LightningBolt b ? b : null;
        if (modern == null) {
            modern = net.minecraft.world.entity.EntityType.LIGHTNING_BOLT.create(level);
            if (modern == null) return;
            modern.moveTo(mcc$entity.position());
        }
        var host = mcc$host();
        if (host != null) host.mcc$superThunderHit(level, modern);
        else mcc$entity.thunderHit(level, modern);
    }

    public void onKillEntity(EntityLivingBase victim) {
    }

    public void addTrackingPlayer(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP player) {
    }

    public void removeTrackingPlayer(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP player) {
    }

    public boolean isSpectatedByPlayer(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP player) {
        return true;
    }

    public void playSound(legacyconnector.v1_12_2.net.minecraft.util.SoundEvent sound, float volume, float pitch) {
        var m = mcc$entity;
        if (m == null || sound == null || m.isSilent()) return;
        var world = getEntityWorld();
        if (world != null) world.playSound(null, m.getX(), m.getY(), m.getZ(), sound, getSoundCategory(), volume, pitch);
    }

    public legacyconnector.v1_12_2.net.minecraft.util.SoundCategory getSoundCategory() {
        return mcc$entity == null ? legacyconnector.v1_12_2.net.minecraft.util.SoundCategory.NEUTRAL
                : legacyconnector.v1_12_2.net.minecraft.util.SoundCategory.mcc$of(mcc$entity.getSoundSource());
    }

    protected legacyconnector.v1_12_2.net.minecraft.util.SoundEvent getSwimSound() {
        return org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy(net.minecraft.sounds.SoundEvents.GENERIC_SWIM);
    }

    protected legacyconnector.v1_12_2.net.minecraft.util.SoundEvent getSplashSound() {
        return org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy(net.minecraft.sounds.SoundEvents.GENERIC_SPLASH);
    }

    /** For the hosts (HostForwards1122): the mod's {@code getSplashSound}. */
    public final legacyconnector.v1_12_2.net.minecraft.util.SoundEvent mcc$swimSound() {
        return getSwimSound();
    }

    public final legacyconnector.v1_12_2.net.minecraft.util.SoundEvent mcc$splashSound() {
        return getSplashSound();
    }

    public final boolean mcc$makeFlySound() {
        return makeFlySound();
    }

    public final float mcc$playFlySound(float distance) {
        return playFlySound(distance);
    }

    public final boolean mcc$canTriggerWalking() {
        return canTriggerWalking();
    }

    protected boolean canTriggerWalking() {
        return true;
    }

    /** Where in the portal the entity entered (x along it and y from its top, as fractions) and the portal's facing; teleporters place the arrival by them. */
    protected Vec3d lastPortalVec;
    protected EnumFacing teleportDirection;

    public Vec3d getLastPortalVec() {
        return lastPortalVec;
    }

    public EnumFacing getTeleportDirection() {
        return teleportDirection;
    }

    public void setPortal(BlockPos pos) {
        if (pos == null) return;
        // a class swap's override reached the game's portal call: replay it with the arguments of the dispatch
        var pending = org.kylebeep.legacyconnector.core.swap.PlayerSwapRuntime.pending(mcc$entity, org.kylebeep.legacyconnector.core.swap.SwapSlot.PORTAL);
        if (pending != null && pending[2] instanceof net.minecraft.world.level.block.Portal portal && pending[3] instanceof net.minecraft.core.BlockPos mp) {
            try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(mcc$entity, org.kylebeep.legacyconnector.core.swap.SwapSlot.PORTAL)) {
                mcc$entity.setAsInsidePortal(portal, mp);
            }
            return;
        }
        var m = mcc$entity;
        if (m == null) return;
        if (!m.level().isClientSide() && !m.isOnPortalCooldown() && !pos.equals(mcc$get$lastPortalPos(this))) {
            var portal = legacyconnector.v1_12_2.net.minecraft.init.Blocks.PORTAL.createPatternHelper(mcc$get$world(this), pos);
            boolean alongZ = portal.getForwards().getAxis() == EnumFacing.Axis.X;
            double from = alongZ ? portal.getFrontTopLeft().getZ() : portal.getFrontTopLeft().getX();
            double at = alongZ ? mcc$get$posZ(this) : mcc$get$posX(this);
            boolean backwards = portal.getForwards().rotateY().getAxisDirection() == EnumFacing.AxisDirection.NEGATIVE;
            double top = portal.getFrontTopLeft().getY();
            lastPortalVec = new Vec3d(
                    Math.abs(legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.pct(at - (backwards ? 1 : 0), from, from - portal.getWidth())),
                    legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.pct(mcc$get$posY(this) - 1.0D, top, top - portal.getHeight()), 0.0D);
            teleportDirection = portal.getForwards();
        }
        // the game's own waiting time and journey: a mod's portal block that calls this leads to the nether
        try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(m, org.kylebeep.legacyconnector.core.swap.SwapSlot.PORTAL)) {
            m.setAsInsidePortal((net.minecraft.world.level.block.Portal) net.minecraft.world.level.block.Blocks.NETHER_PORTAL, pos.mcc$modern());
        }
    }

    /** Whether a rider is thrown off when this mount enters water (living mounts only). */
    protected boolean shouldDismountInWater(Entity rider) {
        return this instanceof EntityLivingBase;
    }

    /** The bridge from the host's own block check. */
    public final void mcc$onInsideBlock(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
        onInsideBlock(state);
    }

    /** Called while the entity overlaps a block (vanilla: nothing). */
    protected void onInsideBlock(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
    }

    public int getPortalCooldown() {
        return 300;
    }

    public int getMaxInPortalTime() {
        return 1;
    }

    public int getMaxFallHeight() {
        return 3;
    }

    /** Moves to another dimension (the same position in the target level), returning the entity there. */
    /** To another dimension; that world's own teleporter places the traveller, at a nether portal it finds or builds. */
    public Entity changeDimension(int dimension) {
        var m = mcc$modern();
        var target = m != null && m.level() instanceof net.minecraft.server.level.ServerLevel from ? EntityBridge1122.level(from.getServer(), dimension) : null;
        return changeDimension(dimension, target != null && org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(target)
                instanceof legacyconnector.v1_12_2.net.minecraft.world.WorldServer world ? world.getDefaultTeleporter() : null);
    }

    private Entity mcc$move(int dimension) {
        // Forge 1.12 fired EntityTravelToDimensionEvent from here (and from portals), never from command or transferPlayerToDimension travel
        var outer = org.kylebeep.legacyconnector.v1_12_2.entity.ForgeEvents1122.LEGACY_TRAVEL.get();
        org.kylebeep.legacyconnector.v1_12_2.entity.ForgeEvents1122.LEGACY_TRAVEL.set(Boolean.TRUE);
        try {
            return EntityBridge1122.changeDimension(this, dimension);
        } finally {
            org.kylebeep.legacyconnector.v1_12_2.entity.ForgeEvents1122.LEGACY_TRAVEL.set(outer);
        }
    }

    /** 1.12.2 asked blocks alone (World.collidesWithAnyBlock): neither boats and shulkers nor the world border count. */
    static boolean mcc$meetsNoBlock(net.minecraft.world.level.CollisionGetter level, net.minecraft.world.phys.AABB box) {
        return level.noBlockCollision(null, box);
    }

    /** Stuck in a block: speeds up towards the nearest side with room (1.12.2's rules); false when nothing collides. */
    public boolean pushOutOfBlocks(double x, double y, double z) {
        var m = mcc$entity;
        if (m == null || mcc$meetsNoBlock(m.level(), m.getBoundingBox().deflate(1.0E-7D))) return false;
        var level = m.level();
        var pos = net.minecraft.core.BlockPos.containing(x, y, z);
        double fx = x - pos.getX(), fy = y - pos.getY(), fz = z - pos.getZ();
        var best = net.minecraft.core.Direction.UP;
        double nearest = Double.MAX_VALUE;
        for (var side : new net.minecraft.core.Direction[] {net.minecraft.core.Direction.WEST, net.minecraft.core.Direction.EAST,
                net.minecraft.core.Direction.NORTH, net.minecraft.core.Direction.SOUTH, net.minecraft.core.Direction.UP}) {
            double along = side.getAxis().choose(fx, fy, fz);
            double distance = side.getAxisDirection() == net.minecraft.core.Direction.AxisDirection.POSITIVE ? 1.0D - along : along;
            var next = pos.relative(side);
            if (distance < nearest && !level.getBlockState(next).isCollisionShapeFullBlock(level, next)) {
                nearest = distance;
                best = side;
            }
        }
        double speed = (rand.nextFloat() * 0.2F + 0.1F) * best.getAxisDirection().getStep();
        var v = m.getDeltaMovement();
        m.setDeltaMovement(best.getAxis() == net.minecraft.core.Direction.Axis.X ? speed : v.x * 0.75D,
                best.getAxis() == net.minecraft.core.Direction.Axis.Y ? speed : v.y * 0.75D,
                best.getAxis() == net.minecraft.core.Direction.Axis.Z ? speed : v.z * 0.75D);
        return true;
    }

    // ------------------------------------------------------------------ names and teams

    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent getDisplayName() {
        var m = mcc$entity;
        // the name with its team's colour as codes, the entity in the hover text and its id for a click with shift
        var name = new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString(
                m == null ? getName() : org.kylebeep.legacyconnector.core.LegacyText.of(m.getDisplayName()));
        name.getStyle().setHoverEvent(getHoverEvent());
        name.getStyle().setInsertion(getCachedUniqueIdString());
        return name;
    }

    public boolean hasCustomName() {
        return mcc$entity != null ? mcc$entity.hasCustomName() : !mcc$local_name.isEmpty();
    }

    public String getCustomNameTag() {
        var m = mcc$entity;
        return m == null ? mcc$local_name : m.getCustomName() == null ? "" : m.getCustomName().getString();
    }

    public void setCustomNameTag(String name) {
        // the text it has already, which a mod reads without its colours and its language
        if (mcc$entity != null && mcc$entity.hasCustomName() && getCustomNameTag().equals(name)) return;
        if (mcc$entity != null) mcc$entity.setCustomName(name == null || name.isEmpty() ? null : net.minecraft.network.chat.Component.literal(name));
        else mcc$local_name = name == null ? "" : name;
    }

    public boolean getAlwaysRenderNameTag() {
        return mcc$entity != null ? mcc$entity.isCustomNameVisible() : mcc$local_nameShown;
    }

    public void setAlwaysRenderNameTag(boolean value) {
        if (mcc$entity != null) mcc$entity.setCustomNameVisible(value);
        else mcc$local_nameShown = value;
    }

    public boolean getAlwaysRenderNameTagForRender() {
        return getAlwaysRenderNameTag();
    }

    /**
     * 1.12: {@code isOnScoreboardTeam(other.getTeam())}, so a mod's own {@code getTeam()} override (a mob that names its team without joining
     * it on the scoreboard) decides; the modern rule (owners, raiders) still counts for the game's own entities.
     */
    public boolean isOnSameTeam(Entity other) {
        if (other == null) return false;
        if (isOnScoreboardTeam(other.getTeam())) return true;
        return mcc$entity != null && other.mcc$entity != null && org.kylebeep.legacyconnector.v1_12_2.entity.HostForwards1122.alliedByTheGame(this, other.mcc$entity);
    }

    // ------------------------------------------------------------------ riding

    public boolean isRiding() {
        return mcc$entity != null && mcc$entity.isPassenger();
    }

    public Entity getRidingEntity() {
        var m = mcc$entity;
        if (m == null) return null;
        Entity vehicle = EntityBridge1122.wrap(m.getVehicle());
        int seat = org.kylebeep.legacyconnector.core.host.PartRiding.seat(m);
        if (seat < 0 || vehicle == null) return vehicle;
        var parts = vehicle.mcc$boundParts();
        return seat < parts.size() ? parts.get(seat) : vehicle;
    }

    /** Phantom: the vehicle ({@link #mcc$get$ridingEntity}; the 1.8-1.12 field mods read and write directly). */
    @Deprecated
    public Entity ridingEntity;

    public static Entity mcc$get$ridingEntity(Entity e) {
        return e.getRidingEntity();
    }

    public static void mcc$set$ridingEntity(Entity e, Entity vehicle) {
        var m = e.mcc$entity;
        if (m == null) return;
        if (vehicle == null) {
            m.stopRiding();
            org.kylebeep.legacyconnector.core.host.PartRiding.unseat(m);
        } else if (e.mcc$ridesAsPart(vehicle)) {
            org.kylebeep.legacyconnector.core.host.PartRiding.mount(m, vehicle.mcc$partOwner.mcc$entity, vehicle.mcc$partIndex);
        } else if (vehicle.mcc$entity != null) {
            org.kylebeep.legacyconnector.core.host.PartRiding.unseat(m);
            if (m.getVehicle() != vehicle.mcc$entity) m.startRiding(vehicle.mcc$entity, true);
        }
    }

    /** Phantom: 1.8's single rider ({@link #mcc$get$riddenByEntity}; 1.9 made it a passenger list). */
    @Deprecated
    public Entity riddenByEntity;

    public static Entity mcc$get$riddenByEntity(Entity e) {
        var passengers = e.getPassengers();
        return passengers.isEmpty() ? null : passengers.get(0);
    }

    public static void mcc$set$riddenByEntity(Entity e, Entity rider) {
        var m = e.mcc$entity;
        if (m == null) return;
        if (rider == null) m.ejectPassengers();
        else if (rider.mcc$entity != null && rider.mcc$entity.getVehicle() != m) rider.mcc$entity.startRiding(m, true);
    }

    public Entity getLowestRidingEntity() {
        var m = mcc$entity;
        return m == null ? this : EntityBridge1122.wrap(m.getRootVehicle());
    }

    public boolean isBeingRidden() {
        return !getPassengers().isEmpty();
    }

    public java.util.List<Entity> getPassengers() {
        java.util.List<Entity> out = new java.util.ArrayList<>();
        if (mcc$partOwner != null && mcc$partOwner.mcc$entity != null) {
            var rider = org.kylebeep.legacyconnector.core.host.PartRiding.riderOf(mcc$partOwner.mcc$entity, mcc$partIndex);
            if (rider != null) out.add(EntityBridge1122.wrap(rider));
        }
        var m = mcc$entity;
        if (m != null) for (var p : m.getPassengers()) if (org.kylebeep.legacyconnector.core.host.PartRiding.seat(p) < 0) out.add(EntityBridge1122.wrap(p));
        return out;
    }

    public java.util.Collection<Entity> getRecursivePassengers() {
        java.util.List<Entity> out = new java.util.ArrayList<>();
        var m = mcc$entity;
        if (m != null) m.getIndirectPassengers().forEach(p -> out.add(EntityBridge1122.wrap(p)));
        return out;
    }

    public <T extends Entity> java.util.Collection<T> getRecursivePassengersByType(Class<T> type) {
        java.util.List<T> out = new java.util.ArrayList<>();
        for (Entity e : getRecursivePassengers()) if (type.isInstance(e)) out.add(type.cast(e));
        return out;
    }

    public boolean isPassenger(Entity entity) {
        if (entity == null || entity.mcc$entity == null) return false;
        if (mcc$partOwner != null && mcc$partOwner.mcc$entity != null && entity.mcc$entity.getVehicle() == mcc$partOwner.mcc$entity
                && org.kylebeep.legacyconnector.core.host.PartRiding.seat(entity.mcc$entity) == mcc$partIndex) return true;
        return mcc$entity != null && mcc$entity.hasPassenger(entity.mcc$entity);
    }

    public boolean isRidingSameEntity(Entity other) {
        return getLowestRidingEntity() == other.getLowestRidingEntity();
    }

    public boolean isRidingOrBeingRiddenBy(Entity other) {
        return mcc$entity != null && other != null && other.mcc$entity != null && mcc$entity.hasIndirectPassenger(other.mcc$entity)
                || other != null && other.mcc$entity != null && mcc$entity != null && other.mcc$entity.hasIndirectPassenger(mcc$entity);
    }

    public Entity getControllingPassenger() {
        var m = mcc$entity;
        if (m == null) return null;
        var host = mcc$host(); // a mod's override asking super: the host would ask the override again
        return EntityBridge1122.wrap(host != null ? host.mcc$superControllingPassenger() : m.getControllingPassenger());
    }

    public boolean canPassengerSteer() {
        return mcc$entity != null && mcc$entity.isControlledByLocalInstance();
    }

    /** 1.8: ride the entity, or get off with null. */
    public void mountEntity(Entity vehicle) {
        if (vehicle == null) dismountRidingEntity();
        else startRiding(vehicle);
    }

    public boolean startRiding(Entity vehicle) {
        return startRiding(vehicle, false);
    }

    public boolean startRiding(Entity vehicle, boolean force) {
        var m = mcc$entity;
        if (m == null || vehicle == null) return false;
        if (mcc$ridesAsPart(vehicle)) {
            try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(m, org.kylebeep.legacyconnector.core.swap.SwapSlot.MOUNT)) {
                return org.kylebeep.legacyconnector.core.host.PartRiding.mount(m, vehicle.mcc$partOwner.mcc$entity, vehicle.mcc$partIndex);
            }
        }
        if (vehicle.mcc$entity == null) return false;
        org.kylebeep.legacyconnector.core.host.PartRiding.unseat(m);
        try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(m, org.kylebeep.legacyconnector.core.swap.SwapSlot.MOUNT)) {
            return m.startRiding(vehicle.mcc$entity, force);
        }
    }

    public void dismountRidingEntity() {
        if (mcc$entity == null) return;
        try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(mcc$entity, org.kylebeep.legacyconnector.core.swap.SwapSlot.DISMOUNT)) {
            mcc$entity.stopRiding();
        }
    }

    public void removePassengers() {
        if (mcc$entity != null) mcc$entity.ejectPassengers();
    }

    protected boolean canBeRidden(Entity entity) {
        return mcc$get$rideCooldown(this) <= 0;
    }

    protected boolean canFitPassenger(Entity passenger) {
        return getPassengers().isEmpty();
    }

    /** 1.8: places the rider ({@code riddenByEntity}); a vehicle that overrides it is called in place of 1.12's updatePassenger. */
    public void updateRiderPosition() {
        for (Entity rider : getPassengers()) if (rider != null && rider.mcc$entity != null) mcc$placeRider(rider);
    }

    /** Places a passenger on this entity. Hosts route the modern positionRider here when a mod changes it. */
    public void updatePassenger(Entity passenger) {
        if (passenger == null || passenger.mcc$entity == null) return;
        if (mcc$partOwner != null) { // a part: 1.12.2's placement, no modern seat of its own
            passenger.mcc$entity.setPos(mcc$get$posX(this), mcc$get$posY(this) + getMountedYOffset() + passenger.getYOffset(), mcc$get$posZ(this));
            return;
        }
        if (mcc$entity == null) return;
        if (org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.overrides(getClass(), "updateRiderPosition")) {
            updateRiderPosition(); // 1.8: the vehicle places its rider itself
            return;
        }
        mcc$placeRider(passenger);
    }

    private void mcc$placeRider(Entity passenger) {
        if (mcc$host() != null && this instanceof EntityLivingBase
                || org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.answers(getClass(), "getMountedYOffset")) {
            passenger.mcc$entity.setPos(mcc$entity.getX(), mcc$get$posY(this) + getMountedYOffset() + passenger.getYOffset(), mcc$entity.getZ());
            return;
        }
        var host = mcc$host();
        if (host != null) host.mcc$superPositionRider(passenger.mcc$entity);
        else mcc$entity.positionRider(passenger.mcc$entity);
    }

    /** One tick while riding: the entity's own update, then its vehicle places it. */
    public void updateRidden() {
        var host = mcc$host();
        if (host != null) host.mcc$superRideTick();
        else if (mcc$entity != null) {
            try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(mcc$entity, org.kylebeep.legacyconnector.core.swap.SwapSlot.RIDE)) {
                mcc$entity.rideTick();
            }
        }
    }

    /** A rider turned its view ({@code Entity.turn}): the modern vehicle's own for a view, nothing for a mod's vehicle that does not override it. */
    public void applyOrientationToEntity(Entity passenger) {
        if (mcc$entity != null && !mcc$hosted() && passenger != null && passenger.mcc$entity != null) mcc$entity.onPassengerTurned(passenger.mcc$entity);
    }

    /** Forge: whether the rider is drawn sitting. */
    public boolean shouldRiderSit() {
        return true;
    }

    /** Forge: whether the rider may interact with the world while riding. */
    public boolean canRiderInteract() {
        return false;
    }

    public float getRotationYawHead() {
        return 0.0F;
    }

    public void setRotationYawHead(float yaw) {
    }

    public void setRenderYawOffset(float offset) {
    }

    // ------------------------------------------------------------------ equipment (living entities override)

    public Iterable<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> getHeldEquipment() {
        return java.util.Collections.emptyList();
    }

    public Iterable<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> getArmorInventoryList() {
        return java.util.Collections.emptyList();
    }

    public Iterable<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> getEquipmentAndArmor() {
        java.util.List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> out = new java.util.ArrayList<>();
        getHeldEquipment().forEach(out::add);
        getArmorInventoryList().forEach(out::add);
        return out;
    }

    public void setItemStackToSlot(legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot slot, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
    }

    /**
     * Puts a stack into slot {@code slot} in the numbering of {@code /replaceitem} (0-35 inventory, 98-99 hands, 100-103 armour, 200+ ender
     * chest, 300+ villager, 400+ horse chest); false when the entity has no such slot. The modern game uses the same numbering for its slots.
     */
    public boolean replaceItemInInventory(int slot, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        var m = mcc$entity;
        if (m == null) return false;
        return m.getSlot(slot).set(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(
                stack == null ? legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY : stack));
    }

    /** Forge: the stack picking this entity gives (middle click), or empty. */
    public legacyconnector.v1_12_2.net.minecraft.item.ItemStack getPickedResult(legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult target) {
        if (mcc$entity == null) return legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY;
        var host = mcc$host(); // a mod's override asking super: the host would ask the override again
        var picked = host != null ? host.mcc$superPickResult() : mcc$entity.getPickResult();
        return picked == null ? legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY : org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(picked);
    }

    // ------------------------------------------------------------------ drops

    public legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem dropItem(legacyconnector.v1_12_2.net.minecraft.item.Item item, int size) {
        return dropItemWithOffset(item, size, 0.0F);
    }

    public legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem dropItemWithOffset(legacyconnector.v1_12_2.net.minecraft.item.Item item, int size,
            float offsetY) {
        return entityDropItem(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(item, size, 0), offsetY);
    }

    /**
     * Drops a stack at the entity. While Forge's capture is on (legacy captureDrops, or the modern death-drop capture of the host) it
     * is collected instead of spawned.
     */
    public legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem entityDropItem(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack, float offsetY) {
        World w = mcc$get$world(this);
        if (stack == null || stack.isEmpty()) return null;
        var item = new legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem(w, mcc$x(), mcc$y() + offsetY, mcc$z(), stack);
        item.setDefaultPickupDelay();
        if (captureDrops) {
            capturedDrops.add(item);
        } else if (mcc$entity != null && mcc$entity.captureDrops() != null && item.mcc$entity instanceof net.minecraft.world.entity.item.ItemEntity ie) {
            mcc$entity.captureDrops().add(ie);
        } else if (w != null && !w.isRemote) {
            EntityBridge1122.spawn(w, item);
        }
        // a client gets the item too (mods push what they dropped), it only stays out of the world: the server's item is the one that is seen
        return item;
    }

    // ------------------------------------------------------------------ an entity as a command sender

    @Override
    public boolean canUseCommand(int permLevel, String commandName) {
        return true;
    }

    @Override
    public BlockPos getPosition() {
        if (mcc$entity == null) return new BlockPos(mcc$local_posX, mcc$local_posY + 0.5D, mcc$local_posZ);
        // half a block up, as 1.8 to 1.12.2 answered it (an entity in the upper half of a block is in the one above)
        return mcc$blockAt(mcc$entity.getX(), mcc$entity.getY(), mcc$entity.getZ());
    }

    static BlockPos mcc$blockAt(double x, double y, double z) {
        return new BlockPos(net.minecraft.util.Mth.floor(x), net.minecraft.util.Mth.floor(y + 0.5D), net.minecraft.util.Mth.floor(z));
    }

    @Override
    public Vec3d getPositionVector() {
        if (mcc$entity == null) return new Vec3d(mcc$local_posX, mcc$local_posY, mcc$local_posZ);
        return new Vec3d(mcc$entity.getX(), mcc$entity.getY(), mcc$entity.getZ());
    }

    @Override
    public World getEntityWorld() {
        return mcc$get$world(this);
    }

    @Override
    public Entity getCommandSenderEntity() {
        return this;
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer getServer() {
        return legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer.mcc$instance();
    }

    @Override
    public void sendMessage(legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent component) {
    }

    /** Adds this entity's type, id, name, position and motion to a crash report section. */
    public void addEntityCrashInfo(legacyconnector.v1_12_2.net.minecraft.crash.CrashReportCategory category) {
        category.addCrashSection("Entity Type", getEntityString() + " (" + getClass().getCanonicalName() + ")");
        category.addCrashSection("Entity ID", getEntityId());
        category.addCrashSection("Entity Name", getName());
        category.addCrashSection("Entity's Exact location", String.format(java.util.Locale.ROOT, "%.2f, %.2f, %.2f", mcc$x(), mcc$y(), mcc$z()));
        category.addCrashSection("Entity's Momentum", String.format(java.util.Locale.ROOT, "%.2f, %.2f, %.2f", mcc$get$motionX(this), mcc$get$motionY(this),
                mcc$get$motionZ(this)));
    }


    /** The scoreboard team the entity is on (area F), or null. */
    public legacyconnector.v1_12_2.net.minecraft.scoreboard.Team getTeam() {
        var team = mcc$entity == null ? null : mcc$entity.getTeam();
        return team instanceof net.minecraft.world.scores.PlayerTeam p ? legacyconnector.v1_12_2.net.minecraft.scoreboard.ScorePlayerTeam.mcc$of(p) : null;
    }

    public static float mcc$get$distanceWalkedOnStepModified(Entity e) {
        var m = e.mcc$entity;
        return m != null ? m.moveDist : e.mcc$local_distanceWalkedOnStepModified;
    }

    public static int mcc$get$nextStepDistance(Entity e) {
        return e.mcc$entity instanceof org.kylebeep.legacyconnector.mixin.EntityNextStepAccess step ? (int) step.legacyconnector$nextStep() : e.mcc$local_nextStepDistance;
    }

    public static void mcc$set$nextStepDistance(Entity e, int v) {
        if (e.mcc$entity instanceof org.kylebeep.legacyconnector.mixin.EntityNextStepAccess step) step.legacyconnector$nextStep(v);
        else e.mcc$local_nextStepDistance = v;
    }

    public static void mcc$set$distanceWalkedOnStepModified(Entity e, float v) {
        var m = e.mcc$entity;
        if (m != null) m.moveDist = v;
        else e.mcc$local_distanceWalkedOnStepModified = v;
    }

    /**
     * Forge: moves to another dimension and lets the teleporter place the entity there.
     */
    public Entity changeDimension(int dimension, legacyconnector.v1_12_2.net.minecraftforge.common.util.ITeleporter teleporter) {
        Entity[] arrived = new Entity[1];
        org.kylebeep.legacyconnector.v1_12_2.bridge.Travel1122.run(() -> arrived[0] = mcc$travelAndPlace(dimension, teleporter));
        return arrived[0];
    }

    private Entity mcc$travelAndPlace(int dimension, legacyconnector.v1_12_2.net.minecraftforge.common.util.ITeleporter teleporter) {
        float yaw = mcc$get$rotationYaw(this);
        var m = mcc$modern();
        if (teleporter == null || m == null || !(m.level() instanceof net.minecraft.server.level.ServerLevel from)) return mcc$move(dimension);
        var target = EntityBridge1122.level(from.getServer(), dimension);
        // to the End the move itself ends on its platform, and out of it the game's own teleporter was not asked
        if (teleporter.isVanilla() && (target == null || target == from || from.dimension() == net.minecraft.world.level.Level.END
                || target.dimension() == net.minecraft.world.level.Level.END)) return mcc$move(dimension);
        Entity[] moved = new Entity[1];
        // a player whose travel was refused is answered too (Forge returned the player), and is not placed
        org.kylebeep.legacyconnector.core.LegacyTravel.<net.minecraft.world.entity.Entity, net.minecraft.world.level.Level>go(target,
                net.minecraft.world.entity.Entity::level, () -> {
                    moved[0] = mcc$move(dimension);
                    return moved[0] == null ? null : moved[0].mcc$modern();
                }, mm -> {
                    try {
                        legacyconnector.v1_12_2.net.minecraft.world.Teleporter.mcc$place(teleporter, mcc$get$world(moved[0]), moved[0], yaw);
                    } catch (RuntimeException | LinkageError e) {
                        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Entities").warn("Teleporter {} failed to place {}: {}", teleporter.getClass().getName(),
                                moved[0], e.toString());
                    }
                }, org.kylebeep.legacyconnector.v1_12_2.bridge.Travel1122::syncPosition);
        return moved[0];
    }

    /** How much this entity, as the exploder, lets a block resist (the block's own resistance). */
    public float getExplosionResistance(legacyconnector.v1_12_2.net.minecraft.world.Explosion explosion, World world, BlockPos pos,
            legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
        float own = state == null ? 0.0F : state.getBlock().getExplosionResistance(this);
        // a game entity (a TNT cart, a wither skull) answers with its own modern rule
        var modern = mcc$explosionAsk(explosion, state);
        if (modern == null) return own;
        var p = new net.minecraft.core.BlockPos(pos.getX(), pos.getY(), pos.getZ());
        return mcc$entity.getBlockExplosionResistance(modern.explosion, mcc$entity.level(), p, modern.state, modern.state.getFluidState(), own);
    }

    public boolean canExplosionDestroyBlock(legacyconnector.v1_12_2.net.minecraft.world.Explosion explosion, World world, BlockPos pos,
            legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, float power) {
        var modern = mcc$explosionAsk(explosion, state);
        return modern == null || mcc$entity.shouldBlockExplode(modern.explosion, mcc$entity.level(), new net.minecraft.core.BlockPos(pos.getX(), pos.getY(), pos.getZ()),
                modern.state, power);
    }

    private record ExplosionAsk(net.minecraft.world.level.Explosion explosion, net.minecraft.world.level.block.state.BlockState state) {
    }

    /** The modern explosion and state to ask a game entity (not a legacy mod's, whose answer this is) about; null when there is none. */
    private ExplosionAsk mcc$explosionAsk(legacyconnector.v1_12_2.net.minecraft.world.Explosion explosion,
            legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
        if (mcc$entity == null || mcc$hosted() || explosion == null || state == null) return null;
        try {
            var modern = explosion.mcc$modern();
            var block = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toModern(state);
            return modern == null || block == null ? null : new ExplosionAsk(modern, block);
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** Whether the entity is put at its position once more after its own data was read (the hanging ones place themselves while reading). */
    protected boolean shouldSetPosAfterLoading() {
        return true;
    }

    public final boolean mcc$setsPosAfterLoading() {
        return shouldSetPosAfterLoading();
    }

    /** Forge: whether this entity counts as the creature type (spawn caps skip persistent mobs when {@code forSpawnCount}). */
    public boolean isCreatureType(EnumCreatureType type, boolean forSpawnCount) {
        if (type == null) return false;
        if (forSpawnCount && this instanceof EntityLiving l && l.isNoDespawnRequired()) return false;
        // one of the game's four types (a type a mod added is told by its class alone)
        if (type.ordinal() < 4 && mcc$entity != null && org.kylebeep.legacyconnector.core.MobKinds.view(getClass())) {
            return org.kylebeep.legacyconnector.core.MobKinds.counts(org.kylebeep.legacyconnector.v1_12_2.bridge.Spawns1122.mobCategory(type),
                    mcc$entity.getClassification(forSpawnCount));
        }
        return type.getCreatureClass().isAssignableFrom(getClass());
    }

    public legacyconnector.v1_12_2.net.minecraft.block.material.EnumPushReaction getPushReaction() {
        var m = mcc$entity;
        if (m == null) return legacyconnector.v1_12_2.net.minecraft.block.material.EnumPushReaction.NORMAL;
        return switch (m.getPistonPushReaction()) {
            case DESTROY -> legacyconnector.v1_12_2.net.minecraft.block.material.EnumPushReaction.DESTROY;
            case BLOCK -> legacyconnector.v1_12_2.net.minecraft.block.material.EnumPushReaction.BLOCK;
            case IGNORE -> legacyconnector.v1_12_2.net.minecraft.block.material.EnumPushReaction.IGNORE;
            case PUSH_ONLY -> legacyconnector.v1_12_2.net.minecraft.block.material.EnumPushReaction.PUSH_ONLY;
            default -> legacyconnector.v1_12_2.net.minecraft.block.material.EnumPushReaction.NORMAL;
        };
    }

    /** The yaw after a structure rotation (verbatim 1.12). */
    public float getRotatedYaw(legacyconnector.v1_12_2.net.minecraft.util.Rotation rotation) {
        float f = net.minecraft.util.Mth.wrapDegrees(mcc$get$rotationYaw(this));
        return switch (rotation) {
            case CLOCKWISE_180 -> f + 180.0F;
            case COUNTERCLOCKWISE_90 -> f + 270.0F;
            case CLOCKWISE_90 -> f + 90.0F;
            default -> f;
        };
    }

    /** The yaw after a structure mirror (verbatim 1.12). */
    public float getMirroredYaw(legacyconnector.v1_12_2.net.minecraft.util.Mirror mirror) {
        float f = net.minecraft.util.Mth.wrapDegrees(mcc$get$rotationYaw(this));
        return switch (mirror) {
            case LEFT_RIGHT -> -f;
            case FRONT_BACK -> 180.0F - f;
            default -> f;
        };
    }

    /** Forge: called when the entity is added to a world (hosts call it for mod entities). */
    public void onAddedToWorld() {
    }

    /** Forge: called when the entity is removed from its world. */
    public void onRemovedFromWorld() {
    }

    public boolean isAddedToWorld() {
        return mcc$ownPlace != null || mcc$entity != null && mcc$entity.isAddedToLevel();
    }

    /**
     * Takes {@code passenger} off this entity. The game clears the rider's vehicle first and then has the vehicle drop it from its riders, which is when
     * an override that calls this default arrives here: the list entry has to go now, or the rider stays listed and mounting it later closes a circle.
     */
    protected void removePassenger(Entity passenger) {
        if (passenger == null || passenger.mcc$entity == null || mcc$entity == null) return;
        if (passenger.mcc$entity.getVehicle() == mcc$entity) {
            passenger.mcc$entity.stopRiding();
        } else if (MCC$REMOVE_PASSENGER != null && mcc$entity.hasPassenger(passenger.mcc$entity)) {
            try {
                MCC$REMOVE_PASSENGER.invoke(mcc$entity, passenger.mcc$entity);
            } catch (ReflectiveOperationException e) {
                // the host drops a rider that is still listed (HostForwards1122.leftOver)
            }
        }
    }

    /** For the hosts (HostForwards1122): the protected methods a mod may override. */
    public final void mcc$doBlockCollisions() {
        doBlockCollisions();
    }

    public final boolean mcc$canBeRidden(Entity vehicle) {
        return canBeRidden(vehicle);
    }

    public final boolean mcc$canFitPassenger(Entity passenger) {
        return canFitPassenger(passenger);
    }

    public final void mcc$addPassenger(Entity passenger) {
        addPassenger(passenger);
    }

    public final void mcc$removePassenger(Entity passenger) {
        removePassenger(passenger);
    }

    public final boolean mcc$shouldDismountInWater(Entity rider) {
        return shouldDismountInWater(rider);
    }

    /** Whether the bounding box moved by the offset would be free of blocks and liquids. */
    public boolean isOffsetPositionInLiquid(double x, double y, double z) {
        return mcc$entity != null && mcc$entity.isFree(x, y, z);
    }

    /** Lets every block the bounding box touches act on this entity (cobwebs, pressure plates, portals, fire). */
    protected void doBlockCollisions() {
        var m = mcc$entity;
        if (m == null) return;
        var level = m.level();
        var box = m.getBoundingBox();
        var min = net.minecraft.core.BlockPos.containing(box.minX + 0.001D, box.minY + 0.001D, box.minZ + 0.001D);
        var max = net.minecraft.core.BlockPos.containing(box.maxX - 0.001D, box.maxY - 0.001D, box.maxZ - 0.001D);
        if (!level.hasChunksAt(min, max)) return;
        for (var pos : net.minecraft.core.BlockPos.betweenClosed(min, max)) {
            var state = level.getBlockState(pos);
            try {
                state.entityInside(level, pos.immutable(), m);
                if (org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesMore1122.INSIDE_BLOCK.listed()) {
                    org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesMore1122.insideBlock(m, pos);
                }
                onInsideBlock(org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(state));
            } catch (RuntimeException e) {
                // a block reacting to an entity must not stop the legacy update
            }
        }
    }

    /** 1.12: an entity's NBT that ignores what an item carried for it (item frames, minecarts and falling blocks say true). */
    public boolean ignoreItemEntityData() {
        return false;
    }

    public boolean isOutsideBorder() {
        var m = mcc$entity;
        return m != null ? !m.level().getWorldBorder().isWithinBounds(m.getBoundingBox()) : mcc$outsideBorder;
    }

    public void setOutsideBorder(boolean outside) {
        mcc$outsideBorder = outside;
    }

    /**
     * Phantom: the flown distance at which the entity flaps again. Of the game's entities parrots and chickens keep one; for the others it stays
     * at the 1 it had in 1.12.2 for everything that does not flap.
     */
    @Deprecated
    public float nextFlap;
    private float mcc$local_nextFlap = 1.0F;

    private static org.kylebeep.legacyconnector.v1_12_2.entity.ModernField1122 mcc$nextFlapOf(Entity e) {
        return e.mcc$entity instanceof net.minecraft.world.entity.animal.Parrot ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.PARROT_NEXT_FLAP
                : e.mcc$entity instanceof net.minecraft.world.entity.animal.Chicken ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.CHICKEN_NEXT_FLAP : null;
    }

    public static float mcc$get$nextFlap(Entity e) {
        var f = mcc$nextFlapOf(e);
        return f != null ? f.getFloat(e.mcc$entity) : e.mcc$local_nextFlap;
    }

    public static void mcc$set$nextFlap(Entity e, float v) {
        var f = mcc$nextFlapOf(e);
        if (f != null) f.set(e.mcc$entity, v);
        else e.mcc$local_nextFlap = v;
    }

    /** 1.12's elytra-style flying sound: whether this entity makes one (none by default). */
    protected boolean makeFlySound() {
        return false;
    }

    /** 1.12's flying sound hook: the fly-sound volume for the last one (none by default). */
    protected float playFlySound(float p_191954_1_) {
        return 0.0F;
    }

    /** Plays the step sound of the block walked on (snow layers on top count as snow). */
    public final void mcc$playStepSound(BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.Block block) {
        playStepSound(pos, block);
    }

    protected void playStepSound(BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.Block block) {
        var m = mcc$entity;
        if (m == null || pos == null) return;
        var level = m.level();
        var modernPos = pos.mcc$modern();
        boolean snow = level.getBlockState(modernPos.above()).is(net.minecraft.world.level.block.Blocks.SNOW);
        var state = snow ? level.getBlockState(modernPos.above()) : level.getBlockState(modernPos);
        if (!snow && block != null) {
            // a mod may name another block than the one there: the sound is that block's
            World world = mcc$get$world(this);
            var here = world.getBlockState(pos);
            if (here.getBlock() != block) {
                if (block.getDefaultState().getMaterial().isLiquid()) return;
                var own = block.getSoundType(here, world, pos, this);
                playSound(own.getStepSound(), own.getVolume() * 0.15F, own.getPitch());
                return;
            }
        }
        if (state.isAir() || state.liquid()) return;
        var sound = state.getSoundType(level, modernPos, m);
        m.playSound(sound.getStepSound(), sound.getVolume() * 0.15F, sound.getPitch());
    }

    /** Copies everything but the dimension from the entity this one replaces (dimension travel). */
    public void copyDataFromOld(Entity old) {
        if (old == null) return;
        if (!mcc$dataCopied) {
            NBTTagCompound tag = old.writeToNBT(new NBTTagCompound());
            tag.removeTag("Dimension");
            readFromNBT(tag);
        }
        mcc$set$timeUntilPortal(this, mcc$get$timeUntilPortal(old));
        mcc$copyPortal(old);
    }

    private boolean mcc$dataCopied;

    /**
     * The game has copied the stored data into this copy in another dimension: a mod's own {@code copyDataFromOld}, which takes over what is not
     * stored, is still asked, and the copy it asks of this class does not read the data a second time.
     */
    public final void mcc$travelledFrom(Entity old) {
        if (!org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.overrides(getClass(), "copyDataFromOld", Entity.class)) {
            mcc$copyPortal(old);
            return;
        }
        mcc$dataCopied = true;
        try {
            copyDataFromOld(old);
        } finally {
            mcc$dataCopied = false;
        }
    }

    /** Where and which way it went into a portal: the teleporter at the other end reads that from the copy that arrives. */
    public final void mcc$copyPortal(Entity old) {
        mcc$set$lastPortalPos(this, mcc$get$lastPortalPos(old));
        lastPortalVec = old.lastPortalVec;
        teleportDirection = old.teleportDirection;
    }

    /** After a hit: the target's thorns and the attacker's weapon enchantments act (the modern post-attack enchantment effects). */
    protected void applyEnchantments(EntityLivingBase attacker, Entity target) {
        if (attacker == null || target == null || attacker.mcc$entity == null || target.mcc$entity == null) return;
        if (!(attacker.mcc$entity.level() instanceof net.minecraft.server.level.ServerLevel sl)) return;
        var source = attacker.mcc$entity instanceof net.minecraft.world.entity.player.Player p ? sl.damageSources().playerAttack(p)
                : sl.damageSources().mobAttack((net.minecraft.world.entity.LivingEntity) attacker.mcc$entity);
        net.minecraft.world.item.enchantment.EnchantmentHelper.doPostAttackEffects(sl, target.mcc$entity, source);
    }

    /** Gives the killer score for a kill (the modern scoreboard criteria). */
    public void awardKillScore(Entity killed, int score, legacyconnector.v1_12_2.net.minecraft.util.DamageSource source) {
        var m = mcc$entity;
        if (m == null || killed == null || killed.mcc$entity == null) return;
        m.awardKillScore(killed.mcc$entity, score, source == null ? m.damageSources().generic() : source.mcc$modern(m.level()));
    }

    private boolean mcc$outsideBorder;
    private float mcc$local_distanceWalkedOnStepModified;

    // ------------------------------------------------------------------ 1.12 helpers subclasses call

    /** The chat hover of the entity: its type, uuid and name (as 1.12's SHOW_ENTITY hover). */
    protected legacyconnector.v1_12_2.net.minecraft.util.text.event.HoverEvent getHoverEvent() {
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        var m = mcc$entity;
        tag.putString("id", m != null ? m.getStringUUID() : getUniqueID().toString());
        if (m != null) tag.putString("type", net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(m.getType()).toString());
        tag.putString("name", getName());
        return new legacyconnector.v1_12_2.net.minecraft.util.text.event.HoverEvent(legacyconnector.v1_12_2.net.minecraft.util.text.event.HoverEvent.Action.SHOW_ENTITY,
                new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString(tag.toString()));
    }

    /** Sprinting particles: block dust of the block under the entity. */
    public void spawnRunningParticles() {
        if (isSprinting() && !isInWater()) createRunningParticles();
    }

    protected void createRunningParticles() {
        var m = mcc$entity;
        if (m == null || !m.level().isClientSide()) return;
        var below = net.minecraft.core.BlockPos.containing(m.getX(), m.getY() - 0.2D, m.getZ());
        var state = m.level().getBlockState(below);
        if (state.getRenderShape() == net.minecraft.world.level.block.RenderShape.INVISIBLE) return;
        var random = m.getRandom();
        float w = m.getBbWidth();
        m.level().addParticle(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, state).setPos(below),
                m.getX() + (random.nextDouble() - 0.5D) * w, m.getBoundingBox().minY + 0.1D, m.getZ() + (random.nextDouble() - 0.5D) * w,
                -m.getDeltaMovement().x * 4.0D, 1.5D, -m.getDeltaMovement().z * 4.0D);
    }

    /** Fall bookkeeping after a move: landing hands the fall to the block below, falling adds to the fall distance. */
    public final void mcc$updateFallState(double y, boolean onGroundIn, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        updateFallState(y, onGroundIn, state, pos);
    }

    protected void updateFallState(double y, boolean onGroundIn, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        if (onGroundIn) {
            float fall = mcc$get$fallDistance(this);
            if (fall > 0.0F && state != null && mcc$world() != null) state.getBlock().onFallenUpon(mcc$world(), pos, this, fall);
            mcc$set$fallDistance(this, 0.0F);
        } else if (y < 0.0D) {
            mcc$set$fallDistance(this, (float) (mcc$get$fallDistance(this) - y));
        }
    }

    protected void decrementTimeUntilPortal() {
        int t = mcc$get$timeUntilPortal(this);
        if (t > 0) mcc$set$timeUntilPortal(this, t - 1);
    }

    private static final java.lang.reflect.Method MCC$ADD_PASSENGER = mcc$method(net.minecraft.world.entity.Entity.class, "addPassenger",
            net.minecraft.world.entity.Entity.class);

    private static final java.lang.reflect.Method MCC$REMOVE_PASSENGER = mcc$method(net.minecraft.world.entity.Entity.class, "removePassenger",
            net.minecraft.world.entity.Entity.class);

    /** A modern method by its (official) name, or null. */
    public static java.lang.reflect.Method mcc$method(Class<?> owner, String name, Class<?>... params) {
        try {
            return net.neoforged.fml.util.ObfuscationReflectionHelper.findMethod(owner, name, params);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Adds a rider to this entity's passengers (what startRiding calls on the vehicle). */
    protected void addPassenger(Entity passenger) {
        var m = mcc$entity;
        if (m == null || passenger == null || passenger.mcc$entity == null || MCC$ADD_PASSENGER == null) return;
        try {
            MCC$ADD_PASSENGER.invoke(m, passenger.mcc$entity);
        } catch (ReflectiveOperationException e) {
            // not added
        }
    }

    /** Set by {@link #setPositionAndUpdate}: the entity was put somewhere and its place has to be told at once. */
    private boolean mcc$positionDirty;

    /** Whether the entity was put somewhere with {@link #setPositionAndUpdate} since this was asked last. */
    public boolean setPositionNonDirty() {
        boolean dirty = mcc$positionDirty;
        mcc$positionDirty = false;
        return dirty;
    }

    private legacyconnector.v1_12_2.net.minecraft.command.CommandResultStats mcc$cmdResultStats;

    /** The scoreboard targets commands run by or on this entity write their results to (1.12's {@code /stats}). */
    public legacyconnector.v1_12_2.net.minecraft.command.CommandResultStats getCommandStats() {
        if (mcc$cmdResultStats == null) mcc$cmdResultStats = new legacyconnector.v1_12_2.net.minecraft.command.CommandResultStats();
        return mcc$cmdResultStats;
    }

    /** Takes over the {@code /stats} targets of another entity (used when an entity is copied or recreated). */
    public void setCommandStats(Entity entityIn) {
        if (entityIn == null) return;
        getCommandStats().addAllStats(entityIn.getCommandStats());
    }

    /** The entity's rotation as (pitch, yaw). */
    public legacyconnector.v1_12_2.net.minecraft.util.math.Vec2f getPitchYaw() {
        return new legacyconnector.v1_12_2.net.minecraft.util.math.Vec2f(mcc$get$rotationPitch(this), mcc$get$rotationYaw(this));
    }

    /** Whether a player riding this entity turns to face its heading (boats do, everything else keeps looking where the player looks). */
    public boolean shouldRiderFaceForward(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        return this instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat;
    }

    /** Whether the entity is on this scoreboard team. */
    public boolean isOnScoreboardTeam(legacyconnector.v1_12_2.net.minecraft.scoreboard.Team team) {
        var own = getTeam();
        return own != null && own.isSameTeam(team);
    }

    /** Phantom: the collision box ({@link #getEntityBoundingBox()}); writing it moves the box, not the position, as in 1.12.2. */
    @Deprecated
    public AxisAlignedBB boundingBox;

    public static AxisAlignedBB mcc$get$boundingBox(Entity e) {
        return e.getEntityBoundingBox();
    }

    public static void mcc$set$boundingBox(Entity e, AxisAlignedBB box) {
        e.setEntityBoundingBox(box);
    }

    /** 1.8: plays a sound by its name. */
    public void playSound(String name, float volume, float pitch) {
        org.kylebeep.legacyconnector.v1_8_9.bridge.Redirects189.playSound(this, name, volume, pitch);
    }



    /** 1.8: the numbered view of the data manager. */
    public DataWatcher getDataWatcher() {
        return org.kylebeep.legacyconnector.v1_8_9.bridge.Redirects189.dataWatcher(this);
    }

    private long mcc$local_serverPosX, mcc$local_serverPosY, mcc$local_serverPosZ;

    public static long mcc$get$serverPosX(Entity e) {
        return (e.mcc$entity == null ? e.mcc$local_serverPosX : org.kylebeep.legacyconnector.core.SentPosition.get(e.mcc$entity, 0, 4096));
    }

    public static void mcc$set$serverPosX(Entity e, long v) {
        if (e.mcc$entity == null) e.mcc$local_serverPosX = v;
        else org.kylebeep.legacyconnector.core.SentPosition.set(e.mcc$entity, 0, 4096, v);
    }

    public static long mcc$get$serverPosY(Entity e) {
        return (e.mcc$entity == null ? e.mcc$local_serverPosY : org.kylebeep.legacyconnector.core.SentPosition.get(e.mcc$entity, 1, 4096));
    }

    public static void mcc$set$serverPosY(Entity e, long v) {
        if (e.mcc$entity == null) e.mcc$local_serverPosY = v;
        else org.kylebeep.legacyconnector.core.SentPosition.set(e.mcc$entity, 1, 4096, v);
    }

    public static long mcc$get$serverPosZ(Entity e) {
        return (e.mcc$entity == null ? e.mcc$local_serverPosZ : org.kylebeep.legacyconnector.core.SentPosition.get(e.mcc$entity, 2, 4096));
    }

    public static void mcc$set$serverPosZ(Entity e, long v) {
        if (e.mcc$entity == null) e.mcc$local_serverPosZ = v;
        else org.kylebeep.legacyconnector.core.SentPosition.set(e.mcc$entity, 2, 4096, v);
    }

    /** Gives the entity a new number of its own. */
    public final void resetEntityId() {
        int id = org.kylebeep.legacyconnector.core.EntityNumbers.next();
        if (mcc$entity == null) mcc$localId = id;
        else mcc$entity.setId(id);
    }
}
