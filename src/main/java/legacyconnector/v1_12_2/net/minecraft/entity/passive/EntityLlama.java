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

/** 1.12.2 llama: variant (coat), strength (inventory size), spit attack, carpet decoration. */
public class EntityLlama extends AbstractChestHorse implements legacyconnector.v1_12_2.net.minecraft.entity.IRangedAttackMob {
    public EntityLlama(World world) {
        super(world);
        mcc$kindSize(1.3964844F, 1.6F);
    }

    protected EntityLlama(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.animal.horse.Llama mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.animal.horse.Llama m ? m : null;
    }

    private static final DataParameter<Integer> DATA_STRENGTH_ID =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityLlama.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.animal.horse.Llama.class, "DATA_STRENGTH_ID");
    private static final DataParameter<Integer> DATA_COLOR_ID =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.game(EntityLlama.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.animal.horse.Llama.class,
                    (v, m) -> m.getSwag() == null ? -1 : m.getSwag().getId(),
                    (v, m, value) -> org.kylebeep.legacyconnector.core.entity.ArmourByNumber.llama(m, value));
    private static final DataParameter<Integer> DATA_VARIANT_ID =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityLlama.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.animal.horse.Llama.class, "DATA_VARIANT_ID");

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(DATA_STRENGTH_ID, 0);
        dataManager.register(DATA_COLOR_ID, -1);
        dataManager.register(DATA_VARIANT_ID, 0);
    }

    @Override
    protected void initEntityAI() {
        tasks.addTask(0, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAISwimming(this));
        tasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIRunAroundLikeCrazy(this, 1.2D));
        tasks.addTask(2, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAILlamaFollowCaravan(this, 2.0999999046325684D));
        tasks.addTask(3, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIAttackRanged(this, 1.25D, 40, 20.0F));
        tasks.addTask(3, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIPanic(this, 1.2D));
        tasks.addTask(4, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIMate(this, 1.0D));
        tasks.addTask(5, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIFollowParent(this, 1.0D));
        tasks.addTask(6, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWanderAvoidWater(this, 0.7D));
        tasks.addTask(7, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWatchClosest(this, EntityPlayer.class, 6.0F));
        tasks.addTask(8, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAILookIdle(this));
        targetTasks.addTask(1, new AIHurtByTarget(this));
        targetTasks.addTask(2, new AIDefendTarget(this));
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE).setBaseValue(40.0D);
    }

    /** One spit for whoever hurt it, then it is content. */
    static class AIHurtByTarget extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIHurtByTarget {
        AIHurtByTarget(EntityLlama llama) {
            super(llama, false);
        }

        @Override
        public boolean shouldContinueExecuting() {
            if (taskOwner instanceof EntityLlama llama && llama.didSpit) {
                llama.didSpit = false;
                return false;
            }
            return super.shouldContinueExecuting();
        }
    }

    /** Wild wolves close by. */
    static class AIDefendTarget extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAINearestAttackableTarget<EntityWolf> {
        AIDefendTarget(EntityLlama llama) {
            super(llama, EntityWolf.class, 16, false, true, null);
        }

        @Override
        public boolean shouldExecute() {
            if (super.shouldExecute() && targetEntity != null && !targetEntity.isTamed()) return true;
            taskOwner.setAttackTarget(null);
            return false;
        }

        @Override
        protected double getTargetDistance() {
            return super.getTargetDistance() * 0.25D;
        }
    }

    /** The coat a herd shares. */
    static class GroupData implements legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData {
        public int variant;

        private GroupData(int variant) {
            this.variant = variant;
        }
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData onInitialSpawn(legacyconnector.v1_12_2.net.minecraft.world.DifficultyInstance difficulty,
            legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData data) {
        data = super.onInitialSpawn(difficulty, data);
        if (!mcc$hosted() && mcc$self() != null) return data; // the game's own chose them
        setStrength(1 + rand.nextInt(rand.nextFloat() < 0.04F ? 5 : 3));
        int variant;
        if (data instanceof GroupData herd) variant = herd.variant;
        else data = new GroupData(variant = rand.nextInt(4));
        setVariant(variant);
        return data;
    }

    private EntityLlama caravanHead;
    private EntityLlama caravanTail;

    private net.minecraft.world.entity.animal.horse.Llama mcc$game() {
        return mcc$hosted() ? null : mcc$self();
    }

    public void leaveCaravan() {
        if (mcc$game() != null) mcc$game().leaveCaravan();
        if (caravanHead != null) caravanHead.caravanTail = null;
        caravanHead = null;
    }

    public void joinCaravan(EntityLlama head) {
        if (mcc$game() != null && head.mcc$game() != null) {
            mcc$game().joinCaravan(head.mcc$game());
            return;
        }
        caravanHead = head;
        caravanHead.caravanTail = this;
    }

    public boolean hasCaravanTrail() {
        return caravanTail != null || mcc$game() != null && mcc$game().hasCaravanTail();
    }

    public boolean inCaravan() {
        return caravanHead != null || mcc$game() != null && mcc$game().inCaravan();
    }

    public EntityLlama getCaravanHead() {
        if (caravanHead != null || mcc$game() == null || mcc$game().getCaravanHead() == null) return caravanHead;
        return org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(mcc$game().getCaravanHead()) instanceof EntityLlama head ? head : null;
    }

    @Override
    protected double followLeashSpeed() {
        return 2.0D;
    }

    @Override
    protected void followMother() {
        if (!inCaravan() && isChild()) super.followMother();
    }

    @Override
    public boolean canEatGrass() {
        return false;
    }

    @Override
    public boolean canBeSteered() {
        return false;
    }

    @Override
    public boolean canBeSaddled() {
        return false;
    }

    @Override
    public boolean wearsArmor() {
        return true;
    }

    /** A carpet of any colour. */
    @Override
    public boolean isArmor(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        return mcc$carpet(stack) != null;
    }

    private static net.minecraft.world.level.block.WoolCarpetBlock mcc$carpet(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        // the colour is the stack's metadata
        return !stack.isEmpty() && org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(stack).getItem() instanceof net.minecraft.world.item.BlockItem b
                && b.getBlock() instanceof net.minecraft.world.level.block.WoolCarpetBlock carpet ? carpet : null;
    }

    @Override
    protected void updateHorseSlots() {
        if (mcc$get$world(this) != null && mcc$get$world(this).isRemote) return;
        super.updateHorseSlots();
        if (mcc$game() != null || horseChest == null) return;
        var carpet = mcc$carpet(horseChest.getStackInSlot(1));
        dataManager.set(DATA_COLOR_ID, carpet == null ? -1 : carpet.getColor().getId());
    }

    @Override
    public void onInventoryChanged(legacyconnector.v1_12_2.net.minecraft.inventory.IInventory inventory) {
        var before = getColor();
        super.onInventoryChanged(inventory);
        var after = getColor();
        if (mcc$get$ticksExisted(this) > 20 && after != null && after != before) playSound(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_LLAMA_SWAG, 0.5F, 1.0F);
    }

    @Override
    public int getMaxTemper() {
        return 30;
    }

    @Override
    public boolean canMateWith(EntityAnimal other) {
        return other != this && other instanceof EntityLlama llama && canMate() && llama.canMate();
    }

    @Override
    protected boolean isMovementBlocked() {
        return getHealth() <= 0.0F || isEatingHaystack();
    }

    @Override
    public double getMountedYOffset() {
        return mcc$get$height(this) * 0.67D;
    }

    @Override
    public void updatePassenger(legacyconnector.v1_12_2.net.minecraft.entity.Entity passenger) {
        if (!isPassenger(passenger)) return;
        float cos = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.cos(mcc$get$renderYawOffset(this) * 0.017453292F);
        float sin = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sin(mcc$get$renderYawOffset(this) * 0.017453292F);
        passenger.setPosition(mcc$get$posX(this) + 0.3F * sin, mcc$get$posY(this) + getMountedYOffset() + passenger.getYOffset(), mcc$get$posZ(this) - 0.3F * cos);
    }

    /** Wheat and hay: health, growth, temper; hay puts a tame adult in love. */
    @Override
    protected boolean handleEating(EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        int growth = 0, temper = 0;
        float health = 0.0F;
        boolean ate = false;
        Object item = stack.isEmpty() ? null : stack.getItem().mcc$modern;
        if (item == net.minecraft.world.item.Items.WHEAT) {
            growth = 10;
            temper = 3;
            health = 2.0F;
        } else if (item == net.minecraft.world.item.Items.HAY_BLOCK) {
            growth = 90;
            temper = 6;
            health = 10.0F;
            if (isTame() && getGrowingAge() == 0) {
                ate = true;
                setInLove(player);
            }
        }
        if (getHealth() < getMaxHealth() && health > 0.0F) {
            heal(health);
            ate = true;
        }
        World world = mcc$get$world(this);
        float width = mcc$get$width(this);
        if (isChild() && growth > 0) {
            world.spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.VILLAGER_HAPPY, mcc$get$posX(this) + rand.nextFloat() * width * 2.0F - width,
                    mcc$get$posY(this) + 0.5D + rand.nextFloat() * mcc$get$height(this), mcc$get$posZ(this) + rand.nextFloat() * width * 2.0F - width, 0.0D, 0.0D, 0.0D);
            if (!world.isRemote) {
                addGrowth(growth);
                ate = true;
            }
        }
        if (temper > 0 && (ate || !isTame()) && getTemper() < getMaxTemper()) {
            ate = true;
            if (!world.isRemote) increaseTemper(temper);
        }
        if (ate && !isSilent()) {
            world.playSound(null, mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this), legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_LLAMA_EAT, getSoundCategory(), 1.0F,
                    1.0F + (rand.nextFloat() - rand.nextFloat()) * 0.2F);
        }
        return ate;
    }

    /** It lands more softly than a horse. */
    @Override
    public void fall(float distance, float damageMultiplier) {
        if (!mcc$hosted()) {
            super.fall(distance, damageMultiplier);
            return;
        }
        int damage = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.ceil((distance * 0.5F - 3.0F) * damageMultiplier);
        if (damage <= 0) return;
        if (distance >= 6.0F) mcc$hurtByFall(damage);
        mcc$landingSound();
    }

    @Override
    protected int getInventorySize() {
        return hasChest() ? 2 + 3 * getInventoryColumns() : super.getInventorySize();
    }

    /** It does not rear. */
    @Override
    public void makeMad() {
        var sound = getAngrySound();
        if (sound != null) playSound(sound, getSoundVolume(), getSoundPitch());
    }

    @Override
    protected SoundEvent getAngrySound() {
        return legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_LLAMA_ANGRY;
    }

    @Override
    protected void playStepSound(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.Block block) {
        playSound(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_LLAMA_STEP, 0.15F, 1.0F);
    }

    @Override
    protected void playChestEquipSound() {
        playSound(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_LLAMA_CHEST, 1.0F, (rand.nextFloat() - rand.nextFloat()) * 0.2F + 1.0F);
    }

    public int getVariant() {
        var l = mcc$self();
        if (l != null && !mcc$hosted()) return l.getVariant().getId();
        Integer v = dataManager.get(DATA_VARIANT_ID);
        return v == null ? 0 : net.minecraft.util.Mth.clamp(v, 0, 3);
    }

    public void setVariant(int variant) {
        var l = mcc$self();
        if (l != null && !mcc$hosted()) {
            l.setVariant(net.minecraft.world.entity.animal.horse.Llama.Variant.byId(variant));
            return;
        }
        dataManager.set(DATA_VARIANT_ID, variant);
    }

    public int getStrength() {
        var l = mcc$self();
        if (l != null && !mcc$hosted()) return l.getStrength();
        Integer s = dataManager.get(DATA_STRENGTH_ID);
        return s == null ? 0 : s;
    }

    private static final java.lang.reflect.Method MCC$SET_STRENGTH = mcc$strengthSetter();

    private static java.lang.reflect.Method mcc$strengthSetter() {
        try {
            var m = net.minecraft.world.entity.animal.horse.Llama.class.getDeclaredMethod("setStrength", int.class);
            m.setAccessible(true);
            return m;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null; // renamed: the game's own llamas keep their strength
        }
    }

    public void setStrength(int strength) {
        if (mcc$game() != null) {
            try {
                if (MCC$SET_STRENGTH != null) MCC$SET_STRENGTH.invoke(mcc$game(), strength);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
            return;
        }
        dataManager.set(DATA_STRENGTH_ID, Math.max(1, Math.min(5, strength)));
    }

    @Override
    public int getInventoryColumns() {
        return getStrength();
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$hosted() || mcc$self() == null || !mcc$ownTag(tag)) {
            tag.setInteger("Variant", getVariant());
            tag.setInteger("Strength", getStrength());
            if (horseChest != null && horseChest.getSizeInventory() > 1 && !horseChest.getStackInSlot(1).isEmpty()) {
                tag.setTag("DecorItem", horseChest.getStackInSlot(1).writeToNBT(new NBTTagCompound()));
            }
        }
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        boolean all = mcc$hosted() || mcc$self() == null || !mcc$ownTag(tag);
        if (all) setStrength(tag.getInteger("Strength")); // first: the chest is as large as the llama is strong
        super.readEntityFromNBT(tag);
        if (all) {
            setVariant(tag.getInteger("Variant"));
            if (tag.hasKey("DecorItem", 10) && horseChest != null && horseChest.getSizeInventory() > 1) {
                horseChest.setInventorySlotContents(1, new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(tag.getCompoundTag("DecorItem")));
            }
            updateHorseSlots();
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return legacy(SoundEvents.LLAMA_AMBIENT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return legacy(SoundEvents.LLAMA_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return legacy(SoundEvents.LLAMA_DEATH);
    }

    @Override
    public EntityLlama createChild(legacyconnector.v1_12_2.net.minecraft.entity.EntityAgeable ageable) {
        var child = new EntityLlama(mcc$get$world(this));
        setOffspringAttributes(ageable, child);
        var other = (EntityLlama) ageable;
        int strength = rand.nextInt(Math.max(getStrength(), other.getStrength())) + 1;
        if (rand.nextFloat() < 0.03F) strength++;
        child.setStrength(strength);
        child.setVariant(rand.nextBoolean() ? getVariant() : other.getVariant());
        return child;
    }

    /** The color of the carpet the llama wears, or null. */
    public legacyconnector.v1_12_2.net.minecraft.item.EnumDyeColor getColor() {
        var l = mcc$self();
        if (l != null && !mcc$hosted()) {
            var swag = l.getSwag();
            return swag == null ? null : legacyconnector.v1_12_2.net.minecraft.item.EnumDyeColor.byMetadata(swag.getId());
        }
        Integer color = dataManager.get(DATA_COLOR_ID);
        return color == null || color == -1 ? null : legacyconnector.v1_12_2.net.minecraft.item.EnumDyeColor.byMetadata(color);
    }

    public boolean hasColor() {
        return getColor() != null;
    }

    @Override
    public void attackEntityWithRangedAttack(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase target, float distanceFactor) {
        spit(target);
    }

    @Override
    public void setSwingingArms(boolean swingingArms) {
    }

    private void spit(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase target) {
        var l = mcc$self();
        if (l != null && !mcc$hosted()) {
            // the game's own llama spits the same way and remembers that it did
            if (target.mcc$entity instanceof net.minecraft.world.entity.LivingEntity modern) l.performRangedAttack(modern, 1.0F);
            return;
        }
        World world = mcc$get$world(this);
        var spit = new legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityLlamaSpit(world, this);
        double dx = mcc$get$posX(target) - mcc$get$posX(this);
        double dy = target.getEntityBoundingBox().minY + mcc$get$height(target) / 3.0F - mcc$get$posY(spit);
        double dz = mcc$get$posZ(target) - mcc$get$posZ(this);
        float up = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sqrt(dx * dx + dz * dz) * 0.2F;
        spit.shoot(dx, dy + up, dz, 1.5F, 10.0F);
        world.playSound(null, mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this), legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_LLAMA_SPIT, getSoundCategory(), 1.0F,
                1.0F + (rand.nextFloat() - rand.nextFloat()) * 0.2F);
        world.spawnEntity(spit);
        didSpit = true;
    }

    private boolean didSpit;

    @Override
    protected ResourceLocation getLootTable() {
        return new ResourceLocation("minecraft", "entities/llama");
    }
}
