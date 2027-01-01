package legacyconnector.v1_12_2.net.minecraft.entity;

import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.EntityDataManager;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.entity.AgeableMob;

/**
 * 1.12.2 EntityAgeable: growing age (negative while a child). Views of modern ageable mobs read the modern age; a hosted mod animal
 * keeps its own and sends the child flag to clients through its data.
 */
public abstract class EntityAgeable extends EntityCreature {
    private static final DataParameter<Boolean> BABY =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityAgeable.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BOOLEAN, net.minecraft.world.entity.AgeableMob.class, "DATA_BABY_ID");
    protected int growingAge;
    protected int forcedAge;
    protected int forcedAgeTimer;
    private float ageWidth = -1.0F;
    private float ageHeight;

    public EntityAgeable(World world) {
        super(world);
    }

    protected EntityAgeable(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    private AgeableMob mcc$ageable() {
        return mcc$entity instanceof AgeableMob a ? a : null;
    }

    public abstract EntityAgeable createChild(EntityAgeable ageable);

    /** A spawn egg of its own kind gives a mod's animal a young one, which takes the egg's name. */
    @Override
    protected boolean processInteract(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        if (!mcc$hosted()) return super.processInteract(player, hand);
        var held = player.getHeldItem(hand);
        // 1.12 had one egg item; here each of the game's mobs and each mod's mob has its own
        if (!(held.getItem() instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemMonsterPlacer egg)
                || egg.mcc$namedEntity() == null && egg != legacyconnector.v1_12_2.net.minecraft.init.Items.SPAWN_EGG) return false;
        World world = mcc$get$world(this);
        if (world.isRemote) return true;
        var named = legacyconnector.v1_12_2.net.minecraft.item.ItemMonsterPlacer.getNamedIdFrom(held);
        if (named == null || EntityList.getClass(named) != getClass()) return true;
        EntityAgeable child = createChild(this);
        if (child == null) return true;
        child.setGrowingAge(-24000);
        child.setLocationAndAngles(mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this), 0.0F, 0.0F);
        world.spawnEntity(child);
        if (held.hasDisplayName()) child.setCustomNameTag(held.getDisplayName());
        if (!player.isCreative()) held.shrink(1);
        return true;
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(BABY, false);
    }

    public int getGrowingAge() {
        AgeableMob a = mcc$ageable();
        if (a != null) return a.getAge();
        if (mcc$entity != null && mcc$entity.level().isClientSide()) return Boolean.TRUE.equals(dataManager.get(BABY)) ? -1 : 1;
        return growingAge;
    }

    public void ageUp(int growthSeconds, boolean updateForcedAge) {
        AgeableMob a = mcc$ageable();
        if (a != null) {
            a.ageUp(growthSeconds, updateForcedAge);
            return;
        }
        int i = getGrowingAge();
        int j = i;
        i += growthSeconds * 20;
        if (i > 0) {
            i = 0;
            if (j < 0) onGrowingAdult();
        }
        int k = i - j;
        setGrowingAge(i);
        if (updateForcedAge) {
            forcedAge += k;
            if (forcedAgeTimer == 0) forcedAgeTimer = 40;
        }
        if (getGrowingAge() == 0) setGrowingAge(forcedAge);
    }

    public void addGrowth(int growth) {
        ageUp(growth, false);
    }

    public void setGrowingAge(int age) {
        AgeableMob a = mcc$ageable();
        if (a != null) {
            a.setAge(age);
            return;
        }
        boolean wasChild = growingAge < 0;
        dataManager.set(BABY, age < 0);
        growingAge = age;
        setScaleForAge(isChild());
        if (wasChild != age < 0 && !wasChild) {
            // became a child
        }
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$ageable() != null && mcc$ownTag(tag)) return;
        tag.setInteger("Age", getGrowingAge());
        tag.setInteger("ForcedAge", mcc$ageable() != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.AGEABLE_FORCED_AGE.getInt(mcc$ageable()) : forcedAge);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$ageable() != null && mcc$ownTag(tag)) return;
        setGrowingAge(tag.getInteger("Age"));
        forcedAge = tag.getInteger("ForcedAge");
        if (mcc$ageable() != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.AGEABLE_FORCED_AGE.set(mcc$ageable(), forcedAge);
    }

    @Override
    public void notifyDataManagerChange(DataParameter<?> key) {
        if (BABY.equals(key)) setScaleForAge(isChild());
        super.notifyDataManagerChange(key);
    }

    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        mcc$growTick();
    }

    /** The age counts towards 0 on the server; on the client a child that was fed sparkles. */
    public final void mcc$growTick() {
        if (mcc$ageable() != null || mcc$entity == null) return;
        if (mcc$entity.level().isClientSide()) {
            if (forcedAgeTimer > 0) {
                if (forcedAgeTimer % 4 == 0) {
                    mcc$get$world(this).spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.VILLAGER_HAPPY, mcc$get$posX(this) + rand.nextFloat() * mcc$get$width(this) * 2.0F - mcc$get$width(this),
                            mcc$get$posY(this) + 0.5D + rand.nextFloat() * mcc$get$height(this), mcc$get$posZ(this) + rand.nextFloat() * mcc$get$width(this) * 2.0F - mcc$get$width(this), 0.0D, 0.0D, 0.0D);
                }
                --forcedAgeTimer;
            }
        } else {
            int i = getGrowingAge();
            if (i < 0) {
                setGrowingAge(++i);
                if (i == 0) onGrowingAdult();
            } else if (i > 0) setGrowingAge(i - 1);
        }
    }

    /** The child has just grown up, by itself or by what it was fed. */
    protected void onGrowingAdult() {
    }

    @Override
    public boolean isChild() {
        AgeableMob a = mcc$ageable();
        if (a != null) return a.isBaby();
        return getGrowingAge() < 0;
    }

    public void setScaleForAge(boolean child) {
        setScale(child ? 0.5F : 1.0F);
    }

    @Override
    public void setSize(float width, float height) {
        boolean first = ageWidth > 0.0F;
        ageWidth = width;
        ageHeight = height;
        if (!first) setScale(1.0F);
        super.setSize(width, height);
    }

    protected final void setScale(float scale) {
        if (ageWidth > 0.0F) super.setSize(ageWidth * scale, ageHeight * scale);
    }

    /** Whether the stack is a spawn egg of exactly that entity class. */
    protected boolean holdingSpawnEggOfClass(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack, Class<? extends legacyconnector.v1_12_2.net.minecraft.entity.Entity> entityClass) {
        if (stack == null || stack.isEmpty() || entityClass == null) return false;
        var modern = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(stack);
        if (!(modern.getItem() instanceof net.minecraft.world.item.SpawnEggItem egg)) return false;
        var type = egg.getType(modern);
        var level = mcc$entity == null ? null : mcc$entity.level();
        if (type == null || level == null) return false;
        var probe = type.create(level);
        if (probe == null) return false;
        try {
            var view = org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(probe);
            return view != null && view.getClass() == entityClass;
        } finally {
            probe.discard();
        }
    }
}
