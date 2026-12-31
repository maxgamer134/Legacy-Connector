package legacyconnector.v1_12_2.net.minecraft.entity.monster;

import legacyconnector.v1_12_2.net.minecraft.entity.EntityCreature;
import legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2 EntityMob: a hostile creature (spawns in the dark, attacks with its attack damage). */
public abstract class EntityMob extends EntityCreature implements IMob {
    public EntityMob(World world) {
        super(world);
        experienceValue = 5;
    }

    protected EntityMob(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.SoundCategory getSoundCategory() {
        return legacyconnector.v1_12_2.net.minecraft.util.SoundCategory.HOSTILE;
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getAttributeMap().mcc$register(SharedMonsterAttributes.ATTACK_DAMAGE);
    }

    @Override
    public float getBlockPathWeight(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        if (mcc$entity == null || !mcc$hosted()) return super.getBlockPathWeight(pos);
        return 0.5F - mcc$get$world(this).getLightBrightness(pos);
    }

    /** Dark enough to spawn (the modern monster spawn light rule). */
    protected boolean isValidLightLevel() {
        if (mcc$entity == null) return true;
        var region = mcc$region();
        var level = region != null ? region : mcc$entity.level();
        if (!(level instanceof net.minecraft.world.level.ServerLevelAccessor sla)) return true;
        return net.minecraft.world.entity.monster.Monster.isDarkEnoughToSpawn(sla, mcc$entity.blockPosition(), mcc$entity.getRandom());
    }

    @Override
    public boolean getCanSpawnHere() {
        if (mcc$entity == null) return true;
        return !mcc$peaceful() && isValidLightLevel() && super.getCanSpawnHere();
    }

    @Override
    protected boolean canDropLoot() {
        return true;
    }

    public boolean isPreventingPlayerRest(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        return true;
    }

    @Override
    protected legacyconnector.v1_12_2.net.minecraft.util.SoundEvent getSwimSound() {
        return org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy(net.minecraft.sounds.SoundEvents.HOSTILE_SWIM);
    }

    @Override
    protected legacyconnector.v1_12_2.net.minecraft.util.SoundEvent getSplashSound() {
        return org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy(net.minecraft.sounds.SoundEvents.HOSTILE_SPLASH);
    }

    @Override
    protected legacyconnector.v1_12_2.net.minecraft.util.SoundEvent getHurtSound(legacyconnector.v1_12_2.net.minecraft.util.DamageSource source) {
        return org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy(net.minecraft.sounds.SoundEvents.HOSTILE_HURT);
    }

    @Override
    protected legacyconnector.v1_12_2.net.minecraft.util.SoundEvent getDeathSound() {
        return org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy(net.minecraft.sounds.SoundEvents.HOSTILE_DEATH);
    }

    @Override
    protected legacyconnector.v1_12_2.net.minecraft.util.SoundEvent getFallSound(int height) {
        return org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy(height > 4 ? net.minecraft.sounds.SoundEvents.HOSTILE_BIG_FALL
                : net.minecraft.sounds.SoundEvents.HOSTILE_SMALL_FALL);
    }

    /** Monsters are gone at once when the game is peaceful. */
    @Override
    public void onUpdate() {
        super.onUpdate();
        if (mcc$hosted() && !mcc$get$world(this).isRemote && mcc$peaceful()) setDead();
    }

    /** Swings its arm on, and grows old three times as fast in the light, so that it despawns there sooner. */
    @Override
    public void onLivingUpdate() {
        if (mcc$hosted()) {
            updateArmSwingProgress();
            var l = mcc$living();
            if (l != null && getBrightness() > 0.5F) l.setNoActionTime(l.getNoActionTime() + 2);
        }
        super.onLivingUpdate();
    }
}
