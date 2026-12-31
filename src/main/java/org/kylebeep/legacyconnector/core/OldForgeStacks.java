package org.kylebeep.legacyconnector.core;

import com.mojang.serialization.Dynamic;
import java.util.Map;
import org.kylebeep.legacyconnector.core.original.OriginalIds;

/**
 * Item stacks of a world made by Forge 1.13 to 1.20.4. Forge wrote what mods keep in a stack's capabilities under {@code ForgeCaps}, beside the stack's
 * {@code tag}; the game's upgrade leaves the key there, where 1.21.1 reads nothing, so a backpack was empty and an item's energy gone.
 */
public final class OldForgeStacks {
    private static final String KEY = "ForgeCaps", COMPONENTS = "components", CAPS = "legacyconnector:forge_caps";

    private static volatile boolean active;

    private OldForgeStacks() {}

    /** Called when mods of those versions are hosted: nothing else reads such data. */
    public static void enable() {
        active = true;
    }

    static boolean active() {
        return active;
    }

    /**
     * A stack as the game's upgrade has just written it ({@code id}, {@code count}, {@code components}): its capability data becomes the component the layer
     * keeps it in ({@code CompatComponents.FORGE_CAPS}). In a world of 1.12.2 or older the data is that version's mods', whose format is another one.
     */
    public static Dynamic<?> upgraded(Dynamic<?> stack) {
        if (!active || OriginalIds.current() != null) return stack;
        Dynamic<?> caps = stack.get(KEY).result().orElse(null);
        if (caps == null || caps.getMapValues().result().map(Map::isEmpty).orElse(true)) return stack;
        Dynamic<?> components = stack.get(COMPONENTS).orElseEmptyMap();
        if (components.get(CAPS).result().isEmpty()) components = components.set(CAPS, caps);
        return stack.remove(KEY).set(COMPONENTS, components);
    }
}
