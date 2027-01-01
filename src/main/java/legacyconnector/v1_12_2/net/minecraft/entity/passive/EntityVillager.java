package legacyconnector.v1_12_2.net.minecraft.entity.passive;

import static org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityAgeable;
import legacyconnector.v1_12_2.net.minecraft.entity.IMerchant;
import legacyconnector.v1_12_2.net.minecraft.entity.INpc;
import legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryBasic;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.EntityDataManager;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraft.util.SoundEvent;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.village.MerchantRecipe;
import legacyconnector.v1_12_2.net.minecraft.village.MerchantRecipeList;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.sounds.SoundEvents;

/**
 * 1.12.2 villager and its trade building blocks ({@link PriceInfo}, {@link ITradeList} and the vanilla trade kinds). A view of a modern
 * villager reads its profession and offers and trades through the modern trading screen; a mod's subclass keeps its own profession
 * and trade list and opens the trading screen on itself.
 */
public class EntityVillager extends EntityAgeable implements INpc, IMerchant {
    private static final DataParameter<Integer> PROFESSION =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.game(EntityVillager.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.npc.Villager.class,
                    (v, m) -> v.getProfession(),
                    (v, m, value) -> v.setProfession((int) value));
    private boolean isMating;
    private boolean isPlaying;
    private EntityPlayer buyingPlayer;
    protected MerchantRecipeList buyingList;
    private final InventoryBasic villagerInventory = new InventoryBasic("Items", false, 8) {
        @Override
        protected net.minecraft.world.Container mcc$live() {
            var v = mcc$gameVillager();
            return v == null ? null : v.getInventory();
        }
    };
    private int mcc$careerId;
    private int mcc$careerLevel;
    /** Phantom fields: {@link #mcc$get$careerId}, {@link #mcc$get$careerLevel}. */
    @Deprecated
    private int careerId;
    @Deprecated
    private int careerLevel;

    /** The career by its place in the profession, from 1 (0: none yet). */
    public static int mcc$get$careerId(EntityVillager self) {
        var v = self.mcc$villager();
        if (v == null) return self.mcc$careerId;
        var career = org.kylebeep.legacyconnector.v1_12_2.entity.Professions1122.career(v);
        return career == null ? 0 : career.getId() + 1;
    }

    public static void mcc$set$careerId(EntityVillager self, int id) {
        self.mcc$careerId = id;
        var v = self.mcc$villager();
        if (v == null) return;
        var profession = org.kylebeep.legacyconnector.v1_12_2.entity.Professions1122.legacy(v.getVillagerData().getProfession());
        if (profession != null) org.kylebeep.legacyconnector.v1_12_2.entity.Professions1122.career(v, id <= 0 ? null : profession.getCareer(id - 1));
    }

    /** How many levels of the career's trades the villager offers. */
    public static int mcc$get$careerLevel(EntityVillager self) {
        var v = self.mcc$villager();
        return v == null ? self.mcc$careerLevel : v.getVillagerData().getLevel();
    }

    public static void mcc$set$careerLevel(EntityVillager self, int level) {
        self.mcc$careerLevel = level;
        var v = self.mcc$villager();
        if (v != null) v.setVillagerData(v.getVillagerData().setLevel(Math.max(1, Math.min(5, level))));
    }

    public EntityVillager(World world) {
        this(world, 0);
    }

    public EntityVillager(World world, int professionId) {
        super(world);
        // a view of an existing villager keeps its profession: views are also made before the villager is added to the level (a
        // legacy EntityJoinWorldEvent handler sees villagers loaded from disk or just spawned), so "not added yet" does not mean new
        if (!mcc$existingNativeView()) setProfession(professionId);
        mcc$kindSize(0.6F, 1.95F);
        if (mcc$villager() == null) {
            if (getNavigator() instanceof legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNavigateGround ground) ground.setBreakDoors(true);
            setCanPickUpLoot(true);
        }
    }

    protected EntityVillager(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    /** Phantom: the ticks until the villager looks for its village again. The game's villagers have no such timer (points of interest took over), so this
     * holds only what a mod writes. */
    @Deprecated
    public int randomTickDivider;
    private int mcc$local_randomTickDivider;

    public static int mcc$get$randomTickDivider(EntityVillager e) {
        return e.mcc$local_randomTickDivider;
    }

    public static void mcc$set$randomTickDivider(EntityVillager e, int v) {
        e.mcc$local_randomTickDivider = v;
    }

    protected net.minecraft.world.entity.npc.Villager mcc$villager() {
        return mcc$entity instanceof net.minecraft.world.entity.npc.Villager v ? v : null;
    }

    // ------------------------------------------------------------------ professions (1.12 ids: farmer, librarian, priest, smith, butcher, nitwit)

    public static net.minecraft.world.entity.npc.VillagerProfession mcc$modernProfession(int id) {
        return switch (id) {
            case 0 -> net.minecraft.world.entity.npc.VillagerProfession.FARMER;
            case 1 -> net.minecraft.world.entity.npc.VillagerProfession.LIBRARIAN;
            case 2 -> net.minecraft.world.entity.npc.VillagerProfession.CLERIC;
            case 3 -> net.minecraft.world.entity.npc.VillagerProfession.ARMORER;
            case 4 -> net.minecraft.world.entity.npc.VillagerProfession.BUTCHER;
            case 5 -> net.minecraft.world.entity.npc.VillagerProfession.NITWIT;
            default -> {
                var profession = id < 0 ? null : legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.getById(id);
                var modern = profession == null ? null : org.kylebeep.legacyconnector.v1_12_2.entity.Professions1122.modern(profession);
                yield modern != null ? modern : net.minecraft.world.entity.npc.VillagerProfession.NONE;
            }
        };
    }

    /**
     * Whether this is the number the villager reads as already, which changes nothing: a fisherman and one without work read as farmers and stay what they are.
     * One a mod has just made is the farmer it asks for.
     */
    public static boolean mcc$reads(net.minecraft.world.entity.Entity villager, net.minecraft.world.entity.npc.VillagerProfession now, int id) {
        return mcc$legacyProfession(now) == id && (now != net.minecraft.world.entity.npc.VillagerProfession.NONE || !org.kylebeep.legacyconnector.core.EntityKinds.unspawned(villager));
    }

    public static int mcc$legacyProfession(net.minecraft.world.entity.npc.VillagerProfession p) {
        if (p == net.minecraft.world.entity.npc.VillagerProfession.FARMER || p == net.minecraft.world.entity.npc.VillagerProfession.FISHERMAN
                || p == net.minecraft.world.entity.npc.VillagerProfession.SHEPHERD || p == net.minecraft.world.entity.npc.VillagerProfession.FLETCHER) return 0;
        if (p == net.minecraft.world.entity.npc.VillagerProfession.LIBRARIAN || p == net.minecraft.world.entity.npc.VillagerProfession.CARTOGRAPHER) return 1;
        if (p == net.minecraft.world.entity.npc.VillagerProfession.CLERIC) return 2;
        if (p == net.minecraft.world.entity.npc.VillagerProfession.ARMORER || p == net.minecraft.world.entity.npc.VillagerProfession.WEAPONSMITH
                || p == net.minecraft.world.entity.npc.VillagerProfession.TOOLSMITH) return 3;
        if (p == net.minecraft.world.entity.npc.VillagerProfession.BUTCHER || p == net.minecraft.world.entity.npc.VillagerProfession.LEATHERWORKER) return 4;
        if (p == net.minecraft.world.entity.npc.VillagerProfession.NITWIT) return 5;
        var legacy = org.kylebeep.legacyconnector.v1_12_2.entity.Professions1122.legacy(p);
        if (legacy != null) return legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.getId(legacy);
        return 0;
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(PROFESSION, 0);
    }

    public void setProfession(int professionId) {
        var v = mcc$villager();
        if (v != null) {
            if (mcc$reads(v, v.getVillagerData().getProfession(), professionId)) return;
            v.setVillagerData(v.getVillagerData().setProfession(mcc$modernProfession(professionId)));
            org.kylebeep.legacyconnector.core.entity.LegacyProfessions.keep(v);
            return;
        }
        dataManager.set(PROFESSION, professionId);
        mcc$professionSet(professionId);
    }

    /** Forge's profession behind the number; kept, as {@link #setProfession(VillagerProfession)} is told of each change once. */
    private legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.VillagerProfession prof;

    private void mcc$professionSet(int id) {
        var profession = legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.getById(id);
        if (profession == null) prof = null;
        else if (profession != getProfessionForge()) setProfession(profession);
    }

    @Override
    public void notifyDataManagerChange(DataParameter<?> key) {
        super.notifyDataManagerChange(key);
        if (PROFESSION.equals(key) && mcc$villager() == null) mcc$professionSet(dataManager.get(PROFESSION));
    }

    public int getProfession() {
        var v = mcc$villager();
        if (v != null) return mcc$legacyProfession(v.getVillagerData().getProfession());
        Integer p = dataManager.get(PROFESSION);
        return p == null ? 0 : Math.max(p, 0);
    }

    /** Forge: the profession as a registry entry (a vanilla one for vanilla ids). */
    public legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.VillagerProfession getProfessionForge() {
        if (mcc$villager() == null && prof != null) return prof;
        var profession = legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.getById(getProfession());
        if (mcc$villager() == null) prof = profession;
        return profession != null ? profession : legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.getById(0);
    }

    public void setProfession(legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.VillagerProfession profession) {
        if (profession == null) return;
        int id = legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.getId(profession);
        if (id < 0) return;
        prof = profession;
        setProfession(id);
    }

    /** Adds the trades of the next career level (1.12's populateBuyingList; a modern villager levels up by itself). */
    protected void populateBuyingList() {
        if (mcc$villager() != null) return;
        var profession = getProfessionForge();
        if (profession == null) return;
        if (mcc$careerId == 0 || mcc$careerLevel == 0) {
            mcc$careerId = profession.getRandomCareer(rand) + 1;
            mcc$careerLevel = 0;
        }
        var career = profession.getCareer(mcc$careerId - 1);
        if (career == null) return;
        if (buyingList == null) buyingList = new MerchantRecipeList();
        var trades = career.getTrades(mcc$careerLevel);
        ++mcc$careerLevel;
        if (trades != null) for (ITradeList t : trades) t.addMerchantRecipe(this, buyingList, rand);
    }

    // ------------------------------------------------------------------ AI, attributes, state

    @Override
    protected void initEntityAI() {
        tasks.addTask(0, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAISwimming(this));
        tasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIAvoidEntity(this,
                legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityZombie.class, 8.0F, 0.6D, 0.6D));
        tasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIAvoidEntity(this, legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityEvoker.class, 12.0F, 0.8D, 0.8D));
        tasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIAvoidEntity(this, legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityVindicator.class, 8.0F, 0.8D, 0.8D));
        tasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIAvoidEntity(this, legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityVex.class, 8.0F, 0.6D, 0.6D));
        tasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAITradePlayer(this));
        tasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAILookAtTradePlayer(this));
        tasks.addTask(2, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIMoveIndoors(this));
        tasks.addTask(3, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIRestrictOpenDoor(this));
        tasks.addTask(4, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIOpenDoor(this, true));
        tasks.addTask(5, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIMoveTowardsRestriction(this, 0.6D));
        tasks.addTask(6, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIVillagerMate(this));
        tasks.addTask(7, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIFollowGolem(this));
        tasks.addTask(9, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWatchClosest2(this, EntityPlayer.class, 3.0F, 1.0F));
        tasks.addTask(9, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIVillagerInteract(this));
        tasks.addTask(9, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWanderAvoidWater(this, 0.6D));
        tasks.addTask(10, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWatchClosest(this, legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving.class, 8.0F));
    }

    private boolean areAdditionalTasksSet;

    /** Once, when it is spawned or loaded: children play, farmers farm. */
    private void setAdditionalAItasks() {
        if (areAdditionalTasksSet || mcc$villager() != null) return;
        areAdditionalTasksSet = true;
        if (isChild()) tasks.addTask(8, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIPlay(this, 0.32D));
        else if (getProfession() == 0) tasks.addTask(6, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIHarvestFarmland(this, 0.6D));
    }

    @Override
    protected void onGrowingAdult() {
        if (mcc$villager() == null && getProfession() == 0) tasks.addTask(8, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIHarvestFarmland(this, 0.6D));
        super.onGrowingAdult();
    }

    private legacyconnector.v1_12_2.net.minecraft.village.Village village;
    private boolean isLookingForHome;
    private java.util.UUID lastBuyingPlayer;

    /** It keeps to its village, which it looks for every 70 to 119 ticks, and restocks its trades some time after a trade. */
    @Override
    protected void updateAITasks() {
        if (mcc$villager() != null) {
            super.updateAITasks();
            return;
        }
        World world = mcc$get$world(this);
        if (--mcc$local_randomTickDivider <= 0) {
            BlockPos pos = new BlockPos(this);
            world.getVillageCollection().addToVillagerPositionList(pos);
            mcc$local_randomTickDivider = 70 + rand.nextInt(50);
            village = world.getVillageCollection().getNearestVillage(pos, 32);
            if (village == null) detachHome();
            else {
                setHomePosAndDistance(village.getCenter(), village.getVillageRadius());
                if (isLookingForHome) {
                    isLookingForHome = false;
                    village.setDefaultPlayerReputation(5);
                }
            }
        }
        if (!isTrading() && timeUntilReset > 0 && --timeUntilReset <= 0) {
            if (needsInitilization) {
                if (buyingList != null) {
                    for (MerchantRecipe recipe : buyingList) {
                        if (recipe.isRecipeDisabled()) recipe.increaseMaxTradeUses(rand.nextInt(6) + rand.nextInt(6) + 2);
                    }
                }
                populateBuyingList();
                needsInitilization = false;
                if (village != null && lastBuyingPlayer != null) {
                    world.setEntityState(this, (byte) 14);
                    village.modifyPlayerReputation(lastBuyingPlayer, 1);
                }
            }
            addPotionEffect(new legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect(legacyconnector.v1_12_2.net.minecraft.init.MobEffects.REGENERATION, 200, 0));
        }
        super.updateAITasks();
    }

    /** Its village remembers who hurt it; a player loses reputation there (three times as much for a child). */
    @Override
    public void setRevengeTarget(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase target) {
        super.setRevengeTarget(target);
        if (mcc$villager() != null || village == null || target == null) return;
        village.addOrRenewAgressor(target);
        if (target instanceof EntityPlayer) {
            village.modifyPlayerReputation(target.getUniqueID(), isChild() ? -3 : -1);
            if (isEntityAlive()) mcc$get$world(this).setEntityState(this, (byte) 13);
        }
    }

    @Override
    public void onDeath(DamageSource cause) {
        if (mcc$villager() == null && village != null) {
            var killer = cause.getTrueSource();
            if (killer instanceof EntityPlayer) village.modifyPlayerReputation(killer.getUniqueID(), -2);
            else if (killer instanceof legacyconnector.v1_12_2.net.minecraft.entity.monster.IMob) village.endMatingSeason();
            else if (killer == null && mcc$get$world(this).getClosestPlayerToEntity(this, 16.0D) != null) village.endMatingSeason();
        }
        super.onDeath(cause);
    }

    /** In 1.12.2 a villager is named after its career. */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent getDisplayName() {
        if (mcc$villager() != null) return super.getDisplayName();
        var team = getTeam();
        String custom = getCustomNameTag();
        legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent name;
        if (custom != null && !custom.isEmpty()) {
            name = new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString(
                    legacyconnector.v1_12_2.net.minecraft.scoreboard.ScorePlayerTeam.formatPlayerName(team, custom));
        } else {
            if (buyingList == null) populateBuyingList();
            var career = getProfessionForge().getCareer(mcc$careerId - 1);
            if (career == null) return super.getDisplayName();
            name = new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentTranslation("entity.Villager." + career.getName());
            if (team != null) name.getStyle().setColor(team.getColor());
        }
        name.getStyle().setHoverEvent(getHoverEvent());
        name.getStyle().setInsertion(getCachedUniqueIdString());
        return name;
    }

    @Override
    public void handleStatusUpdate(byte id) {
        var particle = mcc$villager() != null ? null : switch (id) {
            case 12 -> legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.HEART;
            case 13 -> legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.VILLAGER_ANGRY;
            case 14 -> legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.VILLAGER_HAPPY;
            default -> null;
        };
        if (particle == null) {
            super.handleStatusUpdate(id);
            return;
        }
        float width = mcc$get$width(this), height = mcc$get$height(this);
        for (int i = 0; i < 5; ++i) {
            double x = rand.nextGaussian() * 0.02D, y = rand.nextGaussian() * 0.02D, z = rand.nextGaussian() * 0.02D;
            mcc$get$world(this).spawnParticle(particle, mcc$x() + rand.nextFloat() * width * 2.0F - width, mcc$y() + 1.0D + rand.nextFloat() * height,
                    mcc$z() + rand.nextFloat() * width * 2.0F - width, x, y, z);
        }
    }

    /** At its next village the players' reputation starts at 5 (set for the villagers a village is made with). */
    public void setLookingForHome() {
        isLookingForHome = true;
    }

    /** Lightning makes it a witch. */
    @Override
    public void onStruckByLightning(legacyconnector.v1_12_2.net.minecraft.entity.effect.EntityLightningBolt bolt) {
        if (mcc$villager() != null) {
            super.onStruckByLightning(bolt);
            return;
        }
        World world = mcc$get$world(this);
        if (world.isRemote || mcc$get$isDead(this)) return;
        var witch = new legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityWitch(world);
        witch.setLocationAndAngles(mcc$x(), mcc$y(), mcc$z(), mcc$get$rotationYaw(this), mcc$get$rotationPitch(this));
        witch.onInitialSpawn(world.getDifficultyForLocation(new BlockPos(witch)), null);
        witch.setNoAI(isAIDisabled());
        if (hasCustomName()) {
            witch.setCustomNameTag(getCustomNameTag());
            witch.setAlwaysRenderNameTag(getAlwaysRenderNameTag());
        }
        world.spawnEntity(witch);
        setDead();
    }

    /** It gathers food and seeds into its inventory. */
    @Override
    protected void updateEquipmentIfNeeded(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem itemEntity) {
        if (mcc$villager() != null) {
            super.updateEquipmentIfNeeded(itemEntity);
            return;
        }
        ItemStack stack = itemEntity.getItem();
        if (!canVillagerPickupItem(stack.getItem())) return;
        ItemStack rest = villagerInventory.addItem(stack);
        if (rest.isEmpty()) itemEntity.mcc$taken();
        else stack.setCount(rest.getCount());
    }

    private boolean canVillagerPickupItem(Item item) {
        Object modern = item.mcc$modern;
        return modern == net.minecraft.world.item.Items.BREAD || modern == net.minecraft.world.item.Items.POTATO || modern == net.minecraft.world.item.Items.CARROT
                || modern == net.minecraft.world.item.Items.WHEAT || modern == net.minecraft.world.item.Items.WHEAT_SEEDS
                || modern == net.minecraft.world.item.Items.BEETROOT || modern == net.minecraft.world.item.Items.BEETROOT_SEEDS;
    }

    @Override
    public boolean replaceItemInInventory(int slot, ItemStack stack) {
        if (super.replaceItemInInventory(slot, stack)) return true;
        int own = slot - 300;
        if (own < 0 || own >= villagerInventory.getSizeInventory()) return false;
        villagerInventory.setInventorySlotContents(own, stack);
        return true;
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.5D);
    }

    public boolean isMating() {
        return isMating;
    }

    public void setMating(boolean mating) {
        isMating = mating;
    }

    public boolean isPlaying() {
        return isPlaying;
    }

    public void setPlaying(boolean playing) {
        isPlaying = playing;
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData onInitialSpawn(legacyconnector.v1_12_2.net.minecraft.world.DifficultyInstance difficulty,
            legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData data) {
        return finalizeMobSpawn(difficulty, data, true);
    }

    /**
     * Forge: the villager's spawn set-up. After the living set-up a villager takes a random profession ({@code forgeCheck}: not one that
     * was a zombie), then its work and its trades.
     */
    public legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData finalizeMobSpawn(legacyconnector.v1_12_2.net.minecraft.world.DifficultyInstance difficulty,
            legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData data, boolean forgeCheck) {
        data = super.onInitialSpawn(difficulty, data);
        if (forgeCheck) {
            World world = mcc$get$world(this);
            legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.setRandomProfession(this, world == null ? getRNG() : world.rand);
        }
        setAdditionalAItasks();
        if (mcc$gameVillager() == null) {
            try {
                populateBuyingList();
            } catch (RuntimeException | LinkageError e) {
                // trades are made again when a player opens them
            }
        }
        return data;
    }

    public InventoryBasic getVillagerInventory() {
        return villagerInventory;
    }

    // ------------------------------------------------------------------ food, farming and breeding (1.12 rules; a game villager answers with its own)

    private boolean mcc$willingToMate;
    /** Phantom field: {@link #mcc$get$isWillingToMate}. */
    @Deprecated
    private boolean isWillingToMate;
    /** Ticks until a trade that sold out is restocked (with {@link #needsInitilization}, a new trade tier is added then). */
    private int timeUntilReset;
    private boolean needsInitilization;
    /** Emeralds the villager earned from trades. */
    private int wealth;

    /** isWillingToMate: the breeding readiness (the modern villager's for vanilla villagers). */
    public static boolean mcc$get$isWillingToMate(EntityVillager v) {
        return v.getIsWillingToMate(false);
    }

    public static void mcc$set$isWillingToMate(EntityVillager v, boolean value) {
        v.setIsWillingToMate(value);
    }

    private net.minecraft.world.entity.npc.Villager mcc$gameVillager() {
        return mcc$hosted() ? null : mcc$villager();
    }

    private static Object mcc$modernItem(ItemStack stack) {
        return stack == null || stack.isEmpty() ? null : stack.getItem().mcc$modern;
    }

    /** Whether the inventory holds bread or crops worth {@code multiplier} meals (farmers also count wheat). */
    private boolean mcc$hasEnoughItems(int multiplier) {
        boolean farmer = getProfession() == 0;
        for (int i = 0; i < villagerInventory.getSizeInventory(); ++i) {
            ItemStack stack = villagerInventory.getStackInSlot(i);
            Object item = mcc$modernItem(stack);
            if (item == null) continue;
            int n = stack.getCount();
            if (item == net.minecraft.world.item.Items.BREAD && n >= 3 * multiplier) return true;
            if ((item == net.minecraft.world.item.Items.POTATO || item == net.minecraft.world.item.Items.CARROT
                    || item == net.minecraft.world.item.Items.BEETROOT) && n >= 12 * multiplier) {
                return true;
            }
            if (farmer && item == net.minecraft.world.item.Items.WHEAT && n >= 9 * multiplier) return true;
        }
        return false;
    }

    /** Wants more food: less than five meals for a farmer, less than one for the others. */
    public boolean wantsMoreFood() {
        var v = mcc$gameVillager();
        if (v != null) return v.wantsMoreFood();
        return !mcc$hasEnoughItems(getProfession() == 0 ? 5 : 1);
    }

    /** Has one meal, which it eats to become willing. */
    public boolean hasEnoughFoodToBreed() {
        var v = mcc$gameVillager();
        if (v != null) return !v.wantsMoreFood();
        return mcc$hasEnoughItems(1);
    }

    /** Has food to share (two meals or more). */
    public boolean canAbondonItems() {
        var v = mcc$gameVillager();
        if (v != null) return v.hasExcessFood();
        return mcc$hasEnoughItems(2);
    }

    /** Holds seeds or crops it can plant. */
    public boolean isFarmItemInInventory() {
        var v = mcc$gameVillager();
        if (v != null) return v.hasFarmSeeds();
        for (int i = 0; i < villagerInventory.getSizeInventory(); ++i) {
            Object item = mcc$modernItem(villagerInventory.getStackInSlot(i));
            if (item == net.minecraft.world.item.Items.WHEAT_SEEDS || item == net.minecraft.world.item.Items.POTATO
                    || item == net.minecraft.world.item.Items.CARROT || item == net.minecraft.world.item.Items.BEETROOT_SEEDS) {
                return true;
            }
        }
        return false;
    }

    /** Willing to breed; with {@code updateFirst} it eats a meal to become willing when it has one. */
    public boolean getIsWillingToMate(boolean updateFirst) {
        var v = mcc$gameVillager();
        if (v != null) return v.canBreed();
        if (!mcc$willingToMate && updateFirst && hasEnoughFoodToBreed()) {
            for (int i = 0; i < villagerInventory.getSizeInventory() && !mcc$willingToMate; ++i) {
                ItemStack stack = villagerInventory.getStackInSlot(i);
                Object item = mcc$modernItem(stack);
                if (item == null) continue;
                int cost = item == net.minecraft.world.item.Items.BREAD ? 3 : item == net.minecraft.world.item.Items.POTATO
                        || item == net.minecraft.world.item.Items.CARROT ? 12 : 0;
                if (cost > 0 && stack.getCount() >= cost) {
                    villagerInventory.decrStackSize(i, cost);
                    mcc$get$world(this).setEntityState(this, (byte) 18);
                    mcc$willingToMate = true;
                }
            }
        }
        return mcc$willingToMate;
    }

    public void setIsWillingToMate(boolean willing) {
        mcc$willingToMate = willing;
    }

    @Override
    protected boolean canDespawn() {
        return false;
    }

    @Override
    public EntityVillager createChild(EntityAgeable ageable) {
        World world = mcc$get$world(this);
        EntityVillager child = new EntityVillager(world);
        child.onInitialSpawn(world.getDifficultyForLocation(new BlockPos(child)), null);
        return child;
    }

    @Override
    public boolean canBeLeashedTo(EntityPlayer player) {
        return false;
    }

    // ------------------------------------------------------------------ trading (IMerchant)

    @Override
    public void setCustomer(EntityPlayer player) {
        var v = mcc$villager();
        if (v != null) v.setTradingPlayer(player == null ? null : player.mcc$player());
        buyingPlayer = player;
    }

    @Override
    public EntityPlayer getCustomer() {
        var v = mcc$villager();
        if (v != null) {
            var p = v.getTradingPlayer();
            return p == null ? null : (EntityPlayer) org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(p);
        }
        return buyingPlayer;
    }

    public boolean isTrading() {
        return getCustomer() != null;
    }

    /** The trades: a modern villager's current offers (a copy), or this villager's own list. */
    @Override
    public MerchantRecipeList getRecipes(EntityPlayer player) {
        var v = mcc$villager();
        if (v != null) {
            MerchantRecipeList list = new MerchantRecipeList();
            for (var offer : v.getOffers()) list.add(MerchantRecipe.mcc$of(offer));
            return list;
        }
        if (buyingList == null) populateBuyingList();
        return legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory.listTradeOffers(this, player, buyingList);
    }

    @Override
    public void setRecipes(MerchantRecipeList recipes) {
        var v = mcc$villager();
        if (v != null) {
            if (recipes != null) v.setOffers(recipes.mcc$toModern());
            return;
        }
        buyingList = recipes;
    }

    @Override
    public void useRecipe(MerchantRecipe recipe) {
        if (recipe == null) return;
        recipe.incrementToolUses();
        var v = mcc$gameVillager();
        var offer = v == null ? null : org.kylebeep.legacyconnector.core.entity.OffersFound.of(v.getOffers(),
                org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(recipe.getItemToBuy()), org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(recipe.getItemToSell()));
        if (offer != null) { // the recipe is a copy: the game counts the use of its own offer, rewards it and restocks
            v.notifyTrade(offer);
            return;
        }
        mcc$set$livingSoundTime(this, -getTalkInterval());
        playSound(legacy(SoundEvents.VILLAGER_YES), getSoundVolume(), getSoundPitch());
        int xp = 3 + rand.nextInt(4);
        if (recipe.getToolUses() == 1 || rand.nextInt(5) == 0) {
            timeUntilReset = 40;
            needsInitilization = true;
            setIsWillingToMate(true);
            lastBuyingPlayer = buyingPlayer == null ? null : buyingPlayer.getUniqueID();
            xp += 5;
        }
        if (recipe.getItemToBuy().getItem() == legacyconnector.v1_12_2.net.minecraft.init.Items.EMERALD) wealth += recipe.getItemToBuy().getCount();
        var m = mcc$entity;
        if (recipe.getRewardsExp() && m != null && !m.level().isClientSide()) {
            m.level().addFreshEntity(new net.minecraft.world.entity.ExperienceOrb(m.level(), m.getX(), m.getY() + 0.5D, m.getZ(), xp));
        }
        if (buyingPlayer instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP buyer) {
            legacyconnector.v1_12_2.net.minecraft.advancements.CriteriaTriggers.VILLAGER_TRADE.trigger(buyer, this, recipe.getItemToSell());
        }
    }

    @Override
    public void verifySellingItem(ItemStack stack) {
        if (mcc$entity != null && !mcc$entity.level().isClientSide() && mcc$get$livingSoundTime(this) > -getTalkInterval() + 20) {
            mcc$set$livingSoundTime(this, -getTalkInterval());
            playSound(legacy(stack == null || stack.isEmpty() ? SoundEvents.VILLAGER_NO : SoundEvents.VILLAGER_YES), getSoundVolume(), getSoundPitch());
        }
    }

    @Override
    public World getWorld() {
        return mcc$get$world(this);
    }

    @Override
    public BlockPos getPos() {
        return new BlockPos(this);
    }

    /** Right-click: trading with a villager that has trades (a view opens the modern villager's own screen). */
    @Override
    protected boolean processInteract(EntityPlayer player, EnumHand hand) {
        if (mcc$villager() != null) return super.processInteract(player, hand);
        ItemStack held = player.getHeldItem(hand);
        if (held.getItem() == legacyconnector.v1_12_2.net.minecraft.init.Items.NAME_TAG) {
            held.interactWithEntity(player, this, hand);
            return true;
        }
        if (!holdingSpawnEggOfClass(held, getClass()) && isEntityAlive() && !isTrading() && !isChild() && !player.isSneaking()) {
            if (buyingList == null) populateBuyingList();
            if (hand == EnumHand.MAIN_HAND) player.addStat(legacyconnector.v1_12_2.net.minecraft.stats.StatList.TALKED_TO_VILLAGER);
            if (buyingList == null || buyingList.isEmpty()) return super.processInteract(player, hand);
            if (!mcc$get$world(this).isRemote) {
                setCustomer(player);
                player.displayVillagerTradeGui(this);
            }
            return true;
        }
        return super.processInteract(player, hand);
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$villager() != null && mcc$ownTag(tag)) return;
        tag.setInteger("Profession", getProfession());
        tag.setString("ProfessionName", getProfessionForge().getRegistryName().toString());
        tag.setInteger("Riches", wealth);
        tag.setInteger("Career", mcc$get$careerId(this));
        tag.setInteger("CareerLevel", mcc$get$careerLevel(this));
        tag.setBoolean("Willing", getIsWillingToMate(false));
        if (buyingList != null) tag.setTag("Offers", buyingList.getRecipiesAsTags());
        var items = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList();
        for (int i = 0; i < villagerInventory.getSizeInventory(); ++i) {
            ItemStack s = villagerInventory.getStackInSlot(i);
            if (!s.isEmpty()) items.appendTag(s.writeToNBT(new NBTTagCompound()));
        }
        tag.setTag("Inventory", items);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$villager() != null && mcc$ownTag(tag)) {
            mcc$readChanged(tag);
            return;
        }
        setProfession(tag.getInteger("Profession"));
        if (tag.hasKey("ProfessionName")) {
            var name = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(tag.getString("ProfessionName"));
            var profession = legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.ForgeRegistries.VILLAGER_PROFESSIONS.getValue(name);
            setProfession(profession instanceof legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.VillagerProfession known ? known : legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.getById(0));
        }
        wealth = tag.getInteger("Riches");
        mcc$set$careerId(this, tag.getInteger("Career"));
        mcc$set$careerLevel(this, tag.getInteger("CareerLevel"));
        setIsWillingToMate(tag.getBoolean("Willing"));
        if (tag.hasKey("Offers", 10)) buyingList = new MerchantRecipeList(tag.getCompoundTag("Offers"));
        var items = tag.getTagList("Inventory", 10);
        for (int i = 0; i < items.tagCount(); ++i) {
            ItemStack s = new ItemStack(items.getCompoundTagAt(i));
            if (!s.isEmpty()) villagerInventory.addItem(s);
        }
        if (mcc$villager() == null) setCanPickUpLoot(true);
        setAdditionalAItasks();
    }

    /**
     * A tag a mod gave one of the game's villagers, which has loaded the modern keys: a profession or career of the 1.12.2 keys that is another one was
     * put there by the mod (or the tag has no modern keys), so it counts, with the trades of the tag.
     */
    private void mcc$readChanged(NBTTagCompound tag) {
        var profession = mcc$professionOf(tag);
        if (profession != null && profession != getProfessionForge()) {
            setProfession(profession);
            if (tag.hasKey("Offers", 10)) setRecipes(new MerchantRecipeList(tag.getCompoundTag("Offers")));
        }
        if (tag.hasKey("Career", 99) && tag.getInteger("Career") > 0 && tag.getInteger("Career") != mcc$get$careerId(this)) mcc$set$careerId(this, tag.getInteger("Career"));
        if (tag.hasKey("Riches", 99)) wealth = tag.getInteger("Riches");
    }

    /** The profession the 1.12.2 keys of a tag name, as 1.12.2 read them: the name before the number, a farmer for an unknown name; null without either key. */
    public static legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.VillagerProfession mcc$professionOf(NBTTagCompound tag) {
        if (!tag.hasKey("ProfessionName")) return tag.hasKey("Profession", 99) ? legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.getById(tag.getInteger("Profession")) : null;
        var named = legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.ForgeRegistries.VILLAGER_PROFESSIONS.getValue(
                new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(tag.getString("ProfessionName")));
        return named instanceof legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.VillagerProfession known ? known : legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.getById(0);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return legacy(isTrading() ? SoundEvents.VILLAGER_TRADE : SoundEvents.VILLAGER_AMBIENT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return legacy(SoundEvents.VILLAGER_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return legacy(SoundEvents.VILLAGER_DEATH);
    }

    @Override
    protected legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation getLootTable() {
        return legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTableList.ENTITIES_VILLAGER;
    }

    @Override
    public float getEyeHeight() {
        return isChild() ? 0.81F : 1.62F;
    }

    // ------------------------------------------------------------------ trade building blocks

    /** A price range: {@link #getPrice} picks one in [first, second] (negative ranges mean "this many items for one emerald"). */
    public static class PriceInfo extends legacyconnector.v1_12_2.net.minecraft.util.Tuple<Integer, Integer> {
        public PriceInfo(int min, int max) {
            super(min, max);
            if (max < min) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Villagers").warn("PriceRange({}, {}) invalid, {} smaller than {}", min, max, max, min);
        }

        public int getPrice(Random rand) {
            return getFirst() >= getSecond() ? getFirst() : getFirst() + rand.nextInt(getSecond() - getFirst() + 1);
        }
    }

    /** Adds trades to a merchant's list (a career's trades per level). */
    public interface ITradeList {
        void addMerchantRecipe(IMerchant merchant, MerchantRecipeList recipeList, Random random);
    }

    /** Buys items for an emerald. */
    public static class EmeraldForItems implements ITradeList {
        public Item buyingItem;
        public PriceInfo price;

        public EmeraldForItems(Item item, PriceInfo price) {
            this.buyingItem = item;
            this.price = price;
        }

        @Override
        public void addMerchantRecipe(IMerchant merchant, MerchantRecipeList recipeList, Random random) {
            int i = price == null ? 1 : price.getPrice(random);
            recipeList.add(new MerchantRecipe(new ItemStack(buyingItem, i, 0), legacyconnector.v1_12_2.net.minecraft.init.Items.EMERALD));
        }
    }

    /** Sells an item for emeralds (a negative price: several items for one emerald). */
    public static class ListItemForEmeralds implements ITradeList {
        public ItemStack itemToBuy;
        public PriceInfo priceInfo;

        public ListItemForEmeralds(Item item, PriceInfo price) {
            this(new ItemStack(item), price);
        }

        public ListItemForEmeralds(ItemStack stack, PriceInfo price) {
            this.itemToBuy = stack;
            this.priceInfo = price;
        }

        @Override
        public void addMerchantRecipe(IMerchant merchant, MerchantRecipeList recipeList, Random random) {
            int i = priceInfo == null ? 1 : priceInfo.getPrice(random);
            ItemStack emeralds;
            ItemStack sold;
            if (i < 0) {
                emeralds = new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.EMERALD);
                sold = new ItemStack(itemToBuy.getItem(), -i, itemToBuy.mcc$rawDamage());
            } else {
                emeralds = new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.EMERALD, i, 0);
                sold = new ItemStack(itemToBuy.getItem(), 1, itemToBuy.mcc$rawDamage());
            }
            recipeList.add(new MerchantRecipe(emeralds, sold));
        }
    }

    /** Sells an enchanted book (a random enchantment at a random level of its range) for emeralds and a book. */
    public static class ListEnchantedBookForEmeralds implements ITradeList {
        @Override
        public void addMerchantRecipe(IMerchant merchant, MerchantRecipeList recipeList, Random random) {
            var site = org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122b.ENCHANTED_BOOK_TRADE; // coremod hook site (no-op unless listed)
            if (site.listed() && site.active() && site.stands(recipeList, random)) return;
            legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment.getEnchantmentByLocation("protection"); // the vanilla enchantments register on first use
            legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment enchantment = legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment.REGISTRY.getRandomObject(random);
            if (enchantment == null) return;
            int i = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.getInt(random, enchantment.getMinLevel(), enchantment.getMaxLevel());
            ItemStack book = legacyconnector.v1_12_2.net.minecraft.item.ItemEnchantedBook.getEnchantedItemStack(
                    new legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentData(enchantment, i));
            int j = 2 + random.nextInt(5 + i * 10) + 3 * i;
            if (enchantment.isTreasureEnchantment()) j *= 2;
            if (j > 64) j = 64;
            recipeList.add(new MerchantRecipe(new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.BOOK),
                    new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.EMERALD, j, 0), book));
        }
    }

    /** Turns an item plus emeralds into another item. */
    public static class ItemAndEmeraldToItem implements ITradeList {
        public ItemStack buyingItemStack;
        public PriceInfo buyingPriceInfo;
        public ItemStack sellingItemstack;
        public PriceInfo sellingPriceInfo;

        public ItemAndEmeraldToItem(Item buying, PriceInfo buyingPrice, Item selling, PriceInfo sellingPrice) {
            this.buyingItemStack = new ItemStack(buying);
            this.buyingPriceInfo = buyingPrice;
            this.sellingItemstack = new ItemStack(selling);
            this.sellingPriceInfo = sellingPrice;
        }

        @Override
        public void addMerchantRecipe(IMerchant merchant, MerchantRecipeList recipeList, Random random) {
            int i = buyingPriceInfo.getPrice(random);
            int j = sellingPriceInfo.getPrice(random);
            recipeList.add(new MerchantRecipe(new ItemStack(buyingItemStack.getItem(), i, buyingItemStack.mcc$rawDamage()),
                    new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.EMERALD), new ItemStack(sellingItemstack.getItem(), j, sellingItemstack.mcc$rawDamage())));
        }
    }

    /** Sells an item enchanted at random (levels 5 to 19) for emeralds. */
    public static class ListEnchantedItemForEmeralds implements ITradeList {
        public ItemStack enchantedItemStack;
        public PriceInfo priceInfo;

        public ListEnchantedItemForEmeralds(Item item, PriceInfo price) {
            this.enchantedItemStack = new ItemStack(item);
            this.priceInfo = price;
        }

        @Override
        public void addMerchantRecipe(IMerchant merchant, MerchantRecipeList recipeList, Random random) {
            int i = priceInfo == null ? 1 : priceInfo.getPrice(random);
            ItemStack emeralds = new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.EMERALD, i, 0);
            ItemStack sold = legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentHelper.addRandomEnchantment(random,
                    new ItemStack(enchantedItemStack.getItem(), 1, enchantedItemStack.mcc$rawDamage()), 5 + random.nextInt(15), false);
            recipeList.add(new MerchantRecipe(emeralds, sold));
        }
    }

    /**
     * Sells a map to the nearest unexplored structure for emeralds and a compass. A merchant in a world without the structure offers none,
     * as in 1.12; a merchant without a world (a mod listing the trades) is offered the map without a target, so the trade can be shown.
     */
    public static class TreasureMapForEmeralds implements ITradeList {
        public PriceInfo value;
        public String destination;
        public legacyconnector.v1_12_2.net.minecraft.world.storage.MapDecoration.Type destinationType;

        public TreasureMapForEmeralds(PriceInfo price, String destination, legacyconnector.v1_12_2.net.minecraft.world.storage.MapDecoration.Type type) {
            this.value = price;
            this.destination = destination;
            this.destinationType = type;
        }

        @Override
        public void addMerchantRecipe(IMerchant merchant, MerchantRecipeList recipeList, Random random) {
            int i = value.getPrice(random);
            legacyconnector.v1_12_2.net.minecraft.world.World world = merchant == null ? null : merchant.getWorld();
            ItemStack map;
            if (world == null) {
                map = new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.FILLED_MAP);
            } else {
                var target = world.findNearestStructure(destination, merchant.getPos(), true);
                if (target == null) return;
                map = legacyconnector.v1_12_2.net.minecraft.item.ItemMap.setupNewMap(world, target.getX(), target.getZ(), (byte) 2, true, true);
                legacyconnector.v1_12_2.net.minecraft.item.ItemMap.renderBiomePreviewMap(world, map);
                legacyconnector.v1_12_2.net.minecraft.world.storage.MapData.addTargetDecoration(map, target, "+", destinationType);
            }
            map.setTranslatableName("filled_map." + destination.toLowerCase(java.util.Locale.ROOT));
            recipeList.add(new MerchantRecipe(new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.EMERALD, i, 0),
                    new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.COMPASS), map));
        }
    }
}
