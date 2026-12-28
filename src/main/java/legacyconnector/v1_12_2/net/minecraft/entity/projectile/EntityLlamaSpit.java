package legacyconnector.v1_12_2.net.minecraft.entity.projectile;

import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2 llama spit (the modern spit). */
public class EntityLlamaSpit extends legacyconnector.v1_12_2.net.minecraft.entity.Entity implements legacyconnector.v1_12_2.net.minecraft.entity.IProjectile {
    public EntityLlamaSpit(World world) {
        super(world);
        mcc$kindSize(0.25F, 0.25F);
    }

    /** Spit from the mouth of the llama. */
    public EntityLlamaSpit(World world, legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityLlama llama) {
        this(world);
        mcc$set$owner(this, llama);
        double ahead = (mcc$get$width(llama) + 1.0F) * 0.5D;
        float yaw = legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.mcc$get$renderYawOffset(llama) * 0.017453292F;
        setPosition(mcc$get$posX(llama) - ahead * legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sin(yaw), mcc$get$posY(llama) + llama.getEyeHeight() - 0.10000000149011612D,
                mcc$get$posZ(llama) + ahead * legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.cos(yaw));
    }

    /** Spit at a position with a motion (the client's spawn of a spit packet). */
    public EntityLlamaSpit(World world, double x, double y, double z, double motionX, double motionY, double motionZ) {
        this(world);
        setPosition(x, y, z);
        for (int i = 0; i < 7; ++i) {
            double d = 0.4D + 0.1D * i;
            world.spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.SPIT, x, y, z, motionX * d, motionY, motionZ * d);
        }
        mcc$set$motionX(this, motionX);
        mcc$set$motionY(this, motionY);
        mcc$set$motionZ(this, motionZ);
    }

    /** Sends the spit along the direction at {@code velocity}, scattered by {@code inaccuracy} (as every 1.12 projectile). */
    @Override
    public void shoot(double x, double y, double z, float velocity, float inaccuracy) {
        var m = mcc$self();
        if (m != null) {
            m.shoot(x, y, z, velocity, inaccuracy);
            return;
        }
        float f = (float) Math.sqrt(x * x + y * y + z * z);
        x = x / f + rand.nextGaussian() * 0.0075D * inaccuracy;
        y = y / f + rand.nextGaussian() * 0.0075D * inaccuracy;
        z = z / f + rand.nextGaussian() * 0.0075D * inaccuracy;
        x *= velocity;
        y *= velocity;
        z *= velocity;
        mcc$set$motionX(this, x);
        mcc$set$motionY(this, y);
        mcc$set$motionZ(this, z);
        float h = (float) Math.sqrt(x * x + z * z);
        mcc$set$rotationYaw(this, (float) (Math.atan2(x, z) * (180D / Math.PI)));
        mcc$set$rotationPitch(this, (float) (Math.atan2(y, h) * (180D / Math.PI)));
        mcc$set$prevRotationYaw(this, mcc$get$rotationYaw(this));
        mcc$set$prevRotationPitch(this, mcc$get$rotationPitch(this));
    }

    protected EntityLlamaSpit(net.minecraft.world.entity.Entity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.projectile.LlamaSpit mcc$self() {
        return !mcc$hosted() && mcc$entity instanceof net.minecraft.world.entity.projectile.LlamaSpit m ? m : null;
    }

    /** Phantom: the llama that spat ({@link #mcc$get$owner}; the modern spit's owner). */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityLlama owner;
    private legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityLlama mcc$owner;

    public static legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityLlama mcc$get$owner(EntityLlamaSpit e) {
        var m = e.mcc$self();
        if (m != null && m.getOwner() != null) {
            return org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(m.getOwner()) instanceof legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityLlama l ? l : null;
        }
        // 1.12.2 looked for it within 15 blocks on the first tick after loading; here it is found when it is asked for
        if (e.mcc$owner == null && e.ownerNbt != null && e.ownerNbt.hasUniqueId("OwnerUUID") && e.mcc$entity != null
                && e.mcc$entity.level() instanceof net.minecraft.server.level.ServerLevel level
                && org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(level.getEntity(e.ownerNbt.getUniqueId("OwnerUUID"))) instanceof legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityLlama llama) {
            e.mcc$owner = llama;
        }
        return e.mcc$owner;
    }

    public static void mcc$set$owner(EntityLlamaSpit e, legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityLlama v) {
        var m = e.mcc$self();
        if (m != null) org.kylebeep.legacyconnector.core.entity.ProjectileOwner.set(m, v == null ? null : v.mcc$entity);
        e.mcc$owner = v;
    }

    /** A mod's spit flies as EntityLlamaSpit did (the game's own is the modern spit). */
    @Override
    public void onUpdate() {
        super.onUpdate();
        if (!mcc$hosted()) return;
        World world = mcc$get$world(this);
        double dx = mcc$get$motionX(this), dy = mcc$get$motionY(this), dz = mcc$get$motionZ(this);
        double x = mcc$get$posX(this), y = mcc$get$posY(this), z = mcc$get$posZ(this);
        var from = new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d(x, y, z);
        var to = new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d(x + dx, y + dy, z + dz);
        var hit = world.rayTraceBlocks(from, to);
        if (hit != null) to = hit.hitVec;
        var struck = mcc$struck(world, from, to, dx, dy, dz);
        if (struck != null) hit = new legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult(struck);
        if (hit != null && !org.kylebeep.legacyconnector.v1_12_2.entity.ProjectileEvents1122.impact(this, hit)) onHit(hit);
        // a hit may have given it another motion
        dx = mcc$get$motionX(this);
        dy = mcc$get$motionY(this);
        dz = mcc$get$motionZ(this);
        x = mcc$get$posX(this) + dx;
        y = mcc$get$posY(this) + dy;
        z = mcc$get$posZ(this) + dz;
        float level = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.atan2(dx, dz) * 57.29577951308232D);
        float pitch = (float) (Math.atan2(dy, level) * 57.29577951308232D);
        float prevYaw = mcc$get$prevRotationYaw(this), prevPitch = mcc$get$prevRotationPitch(this);
        while (pitch - prevPitch < -180.0F) prevPitch -= 360.0F;
        while (pitch - prevPitch >= 180.0F) prevPitch += 360.0F;
        while (yaw - prevYaw < -180.0F) prevYaw -= 360.0F;
        while (yaw - prevYaw >= 180.0F) prevYaw += 360.0F;
        mcc$set$prevRotationYaw(this, prevYaw);
        mcc$set$prevRotationPitch(this, prevPitch);
        mcc$set$rotationPitch(this, prevPitch + (pitch - prevPitch) * 0.2F);
        mcc$set$rotationYaw(this, prevYaw + (yaw - prevYaw) * 0.2F);
        if (!world.isMaterialInBB(getEntityBoundingBox(), legacyconnector.v1_12_2.net.minecraft.block.material.Material.AIR) || isInWater()) {
            setDead();
            return;
        }
        mcc$set$motionX(this, dx * 0.9900000095367432D);
        mcc$set$motionY(this, dy * 0.9900000095367432D - (hasNoGravity() ? 0.0D : 0.05999999865889549D));
        mcc$set$motionZ(this, dz * 0.9900000095367432D);
        setPosition(x, y, z);
    }

    /** The nearest entity but its llama on the way. */
    private legacyconnector.v1_12_2.net.minecraft.entity.Entity mcc$struck(World world, legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d from,
            legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d to, double dx, double dy, double dz) {
        var spitter = mcc$get$owner(this);
        legacyconnector.v1_12_2.net.minecraft.entity.Entity found = null;
        double nearest = 0.0D;
        for (Object o : world.getEntitiesWithinAABBExcludingEntity(this, getEntityBoundingBox().expand(dx, dy, dz).grow(1.0D))) {
            var e = (legacyconnector.v1_12_2.net.minecraft.entity.Entity) o;
            if (e == spitter) continue;
            var on = e.getEntityBoundingBox().grow(0.30000001192092896D).calculateIntercept(from, to);
            if (on == null) continue;
            double far = from.squareDistanceTo(on.hitVec);
            if (far < nearest || nearest == 0.0D) {
                found = e;
                nearest = far;
            }
        }
        return found;
    }

    /** One point of damage in the llama's name, and it is gone. */
    public void onHit(legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult result) {
        var spitter = mcc$get$owner(this);
        if (result.entityHit != null && spitter != null) {
            result.entityHit.attackEntityFrom(legacyconnector.v1_12_2.net.minecraft.util.DamageSource.causeIndirectDamage(this, spitter).setProjectile(), 1.0F);
        }
        if (!mcc$get$world(this).isRemote) setDead();
    }

    @Override
    protected void entityInit() {
    }

    private legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound ownerNbt;

    @Override
    protected void writeEntityToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        if (mcc$self() != null && mcc$ownTag(tag)) return;
        var spitter = mcc$get$owner(this);
        if (spitter == null) return;
        var id = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
        id.setUniqueId("OwnerUUID", spitter.getUniqueID());
        tag.setTag("Owner", id);
    }

    @Override
    protected void readEntityFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        if (mcc$self() != null && mcc$ownTag(tag)) return;
        if (!tag.hasKey("Owner", 10)) return;
        ownerNbt = tag.getCompoundTag("Owner");
        if (mcc$self() != null && ownerNbt.hasUniqueId("OwnerUUID")) mcc$reload(saved -> org.kylebeep.legacyconnector.core.OldNbt.putUuid(saved, "Owner", ownerNbt.getUniqueId("OwnerUUID")));
    }
}
