package legacyconnector.v1_7_10.codechicken.nei;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_7_10.codechicken.lib.config.ConfigFile;
import legacyconnector.v1_7_10.codechicken.lib.config.ConfigTag;
import legacyconnector.v1_7_10.codechicken.lib.config.ConfigTagParent;
import legacyconnector.v1_7_10.codechicken.nei.config.ConfigSet;
import legacyconnector.v1_7_10.codechicken.nei.config.OptionList;

/** NEI's client settings: the key bindings mods registered (the overlay is the recipe viewer's, whose state is NEI's here). */
public class NEIClientConfig {
    /** NEI's logger (GTNH's NEI keeps one here; its addons log through it). */
    public static final org.apache.logging.log4j.Logger logger = org.apache.logging.log4j.LogManager.getLogger("NotEnoughItems");

    public static final Map<String, Integer> keyBindings = new HashMap<>();

    static {
        // NEI's own defaults (LWJGL 2 key codes R and U): recipe handlers compare the key a recipe page gets with these to open the
        // recipes or uses of what is under the mouse (Thermal Expansion's tanks)
        keyBindings.put("gui.recipe", 19);
        keyBindings.put("gui.usage", 22);
        keyBindings.put("gui.search", 33); // F
        keyBindings.put("gui.next_tooltip", 44); // Z
        // the rest of the later NEI's list, for a mod that asks whether such a key is held
        keyBindings.putAll(Map.ofEntries(Map.entry("recipe.back", 14), Map.entry("gui.overlay", 31), Map.entry("gui.hide", 24), Map.entry("gui.prev", 201),
                Map.entry("gui.next", 209), Map.entry("gui.getprevioussearch", 200), Map.entry("gui.getnextsearch", 208), Map.entry("gui.enchant", 45),
                Map.entry("gui.potion", 25), Map.entry("gui.craft_items", 46), Map.entry("recipe.prev_machine", 200), Map.entry("recipe.next_machine", 208),
                Map.entry("recipe.prev_recipe", 203), Map.entry("recipe.next_recipe", 205), Map.entry("bookmark.add", 30), Map.entry("bookmark.favorite", 33),
                Map.entry("bookmark.favorite_item", 33), Map.entry("bookmark.remove_recipe", 30), Map.entry("bookmark.pull_items", 47),
                Map.entry("bookmark.chat_link", 38), Map.entry("bookmark.open_crafting_tree", 20), Map.entry("bookmark.hide", 48),
                Map.entry("itemzoom.toggle", 44), Map.entry("copy.name", 46), Map.entry("copy.oredict", 32), Map.entry("copy.identifier", 45)));
    }

    /** The names the later NEI gave three keys; it knows them under both. */
    private static final Map<String, String> OTHER_NAME = Map.of("gui.recipe", "recipe.recipe", "recipe.recipe", "gui.recipe", "gui.usage", "recipe.usage",
            "recipe.usage", "gui.usage", "gui.hide_bookmarks", "bookmark.hide");

    public static int getKeyBinding(String name) {
        Integer key = keyBindings.get(name);
        if (key == null && name != null && OTHER_NAME.containsKey(name)) key = keyBindings.get(OTHER_NAME.get(name));
        return key == null ? 0 : key;
    }

    /** Whether the key of that name is held with exactly the control, shift and alt keys its number asks for (the later NEI adds them to it as bits). */
    public static boolean isKeyHashDown(String name) {
        return keyDown(getKeyBinding(name) & 0xFFFFFF, getKeyBinding(name));
    }

    /** The key of that name for a text: the modifiers its number asks for and the given ones, and a mouse button. Null when it has none. */
    public static String getKeyName(String name, int modifiers, int mouseButton) {
        int hash = getKeyBinding(name), key = hash & 0xFFFFFF;
        if (key == 0 && mouseButton == Integer.MIN_VALUE) return null;
        java.util.StringJoiner text = new java.util.StringJoiner(" + ");
        int held = hash | modifiers | modifierOf(key);
        if ((held & 1 << 25) != 0) text.add("Ctrl");
        if ((held & 1 << 26) != 0) text.add("Shift");
        if ((held & 1 << 27) != 0) text.add("Alt");
        if (key != 0 && modifierOf(key) == 0) text.add(legacyconnector.v1_7_10.org.lwjgl.input.Keyboard.getKeyName(key));
        if (mouseButton == 0) text.add("Left click");
        else if (mouseButton == 1) text.add("Right click");
        return text.toString();
    }

    /** The bit of a key that is a modifier itself, 0 for any other. */
    static int modifierOf(int key) {
        return switch (key) {
            case 29, 157, 219, 220 -> 1 << 25; // control, and the command key of a Mac
            case 42, 54 -> 1 << 26;
            case 56, 184 -> 1 << 27;
            default -> 0;
        };
    }

    private static boolean keyDown(int key, int hash) {
        if (modifierOf(key) != 0) return legacyconnector.v1_7_10.org.lwjgl.input.Keyboard.isKeyDown(key); // the key is its own modifier
        return key > 0 && key < 256 && legacyconnector.v1_7_10.org.lwjgl.input.Keyboard.isKeyDown(key) && ((hash & 1 << 25) != 0) == NEIClientUtils.controlKey()
                && ((hash & 1 << 26) != 0) == NEIClientUtils.shiftKey() && ((hash & 1 << 27) != 0) == NEIClientUtils.altKey();
    }

    public static boolean isBookmarkPanelHidden() {
        return true;
    }

    public static void addKeyBinding(String name, int defaultKey) {
        keyBindings.putIfAbsent(name, defaultKey);
    }

    /** NEI's settings: {@code config/NEI/client.cfg} and {@code saves/NEI/client.dat} of the game folder. Mods keep settings of their own in it. */
    public static ConfigSet global = openGlobal();
    /**
     * NEI's settings of the open world, which override the global ones. Nothing here has settings by world (the recipe viewers keep none and there
     * is no options screen to make one), so this is the global set and never null, where NEI's was null outside a world.
     */
    public static ConfigSet world = global;

    static {
        // NEI's defaults of the settings the classes here read
        global.config.getTag("inventory.searchmode").getIntValue(1);
        global.config.getTag("inventory.layoutstyle").getIntValue(0);
        OptionList.setOptionList(new OptionList("nei.options") {
            @Override
            public ConfigSet globalConfigSet() {
                return global;
            }

            @Override
            public ConfigSet worldConfigSet() {
                return world;
            }

            @Override
            public OptionList configBase() {
                return this;
            }
        });
    }

    private static ConfigSet openGlobal() {
        java.nio.file.Path game = null;
        try {
            game = net.neoforged.fml.loading.FMLPaths.GAMEDIR.get();
        } catch (RuntimeException | LinkageError e) {
            // no game folder (a test)
        }
        if (game != null) {
            try {
                return new ConfigSet(game.resolve("saves/NEI/client.dat").toFile(), new ConfigFile(game.resolve("config/NEI/client.cfg").toFile()));
            } catch (RuntimeException e) {
                logger.error("Could not open NEI's settings, they are not kept", e);
            }
        }
        return new ConfigSet(null, new ConfigTagParent() {
            @Override
            public void saveConfig() {
            }

            @Override
            public String getNameQualifier() {
                return "";
            }
        });
    }

    /** The page mods add their options to ({@code API.addOption}). */
    public static OptionList getOptionList() {
        return OptionList.getOptionList("nei.options");
    }

    /** The tag of a setting, made when there is none. */
    public static ConfigTag getSetting(String name) {
        synchronized (global) {
            return global.config.getTag(name);
        }
    }

    /** The value of a setting, null when it has none (NEI threw for the settings nobody had given a default). */
    private static String value(String name) {
        synchronized (global) {
            ConfigTag tag = global.config.getTag(name, false);
            return tag == null ? null : tag.value;
        }
    }

    public static int getLayoutStyle() {
        return getIntSetting("inventory.layoutstyle");
    }

    /** How many items NEI's panel handed out by a click, 0 for a whole stack. For this session: the viewers have an amount of their own. */
    private static volatile int itemQuantity;
    private static volatile String searchExpression = "";

    public static int getItemQuantity() {
        return itemQuantity;
    }

    static void mcc$itemQuantity(int quantity) {
        itemQuantity = quantity;
    }

    /** The text last searched for through NEI. The recipe viewer keeps its search text itself, NEI's world file is not written. */
    public static String getSearchExpression() {
        return searchExpression;
    }

    public static void setSearchExpression(String expression) {
        searchExpression = expression;
    }

    public static boolean getBooleanSetting(String name) {
        return "true".equalsIgnoreCase(value(name)) || "yes".equalsIgnoreCase(value(name));
    }

    public static void setBooleanSetting(String name, boolean value) {
        synchronized (global) {
            getSetting(name).setBooleanValue(value);
        }
    }

    public static boolean isMouseScrollTransferEnabled() {
        return !getBooleanSetting("inventory.disableMouseScrollTransfer");
    }

    public static int getIntSetting(String name) {
        try {
            String value = value(name);
            return value == null ? 0 : Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public static void setIntSetting(String name, int value) {
        synchronized (global) {
            getSetting(name).setIntValue(value);
        }
    }

    /** Whether the player has switched the recipe viewer's list off (or there is no viewer yet). Not whether a screen shows it now: NEI's was a setting. */
    public static boolean isHidden() {
        var viewer = org.kylebeep.legacyconnector.compat.nei.NeiBridge.viewer;
        return viewer == null || !viewer.listOn();
    }

    /** NEI is there as long as a recipe viewer stands in for it. */
    public static boolean isEnabled() {
        return org.kylebeep.legacyconnector.compat.nei.NeiBridge.viewer != null;
    }

    /** The viewer gives items itself where it may; NEI's own cheat mode there is not. */
    public static boolean canCheatItem(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
        return false;
    }

    public static boolean hasSMPCounterPart() {
        return false;
    }

    public static String getKeyName(String name) {
        return getKeyName(name, 0);
    }

    /** Null for a key that is not set, whatever modifiers are given. */
    public static String getKeyName(String name, int modifiers) {
        return getKeyBinding(name) == 0 ? null : getKeyName(name, modifiers, Integer.MIN_VALUE);
    }

    public static boolean ignorePotionOverlap() {
        return getBooleanSetting("inventory.bookmarks.ignorePotionOverlap");
    }

    public static boolean showCycledIngredientsTooltip() {
        return getBooleanSetting("inventory.guirecipe.cycledIngredientsTooltip");
    }
}
