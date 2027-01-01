package legacyconnector.v1_12_2.net.minecraft.entity.item;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper;

/**
 * 1.12.2 minecart base. A view reads and drives the modern cart (type, damage, Forge's powered/rideable flags, rail movement); a mod's
 * cart (hosted) keeps its damage and NBT and runs 1.12.2's (Forge-patched) rail physics: {@link #onUpdate}, {@link #moveAlongTrack},
 * {@link #moveMinecartOnRail}, {@link #applyDrag} and the cart collisions, with the mod's overrides of each.
 */
public abstract class EntityMinecart extends Entity implements legacyconnector.v1_12_2.net.minecraft.world.IWorldNameable {
    private static final class MH {
        static double clamp(double v, double lo, double hi) {
            return MathHelper.clamp(v, lo, hi);
        }
    }
    private static final org.kylebeep.legacyconnector.core.entity.GameData<Integer> MCC$SHOWN =
            new org.kylebeep.legacyconnector.core.entity.GameData<>(net.minecraft.world.entity.vehicle.AbstractMinecart.class, "DATA_ID_DISPLAY_BLOCK");
    // 1.12.2's synced data: a hosted cart's wobble, damage and shown block reach the clients through them (a game cart has the modern ones)
    private static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Integer> ROLLING_AMPLITUDE =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityMinecart.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.vehicle.VehicleEntity.class, "DATA_ID_HURT");
    private static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Integer> ROLLING_DIRECTION =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityMinecart.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.vehicle.VehicleEntity.class, "DATA_ID_HURTDIR");
    private static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Float> DAMAGE =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityMinecart.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.FLOAT, net.minecraft.world.entity.vehicle.VehicleEntity.class, "DATA_ID_DAMAGE");
    private static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Integer> DISPLAY_TILE =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.game(EntityMinecart.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.vehicle.AbstractMinecart.class,
                    (v, m) -> mcc$tile(MCC$SHOWN.get(m)),
                    (v, m, value) -> MCC$SHOWN.set(m, mcc$shown(value)));
    private static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Integer> DISPLAY_TILE_OFFSET =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityMinecart.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.vehicle.AbstractMinecart.class, "DATA_ID_DISPLAY_OFFSET");
    private static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Boolean> SHOW_BLOCK =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityMinecart.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BOOLEAN, net.minecraft.world.entity.vehicle.AbstractMinecart.class, "DATA_ID_CUSTOM_DISPLAY");

    /** The block shown, in 1.12.2's number of a state (Block.getStateId) and in the game's. */
    private static int mcc$tile(int modern) {
        var state = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(net.minecraft.world.level.block.Block.stateById(modern));
        return state == null ? 0 : legacyconnector.v1_12_2.net.minecraft.block.Block.getStateId(state);
    }

    private static int mcc$shown(int legacy) {
        var state = legacyconnector.v1_12_2.net.minecraft.block.Block.getStateById(legacy);
        return state == null ? 0 : net.minecraft.world.level.block.Block.getId(org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toModern(state));
    }

    public EntityMinecart(World world) {
        super(world);
        mcc$set$preventEntitySpawning(this, true);
        mcc$kindSize(0.98F, 0.7F);
    }

    public EntityMinecart(World world, double x, double y, double z) {
        this(world);
        setPosition(x, y, z);
        mcc$set$prevPosX(this, x);
        mcc$set$prevPosY(this, y);
        mcc$set$prevPosZ(this, z);
    }

    protected EntityMinecart(net.minecraft.world.entity.Entity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.vehicle.AbstractMinecart mcc$cart() {
        return !mcc$hosted() && mcc$entity instanceof net.minecraft.world.entity.vehicle.AbstractMinecart c ? c : null;
    }

    public abstract Type getType();

    @Override
    protected void entityInit() {
        var data = getDataManager();
        data.register(ROLLING_AMPLITUDE, 0);
        data.register(ROLLING_DIRECTION, 1);
        data.register(DAMAGE, 0.0F);
        data.register(DISPLAY_TILE, 0);
        data.register(DISPLAY_TILE_OFFSET, 6);
        data.register(SHOW_BLOCK, false);
    }

    @Override
    protected boolean canTriggerWalking() {
        return false;
    }

    @Override
    public boolean canBePushed() {
        return true;
    }

    @Override
    public boolean canBeCollidedWith() {
        return !mcc$get$isDead(this);
    }

    /** Forge posts a MinecartCollisionEvent for every entity that touches a cart, then the push (1.12.2's cart push for a mod's cart). */
    @Override
    public void applyEntityCollision(Entity other) {
        if (mcc$hosted()) {
            mcc$cartCollision(other);
            return;
        }
        if (other != null && !mcc$get$world(this).isRemote) {
            var bus = legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
            if (bus.mcc$hasListeners(legacyconnector.v1_12_2.net.minecraftforge.event.entity.minecart.MinecartCollisionEvent.class)) {
                try {
                    bus.post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.minecart.MinecartCollisionEvent(this, other));
                } catch (RuntimeException | LinkageError e) {
                    // a failing handler never breaks the collision
                }
            }
        }
        super.applyEntityCollision(other);
    }

    @Override
    public double getMountedYOffset() {
        return 0.0D;
    }

    public void setDamage(float damage) {
        var c = mcc$cart();
        if (c != null) c.setDamage(damage);
        else getDataManager().set(DAMAGE, damage);
    }

    public float getDamage() {
        var c = mcc$cart();
        return c != null ? c.getDamage() : getDataManager().get(DAMAGE);
    }

    public void setRollingAmplitude(int amplitude) {
        var c = mcc$cart();
        if (c != null) c.setHurtTime(amplitude);
        else getDataManager().set(ROLLING_AMPLITUDE, amplitude);
    }

    public int getRollingAmplitude() {
        var c = mcc$cart();
        return c != null ? c.getHurtTime() : getDataManager().get(ROLLING_AMPLITUDE);
    }

    /** The client's part of a hit: the cart rocks to the other side and its damage grows elevenfold. */
    @Override
    public void performHurtAnimation() {
        if (mcc$cart() != null) {
            super.performHurtAnimation();
            return;
        }
        setRollingDirection(-getRollingDirection());
        setRollingAmplitude(10);
        setDamage(getDamage() + getDamage() * 10.0F);
    }

    /** Pushable things stop the cart although they are not solid by themselves. */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB getCollisionBox(Entity other) {
        if (collisionHandler != null) return collisionHandler.getCollisionBox(this, other);
        return other.canBePushed() ? other.getEntityBoundingBox() : null;
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB getCollisionBoundingBox() {
        return collisionHandler != null ? collisionHandler.getBoundingBox(this) : null;
    }

    private static legacyconnector.v1_12_2.net.minecraftforge.common.IMinecartCollisionHandler collisionHandler;

    /** Forge: the mod's replacement for how carts collide, or null. */
    public static legacyconnector.v1_12_2.net.minecraftforge.common.IMinecartCollisionHandler getCollisionHandler() {
        return collisionHandler;
    }

    /** Forge: replaces how carts collide, the game's carts too. */
    public static void setCollisionHandler(legacyconnector.v1_12_2.net.minecraftforge.common.IMinecartCollisionHandler handler) {
        collisionHandler = handler;
        org.kylebeep.legacyconnector.v1_12_2.bridge.MinecartCollisionBridge1122.install(handler);
    }

    /**
     * A hit on a mod's cart: it rocks to the other side and takes ten times the damage; past 40 (at once for a creative player) the riders get
     * off and the cart breaks ({@link #killMinecart}), or just disappears for a creative player when it has no name. A game cart takes the hit itself.
     */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (!mcc$hosted() || mcc$cart() != null) return super.attackEntityFrom(source, amount);
        if (mcc$entity.level().isClientSide || mcc$get$isDead(this)) return true;
        if (isEntityInvulnerable(source)) return false;
        setRollingDirection(-getRollingDirection());
        setRollingAmplitude(10);
        markVelocityChanged();
        setDamage(getDamage() + amount * 10.0F);
        boolean creative = source != null && source.getTrueSource() instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer p && p.isCreative();
        if (!creative && getDamage() <= 40.0F) return true;
        removePassengers();
        if (creative && !hasCustomName()) setDead();
        else killMinecart(source);
        return true;
    }

    /** Breaks the cart and drops it (and its contents). */
    public void killMinecart(DamageSource source) {
        var c = mcc$cart();
        if (c != null && c.level() instanceof net.minecraft.server.level.ServerLevel) {
            var modernSource = source == null ? c.damageSources().generic() : source.mcc$modern(c.level());
            if (c instanceof net.minecraft.world.entity.vehicle.AbstractMinecartContainer container) container.destroy(modernSource);
            else c.destroy(c.getPickResult().getItem());
            return;
        }
        setDead();
        if (mcc$entity != null && mcc$entity.level().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOENTITYDROPS)) {
            var stack = new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.item.Item.getByNameOrId("minecraft:minecart"));
            if (hasCustomName()) stack.setStackDisplayName(getCustomNameTag());
            entityDropItem(stack, 0.0F);
        }
    }

    /** Forge: the item this cart drops and is picked as (a plain minecart for spawner carts and mods' own kinds). */
    public legacyconnector.v1_12_2.net.minecraft.item.ItemStack getCartItem() {
        var c = mcc$cart();
        if (c != null) return org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(c.getPickResult());
        String name = switch (getType()) {
            case CHEST -> "chest_minecart";
            case FURNACE -> "furnace_minecart";
            case TNT -> "tnt_minecart";
            case HOPPER -> "hopper_minecart";
            case COMMAND_BLOCK -> "command_block_minecart";
            default -> "minecart";
        };
        return new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.item.Item.getByNameOrId("minecraft:" + name));
    }

    /** Forge 1.12: a minecart is picked (middle click) as its cart item. */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.item.ItemStack getPickedResult(legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult target) {
        return mcc$cart() != null ? super.getPickedResult(target) : getCartItem();
    }

    /** Whether the cart shows a custom block (set once a mod gives it one). */
    public void setHasDisplayTile(boolean showBlock) {
        var c = mcc$cart();
        if (c != null) c.setCustomDisplay(showBlock);
        else getDataManager().set(SHOW_BLOCK, showBlock);
    }

    public boolean hasDisplayTile() {
        var c = mcc$cart();
        return c != null ? c.hasCustomDisplay() : getDataManager().get(SHOW_BLOCK);
    }

    private boolean mcc$canUseRail = true;
    private float mcc$maxSpeedOnRail = getMaxCartSpeedOnRail(); // as Forge: a cart starts with its own cap
    private float mcc$maxSpeedAirLateral = 0.4F;
    private float mcc$maxSpeedAirVertical = -1.0F;
    private double mcc$dragAir = 0.95D;
    /** 1.12: the cart faces backwards along its travel. */
    protected boolean isInReverse;

    /** The block the cart shows: the one a mod gave it, else the kind's own ({@link #getDefaultDisplayTile}); a game cart reads its own. */
    public legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState getDisplayTile() {
        var c = mcc$cart();
        if (c != null) {
            var s = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(c.getDisplayBlockState());
            if (s != null) return s;
        } else if (hasDisplayTile()) {
            var set = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(net.minecraft.world.level.block.Block.stateById(getDataManager().get(DISPLAY_TILE)));
            return set != null ? set : legacyconnector.v1_12_2.net.minecraft.init.Blocks.AIR.getDefaultState();
        }
        return getDefaultDisplayTile();
    }

    /** The block this kind of cart shows when no other was set: none. */
    public legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState getDefaultDisplayTile() {
        return legacyconnector.v1_12_2.net.minecraft.init.Blocks.AIR.getDefaultState();
    }

    public void setDisplayTile(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState displayTile) {
        var c = mcc$cart();
        if (c == null) {
            // as the game's own number of the state, which server and client agree on; 0 is air in both versions
            getDataManager().set(DISPLAY_TILE, net.minecraft.world.level.block.Block.getId(org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toModern(displayTile)));
        } else if (displayTile != null && !(c.hasCustomDisplay() && displayTile.equals(getDisplayTile()))) {
            var modern = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toModern(displayTile);
            if (modern != null) c.setDisplayBlockState(modern);
        }
        setHasDisplayTile(true);
    }

    /** How far (in sixteenths) the shown block sits above the cart's floor: the set one, else the kind's own. */
    public int getDisplayTileOffset() {
        var c = mcc$cart();
        if (!hasDisplayTile()) return getDefaultDisplayTileOffset();
        return c != null ? c.getDisplayOffset() : getDataManager().get(DISPLAY_TILE_OFFSET);
    }

    public void setDisplayTileOffset(int displayTileOffset) {
        var c = mcc$cart();
        if (c != null) c.setDisplayOffset(displayTileOffset);
        else getDataManager().set(DISPLAY_TILE_OFFSET, displayTileOffset);
        setHasDisplayTile(true);
    }

    public int getDefaultDisplayTileOffset() {
        return 6;
    }

    /** Forge: whether the cart follows rails (off: it moves like a free entity). */
    public boolean canUseRail() {
        return mcc$canUseRail;
    }

    public void setCanUseRail(boolean use) {
        mcc$canUseRail = use;
    }

    /** Forge: the highest speed cap on rails in blocks per tick (1.2; the rail's own top speed, 0.4 for vanilla rails, caps it further). */
    public float getMaxCartSpeedOnRail() {
        return 1.2F;
    }

    public void setCurrentCartSpeedCapOnRail(float value) {
        mcc$maxSpeedOnRail = Math.min(value, getMaxCartSpeedOnRail());
    }

    /** Forge: the speed cap in the cart's current medium (the game's own value for a game cart). */
    public double getMaximumSpeed() {
        var c = mcc$cart();
        return c != null ? (c.isInWater() ? 0.2D : 0.4D) : 0.4D;
    }

    /** Forge: the cart's drag (friction) for one tick on rails: less with a rider. */
    protected void applyDrag() {
        double drag = isBeingRidden() ? 0.997D : 0.96D;
        mcc$set$motionX(this, mcc$get$motionX(this) * drag);
        mcc$set$motionY(this, 0.0D);
        mcc$set$motionZ(this, mcc$get$motionZ(this) * drag);
    }

    // ------------------------------------------------------------------ ticking: 1.12.2's (Forge-patched) cart physics for a mod's cart

    /**
     * One tick of a mod's cart: the wobble and damage wear off, the base tick runs (portals, fire, fluids, the void), and on the server
     * the cart moves along the rail under it ({@link #moveAlongTrack}) or rolls off rails ({@link #moveDerailedMinecart}), turns to its
     * direction of travel, picks up mobs or bumps other carts and posts the MinecartUpdateEvent. A view of a game cart is ticked by the
     * modern cart itself.
     */
    @Override
    public void onUpdate() {
        if (!mcc$hosted() || mcc$cart() != null) {
            super.onUpdate();
            return;
        }
        if (getRollingAmplitude() > 0) setRollingAmplitude(getRollingAmplitude() - 1);
        if (getDamage() > 0.0F) setDamage(getDamage() - 1.0F);
        var host = mcc$host();
        if (host != null) host.mcc$superBaseTick();
        if (mcc$get$isDead(this)) return;
        World world = mcc$get$world(this);
        if (world == null || world.isRemote) return;
        mcc$set$prevPosX(this, mcc$get$posX(this));
        mcc$set$prevPosY(this, mcc$get$posY(this));
        mcc$set$prevPosZ(this, mcc$get$posZ(this));
        if (!hasNoGravity()) mcc$set$motionY(this, mcc$get$motionY(this) - 0.03999999910593033D);
        int x = MathHelper.floor(mcc$get$posX(this));
        int y = MathHelper.floor(mcc$get$posY(this));
        int z = MathHelper.floor(mcc$get$posZ(this));
        if (mcc$isRail(world, new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(x, y - 1, z))) --y;
        var pos = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(x, y, z);
        var state = world.getBlockState(pos);
        if (canUseRail() && mcc$isRail(world, pos)) {
            moveAlongTrack(pos, state);
            var modern = mcc$modernState(world, pos);
            if (modern != null && modern.getBlock() instanceof net.minecraft.world.level.block.PoweredRailBlock p && p.isActivatorRail()) {
                onActivatorRailPass(x, y, z, modern.getValue(net.minecraft.world.level.block.PoweredRailBlock.POWERED));
            }
        } else {
            moveDerailedMinecart();
        }
        doBlockCollisions();
        mcc$set$rotationPitch(this, 0.0F);
        double dx = mcc$get$prevPosX(this) - mcc$get$posX(this);
        double dz = mcc$get$prevPosZ(this) - mcc$get$posZ(this);
        float yaw = mcc$get$rotationYaw(this);
        if (dx * dx + dz * dz > 0.001D) {
            yaw = (float) (MathHelper.atan2(dz, dx) * 180.0D / Math.PI);
            if (isInReverse) yaw += 180.0F;
        }
        double turn = MathHelper.wrapDegrees((double) (yaw - mcc$get$prevRotationYaw(this)));
        if (turn < -170.0D || turn >= 170.0D) {
            yaw += 180.0F;
            isInReverse = !isInReverse;
        }
        setRotation(yaw, 0.0F);
        mcc$pushOthers(world);
        handleWaterMovement();
        try {
            legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                    new legacyconnector.v1_12_2.net.minecraftforge.event.entity.minecart.MinecartUpdateEvent(this, getCurrentRailPosition()));
        } catch (RuntimeException | LinkageError e) {
            // a failing handler never stops the cart
        }
    }

    /** Mobs the moving rideable cart rolls into get in; other carts touching it are pushed. */
    private void mcc$pushOthers(World world) {
        var box = getEntityBoundingBox();
        if (box == null) return;
        var reach = collisionHandler != null ? collisionHandler.getMinecartCollisionBox(this) : box.grow(0.20000000298023224D, 0.0D, 0.20000000298023224D);
        if (reach == null) return;
        java.util.List<?> list = world.getEntitiesWithinAABBExcludingEntity(this, reach);
        if (list == null || list.isEmpty()) return;
        double mx = mcc$get$motionX(this);
        double mz = mcc$get$motionZ(this);
        boolean pickUp = canBeRidden() && mx * mx + mz * mz > 0.01D;
        for (Object o : list) {
            if (!(o instanceof Entity e) || isPassenger(e)) continue;
            try {
                if (pickUp) {
                    if (e.canBePushed() && !(e instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer)
                            && !(e.mcc$entity instanceof net.minecraft.world.entity.animal.IronGolem) && !(e instanceof EntityMinecart)
                            && e instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase && !isBeingRidden() && !e.isRiding()) {
                        e.startRiding(this);
                    } else {
                        e.applyEntityCollision(this);
                    }
                } else if (e.canBePushed() && e instanceof EntityMinecart) {
                    e.applyEntityCollision(this);
                }
            } catch (RuntimeException | LinkageError ex) {
                // one entity that cannot be pushed never stops the cart
            }
        }
    }

    /** An activator rail under the cart, powered or not (the hopper cart locks, the TNT cart primes). */
    public void onActivatorRailPass(int x, int y, int z, boolean receivingPower) {
    }

    /** Off the rails: speed capped sideways (and Forge's vertical cap), halved on the ground, air drag in the air. */
    protected void moveDerailedMinecart() {
        double max = mcc$get$onGround(this) ? getMaximumSpeed() : getMaxSpeedAirLateral();
        double mx = MH.clamp(mcc$get$motionX(this), -max, max);
        double my = mcc$get$motionY(this);
        double mz = MH.clamp(mcc$get$motionZ(this), -max, max);
        double moveY = my;
        if (getMaxSpeedAirVertical() > 0.0F && my > getMaxSpeedAirVertical()) {
            moveY = getMaxSpeedAirVertical();
            if (Math.abs(mx) < 0.30000001192092896D && Math.abs(mz) < 0.30000001192092896D) {
                moveY = 0.15000000596046448D;
                my = moveY;
            }
        }
        if (mcc$get$onGround(this)) {
            mx *= 0.5D;
            my *= 0.5D;
            mz *= 0.5D;
        }
        mcc$set$motionX(this, mx);
        mcc$set$motionY(this, my);
        mcc$set$motionZ(this, mz);
        move(legacyconnector.v1_12_2.net.minecraft.entity.MoverType.SELF, mx, moveY, mz);
        if (!mcc$get$onGround(this)) {
            double drag = getDragAir();
            mcc$set$motionX(this, mcc$get$motionX(this) * drag);
            mcc$set$motionY(this, mcc$get$motionY(this) * drag);
            mcc$set$motionZ(this, mcc$get$motionZ(this) * drag);
        }
    }

    /**
     * One step on a rail: snaps the cart onto the track, gains speed down slopes, turns its speed along the track, lets a rider push it,
     * brakes on an unpowered and boosts on a powered golden rail, moves it ({@link #moveMinecartOnRail}), applies drag and calls the
     * rail's onMinecartPass. A mod's cart may override it.
     */
    protected void moveAlongTrack(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
        if (!mcc$hosted() || mcc$cart() != null) return;
        World world = mcc$get$world(this);
        mcc$set$fallDistance(this, 0.0F);
        var before = getPos(mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this));
        double posX = mcc$get$posX(this);
        double posY = pos.getY();
        double posZ = mcc$get$posZ(this);
        boolean boost = false;
        boolean brake = false;
        var modern = mcc$modernState(world, pos);
        if (modern != null && modern.getBlock() instanceof net.minecraft.world.level.block.PoweredRailBlock p && !p.isActivatorRail()) {
            boost = modern.getValue(net.minecraft.world.level.block.PoweredRailBlock.POWERED);
            brake = !boost;
        }
        double slope = getSlopeAdjustment();
        var dir = mcc$railDirection(world, pos, state);
        double mx = mcc$get$motionX(this);
        double my = mcc$get$motionY(this);
        double mz = mcc$get$motionZ(this);
        switch (dir.getMetadata()) {
            case 2 -> { mx -= slope; ++posY; }
            case 3 -> { mx += slope; ++posY; }
            case 4 -> { mz += slope; ++posY; }
            case 5 -> { mz -= slope; ++posY; }
            default -> { }
        }
        int[][] ends = MATRIX[dir.getMetadata()];
        double tx = ends[1][0] - ends[0][0];
        double tz = ends[1][2] - ends[0][2];
        double tLen = Math.sqrt(tx * tx + tz * tz);
        if (mx * tx + mz * tz < 0.0D) {
            tx = -tx;
            tz = -tz;
        }
        double speed = Math.min(Math.sqrt(mx * mx + mz * mz), 2.0D);
        mx = speed * tx / tLen;
        mz = speed * tz / tLen;
        var passengers = getPassengers();
        Entity rider = passengers == null || passengers.isEmpty() ? null : passengers.get(0);
        if (rider instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living
                && legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.mcc$get$moveForward(living) > 0.0F) {
            float riderYaw = mcc$get$rotationYaw(rider);
            double px = -Math.sin(riderYaw * 0.017453292F);
            double pz = Math.cos(riderYaw * 0.017453292F);
            if (mx * mx + mz * mz < 0.01D) {
                mx += px * 0.1D;
                mz += pz * 0.1D;
                brake = false;
            }
        }
        if (brake && shouldDoRailFunctions()) {
            if (Math.sqrt(mx * mx + mz * mz) < 0.03D) {
                mx = 0.0D;
                my = 0.0D;
                mz = 0.0D;
            } else {
                mx *= 0.5D;
                my = 0.0D;
                mz *= 0.5D;
            }
        }
        mcc$set$motionX(this, mx);
        mcc$set$motionY(this, my);
        mcc$set$motionZ(this, mz);
        double x0 = pos.getX() + 0.5D + ends[0][0] * 0.5D;
        double z0 = pos.getZ() + 0.5D + ends[0][2] * 0.5D;
        double x1 = pos.getX() + 0.5D + ends[1][0] * 0.5D;
        double z1 = pos.getZ() + 0.5D + ends[1][2] * 0.5D;
        double ddx = x1 - x0;
        double ddz = z1 - z0;
        double along;
        if (ddx == 0.0D) {
            posX = pos.getX() + 0.5D;
            along = posZ - pos.getZ();
        } else if (ddz == 0.0D) {
            posZ = pos.getZ() + 0.5D;
            along = posX - pos.getX();
        } else {
            along = ((posX - x0) * ddx + (posZ - z0) * ddz) * 2.0D;
        }
        posX = x0 + ddx * along;
        posZ = z0 + ddz * along;
        setPosition(posX, posY, posZ);
        moveMinecartOnRail(pos);
        if (ends[0][1] != 0 && MathHelper.floor(mcc$get$posX(this)) - pos.getX() == ends[0][0]
                && MathHelper.floor(mcc$get$posZ(this)) - pos.getZ() == ends[0][2]) {
            setPosition(mcc$get$posX(this), mcc$get$posY(this) + ends[0][1], mcc$get$posZ(this));
        } else if (ends[1][1] != 0 && MathHelper.floor(mcc$get$posX(this)) - pos.getX() == ends[1][0]
                && MathHelper.floor(mcc$get$posZ(this)) - pos.getZ() == ends[1][2]) {
            setPosition(mcc$get$posX(this), mcc$get$posY(this) + ends[1][1], mcc$get$posZ(this));
        }
        applyDrag();
        var after = getPos(mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this));
        if (after != null && before != null) {
            double gain = (before.y - after.y) * 0.05D;
            mx = mcc$get$motionX(this);
            mz = mcc$get$motionZ(this);
            speed = Math.sqrt(mx * mx + mz * mz);
            if (speed > 0.0D) {
                mcc$set$motionX(this, mx / speed * (speed + gain));
                mcc$set$motionZ(this, mz / speed * (speed + gain));
            }
            setPosition(mcc$get$posX(this), after.y, mcc$get$posZ(this));
        }
        int nx = MathHelper.floor(mcc$get$posX(this));
        int nz = MathHelper.floor(mcc$get$posZ(this));
        if (nx != pos.getX() || nz != pos.getZ()) {
            mx = mcc$get$motionX(this);
            mz = mcc$get$motionZ(this);
            speed = Math.sqrt(mx * mx + mz * mz);
            mcc$set$motionX(this, speed * (nx - pos.getX()));
            mcc$set$motionZ(this, speed * (nz - pos.getZ()));
        }
        if (shouldDoRailFunctions() && mcc$modRail(world, pos, state) instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockRailBase rail) {
            rail.onMinecartPass(world, this, pos);
        }
        if (boost && shouldDoRailFunctions()) {
            mx = mcc$get$motionX(this);
            mz = mcc$get$motionZ(this);
            double s = Math.sqrt(mx * mx + mz * mz);
            if (s > 0.01D) {
                mcc$set$motionX(this, mx + mx / s * 0.06D);
                mcc$set$motionZ(this, mz + mz / s * 0.06D);
            } else if (dir.getMetadata() == 1) {
                if (world.getBlockState(pos.west()).isNormalCube()) mcc$set$motionX(this, 0.02D);
                else if (world.getBlockState(pos.east()).isNormalCube()) mcc$set$motionX(this, -0.02D);
            } else if (dir.getMetadata() == 0) {
                if (world.getBlockState(pos.north()).isNormalCube()) mcc$set$motionZ(this, 0.02D);
                else if (world.getBlockState(pos.south()).isNormalCube()) mcc$set$motionZ(this, -0.02D);
            }
        }
    }

    /** Forge: the top speed now: the rail's own top speed under the cart, capped by {@link #getCurrentCartSpeedCapOnRail}. */
    public double getMaxSpeed() {
        if (!canUseRail()) return getMaximumSpeed();
        World world = mcc$get$world(this);
        var pos = getCurrentRailPosition();
        if (world == null || !mcc$isRail(world, pos)) return getMaximumSpeed();
        var rail = mcc$modRail(world, pos, world.getBlockState(pos));
        float railMax = rail instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockRailBase r ? r.getRailMaxSpeed(world, this, pos) : 0.4F;
        return Math.min(railMax, getCurrentCartSpeedCapOnRail());
    }

    /** Forge: the rail position under the cart (one below when it sits on a slope's top). */
    public legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos getCurrentRailPosition() {
        int x = MathHelper.floor(mcc$get$posX(this));
        int y = MathHelper.floor(mcc$get$posY(this));
        int z = MathHelper.floor(mcc$get$posZ(this));
        World world = mcc$get$world(this);
        if (world != null && mcc$isRail(world, new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(x, y - 1, z))) y--;
        return new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(x, y, z);
    }

    /** Forge: speed gained down a slope per tick. */
    public double getSlopeAdjustment() {
        return 0.0078125D;
    }

    /** Forge: whether rails act on the cart (brake, boost, onMinecartPass). */
    public boolean shouldDoRailFunctions() {
        return true;
    }

    public float getMaxSpeedAirLateral() {
        return mcc$maxSpeedAirLateral;
    }

    public void setMaxSpeedAirLateral(float value) {
        mcc$maxSpeedAirLateral = value;
    }

    public float getMaxSpeedAirVertical() {
        return mcc$maxSpeedAirVertical;
    }

    public void setMaxSpeedAirVertical(float value) {
        mcc$maxSpeedAirVertical = value;
    }

    public double getDragAir() {
        return mcc$dragAir;
    }

    public void setDragAir(double value) {
        mcc$dragAir = value;
    }

    // ------------------------------------------------------------------ rails: a mod's rail through its hooks, a game rail by its modern state

    private static net.minecraft.world.level.block.state.BlockState mcc$modernState(World world,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        var level = world == null ? null : world.mcc$access(); // the region while a chunk generates
        return level == null || pos == null ? null : level.getBlockState(pos.mcc$modern());
    }

    /** Whether there is a rail at the position: a mod's track or any modern rail (vanilla or another mod's). */
    private static boolean mcc$isRail(World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        var modern = mcc$modernState(world, pos);
        if (modern != null && modern.getBlock() instanceof net.minecraft.world.level.block.BaseRailBlock) return true;
        return world != null && legacyconnector.v1_12_2.net.minecraft.block.BlockRailBase.isRailBlock(world, pos);
    }

    /** The mod's own rail at the position (its hooks decide), or null for a game (or modern mod's) rail. */
    private static Object mcc$modRail(World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
            legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
        var modern = mcc$modernState(world, pos);
        if (modern != null && modern.getBlock() instanceof net.minecraft.world.level.block.BaseRailBlock
                && !(modern.getBlock() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block)) return null;
        return state != null && state.getBlock() instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockRailBase rail ? rail : null;
    }

    /** The rail's shape for this cart: a mod's rail answers through getRailDirection, a game rail by its modern shape. */
    private legacyconnector.v1_12_2.net.minecraft.block.BlockRailBase.EnumRailDirection mcc$railDirection(World world,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
        var mod = mcc$modRail(world, pos, state);
        if (mod instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockRailBase rail) {
            var d = rail.getRailDirection(world, pos, state, this);
            if (d != null) return d;
        }
        var modern = mcc$modernState(world, pos);
        if (modern != null && modern.getBlock() instanceof net.minecraft.world.level.block.BaseRailBlock base) {
            var shape = base.getRailDirection(modern, world.mcc$level(), pos.mcc$modern(), null);
            return legacyconnector.v1_12_2.net.minecraft.block.BlockRailBase.EnumRailDirection.byMetadata(shape.ordinal());
        }
        return legacyconnector.v1_12_2.net.minecraft.block.BlockRailBase.EnumRailDirection.NORTH_SOUTH;
    }

    // ------------------------------------------------------------------ collisions of a mod's cart (1.12.2)

    private void mcc$cartCollision(Entity other) {
        if (other == null) return;
        World world = mcc$get$world(this);
        var bus = legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
        if (world != null && !world.isRemote
                && bus.mcc$hasListeners(legacyconnector.v1_12_2.net.minecraftforge.event.entity.minecart.MinecartCollisionEvent.class)) {
            try {
                bus.post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.minecart.MinecartCollisionEvent(this, other));
            } catch (RuntimeException | LinkageError e) {
                // a failing handler never breaks the collision
            }
        }
        if (collisionHandler != null) {
            collisionHandler.onEntityCollision(this, other);
            return;
        }
        if (world == null || world.isRemote || mcc$get$noClip(other) || mcc$get$noClip(this) || isPassenger(other)) return;
        double dx = mcc$get$posX(other) - mcc$get$posX(this);
        double dz = mcc$get$posZ(other) - mcc$get$posZ(this);
        double dist = dx * dx + dz * dz;
        if (dist < 9.999999747378752E-5D) return;
        dist = Math.sqrt(dist);
        dx /= dist;
        dz /= dist;
        double scale = Math.min(1.0D / dist, 1.0D);
        dx *= scale * 0.10000000149011612D * (1.0F - entityCollisionReduction) * 0.5D;
        dz *= scale * 0.10000000149011612D * (1.0F - entityCollisionReduction) * 0.5D;
        double mx = mcc$get$motionX(this);
        double mz = mcc$get$motionZ(this);
        if (other instanceof EntityMinecart otherCart) {
            double ox = mcc$get$posX(other) - mcc$get$posX(this);
            double oz = mcc$get$posZ(other) - mcc$get$posZ(this);
            double ol = Math.sqrt(ox * ox + oz * oz);
            float yaw = mcc$get$rotationYaw(this) * 0.017453292F;
            double facing = ol < 1.0E-4D ? 0.0D : Math.abs((ox * Math.cos(yaw) + oz * Math.sin(yaw)) / ol);
            if (facing < 0.800000011920929D) return;
            double omx = mcc$get$motionX(other);
            double omz = mcc$get$motionZ(other);
            double sx = omx + mx;
            double sz = omz + mz;
            if (otherCart.isPoweredCart() && !isPoweredCart()) {
                mcc$set$motionX(this, mx * 0.20000000298023224D);
                mcc$set$motionZ(this, mz * 0.20000000298023224D);
                addVelocity(omx - dx, 0.0D, omz - dz);
                mcc$set$motionX(other, omx * 0.949999988079071D);
                mcc$set$motionZ(other, omz * 0.949999988079071D);
            } else if (!otherCart.isPoweredCart() && isPoweredCart()) {
                mcc$set$motionX(other, omx * 0.20000000298023224D);
                mcc$set$motionZ(other, omz * 0.20000000298023224D);
                other.addVelocity(mx + dx, 0.0D, mz + dz);
                mcc$set$motionX(this, mx * 0.949999988079071D);
                mcc$set$motionZ(this, mz * 0.949999988079071D);
            } else {
                sx /= 2.0D;
                sz /= 2.0D;
                mcc$set$motionX(this, mx * 0.20000000298023224D);
                mcc$set$motionZ(this, mz * 0.20000000298023224D);
                addVelocity(sx - dx, 0.0D, sz - dz);
                mcc$set$motionX(other, omx * 0.20000000298023224D);
                mcc$set$motionZ(other, omz * 0.20000000298023224D);
                other.addVelocity(sx + dx, 0.0D, sz + dz);
            }
        } else {
            addVelocity(-dx, 0.0D, -dz);
            other.addVelocity(dx / 4.0D, 0.0D, dz / 4.0D);
        }
    }


    /** Forge: whether it is pushed by its own power (furnace carts). */
    public boolean isPoweredCart() {
        var c = mcc$cart();
        return c != null ? c.isPoweredCart() : getType() == Type.FURNACE;
    }

    /** Forge: whether entities may ride it. */
    public boolean canBeRidden() {
        var c = mcc$cart();
        return c != null ? c.canBeRidden() : getType() == Type.RIDEABLE;
    }

    /** Forge: moves along the rail at {@code pos} by its speed, capped per axis to {@link #getMaxSpeed} (three quarters with a rider). */
    public void moveMinecartOnRail(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        var c = mcc$cart();
        if (c != null) {
            if (pos != null) c.moveMinecartOnRail(pos.mcc$modern());
            return;
        }
        double mx = mcc$get$motionX(this);
        double mz = mcc$get$motionZ(this);
        if (isBeingRidden()) {
            mx *= 0.75D;
            mz *= 0.75D;
        }
        double max = getMaxSpeed();
        mx = MH.clamp(mx, -max, max);
        mz = MH.clamp(mz, -max, max);
        move(legacyconnector.v1_12_2.net.minecraft.entity.MoverType.SELF, mx, 0.0D, mz);
    }

    public void setRollingDirection(int direction) {
        var c = mcc$cart();
        if (c != null) c.setHurtDir(direction);
        else getDataManager().set(ROLLING_DIRECTION, direction);
    }

    /** The side the cart rocks to when hit (1 or -1). */
    public int getRollingDirection() {
        var c = mcc$cart();
        return c != null ? c.getHurtDir() : getDataManager().get(ROLLING_DIRECTION);
    }

    /** The rail shapes' end points ({@code MATRIX} of 1.12's minecart, public: mods' own moveAlongTrack reads it: two block offsets per shape, by metadata). */
    public static final int[][][] MATRIX = {{{0, 0, -1}, {0, 0, 1}}, {{-1, 0, 0}, {1, 0, 0}}, {{-1, -1, 0}, {1, 0, 0}},
            {{-1, 0, 0}, {1, -1, 0}}, {{0, 0, -1}, {0, -1, 1}}, {{0, -1, -1}, {0, 0, 1}}, {{0, 0, 1}, {1, 0, 0}}, {{0, 0, 1}, {-1, 0, 0}},
            {{0, 0, -1}, {-1, 0, 0}}, {{0, 0, -1}, {1, 0, 0}}};

    /** The point of the rail under (x, y, z) the cart's lengthwise line passes through, or null off the rails. */
    public legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d getPos(double x, double y, double z) {
        int i = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(x);
        int j = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(y);
        int k = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(z);
        World w = getEntityWorld();
        if (w == null) return null;
        if (legacyconnector.v1_12_2.net.minecraft.block.BlockRailBase.isRailBlock(w, new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(i, j - 1, k))) --j;
        var pos = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(i, j, k);
        var state = w.getBlockState(pos);
        if (!legacyconnector.v1_12_2.net.minecraft.block.BlockRailBase.isRailBlock(state)) return null;
        var dir = mcc$railDirection(w, pos, state);
        int[][] m = MATRIX[dir.getMetadata()];
        double d0 = i + 0.5D + m[0][0] * 0.5D;
        double d1 = j + 0.0625D + m[0][1] * 0.5D;
        double d2 = k + 0.5D + m[0][2] * 0.5D;
        double d3 = i + 0.5D + m[1][0] * 0.5D;
        double d4 = j + 0.0625D + m[1][1] * 0.5D;
        double d5 = k + 0.5D + m[1][2] * 0.5D;
        double d6 = d3 - d0;
        double d7 = (d4 - d1) * 2.0D;
        double d8 = d5 - d2;
        double d9;
        if (d6 == 0.0D) d9 = z - k;
        else if (d8 == 0.0D) d9 = x - i;
        else d9 = ((x - d0) * d6 + (z - d2) * d8) * 2.0D;
        double ox = d0 + d6 * d9;
        double oy = d1 + d7 * d9;
        double oz = d2 + d8 * d9;
        if (d7 < 0.0D) ++oy;
        if (d7 > 0.0D) oy += 0.5D;
        return new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d(ox, oy, oz);
    }

    /** {@link #getPos} moved {@code offset} blocks along the rail. */
    public legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d getPosOffset(double x, double y, double z, double offset) {
        int i = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(x);
        int j = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(y);
        int k = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(z);
        World w = getEntityWorld();
        if (w == null) return null;
        if (legacyconnector.v1_12_2.net.minecraft.block.BlockRailBase.isRailBlock(w, new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(i, j - 1, k))) --j;
        var pos = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(i, j, k);
        var state = w.getBlockState(pos);
        if (!legacyconnector.v1_12_2.net.minecraft.block.BlockRailBase.isRailBlock(state)) return null;
        var dir = mcc$railDirection(w, pos, state);
        int[][] m = MATRIX[dir.getMetadata()];
        y = j;
        if (dir.isAscending()) y = j + 1;
        double d0 = m[1][0] - m[0][0];
        double d1 = m[1][2] - m[0][2];
        double d2 = Math.sqrt(d0 * d0 + d1 * d1);
        d0 /= d2;
        d1 /= d2;
        x += d0 * offset;
        z += d1 * offset;
        if (m[0][1] != 0 && legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(x) - i == m[0][0]
                && legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(z) - k == m[0][2]) {
            y += m[0][1];
        } else if (m[1][1] != 0 && legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(x) - i == m[1][0]
                && legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(z) - k == m[1][2]) {
            y += m[1][1];
        }
        return getPos(x, y, z);
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        if (mcc$cart() != null && mcc$ownTag(tag) || !hasDisplayTile()) return;
        tag.setBoolean("CustomDisplayTile", true);
        var state = getDisplayTile();
        var id = legacyconnector.v1_12_2.net.minecraft.block.Block.REGISTRY.getNameForObject(state.getBlock());
        tag.setString("DisplayTile", id == null ? "" : id.toString());
        tag.setInteger("DisplayData", state.getBlock().getMetaFromState(state));
        tag.setInteger("DisplayOffset", getDisplayTileOffset());
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        if (mcc$cart() != null && mcc$ownTag(tag) || !tag.getBoolean("CustomDisplayTile")) return;
        var block = tag.hasKey("DisplayTile", 8) ? legacyconnector.v1_12_2.net.minecraft.block.Block.getBlockFromName(tag.getString("DisplayTile"))
                : legacyconnector.v1_12_2.net.minecraft.block.Block.getBlockById(tag.getInteger("DisplayTile"));
        setDisplayTile(block == null ? legacyconnector.v1_12_2.net.minecraft.init.Blocks.AIR.getDefaultState() : block.getStateFromMeta(tag.getInteger("DisplayData")));
        setDisplayTileOffset(tag.getInteger("DisplayOffset"));
    }

    /** The 1.12 cart kinds (Forge's getType). */
    public enum Type {
        RIDEABLE(0, "MinecartRideable"), CHEST(1, "MinecartChest"), FURNACE(2, "MinecartFurnace"), TNT(3, "MinecartTNT"),
        SPAWNER(4, "MinecartSpawner"), HOPPER(5, "MinecartHopper"), COMMAND_BLOCK(6, "MinecartCommandBlock");

        private final int networkID;
        private final String name;

        Type(int networkID, String name) {
            this.networkID = networkID;
            this.name = name;
        }

        public int getId() {
            return networkID;
        }

        public String getName() {
            return name;
        }

        public static Type getById(int id) {
            return id < 0 || id >= values().length ? RIDEABLE : values()[id];
        }
    }

    /** Forge: the speed cap on rails the cart currently runs with. */
    public float getCurrentCartSpeedCapOnRail() {
        return mcc$maxSpeedOnRail;
    }

    /** Forge: the signal a comparator behind a detector rail reads from this cart, -1 when the cart has none of its own (a view asks the modern cart). */
    public int getComparatorLevel() {
        return mcc$entity instanceof net.minecraft.world.entity.vehicle.AbstractMinecart cart ? cart.getComparatorLevel() : -1;
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.EnumFacing getAdjustedHorizontalFacing() {
        var facing = getHorizontalFacing();
        return (isInReverse ? facing.getOpposite() : facing).rotateY();
    }

    /** A block shown higher or lower than usual is still drawn when only it is in view. */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB getRenderBoundingBox() {
        var box = getEntityBoundingBox();
        return hasDisplayTile() ? box.grow(Math.abs(getDisplayTileOffset()) / 16.0D) : box;
    }

    /** The cart of a kind, at a place. */
    public static EntityMinecart create(World world, double x, double y, double z, Type type) {
        return switch (type) {
            case CHEST -> new EntityMinecartChest(world, x, y, z);
            case FURNACE -> new EntityMinecartFurnace(world, x, y, z);
            case TNT -> new EntityMinecartTNT(world, x, y, z);
            case SPAWNER -> new EntityMinecartMobSpawner(world, x, y, z);
            case HOPPER -> new EntityMinecartHopper(world, x, y, z);
            case COMMAND_BLOCK -> new EntityMinecartCommandBlock(world, x, y, z);
            default -> new EntityMinecartEmpty(world, x, y, z);
        };
    }
}
