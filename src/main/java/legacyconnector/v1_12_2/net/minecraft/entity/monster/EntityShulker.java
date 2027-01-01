package legacyconnector.v1_12_2.net.minecraft.entity.monster;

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

/** 1.12.2 shulker: sits on a block face and shoots homing bullets (a view reads the modern shulker). */
public class EntityShulker extends EntityGolem implements IMob {
    public EntityShulker(World world) {
        super(world);
        experienceValue = 5;
        mcc$kindSize(1.0F, 1.0F);
        if (mcc$existingNativeView()) return;
        mcc$set$isImmuneToFire(this, true);
        mcc$set$prevRenderYawOffset(this, 180.0F);
        mcc$set$renderYawOffset(this, 180.0F);
    }

    protected EntityShulker(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.monster.Shulker mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.monster.Shulker m ? m : null;
    }

    /** Phantom: how far the shell is open now and a tick ago, and the ticks left of the slide to a new block. */
    @Deprecated
    public float prevPeekAmount;
    private float mcc$local_prevPeekAmount;
    @Deprecated
    public float peekAmount;
    private float mcc$local_peekAmount;
    @Deprecated
    public int clientSideTeleportInterpolation;
    private int mcc$local_clientSideTeleportInterpolation;

    public static float mcc$get$prevPeekAmount(EntityShulker e) {
        var m = e.mcc$self();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.SHULKER_PREV_PEEK_AMOUNT.getFloat(m) : e.mcc$local_prevPeekAmount;
    }

    public static void mcc$set$prevPeekAmount(EntityShulker e, float v) {
        var m = e.mcc$self();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.SHULKER_PREV_PEEK_AMOUNT.set(m, v);
        else e.mcc$local_prevPeekAmount = v;
    }

    public static float mcc$get$peekAmount(EntityShulker e) {
        var m = e.mcc$self();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.SHULKER_PEEK_AMOUNT.getFloat(m) : e.mcc$local_peekAmount;
    }

    public static void mcc$set$peekAmount(EntityShulker e, float v) {
        var m = e.mcc$self();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.SHULKER_PEEK_AMOUNT.set(m, v);
        else e.mcc$local_peekAmount = v;
    }

    public static int mcc$get$clientSideTeleportInterpolation(EntityShulker e) {
        var m = e.mcc$self();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.SHULKER_CLIENT_SIDE_TELEPORT_INTERPOLATION.getInt(m) : e.mcc$local_clientSideTeleportInterpolation;
    }

    public static void mcc$set$clientSideTeleportInterpolation(EntityShulker e, int v) {
        var m = e.mcc$self();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.SHULKER_CLIENT_SIDE_TELEPORT_INTERPOLATION.set(m, v);
        else e.mcc$local_clientSideTeleportInterpolation = v;
    }

    public legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos getAttachmentPos() {
        var m = mcc$self();
        return m != null && !mcc$hosted() ? legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(m.blockPosition()) : dataManager.get(ATTACHED_BLOCK_POS).orNull();
    }

    public void setAttachmentPos(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        if (!mcc$view()) dataManager.set(ATTACHED_BLOCK_POS, com.google.common.base.Optional.fromNullable(pos));
        else if (pos != null) setPosition(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D);
    }

    /** Ticks left of the slide to the block it moved to, and the block it slides from (null: it does not slide). */
    public int getClientTeleportInterp() {
        return mcc$get$clientSideTeleportInterpolation(this);
    }

    public legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos getOldAttachPos() {
        if (mcc$hosted()) return currentAttachmentPosition;
        var m = mcc$self();
        if (m == null) return null;
        var from = (net.minecraft.core.BlockPos) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.SHULKER_CLIENT_OLD_ATTACH_POSITION.getObject(m);
        return from == null ? null : legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(from);
    }

    public boolean isAttachedToBlock() {
        return getOldAttachPos() != null && getAttachmentPos() != null;
    }

    public legacyconnector.v1_12_2.net.minecraft.util.EnumFacing getAttachmentFacing() {
        var m = mcc$self();
        return m != null && !mcc$hosted() ? legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.mcc$of(m.getAttachFace()) : dataManager.get(ATTACHED_FACE);
    }

    public legacyconnector.v1_12_2.net.minecraft.item.EnumDyeColor getColor() {
        if (!mcc$view()) return legacyconnector.v1_12_2.net.minecraft.item.EnumDyeColor.byMetadata(dataManager.get(COLOR));
        var m = mcc$self();
        var c = m == null ? null : m.getColor();
        return c == null ? legacyconnector.v1_12_2.net.minecraft.item.EnumDyeColor.PURPLE : legacyconnector.v1_12_2.net.minecraft.item.EnumDyeColor.byMetadata(c.getId());
    }

    /** How far the shell is open (0 closed, 1 fully open) at the partial tick: the modern shulker's own animation. */
    public float getClientPeekAmount(float partialTicks) {
        var m = mcc$self();
        if (m != null && !mcc$hosted()) return m.getClientPeekAmount(partialTicks);
        float before = mcc$get$prevPeekAmount(this);
        return before + (mcc$get$peekAmount(this) - before) * partialTicks;
    }

    /**
     * Sets how open the shell is (0 closed, up to 100 fully open): a closed shell takes the armour bonus and plays the close sound, an
     * opened one the open sound (the modern shulker's own setter does all of it).
     */
    public void updateArmorModifier(int peek) {
        if (mcc$hosted()) {
            if (!mcc$get$world(this).isRemote) {
                var armor = getEntityAttribute(SharedMonsterAttributes.ARMOR);
                armor.removeModifier(COVERED_ARMOR_BONUS_MODIFIER);
                if (peek == 0) armor.applyModifier(COVERED_ARMOR_BONUS_MODIFIER);
                playSound(legacy(peek == 0 ? SoundEvents.SHULKER_CLOSE : SoundEvents.SHULKER_OPEN), 1.0F, 1.0F);
            }
            dataManager.set(PEEK_TICK, (byte) peek);
            return;
        }
        var m = mcc$self();
        if (m == null) return;
        try {
            var method = net.neoforged.fml.util.ObfuscationReflectionHelper.findMethod(net.minecraft.world.entity.monster.Shulker.class, "setRawPeekAmount", int.class);
            method.invoke(m, peek);
        } catch (ReflectiveOperationException | RuntimeException e) {
            // keeps the shell as it is
        }
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(30.0D);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return legacy(SoundEvents.SHULKER_AMBIENT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return legacy(isClosed() ? SoundEvents.SHULKER_HURT_CLOSED : SoundEvents.SHULKER_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return legacy(SoundEvents.SHULKER_DEATH);
    }

    @Override
    protected ResourceLocation getLootTable() {
        return new ResourceLocation("minecraft", "entities/shulker");
    }

    private static final org.kylebeep.legacyconnector.core.entity.GameData<net.minecraft.core.Direction> MCC$FACE =
            new org.kylebeep.legacyconnector.core.entity.GameData<>(net.minecraft.world.entity.monster.Shulker.class, "DATA_ATTACH_FACE_ID");
    private static final org.kylebeep.legacyconnector.core.entity.GameData<Byte> MCC$COLOR =
            new org.kylebeep.legacyconnector.core.entity.GameData<>(net.minecraft.world.entity.monster.Shulker.class, "DATA_COLOR_ID");
    protected static final DataParameter<legacyconnector.v1_12_2.net.minecraft.util.EnumFacing> ATTACHED_FACE =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.game(EntityShulker.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.FACING, net.minecraft.world.entity.monster.Shulker.class,
                    (v, m) -> v.getAttachmentFacing(),
                    (v, m, value) -> MCC$FACE.set(m, value.mcc$modern()));
    protected static final DataParameter<com.google.common.base.Optional<legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos>> ATTACHED_BLOCK_POS =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.game(EntityShulker.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.OPTIONAL_BLOCK_POS, net.minecraft.world.entity.monster.Shulker.class,
                    (v, m) -> com.google.common.base.Optional.fromNullable(v.getAttachmentPos()),
                    (v, m, value) -> v.setAttachmentPos(value.orNull()));
    protected static final DataParameter<Byte> PEEK_TICK =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityShulker.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BYTE, net.minecraft.world.entity.monster.Shulker.class, "DATA_PEEK_ID");
    protected static final DataParameter<Byte> COLOR =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.game(EntityShulker.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BYTE, net.minecraft.world.entity.monster.Shulker.class,
                    (v, m) -> (byte) v.getColor().getMetadata(),
                    (v, m, value) -> MCC$COLOR.set(m, value));

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(ATTACHED_FACE, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.DOWN);
        dataManager.register(ATTACHED_BLOCK_POS, com.google.common.base.Optional.absent());
        dataManager.register(PEEK_TICK, (byte) 0);
        dataManager.register(COLOR, (byte) legacyconnector.v1_12_2.net.minecraft.item.EnumDyeColor.PURPLE.getMetadata());
    }

    /** How far the shell is to open (0 to 100). */
    public int getPeekTick() {
        return mcc$view() ? mcc$saved().getByte("Peek") : dataManager.get(PEEK_TICK);
    }

    private boolean mcc$view() {
        return mcc$self() != null && !mcc$hosted();
    }

    @Override
    public void writeEntityToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$view() && mcc$ownTag(tag)) return;
        if (mcc$view()) {
            mcc$writeKept(tag, "AttachFace", "Peek", "Color");
        } else {
            tag.setByte("AttachFace", (byte) dataManager.get(ATTACHED_FACE).getIndex());
            tag.setByte("Peek", dataManager.get(PEEK_TICK));
            tag.setByte("Color", dataManager.get(COLOR));
        }
        var at = getAttachmentPos();
        if (at == null) return;
        tag.setInteger("APX", at.getX());
        tag.setInteger("APY", at.getY());
        tag.setInteger("APZ", at.getZ());
    }

    @Override
    public void readEntityFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$view() && mcc$ownTag(tag)) return;
        if (mcc$view()) {
            mcc$readKept(tag, "AttachFace", "Peek", "Color");
        } else {
            dataManager.set(ATTACHED_FACE, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.byIndex(tag.getByte("AttachFace")));
            dataManager.set(PEEK_TICK, tag.getByte("Peek"));
            // a save of the layer's from before had no colour: it stays purple
            if (tag.hasKey("Color", 99) || !mcc$ownTag(tag)) dataManager.set(COLOR, tag.getByte("Color"));
        }
        if (tag.hasKey("APX")) setAttachmentPos(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(tag.getInteger("APX"), tag.getInteger("APY"), tag.getInteger("APZ")));
        else if (!mcc$view()) dataManager.set(ATTACHED_BLOCK_POS, com.google.common.base.Optional.absent());
    }

    @Override
    public float getEyeHeight() {
        return mcc$hosted() ? 0.5F : super.getEyeHeight();
    }

    // ------------------------------------------------------------------ a mod's own shulker, which no modern one runs

    private static final java.util.UUID COVERED_ARMOR_BONUS_ID = java.util.UUID.fromString("7E0292F2-9434-48D5-A29F-9583AF7DF27F");
    private static final legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier COVERED_ARMOR_BONUS_MODIFIER =
            new legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier(COVERED_ARMOR_BONUS_ID, "Covered armor bonus", 20.0D, 0).setSaved(false);

    private legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos currentAttachmentPosition;

    private boolean isClosed() {
        return getPeekTick() == 0;
    }

    @Override
    protected void initEntityAI() {
        tasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWatchClosest(this, EntityPlayer.class, 8.0F));
        tasks.addTask(4, new AIAttack());
        tasks.addTask(7, new AIPeek());
        tasks.addTask(8, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAILookIdle(this));
        targetTasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIHurtByTarget(this, true));
        targetTasks.addTask(2, new AIAttackNearest(this));
        targetTasks.addTask(3, new AIDefenseAttack(this));
    }

    @Override
    protected boolean canTriggerWalking() {
        return !mcc$hosted() && super.canTriggerWalking();
    }

    @Override
    public void playLivingSound() {
        if (!mcc$hosted() || !isClosed()) super.playLivingSound();
    }

    @Override
    protected legacyconnector.v1_12_2.net.minecraft.entity.EntityBodyHelper createBodyHelper() {
        return new BodyHelper(this);
    }

    /** Its body never turns, and the client never glides it to the server's position. */
    @Override
    public boolean mcc$answers(String method) {
        return method.equals("createBodyHelper") || method.equals("setPositionAndRotationDirect") || super.mcc$answers(method);
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData onInitialSpawn(legacyconnector.v1_12_2.net.minecraft.world.DifficultyInstance difficulty, legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData livingdata) {
        if (mcc$hosted()) {
            mcc$set$renderYawOffset(this, 180.0F);
            mcc$set$prevRenderYawOffset(this, 180.0F);
            mcc$set$rotationYaw(this, 180.0F);
            mcc$set$prevRotationYaw(this, 180.0F);
            mcc$set$rotationYawHead(this, 180.0F);
            mcc$set$prevRotationYawHead(this, 180.0F);
        }
        return super.onInitialSpawn(difficulty, livingdata);
    }

    /** It stays on its block, looks for another one when that is gone or its shell has no room, and its shell pushes what is in its way. */
    @Override
    public void onUpdate() {
        super.onUpdate();
        if (!mcc$hosted()) return;
        World world = mcc$get$world(this);
        var at = getAttachmentPos();
        if (at == null && !world.isRemote) {
            at = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(this);
            dataManager.set(ATTACHED_BLOCK_POS, com.google.common.base.Optional.of(at));
        }
        if (isRiding()) {
            at = null;
            float yaw = mcc$get$rotationYaw(getRidingEntity());
            mcc$set$rotationYaw(this, yaw);
            mcc$set$renderYawOffset(this, yaw);
            mcc$set$prevRenderYawOffset(this, yaw);
            mcc$set$clientSideTeleportInterpolation(this, 0);
        } else if (!world.isRemote) {
            mcc$keepHold(world, at);
            // pushed along by a piston, it is a block further; teleported, it goes back to the old place for the rest of this tick, as the original did
            if (mcc$pushedTo != null) at = mcc$pushedTo;
            mcc$pushedTo = null;
        }
        float open = getPeekTick() * 0.01F;
        float peek = mcc$get$peekAmount(this);
        mcc$set$prevPeekAmount(this, peek);
        if (peek > open) mcc$set$peekAmount(this, net.minecraft.util.Mth.clamp(peek - 0.05F, open, 1.0F));
        else if (peek < open) mcc$set$peekAmount(this, net.minecraft.util.Mth.clamp(peek + 0.05F, 0.0F, open));
        if (at == null) return;
        if (world.isRemote) {
            int left = mcc$get$clientSideTeleportInterpolation(this);
            if (left > 0 && currentAttachmentPosition != null) mcc$set$clientSideTeleportInterpolation(this, left - 1);
            else currentAttachmentPosition = at;
        }
        mcc$sitAt(at);
        mcc$openShell(world);
    }

    private legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos mcc$pushedTo;

    /** The block it is in must be free, the one it holds on to solid and the one before its shell not. */
    private void mcc$keepHold(World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos at) {
        var state = world.getBlockState(at);
        if (state.getMaterial() != legacyconnector.v1_12_2.net.minecraft.block.material.Material.AIR) {
            var block = state.getBlock();
            boolean piston = block == legacyconnector.v1_12_2.net.minecraft.init.Blocks.PISTON_EXTENSION || block == legacyconnector.v1_12_2.net.minecraft.init.Blocks.PISTON_HEAD;
            var to = piston ? at.offset(state.getValue(legacyconnector.v1_12_2.net.minecraft.block.BlockDirectional.FACING)) : null;
            if (to != null && world.isAirBlock(to)) {
                at = to;
                mcc$pushedTo = to;
                dataManager.set(ATTACHED_BLOCK_POS, com.google.common.base.Optional.of(at));
            } else {
                tryTeleportToNewPosition();
            }
        }
        if (!world.isBlockNormalCube(at.offset(getAttachmentFacing()), false)) {
            boolean held = false;
            for (var side : legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.values()) {
                if (!world.isBlockNormalCube(at.offset(side), false)) continue;
                dataManager.set(ATTACHED_FACE, side);
                held = true;
                break;
            }
            if (!held) tryTeleportToNewPosition();
        }
        if (world.isBlockNormalCube(at.offset(getAttachmentFacing().getOpposite()), false)) tryTeleportToNewPosition();
    }

    private void mcc$sitAt(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos at) {
        double x = at.getX() + 0.5D;
        double y = at.getY();
        double z = at.getZ() + 0.5D;
        super.setPosition(x, y, z);
        mcc$set$prevPosX(this, x);
        mcc$set$prevPosY(this, y);
        mcc$set$prevPosZ(this, z);
        mcc$set$lastTickPosX(this, x);
        mcc$set$lastTickPosY(this, y);
        mcc$set$lastTickPosZ(this, z);
    }

    /** The box grows away from the block it holds on to; what is in the way is moved by as much as it grew. */
    private void mcc$openShell(World world) {
        double open = 0.5D - legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sin((0.5F + mcc$get$peekAmount(this)) * (float) Math.PI) * 0.5D;
        double before = 0.5D - legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sin((0.5F + mcc$get$prevPeekAmount(this)) * (float) Math.PI) * 0.5D;
        double grown = open - before;
        var away = getAttachmentFacing().getOpposite();
        double x = mcc$get$posX(this);
        double y = mcc$get$posY(this);
        double z = mcc$get$posZ(this);
        double dx = away.getXOffset();
        double dy = away.getYOffset();
        double dz = away.getZOffset();
        setEntityBoundingBox(new legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB(x - 0.5D + Math.min(dx, 0.0D) * open, y + Math.min(dy, 0.0D) * open, z - 0.5D + Math.min(dz, 0.0D) * open,
                x + 0.5D + Math.max(dx, 0.0D) * open, y + 1.0D + Math.max(dy, 0.0D) * open, z + 0.5D + Math.max(dz, 0.0D) * open));
        if (grown <= 0.0D) return;
        for (Object o : world.getEntitiesWithinAABBExcludingEntity(this, getEntityBoundingBox())) {
            var other = (legacyconnector.v1_12_2.net.minecraft.entity.Entity) o;
            if (!(other instanceof EntityShulker) && !mcc$get$noClip(other)) other.move(legacyconnector.v1_12_2.net.minecraft.entity.MoverType.SHULKER, dx * grown, dy * grown, dz * grown);
        }
    }

    @Override
    public void move(legacyconnector.v1_12_2.net.minecraft.entity.MoverType type, double x, double y, double z) {
        if (mcc$hosted() && type == legacyconnector.v1_12_2.net.minecraft.entity.MoverType.SHULKER_BOX) tryTeleportToNewPosition();
        else super.move(type, x, y, z);
    }

    @Override
    public void setPosition(double x, double y, double z) {
        super.setPosition(x, y, z);
        if (!mcc$hosted() || dataManager == null || mcc$get$ticksExisted(this) == 0) return;
        var to = com.google.common.base.Optional.of(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(x, y, z));
        if (to.equals(dataManager.get(ATTACHED_BLOCK_POS))) return;
        dataManager.set(ATTACHED_BLOCK_POS, to);
        dataManager.set(PEEK_TICK, (byte) 0);
        mcc$set$isAirBorne(this, true);
    }

    /** Up to five tries within 8 blocks for a free place beside a solid block. */
    protected boolean tryTeleportToNewPosition() {
        if (isAIDisabled() || !isEntityAlive()) return true;
        World world = mcc$get$world(this);
        var from = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(this);
        for (int i = 0; i < 5; ++i) {
            var to = from.add(8 - rand.nextInt(17), 8 - rand.nextInt(17), 8 - rand.nextInt(17));
            if (to.getY() <= 0 || !world.isAirBlock(to) || !world.isInsideWorldBorder(this)
                    || !world.getCollisionBoxes(this, new legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB(to)).isEmpty()) continue;
            boolean held = false;
            for (var side : legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.values()) {
                if (!world.isBlockNormalCube(to.offset(side), false)) continue;
                dataManager.set(ATTACHED_FACE, side);
                held = true;
                break;
            }
            if (!held) continue;
            var event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.EnderTeleportEvent(this, to.getX(), to.getY(), to.getZ(), 0.0F);
            if (legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event)) continue;
            to = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(event.getTargetX(), event.getTargetY(), event.getTargetZ());
            playSound(legacy(SoundEvents.SHULKER_TELEPORT), 1.0F, 1.0F);
            dataManager.set(ATTACHED_BLOCK_POS, com.google.common.base.Optional.of(to));
            dataManager.set(PEEK_TICK, (byte) 0);
            setAttackTarget(null);
            return true;
        }
        return false;
    }

    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        if (!mcc$hosted()) return;
        mcc$set$motionX(this, 0.0D);
        mcc$set$motionY(this, 0.0D);
        mcc$set$motionZ(this, 0.0D);
        mcc$set$prevRenderYawOffset(this, 180.0F);
        mcc$set$renderYawOffset(this, 180.0F);
        mcc$set$rotationYaw(this, 180.0F);
    }

    @Override
    public void notifyDataManagerChange(DataParameter<?> key) {
        if (mcc$hosted() && ATTACHED_BLOCK_POS.equals(key) && mcc$get$world(this).isRemote && !isRiding()) {
            var at = getAttachmentPos();
            if (at != null) {
                if (currentAttachmentPosition == null) currentAttachmentPosition = at;
                else mcc$set$clientSideTeleportInterpolation(this, 6);
                mcc$sitAt(at);
            }
        }
        super.notifyDataManagerChange(key);
    }

    /** Its place is the block it holds on to: it does not glide. */
    @Override
    public void setPositionAndRotationDirect(double x, double y, double z, float yaw, float pitch, int increments, boolean teleport) {
        if (mcc$hosted()) mcc$set$newPosRotationIncrements(this, 0);
        else super.setPositionAndRotationDirect(x, y, z, yaw, pitch, increments, teleport);
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (!mcc$hosted()) return super.attackEntityFrom(source, amount);
        if (isClosed() && source.getImmediateSource() instanceof legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityArrow) return false;
        if (!super.attackEntityFrom(source, amount)) return false;
        if (getHealth() < getMaxHealth() * 0.5D && rand.nextInt(4) == 0) tryTeleportToNewPosition();
        return true;
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB getCollisionBoundingBox() {
        return isEntityAlive() ? getEntityBoundingBox() : null;
    }

    @Override
    public int getVerticalFaceSpeed() {
        return 180;
    }

    @Override
    public int getHorizontalFaceSpeed() {
        return 180;
    }

    @Override
    public void applyEntityCollision(legacyconnector.v1_12_2.net.minecraft.entity.Entity entityIn) {
        if (!mcc$hosted()) super.applyEntityCollision(entityIn);
    }

    @Override
    public float getCollisionBorderSize() {
        return 0.0F;
    }

    /** The box its targets are looked for in: flat along the axis it sits on. */
    private static legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB mcc$around(EntityShulker shulker, double distance) {
        var box = shulker.getEntityBoundingBox();
        return switch (shulker.getAttachmentFacing().getAxis()) {
            case X -> box.grow(4.0D, distance, distance);
            case Z -> box.grow(distance, distance, 4.0D);
            default -> box.grow(distance, 4.0D, distance);
        };
    }

    private static boolean mcc$peaceful(EntityShulker shulker) {
        return mcc$get$world(shulker).getDifficulty() == legacyconnector.v1_12_2.net.minecraft.world.EnumDifficulty.PEACEFUL;
    }

    class AIAttack extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIBase {
        private int attackTime;

        public AIAttack() {
            setMutexBits(3);
        }

        @Override
        public boolean shouldExecute() {
            var target = getAttackTarget();
            return target != null && target.isEntityAlive() && !mcc$peaceful(EntityShulker.this);
        }

        @Override
        public void startExecuting() {
            attackTime = 20;
            updateArmorModifier(100);
        }

        @Override
        public void resetTask() {
            updateArmorModifier(0);
        }

        @Override
        public void updateTask() {
            if (mcc$peaceful(EntityShulker.this)) return;
            --attackTime;
            var target = getAttackTarget();
            getLookHelper().setLookPositionWithEntity(target, 180.0F, 180.0F);
            if (getDistanceSq(target) >= 400.0D) {
                setAttackTarget(null);
            } else if (attackTime <= 0) {
                attackTime = 20 + rand.nextInt(10) * 20 / 2;
                World world = mcc$get$world(EntityShulker.this);
                world.spawnEntity(new legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityShulkerBullet(world, EntityShulker.this, target, getAttachmentFacing().getAxis()));
                playSound(legacy(SoundEvents.SHULKER_SHOOT), 2.0F, (rand.nextFloat() - rand.nextFloat()) * 0.2F + 1.0F);
            }
            super.updateTask();
        }
    }

    static class AIAttackNearest extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAINearestAttackableTarget<EntityPlayer> {
        public AIAttackNearest(EntityShulker shulker) {
            super(shulker, EntityPlayer.class, true);
        }

        @Override
        public boolean shouldExecute() {
            return !mcc$peaceful((EntityShulker) taskOwner) && super.shouldExecute();
        }

        @Override
        protected legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB getTargetableArea(double targetDistance) {
            return mcc$around((EntityShulker) taskOwner, targetDistance);
        }
    }

    /** One of a team fights the monsters near it. */
    static class AIDefenseAttack extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAINearestAttackableTarget<legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase> {
        public AIDefenseAttack(EntityShulker shulker) {
            super(shulker, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.class, 10, true, false, entity -> entity instanceof IMob);
        }

        @Override
        public boolean shouldExecute() {
            return taskOwner.getTeam() != null && super.shouldExecute();
        }

        @Override
        protected legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB getTargetableArea(double targetDistance) {
            return mcc$around((EntityShulker) taskOwner, targetDistance);
        }
    }

    class AIPeek extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIBase {
        private int peekTime;

        @Override
        public boolean shouldExecute() {
            return getAttackTarget() == null && rand.nextInt(40) == 0;
        }

        @Override
        public boolean shouldContinueExecuting() {
            return getAttackTarget() == null && peekTime > 0;
        }

        @Override
        public void startExecuting() {
            peekTime = 20 * (1 + rand.nextInt(3));
            updateArmorModifier(30);
        }

        @Override
        public void resetTask() {
            if (getAttackTarget() == null) updateArmorModifier(0);
        }

        @Override
        public void updateTask() {
            --peekTime;
        }
    }

    static class BodyHelper extends legacyconnector.v1_12_2.net.minecraft.entity.EntityBodyHelper {
        public BodyHelper(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase shulker) {
            super(shulker);
        }

        @Override
        public void updateRenderAngles() {}
    }
}
