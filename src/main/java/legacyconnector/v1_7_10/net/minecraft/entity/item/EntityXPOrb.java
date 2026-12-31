package legacyconnector.v1_7_10.net.minecraft.entity.item;

import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.entity.ExperienceOrb;

/**
 * An experience orb: a view of the modern one. A mod's subclass with its own tick (a thrown orb that builds a portal) is a legacy
 * entity instead, which runs that tick with 1.7.10's orb movement as its {@code super.onUpdate()} (see {@code VanillaEntities}).
 */
public class EntityXPOrb extends Entity {
    /** Phantom: ticks lived (the modern orb's own for a view, so a mod can keep an orb from expiring). */
    @Deprecated
    public int xpOrbAge;
    private int mcc$ownAge;
    /** Phantom: ticks lived, which the renderer pulses the colour with. */
    @Deprecated
    public int xpColor;
    private int mcc$local_xpColor;

    public static int mcc$get$xpColor(EntityXPOrb e) {
        return e.mcc$standsForGames() ? e.mcc$entity.tickCount : e.mcc$local_xpColor;
    }

    public static void mcc$set$xpColor(EntityXPOrb e, int v) {
        e.mcc$local_xpColor = v;
    }

    /** Ticks before a player can pick the orb up. */
    public int field_70532_c;
    /** The worth of a hosted orb (a view keeps it in the modern orb). */
    private int mcc$ownValue;

    public EntityXPOrb(World world, double x, double y, double z, int value) {
        super(world);
        if (mcc$hosted()) mcc$kindSize(0.5F, 0.5F);
        setPosition(x, y, z);
        mcc$set$motionX(this, (float) (Math.random() * 0.2D - 0.1D) * 2.0F);
        mcc$set$motionY(this, (float) (Math.random() * 0.2D) * 2.0F);
        mcc$set$motionZ(this, (float) (Math.random() * 0.2D - 0.1D) * 2.0F);
        mcc$set$xpValue(this, value);
    }

    public EntityXPOrb(ExperienceOrb modern) {
        super(modern);
    }

    /** An orb worth nothing yet (mods' orb subclasses and spawn packets construct it this way). */
    public EntityXPOrb(World world) {
        super(world);
        if (mcc$hosted()) mcc$kindSize(0.5F, 0.5F);
    }

    /** The player a hosted orb flies to, and the {@link #xpColor} at which it last looked for one. */
    private legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer mcc$closestPlayer;
    private int mcc$xpTargetColor;
    /** A hosted orb takes five points of damage. */
    private int xpOrbHealth = 5;

    @Override
    protected boolean canTriggerWalking() {
        return false;
    }

    /** An orb is only pushed by water. */
    @Override
    public boolean handleWaterMovement() {
        return mcc$entity != null && mcc$inWaterBlocks();
    }

    @Override
    public boolean canAttackWithItem() {
        return false;
    }

    @Override
    public void dealFireDamage(int amount) {
        attackEntityFrom(legacyconnector.v1_7_10.net.minecraft.util.DamageSource.inFire, amount);
    }

    @Override
    public boolean attackEntityFrom(legacyconnector.v1_7_10.net.minecraft.util.DamageSource source, float amount) {
        if (!mcc$hosted()) return super.attackEntityFrom(source, amount);
        if (isEntityInvulnerable()) return false;
        setBeenAttacked();
        xpOrbHealth = (int) (xpOrbHealth - amount);
        if (xpOrbHealth <= 0) setDead();
        return false;
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (!mcc$hosted()) return; // the modern orb ticks itself
        if (field_70532_c > 0) --field_70532_c;
        mcc$set$motionY(this, mcc$get$motionY(this) - 0.029999999329447746D);
        World world = mcc$world();
        if (world.getBlock(MathHelper.floor_double(mcc$get$posX(this)), MathHelper.floor_double(mcc$get$posY(this)), MathHelper.floor_double(mcc$get$posZ(this))).getMaterial()
                == legacyconnector.v1_7_10.net.minecraft.block.material.Material.lava) {
            mcc$set$motionY(this, 0.20000000298023224D);
            mcc$set$motionX(this, (rand.nextFloat() - rand.nextFloat()) * 0.2F);
            mcc$set$motionZ(this, (rand.nextFloat() - rand.nextFloat()) * 0.2F);
            playSound("random.fizz", 0.4F, 2.0F + rand.nextFloat() * 0.4F);
        }
        var box = mcc$entity.getBoundingBox();
        pushOutOfBlocks(mcc$get$posX(this), (box.minY + box.maxY) / 2.0D, mcc$get$posZ(this));
        if (mcc$xpTargetColor < mcc$local_xpColor - 20 + getEntityId() % 100) {
            if (mcc$closestPlayer == null || mcc$closestPlayer.getDistanceSqToEntity(this) > 64.0D) mcc$closestPlayer = world.getClosestPlayerToEntity(this, 8.0D);
            mcc$xpTargetColor = mcc$local_xpColor;
        }
        var player = mcc$closestPlayer;
        if (player != null) {
            double dx = (mcc$get$posX(player) - mcc$get$posX(this)) / 8.0D;
            double dy = (mcc$get$posY(player) + player.getEyeHeight() - mcc$get$posY(this)) / 8.0D;
            double dz = (mcc$get$posZ(player) - mcc$get$posZ(this)) / 8.0D;
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double pull = 1.0D - distance;
            if (pull > 0.0D && distance > 0.0D) {
                pull *= pull * 0.1D;
                mcc$set$motionX(this, mcc$get$motionX(this) + dx / distance * pull);
                mcc$set$motionY(this, mcc$get$motionY(this) + dy / distance * pull);
                mcc$set$motionZ(this, mcc$get$motionZ(this) + dz / distance * pull);
            }
        }
        moveEntity(mcc$get$motionX(this), mcc$get$motionY(this), mcc$get$motionZ(this));
        boolean ground = mcc$entity.onGround();
        float friction = 0.98F;
        if (ground) {
            friction = world.getBlock(MathHelper.floor_double(mcc$get$posX(this)), MathHelper.floor_double(mcc$entity.getBoundingBox().minY) - 1,
                    MathHelper.floor_double(mcc$get$posZ(this))).slipperiness * 0.98F;
        }
        mcc$set$motionX(this, mcc$get$motionX(this) * friction);
        mcc$set$motionY(this, mcc$get$motionY(this) * 0.9800000190734863D * (ground ? -0.8999999761581421D : 1.0D));
        mcc$set$motionZ(this, mcc$get$motionZ(this) * friction);
        ++mcc$local_xpColor;
        if (++mcc$ownAge >= 6000) setDead();
    }

    @Override
    public void onCollideWithPlayer(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        if (mcc$entity != null && !mcc$hosted()) {
            // one of the game's own orbs, given to the player by a mod (a magnet): the game's pickup, with its event
            if (player != null && !mcc$entity.isRemoved()) mcc$entity.playerTouch(player.mcc$player());
            return;
        }
        if (!mcc$hosted() || mcc$world().isRemote || field_70532_c != 0
                || legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.mcc$get$xpCooldown(player) != 0) return;
        if (legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerPickupXpEvent(player, this))) return;
        legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.mcc$set$xpCooldown(player, 2);
        mcc$world().playSoundAtEntity(player, "random.orb", 0.1F, 0.5F * ((rand.nextFloat() - rand.nextFloat()) * 0.7F + 1.8F));
        player.onItemPickup(this, 1);
        player.addExperience(mcc$ownValue);
        setDead();
    }

    @Override
    protected void readEntityFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        xpOrbHealth = tag.getShort("Health") & 255;
        mcc$ownAge = tag.getShort("Age");
        mcc$ownValue = tag.getShort("Value");
    }

    @Override
    protected void writeEntityToNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        tag.setShort("Health", (short) (byte) xpOrbHealth);
        tag.setShort("Age", (short) mcc$ownAge);
        tag.setShort("Value", (short) mcc$ownValue);
    }

    /** Phantom field: the experience the orb is worth (machines drain it into tanks by writing it down). */
    @Deprecated
    public int xpValue;

    private static final java.lang.reflect.Field VALUE = find("value");
    private static final java.lang.reflect.Field AGE = find("age");

    private static java.lang.reflect.Field find(String name) {
        try {
            return net.neoforged.fml.util.ObfuscationReflectionHelper.findField(ExperienceOrb.class, name);
        } catch (RuntimeException e) {
            return null;
        }
    }

    public static int mcc$get$xpOrbAge(EntityXPOrb e) {
        if (e.mcc$entity instanceof ExperienceOrb o && AGE != null) {
            try {
                return AGE.getInt(o);
            } catch (IllegalAccessException ex) {
                // the own count below
            }
        }
        return e.mcc$ownAge;
    }

    public static void mcc$set$xpOrbAge(EntityXPOrb e, int v) {
        e.mcc$ownAge = v;
        if (!(e.mcc$entity instanceof ExperienceOrb o) || AGE == null) return;
        try {
            AGE.setInt(o, v);
        } catch (IllegalAccessException ex) {
            // age stays
        }
    }

    public static int mcc$get$xpValue(EntityXPOrb e) {
        return e.mcc$entity instanceof ExperienceOrb o ? o.getValue() : e.mcc$ownValue;
    }

    public static void mcc$set$xpValue(EntityXPOrb e, int v) {
        e.mcc$ownValue = v;
        if (!(e.mcc$entity instanceof ExperienceOrb o) || VALUE == null) return;
        try {
            VALUE.setInt(o, v);
        } catch (IllegalAccessException ex) {
            // value stays
        }
    }

    public int getXpValue() {
        return mcc$get$xpValue(this);
    }

    public int getTextureByXP() {
        if (mcc$entity instanceof ExperienceOrb o) return o.getIcon();
        int[] steps = {2477, 1237, 617, 307, 149, 73, 37, 17, 7, 3};
        for (int i = 0; i < steps.length; i++) if (mcc$ownValue >= steps[i]) return steps.length - i;
        return 0;
    }

    public static int getXPSplit(int value) {
        return ExperienceOrb.getExperienceValue(value);
    }

    /** Half of full block light more than where it is. */
    @Override
    public int getBrightnessForRender(float partial) {
        int light = super.getBrightnessForRender(partial);
        return Math.min((light & 255) + 120, 240) | (light >> 16 & 255) << 16;
    }
}
