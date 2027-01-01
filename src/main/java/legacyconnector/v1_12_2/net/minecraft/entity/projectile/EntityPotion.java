package legacyconnector.v1_12_2.net.minecraft.entity.projectile;

import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2 thrown potion: splashes its effects on the living entities nearby (lingering ones leave a cloud). */
public class EntityPotion extends EntityThrowable {
    private static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> ITEM = org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.of(6,
            legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.ITEM_STACK, EntityPotion.class, legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY,
            e -> e.mcc$thrown(),
            (e, stack) -> e.setItem(stack));

    public EntityPotion(World world) {
        super(world);
    }

    public EntityPotion(World world, EntityLivingBase thrower) {
        super(world, thrower);
    }

    public EntityPotion(World world, double x, double y, double z) {
        super(world, x, y, z);
    }

    private legacyconnector.v1_12_2.net.minecraft.item.ItemStack potion = legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY;

    public EntityPotion(World world, EntityLivingBase thrower, legacyconnector.v1_12_2.net.minecraft.item.ItemStack potion) {
        super(world, thrower);
        setItem(potion);
    }

    public EntityPotion(World world, double x, double y, double z, legacyconnector.v1_12_2.net.minecraft.item.ItemStack potion) {
        super(world, x, y, z);
        setItem(potion);
    }

    /** The potion thrown; as in 1.12.2 anything but the game's own splash and lingering potion counts as an empty splash potion. */
    public legacyconnector.v1_12_2.net.minecraft.item.ItemStack getPotion() {
        var thrown = mcc$thrown();
        var item = thrown.getItem();
        return item == legacyconnector.v1_12_2.net.minecraft.init.Items.SPLASH_POTION || item == legacyconnector.v1_12_2.net.minecraft.init.Items.LINGERING_POTION ? thrown
                : new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.SPLASH_POTION);
    }

    private legacyconnector.v1_12_2.net.minecraft.item.ItemStack mcc$thrown() {
        if (!mcc$hosted() && mcc$entity instanceof net.minecraft.world.entity.projectile.ThrownPotion t) {
            return org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(t.getItem());
        }
        return potion;
    }

    public void setItem(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        potion = stack == null ? legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY : stack;
        if (!mcc$hosted() && mcc$entity instanceof net.minecraft.world.entity.projectile.ThrownPotion t) {
            t.setItem(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(potion));
        }
    }

    @Override
    protected float getGravityVelocity() {
        return 0.05F;
    }

    protected EntityPotion(net.minecraft.world.entity.Entity modern) {
        super(modern);
    }

    private boolean mcc$server() {
        return mcc$entity != null && !mcc$entity.level().isClientSide();
    }

    @Override
    protected void onImpact(RayTraceResult result) {
        if (!mcc$server()) return;
        var stack = getPotion();
        var effects = legacyconnector.v1_12_2.net.minecraft.potion.PotionUtils.getEffectsFromStack(stack);
        var level = mcc$entity.level();
        var type = legacyconnector.v1_12_2.net.minecraft.potion.PotionUtils.getPotionFromItem(stack);
        boolean lingering = stack.getItem() == legacyconnector.v1_12_2.net.minecraft.init.Items.LINGERING_POTION;
        boolean water = type == legacyconnector.v1_12_2.net.minecraft.init.PotionTypes.WATER && effects.isEmpty();
        if (water && result.typeOfHit == RayTraceResult.Type.BLOCK) {
            var at = result.getBlockPos().offset(result.sideHit);
            mcc$extinguish(at, result.sideHit);
            for (var side : legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.Plane.HORIZONTAL.facings()) mcc$extinguish(at.offset(side), side);
        }
        if (water) {
            for (Object o : mcc$world().getEntitiesWithinAABB(EntityLivingBase.class, getEntityBoundingBox().grow(4.0D, 2.0D, 4.0D))) {
                var near = (EntityLivingBase) o;
                if (mcc$waterHurts(near) && getDistanceSq(near) < 16.0D) near.attackEntityFrom(DamageSource.DROWN, 1.0F);
            }
        } else if (effects.isEmpty()) {
            // nothing in it: only the bottle breaks
        } else if (lingering) {
            mcc$leaveCloud(stack, type);
        } else {
            var box = mcc$entity.getBoundingBox().inflate(4.0D, 2.0D, 4.0D);
            for (var living : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, box)) {
                if (!living.isAffectedByPotions()) continue;
                double d = mcc$entity.distanceToSqr(living);
                if (d >= 16.0D) continue;
                double scale = 1.0D - Math.sqrt(d) / 4.0D;
                if (result.entityHit != null && result.entityHit.mcc$entity == living) scale = 1.0D;
                for (var e : effects) {
                    var m = e.mcc$toModern();
                    if (m == null) continue;
                    if (m.getEffect().value().isInstantenous()) {
                        m.getEffect().value().applyInstantenousEffect(mcc$entity, getThrower() == null ? null : getThrower().mcc$entity, living, m.getAmplifier(), scale);
                    } else {
                        int duration = (int) (scale * org.kylebeep.legacyconnector.core.EndlessEffects.toOld(m) + 0.5D);
                        if (duration > 20) living.addEffect(new net.minecraft.world.effect.MobEffectInstance(m.getEffect(),
                                org.kylebeep.legacyconnector.core.EndlessEffects.toModern(duration), m.getAmplifier(),
                                m.isAmbient(), m.isVisible()), mcc$entity);
                    }
                }
            }
        }
        level.levelEvent(type.hasInstantEffect() ? 2007 : 2002, mcc$entity.blockPosition(), legacyconnector.v1_12_2.net.minecraft.potion.PotionUtils.getColor(stack));
        setDead();
    }

    /**
     * EntityPotion.makeAreaOfEffectCloud: the cloud has the potion itself, whose effects it gives for a quarter of their time, and beside it only the
     * effects the bottle has of its own; a colour of the bottle is the cloud's.
     */
    private void mcc$leaveCloud(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack, legacyconnector.v1_12_2.net.minecraft.potion.PotionType type) {
        var cloud = new legacyconnector.v1_12_2.net.minecraft.entity.EntityAreaEffectCloud(mcc$world(), mcc$x(), mcc$y(), mcc$z());
        cloud.setOwner(getThrower());
        cloud.setRadius(3.0F);
        cloud.setRadiusOnUse(-0.5F);
        cloud.setWaitTime(10);
        cloud.setRadiusPerTick(-cloud.getRadius() / cloud.getDuration());
        cloud.setPotion(type);
        for (var own : legacyconnector.v1_12_2.net.minecraft.potion.PotionUtils.getFullEffectsFromItem(stack)) {
            cloud.addEffect(new legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect(own));
        }
        var tag = stack.getTagCompound();
        if (tag != null && tag.hasKey("CustomPotionColor", 99)) cloud.setColor(tag.getInteger("CustomPotionColor"));
        mcc$world().spawnEntity(cloud);
    }

    private void mcc$extinguish(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos at, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing side) {
        mcc$world().extinguishFire(null, at.offset(side), side.getOpposite());
    }

    /** The mobs a water bottle hurts. */
    public static boolean mcc$waterHurts(EntityLivingBase mob) {
        return mob instanceof legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityEnderman || mob instanceof legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityBlaze;
    }

    /** 1.8: made and thrown at once. */
    public EntityPotion(World world, EntityLivingBase thrower, Void thrown) {
        super(world, thrower, thrown);
    }

    /** 1.8: made and thrown at once. */
    public EntityPotion(World world, EntityLivingBase thrower, legacyconnector.v1_12_2.net.minecraft.item.ItemStack potion, Void thrown) {
        super(world, thrower, thrown);
        setItem(potion);
    }

    @Override
    protected float getVelocity() {
        return 0.5F;
    }

    @Override
    protected float getInaccuracy() {
        return -20.0F;
    }

    /** 1.8: the potion by its damage value, made and thrown at once. */
    public EntityPotion(World world, EntityLivingBase thrower, int damage) {
        this(world, thrower, org.kylebeep.legacyconnector.v1_8_9.bridge.Redirects189.splashPotion(damage), null);
    }

    /** 1.8: the potion by its damage value. */
    public EntityPotion(World world, double x, double y, double z, int damage) {
        this(world, x, y, z, org.kylebeep.legacyconnector.v1_8_9.bridge.Redirects189.splashPotion(damage));
    }

    /** 1.8: the potion by its damage value. */
    public void setPotionDamage(int damage) {
        setItem(org.kylebeep.legacyconnector.v1_8_9.bridge.Redirects189.splashPotion(damage));
    }

    @Override
    protected void writeEntityToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (!mcc$hosted() && mcc$entity instanceof net.minecraft.world.entity.projectile.ThrownPotion && mcc$ownTag(tag)) return;
        var stack = getPotion(); // what a mod's class answers, and an empty splash potion for a bottle without one
        if (!stack.isEmpty()) tag.setTag("Potion", stack.writeToNBT(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound()));
    }

    @Override
    protected void readEntityFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (!mcc$hosted() && mcc$entity instanceof net.minecraft.world.entity.projectile.ThrownPotion && mcc$ownTag(tag)) return;
        var stack = new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(tag.getCompoundTag("Potion"));
        if (!stack.isEmpty()) setItem(stack);
        // the layer's saves from before had no potion: such a bottle flies on empty
        else if (tag.hasKey("Potion") || !mcc$ownTag(tag)) setDead();
    }
}
