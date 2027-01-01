package legacyconnector.v1_12_2.net.minecraft.entity.projectile;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.IProjectile;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper;
import legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/**
 * 1.12.2 EntityArrow: flies on an arc, sticks in blocks, hurts what it hits ({@link #arrowHit} for the extra effects) and can be picked
 * up. A mod's arrow class runs this flight itself on its host; views of modern arrows use the modern arrow's state.
 */
public class EntityArrow extends Entity implements IProjectile {
    private static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Byte> CRITICAL = org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.of(6,
            legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BYTE, EntityArrow.class, (byte) 0,
            e -> (byte) (e.getIsCritical() ? 1 : 0),
            (e, flags) -> e.setIsCritical((flags & 1) != 0));

    /** What arrows can hit: living, non-spectating, collidable entities. */
    public static final com.google.common.base.Predicate<legacyconnector.v1_12_2.net.minecraft.entity.Entity> ARROW_TARGETS = com.google.common.base.Predicates.and(
            legacyconnector.v1_12_2.net.minecraft.util.EntitySelectors.NOT_SPECTATING, legacyconnector.v1_12_2.net.minecraft.util.EntitySelectors.IS_ALIVE,
            e -> e != null && e.canBeCollidedWith());

    /** Data fixers of saved arrows: the layer reads saves with the modern game's fixers, so there is nothing to register. */
    public static void registerFixesArrow(legacyconnector.v1_12_2.net.minecraft.util.datafix.DataFixer fixer, String name) {
    }

    private int xTile = -1;
    private int yTile = -1;
    private int zTile = -1;
    private legacyconnector.v1_12_2.net.minecraft.block.Block inTile;
    private int inData;
    protected boolean inGround;
    protected int timeInGround;
    /** Phantom: who may pick it up ({@link #mcc$get$pickupStatus}; of a view of a modern arrow, that arrow's own answer). */
    @Deprecated
    public PickupStatus pickupStatus;
    private PickupStatus mcc$pickup = PickupStatus.DISALLOWED;
    public int arrowShake;
    /** Phantom: who shot it ({@link #mcc$get$shootingEntity}; of a view of a modern arrow, that arrow's owner). */
    @Deprecated
    public Entity shootingEntity;
    private Entity mcc$shooter;
    private int ticksInGround;
    private int ticksInAir;
    private double damage = 2.0D;
    private int knockbackStrength;
    private boolean mcc$critical;

    public EntityArrow(World world) {
        super(world);
        mcc$kindSize(0.5F, 0.5F);
    }

    public EntityArrow(World world, double x, double y, double z) {
        this(world);
        setPosition(x, y, z);
    }

    public EntityArrow(World world, EntityLivingBase shooter) {
        this(world, shooter.mcc$x(), shooter.mcc$y() + shooter.getEyeHeight() - 0.10000000149011612D, shooter.mcc$z());
        mcc$shooter = shooter;
        if (!mcc$hosted() && mcc$entity instanceof net.minecraft.world.entity.projectile.AbstractArrow a && shooter.mcc$entity != null) a.setOwner(shooter.mcc$entity);
        if (shooter instanceof EntityPlayer) mcc$set$pickupStatus(this, PickupStatus.ALLOWED);
    }

    /** 1.8: made and shot along the shooter's look, {@code velocity} as the bow gives it (at most 2). */
    public EntityArrow(World world, EntityLivingBase shooter, float velocity) {
        this(world, shooter);
        float yaw = mcc$get$rotationYaw(shooter) * 0.017453292F, pitch = mcc$get$rotationPitch(shooter) * 0.017453292F;
        setPosition(mcc$x() - MathHelper.cos(yaw) * 0.16F, mcc$y(), mcc$z() - MathHelper.sin(yaw) * 0.16F);
        shoot(-MathHelper.sin(yaw) * MathHelper.cos(pitch), -MathHelper.sin(pitch), MathHelper.cos(yaw) * MathHelper.cos(pitch), velocity * 1.5F, 1.0F);
    }

    /** 1.8: a mob's shot at a target, aimed above it by a fifth of the distance. */
    public EntityArrow(World world, EntityLivingBase shooter, EntityLivingBase target, float velocity, float inaccuracy) {
        this(world, shooter);
        double dx = target.mcc$x() - shooter.mcc$x();
        double dy = target.getEntityBoundingBox().minY + mcc$get$height(target) / 3.0F - mcc$y();
        double dz = target.mcc$z() - shooter.mcc$z();
        double flat = Math.sqrt(dx * dx + dz * dz);
        if (flat < 1.0E-7D) return;
        setPosition(shooter.mcc$x() + dx / flat, mcc$y(), shooter.mcc$z() + dz / flat);
        shoot(dx, dy + flat * 0.20000000298023224D, dz, velocity, inaccuracy);
    }

    protected EntityArrow(net.minecraft.world.entity.Entity modern) {
        super(modern);
    }

    private net.minecraft.world.entity.projectile.AbstractArrow mcc$arrow() {
        return !mcc$hosted() && mcc$entity instanceof net.minecraft.world.entity.projectile.AbstractArrow a ? a : null;
    }

    public static PickupStatus mcc$get$pickupStatus(EntityArrow e) {
        var a = e.mcc$arrow();
        return a != null ? PickupStatus.getByOrdinal(a.pickup.ordinal()) : e.mcc$pickup;
    }

    public static void mcc$set$pickupStatus(EntityArrow e, PickupStatus v) {
        e.mcc$pickup = v == null ? PickupStatus.DISALLOWED : v;
        var a = e.mcc$arrow();
        if (a != null) a.pickup = net.minecraft.world.entity.projectile.AbstractArrow.Pickup.byOrdinal(e.mcc$pickup.ordinal());
    }

    public static Entity mcc$get$shootingEntity(EntityArrow e) {
        var a = e.mcc$arrow();
        return a != null ? org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(a.getOwner()) : e.mcc$shooter;
    }

    public static void mcc$set$shootingEntity(EntityArrow e, Entity v) {
        e.mcc$shooter = v;
        var a = e.mcc$arrow();
        if (a == null) return;
        var pickup = a.pickup; // a modern arrow given a player as its owner becomes one players can pick up; writing 1.12's field changed nothing else
        org.kylebeep.legacyconnector.core.entity.ProjectileOwner.set(a, v == null ? null : v.mcc$entity);
        a.pickup = pickup;
    }

    @Override
    protected void entityInit() {
    }

    @Override
    public boolean isInRangeToRenderDist(double distance) {
        double d = getEntityBoundingBox().getAverageEdgeLength() * 10.0D;
        if (Double.isNaN(d)) d = 1.0D;
        d *= 64.0D;
        return distance < d * d;
    }

    public void shoot(Entity shooter, float pitch, float yaw, float pitchOffset, float velocity, float inaccuracy) {
        float x = -MathHelper.sin(yaw * 0.017453292F) * MathHelper.cos(pitch * 0.017453292F);
        float y = -MathHelper.sin(pitch * 0.017453292F);
        float z = MathHelper.cos(yaw * 0.017453292F) * MathHelper.cos(pitch * 0.017453292F);
        shoot(x, y, z, velocity, inaccuracy);
        mcc$set$motionX(this, mcc$get$motionX(this) + mcc$get$motionX(shooter));
        mcc$set$motionZ(this, mcc$get$motionZ(this) + mcc$get$motionZ(shooter));
        if (!mcc$get$onGround(shooter)) mcc$set$motionY(this, mcc$get$motionY(this) + mcc$get$motionY(shooter));
    }

    @Override
    public void shoot(double x, double y, double z, float velocity, float inaccuracy) {
        var a = mcc$arrow();
        if (a != null) {
            a.shoot(x, y, z, velocity, inaccuracy);
            return;
        }
        float f = MathHelper.sqrt(x * x + y * y + z * z);
        x /= f;
        y /= f;
        z /= f;
        x += rand.nextGaussian() * 0.007499999832361937D * inaccuracy;
        y += rand.nextGaussian() * 0.007499999832361937D * inaccuracy;
        z += rand.nextGaussian() * 0.007499999832361937D * inaccuracy;
        x *= velocity;
        y *= velocity;
        z *= velocity;
        mcc$set$motionX(this, x);
        mcc$set$motionY(this, y);
        mcc$set$motionZ(this, z);
        float h = MathHelper.sqrt(x * x + z * z);
        float yawNow = (float) (Math.atan2(x, z) * (180D / Math.PI));
        float pitchNow = (float) (Math.atan2(y, h) * (180D / Math.PI));
        mcc$set$rotationYaw(this, yawNow);
        mcc$set$prevRotationYaw(this, yawNow);
        mcc$set$rotationPitch(this, pitchNow);
        mcc$set$prevRotationPitch(this, pitchNow);
        ticksInGround = 0;
    }

    @Override
    public void setVelocity(double x, double y, double z) {
        mcc$set$motionX(this, x);
        mcc$set$motionY(this, y);
        mcc$set$motionZ(this, z);
        if (mcc$get$prevRotationPitch(this) == 0.0F && mcc$get$prevRotationYaw(this) == 0.0F) {
            float h = MathHelper.sqrt(x * x + z * z);
            float pitchNow = (float) (Math.atan2(y, h) * (180D / Math.PI));
            float yawNow = (float) (Math.atan2(x, z) * (180D / Math.PI));
            mcc$set$rotationPitch(this, pitchNow);
            mcc$set$prevRotationPitch(this, pitchNow);
            mcc$set$rotationYaw(this, yawNow);
            mcc$set$prevRotationYaw(this, yawNow);
            ticksInGround = 0;
        }
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (!mcc$hosted() || mcc$entity == null) return;
        var self = mcc$entity;
        var level = self.level();
        if (mcc$get$prevRotationPitch(this) == 0.0F && mcc$get$prevRotationYaw(this) == 0.0F) {
            float h = MathHelper.sqrt(mcc$get$motionX(this) * mcc$get$motionX(this) + mcc$get$motionZ(this) * mcc$get$motionZ(this));
            float yawNow = (float) (Math.atan2(mcc$get$motionX(this), mcc$get$motionZ(this)) * (180D / Math.PI));
            float pitchNow = (float) (Math.atan2(mcc$get$motionY(this), h) * (180D / Math.PI));
            mcc$set$rotationYaw(this, yawNow);
            mcc$set$prevRotationYaw(this, yawNow);
            mcc$set$rotationPitch(this, pitchNow);
            mcc$set$prevRotationPitch(this, pitchNow);
        }
        var tilePos = new net.minecraft.core.BlockPos(xTile, yTile, zTile);
        var state = level.getBlockState(tilePos);
        if (!state.isAir()) {
            var shape = state.getCollisionShape(level, tilePos);
            if (!shape.isEmpty() && shape.bounds().move(tilePos).contains(self.position())) inGround = true;
        }
        if (arrowShake > 0) --arrowShake;
        if (inGround) {
            var now = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(state);
            if (now.getBlock() == inTile && now.getBlock().getMetaFromState(now) == inData || !level.noCollision(self.getBoundingBox().inflate(0.05D))) {
                ++ticksInGround;
                if (ticksInGround >= 1200) setDead();
            } else {
                inGround = false;
                mcc$set$motionX(this, mcc$get$motionX(this) * (rand.nextFloat() * 0.2F));
                mcc$set$motionY(this, mcc$get$motionY(this) * (rand.nextFloat() * 0.2F));
                mcc$set$motionZ(this, mcc$get$motionZ(this) * (rand.nextFloat() * 0.2F));
                ticksInGround = 0;
                ticksInAir = 0;
            }
            ++timeInGround;
            return;
        }
        timeInGround = 0;
        ++ticksInAir;
        var from = self.position();
        var to = from.add(self.getDeltaMovement());
        var blockHit = level.clip(new net.minecraft.world.level.ClipContext(from, to, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, self));
        net.minecraft.world.phys.HitResult hit = blockHit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? null : blockHit;
        if (hit != null) to = hit.getLocation();
        Entity entity = findEntityOnPath(legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d.mcc$of(from), legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d.mcc$of(to));
        RayTraceResult result = entity != null ? new RayTraceResult(entity) : hit == null ? null : RayTraceResult.mcc$of(hit);
        if (result != null && result.entityHit instanceof EntityPlayer target && mcc$get$shootingEntity(this) instanceof EntityPlayer shooter && !shooter.canAttackPlayer(target)) {
            result = null;
        }
        if (result != null && !org.kylebeep.legacyconnector.v1_12_2.entity.ProjectileEvents1122.impact(this, result)) onHit(result);
        if (getIsCritical() && level instanceof net.minecraft.server.level.ServerLevel sl) {
            var d = self.getDeltaMovement();
            for (int k = 0; k < 4; ++k) {
                sl.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT, self.getX() + d.x * k / 4.0D, self.getY() + d.y * k / 4.0D,
                        self.getZ() + d.z * k / 4.0D, 0, -d.x, -d.y + 0.2D, -d.z, 1.0D); // none of a cloud: one with this speed
            }
        }
        double nx = mcc$x() + mcc$get$motionX(this);
        double ny = mcc$y() + mcc$get$motionY(this);
        double nz = mcc$z() + mcc$get$motionZ(this);
        float h = MathHelper.sqrt(mcc$get$motionX(this) * mcc$get$motionX(this) + mcc$get$motionZ(this) * mcc$get$motionZ(this));
        mcc$set$rotationYaw(this, (float) (Math.atan2(mcc$get$motionX(this), mcc$get$motionZ(this)) * (180D / Math.PI)));
        mcc$set$rotationPitch(this, (float) (Math.atan2(mcc$get$motionY(this), h) * (180D / Math.PI)));
        while (mcc$get$rotationPitch(this) - mcc$get$prevRotationPitch(this) < -180.0F) mcc$set$prevRotationPitch(this, mcc$get$prevRotationPitch(this) - 360.0F);
        while (mcc$get$rotationPitch(this) - mcc$get$prevRotationPitch(this) >= 180.0F) mcc$set$prevRotationPitch(this, mcc$get$prevRotationPitch(this) + 360.0F);
        while (mcc$get$rotationYaw(this) - mcc$get$prevRotationYaw(this) < -180.0F) mcc$set$prevRotationYaw(this, mcc$get$prevRotationYaw(this) - 360.0F);
        while (mcc$get$rotationYaw(this) - mcc$get$prevRotationYaw(this) >= 180.0F) mcc$set$prevRotationYaw(this, mcc$get$prevRotationYaw(this) + 360.0F);
        mcc$set$rotationPitch(this, mcc$get$prevRotationPitch(this) + (mcc$get$rotationPitch(this) - mcc$get$prevRotationPitch(this)) * 0.2F);
        mcc$set$rotationYaw(this, mcc$get$prevRotationYaw(this) + (mcc$get$rotationYaw(this) - mcc$get$prevRotationYaw(this)) * 0.2F);
        float drag = 0.99F;
        if (isInWater()) {
            if (level instanceof net.minecraft.server.level.ServerLevel sl) {
                double mx = mcc$get$motionX(this), my = mcc$get$motionY(this), mz = mcc$get$motionZ(this);
                for (int k = 0; k < 4; ++k) {
                    sl.sendParticles(net.minecraft.core.particles.ParticleTypes.BUBBLE, nx - mx * 0.25D, ny - my * 0.25D, nz - mz * 0.25D, 0, mx, my, mz, 1.0D);
                }
            }
            drag = 0.6F;
        }
        if (isWet()) extinguish();
        mcc$set$motionX(this, mcc$get$motionX(this) * drag);
        mcc$set$motionY(this, mcc$get$motionY(this) * drag);
        mcc$set$motionZ(this, mcc$get$motionZ(this) * drag);
        if (!hasNoGravity()) mcc$set$motionY(this, mcc$get$motionY(this) - 0.05000000074505806D);
        if (!mcc$get$isDead(this)) setPosition(nx, ny, nz); // one that has just hit a block too: its motion is the rest of the way
        doBlockCollisions();
    }

    @Override
    public boolean mcc$impact(RayTraceResult hit) {
        if (inGround) return true;
        if (hit.entityHit == null) {
            // A block hit a modern caller reports (a shield's wall) may have no block in the world behind it: the arrow stops at the hit point
            // instead of sticking in; the caller decides what follows (a shield sends it back out), a real block catches it on its next update.
            setPosition(hit.hitVec.x, hit.hitVec.y, hit.hitVec.z);
            mcc$set$motionX(this, 0.0D);
            mcc$set$motionY(this, 0.0D);
            mcc$set$motionZ(this, 0.0D);
            ticksInAir = 0;
            return true;
        }
        onHit(hit);
        return true;
    }

    /** What happens on a hit: an entity is hurt (knocked back, set on fire) and the arrow removed; a block makes it stick. */
    protected void onHit(RayTraceResult result) {
        if (mcc$entity == null || result == null) return;
        var self = mcc$entity;
        Entity entity = result.entityHit;
        if (entity != null) {
            float speed = MathHelper.sqrt(mcc$get$motionX(this) * mcc$get$motionX(this) + mcc$get$motionY(this) * mcc$get$motionY(this)
                    + mcc$get$motionZ(this) * mcc$get$motionZ(this));
            int dmg = (int) Math.ceil(speed * damage);
            if (getIsCritical()) dmg += rand.nextInt(dmg / 2 + 2);
            legacyconnector.v1_12_2.net.minecraft.util.DamageSource source = legacyconnector.v1_12_2.net.minecraft.util.DamageSource.causeArrowDamage(this,
                    mcc$get$shootingEntity(this) == null ? this : mcc$get$shootingEntity(this));
            if (isBurning() && !(entity.mcc$entity instanceof net.minecraft.world.entity.monster.EnderMan)) entity.setFire(5);
            if (entity.attackEntityFrom(source, dmg)) {
                if (entity instanceof EntityLivingBase living) {
                    if (!self.level().isClientSide()) living.setArrowCountInEntity(living.getArrowCountInEntity() + 1);
                    if (knockbackStrength > 0) {
                        float f = MathHelper.sqrt(mcc$get$motionX(this) * mcc$get$motionX(this) + mcc$get$motionZ(this) * mcc$get$motionZ(this));
                        if (f > 0.0F) living.addVelocity(mcc$get$motionX(this) * knockbackStrength * 0.6000000238418579D / f, 0.1D,
                                mcc$get$motionZ(this) * knockbackStrength * 0.6000000238418579D / f);
                    }
                    Entity shooter = mcc$get$shootingEntity(this);
                    if (shooter instanceof EntityLivingBase by) {
                        legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentHelper.applyThornEnchantments(living, by);
                        legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentHelper.applyArthropodEnchantments(by, living);
                    }
                    arrowHit(living);
                    if (shooter != null && living != shooter && living instanceof EntityPlayer && shooter.mcc$entity instanceof net.minecraft.server.level.ServerPlayer p) {
                        p.connection.send(new net.minecraft.network.protocol.game.ClientboundGameEventPacket(net.minecraft.network.protocol.game.ClientboundGameEventPacket.ARROW_HIT_PLAYER, 0.0F));
                    }
                }
                playSound(org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy(net.minecraft.sounds.SoundEvents.ARROW_HIT), 1.0F,
                        1.2F / (rand.nextFloat() * 0.2F + 0.9F));
                if (!(entity.mcc$entity instanceof net.minecraft.world.entity.monster.EnderMan)) setDead();
            } else {
                mcc$set$motionX(this, mcc$get$motionX(this) * -0.10000000149011612D);
                mcc$set$motionY(this, mcc$get$motionY(this) * -0.10000000149011612D);
                mcc$set$motionZ(this, mcc$get$motionZ(this) * -0.10000000149011612D);
                mcc$set$rotationYaw(this, mcc$get$rotationYaw(this) + 180.0F);
                mcc$set$prevRotationYaw(this, mcc$get$prevRotationYaw(this) + 180.0F);
                ticksInAir = 0;
                if (!self.level().isClientSide() && mcc$get$motionX(this) * mcc$get$motionX(this) + mcc$get$motionY(this) * mcc$get$motionY(this)
                        + mcc$get$motionZ(this) * mcc$get$motionZ(this) < 0.0010000000474974513D) {
                    if (mcc$pickup == PickupStatus.ALLOWED) entityDropItem(getArrowStack(), 0.1F);
                    setDead();
                }
            }
            return;
        }
        var pos = result.getBlockPos();
        if (pos == null) return;
        xTile = pos.getX();
        yTile = pos.getY();
        zTile = pos.getZ();
        var state = self.level().getBlockState(pos.mcc$modern());
        var struck = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(state);
        inTile = struck.getBlock();
        inData = inTile.getMetaFromState(struck);
        var hitVec = result.hitVec;
        mcc$set$motionX(this, hitVec.x - mcc$x());
        mcc$set$motionY(this, hitVec.y - mcc$y());
        mcc$set$motionZ(this, hitVec.z - mcc$z());
        float f = MathHelper.sqrt(mcc$get$motionX(this) * mcc$get$motionX(this) + mcc$get$motionY(this) * mcc$get$motionY(this)
                + mcc$get$motionZ(this) * mcc$get$motionZ(this));
        if (f > 0.0F) {
            setPosition(mcc$x() - mcc$get$motionX(this) / f * 0.05000000074505806D, mcc$y() - mcc$get$motionY(this) / f * 0.05000000074505806D,
                    mcc$z() - mcc$get$motionZ(this) / f * 0.05000000074505806D);
        }
        playSound(org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy(net.minecraft.sounds.SoundEvents.ARROW_HIT), 1.0F,
                1.2F / (rand.nextFloat() * 0.2F + 0.9F));
        inGround = true;
        arrowShake = 7;
        setIsCritical(false);
        if (struck.getMaterial() != legacyconnector.v1_12_2.net.minecraft.block.material.Material.AIR) inTile.onEntityCollision(mcc$world(), pos, struck, this);
    }

    /** Extra effects on the living entity hit (tipped arrows' potions). */
    protected void arrowHit(EntityLivingBase living) {
    }

    /** The nearest entity the arrow passes through between the two points (not the shooter in its first ticks). */
    protected Entity findEntityOnPath(legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d start, legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d end) {
        if (mcc$entity == null) return null;
        var self = mcc$entity;
        Entity best = null;
        double bestDist = 0.0D;
        var from = start.mcc$modern();
        var to = end.mcc$modern();
        for (var candidate : self.level().getEntities(self, self.getBoundingBox().expandTowards(self.getDeltaMovement()).inflate(1.0D))) {
            if (candidate.isSpectator() || !candidate.isAlive()) continue;
            var view = org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(candidate);
            if (view == null || !view.canBeCollidedWith() || view == mcc$get$shootingEntity(this) && ticksInAir < 5) continue;
            var intercept = candidate.getBoundingBox().inflate(0.30000001192092896D).clip(from, to);
            if (intercept.isPresent()) {
                double d = from.distanceToSqr(intercept.get());
                if (d < bestDist || bestDist == 0.0D) {
                    best = view;
                    bestDist = d;
                }
            }
        }
        return best;
    }

    @Override
    public void onCollideWithPlayer(EntityPlayer player) {
        if (mcc$entity == null || mcc$entity.level().isClientSide() || !inGround || arrowShake > 0) return;
        boolean take = mcc$pickup == PickupStatus.ALLOWED || mcc$pickup == PickupStatus.CREATIVE_ONLY && player.isCreative();
        if (mcc$pickup == PickupStatus.ALLOWED && !player.addItemStackToInventory(getArrowStack())) take = false;
        if (take) {
            player.onItemPickup(this, 1);
            setDead();
        }
    }

    /** The item a player picks up: an arrow, unless the arrow's class says otherwise (abstract in 1.9 to 1.12; 1.8's arrow was a plain class). */
    protected ItemStack getArrowStack() {
        return new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.ARROW);
    }

    @Override
    protected boolean canTriggerWalking() {
        return false;
    }

    public void setDamage(double damage) {
        var a = mcc$arrow();
        if (a != null) a.setBaseDamage(damage);
        this.damage = damage;
    }

    public double getDamage() {
        var a = mcc$arrow();
        return a != null ? a.getBaseDamage() : damage;
    }

    /** Modern arrows take knockback only from the weapon's enchantments: a view keeps it on the arrow (applied by {@code LegacyArrowKnockback}). */
    public void setKnockbackStrength(int strength) {
        this.knockbackStrength = strength;
        var a = mcc$arrow();
        if (a != null) org.kylebeep.legacyconnector.core.LegacyArrowKnockback.set(a, strength);
    }

    @Override
    public boolean canBeAttackedWithItem() {
        return false;
    }

    @Override
    public float getEyeHeight() {
        return 0.0F;
    }

    public void setIsCritical(boolean critical) {
        var a = mcc$arrow();
        if (a != null) a.setCritArrow(critical);
        mcc$critical = critical;
    }

    public boolean getIsCritical() {
        var a = mcc$arrow();
        return a != null ? a.isCritArrow() : mcc$critical;
    }

    /** Takes the power, punch and flame enchantments of the shooter's bow. */
    public void setEnchantmentEffectsFromEntity(EntityLivingBase shooter, float velocity) {
        var level = mcc$entity == null ? null : mcc$entity.level();
        setDamage(velocity * 2.0F + rand.nextGaussian() * 0.25D + (level == null ? 0.0F : level.getDifficulty().getId() * 0.11F));
        if (level == null || shooter == null || shooter.mcc$living() == null) return;
        var enchantments = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        var living = shooter.mcc$living();
        int power = net.minecraft.world.item.enchantment.EnchantmentHelper.getEnchantmentLevel(
                enchantments.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.POWER), living);
        int punch = net.minecraft.world.item.enchantment.EnchantmentHelper.getEnchantmentLevel(
                enchantments.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.PUNCH), living);
        int flame = net.minecraft.world.item.enchantment.EnchantmentHelper.getEnchantmentLevel(
                enchantments.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.FLAME), living);
        if (power > 0) setDamage(getDamage() + power * 0.5D + 0.5D);
        if (punch > 0) setKnockbackStrength(punch);
        if (flame > 0) setFire(100);
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        if (mcc$arrow() != null) {
            if (mcc$ownTag(tag)) return;
            var saved = mcc$saved();
            boolean stuck = saved.getBoolean("inGround");
            var at = mcc$entity.blockPosition();
            tag.setInteger("xTile", stuck ? at.getX() : -1);
            tag.setInteger("yTile", stuck ? at.getY() : -1);
            tag.setInteger("zTile", stuck ? at.getZ() : -1);
            var in = saved.contains("inBlockState", 10) ? org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(net.minecraft.nbt.NbtUtils.readBlockState(
                    net.minecraft.core.registries.BuiltInRegistries.BLOCK.asLookup(), saved.getCompound("inBlockState"))) : null;
            var name = in == null ? null : in.getBlock().getRegistryName();
            tag.setString("inTile", name == null ? "" : name.toString());
            tag.setByte("inData", (byte) (in == null ? 0 : in.getBlock().getMetaFromState(in)));
            mcc$writeKept(tag, "life", "shake", "inGround", "pickup", "damage", "crit");
            return;
        }
        tag.setInteger("xTile", xTile);
        tag.setInteger("yTile", yTile);
        tag.setInteger("zTile", zTile);
        tag.setShort("life", (short) ticksInGround);
        var key = inTile == null ? null : inTile.getRegistryName();
        tag.setString("inTile", key == null ? "" : key.toString());
        tag.setByte("inData", (byte) inData);
        tag.setByte("shake", (byte) arrowShake);
        tag.setByte("inGround", (byte) (inGround ? 1 : 0));
        tag.setByte("pickup", (byte) mcc$pickup.ordinal());
        tag.setDouble("damage", damage);
        tag.setBoolean("crit", getIsCritical());
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        var game = mcc$arrow();
        if (game != null && mcc$ownTag(tag)) return;
        xTile = tag.getInteger("xTile");
        yTile = tag.getInteger("yTile");
        zTile = tag.getInteger("zTile");
        ticksInGround = tag.getShort("life");
        String tile = tag.getString("inTile");
        if (tag.hasKey("inTile", 8)) inTile = tile.isEmpty() ? null : legacyconnector.v1_12_2.net.minecraft.block.Block.getBlockFromName(tile);
        else inTile = legacyconnector.v1_12_2.net.minecraft.block.Block.getBlockById(tag.getByte("inTile") & 255);
        inData = tag.getByte("inData") & 255;
        arrowShake = tag.getByte("shake") & 255;
        inGround = tag.getByte("inGround") == 1;
        if (tag.hasKey("damage", 99)) damage = tag.getDouble("damage");
        if (tag.hasKey("pickup", 99)) mcc$pickup = PickupStatus.getByOrdinal(tag.getByte("pickup"));
        else if (tag.hasKey("player", 99)) mcc$pickup = tag.getBoolean("player") ? PickupStatus.ALLOWED : PickupStatus.DISALLOWED;
        if (game != null) mcc$reload(saved -> {
            saved.putShort("life", (short) ticksInGround);
            saved.putByte("shake", (byte) arrowShake);
            saved.putBoolean("inGround", inGround);
            if (tag.hasKey("damage", 99)) saved.putDouble("damage", damage);
            if (tag.hasKey("pickup", 99) || tag.hasKey("player", 99)) saved.putByte("pickup", (byte) mcc$pickup.ordinal());
            var in = inTile == null ? null : org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toModern(inTile.getStateFromMeta(inData));
            if (in == null) saved.remove("inBlockState");
            else saved.put("inBlockState", net.minecraft.nbt.NbtUtils.writeBlockState(in));
        });
        setIsCritical(tag.getBoolean("crit"));
    }

    public enum PickupStatus {
        DISALLOWED, ALLOWED, CREATIVE_ONLY;

        public static PickupStatus getByOrdinal(int ordinal) {
            return ordinal < 0 || ordinal >= values().length ? DISALLOWED : values()[ordinal];
        }
    }
}
