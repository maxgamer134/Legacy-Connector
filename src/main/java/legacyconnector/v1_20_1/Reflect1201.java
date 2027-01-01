package legacyconnector.v1_20_1;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;

/**
 * The JDK reflection calls of translated 1.20.1 (and 1.19.2) code ({@code Field.get/set}, {@code Method.invoke}, {@code Class.getConstructor},
 * {@code Proxy.newProxyInstance}; rows in {@code forward/1.20.1/forge-call-rewrites.tsv}).
 *
 * <p>This class names no Minecraft or NeoForge class, so it can run while Mixin is still preparing its configs: mod code that reflects there (a mixin
 * plugin's {@code onLoad}, a bundled MixinExtras writing Mixin's own fields) must not define game classes. A class defined then misses its mixins, and
 * Mixin stops the launch for every mixin that targets it ("was loaded too early"); these helpers lived in {@link ForgeApi1201}, whose verification
 * alone defined {@code Holder}, {@code Tag} and friends, and {@code fieldGet} compared with {@code LootPool.class}. Minecraft classes are only reached
 * by name, through the loader of a class the caller already holds.
 */
public final class Reflect1201 {
    private static final String LOOT_POOL = "net.minecraft.world.level.storage.loot.LootPool";
    private static final String ADAPTERS = "org.kylebeep.legacyconnector.v1_20_1.migrate.ReflectiveAdapters1201";
    /** the stand-ins of 1.19.2-only members (forward stage C), called the same way */
    private static final String ADAPTERS_1192 = "org.kylebeep.legacyconnector.v1_19_2.migrate.ReflectiveAdapters1192";

    private static final String CALL_ROWS = "org.kylebeep.legacyconnector.v1_20_1.migrate.CallRows1201";

    /** Whether a method or constructor is a marker of {@code CallRows1201}, which calls the row it stands for. */
    public static boolean isCallRow(java.lang.reflect.Member member) {
        String n = member.getDeclaringClass().getName();
        return n.startsWith(CALL_ROWS) && (n.length() == CALL_ROWS.length() || n.endsWith("$Built"));
    }

    /** Whether a method came from a stand-in class: static, the receiver of an instance method first. Compared by name, so no adapter class loads early. */
    public static boolean isAdapter(Method method) {
        String n = method.getDeclaringClass().getName();
        return ADAPTERS.equals(n) || ADAPTERS_1192.equals(n);
    }

    /**
     * The arguments of a stand-in for a {@code Method.invoke(target, args)}: the stand-in of a static method has exactly the old parameters (the target is
     * ignored, as {@code Method.invoke} does), the one of an instance method takes the target before them.
     */
    static Object[] adapterArguments(Method method, Object target, Object[] args) {
        int given = args == null ? 0 : args.length;
        if (method.getParameterCount() == given) return args;
        Object[] all = new Object[given + 1];
        all[0] = target;
        if (args != null) System.arraycopy(args, 0, all, 1, given);
        return all;
    }

    private Reflect1201() {}

    /**
     * {@code Field.get} in mod code: the three lists of a {@code LootPool} (entries, conditions, functions) were arrays in 1.20.1 and mods add loot to a
     * table by reading them reflectively; a list is handed out as the array they cast it to.
     */
    public static Object fieldGet(Field field, Object target) throws IllegalAccessException {
        Object value = field.get(target);
        if (value instanceof List<?> list && LOOT_POOL.equals(field.getDeclaringClass().getName())) {
            String element = switch (field.getName()) {
                case "entries" -> "net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer";
                case "conditions" -> "net.minecraft.world.level.storage.loot.predicates.LootItemCondition";
                case "functions" -> "net.minecraft.world.level.storage.loot.functions.LootItemFunction";
                default -> null;
            };
            if (element != null) {
                try {
                    Class<?> type = Class.forName(element, false, field.getDeclaringClass().getClassLoader());
                    return list.toArray((Object[]) Array.newInstance(type, 0));
                } catch (ClassNotFoundException e) {
                    return list.toArray();
                }
            }
        }
        return value;
    }

    /** {@code Field.set} in mod code: the array a mod built for a {@code LootPool} list goes back as a list. */
    public static void fieldSet(Field field, Object target, Object value) throws IllegalAccessException {
        if (value instanceof Object[] array && field.getType() == List.class && LOOT_POOL.equals(field.getDeclaringClass().getName())) {
            value = List.of(array);
        }
        field.set(target, value);
    }

    /**
     * {@code Method.invoke} in mod code: a method a reflective lookup answered with a stand-in of
     * {@link org.kylebeep.legacyconnector.v1_20_1.migrate.ReflectiveAdapters1201} is static and takes the receiver of an instance method as its first argument.
     */
    public static Object methodInvoke(Method method, Object target, Object... args) throws IllegalAccessException, InvocationTargetException {
        if (isCallRow(method)) return org.kylebeep.legacyconnector.v1_20_1.migrate.CallRows1201.invoke(method, target, args);
        if (isAdapter(method)) {
            String missing = org.kylebeep.legacyconnector.v1_20_1.migrate.ReflectiveAdapters1201.missingSymbol(method);
            if (missing != null) throw new InvocationTargetException(org.kylebeep.legacyconnector.v1_20_1.migrate.SoftLink1201Runtime.unresolved(missing));
            return method.invoke(null, adapterArguments(method, target, args));
        }
        return method.invoke(target, args);
    }

    /**
     * {@code Class.getConstructor} in mod code: a Minecraft constructor that 1.20.1 had public and 1.21.1 made private ({@code ResourceLocation(String,
     * String)}, replaced by factories) is still handed out to reflective callers, made accessible, instead of a NoSuchMethodException.
     */
    public static Constructor<?> classGetConstructor(Class<?> owner, Class<?>... types) throws NoSuchMethodException {
        try {
            return owner.getConstructor(types);
        } catch (NoSuchMethodException e) {
            if (owner.getName().startsWith("net.minecraft.")) {
                try {
                    Constructor<?> declared = owner.getDeclaredConstructor(types);
                    declared.setAccessible(true);
                    return declared;
                } catch (NoSuchMethodException | RuntimeException ignored) {
                    // the constructor is gone, not hidden: the mod gets the failure for what it asked
                }
            }
            throw e;
        }
    }

    /**
     * {@code Proxy.newProxyInstance} in mod code: the handler is wrapped (see {@link org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyProxyHandler};
     * that class is only loaded when a mod makes a proxy).
     */
    public static Object proxyNewProxyInstance(ClassLoader loader, Class<?>[] interfaces, InvocationHandler handler) {
        return java.lang.reflect.Proxy.newProxyInstance(loader, interfaces,
                handler == null ? null : new org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyProxyHandler(handler));
    }
}
