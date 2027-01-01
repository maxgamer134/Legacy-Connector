package org.kylebeep.legacyconnector.originalcheck;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** The things the game itself registers (blocks, items, enchantments, potions, ...), found in both worlds by the names of the original's registries. */
final class Registered {
    /** Registered type to the static field that holds its registry; the first that exists counts. */
    private static final Map<String, String[]> HOLDERS = new java.util.TreeMap<>(Map.of(
            "net.minecraft.block.Block", new String[] {"REGISTRY", "blockRegistry"},
            "net.minecraft.item.Item", new String[] {"REGISTRY", "itemRegistry"},
            "net.minecraft.enchantment.Enchantment", new String[] {"REGISTRY", "enchantmentsList"},
            "net.minecraft.potion.Potion", new String[] {"REGISTRY", "potionTypes"},
            "net.minecraft.potion.PotionType", new String[] {"REGISTRY"},
            "net.minecraft.util.SoundEvent", new String[] {"REGISTRY"},
            "net.minecraft.world.biome.Biome", new String[] {"REGISTRY"}));
    /** Types whose objects have no name of their own but stand in static fields of their class. */
    private static final List<String> CONSTANTS = List.of("net.minecraft.block.material.Material", "net.minecraft.block.SoundType", "net.minecraft.block.Block$SoundType",
            "net.minecraft.creativetab.CreativeTabs", "net.minecraft.util.DamageSource", "net.minecraft.block.material.MapColor",
            "net.minecraft.block.MapColor", "net.minecraft.world.biome.Biome"); // Beta's; 1.12.2 has a registry of biomes and no constants in the class

    private final Side original;
    private final Map<String, List<Object>> keys = new HashMap<>();
    private final Map<Side, Map<Object, String>> names = new HashMap<>();
    private final Map<Expr, Object> made = new java.util.WeakHashMap<>();
    private final Map<Object, List<Integer>> numbers = new HashMap<>();
    private final Map<String, String> kinds = new HashMap<>();

    Registered(Side original) {
        this.original = original;
    }

    /** The registry type a class belongs to ("BlockStairs" to "Block"), or null. */
    String kind(String type) {
        return kinds.computeIfAbsent(type, t -> {
            try {
                for (Class<?> c = original.type(t); c != null; c = c.getSuperclass()) if (HOLDERS.containsKey(original.nameOf(c)) && holder(original, original.nameOf(c)) != null) return original.nameOf(c);
            } catch (ReflectiveOperationException e) {
                // not in this version
            }
            return "";
        });
    }

    private static Object holder(Side side, String kind) throws ReflectiveOperationException {
        for (String f : HOLDERS.get(kind)) {
            try {
                Field field = side.type(kind).getField(f);
                field.setAccessible(true);
                return field.get(null);
            } catch (NoSuchFieldException e) {
                // the other version's name
            }
        }
        return null;
    }

    /** The original's keys of everything registered that is of this type: names, or numbers where the registry is an array. */
    List<Object> keys(String type) {
        return keys.computeIfAbsent(type, t -> {
            List<Object> out = new ArrayList<>();
            try {
                Class<?> wanted = original.type(t);
                Object h = holder(original, kind(t));
                if (h instanceof Object[] a) {
                    for (int i = 0; i < a.length; i++) if (wanted.isInstance(a[i])) out.add(i);
                } else {
                    for (Object k : (Iterable<?>) ask(h, "getKeys")) if (wanted.isInstance(get(original, kind(t), k.toString()))) out.add(k.toString());
                    java.util.Collections.sort(out, java.util.Comparator.comparing(Object::toString));
                }
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(t, e);
            }
            return out;
        });
    }

    private static Object get(Side side, String kind, Object key) throws ReflectiveOperationException {
        Object h = holder(side, kind);
        if (h instanceof Object[] a) return a[(int) key];
        // 1.7.10 has plain names
        Object k = is1710(side) ? key : side.type("net.minecraft.util.ResourceLocation").getConstructor(String.class).newInstance(key);
        Method m = h.getClass().getMethod("getObject", Object.class);
        m.setAccessible(true);
        return m.invoke(h, k);
    }

    private static boolean is1710(Side side) {
        try {
            side.type("net.minecraft.block.Block").getField("blockRegistry");
            return true;
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    /** One registered thing of this type; {@code turn} walks through all of them. */
    Expr pick(String type, int turn) {
        List<Object> all = keys(type);
        if (all.isEmpty()) return null;
        return of(kind(type), all.get(Math.floorMod(turn, all.size())));
    }

    /** 1.7.10's items of blocks that today's game has no item for, or one for two of them: a stack of them differs from the start, said once in known.tsv. */
    private static final java.util.Set<String> NOT_HELD = java.util.Set.of("minecraft:flowing_water", "minecraft:water", "minecraft:flowing_lava", "minecraft:lava", "minecraft:fire", "minecraft:lit_furnace",
            "minecraft:portal", "minecraft:end_portal", "minecraft:cocoa", "minecraft:carrots", "minecraft:potatoes", "minecraft:double_stone_slab", "minecraft:fireworks");

    /** An item to put into a stack. */
    Expr pickHeld(String type, int turn) {
        List<Object> all = keys(type);
        Object key = all.get(Math.floorMod(turn, all.size()));
        while (is1710(original) && NOT_HELD.contains(key)) key = all.get(Math.floorMod(++turn, all.size()));
        return of(kind(type), key);
    }

    /** The item of a stack this item is asked about: itself, or null when it is not held. */
    Expr held(Expr item) {
        Object key = made.get(item);
        return key == null || is1710(original) && NOT_HELD.contains(key) ? null : item;
    }

    Expr of(String kind, Object key) {
        Expr e = find(kind, key);
        made.put(e, key);
        return e;
    }

    /** A state of the block this input is, which is what the game asks a block about; null when the input is no registered block. */
    Expr stateOf(Expr block, Random r) {
        Object key = made.get(block);
        return key == null ? null : state(r, keys("net.minecraft.block.Block").indexOf(key));
    }

    private Expr find(String kind, Object key) {
        return Expr.expr(Expr.simple(kind) + " " + key, side -> {
            Object o = get(side, kind, key);
            if (o == null || key instanceof String && !key.equals(name(side, o))) throw new java.util.NoSuchElementException(kind + " " + key);
            return o;
        });
    }

    /** What this object is registered as, or the constant it is; null for one of neither kind. */
    String name(Side side, Object o) {
        Map<Object, String> known = names.get(side);
        if (known == null) names.put(side, known = names(side));
        return known.get(o);
    }

    private Map<Object, String> names(Side side) {
        Map<Object, String> out = new IdentityHashMap<>();
        for (String kind : HOLDERS.keySet()) {
            if (kind(kind).isEmpty()) continue;
            for (Object key : keys(kind)) {
                try {
                    Object o = get(side, kind, key);
                    // a registry with a default answers it for a name it lacks: air keeps its own
                    if (o != null && (!out.containsKey(o) || key.equals("minecraft:air"))) out.put(o, key instanceof String s ? s : Expr.simple(kind) + " " + key);
                } catch (ReflectiveOperationException | RuntimeException e) {
                    // shows as an input that cannot be made
                    if (System.getProperty("originalcheck.trace") != null) System.err.println("no " + kind + " " + key + " " + side.label + " " + (e.getCause() == null ? e : e.getCause()));
                }
            }
        }
        for (String type : CONSTANTS) {
            try {
                for (Field f : original.type(type).getFields()) {
                    if (!Modifier.isStatic(f.getModifiers()) || !original.nameOf(f.getType()).equals(type)) continue;
                    try {
                        Field own = side.type(type).getField(f.getName());
                        own.setAccessible(true);
                        if (own.get(null) != null) out.putIfAbsent(own.get(null), Expr.simple(type) + "." + f.getName());
                    } catch (NoSuchFieldException e) {
                        // compared as a constant of its class
                    }
                }
            } catch (ReflectiveOperationException e) {
                // not in this version
            }
        }
        return out;
    }

    /** The constants of a type of {@link #CONSTANTS}, or null for another type. */
    List<Expr> constants(String type) {
        if (!CONSTANTS.contains(type)) return null;
        List<Expr> out = new ArrayList<>();
        try {
            for (Field f : original.type(type).getFields()) if (Modifier.isStatic(f.getModifiers()) && original.nameOf(f.getType()).equals(type)) out.add(Expr.constant(type, f.getName()));
        } catch (ClassNotFoundException e) {
            // not in this version
        }
        return out;
    }

    /** 1.8 and later: the state a block has for a number, only for numbers the original itself gives to a state. */
    Expr state(Random r, int turn) {
        List<Object> blocks = keys("net.minecraft.block.Block");
        Object key = blocks.get(Math.floorMod(turn, blocks.size()));
        List<Integer> valid = numbers.computeIfAbsent(key, k -> {
            List<Integer> out = new ArrayList<>();
            for (int meta = 0; meta < 16; meta++) {
                try {
                    if ((int) meta(original, state(original, k, meta)) == meta) out.add(meta);
                } catch (Throwable e) {
                    // no such state
                }
            }
            return out;
        });
        int meta = valid.isEmpty() ? 0 : valid.get(r.nextInt(valid.size()));
        return Expr.expr(key + "#" + meta, side -> state(side, key, meta));
    }

    private Object state(Side side, Object key, int meta) throws Throwable {
        Object block = find("net.minecraft.block.Block", key).in(side);
        Method m = block.getClass().getMethod("getStateFromMeta", int.class);
        m.setAccessible(true);
        return Expr.invoke(() -> m.invoke(block, meta));
    }

    /** One of the original's properties of this state, found by its name in both worlds; null for a state without any. */
    Expr property(Expr state, Random r) {
        try {
            List<String> all = new ArrayList<>();
            for (Object p : properties(original, state)) all.add((String) ask(p, "getName"));
            java.util.Collections.sort(all);
            if (all.isEmpty()) return null;
            String name = all.get(r.nextInt(all.size()));
            return Expr.expr(name, side -> {
                for (Object p : properties(side, state)) if (name.equals(ask(p, "getName"))) return p;
                throw new java.util.NoSuchElementException(name);
            });
        } catch (Throwable e) {
            return null;
        }
    }

    /** A value of such a property, by its name. */
    Expr value(Expr property, Random r) {
        try {
            List<String> all = new ArrayList<>();
            for (Object v : (java.util.Collection<?>) ask(property.in(original), "getAllowedValues")) all.add(v.toString());
            java.util.Collections.sort(all);
            String name = all.get(r.nextInt(all.size()));
            return Expr.expr(name, side -> {
                for (Object v : (java.util.Collection<?>) ask(property.in(side), "getAllowedValues")) if (name.equals(v.toString())) return v;
                throw new java.util.NoSuchElementException(name);
            });
        } catch (Throwable e) {
            return null;
        }
    }

    private static java.util.Collection<?> properties(Side side, Expr state) throws Throwable {
        Object s = state.in(side);
        for (String m : new String[] {"getPropertyKeys", "getPropertyNames"}) {
            try {
                return (java.util.Collection<?>) ask(s, m);
            } catch (NoSuchMethodException e) {
                // the other version's name
            }
        }
        return List.of();
    }

    private static Object ask(Object o, String method) throws ReflectiveOperationException {
        Method m = o.getClass().getMethod(method);
        m.setAccessible(true);
        return m.invoke(o);
    }

    static Object meta(Side side, Object state) throws ReflectiveOperationException {
        Method block = side.type("net.minecraft.block.state.IBlockState").getMethod("getBlock");
        Object b = block.invoke(state);
        Method m = b.getClass().getMethod("getMetaFromState", side.type("net.minecraft.block.state.IBlockState"));
        m.setAccessible(true);
        return m.invoke(b, state);
    }

    /** A piece of a world to look at: the same few blocks at the same places on both sides, no tile entities, no light, no power. */
    Expr view(int seed) {
        String[] some = {"air", "stone", "dirt", "fence", "glass", "water", "oak_stairs", "air", "stone_slab", "tallgrass", "leaves", "air"};
        return Expr.expr("blocks(" + seed + ")", side -> {
            Class<?> type = side.type("net.minecraft.world.IBlockAccess");
            InvocationHandler answer = (proxy, m, a) -> {
                int x = 0, y = 0, z = 0;
                if (a != null && a.length > 0 && a[0] instanceof Integer && a.length > 2) {
                    x = (int) a[0];
                    y = (int) a[1];
                    z = (int) a[2];
                } else if (a != null && a.length > 0 && a[0] != null) {
                    x = (int) a[0].getClass().getMethod("getX").invoke(a[0]);
                    y = (int) a[0].getClass().getMethod("getY").invoke(a[0]);
                    z = (int) a[0].getClass().getMethod("getZ").invoke(a[0]);
                }
                String key = "minecraft:" + some[Math.floorMod((x * 31 + y) * 31 + z * 7 + seed, some.length)];
                switch (m.getName()) {
                    case "getBlockState": return state(side, key, 0);
                    case "getBlock": return find("net.minecraft.block.Block", key).in(side);
                    case "isAirBlock": return key.endsWith(":air");
                    case "getHeight": return 256;
                    case "toString": return "blocks(" + seed + ")";
                    case "hashCode": return seed;
                    case "equals": return proxy == a[0];
                    default: break;
                }
                Class<?> t = m.getReturnType();
                return t == int.class ? (Object) 0 : t == boolean.class ? (Object) false : null;
            };
            return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, answer);
        });
    }
}
