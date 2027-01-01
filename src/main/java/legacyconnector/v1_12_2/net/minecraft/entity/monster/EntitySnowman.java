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

/** 1.12.2 snow golem: throws snowballs, wears a pumpkin. */
public class EntitySnowman extends EntityGolem implements legacyconnector.v1_12_2.net.minecraft.entity.IRangedAttackMob,
        legacyconnector.v1_12_2.net.minecraftforge.common.IShearable {
    public EntitySnowman(World world) {
        super(world);
        mcc$kindSize(0.7F, 1.9F);
    }

    protected EntitySnowman(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.animal.SnowGolem mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.animal.SnowGolem m ? m : null;
    }

    private static final DataParameter<Byte> PUMPKIN_EQUIPPED =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntitySnowman.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BYTE, net.minecraft.world.entity.animal.SnowGolem.class, "DATA_PUMPKIN_ID");

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(PUMPKIN_EQUIPPED, (byte) 16);
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(4.0D);
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.20000000298023224D);
    }

    /** Shears take the pumpkin off; it is lost. */
    @Override
    public boolean isShearable(legacyconnector.v1_12_2.net.minecraft.item.ItemStack item, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        return isPumpkinEquipped();
    }

    @Override
    public java.util.List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> onSheared(legacyconnector.v1_12_2.net.minecraft.item.ItemStack item, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, int fortune) {
        setPumpkinEquipped(false);
        return com.google.common.collect.Lists.newArrayList();
    }

    public boolean isPumpkinEquipped() {
        var m = mcc$self();
        if (m != null && !mcc$hosted()) return m.hasPumpkin();
        Byte b = dataManager.get(PUMPKIN_EQUIPPED);
        return b != null && (b & 16) != 0;
    }

    public void setPumpkinEquipped(boolean equipped) {
        var m = mcc$self();
        if (m != null && !mcc$hosted()) {
            m.setPumpkin(equipped);
            return;
        }
        Byte b = dataManager.get(PUMPKIN_EQUIPPED);
        byte v = b == null ? 0 : b;
        dataManager.set(PUMPKIN_EQUIPPED, (byte) (equipped ? v | 16 : v & -17));
    }

    @Override
    public void attackEntityWithRangedAttack(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase target, float distanceFactor) {
        if (mcc$hosted()) {
            var world = mcc$get$world(this);
            var ball = new legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntitySnowball(world, this);
            double eyes = target.mcc$y() + target.getEyeHeight() - 1.100000023841858D;
            double dx = target.mcc$x() - mcc$x();
            double dy = eyes - ball.mcc$y();
            double dz = target.mcc$z() - mcc$z();
            float arc = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sqrt(dx * dx + dz * dz) * 0.2F;
            ball.shoot(dx, dy + arc, dz, 1.6F, 12.0F);
            playSound(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_SNOWMAN_SHOOT, 1.0F, 1.0F / (getRNG().nextFloat() * 0.4F + 0.8F));
            world.spawnEntity(ball);
            return;
        }
        if (mcc$entity instanceof net.minecraft.world.entity.monster.RangedAttackMob r && target != null && target.mcc$entity instanceof net.minecraft.world.entity.LivingEntity l) {
            r.performRangedAttack(l, distanceFactor);
        }
    }

    @Override
    public void setSwingingArms(boolean swinging) {
    }

    @Override
    public float getEyeHeight() {
        return 1.7F;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return legacy(SoundEvents.SNOW_GOLEM_AMBIENT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return legacy(SoundEvents.SNOW_GOLEM_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return legacy(SoundEvents.SNOW_GOLEM_DEATH);
    }

    @Override
    protected ResourceLocation getLootTable() {
        return new ResourceLocation("minecraft", "entities/snowman");
    }

    @Override
    public void writeEntityToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$self() != null && !mcc$hosted() && mcc$ownTag(tag)) return;
        tag.setBoolean("Pumpkin", isPumpkinEquipped());
    }

    @Override
    public void readEntityFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$self() != null && !mcc$hosted() && mcc$ownTag(tag)) return;
        if (tag.hasKey("Pumpkin")) setPumpkinEquipped(tag.getBoolean("Pumpkin"));
    }

    @Override
    protected void initEntityAI() {
        tasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIAttackRanged(this, 1.25D, 20, 10.0F));
        tasks.addTask(2, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWanderAvoidWater(this, 1.0D, 1.0000001E-5F));
        tasks.addTask(3, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWatchClosest(this, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.class, 6.0F));
        tasks.addTask(4, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAILookIdle(this));
        targetTasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAINearestAttackableTarget<>(this, legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving.class, 10, true, false,
                IMob.MOB_SELECTOR));
    }

    /** Melts in water and in hot biomes, leaves a trail of snow in cold ones. */
    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        if (!mcc$hosted()) return;
        var world = mcc$get$world(this);
        if (world.isRemote) return;
        int x = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(mcc$x());
        int y = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(mcc$y());
        int z = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(mcc$z());
        if (isWet()) attackEntityFrom(DamageSource.DROWN, 1.0F);
        // 1.12 asked the biome at height 0, one for the whole column; there may be a cave biome now
        var here = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(x, y, z);
        if (world.getBiome(here).getTemperature(here) > 1.0F) attackEntityFrom(DamageSource.ON_FIRE, 1.0F);
        if (!legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory.getMobGriefingEvent(world, this)) return;
        for (int i = 0; i < 4; ++i) {
            x = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(mcc$x() + (i % 2 * 2 - 1) * 0.25F);
            y = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(mcc$y());
            z = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(mcc$z() + (i / 2 % 2 * 2 - 1) * 0.25F);
            var pos = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(x, y, z);
            if (world.getBlockState(pos).getMaterial() == legacyconnector.v1_12_2.net.minecraft.block.material.Material.AIR && world.getBiome(pos).getTemperature(pos) < 0.8F
                    && legacyconnector.v1_12_2.net.minecraft.init.Blocks.SNOW_LAYER.canPlaceBlockAt(world, pos)) {
                world.setBlockState(pos, legacyconnector.v1_12_2.net.minecraft.init.Blocks.SNOW_LAYER.getDefaultState());
            }
        }
    }
}
