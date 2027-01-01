package org.kylebeep.legacyconnector.compat.jdk;

import com.google.common.collect.Multimap;
import java.lang.reflect.Modifier;
import java.util.Collection;
import java.util.Map;

/**
 * The game class an object of the layer stands for. The title screen an old mod is handed is a subclass of the shim's {@code GuiMainMenu} that leads to the
 * modern screen; the old game's was a {@code GuiMainMenu} itself, and mods ask for exactly that class: {@code gui.getClass() == GuiMainMenu.class}, or a map
 * with {@code GuiMainMenu.class} as the key. The loader's {@code GameClassCompares} sends those two questions here. A mod's own class, and a class of the
 * game, is always only itself.
 */
public final class GameClasses {
    private static final String LAYER = "org.kylebeep.legacyconnector.";
    private static final String SHIM = "legacyconnector.v";
    private static final String SYNTH = "legacyconnector_synth.v";

    private static final ClassValue<Class<?>> STANDS_FOR = new ClassValue<>() {
        @Override
        protected Class<?> computeValue(Class<?> c) {
            if (!isLayer(c.getName()) || Subclass.class.isAssignableFrom(c) && !Exactly.class.isAssignableFrom(c)) return c;
            Class<?> game = nearest(c);
            // nothing in the old game was exactly an abstract class: a beast of today seen as some EntityAnimal stays what it is
            return game == null || Modifier.isAbstract(game.getModifiers()) ? c : game;
        }
    };

    private GameClasses() {}

    /**
     * A class of the layer whose objects were of some subclass of the game class above it, one the layer does not know or have: an armour slot was no plain
     * {@code Slot}. It stands for no class.
     */
    public interface Subclass {}

    /** A class below a {@link Subclass} whose objects were of the game class above it itself: of all the blocks one view serves, the gold block was a {@code Block}. */
    public interface Exactly extends Subclass {}

    /** The game class the objects of this class stand for; the class itself when it is no stand-in. */
    public static Class<?> standsFor(Class<?> c) {
        return STANDS_FOR.get(c);
    }

    /** For a class of the layer the first class of the old game above it, or null; every other class, a mod's too, is its own answer. */
    static Class<?> nearest(Class<?> c) {
        Class<?> up = c;
        while (up != null && isLayer(up.getName())) up = up.getSuperclass();
        return up == c || up != null && isGame(up.getName()) ? up : null;
    }

    static boolean isGame(String name) {
        return name.startsWith(SHIM) || name.startsWith(SYNTH);
    }

    /** The layer's own classes, also those within the shim: the bodies of the constants in {@code Blocks} and {@code Items}, and members named {@code mcc$}. */
    private static boolean isLayer(String name) {
        return name.startsWith(LAYER)
                || name.startsWith(SHIM) && (name.contains(".net.minecraft.init.Blocks$") || name.contains(".net.minecraft.init.Items$") || name.contains("$mcc$"));
    }

    /** {@code a == b} of two classes: whether both stand for the same one (a stand-in and a plain object of its game class, or two stand-ins of one class). */
    public static boolean same(Object a, Object b) {
        return a == b || a instanceof Class<?> x && b instanceof Class<?> y && STANDS_FOR.get(x) == STANDS_FOR.get(y);
    }

    /** {@code a.equals(b)}. */
    public static boolean equal(Object a, Object b) {
        return a.equals(b) || same(a, b);
    }

    /** The {@code equals} that takes null on both sides ({@code Objects.equals} and its like). */
    public static boolean equalOrNull(Object a, Object b) {
        return a == null ? b == null : equal(a, b);
    }

    /** What to look up in {@code container} for {@code key}: the game class a stand-in stands for, when only that one is in it. */
    public static Object key(Object container, Object key) {
        if (!(key instanceof Class<?> c)) return key;
        Class<?> game = STANDS_FOR.get(c);
        return game == c || has(container, c) || !has(container, game) ? key : game;
    }

    /** {@code map.getOrDefault(key, other)}. */
    public static Object getOrDefault(Map<Object, Object> map, Object key, Object other) {
        return map.getOrDefault(key(map, key), other);
    }

    /** {@code map.remove(key, value)}. */
    public static boolean remove(Map<Object, Object> map, Object key, Object value) {
        return map.remove(key(map, key), value);
    }

    /** {@code map.remove(key, value)}. */
    public static boolean remove(Multimap<Object, Object> map, Object key, Object value) {
        return map.remove(key(map, key), value);
    }

    /** {@code map.containsEntry(key, value)}. */
    public static boolean containsEntry(Multimap<Object, Object> map, Object key, Object value) {
        return map.containsEntry(key(map, key), value);
    }

    private static boolean has(Object container, Class<?> key) {
        if (container instanceof Map<?, ?> map) return map.containsKey(key);
        if (container instanceof Collection<?> all) return all.contains(key);
        return container instanceof Multimap<?, ?> map && map.containsKey(key);
    }
}
