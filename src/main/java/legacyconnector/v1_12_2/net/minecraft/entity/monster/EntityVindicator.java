package legacyconnector.v1_12_2.net.minecraft.entity.monster;

import static org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy;

import legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.EntityDataManager;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.SoundEvent;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.sounds.SoundEvents;

/** 1.12.2 vindicator: an axe-wielding illager. */
public class EntityVindicator extends AbstractIllager {
    public EntityVindicator(World world) {
        super(world);
        mcc$kindSize(0.6F, 1.95F);
    }

    protected EntityVindicator(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.monster.illager.Vindicator mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.monster.illager.Vindicator m ? m : null;
    }

    @Override
    protected void initEntityAI() {
        tasks.addTask(0, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAISwimming(this));
        tasks.addTask(4, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIAttackMelee(this, 1.0D, false));
        tasks.addTask(8, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWander(this, 0.6D));
        tasks.addTask(9, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWatchClosest(this, EntityPlayer.class, 3.0F, 1.0F));
        tasks.addTask(10, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWatchClosest(this, legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving.class, 8.0F));
        targetTasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIHurtByTarget(this, true, AbstractIllager.class));
        targetTasks.addTask(2, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAINearestAttackableTarget<>(this, EntityPlayer.class, true));
        targetTasks.addTask(3, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAINearestAttackableTarget<>(this, legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityVillager.class, true));
        targetTasks.addTask(3, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAINearestAttackableTarget<>(this, EntityIronGolem.class, true));
        targetTasks.addTask(4, new JohnnysTarget());
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(24.0D);
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.3499999940395355D);
        getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE).setBaseValue(12.0D);
        getEntityAttribute(SharedMonsterAttributes.ATTACK_DAMAGE).setBaseValue(5.0D);
    }

    public boolean isAggressive() {
        return isAggressive(1);
    }

    public void setAggressive(boolean aggressive) {
        setAggressive(1, aggressive);
    }

    @Override
    public IllagerArmPose getArmPose() {
        return isAggressive() ? IllagerArmPose.ATTACKING : IllagerArmPose.CROSSED;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return legacy(SoundEvents.VINDICATOR_AMBIENT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return legacy(SoundEvents.VINDICATOR_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return legacy(SoundEvents.VINDICATOR_DEATH);
    }

    @Override
    protected ResourceLocation getLootTable() {
        return new ResourceLocation("minecraft", "entities/vindication_illager");
    }

    private boolean johnny;

    /** Named Johnny: after everything that lives. */
    private final class JohnnysTarget extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAINearestAttackableTarget<legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase> {
        JohnnysTarget() {
            super(EntityVindicator.this, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.class, 0, true, true, e -> e instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living && living.attackable());
        }

        @Override
        public boolean shouldExecute() {
            return johnny && super.shouldExecute();
        }
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData onInitialSpawn(legacyconnector.v1_12_2.net.minecraft.world.DifficultyInstance difficulty, legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData data) {
        data = super.onInitialSpawn(difficulty, data);
        if (mcc$hosted()) {
            setEquipmentBasedOnDifficulty(difficulty);
            setEnchantmentBasedOnDifficulty(difficulty);
        }
        return data;
    }

    @Override
    protected void setEquipmentBasedOnDifficulty(legacyconnector.v1_12_2.net.minecraft.world.DifficultyInstance difficulty) {
        setItemStackToSlot(legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.MAINHAND, new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.IRON_AXE));
    }

    @Override
    protected void updateAITasks() {
        super.updateAITasks();
        if (mcc$hosted()) setAggressive(getAttackTarget() != null);
    }

    /** Illagers without a team stand together. */
    @Override
    public boolean isOnSameTeam(legacyconnector.v1_12_2.net.minecraft.entity.Entity entity) {
        if (super.isOnSameTeam(entity)) return true;
        return entity instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living && living.getCreatureAttribute() == legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureAttribute.ILLAGER
                && getTeam() == null && entity.getTeam() == null;
    }

    /** One called Johnny is after everything that lives. */
    @Override
    public void setCustomNameTag(String name) {
        super.setCustomNameTag(name);
        if (!johnny && "Johnny".equals(name)) johnny = true;
    }

    @Override
    public void writeEntityToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$self() != null && !mcc$hosted() && mcc$ownTag(tag)) return;
        if (mcc$self() != null && !mcc$hosted()) mcc$writeKept(tag, "Johnny");
        else if (johnny) tag.setBoolean("Johnny", true);
    }

    @Override
    public void readEntityFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$self() != null && !mcc$hosted() && mcc$ownTag(tag)) return;
        if (!tag.hasKey("Johnny", 99)) return;
        johnny = tag.getBoolean("Johnny");
        if (mcc$self() != null && !mcc$hosted()) mcc$readKept(tag, "Johnny");
    }
}
