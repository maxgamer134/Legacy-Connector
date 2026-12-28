package legacyconnector.v1_12_2.net.minecraft.entity.monster;

import static org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy;

import legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.init.MobEffects;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.EntityDataManager;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.SoundEvent;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.sounds.SoundEvents;

/** 1.12.2 illusioner: shoots arrows and casts blindness and mirror images. */
public class EntityIllusionIllager extends EntitySpellcasterIllager implements legacyconnector.v1_12_2.net.minecraft.entity.IRangedAttackMob {
    public EntityIllusionIllager(World world) {
        super(world);
        mcc$kindSize(0.6F, 1.95F);
        experienceValue = 5;
    }

    /** Illagers without a team stand together. */
    @Override
    public boolean isOnSameTeam(legacyconnector.v1_12_2.net.minecraft.entity.Entity entity) {
        if (super.isOnSameTeam(entity)) return true;
        return entity instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living && living.getCreatureAttribute() == legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureAttribute.ILLAGER
                && getTeam() == null && entity.getTeam() == null;
    }

    protected EntityIllusionIllager(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    @Override
    public IllagerArmPose getArmPose() {
        if (isSpellcasting()) return IllagerArmPose.SPELLCASTING;
        return isAggressive(1) ? IllagerArmPose.BOW_AND_ARROW : IllagerArmPose.CROSSED;
    }

    protected net.minecraft.world.entity.monster.illager.Illusioner mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.monster.illager.Illusioner m ? m : null;
    }

    /** Phantom: the ticks left of the mirror images' slide to their new places. */
    @Deprecated
    public int ghostTime;
    private int mcc$local_ghostTime;

    public static int mcc$get$ghostTime(EntityIllusionIllager e) {
        var m = e.mcc$self();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.ILLUSION_ILLAGER_GHOST_TIME.getInt(m) : e.mcc$local_ghostTime;
    }

    public static void mcc$set$ghostTime(EntityIllusionIllager e, int v) {
        var m = e.mcc$self();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.ILLUSION_ILLAGER_GHOST_TIME.set(m, v);
        else e.mcc$local_ghostTime = v;
    }

    @Override
    protected void initEntityAI() {
        super.initEntityAI();
        tasks.addTask(0, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAISwimming(this));
        tasks.addTask(1, new AICastingApell());
        tasks.addTask(4, new AIMirriorSpell());
        tasks.addTask(5, new AIBlindnessSpell());
        tasks.addTask(6, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIAttackRangedBow(this, 0.5D, 20, 15.0F));
        tasks.addTask(8, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWander(this, 0.6D));
        tasks.addTask(9, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWatchClosest(this, EntityPlayer.class, 3.0F, 1.0F));
        tasks.addTask(10, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWatchClosest(this, legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving.class, 8.0F));
        targetTasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIHurtByTarget(this, true, EntityIllusionIllager.class));
        targetTasks.addTask(2, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAINearestAttackableTarget<>(this, EntityPlayer.class, true).setUnseenMemoryTicks(300));
        targetTasks.addTask(3, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAINearestAttackableTarget<>(this, legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityVillager.class, false).setUnseenMemoryTicks(300));
        targetTasks.addTask(3, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAINearestAttackableTarget<>(this, EntityIronGolem.class, false).setUnseenMemoryTicks(300));
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData onInitialSpawn(legacyconnector.v1_12_2.net.minecraft.world.DifficultyInstance difficulty, legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData data) {
        if (mcc$hosted()) {
            setItemStackToSlot(legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.MAINHAND, new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.BOW));
        }
        return super.onInitialSpawn(difficulty, data);
    }

    @Override
    protected SoundEvent getSpellSound() {
        return legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_ILLAGER_CAST_SPELL;
    }

    @Override
    protected ResourceLocation getLootTable() {
        return legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTableList.EMPTY;
    }

    public boolean isAggressive() {
        return isAggressive(1);
    }

    /** Where its four images stood [0] and stand [1], beside it. */
    private final Vec3d[][] renderLocations = new Vec3d[2][4];

    {
        for (Vec3d[] row : renderLocations) java.util.Arrays.fill(row, new Vec3d(0.0D, 0.0D, 0.0D));
    }

    /** The images reach further than it does. */
    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        return getEntityBoundingBox().grow(3.0D, 0.0D, 3.0D);
    }

    /** Unseen it shows four images that change places every minute and gather on it when it is hit. */
    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        World world = mcc$world();
        if (mcc$self() != null || !mcc$hosted() || world == null || !world.isRemote || !isInvisible()) return;
        if (--mcc$local_ghostTime < 0) mcc$local_ghostTime = 0;
        int hurt = mcc$get$hurtTime(this);
        if (hurt != 1 && mcc$get$ticksExisted(this) % 1200 != 0) {
            if (hurt == mcc$get$maxHurtTime(this) - 1) {
                mcc$local_ghostTime = 3;
                for (int i = 0; i < 4; i++) {
                    renderLocations[0][i] = renderLocations[1][i];
                    renderLocations[1][i] = new Vec3d(0.0D, 0.0D, 0.0D);
                }
            }
            return;
        }
        mcc$local_ghostTime = 3;
        for (int i = 0; i < 4; i++) {
            renderLocations[0][i] = renderLocations[1][i];
            renderLocations[1][i] = new Vec3d((-6.0F + rand.nextInt(13)) * 0.5D, Math.max(0, rand.nextInt(6) - 4), (-6.0F + rand.nextInt(13)) * 0.5D);
        }
        float width = mcc$get$width(this), height = mcc$get$height(this);
        for (int i = 0; i < 16; i++) {
            world.spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.CLOUD, mcc$x() + (rand.nextDouble() - 0.5D) * width, mcc$y() + rand.nextDouble() * height,
                    mcc$z() + (rand.nextDouble() - 0.5D) * width, 0.0D, 0.0D, 0.0D);
        }
        world.playSound(mcc$x(), mcc$y(), mcc$z(), legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_ILLAGER_MIRROR_MOVE, getSoundCategory(), 1.0F, 1.0F, false);
    }

    /** The places of the images, sliding for three ticks from the old ones to the new. */
    public Vec3d[] getRenderLocations(float partialTicks) {
        var m = mcc$self();
        if (m != null) {
            return java.util.Arrays.stream(m.getIllusionOffsets(partialTicks)).map(v -> new Vec3d(v.x, v.y, v.z)).toArray(Vec3d[]::new);
        }
        if (mcc$local_ghostTime <= 0) return renderLocations[1];
        double back = Math.pow((mcc$local_ghostTime - partialTicks) / 3.0F, 0.25D);
        Vec3d[] at = new Vec3d[4];
        for (int i = 0; i < 4; i++) at[i] = renderLocations[1][i].scale(1.0D - back).add(renderLocations[0][i].scale(back));
        return at;
    }

    /** Blinds each new target once, where it is harder than normal. */
    class AIBlindnessSpell extends AIUseSpell {
        private int lastTargetId;

        @Override
        public boolean shouldExecute() {
            if (!super.shouldExecute() || getAttackTarget() == null || getAttackTarget().getEntityId() == lastTargetId) return false;
            return mcc$world().getDifficultyForLocation(new BlockPos(EntityIllusionIllager.this)).isHarderThan(legacyconnector.v1_12_2.net.minecraft.world.EnumDifficulty.NORMAL.ordinal());
        }

        @Override
        public void startExecuting() {
            super.startExecuting();
            lastTargetId = getAttackTarget().getEntityId();
        }

        @Override
        protected int getCastingTime() {
            return 20;
        }

        @Override
        protected int getCastingInterval() {
            return 180;
        }

        @Override
        protected void castSpell() {
            getAttackTarget().addPotionEffect(new PotionEffect(MobEffects.BLINDNESS, 400));
        }

        @Override
        protected SoundEvent getSpellPrepareSound() {
            return legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_ILLAGER_PREPARE_BLINDNESS;
        }

        @Override
        protected SpellType getSpellType() {
            return SpellType.BLINDNESS;
        }
    }

    /** Becomes invisible, which makes its images appear. */
    class AIMirriorSpell extends AIUseSpell {
        @Override
        public boolean shouldExecute() {
            return super.shouldExecute() && !isPotionActive(MobEffects.INVISIBILITY);
        }

        @Override
        protected int getCastingTime() {
            return 20;
        }

        @Override
        protected int getCastingInterval() {
            return 340;
        }

        @Override
        protected void castSpell() {
            addPotionEffect(new PotionEffect(MobEffects.INVISIBILITY, 1200));
        }

        @Override
        protected SoundEvent getSpellPrepareSound() {
            return legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_ILLAGER_PREPARE_MIRROR;
        }

        @Override
        protected SpellType getSpellType() {
            return SpellType.DISAPPEAR;
        }
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(32.0D);
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.5D);
        getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE).setBaseValue(18.0D);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return legacy(SoundEvents.ILLUSIONER_AMBIENT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return legacy(SoundEvents.ILLUSIONER_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return legacy(SoundEvents.ILLUSIONER_DEATH);
    }

    @Override
    public void attackEntityWithRangedAttack(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase target, float distanceFactor) {
        if (mcc$hosted()) {
            if (target != null) mcc$shootAt(target, distanceFactor);
            return;
        }
        if (mcc$entity instanceof net.minecraft.world.entity.monster.RangedAttackMob r && target != null && target.mcc$entity instanceof net.minecraft.world.entity.LivingEntity l) {
            r.performRangedAttack(l, distanceFactor);
        }
    }

    protected legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityArrow createArrowEntity(float distanceFactor) {
        var arrow = new legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityTippedArrow(mcc$get$world(this), this);
        arrow.setEnchantmentEffectsFromEntity(this, distanceFactor);
        return arrow;
    }

    /** EntityIllusionIllager's shot (the host of a mod's illusioner asks {@link #attackEntityWithRangedAttack} itself). */
    private void mcc$shootAt(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase target, float distanceFactor) {
        World world = mcc$get$world(this);
        var arrow = createArrowEntity(distanceFactor);
        if (getHeldItemMainhand().getItem() instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemBow bow) arrow = bow.customizeArrow(arrow);
        double x = mcc$get$posX(target) - mcc$get$posX(this);
        double y = target.getEntityBoundingBox().minY + mcc$get$height(target) / 3.0F - mcc$get$posY(arrow);
        double z = mcc$get$posZ(target) - mcc$get$posZ(this);
        double far = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sqrt(x * x + z * z);
        arrow.shoot(x, y + far * 0.20000000298023224D, z, 1.6F, 14 - world.getDifficulty().getId() * 4);
        playSound(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_SKELETON_SHOOT, 1.0F, 1.0F / (getRNG().nextFloat() * 0.4F + 0.8F));
        world.spawnEntity(arrow);
    }

    @Override
    public void setSwingingArms(boolean swinging) {
        setAggressive(1, swinging);
    }
}
