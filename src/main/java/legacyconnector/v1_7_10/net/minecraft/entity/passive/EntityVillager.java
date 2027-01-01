package legacyconnector.v1_7_10.net.minecraft.entity.passive;

import legacyconnector.v1_7_10.net.minecraft.enchantment.Enchantment;
import legacyconnector.v1_7_10.net.minecraft.enchantment.EnchantmentData;
import legacyconnector.v1_7_10.net.minecraft.enchantment.EnchantmentHelper;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityAgeable;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIAvoidEntity;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIFollowGolem;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAILookAtTradePlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIMoveIndoors;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIMoveTowardsRestriction;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIOpenDoor;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIPlay;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIRestrictOpenDoor;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAISwimming;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAITradePlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIVillagerMate;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIWander;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIWatchClosest2;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIWatchClosest;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityZombie;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.IMob;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemEnchantedBook;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.potion.Potion;
import legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect;
import legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;
import legacyconnector.v1_7_10.net.minecraft.util.Tuple;
import legacyconnector.v1_7_10.net.minecraft.village.MerchantRecipe;
import legacyconnector.v1_7_10.net.minecraft.village.MerchantRecipeList;
import legacyconnector.v1_7_10.net.minecraft.village.Village;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.entity.LivingEntity;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VillagerBridge;

/** A modern villager as the 1.7.10 class: numeric professions (vanilla 0-4, mods' registered ids) and its trades. */
public class EntityVillager extends EntityAgeable implements legacyconnector.v1_7_10.net.minecraft.entity.INpc,
        legacyconnector.v1_7_10.net.minecraft.entity.IMerchant {
    /** Trades get likelier with the number the villager has already (a fifth of its square root). */
    private float field_82191_bN;

    /** The trade chance curve vanilla uses when it builds trade offers (mods reflect it: FiskHeroes). */
    public float adjustProbability(float probability) {
        float f = probability + field_82191_bN;
        return f > 0.9F ? 0.9F - (f - 0.9F) : f;
    }

    /** Item -> {@code Tuple(min, max)} count of the item a villager buys for one emerald. */
    public static final java.util.Map villagersSellingList = new java.util.HashMap();
    /** Item -> {@code Tuple(min, max)} emerald price (negative: items per emerald) of an item a villager sells. */
    public static final java.util.Map blacksmithSellingList = new java.util.HashMap();

    static {
        villagersSellingList.put(Items.coal, new Tuple(16, 24));
        villagersSellingList.put(Items.iron_ingot, new Tuple(8, 10));
        villagersSellingList.put(Items.gold_ingot, new Tuple(8, 10));
        villagersSellingList.put(Items.diamond, new Tuple(4, 6));
        villagersSellingList.put(Items.paper, new Tuple(24, 36));
        villagersSellingList.put(Items.book, new Tuple(11, 13));
        villagersSellingList.put(Items.written_book, new Tuple(1, 1));
        villagersSellingList.put(Items.ender_pearl, new Tuple(3, 4));
        villagersSellingList.put(Items.ender_eye, new Tuple(2, 3));
        villagersSellingList.put(Items.porkchop, new Tuple(14, 18));
        villagersSellingList.put(Items.beef, new Tuple(14, 18));
        villagersSellingList.put(Items.chicken, new Tuple(14, 18));
        villagersSellingList.put(Items.cooked_fished, new Tuple(9, 13));
        villagersSellingList.put(Items.wheat_seeds, new Tuple(34, 48));
        villagersSellingList.put(Items.melon_seeds, new Tuple(30, 38));
        villagersSellingList.put(Items.pumpkin_seeds, new Tuple(30, 38));
        villagersSellingList.put(Items.wheat, new Tuple(18, 22));
        villagersSellingList.put(Item.getItemFromBlock(Blocks.wool), new Tuple(14, 22));
        villagersSellingList.put(Items.rotten_flesh, new Tuple(36, 64));
        blacksmithSellingList.put(Items.flint_and_steel, new Tuple(3, 4));
        blacksmithSellingList.put(Items.shears, new Tuple(3, 4));
        blacksmithSellingList.put(Items.iron_sword, new Tuple(7, 11));
        blacksmithSellingList.put(Items.diamond_sword, new Tuple(12, 14));
        blacksmithSellingList.put(Items.iron_axe, new Tuple(6, 8));
        blacksmithSellingList.put(Items.diamond_axe, new Tuple(9, 12));
        blacksmithSellingList.put(Items.iron_pickaxe, new Tuple(7, 9));
        blacksmithSellingList.put(Items.diamond_pickaxe, new Tuple(10, 12));
        blacksmithSellingList.put(Items.iron_shovel, new Tuple(4, 6));
        blacksmithSellingList.put(Items.diamond_shovel, new Tuple(7, 8));
        blacksmithSellingList.put(Items.iron_hoe, new Tuple(4, 6));
        blacksmithSellingList.put(Items.diamond_hoe, new Tuple(7, 8));
        blacksmithSellingList.put(Items.iron_boots, new Tuple(4, 6));
        blacksmithSellingList.put(Items.diamond_boots, new Tuple(7, 8));
        blacksmithSellingList.put(Items.iron_helmet, new Tuple(4, 6));
        blacksmithSellingList.put(Items.diamond_helmet, new Tuple(7, 8));
        blacksmithSellingList.put(Items.iron_chestplate, new Tuple(10, 14));
        blacksmithSellingList.put(Items.diamond_chestplate, new Tuple(16, 19));
        blacksmithSellingList.put(Items.iron_leggings, new Tuple(8, 10));
        blacksmithSellingList.put(Items.diamond_leggings, new Tuple(11, 14));
        blacksmithSellingList.put(Items.chainmail_boots, new Tuple(5, 7));
        blacksmithSellingList.put(Items.chainmail_helmet, new Tuple(5, 7));
        blacksmithSellingList.put(Items.chainmail_chestplate, new Tuple(11, 15));
        blacksmithSellingList.put(Items.chainmail_leggings, new Tuple(9, 11));
        blacksmithSellingList.put(Items.bread, new Tuple(-4, -2));
        blacksmithSellingList.put(Items.melon, new Tuple(-8, -4));
        blacksmithSellingList.put(Items.apple, new Tuple(-8, -4));
        blacksmithSellingList.put(Items.cookie, new Tuple(-10, -7));
        blacksmithSellingList.put(Item.getItemFromBlock(Blocks.glass), new Tuple(-5, -3));
        blacksmithSellingList.put(Item.getItemFromBlock(Blocks.bookshelf), new Tuple(3, 4));
        blacksmithSellingList.put(Items.leather_chestplate, new Tuple(4, 5));
        blacksmithSellingList.put(Items.leather_boots, new Tuple(2, 4));
        blacksmithSellingList.put(Items.leather_helmet, new Tuple(2, 4));
        blacksmithSellingList.put(Items.leather_leggings, new Tuple(2, 4));
        blacksmithSellingList.put(Items.saddle, new Tuple(6, 8));
        blacksmithSellingList.put(Items.experience_bottle, new Tuple(-4, -1));
        blacksmithSellingList.put(Items.redstone, new Tuple(-4, -1));
        blacksmithSellingList.put(Items.compass, new Tuple(10, 12));
        blacksmithSellingList.put(Items.clock, new Tuple(10, 12));
        blacksmithSellingList.put(Item.getItemFromBlock(Blocks.glowstone), new Tuple(-3, -1));
        blacksmithSellingList.put(Items.cooked_porkchop, new Tuple(-7, -5));
        blacksmithSellingList.put(Items.cooked_beef, new Tuple(-7, -5));
        blacksmithSellingList.put(Items.cooked_chicken, new Tuple(-8, -6));
        blacksmithSellingList.put(Items.ender_eye, new Tuple(7, 11));
        blacksmithSellingList.put(Items.arrow, new Tuple(-12, -8));
    }

    /** Adds, with {@code chance}, a trade where the villager buys {@code item} (count from {@link #villagersSellingList}) for an emerald. */
    public static void func_146091_a(MerchantRecipeList list, legacyconnector.v1_7_10.net.minecraft.item.Item item, java.util.Random random,
            float chance) {
        if (random.nextFloat() < chance) {
            list.add(new legacyconnector.v1_7_10.net.minecraft.village.MerchantRecipe(
                    new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(item, mcc$roll(villagersSellingList, item, random), 0),
                    legacyconnector.v1_7_10.net.minecraft.init.Items.emerald));
        }
    }

    /** Adds, with {@code chance}, a trade where the villager sells {@code item} for emeralds (price from {@link #blacksmithSellingList}). */
    public static void func_146089_b(MerchantRecipeList list, legacyconnector.v1_7_10.net.minecraft.item.Item item, java.util.Random random,
            float chance) {
        if (random.nextFloat() < chance) {
            int price = mcc$roll(blacksmithSellingList, item, random);
            var emerald = legacyconnector.v1_7_10.net.minecraft.init.Items.emerald;
            var buy = new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(emerald, price < 0 ? 1 : price, 0);
            var sell = new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(item, price < 0 ? -price : 1, 0);
            list.add(new legacyconnector.v1_7_10.net.minecraft.village.MerchantRecipe(buy, sell));
        }
    }

    /** A count in the item's {@code Tuple(min, max)} range of {@code table} (1 if the item has none), as vanilla rolls it. */
    private static int mcc$roll(java.util.Map table, Object item, java.util.Random random) {
        if (!(table.get(item) instanceof legacyconnector.v1_7_10.net.minecraft.util.Tuple t)
                || !(t.getFirst() instanceof Integer min) || !(t.getSecond() instanceof Integer max)) {
            return 1;
        }
        return min >= max ? min : min + random.nextInt(max - min);
    }

    public EntityVillager(legacyconnector.v1_7_10.net.minecraft.world.World world) {
        this(world, 0);
    }

    public EntityVillager(legacyconnector.v1_7_10.net.minecraft.world.World world, int profession) {
        super(world);
        // a view of a villager that is there already keeps what that one is
        if (!mcc$existingNativeView()) setProfession(profession);
        mcc$kindSize(0.6F, 1.8F);
        mcc$breakDoors();
        mcc$avoidWater();
        if (mcc$host() == null) return; // one of the game's villagers has its own mind
        tasks.addTask(0, new EntityAISwimming(this));
        tasks.addTask(1, new EntityAIAvoidEntity(this, EntityZombie.class, 8.0F, 0.6D, 0.6D));
        tasks.addTask(1, new EntityAITradePlayer(this));
        tasks.addTask(1, new EntityAILookAtTradePlayer(this));
        tasks.addTask(2, new EntityAIMoveIndoors(this));
        tasks.addTask(3, new EntityAIRestrictOpenDoor(this));
        tasks.addTask(4, new EntityAIOpenDoor(this, true));
        tasks.addTask(5, new EntityAIMoveTowardsRestriction(this, 0.6D));
        tasks.addTask(6, new EntityAIVillagerMate(this));
        tasks.addTask(7, new EntityAIFollowGolem(this));
        tasks.addTask(8, new EntityAIPlay(this, 0.32D));
        tasks.addTask(9, new EntityAIWatchClosest2(this, EntityPlayer.class, 3.0F, 1.0F));
        tasks.addTask(9, new EntityAIWatchClosest2(this, EntityVillager.class, 5.0F, 0.02F));
        tasks.addTask(9, new EntityAIWander(this, 0.6D));
        tasks.addTask(10, new EntityAIWatchClosest(this, EntityLiving.class, 8.0F));
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.5D);
    }

    protected EntityVillager(LivingEntity modern) {
        super(modern);
    }

    /**
     * Phantom: the trades the villager offers. Trade handlers of mods add to it directly (instead of to the list they are given, from which the
     * villager picks): while they run it is a list of its own, whose entries the villager then offers.
     */
    @Deprecated
    public MerchantRecipeList buyingList;
    private MerchantRecipeList mcc$added;
    private boolean mcc$collecting;

    public static MerchantRecipeList mcc$get$buyingList(EntityVillager e) {
        var v = e.villager();
        return v == null || e.mcc$collecting ? e.mcc$added : VillagerBridge.recipesOf(v);
    }

    public static void mcc$set$buyingList(EntityVillager e, MerchantRecipeList list) {
        var v = e.villager();
        if (v == null || e.mcc$collecting) e.mcc$added = list;
        else VillagerBridge.replaceOffers(v, list);
    }

    /** Runs trade handlers and returns what they added to {@code buyingList} (null: nothing). */
    public MerchantRecipeList mcc$collectTrades(Runnable handlers) {
        if (mcc$hosted()) { // a mod's own villager has the list itself
            handlers.run();
            return null;
        }
        if (mcc$collecting) return null;
        mcc$collecting = true;
        mcc$added = null;
        try {
            handlers.run();
            return mcc$added;
        } finally {
            mcc$collecting = false;
            mcc$added = null;
        }
    }

    private net.minecraft.world.entity.npc.Villager villager() {
        return mcc$entity instanceof net.minecraft.world.entity.npc.Villager v ? v : null;
    }

    /**
     * 1.7.10's private {@code addDefaultEquipmentAndRecipies(int)} (mods call it by reflection to give a villager its trades): the villager
     * makes the trades of its profession and level as it does when it levels up, with the legacy trade handlers run on them.
     */
    private void addDefaultEquipmentAndRecipies(int count) {
        var v = villager();
        if (v != null && !v.level().isClientSide()) VillagerBridge.addTrades(v, count);
        if (!mcc$hosted()) return;
        field_82191_bN = mcc$added == null ? 0.0F : MathHelper.sqrt_float(mcc$added.size()) * 0.2F;
        MerchantRecipeList list = new MerchantRecipeList();
        legacyconnector.v1_7_10.cpw.mods.fml.common.registry.VillagerRegistry.manageVillagerTrades(list, this, getProfession(), rand);
        mcc$professionTrades(list);
        if (list.isEmpty()) func_146091_a(list, Items.gold_ingot, rand, 1.0F);
        java.util.Collections.shuffle(list);
        if (mcc$added == null) mcc$added = new MerchantRecipeList();
        for (int i = 0; i < count && i < list.size(); i++) mcc$added.addToListWithCheck((MerchantRecipe) list.get(i));
    }

    /** What a farmer, librarian, priest, smith or butcher may offer. */
    private void mcc$professionTrades(MerchantRecipeList list) {
        switch (getProfession()) {
            case 0 -> {
                func_146091_a(list, Items.wheat, rand, adjustProbability(0.9F));
                func_146091_a(list, Item.getItemFromBlock(Blocks.wool), rand, adjustProbability(0.5F));
                func_146091_a(list, Items.chicken, rand, adjustProbability(0.5F));
                func_146091_a(list, Items.cooked_fished, rand, adjustProbability(0.4F));
                func_146089_b(list, Items.bread, rand, adjustProbability(0.9F));
                func_146089_b(list, Items.melon, rand, adjustProbability(0.3F));
                func_146089_b(list, Items.apple, rand, adjustProbability(0.3F));
                func_146089_b(list, Items.cookie, rand, adjustProbability(0.3F));
                func_146089_b(list, Items.shears, rand, adjustProbability(0.3F));
                func_146089_b(list, Items.flint_and_steel, rand, adjustProbability(0.3F));
                func_146089_b(list, Items.cooked_chicken, rand, adjustProbability(0.3F));
                func_146089_b(list, Items.arrow, rand, adjustProbability(0.5F));
                if (rand.nextFloat() < adjustProbability(0.5F)) {
                    list.add(new MerchantRecipe(new ItemStack(Blocks.gravel, 10), new ItemStack(Items.emerald), new ItemStack(Items.flint, 4 + rand.nextInt(2), 0)));
                }
            }
            case 1 -> {
                func_146091_a(list, Items.paper, rand, adjustProbability(0.8F));
                func_146091_a(list, Items.book, rand, adjustProbability(0.8F));
                func_146091_a(list, Items.written_book, rand, adjustProbability(0.3F));
                func_146089_b(list, Item.getItemFromBlock(Blocks.bookshelf), rand, adjustProbability(0.8F));
                func_146089_b(list, Item.getItemFromBlock(Blocks.glass), rand, adjustProbability(0.2F));
                func_146089_b(list, Items.compass, rand, adjustProbability(0.2F));
                func_146089_b(list, Items.clock, rand, adjustProbability(0.2F));
                if (rand.nextFloat() < adjustProbability(0.07F)) {
                    Enchantment enchantment = Enchantment.enchantmentsBookList[rand.nextInt(Enchantment.enchantmentsBookList.length)];
                    int level = MathHelper.getRandomIntegerInRange(rand, enchantment.getMinLevel(), enchantment.getMaxLevel());
                    ItemStack book = ((ItemEnchantedBook) Items.enchanted_book).getEnchantedItemStack(new EnchantmentData(enchantment, level));
                    int price = 2 + rand.nextInt(5 + level * 10) + 3 * level;
                    list.add(new MerchantRecipe(new ItemStack(Items.book), new ItemStack(Items.emerald, price), book));
                }
            }
            case 2 -> {
                func_146089_b(list, Items.ender_eye, rand, adjustProbability(0.3F));
                func_146089_b(list, Items.experience_bottle, rand, adjustProbability(0.2F));
                func_146089_b(list, Items.redstone, rand, adjustProbability(0.4F));
                func_146089_b(list, Item.getItemFromBlock(Blocks.glowstone), rand, adjustProbability(0.3F));
                for (Item gear : new Item[] {Items.iron_sword, Items.diamond_sword, Items.iron_chestplate, Items.diamond_chestplate, Items.iron_axe, Items.diamond_axe,
                        Items.iron_pickaxe, Items.diamond_pickaxe}) {
                    if (rand.nextFloat() >= adjustProbability(0.05F)) continue;
                    ItemStack plain = new ItemStack(gear, 1, 0), price = new ItemStack(Items.emerald, 2 + rand.nextInt(3), 0);
                    list.add(new MerchantRecipe(plain, price, EnchantmentHelper.addRandomEnchantment(rand, new ItemStack(gear, 1, 0), 5 + rand.nextInt(15))));
                }
            }
            case 3 -> {
                func_146091_a(list, Items.coal, rand, adjustProbability(0.7F));
                func_146091_a(list, Items.iron_ingot, rand, adjustProbability(0.5F));
                func_146091_a(list, Items.gold_ingot, rand, adjustProbability(0.5F));
                func_146091_a(list, Items.diamond, rand, adjustProbability(0.5F));
                func_146089_b(list, Items.iron_sword, rand, adjustProbability(0.5F));
                func_146089_b(list, Items.diamond_sword, rand, adjustProbability(0.5F));
                func_146089_b(list, Items.iron_axe, rand, adjustProbability(0.3F));
                func_146089_b(list, Items.diamond_axe, rand, adjustProbability(0.3F));
                func_146089_b(list, Items.iron_pickaxe, rand, adjustProbability(0.5F));
                func_146089_b(list, Items.diamond_pickaxe, rand, adjustProbability(0.5F));
                func_146089_b(list, Items.iron_shovel, rand, adjustProbability(0.2F));
                func_146089_b(list, Items.diamond_shovel, rand, adjustProbability(0.2F));
                func_146089_b(list, Items.iron_hoe, rand, adjustProbability(0.2F));
                func_146089_b(list, Items.diamond_hoe, rand, adjustProbability(0.2F));
                func_146089_b(list, Items.iron_boots, rand, adjustProbability(0.2F));
                func_146089_b(list, Items.diamond_boots, rand, adjustProbability(0.2F));
                func_146089_b(list, Items.iron_helmet, rand, adjustProbability(0.2F));
                func_146089_b(list, Items.diamond_helmet, rand, adjustProbability(0.2F));
                func_146089_b(list, Items.iron_chestplate, rand, adjustProbability(0.2F));
                func_146089_b(list, Items.diamond_chestplate, rand, adjustProbability(0.2F));
                func_146089_b(list, Items.iron_leggings, rand, adjustProbability(0.2F));
                func_146089_b(list, Items.diamond_leggings, rand, adjustProbability(0.2F));
                func_146089_b(list, Items.chainmail_boots, rand, adjustProbability(0.1F));
                func_146089_b(list, Items.chainmail_helmet, rand, adjustProbability(0.1F));
                func_146089_b(list, Items.chainmail_chestplate, rand, adjustProbability(0.1F));
                func_146089_b(list, Items.chainmail_leggings, rand, adjustProbability(0.1F));
            }
            case 4 -> {
                func_146091_a(list, Items.coal, rand, adjustProbability(0.7F));
                func_146091_a(list, Items.porkchop, rand, adjustProbability(0.5F));
                func_146091_a(list, Items.beef, rand, adjustProbability(0.5F));
                func_146089_b(list, Items.saddle, rand, adjustProbability(0.1F));
                func_146089_b(list, Items.leather_chestplate, rand, adjustProbability(0.3F));
                func_146089_b(list, Items.leather_boots, rand, adjustProbability(0.3F));
                func_146089_b(list, Items.leather_helmet, rand, adjustProbability(0.3F));
                func_146089_b(list, Items.leather_leggings, rand, adjustProbability(0.3F));
                func_146089_b(list, Items.cooked_porkchop, rand, adjustProbability(0.3F));
                func_146089_b(list, Items.cooked_beef, rand, adjustProbability(0.3F));
            }
            default -> { }
        }
    }

    /** A mod's villager, no view of one of the game's: its profession is in watcher slot 16, as in 1.7.10. */
    private boolean mcc$own() {
        return dataWatcher != null && (mcc$entity == null || mcc$hosted());
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataWatcher.addObject(16, Integer.valueOf(0));
    }

    /** The emeralds it has taken. */
    private int wealth;

    public int getProfession() {
        var v = villager();
        return v == null && !mcc$own() ? 0 : dataWatcher.getWatchableObjectInt(16);
    }

    public void setProfession(int id) {
        var v = villager();
        if (v == null) {
            if (mcc$own()) dataWatcher.updateObject(16, Integer.valueOf(id));
            return;
        }
        // a new villager is a farmer unless told otherwise; one of the game's without work reads as one, and stays without when told the number it reads as
        if (v.getVillagerData().getProfession() == net.minecraft.world.entity.npc.VillagerProfession.NONE
                && org.kylebeep.legacyconnector.core.EntityKinds.unspawned(v)) mcc$employ(v, id);
        // a number no profession has stays in the watcher, as in 1.7.10
        dataWatcher.updateObject(16, Integer.valueOf(id));
    }

    /** Gives one of the game's villagers the profession of a 1.7.10 number; false when none has it. */
    public static boolean mcc$employ(net.minecraft.world.entity.npc.Villager villager, int id) {
        var profession = VillagerBridge.professionOf(id);
        if (profession == null) return false;
        villager.setVillagerData(villager.getVillagerData().setProfession(profession));
        org.kylebeep.legacyconnector.core.entity.LegacyProfessions.keep(villager);
        return true;
    }

    public MerchantRecipeList getRecipes(EntityPlayer player) {
        var v = villager();
        if (mcc$hosted() && mcc$added == null) addDefaultEquipmentAndRecipies(1);
        MerchantRecipeList list = v == null ? mcc$added == null ? new MerchantRecipeList() : mcc$added : VillagerBridge.recipesOf(v);
        return org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld.tradeList(list, player); // 1.7.10 coremods filtered the list per player
    }

    public EntityPlayer getCustomer() {
        if (mcc$hosted()) return buyingPlayer;
        var v = villager();
        var p = v == null ? null : v.getTradingPlayer();
        return p == null ? null : (EntityPlayer) org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(p);
    }

    public boolean isTrading() {
        if (mcc$hosted()) return buyingPlayer != null;
        var v = villager();
        return v != null && v.isTrading();
    }

    public boolean isPlayerStatusEnabled() {
        return true;
    }

    public void setCustomer(EntityPlayer player) {
        var v = villager();
        if (mcc$hosted()) buyingPlayer = player;
        if (v != null) v.setTradingPlayer(player == null ? null : player.mcc$player());
    }

    /** Client: the offers the server sent (a vanilla villager receives them itself). */
    public void setRecipes(MerchantRecipeList recipes) {
    }

    /** A trade was made: counts the use of the matching offer (the modern villager rewards it as usual). */
    public void useRecipe(legacyconnector.v1_7_10.net.minecraft.village.MerchantRecipe recipe) {
        if (mcc$hosted()) {
            mcc$sold(recipe);
            return;
        }
        var v = villager();
        if (v == null || recipe == null) return;
        recipe.incrementToolUses();
        var sell = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(recipe.getItemToSell());
        var buy = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(recipe.getItemToBuy());
        var offer = org.kylebeep.legacyconnector.core.entity.OffersFound.of(v.getOffers(), buy, sell);
        if (offer != null) v.notifyTrade(offer);
    }

    public void verifySellingItem(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
        var v = villager();
        if (mcc$hosted() && !mcc$world().isRemote && livingSoundTime > -getTalkInterval() + 20) {
            livingSoundTime = -getTalkInterval();
            playSound(stack != null ? "mob.villager.yes" : "mob.villager.no", getSoundVolume(), getSoundPitch());
        }
        if (v != null) v.notifyTradeUpdated(stack == null ? net.minecraft.world.item.ItemStack.EMPTY : stack.mcc$modern());
    }

    /**
     * A spawned villager gets a random profession, vanilla's five and the registered ones all equally likely (FML). Up to 1.5.2 it was done here, since 1.6.4 in
     * {@code onSpawnWithEgg}, which calls this: a 1.5.2 villager that overrides this method keeps the profession it chooses.
     */
    @Override
    public void initCreature() {
        super.initCreature();
        legacyconnector.v1_7_10.cpw.mods.fml.common.registry.VillagerRegistry.applyRandomTrade(this, mcc$world().rand);
        // without a job site and without experience the modern villager would lose it again (as VillagerBridge.spawn)
        var v = villager();
        if (v != null && v.getVillagerXp() < 1) v.setVillagerXp(1);
    }

    /** A child of the same (vanilla) kind. */
    @Override
    public EntityVillager createChild(EntityAgeable mate) {
        EntityVillager child = new EntityVillager(mcc$world());
        child.onSpawnWithEgg(null);
        return child;
    }

    public boolean isMating;
    public boolean isLookingForHome;

    private boolean isPlaying;
    private boolean mcc$willingToMate;

    /** Whether the villager (a child) is playing with other children (set by {@code EntityAIPlay}; modern villagers have no such state). */
    public boolean isPlaying() {
        return isPlaying;
    }

    public void setPlaying(boolean playing) {
        this.isPlaying = playing;
    }

    /**
     * Whether the villager has the food to breed (3 bread, or 12 potatoes or carrots, in its inventory). With {@code refresh} the
     * inventory is looked at again when the villager was not willing before.
     */
    public boolean getIsWillingToMate(boolean refresh) {
        if (!mcc$willingToMate && refresh && villager() != null) {
            boolean food = false;
            var inventory = villager().getInventory();
            for (int i = 0; i < inventory.getContainerSize() && !food; i++) {
                var stack = inventory.getItem(i);
                if (stack.isEmpty()) continue;
                if (stack.is(net.minecraft.world.item.Items.BREAD) && stack.getCount() >= 3) food = true;
                else if ((stack.is(net.minecraft.world.item.Items.POTATO) || stack.is(net.minecraft.world.item.Items.CARROT)) && stack.getCount() >= 12) food = true;
            }
            mcc$willingToMate = food;
        }
        return mcc$willingToMate;
    }

    public void setIsWillingToMate(boolean willing) {
        this.mcc$willingToMate = willing;
    }

    public boolean isMating() {
        return isMating;
    }

    public void setMating(boolean mating) {
        this.isMating = mating;
    }

    /** The villager goes looking for a village house (the modern villager finds its own home). */
    public void setLookingForHome() {
        this.isLookingForHome = true;
    }

    /** 1.7.10: the task AI (mods' subclasses inherit it: their walking speed follows the move helper). */
    @Override
    public boolean isAIEnabled() {
        return true;
    }

    /** 1.7.10: a villager never despawns. */
    @Override
    protected boolean canDespawn() {
        return false;
    }

    @Override
    public void writeEntityToNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$keepsOwn(tag)) return;
        tag.setInteger("Profession", getProfession());
        tag.setInteger("Riches", wealth);
        var offers = mcc$get$buyingList(this);
        if (offers != null) tag.setTag("Offers", offers.getRecipiesAsTags());
    }

    /** Before its offers are read: another profession takes them away. */
    @Override
    protected void mcc$becomeSaved(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        if (tag.hasKey("Profession", 99) && !tag.hasKey("VillagerData")) setProfession(tag.getInteger("Profession"));
    }

    @Override
    public void readEntityFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$keepsOwn(tag, "Profession")) return;
        setProfession(tag.getInteger("Profession"));
        wealth = tag.getInteger("Riches");
        if (tag.hasKey("Offers", 10)) mcc$set$buyingList(this, new MerchantRecipeList(tag.getCompoundTag("Offers")));
    }

    // ------------------------------------------------------------------ a mod's own villager: what 1.7.10's class did itself

    private int randomTickDivider;
    private Village villageObj;
    private EntityPlayer buyingPlayer;
    /** Ticks after a trade of the newest offer until the villager has new ones. */
    private int timeUntilReset;
    private boolean needsInitilization;
    private String lastBuyingPlayer;

    /** A click opens the trades of a grown villager nobody trades with (not while sneaking or with a spawn egg). */
    @Override
    protected boolean interact(EntityPlayer player) {
        ItemStack held = player.inventory.getCurrentItem();
        if (!mcc$hosted() || held != null && held.getItem() == Items.spawn_egg || !isEntityAlive() || isTrading() || isChild() || player.isSneaking()) return super.interact(player);
        if (!mcc$world().isRemote) {
            setCustomer(player);
            player.displayGUIMerchant(this, getCustomNameTag());
        }
        return true;
    }

    private void mcc$sold(MerchantRecipe recipe) {
        recipe.incrementToolUses();
        livingSoundTime = -getTalkInterval();
        playSound("mob.villager.yes", getSoundVolume(), getSoundPitch());
        if (recipe.hasSameIDsAs((MerchantRecipe) mcc$added.get(mcc$added.size() - 1))) {
            timeUntilReset = 40;
            needsInitilization = true;
            lastBuyingPlayer = buyingPlayer == null ? null : buyingPlayer.getCommandSenderName();
        }
        if (recipe.getItemToBuy().getItem() == Items.emerald) wealth += ItemStack.mcc$get$stackSize(recipe.getItemToBuy());
    }

    /** It tells the village where it is and keeps to it; after a trade of its newest offer it fills up the others and learns one more. */
    @Override
    protected void updateAITick() {
        if (--randomTickDivider <= 0) {
            var villages = World.mcc$get$villageCollectionObj(mcc$world());
            int x = MathHelper.floor_double(mcc$get$posX(this)), y = MathHelper.floor_double(mcc$get$posY(this)), z = MathHelper.floor_double(mcc$get$posZ(this));
            villages.addVillagerPosition(x, y, z);
            randomTickDivider = 70 + rand.nextInt(50);
            villageObj = villages.findNearestVillage(x, y, z, 32);
            if (villageObj == null) {
                detachHome();
            } else {
                ChunkCoordinates center = villageObj.getCenter();
                setHomeArea(center.posX, center.posY, center.posZ, (int) (villageObj.getVillageRadius() * 0.6F));
                if (isLookingForHome) {
                    isLookingForHome = false;
                    villageObj.setDefaultPlayerReputation(5);
                }
            }
        }
        if (!isTrading() && timeUntilReset > 0 && --timeUntilReset <= 0) {
            if (needsInitilization) {
                if (mcc$added.size() > 1) {
                    for (Object o : mcc$added) {
                        MerchantRecipe recipe = (MerchantRecipe) o;
                        if (recipe.isRecipeDisabled()) recipe.func_82783_a(rand.nextInt(6) + rand.nextInt(6) + 2);
                    }
                }
                addDefaultEquipmentAndRecipies(1);
                needsInitilization = false;
                if (villageObj != null && lastBuyingPlayer != null) {
                    mcc$world().setEntityState(this, (byte) 14);
                    villageObj.setReputationForPlayer(lastBuyingPlayer, 1);
                }
            }
            addPotionEffect(new PotionEffect(Potion.regeneration.id, 200, 0));
        }
        super.updateAITick();
    }

    @Override
    public boolean allowLeashing() {
        return mcc$hosted() ? false : super.allowLeashing();
    }

    @Override
    public boolean mcc$answers(String method) {
        return method.equals("setRevengeTarget") || super.mcc$answers(method);
    }

    /** The village remembers who hurt it, and thinks worse of a player. */
    @Override
    public void setRevengeTarget(EntityLivingBase target) {
        super.setRevengeTarget(target);
        if (!mcc$hosted() || villageObj == null || target == null) return;
        villageObj.addOrRenewAgressor(target);
        if (target instanceof EntityPlayer) {
            villageObj.setReputationForPlayer(target.getCommandSenderName(), isChild() ? -3 : -1);
            if (isEntityAlive()) mcc$world().setEntityState(this, (byte) 13);
        }
    }

    /** Killed by a player it costs that player's reputation; killed by a monster, or with a player near, the village has no children for a while. */
    @Override
    public void onDeath(DamageSource source) {
        if (mcc$hosted() && villageObj != null) {
            Entity killer = source.getEntity();
            if (killer instanceof EntityPlayer) villageObj.setReputationForPlayer(killer.getCommandSenderName(), -2);
            else if (killer instanceof IMob || killer == null && mcc$world().getClosestPlayerToEntity(this, 16.0D) != null) villageObj.endMatingSeason();
        }
        super.onDeath(source);
    }

    @Override
    public void handleHealthUpdate(byte state) {
        String particle = !mcc$hosted() ? null : state == 12 ? "heart" : state == 13 ? "angryVillager" : state == 14 ? "happyVillager" : null;
        if (particle == null) {
            super.handleHealthUpdate(state);
            return;
        }
        float width = mcc$get$width(this), height = mcc$get$height(this);
        for (int i = 0; i < 5; i++) {
            double mx = rand.nextGaussian() * 0.02D, my = rand.nextGaussian() * 0.02D, mz = rand.nextGaussian() * 0.02D;
            mcc$world().spawnParticle(particle, mcc$get$posX(this) + rand.nextFloat() * width * 2.0F - width, mcc$get$posY(this) + 1.0D + rand.nextFloat() * height,
                    mcc$get$posZ(this) + rand.nextFloat() * width * 2.0F - width, mx, my, mz);
        }
    }

    @Override
    protected String getLivingSound() {
        return isTrading() ? "mob.villager.haggle" : "mob.villager.idle";
    }

    @Override
    protected String getHurtSound() {
        return "mob.villager.hit";
    }

    @Override
    protected String getDeathSound() {
        return "mob.villager.death";
    }
}
