package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantmentCategory;

/**
 * Minecraft/Forge 1.19.2's {@code CreativeModeTab} (an object a mod made with {@code new CreativeModeTab("label") { makeIcon() }}; 1.19.3 replaced it
 * with registered tabs built by a builder). Stage C renames the class to this one, so a mod's tab subclasses it, its {@code TAB_*} constants are
 * the fields below and {@code Item.Properties.tab(tab)} records the item's tab ({@link Tabs1192}). Each tab of a mod becomes a real registered
 * 1.21.1 tab (title, icon from {@link #makeIcon()}, contents from {@link #fillItemList(NonNullList)}); the vanilla constants stand for the 1.21.1 tab
 * that took their content ({@link #modernKey()}).
 */
public abstract class LegacyCreativeModeTab1192 implements LegacyItemGroupExtensions {
    /** Forge grew the array for every new tab; reading {@code TABS.length} gives the tab count, as in 1.19.2. */
    public static LegacyCreativeModeTab1192[] TABS = new LegacyCreativeModeTab1192[12];
    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(() -> {
            for (var tab : TABS) if (tab != null) tab.iconItemStack = ItemStack.EMPTY;
        });
    }

    public static final LegacyCreativeModeTab1192 TAB_BUILDING_BLOCKS = new Vanilla(0, "buildingBlocks", CreativeModeTabs.BUILDING_BLOCKS,
            () -> new ItemStack(Items.BRICKS)).setRecipeFolderName("building_blocks");
    public static final LegacyCreativeModeTab1192 TAB_DECORATIONS = new Vanilla(1, "decorations", CreativeModeTabs.FUNCTIONAL_BLOCKS, () -> new ItemStack(Items.PEONY));
    public static final LegacyCreativeModeTab1192 TAB_REDSTONE = new Vanilla(2, "redstone", CreativeModeTabs.REDSTONE_BLOCKS, () -> new ItemStack(Items.REDSTONE));
    public static final LegacyCreativeModeTab1192 TAB_TRANSPORTATION = new Vanilla(3, "transportation", CreativeModeTabs.TOOLS_AND_UTILITIES,
            () -> new ItemStack(Items.POWERED_RAIL));
    public static final LegacyCreativeModeTab1192 TAB_MISC = new Vanilla(6, "misc", CreativeModeTabs.INGREDIENTS, () -> new ItemStack(Items.LAVA_BUCKET));
    public static final LegacyCreativeModeTab1192 TAB_SEARCH = new Vanilla(5, "search", CreativeModeTabs.SEARCH, () -> new ItemStack(Items.COMPASS))
            .setBackgroundSuffix("item_search.png");
    public static final LegacyCreativeModeTab1192 TAB_FOOD = new Vanilla(7, "food", CreativeModeTabs.FOOD_AND_DRINKS, () -> new ItemStack(Items.APPLE));
    public static final LegacyCreativeModeTab1192 TAB_TOOLS = new Vanilla(8, "tools", CreativeModeTabs.TOOLS_AND_UTILITIES, () -> new ItemStack(Items.IRON_AXE))
            .setEnchantmentCategories(LegacyEnchantmentCategory.VANISHABLE, LegacyEnchantmentCategory.DIGGER, LegacyEnchantmentCategory.FISHING_ROD,
                    LegacyEnchantmentCategory.BREAKABLE);
    public static final LegacyCreativeModeTab1192 TAB_COMBAT = new Vanilla(9, "combat", CreativeModeTabs.COMBAT, () -> new ItemStack(Items.GOLDEN_SWORD))
            .setEnchantmentCategories(LegacyEnchantmentCategory.VANISHABLE, LegacyEnchantmentCategory.ARMOR, LegacyEnchantmentCategory.ARMOR_FEET,
                    LegacyEnchantmentCategory.ARMOR_HEAD, LegacyEnchantmentCategory.ARMOR_LEGS, LegacyEnchantmentCategory.ARMOR_CHEST, LegacyEnchantmentCategory.BOW,
                    LegacyEnchantmentCategory.WEAPON, LegacyEnchantmentCategory.WEARABLE, LegacyEnchantmentCategory.BREAKABLE, LegacyEnchantmentCategory.TRIDENT,
                    LegacyEnchantmentCategory.CROSSBOW);
    /** Potions moved to Food and Drinks in 1.19.3. */
    public static final LegacyCreativeModeTab1192 TAB_BREWING = new Vanilla(10, "brewing", CreativeModeTabs.FOOD_AND_DRINKS, () -> new ItemStack(Items.POTION));
    public static final LegacyCreativeModeTab1192 TAB_MATERIALS = TAB_MISC;
    public static final LegacyCreativeModeTab1192 TAB_HOTBAR = new Vanilla(4, "hotbar", CreativeModeTabs.HOTBAR, () -> new ItemStack(Items.BOOKSHELF));
    public static final LegacyCreativeModeTab1192 TAB_INVENTORY = new Vanilla(11, "inventory", CreativeModeTabs.INVENTORY, () -> new ItemStack(Items.CHEST))
            .setBackgroundSuffix("inventory.png").hideScroll().hideTitle();

    /** Public and not final: legacy access transformers widen vanilla's {@code CreativeModeTab.id} and {@code langId}, and mods read them directly. */
    public int id;
    public String langId;
    private final Component displayName;
    private String recipeFolderName;
    private String backgroundSuffix = "items.png";
    @Nullable
    private ResourceLocation backgroundLocation;
    private boolean canScroll = true;
    private boolean showTitle = true;
    private LegacyEnchantmentCategory[] enchantmentCategories = new LegacyEnchantmentCategory[0];
    private ItemStack iconItemStack;
    /** The namespace of the mod that made the tab (the mod being constructed), or null for the vanilla constants. */
    @Nullable
    final String owner;
    /** The id the mod gave the tab, or null. */
    @Nullable
    ResourceLocation ownId;
    /** The registered 1.21.1 tab, once there is one. */
    volatile CreativeModeTab modern;

    /** Forge's constructor: the next free index. */
    public LegacyCreativeModeTab1192(String label) {
        this(-1, label);
    }

    public LegacyCreativeModeTab1192(int index, String label) {
        this(index, label, false);
    }

    /** A tab the mod gave an id (Fabric API's item group builder), which is its id in the registry; its label is {@code <namespace>.<path>}. */
    protected LegacyCreativeModeTab1192(ResourceLocation id) {
        this(-1, id.getNamespace() + "." + id.getPath());
        this.ownId = id;
    }

    LegacyCreativeModeTab1192(int index, String label, boolean vanilla) {
        this.id = addGroupSafe(index, this);
        this.langId = label;
        this.displayName = Component.translatable("itemGroup." + label);
        this.iconItemStack = ItemStack.EMPTY;
        this.owner = vanilla ? null : Tabs1192.activeNamespace();
        if (!vanilla) Tabs1192.created(this);
    }

    private static synchronized int addGroupSafe(int index, LegacyCreativeModeTab1192 tab) {
        if (index == -1) index = TABS.length;
        if (index >= TABS.length) {
            int end = TABS.length;
            LegacyCreativeModeTab1192[] grown = new LegacyCreativeModeTab1192[index + 1];
            System.arraycopy(TABS, 0, grown, 0, end);
            TABS = grown;
            // A tab made at an explicit index past the end (another tab's id + 2) left the slots between empty, and mods that walk TABS call
            // every slot. Under Forge's parallel mod construction another mod's tab usually took them; here an empty tab stands there until a
            // tab is made at that index.
            for (int skipped = end; skipped < index; skipped++) TABS[skipped] = new Empty(skipped);
        }
        TABS[index] = tab;
        return index;
    }

    /** One more slot, held by an empty tab until a tab is made at that index. */
    @Override
    public void fabric_expandArray() {
        new Empty(TABS.length);
    }

    public static synchronized int getGroupCountSafe() {
        return TABS.length;
    }

    public int getId() {
        return id;
    }

    /** The label the tab was made with ({@code itemGroup.<label>} is its title key). */
    public String getLabel() {
        return langId;
    }

    public String getRecipeFolderName() {
        return recipeFolderName == null ? langId : recipeFolderName;
    }

    /** 1.15's label getter. */
    public String getLangId() {
        return langId;
    }

    /** 1.15's title key (a tab overriding it gets {@link #getDisplayName()} from it: a bridge row of that stage). */
    public String getName() {
        return "itemGroup." + langId;
    }

    public Component getDisplayName() {
        return displayName;
    }

    public ItemStack getIconItem() {
        if (iconItemStack.isEmpty()) iconItemStack = makeIcon();
        return iconItemStack;
    }

    public abstract ItemStack makeIcon();

    public String getBackgroundSuffix() {
        return backgroundSuffix;
    }

    public LegacyCreativeModeTab1192 setBackgroundSuffix(String suffix) {
        this.backgroundSuffix = suffix;
        return this;
    }

    /** Forge. */
    public LegacyCreativeModeTab1192 setBackgroundImage(ResourceLocation texture) {
        this.backgroundLocation = texture;
        return this;
    }

    /** Forge: the background texture, {@code textures/gui/container/creative_inventory/tab_<suffix>} unless set. */
    public ResourceLocation getBackgroundImage() {
        return backgroundLocation != null ? backgroundLocation
                : ResourceLocation.withDefaultNamespace("textures/gui/container/creative_inventory/tab_" + backgroundSuffix);
    }

    public LegacyCreativeModeTab1192 setRecipeFolderName(String name) {
        this.recipeFolderName = name;
        return this;
    }

    public boolean showTitle() {
        return showTitle;
    }

    public LegacyCreativeModeTab1192 hideTitle() {
        this.showTitle = false;
        return this;
    }

    public boolean canScroll() {
        return canScroll;
    }

    public LegacyCreativeModeTab1192 hideScroll() {
        this.canScroll = false;
        return this;
    }

    public int getColumn() {
        return id > 11 ? (id - 12) % 10 % 5 : id % 6;
    }

    public boolean isTopRow() {
        return id > 11 ? (id - 12) % 10 < 5 : id < 6;
    }

    public boolean isAlignedRight() {
        return getColumn() == 5;
    }

    /** Forge: the page a tab past the twelfth is on. */
    public int getTabPage() {
        return id < 12 ? 0 : (id - 12) / 10 + 1;
    }

    /** Forge: the search tab has a search bar. */
    public boolean hasSearchBar() {
        return id == 5;
    }

    /** Forge. */
    public int getSearchbarWidth() {
        return 89;
    }

    /** Forge. */
    public ResourceLocation getTabsImage() {
        return ResourceLocation.withDefaultNamespace("textures/gui/container/creative_inventory/tabs.png");
    }

    /** Forge. */
    public int getLabelColor() {
        return 4210752;
    }

    /** Forge. */
    public int getSlotColor() {
        return -2130706433;
    }

    public LegacyEnchantmentCategory[] getEnchantmentCategories() {
        return enchantmentCategories;
    }

    public LegacyCreativeModeTab1192 setEnchantmentCategories(LegacyEnchantmentCategory... categories) {
        this.enchantmentCategories = categories;
        return this;
    }

    public boolean hasEnchantmentCategory(@Nullable LegacyEnchantmentCategory category) {
        if (category != null) {
            for (LegacyEnchantmentCategory c : enchantmentCategories) if (c == category) return true;
        }
        return false;
    }

    /** The 1.19.2 default: every item adds what it shows in this tab ({@code Item.fillItemCategory}, the mod's override if it has one). */
    public void fillItemList(NonNullList<ItemStack> items) {
        Tabs1192.fillDefault(this, items);
    }

    /** The 1.21.1 tab this one is: the vanilla tab that took a vanilla tab's content, or the registered tab of a mod's tab (null before it is registered). */
    @Nullable
    public ResourceKey<CreativeModeTab> modernKey() {
        return null;
    }

    @Override
    public String toString() {
        return "CreativeModeTab[" + langId + "]";
    }

    /** A slot skipped by a tab made at an explicit index: lists nothing and is never a 1.21.1 tab. */
    static final class Empty extends LegacyCreativeModeTab1192 {
        Empty(int index) {
            super(index, "legacyconnector_empty_" + index, true);
        }

        @Override
        public ItemStack makeIcon() {
            return ItemStack.EMPTY;
        }

        @Override
        public void fillItemList(NonNullList<ItemStack> items) {
        }
    }

    /** A modern mod's tab as old code sees it ({@link Tabs1192#legacyOf}). */
    static final class Hosted extends LegacyCreativeModeTab1192 {
        private final ResourceKey<CreativeModeTab> key;
        private final CreativeModeTab tab;

        Hosted(ResourceKey<CreativeModeTab> key, CreativeModeTab tab) {
            super(-1, key.location().getNamespace() + "." + key.location().getPath(), true);
            this.key = key;
            this.tab = tab;
        }

        @Override
        public Component getDisplayName() {
            return tab.getDisplayName();
        }

        @Override
        public ItemStack makeIcon() {
            return tab.getIconItem();
        }

        @Override
        public ResourceKey<CreativeModeTab> modernKey() {
            return key;
        }

        @Override
        public void fillItemList(NonNullList<ItemStack> items) {
            Tabs1192.addModernItems(key, items);
        }
    }

    /** One of the vanilla constants. */
    static final class Vanilla extends LegacyCreativeModeTab1192 {
        private final ResourceKey<CreativeModeTab> key;
        private final Supplier<ItemStack> icon;

        Vanilla(int index, String label, ResourceKey<CreativeModeTab> key, Supplier<ItemStack> icon) {
            super(index, label, true);
            this.key = key;
            this.icon = icon;
        }

        @Override
        public ItemStack makeIcon() {
            return icon.get();
        }

        @Override
        public ResourceKey<CreativeModeTab> modernKey() {
            return key;
        }

        /**
         * The mods' items that name this tab, then what 1.21.1 shows in the tab that took its content and no 1.19.2 mod placed (vanilla's own items and
         * native mods'). On Forge 1.19.2 vanilla's items named their tab themselves; in 1.21.1 they have none, so a mod that builds its item list from
         * the tabs (a recipe viewer walking {@code TABS}) found no vanilla item at all.
         */
        @Override
        public void fillItemList(NonNullList<ItemStack> items) {
            super.fillItemList(items);
            Tabs1192.addModernItems(key, items);
        }
    }
}
