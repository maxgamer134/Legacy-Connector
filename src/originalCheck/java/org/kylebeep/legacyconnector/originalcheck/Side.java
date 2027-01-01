package org.kylebeep.legacyconnector.originalcheck;

import java.util.HashMap;
import java.util.Map;

/** One of the two worlds a call is made in. Types are written with the names of the old game ("net.minecraft.util.math.Vec3d", "int", "byte[]"). */
class Side {
    private static final Map<String, Class<?>> PRIMITIVES = Map.of("int", int.class, "long", long.class, "short", short.class, "byte", byte.class,
            "char", char.class, "boolean", boolean.class, "float", float.class, "double", double.class, "void", void.class);

    final String label;
    private final ClassLoader loader;
    private final String prefix;
    private final Map<String, Class<?>> cache = new HashMap<>();

    /** {@code prefix}: what stands in front of an old game class' name in this world ("legacyconnector.v1_12_2." for the shim). */
    Side(String label, ClassLoader loader, String prefix) {
        this.label = label;
        this.loader = loader;
        this.prefix = prefix;
    }

    Class<?> type(String name) throws ClassNotFoundException {
        Class<?> c = PRIMITIVES.get(name);
        if (c != null) return c;
        c = cache.get(name);
        if (c == null) {
            if (name.endsWith("[]")) c = type(name.substring(0, name.length() - 2)).arrayType();
            else c = Class.forName(isGame(name) ? prefix + name : name, true, loader);
            cache.put(name, c);
        }
        return c;
    }

    boolean has(String name) {
        try {
            type(name);
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    Class<?>[] types(String... names) throws ClassNotFoundException {
        Class<?>[] out = new Class<?>[names.length];
        for (int i = 0; i < out.length; i++) out[i] = type(names[i]);
        return out;
    }

    /** The old game's name of a class of this world. */
    String nameOf(Class<?> c) {
        if (c.isArray()) return nameOf(c.getComponentType()) + "[]";
        String n = c.getName();
        return !prefix.isEmpty() && n.startsWith(prefix) ? n.substring(prefix.length()) : n;
    }

    /** Whether this is an object of the game, also as a class of the layer's own below a game class. */
    boolean isGameObject(Object o) {
        for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) if (isGame(nameOf(c))) return true;
        return false;
    }

    static boolean isGame(String name) {
        return name.startsWith("net.minecraft.") || name.startsWith("net.minecraftforge.") || name.startsWith("cpw.mods.fml.");
    }
}
