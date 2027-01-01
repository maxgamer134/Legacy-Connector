package legacyconnector.v1_12_2.net.minecraft.item;

import legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry;

/** 1.12.2 {@code Item}: a registry entry with an unlocalized name, stack/damage limits and a creative tab. */
public class Item extends IForgeRegistryEntry.Impl<Item> {
    /** Forge: the horse armour tier of this item, which gives the armour points and the layer texture. */
    public legacyconnector.v1_12_2.net.minecraft.entity.passive.HorseArmorType getHorseArmorType(ItemStack stack) {
        return legacyconnector.v1_12_2.net.minecraft.entity.passive.HorseArmorType.getByItem(this);
    }

    /** Forge: the texture path of the horse armour layer a horse wears with this item. */
    public String getHorseArmorTexture(legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving wearer, ItemStack stack) {
        return getHorseArmorType(stack).getTextureName();
    }

    /** Forge: called every tick on the armour a horse wears. */
    public void onHorseArmorTick(legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving horse, ItemStack armor) {
    }

    public static final legacyconnector.v1_12_2.net.minecraft.util.registry.RegistryNamespaced<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation, Item> REGISTRY = org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.view(org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.ITEMS, null); // no default, as in Forge: an unknown name is null
    protected int maxStackSize = 64;
    private int maxDamage;
    private boolean hasSubtypes;
    private String unlocalizedName;
    private CreativeTabs tabToDisplayOn;
    private Item containerItem;
    protected boolean bFull3D;
    /** The modern item registered for this one (set by the bridge). */
    public Object mcc$modern;
    /** The modern vanilla item this one stands for, when it is a vanilla item. */
    public net.minecraft.world.item.Item mcc$vanillaModern;
    /** Stands for an item 1.12.2 never had: its stacks have the components in their tag, always, also once the item has a number. */
    public boolean mcc$later;
    /** What a stand-in shows of another item's data as its own damage and tag keys, or null (nearly always). */
    public org.kylebeep.legacyconnector.v1_12_2.bridge.StackView1122 mcc$stackView;
    /**
     * What 1.12.2's own item answered (org.kylebeep.legacyconnector.v1_12_2.bridge.VanillaTable1122), for the shim's vanilla items only (set when Items or
     * Vanilla1122 binds them; null for every mod item): the base methods below answer from it before their defaults.
     */
    public org.kylebeep.legacyconnector.v1_12_2.bridge.VanillaTable1122.Row mcc$vanilla;

    /** Makes this item one of the shim's vanilla items with 1.12.2's answers, and the fields 1.12.2's constructor set. */
    public final void mcc$vanilla(org.kylebeep.legacyconnector.v1_12_2.bridge.VanillaTable1122.Row row) {
        mcc$vanilla = row;
        if (row == null) return;
        Integer i;
        if ((i = row.integer(0, "stack")) != null) maxStackSize = i;
        if ((i = row.integer(0, "maxDamage")) != null) maxDamage = i;
        Boolean b;
        if ((b = row.bool(0, "subtypes")) != null) hasSubtypes = b;
        if ((b = row.bool(0, "full3d")) != null) bFull3D = b;
        String key = row.get("key");
        if (key != null && key.startsWith("item.")) unlocalizedName = key.substring("item.".length());
    }

    /** 1.12.2's key of the item ({@code meta} < 0) or of a subtype's stack, or null. */
    protected final String mcc$vanillaKey(int meta) {
        if (mcc$vanilla == null) return null;
        return meta < 0 ? mcc$vanilla.get("key") : mcc$vanilla.get(meta & 15, "name");
    }

    /** The stacks 1.12.2 listed for the item when it is in the tab, or false when the table does not say. */
    protected final boolean mcc$vanillaSubItems(CreativeTabs tab, NonNullList<ItemStack> items) {
        String subs = mcc$vanilla == null ? null : mcc$vanilla.get("subs");
        if (subs == null || subs.isEmpty()) return false;
        if (!isInCreativeTab(tab)) return true;
        for (String m : subs.split(",")) {
            if (!m.isEmpty()) items.add(new ItemStack(this, 1, Integer.parseInt(m)));
        }
        return true;
    }

    public Item() {
    }

    public Item setUnlocalizedName(String name) {
        this.unlocalizedName = name;
        return this;
    }

    public String getUnlocalizedName() {
        String vanilla = mcc$vanillaKey(-1);
        if (vanilla != null) return vanilla;
        if (unlocalizedName == null) {
            var rn = getRegistryName();
            if (rn != null && "minecraft".equals(rn.getNamespace())) unlocalizedName = org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaNames.unlocalized(false, rn.getPath());
            else if (rn != null && mcc$vanillaModern != null) {
                // a stand-in: no mod of this version named it, "item.null" for all. The made up name is not kept: another kind of the item may have a real one
                String foreign = mcc$foreignKey(null);
                return foreign != null ? foreign : "item." + rn.getNamespace() + "." + rn.getPath();
            }
        }
        return "item." + unlocalizedName;
    }

    /**
     * The key of a stack. The mappings turn the mod's override of func_77667_c into getTranslationKey(ItemStack) while the shim's
     * callers use getUnlocalizedName(ItemStack): whichever name the mod overrode is the one that is called (AbyssalCraft's
     * metadata items name their variants this way).
     */
    public String getUnlocalizedName(ItemStack stack) {
        if (org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.overrides(getClass(), "getTranslationKey", ItemStack.class)) return getTranslationKey(stack);
        return defaultKey(stack);
    }

    /**
     * The unoverridden key of a stack (the item's key; an ItemBlock's is its block's). Vanilla item classes of the shim (ItemCloth, ItemSlab...) name
     * their subtypes here, never by overriding getUnlocalizedName(ItemStack): a mod subclass's own getTranslationKey must still win (it did in 1.12),
     * and its super call must reach this name.
     */
    protected String defaultKey(ItemStack stack) {
        String vanilla = stack == null ? null : mcc$vanillaKey(stack.mcc$rawDamage());
        if (vanilla != null) return vanilla;
        String foreign = stack == null ? null : mcc$foreignKey(stack);
        return foreign != null ? foreign : getUnlocalizedName();
    }

    /** The key another version's mod gave the item this one stands for ({@code stack}: its subtype), or null: only that key is in a language file. */
    protected final String mcc$foreignKey(ItemStack stack) {
        if (mcc$vanillaModern == null || unlocalizedName != null) return null;
        return stack != null && stack.hasTagCompound() ? org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.foreignKey(mcc$vanillaModern, stack)
                : org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.foreignKey(mcc$vanillaModern, stack == null ? 0 : stack.mcc$rawDamage());
    }

    public String getTranslationKey() {
        return getUnlocalizedName();
    }

    public Item setMaxStackSize(int size) {
        this.maxStackSize = size;
        return this;
    }

    public int getItemStackLimit() {
        return maxStackSize;
    }

    public int getItemStackLimit(ItemStack stack) {
        return getItemStackLimit(); // Forge 1.12.2: mods that override only the no-arg form are asked
    }

    public Item setMaxDamage(int max) {
        this.maxDamage = max;
        return this;
    }

    /** Stored defaults for the host if an overridden registration-time callback throws. */
    public final int mcc$rawMaxDamage() { return maxDamage; }
    public final int mcc$rawStackLimit() { return maxStackSize; }
    public final boolean mcc$rawDamageable() { return maxDamage > 0 && !hasSubtypes; }
    public final boolean mcc$rawHasSubtypes() { return hasSubtypes; }

    public int getMaxDamage() {
        return maxDamage;
    }

    public int getMaxDamage(ItemStack stack) {
        return getMaxDamage(); // Forge 1.12.2: mods that override only the no-arg form are asked
    }

    public boolean isDamageable() {
        return maxDamage > 0 && !hasSubtypes;
    }

    public Item setHasSubtypes(boolean has) {
        this.hasSubtypes = has;
        return this;
    }

    public boolean getHasSubtypes() {
        return hasSubtypes;
    }

    public Item setCreativeTab(CreativeTabs tab) {
        this.tabToDisplayOn = tab;
        return this;
    }

    public CreativeTabs getCreativeTab() {
        if (tabToDisplayOn == null && mcc$vanilla != null && mcc$vanilla.get("tab") != null) return org.kylebeep.legacyconnector.v1_12_2.bridge.VanillaTable1122.tab(mcc$vanilla.get("tab"));
        return tabToDisplayOn;
    }

    private String mcc$brewing18;

    /** 1.8: makes the item a brewing ingredient; the text says which bits of a potion's metadata it sets, clears, flips or needs ("+0-1!4&4"). */
    public Item setPotionEffect(String potionEffect) {
        this.mcc$brewing18 = potionEffect;
        if (potionEffect != null) org.kylebeep.legacyconnector.v1_8_9.bridge.Brewing189.use();
        return this;
    }

    /** 1.8: what the item does to a potion's metadata, or null when it is no ingredient. */
    public String getPotionEffect(ItemStack stack) {
        return mcc$brewing18;
    }

    /**
     * 1.8, client only: the model for the stack in a player's hand or null for the usual one ({@code HeldItemModels189} asks a mod's override).
     *
     * @param useRemaining the ticks left of the item's use, 0 when it is not in use
     */
    public legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation getModel(ItemStack stack,
            legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, int useRemaining) {
        return null;
    }

    public Item setContainerItem(Item item) {
        this.containerItem = item;
        return this;
    }

    public Item getContainerItem() {
        if (containerItem == null && mcc$vanilla != null && mcc$vanilla.get("container") != null) return getByNameOrId(mcc$vanilla.get("container"));
        return containerItem;
    }

    public boolean hasContainerItem() {
        return containerItem != null || mcc$vanilla != null && mcc$vanilla.get("container") != null;
    }

    /** Forge's stack-aware check (buckets keep their bucket, damaged tools themselves); the item-wide one by default. */
    public boolean hasContainerItem(ItemStack stack) {
        return hasContainerItem();
    }

    public ItemStack getContainerItem(ItemStack stack) {
        if (!hasContainerItem(stack)) return ItemStack.EMPTY;
        return new ItemStack(getContainerItem());
    }

    /** By subtype: whether the capability providers of its stacks save anything (see {@code ItemStack.mcc$learnCaps}). */
    final java.util.concurrent.ConcurrentHashMap<Integer, Integer> mcc$capKinds = new java.util.concurrent.ConcurrentHashMap<>(2);

    /** Forge: the capabilities a new stack of this item carries (fluid handlers of tanks and buckets, energy, ...); none by default. */
    public legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilityProvider initCapabilities(ItemStack stack,
            legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound nbt) {
        return null;
    }

    /** The tabs this item shows in (Forge: mods override it to list an item in several tabs). */
    public CreativeTabs[] getCreativeTabs() {
        return new CreativeTabs[] {getCreativeTab()};
    }

    private final java.util.Map<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation, IItemPropertyGetter> properties = new java.util.LinkedHashMap<>();

    /** A model property (bow pull, compass angle, ...) that item model overrides select on. */
    public void addPropertyOverride(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation key, IItemPropertyGetter getter) {
        synchronized (properties) {
            properties.put(key, getter);
        }
    }

    public IItemPropertyGetter getPropertyGetter(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation key) {
        synchronized (properties) {
            return properties.get(key);
        }
    }

    /** Every item has some in 1.12.2 (the game gives each "lefthanded" and "cooldown"). */
    public boolean hasCustomProperties() {
        return true;
    }

    /** The registered model properties (client model bridging reads them). */
    public java.util.Map<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation, IItemPropertyGetter> mcc$properties() {
        synchronized (properties) {
            return new java.util.LinkedHashMap<>(properties);
        }
    }

    public Item setFull3D() {
        this.bFull3D = true;
        return this;
    }

    public boolean isFull3D() {
        return bFull3D;
    }

    /** 1.8 forms of the use hooks: what an item does without an override (a mod's own override is bridged to the 1.12 form). */
    public ItemStack onItemRightClick(ItemStack stack, legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        return stack;
    }

    public boolean onItemUse(ItemStack stack, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.world.World world,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing side, float hitX, float hitY, float hitZ) {
        return false;
    }

    public ItemStack onItemUseFinish(ItemStack stack, legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        return stack;
    }

    /** The stacks the creative inventory lists for this item: one, or one per subtype for items with subtypes (override). */
    public void getSubItems(CreativeTabs tab, NonNullList<ItemStack> items) {
        mcc$defaultSubItems(tab, items);
    }

    /**
     * 1.8 to 1.10's {@code item.getSubItems(item, tab, list)} on a vanilla item: the item listed itself for any tab it was asked about (a mod's tab that
     * shows the dyes), where 1.11+ lists only for the item's own tab. The stacks for any tab when the ordinary call gave none.
     */
    public final void mcc$subItemsAnyTab(CreativeTabs tab, NonNullList<ItemStack> items) {
        int before = items.size();
        getSubItems(tab, items);
        if (items.size() != before || mcc$vanilla == null) return;
        String subs = mcc$vanilla.get("subs");
        if (subs != null && !subs.isEmpty()) {
            for (String m : subs.split(",")) {
                if (!m.isEmpty()) items.add(new ItemStack(this, 1, Integer.parseInt(m)));
            }
        } else {
            items.add(new ItemStack(this));
        }
    }

    /** What {@link #getSubItems} does without an override: the target of a 1.11.2 mod's {@code super.getSubItems(item, tab, list)} (see Redirects1112). */
    public final void mcc$defaultSubItems(CreativeTabs tab, NonNullList<ItemStack> items) {
        if (mcc$vanillaSubItems(tab, items)) return;
        if (isInCreativeTab(tab)) items.add(new ItemStack(this));
    }

    /** 1.8: the tint of an item layer (a dyed palette); a mod overrides it. */
    public int getColorFromItemStack(ItemStack stack, int renderPass) {
        return 0xFFFFFF;
    }

    /** 1.8: whether an item's class (below the shim's own classes) overrides {@link #getColorFromItemStack}. */
    public static final ClassValue<Boolean> MCC_COLOR18 = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> c) {
            for (Class<?> k = c; k != null && k != Item.class && !k.getName().startsWith("legacyconnector."); k = k.getSuperclass()) {
                if (org.kylebeep.legacyconnector.util.OwnMethods.declaresAny(k, m -> m.name().equals("getColorFromItemStack") && m.count() == 2 && m.takes(0, ItemStack.class))) return true;
            }
            return false;
        }
    };

    protected boolean isInCreativeTab(CreativeTabs targetTab) {
        for (CreativeTabs t : getCreativeTabs()) if (t != null && t == targetTab) return true;
        CreativeTabs tab = getCreativeTab();
        return tab != null && (targetTab == CreativeTabs.SEARCH || targetTab == tab);
    }

    /** 1.12's name of a stack: the translation of its key (mods call super.getItemStackDisplayName and decorate the result: AbyssalCraft's tools showed "null"). */
    public String getItemStackDisplayName(ItemStack stack) {
        String key = getUnlocalizedNameInefficiently(stack) + ".name";
        String name = legacyconnector.v1_12_2.net.minecraft.util.text.translation.I18n.translateToLocal(key).trim();
        if (mcc$vanillaModern != null && stack != null && (name.equals(key) || mcc$foreignKey(stack) != null)) {
            // a stand-in's key may be in no language file, and another version's mod may name its stacks in code: the name the modern item shows
            var modern = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(stack);
            if (!modern.isEmpty()) return modern.getItem().getName(modern).getString();
        }
        return name;
    }

    public boolean hasEffect(ItemStack stack) {
        // 1.12.2: an enchanted stack glints; the vanilla items that always glint (nether star, experience bottle, ...) from the table
        if (stack != null && stack.isItemEnchanted()) return true;
        Boolean vanilla = mcc$vanilla == null || stack == null ? null : mcc$vanilla.bool(stack.mcc$rawDamage() & 15, "effect");
        return vanilla != null && vanilla;
    }

    /** Tool tiers (an enum in 1.12.2; a class here so mods can add their own through EnumHelper). */
    public enum ToolMaterial {
        WOOD(0, 59, 2.0F, 0.0F, 15),
        STONE(1, 131, 4.0F, 1.0F, 5),
        IRON(2, 250, 6.0F, 2.0F, 14),
        DIAMOND(3, 1561, 8.0F, 3.0F, 10),
        GOLD(0, 32, 12.0F, 0.0F, 22);

        /** 1.8's name of the diamond tier. */
        public static final ToolMaterial EMERALD = DIAMOND;

        private final int harvestLevel;
        private final int maxUses;
        private final float efficiency;
        private final float attackDamage;
        private final int enchantability;
        private ItemStack repairMaterial = ItemStack.EMPTY;

        ToolMaterial(int harvestLevel, int maxUses, float efficiency, float attackDamage, int enchantability) {
            this.harvestLevel = harvestLevel;
            this.maxUses = maxUses;
            this.efficiency = efficiency;
            this.attackDamage = attackDamage;
            this.enchantability = enchantability;
        }

        public int getMaxUses() {
            return org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSites1122.material( // coremod hook site (no-op unless listed)
                    org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSites1122.MATERIAL_MAX_USES, this, maxUses);
        }

        public float getEfficiency() {
            return org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSites1122.material(
                    org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSites1122.MATERIAL_EFFICIENCY, this, efficiency);
        }

        public float getAttackDamage() {
            return org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSites1122.material(
                    org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSites1122.MATERIAL_ATTACK_DAMAGE, this, attackDamage);
        }

        public int getHarvestLevel() {
            return org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSites1122.material(
                    org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSites1122.MATERIAL_HARVEST_LEVEL, this, harvestLevel);
        }

        public int getEnchantability() {
            return org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSites1122.material(
                    org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSites1122.MATERIAL_ENCHANTABILITY, this, enchantability);
        }

        public ToolMaterial setRepairItem(ItemStack stack) {
            this.repairMaterial = stack;
            return this;
        }

        public ItemStack getRepairItemStack() {
            if (!repairMaterial.isEmpty()) return repairMaterial;
            Item own = getRepairItem();
            if (own != null) repairMaterial = new ItemStack(own, 1, 32767);
            return repairMaterial;
        }

        /** The game's own tiers name their material here, a mod's tier has none (null). */
        public Item getRepairItem() {
            return switch (name()) {
                case "WOOD" -> org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.gamesItem("planks");
                case "STONE" -> org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.gamesItem("cobblestone");
                case "IRON" -> legacyconnector.v1_12_2.net.minecraft.init.Items.IRON_INGOT;
                case "DIAMOND" -> legacyconnector.v1_12_2.net.minecraft.init.Items.DIAMOND;
                case "GOLD" -> legacyconnector.v1_12_2.net.minecraft.init.Items.GOLD_INGOT;
                default -> null;
            };
        }
    }

    /** {@code OreDictionary.itemMatches} without the ore dictionary, whose first use lets the game's items join the registry. */
    static boolean mcc$repairs(ItemStack material, ItemStack with) {
        if (material.isEmpty() || with.isEmpty() || material.getItem() != with.getItem()) return false;
        int wanted = material.getMetadata(), given = with.getMetadata();
        return wanted == 32767 || given == 32767 || wanted == given;
    }

    /** Forge 1.8.9: lets an item change the chest entry that names it, or drop it with null; an enchanted book is enchanted anew at level 30. */
    public legacyconnector.v1_12_2.net.minecraft.util.WeightedRandomChestContent getChestGenBase(
            legacyconnector.v1_12_2.net.minecraftforge.common.ChestGenHooks chest, java.util.Random rnd,
            legacyconnector.v1_12_2.net.minecraft.util.WeightedRandomChestContent original) {
        if (!(this instanceof ItemEnchantedBook)) return original;
        var book = legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentHelper.addRandomEnchantment(rnd,
                new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.BOOK), 30);
        // without a running server there are no enchantments to choose from and the entry stays as it is
        return book.getItem() instanceof ItemEnchantedBook ? new legacyconnector.v1_12_2.net.minecraft.util.WeightedRandomChestContent(book,
                original.minStackSize, original.maxStackSize, original.itemWeight) : original;
    }

    public static Item getItemFromBlock(legacyconnector.v1_12_2.net.minecraft.block.Block block) {
        if (org.kylebeep.legacyconnector.v1_12_2.OracleRegistry1122.active) {
            // the dev-only vanilla oracle's blocks (OracleSelfTest1122) reach here through the base methods they inherit
            Item oracle = org.kylebeep.legacyconnector.v1_12_2.OracleRegistry1122.exactItemOf(block);
            if (oracle != null) return oracle;
        }
        Item item = org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.listedItemOf(block);
        return item != null ? item : legacyconnector.v1_12_2.net.minecraft.init.Items.AIR;
    }

    public static Item getItemById(int id) {
        return REGISTRY.getObjectById(id);
    }

    public static int getIdFromItem(Item item) {
        return item == null ? 0 : REGISTRY.getIDForObject(item);
    }

    public static Item getByNameOrId(String id) {
        Item item = REGISTRY.getObject(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(id));
        if (item != null) return item;
        try {
            return getItemById(Integer.parseInt(id));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public Item setTranslationKey(String name) {
        return setUnlocalizedName(name);
    }

    public String getTranslationKey(ItemStack stack) {
        if (org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.overrides(getClass(), "getUnlocalizedName", ItemStack.class)) return getUnlocalizedName(stack);
        return defaultKey(stack);
    }

    public Item setNoRepair() {
        this.canRepair = false;
        return this;
    }

    private boolean canRepair = true;
    private final java.util.Map<String, Integer> toolClasses = new java.util.HashMap<>();

    public boolean isRepairable() {
        return canRepair && isDamageable();
    }

    public void setHarvestLevel(String toolClass, int level) {
        if (level < 0) toolClasses.remove(toolClass);
        else toolClasses.put(toolClass, level);
    }

    public int getHarvestLevel(ItemStack stack, String toolClass, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player,
            legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState blockState) {
        Integer level = toolClasses.get(toolClass);
        return level == null ? -1 : level;
    }

    public java.util.Set<String> getToolClasses(ItemStack stack) {
        return toolClasses.keySet();
    }

    public int getMetadata(int damage) {
        return 0;
    }

    public int getMetadata(ItemStack stack) {
        // Forge: the stack's metadata. Items that do not map damage themselves (getMetadata(int) is 0) answer the damage value, which is
        // what CoFH's ItemHelper.getItemDamage reads through Items.DIAMOND to tell one subtype of a stack from another
        // the stored value, not getItemDamage(): that asks Item.getDamage, which an item may define through getMetadata(stack) (Chisels & Bits'
        // ItemChisel.getDamage = max(getMetadata(stack), nbt damage)), a StackOverflowError that crashed the server on the first tick
        // and not what getMetadata(int) makes of it: that is the metadata of the block it places (leaves add 4, an anvil shifts, a piston says 7)
        return stack.mcc$rawDamage();
    }

    public EnumRarity getRarity(ItemStack stack) {
        if (mcc$vanilla != null) {
            var v = mcc$vanilla.constant(stack == null ? 0 : stack.mcc$rawDamage(), "rarity", EnumRarity.class);
            if (v != null && v != EnumRarity.COMMON) return v;
        }
        return stack != null && stack.isItemEnchanted() ? EnumRarity.RARE : EnumRarity.COMMON;
    }

    public int getItemEnchantability() {
        if (mcc$vanilla != null) {
            var v = mcc$vanilla.integer(0, "ench");
            if (v != null) return v;
        }
        return 0;
    }

    /** Forge: whether the item may edit blocks in adventure mode (false: only items that say so). */
    public boolean canItemEditBlocks() {
        return false;
    }

    /** Forge: the name shown over the hotbar when the held item changes. */
    public String getHighlightTip(ItemStack item, String displayName) {
        return displayName;
    }

    /** Forge: what a mod's item animation reads: every model property of the item, asked for this stack and holder. */
    public com.google.common.collect.ImmutableMap<String, legacyconnector.v1_12_2.net.minecraftforge.common.animation.ITimeValue> getAnimationParameters(ItemStack stack,
            legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity) {
        var out = com.google.common.collect.ImmutableMap.<String, legacyconnector.v1_12_2.net.minecraftforge.common.animation.ITimeValue>builder();
        mcc$properties().forEach((name, getter) -> out.put(name.toString(), time -> getter.apply(stack, world, entity)));
        return out.build();
    }

    /** Forge: draws an overlay when the item is worn on the head, in first person. */
    public void renderHelmetOverlay(ItemStack stack, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player,
            legacyconnector.v1_12_2.net.minecraft.client.gui.ScaledResolution resolution, float partialTicks) {
    }

    public boolean isEnchantable(ItemStack stack) {
        Boolean vanilla = mcc$vanilla == null || stack == null || stack.getCount() > 1 ? null : mcc$vanilla.bool(stack.mcc$rawDamage() & 15, "enchantable");
        if (vanilla != null) return vanilla;
        return getItemStackLimit(stack) == 1 && isDamageable();
    }

    // ------------------------------------------------------------------ use and gameplay hooks (1.12.2 defaults; mods override)

    /** The random items roll (drops, sounds). */
    protected static final java.util.Random itemRand = new java.util.Random();
    protected static final java.util.UUID ATTACK_DAMAGE_MODIFIER = java.util.UUID.fromString("CB3F55D3-645C-4F38-A497-9C13A33DB5CF");
    protected static final java.util.UUID ATTACK_SPEED_MODIFIER = java.util.UUID.fromString("FA233E1C-4180-4865-B01B-BCCE9785ACA3");

    /** The stack a legacy player holds in a hand, as a live view. */
    protected static ItemStack mcc$held(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        if (player == null || !(player.mcc$entity instanceof net.minecraft.world.entity.LivingEntity l)) return ItemStack.EMPTY;
        ItemStack held = player.getHeldItem(hand);
        return held == null ? ItemStack.EMPTY : org.kylebeep.legacyconnector.v1_12_2.entity.LiveStacks1122.live(l, held);
    }

    public legacyconnector.v1_12_2.net.minecraft.util.ActionResult<ItemStack> onItemRightClick(legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        return new legacyconnector.v1_12_2.net.minecraft.util.ActionResult<>(legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.PASS, mcc$held(player, hand));
    }

    public legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult onItemUse(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand,
            legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing, float hitX, float hitY, float hitZ) {
        // one of the game's own items that has no class of its own here (a dye): it does what the modern item does
        if (mcc$vanillaModern != null && world != null && world.mcc$liveLevel() != null) {
            ItemStack held = mcc$held(player, hand);
            var modern = held.getItem() == this ? org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.modernVariant(this, held.getMetadata()) : mcc$vanillaModern;
            return mcc$useOnModern(modern, player, world, pos, hand, facing, hitX, hitY, hitZ);
        }
        return legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.PASS;
    }

    /** Forge: called before the block is activated. */
    public legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult onItemUseFirst(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing side,
            float hitX, float hitY, float hitZ, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        return legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.PASS;
    }

    public ItemStack onItemUseFinish(ItemStack stack, legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity) {
        return stack;
    }

    public void onPlayerStoppedUsing(ItemStack stack, legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity, int timeLeft) {
    }

    /** Forge: each tick while the item is being used. */
    public void onUsingTick(ItemStack stack, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity, int count) {
    }

    public int getMaxItemUseDuration(ItemStack stack) {
        Integer vanilla = mcc$vanilla == null || stack == null ? null : mcc$vanilla.integer(stack.mcc$rawDamage() & 15, "useTicks");
        return vanilla != null ? vanilla : 0;
    }

    public EnumAction getItemUseAction(ItemStack stack) {
        EnumAction vanilla = mcc$vanilla == null || stack == null ? null : mcc$vanilla.constant(stack.mcc$rawDamage() & 15, "use", EnumAction.class);
        return vanilla != null ? vanilla : EnumAction.NONE;
    }

    /** Each tick while the stack is in an entity's inventory. */
    public void onUpdate(ItemStack stack, legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.entity.Entity entity, int itemSlot, boolean isSelected) {
    }

    public void onCreated(ItemStack stack, legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
    }

    public boolean hitEntity(ItemStack stack, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase target, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase attacker) {
        return false;
    }

    public boolean onBlockDestroyed(ItemStack stack, legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
            legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity) {
        return false;
    }

    public boolean itemInteractionForEntity(ItemStack stack, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase target, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        return false;
    }

    /** Forge: true cancels the block break. */
    public boolean onBlockStartBreak(ItemStack stack, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        return false;
    }

    /** Forge: true cancels the attack. */
    public boolean onLeftClickEntity(ItemStack stack, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.entity.Entity entity) {
        return false;
    }

    public boolean onEntitySwing(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity, ItemStack stack) {
        return false;
    }

    public boolean onDroppedByPlayer(ItemStack stack, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        return true;
    }

    public float getDestroySpeed(ItemStack stack, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
        return 1.0F;
    }

    public boolean canHarvestBlock(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
        return false;
    }

    /** Forge's stack-aware form. */
    public boolean canHarvestBlock(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, ItemStack stack) {
        return canHarvestBlock(state);
    }

    /** The attribute modifiers the item gives in a slot (swords and tools add damage and speed). */
    @SuppressWarnings("deprecation")
    public com.google.common.collect.Multimap<String, legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier> getItemAttributeModifiers(legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot slot) {
        return com.google.common.collect.HashMultimap.create();
    }

    public com.google.common.collect.Multimap<String, legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier> getAttributeModifiers(legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot slot,
            ItemStack stack) {
        return getItemAttributeModifiers(slot);
    }

    public boolean getIsRepairable(ItemStack toRepair, ItemStack repair) {
        return false;
    }

    public boolean isShield(ItemStack stack, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity) {
        var name = stack.getItem().getRegistryName();
        return name != null && "minecraft:shield".equals(name.toString());
    }

    public boolean canDisableShield(ItemStack stack, ItemStack shield, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase attacker) {
        return this instanceof ItemAxe;
    }

    public boolean isBookEnchantable(ItemStack stack, ItemStack book) {
        return true;
    }

    /** Forge: whether the enchanting table may put the enchantment on this item; by default when the enchantment's type takes the item. */
    public boolean canApplyAtEnchantingTable(ItemStack stack, legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment enchantment) {
        return enchantment.type != null && enchantment.type.canEnchantItem(stack.getItem());
    }

    /** Forge: the damage of a stack (its metadata unless the item stores it elsewhere). */
    public int getDamage(ItemStack stack) {
        return stack.mcc$rawDamage();
    }

    public void setDamage(ItemStack stack, int damage) {
        stack.mcc$setRawDamage(Math.max(0, damage));
    }

    public boolean isDamaged(ItemStack stack) {
        return getDamage(stack) > 0;
    }

    public boolean showDurabilityBar(ItemStack stack) {
        return stack.isItemDamaged();
    }

    public double getDurabilityForDisplay(ItemStack stack) {
        int max = stack.getMaxDamage();
        return max <= 0 ? 0.0D : (double) stack.getItemDamage() / (double) max;
    }

    public int getRGBDurabilityForDisplay(ItemStack stack) {
        return java.awt.Color.HSBtoRGB(Math.max(0.0F, (float) (1.0D - getDurabilityForDisplay(stack))) / 3.0F, 1.0F, 1.0F);
    }

    public String getUnlocalizedNameInefficiently(ItemStack stack) {
        String name = getUnlocalizedName(stack);
        return name == null ? "" : name;
    }

    /** Forge: the tag sent to clients. */
    public legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound getNBTShareTag(ItemStack stack) {
        return stack.getTagCompound();
    }

    public boolean getShareTag() {
        return true;
    }

    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !ItemStack.areItemStacksEqual(oldStack, newStack);
    }

    public boolean shouldCauseBlockBreakReset(ItemStack oldStack, ItemStack newStack) {
        return !(newStack.getItem() == oldStack.getItem() && ItemStack.areItemStackTagsEqual(newStack, oldStack)
                && (newStack.isItemStackDamageable() || newStack.mcc$rawDamage() == oldStack.mcc$rawDamage()));
    }

    /** Forge: burn time in a furnace, -1 for the vanilla rules. */
    public int getItemBurnTime(ItemStack stack) {
        return -1;
    }

    public int getEntityLifespan(ItemStack stack, legacyconnector.v1_12_2.net.minecraft.world.World world) {
        return 6000;
    }

    public boolean hasCustomEntity(ItemStack stack) {
        return false;
    }

    public float getXpRepairRatio(ItemStack stack) {
        return 2.0F;
    }

    public float getSmeltingExperience(ItemStack stack) {
        return -1.0F;
    }

    /** Emeralds, diamonds, gold and iron ingots pay for a beacon's effect. */
    public boolean isBeaconPayment(ItemStack stack) {
        return this == legacyconnector.v1_12_2.net.minecraft.init.Items.EMERALD || this == legacyconnector.v1_12_2.net.minecraft.init.Items.DIAMOND
                || this == legacyconnector.v1_12_2.net.minecraft.init.Items.GOLD_INGOT || this == legacyconnector.v1_12_2.net.minecraft.init.Items.IRON_INGOT;
    }

    public boolean canContinueUsing(ItemStack oldStack, ItemStack newStack) {
        return oldStack.equals(newStack); // the same stack object: a view stays the same for one stack of the game
    }

    public String getCreatorModId(ItemStack stack) {
        var name = getRegistryName();
        return name == null ? "minecraft" : name.getNamespace();
    }

    public boolean isValidArmor(ItemStack stack, legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot armorType, legacyconnector.v1_12_2.net.minecraft.entity.Entity entity) {
        return legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving.getSlotForItemStack(stack) == armorType;
    }

    public legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot getEquipmentSlot(ItemStack stack) {
        return null;
    }

    public boolean isPotionIngredient(ItemStack stack) {
        return getPotionEffect(stack) != null;
    }

    // ------------------------------------------------------------------ more Forge item hooks (defaults)

    public ItemStack getDefaultInstance() {
        return new ItemStack(this);
    }

    public int getItemEnchantability(ItemStack stack) {
        return getItemEnchantability();
    }

    public void readNBTShareTag(ItemStack stack, legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound nbt) {
        stack.setTagCompound(nbt);
    }

    /** Forge: every tick while worn as armour. */
    public void onArmorTick(legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, ItemStack itemStack) {
    }

    /** Forge: the entity a dropped stack becomes when {@link #hasCustomEntity} says so (none by default). */
    public legacyconnector.v1_12_2.net.minecraft.entity.Entity createEntity(legacyconnector.v1_12_2.net.minecraft.world.World world,
            legacyconnector.v1_12_2.net.minecraft.entity.Entity location, ItemStack itemstack) {
        return null;
    }

    public String getArmorTexture(ItemStack stack, legacyconnector.v1_12_2.net.minecraft.entity.Entity entity,
            legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot slot, String type) {
        return null;
    }

    public boolean shouldRotateAroundWhenRendering() {
        return false;
    }

    /**
     * The block the player looks at within reach (still fluids too when asked: buckets), or null when the ray hits nothing. Without fluids a block that has no
     * collision box (grass, a flower) is passed. The reach is Forge's: 5 in every game mode unless a mod changed it.
     */
    protected legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult rayTrace(legacyconnector.v1_12_2.net.minecraft.world.World worldIn,
            legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer playerIn, boolean useLiquids) {
        var player = playerIn == null ? null : playerIn.mcc$player();
        var level = worldIn == null ? null : worldIn.mcc$liveLevel(); // a chunk being generated has no level to look into
        if (player == null || level == null) return null;
        var eye = player.getEyePosition();
        var end = eye.add(player.getViewVector(1.0F).scale(org.kylebeep.legacyconnector.core.host.BlockReach.of(player)));
        Object[] hooked = org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122b.legacyItemRayTrace(worldIn, legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d.mcc$of(eye),
                legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d.mcc$of(end), useLiquids); // coremod hook site (no-op unless listed)
        if (hooked != null) return hooked[0] instanceof legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult r ? r : null;
        return worldIn.rayTraceBlocks(legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d.mcc$of(eye), legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d.mcc$of(end),
                useLiquids, !useLiquids, false);
    }

    /** Tooltip lines under the name (client; a server never asks). */
    public void addInformation(ItemStack stack, legacyconnector.v1_12_2.net.minecraft.world.World worldIn, java.util.List<String> tooltip,
            legacyconnector.v1_12_2.net.minecraft.client.util.ITooltipFlag flagIn) {
    }

    // ------------------------------------------------------------------ client hooks and more Forge item hooks

    private legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntityItemStackRenderer teisr;

    /** Forge: the renderer of items whose model is "builtin/entity" (chests, shields, mod items drawn in code). */
    public void setTileEntityItemStackRenderer(legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntityItemStackRenderer renderer) {
        this.teisr = renderer;
    }

    public legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntityItemStackRenderer getTileEntityItemStackRenderer() {
        var r = teisr;
        return r != null ? r : legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntityItemStackRenderer.instance;
    }

    /** Forge: the font the tooltip of a stack is drawn with; null is the game's font. */
    public legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer getFontRenderer(ItemStack stack) {
        return null;
    }

    /** Forge: the rarity (name colour) of a stack, vanilla's or a mod's own. */
    public legacyconnector.v1_12_2.net.minecraftforge.common.IRarity getForgeRarity(ItemStack stack) {
        return getRarity(stack);
    }

    /** Forge: the model an armor item is drawn with on an entity; null draws the default armor model. */
    public legacyconnector.v1_12_2.net.minecraft.client.model.ModelBiped getArmorModel(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entityLiving,
            ItemStack itemStack, legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot armorSlot,
            legacyconnector.v1_12_2.net.minecraft.client.model.ModelBiped _default) {
        return null;
    }

    /** Forge: each tick of the item entity of a dropped stack; true skips the entity's own update. */
    public boolean onEntityItemUpdate(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem entityItem) {
        return false;
    }

    /** Forge: whether a sneaking player still activates the block clicked with this item (wrenches and the like). */
    public boolean doesSneakBypassUse(ItemStack stack, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
            legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        return false;
    }

    /** Forge: whether a creative player breaks blocks with this item (swords do not). */
    public boolean canDestroyBlockInCreative(legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
            ItemStack stack, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        return !(this instanceof ItemSword);
    }

    /** Called when a stack's tag arrives from an old save; true when the item changed it. */
    public boolean updateItemStackNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound nbt) {
        return false;
    }

    /** Whether the item is a map (sent its map data while held). */
    public boolean isMap() {
        return false;
    }

    /** Right-click in the air with the modern vanilla item's behaviour (buckets, bottles, maps...): its result stack for the hand. */
    protected static legacyconnector.v1_12_2.net.minecraft.util.ActionResult<ItemStack> mcc$useModern(net.minecraft.world.item.Item vanilla,
            legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player,
            legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        ItemStack held = mcc$held(player, hand);
        var p = player == null ? null : player.mcc$player();
        var level = world == null ? null : world.mcc$liveLevel();
        if (p == null || level == null) return new legacyconnector.v1_12_2.net.minecraft.util.ActionResult<>(legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.PASS, held);
        var r = vanilla.use(level, p, hand == legacyconnector.v1_12_2.net.minecraft.util.EnumHand.OFF_HAND ? net.minecraft.world.InteractionHand.OFF_HAND
                : net.minecraft.world.InteractionHand.MAIN_HAND);
        var type = r.getResult().consumesAction() ? legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.SUCCESS
                : r.getResult() == net.minecraft.world.InteractionResult.FAIL ? legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.FAIL
                : legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.PASS;
        var out = r.getObject();
        var inHand = p.getItemInHand(hand == legacyconnector.v1_12_2.net.minecraft.util.EnumHand.OFF_HAND ? net.minecraft.world.InteractionHand.OFF_HAND
                : net.minecraft.world.InteractionHand.MAIN_HAND);
        ItemStack result = out == inHand ? org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(out)
                : org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(out);
        return new legacyconnector.v1_12_2.net.minecraft.util.ActionResult<>(type, result);
    }

    /** Use on a block with the modern vanilla item's behaviour (placing armor stands, snow, filling bottles...). */
    protected static legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult mcc$useOnModern(net.minecraft.world.item.Item vanilla,
            legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.world.World world,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand,
            legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing, float hitX, float hitY, float hitZ) {
        var p = player == null ? null : player.mcc$player();
        var level = world == null ? null : world.mcc$liveLevel();
        if (p == null || level == null || pos == null) return legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.PASS;
        var mp = pos.mcc$modern();
        var dir = facing == null ? net.minecraft.core.Direction.UP : facing.mcc$modern();
        var hit = new net.minecraft.world.phys.BlockHitResult(new net.minecraft.world.phys.Vec3(mp.getX() + hitX, mp.getY() + hitY, mp.getZ() + hitZ), dir, mp, false);
        var mh = hand == legacyconnector.v1_12_2.net.minecraft.util.EnumHand.OFF_HAND ? net.minecraft.world.InteractionHand.OFF_HAND : net.minecraft.world.InteractionHand.MAIN_HAND;
        var r = vanilla.useOn(new net.minecraft.world.item.context.UseOnContext(level, p, mh, p.getItemInHand(mh), hit));
        if (r.consumesAction()) return legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.SUCCESS;
        return r == net.minecraft.world.InteractionResult.FAIL ? legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.FAIL
                : legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.PASS;
    }
}
