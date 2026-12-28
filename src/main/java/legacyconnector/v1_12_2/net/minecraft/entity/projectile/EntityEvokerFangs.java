package legacyconnector.v1_12_2.net.minecraft.entity.projectile;

import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2 evoker fangs: the game's own (warm-up, bite, owner) are a view of the modern ones, a mod's subclass runs the original's code. */
public class EntityEvokerFangs extends legacyconnector.v1_12_2.net.minecraft.entity.Entity {
    public EntityEvokerFangs(World world) {
        super(world);
        mcc$kindSize(0.5F, 0.8F);
    }

    /**
     * Fangs at a position facing {@code rotation} (radians) that bite after {@code warmupDelay} ticks, owned by {@code caster}: for the
     * exact class a modern fangs entity made through its own constructor.
     */
    public EntityEvokerFangs(World world, double x, double y, double z, float rotation, int warmupDelay,
            legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase caster) {
        this(world);
        if (mcc$self() != null) {
            var owner = caster == null ? null : caster.mcc$living();
            org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.bind(this,
                    new net.minecraft.world.entity.projectile.EvokerFangs(mcc$self().level(), x, y, z, rotation, warmupDelay, owner));
            return;
        }
        warmupDelayTicks = warmupDelay;
        setCaster(caster);
        mcc$set$rotationYaw(this, rotation * (180F / (float) Math.PI));
        setPosition(x, y, z);
    }

    private int warmupDelayTicks;
    private boolean sentSpikeEvent;
    private int lifeTicks = 22;
    private boolean clientSideAttackStarted;
    private legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase mcc$caster;

    public void setCaster(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase caster) {
        var m = mcc$self();
        if (m != null) m.setOwner(caster == null ? null : caster.mcc$living());
        mcc$caster = caster;
        casterUuid = caster == null ? null : caster.getUniqueID();
    }

    protected EntityEvokerFangs(net.minecraft.world.entity.Entity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.projectile.EvokerFangs mcc$self() {
        return !mcc$hosted() && mcc$entity instanceof net.minecraft.world.entity.projectile.EvokerFangs m ? m : null;
    }

    @Override
    protected void entityInit() {
    }

    public legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase getCaster() {
        var m = mcc$self();
        if (m == null) {
            if (mcc$caster == null && casterUuid != null && mcc$entity != null && mcc$entity.level() instanceof net.minecraft.server.level.ServerLevel level
                    && org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(level.getEntity(casterUuid)) instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living) {
                mcc$caster = living;
            }
            return mcc$caster;
        }
        return org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(m.getOwner())
                instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase l ? l : null;
    }

    public float getAnimationProgress(float partialTicks) {
        var m = mcc$self();
        if (m != null) return m.getAnimationProgress(partialTicks);
        if (!clientSideAttackStarted) return 0.0F;
        int left = lifeTicks - 2;
        return left <= 0 ? 1.0F : 1.0F - ((float) left - partialTicks) / 20.0F;
    }

    /** The bite: after the warm-up it is announced to the clients, eight ticks later it hurts whoever stands in it; it is gone 22 ticks after the first. */
    @Override
    public void onUpdate() {
        super.onUpdate();
        if (!mcc$hosted()) return;
        var world = mcc$get$world(this);
        if (world.isRemote) {
            if (!clientSideAttackStarted) return;
            --lifeTicks;
            if (lifeTicks != 14) return;
            double half = (double) mcc$get$width(this) * 0.5D;
            for (int i = 0; i < 12; ++i) {
                double x = mcc$get$posX(this) + (rand.nextDouble() * 2.0D - 1.0D) * half;
                double y = mcc$get$posY(this) + 0.05D + rand.nextDouble();
                double z = mcc$get$posZ(this) + (rand.nextDouble() * 2.0D - 1.0D) * half;
                double dx = (rand.nextDouble() * 2.0D - 1.0D) * 0.3D;
                double dy = 0.3D + rand.nextDouble() * 0.3D;
                double dz = (rand.nextDouble() * 2.0D - 1.0D) * 0.3D;
                world.spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.CRIT, x, y + 1.0D, z, dx, dy, dz);
            }
            return;
        }
        if (--warmupDelayTicks >= 0) return;
        if (warmupDelayTicks == -8) {
            for (Object hit : world.getEntitiesWithinAABB(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.class, getEntityBoundingBox().grow(0.2D, 0.0D, 0.2D))) {
                damage((legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase) hit);
            }
        }
        if (!sentSpikeEvent) {
            world.setEntityState(this, (byte) 4);
            sentSpikeEvent = true;
        }
        if (--lifeTicks < 0) setDead();
    }

    private void damage(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase target) {
        var caster = getCaster();
        if (!target.isEntityAlive() || target.getIsInvulnerable() || target == caster) return;
        if (caster == null) target.attackEntityFrom(legacyconnector.v1_12_2.net.minecraft.util.DamageSource.MAGIC, 6.0F);
        else if (!caster.isOnSameTeam(target)) target.attackEntityFrom(legacyconnector.v1_12_2.net.minecraft.util.DamageSource.causeIndirectMagicDamage(this, caster), 6.0F);
    }

    @Override
    public void handleStatusUpdate(byte id) {
        super.handleStatusUpdate(id);
        if (id != 4 || !mcc$hosted()) return;
        clientSideAttackStarted = true;
        if (!isSilent()) {
            mcc$get$world(this).playSound(mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this), legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.EVOCATION_FANGS_ATTACK, getSoundCategory(),
                    1.0F, rand.nextFloat() * 0.2F + 0.85F, false);
        }
    }

    private java.util.UUID casterUuid;

    @Override
    protected void writeEntityToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        if (mcc$self() != null && mcc$ownTag(tag)) return;
        if (mcc$self() != null) {
            var saved = mcc$saved();
            tag.setInteger("Warmup", saved.getIntOr("Warmup", 0));
            if (org.kylebeep.legacyconnector.core.OldNbt.hasUuid(saved, "Owner")) tag.setUniqueId("OwnerUUID", org.kylebeep.legacyconnector.core.OldNbt.uuid(saved, "Owner"));
            return;
        }
        tag.setInteger("Warmup", warmupDelayTicks);
        if (casterUuid != null) tag.setUniqueId("OwnerUUID", casterUuid);
    }

    @Override
    protected void readEntityFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        if (mcc$self() != null && mcc$ownTag(tag)) return;
        warmupDelayTicks = tag.getInteger("Warmup");
        casterUuid = tag.hasUniqueId("OwnerUUID") ? tag.getUniqueId("OwnerUUID") : null;
        if (mcc$self() != null) mcc$reload(saved -> {
            saved.putInt("Warmup", warmupDelayTicks);
            if (casterUuid == null) saved.remove("Owner");
            else org.kylebeep.legacyconnector.core.OldNbt.putUuid(saved, "Owner", casterUuid);
        });
    }
}
