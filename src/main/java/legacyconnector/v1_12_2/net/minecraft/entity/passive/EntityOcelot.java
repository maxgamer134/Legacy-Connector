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

/** 1.12.2 ocelot (a tamed ocelot is a cat with a skin): views read the modern ocelot, mods' subclasses keep the 1.12 state. */
public class EntityOcelot extends EntityTameable {
    public EntityOcelot(World world) {
        super(world);
        mcc$kindSize(0.6F, 0.7F);
    }

    protected EntityOcelot(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.animal.Ocelot mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.animal.Ocelot m ? m : null;
    }

    private static final DataParameter<Integer> OCELOT_VARIANT =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.game(EntityOcelot.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.animal.Animal.class,
                    (v, m) -> v.getTameSkin(),
                    (v, m, value) -> v.setTameSkin(value));

    /** Two times in three; the light and the biome do not matter to it, the ground does in {@link #isNotColliding()}. */
    @Override
    public boolean getCanSpawnHere() {
        return mcc$get$world(this).rand.nextInt(3) != 0;
    }

    /** Also not below the sea level, and only on grass or leaves. */
    @Override
    public boolean isNotColliding() {
        if (!super.isNotColliding()) return false;
        World level = mcc$get$world(this);
        var pos = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(mcc$x(), getEntityBoundingBox().minY, mcc$z());
        if (pos.getY() < level.getSeaLevel()) return false;
        var below = pos.down();
        var state = level.getBlockState(below);
        return state.getBlock() == legacyconnector.v1_12_2.net.minecraft.init.Blocks.GRASS || state.getBlock().isLeaves(state, level, below);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(OCELOT_VARIANT, 0);
    }

    @Override
    protected void initEntityAI() {
        aiSit = new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAISit(this);
        aiTempt = new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAITempt(this, 0.6D, legacyconnector.v1_12_2.net.minecraft.init.Items.FISH, true);
        tasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAISwimming(this));
        tasks.addTask(2, aiSit);
        tasks.addTask(3, aiTempt);
        tasks.addTask(5, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIFollowOwner(this, 1.0D, 10.0F, 5.0F));
        tasks.addTask(6, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIOcelotSit(this, 0.8D));
        tasks.addTask(7, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAILeapAtTarget(this, 0.3F));
        tasks.addTask(8, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIOcelotAttack(this));
        tasks.addTask(9, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIMate(this, 0.8D));
        tasks.addTask(10, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWanderAvoidWater(this, 0.8D, 1.0000001E-5F));
        tasks.addTask(11, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWatchClosest(this, EntityPlayer.class, 10.0F));
        targetTasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAITargetNonTamed<>(this, EntityChicken.class, false, null));
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(10.0D);
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.30000001192092896D);
    }

    /** One of the game's own ocelots and cats, not a mod's animal. */
    private boolean mcc$gameAnimal() {
        return org.kylebeep.legacyconnector.core.entity.CatSkins.is(mcc$entity) && !mcc$hosted();
    }

    public int getTameSkin() {
        if (mcc$gameAnimal()) return org.kylebeep.legacyconnector.core.entity.CatSkins.of(mcc$entity);
        Integer v = dataManager.get(OCELOT_VARIANT);
        return v == null ? 0 : v;
    }

    public void setTameSkin(int skin) {
        if (!mcc$gameAnimal()) {
            dataManager.set(OCELOT_VARIANT, skin);
            return;
        }
        var owner = getOwnerId();
        boolean tamed = isTamed(), sitting = isSitting();
        org.kylebeep.legacyconnector.core.entity.CatSkins.set(mcc$entity, skin, e -> mcc$turned(e, owner, tamed, sitting));
    }

    /** The game's ocelot and its cat are two animals: the other one takes this one's place and keeps what was said about it. */
    private void mcc$turned(net.minecraft.world.entity.Entity e, java.util.UUID owner, boolean tamed, boolean sitting) {
        org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.bind(this, e);
        if (owner != null) setOwnerId(owner);
        if (tamed && !isTamed()) super.setTamed(true);
        if (sitting) setSitting(true);
    }

    /** A tamed ocelot was the cat; taming alone changed no skin. */
    @Override
    public void setTamed(boolean tamed) {
        if (!tamed || !mcc$gameAnimal() || !(mcc$entity instanceof net.minecraft.world.entity.animal.Ocelot)) {
            super.setTamed(tamed);
            return;
        }
        int skin = getTameSkin();
        var owner = getOwnerId();
        boolean sitting = isSitting();
        org.kylebeep.legacyconnector.core.EntityKinds.become(mcc$entity, net.minecraft.world.entity.EntityType.CAT, e -> {
            mcc$turned(e, owner, true, sitting);
            org.kylebeep.legacyconnector.core.entity.CatSkins.wear(e, skin);
        });
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setInteger("CatType", getTameSkin());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        setTameSkin(tag.getInteger("CatType"));
    }

    @Override
    public boolean canDespawn() {
        return !isTamed() && mcc$get$ticksExisted(this) > 2400;
    }

    @Override
    public boolean attackEntityAsMob(legacyconnector.v1_12_2.net.minecraft.entity.Entity target) {
        return target != null && target.attackEntityFrom(DamageSource.causeMobDamage(this), 3.0F);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        if (isTamed()) return legacy(isInLove() ? SoundEvents.CAT_PURR : rand.nextInt(4) == 0 ? SoundEvents.CAT_PURREOW : SoundEvents.CAT_AMBIENT);
        return null;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return legacy(SoundEvents.CAT_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return legacy(SoundEvents.CAT_DEATH);
    }

    @Override
    public boolean isBreedingItem(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        if (!mcc$hosted()) return super.isBreedingItem(stack);
        return stack.getItem() == legacyconnector.v1_12_2.net.minecraft.init.Items.FISH;
    }

    @Override
    public EntityOcelot createChild(legacyconnector.v1_12_2.net.minecraft.entity.EntityAgeable ageable) {
        EntityOcelot kitten = new EntityOcelot(mcc$get$world(this));
        if (isTamed()) {
            kitten.setOwnerId(getOwnerId());
            kitten.setTamed(true);
            kitten.setTameSkin(getTameSkin());
        }
        return kitten;
    }

    @Override
    protected ResourceLocation getLootTable() {
        return new ResourceLocation("minecraft", "entities/ocelot");
    }

    @Override
    protected float getSoundVolume() {
        return 0.4F;
    }

    private legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAITempt aiTempt;
    private legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIAvoidEntity avoidEntity;

    /** A wild one runs from players. */
    @Override
    protected void setupTamedAI() {
        if (!mcc$hosted() && mcc$entity != null) return;
        if (avoidEntity == null) avoidEntity = new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIAvoidEntity(this, EntityPlayer.class, 16.0F, 0.8D, 1.33D);
        tasks.removeTask(avoidEntity);
        if (!isTamed()) tasks.addTask(4, avoidEntity);
    }

    /** It sneaks up on its prey and sprints at the end, by the speed it moves with. */
    @Override
    public void updateAITasks() {
        if (!mcc$hosted()) {
            super.updateAITasks();
            return;
        }
        double speed = getMoveHelper().isUpdating() ? getMoveHelper().getSpeed() : 0.0D;
        setSneaking(speed == 0.6D);
        setSprinting(speed == 1.33D);
    }

    /** It lands on its feet. */
    @Override
    public void fall(float distance, float damageMultiplier) {
        if (!mcc$hosted()) super.fall(distance, damageMultiplier);
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (!mcc$hosted()) return super.attackEntityFrom(source, amount);
        if (isEntityInvulnerable(source)) return false;
        if (aiSit != null) aiSit.setSitting(false);
        return super.attackEntityFrom(source, amount);
    }

    @Override
    protected boolean processInteract(EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        if (!mcc$hosted()) return super.processInteract(player, hand);
        var stack = player.getHeldItem(hand);
        World world = mcc$get$world(this);
        if (isTamed()) {
            if (isOwner(player) && !world.isRemote && !isBreedingItem(stack)) aiSit.setSitting(!isSitting());
        } else if ((aiTempt == null || aiTempt.isRunning()) && stack.getItem() == legacyconnector.v1_12_2.net.minecraft.init.Items.FISH && player.getDistanceSq(this) < 9.0D) {
            if (!player.isCreative()) stack.shrink(1);
            if (!world.isRemote) {
                if (rand.nextInt(3) == 0 && !legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory.onAnimalTame(this, player)) {
                    setTamedBy(player);
                    setTameSkin(1 + world.rand.nextInt(3));
                    playTameEffect(true);
                    aiSit.setSitting(true);
                    world.setEntityState(this, (byte) 7);
                } else {
                    playTameEffect(false);
                    world.setEntityState(this, (byte) 6);
                }
            }
            return true;
        }
        return super.processInteract(player, hand);
    }

    /** One in seven comes with two kittens. */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData onInitialSpawn(legacyconnector.v1_12_2.net.minecraft.world.DifficultyInstance difficulty,
            legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData data) {
        data = super.onInitialSpawn(difficulty, data);
        World world = mcc$get$world(this);
        if (mcc$hosted() && getTameSkin() == 0 && world.rand.nextInt(7) == 0) {
            for (int i = 0; i < 2; ++i) {
                EntityOcelot kitten = new EntityOcelot(world);
                kitten.setLocationAndAngles(mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this), mcc$get$rotationYaw(this), 0.0F);
                kitten.setGrowingAge(-24000);
                world.spawnEntity(kitten);
            }
        }
        return data;
    }

    /** A tamed one is a cat. */
    @Override
    public String getName() {
        if (!mcc$hosted() || hasCustomName() || !isTamed()) return super.getName();
        String cat = legacyconnector.v1_12_2.net.minecraft.util.text.translation.I18n.translateToLocal("entity.Cat.name");
        return cat.equals("entity.Cat.name") ? net.minecraft.world.entity.EntityType.CAT.getDescription().getString() : cat;
    }

    /** Only tamed ones breed. */
    @Override
    public boolean canMateWith(EntityAnimal other) {
        if (!mcc$hosted()) return super.canMateWith(other);
        if (other == this || !isTamed() || !(other instanceof EntityOcelot mate) || !mate.isTamed()) return false;
        return isInLove() && mate.isInLove();
    }
}
