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

/** 1.12.2 zombie villager: keeps the villager profession it had and can be cured. */
public class EntityZombieVillager extends EntityZombie {
    public EntityZombieVillager(World world) {
        super(world);
        mcc$kindSize(0.6F, 1.95F);
    }

    protected EntityZombieVillager(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    /** Phantom: the player who started curing the zombie villager (the modern conversion starter). */
    @Deprecated
    public java.util.UUID converstionStarter;
    private java.util.UUID mcc$local_converstionStarter;
    private static final java.lang.reflect.Field MCC$STARTER = mcc$starterField();
    private static final java.lang.reflect.Method MCC$START_CONVERTING = mcc$conversionMethod("startConverting", java.util.UUID.class, int.class);
    private static final java.lang.reflect.Method MCC$FINISH_CONVERSION = mcc$conversionMethod("finishConversion", net.minecraft.server.level.ServerLevel.class);
    private static final java.util.concurrent.atomic.AtomicBoolean MCC$CURE_WARNING = new java.util.concurrent.atomic.AtomicBoolean();

    private static void mcc$warnCure(String reason, Throwable error) {
        if (MCC$CURE_WARNING.compareAndSet(false, true)) {
            org.apache.logging.log4j.LogManager.getLogger("LegacyConnector").warn(reason, error);
        }
    }

    private static java.lang.reflect.Method mcc$conversionMethod(String name, Class<?>... arguments) {
        try {
            return net.neoforged.fml.util.ObfuscationReflectionHelper.findMethod(net.minecraft.world.entity.monster.ZombieVillager.class, name, arguments);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static java.lang.reflect.Field mcc$starterField() {
        try {
            return net.neoforged.fml.util.ObfuscationReflectionHelper.findField(net.minecraft.world.entity.monster.ZombieVillager.class, "conversionStarter");
        } catch (RuntimeException e) {
            return null;
        }
    }

    public static java.util.UUID mcc$get$converstionStarter(EntityZombieVillager e) {
        var m = e.mcc$self();
        if (m == null || e.mcc$hosted() || MCC$STARTER == null) return e.mcc$local_converstionStarter;
        try {
            return (java.util.UUID) MCC$STARTER.get(m);
        } catch (IllegalAccessException ex) {
            return e.mcc$local_converstionStarter;
        }
    }

    public static void mcc$set$converstionStarter(EntityZombieVillager e, java.util.UUID v) {
        e.mcc$local_converstionStarter = v;
        var m = e.mcc$self();
        if (m == null || e.mcc$hosted() || MCC$STARTER == null) return;
        try {
            MCC$STARTER.set(m, v);
        } catch (IllegalAccessException ex) {
            // keeps the modern starter
        }
    }

    protected net.minecraft.world.entity.monster.ZombieVillager mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.monster.ZombieVillager m ? m : null;
    }

    private static final DataParameter<Boolean> CONVERTING =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityZombieVillager.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BOOLEAN, net.minecraft.world.entity.monster.ZombieVillager.class, "DATA_CONVERTING_ID");
    private static final DataParameter<Integer> PROFESSION =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.game(EntityZombieVillager.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.monster.ZombieVillager.class,
                    (v, m) -> v.getProfession(),
                    (v, m, value) -> v.setProfession((int) value));
    @Deprecated
    public int conversionTime;
    private int mcc$conversionTime;

    public static int mcc$get$conversionTime(EntityZombieVillager e) {
        return e.mcc$conversionTime;
    }

    public static void mcc$set$conversionTime(EntityZombieVillager e, int v) {
        e.mcc$conversionTime = v;
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(CONVERTING, false);
        dataManager.register(PROFESSION, 0);
    }

    public void setProfession(int profession) {
        var m = mcc$self();
        if (m != null) {
            if (legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityVillager.mcc$reads(m, m.getVillagerData().getProfession(), profession)) return;
            m.setVillagerData(m.getVillagerData().setProfession(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityVillager.mcc$modernProfession(profession)));
            return;
        }
        dataManager.set(PROFESSION, profession);
    }

    public int getProfession() {
        var m = mcc$self();
        if (m != null) return legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityVillager.mcc$legacyProfession(m.getVillagerData().getProfession());
        Integer p = dataManager.get(PROFESSION);
        return p == null ? 0 : Math.max(p, 0);
    }

    public boolean isConverting() {
        var m = mcc$self();
        return m != null ? m.isConverting() : Boolean.TRUE.equals(dataManager.get(CONVERTING));
    }

    /** For callers of older versions, where the method was public ({@code startConversion}). */
    public final void mcc$startConverting(java.util.UUID starter, int ticks) {
        startConverting(starter, ticks);
    }

    /** Forge 1.12's cure entry point; native entities retain Minecraft's complete conversion behavior. */
    protected void startConverting(java.util.UUID starter, int ticks) {
        var modern = mcc$self();
        if (modern == null || mcc$hosted()) {
            mcc$local_converstionStarter = starter;
            mcc$conversionTime = ticks;
            dataManager.set(CONVERTING, true);
            var world = mcc$get$world(this);
            removePotionEffect(legacyconnector.v1_12_2.net.minecraft.init.MobEffects.WEAKNESS);
            addPotionEffect(new legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect(legacyconnector.v1_12_2.net.minecraft.init.MobEffects.STRENGTH, ticks, Math.min(world.getDifficulty().getId() - 1, 0)));
            world.setEntityState(this, (byte) 16);
            return;
        }
        if (MCC$START_CONVERTING == null) {
            mcc$warnCure("Modern zombie-villager conversion method unavailable; skipping cure", null);
            return;
        }
        try {
            MCC$START_CONVERTING.invoke(modern, starter, ticks);
        } catch (ReflectiveOperationException | RuntimeException e) {
            mcc$warnCure("Could not start zombie-villager conversion; skipping cure", e);
        }
    }

    /** The end of a cure: the villager takes the zombie's place at once. */
    protected void finishConversion() {
        var modern = mcc$self();
        if (modern == null || mcc$hosted()) {
            mcc$finishOwn();
            return;
        }
        if (!(modern.level() instanceof net.minecraft.server.level.ServerLevel level) || modern.isRemoved()) return;
        if (MCC$FINISH_CONVERSION == null) {
            mcc$warnCure("Modern zombie-villager conversion method unavailable; skipping cure", null);
            return;
        }
        try {
            MCC$FINISH_CONVERSION.invoke(modern, level);
        } catch (ReflectiveOperationException | RuntimeException e) {
            mcc$warnCure("Could not finish zombie-villager conversion; skipping cure", e);
        }
    }

    /** A villager of the same profession and age takes its place. */
    private void mcc$finishOwn() {
        var world = mcc$get$world(this);
        var villager = new legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityVillager(world);
        villager.copyLocationAndAnglesFrom(this);
        villager.setProfession(getForgeProfession());
        villager.finalizeMobSpawn(world.getDifficultyForLocation(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(villager)), null, false);
        villager.setLookingForHome();
        if (isChild()) villager.setGrowingAge(-24000);
        world.removeEntity(this);
        villager.setNoAI(isAIDisabled());
        if (hasCustomName()) {
            villager.setCustomNameTag(getCustomNameTag());
            villager.setAlwaysRenderNameTag(getAlwaysRenderNameTag());
        }
        world.spawnEntity(villager);
        if (mcc$local_converstionStarter != null && world.getPlayerEntityByUUID(mcc$local_converstionStarter) instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP player) {
            legacyconnector.v1_12_2.net.minecraft.advancements.CriteriaTriggers.CURED_ZOMBIE_VILLAGER.trigger(player, this, villager);
        }
        villager.addPotionEffect(new legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect(legacyconnector.v1_12_2.net.minecraft.init.MobEffects.NAUSEA, 200, 0));
        world.playEvent(null, 1027, new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos((int) mcc$get$posX(this), (int) mcc$get$posY(this), (int) mcc$get$posZ(this)), 0);
    }

    @Override
    public void onUpdate() {
        if (mcc$hosted() && !mcc$get$world(this).isRemote && isConverting()) {
            mcc$conversionTime -= getConversionProgress();
            if (mcc$conversionTime <= 0) finishConversion();
        }
        super.onUpdate();
    }

    /** One tick, and now and then one more for each of up to 14 iron bars and beds within four blocks. */
    protected int getConversionProgress() {
        int ticks = 1;
        if (rand.nextFloat() >= 0.01F) return ticks;
        int found = 0;
        int x0 = (int) mcc$get$posX(this), y0 = (int) mcc$get$posY(this), z0 = (int) mcc$get$posZ(this);
        var pos = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.MutableBlockPos();
        for (int x = x0 - 4; x < x0 + 4 && found < 14; x++) {
            for (int y = y0 - 4; y < y0 + 4 && found < 14; y++) {
                for (int z = z0 - 4; z < z0 + 4 && found < 14; z++) {
                    var block = mcc$get$world(this).getBlockState(pos.setPos(x, y, z)).getBlock();
                    if (block != legacyconnector.v1_12_2.net.minecraft.init.Blocks.IRON_BARS && block != legacyconnector.v1_12_2.net.minecraft.init.Blocks.BED) continue;
                    if (rand.nextFloat() < 0.3F) ticks++;
                    found++;
                }
            }
        }
        return ticks;
    }

    /** A golden apple starts the cure of a weakened one. */
    @Override
    protected boolean processInteract(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        if (!mcc$hosted()) return super.processInteract(player, hand);
        var held = player.getHeldItem(hand);
        if (held.getItem() != legacyconnector.v1_12_2.net.minecraft.init.Items.GOLDEN_APPLE || held.mcc$rawDamage() != 0 || !isPotionActive(legacyconnector.v1_12_2.net.minecraft.init.MobEffects.WEAKNESS)) return false;
        if (!legacyconnector.v1_12_2.net.minecraft.entity.player.PlayerCapabilities.mcc$get$isCreativeMode(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.mcc$get$capabilities(player))) held.shrink(1);
        if (!mcc$get$world(this).isRemote) startConverting(player.getUniqueID(), rand.nextInt(2401) + 3600);
        return true;
    }

    @Override
    public void handleStatusUpdate(byte id) {
        if (id != 16 || !mcc$hosted()) {
            super.handleStatusUpdate(id);
        } else if (!isSilent()) {
            mcc$get$world(this).playSound(mcc$get$posX(this) + 0.5D, mcc$get$posY(this) + 0.5D, mcc$get$posZ(this) + 0.5D, legacy(SoundEvents.ZOMBIE_VILLAGER_CURE), getSoundCategory(),
                    1.0F + rand.nextFloat(), rand.nextFloat() * 0.7F + 0.3F, false);
        }
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData onInitialSpawn(legacyconnector.v1_12_2.net.minecraft.world.DifficultyInstance difficulty, legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData data) {
        legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.setRandomProfession(this, mcc$get$world(this).rand);
        return super.onInitialSpawn(difficulty, data);
    }

    @Override
    protected float getSoundPitch() {
        return (rand.nextFloat() - rand.nextFloat()) * 0.2F + (isChild() ? 2.0F : 1.0F);
    }

    @Override
    protected legacyconnector.v1_12_2.net.minecraft.item.ItemStack getSkullDrop() {
        return legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY;
    }

    @Override
    protected boolean canDespawn() {
        return !isConverting();
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$self() != null && mcc$ownTag(tag)) return;
        tag.setInteger("Profession", getProfession());
        var name = getForgeProfession();
        if (name != null) tag.setString("ProfessionName", name.getRegistryName().toString());
        int left = mcc$conversionTime;
        if (mcc$self() != null) {
            var saved = new net.minecraft.nbt.CompoundTag(); // a private field of the modern class
            mcc$self().addAdditionalSaveData(saved);
            left = saved.getInt("ConversionTime");
        }
        tag.setInteger("ConversionTime", isConverting() ? left : -1);
        var starter = mcc$get$converstionStarter(this);
        if (starter != null) tag.setUniqueId("ConversionPlayer", starter);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$self() != null && mcc$ownTag(tag)) {
            // the modern keys are loaded; another profession in the 1.12.2 ones was put there by the mod that gave the tag
            var profession = legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityVillager.mcc$professionOf(tag);
            if (profession != null && profession != getForgeProfession()) setForgeProfession(profession);
            return;
        }
        setProfession(tag.getInteger("Profession"));
        if (tag.hasKey("ProfessionName")) {
            var profession = legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.ForgeRegistries.VILLAGER_PROFESSIONS.getValue(
                    new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(tag.getString("ProfessionName")));
            setForgeProfession(profession instanceof legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.VillagerProfession known ? known : legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.getById(0));
        }
        if (tag.hasKey("ConversionTime", 99) && tag.getInteger("ConversionTime") > -1) {
            var starter = tag.hasUniqueId("ConversionPlayer") ? tag.getUniqueId("ConversionPlayer") : null;
            if (mcc$self() != null) {
                startConverting(starter, tag.getInteger("ConversionTime"));
                return;
            }
            startConverting(starter, tag.getInteger("ConversionTime"));
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return legacy(SoundEvents.ZOMBIE_VILLAGER_AMBIENT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return legacy(SoundEvents.ZOMBIE_VILLAGER_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return legacy(SoundEvents.ZOMBIE_VILLAGER_DEATH);
    }

    @Override
    protected SoundEvent getStepSound() {
        return legacy(SoundEvents.ZOMBIE_VILLAGER_STEP);
    }

    @Override
    protected ResourceLocation getLootTable() {
        return new ResourceLocation("minecraft", "entities/zombie_villager");
    }

    public legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.VillagerProfession getForgeProfession() {
        return legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.getById(getProfession());
    }

    public void setForgeProfession(legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.VillagerProfession profession) {
        int id = legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.getId(profession);
        if (id >= 0) setProfession(id);
    }
}
