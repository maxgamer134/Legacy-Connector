package legacyconnector.v1_7_10.net.minecraft.entity.item;

import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.PlayerCapabilities;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.entity.vehicle.Boat;

/**
 * 1.7.10 boat. The plain one a mod makes is the game's boat of today, as with carts; a view of any such boat reads and writes the boat's own hurt time,
 * hurt direction and damage. A mod's subclass keeps 1.7.10's watcher slots (17 time since hit, 18 forward direction, 19 damage taken); one that inherits
 * them is boarded, hit, broken and steered by 1.7.10's rules; the private fields keep their old names, which mods read by reflection.
 */
public class EntityBoat extends Entity {
    /** 1.7.10's boat heads 90 degrees to the right of its yaw ({@code ItemBoat} and the boat's own turning), today's along it. */
    private static final float MCC$BOW = -90.0F;

    private boolean isBoatEmpty = true;
    private double speedMultiplier = 0.07D;
    private int boatPosRotationIncrements;
    private double boatX;
    private double boatY;
    private double boatZ;
    private double boatYaw;
    private double boatPitch;
    private double velocityX;
    private double velocityY;
    private double velocityZ;

    public EntityBoat(World world) {
        super(world);
        mcc$set$preventEntitySpawning(this, true);
        mcc$kindSize(1.5F, 0.6F);
        yOffset = 0.3F;
        mcc$posYShift = yOffset;
        if (mcc$standsForGames()) mcc$yawShift = MCC$BOW;
    }

    public EntityBoat(World world, double x, double y, double z) {
        this(world);
        setPosition(x, y + yOffset, z);
        mcc$set$motionX(this, 0.0D);
        mcc$set$motionY(this, 0.0D);
        mcc$set$motionZ(this, 0.0D);
        mcc$set$prevPosX(this, x);
        mcc$set$prevPosY(this, y);
        mcc$set$prevPosZ(this, z);
    }

    /** View of a modern boat (mods test and cast vanilla boats against this class). */
    public EntityBoat(Boat modern) {
        super(modern);
        yOffset = 0.3F;
        mcc$posYShift = yOffset;
        mcc$yawShift = MCC$BOW;
    }

    @Override
    protected void readEntityFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        if (mcc$keepsOwn(tag) && !tag.hasKey("Type")) mcc$readOldPlace(); // today's save names the wood
    }

    /** One made without a world has the old bow too, when a boat of the game is drawn for it. */
    @Override
    public float mcc$gamesYaw(float old) {
        return mcc$entity == null ? old - MCC$BOW : super.mcc$gamesYaw(old);
    }

    /** A mod's boat keeps its legacy posY {@code yOffset} above its bottom, as 1.7.10 did. */
    @Override
    public double mcc$yShift() {
        return mcc$hosted() ? yOffset : super.mcc$yShift();
    }

    private Boat mcc$boat() {
        return mcc$entity instanceof Boat b && !mcc$hosted() ? b : null;
    }

    @Override
    protected boolean canTriggerWalking() {
        return false;
    }

    @Override
    protected void entityInit() {
        dataWatcher.addObject(17, Integer.valueOf(0));
        dataWatcher.addObject(18, Integer.valueOf(1));
        dataWatcher.addObject(19, Float.valueOf(0.0F));
    }

    public void setDamageTaken(float damage) {
        var boat = mcc$boat();
        if (boat != null) boat.setDamage(damage);
        else dataWatcher.updateObject(19, Float.valueOf(damage));
    }

    public float getDamageTaken() {
        var boat = mcc$boat();
        return boat != null ? boat.getDamage() : dataWatcher.getWatchableObjectFloat(19);
    }

    /** Ticks the hurt wobble still lasts (the modern hurt time). */
    public void setTimeSinceHit(int ticks) {
        var boat = mcc$boat();
        if (boat != null) boat.setHurtTime(ticks);
        else dataWatcher.updateObject(17, Integer.valueOf(ticks));
    }

    public int getTimeSinceHit() {
        var boat = mcc$boat();
        return boat != null ? boat.getHurtTime() : dataWatcher.getWatchableObjectInt(17);
    }

    /** Side the wobble swings to, 1 or -1 (the modern hurt direction). */
    public void setForwardDirection(int direction) {
        var boat = mcc$boat();
        if (boat != null) boat.setHurtDir(direction);
        else dataWatcher.updateObject(18, Integer.valueOf(direction));
    }

    public int getForwardDirection() {
        var boat = mcc$boat();
        return boat != null ? boat.getHurtDir() : dataWatcher.getWatchableObjectInt(18);
    }

    @Override
    public boolean canBeCollidedWith() {
        return mcc$hosted() ? !mcc$get$isDead(this) : super.canBeCollidedWith();
    }

    @Override
    public boolean canBePushed() {
        return mcc$hosted() || super.canBePushed();
    }

    @Override
    public AxisAlignedBB getCollisionBox(Entity other) {
        return mcc$hosted() ? other == null ? null : mcc$get$boundingBox(other) : super.getCollisionBox(other);
    }

    @Override
    public AxisAlignedBB getBoundingBox() {
        return mcc$hosted() ? mcc$get$boundingBox(this) : super.getBoundingBox();
    }

    @Override
    public double getMountedYOffset() {
        return -0.30000001192092896D;
    }

    @Override
    public void updateRiderPosition() {
        if (!mcc$hosted()) {
            super.updateRiderPosition();
            return;
        }
        Entity rider = mcc$get$riddenByEntity(this);
        if (rider == null || rider.mcc$entity == null) return;
        double yaw = mcc$get$rotationYaw(this) * Math.PI / 180.0D;
        rider.setPosition(mcc$get$posX(this) + Math.cos(yaw) * 0.4D, mcc$get$posY(this) + getMountedYOffset() + rider.getYOffset(), mcc$get$posZ(this) + Math.sin(yaw) * 0.4D);
    }

    /** Boards the boat; one that another player sits in stays theirs. */
    @Override
    public boolean interactFirst(EntityPlayer player) {
        if (!mcc$hosted()) return super.interactFirst(player);
        Entity rider = mcc$get$riddenByEntity(this);
        if (rider instanceof EntityPlayer && rider != player) return true;
        if (!mcc$entity.level().isClientSide) player.mountEntity(this);
        return true;
    }

    /** A hit rocks the boat and adds ten times the damage; past 40 (at once for a creative player, without the item) it breaks into its item. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (!mcc$hosted()) return super.attackEntityFrom(source, amount);
        if (isEntityInvulnerable()) return false;
        if (mcc$entity.level().isClientSide || mcc$get$isDead(this)) return true;
        setForwardDirection(-getForwardDirection());
        setTimeSinceHit(10);
        setDamageTaken(getDamageTaken() + amount * 10.0F);
        setBeenAttacked();
        boolean creative = source != null && source.getEntity() instanceof EntityPlayer p && PlayerCapabilities.mcc$get$isCreativeMode(p.capabilities);
        if (creative || getDamageTaken() > 40.0F) {
            Entity rider = mcc$get$riddenByEntity(this);
            if (rider != null) rider.mountEntity(null);
            if (!creative) dropItemWithOffset(Items.boat, 1, 0.0F);
            setDead();
        }
        return true;
    }

    /** Client: a position from the server, approached over some ticks; the boat the player steers only takes it when it has drifted away. */
    @Override
    public void setPositionAndRotation2(double x, double y, double z, float yaw, float pitch, int increments) {
        if (!mcc$hosted()) {
            super.setPositionAndRotation2(x, y, z, yaw, pitch, increments);
            return;
        }
        if (isBoatEmpty) {
            boatPosRotationIncrements = increments + 5;
        } else {
            double dx = x - mcc$get$posX(this), dy = y - mcc$get$posY(this), dz = z - mcc$get$posZ(this);
            if (dx * dx + dy * dy + dz * dz <= 1.0D) return;
            boatPosRotationIncrements = 3;
        }
        boatX = x;
        boatY = y;
        boatZ = z;
        boatYaw = yaw;
        boatPitch = pitch;
        // it drifts on with the speed the server last told
        mcc$set$motionX(this, velocityX);
        mcc$set$motionY(this, velocityY);
        mcc$set$motionZ(this, velocityZ);
    }

    /** The game told the boat when its own player got in or out; the subclass's {@code onUpdate} may read the field right after this. */
    @Override
    public void onEntityUpdate() {
        if (mcc$hosted() && mcc$entity.level().isClientSide) {
            setIsBoatEmpty(!(mcc$entity.getFirstPassenger() instanceof net.minecraft.world.entity.player.Player p && p.isLocalPlayer()));
        }
        super.onEntityUpdate();
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (!mcc$hosted()) return;
        if (getTimeSinceHit() > 0) setTimeSinceHit(getTimeSinceHit() - 1);
        if (getDamageTaken() > 0.0F) setDamageTaken(getDamageTaken() - 1.0F);
        mcc$set$prevPosX(this, mcc$get$posX(this));
        mcc$set$prevPosY(this, mcc$get$posY(this));
        mcc$set$prevPosZ(this, mcc$get$posZ(this));
        var world = mcc$get$worldObj(this);
        if (world.isRemote && isBoatEmpty) {
            mcc$follow();
            return;
        }
        double speedBefore = mcc$speed();
        if (speedBefore > 0.26249999999999996D) mcc$splash(speedBefore);
        double afloat = mcc$afloat();
        double motionY = mcc$get$motionY(this);
        if (afloat < 1.0D) motionY += 0.03999999910593033D * (afloat * 2.0D - 1.0D);
        else motionY = (motionY < 0.0D ? motionY / 2.0D : motionY) + 0.007000000216066837D;
        mcc$set$motionY(this, motionY);
        if (mcc$get$riddenByEntity(this) instanceof EntityLivingBase rider) {
            double yaw = (mcc$get$rotationYaw(rider) - EntityLivingBase.mcc$get$moveStrafing(rider) * 90.0F) * Math.PI / 180.0D;
            double push = speedMultiplier * EntityLivingBase.mcc$get$moveForward(rider) * 0.05000000074505806D;
            mcc$set$motionX(this, mcc$get$motionX(this) - Math.sin(yaw) * push);
            mcc$set$motionZ(this, mcc$get$motionZ(this) + Math.cos(yaw) * push);
        }
        double speed = mcc$speed();
        if (speed > 0.35D) {
            mcc$scaleMotion(0.35D / speed, 1.0D);
            speed = 0.35D;
        }
        if (speed > speedBefore && speedMultiplier < 0.35D) speedMultiplier = Math.min(0.35D, speedMultiplier + (0.35D - speedMultiplier) / 35.0D);
        else speedMultiplier = Math.max(0.07D, speedMultiplier - (speedMultiplier - 0.07D) / 35.0D);
        if (!world.isRemote) mcc$clearWay(world);
        if (mcc$get$onGround(this)) mcc$scaleMotion(0.5D, 0.5D);
        moveEntity(mcc$get$motionX(this), mcc$get$motionY(this), mcc$get$motionZ(this));
        if (mcc$get$isCollidedHorizontally(this) && speedBefore > 0.2D) {
            if (!world.isRemote && !mcc$get$isDead(this)) mcc$breakApart();
        } else {
            mcc$scaleMotion(0.9900000095367432D, 0.949999988079071D);
        }
        mcc$turn();
        if (!world.isRemote) {
            Entity rider = mcc$get$riddenByEntity(this);
            for (Object o : world.getEntitiesWithinAABBExcludingEntity(this, mcc$get$boundingBox(this).expand(0.20000000298023224D, 0.0D, 0.20000000298023224D))) {
                if (o != rider && o instanceof EntityBoat other && other.canBePushed()) other.applyEntityCollision(this);
            }
        }
    }

    /** Client: a boat somebody else steers (or nobody) approaches the server's position, or drifts on until the next one. */
    private void mcc$follow() {
        if (boatPosRotationIncrements > 0) {
            int n = boatPosRotationIncrements--;
            double x = mcc$get$posX(this), y = mcc$get$posY(this), z = mcc$get$posZ(this);
            float yaw = mcc$get$rotationYaw(this), pitch = mcc$get$rotationPitch(this);
            yaw += (float) (MathHelper.wrapAngleTo180_double(boatYaw - yaw) / n);
            pitch += (float) ((boatPitch - pitch) / n);
            setPosition(x + (boatX - x) / n, y + (boatY - y) / n, z + (boatZ - z) / n);
            setRotation(yaw, pitch);
            return;
        }
        setPosition(mcc$get$posX(this) + mcc$get$motionX(this), mcc$get$posY(this) + mcc$get$motionY(this), mcc$get$posZ(this) + mcc$get$motionZ(this));
        if (mcc$get$onGround(this)) mcc$scaleMotion(0.5D, 0.5D);
        mcc$scaleMotion(0.9900000095367432D, 0.949999988079071D);
    }

    /** The part of the hull that is in water, in fifths. */
    private double mcc$afloat() {
        var hull = mcc$entity.getBoundingBox();
        double height = hull.maxY - hull.minY, out = 0.0D;
        for (int i = 0; i < 5; i++) {
            var layer = AxisAlignedBB.getBoundingBox(hull.minX, hull.minY + height * i / 5 - 0.125D, hull.minZ, hull.maxX, hull.minY + height * (i + 1) / 5 - 0.125D, hull.maxZ);
            if (mcc$get$worldObj(this).isAABBInMaterial(layer, Material.water)) out += 0.2D;
        }
        return out > 0.99D ? 1.0D : out;
    }

    private double mcc$speed() {
        double x = mcc$get$motionX(this), z = mcc$get$motionZ(this);
        return Math.sqrt(x * x + z * z);
    }

    private void mcc$scaleMotion(double horizontal, double vertical) {
        mcc$set$motionX(this, mcc$get$motionX(this) * horizontal);
        mcc$set$motionY(this, mcc$get$motionY(this) * vertical);
        mcc$set$motionZ(this, mcc$get$motionZ(this) * horizontal);
    }

    private void mcc$splash(double speed) {
        double yaw = mcc$get$rotationYaw(this) * Math.PI / 180.0D, cos = Math.cos(yaw), sin = Math.sin(yaw);
        for (int i = 0; i < 1.0D + speed * 60.0D; i++) {
            double along = rand.nextFloat() * 2.0F - 1.0F, side = (rand.nextInt(2) * 2 - 1) * 0.7D;
            boolean bow = rand.nextBoolean();
            double x = mcc$get$posX(this) - (bow ? cos * along * 0.8D - sin * side : -cos - sin * along * 0.7D);
            double z = mcc$get$posZ(this) - (bow ? sin * along * 0.8D + cos * side : -sin + cos * along * 0.7D);
            mcc$get$worldObj(this).spawnParticle("splash", x, mcc$get$posY(this) - 0.125D, z, mcc$get$motionX(this), mcc$get$motionY(this), mcc$get$motionZ(this));
        }
    }

    /** Snow layers and lily pads in the way are run over. */
    private void mcc$clearWay(World world) {
        for (int corner = 0; corner < 4; corner++) {
            int x = MathHelper.floor_double(mcc$get$posX(this) + (corner % 2 - 0.5D) * 0.8D);
            int z = MathHelper.floor_double(mcc$get$posZ(this) + (corner / 2 - 0.5D) * 0.8D);
            for (int up = 0; up < 2; up++) {
                int y = MathHelper.floor_double(mcc$get$posY(this)) + up;
                var block = world.getBlock(x, y, z);
                if (block == Blocks.snow_layer) world.setBlockToAir(x, y, z);
                else if (block == Blocks.waterlily) world.breakBlock(x, y, z, true);
                else continue;
                mcc$set$isCollidedHorizontally(this, false);
            }
        }
    }

    /** A boat that ran into something at speed: three planks and two sticks. */
    private void mcc$breakApart() {
        setDead();
        for (int i = 0; i < 3; i++) dropItemWithOffset(Item.getItemFromBlock(Blocks.planks), 1, 0.0F);
        for (int i = 0; i < 2; i++) dropItemWithOffset(Items.stick, 1, 0.0F);
    }

    /** The bow follows the way the boat went, at most 20 degrees a tick. */
    private void mcc$turn() {
        float yaw = mcc$get$rotationYaw(this);
        double wanted = yaw, dx = mcc$get$prevPosX(this) - mcc$get$posX(this), dz = mcc$get$prevPosZ(this) - mcc$get$posZ(this);
        if (dx * dx + dz * dz > 0.001D) wanted = (float) (Math.atan2(dz, dx) * 180.0D / Math.PI);
        double turn = Math.max(-20.0D, Math.min(20.0D, MathHelper.wrapAngleTo180_double(wanted - yaw)));
        setRotation((float) (yaw + turn), 0.0F);
    }

    /** Client: whether nobody rides the boat (it then drifts instead of following the server closely). */
    public void setIsBoatEmpty(boolean empty) {
        this.isBoatEmpty = empty;
    }

    @Override
    public boolean mcc$answers(String method) {
        return method.equals("updateFallState") || method.equals("setVelocity") || super.mcc$answers(method);
    }

    /** Client: the speed the server tells, kept for the next position it tells. */
    @Override
    public void setVelocity(double x, double y, double z) {
        velocityX = x;
        velocityY = y;
        velocityZ = z;
        super.setVelocity(x, y, z);
    }

    @Override
    public void performHurtAnimation() {
        setForwardDirection(-getForwardDirection());
        setTimeSinceHit(10);
        setDamageTaken(getDamageTaken() * 11.0F);
    }

    @Override
    public float getShadowSize() {
        return mcc$hosted() ? 0.0F : super.getShadowSize();
    }

    /** A boat that lands after more than three blocks breaks into planks and sticks; above water it does not count as falling. */
    @Override
    protected void updateFallState(double y, boolean onGround) {
        if (!mcc$hosted()) {
            super.updateFallState(y, onGround);
            return;
        }
        World world = mcc$world();
        float fallen = mcc$get$fallDistance(this);
        if (onGround) {
            if (fallen <= 3.0F) return;
            fall(fallen);
            if (!world.isRemote && !mcc$get$isDead(this)) {
                setDead();
                for (int i = 0; i < 3; i++) dropItemWithOffset(legacyconnector.v1_7_10.net.minecraft.item.Item.getItemFromBlock(legacyconnector.v1_7_10.net.minecraft.init.Blocks.planks), 1, 0.0F);
                for (int i = 0; i < 2; i++) dropItemWithOffset(legacyconnector.v1_7_10.net.minecraft.init.Items.stick, 1, 0.0F);
            }
            mcc$set$fallDistance(this, 0.0F);
        } else if (y < 0.0D && world.getBlock(legacyconnector.v1_7_10.net.minecraft.util.MathHelper.floor_double(mcc$get$posX(this)),
                legacyconnector.v1_7_10.net.minecraft.util.MathHelper.floor_double(mcc$get$posY(this)) - 1,
                legacyconnector.v1_7_10.net.minecraft.util.MathHelper.floor_double(mcc$get$posZ(this))).getMaterial() != legacyconnector.v1_7_10.net.minecraft.block.material.Material.water) {
            mcc$set$fallDistance(this, (float) (fallen - y));
        }
    }
}
