package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackLinkedSet;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Creative tabs of 1.19.2 mods on 1.21.1 ({@code mc-calls.tsv} stage 2 rows). In 1.19.2 an item named its tab in its properties
 * ({@code new Item.Properties().tab(MY_TAB)}) and a tab listed every item whose category it was ({@code fillItemList}, {@code Item.fillItemCategory}); since
 * 1.19.3 tabs are registry entries whose contents are built by a callback. Here:
 * <ul>
 *   <li>{@link #tab} remembers the tab of a {@code Item.Properties}; the item made from them takes it ({@link #onItemCreated}, from a mixin on
 *   {@code Item}'s constructor), which {@code getItemCategory()} and {@code allowedIn} answer from;</li>
 *   <li>every tab a mod makes ({@link LegacyCreativeModeTab1192}) is registered as a real tab (namespace of the mod being constructed, path from the label),
 *   whose icon is the mod's {@code makeIcon()} and whose contents are the mod's {@code fillItemList}, by default the 1.19.2 walk over all items;</li>
 *   <li>items in a vanilla tab ({@code CreativeModeTab.TAB_MISC}...) are added to the 1.21.1 tab that took its content.</li>
 * </ul>
 * A mod's own overrides of the old methods ({@code fillItemCategory}, {@code allowedIn}, Forge's {@code getCreativeTabs}) are no overrides any more on 1.21.1;
 * they are found by name and descriptor and called ({@link #dispatch}).
 */
public final class Tabs1192 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector");
    private static final String TAB = "org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyCreativeModeTab1192";

    private Tabs1192() {}

    /** Properties a tab was set on (weak keys: a mod keeps static properties objects around, most die after the constructor ran). */
    private static final Map<Item.Properties, LegacyCreativeModeTab1192> PROPERTY_TABS = Collections.synchronizedMap(new WeakHashMap<>());
    /** The tab of items in a host without the {@code Item} mixin (unit tests, tools); in the game the item's own {@link Category} field holds it. */
    private static final Map<Item, LegacyCreativeModeTab1192> ITEM_TABS = new ConcurrentHashMap<>();

    /**
     * {@code Item}'s 1.19.2 {@code category} field, given back to {@code Item} by {@code ItemTab1192Mixin} with the legacy tab as its type. Mods that
     * reached it by reflection (the declared field of {@code Item} whose type is {@code CreativeModeTab}, or its name) read and set the tab this class uses.
     */
    public interface Category {
        @Nullable LegacyCreativeModeTab1192 legacyconnector$category();

        void legacyconnector$setCategory(@Nullable LegacyCreativeModeTab1192 tab);
    }
    /** Tabs mods made, in order. */
    private static final List<LegacyCreativeModeTab1192> TABS = Collections.synchronizedList(new ArrayList<>());
    private static volatile boolean anyTab;
    private static volatile boolean hooked;
    /** True once the creative tab registry took its entries: a tab made later cannot be registered, its items go to Ingredients. */
    private static volatile boolean registryDone;

    // ------------------------------------------------------------------ item side (mc-calls rows)

    /** {@code Item.Properties.tab(tab)}. */
    public static Item.Properties tab(Item.Properties properties, @Nullable LegacyCreativeModeTab1192 tab) {
        if (tab != null) {
            anyTab = true;
            PROPERTY_TABS.put(properties, tab);
            hook();
        } else {
            PROPERTY_TABS.remove(properties);
        }
        return properties;
    }

    /** The tab {@code properties.tab(tab)} named (1.16's {@code Item.Properties.category}, read by a mod copying properties), or null. */
    @Nullable
    public static LegacyCreativeModeTab1192 propertiesTab(Item.Properties properties) {
        return PROPERTY_TABS.get(properties);
    }

    /** Called at the end of {@code Item}'s constructor: the item takes the tab of its properties. */
    public static void onItemCreated(Item item, Item.Properties properties) {
        if (!anyTab) return;
        LegacyCreativeModeTab1192 tab = PROPERTY_TABS.get(properties);
        if (tab == null) return;
        if (item instanceof Category c) c.legacyconnector$setCategory(tab);
        else ITEM_TABS.put(item, tab);
    }

    /** {@code Item.getItemCategory()} (and the {@code Item.category} field): the tab a mod gave the item, or the one the game's own item had in 1.19.2. */
    @Nullable
    public static LegacyCreativeModeTab1192 getItemCategory(Item item) {
        return category(item, OldTabs1192.V1_19_2);
    }

    /** The same for a mod of 1.16.5. */
    @Nullable
    public static LegacyCreativeModeTab1192 getItemCategory1165(Item item) {
        return category(item, OldTabs1192.V1_16_5);
    }

    /** The same for a mod of 1.15.2 or older. */
    @Nullable
    public static LegacyCreativeModeTab1192 getItemCategory1152(Item item) {
        return category(item, OldTabs1192.V1_15_2);
    }

    @Nullable
    private static LegacyCreativeModeTab1192 category(Item item, int version) {
        LegacyCreativeModeTab1192 own = ownCategory(item);
        return own != null || TAKEN_OUT.contains(item) ? own : OldTabs1192.of(item, version);
    }

    /** Items of the game a mod took out of their tab ({@code item.category = null}). */
    private static final java.util.Set<Item> TAKEN_OUT = ConcurrentHashMap.newKeySet();

    /** The tab a mod gave the item. What fills the tabs asks this one: the game's own items come from 1.21.1's tabs ({@link #addModernItems}). */
    @Nullable
    private static LegacyCreativeModeTab1192 ownCategory(Item item) {
        return item instanceof Category c ? c.legacyconnector$category() : ITEM_TABS.get(item);
    }

    /** {@code item.category = tab} (a 1.16 mod's registry helper wrote the field): the tab the item is listed in, as if its properties had named it. */
    public static void setItemCategory(Item item, @Nullable LegacyCreativeModeTab1192 tab) {
        if (tab == null) TAKEN_OUT.add(item);
        else TAKEN_OUT.remove(item);
        if (tab != null) {
            anyTab = true;
            hook();
        }
        if (item instanceof Category c) c.legacyconnector$setCategory(tab);
        else if (tab != null) ITEM_TABS.put(item, tab);
        else ITEM_TABS.remove(item);
    }

    // What a mod asks about any item, the game's own included; the layer itself, which fills the tabs, asks the methods without a version.

    public static Collection<?> creativeTabsAsked(Item item) {
        return tabsOf(item, OldTabs1192.V1_19_2);
    }

    public static Collection<?> creativeTabsAsked1165(Item item) {
        return tabsOf(item, OldTabs1192.V1_16_5);
    }

    public static Collection<?> creativeTabsAsked1152(Item item) {
        return tabsOf(item, OldTabs1192.V1_15_2);
    }

    public static boolean allowedInAsked(Item item, LegacyCreativeModeTab1192 tab) {
        return allowedIn(item, tab, OldTabs1192.V1_19_2);
    }

    public static boolean allowedInAsked1165(Item item, LegacyCreativeModeTab1192 tab) {
        return allowedIn(item, tab, OldTabs1192.V1_16_5);
    }

    public static boolean allowedInAsked1152(Item item, LegacyCreativeModeTab1192 tab) {
        return allowedIn(item, tab, OldTabs1192.V1_15_2);
    }

    public static void fillAsked(Item item, LegacyCreativeModeTab1192 tab, NonNullList<ItemStack> items) {
        fill(item, tab, items, OldTabs1192.V1_19_2);
    }

    public static void fillAsked1165(Item item, LegacyCreativeModeTab1192 tab, NonNullList<ItemStack> items) {
        fill(item, tab, items, OldTabs1192.V1_16_5);
    }

    public static void fillAsked1152(Item item, LegacyCreativeModeTab1192 tab, NonNullList<ItemStack> items) {
        fill(item, tab, items, OldTabs1192.V1_15_2);
    }

    /** The old tab of an item of the game no mod gave one; null for every other item, whose own answers count. */
    @Nullable
    private static LegacyCreativeModeTab1192 gamesTab(Item item, int version) {
        return ownCategory(item) != null || TAKEN_OUT.contains(item) ? null : OldTabs1192.of(item, version);
    }

    private static Collection<?> tabsOf(Item item, int version) {
        LegacyCreativeModeTab1192 tab = gamesTab(item, version);
        return tab != null ? Collections.singletonList(tab) : dispatchCreativeTabs(item);
    }

    private static boolean allowedIn(Item item, LegacyCreativeModeTab1192 tab, int version) {
        LegacyCreativeModeTab1192 own = gamesTab(item, version);
        return own != null ? tab == own || tab == LegacyCreativeModeTab1192.TAB_SEARCH : dispatchAllowedIn(item, tab);
    }

    private static void fill(Item item, LegacyCreativeModeTab1192 tab, NonNullList<ItemStack> items, int version) {
        if (gamesTab(item, version) == null) dispatchFill(item, tab, items);
        else if (allowedIn(item, tab, version)) stacks(item, tab, items);
    }

    /** Forge's {@code IForgeItem.getCreativeTabs()} default: the item's category, if it has one. */
    public static Collection<LegacyCreativeModeTab1192> getCreativeTabs(Item item) {
        LegacyCreativeModeTab1192 tab = ownCategory(item);
        return tab == null ? List.of() : Collections.singletonList(tab);
    }

    /** {@code Item.allowedIn(tab)} as Forge 1.19.2 had it: one of {@code getCreativeTabs()} (the mod's override counts), or the category or the search tab. */
    public static boolean allowedIn(Item item, LegacyCreativeModeTab1192 tab) {
        Collection<?> tabs = dispatchCreativeTabs(item);
        for (Object t : tabs) if (t == tab) return true;
        LegacyCreativeModeTab1192 category = ownCategory(item);
        return category != null && (tab == LegacyCreativeModeTab1192.TAB_SEARCH || tab == category);
    }

    /**
     * {@code super.fillItemCategory(tab, items)} from a mod's {@code Item} (the 1.19.2 bodies of {@code Item}, {@code BlockItem}, {@code PotionItem},
     * {@code TippedArrowItem}, {@code InstrumentItem} and {@code EnchantedBookItem}).
     */
    public static void fillItemCategory(Item item, LegacyCreativeModeTab1192 tab, NonNullList<ItemStack> items) {
        if (item instanceof net.minecraft.world.item.EnchantedBookItem) {
            // the game's own tabs have 1.21.1's books already
            if (!(tab instanceof LegacyCreativeModeTab1192.Vanilla) && tab.getEnchantmentCategories().length > 0) {
                org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.registries().lookup(net.minecraft.core.registries.Registries.ENCHANTMENT)
                        .ifPresent(all -> books(tab, all.listElements().toList(), items));
            }
            return;
        }
        if (dispatchAllowedIn(item, tab)) stacks(item, tab, items);
    }

    private static void stacks(Item item, LegacyCreativeModeTab1192 tab, NonNullList<ItemStack> items) {
        if (item instanceof BlockItem blockItem) {
            // a block item whose block never came (its registration was dropped: a left-out mod, an entry replaced by a stand-in) lists nothing;
            // 1.19.2 called the block's fill and would have failed the same way, but there such an item could not exist
            if (blockItem.getBlock() == null) return;
            dispatchBlockFill(blockItem.getBlock(), tab, items);
        } else if (item instanceof net.minecraft.world.item.PotionItem || item instanceof net.minecraft.world.item.TippedArrowItem) {
            // one stack per potion; arrows only of those that do something
            boolean arrow = item instanceof net.minecraft.world.item.TippedArrowItem;
            BuiltInRegistries.POTION.holders().forEach(potion -> {
                if (!arrow || !potion.value().getEffects().isEmpty()) items.add(net.minecraft.world.item.alchemy.PotionContents.createItemStack(item, potion));
            });
        } else if (item instanceof net.minecraft.world.item.InstrumentItem) {
            // a goat horn per instrument of the item's tag, whatever the item is, as 1.19.2 had it
            BuiltInRegistries.INSTRUMENT.getTagOrEmpty(Instruments.of(item))
                    .forEach(instrument -> items.add(net.minecraft.world.item.InstrumentItem.create(net.minecraft.world.item.Items.GOAT_HORN, instrument)));
        } else {
            items.add(new ItemStack(item));
        }
    }

    /** The enchanted books of a mod's tab: one of the highest level for every enchantment of a kind the tab named, whatever its items are. */
    static void books(LegacyCreativeModeTab1192 tab, Iterable<? extends net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment>> enchantments,
            NonNullList<ItemStack> items) {
        for (var enchantment : enchantments) {
            var old = org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantment.of(enchantment);
            if (old == null || !tab.hasEnchantmentCategory(old.category)) continue;
            items.add(net.minecraft.world.item.EnchantedBookItem.createForEnchantment(
                    new net.minecraft.world.item.enchantment.EnchantmentInstance(enchantment, enchantment.value().getMaxLevel())));
        }
    }

    /** {@code InstrumentItem}'s private tag; looked up when the first such item is listed. */
    private static final class Instruments {
        private static final java.lang.invoke.VarHandle TAG;

        static {
            try {
                TAG = java.lang.invoke.MethodHandles.privateLookupIn(net.minecraft.world.item.InstrumentItem.class, java.lang.invoke.MethodHandles.lookup())
                        .findVarHandle(net.minecraft.world.item.InstrumentItem.class, "instruments", net.minecraft.tags.TagKey.class);
            } catch (ReflectiveOperationException e) {
                throw new ExceptionInInitializerError(e);
            }
        }

        @SuppressWarnings("unchecked")
        private static net.minecraft.tags.TagKey<net.minecraft.world.item.Instrument> of(Item item) {
            return (net.minecraft.tags.TagKey<net.minecraft.world.item.Instrument>) TAG.get((net.minecraft.world.item.InstrumentItem) item);
        }
    }

    /** {@code Block.fillItemCategory(tab, items)}: the block's item stack. */
    public static void fillItemCategory(Block block, LegacyCreativeModeTab1192 tab, NonNullList<ItemStack> items) {
        items.add(new ItemStack(block));
    }

    // ------------------------------------------------------------------ the mod's own overrides

    private record Overrides(@Nullable MethodHandle fill, @Nullable MethodHandle allowedIn, @Nullable MethodHandle creativeTabs) {}

    private static final Map<Class<?>, Overrides> OVERRIDES = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Optional<MethodHandle>> BLOCK_FILL = new ConcurrentHashMap<>();
    private static final java.util.Set<Class<?>> UNLISTABLE = ConcurrentHashMap.newKeySet();

    private static Overrides overrides(Class<?> c) {
        return OVERRIDES.computeIfAbsent(c, k -> {
            MethodHandle allowed = find(k, "allowedIn", 1);
            if (allowed == null) allowed = find(k, "allowdedIn", 1);
            return new Overrides(find(k, "fillItemCategory", 2), allowed, find(k, "getCreativeTabs", 0));
        });
    }

    /** The method a mod class (not Minecraft's) declares with that name and the old tab signature, nearest first. */
    @Nullable
    static MethodHandle find(Class<?> c, String name, int params) {
        for (Class<?> k = c; k != null && k != Item.class && k != Block.class && k != Object.class; k = k.getSuperclass()) {
            Method[] declared;
            try {
                declared = Declared.methods(k);
            } catch (RuntimeException | LinkageError e) {
                // a class with a client-only method (an item colour handler) cannot list its methods on a dedicated server: the dist cleaner refuses
                // the client class its signature names. The one method asked for resolves alone.
                if (UNLISTABLE.add(k)) LOG.debug("1.19.2 creative tabs: cannot list the methods of {}: {}", k.getName(), e.toString());
                MethodHandle own = OwnMethods1201.resolved(k, name, switch (name) {
                    case "fillItemCategory" -> MethodType.methodType(void.class, LegacyCreativeModeTab1192.class, NonNullList.class);
                    case "allowedIn", "allowdedIn" -> MethodType.methodType(boolean.class, LegacyCreativeModeTab1192.class);
                    default -> MethodType.methodType(Collection.class);
                });
                if (own != null) return own;
                continue;
            }
            for (Method m : declared) {
                if (!m.getName().equals(name) || m.getParameterCount() != params || m.isBridge()) continue;
                Class<?>[] p = m.getParameterTypes();
                boolean ok = switch (name) {
                    case "fillItemCategory" -> p[0].getName().equals(TAB) && p[1] == NonNullList.class;
                    case "allowedIn", "allowdedIn" -> p[0].getName().equals(TAB) && m.getReturnType() == boolean.class;
                    default -> Collection.class.isAssignableFrom(m.getReturnType());
                };
                if (!ok) continue;
                try {
                    m.setAccessible(true);
                    return MethodHandles.lookup().unreflect(m);
                } catch (IllegalAccessException | RuntimeException e) {
                    LOG.debug("1.19.2 creative tabs: cannot call {}.{}: {}", k.getName(), name, e.toString());
                    return null;
                }
            }
        }
        return null;
    }

    /** {@code item.fillItemCategory(tab, items)}: the mod's override, else the 1.19.2 default. */
    public static void dispatchFill(Item item, LegacyCreativeModeTab1192 tab, NonNullList<ItemStack> items) {
        MethodHandle m = overrides(item.getClass()).fill();
        if (m == null) {
            fillItemCategory(item, tab, items);
            return;
        }
        invoke(m, item, tab, items);
    }

    public static boolean dispatchAllowedIn(Item item, LegacyCreativeModeTab1192 tab) {
        MethodHandle m = overrides(item.getClass()).allowedIn();
        if (m == null) return allowedIn(item, tab);
        Object r = invoke(m, item, tab);
        return r instanceof Boolean b && b;
    }

    public static Collection<?> dispatchCreativeTabs(Item item) {
        MethodHandle m = overrides(item.getClass()).creativeTabs();
        if (m == null) return getCreativeTabs(item);
        Object r = invoke(m, item);
        return r instanceof Collection<?> c ? c : List.of();
    }

    public static void dispatchBlockFill(Block block, LegacyCreativeModeTab1192 tab, NonNullList<ItemStack> items) {
        MethodHandle m = BLOCK_FILL.computeIfAbsent(block.getClass(), k -> Optional.ofNullable(find(k, "fillItemCategory", 2))).orElse(null);
        if (m == null) fillItemCategory(block, tab, items);
        else invoke(m, block, tab, items);
    }

    private static Object invoke(MethodHandle m, Object receiver, Object... args) {
        return OwnMethods1201.invoke(m, receiver, args);
    }

    // ------------------------------------------------------------------ the tab side

    /** The namespace of the mod being constructed (a tab is a static field of the mod's classes, made while its mod loads). */
    @Nullable
    static String activeNamespace() {
        try {
            String ns = ModLoadingContext.get().getActiveNamespace();
            return ns == null || ns.equals("minecraft") ? null : ns;
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    static void created(LegacyCreativeModeTab1192 tab) {
        anyTab = true;
        TABS.add(tab);
        hook();
        if (registryDone) LOG.warn("1.19.2 creative tab {} was made after the creative tabs were registered: its items are shown in Ingredients", tab.getLabel());
    }

    /** The 1.19.2 {@code CreativeModeTab.fillItemList}: every registered item adds what it shows in this tab. */
    static void fillDefault(LegacyCreativeModeTab1192 tab, NonNullList<ItemStack> items) {
        for (Item item : BuiltInRegistries.ITEM) {
            if (item == net.minecraft.world.item.Items.AIR) continue;
            try {
                dispatchFill(item, tab, items);
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("1.19.2 creative tab {}: {} failed to list its stacks: {}", tab.langId, BuiltInRegistries.ITEM.getKey(item), e.toString());
            }
        }
    }

    /**
     * Adds what the 1.21.1 tab {@code key} shows (the search tab: everything) that no 1.19.2 mod placed in a tab, so not listed by the legacy tab's own
     * items: vanilla's and native mods' items. The tab's contents are built first when nothing has built them yet (vanilla builds them when the creative
     * screen opens; a mod may walk the tabs earlier, as a recipe viewer does when the player joins).
     */
    static void addModernItems(ResourceKey<CreativeModeTab> key, NonNullList<ItemStack> items) {
        CreativeModeTab tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(key);
        if (tab == null) return;
        boolean search = key.equals(CreativeModeTabs.SEARCH);
        java.util.Collection<ItemStack> shown = search ? tab.getSearchTabDisplayItems() : tab.getDisplayItems();
        if (shown.isEmpty()) {
            try {
                CreativeModeTabs.tryRebuildTabContents(AbstractGaps1192.enabledFeatures(null), false,
                        org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.registries());
            } catch (RuntimeException e) {
                LOG.debug("1.19.2 creative tab {}: 1.21.1 contents not built ({})", key.location(), e.toString());
                return;
            }
            shown = search ? tab.getSearchTabDisplayItems() : tab.getDisplayItems();
        }
        for (ItemStack s : shown) {
            if (!s.isEmpty() && ownCategory(s.getItem()) == null) items.add(s.copy());
        }
    }

    /** The id a mod's tab is registered with: {@code <mod>:<label in lower case>}, made unique. */
    static ResourceLocation tabId(@Nullable String owner, String label, Set<ResourceLocation> taken) {
        String ns = owner == null || !ResourceLocation.isValidNamespace(owner) ? "legacyconnector" : owner;
        String path = sanitize(label);
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(ns, path);
        for (int i = 2; taken.contains(id); i++) id = ResourceLocation.fromNamespaceAndPath(ns, path + "_" + i);
        taken.add(id);
        return id;
    }

    static String sanitize(String label) {
        String s = label == null ? "" : label.toLowerCase(Locale.ROOT);
        StringBuilder b = new StringBuilder(s.length());
        for (char c : s.toCharArray()) b.append(ResourceLocation.validPathChar(c) ? c : '_');
        return b.isEmpty() ? "tab" : b.toString();
    }

    /** Adds the listeners on Legacy Connector's mod bus the first time a 1.19.2 tab or tabbed item appears. */
    static void hook() {
        if (hooked) return;
        synchronized (Tabs1192.class) {
            if (hooked) return;
            hooked = true;
            IEventBus bus = null;
            try {
                ModList list = ModList.get();
                if (list != null) bus = list.getModContainerById("legacyconnector").map(ModContainer::getEventBus).orElse(null);
            } catch (RuntimeException | LinkageError e) {
                LOG.debug("1.19.2 creative tabs: no mod bus ({})", e.toString());
            }
            if (bus == null) return;   // unit tests, tools
            bus.addListener(Tabs1192::onRegister);
            bus.addListener(Tabs1192::onBuildContents);
        }
    }

    static void onRegister(RegisterEvent event) {
        if (!event.getRegistryKey().equals(Registries.CREATIVE_MODE_TAB)) return;
        Set<ResourceLocation> taken = new HashSet<>();
        List<LegacyCreativeModeTab1192> tabs;
        synchronized (TABS) {
            tabs = new ArrayList<>(TABS);
        }
        for (LegacyCreativeModeTab1192 tab : tabs) {
            if (tab.modern != null) continue;
            ResourceLocation id = tab.ownId != null && taken.add(tab.ownId) ? tab.ownId : tabId(tab.owner, tab.langId, taken);
            event.register(Registries.CREATIVE_MODE_TAB, id, () -> {
                tab.modern = build(tab, id, FMLEnvironment.dist.isClient());
                return tab.modern;
            });
        }
        registryDone = true;
    }

    /**
     * The 1.21.1 tab of a 1.19.2 one. Old Minecraft asked a tab for its title, icon and panel on the client only (a mod's answer may use client classes), so
     * nothing of the mod's tab is called here on a dedicated server: the title is made from the label. On the client the title is asked when it is drawn.
     */
    static CreativeModeTab build(LegacyCreativeModeTab1192 tab, ResourceLocation id, boolean client) {
        Component fallback = Component.translatable("itemGroup." + tab.langId);
        Component title = client ? new org.kylebeep.legacyconnector.core.LiveTitle(fallback, tab::getDisplayName) : fallback;
        CreativeModeTab.Builder b = CreativeModeTab.builder().title(title).icon(() -> icon(tab))
                .displayItems((params, output) -> {
                    List<ItemStack> listing = new ArrayList<>();
                    for (ItemStack stack : contents(tab, listing)) output.accept(stack);
                    org.kylebeep.legacyconnector.core.CreativeGaps.listed(id, listing);
                });
        if (client) look(tab, b);
        return b.build();
    }

    /** The tab's icon; a tab whose method fails shows none. */
    private static ItemStack icon(LegacyCreativeModeTab1192 tab) {
        try {
            ItemStack stack = tab.getIconItem();
            return stack == null ? ItemStack.EMPTY : stack;
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("1.19.2 creative tab {} has no icon: {}", tab.langId, e.toString());
            return ItemStack.EMPTY;
        }
    }

    /** The panel as the tab's own methods describe it (Forge's getters, which a mod's tab overrides): search bar, image, title, scroll bar, colours. */
    static void look(LegacyCreativeModeTab1192 tab, CreativeModeTab.Builder b) {
        try {
            if (tab.hasSearchBar()) b.withSearchBar(tab.getSearchbarWidth());
            b.withSlotColor(tab.getSlotColor());
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Creative tab {}: its search bar or slot colour is not used: {}", tab.getLabel(), e.toString());
        }
        org.kylebeep.legacyconnector.core.CreativeTabLook.apply(b, tab.getLabel(), new org.kylebeep.legacyconnector.core.CreativeTabLook.Look() {
            @Override
            public String background() {
                return tab.getBackgroundImage().toString();
            }

            @Override
            public boolean title() {
                return tab.showTitle();
            }

            @Override
            public boolean scrollBar() {
                return tab.canScroll();
            }

            @Override
            public int titleColor() {
                return tab.getLabelColor();
            }
        });
    }

    /** The stacks of a legacy tab: its {@code fillItemList}, one of each stack, count 1, as a 1.21.1 tab accepts them. */
    static List<ItemStack> contents(LegacyCreativeModeTab1192 tab) {
        return contents(tab, null);
    }

    /** {@code listing} (or null) receives the same stacks with the empty ones the mod listed (a blank slot, see CreativeGaps). */
    static List<ItemStack> contents(LegacyCreativeModeTab1192 tab, @Nullable List<ItemStack> listing) {
        NonNullList<ItemStack> list = NonNullList.create();
        try {
            tab.fillItemList(list);
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("1.19.2 creative tab {} failed to list its items: {}", tab.langId, e.toString());
        }
        Set<ItemStack> seen = ItemStackLinkedSet.createTypeAndComponentsSet();
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack s : list) {
            if (s == null || s.isEmpty()) {
                if (listing != null) listing.add(ItemStack.EMPTY);
                continue;
            }
            ItemStack one = s.copyWithCount(1);
            if (!seen.add(one)) continue;
            out.add(one);
            if (listing != null) listing.add(one);
        }
        return out;
    }

    /** Items whose tab is a vanilla one join the 1.21.1 tab that took its content; a mod tab that could not be registered goes to Ingredients. */
    static void onBuildContents(BuildCreativeModeTabContentsEvent event) {
        ResourceKey<CreativeModeTab> key = event.getTabKey();
        List<LegacyCreativeModeTab1192> sources = new ArrayList<>();
        for (LegacyCreativeModeTab1192 t : LegacyCreativeModeTab1192.TABS) {
            if (t instanceof LegacyCreativeModeTab1192.Vanilla && key.equals(t.modernKey()) && t != LegacyCreativeModeTab1192.TAB_SEARCH
                    && t != LegacyCreativeModeTab1192.TAB_HOTBAR && t != LegacyCreativeModeTab1192.TAB_INVENTORY && !sources.contains(t)) sources.add(t);
        }
        if (key.equals(CreativeModeTabs.INGREDIENTS)) {
            synchronized (TABS) {
                for (LegacyCreativeModeTab1192 t : TABS) if (t.modern == null) sources.add(t);
            }
        }
        for (LegacyCreativeModeTab1192 source : sources) {
            List<ItemStack> stacks;
            if (source instanceof LegacyCreativeModeTab1192.Vanilla) {
                // only the mods' items: vanilla's own are already in the 1.21.1 tab
                NonNullList<ItemStack> list = NonNullList.create();
                for (Item item : BuiltInRegistries.ITEM) {
                    ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
                    if (id == null || id.getNamespace().equals("minecraft")) continue;
                    try {
                        dispatchFill(item, source, list);
                    } catch (RuntimeException | LinkageError e) {
                        LOG.warn("1.19.2 creative tab {}: {} failed to list its stacks: {}", source.langId, id, e.toString());
                    }
                }
                stacks = new ArrayList<>();
                Set<ItemStack> seen = ItemStackLinkedSet.createTypeAndComponentsSet();
                for (ItemStack s : list) if (!s.isEmpty() && seen.add(s.copyWithCount(1))) stacks.add(s.copyWithCount(1));
            } else {
                stacks = contents(source);
            }
            for (ItemStack s : stacks) {
                if (!event.getParentEntries().contains(s) && !event.getSearchEntries().contains(s)) event.accept(s);
            }
        }
        LegacyCreativeModeTab1192 vanilla = null;
        for (LegacyCreativeModeTab1192 t : sources) if (t instanceof LegacyCreativeModeTab1192.Vanilla) { vanilla = t; break; }
        if (vanilla != null) putBackFills(event, vanilla);
    }

    private static final Map<Class<?>, Optional<MethodHandle>> PUT_BACK_FILL = new ConcurrentHashMap<>();

    /**
     * Minecraft item classes whose 1.19.2 {@code fillItemCategory} the layer put back for legacy injections ({@code LegacyEnchantedBookFillMixin}): the
     * stacks 1.21.1 lists for such an item in this tab go through it, as 1.19.2 built the tab; what the injections remove leaves the tab, what they add
     * joins it.
     */
    static void putBackFills(BuildCreativeModeTabContentsEvent event, LegacyCreativeModeTab1192 tab) {
        Map<Item, List<ItemStack>> byItem = new java.util.LinkedHashMap<>();
        java.util.Set<ItemStack> all = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (var entries : List.of(event.getParentEntries(), event.getSearchEntries())) {
            for (ItemStack s : entries) {
                if (putBackFill(s.getItem().getClass()) == null || !all.add(s)) continue;
                byItem.computeIfAbsent(s.getItem(), k -> new ArrayList<>()).add(s);
            }
        }
        for (Map.Entry<Item, List<ItemStack>> e : byItem.entrySet()) {
            NonNullList<ItemStack> list = NonNullList.create();
            list.addAll(e.getValue());
            invoke(putBackFill(e.getKey().getClass()), e.getKey(), tab, list);
            java.util.Set<ItemStack> kept = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            kept.addAll(list);
            for (ItemStack s : e.getValue()) if (!kept.contains(s)) event.remove(s, CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
            for (ItemStack s : list) if (!all.contains(s) && !s.isEmpty() && !event.getParentEntries().contains(s)) event.accept(s);
        }
    }

    @Nullable
    private static MethodHandle putBackFill(Class<?> c) {
        return PUT_BACK_FILL.computeIfAbsent(c, k -> {
            for (Class<?> x = k; x != null && x != Item.class; x = x.getSuperclass()) {
                if (!x.getName().startsWith("net.minecraft.")) continue;
                for (Method m : Declared.methods(x)) {
                    if (!m.getName().equals("fillItemCategory") || m.getParameterCount() != 2) continue;
                    Class<?>[] p = m.getParameterTypes();
                    if (!p[0].getName().equals(TAB) || p[1] != NonNullList.class) continue;
                    try {
                        m.setAccessible(true);
                        return Optional.of(MethodHandles.lookup().unreflect(m));
                    } catch (IllegalAccessException | RuntimeException ex) {
                        return Optional.empty();
                    }
                }
            }
            return Optional.empty();
        }).orElse(null);
    }
}
