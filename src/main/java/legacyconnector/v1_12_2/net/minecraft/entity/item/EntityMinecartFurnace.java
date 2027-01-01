package legacyconnector.v1_12_2.net.minecraft.entity.item;

import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2 furnace minecart (pushes itself while it has fuel). */
public class EntityMinecartFurnace extends EntityMinecart {
    public EntityMinecartFurnace(World world) {
        super(world);
    }

    public EntityMinecartFurnace(World world, double x, double y, double z) {
        super(world, x, y, z);
    }

    protected EntityMinecartFurnace(net.minecraft.world.entity.Entity modern) {
        super(modern);
    }

    private static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Boolean> POWERED =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityMinecartFurnace.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BOOLEAN, net.minecraft.world.entity.vehicle.MinecartFurnace.class, "DATA_ID_FUEL");

    @Override
    protected void entityInit() {
        super.entityInit();
        getDataManager().register(POWERED, false);
    }

    /** Whether the furnace burns (it shows lit then). */
    protected boolean isMinecartPowered() {
        return getDataManager().get(POWERED);
    }

    protected void setMinecartPowered(boolean powered) {
        getDataManager().set(POWERED, powered);
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState getDefaultDisplayTile() {
        return (isMinecartPowered() ? legacyconnector.v1_12_2.net.minecraft.init.Blocks.LIT_FURNACE : legacyconnector.v1_12_2.net.minecraft.init.Blocks.FURNACE).getDefaultState()
                .withProperty(legacyconnector.v1_12_2.net.minecraft.block.BlockFurnace.FACING, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.NORTH);
    }

    @Override
    public Type getType() {
        return Type.FURNACE;
    }

    /** Phantom: where the furnace pushes the cart. */
    @Deprecated
    public double pushX;
    @Deprecated
    public double pushZ;
    private double mcc$local_pushX;
    private double mcc$local_pushZ;
    private int fuel;

    public static double mcc$get$pushX(EntityMinecartFurnace e) {
        return e.mcc$cart() instanceof net.minecraft.world.entity.vehicle.MinecartFurnace f ? f.xPush : e.mcc$local_pushX;
    }

    public static void mcc$set$pushX(EntityMinecartFurnace e, double v) {
        if (e.mcc$cart() instanceof net.minecraft.world.entity.vehicle.MinecartFurnace f) f.xPush = v;
        else e.mcc$local_pushX = v;
    }

    public static double mcc$get$pushZ(EntityMinecartFurnace e) {
        return e.mcc$cart() instanceof net.minecraft.world.entity.vehicle.MinecartFurnace f ? f.zPush : e.mcc$local_pushZ;
    }

    public static void mcc$set$pushZ(EntityMinecartFurnace e, double v) {
        if (e.mcc$cart() instanceof net.minecraft.world.entity.vehicle.MinecartFurnace f) f.zPush = v;
        else e.mcc$local_pushZ = v;
    }

    @Override
    protected void writeEntityToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$cart() != null && mcc$ownTag(tag)) return;
        tag.setDouble("PushX", mcc$get$pushX(this));
        tag.setDouble("PushZ", mcc$get$pushZ(this));
        if (mcc$cart() != null) mcc$writeKept(tag, "Fuel");
        else tag.setShort("Fuel", (short) fuel);
    }

    @Override
    protected void readEntityFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$cart() != null && mcc$ownTag(tag)) return;
        mcc$set$pushX(this, tag.getDouble("PushX"));
        mcc$set$pushZ(this, tag.getDouble("PushZ"));
        fuel = tag.getShort("Fuel");
        if (mcc$cart() != null) mcc$readKept(tag, "Fuel");
    }

    // ------------------------------------------------------------------ a mod's furnace cart: 1.12.2's own drive

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (mcc$cart() != null) return;
        if (fuel > 0) --fuel;
        if (fuel <= 0) {
            mcc$set$pushX(this, 0.0D);
            mcc$set$pushZ(this, 0.0D);
        }
        setMinecartPowered(fuel > 0);
        if (isMinecartPowered() && rand.nextInt(4) == 0) {
            mcc$get$world(this).spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.SMOKE_LARGE, mcc$get$posX(this),
                    mcc$get$posY(this) + 0.8D, mcc$get$posZ(this), 0.0D, 0.0D, 0.0D);
        }
    }

    @Override
    public double getMaximumSpeed() {
        return mcc$cart() != null ? super.getMaximumSpeed() : 0.2D;
    }

    @Override
    public void killMinecart(legacyconnector.v1_12_2.net.minecraft.util.DamageSource source) {
        super.killMinecart(source);
        if (mcc$cart() == null && (source == null || !source.isExplosion()) && mcc$get$world(this).getGameRules().getBoolean("doEntityDrops")) {
            entityDropItem(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Blocks.FURNACE, 1), 0.0F);
        }
    }

    /** The push turns with the rail, and ends when the cart rolls against it. */
    @Override
    protected void moveAlongTrack(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
        super.moveAlongTrack(pos, state);
        double x = mcc$get$pushX(this);
        double z = mcc$get$pushZ(this);
        double push = x * x + z * z;
        double mx = mcc$get$motionX(this);
        double mz = mcc$get$motionZ(this);
        if (push <= 1.0E-4D || mx * mx + mz * mz <= 0.001D) return;
        push = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sqrt(push);
        x /= push;
        z /= push;
        if (x * mx + z * mz < 0.0D) {
            x = 0.0D;
            z = 0.0D;
        } else {
            double speed = push / getMaximumSpeed();
            x *= speed;
            z *= speed;
        }
        mcc$set$pushX(this, x);
        mcc$set$pushZ(this, z);
    }

    @Override
    protected void applyDrag() {
        double x = mcc$get$pushX(this);
        double z = mcc$get$pushZ(this);
        double push = x * x + z * z;
        if (push > 1.0E-4D) {
            push = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sqrt(push);
            x /= push;
            z /= push;
            mcc$set$pushX(this, x);
            mcc$set$pushZ(this, z);
            mcc$set$motionX(this, mcc$get$motionX(this) * 0.800000011920929D + x);
            mcc$set$motionY(this, 0.0D);
            mcc$set$motionZ(this, mcc$get$motionZ(this) * 0.800000011920929D + z);
        } else {
            mcc$set$motionX(this, mcc$get$motionX(this) * 0.9800000190734863D);
            mcc$set$motionY(this, 0.0D);
            mcc$set$motionZ(this, mcc$get$motionZ(this) * 0.9800000190734863D);
        }
        super.applyDrag();
    }

    /** Coal burns for three minutes; every click pushes the cart away from the player. */
    @Override
    public boolean processInitialInteract(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        if (super.processInitialInteract(player, hand)) return true;
        if (mcc$cart() != null) return false;
        var stack = player.getHeldItem(hand);
        if (stack.getItem() == legacyconnector.v1_12_2.net.minecraft.init.Items.COAL && fuel + 3600 <= 32000) {
            if (!player.isCreative()) stack.shrink(1);
            fuel += 3600;
        }
        mcc$set$pushX(this, mcc$get$posX(this) - mcc$get$posX(player));
        mcc$set$pushZ(this, mcc$get$posZ(this) - mcc$get$posZ(player));
        return true;
    }
}
