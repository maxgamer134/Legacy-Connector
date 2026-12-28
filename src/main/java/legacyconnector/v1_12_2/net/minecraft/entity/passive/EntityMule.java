package legacyconnector.v1_12_2.net.minecraft.entity.passive;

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

/** 1.12.2 mule. */
public class EntityMule extends AbstractChestHorse {
    public EntityMule(World world) {
        super(world);
        mcc$kindSize(1.3964844F, 1.6F);
    }

    protected EntityMule(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.animal.equine.Mule mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.animal.equine.Mule m ? m : null;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        if (mcc$hosted()) super.getAmbientSound();
        return legacy(SoundEvents.MULE_AMBIENT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        if (mcc$hosted()) super.getHurtSound(source);
        return legacy(SoundEvents.MULE_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        if (mcc$hosted()) super.getDeathSound();
        return legacy(SoundEvents.MULE_DEATH);
    }

    @Override
    protected void playChestEquipSound() {
        playSound(legacy(SoundEvents.MULE_CHEST), 1.0F, (getRNG().nextFloat() - getRNG().nextFloat()) * 0.2F + 1.0F);
    }

    @Override
    protected ResourceLocation getLootTable() {
        return new ResourceLocation("minecraft", "entities/mule");
    }
}
