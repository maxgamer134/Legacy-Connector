package legacyconnector.v1_12_2.net.minecraft.entity.monster;

import static org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIBase;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIFindEntityNearest;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIFindEntityNearestPlayer;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityMoveHelper;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.entity.player.PlayerCapabilities;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.init.MobEffects;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.EntityDataManager;
import legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNavigateGround;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.SoundEvent;
import legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTableList;
import net.minecraft.sounds.SoundEvents;

/** 1.12.2 slime: its size sets its health, speed, damage and box (a view reads and resizes the modern slime). */
public class EntitySlime extends legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving implements IMob {
    public EntitySlime(World world) {
        super(world);
        if (mcc$entity == null || mcc$hosted()) moveHelper = new SlimeMoveHelper(this); // a slime of the game keeps the game's
        mcc$kindSize(0.51000005F, 0.51000005F);
    }

    @Override
    protected void initEntityAI() {
        tasks.addTask(1, new AISlimeFloat(this));
        tasks.addTask(2, new AISlimeAttack(this));
        tasks.addTask(3, new AISlimeFaceRandom(this));
        tasks.addTask(5, new AISlimeHop(this));
        targetTasks.addTask(1, new EntityAIFindEntityNearestPlayer(this));
        targetTasks.addTask(3, new EntityAIFindEntityNearest(this, EntityIronGolem.class));
    }

    @Override
    public boolean mcc$answers(String method) {
        return switch (method) {
            case "setDead", "jump", "applyEntityCollision" -> true;
            default -> super.mcc$answers(method);
        };
    }

    protected EntitySlime(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    /** The squish of a landing slime (smaller for small slimes). */
    protected legacyconnector.v1_12_2.net.minecraft.util.SoundEvent getJumpSound() {
        return org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy(isSmallSlime() ? net.minecraft.sounds.SoundEvents.SLIME_JUMP_SMALL
                : net.minecraft.sounds.SoundEvents.SLIME_JUMP);
    }

    /** The sound of the body hitting the ground (smaller for small slimes). */
    protected legacyconnector.v1_12_2.net.minecraft.util.SoundEvent getSquishSound() {
        return org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy(isSmallSlime() ? net.minecraft.sounds.SoundEvents.SLIME_SQUISH_SMALL
                : net.minecraft.sounds.SoundEvents.SLIME_SQUISH);
    }

    protected net.minecraft.world.entity.monster.Slime mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.monster.Slime m ? m : null;
    }

    /** 1.12's slime rule: at night in swamps, or deep down in slime chunks (never merely because it is dark). */
    @Override
    public boolean getCanSpawnHere() {
        if (mcc$entity == null || mcc$region() != null || !(mcc$entity.level() instanceof net.minecraft.server.level.ServerLevel level)) {
            return super.getCanSpawnHere();
        }
        World world = mcc$get$world(this);
        if (world.getWorldInfo().getTerrainType().handleSlimeSpawnReduction(rand, world)) return false; // a flat world has a quarter of them
        if (level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) return false;
        var pos = mcc$entity.blockPosition();
        double y = mcc$y();
        if (level.getBiome(pos).is(net.minecraft.tags.BiomeTags.ALLOWS_SURFACE_SLIME_SPAWNS) && y > 50.0D && y < 70.0D
                && rand.nextFloat() < 0.5F && rand.nextFloat() < level.getMoonBrightness()
                && level.getMaxLocalRawBrightness(pos) <= rand.nextInt(8)) {
            return super.getCanSpawnHere();
        }
        if (rand.nextInt(10) != 0) return false;
        var chunk = new net.minecraft.world.level.ChunkPos(pos);
        boolean slimeChunk = net.minecraft.world.level.levelgen.WorldgenRandom.seedSlimeChunk(chunk.x, chunk.z, level.getSeed(), 987234911L).nextInt(10) == 0;
        return slimeChunk && y < 40.0D && super.getCanSpawnHere();
    }

    private static final org.kylebeep.legacyconnector.core.entity.GameData<Integer> MCC$SIZE =
            new org.kylebeep.legacyconnector.core.entity.GameData<>(net.minecraft.world.entity.monster.Slime.class, "ID_SIZE");

    /** The size alone, which is also what it hits with; health and experience are {@link #setSlimeSize}'s. */
    private static void mcc$size(net.minecraft.world.entity.monster.Slime slime, int size) {
        MCC$SIZE.set(slime, size);
        var damage = slime.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        if (damage != null) damage.setBaseValue(size);
    }

    private static final DataParameter<Integer> SLIME_SIZE =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.game(EntitySlime.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.monster.Slime.class,
                    (v, m) -> MCC$SIZE.get(m),
                    (v, m, value) -> mcc$size(m, value));
    @Deprecated
    public float squishAmount;
    @Deprecated
    public float squishFactor;
    @Deprecated
    public float prevSquishFactor;
    private float mcc$squishAmount;
    private float mcc$squishFactor;
    private float mcc$prevSquishFactor;

    public static float mcc$get$squishAmount(EntitySlime e) {
        var m = e.mcc$self();
        return m != null ? m.targetSquish : e.mcc$squishAmount;
    }

    public static void mcc$set$squishAmount(EntitySlime e, float v) {
        var m = e.mcc$self();
        if (m != null) m.targetSquish = v;
        else e.mcc$squishAmount = v;
    }

    public static float mcc$get$squishFactor(EntitySlime e) {
        var m = e.mcc$self();
        return m != null ? m.squish : e.mcc$squishFactor;
    }

    public static void mcc$set$squishFactor(EntitySlime e, float v) {
        var m = e.mcc$self();
        if (m != null) m.squish = v;
        else e.mcc$squishFactor = v;
    }

    public static float mcc$get$prevSquishFactor(EntitySlime e) {
        var m = e.mcc$self();
        return m != null ? m.oSquish : e.mcc$prevSquishFactor;
    }

    public static void mcc$set$prevSquishFactor(EntitySlime e, float v) {
        var m = e.mcc$self();
        if (m != null) m.oSquish = v;
        else e.mcc$prevSquishFactor = v;
    }

    /** Phantom field: {@link #mcc$get$wasOnGround}. */
    @Deprecated
    protected boolean wasOnGround;
    private boolean mcc$wasOnGround;
    private static final java.lang.reflect.Field MCC$WAS_ON_GROUND = mcc$wasOnGroundField();

    private static java.lang.reflect.Field mcc$wasOnGroundField() {
        try {
            return net.neoforged.fml.util.ObfuscationReflectionHelper.findField(net.minecraft.world.entity.monster.Slime.class, "wasOnGround");
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** wasOnGround: whether the slime stood on the ground last tick (it squishes and splashes when it lands). */
    public static boolean mcc$get$wasOnGround(EntitySlime e) {
        var m = e.mcc$self();
        if (m != null && MCC$WAS_ON_GROUND != null) {
            try {
                return MCC$WAS_ON_GROUND.getBoolean(m);
            } catch (IllegalAccessException ex) {
                // the local copy
            }
        }
        return e.mcc$wasOnGround;
    }

    public static void mcc$set$wasOnGround(EntitySlime e, boolean v) {
        var m = e.mcc$self();
        if (m != null && MCC$WAS_ON_GROUND != null) {
            try {
                MCC$WAS_ON_GROUND.setBoolean(m, v);
                return;
            } catch (IllegalAccessException ex) {
                // the local copy
            }
        }
        e.mcc$wasOnGround = v;
    }

    /** What a slime does besides living: it leaves in a peaceful world, and squashes, splashes and squishes where it lands. */
    @Override
    public void onUpdate() {
        World world = mcc$get$world(this);
        if (mcc$self() != null) {
            super.onUpdate();
            return;
        }
        if (!world.isRemote && world.getDifficulty() == legacyconnector.v1_12_2.net.minecraft.world.EnumDifficulty.PEACEFUL && getSlimeSize() > 0) {
            mcc$set$isDead(this, true);
        }
        mcc$squishFactor += (mcc$squishAmount - mcc$squishFactor) * 0.5F;
        mcc$prevSquishFactor = mcc$squishFactor;
        super.onUpdate();
        mcc$moved(world, mcc$get$onGround(this));
    }

    /** The part of {@link #onUpdate} after the slime has moved: it left the ground, or came back to it. */
    final void mcc$moved(World world, boolean stands) {
        if (stands && !mcc$wasOnGround) {
            int size = spawnCustomParticles() ? 0 : getSlimeSize(); // a mod's slime that splashes its own way
            for (int i = 0; i < size * 8; i++) {
                float angle = rand.nextFloat() * ((float) Math.PI * 2.0F);
                float far = rand.nextFloat() * 0.5F + 0.5F;
                float dx = MathHelper.sin(angle) * size * 0.5F * far;
                float dz = MathHelper.cos(angle) * size * 0.5F * far;
                world.spawnParticle(getParticleType(), mcc$x() + dx, getEntityBoundingBox().minY, mcc$z() + dz, 0.0D, 0.0D, 0.0D);
            }
            playSound(getSquishSound(), getSoundVolume(), ((rand.nextFloat() - rand.nextFloat()) * 0.2F + 1.0F) / 0.8F);
            mcc$squishAmount = -0.5F;
        } else if (!stands && mcc$wasOnGround) {
            mcc$squishAmount = 1.0F;
        }
        mcc$wasOnGround = stands;
        alterSquishAmount();
    }

    /** The particle the slime leaves where it lands. */
    protected EnumParticleTypes getParticleType() {
        return EnumParticleTypes.SLIME;
    }

    /** Forge: true for a slime that makes its landing particles itself. */
    protected boolean spawnCustomParticles() {
        return false;
    }

    @Override
    public void notifyDataManagerChange(DataParameter<?> key) {
        if (SLIME_SIZE.equals(key) && mcc$self() == null) {
            int size = getSlimeSize();
            setSize(0.51000005F * size, 0.51000005F * size);
            mcc$set$rotationYaw(this, mcc$get$rotationYawHead(this));
            mcc$set$renderYawOffset(this, mcc$get$rotationYawHead(this));
            if (isInWater() && rand.nextInt(20) == 0) doWaterSplashEffect();
        }
        super.notifyDataManagerChange(key);
    }

    /** A killed slime of more than the smallest size leaves two to four of half its size. A slime of the game does that by itself. */
    @Override
    public void setDead() {
        int size = getSlimeSize();
        World world = mcc$get$world(this);
        if (mcc$self() == null && !world.isRemote && size > 1 && getHealth() <= 0.0F) {
            int count = 2 + rand.nextInt(3);
            for (int i = 0; i < count; i++) {
                float dx = ((float) (i % 2) - 0.5F) * size / 4.0F;
                float dz = ((float) (i / 2) - 0.5F) * size / 4.0F;
                EntitySlime part = createInstance();
                if (hasCustomName()) part.setCustomNameTag(getCustomNameTag());
                if (isNoDespawnRequired()) part.enablePersistence();
                part.setSlimeSize(size / 2, true);
                part.setLocationAndAngles(mcc$x() + dx, mcc$y() + 0.5D, mcc$z() + dz, rand.nextFloat() * 360.0F, 0.0F);
                world.spawnEntity(part);
            }
        }
        super.setDead();
    }

    @Override
    public void applyEntityCollision(Entity other) {
        super.applyEntityCollision(other);
        // a slime of the game did this in the line above
        if (mcc$self() == null && other instanceof EntityIronGolem && canDamagePlayer()) dealDamage((EntityLivingBase) other);
    }

    @Override
    public void onCollideWithPlayer(EntityPlayer player) {
        if (canDamagePlayer()) dealDamage(player);
    }

    /** Hurts what it touches and sees. */
    protected void dealDamage(EntityLivingBase victim) {
        int size = getSlimeSize();
        if (canEntityBeSeen(victim) && getDistanceSq(victim) < 0.6D * size * 0.6D * size
                && victim.attackEntityFrom(DamageSource.causeMobDamage(this), getAttackStrength())) {
            playSound(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_SLIME_ATTACK, 1.0F, (rand.nextFloat() - rand.nextFloat()) * 0.2F + 1.0F);
            applyEnchantments(this, victim);
        }
    }

    @Override
    protected float getSoundVolume() {
        return 0.4F * getSlimeSize();
    }

    @Override
    public int getVerticalFaceSpeed() {
        return 0;
    }

    /** Always the same height, with no event and no Jump Boost. */
    @Override
    protected void jump() {
        mcc$set$motionY(this, 0.41999998688697815D);
        mcc$set$isAirBorne(this, true);
    }

    @Override
    protected Item getDropItem() {
        return getSlimeSize() == 1 ? Items.SLIME_BALL : null;
    }

    /** Eases the squish back towards rest (each tick: 60% of it remains). */
    protected void alterSquishAmount() {
        mcc$set$squishAmount(this, mcc$get$squishAmount(this) * 0.6F);
    }

    /** Ticks between two jumps: 10 to 29. */
    protected int getJumpDelay() {
        return rand.nextInt(20) + 10;
    }

    /** Whether jumping plays the squish sound. */
    protected boolean makesSoundOnJump() {
        return getSlimeSize() > 0;
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(SLIME_SIZE, 1);
    }

    public int getSlimeSize() {
        var m = mcc$self();
        if (m != null) return m.getSize();
        Integer s = dataManager.get(SLIME_SIZE);
        return s == null ? 1 : s;
    }

    /** Sets the size: box 0.51 per size step, health size squared, speed 0.2 + 0.1 per size (verbatim 1.12). */
    public void setSlimeSize(int size, boolean resetHealth) {
        var m = mcc$self();
        if (m != null) {
            m.setSize(size, resetHealth);
            return;
        }
        dataManager.set(SLIME_SIZE, size);
        setSize(0.51000005F * size, 0.51000005F * size);
        setPosition(mcc$x(), mcc$y(), mcc$z());
        var health = getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH);
        if (health != null) health.setBaseValue(size * size);
        var speed = getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED);
        if (speed != null) speed.setBaseValue(0.2F + 0.1F * size);
        if (resetHealth) setHealth(getMaxHealth());
        experienceValue = size;
    }

    public boolean isSmallSlime() {
        return getSlimeSize() <= 1;
    }

    protected boolean canDamagePlayer() {
        return !isSmallSlime();
    }

    protected int getAttackStrength() {
        return getSlimeSize();
    }

    protected EntitySlime createInstance() {
        return new EntitySlime(mcc$get$world(this));
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData onInitialSpawn(legacyconnector.v1_12_2.net.minecraft.world.DifficultyInstance difficulty,
            legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData data) {
        if (mcc$hosted()) {
            int i = rand.nextInt(3);
            if (i < 2 && rand.nextFloat() < 0.5F * (difficulty == null ? 0.0F : difficulty.getClampedAdditionalDifficulty())) ++i;
            setSlimeSize(1 << i, true);
        }
        return super.onInitialSpawn(difficulty, data);
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$self() != null && mcc$ownTag(tag)) return;
        tag.setInteger("Size", getSlimeSize() - 1);
        tag.setBoolean("wasOnGround", mcc$get$wasOnGround(this));
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$self() != null && mcc$ownTag(tag)) return;
        setSlimeSize(Math.max(tag.getInteger("Size"), 0) + 1, false);
        mcc$set$wasOnGround(this, tag.getBoolean("wasOnGround"));
    }

    @Override
    public float getEyeHeight() {
        return 0.625F * mcc$get$height(this);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return legacy(isSmallSlime() ? SoundEvents.SLIME_HURT_SMALL : SoundEvents.SLIME_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return legacy(isSmallSlime() ? SoundEvents.SLIME_DEATH_SMALL : SoundEvents.SLIME_DEATH);
    }

    @Override
    protected ResourceLocation getLootTable() {
        return getSlimeSize() == 1 ? LootTableList.ENTITIES_SLIME : LootTableList.EMPTY;
    }

    /** Turns to its target and hops at it, for 300 ticks at most. */
    static class AISlimeAttack extends EntityAIBase {
        private final EntitySlime slime;
        private int growTieredTimer;

        public AISlimeAttack(EntitySlime slimeIn) {
            this.slime = slimeIn;
            setMutexBits(2);
        }

        private static boolean mayHit(EntityLivingBase target) {
            return target != null && target.isEntityAlive()
                    && !(target instanceof EntityPlayer player && PlayerCapabilities.mcc$get$disableDamage(EntityPlayer.mcc$get$capabilities(player)));
        }

        @Override
        public boolean shouldExecute() {
            return mayHit(slime.getAttackTarget());
        }

        @Override
        public void startExecuting() {
            growTieredTimer = 300;
            super.startExecuting();
        }

        @Override
        public boolean shouldContinueExecuting() {
            return mayHit(slime.getAttackTarget()) && --growTieredTimer > 0;
        }

        @Override
        public void updateTask() {
            slime.faceEntity(slime.getAttackTarget(), 10.0F, 10.0F);
            ((SlimeMoveHelper) slime.getMoveHelper()).setDirection(mcc$get$rotationYaw(slime), slime.canDamagePlayer());
        }
    }

    /** Looks another way every two to five seconds. */
    static class AISlimeFaceRandom extends EntityAIBase {
        private final EntitySlime slime;
        private float chosenDegrees;
        private int nextRandomizeTime;

        public AISlimeFaceRandom(EntitySlime slimeIn) {
            this.slime = slimeIn;
            setMutexBits(2);
        }

        @Override
        public boolean shouldExecute() {
            return slime.getAttackTarget() == null
                    && (mcc$get$onGround(slime) || slime.isInWater() || slime.isInLava() || slime.isPotionActive(MobEffects.LEVITATION));
        }

        @Override
        public void updateTask() {
            if (--nextRandomizeTime <= 0) {
                nextRandomizeTime = 40 + slime.getRNG().nextInt(60);
                chosenDegrees = slime.getRNG().nextInt(360);
            }
            ((SlimeMoveHelper) slime.getMoveHelper()).setDirection(chosenDegrees, false);
        }
    }

    static class AISlimeFloat extends EntityAIBase {
        private final EntitySlime slime;

        public AISlimeFloat(EntitySlime slimeIn) {
            this.slime = slimeIn;
            setMutexBits(5);
            ((PathNavigateGround) slimeIn.getNavigator()).setCanSwim(true);
        }

        @Override
        public boolean shouldExecute() {
            return slime.isInWater() || slime.isInLava();
        }

        @Override
        public void updateTask() {
            if (slime.getRNG().nextFloat() < 0.8F) slime.getJumpHelper().setJumping();
            ((SlimeMoveHelper) slime.getMoveHelper()).setSpeed(1.2D);
        }
    }

    static class AISlimeHop extends EntityAIBase {
        private final EntitySlime slime;

        public AISlimeHop(EntitySlime slimeIn) {
            this.slime = slimeIn;
            setMutexBits(5);
        }

        @Override
        public boolean shouldExecute() {
            return true;
        }

        @Override
        public void updateTask() {
            ((SlimeMoveHelper) slime.getMoveHelper()).setSpeed(1.0D);
        }
    }

    /** Moves by jumps, towards where the slime looks. */
    static class SlimeMoveHelper extends EntityMoveHelper {
        private float yRot;
        private int jumpDelay;
        private final EntitySlime slime;
        private boolean isAggressive;

        public SlimeMoveHelper(EntitySlime slimeIn) {
            super(slimeIn);
            this.slime = slimeIn;
            this.yRot = 180.0F * mcc$get$rotationYaw(slimeIn) / (float) Math.PI;
        }

        public void setDirection(float direction, boolean aggressive) {
            this.yRot = direction;
            this.isAggressive = aggressive;
        }

        public void setSpeed(double speedIn) {
            this.speed = speedIn;
            this.action = Action.MOVE_TO;
        }

        @Override
        public void onUpdateMoveHelper() {
            mcc$set$rotationYaw(slime, limitAngle(mcc$get$rotationYaw(slime), yRot, 90.0F));
            mcc$set$rotationYawHead(slime, mcc$get$rotationYaw(slime));
            mcc$set$renderYawOffset(slime, mcc$get$rotationYaw(slime));
            if (action != Action.MOVE_TO) {
                slime.setMoveForward(0.0F);
                return;
            }
            action = Action.WAIT;
            float pace = (float) (speed * slime.getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).getAttributeValue());
            slime.setAIMoveSpeed(pace);
            if (!mcc$get$onGround(slime)) return;
            if (jumpDelay-- <= 0) {
                jumpDelay = slime.getJumpDelay();
                if (isAggressive) jumpDelay /= 3;
                slime.getJumpHelper().setJumping();
                if (slime.makesSoundOnJump()) {
                    slime.playSound(slime.getJumpSound(), slime.getSoundVolume(), ((slime.getRNG().nextFloat() - slime.getRNG().nextFloat()) * 0.2F + 1.0F) * 0.8F);
                }
            } else {
                mcc$set$moveStrafing(slime, 0.0F);
                mcc$set$moveForward(slime, 0.0F);
                slime.setAIMoveSpeed(0.0F);
            }
        }
    }
}
