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

/** 1.12.2 skeleton. */
public class EntitySkeleton extends AbstractSkeleton {
    public EntitySkeleton(World world) {
        super(world);
        mcc$kindSize(0.6F, 1.99F);
    }

    protected EntitySkeleton(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.monster.skeleton.Skeleton mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.monster.skeleton.Skeleton m ? m : null;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return legacy(SoundEvents.SKELETON_AMBIENT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return legacy(SoundEvents.SKELETON_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return legacy(SoundEvents.SKELETON_DEATH);
    }

    @Override
    protected SoundEvent getStepSound() {
        return legacy(SoundEvents.SKELETON_STEP);
    }

    @Override
    protected ResourceLocation getLootTable() {
        return new ResourceLocation("minecraft", "entities/skeleton");
    }

    /** A charged creeper's blast leaves its head. */
    @Override
    public void onDeath(DamageSource cause) {
        super.onDeath(cause);
        if (mcc$hosted() && !mcc$get$world(this).isRemote) {
            mcc$leaveHead(cause, new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.SKULL, 1, 0));
        }
    }

    /** Shoots spectral arrows with some in its other hand, and tips its arrows with the ones it holds there. */
    @Override
    protected legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityArrow getArrow(float distanceFactor) {
        var other = getItemStackFromSlot(legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.OFFHAND);
        if (other.getItem() == legacyconnector.v1_12_2.net.minecraft.init.Items.SPECTRAL_ARROW) {
            var spectral = new legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntitySpectralArrow(mcc$get$world(this), this);
            spectral.setEnchantmentEffectsFromEntity(this, distanceFactor);
            return spectral;
        }
        var arrow = super.getArrow(distanceFactor);
        if (other.getItem() == legacyconnector.v1_12_2.net.minecraft.init.Items.TIPPED_ARROW
                && arrow instanceof legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityTippedArrow tipped) tipped.setPotionEffect(other);
        return arrow;
    }
}
