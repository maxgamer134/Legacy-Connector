package legacyconnector.v1_7_10.net.minecraft.entity.monster;

import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntitySmallFireball;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** 1.7.10 blaze: the on-fire flag is bit 0 of watcher slot 16. */
public class EntityBlaze extends EntityMob {
    /** View of a modern vanilla mob (mods test and cast vanilla mobs against this class). */
    public EntityBlaze(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    public EntityBlaze(World world) {
        super(world);
        this.isImmuneToFire = true;
        mcc$kindSize(0.6F, 1.8F);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataWatcher.addObject(16, (byte) 0);
    }

    public boolean func_70845_n() {
        if (mcc$entity instanceof net.minecraft.world.entity.monster.Blaze blaze && !mcc$hosted()) return blaze.isOnFire();
        return (dataWatcher.getWatchableObjectByte(16) & 1) != 0;
    }

    /** The SRG name of {@link #func_70844_e} (1.7.10's mappings name it {@code func_70844_e}); shim code still calls this one. */
    public void func_70844_a(boolean onFire) {
        func_70844_e(onFire);
    }

    public void func_70844_e(boolean onFire) {
        if (mcc$entity instanceof net.minecraft.world.entity.monster.Blaze blaze && !mcc$hosted()) {
            org.kylebeep.legacyconnector.v1_7_10.entity.ModernAccess.setCharged(blaze, onFire);
            return;
        }
        byte flags = dataWatcher.getWatchableObjectByte(16);
        dataWatcher.updateObject(16, (byte) (onFire ? flags | 1 : flags & -2));
    }

    /** It glows. */
    @Override
    public int getBrightnessForRender(float partial) {
        return 15728880;
    }

    private float heightOffset = 0.5F;
    private int heightOffsetUpdateTime;
    private int field_70846_g;

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(6.0D);
    }

    @Override
    public boolean mcc$answers(String method) {
        return method.equals("isBurning") || super.mcc$answers(method);
    }

    /** Water hurts it; it rises to a target above it, falls slowly, crackles and smokes. */
    @Override
    public void onLivingUpdate() {
        if (mcc$hosted()) {
            World world = mcc$world();
            if (!world.isRemote) {
                if (isWet()) attackEntityFrom(DamageSource.drown, 1.0F);
                if (--heightOffsetUpdateTime <= 0) {
                    heightOffsetUpdateTime = 100;
                    heightOffset = 0.5F + (float) rand.nextGaussian() * 3.0F;
                }
                Entity target = getEntityToAttack();
                if (target != null && mcc$get$posY(target) + target.getEyeHeight() > mcc$get$posY(this) + getEyeHeight() + heightOffset) {
                    mcc$set$motionY(this, mcc$get$motionY(this) + (0.30000001192092896D - mcc$get$motionY(this)) * 0.30000001192092896D);
                }
            }
            double x = mcc$get$posX(this), y = mcc$get$posY(this), z = mcc$get$posZ(this);
            if (rand.nextInt(24) == 0) world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "fire.fire", 1.0F + rand.nextFloat(), rand.nextFloat() * 0.7F + 0.3F);
            if (!mcc$get$onGround(this) && mcc$get$motionY(this) < 0.0D) mcc$set$motionY(this, mcc$get$motionY(this) * 0.6D);
            for (int i = 0; i < 2; i++) {
                world.spawnParticle("largesmoke", x + (rand.nextDouble() - 0.5D) * mcc$get$width(this), y + rand.nextDouble() * mcc$get$height(this),
                        z + (rand.nextDouble() - 0.5D) * mcc$get$width(this), 0.0D, 0.0D, 0.0D);
            }
        }
        super.onLivingUpdate();
    }

    /** Up close it hits; within 30 blocks it lights up for three seconds, then sends three small fireballs and rests for five. */
    @Override
    protected void attackEntity(Entity target, float distance) {
        var box = mcc$get$boundingBox(target);
        var own = mcc$get$boundingBox(this);
        if (attackTime <= 0 && distance < 2.0F && box.maxY > own.minY && box.minY < own.maxY) {
            attackTime = 20;
            attackEntityAsMob(target);
        } else if (distance < 30.0F) {
            double dx = mcc$get$posX(target) - mcc$get$posX(this);
            double dy = box.minY + mcc$get$height(target) / 2.0F - (mcc$get$posY(this) + mcc$get$height(this) / 2.0F);
            double dz = mcc$get$posZ(target) - mcc$get$posZ(this);
            if (attackTime == 0) {
                ++field_70846_g;
                if (field_70846_g == 1) {
                    attackTime = 60;
                    func_70844_e(true);
                } else if (field_70846_g <= 4) {
                    attackTime = 6;
                } else {
                    attackTime = 100;
                    field_70846_g = 0;
                    func_70844_e(false);
                }
                if (field_70846_g > 1) {
                    float spread = legacyconnector.v1_7_10.net.minecraft.util.MathHelper.sqrt_float(distance) * 0.5F;
                    World world = mcc$world();
                    world.playAuxSFXAtEntity(null, 1009, (int) mcc$get$posX(this), (int) mcc$get$posY(this), (int) mcc$get$posZ(this), 0);
                    var fireball = new EntitySmallFireball(world, this, dx + rand.nextGaussian() * spread, dy, dz + rand.nextGaussian() * spread);
                    mcc$set$posY(fireball, mcc$get$posY(this) + mcc$get$height(this) / 2.0F + 0.5D);
                    world.spawnEntityInWorld(fireball);
                }
            }
            mcc$set$rotationYaw(this, (float) (Math.atan2(dz, dx) * 180.0D / 3.1415927410125732D) - 90.0F);
            hasAttacked = true;
        }
    }

    /** Flames show while it attacks; the fire itself never catches it. */
    @Override
    public boolean isBurning() {
        return mcc$hosted() ? func_70845_n() : super.isBurning();
    }

    @Override
    public float getBrightness(float partial) {
        return 1.0F;
    }

    @Override
    protected boolean isValidLightLevel() {
        return true;
    }

    @Override
    protected void fall(float distance) {}

    @Override
    protected Item getDropItem() {
        return Items.blaze_rod;
    }

    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        if (!recentlyHit) return;
        int n = rand.nextInt(2 + looting);
        for (int i = 0; i < n; i++) dropItem(Items.blaze_rod, 1);
    }

    @Override
    protected String getLivingSound() {
        return "mob.blaze.breathe";
    }

    @Override
    protected String getHurtSound() {
        return "mob.blaze.hit";
    }

    @Override
    protected String getDeathSound() {
        return "mob.blaze.death";
    }
}
