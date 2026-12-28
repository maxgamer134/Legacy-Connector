package legacyconnector.v1_12_2.net.minecraft.entity.projectile;

import legacyconnector.v1_12_2.net.minecraft.block.BlockLiquid;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper;
import legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/**
 * 1.12.2 fishing bobber: a view of the modern one (angler, hooked entity, reeling in). {@code new EntityFishHook(world, player)} is a modern
 * bobber of that player. A mod's own subclass has no modern bobber behind it: it flies, floats, hooks and catches here, as the original did.
 */
public class EntityFishHook extends Entity {
    /** Vanilla's hooked-entity key (entity id + 1, 0 for none): the modern hook's hooked entity. */
    public static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Integer> DATA_HOOKED_ENTITY = org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.of(6, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, EntityFishHook.class,
            net.minecraft.world.entity.projectile.FishingHook.class, 0, e -> {
        var h = e.mcc$hook();
        return h == null || h.getHookedIn() == null ? 0 : h.getHookedIn().getId() + 1;
    }, null);

    /** 1.8's lists of catches; phantoms, as the items they hold are not there yet when this class loads ({@code FishingHooks.mcc$vanilla}). */
    @Deprecated
    public static java.util.List<legacyconnector.v1_12_2.net.minecraft.util.WeightedRandomFishable> JUNK, TREASURE, FISH;

    public static java.util.List<legacyconnector.v1_12_2.net.minecraft.util.WeightedRandomFishable> mcc$get$JUNK() {
        return legacyconnector.v1_12_2.net.minecraftforge.common.FishingHooks.mcc$vanilla(0);
    }

    public static java.util.List<legacyconnector.v1_12_2.net.minecraft.util.WeightedRandomFishable> mcc$get$TREASURE() {
        return legacyconnector.v1_12_2.net.minecraftforge.common.FishingHooks.mcc$vanilla(1);
    }

    public static java.util.List<legacyconnector.v1_12_2.net.minecraft.util.WeightedRandomFishable> mcc$get$FISH() {
        return legacyconnector.v1_12_2.net.minecraftforge.common.FishingHooks.mcc$vanilla(2);
    }

    /** 1.8: the ticks the bobber still shakes after it hit a block (gone since 1.9): the own value of a mod's hook, 0 for the game's. */
    public int shake;
    @Deprecated
    public boolean inGround;
    private boolean mcc$local_inGround;
    @Deprecated
    public int ticksInGround;
    private int mcc$local_ticksInGround;
    /** Ticks in flight: the modern hook does not count them, so this is the layer's own counter. */
    public int ticksInAir;
    @Deprecated
    public int ticksCatchable;
    private int mcc$local_ticksCatchable;
    @Deprecated
    public EntityPlayer angler;
    @Deprecated
    public Entity caughtEntity;
    private EntityPlayer mcc$angler;
    /** What a mod's own hook has caught hold of (the game's keeps that itself). */
    private Entity mcc$caught;
    private int mcc$luck;
    private int mcc$lureSpeed;
    /** A mod's own hook: ticks until a fish comes near, and until one that swims towards it bites. */
    private int ticksCaughtDelay;
    private int ticksCatchableDelay;
    private float fishApproachAngle;

    public EntityFishHook(World world, EntityPlayer player) {
        super(world);
        mcc$init(player);
        var h = mcc$hook();
        if (h == null) mcc$throw();
        else if (player != null && player.mcc$entity != null) mcc$shoot(h, player.mcc$entity);
    }

    private void mcc$init(EntityPlayer player) {
        mcc$kindSize(0.25F, 0.25F);
        ignoreFrustumCheck = true;
        mcc$angler = player;
        var h = mcc$hook();
        if (h != null) {
            if (player != null && player.mcc$entity != null) h.setOwner(player.mcc$entity);
        } else if (player != null) EntityPlayer.mcc$set$fishEntity(player, this);
    }

    /**
     * 1.12's constructor also cast the hook (init and shoot): at the angler's eyes, thrown along the look. Without it the hook was made at 0, 0, 0
     * standing still, and the game discarded it on its first tick as too far from its owner: a mod's rod (its own ItemFishingRod subclass making
     * {@code new EntityFishHook(world, player)}) cast nothing. The same throw as the game's own constructor.
     */
    private static void mcc$shoot(net.minecraft.world.entity.projectile.FishingHook h, net.minecraft.world.entity.Entity angler) {
        float pitch = angler.getXRot();
        float yaw = angler.getYRot();
        float cosYaw = net.minecraft.util.Mth.cos(-yaw * (float) (Math.PI / 180.0) - (float) Math.PI);
        float sinYaw = net.minecraft.util.Mth.sin(-yaw * (float) (Math.PI / 180.0) - (float) Math.PI);
        float cosPitch = -net.minecraft.util.Mth.cos(-pitch * (float) (Math.PI / 180.0));
        float sinPitch = net.minecraft.util.Mth.sin(-pitch * (float) (Math.PI / 180.0));
        h.snapTo(angler.getX() - sinYaw * 0.3, angler.getEyeY(), angler.getZ() - cosYaw * 0.3, yaw, pitch);
        var v = new net.minecraft.world.phys.Vec3(-sinYaw, net.minecraft.util.Mth.clamp(-(sinPitch / cosPitch), -5.0F, 5.0F), -cosYaw);
        double len = v.length();
        var r = h.getRandom();
        v = v.multiply(0.6 / len + r.triangle(0.5, 0.0103365), 0.6 / len + r.triangle(0.5, 0.0103365), 0.6 / len + r.triangle(0.5, 0.0103365));
        h.setDeltaMovement(v);
        h.setYRot((float) (net.minecraft.util.Mth.atan2(v.x, v.z) * 180.0F / (float) Math.PI));
        h.setXRot((float) (net.minecraft.util.Mth.atan2(v.y, v.horizontalDistance()) * 180.0F / (float) Math.PI));
        h.yRotO = h.getYRot();
        h.xRotO = h.getXRot();
    }

    public EntityFishHook(World world, EntityPlayer player, double x, double y, double z) {
        super(world);
        mcc$init(player);
        setPosition(x, y, z);
        mcc$set$prevPosX(this, mcc$x());
        mcc$set$prevPosY(this, mcc$y());
        mcc$set$prevPosZ(this, mcc$z());
    }

    /** 1.8 to 1.10: throws the hook along a vector, with a speed and a spread. */
    public void handleHookCasting(double x, double y, double z, float velocity, float inaccuracy) {
        var m = mcc$entity;
        double length = Math.sqrt(x * x + y * y + z * z);
        if (m == null || length == 0) return;
        var random = m.getRandom();
        double spread = 0.0075D * inaccuracy;
        var v = new net.minecraft.world.phys.Vec3(x / length + random.nextGaussian() * spread, y / length + random.nextGaussian() * spread,
                z / length + random.nextGaussian() * spread).scale(velocity);
        m.setDeltaMovement(v);
        m.setYRot((float) (net.minecraft.util.Mth.atan2(v.x, v.z) * (180.0D / Math.PI)));
        m.setXRot((float) (net.minecraft.util.Mth.atan2(v.y, v.horizontalDistance()) * (180.0D / Math.PI)));
        m.yRotO = m.getYRot();
        m.xRotO = m.getXRot();
    }

    /** The view of the game's own hook. */
    public EntityFishHook(net.minecraft.world.entity.projectile.FishingHook modern) {
        super(modern);
    }

    private net.minecraft.world.entity.projectile.FishingHook mcc$hook() {
        return !mcc$hosted() && mcc$entity instanceof net.minecraft.world.entity.projectile.FishingHook h ? h : null;
    }

    public static EntityPlayer mcc$get$angler(EntityFishHook e) {
        return e.mcc$base$getAngler();
    }

    public static void mcc$set$angler(EntityFishHook e, EntityPlayer v) {
        e.mcc$angler = v;
    }

    public static Entity mcc$get$caughtEntity(EntityFishHook e) {
        var h = e.mcc$hook();
        return h != null ? org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(h.getHookedIn()) : e.mcc$caught;
    }

    public static void mcc$set$caughtEntity(EntityFishHook e, Entity v) {
        if (e.mcc$hook() == null) e.mcc$caught = v;
        else if (e.mcc$hook() instanceof org.kylebeep.legacyconnector.mixin.FishingHookHookedAccess h) h.legacyconnector$setHookedEntity(v == null ? null : v.mcc$modern());
    }

    public static boolean mcc$get$inGround(EntityFishHook e) {
        var h = e.mcc$hook();
        return h != null ? h.onGround() : e.mcc$local_inGround;
    }

    public static void mcc$set$inGround(EntityFishHook e, boolean v) {
        e.mcc$local_inGround = v;
    }

    public static int mcc$get$ticksInGround(EntityFishHook e) {
        var h = e.mcc$hook();
        return h != null ? org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.hookTicks(h, false) : e.mcc$local_ticksInGround;
    }

    public static void mcc$set$ticksInGround(EntityFishHook e, int v) {
        var h = e.mcc$hook();
        if (h != null) org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.setHookTicks(h, false, v);
        else e.mcc$local_ticksInGround = v;
    }

    public static int mcc$get$ticksCatchable(EntityFishHook e) {
        var h = e.mcc$hook();
        return h != null ? org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.hookTicks(h, true) : e.mcc$local_ticksCatchable;
    }

    public static void mcc$set$ticksCatchable(EntityFishHook e, int v) {
        var h = e.mcc$hook();
        if (h != null) org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.setHookTicks(h, true, v);
        else e.mcc$local_ticksCatchable = v;
    }

    /** The states of a bobber (1.12: in flight, caught on an entity, floating on the water). */
    public enum State {
        FLYING, HOOKED_IN_ENTITY, BOBBING
    }

    /** Phantom: the bobber's state ({@link #mcc$get$currentState}; the modern bobber's own state). */
    @Deprecated
    public State currentState;
    private State mcc$local_state = State.FLYING;
    private static final java.lang.reflect.Field MCC$STATE = mcc$stateField();

    private static java.lang.reflect.Field mcc$stateField() {
        try {
            return net.neoforged.fml.util.ObfuscationReflectionHelper.findField(net.minecraft.world.entity.projectile.FishingHook.class, "currentState");
        } catch (RuntimeException e) {
            return null;
        }
    }

    public static State mcc$get$currentState(EntityFishHook e) {
        var h = e.mcc$hook();
        if (h == null || MCC$STATE == null) return e.mcc$local_state;
        try {
            Object s = MCC$STATE.get(h);
            return s instanceof Enum<?> en ? State.valueOf(en.name()) : e.mcc$local_state;
        } catch (IllegalAccessException | IllegalArgumentException ex) {
            return e.mcc$local_state;
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void mcc$set$currentState(EntityFishHook e, State v) {
        e.mcc$local_state = v == null ? State.FLYING : v;
        var h = e.mcc$hook();
        if (h == null || MCC$STATE == null || v == null) return;
        try {
            MCC$STATE.set(h, Enum.valueOf((Class) MCC$STATE.getType(), v.name()));
        } catch (IllegalAccessException | IllegalArgumentException ex) {
            // keeps the modern state
        }
    }

    /** Pulls the hooked entity towards the angler (as reeling in does). */
    protected void bringInHookedEntity() {
        var h = mcc$hook();
        if (h != null) {
            org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.pullEntity(h, h.getHookedIn());
            return;
        }
        Entity caught = mcc$get$caughtEntity(this);
        EntityPlayer angler = getAngler();
        if (caught == null || angler == null || caught.mcc$entity == null) return;
        double dx = angler.mcc$x() - mcc$x(), dy = angler.mcc$y() - mcc$y(), dz = angler.mcc$z() - mcc$z();
        caught.mcc$entity.setDeltaMovement(caught.mcc$entity.getDeltaMovement().add(dx * 0.1D, dy * 0.1D, dz * 0.1D));
    }

    /** Whether the hook may catch the entity (the game's hook: the modern projectile rule, not spectators, not its angler while leaving). */
    protected boolean canBeHooked(Entity entity) {
        var h = mcc$hook();
        if (h != null) return entity != null && org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.canHitEntity(h, entity.mcc$entity);
        return entity != null && (entity.canBeCollidedWith() || entity instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem);
    }

    /** Throws the hook from the angler's eyes along the angler's look, with vanilla's speed and spread. */
    protected void shoot() {
        var h = mcc$hook();
        EntityPlayer angler = mcc$base$getAngler();
        if (h == null) mcc$throw();
        else if (angler != null && angler.mcc$entity != null) mcc$shoot(h, angler.mcc$entity);
    }

    /** The original's throw of a mod's own hook. */
    private void mcc$throw() {
        EntityPlayer angler = mcc$angler;
        if (angler == null) return;
        float pitch = mcc$get$rotationPitch(angler);
        float yaw = mcc$get$rotationYaw(angler);
        float cosYaw = MathHelper.cos(-yaw * 0.017453292F - (float) Math.PI);
        float sinYaw = MathHelper.sin(-yaw * 0.017453292F - (float) Math.PI);
        float cosPitch = -MathHelper.cos(-pitch * 0.017453292F);
        float sinPitch = MathHelper.sin(-pitch * 0.017453292F);
        setLocationAndAngles(angler.mcc$x() - sinYaw * 0.3D, angler.mcc$y() + angler.getEyeHeight(), angler.mcc$z() - cosYaw * 0.3D, yaw, pitch);
        double mx = -sinYaw, my = MathHelper.clamp(-(sinPitch / cosPitch), -5.0F, 5.0F), mz = -cosYaw;
        double length = MathHelper.sqrt(mx * mx + my * my + mz * mz);
        mx *= 0.6D / length + 0.5D + rand.nextGaussian() * 0.0045D;
        my *= 0.6D / length + 0.5D + rand.nextGaussian() * 0.0045D;
        mz *= 0.6D / length + 0.5D + rand.nextGaussian() * 0.0045D;
        mcc$motion(mx, my, mz);
        float turned = (float) (MathHelper.atan2(mx, mz) * 57.29577951308232D);
        float tilted = (float) (MathHelper.atan2(my, MathHelper.sqrt(mx * mx + mz * mz)) * 57.29577951308232D);
        mcc$set$rotationYaw(this, turned);
        mcc$set$rotationPitch(this, tilted);
        mcc$set$prevRotationYaw(this, turned);
        mcc$set$prevRotationPitch(this, tilted);
    }

    private void mcc$motion(double x, double y, double z) {
        mcc$set$motionX(this, x);
        mcc$set$motionY(this, y);
        mcc$set$motionZ(this, z);
    }

    private void mcc$slow(double horizontal, double vertical) {
        mcc$motion(mcc$get$motionX(this) * horizontal, mcc$get$motionY(this) * vertical, mcc$get$motionZ(this) * horizontal);
    }

    // ------------------------------------------------------------------ a mod's own hook

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (mcc$hook() != null || !mcc$hosted()) return;
        World world = mcc$get$world(this);
        if (mcc$angler == null) {
            setDead();
            return;
        }
        if (!world.isRemote && mcc$shouldStopFishing()) return;
        if (mcc$local_inGround && ++mcc$local_ticksInGround >= 1200) {
            setDead();
            return;
        }
        float water = 0.0F;
        BlockPos at = new BlockPos(this);
        var state = world.getBlockState(at);
        boolean wet = state.getMaterial() == Material.WATER;
        if (wet) water = BlockLiquid.getBlockLiquidHeight(state, world, at);
        if (mcc$local_state == State.FLYING) {
            if (mcc$caught != null) {
                mcc$motion(0.0D, 0.0D, 0.0D);
                mcc$local_state = State.HOOKED_IN_ENTITY;
                return;
            }
            if (water > 0.0F) {
                mcc$slow(0.3D, 0.2D);
                mcc$local_state = State.BOBBING;
                return;
            }
            if (!world.isRemote) mcc$checkCollision(world);
            if (!mcc$local_inGround && !mcc$get$onGround(this) && !mcc$get$collidedHorizontally(this)) ++ticksInAir;
            else {
                ticksInAir = 0;
                mcc$motion(0.0D, 0.0D, 0.0D);
            }
        } else {
            if (mcc$local_state == State.HOOKED_IN_ENTITY) {
                if (mcc$caught == null) return;
                if (mcc$get$isDead(mcc$caught)) {
                    mcc$caught = null;
                    mcc$local_state = State.FLYING;
                } else {
                    setPosition(mcc$caught.mcc$x(), mcc$caught.getEntityBoundingBox().minY + mcc$get$height(mcc$caught) * 0.8D, mcc$caught.mcc$z());
                }
                return;
            }
            mcc$slow(0.9D, 1.0D);
            double off = mcc$y() + mcc$get$motionY(this) - at.getY() - water;
            if (Math.abs(off) < 0.01D) off += Math.signum(off) * 0.1D;
            mcc$set$motionY(this, mcc$get$motionY(this) - off * rand.nextFloat() * 0.2D);
            if (!world.isRemote && water > 0.0F) mcc$catchingFish(world, at);
        }
        if (!wet) mcc$set$motionY(this, mcc$get$motionY(this) - 0.03D);
        move(legacyconnector.v1_12_2.net.minecraft.entity.MoverType.SELF, mcc$get$motionX(this), mcc$get$motionY(this), mcc$get$motionZ(this));
        mcc$updateRotation();
        mcc$slow(0.92D, 0.92D);
        setPosition(mcc$x(), mcc$y(), mcc$z());
    }

    private static boolean mcc$rod(ItemStack stack) {
        return stack.getItem() instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemFishingRod;
    }

    private boolean mcc$shouldStopFishing() {
        EntityPlayer angler = mcc$angler;
        if (!mcc$get$isDead(angler) && angler.isEntityAlive() && (mcc$rod(angler.getHeldItemMainhand()) || mcc$rod(angler.getHeldItemOffhand()))
                && getDistanceSq(angler) <= 1024.0D) return false;
        setDead();
        return true;
    }

    private void mcc$updateRotation() {
        double mx = mcc$get$motionX(this), mz = mcc$get$motionZ(this);
        float yaw = (float) (MathHelper.atan2(mx, mz) * 57.29577951308232D);
        float pitch = (float) (MathHelper.atan2(mcc$get$motionY(this), MathHelper.sqrt(mx * mx + mz * mz)) * 57.29577951308232D);
        float fromPitch = mcc$get$prevRotationPitch(this), fromYaw = mcc$get$prevRotationYaw(this);
        while (pitch - fromPitch < -180.0F) fromPitch -= 360.0F;
        while (pitch - fromPitch >= 180.0F) fromPitch += 360.0F;
        while (yaw - fromYaw < -180.0F) fromYaw -= 360.0F;
        while (yaw - fromYaw >= 180.0F) fromYaw += 360.0F;
        mcc$set$prevRotationPitch(this, fromPitch);
        mcc$set$prevRotationYaw(this, fromYaw);
        mcc$set$rotationPitch(this, fromPitch + (pitch - fromPitch) * 0.2F);
        mcc$set$rotationYaw(this, fromYaw + (yaw - fromYaw) * 0.2F);
    }

    private void mcc$checkCollision(World world) {
        double mx = mcc$get$motionX(this), my = mcc$get$motionY(this), mz = mcc$get$motionZ(this);
        Vec3d from = new Vec3d(mcc$x(), mcc$y(), mcc$z());
        Vec3d to = new Vec3d(mcc$x() + mx, mcc$y() + my, mcc$z() + mz);
        RayTraceResult hit = world.rayTraceBlocks(from, to, false, true, false);
        if (hit != null) to = new Vec3d(hit.hitVec.x, hit.hitVec.y, hit.hitVec.z);
        Entity nearest = null;
        double best = 0.0D;
        for (Object o : world.getEntitiesWithinAABBExcludingEntity(this, getEntityBoundingBox().expand(mx, my, mz).grow(1.0D))) {
            Entity other = (Entity) o;
            if (!canBeHooked(other) || other == mcc$angler && ticksInAir < 5) continue;
            var touched = other.getEntityBoundingBox().grow(0.30000001192092896D).calculateIntercept(from, to);
            if (touched == null) continue;
            double distance = from.squareDistanceTo(touched.hitVec);
            if (distance < best || best == 0.0D) {
                nearest = other;
                best = distance;
            }
        }
        if (nearest != null) hit = new RayTraceResult(nearest);
        if (hit == null || hit.typeOfHit == RayTraceResult.Type.MISS) return;
        if (hit.typeOfHit == RayTraceResult.Type.ENTITY) {
            mcc$caught = hit.entityHit;
            getDataManager().set(DATA_HOOKED_ENTITY, mcc$caught.getEntityId() + 1);
        } else mcc$local_inGround = true;
    }

    /** Waits for a fish, lets one swim to the hook, and gives it 20 to 40 ticks to be pulled out. */
    private void mcc$catchingFish(World world, BlockPos at) {
        if (!(world instanceof legacyconnector.v1_12_2.net.minecraft.world.WorldServer server)) return;
        int faster = 1;
        BlockPos above = at.up();
        if (rand.nextFloat() < 0.25F && world.isRainingAt(above)) ++faster;
        if (rand.nextFloat() < 0.5F && !world.canSeeSky(above)) --faster;
        if (mcc$local_ticksCatchable > 0) {
            if (--mcc$local_ticksCatchable <= 0) {
                ticksCaughtDelay = 0;
                ticksCatchableDelay = 0;
            } else mcc$set$motionY(this, mcc$get$motionY(this) - 0.2D * rand.nextFloat() * rand.nextFloat());
        } else if (ticksCatchableDelay > 0) {
            ticksCatchableDelay -= faster;
            if (ticksCatchableDelay > 0) {
                fishApproachAngle = (float) (fishApproachAngle + rand.nextGaussian() * 4.0D);
                float angle = fishApproachAngle * 0.017453292F;
                float sin = MathHelper.sin(angle), cos = MathHelper.cos(angle);
                double x = mcc$x() + sin * ticksCatchableDelay * 0.1F;
                double y = MathHelper.floor(getEntityBoundingBox().minY) + 1.0F;
                double z = mcc$z() + cos * ticksCatchableDelay * 0.1F;
                if (server.getBlockState(new BlockPos(x, y - 1.0D, z)).getMaterial() != Material.WATER) return;
                if (rand.nextFloat() < 0.15F) server.spawnParticle(EnumParticleTypes.WATER_BUBBLE, x, y - 0.10000000149011612D, z, 1, sin, 0.1D, cos, 0.0D);
                float sideX = sin * 0.04F, sideZ = cos * 0.04F;
                server.spawnParticle(EnumParticleTypes.WATER_WAKE, x, y, z, 0, sideZ, 0.01D, -sideX, 1.0D);
                server.spawnParticle(EnumParticleTypes.WATER_WAKE, x, y, z, 0, -sideZ, 0.01D, sideX, 1.0D);
            } else {
                mcc$set$motionY(this, -0.4F * MathHelper.nextFloat(rand, 0.6F, 1.0F));
                playSound(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_BOBBER_SPLASH, 0.25F, 1.0F + (rand.nextFloat() - rand.nextFloat()) * 0.4F);
                double y = getEntityBoundingBox().minY + 0.5D;
                float width = mcc$get$width(this);
                server.spawnParticle(EnumParticleTypes.WATER_BUBBLE, mcc$x(), y, mcc$z(), (int) (1.0F + width * 20.0F), width, 0.0D, width, 0.20000000298023224D);
                server.spawnParticle(EnumParticleTypes.WATER_WAKE, mcc$x(), y, mcc$z(), (int) (1.0F + width * 20.0F), width, 0.0D, width, 0.20000000298023224D);
                mcc$local_ticksCatchable = MathHelper.getInt(rand, 20, 40);
            }
        } else if (ticksCaughtDelay > 0) {
            ticksCaughtDelay -= faster;
            float chance = 0.15F;
            if (ticksCaughtDelay < 20) chance = (float) (chance + (20 - ticksCaughtDelay) * 0.05D);
            else if (ticksCaughtDelay < 40) chance = (float) (chance + (40 - ticksCaughtDelay) * 0.02D);
            else if (ticksCaughtDelay < 60) chance = (float) (chance + (60 - ticksCaughtDelay) * 0.01D);
            if (rand.nextFloat() < chance) {
                float angle = MathHelper.nextFloat(rand, 0.0F, 360.0F) * 0.017453292F;
                float far = MathHelper.nextFloat(rand, 25.0F, 60.0F);
                double x = mcc$x() + MathHelper.sin(angle) * far * 0.1F;
                double y = MathHelper.floor(getEntityBoundingBox().minY) + 1.0F;
                double z = mcc$z() + MathHelper.cos(angle) * far * 0.1F;
                if (server.getBlockState(new BlockPos((int) x, (int) y - 1, (int) z)).getMaterial() == Material.WATER) {
                    server.spawnParticle(EnumParticleTypes.WATER_SPLASH, x, y, z, 2 + rand.nextInt(2), 0.10000000149011612D, 0.0D, 0.10000000149011612D, 0.0D);
                }
            }
            if (ticksCaughtDelay <= 0) {
                fishApproachAngle = MathHelper.nextFloat(rand, 0.0F, 360.0F);
                ticksCatchableDelay = MathHelper.getInt(rand, 20, 80);
            }
        } else {
            ticksCaughtDelay = MathHelper.getInt(rand, 100, 600);
            ticksCaughtDelay -= mcc$lureSpeed * 20 * 5;
        }
    }

    /** What the loot tables see of a mod's own hook: a bobber of the game at its place. Theirs ask for one before they give treasure. */
    public net.minecraft.world.entity.Entity mcc$forLoot() {
        if (mcc$hook() != null || mcc$entity == null) return mcc$entity;
        var bobber = new net.minecraft.world.entity.projectile.FishingHook(net.minecraft.world.entity.EntityType.FISHING_BOBBER, mcc$entity.level());
        bobber.setPos(mcc$entity.position());
        return bobber;
    }

    private int mcc$retract() {
        World world = mcc$get$world(this);
        EntityPlayer angler = mcc$angler;
        if (world.isRemote || angler == null) return 0;
        int damage = 0;
        legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.ItemFishedEvent event = null;
        if (mcc$caught != null) {
            bringInHookedEntity();
            world.setEntityState(this, (byte) 31);
            damage = mcc$caught instanceof EntityItem ? 3 : 5;
        } else if (mcc$local_ticksCatchable > 0) {
            var context = new legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootContext.Builder((legacyconnector.v1_12_2.net.minecraft.world.WorldServer) world)
                    .withLuck(mcc$luck + angler.getLuck()).withPlayer(angler).withLootedEntity(this).build();
            java.util.List<ItemStack> caught = world.getLootTableManager()
                    .getLootTableFromLocation(legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTableList.GAMEPLAY_FISHING).generateLootForPools(rand, context);
            event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.ItemFishedEvent(caught, mcc$local_inGround ? 2 : 1, this);
            legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
            if (event.isCanceled()) {
                setDead();
                return event.getRodDamage();
            }
            for (ItemStack stack : caught) {
                EntityItem item = new EntityItem(world, mcc$x(), mcc$y(), mcc$z(), stack);
                double dx = angler.mcc$x() - mcc$x(), dy = angler.mcc$y() - mcc$y(), dz = angler.mcc$z() - mcc$z();
                mcc$set$motionX(item, dx * 0.1D);
                mcc$set$motionY(item, dy * 0.1D + MathHelper.sqrt((double) MathHelper.sqrt(dx * dx + dy * dy + dz * dz)) * 0.08D);
                mcc$set$motionZ(item, dz * 0.1D);
                world.spawnEntity(item);
                World there = mcc$get$world(angler);
                there.spawnEntity(new legacyconnector.v1_12_2.net.minecraft.entity.item.EntityXPOrb(there, angler.mcc$x(), angler.mcc$y() + 0.5D,
                        angler.mcc$z() + 0.5D, rand.nextInt(6) + 1));
                var kind = stack.getItem();
                if (kind == legacyconnector.v1_12_2.net.minecraft.init.Items.FISH || kind == legacyconnector.v1_12_2.net.minecraft.init.Items.COOKED_FISH) {
                    angler.addStat(legacyconnector.v1_12_2.net.minecraft.stats.StatList.FISH_CAUGHT, 1);
                }
            }
            damage = 1;
        }
        if (mcc$local_inGround) damage = 2;
        setDead();
        return event == null ? damage : event.getRodDamage();
    }

    @Override
    public void notifyDataManagerChange(legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<?> key) {
        if (mcc$hosted() && DATA_HOOKED_ENTITY.equals(key)) {
            int id = getDataManager().get(DATA_HOOKED_ENTITY);
            mcc$caught = id > 0 ? mcc$get$world(this).getEntityByID(id - 1) : null;
        }
        super.notifyDataManagerChange(key);
    }

    /** 31: the hook is reeled in while it holds the player at this client, who moves there. */
    @Override
    public void handleStatusUpdate(byte id) {
        if (mcc$hosted() && id == 31 && mcc$get$world(this).isRemote && mcc$caught instanceof EntityPlayer p && p.isUser()) bringInHookedEntity();
        super.handleStatusUpdate(id);
    }

    @Override
    public void setDead() {
        super.setDead();
        if (mcc$hosted() && mcc$angler != null) EntityPlayer.mcc$set$fishEntity(mcc$angler, null);
    }

    /** The original's hook flies on its own at the client and takes no position from the server. */
    @Override
    public void setPositionAndRotationDirect(double x, double y, double z, float yaw, float pitch, int increments, boolean teleport) {
        if (!mcc$hosted()) super.setPositionAndRotationDirect(x, y, z, yaw, pitch, increments, teleport);
    }

    @Override
    public boolean mcc$answers(String method) {
        return method.equals("setPositionAndRotationDirect") || super.mcc$answers(method);
    }

    public EntityPlayer getAngler() {
        return mcc$base$getAngler();
    }

    /** The value of {@link #getAngler()}, for the phantom field accessor (mods override the getter to read the field). */
    private EntityPlayer mcc$base$getAngler() {
        var h = mcc$hook();
        if (h != null) return org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(h.getPlayerOwner()) instanceof EntityPlayer p ? p : mcc$angler;
        return mcc$angler;
    }


    public void setLureSpeed(int speed) {
        mcc$lureSpeed = speed;
        var h = mcc$hook();
        // the original takes 5 seconds a level off the wait; the modern hook holds those ticks
        if (h != null) org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.setHookLure(h, Math.max(0, speed * 20 * 5));
    }

    public void setLuck(int luck) {
        mcc$luck = luck;
        var h = mcc$hook();
        if (h != null) org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.setHookLuck(h, Math.max(0, luck));
    }

    /** Reels in: the catch, or the hooked entity pulled closer; the rod damage (the modern retrieve). */
    public int handleHookRetraction() {
        var h = mcc$hook();
        if (h == null) return mcc$retract();
        var owner = h.getPlayerOwner();
        var rod = owner == null ? net.minecraft.world.item.ItemStack.EMPTY : owner.getMainHandItem();
        return h.retrieve(rod);
    }

    @Override
    protected void entityInit() {
        if (mcc$hook() == null) getDataManager().register(DATA_HOOKED_ENTITY, 0);
    }

    @Override
    protected void readEntityFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
    }

    @Override
    protected void writeEntityToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
    }

    @Override
    public boolean isInRangeToRenderDist(double distanceSq) {
        return distanceSq < 4096.0D;
    }

    @Override
    protected boolean canTriggerWalking() {
        return false;
    }
}
