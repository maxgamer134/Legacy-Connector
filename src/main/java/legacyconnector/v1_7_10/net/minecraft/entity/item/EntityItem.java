package legacyconnector.v1_7_10.net.minecraft.entity.item;

import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.stats.AchievementList;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.entity.item.ItemEntity;
import org.kylebeep.legacyconnector.v1_12_2.entity.ItemEntityAccess1122;

/**
 * A dropped item. An exact EntityItem is a view of a modern item entity. A mod's subclass is an entity of its own, hosted by
 * {@link org.kylebeep.legacyconnector.v1_7_10.entity.LegacyItemHost}: it falls, merges, expires, is picked up and is saved by 1.7.10's rules here,
 * while the modern item entity under it holds the stack, the age, the lifespan and the pickup delay.
 */
public class EntityItem extends Entity {
    @Deprecated
    public int delayBeforeCanPickup;
    @Deprecated
    public int age;
    @Deprecated
    public int lifespan;
    /** Phantom: render bobbing phase. */
    @Deprecated
    public float hoverStart;
    private float mcc$hover = (float) (Math.random() * Math.PI * 2.0D);
    private int health = 5;
    /** A stack was put in: used up, it ends the entity, while one that never had any lives on (as the stone {@link #getEntityItem} answers). */
    private boolean mcc$filled;

    public EntityItem(World world, double x, double y, double z, ItemStack stack) {
        super(world, EntityItem.class, () -> mcc$whole(world, x, y, z, ItemStack.mcc$dropped(stack).copy()));
        if (mcc$madeView()) return;
        mcc$place(x, y, z);
        setEntityItemStack(stack);
        mcc$set$lifespan(this, stack.getItem() == null ? 6000 : stack.getItem().getEntityLifespan(stack, world));
    }

    public EntityItem(World world, double x, double y, double z) {
        super(world, EntityItem.class, () -> mcc$whole(world, x, y, z, net.minecraft.world.item.ItemStack.EMPTY));
        if (!mcc$madeView()) mcc$place(x, y, z);
    }

    public EntityItem(World world) {
        super(world, EntityItem.class, () -> mcc$whole(world, 0, 0, 0, net.minecraft.world.item.ItemStack.EMPTY));
        if (!mcc$madeView()) mcc$shape();
    }

    /** An entity built whole; null for one that could only be allocated, which has no size and no data: this object holds its state itself then. */
    private static ItemEntity mcc$whole(World world, double x, double y, double z, net.minecraft.world.item.ItemStack stack) {
        ItemEntity e = mcc$make(world, x, y, z, stack);
        return mcc$bare(e) ? null : e;
    }

    /** In a constructor (the host does not know this object yet): whether it stands for a modern entity. */
    private boolean mcc$madeView() {
        return mcc$entity != null && !(mcc$entity instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost);
    }

    /** Whether this stands for a modern item entity, which does everything itself. */
    private boolean mcc$view() {
        return mcc$entity != null && !mcc$hosted();
    }

    private void mcc$shape() {
        setSize(0.25F, 0.25F);
        yOffset = mcc$get$height(this) / 2.0F;
    }

    private void mcc$place(double x, double y, double z) {
        mcc$shape();
        setPosition(x, y, z);
        mcc$set$rotationYaw(this, (float) (Math.random() * 360.0D));
        mcc$set$motionX(this, (float) (Math.random() * 0.20000000298023224D - 0.10000000149011612D));
        mcc$set$motionY(this, 0.20000000298023224D);
        mcc$set$motionZ(this, (float) (Math.random() * 0.20000000298023224D - 0.10000000149011612D));
    }

    @Override
    protected void entityInit() {
        getDataWatcher().addObjectByDataType(10, 5);
    }

    /**
     * An item entity without a level. It is given a stack at once: another mod's hook may ask the entity's level then, an empty stack may pass it and the
     * mod's own come later. A test puts such a hook here.
     */
    public static java.util.function.Supplier<ItemEntity> mcc$levelless = () -> {
        ItemEntity e = new ItemEntity(net.minecraft.world.entity.EntityType.ITEM, null);
        e.setItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE));
        return e;
    };

    /** Mods build detached items for rendering (no world yet): the entity then has no level until it is spawned. */
    private static ItemEntity mcc$make(World world, double x, double y, double z, net.minecraft.world.item.ItemStack stack) {
        if (world == null) {
            ItemEntity e = null;
            try {
                e = mcc$levelless.get();
                e.setPos(x, y, z);
                e.setItem(stack);
                return e;
            } catch (Throwable t) {
                // a mixin of another mod dereferences the level in the Entity constructor (Data Anchor) or when the entity gets its stack: build it against a level that
                // exists (constructing never adds it to that level), so it still holds its item for the mod's renderer
                var level = mcc$anyLevel();
                if (level != null) {
                    try {
                        return new ItemEntity(level, x, y, z, stack);
                    } catch (Throwable ignored) {
                        // fall through to the bare allocation
                    }
                }
                if (e != null && e.getItem() == stack) return e; // only the other mod's hook failed: the stack is in, and there is no level to give it
                // no level yet (renderers built during client start): allocate without the constructor
                try {
                    return mcc$allocated();
                } catch (Throwable t2) {
                    throw new RuntimeException(t);
                }
            }
        }
        // the level as an object only (entity construction; a generator's region view is allowed), and no draw from the level's random,
        // which throws when a generation thread shares it with the server thread
        return org.kylebeep.legacyconnector.core.worldgen.GenerationSafe.itemEntity(world.mcc$homeLevel(), x, y, z, stack);
    }

    /**
     * Gives the modern entity its stack. The game stores it and then tells the stack whose it is ({@code setEntityRepresentation}); another mod's hook there may
     * ask the entity for its level, which one a mod built for drawing has not: the stack is in, and the mod that built it goes on.
     */
    private static void mcc$give(ItemEntity e, net.minecraft.world.item.ItemStack stack) {
        try {
            e.setItem(stack);
        } catch (RuntimeException | LinkageError t) {
            if (e.level() != null) throw t;
        }
    }

    /** The client's level on a client, else the server's overworld; null before either exists. */
    private static net.minecraft.world.level.Level mcc$anyLevel() {
        try {
            if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
                if (ClientLevelAccess.get() instanceof net.minecraft.world.level.Level level) return level;
            }
            var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            return server == null ? null : server.overworld();
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** Isolated so a dedicated server never loads client classes; typed Object so verifying it needs no client class either. */
    private static final class ClientLevelAccess {
        static Object get() {
            return net.minecraft.client.Minecraft.getInstance().level;
        }
    }

    public EntityItem(ItemEntity modern) {
        super(modern);
    }

    /** Holds the item's state of a mod's subclass made without a world, until it is spawned and has a host. */
    private ItemEntity mcc$detached;
    /** The stack while the modern entity was allocated without its constructor (see mcc$make) and has no data to hold it. */
    private net.minecraft.world.item.ItemStack mcc$loose;

    public ItemEntity mcc$item() {
        if (mcc$entity instanceof ItemEntity ie) {
            var before = mcc$detached;
            if (before != null) {
                mcc$detached = null;
                ie.setItem(mcc$loose != null ? mcc$loose : mcc$bare(before) ? net.minecraft.world.item.ItemStack.EMPTY : before.getItem());
                mcc$loose = null;
                ie.lifespan = before.lifespan;
                ie.setPickUpDelay(ItemEntityAccess1122.pickupDelay(before));
                ItemEntityAccess1122.setAge(ie, before.getAge());
            }
            return ie;
        }
        if (mcc$detached == null) mcc$detached = mcc$make(null, 0, 0, 0, net.minecraft.world.item.ItemStack.EMPTY);
        return mcc$detached;
    }

    /** The item, its age and its delays are the kept object's own from now on. */
    @Override
    public void mcc$left() {
        if (!(mcc$entity instanceof ItemEntity)) {
            super.mcc$left();
            return;
        }
        ItemEntity last = mcc$item();
        var stack = mcc$bare(last) ? null : last.getItem().copy();
        float hover = mcc$get$hoverStart(this);
        super.mcc$left();
        // the holder of an object without a world: no level is asked for, one that is open now would be held in its place
        ItemEntity own = mcc$holder();
        mcc$detached = own;
        if (mcc$bare(own)) mcc$loose = stack;
        else if (stack != null) mcc$give(own, stack);
        own.lifespan = last.lifespan;
        own.setPickUpDelay(ItemEntityAccess1122.pickupDelay(last));
        ItemEntityAccess1122.setAge(own, last.getAge());
        mcc$hover = hover;
        mcc$hoverSet = true;
    }

    /** An item entity without a level, as an object only. */
    private static ItemEntity mcc$holder() {
        try {
            return mcc$levelless.get();
        } catch (RuntimeException | LinkageError t) {
            return mcc$allocated(); // another mod's mixin reads the level in the constructor
        }
    }

    private static ItemEntity mcc$allocated() {
        try {
            var f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            var bare = (ItemEntity) ((sun.misc.Unsafe) f.get(null)).allocateInstance(ItemEntity.class);
            bare.lifespan = 6000;
            return bare;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Allocated without its constructor (see mcc$make): it has no data holder. */
    private static boolean mcc$bare(ItemEntity e) {
        return e.getEntityData() == null;
    }

    public static int mcc$get$delayBeforeCanPickup(EntityItem e) {
        return ItemEntityAccess1122.pickupDelay(e.mcc$item()); // the number itself: mods count it down
    }

    public static void mcc$set$delayBeforeCanPickup(EntityItem e, int v) {
        e.mcc$item().setPickUpDelay(v);
    }

    /** Whether legacy code set {@code hoverStart} (the modern item's own bob phase is final, so the value is kept here). */
    private boolean mcc$hoverSet;

    public static float mcc$get$hoverStart(EntityItem e) {
        if (e.mcc$hoverSet) return e.mcc$hover;
        return e.mcc$entity instanceof ItemEntity ie ? ie.bobOffs : e.mcc$hover;
    }

    /**
     * Witchery's placed items (pentacle, athame on an altar) are drawn from a new EntityItem each frame with {@code hoverStart = 0}
     * for a fixed angle; the write was dropped, so each frame drew them at the new item's random angle and they span wildly.
     */
    public static void mcc$set$hoverStart(EntityItem e, float v) {
        e.mcc$hover = v;
        e.mcc$hoverSet = true;
        if (!e.mcc$view() && e.mcc$entity instanceof ItemEntity ie) ie.bobOffs = v;
    }

    public static int mcc$get$age(EntityItem e) {
        return e.mcc$item().getAge();
    }

    public static void mcc$set$age(EntityItem e, int v) {
        // mods age an item to keep it (age = -32768) or to expire it; the modern age is private
        ItemEntityAccess1122.setAge(e.mcc$item(), v);
    }

    /** The modern item entity's own (NeoForge) lifespan: the despawn age the tick compares against. */
    public static int mcc$get$lifespan(EntityItem e) {
        return e.mcc$item().lifespan;
    }

    /** Mods set custom lifespans on their item entities (Item.getEntityLifespan or a direct write); the modern tick reads this field. */
    public static void mcc$set$lifespan(EntityItem e, int v) {
        e.mcc$item().lifespan = v;
    }

    /** Data watcher slot 10: the stack as it is, null when there is none. */
    public ItemStack mcc$watchedStack() {
        var item = mcc$item();
        ItemStack stack = ItemStack.mcc$wrap(mcc$bare(item) ? mcc$loose : item.getItem());
        return stack == null ? mcc$pickedUp : stack;
    }

    /** Puts {@code stack} into data watcher slot 10. */
    public void mcc$watch(ItemStack stack) {
        mcc$pickedUp = null;
        mcc$filled = stack != null;
        var item = mcc$item();
        if (mcc$bare(item)) mcc$loose = ItemStack.mcc$toModern(stack);
        else mcc$give(item, ItemStack.mcc$toModern(stack));
    }

    /** Sends slot 10 again, also when the stack only changed in place. */
    public void mcc$resend() {
        var item = mcc$item();
        if (!mcc$bare(item)) ItemEntityAccess1122.resend(item);
    }

    public ItemStack getEntityItem() {
        ItemStack stack = mcc$watchedStack();
        if (stack != null) return stack;
        // 1.7.10 answered an item entity without an item with a stone stack (mods' item entities spawned bare: Botania's
        // thrown items, AE2's growing crystals, and every mob that looks at them)
        if (!mcc$view() && !mcc$filled) return new ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone);
        // a modern item entity whose stack emptied (picked up or merged, removed at the end of the tick) is still in the
        // entity lists; in 1.7.10 it kept its item with size 0, so loops over item entities never got null (Aether's
        // world tick threw every tick); a detached empty stack keeps them safe and changes nothing
        return new ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone, 0);
    }

    /** The stack a player took whole, counted down to 0. */
    private ItemStack mcc$pickedUp;

    /**
     * A player picked the item up: 1.7.10 told the mods with the entity's stack counted down to what was left, usually 0, and the stack still knew its
     * item. A modern stack of 0 does not, so the entity keeps a copy of what it was for them.
     */
    public void mcc$pickedUp(net.minecraft.world.item.ItemStack original) {
        if (!original.isEmpty() && !mcc$bare(mcc$item()) && mcc$item().getItem().isEmpty()) mcc$pickedUp = ItemStack.mcc$emptied(original);
    }

    public void setEntityItemStack(ItemStack stack) {
        if (stack != null && stack.mcc$shownAsOre) stack = ItemStack.mcc$wrap(ItemStack.mcc$dropped(stack).copy());
        mcc$watch(stack);
        mcc$resend();
    }

    /** The name of the player who threw it (Thaumcraft's pech marks the items it trades away). */
    public String getThrower() {
        var t = mcc$item().getOwner();
        return t == null ? mcc$thrower : t.getName().getString();
    }

    private String mcc$thrower;

    /** Records who threw it; an online player becomes the modern item's thrower too. */
    public void setThrower(String name) {
        this.mcc$thrower = name;
        var server = mcc$server();
        var player = name == null || server == null ? null : server.getPlayerList().getPlayerByName(name);
        if (player != null) mcc$item().setThrower(player);
    }

    /** The player the item is reserved for, by name (1.7.10 compared names; the modern item keeps the player's id). */
    private String mcc$owner;

    public String getOwner() {
        if (mcc$owner != null) return mcc$owner;
        java.util.UUID target = mcc$item().getTarget();
        if (target == null) return null;
        var server = mcc$server();
        var player = server == null ? null : server.getPlayerList().getPlayer(target);
        return player != null ? player.getGameProfile().getName() : net.neoforged.neoforge.common.UsernameCache.getLastKnownUsername(target);
    }

    /**
     * Reserves the item for one player: only they can pick it up (1.7.10 also let anyone take it in its last ten seconds).
     * The name is resolved to an online player, else to a name the server has seen before; an unknown name reserves nothing.
     */
    public void setOwner(String name) {
        this.mcc$owner = name;
        mcc$item().setTarget(name == null ? null : mcc$uuidOf(name));
    }

    private net.minecraft.server.MinecraftServer mcc$server() {
        var level = mcc$item().level();
        return level == null ? null : level.getServer();
    }

    private java.util.UUID mcc$uuidOf(String name) {
        var server = mcc$server();
        if (server == null) return null;
        var online = server.getPlayerList().getPlayerByName(name);
        if (online != null) return online.getUUID();
        for (var e : net.neoforged.neoforge.common.UsernameCache.getMap().entrySet()) {
            if (name.equalsIgnoreCase(e.getValue())) return e.getKey();
        }
        return null;
    }

    public void setAgeToCreativeDespawnTime() {
        mcc$set$age(this, 4800);
    }

    /**
     * Merges this item entity into {@code other}, or the other way round when that one holds less: same item, tag and subtype, both alive, and the sum
     * fits one stack. Returns whether they merged.
     */
    public boolean combineItems(EntityItem other) {
        if (other == this || !other.isEntityAlive() || !isEntityAlive()) return false;
        ItemStack mine = getEntityItem(), theirs = other.getEntityItem();
        if (theirs.getItem() != mine.getItem() || theirs.hasTagCompound() != mine.hasTagCompound()) return false;
        if (theirs.hasTagCompound() && !theirs.getTagCompound().equals(mine.getTagCompound())) return false;
        if (theirs.getItem() == null || theirs.getItem().getHasSubtypes() && theirs.getItemDamage() != mine.getItemDamage()) return false;
        if (theirs.mcc$count() < mine.mcc$count()) return other.combineItems(this);
        if (theirs.mcc$count() + mine.mcc$count() > theirs.getMaxStackSize()) return false;
        theirs.mcc$setCount(theirs.mcc$count() + mine.mcc$count());
        mcc$set$delayBeforeCanPickup(other, Math.max(mcc$get$delayBeforeCanPickup(other), mcc$get$delayBeforeCanPickup(this)));
        mcc$set$age(other, Math.min(mcc$get$age(other), mcc$get$age(this)));
        other.setEntityItemStack(theirs);
        setDead();
        return true;
    }

    // ------------------------------------------------------------------ a mod's subclass: 1.7.10's item entity

    @Override
    public void onUpdate() {
        if (mcc$view()) {
            super.onUpdate();
            return;
        }
        ItemStack stack = mcc$watchedStack();
        if (stack != null && stack.getItem() != null && stack.getItem().onEntityItemUpdate(this)) return;
        if (stack != null) mcc$filled = true;
        super.onUpdate();
        int delay = mcc$get$delayBeforeCanPickup(this);
        if (delay > 0) mcc$set$delayBeforeCanPickup(this, delay - 1);
        double x = mcc$get$posX(this), y = mcc$get$posY(this), z = mcc$get$posZ(this);
        mcc$set$prevPosX(this, x);
        mcc$set$prevPosY(this, y);
        mcc$set$prevPosZ(this, z);
        mcc$set$motionY(this, mcc$get$motionY(this) - mcc$gravity());
        var box = mcc$get$boundingBox(this);
        mcc$set$noClip(this, pushOutOfBlocks(x, (box.minY + box.maxY) / 2.0D, z));
        moveEntity(mcc$get$motionX(this), mcc$get$motionY(this), mcc$get$motionZ(this));
        World world = mcc$world();
        boolean moved = (int) x != (int) mcc$get$posX(this) || (int) y != (int) mcc$get$posY(this) || (int) z != (int) mcc$get$posZ(this);
        if (moved || mcc$get$ticksExisted(this) % 25 == 0) {
            var in = world.getBlock(MathHelper.floor_double(mcc$get$posX(this)), MathHelper.floor_double(mcc$get$posY(this)), MathHelper.floor_double(mcc$get$posZ(this)));
            if (in.getMaterial() == legacyconnector.v1_7_10.net.minecraft.block.material.Material.lava) {
                mcc$set$motionY(this, 0.20000000298023224D);
                mcc$set$motionX(this, (rand.nextFloat() - rand.nextFloat()) * 0.2F);
                mcc$set$motionZ(this, (rand.nextFloat() - rand.nextFloat()) * 0.2F);
                playSound("random.fizz", 0.4F, 2.0F + rand.nextFloat() * 0.4F);
            }
            if (!world.isRemote) mcc$searchForOtherItemsNearby();
        }
        float friction = 0.98F;
        if (mcc$get$onGround(this)) {
            friction = world.getBlock(MathHelper.floor_double(mcc$get$posX(this)), MathHelper.floor_double(mcc$get$boundingBox(this).minY) - 1,
                    MathHelper.floor_double(mcc$get$posZ(this))).slipperiness * 0.98F;
        }
        mcc$set$motionX(this, mcc$get$motionX(this) * friction);
        mcc$set$motionY(this, mcc$get$motionY(this) * 0.9800000190734863D);
        mcc$set$motionZ(this, mcc$get$motionZ(this) * friction);
        if (mcc$get$onGround(this)) mcc$set$motionY(this, mcc$get$motionY(this) * -0.5D);
        mcc$set$age(this, mcc$get$age(this) + 1);
        // the client's copy goes when the server says so: there the stack may not have arrived yet
        if (world.isRemote || mcc$get$isDead(this)) return;
        stack = mcc$watchedStack();
        if (mcc$get$age(this) >= mcc$get$lifespan(this)) {
            if (stack == null) {
                setDead();
            } else {
                var event = new legacyconnector.v1_7_10.net.minecraftforge.event.entity.item.ItemExpireEvent(this,
                        stack.getItem() == null ? 6000 : stack.getItem().getEntityLifespan(stack, world));
                if (legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event)) mcc$set$lifespan(this, mcc$get$lifespan(this) + event.extraLife);
                else setDead();
            }
        }
        if (stack == null ? mcc$filled : stack.mcc$count() <= 0) setDead();
    }

    /** 1.7.10's constant, scaled where a coremod's or another mod's hook changes the modern entity's gravity. */
    private double mcc$gravity() {
        double modern = mcc$entity.getGravity();
        return modern == 0.04D ? 0.03999999910593033D : modern;
    }

    private void mcc$searchForOtherItemsNearby() {
        for (Object o : mcc$world().getEntitiesWithinAABB(EntityItem.class, mcc$get$boundingBox(this).expand(0.5D, 0.0D, 0.5D))) combineItems((EntityItem) o);
    }

    /** 1.7.10's own way out of a block: pushed towards the nearest free side; true while it is stuck. */
    @Override
    public boolean pushOutOfBlocks(double x, double y, double z) {
        if (mcc$view() || mcc$entity == null) return super.pushOutOfBlocks(x, y, z);
        World world = mcc$world();
        int bx = MathHelper.floor_double(x), by = MathHelper.floor_double(y), bz = MathHelper.floor_double(z);
        double dx = x - bx, dy = y - by, dz = z - bz;
        if (world.func_147461_a(mcc$get$boundingBox(this)).isEmpty() && !world.isBlockFullCube(bx, by, bz)) return false;
        int side = 3; // up, also when no side is free
        double best = 9999.0D;
        if (!world.isBlockFullCube(bx - 1, by, bz) && dx < best) {
            best = dx;
            side = 0;
        }
        if (!world.isBlockFullCube(bx + 1, by, bz) && 1.0D - dx < best) {
            best = 1.0D - dx;
            side = 1;
        }
        if (!world.isBlockFullCube(bx, by + 1, bz) && 1.0D - dy < best) {
            best = 1.0D - dy;
            side = 3;
        }
        if (!world.isBlockFullCube(bx, by, bz - 1) && dz < best) {
            best = dz;
            side = 4;
        }
        if (!world.isBlockFullCube(bx, by, bz + 1) && 1.0D - dz < best) side = 5;
        float speed = rand.nextFloat() * 0.2F + 0.1F;
        switch (side) {
            case 0 -> mcc$set$motionX(this, -speed);
            case 1 -> mcc$set$motionX(this, speed);
            case 3 -> mcc$set$motionY(this, speed);
            case 4 -> mcc$set$motionZ(this, -speed);
            default -> mcc$set$motionZ(this, speed);
        }
        return true;
    }

    @Override
    public void onCollideWithPlayer(EntityPlayer player) {
        if (mcc$view()) {
            // one of the game's own item entities, given to the player by a mod (a magnet): the game's pickup, with its events
            if (player != null && !mcc$entity.isRemoved()) mcc$entity.playerTouch(player.mcc$player());
            return;
        }
        World world = mcc$world();
        if (world.isRemote || mcc$get$delayBeforeCanPickup(this) > 0) return;
        var event = new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.EntityItemPickupEvent(player, this);
        if (legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event)) return;
        ItemStack stack = getEntityItem();
        var item = stack.getItem();
        int count = stack.mcc$count();
        String owner = getOwner();
        if (mcc$get$delayBeforeCanPickup(this) > 0
                || owner != null && mcc$get$lifespan(this) - mcc$get$age(this) > 200 && !owner.equals(player.getCommandSenderName())) return;
        // modern mods (backpacks, filters) listen to NeoForge's events of the same pickup
        var taker = mcc$entity instanceof ItemEntity && player.mcc$entity instanceof net.minecraft.world.entity.player.Player p ? p : null;
        if (taker != null && net.neoforged.neoforge.event.EventHooks.fireItemPickupPre(mcc$item(), taker).canPickup().isFalse()) return;
        var before = stack.mcc$modern().copy();
        if (event.getResult() != legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event.Result.ALLOW && count > 0
                && !player.inventory.addItemStackToInventory(stack)) return;
        mcc$pickedUp(before);
        mcc$achievements(player, item);
        legacyconnector.v1_7_10.cpw.mods.fml.common.FMLCommonHandler.instance().firePlayerItemPickupEvent(player, this);
        if (taker != null) net.neoforged.neoforge.event.EventHooks.fireItemPickupPost(mcc$item(), taker, before);
        world.playSoundAtEntity(player, "random.pop", 0.2F, ((rand.nextFloat() - rand.nextFloat()) * 0.7F + 1.0F) * 2.0F);
        player.onItemPickup(this, count);
        if (stack.mcc$count() <= 0) setDead();
    }

    /** The achievements of a pickup. */
    public void mcc$achievements(EntityPlayer player, Item item) {
        if (item == Item.getItemFromBlock(Blocks.log)) player.triggerAchievement(AchievementList.mineWood);
        if (item == Item.getItemFromBlock(Blocks.log2)) player.triggerAchievement(AchievementList.mineWood);
        if (item == Items.leather) player.triggerAchievement(AchievementList.killCow);
        if (item == Items.diamond) player.triggerAchievement(AchievementList.diamonds);
        if (item == Items.blaze_rod) player.triggerAchievement(AchievementList.blazeRod);
        if (item == Items.diamond && getThrower() != null) {
            var thrower = mcc$world().getPlayerEntityByName(getThrower());
            if (thrower != null && thrower != player) thrower.triggerAchievement(AchievementList.field_150966_x);
        }
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (mcc$view()) return super.attackEntityFrom(source, amount);
        if (isEntityInvulnerable()) return false;
        if (getEntityItem().getItem() == Items.nether_star && source.isExplosion()) return false;
        setBeenAttacked();
        health = (int) (health - amount);
        if (health <= 0) setDead();
        return false;
    }

    @Override
    public void dealFireDamage(int amount) {
        attackEntityFrom(DamageSource.inFire, amount);
    }

    /** An item is only pushed by water: it stays on fire in it. */
    @Override
    public boolean handleWaterMovement() {
        return mcc$entity != null && mcc$inWaterBlocks();
    }

    @Override
    protected boolean canTriggerWalking() {
        return false;
    }

    @Override
    public boolean canAttackWithItem() {
        return false;
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        if (mcc$view()) return; // the modern item saved itself, under the same keys
        tag.setShort("Health", (byte) health);
        tag.setShort("Age", (short) mcc$get$age(this));
        tag.setInteger("Lifespan", mcc$get$lifespan(this));
        if (getThrower() != null) tag.setString("Thrower", getThrower());
        if (getOwner() != null) tag.setString("Owner", getOwner());
        tag.setTag("Item", getEntityItem().writeToNBT(new NBTTagCompound()));
    }

    /**
     * 1.7.10 always wrote "Item". A save without it comes from an earlier version of this layer, which wrote only what the mod's own method did: the
     * stack is then left to that method, before or after this one, and the entity is not removed for having none.
     */
    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        if (mcc$view()) return;
        if (tag.hasKey("Health")) health = tag.getShort("Health") & 255;
        mcc$set$age(this, tag.getShort("Age"));
        if (tag.hasKey("Owner", 8)) setOwner(tag.getString("Owner"));
        if (tag.hasKey("Thrower", 8)) setThrower(tag.getString("Thrower"));
        if (tag.hasKey("Item")) {
            setEntityItemStack(ItemStack.loadItemStackFromNBT(tag.getCompoundTag("Item")));
            ItemStack stack = mcc$watchedStack();
            if (stack == null || stack.mcc$count() <= 0) setDead();
        }
        if (tag.hasKey("Lifespan")) mcc$set$lifespan(this, tag.getInteger("Lifespan"));
    }

    // Members125 batch 1

    /** Phantom field {@code EntityItem.item} of 1.2.5 (the stack the entity carries; 1.3 hid it behind {@code getEntityItem}). */
    public static ItemStack mcc$get$mcc125$item(EntityItem e) {
        return e.getEntityItem();
    }

    public static void mcc$set$mcc125$item(EntityItem e, ItemStack stack) {
        e.setEntityItemStack(stack);
    }
}
