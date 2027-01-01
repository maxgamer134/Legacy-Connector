package legacyconnector.v1_12_2.net.minecraft.entity.item;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.EntityDataManager;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraft.util.math.Rotations;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2 armour stand: a view of the modern one (poses, small, arms, base plate, marker). */
public class EntityArmorStand extends legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase {
    public static final DataParameter<Byte> STATUS =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityArmorStand.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BYTE, net.minecraft.world.entity.decoration.ArmorStand.class, "DATA_CLIENT_FLAGS");
    public static final DataParameter<Rotations> HEAD_ROTATION =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.game(EntityArmorStand.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.ROTATIONS, net.minecraft.world.entity.decoration.ArmorStand.class,
                    (v, m) -> mcc$of(m.getHeadPose()),
                    (v, m, value) -> m.setHeadPose(value.mcc$modern()));
    public static final DataParameter<Rotations> BODY_ROTATION =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.game(EntityArmorStand.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.ROTATIONS, net.minecraft.world.entity.decoration.ArmorStand.class,
                    (v, m) -> mcc$of(m.getBodyPose()),
                    (v, m, value) -> m.setBodyPose(value.mcc$modern()));
    public static final DataParameter<Rotations> LEFT_ARM_ROTATION =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.game(EntityArmorStand.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.ROTATIONS, net.minecraft.world.entity.decoration.ArmorStand.class,
                    (v, m) -> mcc$of(m.getLeftArmPose()),
                    (v, m, value) -> m.setLeftArmPose(value.mcc$modern()));
    public static final DataParameter<Rotations> RIGHT_ARM_ROTATION =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.game(EntityArmorStand.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.ROTATIONS, net.minecraft.world.entity.decoration.ArmorStand.class,
                    (v, m) -> mcc$of(m.getRightArmPose()),
                    (v, m, value) -> m.setRightArmPose(value.mcc$modern()));
    public static final DataParameter<Rotations> LEFT_LEG_ROTATION =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.game(EntityArmorStand.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.ROTATIONS, net.minecraft.world.entity.decoration.ArmorStand.class,
                    (v, m) -> mcc$of(m.getLeftLegPose()),
                    (v, m, value) -> m.setLeftLegPose(value.mcc$modern()));
    public static final DataParameter<Rotations> RIGHT_LEG_ROTATION =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.game(EntityArmorStand.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.ROTATIONS, net.minecraft.world.entity.decoration.ArmorStand.class,
                    (v, m) -> mcc$of(m.getRightLegPose()),
                    (v, m, value) -> m.setRightLegPose(value.mcc$modern()));

    public EntityArmorStand(World world) {
        super(world);
        mcc$kindSize(0.5F, 1.975F);
    }

    public EntityArmorStand(World world, double x, double y, double z) {
        this(world);
        setPosition(x, y, z);
    }

    protected EntityArmorStand(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    /** Phantom: the bits of the slots players cannot use, and the world time of the last punch. */
    @Deprecated
    public int disabledSlots;
    private int mcc$local_disabledSlots;
    @Deprecated
    public long punchCooldown;
    private long mcc$local_punchCooldown;

    public static int mcc$get$disabledSlots(EntityArmorStand e) {
        var m = e.mcc$entity instanceof net.minecraft.world.entity.decoration.ArmorStand s ? s : null;
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.ARMOR_STAND_DISABLED_SLOTS.getInt(m) : e.mcc$local_disabledSlots;
    }

    public static void mcc$set$disabledSlots(EntityArmorStand e, int v) {
        var m = e.mcc$entity instanceof net.minecraft.world.entity.decoration.ArmorStand s ? s : null;
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.ARMOR_STAND_DISABLED_SLOTS.set(m, v);
        else e.mcc$local_disabledSlots = v;
    }

    public static long mcc$get$punchCooldown(EntityArmorStand e) {
        var m = e.mcc$entity instanceof net.minecraft.world.entity.decoration.ArmorStand s ? s : null;
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.ARMOR_STAND_PUNCH_COOLDOWN.getLong(m) : e.mcc$local_punchCooldown;
    }

    public static void mcc$set$punchCooldown(EntityArmorStand e, long v) {
        var m = e.mcc$entity instanceof net.minecraft.world.entity.decoration.ArmorStand s ? s : null;
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.ARMOR_STAND_PUNCH_COOLDOWN.set(m, v);
        else e.mcc$local_punchCooldown = v;
    }

    private net.minecraft.world.entity.decoration.ArmorStand mcc$stand() {
        return !mcc$hosted() && mcc$entity instanceof net.minecraft.world.entity.decoration.ArmorStand a ? a : null;
    }

    private static Rotations mcc$of(net.minecraft.core.Rotations r) {
        return new Rotations(r.getX(), r.getY(), r.getZ());
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(STATUS, (byte) 0);
        dataManager.register(HEAD_ROTATION, MCC$DEFAULTS[0]);
        dataManager.register(BODY_ROTATION, MCC$DEFAULTS[1]);
        dataManager.register(LEFT_ARM_ROTATION, MCC$DEFAULTS[2]);
        dataManager.register(RIGHT_ARM_ROTATION, MCC$DEFAULTS[3]);
        dataManager.register(LEFT_LEG_ROTATION, MCC$DEFAULTS[4]);
        dataManager.register(RIGHT_LEG_ROTATION, MCC$DEFAULTS[5]);
    }

    private boolean mcc$flag(int mask) {
        Byte b = dataManager.get(STATUS);
        return b != null && (b & mask) != 0;
    }

    private void mcc$flag(int mask, boolean on) {
        var a = mcc$stand();
        if (a != null) {
            byte flags = a.getEntityData().get(net.minecraft.world.entity.decoration.ArmorStand.DATA_CLIENT_FLAGS);
            a.getEntityData().set(net.minecraft.world.entity.decoration.ArmorStand.DATA_CLIENT_FLAGS, (byte) (on ? flags | mask : flags & ~mask));
            return;
        }
        Byte b = dataManager.get(STATUS);
        byte flags = b == null ? 0 : b;
        dataManager.set(STATUS, (byte) (on ? flags | mask : flags & ~mask));
        if (mask != 1 && mask != 16) return;
        if (hasMarker()) setSize(0.0F, 0.0F);
        else if (isSmall()) setSize(0.25F, 0.9875F);
        else setSize(0.5F, 1.975F);
    }

    private void setSmall(boolean small) {
        mcc$flag(1, small);
    }

    private void setShowArms(boolean arms) {
        mcc$flag(4, arms);
    }

    private void setNoBasePlate(boolean without) {
        mcc$flag(8, without);
    }

    private void setMarker(boolean marker) {
        mcc$flag(16, marker);
    }

    private static final legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot[] MCC$ARMOR = {legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.FEET,
            legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.LEGS, legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.CHEST,
            legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.HEAD};
    private static final legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot[] MCC$HANDS = {legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.MAINHAND,
            legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.OFFHAND};

    @Override
    public void writeEntityToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$stand() != null && mcc$ownTag(tag)) return;
        if (!mcc$itemsKept(tag)) {
            tag.setTag("ArmorItems", mcc$items(MCC$ARMOR));
            tag.setTag("HandItems", mcc$items(MCC$HANDS));
        }
        tag.setBoolean("Invisible", isInvisible());
        tag.setBoolean("Small", isSmall());
        tag.setBoolean("ShowArms", getShowArms());
        tag.setInteger("DisabledSlots", mcc$get$disabledSlots(this));
        tag.setBoolean("NoBasePlate", hasNoBasePlate());
        if (hasMarker()) tag.setBoolean("Marker", true);
        var pose = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
        for (int i = 0; i < MCC$PARTS.length; i++) {
            var turned = mcc$part(i);
            if (!MCC$DEFAULTS[i].equals(turned)) pose.setTag(MCC$PARTS[i], turned.writeToNBT());
        }
        tag.setTag("Pose", pose);
    }

    @Override
    public void readEntityFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$ownTag(tag) && (mcc$stand() != null || mcc$itemsKept(tag))) {
            mcc$olderSlots(tag, "ArmorItems", MCC$ARMOR);
            mcc$olderSlots(tag, "HandItems", MCC$HANDS);
        }
        if (mcc$stand() != null && mcc$ownTag(tag)) return;
        if (!mcc$itemsKept(tag)) {
            mcc$items(tag, "ArmorItems", MCC$ARMOR);
            mcc$items(tag, "HandItems", MCC$HANDS);
        }
        // a world saved before the layer wrote these keys has none of them: the stand stays as the mod's constructor made it
        if (mcc$ownTag(tag) && java.util.Arrays.stream(MCC$KEYS).noneMatch(tag::hasKey)) return;
        setInvisible(tag.getBoolean("Invisible"));
        setSmall(tag.getBoolean("Small"));
        setShowArms(tag.getBoolean("ShowArms"));
        mcc$set$disabledSlots(this, tag.getInteger("DisabledSlots"));
        setNoBasePlate(tag.getBoolean("NoBasePlate"));
        setMarker(tag.getBoolean("Marker"));
        mcc$set$noClip(this, hasNoGravity());
        var pose = tag.getCompoundTag("Pose");
        for (int i = 0; i < MCC$PARTS.length; i++) {
            var list = pose.getTagList(MCC$PARTS[i], 5);
            mcc$part(i, list.tagCount() == 0 ? MCC$DEFAULTS[i] : new Rotations(list));
        }
    }

    private static final String[] MCC$KEYS = {"Invisible", "Small", "ShowArms", "DisabledSlots", "NoBasePlate", "Marker", "Pose"};
    private static final String[] MCC$PARTS = {"Head", "Body", "LeftArm", "RightArm", "LeftLeg", "RightLeg"};
    private static final Rotations[] MCC$DEFAULTS = {new Rotations(0.0F, 0.0F, 0.0F), new Rotations(0.0F, 0.0F, 0.0F), new Rotations(-10.0F, 0.0F, -10.0F),
            new Rotations(-15.0F, 0.0F, 10.0F), new Rotations(-1.0F, 0.0F, -1.0F), new Rotations(1.0F, 0.0F, 1.0F)};

    private Rotations mcc$part(int i) {
        return switch (i) {
            case 0 -> getHeadRotation();
            case 1 -> getBodyRotation();
            case 2 -> getLeftArmRotation();
            case 3 -> getRightArmRotation();
            case 4 -> getLeftLegRotation();
            default -> getRightLegRotation();
        };
    }

    private void mcc$part(int i, Rotations r) {
        switch (i) {
            case 0 -> setHeadRotation(r);
            case 1 -> setBodyRotation(r);
            case 2 -> setLeftArmRotation(r);
            case 3 -> setRightArmRotation(r);
            case 4 -> setLeftLegRotation(r);
            default -> setRightLegRotation(r);
        }
    }

    /**
     * Whether the modern mob that hosts a mod's own stand has these two lists in {@code tag} already, in the present game's shape. It wrote them and has
     * read them; 1.12.2's shape in their place could not be read by it, nor its shape by 1.12.2's reader.
     */
    private boolean mcc$itemsKept(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        return mcc$ownTag(tag) && mcc$entity instanceof net.minecraft.world.entity.Mob;
    }

    private legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList mcc$items(legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot[] slots) {
        var list = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList();
        for (var slot : slots) {
            var item = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
            var stack = getItemStackFromSlot(slot);
            if (!stack.isEmpty()) stack.writeToNBT(item);
            list.appendTag(item);
        }
        return list;
    }

    private void mcc$items(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag, String key, legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot[] slots) {
        if (!tag.hasKey(key, 9)) return;
        var list = tag.getTagList(key, 10);
        for (int i = 0; i < slots.length; i++) mcc$putLoaded(slots[i], list.getCompoundTagAt(i));
    }

    /** A small stand counts as a child: half the eye height. */
    @Override
    public boolean isChild() {
        return isSmall();
    }

    public boolean isSmall() {
        var a = mcc$stand();
        return a != null ? a.isSmall() : mcc$flag(1);
    }

    public boolean getShowArms() {
        var a = mcc$stand();
        return a != null ? a.isShowArms() : mcc$flag(4);
    }

    public boolean hasNoBasePlate() {
        var a = mcc$stand();
        return a != null ? a.isNoBasePlate() : mcc$flag(8);
    }

    public boolean hasMarker() {
        var a = mcc$stand();
        return a != null ? a.isMarker() : mcc$flag(16);
    }

    public Rotations getHeadRotation() {
        var a = mcc$stand();
        if (a != null) return mcc$of(a.getHeadPose());
        return dataManager.get(HEAD_ROTATION);
    }

    public void setHeadRotation(Rotations r) {
        var a = mcc$stand();
        if (a != null && r != null) a.setHeadPose(r.mcc$modern());
        else if (r != null) dataManager.set(HEAD_ROTATION, r);
    }

    public Rotations getBodyRotation() {
        var a = mcc$stand();
        if (a != null) return mcc$of(a.getBodyPose());
        return dataManager.get(BODY_ROTATION);
    }

    public void setBodyRotation(Rotations r) {
        var a = mcc$stand();
        if (a != null && r != null) a.setBodyPose(r.mcc$modern());
        else if (r != null) dataManager.set(BODY_ROTATION, r);
    }

    public Rotations getLeftArmRotation() {
        var a = mcc$stand();
        if (a != null) return mcc$of(a.getLeftArmPose());
        return dataManager.get(LEFT_ARM_ROTATION);
    }

    public void setLeftArmRotation(Rotations r) {
        var a = mcc$stand();
        if (a != null && r != null) a.setLeftArmPose(r.mcc$modern());
        else if (r != null) dataManager.set(LEFT_ARM_ROTATION, r);
    }

    public Rotations getRightArmRotation() {
        var a = mcc$stand();
        if (a != null) return mcc$of(a.getRightArmPose());
        return dataManager.get(RIGHT_ARM_ROTATION);
    }

    public void setRightArmRotation(Rotations r) {
        var a = mcc$stand();
        if (a != null && r != null) a.setRightArmPose(r.mcc$modern());
        else if (r != null) dataManager.set(RIGHT_ARM_ROTATION, r);
    }

    public Rotations getLeftLegRotation() {
        var a = mcc$stand();
        if (a != null) return mcc$of(a.getLeftLegPose());
        return dataManager.get(LEFT_LEG_ROTATION);
    }

    public void setLeftLegRotation(Rotations r) {
        var a = mcc$stand();
        if (a != null && r != null) a.setLeftLegPose(r.mcc$modern());
        else if (r != null) dataManager.set(LEFT_LEG_ROTATION, r);
    }

    public Rotations getRightLegRotation() {
        var a = mcc$stand();
        if (a != null) return mcc$of(a.getRightLegPose());
        return dataManager.get(RIGHT_LEG_ROTATION);
    }

    public void setRightLegRotation(Rotations r) {
        var a = mcc$stand();
        if (a != null && r != null) a.setRightLegPose(r.mcc$modern());
        else if (r != null) dataManager.set(RIGHT_LEG_ROTATION, r);
    }

    @Override
    protected legacyconnector.v1_12_2.net.minecraft.util.SoundEvent getHurtSound(legacyconnector.v1_12_2.net.minecraft.util.DamageSource source) {
        return legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_ARMORSTAND_HIT;
    }

    @Override
    protected legacyconnector.v1_12_2.net.minecraft.util.SoundEvent getDeathSound() {
        return legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_ARMORSTAND_BREAK;
    }

    @Override
    protected legacyconnector.v1_12_2.net.minecraft.util.SoundEvent getFallSound(int height) {
        return legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_ARMORSTAND_FALL;
    }

    @Override
    public float getEyeHeight() {
        return mcc$hosted() ? mcc$get$height(this) * (isChild() ? 0.5F : 0.9F) : super.getEyeHeight();
    }

    // ------------------------------------------------------------------ a mod's own stand: dressed by hand, knocked apart, never pushed

    @Override
    public EnumActionResult applyPlayerInteraction(EntityPlayer player, Vec3d vec, EnumHand hand) {
        if (mcc$stand() != null) return super.applyPlayerInteraction(player, vec, hand);
        ItemStack held = player.getHeldItem(hand);
        if (hasMarker() || held.getItem() == legacyconnector.v1_12_2.net.minecraft.init.Items.NAME_TAG) return EnumActionResult.PASS;
        if (mcc$get$world(this).isRemote || player.isSpectator()) return EnumActionResult.SUCCESS;
        EntityEquipmentSlot slot = legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving.getSlotForItemStack(held);
        if (held.isEmpty()) {
            EntityEquipmentSlot clicked = getClickedSlot(vec);
            if (mcc$disabled(clicked)) clicked = slot;
            if (hasItemInSlot(clicked)) mcc$swap(player, clicked, held, hand);
        } else {
            if (mcc$disabled(slot)) return EnumActionResult.FAIL;
            if (slot.getSlotType() == EntityEquipmentSlot.Type.HAND && !getShowArms()) return EnumActionResult.FAIL;
            mcc$swap(player, slot, held, hand);
        }
        return EnumActionResult.SUCCESS;
    }

    /** The piece at the height that was clicked. */
    protected EntityEquipmentSlot getClickedSlot(Vec3d vec) {
        boolean small = isSmall();
        double y = small ? vec.y * 2.0D : vec.y;
        if (y >= 0.1D && y < 0.1D + (small ? 0.8D : 0.45D) && hasItemInSlot(EntityEquipmentSlot.FEET)) return EntityEquipmentSlot.FEET;
        if (y >= 0.9D + (small ? 0.3D : 0.0D) && y < 0.9D + (small ? 1.0D : 0.7D) && hasItemInSlot(EntityEquipmentSlot.CHEST)) return EntityEquipmentSlot.CHEST;
        if (y >= 0.4D && y < 0.4D + (small ? 1.0D : 0.8D) && hasItemInSlot(EntityEquipmentSlot.LEGS)) return EntityEquipmentSlot.LEGS;
        if (y >= 1.6D && hasItemInSlot(EntityEquipmentSlot.HEAD)) return EntityEquipmentSlot.HEAD;
        return EntityEquipmentSlot.MAINHAND;
    }

    private boolean mcc$disabled(EntityEquipmentSlot slot) {
        return (mcc$get$disabledSlots(this) & 1 << slot.getSlotIndex()) != 0;
    }

    private void mcc$swap(EntityPlayer player, EntityEquipmentSlot slot, ItemStack held, EnumHand hand) {
        ItemStack worn = getItemStackFromSlot(slot);
        int off = mcc$get$disabledSlots(this);
        if (!worn.isEmpty() && (off & 1 << slot.getSlotIndex() + 8) != 0 || worn.isEmpty() && (off & 1 << slot.getSlotIndex() + 16) != 0) return;
        boolean creative = legacyconnector.v1_12_2.net.minecraft.entity.player.PlayerCapabilities.mcc$get$isCreativeMode(EntityPlayer.mcc$get$capabilities(player));
        if (creative && worn.isEmpty() && !held.isEmpty()) {
            ItemStack one = held.copy();
            one.setCount(1);
            setItemStackToSlot(slot, one);
        } else if (!held.isEmpty() && held.getCount() > 1) {
            if (!worn.isEmpty()) return;
            ItemStack one = held.copy();
            one.setCount(1);
            setItemStackToSlot(slot, one);
            held.shrink(1);
        } else {
            setItemStackToSlot(slot, held);
            player.setHeldItem(hand, worn);
        }
    }

    /** It has no wounds: a second punch within a moment takes it down, an explosion at once, fire bit by bit; nothing else touches it. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (mcc$stand() != null) return super.attackEntityFrom(source, amount);
        World world = mcc$get$world(this);
        if (world.isRemote || mcc$get$isDead(this)) return false;
        if (DamageSource.OUT_OF_WORLD.equals(source)) {
            setDead();
            return false;
        }
        if (isEntityInvulnerable(source) || isInvisible() || hasMarker()) return false;
        if (source.isExplosion()) {
            mcc$dropContents();
            setDead();
            return false;
        }
        if (DamageSource.IN_FIRE.equals(source)) {
            if (isBurning()) mcc$damage(0.15F);
            else setFire(5);
            return false;
        }
        if (DamageSource.ON_FIRE.equals(source) && getHealth() > 0.5F) {
            mcc$damage(4.0F);
            return false;
        }
        boolean arrow = "arrow".equals(source.getDamageType());
        if (!arrow && !"player".equals(source.getDamageType())) return false;
        if (source.getImmediateSource() instanceof legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityArrow shot) shot.setDead();
        if (source.getTrueSource() instanceof EntityPlayer player
                && !legacyconnector.v1_12_2.net.minecraft.entity.player.PlayerCapabilities.mcc$get$allowEdit(EntityPlayer.mcc$get$capabilities(player))) return false;
        if (source.isCreativePlayer()) {
            mcc$brokenSound();
            mcc$splinters();
            setDead();
            return false;
        }
        long now = world.getTotalWorldTime();
        if (now - mcc$get$punchCooldown(this) > 5L && !arrow) {
            world.setEntityState(this, (byte) 32);
            mcc$set$punchCooldown(this, now);
        } else {
            Block.spawnAsEntity(world, new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(this), new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.ARMOR_STAND));
            mcc$dropContents();
            mcc$splinters();
            setDead();
        }
        return false;
    }

    @Override
    public void handleStatusUpdate(byte id) {
        if (id != 32 || mcc$stand() != null) {
            super.handleStatusUpdate(id);
            return;
        }
        World world = mcc$get$world(this);
        if (!world.isRemote) return;
        world.playSound(mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this), legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_ARMORSTAND_HIT,
                getSoundCategory(), 0.3F, 1.0F, false);
        mcc$set$punchCooldown(this, world.getTotalWorldTime());
    }

    private void mcc$damage(float amount) {
        float left = getHealth() - amount;
        if (left <= 0.5F) {
            mcc$dropContents();
            setDead();
        } else {
            setHealth(left);
        }
    }

    private void mcc$dropContents() {
        mcc$brokenSound();
        for (var slots : new EntityEquipmentSlot[][] {MCC$HANDS, MCC$ARMOR}) {
            for (EntityEquipmentSlot slot : slots) {
                ItemStack stack = getItemStackFromSlot(slot);
                if (stack.isEmpty()) continue;
                Block.spawnAsEntity(mcc$get$world(this), new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(this).up(), stack.copy());
                setItemStackToSlot(slot, ItemStack.EMPTY);
            }
        }
    }

    private void mcc$brokenSound() {
        mcc$get$world(this).playSound((EntityPlayer) null, mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this),
                legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_ARMORSTAND_BREAK, getSoundCategory(), 1.0F, 1.0F);
    }

    private void mcc$splinters() {
        if (!(mcc$get$world(this) instanceof legacyconnector.v1_12_2.net.minecraft.world.WorldServer server)) return;
        float width = mcc$get$width(this);
        float height = mcc$get$height(this);
        server.spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.BLOCK_DUST, mcc$get$posX(this), mcc$get$posY(this) + height / 1.5D, mcc$get$posZ(this),
                10, width / 4.0F, height / 4.0F, width / 4.0F, 0.05D, Block.getStateId(legacyconnector.v1_12_2.net.minecraft.init.Blocks.PLANKS.getDefaultState()));
    }

    @Override
    public boolean canBePushed() {
        return false;
    }

    @Override
    protected void collideWithEntity(legacyconnector.v1_12_2.net.minecraft.entity.Entity other) {
        if (mcc$stand() != null) super.collideWithEntity(other);
    }

    /** Only a cart that somebody can ride bumps into it. */
    @Override
    protected void collideWithNearbyEntities() {
        if (mcc$stand() != null) {
            super.collideWithNearbyEntities();
            return;
        }
        for (Object near : mcc$get$world(this).getEntitiesWithinAABBExcludingEntity(this, getEntityBoundingBox())) {
            if (near instanceof EntityMinecart cart && cart.canBeRidden() && getDistanceSq(cart) <= 0.2D) cart.applyEntityCollision(this);
        }
    }

    @Override
    public boolean canBeCollidedWith() {
        return super.canBeCollidedWith() && !hasMarker();
    }

    @Override
    public void onKillCommand() {
        setDead();
    }

    @Override
    public boolean isImmuneToExplosions() {
        return isInvisible();
    }

    /** The visibility it was given, which its effects do not change. */
    private boolean canInteract;

    @Override
    public void setInvisible(boolean invisible) {
        canInteract = invisible;
        super.setInvisible(invisible);
    }

    @Override
    protected void updatePotionMetadata() {
        setInvisible(canInteract);
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.block.material.EnumPushReaction getPushReaction() {
        return hasMarker() ? legacyconnector.v1_12_2.net.minecraft.block.material.EnumPushReaction.IGNORE : super.getPushReaction();
    }

    @Override
    public void onStruckByLightning(legacyconnector.v1_12_2.net.minecraft.entity.effect.EntityLightningBolt bolt) {
    }

    @Override
    public boolean canBeHitWithPotion() {
        return false;
    }

    @Override
    public boolean attackable() {
        return false;
    }

    @Override
    public boolean isServerWorld() {
        return super.isServerWorld() && !hasNoGravity();
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.EnumHandSide getPrimaryHand() {
        return legacyconnector.v1_12_2.net.minecraft.util.EnumHandSide.RIGHT;
    }

    @Override
    public double getYOffset() {
        return hasMarker() ? 0.0D : 0.10000000149011612D;
    }

    @Override
    public boolean isInRangeToRenderDist(double distanceSq) {
        double size = getEntityBoundingBox().getAverageEdgeLength() * 4.0D;
        if (Double.isNaN(size) || size == 0.0D) size = 4.0D;
        size *= 64.0D;
        return distanceSq < size * size;
    }

    @Override
    public void travel(float strafe, float vertical, float forward) {
        if (!hasNoGravity()) super.travel(strafe, vertical, forward);
    }
}
