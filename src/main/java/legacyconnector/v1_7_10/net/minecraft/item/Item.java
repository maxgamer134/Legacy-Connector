package legacyconnector.v1_7_10.net.minecraft.item;

import java.util.List;
import java.util.Random;
import java.util.UUID;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister;
import legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import legacyconnector.v1_7_10.net.minecraft.util.RegistryNamespaced;
import legacyconnector.v1_7_10.net.minecraft.util.StatCollector;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge;

/**
 * The 1.7.10 Item API. Like blocks, a legacy item is logic only: {@link ItemBridge} registers one modern item per
 * known subtype (flattening metadata the way vanilla did in 1.13) and forwards use/tooltip/tick callbacks here.
 */
public class Item {
    public static final RegistryNamespaced itemRegistry = ItemBridge.legacyRegistry();

    /** Forge: stable handle to this item. */
    public final legacyconnector.v1_7_10.cpw.mods.fml.common.registry.RegistryDelegate<Item> delegate =
            new legacyconnector.v1_7_10.cpw.mods.fml.common.registry.RegistryDelegate.Delegate<>(this, Item.class, itemRegistry);
    protected static final UUID itemModifierUUID = UUID.fromString("CB3F55D3-645C-4F38-A497-9C13A33DB5CF");
    protected static Random itemRand = new Random();

    protected int maxStackSize = 64;
    private int maxDamage;
    protected boolean bFull3D;
    protected boolean hasSubtypes;
    private Item containerItem;
    private String potionEffect;
    private String unlocalizedName;
    protected IIcon itemIcon;
    /** Minecraft 1.4.7: the item's tile in its sprite sheet ({@code Item.iconIndex}); -1 for items that register icons (see SpriteSheets147). */
    public int iconIndex = -1;
    private String mcc$textureFile;
    protected String iconString;
    private CreativeTabs tabToDisplayOn;
    protected boolean canRepair = true;

    /** Modern items registered for this legacy item, by metadata; filled by {@link ItemBridge}. */
    public final java.util.Map<Integer, net.minecraft.world.item.Item> mcc$variants = new java.util.TreeMap<>();

    /** Non-null for wrappers of vanilla (or modern-only) items. */
    public org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo mcc$vanilla;
    /** LC: the legacy id registered for this object, plus one (0: none yet); kept in step with the bridge's id table (lock-free idOf). */
    public volatile int mcc$registeredIdPlusOne;
    /** An ItemBlock registered as its block's item: it has the block's number (ItemBridge.idOf). */
    public volatile boolean mcc$ofItsBlock;
    /** LC: a modern-only id, packed with the {@code IdCache} generation it was computed in (0: none). */
    public volatile long mcc$modernIdCache;

    public Item() {
        this.mcc$vanilla = null;
    }

    /** Wrapper constructor for vanilla items. */
    public Item(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        this.mcc$vanilla = info;
        this.unlocalizedName = org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaNames.unlocalized(false, info.legacyName());
        this.iconString = info.legacyName();
        ItemBridge.initVanilla(this, info);
        // what 1.7.10's own registration gave this item (stack sizes, durability and subtypes stay the modern item's: its stacks live in modern inventories)
        this.mcc$row = org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaObjects1710.item(info.legacyName());
        if (mcc$row != null) {
            if (org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaObjects1710.constant(CreativeTabs.class, mcc$row.tab()) instanceof CreativeTabs tab) this.tabToDisplayOn = tab;
            this.bFull3D = mcc$row.full3D();
        }
    }

    /** 1.7.10's values for a vanilla item (VanillaObjects1710), or null. */
    private org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaObjects1710.ItemRow mcc$row;

    /** Lets the bridge copy modern properties into a vanilla wrapper. */
    public void mcc$setVanillaProperties(int stackSize, int maxDamage, boolean subtypes) {
        this.maxStackSize = stackSize;
        this.maxDamage = maxDamage;
        this.hasSubtypes = subtypes;
    }

    // ------------------------------------------------------------------ static lookups

    /** The block face the player is looking at (as far as {@link #mcc$reach}), or null. */
    protected legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition getMovingObjectPositionFromPlayer(
            legacyconnector.v1_7_10.net.minecraft.world.World world, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, boolean liquids) {
        var hooked = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.itemRayTrace(world, player, liquids);
        if (hooked != null) return hooked;
        double reach = mcc$reach(player);
        var eye = player.mcc$player().getEyePosition(1.0F);
        var look = player.mcc$player().getViewVector(1.0F);
        return world.rayTraceBlocks(
                legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(eye.x, eye.y, eye.z),
                legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(eye.x + look.x * reach, eye.y + look.y * reach, eye.z + look.z * reach),
                liquids, !liquids, false);
    }

    /** How far a held item looks: 5.0, on the server what the player's manager says (Forge's {@code blockReachDistance}, which mods set). */
    public static double mcc$reach(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        return player instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP server
                ? legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP.mcc$get$theItemInWorldManager(server).getBlockReachDistance() : 5.0D;
    }

    public static int getIdFromItem(Item item) {
        return ItemBridge.idOf(item);
    }

    public static Item getItemById(int id) {
        return ItemBridge.byId(id);
    }

    /**
     * The game's blocks {@code Item.registerItems} gave no item to: null here, also where an item of the same name places the block (a bed, a cake)
     * or the modern game answers with another block's item (a lit lamp).
     */
    private static final java.util.Set<String> mcc$WITHOUT_ITEM = java.util.Set.of("minecraft:brewing_stand", "minecraft:bed", "minecraft:nether_wart",
            "minecraft:cauldron", "minecraft:flower_pot", "minecraft:wheat", "minecraft:reeds", "minecraft:cake", "minecraft:skull", "minecraft:piston_head",
            "minecraft:piston_extension", "minecraft:lit_redstone_ore", "minecraft:powered_repeater", "minecraft:pumpkin_stem", "minecraft:standing_sign",
            "minecraft:powered_comparator", "minecraft:tripwire", "minecraft:lit_redstone_lamp", "minecraft:melon_stem", "minecraft:unlit_redstone_torch",
            "minecraft:unpowered_comparator", "minecraft:redstone_wire", "minecraft:wall_sign", "minecraft:unpowered_repeater", "minecraft:iron_door",
            "minecraft:wooden_door");

    public static Item getItemFromBlock(Block block) {
        Item item = mcc$ofBlock(block);
        // an item a mod registered for the game's block counts
        return item != null && item.mcc$vanilla != null && block.mcc$vanilla != null && mcc$WITHOUT_ITEM.contains(block.mcc$vanilla.legacyName()) ? null : item;
    }

    /** The item standing for a block in a stack: older versions had one for every block, so {@code new ItemStack(block)} keeps it. */
    public static Item mcc$ofBlock(Block block) {
        Item item = ItemBridge.fromBlock(block);
        // an id-based version's block that has no item (a mod never registered it, or registered it as a block only) still had an ItemBlock in 1.6.4
        if (item == null && block != null && block.mcc$vanilla == null
                && org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.registerImplicitNow(block)) item = ItemBridge.fromBlock(block);
        return item;
    }

    public static void registerItems() {
    }

    // ------------------------------------------------------------------ builder-style setters

    /** Set after registration (a constructor that registers the item first): the modern item's durability and stack size follow. */
    private void mcc$defaultsChanged() {
        if (mcc$variants != null && !mcc$variants.isEmpty()) org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.followDurability(this);
    }

    public Item setMaxStackSize(int size) {
        this.maxStackSize = size;
        mcc$defaultsChanged();
        if (mcc$vanilla != null && "minecraft:potion".equals(mcc$vanilla.legacyName())) {
            // 1.7.10 ItemPotion uses damage bit 0x4000 for splash. Both forms shared this limit.
            org.kylebeep.legacyconnector.core.inventory.BigStacks.followPair(
                    net.minecraft.world.item.Items.POTION, net.minecraft.world.item.Items.SPLASH_POTION, size);
        } else if (mcc$vanilla != null) {
            org.kylebeep.legacyconnector.core.inventory.BigStacks.follow(
                    meta -> org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.toModern(this, 1, meta).getItem(), hasSubtypes, size);
        }
        return this;
    }

    public Item setHasSubtypes(boolean subtypes) {
        this.hasSubtypes = subtypes;
        mcc$defaultsChanged();
        return this;
    }

    public Item setMaxDamage(int damage) {
        this.maxDamage = damage;
        mcc$defaultsChanged();
        return this;
    }

    /**
     * What {@code ask} answers while an unnamed item goes by {@code name}; null when it has a name. Mods register the item inside their
     * {@code setUnlocalizedName}, before the name is stored.
     */
    public final <T> T mcc$unnamedAs(String name, java.util.function.Supplier<T> ask) {
        if (this.unlocalizedName != null) return null;
        this.unlocalizedName = name;
        try {
            return ask.get();
        } finally {
            this.unlocalizedName = null;
        }
    }

    public Item setUnlocalizedName(String name) {
        this.unlocalizedName = name;
        return this;
    }

    public Item setTextureName(String name) {
        this.iconString = name;
        return this;
    }

    public Item setCreativeTab(CreativeTabs tab) {
        this.tabToDisplayOn = tab;
        return this;
    }

    public Item setFull3D() {
        this.bFull3D = true;
        return this;
    }

    public Item setContainerItem(Item item) {
        this.containerItem = item;
        return this;
    }

    public Item setPotionEffect(String effect) {
        this.potionEffect = effect;
        return this;
    }

    public Item setNoRepair() {
        this.canRepair = false;
        return this;
    }

    // ------------------------------------------------------------------ getters

    public int getItemStackLimit() {
        return maxStackSize;
    }

    public int getItemStackLimit(ItemStack stack) {
        return getItemStackLimit();
    }

    /**
     * A vanilla item wrapper, of whichever 1.7.10 class, as opposed to a mod's item or a mod's subclass of a vanilla class: queries its class
     * does not answer itself come from the modern item (1.7.10's own classes answered them).
     */
    protected final boolean mcc$vanillaShell() {
        return mcc$vanilla != null && getClass().getName().startsWith("legacyconnector.v1_7_10.net.minecraft.");
    }

    /**
     * The modern stack a vanilla wrapper answers about. Legacy code asks another item about its own stack ({@code base.addInformation(stack, ...)},
     * {@code base.getItemStackDisplayName(stack)}: Caveworld's lumbering axe lists the tooltip of the tool it stands for), and the stack's own modern item is a
     * mod item whose callbacks lead back to the legacy code that is asking: an endless recursion (#485). For a foreign stack the wrapper's own modern item
     * answers, with default components.
     */
    protected final net.minecraft.world.item.ItemStack mcc$shellModern(ItemStack stack) {
        net.minecraft.world.item.ItemStack modern = stack.mcc$modern();
        if (stack.getItem() == this) return modern;
        net.minecraft.world.item.ItemStack own = ItemBridge.toModern(this, Math.max(1, ItemStack.mcc$get$stackSize(stack)), stack.getItemDamage());
        return own.isEmpty() || own.getItem() == modern.getItem() ? modern : own;
    }

    private net.minecraft.world.item.ItemStack getDefaultModernStack() {
        return ItemBridge.toModern(this, 1, 0);
    }

    /** The subtypes of a vanilla item with subtypes (coal, dye, fish, golden apple, skull): each metadata the modern game has an item for. */
    private boolean mcc$vanillaSubItems(List list) {
        var seen = new java.util.HashSet<net.minecraft.world.item.Item>();
        int before = list.size();
        for (int meta = 0; meta < 16; meta++) {
            var modern = ItemBridge.toModern(this, 1, meta);
            if (modern.isEmpty() || !seen.add(modern.getItem())) continue;
            list.add(new ItemStack(this, 1, meta));
        }
        return list.size() > before;
    }

    private static final String[] MCC_DYE_NAMES = {"black", "red", "green", "brown", "blue", "purple", "cyan", "silver", "gray", "pink",
            "lime", "yellow", "lightBlue", "magenta", "orange", "white"};
    private static final String[] MCC_FISH_NAMES = {"cod", "salmon", "clownfish", "pufferfish"};

    /** 1.7.10's unlocalized names of vanilla subtypes (mods look up and compare them). */
    private String mcc$vanillaSubName(int meta) {
        String name = mcc$vanilla.legacyName();
        if (name.startsWith("minecraft:")) name = name.substring("minecraft:".length());
        switch (name) {
            case "coal": return meta == 1 ? "item.charcoal" : "item.coal";
            case "dye": return "item.dyePowder." + MCC_DYE_NAMES[Math.floorMod(meta, 16)];
            case "fish", "cooked_fished": {
                int kind = meta >= 0 && meta < 4 ? meta : 0; // only the first two can be cooked
                return "item.fish." + MCC_FISH_NAMES[kind] + (name.equals("fish") || kind > 1 ? ".raw" : ".cooked");
            }
            default: return null;
        }
    }

    public boolean getHasSubtypes() {
        return hasSubtypes;
    }

    public int getMaxDamage() {
        return maxDamage;
    }

    public int getMaxDamage(ItemStack stack) {
        return getMaxDamage();
    }

    /** Set by the layer: the item declares subtypes but its damage counts wear-like (ItemBridge.wornByDamage). */
    public boolean mcc$damageCounter;

    public boolean isDamageable() {
        return maxDamage > 0 && !hasSubtypes;
    }

    /**
     * Forge: whether the damage bar shows. As Forge 1.7.10 ({@code stack.isItemDamaged()}): the stack has a maximum and the item says it is damaged; the
     * maximum is the stack's, so items without a fixed one (charge in the tag, answered by getMaxDamage(stack) and isDamaged) get their bar too.
     */
    public boolean showDurabilityBar(ItemStack stack) {
        return getMaxDamage(stack) > 0 && isDamaged(stack);
    }

    /**
     * Forge: 0 (full) to 1 (broken) fraction for the bar. As Forge 1.7.10, the display damage over the stack's maximum: items that keep
     * their charge in the stack's tag (energy tools) answer getDisplayDamage and getMaxDamage(stack) from it and leave this to the default.
     */
    public double getDurabilityForDisplay(ItemStack stack) {
        int max = getMaxDamage(stack);
        return max <= 0 ? 0 : (double) getDisplayDamage(stack) / max;
    }

    public boolean isDamaged(ItemStack stack) {
        return stack.mcc$legacyDamage() > 0;
    }

    public int getDamage(ItemStack stack) {
        // 1.7.10: the stack's itemDamage, which is the metadata for items that are not damageable.
        return stack.mcc$legacyDamage();
    }

    public void setDamage(ItemStack stack, int damage) {
        // 1.7.10 (Forge): stack.itemDamage = damage, one field for wear and metadata. A stack whose modern item has durability keeps it as wear;
        // any other (an item with subtypes that counts something in its damage: a gun's spent ammunition) keeps it as its metadata, where
        // getItemDamage reads it back (as wear the modern stack had no room for it and it stayed 0)
        // (the stored-value path does both, and keeps the wildcard 32767 of a damageable stack)
        stack.mcc$setLegacyDamage(Math.max(0, damage));
    }

    // Forge 1.5.2's deprecated twins of the five methods above. There each new form called its old one, so a 1.5.2 mod overrides or calls these; its overrides
    // reach the new forms through forward/1.5.2/bridge-methods.tsv. 1.6.4 removed them: nothing here may call them.
    /** Forge 1.5.2: the stack's itemDamage field, whatever item this is called on. */
    @Deprecated
    public int getItemDamageFromStack(ItemStack stack) {
        return stack.mcc$legacyDamage();
    }

    /** Forge 1.5.2: the damage the bar shows; the itemDamage field by default. */
    @Deprecated
    public int getItemDamageFromStackForDisplay(ItemStack stack) {
        return stack.mcc$legacyDamage();
    }

    /** Forge 1.5.2: the item's own maximum by default. */
    @Deprecated
    public int getItemMaxDamageFromStack(ItemStack stack) {
        return getMaxDamage();
    }

    /** Forge 1.5.2: whether the itemDamage field is above 0 by default. */
    @Deprecated
    public boolean isItemStackDamaged(ItemStack stack) {
        return stack.mcc$legacyDamage() > 0;
    }

    /** Forge 1.5.2: stores the itemDamage field, never below 0. */
    @Deprecated
    public void setItemDamageForStack(ItemStack stack, int damage) {
        stack.mcc$setLegacyDamage(Math.max(0, damage));
    }

    public int getMetadata(int damage) {
        return 0;
    }

    public String getUnlocalizedName() {
        return "item." + unlocalizedName;
    }

    public String getUnlocalizedName(ItemStack stack) {
        if (mcc$vanillaShell() && stack != null) {
            String name = mcc$vanillaSubName(stack.getItemDamage());
            if (name != null) return name;
        }
        return "item." + unlocalizedName;
    }

    public String getUnlocalizedNameInefficiently(ItemStack stack) {
        String s = getUnlocalizedName(stack);
        return s == null ? "" : StatCollector.translateToLocal(s);
    }

    public String getItemStackDisplayName(ItemStack stack) {
        // vanilla wrappers have no legacy lang entries: their name is the modern item's (Thaumonomicon recipe tooltips)
        if (mcc$vanilla != null && stack != null) {
            net.minecraft.world.item.ItemStack modern = mcc$shellModern(stack);
            // 1.7.10 has an ItemBlock for water, lava and fire; the modern ones have no item and the empty stack's name is "Air"
            if (modern.isEmpty() && this instanceof ItemBlock ib && ib.mcc$block() != null) {
                net.minecraft.world.level.block.Block block = org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.toModern(ib.mcc$block(), 0).getBlock();
                if (block != net.minecraft.world.level.block.Blocks.AIR) return block.getName().getString();
            }
            return modern.getHoverName().getString();
        }
        String key = getUnlocalizedNameInefficiently(stack) + ".name";
        String translated = StatCollector.translateToLocal(key);
        if (translated.equals(key)) {
            // 1.7.10 translated the bare unlocalized name first, which only resolved for mods that put a lang prefix there. The
            // layer's converted lang files also hold modern aliases without the ".name" suffix (entity types), so a name like
            // "entity.mod.clownfish" would translate to "Clownfish" and then miss as "Clownfish.name": the plain key serves.
            String raw = getUnlocalizedName(stack);
            if (raw != null && !raw.isEmpty()) {
                String plain = StatCollector.translateToLocal(raw + ".name");
                if (!plain.equals(raw + ".name")) return plain.trim();
            }
        }
        return translated.trim();
    }

    protected String getIconString() {
        if (iconString != null) return iconString;
        String own = mcc$vanilla != null ? null : org.kylebeep.legacyconnector.v1_7_10.Assets1710.defaultIcon152(this, unlocalizedName, getSpriteNumber() == 0);
        return own != null ? own : "MISSING_ICON_ITEM_" + getIdFromItem(this) + "_" + unlocalizedName;
    }

    public CreativeTabs getCreativeTab() {
        return tabToDisplayOn;
    }

    public CreativeTabs[] getCreativeTabs() {
        return new CreativeTabs[] {getCreativeTab()};
    }

    /** Whether the mod's own class (not the shim) overrides {@code getCreativeTabs}. */
    public boolean mcc$overridesCreativeTabs() {
        return MCC_OVERRIDES_TABS.computeIfAbsent(getClass(), Item::mcc$scanOverridesCreativeTabs);
    }

    /** The answer per class: the lookup throws a NoSuchMethodException per class level and ran per item per tab (JEI's creative list froze the client for 30 s). */
    private static final java.util.Map<Class<?>, Boolean> MCC_OVERRIDES_TABS = new java.util.concurrent.ConcurrentHashMap<>();

    private static boolean mcc$scanOverridesCreativeTabs(Class<?> type) {
        for (Class<?> c = type; c != null && c != Object.class && !c.getName().startsWith("legacyconnector."); c = c.getSuperclass()) {
            if (org.kylebeep.legacyconnector.util.OwnMethods.declaresAny(c, m -> m.name().equals("getCreativeTabs") && m.count() == 0)) return true;
        }
        return false;
    }

    private boolean mcc$vanillaContainerResolved;

    public Item getContainerItem() {
        // vanilla wrappers carry no setContainerItem call: the water, lava and milk buckets leave a bucket (Traincraft's locomotives
        // swallowed the bucket they were filled from), which the game's own crafting remainder says
        if (containerItem == null && mcc$vanilla != null && !mcc$vanillaContainerResolved) {
            mcc$vanillaContainerResolved = true;
            containerItem = ItemBridge.vanillaContainerItem(mcc$vanilla);
        }
        return containerItem;
    }

    public boolean hasContainerItem() {
        return getContainerItem() != null;
    }

    public ItemStack getContainerItem(ItemStack stack) {
        return hasContainerItem(stack) ? new ItemStack(getContainerItem()) : null; // the stack's own answer: a mod may keep the item by its data
    }

    public boolean hasContainerItem(ItemStack stack) {
        return hasContainerItem();
    }

    public boolean doesContainerItemLeaveCraftingGrid(ItemStack stack) {
        return true;
    }

    public String getPotionEffect(ItemStack stack) {
        return potionEffect;
    }

    public boolean isPotionIngredient(ItemStack stack) {
        return getPotionEffect(stack) != null; // an item may answer by its stack alone
    }

    public boolean isFull3D() {
        return bFull3D;
    }

    public boolean shouldRotateAroundWhenRendering() {
        return false;
    }

    // ---- Forge hooks 1.7.10 mods override or call

    /** The font used for this stack's tooltip; null: the default one. */
    public legacyconnector.v1_7_10.net.minecraft.client.gui.FontRenderer getFontRenderer(ItemStack stack) {
        return null;
    }

    /** Forge: draws over the view of a player who wears the item on the head, in first person. */
    public void renderHelmetOverlay(ItemStack stack, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player,
            legacyconnector.v1_7_10.net.minecraft.client.gui.ScaledResolution resolution, float partialTicks, boolean hasScreen, int mouseX, int mouseY) {
    }

    public boolean isValidArmor(ItemStack stack, int armorType, legacyconnector.v1_7_10.net.minecraft.entity.Entity entity) {
        if (this instanceof ItemArmor armor) return armor.armorType == armorType;
        // vanilla's two blocks for the head
        return armorType == 0 && (this == legacyconnector.v1_7_10.net.minecraft.init.Items.skull
                || this == getItemFromBlock(legacyconnector.v1_7_10.net.minecraft.init.Blocks.pumpkin));
    }

    public String getArmorTexture(ItemStack stack, legacyconnector.v1_7_10.net.minecraft.entity.Entity entity, int slot, String type) {
        // 1.5 and 1.6 mods override the form with the texture layer instead (2 for leggings, else 1)
        return getArmorTexture(stack, entity, slot, slot == 2 ? 2 : 1);
    }

    /** Forge 1.5/1.6 shape of {@link #getArmorTexture(ItemStack, legacyconnector.v1_7_10.net.minecraft.entity.Entity, int, String)}. */
    public String getArmorTexture(ItemStack stack, legacyconnector.v1_7_10.net.minecraft.entity.Entity entity, int slot, int layer) {
        // up to 1.5.2 the item named its texture through an interface instead of overriding a method
        return legacyconnector.v1_6_4.net.minecraftforge.common.IArmorTextureProvider.mcc$textureOf(this, stack);
    }

    public legacyconnector.v1_7_10.net.minecraft.client.model.ModelBiped getArmorModel(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity,
            ItemStack stack, int slot) {
        return null;
    }

    public void onArmorTick(legacyconnector.v1_7_10.net.minecraft.world.World world, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player,
            ItemStack stack) {
        onArmorTickUpdate(world, player, stack);
    }

    /** Forge 1.4.7 to 1.6.4 name of {@link #onArmorTick} (1.7.10 renamed it): mods of those versions override this one (IC2's nightvision goggles). */
    public void onArmorTickUpdate(legacyconnector.v1_7_10.net.minecraft.world.World world, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player,
            ItemStack stack) {
    }

    public boolean onBlockStartBreak(ItemStack stack, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        return false;
    }

    public com.google.common.collect.Multimap getAttributeModifiers(ItemStack stack) {
        return getItemAttributeModifiers();
    }

    public com.google.common.collect.Multimap getItemAttributeModifiers() {
        return com.google.common.collect.HashMultimap.create();
    }

    public int getItemEnchantability(ItemStack stack) {
        return getItemEnchantability();
    }

    public boolean isBookEnchantable(ItemStack stack, ItemStack book) {
        return true;
    }

    public boolean hasCustomEntity(ItemStack stack) {
        return false;
    }

    public legacyconnector.v1_7_10.net.minecraft.entity.Entity createEntity(legacyconnector.v1_7_10.net.minecraft.world.World world,
            legacyconnector.v1_7_10.net.minecraft.entity.Entity location, ItemStack stack) {
        return null;
    }

    public float getSmeltingExperience(ItemStack stack) {
        return -1.0F;
    }

    public boolean onEntitySwing(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity, ItemStack stack) {
        return false;
    }

    public boolean doesSneakBypassUse(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z,
            legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        return false;
    }

    public int getDisplayDamage(ItemStack stack) {
        return stack.mcc$legacyDamage();
    }

    /** Forge 1.7.10: emeralds, diamonds, gold and iron ingots pay for a beacon's effect. */
    public boolean isBeaconPayment(ItemStack stack) {
        return this == legacyconnector.v1_7_10.net.minecraft.init.Items.emerald || this == legacyconnector.v1_7_10.net.minecraft.init.Items.diamond
                || this == legacyconnector.v1_7_10.net.minecraft.init.Items.gold_ingot || this == legacyconnector.v1_7_10.net.minecraft.init.Items.iron_ingot;
    }


    public int getItemEnchantability() {
        if (mcc$row != null && mcc$vanillaShell()) return mcc$row.enchantability();
        // an item that came after 1.7.10 (crossbow, trident, a modern mod's tool): its own value today, where it is no subclass that says one
        if (mcc$row == null && mcc$vanilla != null && mcc$vanilla.modern() instanceof net.minecraft.world.item.Item later) {
            return new net.minecraft.world.item.ItemStack(later).getEnchantmentValue();
        }
        // 1.7.10's ItemBook: the vanilla book wrapper is a plain Item
        return mcc$vanilla != null && "minecraft:book".equals(mcc$vanilla.legacyName()) ? 1 : 0;
    }

    public boolean isItemTool(ItemStack stack) {
        return getItemStackLimit(stack) == 1 && isDamageable();
    }

    public boolean isMap() {
        return false;
    }

    public boolean getShareTag() {
        return true;
    }

    public boolean canItemEditBlocks() {
        return true;
    }

    public boolean isRepairable() {
        return canRepair && isDamageable();
    }

    public boolean getIsRepairable(ItemStack toRepair, ItemStack material) {
        return false;
    }

    public EnumRarity getRarity(ItemStack stack) {
        if (mcc$row != null && mcc$vanillaShell() && stack != null) {
            int meta = stack.getItemDamage();
            String r = mcc$row.rarity()[meta >= 0 && meta < mcc$row.rarity().length ? meta : 0];
            // only an item without a rarity of its own shows an enchantment; the book shows what is written in it
            if (r.equals("common")) {
                if (mcc$vanilla.legacyName().endsWith("enchanted_book")) return stack.hasTagCompound() && stack.getTagCompound().getTagList("StoredEnchantments", 10).tagCount() > 0 ? EnumRarity.uncommon : EnumRarity.common;
                return stack.isItemEnchanted() ? EnumRarity.rare : EnumRarity.common;
            }
            for (EnumRarity e : EnumRarity.values()) if (e.name().equals(r)) return e;
        }
        if (mcc$vanillaShell() && stack != null) {
            switch (mcc$shellModern(stack).getRarity()) {
                case UNCOMMON: return EnumRarity.uncommon;
                case RARE: return EnumRarity.rare;
                case EPIC: return EnumRarity.epic;
                default: return EnumRarity.common;
            }
        }
        return stack.isItemEnchanted() ? EnumRarity.rare : EnumRarity.common;
    }

    public boolean hasEffect(ItemStack stack) {
        if (mcc$vanillaShell() && stack != null) return mcc$shellModern(stack).hasFoil(); // the golden apple, potions, written books...
        return stack.isItemEnchanted();
    }

    public boolean hasEffect(ItemStack stack, int pass) {
        return hasEffect(stack) && (pass == 0 || this != legacyconnector.v1_7_10.net.minecraft.init.Items.mcc$potion());
    }

    public EnumAction getItemUseAction(ItemStack stack) {
        if (mcc$vanillaShell() && stack != null) {
            // a vanilla item whose class does not answer itself (a potion...): the modern item's use animation
            switch (mcc$shellModern(stack).getUseAnimation()) {
                case EAT: return EnumAction.eat;
                case DRINK: return EnumAction.drink;
                case BLOCK: return EnumAction.block;
                case BOW: return EnumAction.bow;
                default: return EnumAction.none;
            }
        }
        return EnumAction.none;
    }

    public int getMaxItemUseDuration(ItemStack stack) {
        if (mcc$vanillaShell() && stack != null) {
            try {
                return mcc$shellModern(stack).getUseDuration(null);
            } catch (RuntimeException e) {
                return 0;
            }
        }
        return 0;
    }

    public float getStrVsBlock(ItemStack stack, Block block) {
        return 1.0F;
    }

    public float getDigSpeed(ItemStack stack, Block block, int meta) {
        return getStrVsBlock(stack, block);
    }

    public boolean canHarvestBlock(Block block, ItemStack stack) {
        return canItemHarvestBlock(block);
    }

    public boolean canItemHarvestBlock(Block block) {
        if (mcc$vanillaShell() && block != null) {
            // a vanilla tool (pickaxe, shovel...): whether the modern tool drops the block (obsidian needs diamond)
            try {
                return getDefaultModernStack().isCorrectToolForDrops(org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.toModern(block, 0));
            } catch (RuntimeException e) {
                return false;
            }
        }
        return false;
    }

    /** Forge: tool class -> harvest level, set with {@link #setHarvestLevel}. */
    private final java.util.Map<String, Integer> mcc$toolClasses = new java.util.HashMap<>();

    public void setHarvestLevel(String toolClass, int level) {
        if (level < 0) mcc$toolClasses.remove(toolClass);
        else mcc$toolClasses.put(toolClass, level);
        legacyconnector.v1_7_10.net.minecraftforge.common.ForgeHooks.mcc$toolClass(this, toolClass, level);
    }

    /** Before 1.7 an item had one tool class, the one set last: it replaces those set so far. */
    public void mcc$setToolClass(String toolClass, int level) {
        for (String set : java.util.List.copyOf(mcc$toolClasses.keySet())) setHarvestLevel(set, -1);
        setHarvestLevel(toolClass, level);
    }

    public int getHarvestLevel(ItemStack stack, String toolClass) {
        Integer level = mcc$toolClasses.get(toolClass);
        return level == null ? -1 : level;
    }

    public java.util.Set<String> getToolClasses(ItemStack stack) {
        return java.util.Collections.unmodifiableSet(mcc$toolClasses.keySet());
    }

    /** Melee damage this item adds (swords, tools); becomes the modern attack damage attribute. */
    public float mcc$attackDamage() {
        return 0.0F;
    }

    /**
     * 1.4.7/1.5.2 {@code getDamageVsEntity(target)}: the melee damage of the item against that entity (1 for a plain item). Mods override it on
     * their own items and change it at run time (a weapon whose mode sets its damage); the attack asks it per hit (see the item adapters).
     */
    public int getDamageVsEntity(legacyconnector.v1_7_10.net.minecraft.entity.Entity target) {
        return 1;
    }

    // ------------------------------------------------------------------ rendering (client)

    /** The icon {@code registerIcons} left in {@code itemIcon} (model generation falls back to it when the item's icon methods need a world). */
    public final IIcon mcc$registeredItemIcon() {
        return itemIcon;
    }

    public IIcon getIconFromDamage(int damage) {
        // an index-based (1.4.7) item has no icon of its own: registerIcons would only have filled in a placeholder for it
        if (iconIndex >= 0 && mcc$vanilla == null) return org.kylebeep.legacyconnector.v1_6_4.bridge.SpriteSheets147.mcc$icon(this, iconIndex);
        if (itemIcon == null) {
            if (mcc$vanilla != null) return mcc$vanillaItemIcon(damage, 0);
        }
        return itemIcon;
    }

    /** Minecraft 1.4.7: the item's tile in its sprite sheet. */
    public Item setIconIndex(int index) {
        this.iconIndex = index;
        return this;
    }

    /** Minecraft 1.4.7: the item's tile as (column, row) of its 16x16 sprite sheet (RedPower's tools). */
    public Item setIconCoord(int column, int row) {
        this.iconIndex = row * 16 + column;
        return this;
    }

    /** Forge 1.4.7's per-item sprite sheet ({@code ITextureProvider}); {@code /gui/items.png} unless set. */
    public Item setTextureFile(String file) {
        this.mcc$textureFile = file;
        return this;
    }

    public String getTextureFile() {
        return mcc$textureFile != null ? mcc$textureFile : "/gui/items.png";
    }

    public IIcon getIconFromDamageForRenderPass(int damage, int pass) {
        if (pass > 0 && itemIcon == null && mcc$vanilla != null) {
            IIcon icon = mcc$vanillaItemIcon(damage, pass);
            if (icon != null) return icon;
        }
        return getIconFromDamage(damage);
    }

    private static final legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap VANILLA_ICONS =
            new legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap(1, "textures/items");

    /**
     * A vanilla item's icon under its 1.7.10 name, read from the modern model of the item its damage maps to (mods draw
     * vanilla items' icons: {@code Items.dye.getIconFromDamage(4)} is lapis lazuli).
     */
    protected final IIcon mcc$vanillaItemIcon(int damage, int pass) {
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return null;
        // 1.7.10's head item is a flat picture (LegacySkullIcons); the modern model's only sprite is soul sand
        if (this instanceof ItemSkull) {
            String[] kinds = ItemSkull.field_94587_a;
            return VANILLA_ICONS.registerIcon("minecraft:skull_" + kinds[damage < 0 || damage >= kinds.length ? 0 : damage]);
        }
        var modern = new ItemStack(this, 1, damage).mcc$modern();
        String name = org.kylebeep.legacyconnector.v1_7_10.client.VanillaModelIcons.itemName(modern.getItem(), pass);
        if (name != null) return VANILLA_ICONS.mcc$vanillaIcon(name);
        // a modern item no 1.7.10 name stands for (another version's mod item a legacy renderer draws): its own model's sprite
        String sprite = org.kylebeep.legacyconnector.v1_7_10.client.VanillaModelIcons.itemSprite(modern.getItem(), pass);
        return sprite == null ? null : MODERN_ICONS.computeIfAbsent(sprite,
                legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureAtlasSprite::makeAtlasSprite);
    }

    private static final java.util.Map<String, IIcon> MODERN_ICONS = new java.util.concurrent.ConcurrentHashMap<>();

    public IIcon getIconIndex(ItemStack stack) {
        return getIconFromDamage(stack.getItemDamage());
    }

    public IIcon getIcon(ItemStack stack, int pass) {
        return getIconFromDamageForRenderPass(stack.getItemDamage(), pass);
    }

    public boolean requiresMultipleRenderPasses() {
        return false;
    }

    public int getRenderPasses(int metadata) {
        return requiresMultipleRenderPasses() ? 2 : 1;
    }

    public int getColorFromItemStack(ItemStack stack, int pass) {
        return 16777215;
    }

    /** 1.2.5 {@code getColorFromDamage(damage, pass)}, as a 1.2.5 mod's renderer calls it: the loader points the call here. */
    public final int mcc125$getColorFromDamage(int damage, int pass) {
        return getColorFromItemStack(new ItemStack(this, 1, damage), pass);
    }

    public int getSpriteNumber() {
        return 1;
    }

    public void registerIcons(IIconRegister register) {
        this.itemIcon = register.registerIcon(getIconString());
    }

    public void getSubItems(Item item, CreativeTabs tab, List list) {
        if (mcc$vanillaShell() && item == this && getHasSubtypes() && mcc$vanillaSubItems(list)) return;
        // Forge 3.x (1.2.5) and the 1.3-1.4 hook: an item lists its subtypes through addCreativeItems (RedPower's ItemParts: ruby, ingots, nikolite... on one id)
        java.util.ArrayList<ItemStack> items = new java.util.ArrayList<>();
        addCreativeItems(items);
        if (items.isEmpty()) items.add(new ItemStack(item, 1, 0));
        list.addAll(items);
    }

    /**
     * Forge 3.x / 1.4.7: the stacks the item shows in the creative inventory and NEI; the default {@code getSubItems} reads it, which lists the item itself when
     * this lists nothing. Minecraft 1.2.5's Forge listed the item here (not a potion or a spawn egg), and a mod of that
     * version whose block hands the question to its item, or whose item calls super, counts on it.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public void addCreativeItems(java.util.ArrayList itemList) {
        if (!org.kylebeep.legacyconnector.v1_6_4.bridge.Mc125Host.hasMods()
                || !org.kylebeep.legacyconnector.v1_6_4.bridge.Mc125Host.isModClass(MCC$CALLER.getCallerClass())) return; // the layer itself asks what a mod's class adds
        if (this != legacyconnector.v1_7_10.net.minecraft.init.Items.potionitem && this != legacyconnector.v1_7_10.net.minecraft.init.Items.spawn_egg) itemList.add(new ItemStack(this, 1));
    }

    private static final StackWalker MCC$CALLER = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);

    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        if (mcc$vanillaShell() && stack != null && list != null) {
            // potion effects, book authors, firework stars, map ids: the modern item's tooltip lines
            try {
                var lines = new java.util.ArrayList<net.minecraft.network.chat.Component>();
                var modern = mcc$shellModern(stack);
                modern.getItem().appendHoverText(modern, net.minecraft.world.item.Item.TooltipContext.EMPTY, lines,
                        advanced ? net.minecraft.world.item.TooltipFlag.ADVANCED : net.minecraft.world.item.TooltipFlag.NORMAL);
                for (var line : lines) list.add(line.getString());
            } catch (RuntimeException e) {
                // no tooltip
            }
            return;
        }
    }

    // ------------------------------------------------------------------ gameplay callbacks

    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side, float hitX, float hitY, float hitZ) {
        if (mcc$vanillaShell() && stack != null && world != null && player != null && player.mcc$entity instanceof net.minecraft.world.entity.player.Player p
                && world.mcc$liveLevel() != null) {
            // a vanilla item used on a block by legacy code (a deployer's fake player placing redstone, a door, seeds, an item frame; bone meal):
            // the modern item's own use, on the stack given
            var pos = new net.minecraft.core.BlockPos(x, y, z);
            var hit = new net.minecraft.world.phys.BlockHitResult(new net.minecraft.world.phys.Vec3(x + hitX, y + hitY, z + hitZ),
                    net.minecraft.core.Direction.from3DDataValue(side), pos, false);
            var modern = mcc$shellModern(stack);
            try {
                return modern.useOn(new net.minecraft.world.item.context.UseOnContext(world.mcc$liveLevel(), p, net.minecraft.world.InteractionHand.MAIN_HAND, modern, hit) {}).consumesAction();
            } catch (RuntimeException e) {
                return false;
            }
        }
        return false;
    }

    public boolean onItemUseFirst(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side, float hitX, float hitY, float hitZ) {
        return onItemUseFirst(stack, player, world, x, y, z, side);
    }

    /** Forge 3.x (Minecraft 1.2.5) {@code onItemUseFirst}: before the block is activated, without the hit position; 1.2.5 mods override this one. */
    public boolean onItemUseFirst(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side) {
        return false;
    }

    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (mcc$vanillaShell() && stack != null && world != null && player != null && player.mcc$entity instanceof net.minecraft.world.entity.player.Player p
                && world.mcc$liveLevel() != null) {
            // a vanilla item right-clicked by legacy code: the modern item's use, with the stack in the player's hand while it runs
            var modern = mcc$shellModern(stack);
            var held = p.getItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND);
            boolean swap = held != modern;
            if (swap) p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, modern);
            try {
                var out = modern.use(world.mcc$liveLevel(), p, net.minecraft.world.InteractionHand.MAIN_HAND).getObject();
                return out == modern || out.isEmpty() ? stack : ItemStack.mcc$wrap(out);
            } catch (RuntimeException e) {
                return stack;
            } finally {
                if (swap) p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, held);
            }
        }
        return stack;
    }

    public ItemStack onEaten(ItemStack stack, World world, EntityPlayer player) {
        if (mcc$vanillaShell() && stack != null && world != null && player != null && player.mcc$entity instanceof net.minecraft.world.entity.LivingEntity living
                && world.mcc$liveLevel() != null) {
            var modern = mcc$shellModern(stack);
            var out = modern.finishUsingItem(world.mcc$liveLevel(), living);
            return out == modern ? stack : out.isEmpty() ? stack : ItemStack.mcc$wrap(out);
        }
        return stack;
    }

    public void onPlayerStoppedUsing(ItemStack stack, World world, EntityPlayer player, int itemInUseCount) {
    }

    public void onUsingTick(ItemStack stack, EntityPlayer player, int count) {
    }

    public void onUpdate(ItemStack stack, World world, Entity entity, int slot, boolean isCurrentItem) {
    }

    public void onCreated(ItemStack stack, World world, EntityPlayer player) {
    }

    public boolean hitEntity(ItemStack stack, EntityLivingBase target, EntityLivingBase attacker) {
        if (mcc$vanillaShell() && stack != null && target != null && attacker != null
                && target.mcc$entity instanceof net.minecraft.world.entity.LivingEntity t && attacker.mcc$entity instanceof net.minecraft.world.entity.LivingEntity a) {
            try {
                var modern = mcc$shellModern(stack);
                boolean hit = modern.getItem().hurtEnemy(modern, t, a);
                if (hit) modern.getItem().postHurtEnemy(modern, t, a);
                return hit;
            } catch (RuntimeException e) {
                return false;
            }
        }
        return false;
    }

    public boolean onBlockDestroyed(ItemStack stack, World world, Block block, int x, int y, int z, EntityLivingBase entity) {
        return false;
    }

    /** Forge: true when a sneaking click should still reach {@link #onItemUse} instead of the block's own activation. */
    public boolean shouldPassSneakingClickToBlock(World world, int x, int y, int z) {
        return false;
    }

    public boolean itemInteractionForEntity(ItemStack stack, EntityPlayer player, EntityLivingBase entity) {
        if (mcc$vanillaShell() && stack != null && player != null && player.mcc$entity instanceof net.minecraft.world.entity.player.Player p
                && entity != null && entity.mcc$entity instanceof net.minecraft.world.entity.LivingEntity target) {
            // dye on a sheep, a saddle on a pig, a name tag: the modern item's interaction
            try {
                return mcc$shellModern(stack).interactLivingEntity(p, target, net.minecraft.world.InteractionHand.MAIN_HAND).consumesAction();
            } catch (RuntimeException e) {
                return false;
            }
        }
        return itemInteractionForEntity(stack, entity);
    }

    /** Forge 3.x (Minecraft 1.2.5) {@code itemInteractionForEntity(stack, entity)}: a right click on a mob; 1.2.5 mods override this one (no player argument). */
    public boolean itemInteractionForEntity(ItemStack stack, EntityLivingBase entity) {
        return false;
    }

    public boolean onLeftClickEntity(ItemStack stack, EntityPlayer player, Entity entity) {
        return false;
    }

    public boolean onDroppedByPlayer(ItemStack item, EntityPlayer player) {
        return true;
    }

    public boolean onEntityItemUpdate(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem entityItem) {
        return false;
    }

    public int getEntityLifespan(ItemStack stack, World world) {
        return 6000;
    }

    @Override
    public String toString() {
        return "LegacyItem{" + unlocalizedName + "}";
    }

    /** Tool tiers. Mods add their own through {@code EnumHelper.addToolMaterial}. */
    public enum ToolMaterial {
        WOOD(0, 59, 2.0F, 0.0F, 15),
        STONE(1, 131, 4.0F, 1.0F, 5),
        IRON(2, 250, 6.0F, 2.0F, 14),
        EMERALD(3, 1561, 8.0F, 3.0F, 10),
        GOLD(0, 32, 12.0F, 0.0F, 22);

        private final int harvestLevel;
        private final int maxUses;
        private final float efficiencyOnProperMaterial;
        private final float damageVsEntity;
        private final int enchantability;
        /** Forge: repair item of mod materials. */
        public Item customCraftingMaterial = null;
        private ItemStack repairMaterial;

        ToolMaterial(int harvestLevel, int maxUses, float efficiency, float damage, int enchantability) {
            this.harvestLevel = harvestLevel;
            this.maxUses = maxUses;
            this.efficiencyOnProperMaterial = efficiency;
            this.damageVsEntity = damage;
            this.enchantability = enchantability;
        }

        public int getMaxUses() {
            return maxUses;
        }

        public float getEfficiencyOnProperMaterial() {
            return efficiencyOnProperMaterial;
        }

        public float getDamageVsEntity() {
            return damageVsEntity;
        }

        public int getHarvestLevel() {
            return harvestLevel;
        }

        public int getEnchantability() {
            return enchantability;
        }

        public ToolMaterial setRepairItem(ItemStack stack) {
            if (repairMaterial != null || customCraftingMaterial != null) throw new RuntimeException("Can not change already set repair material");
            if (this == WOOD || this == STONE || this == IRON || this == EMERALD || this == GOLD) throw new RuntimeException("Can not change vanilla tool repair materials");
            repairMaterial = stack;
            customCraftingMaterial = stack.getItem();
            return this;
        }

        /** The stack that repairs tools of this tier: the one that was set, else the tier's item with any damage (32767), so every kind of plank counts. */
        public ItemStack getRepairItemStack() {
            if (repairMaterial != null) return repairMaterial;
            Item item = getBaseItemForRepair();
            return item == null ? null : (repairMaterial = new ItemStack(item, 1, 32767));
        }

        public Item getBaseItemForRepair() {
            // No switch: EnumHelper appends constants after javac's switch map was built.
            if (this == WOOD) return Item.getItemFromBlock(legacyconnector.v1_7_10.net.minecraft.init.Blocks.planks);
            if (this == STONE) return Item.getItemFromBlock(legacyconnector.v1_7_10.net.minecraft.init.Blocks.cobblestone);
            if (this == IRON) return legacyconnector.v1_7_10.net.minecraft.init.Items.iron_ingot;
            if (this == EMERALD) return legacyconnector.v1_7_10.net.minecraft.init.Items.diamond;
            if (this == GOLD) return legacyconnector.v1_7_10.net.minecraft.init.Items.gold_ingot;
            return customCraftingMaterial;
        }
    }

    /** Forge: lets an item change the chest content that picks it when a structure chest is filled (default: unchanged, an enchanted book is enchanted anew). */
    public legacyconnector.v1_7_10.net.minecraft.util.WeightedRandomChestContent getChestGenBase(
            legacyconnector.v1_7_10.net.minecraftforge.common.ChestGenHooks chest, Random rnd,
            legacyconnector.v1_7_10.net.minecraft.util.WeightedRandomChestContent original) {
        if (this instanceof ItemEnchantedBook book) {
            var rolled = book.func_92112_a(rnd, original.theMinimumChanceToGenerateItem, original.theMaximumChanceToGenerateItem, original.itemWeight);
            // without a running server there are no enchantments to choose from and the roll is still a plain book
            return rolled.theItemId.getItem() instanceof ItemEnchantedBook ? rolled : original;
        }
        return original;
    }

    public IIcon getIcon(ItemStack stack, int renderPass, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, ItemStack usingItem, int useRemaining) {
        return getIcon(stack, renderPass);
    }

    // ------------------------------------------------------------------ RF on items without the RF interface

    /**
     * Mods call the CoFH {@code IEnergyContainerItem} methods on items whose own copies were stripped with the RF API's
     * {@code @Optional} (Tinkers' tools): they answer from the stack's NeoForge energy capability (1 RF = 1 FE), 0 without one.
     */
    public int getEnergyStored(ItemStack stack) {
        var storage = mcc$energy(stack);
        return storage == null ? 0 : mcc$energyCall(() -> storage.getEnergyStored());
    }

    public int getMaxEnergyStored(ItemStack stack) {
        var storage = mcc$energy(stack);
        return storage == null ? 0 : mcc$energyCall(() -> storage.getMaxEnergyStored());
    }

    public int receiveEnergy(ItemStack stack, int maxReceive, boolean simulate) {
        var storage = mcc$energy(stack);
        return storage == null ? 0 : mcc$energyCall(() -> storage.receiveEnergy(maxReceive, simulate));
    }

    public int extractEnergy(ItemStack stack, int maxExtract, boolean simulate) {
        var storage = mcc$energy(stack);
        return storage == null ? 0 : mcc$energyCall(() -> storage.extractEnergy(maxExtract, simulate));
    }

    /** Set while a capability answers: an item whose capability calls these methods back gets 0 instead of looping. */
    private static final ThreadLocal<Boolean> MCC$IN_ENERGY = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private static net.neoforged.neoforge.energy.IEnergyStorage mcc$energy(ItemStack stack) {
        if (stack == null || MCC$IN_ENERGY.get()) return null;
        var modern = ItemStack.mcc$toModern(stack);
        if (modern.isEmpty()) return null;
        try {
            return modern.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.ITEM);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static int mcc$energyCall(java.util.function.IntSupplier call) {
        MCC$IN_ENERGY.set(Boolean.TRUE);
        try {
            return call.getAsInt();
        } catch (RuntimeException e) {
            return 0;
        } finally {
            MCC$IN_ENERGY.set(Boolean.FALSE);
        }
    }
}
