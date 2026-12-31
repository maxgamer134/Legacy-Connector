package legacyconnector.v1_7_10.net.minecraft.entity.monster;

import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityCreature;
import legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.monster.Monster;

/** 1.7.10 EntityMob: hostile old-AI behaviour (target the nearest player, melee in reach, retaliate, prefer dark). */
public abstract class EntityMob extends EntityCreature implements IMob {
    /** View of a modern vanilla mob (mods test and cast vanilla mobs against this class). */
    protected EntityMob(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    public EntityMob(World world) {
        super(world);
        this.experienceValue = 5;
    }

    /** Monsters are gone at once when the game is peaceful. */
    @Override
    public void onUpdate() {
        super.onUpdate();
        if (mcc$hosted() && mcc$world() != null && !mcc$world().isRemote && mcc$peaceful()) setDead();
    }

    protected String getSwimSound() {
        return "game.hostile.swim";
    }

    protected String getSplashSound() {
        return "game.hostile.swim.splash";
    }

    @Override
    protected Entity findPlayerToAttack() {
        EntityPlayer player = mcc$world() == null ? null : mcc$world().getClosestVulnerablePlayerToEntity(this, 16.0);
        return player != null && canEntityBeSeen(player) ? player : null;
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (isEntityInvulnerable()) return false;
        if (!super.attackEntityFrom(source, amount)) return false;
        Entity attacker = source.getEntity();
        if (attacker != null && attacker != this && attacker != mcc$get$ridingEntity(this) && attacker != mcc$get$riddenByEntity(this)) entityToAttack = attacker;
        return true;
    }

    @Override
    protected String getHurtSound() {
        return "game.hostile.hurt";
    }

    @Override
    protected String getDeathSound() {
        return "game.hostile.die";
    }

    @Override
    protected String func_146067_o(int fallDistance) {
        return fallDistance > 4 ? "game.hostile.hurt.fall.big" : "game.hostile.hurt.fall.small";
    }

    /** The melee damage a mob of 1.5.2 or older has: the {@code attackStrength} field of 1.0 to 1.2.5, else the attack damage it was made with. */
    private int mcc$attackStrength = -1;
    private boolean mcc$attackStrengthSet;
    private boolean mcc$attackStrengthAsked;

    public final int mcc$attackStrength() {
        if (mcc$attackStrength < 0) {
            var damage = getEntityAttribute(SharedMonsterAttributes.attackDamage);
            mcc$attackStrength = damage == null ? 2 : (int) damage.getBaseValue();
        }
        return mcc$attackStrength;
    }

    public final void mcc$setAttackStrength(int strength) {
        mcc$attackStrength = strength;
        mcc$attackStrengthSet = true;
    }

    /** {@code getAttackStrength(Entity)} of 1.3.2 to 1.5.2: the forward layer gives a mod's override this name. 1.6 made it the attack damage attribute. */
    public int mcc$legacyAttackStrength(Entity target) {
        mcc$attackStrengthAsked = true;
        return mcc$attackStrength();
    }

    /** The mob's own strength of the old kind goes into the attribute the hit reads; a mob that states none keeps its attribute as it is. */
    @Override
    public boolean attackEntityAsMob(Entity target) {
        mcc$attackStrengthAsked = false;
        int strength = mcc$legacyAttackStrength(target);
        if (mcc$attackStrengthSet || !mcc$attackStrengthAsked || strength != mcc$attackStrength()) {
            var damage = getEntityAttribute(SharedMonsterAttributes.attackDamage);
            if (damage != null && damage.getBaseValue() != strength) damage.setBaseValue(strength);
        }
        return super.attackEntityAsMob(target);
    }

    /** Melee when in reach (vanilla: within 2 blocks and overlapping vertically), once per attack cooldown. */
    @Override
    protected void attackEntity(Entity target, float distance) {
        if (attackTime <= 0 && distance < 2.0F && target.mcc$entity != null && mcc$entity != null
                && target.mcc$entity.getBoundingBox().maxY > mcc$entity.getBoundingBox().minY
                && target.mcc$entity.getBoundingBox().minY < mcc$entity.getBoundingBox().maxY) {
            attackTime = 20;
            attackEntityAsMob(target);
        }
    }

    @Override
    public float getBlockPathWeight(int x, int y, int z) {
        return 0.5F - (mcc$world() == null ? 0.0F : mcc$world().getLightBrightness(x, y, z));
    }

    protected boolean isValidLightLevel() {
        if (mcc$entity == null) return true;
        // chunk-generation spawning has a generation region: the light is read there, never from the live level off its
        // thread (which waits on the chunk being generated), and the random is the new mob's own (the level's throws when two threads share it)
        var level = mcc$around();
        if (!(level instanceof net.minecraft.world.level.ServerLevelAccessor sla)) return true;
        return Monster.isDarkEnoughToSpawn(sla, mcc$entity.blockPosition(), mcc$entity.getRandom());
    }

    @Override
    public boolean getCanSpawnHere() {
        return mcc$entity != null && mcc$entity.level().getDifficulty() != Difficulty.PEACEFUL && isValidLightLevel() && super.getCanSpawnHere();
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getAttributeMap().registerAttribute(SharedMonsterAttributes.attackDamage);
    }

    protected boolean func_146066_aG() {
        return true;
    }

    /** Swings its arm on, and grows old twice as fast again in the light, so that it despawns there sooner. */
    @Override
    public void onLivingUpdate() {
        updateArmSwingProgress();
        if (getBrightness(1.0F) > 0.5F) mcc$set$entityAge(this, mcc$get$entityAge(this) + 2);
        super.onLivingUpdate();
    }

    /** By day under the open sky the mob catches fire at times; a helmet keeps it from that and wears out if it can. */
    protected final void mcc$burnInDaylight() {
        World world = mcc$world();
        if (!world.isDaytime() || world.isRemote) return;
        float light = getBrightness(1.0F);
        if (light <= 0.5F || rand.nextFloat() * 30.0F >= (light - 0.4F) * 2.0F || !world.canBlockSeeTheSky(net.minecraft.util.Mth.floor(mcc$get$posX(this)),
                net.minecraft.util.Mth.floor(mcc$get$posY(this)), net.minecraft.util.Mth.floor(mcc$get$posZ(this)))) return;
        var helmet = getEquipmentInSlot(4);
        if (helmet == null) {
            setFire(8);
        } else if (helmet.isItemStackDamageable()) {
            helmet.setItemDamage(helmet.getItemDamageForDisplay() + rand.nextInt(2));
            if (helmet.getItemDamageForDisplay() >= helmet.getMaxDamage()) {
                renderBrokenItemStack(helmet);
                setCurrentItemOrArmor(4, null);
            }
        }
    }
}
