package legacyconnector.v1_7_10.net.minecraft.client.settings;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.KeyMapping;
import org.kylebeep.legacyconnector.v1_7_10.client.KeyCodes;

/**
 * A 1.7.10 key binding, backed by a modern {@link KeyMapping} (registered with the controls screen when the mod
 * registers it through {@code ClientRegistry.registerKeyBinding}). The key code is an LWJGL 2 one.
 */
public class KeyBinding implements Comparable<KeyBinding> {
    private static final List<KeyBinding> ALL = new ArrayList<>();
    /** Every binding made, vanilla and mods' (1.7.10 kept them for the controls screen and the key-code lookup). */
    public static final List keybindArray = new ArrayList();
    /** The categories of all bindings. */
    private static final java.util.Set keybindSet = new java.util.HashSet();
    /** Key code to binding, as 1.7.10 kept it (HBM looks up which binding owns a key to resolve overlaps). */
    public static final legacyconnector.v1_7_10.net.minecraft.util.IntHashMap hash = new legacyconnector.v1_7_10.net.minecraft.util.IntHashMap();

    private final String description;
    private final String category;
    // not named keyCode: that name is the legacy public field, a phantom read through mcc$get$keyCode
    private int mcc$code;
    private final int keyCodeDefault;
    private KeyMapping modern;
    /** A wrapper over a mapping the game already lists: never registered again. */
    private boolean mcc$fromGame;

    public KeyBinding(String description, int keyCode, String category) {
        this.description = description;
        this.mcc$code = keyCode;
        this.keyCodeDefault = keyCode;
        this.category = category;
        mcc$listed(this);
    }

    /** 1.6.4's constructor (no category): the binding is listed under the miscellaneous controls. */
    public KeyBinding(String description, int keyCode) {
        this(description, keyCode, "key.categories.misc");
    }

    private static synchronized void mcc$listed(KeyBinding key) {
        keybindArray.add(key);
        keybindSet.add(key.category);
        hash.addKey(key.mcc$code, key);
    }

    /** Phantom: the legacy public field {@code keyCode}, the bound key. */
    @Deprecated
    public int keyCode;
    /** Phantom: the legacy public field {@code pressed}, whether the key is down. */
    @Deprecated
    public boolean pressed;
    /** Phantom: the legacy public field {@code keyDescription}. */
    @Deprecated
    public String keyDescription;

    public static int mcc$get$keyCode(KeyBinding key) {
        return key.getKeyCode();
    }

    public static void mcc$set$keyCode(KeyBinding key, int code) {
        key.setKeyCode(code);
    }

    public static boolean mcc$get$pressed(KeyBinding key) {
        return key.getIsKeyPressed();
    }

    /** A write holds the modern mapping down or lets it go (radial-menu mods press another binding so), as 1.7.10's field did until the next key event. */
    public static void mcc$set$pressed(KeyBinding key, boolean pressed) {
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return;
        key.mcc$modern().setDown(pressed);
    }

    /** Phantom: the legacy field {@code pressTime}, presses not yet taken by {@link #isPressed} (the modern mapping's click count). */
    @Deprecated
    public int pressTime;

    public static int mcc$get$pressTime(KeyBinding key) {
        if (key.modern == null) return 0;
        try {
            return org.kylebeep.legacyconnector.core.input.KeyRepeats.presses(key.modern);
        } catch (RuntimeException | LinkageError e) {
            return 0;
        }
    }

    public static void mcc$set$pressTime(KeyBinding key, int value) {
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return;
        try {
            org.kylebeep.legacyconnector.core.input.KeyRepeats.set(key.mcc$modern(), value);
        } catch (RuntimeException | LinkageError e) {
            // no client mapping
        }
    }

    /** 1.7.10's private {@code unpressKey()} (mods reach it by reflection): no pending presses, not held. */
    private void unpressKey() {
        mcc$set$pressTime(this, 0);
        mcc$set$pressed(this, false);
    }

    public static String mcc$get$keyDescription(KeyBinding key) {
        return key.getKeyDescription();
    }

    /** A binding over an existing modern mapping (vanilla's). */
    public KeyBinding(KeyMapping existing) {
        this.description = existing.getName();
        this.category = existing.getCategory();
        this.mcc$code = mcc$legacyCode(existing.getKey());
        this.keyCodeDefault = mcc$legacyCode(existing.getDefaultKey());
        this.modern = existing;
        this.mcc$fromGame = true;
        synchronized (KeyBinding.class) {
            USED_NAMES.add(existing.getName()); // a mod's own binding under a game binding's name gets another name
        }
        mcc$listed(this);
    }

    /** Whether this is a key of the game's own, not one a mod made. */
    public boolean mcc$ofGame() {
        return mcc$fromGame;
    }

    /** A key of the game that has no mapping to stand for (no client). */
    static KeyBinding mcc$gameKey(String description) {
        KeyBinding key = new KeyBinding(description, 0, "key.categories.misc");
        key.mcc$fromGame = true;
        return key;
    }

    public static synchronized List<KeyBinding> mcc$registered() {
        return new ArrayList<>(ALL);
    }

    public static synchronized int mcc$registeredCount() {
        return ALL.size();
    }

    public static synchronized void mcc$register(KeyBinding key) {
        // a game binding registered again was written to options.txt twice, which the early loading window cannot read (#393)
        if (key.mcc$fromGame || ALL.contains(key)) return;
        ALL.add(key);
        if (mappingsCollected) addLate(key);
    }

    /** Whether the game already collected the key mappings (RegisterKeyMappingsEvent): later bindings join the options directly. */
    private static boolean mappingsCollected;

    public static synchronized void mcc$mappingsCollected() {
        mappingsCollected = true;
    }

    /**
     * A binding registered after the game collected the key mappings (DragonAPI's KeybindHandler registers ChromatiCraft's from
     * the client proxy) is added to the options as 1.7.10's ClientRegistry did, with its saved key read back.
     */
    private static void addLate(KeyBinding key) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc == null || mc.options == null) return;
        org.kylebeep.legacyconnector.core.client.OptionsFile.addKey(mc.options, key.mcc$modern());
    }

    /** The modern mapping, created on first use. */
    public synchronized KeyMapping mcc$modern() {
        if (modern == null) {
            // 1.7.10 stored mouse buttons as -100 + button (middle click -98)
            modern = org.kylebeep.legacyconnector.core.input.MouseButtons.fromLegacyBinding(mcc$code) >= 0
                    ? new KeyMapping(uniqueName(description), com.mojang.blaze3d.platform.InputConstants.Type.MOUSE, mcc$code + 100, category)
                    : new KeyMapping(uniqueName(description), com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM, KeyCodes.toGlfw(mcc$code), category);
            org.kylebeep.legacyconnector.core.input.OptionKeyNames.hosted(modern); // a native mod's key of the same name keeps its line in options.txt
        }
        return modern;
    }

    private static final java.util.Set<String> USED_NAMES = new java.util.HashSet<>();

    /**
     * Options are saved by key name, and a duplicate name makes the options file unreadable (the early loading window
     * collects it into a map and aborts). Legacy mods may register several bindings under one description (JourneyMap's minimap type).
     */
    private static synchronized String uniqueName(String name) {
        String candidate = name;
        for (int i = 2; !USED_NAMES.add(candidate); i++) candidate = name + "." + i;
        return candidate;
    }

    public boolean getIsKeyPressed() {
        return modern != null && modern.isDown();
    }

    public boolean isPressed() {
        return modern != null && org.kylebeep.legacyconnector.core.input.KeyRepeats.consume(modern);
    }

    public String getKeyDescription() {
        return description;
    }

    public String getKeyCategory() {
        return category;
    }

    /** The bound key in 1.7.10 codes: what the player set in the controls screen once the modern mapping exists. */
    public int getKeyCode() {
        KeyMapping m = modern;
        if (m == null) return mcc$code;
        return mcc$legacyCode(m.getKey());
    }

    /** A modern key in 1.7.10 codes: mouse buttons as button - 100 (vanilla's attack/use/pick block), keyboard keys through the key table. */
    private static int mcc$legacyCode(com.mojang.blaze3d.platform.InputConstants.Key key) {
        if (key.getType() == com.mojang.blaze3d.platform.InputConstants.Type.MOUSE) return org.kylebeep.legacyconnector.core.input.MouseButtons.valid(key.getValue()) ? key.getValue() - 100 : 0;
        return key.getValue() == com.mojang.blaze3d.platform.InputConstants.UNKNOWN.getValue() ? 0 : KeyCodes.fromGlfw(key.getValue());
    }

    /** The key the binding was made with. */
    public int getKeyCodeDefault() {
        return keyCodeDefault;
    }

    public static java.util.Set getKeybinds() {
        return keybindSet;
    }

    public void setKeyCode(int keyCode) {
        this.mcc$code = keyCode;
        KeyMapping m = modern;
        if (m != null) {
            m.setKey(org.kylebeep.legacyconnector.core.input.MouseButtons.fromLegacyBinding(keyCode) >= 0 ? com.mojang.blaze3d.platform.InputConstants.Type.MOUSE.getOrCreate(keyCode + 100)
                    : keyCode == 0 ? com.mojang.blaze3d.platform.InputConstants.UNKNOWN
                    : com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(KeyCodes.toGlfw(keyCode)));
            KeyMapping.resetMapping();
        }
    }

    /** One press of every binding on {@code keyCode} (1.7.10 called it from the input loop; mods call it to replay a key). */
    public static void onTick(int keyCode) {
        if (keyCode == 0 || !net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return;
        KeyMapping.click(mcc$inputKey(keyCode));
    }

    /** Holds or releases every binding on {@code keyCode}. */
    public static void setKeyBindState(int keyCode, boolean pressed) {
        if (keyCode == 0 || !net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return;
        KeyMapping.set(mcc$inputKey(keyCode), pressed);
    }

    /** Releases every binding and drops their pending presses (1.7.10 did so when a screen opened). */
    public static void unPressAllKeys() {
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return;
        KeyMapping.releaseAll();
    }

    /** A 1.7.10 key code (mouse buttons as button - 100) as a modern input key. */
    private static com.mojang.blaze3d.platform.InputConstants.Key mcc$inputKey(int keyCode) {
        return org.kylebeep.legacyconnector.core.input.MouseButtons.fromLegacyBinding(keyCode) >= 0 ? com.mojang.blaze3d.platform.InputConstants.Type.MOUSE.getOrCreate(keyCode + 100)
                : com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(KeyCodes.toGlfw(keyCode));
    }

    public static synchronized void resetKeyBindingArrayAndHash() {
        hash.clearMap();
        for (Object o : keybindArray) hash.addKey(((KeyBinding) o).getKeyCode(), o);
    }

    /** The order of the controls screen: by the category as the player reads it, then by the name. */
    @Override
    public int compareTo(KeyBinding other) {
        int c = mcc$words(category).compareTo(mcc$words(other.category));
        return c != 0 ? c : mcc$words(description).compareTo(mcc$words(other.description));
    }

    private static String mcc$words(String key) {
        return legacyconnector.v1_7_10.net.minecraft.client.resources.I18n.format(key);
    }
}
