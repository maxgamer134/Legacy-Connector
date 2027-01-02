package legacyconnector.v1_12_2.net.minecraft.entity.item;

import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.MoverType;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentHelper;
import legacyconnector.v1_12_2.net.minecraft.init.Enchantments;
import legacyconnector.v1_12_2.net.minecraft.init.SoundEvents;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerPickupXpEvent;
import net.minecraft.world.entity.ExperienceOrb;

/** An experience orb: a view of a modern experience orb (an exact EntityXPOrb a mod constructs is a new modern orb). */
public class EntityXPOrb extends Entity {
    @Deprecated
    public int xpValue;
    @Deprecated
    public int delayBeforeCanPickup;
    @Deprecated
    public int xpOrbAge;
    private int mcc$localValue;
    private int mcc$localDelay;

    public EntityXPOrb(World world, double x, double y, double z, int expValue) {
        super(world);
        mcc$kindSize(0.5F, 0.5F);
        setPosition(x, y, z);
        mcc$set$rotationYaw(this, (float) (Math.random() * 360.0D));
        mcc$local(expValue);
        if (mcc$entity != null) mcc$entity.setDeltaMovement((Math.random() * 0.2D - 0.1D) * 2.0D, Math.random() * 0.2D * 2.0D, (Math.random() * 0.2D - 0.1D) * 2.0D);
    }

    public EntityXPOrb(World world) {
        super(world);
        mcc$kindSize(0.25F, 0.25F);
    }

    public EntityXPOrb(ExperienceOrb modern) {
        super(modern);
    }

    /** Phantom: the orb's color cycle counter (the modern orb's tick count, which its renderer cycles on). */
    @Deprecated
    public int xpColor;
    private int mcc$local_xpColor;

    public static int mcc$get$xpColor(EntityXPOrb e) {
        return e.mcc$orb() != null ? e.mcc$entity.tickCount : e.mcc$local_xpColor;
    }

    public static void mcc$set$xpColor(EntityXPOrb e, int v) {
        if (e.mcc$orb() == null) e.mcc$local_xpColor = v;
    }

    private ExperienceOrb mcc$orb() {
        return mcc$entity instanceof ExperienceOrb o ? o : null;
    }

    private void mcc$local(int value) {
        mcc$localValue = value;
        var o = mcc$orb();
        if (o != null) org.kylebeep.legacyconnector.core.MergedOrbs.setValue(o, value);
    }

    public static int mcc$get$xpValue(EntityXPOrb e) {
        var o = e.mcc$orb();
        return o != null ? org.kylebeep.legacyconnector.core.MergedOrbs.value(o) : e.mcc$localValue;
    }

    public static void mcc$set$xpValue(EntityXPOrb e, int v) {
        e.mcc$local(v);
    }

    public static int mcc$get$delayBeforeCanPickup(EntityXPOrb e) {
        return e.mcc$orb() instanceof org.kylebeep.legacyconnector.v1_12_2.entity.XpOrbDelay1122 d ? d.legacyconnector$pickupDelay() : e.mcc$localDelay;
    }

    public static void mcc$set$delayBeforeCanPickup(EntityXPOrb e, int v) {
        if (e.mcc$orb() instanceof org.kylebeep.legacyconnector.v1_12_2.entity.XpOrbDelay1122 d) d.legacyconnector$setPickupDelay(v);
        else e.mcc$localDelay = v;
    }

    public static int mcc$get$xpOrbAge(EntityXPOrb e) {
        return e.mcc$orb() != null ? MCC$AGE.getInt(e.mcc$orb()) : e.mcc$localAge;
    }

    public static void mcc$set$xpOrbAge(EntityXPOrb e, int v) {
        if (e.mcc$orb() != null) MCC$AGE.set(e.mcc$orb(), v);
        else e.mcc$localAge = v;
    }

    public int getXpValue() {
        return mcc$get$xpValue(this);
    }

    public int getTextureByXP() {
        if (mcc$orb() != null) return mcc$orb().getIcon();
        int[] steps = {2477, 1237, 617, 307, 149, 73, 37, 17, 7, 3};
        for (int i = 0; i < steps.length; i++) if (mcc$localValue >= steps[i]) return steps.length - i;
        return 0;
    }

    public static int getXPSplit(int expValue) {
        return ExperienceOrb.getExperienceValue(expValue);
    }

    @Override
    public boolean canBeAttackedWithItem() {
        return false;
    }

    @Override
    protected boolean canTriggerWalking() {
        return false;
    }

    /** An orb is only pushed by water: no splash, no end to its fall, no fire put out, and a boat makes no difference. */
    @Override
    public boolean handleWaterMovement() {
        return mcc$entity != null && (mcc$entity.updateFluidHeightAndDoFluidPushing(net.minecraft.tags.FluidTags.WATER, 0.014D)
                || mcc$get$world(this).handleMaterialAcceleration(getEntityBoundingBox(), legacyconnector.v1_12_2.net.minecraft.block.material.Material.WATER, this));
    }

    @Override
    protected void dealFireDamage(int amount) {
        attackEntityFrom(legacyconnector.v1_12_2.net.minecraft.util.DamageSource.IN_FIRE, amount);
    }

    /** A mod's orb takes five points of damage; the modern orb looks after its own. */
    @Override
    public boolean attackEntityFrom(legacyconnector.v1_12_2.net.minecraft.util.DamageSource source, float amount) {
        if (mcc$orb() != null) return super.attackEntityFrom(source, amount);
        if (mcc$get$world(this).isRemote || mcc$get$isDead(this) || isEntityInvulnerable(source)) return false;
        markVelocityChanged();
        xpOrbHealth = (int) (xpOrbHealth - amount);
        if (xpOrbHealth <= 0) setDead();
        return false;
    }

    /** The player a mod's orb flies to, and the {@link #xpColor} at which it last looked for one. */
    private EntityPlayer mcc$closestPlayer;
    private int mcc$xpTargetColor;

    /** 1.12's orb, for a mod's own orb class: it falls, floats on lava, flies to a player within 8 blocks and is gone after 6000 ticks. */
    @Override
    public void onUpdate() {
        super.onUpdate();
        if (mcc$entity == null || mcc$orb() != null) return; // the modern orb ticks itself
        World world = mcc$get$world(this);
        if (mcc$localDelay > 0) --mcc$localDelay;
        if (!hasNoGravity()) mcc$set$motionY(this, mcc$get$motionY(this) - 0.029999999329447746D);
        if (world.getBlockState(new BlockPos(this)).getMaterial() == Material.LAVA) {
            mcc$set$motionY(this, 0.20000000298023224D);
            mcc$set$motionX(this, (rand.nextFloat() - rand.nextFloat()) * 0.2F);
            mcc$set$motionZ(this, (rand.nextFloat() - rand.nextFloat()) * 0.2F);
            playSound(SoundEvents.ENTITY_GENERIC_BURN, 0.4F, 2.0F + rand.nextFloat() * 0.4F);
        }
        var box = getEntityBoundingBox();
        pushOutOfBlocks(mcc$get$posX(this), (box.minY + box.maxY) / 2.0D, mcc$get$posZ(this));
        if (mcc$xpTargetColor < mcc$local_xpColor - 20 + getEntityId() % 100) {
            if (mcc$closestPlayer == null || mcc$closestPlayer.getDistanceSq(this) > 64.0D) mcc$closestPlayer = world.getClosestPlayerToEntity(this, 8.0D);
            mcc$xpTargetColor = mcc$local_xpColor;
        }
        if (mcc$closestPlayer != null && mcc$closestPlayer.isSpectator()) mcc$closestPlayer = null;
        if (mcc$closestPlayer != null) {
            double dx = (mcc$get$posX(mcc$closestPlayer) - mcc$get$posX(this)) / 8.0D;
            double dy = (mcc$get$posY(mcc$closestPlayer) + (double) mcc$closestPlayer.getEyeHeight() / 2.0D - mcc$get$posY(this)) / 8.0D;
            double dz = (mcc$get$posZ(mcc$closestPlayer) - mcc$get$posZ(this)) / 8.0D;
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double pull = 1.0D - distance;
            if (pull > 0.0D && distance > 0.0D) {
                pull *= pull;
                mcc$set$motionX(this, mcc$get$motionX(this) + dx / distance * pull * 0.1D);
                mcc$set$motionY(this, mcc$get$motionY(this) + dy / distance * pull * 0.1D);
                mcc$set$motionZ(this, mcc$get$motionZ(this) + dz / distance * pull * 0.1D);
            }
        }
        move(MoverType.SELF, mcc$get$motionX(this), mcc$get$motionY(this), mcc$get$motionZ(this));
        float friction = 0.98F;
        boolean ground = mcc$get$onGround(this);
        if (ground) {
            BlockPos below = new BlockPos(MathHelper.floor(mcc$get$posX(this)), MathHelper.floor(getEntityBoundingBox().minY) - 1, MathHelper.floor(mcc$get$posZ(this)));
            IBlockState state = world.getBlockState(below);
            friction = state.getBlock().getSlipperiness(state, world, below, this) * 0.98F;
        }
        mcc$set$motionX(this, mcc$get$motionX(this) * friction);
        mcc$set$motionY(this, mcc$get$motionY(this) * 0.9800000190734863D);
        mcc$set$motionZ(this, mcc$get$motionZ(this) * friction);
        if (ground) mcc$set$motionY(this, mcc$get$motionY(this) * -0.8999999761581421D);
        ++mcc$local_xpColor;
        if (++mcc$localAge >= 6000) setDead();
    }

    /** A touching player takes the orb: the modern orb's own for a view (its delay, Mending and the event included), 1.12's for a mod's orb. */
    @Override
    public void onCollideWithPlayer(EntityPlayer player) {
        var orb = mcc$orb();
        if (orb != null) {
            if (player != null && player.mcc$player() != null) orb.playerTouch(player.mcc$player());
            return;
        }
        if (mcc$get$world(this).isRemote || mcc$get$delayBeforeCanPickup(this) != 0 || EntityPlayer.mcc$get$xpCooldown(player) != 0) return;
        if (MinecraftForge.EVENT_BUS.post(new PlayerPickupXpEvent(player, this))) return;
        EntityPlayer.mcc$set$xpCooldown(player, 2);
        player.onItemPickup(this, 1);
        ItemStack mending = EnchantmentHelper.getEnchantedItem(Enchantments.MENDING, player);
        if (!mending.isEmpty() && mending.isItemDamaged()) {
            mcc$set$xpValue(this, mcc$mend(mending, mcc$get$xpValue(this)));
        }
        if (mcc$get$xpValue(this) > 0) player.addExperience(mcc$get$xpValue(this));
        setDead();
    }

    /** Repairs with the experience and says what is left of it. */
    static int mcc$mend(ItemStack mending, int xp) {
        float ratio = mending.getItem().getXpRepairRatio(mending);
        int repaired = Math.min(roundAverage(xp * ratio), mending.getItemDamage());
        mending.setItemDamage(mending.getItemDamage() - repaired);
        return xp - roundAverage(repaired / ratio);
    }

    /** Rounds down, or up as often as the fraction says. */
    private static int roundAverage(float value) {
        double whole = Math.floor(value);
        return (int) whole + (Math.random() < value - whole ? 1 : 0);
    }

    /** Half of full block light more than where it is. */
    @Override
    public int getBrightnessForRender() {
        int light = super.getBrightnessForRender();
        return Math.min((light & 255) + 120, 240) | (light >> 16 & 255) << 16;
    }

    private static final org.kylebeep.legacyconnector.v1_12_2.entity.ModernField1122 MCC$AGE = new org.kylebeep.legacyconnector.v1_12_2.entity.ModernField1122(ExperienceOrb.class, "age");
    private int xpOrbHealth = 5;
    private int mcc$localAge;

    @Override
    public void writeEntityToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        if (mcc$orb() != null && mcc$ownTag(tag)) return;
        if (mcc$orb() != null) mcc$writeKept(tag, "Health");
        else tag.setShort("Health", (short) xpOrbHealth);
        tag.setShort("Age", (short) mcc$get$xpOrbAge(this));
        tag.setShort("Value", (short) mcc$get$xpValue(this));
    }

    @Override
    public void readEntityFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        if (mcc$orb() != null && mcc$ownTag(tag)) return;
        xpOrbHealth = tag.getShort("Health");
        if (mcc$orb() != null) mcc$readKept(tag, "Health");
        mcc$set$xpOrbAge(this, tag.getShort("Age"));
        mcc$set$xpValue(this, tag.getShort("Value"));
    }
}
