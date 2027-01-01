package legacyconnector.v1_7_10.net.minecraft.entity.monster;

import legacyconnector.v1_6_4.net.minecraft.util.Ids;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureAttribute;
import legacyconnector.v1_7_10.net.minecraft.entity.IEntityLivingData;
import legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.potion.Potion;
import legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect;
import legacyconnector.v1_7_10.net.minecraft.world.EnumDifficulty;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** 1.7.10 spider: the climbing flag is bit 0 of watcher slot 16. */
public class EntitySpider extends EntityMob {
    /** View of a modern vanilla mob (mods test and cast vanilla mobs against this class). */
    public EntitySpider(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    public EntitySpider(World world) {
        super(world);
        mcc$kindSize(1.4F, 0.9F);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataWatcher.addObject(16, (byte) 0);
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(16.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.800000011920929D);
    }

    @Override
    public boolean mcc$answers(String method) {
        return switch (method) {
            case "isOnLadder", "isPotionApplicable", "playStepSound" -> true;
            default -> super.mcc$answers(method);
        };
    }

    /** It climbs whatever it walks against. */
    @Override
    public void onUpdate() {
        super.onUpdate();
        if (mcc$hosted() && !mcc$world().isRemote) setBesideClimbableBlock(mcc$get$isCollidedHorizontally(this));
    }

    @Override
    public boolean isOnLadder() {
        return mcc$hosted() ? isBesideClimbableBlock() : super.isOnLadder();
    }

    /** In the dark it hunts any player within 16 blocks, seen or not. */
    @Override
    protected Entity findPlayerToAttack() {
        return getBrightness(1.0F) < 0.5F ? mcc$world().getClosestVulnerablePlayerToEntity(this, 16.0D) : null;
    }

    /** In the light it may lose interest; from two to six blocks away it jumps at the target now and then. */
    @Override
    protected void attackEntity(Entity target, float distance) {
        if (getBrightness(1.0F) > 0.5F && rand.nextInt(100) == 0) {
            entityToAttack = null;
        } else if (distance > 2.0F && distance < 6.0F && rand.nextInt(10) == 0) {
            if (!mcc$get$onGround(this)) return;
            double dx = mcc$get$posX(target) - mcc$get$posX(this), dz = mcc$get$posZ(target) - mcc$get$posZ(this);
            float length = legacyconnector.v1_7_10.net.minecraft.util.MathHelper.sqrt_double(dx * dx + dz * dz);
            mcc$set$motionX(this, dx / length * 0.5D * 0.800000011920929D + mcc$get$motionX(this) * 0.20000000298023224D);
            mcc$set$motionZ(this, dz / length * 0.5D * 0.800000011920929D + mcc$get$motionZ(this) * 0.20000000298023224D);
            mcc$set$motionY(this, 0.4000000059604645D);
        } else {
            super.attackEntity(target, distance);
        }
    }

    @Override
    protected String getLivingSound() {
        return "mob.spider.say";
    }

    @Override
    protected String getHurtSound() {
        return "mob.spider.say";
    }

    @Override
    protected String getDeathSound() {
        return "mob.spider.death";
    }

    @Override
    protected void playStepSound(int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.block.Block block) {
        playSound("mob.spider.step", 0.15F, 1.0F);
    }

    @Override
    protected Item getDropItem() {
        return Items.string;
    }

    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        super.dropFewItems(recentlyHit, looting);
        if (recentlyHit && (rand.nextInt(3) == 0 || rand.nextInt(1 + looting) > 0)) dropItem(Items.spider_eye, 1);
    }

    @Override
    public EnumCreatureAttribute getCreatureAttribute() {
        return EnumCreatureAttribute.ARTHROPOD;
    }

    @Override
    public boolean isPotionApplicable(PotionEffect effect) {
        return (effect == null || effect.getPotionID() != Potion.poison.id) && super.isPotionApplicable(effect);
    }

    /** One in a hundred brings a skeleton on its back; on hard some of a group that spawns together share an effect (1.6 and later). */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData data) {
        data = super.onSpawnWithEgg(data);
        World world = mcc$world();
        if (!mcc$hosted() || world.isRemote || Ids.before16(getClass())) return data;
        mcc$bringSkeleton(world);
        if (data == null) {
            data = new GroupData();
            if (World.mcc$get$difficultySetting(world) == EnumDifficulty.HARD && world.rand.nextFloat() < 0.1F * mcc$localDifficulty()) ((GroupData) data).func_111104_a(world.rand);
        }
        if (data instanceof GroupData group && group.field_111105_a > 0 && Potion.potionTypes[group.field_111105_a] != null) {
            addPotionEffect(new PotionEffect(group.field_111105_a, Integer.MAX_VALUE));
        }
        return data;
    }

    /** 1.5.2 and older set a spawned mob up here, and a mod's own method took the place of this one. */
    @Override
    public void initCreature() {
        if (!mcc$hosted()) super.initCreature();
        if (mcc$hosted() && !mcc$world().isRemote && Ids.before16(getClass())) mcc$bringSkeleton(mcc$world());
    }

    private void mcc$bringSkeleton(World world) {
        if (world.rand.nextInt(100) != 0) return;
        var skeleton = new EntitySkeleton(world);
        skeleton.setLocationAndAngles(mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this), mcc$get$rotationYaw(this), 0.0F);
        mcc$setUp(skeleton, net.minecraft.world.entity.MobSpawnType.JOCKEY);
        mcc$addRider(skeleton);
    }

    /** Webs do not slow spiders. */
    @Override
    public void setInWeb() {
    }

    public boolean isBesideClimbableBlock() {
        if (mcc$entity instanceof net.minecraft.world.entity.monster.Spider spider && !mcc$hosted()) return spider.isClimbing();
        return (dataWatcher.getWatchableObjectByte(16) & 1) != 0;
    }

    public void setBesideClimbableBlock(boolean climbing) {
        if (mcc$entity instanceof net.minecraft.world.entity.monster.Spider spider && !mcc$hosted()) {
            spider.setClimbing(climbing);
            return;
        }
        byte flags = dataWatcher.getWatchableObjectByte(16);
        dataWatcher.updateObject(16, (byte) (climbing ? flags | 1 : flags & -2));
    }

    /** The spawn data of a spider: which potion effect a spider jockey's rider gets. */
    public static class GroupData implements legacyconnector.v1_7_10.net.minecraft.entity.IEntityLivingData {
        public int field_111105_a;

        public void func_111104_a(java.util.Random random) {
            int roll = random.nextInt(5);
            if (roll <= 1) field_111105_a = 1;
            else if (roll <= 2) field_111105_a = 5;
            else if (roll <= 3) field_111105_a = 14;
            else if (roll <= 4) field_111105_a = 8;
        }
    }
}
