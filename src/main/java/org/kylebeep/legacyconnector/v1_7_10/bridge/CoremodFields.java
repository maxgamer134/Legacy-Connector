package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.kylebeep.legacyconnector.core.flags.Flags;
import org.kylebeep.legacyconnector.util.Declared;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The instance fields legacy coremods' class transformers added to Minecraft's classes, at run time. The game objects here are 1.21 objects (or shim views
 * of them) that have no such field, so the state lives in {@link CoremodState} (per game object, under {@code <SimpleClass>.<field>}), and this class is the
 * one way to it for every kind of access:
 * <ul>
 * <li>the accessors a coremod added with an interface (mixins the loader generates, {@code CoremodAdditionMixins});</li>
 * <li>direct {@code getfield}/{@code putfield} of such a field anywhere in the mod set (a hook class reading the field its transformer added, a body the
 * transformer rewrote): the loader rewrites them to the static methods here ({@code CoremodAddedFields});</li>
 * <li>reflection: {@link #reflect} answers {@code Class.getDeclaredField}/{@code getField} (and so {@code ReflectionHelper.findField}) for such a field with a
 * stand-in {@link Field} of {@link Slot}, whose {@code get}/{@code set} calls {@link #reflectGet}/{@link #reflectSet} serve
 * ({@code ReflectionCompat} asks {@link #isSlot} first).</li>
 * </ul>
 * The fields and their initialisers come from the list the loader's hook scan writes next to the hook list ({@code coremod-structure-<mc>.txt}:
 * {@code field TAB class TAB name TAB desc TAB access [TAB init]}); a field the transformer initialised in a constructor it patched ({@code new ArrayList()},
 * a constant) reads as that value until written. The hook list's sixth column names the added field a hook's result is stored into ({@link #storeOf}).
 * Nothing here knows a mod: everything is keyed by the transformers' output.
 *
 * <p>Known limits: the stand-in field reports the name and declaring class of its {@link Slot} member (its type is the field's primitive type or
 * {@code Object}); {@code MethodHandles} made from it and {@code Field.getByte/getShort/getChar} (not redirected for legacy code) do not reach the state.
 */
public final class CoremodFields {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Coremods");

    /** Stored for a {@code null} written to a field that has an initialiser (so the next read is null, not a new initial value). */
    private static final Object NULL = new Object();

    private static final Object INIT_LOCK = new Object();

    private CoremodFields() {}

    /** The members a stand-in {@link Field} is taken from: one per primitive type, and one for references. */
    @SuppressWarnings("unused")
    public static final class Slot {
        public boolean z;
        public byte b;
        public char c;
        public short s;
        public int i;
        public long j;
        public float f;
        public double d;
        public Object l;

        private Slot() {}
    }

    /** One added field: legacy owner (internal name), name, descriptor, access, the boxed initial constant (or null), the class an initialiser creates (or null). */
    private record Spec(String owner, String name, String desc, int access, Object constant, String newType) {
        String key() {
            return owner.substring(owner.lastIndexOf('/') + 1) + "." + name;
        }

        char sort() {
            return desc.charAt(0);
        }
    }

    private record Registry(Map<String, Spec> byKey, Map<String, Map<String, Spec>> byClass, Map<String, String> stores) {}

    private static final class Holder {
        /** Null only where the bridges run unlinked (the coremod pass): read it null-safe. */
        static final Registry REGISTRY = load();
    }

    // ---------------------------------------------------------------- direct access (the loader's rewritten getfield/putfield, generated accessors)

    /** An added reference field, read with its legacy type: a back reference nothing wrote reads as the object's owner ({@link CoremodState#get(Object, String, String)}). */
    public static Object get(Object view, String field, String type) {
        Object v = CoremodState.get(view, field);
        if (v == NULL) return null;
        if (v != null) return v;
        Object made = initial(view, field);
        if (made != null) return made;
        return CoremodState.get(view, field, type);
    }

    public static Object get(Object view, String field) {
        Object v = CoremodState.get(view, field);
        if (v == NULL) return null;
        if (v != null) return v;
        return initial(view, field);
    }

    public static void put(Object view, Object value, String field) {
        if (value == null) {
            Spec spec = spec(field);
            CoremodState.put(view, spec != null && (spec.newType() != null || spec.constant() != null) ? NULL : null, field);
            return;
        }
        CoremodState.put(view, value, field);
    }

    public static int getInt(Object view, String field) {
        Object v = CoremodState.get(view, field);
        if (v == null) return defaultOf(field) instanceof Number n ? n.intValue() : 0;
        return asInt(v);
    }

    public static void putInt(Object view, int value, String field) {
        CoremodState.put(view, value, field);
    }

    public static long getLong(Object view, String field) {
        Object v = CoremodState.get(view, field);
        if (v == null) return defaultOf(field) instanceof Number n ? n.longValue() : 0L;
        return v instanceof Number n ? n.longValue() : asInt(v);
    }

    public static void putLong(Object view, long value, String field) {
        CoremodState.put(view, value, field);
    }

    public static float getFloat(Object view, String field) {
        Object v = CoremodState.get(view, field);
        if (v == null) return defaultOf(field) instanceof Number n ? n.floatValue() : 0F;
        return v instanceof Number n ? n.floatValue() : asInt(v);
    }

    public static void putFloat(Object view, float value, String field) {
        CoremodState.put(view, value, field);
    }

    public static double getDouble(Object view, String field) {
        Object v = CoremodState.get(view, field);
        if (v == null) return defaultOf(field) instanceof Number n ? n.doubleValue() : 0D;
        return v instanceof Number n ? n.doubleValue() : asInt(v);
    }

    public static void putDouble(Object view, double value, String field) {
        CoremodState.put(view, value, field);
    }

    private static int asInt(Object v) {
        if (v instanceof Number n) return n.intValue();
        if (v instanceof Boolean b) return b ? 1 : 0;
        if (v instanceof Character c) return c;
        return 0;
    }

    private static Spec spec(String field) {
        Registry registry = Holder.REGISTRY;
        return registry == null ? null : registry.byKey().get(field);
    }

    /** The initial constant of a primitive (or String) field, or null. */
    private static Object defaultOf(String field) {
        Spec spec = spec(field);
        return spec == null ? null : spec.constant();
    }

    /** The value a reference field has before anything wrote it: its constant, or a new object of its initialiser (kept, so it is the same object from then on). */
    private static Object initial(Object view, String field) {
        Spec spec = spec(field);
        if (spec == null) return null;
        if (spec.newType() == null) return spec.constant();
        synchronized (INIT_LOCK) {
            Object v = CoremodState.get(view, field);
            if (v != null) return v == NULL ? null : v;
            Object made = make(spec, view);
            if (made != null) CoremodState.put(view, made, field);
            return made;
        }
    }

    /** Spec -> the no-argument constructor of its initialiser's class, or {@link #NULL} when it cannot be made. */
    private static final Map<Spec, Object> CONSTRUCTORS = new ConcurrentHashMap<>();

    private static Object make(Spec spec, Object view) {
        Object c = CONSTRUCTORS.computeIfAbsent(spec, s -> {
            Constructor<?> found = constructor(s.newType(), view);
            return found != null ? found : NULL;
        });
        if (!(c instanceof Constructor<?> ctor)) return null;
        try {
            return ctor.newInstance();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.debug("The initial value of the coremod field {} could not be made: {}", spec.key(), e.toString());
            return null;
        }
    }

    /** The class of an initialiser by its legacy internal name: a Java class, a class of the legacy API (under the view's shim root) or a mod class. */
    private static Constructor<?> constructor(String internalName, Object view) {
        String name = internalName.replace('/', '.');
        ClassLoader loader = view == null ? CoremodFields.class.getClassLoader() : view.getClass().getClassLoader();
        String root = null;
        for (Class<?> c = view == null ? null : view.getClass(); c != null; c = c.getSuperclass()) {
            String n = c.getName();
            if (n.startsWith("legacyconnector.v")) {
                root = n.substring(0, n.indexOf('.', "legacyconnector.".length()) + 1);
                break;
            }
        }
        for (String candidate : root == null || name.startsWith("java.") ? new String[] {name} : new String[] {root + name, name}) {
            try {
                Class<?> type = Class.forName(candidate, false, name.startsWith("java.") ? null : loader);
                Constructor<?> ctor = Declared.constructor(type);
                ctor.setAccessible(true);
                return ctor;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                // the next candidate
            }
        }
        LOG.debug("The initialiser class {} of a coremod field is not available", internalName);
        return null;
    }

    // ---------------------------------------------------------------- the hook list: where a hook's result is stored

    /** The state key of the added field the transformer stored the result of the hook at this place into ({@code SimpleClass.field}), or null. */
    public static String storeOf(String siteKey) {
        Registry registry = Holder.REGISTRY;
        return registry == null ? null : registry.stores().get(siteKey);
    }

    // ---------------------------------------------------------------- reflection

    /** Placeholder field -> its added field; identity keys (stand-ins of the same slot type are equal fields). */
    private static final Map<Field, Spec> PLACEHOLDERS = new com.google.common.collect.MapMaker().weakKeys().makeMap();
    private static final Map<String, Field> PLACEHOLDER_OF = new ConcurrentHashMap<>();

    /** Whether a field is a stand-in of an added field (cheap: one class comparison). */
    public static boolean isSlot(Field field) {
        return field != null && field.getDeclaringClass() == Slot.class;
    }

    /**
     * The stand-in for {@code owner.getDeclaredField(name)} ({@code declared}) or {@code owner.getField(name)} when a coremod added that field to the game class
     * {@code owner} is the shim of (or, for {@code getField}, to a superclass, if the field is public); null otherwise.
     */
    public static Field reflect(Class<?> owner, String name, boolean declared) {
        if (owner == null || name == null) return null;
        Registry registry = Holder.REGISTRY;
        // null in the coremod pass's class loader, which cuts the bridges' calls that name shim-root text (load() returns a Registry of
        // org/kylebeep/legacyconnector/v1_7_10/...): no coremod has added a field yet there
        if (registry == null || registry.byClass().isEmpty()) return null;
        for (Class<?> c = owner; c != null; c = declared ? null : c.getSuperclass()) {
            String legacy = legacyName(c);
            if (legacy == null) continue;
            Map<String, Spec> fields = registry.byClass().get(legacy);
            Spec spec = fields == null ? null : fields.get(name);
            if (spec == null) continue;
            if (!declared && (spec.access() & java.lang.reflect.Modifier.PUBLIC) == 0) return null;
            return PLACEHOLDER_OF.computeIfAbsent(spec.key() + ":" + spec.desc(), k -> {
                try {
                    Field f = Slot.class.getDeclaredField(slot(spec.desc()));
                    PLACEHOLDERS.put(f, spec);
                    return f;
                } catch (NoSuchFieldException e) {
                    throw new IllegalStateException(e);
                }
            });
        }
        return null;
    }

    /** Holder of the value of a static stand-in ({@link #standIn}), per field. */
    private static final Map<String, Object> STATIC_HOLDERS = new ConcurrentHashMap<>();

    /**
     * A stand-in for a field the legacy game class declared and its shim {@code owner} does not, so a mod that takes fields by their position
     * still finds the later ones where they were ({@code LegacyFieldOrder}). It holds what is written to it per object (on its class when
     * static), as the fields coremods added; it reads as its type's default until then.
     */
    public static Field standIn(Class<?> owner, String name, String desc, boolean isStatic) {
        Field live = virtual(owner, name);
        if (live == null) live = facade(owner, name);
        if (live != null) return live;
        String legacy = legacyName(owner);
        String internal = legacy != null ? legacy : owner.getName().replace('.', '/');
        int access = java.lang.reflect.Modifier.PUBLIC | (isStatic ? java.lang.reflect.Modifier.STATIC : 0);
        Spec spec = new Spec(internal, name, desc, access, null, null);
        return PLACEHOLDER_OF.computeIfAbsent("absent:" + internal + "." + name + ":" + desc, k -> {
            try {
                Field f = Slot.class.getDeclaredField(slot(desc));
                PLACEHOLDERS.put(f, spec);
                return f;
            } catch (NoSuchFieldException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    /**
     * The way to a field the shim has only as accessors ({@code mcc$get$<name>}/{@code mcc$set$<name>}), which mods' direct reads and writes are redirected
     * to: the class it belongs to, whether it is static, the getter and the setter (either may be null).
     */
    private record Live(Class<?> owner, boolean isStatic, java.lang.reflect.Method getter, java.lang.reflect.Method setter) {}

    private static final Map<Field, Live> LIVE = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /** The stand-ins of a shim class's accessor-only fields, by name. */
    private static final ClassValue<Map<String, Field>> VIRTUAL_FIELDS = new ClassValue<>() {
        @Override
        protected Map<String, Field> computeValue(Class<?> owner) {
            Map<String, java.lang.reflect.Method[]> found = new HashMap<>();
            java.lang.reflect.Method[] methods;
            try {
                methods = Declared.methods(owner);
            } catch (LinkageError e) {
                return Map.of(); // a type of the other side in some signature
            }
            for (java.lang.reflect.Method m : methods) {
                boolean get = m.getName().startsWith("mcc$get$");
                if (!get && !m.getName().startsWith("mcc$set$") || !java.lang.reflect.Modifier.isStatic(m.getModifiers()) || m.isSynthetic()) continue;
                int own = m.getParameterCount() - (get ? 0 : 1);
                if (own != 0 && (own != 1 || !m.getParameterTypes()[0].isAssignableFrom(owner))) continue;
                found.computeIfAbsent(m.getName().substring("mcc$get$".length()), k -> new java.lang.reflect.Method[2])[get ? 0 : 1] = m;
            }
            Map<String, Field> out = new HashMap<>();
            found.forEach((name, m) -> {
                try {
                    owner.getDeclaredField(name);
                    return; // declared as well: reflection has a field to go by
                } catch (NoSuchFieldException e) {
                    // only the accessors
                } catch (LinkageError e) {
                    return;
                }
                java.lang.reflect.Method any = m[0] != null ? m[0] : m[1];
                boolean isStatic = any.getParameterCount() == (m[0] != null ? 0 : 1);
                Class<?> type = m[0] != null ? m[0].getReturnType() : m[1].getParameterTypes()[isStatic ? 0 : 1];
                String legacy = legacyName(owner);
                Spec spec = new Spec(legacy != null ? legacy : owner.getName().replace('.', '/'), name, type.isPrimitive() ? type.descriptorString() : "Ljava/lang/Object;",
                        java.lang.reflect.Modifier.PUBLIC | (isStatic ? java.lang.reflect.Modifier.STATIC : 0), null, null);
                try {
                    Field f = Slot.class.getDeclaredField(slot(spec.desc()));
                    for (java.lang.reflect.Method a : m) if (a != null) a.setAccessible(true);
                    PLACEHOLDERS.put(f, spec);
                    LIVE.put(f, new Live(owner, isStatic, m[0], m[1]));
                    out.put(name, f);
                } catch (NoSuchFieldException e) {
                    throw new IllegalStateException(e);
                }
            });
            return out;
        }
    };

    /**
     * The stand-in for a field of the legacy class that the shim {@code owner} has only as accessors, or null: what a mod reads and writes through it is the
     * live value, as with the fields the shim declares beside their accessors ({@code ReflectionCompat}).
     */
    public static Field virtual(Class<?> owner, String name) {
        return owner == null || name == null || legacyName(owner) == null ? null : VIRTUAL_FIELDS.get(owner).get(name);
    }

    private static final String SHIM_1710 = "legacyconnector.v1_7_10.", FACADE_164 = "legacyconnector.v1_6_4.facade.";

    /**
     * The stand-in for a static field 1.7 took from the class {@code owner} is the shim of ({@code Block.dragonEgg}, now in {@code Blocks}), or null: the
     * facade of 1.6.4 and older mods' class has its accessors, the ones their direct reads and writes go to.
     */
    public static Field facade(Class<?> owner, String name) {
        if (owner == null || name == null || !owner.getName().startsWith(SHIM_1710)) return null;
        try {
            return virtual(Class.forName(FACADE_164 + owner.getName().substring(SHIM_1710.length()), false, owner.getClassLoader()), name);
        } catch (ClassNotFoundException | LinkageError e) {
            return null; // no facade: the class kept its members
        }
    }

    /** Per shim class, the stand-ins of its facade's accessors of fields each object had, by name; the accessors take the shim's object. */
    private static final ClassValue<Map<String, Field>> OBJECT_FIELDS = new ClassValue<>() {
        @Override
        protected Map<String, Field> computeValue(Class<?> owner) {
            if (!owner.getName().startsWith(SHIM_1710)) return Map.of();
            java.lang.reflect.Method[] methods;
            try {
                methods = Declared.methods(Class.forName(FACADE_164 + owner.getName().substring(SHIM_1710.length()), false, owner.getClassLoader()));
            } catch (ClassNotFoundException | LinkageError e) {
                return Map.of(); // no facade, or a type of the other side in some signature
            }
            Map<String, Field> out = new HashMap<>();
            for (java.lang.reflect.Method get : methods) {
                if (!get.getName().startsWith("mcc$get$") || !java.lang.reflect.Modifier.isStatic(get.getModifiers()) || get.getParameterCount() != 1
                        || get.getParameterTypes()[0] != owner) continue;
                String name = get.getName().substring("mcc$get$".length());
                Class<?> type = get.getReturnType();
                java.lang.reflect.Method set = null;
                for (java.lang.reflect.Method m : methods) {
                    if (m.getName().equals("mcc$set$" + name) && java.lang.reflect.Modifier.isStatic(m.getModifiers()) && m.getParameterCount() == 2
                            && m.getParameterTypes()[0] == owner && m.getParameterTypes()[1] == type) set = m;
                }
                Spec spec = new Spec(legacyName(owner), name, type.isPrimitive() ? type.descriptorString() : "Ljava/lang/Object;", java.lang.reflect.Modifier.PUBLIC, null, null);
                try {
                    Field f = Slot.class.getDeclaredField(slot(spec.desc()));
                    get.setAccessible(true);
                    if (set != null) set.setAccessible(true);
                    PLACEHOLDERS.put(f, spec);
                    LIVE.put(f, new Live(owner, false, get, set));
                    out.put(name, f);
                } catch (NoSuchFieldException e) {
                    throw new IllegalStateException(e);
                }
            }
            return out;
        }
    };

    /**
     * As {@link #facade}, for a field each object had before 1.7 ({@code NetClientHandler.netManager}): a stand-in that reads and writes it, or null. A mod
     * is not handed it.
     */
    public static Field facadeOfObject(Class<?> owner, String name) {
        return owner == null || name == null ? null : OBJECT_FIELDS.get(owner).get(name);
    }

    /** Reads and writes the value of a stand-in that {@link #constant} made. */
    private record Constant(java.util.function.Supplier<Object> read, java.util.function.Consumer<Object> write) {}

    private static final Map<Field, Constant> CONSTANTS = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /** A stand-in for a static object field of a game class ({@code owner}, internal name) whose value the runtime keeps. The caller holds on to it. */
    public static Field constant(String owner, String name, java.util.function.Supplier<Object> read, java.util.function.Consumer<Object> write) {
        try {
            Field f = Slot.class.getDeclaredField("l");
            PLACEHOLDERS.put(f, new Spec(owner, name, "Ljava/lang/Object;", java.lang.reflect.Modifier.PUBLIC | java.lang.reflect.Modifier.STATIC | java.lang.reflect.Modifier.FINAL, null, null));
            CONSTANTS.put(f, new Constant(read, write));
            return f;
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * {@code field.getModifiers()} of the field a stand-in stands for: mods that walk a class's fields pick the static ones by it. Only for the vanilla
     * constants the layer has a value for; any other stand-in keeps the modifiers of its slot, or such a mod would take the empty place of a field
     * the shim lacks ({@code Blocks.CACHE} of 1.12.2, read by Quark's search for the block to replace) for a constant that is null.
     */
    public static int modifiers(Field field) {
        Spec spec = PLACEHOLDERS.get(field);
        if (spec == null) return field.getModifiers();
        Live live = LIVE.get(field);
        boolean constant = CONSTANTS.containsKey(field) || live != null && live.owner().getName().startsWith(FACADE_164);
        return constant ? spec.access() : field.getModifiers();
    }

    /** The name of the field a stand-in stands for. */
    public static String nameOf(Field field) {
        Spec spec = PLACEHOLDERS.get(field);
        return spec == null ? field.getName() : spec.name();
    }

    /** The game class (internal name) a stand-in's field belongs to, or null. */
    public static String ownerOf(Field field) {
        Spec spec = PLACEHOLDERS.get(field);
        return spec == null ? null : spec.owner();
    }

    /** The type of the value a stand-in reads, as far as it is known. */
    public static Class<?> typeOf(Field field) {
        Live live = LIVE.get(field);
        return live != null && live.getter() != null ? live.getter().getReturnType() : field.getType();
    }

    /** The class a stand-in's field belongs to and whether it is static, for method handles: the parameters of its getter. */
    public static Class<?>[] holderTypes(Field field) {
        Live live = LIVE.get(field);
        if (live != null) return live.isStatic() ? new Class<?>[0] : new Class<?>[] {live.owner()};
        Spec spec = PLACEHOLDERS.get(field);
        return spec != null && (spec.access() & java.lang.reflect.Modifier.STATIC) != 0 ? new Class<?>[0] : new Class<?>[] {Object.class};
    }

    private static Object call(java.lang.reflect.Method accessor, Object... args) {
        try {
            return accessor.invoke(null, args);
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw new IllegalStateException("virtual field accessor " + accessor, e.getCause());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("virtual field accessor " + accessor, e);
        }
    }

    private static Object as(Class<?> type, Object value) {
        if (!type.isPrimitive() || value == null) return value;
        if (type == boolean.class) return asInt(value) != 0;
        if (type == char.class) return (char) asInt(value);
        if (type == byte.class) return (byte) asInt(value);
        if (type == short.class) return (short) asInt(value);
        if (type == int.class) return asInt(value);
        Number n = value instanceof Number number ? number : asInt(value);
        return type == long.class ? (Object) n.longValue() : type == float.class ? (Object) n.floatValue() : (Object) n.doubleValue();
    }

    /** The object a stand-in's value is kept on: the target, or for a static stand-in one holder per field. */
    private static Object holderOf(Spec spec, Object target, String verb) {
        if (target != null) return target;
        if ((spec.access() & java.lang.reflect.Modifier.STATIC) == 0) {
            throw new NullPointerException("Cannot " + verb + " the instance field " + spec.key() + " of null");
        }
        return STATIC_HOLDERS.computeIfAbsent(spec.owner() + "." + spec.name(), k -> new Object());
    }

    /** {@code field.get(target)} for a stand-in field: the value boxed as the field's own type. */
    public static Object reflectGet(Field field, Object target) throws IllegalAccessException {
        Spec spec = PLACEHOLDERS.get(field);
        if (spec == null) return field.get(target);
        Constant constant = CONSTANTS.get(field);
        if (constant != null) return constant.read().get();
        Object asked = target;
        target = holderOf(spec, target, "read");
        Live live = LIVE.get(field);
        if (live != null && live.getter() != null) return live.isStatic() ? call(live.getter()) : call(live.getter(), asked);
        String key = spec.key();
        return switch (spec.sort()) {
            case 'Z' -> Boolean.valueOf(getInt(target, key) != 0);
            case 'B' -> Byte.valueOf((byte) getInt(target, key));
            case 'C' -> Character.valueOf((char) getInt(target, key));
            case 'S' -> Short.valueOf((short) getInt(target, key));
            case 'I' -> Integer.valueOf(getInt(target, key));
            case 'J' -> Long.valueOf(getLong(target, key));
            case 'F' -> Float.valueOf(getFloat(target, key));
            case 'D' -> Double.valueOf(getDouble(target, key));
            case 'L' -> get(target, key, spec.desc().substring(1, spec.desc().length() - 1));
            default -> get(target, key);
        };
    }

    /** {@code field.set(target, value)} for a stand-in field (also its {@code setInt}, {@code setBoolean}... with the value boxed). */
    public static void reflectSet(Field field, Object target, Object value) throws IllegalAccessException {
        Spec spec = PLACEHOLDERS.get(field);
        if (spec == null) {
            field.set(target, value);
            return;
        }
        Constant constant = CONSTANTS.get(field);
        if (constant != null) {
            constant.write().accept(value);
            return;
        }
        Object asked = target;
        target = holderOf(spec, target, "write");
        Live live = LIVE.get(field);
        if (live != null && live.setter() != null) {
            Class<?>[] types = live.setter().getParameterTypes();
            Object converted = as(types[types.length - 1], value);
            if (live.isStatic()) call(live.setter(), converted);
            else call(live.setter(), asked, converted);
            return;
        }
        if (live != null) org.kylebeep.legacyconnector.core.degraded.Ledgers.missReflection("write of field " + spec.owner().replace('/', '.') + "." + spec.name());
        String key = spec.key();
        char sort = spec.sort();
        if (sort == 'L' || sort == '[') {
            put(target, value, key);
            return;
        }
        if (value == null) throw new IllegalArgumentException("Cannot set the " + spec.desc() + " field " + spec.key() + " to null");
        switch (sort) {
            case 'Z', 'B', 'C', 'S', 'I' -> putInt(target, asInt(value), key);
            case 'J' -> putLong(target, value instanceof Number n ? n.longValue() : asInt(value), key);
            case 'F' -> putFloat(target, value instanceof Number n ? n.floatValue() : asInt(value), key);
            case 'D' -> putDouble(target, value instanceof Number n ? n.doubleValue() : asInt(value), key);
            default -> put(target, value, key);
        }
    }

    private static String slot(String desc) {
        return switch (desc.charAt(0)) {
            case 'Z' -> "z";
            case 'B' -> "b";
            case 'C' -> "c";
            case 'S' -> "s";
            case 'I' -> "i";
            case 'J' -> "j";
            case 'F' -> "f";
            case 'D' -> "d";
            default -> "l";
        };
    }

    /** The legacy internal name a shim (or synthesized) class stands for, or null for any other class. */
    private static String legacyName(Class<?> c) {
        String n = c.getName();
        if (!n.startsWith("legacyconnector.v") && !n.startsWith("legacyconnector_synth.v")) return null;
        int first = n.indexOf('.');
        int second = n.indexOf('.', first + 1);
        return second < 0 ? null : n.substring(second + 1).replace('.', '/');
    }

    // ---------------------------------------------------------------- loading

    private static Registry load() {
        Map<String, Spec> byKey = new HashMap<>();
        Map<String, Map<String, Spec>> byClass = new HashMap<>();
        Map<String, String> stores = new HashMap<>();
        String files = Flags.COREMOD_HOOKS.get();
        if (files == null || files.isBlank()) return new Registry(byKey, byClass, stores);
        for (String file : files.split(java.util.regex.Pattern.quote(java.io.File.pathSeparator))) {
            if (file.isBlank()) continue;
            try {
                Path hooks = Path.of(file);
                if (Files.isRegularFile(hooks)) {
                    for (String line : Files.readAllLines(hooks, StandardCharsets.UTF_8)) {
                        String[] p = line.split("\t");
                        if (p.length < 6 || p[5].isEmpty()) continue;
                        stores.putIfAbsent(p[0], p[5]);
                        stores.putIfAbsent(p[0].replaceFirst("@\\d+$", ""), p[5]);
                    }
                }
                Path structure = hooks.resolveSibling(hooks.getFileName().toString().replace("coremod-hooks-", "coremod-structure-"));
                if (!Files.isRegularFile(structure)) continue;
                for (String line : Files.readAllLines(structure, StandardCharsets.UTF_8)) {
                    String[] p = line.split("\t");
                    if (p.length < 5 || !p[0].equals("field") || p[3].isEmpty()) continue;
                    int access;
                    try {
                        access = Integer.parseInt(p[4].trim());
                    } catch (NumberFormatException e) {
                        continue;
                    }
                    if ((access & java.lang.reflect.Modifier.STATIC) != 0) continue;
                    String init = p.length > 5 ? p[5] : "";
                    Spec spec = new Spec(p[1], p[2], p[3], access, constant(init, p[3]), init.startsWith("new:") && init.length() > 4 ? init.substring(4) : null);
                    byKey.putIfAbsent(spec.key(), spec);
                    byClass.computeIfAbsent(p[1], k -> new HashMap<>()).putIfAbsent(p[2], spec);
                }
            } catch (java.io.IOException | RuntimeException e) {
                LOG.warn("The coremod field list next to {} could not be read: {}", file, e.toString());
            }
        }
        if (!byKey.isEmpty()) LOG.debug("{} field(s) legacy coremods added to Minecraft classes are kept per object", byKey.size());
        return new Registry(byKey, byClass, stores);
    }

    /** The boxed constant of an initialiser {@code =<value>} for a field of type {@code desc}, or null. */
    private static Object constant(String init, String desc) {
        if (!init.startsWith("=")) return null;
        String v = init.substring(1);
        try {
            return switch (desc) {
                case "Z", "B", "C", "S", "I" -> Integer.valueOf(v);
                case "J" -> Long.valueOf(v);
                case "F" -> Float.valueOf(v);
                case "D" -> Double.valueOf(v);
                case "Ljava/lang/String;" -> v;
                default -> null;
            };
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
