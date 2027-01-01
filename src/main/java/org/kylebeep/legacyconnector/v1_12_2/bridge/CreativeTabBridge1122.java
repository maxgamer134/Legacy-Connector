package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import org.kylebeep.legacyconnector.core.Ids;
import org.kylebeep.legacyconnector.core.registry.LegacyRegistrar;

/** Creative tabs of 1.12.2 mods become modern tabs; items in vanilla tabs are added to the matching modern tab. */
public final class CreativeTabBridge1122 {
    /** The tabs CreativeTabs declares itself (building blocks ... search, hotbar, inventory). */
    private static final int VANILLA_TABS = 12;

    private CreativeTabBridge1122() {}

    /** Registers a modern tab for every mod-created legacy tab; runs at the end of legacy loading. */
    private static final java.util.Map<CreativeTabs, ResourceLocation> TAB_IDS = new java.util.IdentityHashMap<>();

    /** The id of the modern creative tab of a legacy custom tab, or null for vanilla tabs and tabs not registered (yet). */
    public static synchronized ResourceLocation modernTabId(CreativeTabs tab) {
        return TAB_IDS.get(tab);
    }

    /** Whether this modern tab id is the tab of a legacy custom tab (its contents are the legacy tab's listing). */
    public static synchronized boolean isLegacyTab(ResourceLocation id) {
        return id != null && TAB_IDS.containsValue(id);
    }

    public static void registerTabs() {
        List<CreativeTabs> tabs;
        synchronized (CreativeTabs.mcc$TABS) {
            tabs = new ArrayList<>(CreativeTabs.mcc$TABS);
        }
        org.kylebeep.legacyconnector.core.LoadSteps.each(tabs, "the creative tab", tab -> tab, CreativeTabBridge1122::registerTab);
    }

    private static void registerTab(CreativeTabs tab) {
        if (tab.getTabIndex() < VANILLA_TABS) return;
        String label = label(tab);
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("legacyconnector", "legacy12_" + Ids.normalizePath(label).replace('/', '_').replace('.', '_'));
        synchronized (CreativeTabBridge1122.class) {
            TAB_IDS.put(tab, id);
        }
        if (BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(id)) return;
        // title, search bar and panel are client matters: a mod's methods for them are not called on a dedicated server
        boolean client = net.neoforged.fml.loading.FMLEnvironment.dist.isClient();
        Component name = Component.translatableWithFallback("itemGroup." + label, label);
        CreativeModeTab.Builder builder = CreativeModeTab.builder()
                .title(client ? new org.kylebeep.legacyconnector.core.LiveTitle(name, () -> title(tab, label)) : name)
                .icon(() -> icon(tab))
                .displayItems((params, output) -> {
                    var listing = new ArrayList<net.minecraft.world.item.ItemStack>();
                    for (var s : contents(tab, listing)) output.accept(s);
                    org.kylebeep.legacyconnector.core.CreativeGaps.listed(id, listing);
                })
                .withTabsBefore(CreativeModeTabs.SPAWN_EGGS);
        try {
            if (client && tab.hasSearchBar()) builder.withSearchBar(tab.getSearchbarWidth());
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Tabs").warn("Could not check whether tab {} has a search bar", label, e);
        }
        if (client) org.kylebeep.legacyconnector.core.CreativeTabLook.apply(builder, label, new org.kylebeep.legacyconnector.core.CreativeTabLook.Look() {
            @Override
            public String background() {
                var image = tab.getBackgroundImage();
                return image == null ? null : image.toString();
            }

            @Override
            public boolean title() {
                return tab.drawInForegroundOfTab();
            }

            @Override
            public boolean scrollBar() {
                return tab.hasScrollbar();
            }

            @Override
            public int titleColor() {
                return tab.getLabelColor();
            }
        });
        CreativeModeTab modern = builder.build();
        LegacyRegistrar.register(BuiltInRegistries.CREATIVE_MODE_TAB, id, modern);
    }

    /**
     * One line per mod-created tab (server self test): the label, the tab's class, the stacks the mod listed, the modern stacks the tab shows (a
     * modern tab with none is hidden from the creative screen) and the title key. A tab listed twice by the test is the same tab asked again.
     */
    public static String selfTest() {
        List<CreativeTabs> tabs;
        synchronized (CreativeTabs.mcc$TABS) {
            tabs = new ArrayList<>(CreativeTabs.mcc$TABS);
        }
        StringBuilder sb = new StringBuilder();
        int mod = 0, empty = 0;
        for (CreativeTabs tab : tabs) {
            if (tab.getTabIndex() < VANILLA_TABS) continue;
            mod++;
            int raw = -1;
            String failed = "";
            try {
                NonNullList<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> list = NonNullList.create();
                tab.displayAllRelevantItems(list);
                raw = list.size();
            } catch (RuntimeException | LinkageError e) {
                failed = ", listing threw " + e;
            }
            int shown = contents(tab).size();
            if (shown == 0) empty++;
            sb.append("\n  ").append(tab.getTabLabel()).append(" (").append(tab.getClass().getName()).append("): ").append(raw).append(" legacy stacks, ")
                    .append(shown).append(" shown, title key ");
            try {
                sb.append(titleKey(tab));
            } catch (RuntimeException | LinkageError e) {
                sb.append("threw ").append(e);
            }
            try {
                // what the old title code asked (no drawInForegroundOfTab first): a mod may build a hover text there
                sb.append(", asked alone ").append(tab.getTranslatedTabLabel());
            } catch (RuntimeException | LinkageError e) {
                sb.append(", asked alone threw ").append(e);
            }
            sb.append(failed);
        }
        return " " + mod + " mod tabs, " + empty + " empty" + sb;
    }

    /**
     * The key 1.8-1.12's creative screen drew as the tab's title: {@code if (tab.drawInForegroundOfTab()) I18n.format(tab.getTranslatedTabLabel())}, in
     * that order. Mods rely on it: 1.8 Paint This answers the plain key right after drawInForegroundOfTab and otherwise builds (and caches) the hover
     * text "Paint This! - " + I18n.format(key), which asked before the language files are read froze as the raw key.
     */
    private static String titleKey(CreativeTabs tab) {
        try {
            tab.drawInForegroundOfTab();
        } catch (RuntimeException | LinkageError e) {
            // the key alone
        }
        return tab.getTranslatedTabLabel();
    }

    /**
     * As 1.12's creative screen drew it, {@code I18n.format(tab.getTranslatedTabLabel())}, asked each time it is drawn ({@code LiveTitle}): mods override it with
     * a plain or translated name, or with one built from their state or the language files, which are not read yet while mods load.
     */
    /** The tab's label; a mod's override that fails costs the tab its name, not the registration of the tabs. */
    private static String label(CreativeTabs tab) {
        try {
            String label = tab.getTabLabel();
            if (label != null) return label;
        } catch (RuntimeException | LinkageError e) {
            // named by its index
        }
        return "tab" + tab.getTabIndex();
    }

    private static Component title(CreativeTabs tab, String label) {
        String key = titleKey(tab);
        if (key == null || key.isEmpty() || key.equals("itemGroup.")) key = "itemGroup." + label;
        return Component.translatableWithFallback(key, key.startsWith("itemGroup.") ? label : key);
    }

    private static net.minecraft.world.item.ItemStack icon(CreativeTabs tab) {
        try {
            // what 1.12's tab button asked: getIcon (Forge's name of getIconItemStack; mods override either, or getTabIconItem / createIcon,
            // which they default to)
            var s = Stacks1122.toModern(tab.getIcon());
            if (s.isEmpty()) s = Stacks1122.toModern(tab.getTabIconItem());
            if (!s.isEmpty()) return s;
        } catch (RuntimeException | LinkageError e) {
            // fall through to the first item
        }
        var all = contents(tab);
        return all.isEmpty() ? new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BOOK) : all.get(0);
    }

    /** Each stack once: a tab rejects duplicates (several legacy stacks can become the same modern one, Charm lists its barrel twice). */
    private static List<net.minecraft.world.item.ItemStack> contents(CreativeTabs tab) {
        return contents(tab, null);
    }

    /** {@code listing} (or null) receives the same stacks with the empty ones the mod listed (a blank slot, see CreativeGaps). */
    private static List<net.minecraft.world.item.ItemStack> contents(CreativeTabs tab, List<net.minecraft.world.item.ItemStack> listing) {
        var out = net.minecraft.world.item.ItemStackLinkedSet.createTypeAndComponentsSet();
        NonNullList<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> raw = NonNullList.create();
        try {
            tab.displayAllRelevantItems(raw);
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Tabs").warn("Tab {} failed to list its stacks", tab.getTabLabel(), e);
        }
        for (var s : raw) {
            var modern = Stacks1122.toModern(s);
            if (listing != null && (s == null || s.isEmpty())) listing.add(net.minecraft.world.item.ItemStack.EMPTY);
            if (!modern.isEmpty() && registered(modern)) {
                if (out.add(modern) && listing != null) listing.add(modern);
                var deep = deepslate(modern);
                if (deep != null) out.add(deep);
            }
        }
        return new ArrayList<>(out);
    }

    /** The stack of a mod ore's deepslate variant, listed after the ore, or null. */
    private static net.minecraft.world.item.ItemStack deepslate(net.minecraft.world.item.ItemStack ore) {
        var twin = TwinOres1122.twinItem(ore.getItem());
        return twin == null ? null : new net.minecraft.world.item.ItemStack(twin);
    }

    /** A stack of an item that was never registered (a dropped duplicate) must stay out of the tabs: the search trees read each item's registry key. */
    private static boolean registered(net.minecraft.world.item.ItemStack stack) {
        return stack.getItem().builtInRegistryHolder().isBound();
    }

    public static ResourceKey<CreativeModeTab> vanillaKey(String label) {
        return switch (label) {
            case "buildingBlocks" -> CreativeModeTabs.BUILDING_BLOCKS;
            case "decorations" -> CreativeModeTabs.FUNCTIONAL_BLOCKS;
            case "redstone", "transportation" -> CreativeModeTabs.REDSTONE_BLOCKS;
            case "food", "brewing" -> CreativeModeTabs.FOOD_AND_DRINKS;
            case "tools" -> CreativeModeTabs.TOOLS_AND_UTILITIES;
            case "combat" -> CreativeModeTabs.COMBAT;
            case "misc" -> CreativeModeTabs.INGREDIENTS;
            default -> null;
        };
    }

    /** What an item lists in one of the game's tabs; two tabs of 1.12.2 may be one today (redstone and transportation), and each has its list. */
    static java.util.List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> listed(Item item, net.minecraft.resources.ResourceKey<CreativeModeTab> key) {
        NonNullList<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> all = NonNullList.create();
        try {
            for (CreativeTabs named : ItemBridge1122.tabsOf(item)) {
                if (named.getTabIndex() >= VANILLA_TABS || !key.equals(vanillaKey(named.getTabLabel()))) continue;
                NonNullList<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> list = NonNullList.create();
                item.getSubItems(named, list);
                all.addAll(list);
            }
        } catch (RuntimeException | LinkageError e) {
            // what it listed before that
        }
        return all;
    }

    public static void onBuildContents(BuildCreativeModeTabContentsEvent event) {
        // the buckets of 1.12.2 fluids (Forge listed its universal bucket's fluids in the misc tab; modern buckets are tools)
        if (event.getTabKey().equals(CreativeModeTabs.TOOLS_AND_UTILITIES)) {
            for (var bucket : FluidBridge1122.generatedBuckets().keySet()) {
                var stack = new net.minecraft.world.item.ItemStack(bucket);
                if (event.getParentEntries().contains(stack)) continue;
                try {
                    event.accept(stack);
                } catch (IllegalArgumentException | IllegalStateException duplicate) {
                    // already in the tab
                }
            }
        }
        // the spawn eggs of mod entities registered with egg colours (1.12 listed them in its misc tab under the one spawn egg item;
        // modern spawn egg items are not in any tab by themselves: Techguns' NPCs could only be summoned by command)
        if (event.getTabKey().equals(CreativeModeTabs.SPAWN_EGGS)) {
            for (var id : org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.spawnEggIds()) {
                var stack = new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id));
                if (stack.isEmpty() || event.getParentEntries().contains(stack)) continue;
                try {
                    event.accept(stack);
                } catch (IllegalArgumentException | IllegalStateException duplicate) {
                    // already in the tab
                }
            }
        }
        for (Item item : ItemBridge1122.modItems()) {
            for (var s : listed(item, event.getTabKey())) {
                var modern = Stacks1122.toModern(s);
                if (modern.isEmpty() || !registered(modern) || event.getParentEntries().contains(modern) || event.getSearchEntries().contains(modern)) continue;
                try {
                    event.accept(modern);
                    var deep = deepslate(modern);
                    if (deep != null) event.accept(deep);
                } catch (IllegalArgumentException | IllegalStateException duplicate) {
                    // already in the tab
                }
            }
        }
    }
}
