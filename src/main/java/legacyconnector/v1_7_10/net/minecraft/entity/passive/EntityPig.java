package legacyconnector.v1_7_10.net.minecraft.entity.passive;

import legacyconnector.v1_7_10.net.minecraft.entity.EntityAgeable;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIControlledByPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.effect.EntityLightningBolt;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityPigZombie;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** 1.7.10 pig: the saddle flag is watcher slot 16. */
public class EntityPig extends EntityAnimal {
    private EntityAIControlledByPlayer aiControlledByPlayer;

    /** View of a modern vanilla mob (mods test and cast vanilla mobs against this class). */
    public EntityPig(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    public EntityPig(World world) {
        super(world);
        mcc$kindSize(0.9F, 0.9F);
        mcc$avoidWater();
        mcc$vanillaTasks();
    }

    /** The AI of the 1.7.10 constructor: mods' subclasses inherit it (and some look the tasks up to replace them). */
    private void mcc$vanillaTasks() {
        tasks.addTask(0, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAISwimming(this));
        tasks.addTask(1, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIPanic(this, 1.25D));
        tasks.addTask(2, aiControlledByPlayer = new EntityAIControlledByPlayer(this, 0.3F));
        tasks.addTask(3, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIMate(this, 1.0D));
        tasks.addTask(4, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAITempt(this, 1.2D, legacyconnector.v1_7_10.net.minecraft.init.Items.carrot_on_a_stick, false));
        tasks.addTask(4, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAITempt(this, 1.2D, legacyconnector.v1_7_10.net.minecraft.init.Items.carrot, false));
        tasks.addTask(5, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIFollowParent(this, 1.1D));
        tasks.addTask(6, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIWander(this, 1.0D));
        tasks.addTask(7, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIWatchClosest(this, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class, 6.0F));
        tasks.addTask(8, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAILookIdle(this));
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes.maxHealth).setBaseValue(10.0D);
        getEntityAttribute(legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes.movementSpeed).setBaseValue(0.25D);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataWatcher.addObject(16, (byte) 0);
    }

    @Override
    public EntityAgeable createChild(EntityAgeable mate) {
        return new EntityPig(mcc$world());
    }

    public boolean getSaddled() {
        if (mcc$entity instanceof net.minecraft.world.entity.animal.Pig p && !mcc$hosted()) return p.isSaddled();
        return (dataWatcher.getWatchableObjectByte(16) & 1) != 0;
    }

    public void setSaddled(boolean saddled) {
        if (mcc$entity instanceof net.minecraft.world.entity.animal.Pig p && !mcc$hosted()) {
            if (saddled != p.isSaddled()) org.kylebeep.legacyconnector.v1_7_10.entity.ModernAccess.setSaddled(p, saddled);
            return;
        }
        dataWatcher.updateObject(16, (byte) (saddled ? 1 : 0));
    }

    /** 1.7.10: the task AI (mods' subclasses inherit it: their walking speed follows the move helper). */
    @Override
    public boolean isAIEnabled() {
        return true;
    }

    @Override
    public void writeEntityToNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$keepsOwn(tag)) return;
        tag.setBoolean("Saddle", getSaddled());
    }

    @Override
    public void readEntityFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$keepsOwn(tag, "Saddle")) return;
        setSaddled(tag.getBoolean("Saddle"));
    }

    /** The task that steers it by its rider. */
    public EntityAIControlledByPlayer getAIControlledByPlayer() {
        if (mcc$pig() == null) return aiControlledByPlayer;
        if (!(aiControlledByPlayer instanceof GameSteering)) aiControlledByPlayer = new GameSteering();
        return aiControlledByPlayer;
    }

    private net.minecraft.world.entity.animal.Pig mcc$pig() {
        return mcc$entity instanceof net.minecraft.world.entity.animal.Pig p && !mcc$hosted() ? p : null;
    }

    /** The game's pig is steered by the game: this tells how, and spurs it. */
    private final class GameSteering extends EntityAIControlledByPlayer {
        GameSteering() {
            super(EntityPig.this, 0.3F);
        }

        @Override
        public boolean isSpeedBoosted() {
            Object steering = org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.PIG_STEERING.getObject(mcc$pig());
            return steering != null && org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.PIG_STEERING_BOOSTING.getBoolean(steering);
        }

        @Override
        public boolean isControlledByPlayer() {
            return !isSpeedBoosted() && mcc$pig().getControllingPassenger() instanceof net.minecraft.world.entity.player.Player;
        }

        @Override
        public void boostSpeed() {
            mcc$pig().boost();
        }
    }

    /** By a rider who holds a carrot on a stick. */
    @Override
    public boolean canBeSteered() {
        if (!(mcc$get$riddenByEntity(this) instanceof EntityPlayer player)) return false;
        ItemStack held = player.getHeldItem();
        return held != null && held.getItem() == Items.carrot_on_a_stick;
    }

    @Override
    public boolean isBreedingItem(ItemStack stack) {
        return mcc$hosted() ? stack != null && stack.getItem() == Items.carrot : super.isBreedingItem(stack);
    }

    /** A saddled pig nobody else rides takes the player on its back. */
    @Override
    protected boolean interact(EntityPlayer player) {
        if (super.interact(player)) return true;
        if (!mcc$hosted() || !getSaddled() || mcc$world().isRemote) return false;
        var rider = mcc$get$riddenByEntity(this);
        if (rider != null && rider != player) return false;
        player.mountEntity(this);
        return true;
    }

    /** "When pigs fly": more than five blocks down with a player on its back. */
    @Override
    protected void fall(float distance) {
        super.fall(distance);
        if (mcc$hosted() && distance > 5.0F && mcc$get$riddenByEntity(this) instanceof EntityPlayer player) {
            player.triggerAchievement(legacyconnector.v1_7_10.net.minecraft.stats.AchievementList.flyPig);
        }
    }

    /** Lightning makes a pig zombie with a golden sword of it. */
    @Override
    public void onStruckByLightning(EntityLightningBolt bolt) {
        if (!mcc$hosted()) {
            super.onStruckByLightning(bolt);
            return;
        }
        World world = mcc$world();
        if (world.isRemote) return;
        EntityPigZombie zombie = new EntityPigZombie(world);
        zombie.setCurrentItemOrArmor(0, new ItemStack(Items.golden_sword));
        zombie.setLocationAndAngles(mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this), mcc$get$rotationYaw(this), mcc$get$rotationPitch(this));
        world.spawnEntityInWorld(zombie);
        setDead();
    }

    @Override
    protected Item getDropItem() {
        return isBurning() ? Items.cooked_porkchop : Items.porkchop;
    }

    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        int count = rand.nextInt(3) + 1 + rand.nextInt(1 + looting);
        for (int i = 0; i < count; i++) dropItem(isBurning() ? Items.cooked_porkchop : Items.porkchop, 1);
        if (getSaddled()) dropItem(Items.saddle, 1);
    }

    @Override
    protected String getLivingSound() {
        return "mob.pig.say";
    }

    @Override
    protected String getHurtSound() {
        return "mob.pig.say";
    }

    @Override
    protected String getDeathSound() {
        return "mob.pig.death";
    }

    @Override
    protected void playStepSound(int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.block.Block block) {
        playSound("mob.pig.step", 0.15F, 1.0F);
    }

    @Override
    public boolean mcc$answers(String method) {
        return method.equals("playStepSound") || super.mcc$answers(method);
    }
}
