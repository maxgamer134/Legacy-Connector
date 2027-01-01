package org.kylebeep.legacyconnector.core;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.Util;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyLang;

/**
 * Names a legacy mod builds in code ({@code getItemStackDisplayName}). The game shows them, but a modern mod that reads a translation key instead of
 * the name found a key without text and showed that or the id. Such an item or block answers with the key of the mod's lang file its code took the name
 * from. Only a name put together from several texts has none: it gets the key a modern item or block would have ({@code item.<mod>.<path>},
 * {@code block.<mod>.<path>}), which is translated by asking the mod's code, in the language of the moment.
 *
 * <p>What the mod has no name for at all (a block of many kinds whose first kind is none of them: ChromatiCraft's {@code tile.LiquidEnder.name}) shows the
 * raw key in the old game. It gets a modern key too, read as words ("Liquid Ender"); the mod's own key stays without text, since mods ask for that.
 * One that was never named at all ({@code tile.null.name}, which all of those share) is read from the id it is registered under.
 */
public final class CodeNames {
    private CodeNames() {}

    /** An item or block of a legacy mod. */
    public interface Named {
        /** The name the mod's code builds for {@code stack} (a block ignores it: itself), or null when it is the text of a key. */
        Component mcc$codeName(ItemStack stack);
    }

    /** While a name is asked for: the texts the mod's code has translated so far, with their keys. The code may also ask for the key again. */
    private static final ThreadLocal<Map<String, String>> ASKING = new ThreadLocal<>();

    /** A name and the lang key it is the text of, if any. */
    private record Built(String text, String key) {}

    /** Called by the legacy translators for every key a mod translates. Returns {@code text}. */
    public static String translated(String key, String text) {
        Map<String, String> asked = ASKING.get();
        if (asked != null && key != null && text != null && !text.equals(key)) asked.putIfAbsent(text, key);
        return text;
    }

    /** The key for {@code stack}: {@code key}, unless the item's own one leads to the name shown and {@code key} does not. */
    public static String itemKey(Named item, ItemStack stack, String key) {
        ResourceLocation id = item instanceof net.minecraft.world.item.Item i ? BuiltInRegistries.ITEM.getResourceKey(i).map(k -> k.location()).orElse(null) : null;
        return id == null ? key : choose(key, Util.makeDescriptionId("item", id), name(item, stack));
    }

    public static String blockKey(Named block, String key) {
        ResourceLocation id = block instanceof net.minecraft.world.level.block.Block b ? BuiltInRegistries.BLOCK.getResourceKey(b).map(k -> k.location()).orElse(null) : null;
        return id == null ? key : choose(key, Util.makeDescriptionId("block", id), name(block, ItemStack.EMPTY));
    }

    /** The modern keys given to what has no name, with the raw key of each. */
    private static final Map<String, String> NAMELESS = new ConcurrentHashMap<>();

    /** The words of a raw key: "tile.crystal.rainbow.name" to "Crystal Rainbow". Null when it holds none. */
    static String words(String rawKey) {
        if (LegacyLang.placeholder(rawKey)) return null;
        String s = rawKey.endsWith(".name") ? rawKey.substring(0, rawKey.length() - 5) : rawKey;
        if (s.startsWith("tile.") || s.startsWith("item.")) s = s.substring(5);
        return LegacyLang.readable(s.replace('.', '_'));
    }

    private static String choose(String key, String own, Built built) {
        if (built == null) {
            if (ASKING.get() != null || !Language.getInstance().getOrDefault(key, key).equals(key) || words(key) == null && !LegacyLang.placeholder(key)
                    || org.kylebeep.legacyconnector.core.pack.GeneratedTranslations.get("en_US", key) != null) return key;
            NAMELESS.put(own, key);
            return own;
        }
        String name = built.text(), text = Language.getInstance().getOrDefault(key, key);
        if (name.equals(text)) return key;
        if (built.key() != null) return built.key();
        // a name that depends on the stack's data (a tool named by its parts) is neither key's: the mod's own text is the better general name
        return text.equals(key) || name.equals(text(own)) ? own : key;
    }

    /** The name of an ore's deepslate form. An ore the mod still hides from the player as plain stone (ChromatiCraft) is hidden as deepslate. */
    public static Component deepslate(Component ore) {
        return ore.getString().equals(net.minecraft.world.level.block.Blocks.STONE.getName().getString())
                ? net.minecraft.world.level.block.Blocks.DEEPSLATE.getName() : Component.translatable("block.legacyconnector.deepslate_ore", ore);
    }

    /**
     * The general name of an item, the same for everybody: asked for as a server would, since on the client a mod may answer for the player of the moment
     * (ChromatiCraft names an ore "Stone" until the player has discovered it, and before a world is joined for nobody). Whoever keeps the text of a key
     * would keep that. When a server gets no name, the client's is taken.
     */
    private static Built name(Named named, ItemStack stack) {
        if (ASKING.get() != null) return null;
        Built general = ServerWork.asServer(() -> ask(named, stack));
        return general != null ? general : ask(named, stack);
    }

    /** Whether a built name is only the key the mod found nothing for. An old {@code setBlockName("Cherries Bush")} puts spaces into it. */
    static boolean rawKey(String text) {
        return text.endsWith(".name") && (text.indexOf(' ') < 0 || text.startsWith("tile.") || text.startsWith("item."));
    }

    private static Built ask(Named named, ItemStack stack) {
        Map<String, String> asked = new HashMap<>();
        ASKING.set(asked);
        try {
            Component name = named.mcc$codeName(stack);
            String text = name == null ? null : name.getString();
            // a mod that names some of its blocks only answers for the others with the raw key it found nothing for
            return text == null || text.isBlank() || rawKey(text) ? null : new Built(text, asked.get(text));
        } catch (RuntimeException | LinkageError e) {
            return null; // the key as before
        } finally {
            ASKING.remove();
        }
    }

    /**
     * The keys whose text is being looked up on this thread. A mod's own name may have the form of a key made here (Thermal Dynamics' cover is
     * {@code item.thermaldynamics.cover}): its item translates that name to answer with its key, which asks for the same text again.
     */
    private static final ThreadLocal<java.util.Set<String>> LOOKING = ThreadLocal.withInitial(java.util.HashSet::new);

    /** Set while a legacy mod itself translates. */
    private static final ThreadLocal<Boolean> MOD_ASKS = new ThreadLocal<>();

    /**
     * Runs a lookup of a legacy mod: it finds none of the texts made here, as in the old game. Mods build names from their raw one ("item.x.cover" +
     * ".name"), which must come back as it is when no lang file has it.
     */
    public static <T> T forMod(java.util.function.Supplier<T> lookup) {
        if (MOD_ASKS.get() != null) return lookup.get();
        MOD_ASKS.set(Boolean.TRUE);
        try {
            return lookup.get();
        } finally {
            MOD_ASKS.remove();
        }
    }

    /** The text of a key made here, or null for any other, also for a key asked again while its own text is looked up. O(1). */
    public static String text(String key) {
        if (MOD_ASKS.get() != null || !key.startsWith("item.") && !key.startsWith("block.")) return null;
        java.util.Set<String> looking = LOOKING.get();
        if (!looking.add(key)) return null;
        try {
            return find(key);
        } finally {
            looking.remove(key);
        }
    }

    private static String find(String key) {
        boolean item = key.startsWith("item.");
        int start = item ? 5 : 6, dot = key.indexOf('.', start);
        if (dot < 0) return null;
        String mod = key.substring(start, dot), path = key.substring(dot + 1);
        String text = textOf(item, ResourceLocation.tryBuild(mod, path));
        // makeDescriptionId writes a slash of the id as a dot
        return text != null || path.indexOf('.') < 0 ? text : textOf(item, ResourceLocation.tryBuild(mod, path.replace('.', '/')));
    }

    /** The text of a raw key that had none when it was asked for: the languages may have been loaded since. Else its words. */
    private static String rawText(String raw, ResourceLocation id) {
        String text = Language.getInstance().getOrDefault(raw, raw);
        if (!text.equals(raw)) return text;
        return LegacyLang.placeholder(raw) ? LegacyLang.readable(id.getPath().replace('/', '_').replace('.', '_')) : words(raw);
    }

    private static String textOf(boolean item, ResourceLocation id) {
        if (id == null) return null;
        Built built = item ? BuiltInRegistries.ITEM.getOptional(id).map(i -> i instanceof Named n ? name(n, new ItemStack(i)) : null).orElse(null)
                : BuiltInRegistries.BLOCK.getOptional(id).map(b -> b instanceof Named n ? name(n, ItemStack.EMPTY) : null).orElse(null);
        if (built != null) return built.text();
        String nameless = NAMELESS.get(Util.makeDescriptionId(item ? "item" : "block", id));
        if (nameless != null) return rawText(nameless, id);
        // a server without the languages sent the modern key of something that has a text here, or that was not asked for yet
        String key = item ? BuiltInRegistries.ITEM.getOptional(id).filter(i -> i instanceof Named).map(net.minecraft.world.item.Item::getDescriptionId).orElse(null)
                : BuiltInRegistries.BLOCK.getOptional(id).filter(b -> b instanceof Named).map(net.minecraft.world.level.block.Block::getDescriptionId).orElse(null);
        if (key == null) return null;
        String raw = NAMELESS.get(key);
        return raw != null ? rawText(raw, id) : key.equals(Util.makeDescriptionId(item ? "item" : "block", id)) ? null : Language.getInstance().getOrDefault(key, null);
    }
}
