package legacyconnector.v1_7_10.net.minecraft.entity.passive;

import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityAgeable;
import legacyconnector.v1_7_10.net.minecraft.entity.IEntityLivingData;
import legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAITempt;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.util.StatCollector;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.entity.LivingEntity;

/**
 * Legacy ocelot; in 1.7.10 a tamed ocelot was the cat. Modern cats and ocelots are presented as this class (views keep their
 * modern AI): Witchery's Rite of Binding finds the player's tamed cat as an {@code EntityOcelot} and turns it into its familiar.
 */
public class EntityOcelot extends EntityTameable {
    private EntityAITempt aiTempt;

    public EntityOcelot(legacyconnector.v1_7_10.net.minecraft.world.World world) {
        super(world);
        mcc$kindSize(0.6F, 0.8F);
        mcc$avoidWater();
        // The vanilla task list, in vanilla order: mod subclasses remove and replace entries by index.
        tasks.addTask(1, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAISwimming(this));
        tasks.addTask(2, aiSit);
        tasks.addTask(3, aiTempt = new EntityAITempt(this, 0.6D, Items.fish, true));
        tasks.addTask(4, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIAvoidEntity(this,
                legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class, 16.0F, 0.8, 1.33));
        tasks.addTask(5, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIFollowOwner(this, 1.0, 10.0F, 5.0F));
        tasks.addTask(6, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIOcelotSit(this, 1.33));
        tasks.addTask(7, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAILeapAtTarget(this, 0.3F));
        tasks.addTask(8, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIOcelotAttack(this));
        tasks.addTask(9, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIMate(this, 0.8));
        tasks.addTask(10, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIWander(this, 0.8));
        tasks.addTask(11, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIWatchClosest(this,
                legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class, 10.0F));
        targetTasks.addTask(1, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAITargetNonTamed(this, EntityChicken.class, 750, false));
    }

    /** Two times in three, on grass or leaves from the sea level up, whatever the light. */
    @Override
    public boolean getCanSpawnHere() {
        if (rand.nextInt(3) == 0) return false;
        if (mcc$entity == null) return true;
        if (!mcc$freeSpot()) return false;
        int x = net.minecraft.util.Mth.floor(mcc$x()), y = net.minecraft.util.Mth.floor(mcc$entity.getBoundingBox().minY), z = net.minecraft.util.Mth.floor(mcc$z());
        if (y < 63) return false;
        var level = mcc$around();
        if (mcc$region() != null && !org.kylebeep.legacyconnector.core.worldgen.RegionChunks.readable(level, x >> 4, z >> 4)) return false;
        var below = org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.legacyBlock(level.getBlockState(new net.minecraft.core.BlockPos(x, y - 1, z)));
        return below == legacyconnector.v1_7_10.net.minecraft.init.Blocks.grass || below.isLeaves(mcc$get$worldObj(this), x, y - 1, z);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataWatcher.addObject(18, Byte.valueOf((byte) 0));
    }

    /** View of a modern cat or ocelot. */
    public EntityOcelot(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    /** The cat skin (0 wild ocelot, 1 black, 2 red, 3 siamese), kept in watcher slot 18 as in 1.7.10. */
    public int getTameSkin() {
        if (mcc$entity instanceof net.minecraft.world.entity.animal.feline.Cat && !mcc$hosted()) return 1;
        if (mcc$entity instanceof net.minecraft.world.entity.animal.feline.Ocelot && !mcc$hosted()) return 0;
        return dataWatcher.getWatchableObjectByte(18);
    }

    public void setTameSkin(int skin) {
        dataWatcher.updateObject(18, Byte.valueOf((byte) skin));
    }

    @Override
    public void writeEntityToNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setInteger("CatType", getTameSkin());
    }

    @Override
    public void readEntityFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        setTameSkin(tag.getInteger("CatType"));
    }

    @Override
    public boolean isAIEnabled() {
        return true;
    }

    @Override
    public EntityAgeable createChild(EntityAgeable mate) {
        EntityOcelot child = new EntityOcelot(mcc$world());
        if (isTamed()) {
            child.func_152115_b(func_152113_b());
            child.setTamed(true);
            child.setTameSkin(getTameSkin());
        }
        return child;
    }

    /** 1.7.10 and 1.6.4: a wild one does after two minutes; 1.5.2 and older: a wild one of any age. */
    @Override
    protected boolean canDespawn() {
        return !isTamed() && (mcc$get$ticksExisted(this) > 2400 || legacyconnector.v1_6_4.net.minecraft.util.Ids.before16(getClass()));
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(10.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.30000001192092896D);
    }

    /** It creeps when it is tempted and runs when it flees. */
    @Override
    public void updateAITick() {
        double speed = getMoveHelper().isUpdating() ? getMoveHelper().getSpeed() : 0.0D;
        setSneaking(speed == 0.6D);
        setSprinting(speed == 1.33D);
    }

    @Override
    protected void fall(float distance) {
        if (!mcc$hosted()) super.fall(distance);
    }

    @Override
    protected String getLivingSound() {
        if (!isTamed()) return "";
        return isInLove() ? "mob.cat.purr" : rand.nextInt(4) == 0 ? "mob.cat.purreow" : "mob.cat.meow";
    }

    @Override
    protected String getHurtSound() {
        return "mob.cat.hitt";
    }

    @Override
    protected String getDeathSound() {
        return "mob.cat.hitt";
    }

    @Override
    protected float getSoundVolume() {
        return 0.4F;
    }

    @Override
    protected Item getDropItem() {
        return Items.leather;
    }

    /** Nothing, whatever {@link #getDropItem} says. */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {}

    @Override
    public boolean attackEntityAsMob(Entity target) {
        return mcc$hosted() ? target.attackEntityFrom(DamageSource.causeMobDamage(this), 3.0F) : super.attackEntityAsMob(target);
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (!mcc$hosted()) return super.attackEntityFrom(source, amount);
        if (isEntityInvulnerable()) return false;
        aiSit.setSitting(false);
        return super.attackEntityFrom(source, amount);
    }

    @Override
    public boolean isBreedingItem(ItemStack stack) {
        return mcc$hosted() ? stack != null && stack.getItem() == Items.fish : super.isBreedingItem(stack);
    }

    /** Tame: its owner has it sit or stand up. Wild: fish held out close by, while it comes for it, tames it one time in three. */
    @Override
    protected boolean interact(EntityPlayer player) {
        if (!mcc$hosted()) return super.interact(player);
        ItemStack held = player.inventory.getCurrentItem();
        World world = mcc$world();
        if (isTamed()) {
            if (func_152114_e(player) && !world.isRemote && !isBreedingItem(held)) aiSit.setSitting(!isSitting());
        } else if (aiTempt.isRunning() && held != null && held.getItem() == Items.fish && player.getDistanceSqToEntity(this) < 9.0D) {
            mcc$useOne(player, held);
            if (!world.isRemote) {
                if (rand.nextInt(3) == 0) {
                    setTamed(true);
                    setTameSkin(1 + world.rand.nextInt(3));
                    func_152115_b(player.getUniqueID().toString());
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
        return super.interact(player);
    }

    @Override
    public boolean canMateWith(EntityAnimal other) {
        if (!mcc$hosted()) return super.canMateWith(other);
        return other != this && isTamed() && other instanceof EntityOcelot cat && cat.isTamed() && isInLove() && cat.isInLove();
    }

    /** One in seven brings two kittens (1.5.2 and older: in initCreature, whose place a mod's own method took). */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData data) {
        data = super.onSpawnWithEgg(data);
        if (mcc$hosted() && !legacyconnector.v1_6_4.net.minecraft.util.Ids.before16(getClass())) mcc$bringKittens();
        return data;
    }

    @Override
    public void initCreature() {
        if (mcc$hosted() && legacyconnector.v1_6_4.net.minecraft.util.Ids.before16(getClass())) mcc$bringKittens();
    }

    private void mcc$bringKittens() {
        World world = mcc$world();
        if (world.rand.nextInt(7) != 0) return;
        for (int i = 0; i < 2; i++) {
            EntityOcelot kitten = new EntityOcelot(world);
            kitten.setLocationAndAngles(mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this), mcc$get$rotationYaw(this), 0.0F);
            kitten.setGrowingAge(-24000);
            world.spawnEntityInWorld(kitten);
        }
    }

    @Override
    public String getCommandSenderName() {
        if (!mcc$hosted() || hasCustomNameTag() || !isTamed()) return super.getCommandSenderName();
        return StatCollector.translateToLocal("entity.Cat.name");
    }
}
