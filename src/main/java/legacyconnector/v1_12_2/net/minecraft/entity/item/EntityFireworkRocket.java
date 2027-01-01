package legacyconnector.v1_12_2.net.minecraft.entity.item;

import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2 firework rocket: {@code new EntityFireworkRocket(world, x, y, z, stack)} is a modern rocket of that firework. */
public class EntityFireworkRocket extends legacyconnector.v1_12_2.net.minecraft.entity.Entity {
    private static final org.kylebeep.legacyconnector.core.entity.GameData<net.minecraft.world.item.ItemStack> MCC$ITEM =
            new org.kylebeep.legacyconnector.core.entity.GameData<>(net.minecraft.world.entity.projectile.FireworkRocketEntity.class, "DATA_ID_FIREWORKS_ITEM");
    private static final org.kylebeep.legacyconnector.core.entity.GameData<java.util.OptionalInt> MCC$BOOSTED =
            new org.kylebeep.legacyconnector.core.entity.GameData<>(net.minecraft.world.entity.projectile.FireworkRocketEntity.class, "DATA_ATTACHED_TO_TARGET");
    private static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> FIREWORK_ITEM =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.stack(EntityFireworkRocket.class, net.minecraft.world.entity.projectile.FireworkRocketEntity.class, "DATA_ID_FIREWORKS_ITEM", m -> m.getItem(),
                    (m, stack) -> MCC$ITEM.set(m, stack));
    private static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Integer> BOOSTED_ENTITY_ID =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.game(EntityFireworkRocket.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.projectile.FireworkRocketEntity.class,
                    (v, m) -> MCC$BOOSTED.get(m).orElse(0),
                    (v, m, value) -> MCC$BOOSTED.set(m, value > 0 ? java.util.OptionalInt.of(value) : java.util.OptionalInt.empty()));

    public EntityFireworkRocket(World world) {
        super(world);
        mcc$kindSize(0.25F, 0.25F);
    }

    public EntityFireworkRocket(World world, double x, double y, double z, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        this(world);
        setPosition(x, y, z);
        var m = mcc$self();
        if (m == null) {
            int flight = 1;
            if (stack != null && !stack.isEmpty() && stack.hasTagCompound()) {
                getDataManager().set(FIREWORK_ITEM, stack.copy());
                flight += stack.getTagCompound().getCompoundTag("Fireworks").getByte("Flight");
            }
            mcc$set$motionX(this, rand.nextGaussian() * 0.001D);
            mcc$set$motionZ(this, rand.nextGaussian() * 0.001D);
            mcc$set$motionY(this, 0.05D);
            mcc$lifetime = 10 * flight + rand.nextInt(6) + rand.nextInt(7);
        }
        if (m != null && !m.isAddedToLevel()) {
            var modern = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(stack);
            // the Fireworks tag says how it flies and explodes, whatever item holds it (a mod's own rocket)
            if (stack != null && stack.getTagCompound() != null && stack.getTagCompound().hasKey("Fireworks", 10)) {
                modern = org.kylebeep.legacyconnector.core.itemdata.PlainItemData.rocketOf(stack.getTagCompound().mcc$modern());
            }
            var tag = new net.minecraft.nbt.CompoundTag();
            m.saveWithoutId(tag);
            if (!modern.isEmpty()) tag.put("FireworksItem", modern.save(m.registryAccess()));
            var fireworks = modern.get(net.minecraft.core.component.DataComponents.FIREWORKS);
            int flight = 1 + (fireworks == null ? 0 : fireworks.flightDuration());
            tag.putInt("LifeTime", 10 * flight + rand.nextInt(6) + rand.nextInt(7));
            m.load(tag);
            m.setDeltaMovement(rand.nextGaussian() * 0.001D, 0.05D, rand.nextGaussian() * 0.001D);
        }
    }

    protected EntityFireworkRocket(net.minecraft.world.entity.Entity modern) {
        super(modern);
    }

    /** Phantom: the gliding entity the rocket boosts (the modern rocket's attached entity). */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase boostedEntity;
    private static final java.lang.reflect.Field MCC$ATTACHED = mcc$attachedField();

    private static java.lang.reflect.Field mcc$attachedField() {
        try {
            return net.neoforged.fml.util.ObfuscationReflectionHelper.findField(net.minecraft.world.entity.projectile.FireworkRocketEntity.class, "attachedToEntity");
        } catch (RuntimeException e) {
            return null;
        }
    }

    public static legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase mcc$get$boostedEntity(EntityFireworkRocket e) {
        var m = e.mcc$self();
        if (m == null) return e.mcc$boosted;
        if (MCC$ATTACHED == null) return null;
        try {
            return MCC$ATTACHED.get(m) instanceof net.minecraft.world.entity.LivingEntity l
                    && org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(l) instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase v ? v : null;
        } catch (IllegalAccessException ex) {
            return null;
        }
    }

    public static void mcc$set$boostedEntity(EntityFireworkRocket e, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase v) {
        var m = e.mcc$self();
        if (m == null) e.mcc$boosted = v;
        if (m == null || MCC$ATTACHED == null) return;
        try {
            MCC$ATTACHED.set(m, v == null ? null : v.mcc$living());
        } catch (IllegalAccessException ex) {
            // keeps the attached entity
        }
    }

    /** Phantom: the ticks the rocket flies before it explodes ({@link #mcc$get$lifetime}; the modern rocket's {@code lifetime}). */
    @Deprecated
    public int lifetime;
    private static final java.lang.reflect.Field MCC$LIFETIME = mcc$lifetimeField();

    private static java.lang.reflect.Field mcc$lifetimeField() {
        try {
            return net.neoforged.fml.util.ObfuscationReflectionHelper.findField(net.minecraft.world.entity.projectile.FireworkRocketEntity.class, "lifetime");
        } catch (RuntimeException e) {
            return null;
        }
    }

    public static int mcc$get$lifetime(EntityFireworkRocket e) {
        var m = e.mcc$self();
        if (m == null || MCC$LIFETIME == null) return e.mcc$lifetime;
        try {
            return MCC$LIFETIME.getInt(m);
        } catch (IllegalAccessException ex) {
            return 0;
        }
    }

    public static void mcc$set$lifetime(EntityFireworkRocket e, int v) {
        var m = e.mcc$self();
        if (m == null || MCC$LIFETIME == null) {
            e.mcc$lifetime = v;
            return;
        }
        try {
            MCC$LIFETIME.setInt(m, v);
        } catch (IllegalAccessException ex) {
            // keeps the flight time
        }
    }

    protected net.minecraft.world.entity.projectile.FireworkRocketEntity mcc$self() {
        return !mcc$hosted() && mcc$entity instanceof net.minecraft.world.entity.projectile.FireworkRocketEntity m ? m : null;
    }

    @Override
    protected void entityInit() {
        getDataManager().register(FIREWORK_ITEM, legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY);
        getDataManager().register(BOOSTED_ENTITY_ID, 0);
    }

    /** The server's velocity: a rocket that has no direction yet looks the way it flies. */
    @Override
    public void setVelocity(double x, double y, double z) {
        super.setVelocity(x, y, z);
        if (mcc$self() != null || mcc$get$prevRotationPitch(this) != 0.0F || mcc$get$prevRotationYaw(this) != 0.0F) return;
        float h = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sqrt(x * x + z * z);
        float yaw = (float) (legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.atan2(x, z) * 57.2957763671875D);
        float pitch = (float) (legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.atan2(y, h) * 57.2957763671875D);
        mcc$set$rotationYaw(this, yaw);
        mcc$set$rotationPitch(this, pitch);
        mcc$set$prevRotationYaw(this, yaw);
        mcc$set$prevRotationPitch(this, pitch);
    }

    /** Whether it boosts an elytra flyer (the modern rocket's own check). */
    public boolean isAttachedToEntity() {
        var m = mcc$self();
        if (m == null) return getDataManager().get(BOOSTED_ENTITY_ID) > 0;
        try {
            var method = net.minecraft.world.entity.projectile.FireworkRocketEntity.class.getDeclaredMethod("isAttachedToEntity");
            method.setAccessible(true);
            return (Boolean) method.invoke(m);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }


    /** A rocket that boosts a gliding entity (elytra): flies with it and is attached to it. */
    public EntityFireworkRocket(World world, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase boosted) {
        this(world, boosted == null ? 0.0D : boosted.mcc$x(), boosted == null ? 0.0D : boosted.mcc$y(), boosted == null ? 0.0D : boosted.mcc$z(), stack);
        mcc$set$boostedEntity(this, boosted);
        if (boosted != null) getDataManager().set(BOOSTED_ENTITY_ID, boosted.getEntityId());
    }

    private int fireworkAge;
    private int mcc$lifetime;
    private legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase mcc$boosted;

    @Override
    public void writeEntityToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        if (mcc$self() != null && mcc$ownTag(tag)) return;
        if (mcc$self() != null) mcc$writeKept(tag, "Life", "LifeTime");
        else tag.setInteger("Life", fireworkAge);
        tag.setInteger("LifeTime", mcc$get$lifetime(this));
        var item = mcc$self() != null ? org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(mcc$self().getItem()) : getDataManager().get(FIREWORK_ITEM);
        if (!item.isEmpty()) tag.setTag("FireworksItem", item.writeToNBT(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound()));
    }

    @Override
    public void readEntityFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        if (mcc$self() != null && mcc$ownTag(tag)) return;
        fireworkAge = tag.getInteger("Life");
        var item = new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(tag.getCompoundTag("FireworksItem"));
        if (!item.isEmpty()) getDataManager().set(FIREWORK_ITEM, item);
        if (mcc$self() == null) {
            mcc$lifetime = tag.getInteger("LifeTime");
            return;
        }
        mcc$reload(saved -> {
            saved.putInt("Life", tag.getInteger("Life"));
            saved.putInt("LifeTime", tag.getInteger("LifeTime"));
            if (!item.isEmpty()) saved.put("FireworksItem", org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(item).save(mcc$entity.registryAccess()));
        });
    }

    /** Whether the game flies it: not a mod's own kind, and not one in a world of a mod, which no entity of the game stands for. */
    private boolean mcc$flownByGame() {
        return mcc$entity != null && (!mcc$hosted() || mcc$self() != null);
    }

    /** A mod's own rocket flies as the game's: up, or with the glider it boosts, until its time is over. */
    @Override
    public void onUpdate() {
        super.onUpdate();
        if (mcc$flownByGame()) return;
        World world = mcc$get$world(this);
        if (isAttachedToEntity()) {
            if (mcc$boosted == null && world.getEntityByID(getDataManager().get(BOOSTED_ENTITY_ID)) instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase glider) mcc$boosted = glider;
            var glider = mcc$boosted;
            if (glider != null) {
                if (glider.isElytraFlying()) {
                    var look = glider.getLookVec();
                    double x = mcc$get$motionX(glider), y = mcc$get$motionY(glider), z = mcc$get$motionZ(glider);
                    mcc$set$motionX(glider, x + look.x * 0.1D + (look.x * 1.5D - x) * 0.5D);
                    mcc$set$motionY(glider, y + look.y * 0.1D + (look.y * 1.5D - y) * 0.5D);
                    mcc$set$motionZ(glider, z + look.z * 0.1D + (look.z * 1.5D - z) * 0.5D);
                }
                setPosition(mcc$get$posX(glider), mcc$get$posY(glider), mcc$get$posZ(glider));
                mcc$set$motionX(this, mcc$get$motionX(glider));
                mcc$set$motionY(this, mcc$get$motionY(glider));
                mcc$set$motionZ(this, mcc$get$motionZ(glider));
            }
        } else {
            mcc$set$motionX(this, mcc$get$motionX(this) * 1.15D);
            mcc$set$motionZ(this, mcc$get$motionZ(this) * 1.15D);
            mcc$set$motionY(this, mcc$get$motionY(this) + 0.04D);
            move(legacyconnector.v1_12_2.net.minecraft.entity.MoverType.SELF, mcc$get$motionX(this), mcc$get$motionY(this), mcc$get$motionZ(this));
        }
        double x = mcc$get$motionX(this), y = mcc$get$motionY(this), z = mcc$get$motionZ(this);
        mcc$set$rotationYaw(this, mcc$turned(mcc$get$prevRotationYaw(this), (float) (Math.atan2(x, z) * 57.2957763671875D)));
        mcc$set$rotationPitch(this, mcc$turned(mcc$get$prevRotationPitch(this), (float) (Math.atan2(y, (float) Math.sqrt(x * x + z * z)) * 57.2957763671875D)));
        if (fireworkAge == 0 && !isSilent()) {
            world.playSound(null, mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this), legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_FIREWORK_LAUNCH,
                    legacyconnector.v1_12_2.net.minecraft.util.SoundCategory.AMBIENT, 3.0F, 1.0F);
        }
        ++fireworkAge;
        if (world.isRemote && fireworkAge % 2 < 2) {
            world.spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.FIREWORKS_SPARK, mcc$get$posX(this), mcc$get$posY(this) - 0.3D, mcc$get$posZ(this),
                    rand.nextGaussian() * 0.05D, -mcc$get$motionY(this) * 0.5D, rand.nextGaussian() * 0.05D);
        }
        if (!world.isRemote && fireworkAge > mcc$lifetime) {
            world.setEntityState(this, (byte) 17);
            dealExplosionDamage();
            setDead();
        }
    }

    /** A fifth of the way from the last angle to the new one, the short way round. */
    private static float mcc$turned(float last, float now) {
        while (now - last < -180.0F) last -= 360.0F;
        while (now - last >= 180.0F) last += 360.0F;
        return last + (now - last) * 0.2F;
    }

    private legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound mcc$fireworks() {
        var item = getDataManager().get(FIREWORK_ITEM);
        return item.isEmpty() ? null : item.getSubCompound("Fireworks");
    }

    /** Five points and two for each star, less with the distance, to all it can see within five blocks. */
    private void dealExplosionDamage() {
        var fireworks = mcc$fireworks();
        var stars = fireworks == null ? null : fireworks.getTagList("Explosions", 10);
        if (stars == null || stars.isEmpty()) return;
        float damage = 5 + stars.tagCount() * 2;
        var source = legacyconnector.v1_12_2.net.minecraft.util.DamageSource.FIREWORKS;
        if (mcc$boosted != null) mcc$boosted.attackEntityFrom(source, damage);
        World world = mcc$get$world(this);
        var from = new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d(mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this));
        for (Object o : world.getEntitiesWithinAABB(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.class, getEntityBoundingBox().grow(5.0D))) {
            var target = (legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase) o;
            if (target == mcc$boosted || getDistanceSq(target) > 25.0D) continue;
            for (int half = 0; half < 2; ++half) {
                var hit = world.rayTraceBlocks(from, new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d(mcc$get$posX(target), mcc$get$posY(target) + mcc$get$height(target) * 0.5D * half,
                        mcc$get$posZ(target)), false, true, false);
                if (hit != null && hit.typeOfHit != legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult.Type.MISS) continue;
                target.attackEntityFrom(source, damage * (float) Math.sqrt((5.0D - getDistance(target)) / 5.0D));
                break;
            }
        }
    }

    /** 17: it bursts, on the client. */
    @Override
    public void handleStatusUpdate(byte id) {
        if (id == 17 && !mcc$flownByGame() && mcc$get$world(this).isRemote) {
            mcc$get$world(this).makeFireworks(mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this), mcc$get$motionX(this), mcc$get$motionY(this),
                    mcc$get$motionZ(this), mcc$fireworks());
        }
        super.handleStatusUpdate(id);
    }

    /** 64 blocks, and not at all while it carries a glider. */
    @Override
    public boolean isInRangeToRenderDist(double distanceSq) {
        return distanceSq < 4096.0D && !isAttachedToEntity();
    }

    @Override
    public boolean isInRangeToRender3d(double x, double y, double z) {
        return super.isInRangeToRender3d(x, y, z) && !isAttachedToEntity();
    }

    @Override
    public boolean canBeAttackedWithItem() {
        return false;
    }
}
