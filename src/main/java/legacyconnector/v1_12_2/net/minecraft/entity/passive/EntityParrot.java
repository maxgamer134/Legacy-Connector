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

/** 1.12.2 parrot: variant, flight, dancing to jukeboxes, mimicking mobs. The mimic sounds mods register
 * ({@link #registerMimicSound}) are the registry the layer already kept. */
public class EntityParrot extends EntityShoulderRiding implements legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityFlying {
    public EntityParrot(World world) {
        super(world);
        mcc$kindSize(0.5F, 0.9F);
        moveHelper = new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityFlyHelper(this);
    }

    protected EntityParrot(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.animal.Parrot mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.animal.Parrot m ? m : null;
    }

    private static final DataParameter<Integer> VARIANT =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityParrot.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.animal.Parrot.class, "DATA_VARIANT_ID");
    public float flap;
    public float flapSpeed;
    public float oFlapSpeed;
    public float oFlap;
    public float flapping = 1.0F;
    private boolean partyParrot;

    public static void registerMimicSound(Class<? extends legacyconnector.v1_12_2.net.minecraft.entity.Entity> cls, SoundEvent sound) {
        org.kylebeep.legacyconnector.v1_12_2.bridge.RuntimeApis1122.mcc$registerMimicSound(cls, sound);
        MIMIC_SOUNDS.put(cls, sound);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(VARIANT, 0);
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getAttributeMap().registerAttribute(SharedMonsterAttributes.FLYING_SPEED);
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(6.0D);
        getEntityAttribute(SharedMonsterAttributes.FLYING_SPEED).setBaseValue(0.4000000059604645D);
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.20000000298023224D);
    }

    public int getVariant() {
        var m = mcc$self();
        if (m != null && !mcc$hosted()) return m.getVariant().getId();
        Integer v = dataManager.get(VARIANT);
        return v == null ? 0 : net.minecraft.util.Mth.clamp(v, 0, 4);
    }

    public void setVariant(int variant) {
        var m = mcc$self();
        if (m != null && !mcc$hosted()) m.setVariant(net.minecraft.world.entity.animal.Parrot.Variant.byId(variant));
        else dataManager.set(VARIANT, variant);
    }

    public boolean isFlying() {
        var m = mcc$self();
        return m != null && !mcc$hosted() ? m.isFlying() : !mcc$get$onGround(this);
    }

    public boolean isPartying() {
        var m = mcc$self();
        return m != null && !mcc$hosted() ? m.isPartyParrot() : partyParrot;
    }

    @Override
    public void setPartying(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, boolean partying) {
        jukeboxPosition = pos;
        partyParrot = partying;
        super.setPartying(pos, partying);
    }

    @Override
    public void fall(float distance, float damageMultiplier) {
    }

    @Override
    public boolean isBreedingItem(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        return false;
    }

    @Override
    public boolean canMateWith(EntityAnimal other) {
        return false;
    }

    @Override
    public EntityParrot createChild(legacyconnector.v1_12_2.net.minecraft.entity.EntityAgeable ageable) {
        return null;
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$hosted() || mcc$self() == null) tag.setInteger("Variant", getVariant());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$hosted() || mcc$self() == null) setVariant(tag.getInteger("Variant"));
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return mcc$hosted() ? getAmbientSound(rand) : legacy(SoundEvents.PARROT_AMBIENT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return legacy(SoundEvents.PARROT_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return legacy(SoundEvents.PARROT_DEATH);
    }

    @Override
    protected ResourceLocation getLootTable() {
        return new ResourceLocation("minecraft", "entities/parrot");
    }

    private legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos jukeboxPosition;
    /** The sounds of the game's own mobs, by their exact class, and those mods registered. */
    private static final java.util.Map<Class<?>, SoundEvent> MIMIC_SOUNDS = java.util.Collections.synchronizedMap(new java.util.HashMap<>());

    static {
        MIMIC_SOUNDS.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityBlaze.class, legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.E_PARROT_IM_BLAZE);
        MIMIC_SOUNDS.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityCaveSpider.class, legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.E_PARROT_IM_SPIDER);
        MIMIC_SOUNDS.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityCreeper.class, legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.E_PARROT_IM_CREEPER);
        MIMIC_SOUNDS.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityElderGuardian.class, legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.E_PARROT_IM_ELDER_GUARDIAN);
        MIMIC_SOUNDS.put(legacyconnector.v1_12_2.net.minecraft.entity.boss.EntityDragon.class, legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.E_PARROT_IM_ENDERDRAGON);
        MIMIC_SOUNDS.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityEnderman.class, legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.E_PARROT_IM_ENDERMAN);
        MIMIC_SOUNDS.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityEndermite.class, legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.E_PARROT_IM_ENDERMITE);
        MIMIC_SOUNDS.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityEvoker.class, legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.E_PARROT_IM_EVOCATION_ILLAGER);
        MIMIC_SOUNDS.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityGhast.class, legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.E_PARROT_IM_GHAST);
        MIMIC_SOUNDS.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityHusk.class, legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.E_PARROT_IM_HUSK);
        MIMIC_SOUNDS.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityIllusionIllager.class, legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.E_PARROT_IM_ILLUSION_ILLAGER);
        MIMIC_SOUNDS.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityMagmaCube.class, legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.E_PARROT_IM_MAGMACUBE);
        MIMIC_SOUNDS.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityPigZombie.class, legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.E_PARROT_IM_ZOMBIE_PIGMAN);
        MIMIC_SOUNDS.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityPolarBear.class, legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.E_PARROT_IM_POLAR_BEAR);
        MIMIC_SOUNDS.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityShulker.class, legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.E_PARROT_IM_SHULKER);
        MIMIC_SOUNDS.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntitySilverfish.class, legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.E_PARROT_IM_SILVERFISH);
        MIMIC_SOUNDS.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntitySkeleton.class, legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.E_PARROT_IM_SKELETON);
        MIMIC_SOUNDS.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntitySlime.class, legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.E_PARROT_IM_SLIME);
        MIMIC_SOUNDS.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntitySpider.class, legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.E_PARROT_IM_SPIDER);
        MIMIC_SOUNDS.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityStray.class, legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.E_PARROT_IM_STRAY);
        MIMIC_SOUNDS.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityVex.class, legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.E_PARROT_IM_VEX);
        MIMIC_SOUNDS.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityVindicator.class, legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.E_PARROT_IM_VINDICATION_ILLAGER);
        MIMIC_SOUNDS.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityWitch.class, legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.E_PARROT_IM_WITCH);
        MIMIC_SOUNDS.put(legacyconnector.v1_12_2.net.minecraft.entity.boss.EntityWither.class, legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.E_PARROT_IM_WITHER);
        MIMIC_SOUNDS.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityWitherSkeleton.class, legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.E_PARROT_IM_WITHER_SKELETON);
        MIMIC_SOUNDS.put(EntityWolf.class, legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.E_PARROT_IM_WOLF);
        MIMIC_SOUNDS.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityZombie.class, legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.E_PARROT_IM_ZOMBIE);
        MIMIC_SOUNDS.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityZombieVillager.class, legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.E_PARROT_IM_ZOMBIE_VILLAGER);
    }

    @Override
    protected void initEntityAI() {
        aiSit = new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAISit(this);
        tasks.addTask(0, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIPanic(this, 1.25D));
        tasks.addTask(0, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAISwimming(this));
        tasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWatchClosest(this, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.class, 8.0F));
        tasks.addTask(2, aiSit);
        tasks.addTask(2, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIFollowOwnerFlying(this, 1.0D, 5.0F, 1.0F));
        tasks.addTask(2, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWanderAvoidWaterFlying(this, 1.0D));
        tasks.addTask(3, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAILandOnOwnersShoulder(this));
        tasks.addTask(3, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIFollow(this, 1.0D, 3.0F, 7.0F));
    }

    @Override
    protected legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNavigate createNavigator(World world) {
        var flying = new legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNavigateFlying(this, world);
        flying.setCanOpenDoors(false);
        flying.setCanFloat(true);
        flying.setCanEnterDoors(true);
        return flying;
    }

    @Override
    public float getEyeHeight() {
        return mcc$hosted() ? mcc$get$height(this) * 0.6F : super.getEyeHeight();
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData onInitialSpawn(legacyconnector.v1_12_2.net.minecraft.world.DifficultyInstance difficulty,
            legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData livingdata) {
        if (mcc$hosted()) setVariant(rand.nextInt(5));
        return super.onInitialSpawn(difficulty, livingdata);
    }

    /** Seeds tame it, a cookie kills it, the owner's hand makes it sit or fly on. */
    @Override
    public boolean processInteract(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        if (!mcc$hosted()) return super.processInteract(player, hand);
        var stack = player.getHeldItem(hand);
        var item = stack.getItem();
        World world = mcc$get$world(this);
        boolean creative = player.isCreative();
        if (!isTamed() && !stack.isEmpty()
                && (item == legacyconnector.v1_12_2.net.minecraft.init.Items.WHEAT_SEEDS || item == legacyconnector.v1_12_2.net.minecraft.init.Items.MELON_SEEDS || item == legacyconnector.v1_12_2.net.minecraft.init.Items.PUMPKIN_SEEDS || item == legacyconnector.v1_12_2.net.minecraft.init.Items.BEETROOT_SEEDS)) {
            if (!creative) stack.shrink(1);
            if (!isSilent()) {
                world.playSound(null, mcc$x(), mcc$y(), mcc$z(), legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_PARROT_EAT, getSoundCategory(), 1.0F,
                        1.0F + (rand.nextFloat() - rand.nextFloat()) * 0.2F);
            }
            if (!world.isRemote) {
                boolean tamed = rand.nextInt(10) == 0 && !legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory.onAnimalTame(this, player);
                if (tamed) setTamedBy(player);
                playTameEffect(tamed);
                world.setEntityState(this, (byte) (tamed ? 7 : 6));
            }
            return true;
        }
        if (!stack.isEmpty() && item == legacyconnector.v1_12_2.net.minecraft.init.Items.COOKIE) {
            if (!creative) stack.shrink(1);
            addPotionEffect(new legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect(legacyconnector.v1_12_2.net.minecraft.init.MobEffects.POISON, 900));
            if (creative || !getIsInvulnerable()) attackEntityFrom(DamageSource.causePlayerDamage(player), Float.MAX_VALUE);
            return true;
        }
        if (!world.isRemote && !isFlying() && isTamed() && isOwner(player)) aiSit.setSitting(!isSitting());
        return super.processInteract(player, hand);
    }

    @Override
    public void onLivingUpdate() {
        if (!mcc$hosted()) {
            super.onLivingUpdate();
            return;
        }
        World world = mcc$get$world(this);
        playMimicSound(world, this);
        if (jukeboxPosition == null || jukeboxPosition.distanceSq(mcc$x(), mcc$y(), mcc$z()) > 12.0D
                || world.getBlockState(jukeboxPosition).getBlock() != legacyconnector.v1_12_2.net.minecraft.init.Blocks.JUKEBOX) {
            partyParrot = false;
            jukeboxPosition = null;
        }
        super.onLivingUpdate();
        calculateFlapping();
    }

    /** The beat of its wings; it sinks slowly. */
    private void calculateFlapping() {
        oFlap = flap;
        oFlapSpeed = flapSpeed;
        boolean ground = mcc$get$onGround(this);
        flapSpeed = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.clamp((float) (flapSpeed + (ground ? -1 : 4) * 0.3D), 0.0F, 1.0F);
        if (!ground && flapping < 1.0F) flapping = 1.0F;
        flapping = (float) (flapping * 0.9D);
        if (!ground && mcc$get$motionY(this) < 0.0D) mcc$set$motionY(this, mcc$get$motionY(this) * 0.6D);
        flap += flapping * 2.0F;
    }

    @Override
    public boolean attackEntityAsMob(legacyconnector.v1_12_2.net.minecraft.entity.Entity target) {
        if (!mcc$hosted()) return super.attackEntityAsMob(target);
        return target.attackEntityFrom(DamageSource.causeMobDamage(this), 3.0F);
    }

    /** It stands up when it is hurt. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (mcc$hosted()) {
            if (isEntityInvulnerable(source)) return false;
            if (aiSit != null) aiSit.setSitting(false);
        }
        return super.attackEntityFrom(source, amount);
    }

    /** Now and then it answers a mob nearby in that mob's voice. */
    private static boolean playMimicSound(World world, legacyconnector.v1_12_2.net.minecraft.entity.Entity bird) {
        if (bird.isSilent() || world.rand.nextInt(50) != 0) return false;
        var near = world.getEntitiesWithinAABB(legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving.class, bird.getEntityBoundingBox().grow(20.0D),
                e -> e != null && MIMIC_SOUNDS.get(e.getClass()) != null); // a mod may have taken a mob its voice
        if (near.isEmpty()) return false;
        var mob = (legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving) near.get(world.rand.nextInt(near.size()));
        if (mob.isSilent()) return false;
        world.playSound(null, bird.mcc$x(), bird.mcc$y(), bird.mcc$z(), MIMIC_SOUNDS.get(mob.getClass()), bird.getSoundCategory(), 0.7F, getPitch(world.rand));
        return true;
    }

    /** The voice of a parrot, also of one on a shoulder. */
    public static void playAmbientSound(World world, legacyconnector.v1_12_2.net.minecraft.entity.Entity bird) {
        if (bird.isSilent() || playMimicSound(world, bird) || world.rand.nextInt(200) != 0) return;
        world.playSound(null, bird.mcc$x(), bird.mcc$y(), bird.mcc$z(), getAmbientSound(world.rand), bird.getSoundCategory(), 1.0F, getPitch(world.rand));
    }

    private static SoundEvent getAmbientSound(java.util.Random random) {
        if (random.nextInt(1000) != 0) return legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_PARROT_AMBIENT;
        var all = new java.util.ArrayList<>(MIMIC_SOUNDS.values());
        all.removeIf(java.util.Objects::isNull);
        return all.get(random.nextInt(all.size()));
    }

    private static float getPitch(java.util.Random random) {
        return (random.nextFloat() - random.nextFloat()) * 0.2F + 1.0F;
    }

    @Override
    protected float getSoundPitch() {
        return mcc$hosted() ? getPitch(rand) : super.getSoundPitch();
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.SoundCategory getSoundCategory() {
        return mcc$hosted() ? legacyconnector.v1_12_2.net.minecraft.util.SoundCategory.NEUTRAL : super.getSoundCategory();
    }

    @Override
    protected boolean makeFlySound() {
        return true;
    }

    @Override
    protected float playFlySound(float distance) {
        if (!mcc$hosted()) return super.playFlySound(distance);
        playSound(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_PARROT_FLY, 0.15F, 1.0F);
        return distance + flapSpeed / 2.0F;
    }

    @Override
    protected void playStepSound(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.Block block) {
        if (!mcc$hosted()) super.playStepSound(pos, block);
        else playSound(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_PARROT_STEP, 0.15F, 1.0F);
    }

    /** It does not push players around. */
    @Override
    protected void collideWithEntity(legacyconnector.v1_12_2.net.minecraft.entity.Entity other) {
        if (!mcc$hosted() || !(other instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer)) super.collideWithEntity(other);
    }

    @Override
    public boolean canBePushed() {
        return mcc$hosted() || super.canBePushed();
    }

    /** On leaves, grass and logs, and in the air in the light. */
    @Override
    public boolean getCanSpawnHere() {
        if (!mcc$hosted()) return super.getCanSpawnHere();
        World world = mcc$get$world(this);
        var pos = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(mcc$x()),
                legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(getEntityBoundingBox().minY), legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(mcc$z()));
        var below = world.getBlockState(pos.down()).getBlock();
        return below instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockLeaves || below == legacyconnector.v1_12_2.net.minecraft.init.Blocks.GRASS || below instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockLog
                || below == legacyconnector.v1_12_2.net.minecraft.init.Blocks.AIR && world.getLight(pos) > 8 && super.getCanSpawnHere();
    }
}
