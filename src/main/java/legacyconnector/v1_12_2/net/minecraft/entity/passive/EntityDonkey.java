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

/** 1.12.2 donkey. */
public class EntityDonkey extends AbstractChestHorse {
    public EntityDonkey(World world) {
        super(world);
        mcc$kindSize(1.3964844F, 1.6F);
    }

    protected EntityDonkey(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.animal.equine.Donkey mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.animal.equine.Donkey m ? m : null;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        if (mcc$hosted()) super.getAmbientSound();
        return legacy(SoundEvents.DONKEY_AMBIENT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        if (mcc$hosted()) super.getHurtSound(source);
        return legacy(SoundEvents.DONKEY_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        if (mcc$hosted()) super.getDeathSound();
        return legacy(SoundEvents.DONKEY_DEATH);
    }

    @Override
    public boolean canMateWith(EntityAnimal other) {
        if (!mcc$hosted()) return super.canMateWith(other);
        return other != this && (other instanceof EntityDonkey || other instanceof EntityHorse) && canMate() && ((AbstractHorse) other).canMate();
    }

    /** A mule with a horse. */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.entity.EntityAgeable createChild(legacyconnector.v1_12_2.net.minecraft.entity.EntityAgeable ageable) {
        AbstractHorse child = ageable instanceof EntityHorse ? new EntityMule(mcc$get$world(this)) : new EntityDonkey(mcc$get$world(this));
        setOffspringAttributes(ageable, child);
        return child;
    }

    @Override
    protected ResourceLocation getLootTable() {
        return new ResourceLocation("minecraft", "entities/donkey");
    }
}
